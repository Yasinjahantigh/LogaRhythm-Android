/**
 * LogaRhythm Spotify-Style Offline-First Cloud Accounts (D1 + WebCrypto PBKDF2).
 * Supports:
 *   - Username + password + displayName + avatarColor + bio (optional email)
 *   - Legacy recovery-code-only accounts (100% backwards-compatible)
 *   - 6-digit Quick Login code from an already signed-in device (5-min TTL)
 *   - Active device management, server-side logout, recovery key rotation, account deletion
 *   - Manual admin-approved password reset flow (Telegram alert + 24h RST-XXXX-XXXX code)
 */

import {
  MAX_BODY_SMALL,
  checkRateLimitD1,
  clientIp,
  extractBearer,
  field,
  json,
  parseBody,
  randomDigits,
  randomHex,
  sanitizeMultiline,
  sha256Hex,
  timingSafeEqual
} from "./lib/http.js";
import { ensureD1Schema } from "./db/schema.js";
import { notify } from "./lib/telegram.js";
import { hashInstallId, formatAnonHandle } from "./inbox.js";

const PBKDF2_ITERATIONS = 100000;
const MINUTE_MS = 60 * 1000;
const HOUR_MS = 60 * MINUTE_MS;
const QUICK_LOGIN_TTL_MS = 5 * MINUTE_MS;
const RESET_CODE_TTL_MS = 24 * HOUR_MS;
const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const USERNAME_RE = /^[a-z0-9][a-z0-9._]{2,23}$/;
const HEX_COLOR_RE = /^#[0-9a-f]{6}$/i;
const DEFAULT_AVATAR_COLOR = "#D6B36E";

function bytesToHex(bytes) {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function hexToBytes(hex) {
  const clean = String(hex || "").trim();
  if (clean.length % 2 !== 0 || !/^[0-9a-f]*$/i.test(clean)) return new Uint8Array(0);
  const out = new Uint8Array(clean.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(clean.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

export async function hashPassword(password) {
  const salt = new Uint8Array(16);
  crypto.getRandomValues(salt);
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(String(password)),
    "PBKDF2",
    false,
    ["deriveBits"]
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations: PBKDF2_ITERATIONS, hash: "SHA-256" },
    key,
    256
  );
  return `pbkdf2$${PBKDF2_ITERATIONS}$${bytesToHex(salt)}$${bytesToHex(new Uint8Array(bits))}`;
}

export async function verifyPassword(password, stored) {
  if (!stored || typeof stored !== "string") return false;
  const parts = stored.split("$");
  if (parts.length !== 4 || parts[0] !== "pbkdf2") return false;
  const iterations = Number(parts[1]);
  if (!Number.isInteger(iterations) || iterations < 1000 || iterations > 500000) return false;
  const salt = hexToBytes(parts[2]);
  const expectedHex = parts[3].toLowerCase();
  if (salt.length < 8 || expectedHex.length < 32) return false;

  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(String(password)),
    "PBKDF2",
    false,
    ["deriveBits"]
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations, hash: "SHA-256" },
    key,
    256
  );
  const actualHex = bytesToHex(new Uint8Array(bits));
  return timingSafeEqual(actualHex, expectedHex);
}

export function normalizeUsername(raw) {
  return String(raw || "").trim().replace(/^@/, "").toLowerCase();
}

export function safeAvatarColor(raw) {
  const s = String(raw || "").trim();
  return HEX_COLOR_RE.test(s) ? s.toUpperCase() : DEFAULT_AVATAR_COLOR;
}

export function generateRecoveryCode() {
  const bytes = new Uint8Array(12);
  crypto.getRandomValues(bytes);
  let raw = "";
  for (let i = 0; i < 12; i++) raw += ALPHABET[bytes[i] % ALPHABET.length];
  return `LG-${raw.slice(0, 4)}-${raw.slice(4, 8)}-${raw.slice(8, 12)}`;
}

