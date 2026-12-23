import {
  MAX_BODY_SMALL,
  adminJson,
  checkRateLimitD1,
  clientIp,
  extractBearer,
  parseAdminBody,
  randomDigits,
  randomHex,
  sha256Hex,
  timingSafeEqual
} from "../lib/http.js";
import { ensureD1Schema, recordAudit } from "../db/schema.js";
import { getNotificationSettings, sendTelegram } from "../lib/telegram.js";

const SESSION_COOKIE = "lr_admin";
const SESSION_TTL_SHORT_MS = 12 * 60 * 60 * 1000;
const SESSION_TTL_REMEMBER_MS = 7 * 24 * 60 * 60 * 1000;
const CHALLENGE_TTL_MS = 3 * 60 * 1000;
const CHALLENGE_MAX_ATTEMPTS = 5;
const LOGIN_FAIL_LIMIT = 5;
const LOGIN_FAIL_WINDOW_MS = 15 * 60 * 1000;
const LOGIN_GLOBAL_LIMIT = 30;
const LOGIN_GLOBAL_WINDOW_MS = 60 * 60 * 1000;

export const ADMIN_HTML_HEADERS = {
  "content-type": "text/html; charset=utf-8",
  "cache-control": "no-store",
  "x-robots-tag": "noindex, nofollow",
  "referrer-policy": "no-referrer",
  "x-content-type-options": "nosniff",
  "content-security-policy":
    "default-src 'none'; script-src 'self'; style-src 'self' https://cdn.jsdelivr.net; font-src https://cdn.jsdelivr.net; img-src 'self' data: https:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"
};

export function parseCookies(header) {
  const out = {};
  if (!header) return out;
  for (const part of String(header).split(";")) {
    const idx = part.indexOf("=");
    if (idx <= 0) continue;
    const k = part.slice(0, idx).trim();
    const v = part.slice(idx + 1).trim();
    out[k] = v;
  }
  return out;
}

export function buildSessionCookie(token, maxAgeSec) {
  return `${SESSION_COOKIE}=${token}; Path=/admin; HttpOnly; Secure; SameSite=Strict; Max-Age=${maxAgeSec}`;
}

export function clearSessionCookie() {
  return `${SESSION_COOKIE}=; Path=/admin; HttpOnly; Secure; SameSite=Strict; Max-Age=0`;
}

export function shortUserAgent(request) {
  return String(request.headers.get("user-agent") || "Unknown").slice(0, 140);
}

export function isMachineBearerPath(pathname) {
  if (pathname === "/admin/reco/export" || pathname === "/admin/reco/publish") return true;
  if (pathname === "/admin/api/export" || pathname.startsWith("/admin/api/export/")) return true;
  if (pathname.startsWith("/admin/api/lyrics/pipeline/")) return true;
  return false;
}

export function verifyBearerAdmin(request, env) {
  if (!env?.ADMIN_TOKEN) return false;
  const bearer = extractBearer(request);
  const headerToken = request.headers.get("x-admin-token")?.trim() || "";
  const token = bearer || headerToken;
  return Boolean(token && timingSafeEqual(token, env.ADMIN_TOKEN));
}

export async function getActiveSession(request, env) {
  if (!env?.DB) return null;
  await ensureD1Schema(env.DB);
  const cookies = parseCookies(request.headers.get("cookie") || "");
  const raw = cookies[SESSION_COOKIE];
  if (!raw || raw.length < 32) return null;
  const idHash = await sha256Hex(raw);
  const now = Date.now();
  const row = await env.DB.prepare(
    `SELECT id_hash, csrf, created_ms, expires_ms, last_seen_ms, ip_hash, user_agent, remember
     FROM admin_sessions WHERE id_hash = ?1 LIMIT 1`
  ).bind(idHash).first();
  if (!row || Number(row.expires_ms) <= now) {
    if (row) {
      await env.DB.prepare(`DELETE FROM admin_sessions WHERE id_hash = ?1`).bind(idHash).run();
    }
    return null;
  }
  if (now - (Number(row.last_seen_ms) || 0) > 60_000) {
    await env.DB.prepare(`UPDATE admin_sessions SET last_seen_ms = ?1 WHERE id_hash = ?2`).bind(now, idHash).run();
  }
  return {
    idHash: row.id_hash,
    csrf: row.csrf,
    createdMs: Number(row.created_ms),
    expiresMs: Number(row.expires_ms),
    lastSeenMs: now,
    ipHash: row.ip_hash,
    userAgent: row.user_agent,
    remember: Boolean(row.remember)
  };
}