export function generateResetCode() {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  let raw = "";
  for (let i = 0; i < 8; i++) raw += ALPHABET[bytes[i] % ALPHABET.length];
  return `RST-${raw.slice(0, 4)}-${raw.slice(4, 8)}`;
}

function cleanCodeForHash(raw) {
  return String(raw || "").replace(/[^A-Z0-9]/gi, "").toUpperCase();
}

function formatAccountPublic(row) {
  return {
    accountId: row.account_id,
    username: row.username || "",
    displayName: row.display_name || "",
    avatarColor: safeAvatarColor(row.avatar_color),
    bio: row.bio || "",
    email: row.email || "",
    hasPassword: Boolean(row.password_hash),
    createdAtMs: Number(row.created_at_ms) || 0
  };
}

function buildSessionPayload(row, authToken, recoveryCode = "") {
  const pub = formatAccountPublic(row);
  return {
    ...pub,
    optionalEmail: pub.email,
    recoveryCode,
    authToken
  };
}

async function issueDeviceToken(db, accountId, deviceId, deviceName, platform, now = Date.now()) {
  const authToken = randomHex(24);
  const tokenHash = await sha256Hex(authToken);
  await db.prepare(
    `INSERT INTO account_tokens (token_hash, account_id, device_id, device_name, platform, created_at_ms, last_seen_ms)
     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)`
  ).bind(
    tokenHash,
    accountId,
    field(deviceId, 80),
    field(deviceName, 48) || "Device",
    field(platform, 24) || "android",
    now
  ).run();
  return { authToken, tokenHash };
}

export async function authenticateAccountRequest(request, env) {
  if (!env.DB) return { error: json({ error: "D1 database (DB) is not bound on worker" }, 503) };
  await ensureD1Schema(env.DB);
  const token = extractBearer(request);
  if (!token) return { error: json({ error: "unauthorized" }, 401) };
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare(
    `SELECT t.token_hash, t.account_id, t.device_id,
            a.recovery_hash, a.email, a.username, a.display_name, a.avatar_color,
            a.bio, a.password_hash, a.password_updated_ms, a.created_at_ms, a.updated_at_ms
     FROM account_tokens t
     INNER JOIN accounts a ON a.account_id = t.account_id
     WHERE t.token_hash = ?1
     LIMIT 1`
  ).bind(tokenHash).first();
  if (!row) return { error: json({ error: "unauthorized" }, 401) };
  await env.DB.prepare(`UPDATE account_tokens SET last_seen_ms = ?1 WHERE token_hash = ?2`).bind(Date.now(), tokenHash).run();
  return { account: row, tokenHash, accountId: row.account_id };
}

async function fetchAccountSummary(db, accountId) {
  const [plRow, favRow, evRow, tagRow, devRow] = await Promise.all([
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_playlists WHERE account_id = ?1`).bind(accountId).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_favorites WHERE account_id = ?1`).bind(accountId).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_play_events WHERE account_id = ?1`).bind(accountId).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_track_tags WHERE account_id = ?1`).bind(accountId).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_tokens WHERE account_id = ?1`).bind(accountId).first()
  ]);
  return {
    playlistsCount: Number(plRow?.cnt) || 0,
    favoritesCount: Number(favRow?.cnt) || 0,
    playEventsCount: Number(evRow?.cnt) || 0,
    trackTagsCount: Number(tagRow?.cnt) || 0,
    devicesCount: Number(devRow?.cnt) || 0
  };
}

// ---------------- Registration, Login & Legacy Recovery ----------------

export async function handleAccountRegister(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_reg:${ip}`, 10, HOUR_MS);
  if (!allowed) return json({ error: "too many requests, try again later" }, 429);

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const deviceId = field(body.deviceId, 80);
  if (!deviceId) return json({ error: "deviceId required" }, 400);

  const username = normalizeUsername(body.username);
  if (!USERNAME_RE.test(username)) {
    return json({ error: "username must be 3-24 characters (a-z, 0-9, ., _)" }, 400);
  }
  const password = String(body.password || "");
  if (password.length < 6 || password.length > 128) {
    return json({ error: "password must be at least 6 characters" }, 400);
  }
  const displayName = field(body.displayName || username, 48) || username;
  const avatarColor = safeAvatarColor(body.avatarColor);
  const email = field(body.email || "", 120).toLowerCase();

  const existing = await env.DB.prepare(
    `SELECT account_id FROM accounts WHERE username = ?1 LIMIT 1`
  ).bind(username).first();
  if (existing) {
    return json({ error: "username is already taken" }, 409);
  }

  const accountId = randomHex(12);
  const recoveryCode = generateRecoveryCode();
  const recoveryHash = await sha256Hex(cleanCodeForHash(recoveryCode));
  const passwordHash = await hashPassword(password);
  const authToken = randomHex(24);
  const tokenHash = await sha256Hex(authToken);
  const now = Date.now();

  await env.DB.batch([
    env.DB.prepare(
      `INSERT INTO accounts (
         account_id, recovery_hash, email, username, display_name, avatar_color,
         bio, password_hash, password_updated_ms, created_at_ms, updated_at_ms
       ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, '', ?7, ?8, ?8, ?8)`
    ).bind(accountId, recoveryHash, email, username, displayName, avatarColor, passwordHash, now),
    env.DB.prepare(
      `INSERT INTO account_tokens (token_hash, account_id, device_id, device_name, platform, created_at_ms, last_seen_ms)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)`
    ).bind(tokenHash, accountId, deviceId, field(body.deviceName, 48) || displayName, field(body.platform, 24) || "android", now)
  ]);

  return json({
    accountId,
    username,
    displayName,
    avatarColor,
    bio: "",
    email,
    hasPassword: true,
    recoveryCode,
    authToken,
    createdAtMs: now
  });
}

export async function handleAccountLogin(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const deviceId = field(body.deviceId, 80);
  const rawIdent = String(body.identifier || body.username || body.email || "").trim().replace(/^@/, "").toLowerCase();
  const password = String(body.password || "");
  if (!deviceId || !rawIdent || !password) {
    return json({ error: "identifier and password are required" }, 400);
  }

  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_login:${ip}:${rawIdent.slice(0, 32)}`, 10, 15 * MINUTE_MS);
  if (!allowed) return json({ error: "too many login attempts, please wait" }, 429);

  const account = await env.DB.prepare(
    `SELECT * FROM accounts
     WHERE (username != '' AND LOWER(TRIM(username)) = ?1)
        OR (email != '' AND LOWER(TRIM(email)) = ?1)
     LIMIT 1`
  ).bind(rawIdent).first();
  if (!account || !account.password_hash) {
    return json({ error: "invalid username or password" }, 401);
  }
  const ok = await verifyPassword(password, account.password_hash);
  if (!ok) {
    return json({ error: "invalid username or password" }, 401);
  }

  const { authToken } = await issueDeviceToken(
    env.DB,
    account.account_id,
    deviceId,
    field(body.deviceName, 48) || account.display_name || "Device",
    field(body.platform, 24) || "android"
  );

  return json(buildSessionPayload(account, authToken));
}

export async function handleAccountCreate(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_create:${ip}`, 10, HOUR_MS);
  if (!allowed) return json({ error: "too many requests" }, 429);

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const deviceId = field(body.deviceId, 80);
  if (!deviceId) return json({ error: "deviceId required" }, 400);

  const accountId = randomHex(12);
  const recoveryCode = generateRecoveryCode();
  const recoveryHash = await sha256Hex(cleanCodeForHash(recoveryCode));
  const authToken = randomHex(24);
  const tokenHash = await sha256Hex(authToken);
  const email = field(body.email, 120).toLowerCase();
  const now = Date.now();

  await env.DB.batch([
    env.DB.prepare(
      `INSERT INTO accounts (account_id, recovery_hash, email, created_at_ms, updated_at_ms)
       VALUES (?1, ?2, ?3, ?4, ?4)`
    ).bind(accountId, recoveryHash, email, now),
    env.DB.prepare(
      `INSERT INTO account_tokens (token_hash, account_id, device_id, device_name, platform, created_at_ms, last_seen_ms)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)`
    ).bind(tokenHash, accountId, deviceId, field(body.deviceName, 48) || "Device", field(body.platform, 24) || "android", now)
  ]);

  return json({
    accountId,
    recoveryCode,
    authToken,
    email,
    username: "",
    displayName: "",
    avatarColor: DEFAULT_AVATAR_COLOR,
    bio: "",
    hasPassword: false,
    createdAtMs: now
  });
}