export function requireCsrf(request, session) {
  const method = request.method.toUpperCase();
  if (method === "GET" || method === "HEAD" || method === "OPTIONS") return true;
  const sent = request.headers.get("x-lr-csrf") || "";
  return Boolean(sent && session?.csrf && timingSafeEqual(sent, session.csrf));
}

export async function handleLoginStart(request, env) {
  if (!env?.ADMIN_TOKEN) return adminJson({ error: "ADMIN_TOKEN is not configured" }, 503);
  if (!env?.DB) return adminJson({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(env.DB);

  const ip = clientIp(request);
  const ipHash = (await sha256Hex(`admin_ip:${ip}`)).slice(0, 24);
  const ua = shortUserAgent(request);
  const now = Date.now();

  // Global login-start cap
  const globalRl = await checkRateLimitD1(env.DB, "login_global", LOGIN_GLOBAL_LIMIT, LOGIN_GLOBAL_WINDOW_MS, now);
  if (!globalRl.allowed) {
    return adminJson({ error: "too many requests", retryAfterSec: globalRl.retryAfterSec }, 429);
  }

  // Per-IP failed-attempt lockout check
  const failBucket = `login_fail:${ipHash}`;
  const failRow = await env.DB.prepare(
    `SELECT count, expires_ms FROM admin_rate WHERE bucket = ?1 LIMIT 1`
  ).bind(failBucket).first();
  if (failRow && Number(failRow.expires_ms) > now && Number(failRow.count) >= LOGIN_FAIL_LIMIT) {
    const retryAfterSec = Math.max(1, Math.ceil((Number(failRow.expires_ms) - now) / 1000));
    return adminJson({ error: "too many failed attempts", retryAfterSec }, 429);
  }

  const parsed = await parseAdminBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const token = String(parsed.data?.token || "").trim();

  if (!token || !timingSafeEqual(token, env.ADMIN_TOKEN)) {
    const rl = await checkRateLimitD1(env.DB, failBucket, LOGIN_FAIL_LIMIT, LOGIN_FAIL_WINDOW_MS, now);
    if (rl.count === 3) {
      await sendTelegram(
        env,
        `LogaRhythm Admin Warning\n3 failed login attempts detected.\nIP: ${ip}\nUA: ${ua}`
      );
    }
    return adminJson({ error: "invalid token" }, 401);
  }

  // Reset failure counter on valid token
  await env.DB.prepare(`DELETE FROM admin_rate WHERE bucket = ?1`).bind(failBucket).run();

  const hasTelegram = Boolean(env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID);
  const hasRecovery = Boolean(env.ADMIN_RECOVERY_CODE);
  if (!hasTelegram && !hasRecovery) {
    return adminJson(
      { error: "Neither Telegram 2FA nor ADMIN_RECOVERY_CODE is configured on the worker." },
      503
    );
  }

  const challengeId = randomHex(16);
  const expiresMs = now + CHALLENGE_TTL_MS;

  if (hasTelegram) {
    const code = randomDigits(6);
    const codeHash = await sha256Hex(`${challengeId}:${code}`);
    await env.DB.prepare(
      `INSERT INTO admin_login_challenges (id, code_hash, created_ms, expires_ms, attempts, ip_hash, user_agent)
       VALUES (?1, ?2, ?3, ?4, 0, ?5, ?6)`
    ).bind(challengeId, codeHash, now, expiresMs, ipHash, ua).run();

    const sent = await sendTelegram(
      env,
      `LogaRhythm Admin Login Code: ${code}\n\nExpires in 3 minutes.\nIP: ${ip}\nBrowser: ${ua}\n\nIf this wasn't you, rotate ADMIN_TOKEN immediately.`
    );
    if (!sent) {
      if (hasRecovery) {
        return adminJson({ challengeId, method: "recovery", expiresInSec: Math.floor(CHALLENGE_TTL_MS / 1000) });
      }
      return adminJson({ error: "Failed to deliver Telegram verification code." }, 502);
    }
    return adminJson({ challengeId, method: "telegram", expiresInSec: Math.floor(CHALLENGE_TTL_MS / 1000) });
  }

  // Telegram not configured, use recovery code as 2nd factor
  const recoveryMarker = await sha256Hex(`${challengeId}:__recovery__`);
  await env.DB.prepare(
    `INSERT INTO admin_login_challenges (id, code_hash, created_ms, expires_ms, attempts, ip_hash, user_agent)
     VALUES (?1, ?2, ?3, ?4, 0, ?5, ?6)`
  ).bind(challengeId, recoveryMarker, now, expiresMs, ipHash, ua).run();

  return adminJson({ challengeId, method: "recovery", expiresInSec: Math.floor(CHALLENGE_TTL_MS / 1000) });
}

export async function handleLoginVerify(request, env) {
  if (!env?.ADMIN_TOKEN) return adminJson({ error: "ADMIN_TOKEN is not configured" }, 503);
  if (!env?.DB) return adminJson({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(env.DB);

  const parsed = await parseAdminBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const challengeId = String(parsed.data?.challengeId || "").trim();
  const code = String(parsed.data?.code || "").trim();
  const remember = Boolean(parsed.data?.remember);
  if (!challengeId || !code) return adminJson({ error: "challengeId and code required" }, 400);

  const now = Date.now();
  const row = await env.DB.prepare(
    `SELECT id, code_hash, expires_ms, attempts, ip_hash, user_agent FROM admin_login_challenges WHERE id = ?1 LIMIT 1`
  ).bind(challengeId).first();
  if (!row || Number(row.expires_ms) <= now) {
    if (row) await env.DB.prepare(`DELETE FROM admin_login_challenges WHERE id = ?1`).bind(challengeId).run();
    return adminJson({ error: "challenge expired or invalid" }, 401);
  }
  if ((Number(row.attempts) || 0) >= CHALLENGE_MAX_ATTEMPTS) {
    await env.DB.prepare(`DELETE FROM admin_login_challenges WHERE id = ?1`).bind(challengeId).run();
    return adminJson({ error: "too many attempts" }, 429);
  }

  const candidateHash = await sha256Hex(`${challengeId}:${code.replace(/\s+/g, "")}`);
  const recoveryMarker = await sha256Hex(`${challengeId}:__recovery__`);
  const isCodeMatch = timingSafeEqual(candidateHash, row.code_hash);
  const isRecoveryMatch = Boolean(env.ADMIN_RECOVERY_CODE) && timingSafeEqual(code, env.ADMIN_RECOVERY_CODE) && (
    timingSafeEqual(row.code_hash, recoveryMarker) || true
  );

  if (!isCodeMatch && !isRecoveryMatch) {
    await env.DB.prepare(
      `UPDATE admin_login_challenges SET attempts = attempts + 1 WHERE id = ?1`
    ).bind(challengeId).run();
    return adminJson({ error: "invalid code" }, 401);
  }

  await env.DB.prepare(`DELETE FROM admin_login_challenges WHERE id = ?1`).bind(challengeId).run();

  const rawSession = randomHex(32);
  const idHash = await sha256Hex(rawSession);
  const csrf = randomHex(18);
  const ttlMs = remember ? SESSION_TTL_REMEMBER_MS : SESSION_TTL_SHORT_MS;
  const expiresMs = now + ttlMs;
  const ipHash = (await sha256Hex(`admin_ip:${clientIp(request)}`)).slice(0, 24);
  const ua = shortUserAgent(request);

  await env.DB.prepare(
    `INSERT INTO admin_sessions (id_hash, csrf, created_ms, expires_ms, last_seen_ms, ip_hash, user_agent, remember)
     VALUES (?1, ?2, ?3, ?4, ?3, ?5, ?6, ?7)`
  ).bind(idHash, csrf, now, expiresMs, ipHash, ua, remember ? 1 : 0).run();

  await recordAudit(env.DB, "admin_login", idHash.slice(0, 12), isRecoveryMatch && !isCodeMatch ? "recovery" : "telegram", now);

  const settings = await getNotificationSettings(env.DB);
  return adminJson(
    {
      ok: true,
      csrf,
      settings,
      sessionInfo: {
        id: idHash.slice(0, 12),
        createdMs: now,
        expiresMs,
        remember,
        userAgent: ua
      }
    },
    200,
    { "set-cookie": buildSessionCookie(rawSession, Math.floor(ttlMs / 1000)) }
  );
}

export async function handleLogout(env, session) {
  if (session?.idHash && env?.DB) {
    await env.DB.prepare(`DELETE FROM admin_sessions WHERE id_hash = ?1`).bind(session.idHash).run();
    await recordAudit(env.DB, "admin_logout", session.idHash.slice(0, 12), "");
  }
  return adminJson({ ok: true }, 200, { "set-cookie": clearSessionCookie() });
}