export async function handleAccountRecover(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_recover:${ip}`, 10, 15 * MINUTE_MS);
  if (!allowed) return json({ error: "too many attempts, try again later" }, 429);

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const deviceId = field(body.deviceId, 80);
  const cleanCode = cleanCodeForHash(body.recoveryCode);
  if (!deviceId || cleanCode.length < 10) return json({ error: "invalid recovery code" }, 400);

  const recoveryHash = await sha256Hex(cleanCode);
  const account = await env.DB.prepare(
    `SELECT * FROM accounts WHERE recovery_hash = ?1 LIMIT 1`
  ).bind(recoveryHash).first();
  if (!account) return json({ error: "invalid recovery code" }, 404);

  const { authToken } = await issueDeviceToken(
    env.DB,
    account.account_id,
    deviceId,
    field(body.deviceName, 48) || account.display_name || "Device",
    field(body.platform, 24) || "android"
  );

  return json(buildSessionPayload(account, authToken, String(body.recoveryCode || "").trim().toUpperCase()));
}

// ---------------- Authenticated Profile, Security & Devices ----------------

export async function handleAccountMe(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const [summary, devRows] = await Promise.all([
    fetchAccountSummary(env.DB, auth.accountId),
    env.DB.prepare(
      `SELECT token_hash, device_id, device_name, platform, created_at_ms, last_seen_ms
       FROM account_tokens WHERE account_id = ?1 ORDER BY last_seen_ms DESC`
    ).bind(auth.accountId).all()
  ]);

  const devices = (devRows?.results || []).map((d) => ({
    id: d.token_hash.slice(0, 12),
    deviceId: d.device_id,
    deviceName: d.device_name || "Device",
    platform: d.platform || "unknown",
    createdAtMs: Number(d.created_at_ms) || 0,
    lastSeenMs: Number(d.last_seen_ms) || 0,
    current: d.token_hash === auth.tokenHash
  }));

  return json({
    account: formatAccountPublic(auth.account),
    summary,
    devices
  });
}

export async function handleAccountProfileUpdate(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const acc = auth.account;

  let nextUsername = acc.username || "";
  if (b.username !== undefined) {
    const candidate = normalizeUsername(b.username);
    if (candidate) {
      if (!USERNAME_RE.test(candidate)) {
        return json({ error: "username must be 3-24 characters (a-z, 0-9, ., _)" }, 400);
      }
      if (candidate !== nextUsername) {
        const taken = await env.DB.prepare(
          `SELECT account_id FROM accounts WHERE username = ?1 AND account_id != ?2 LIMIT 1`
        ).bind(candidate, auth.accountId).first();
        if (taken) return json({ error: "username is already taken" }, 409);
      }
      nextUsername = candidate;
    }
  }

  const nextDisplayName = b.displayName !== undefined ? (field(b.displayName, 48) || nextUsername || acc.display_name) : acc.display_name;
  const nextAvatarColor = b.avatarColor !== undefined ? safeAvatarColor(b.avatarColor) : safeAvatarColor(acc.avatar_color);
  const nextBio = b.bio !== undefined ? sanitizeMultiline(b.bio, 180) : (acc.bio || "");
  const nextEmail = b.email !== undefined ? field(b.email, 120).toLowerCase() : (acc.email || "");
  const now = Date.now();

  await env.DB.prepare(
    `UPDATE accounts SET username = ?1, display_name = ?2, avatar_color = ?3, bio = ?4, email = ?5, updated_at_ms = ?6
     WHERE account_id = ?7`
  ).bind(nextUsername, nextDisplayName, nextAvatarColor, nextBio, nextEmail, now, auth.accountId).run();

  const updated = await env.DB.prepare(`SELECT * FROM accounts WHERE account_id = ?1 LIMIT 1`).bind(auth.accountId).first();
  return json({ ok: true, account: formatAccountPublic(updated) });
}

export async function handleAccountPasswordChange(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const newPassword = String(b.newPassword || "");
  if (newPassword.length < 6 || newPassword.length > 128) {
    return json({ error: "password must be at least 6 characters" }, 400);
  }

  const acc = auth.account;
  if (acc.password_hash) {
    const curPw = String(b.currentPassword || "");
    const recCode = cleanCodeForHash(b.recoveryCode || "");
    let verified = false;
    if (curPw) {
      verified = await verifyPassword(curPw, acc.password_hash);
    }
    if (!verified && recCode.length >= 10) {
      const recHash = await sha256Hex(recCode);
      verified = timingSafeEqual(recHash, acc.recovery_hash);
    }
    if (!verified) {
      return json({ error: "current password or recovery code is incorrect" }, 401);
    }
  }

  const newHash = await hashPassword(newPassword);
  const now = Date.now();
  await env.DB.prepare(
    `UPDATE accounts SET password_hash = ?1, password_updated_ms = ?2, updated_at_ms = ?2 WHERE account_id = ?3`
  ).bind(newHash, now, auth.accountId).run();

  if (b.revokeOtherDevices) {
    await env.DB.prepare(
      `DELETE FROM account_tokens WHERE account_id = ?1 AND token_hash != ?2`
    ).bind(auth.accountId, auth.tokenHash).run();
  }

  return json({ ok: true, hasPassword: true });
}

export async function handleAccountRotateRecovery(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const recoveryCode = generateRecoveryCode();
  const recoveryHash = await sha256Hex(cleanCodeForHash(recoveryCode));
  await env.DB.prepare(
    `UPDATE accounts SET recovery_hash = ?1, updated_at_ms = ?2 WHERE account_id = ?3`
  ).bind(recoveryHash, Date.now(), auth.accountId).run();

  return json({ ok: true, recoveryCode });
}

export async function handleAccountLogout(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const parsed = await parseBody(request, MAX_BODY_SMALL).catch(() => ({ data: {} }));
  const allDevices = Boolean(parsed?.data?.allDevices);
  if (allDevices) {
    await env.DB.prepare(`DELETE FROM account_tokens WHERE account_id = ?1`).bind(auth.accountId).run();
  } else {
    await env.DB.prepare(`DELETE FROM account_tokens WHERE token_hash = ?1`).bind(auth.tokenHash).run();
  }
  return json({ ok: true, allDevices });
}

export async function handleAccountRevokeDevice(tokenPrefix, request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const prefix = String(tokenPrefix || "").trim();
  if (!/^[0-9a-f]{8,64}$/i.test(prefix)) {
    return json({ error: "invalid device id" }, 400);
  }
  const res = await env.DB.prepare(
    `DELETE FROM account_tokens WHERE account_id = ?1 AND token_hash LIKE ?2`
  ).bind(auth.accountId, `${prefix}%`).run();
  return json({ ok: true, revoked: Number(res?.meta?.changes) || 0 });
}

// ---------------- Quick Login (6-digit code across devices) ----------------

export async function handleAccountQuickLoginStart(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const code = randomDigits(6);
  const codeHash = await sha256Hex(code);
  const now = Date.now();
  const expiresAtMs = now + QUICK_LOGIN_TTL_MS;

  await env.DB.prepare(
    `DELETE FROM account_quick_logins WHERE account_id = ?1 OR expires_ms < ?2`
  ).bind(auth.accountId, now).run();
  await env.DB.prepare(
    `INSERT INTO account_quick_logins (code_hash, account_id, created_ms, expires_ms, consumed)
     VALUES (?1, ?2, ?3, ?4, 0)`
  ).bind(codeHash, auth.accountId, now, expiresAtMs).run();

  return json({ ok: true, code, expiresAtMs });
}

export async function handleAccountQuickLoginClaim(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_qlogin:${ip}`, 10, 15 * MINUTE_MS);
  if (!allowed) return json({ error: "too many attempts, try again later" }, 429);

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const code = String(body.code || "").replace(/\D/g, "");
  const deviceId = field(body.deviceId, 80);
  if (code.length !== 6 || !deviceId) {
    return json({ error: "valid 6-digit code and deviceId required" }, 400);
  }

  const codeHash = await sha256Hex(code);
  const now = Date.now();
  const row = await env.DB.prepare(
    `SELECT code_hash, account_id, expires_ms, consumed FROM account_quick_logins WHERE code_hash = ?1 LIMIT 1`
  ).bind(codeHash).first();
  if (!row || row.consumed || Number(row.expires_ms) < now) {
    return json({ error: "invalid or expired code" }, 404);
  }

  const claim = await env.DB.prepare(
    `UPDATE account_quick_logins SET consumed = 1 WHERE code_hash = ?1 AND consumed = 0 AND expires_ms >= ?2`
  ).bind(codeHash, now).run();
  if ((claim?.meta?.changes || 0) === 0) {
    return json({ error: "code already used" }, 409);
  }

  const account = await env.DB.prepare(`SELECT * FROM accounts WHERE account_id = ?1 LIMIT 1`).bind(row.account_id).first();
  if (!account) return json({ error: "account not found" }, 404);

  const { authToken } = await issueDeviceToken(
    env.DB,
    account.account_id,
    deviceId,
    field(body.deviceName, 48) || account.display_name || "Device",
    field(body.platform, 24) || "android",
    now
  );

  return json(buildSessionPayload(account, authToken));
}

// ---------------- Manual Admin Password Reset Flow ----------------

export async function handleAccountResetRequest(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_reset_req:${ip}`, 5, HOUR_MS);
  if (!allowed) return json({ error: "too many reset requests, try again later" }, 429);

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const identifierInput = field(b.identifier || b.username || b.email || "", 120);
  if (!identifierInput) return json({ error: "username or email required" }, 400);

  const normIdent = identifierInput.replace(/^@/, "").toLowerCase();
  const contact = field(b.contact || "", 120);
  const note = sanitizeMultiline(b.note || "", 500);
  const installHash = b.installId ? await hashInstallId(b.installId) : "";

  const account = await env.DB.prepare(
    `SELECT account_id, username, display_name, email FROM accounts
     WHERE (username != '' AND username = ?1)
        OR (email != '' AND LOWER(email) = ?1)
     LIMIT 1`
  ).bind(normIdent).first();

  const now = Date.now();
  const res = await env.DB.prepare(
    `INSERT INTO account_reset_requests (
       account_id, username, identifier_input, install_hash, contact, note, status, created_ms
     ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, 'pending', ?7)`
  ).bind(
    account?.account_id || "",
    account?.username || "",
    identifierInput,
    installHash,
    contact,
    note,
    now
  ).run();

  const requestId = Number(res?.meta?.last_row_id || now);
  const tgLines = [
    `🔑 Password Reset Request (#${requestId})`,
    `Input: ${identifierInput}`,
    account ? `Matched: @${account.username || account.account_id} (${account.display_name || "No name"})` : "Matched: NONE",
    installHash ? `Anon Handle: ${formatAnonHandle(installHash)}` : "",
    contact ? `Contact: ${contact}` : "",
    note ? `Note: ${note.slice(0, 300)}` : ""
  ].filter(Boolean).join("\n");
  await notify(env, env.DB, "account_reset", tgLines);

  // Return ok uniformly so callers cannot trivially enumerate accounts
  return json({ ok: true, requestId });
}

export async function handleAccountResetComplete(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const ip = clientIp(request);
  const allowed = await checkRateLimitD1(env.DB, `acct_reset_done:${ip}`, 10, 15 * MINUTE_MS);
  if (!allowed) return json({ error: "too many attempts, try again later" }, 429);

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const deviceId = field(b.deviceId, 80);
  const normIdent = String(b.identifier || b.username || b.email || "").trim().replace(/^@/, "").toLowerCase();
  const cleanReset = cleanCodeForHash(b.resetCode);
  const newPassword = String(b.newPassword || "");

  if (!deviceId || !normIdent || cleanReset.length < 6) {
    return json({ error: "identifier, reset code, and deviceId required" }, 400);
  }
  if (newPassword.length < 6 || newPassword.length > 128) {
    return json({ error: "password must be at least 6 characters" }, 400);
  }

  const account = await env.DB.prepare(
    `SELECT * FROM accounts
     WHERE (username != '' AND username = ?1)
        OR (email != '' AND LOWER(email) = ?1)
     LIMIT 1`
  ).bind(normIdent).first();
  if (!account) return json({ error: "invalid reset code" }, 404);

  const resetCodeHash = await sha256Hex(cleanReset);
  const now = Date.now();
  const reqRow = await env.DB.prepare(
    `SELECT id, reset_code_expires_ms FROM account_reset_requests
     WHERE account_id = ?1 AND status = 'approved' AND reset_code_hash = ?2
     ORDER BY resolved_ms DESC LIMIT 1`
  ).bind(account.account_id, resetCodeHash).first();
  if (!reqRow || Number(reqRow.reset_code_expires_ms) < now) {
    return json({ error: "invalid or expired reset code" }, 404);
  }

  const passwordHash = await hashPassword(newPassword);
  await env.DB.batch([
    env.DB.prepare(
      `UPDATE accounts SET password_hash = ?1, password_updated_ms = ?2, updated_at_ms = ?2 WHERE account_id = ?3`
    ).bind(passwordHash, now, account.account_id),
    env.DB.prepare(
      `UPDATE account_reset_requests SET status = 'completed', reset_code_hash = '', resolved_ms = ?1 WHERE id = ?2`
    ).bind(now, reqRow.id)
  ]);

  const { authToken } = await issueDeviceToken(
    env.DB,
    account.account_id,
    deviceId,
    field(b.deviceName, 48) || account.display_name || "Device",
    field(b.platform, 24) || "android",
    now
  );

  const refreshed = await env.DB.prepare(`SELECT * FROM accounts WHERE account_id = ?1 LIMIT 1`).bind(account.account_id).first();
  return json(buildSessionPayload(refreshed, authToken));
}

// ---------------- Account Deletion ----------------

export async function handleAccountDelete(request, env) {
  const auth = await authenticateAccountRequest(request, env);
  if (auth.error) return auth.error;

  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  if (String(b.confirmText || "").trim().toUpperCase() !== "DELETE") {
    return json({ error: "type DELETE to confirm" }, 400);
  }

  const acc = auth.account;
  let verified = false;
  if (b.password && acc.password_hash) {
    verified = await verifyPassword(String(b.password), acc.password_hash);
  }
  if (!verified && b.recoveryCode) {
    const recHash = await sha256Hex(cleanCodeForHash(b.recoveryCode));
    verified = timingSafeEqual(recHash, acc.recovery_hash);
  }
  if (!verified && (acc.password_hash || b.password !== undefined || b.recoveryCode !== undefined)) {
    return json({ error: "verification failed" }, 401);
  }

  const id = auth.accountId;
  await env.DB.batch([
    env.DB.prepare(`DELETE FROM account_tokens WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_playlists WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_favorites WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_play_events WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_track_tags WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_sync_state WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_sync_entities WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_sync_tombstones WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_quick_logins WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM account_reset_requests WHERE account_id = ?1`).bind(id),
    env.DB.prepare(`DELETE FROM accounts WHERE account_id = ?1`).bind(id)
  ]);

  return json({ ok: true, deleted: true });
}

export { RESET_CODE_TTL_MS, cleanCodeForHash, formatAccountPublic };
