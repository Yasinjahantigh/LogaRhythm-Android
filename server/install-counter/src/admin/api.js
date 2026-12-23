import {
  DAY_MS,
  MAX_BODY_LYRICS,
  MAX_LYRICS_CHARS,
  adminJson,
  field,
  parseAdminBody,
  sanitizeMultiline,
  sha256Hex
} from "../lib/http.js";
import { ensureD1Schema, recordAudit } from "../db/schema.js";
import {
  DEFAULT_NOTIFICATION_SETTINGS,
  getNotificationSettings,
  getSetting,
  sendTelegram,
  setSetting
} from "../lib/telegram.js";
import { currentCalendarYear, weekToCalendarPeriod } from "../lib/jalali.js";
import { computeStats } from "../installs.js";
import { computeCrashFingerprint } from "../diagnostics.js";
import {
  computeLyricsRadar,
  deleteLyricsKvCache,
  hasLrcTimestamps,
  insertLyricsSubmission,
  normalizeLyricsTrackKey,
  splitTrackLabel,
  upsertLiveLyric
} from "../lyrics.js";
import { computeCommunityWrapped } from "../listening.js";
import { formatAnonHandle, parsePollOptions, parseTopTracks, safeCtaUrl } from "../inbox.js";
import { RESET_CODE_TTL_MS, cleanCodeForHash, generateResetCode, safeAvatarColor } from "../accounts.js";
import {
  handleGetLyricsAiConfig,
  handleLyricsAiAutoTrack,
  handleLyricsAiGenerate,
  handleSaveLyricsAiConfig,
  handleSearchLrclib,
  handleSearchLyricsAiAudio
} from "../lyrics_ai.js";
import {
  getActiveSession,
  handleLoginStart,
  handleLoginVerify,
  handleLogout,
  isMachineBearerPath,
  requireCsrf,
  verifyBearerAdmin
} from "./auth.js";
import { EXPORT_TABLES, handleExportData, handleExportTables } from "./backup.js";

function parsePagination(url) {
  const limit = Math.min(200, Math.max(1, Math.trunc(Number(url.searchParams.get("limit") || 40))));
  const offset = Math.max(0, Math.trunc(Number(url.searchParams.get("offset") || 0)));
  const q = field(url.searchParams.get("q") || "", 120);
  const status = field(url.searchParams.get("status") || "", 32);
  return { limit, offset, q, status };
}

export async function handleAdminApi(url, request, env) {
  const path = url.pathname;
  const method = request.method.toUpperCase();

  // Public auth step endpoints (no session yet)
  if (path === "/admin/api/login/start" && method === "POST") {
    return handleLoginStart(request, env);
  }
  if (path === "/admin/api/login/verify" && method === "POST") {
    return handleLoginVerify(request, env);
  }

  // Machine Bearer endpoints (whitelisted only)
  const isMachine = isMachineBearerPath(path);
  if (isMachine && verifyBearerAdmin(request, env)) {
    if (!env.DB) return adminJson({ error: "D1 database (DB) is not bound" }, 503);
    await ensureD1Schema(env.DB);
    return routeAuthenticated(url, request, env, null, true);
  }

  // All other /admin/api/* routes require a valid session cookie
  const session = await getActiveSession(request, env);
  if (!session) {
    return adminJson({ error: "unauthorized" }, 401);
  }
  if (!requireCsrf(request, session)) {
    return adminJson({ error: "invalid csrf token" }, 403);
  }
  return routeAuthenticated(url, request, env, session, false);
}

async function routeAuthenticated(url, request, env, session, isMachine) {
  const path = url.pathname;
  const method = request.method.toUpperCase();
  const db = env.DB;

  if (!db) return adminJson({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(db);

  // Export endpoints (both session and machine Bearer)
  if (path === "/admin/api/export/tables" && method === "GET") {
    return handleExportTables(env);
  }
  if (path === "/admin/api/export" && method === "GET") {
    return handleExportData(url, env);
  }

  // Pipeline machine endpoints (also accessible from admin session)
  if (path === "/admin/api/lyrics/pipeline/queue" && method === "GET") {
    const [radar, reqRes] = await Promise.all([
      computeLyricsRadar(db, 100),
      db.prepare(
        `SELECT track_key, title, artist, album, duration_ms, request_count, first_requested_ms, last_requested_ms
         FROM lyrics_requests WHERE status = 'open' ORDER BY request_count DESC, last_requested_ms DESC LIMIT 100`
      ).all()
    ]);
    return adminJson({ radar, openRequests: reqRes?.results || [] });
  }
  if (path === "/admin/api/lyrics/pipeline/submit" && method === "POST") {
    const parsed = await parseAdminBody(request, MAX_BODY_LYRICS);
    if (parsed.error) return parsed.error;
    const b = parsed.data || {};
    const title = field(b.title, 120);
    const lrcContent = typeof b.lrcContent === "string" ? b.lrcContent.trim() : "";
    if (!title || lrcContent.length < 16 || lrcContent.length > MAX_LYRICS_CHARS) {
      return adminJson({ error: "invalid title or lyrics" }, 400);
    }
    const res = await insertLyricsSubmission(env, {
      title,
      artist: field(b.artist, 120),
      album: field(b.album, 120),
      durationMs: Math.max(0, Number(b.durationMs) || 0),
      lrcContent,
      source: "auto_pipeline",
      submitterHash: "auto_pipeline",
      allowAutoApprove: false
    });
    if (res.error) return adminJson({ error: res.error }, res.status || 400);
    return adminJson(res);
  }

  // Block machine Bearer from everything else
  if (isMachine) return adminJson({ error: "forbidden for bearer token" }, 403);

  // Session info & logout
  if (path === "/admin/api/me" && method === "GET") {
    const settings = await getNotificationSettings(db);
    return adminJson({
      csrf: session.csrf,
      settings,
      telegramConfigured: Boolean(env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID),
      recoveryConfigured: Boolean(env.ADMIN_RECOVERY_CODE),
      sessionInfo: {
        id: session.idHash.slice(0, 12),
        createdMs: session.createdMs,
        expiresMs: session.expiresMs,
        remember: session.remember,
        userAgent: session.userAgent
      }
    });
  }
  if (path === "/admin/api/logout" && method === "POST") {
    return handleLogout(env, session);
  }

  // Active sessions management
  if (path === "/admin/api/sessions" && method === "GET") {
    const rows = await db.prepare(
      `SELECT id_hash, created_ms, expires_ms, last_seen_ms, ip_hash, user_agent, remember
       FROM admin_sessions WHERE expires_ms > ?1 ORDER BY last_seen_ms DESC`
    ).bind(Date.now()).all();
    return adminJson({
      items: (rows?.results || []).map((r) => ({
        id: r.id_hash.slice(0, 12),
        current: r.id_hash === session.idHash,
        createdMs: Number(r.created_ms),
        expiresMs: Number(r.expires_ms),
        lastSeenMs: Number(r.last_seen_ms),
        ipHash: r.ip_hash,
        userAgent: r.user_agent,
        remember: Boolean(r.remember)
      }))
    });
  }
  if (path.startsWith("/admin/api/sessions/") && method === "DELETE") {
    const target = decodeURIComponent(path.slice("/admin/api/sessions/".length));
    if (target === "all") {
      await db.prepare(`DELETE FROM admin_sessions`).run();
      await recordAudit(db, "sessions_revoke_all", "all", "");
      return adminJson({ ok: true, revokedAll: true });
    }
    if (!/^[0-9a-f]{8,64}$/i.test(target)) return adminJson({ error: "invalid session id" }, 400);
    await db.prepare(`DELETE FROM admin_sessions WHERE id_hash LIKE ?1`).bind(`${target}%`).run();
    await recordAudit(db, "session_revoke", target, "");
    return adminJson({ ok: true });
  }

  // Overview
  if (path === "/admin/api/overview" && method === "GET") {
    return handleOverview(env);
  }

  // Crashes
  if (path === "/admin/api/crashes" && method === "GET") {
    return handleListCrashes(url, db);
  }
  if (path === "/admin/api/crashes/bulk-delete" && method === "POST") {
    return handleBulkDeleteCrashes(request, db);
  }
  if (path.startsWith("/admin/api/crashes/")) {
    const fp = decodeURIComponent(path.slice("/admin/api/crashes/".length));
    if (method === "GET") return handleGetCrash(fp, db);
    if (method === "PATCH") return handlePatchCrash(fp, request, db);
    if (method === "DELETE") return handleDeleteCrash(fp, db);
  }

  // Reports & Suggestions
  if (path === "/admin/api/reports" && method === "GET") {
    return handleListReports(url, db);
  }
  if (path === "/admin/api/reports/bulk-delete" && method === "POST") {
    return handleBulkDeleteReports(request, db);
  }
  if (path.startsWith("/admin/api/reports/")) {
    const id = Number(path.slice("/admin/api/reports/".length));
    if (!Number.isInteger(id) || id <= 0) return adminJson({ error: "invalid report id" }, 400);
    if (method === "GET") return handleGetReport(id, db);
    if (method === "PATCH") return handlePatchReport(id, request, db);
    if (method === "DELETE") return handleDeleteReport(id, db);
  }

  // Worker errors
  if (path === "/admin/api/worker-errors" && method === "GET") {
    const { limit, offset } = parsePagination(url);
    const [itemsRes, countRow] = await Promise.all([
      db.prepare(
        `SELECT id, created_ms, route, method, status, message, stack
         FROM worker_errors ORDER BY created_ms DESC LIMIT ?1 OFFSET ?2`
      ).bind(limit, offset).all(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM worker_errors`).first()
    ]);
    return adminJson({ items: itemsRes?.results || [], total: Number(countRow?.cnt) || 0 });
  }
  if (path === "/admin/api/worker-errors" && method === "DELETE") {
    const res = await db.prepare(`DELETE FROM worker_errors`).run();
    await recordAudit(db, "worker_errors_clear", "all", `deleted=${res?.meta?.changes || 0}`);
    return adminJson({ ok: true, deleted: Number(res?.meta?.changes) || 0 });
  }

  // Lyrics studio
  if (path === "/admin/api/lyrics/submissions" && method === "GET") {
    return handleListSubmissions(url, db);
  }
  if (path.startsWith("/admin/api/lyrics/submissions/")) {
    const rest = path.slice("/admin/api/lyrics/submissions/".length);
    const approveMatch = /^(\d+)\/approve$/.exec(rest);
    const rejectMatch = /^(\d+)\/reject$/.exec(rest);
    if (approveMatch && method === "POST") {
      return handleApproveSubmission(Number(approveMatch[1]), request, env);
    }
    if (rejectMatch && method === "POST") {
      return handleRejectSubmission(Number(rejectMatch[1]), request, db);
    }
    const id = Number(rest);
    if (Number.isInteger(id) && id > 0 && method === "GET") {
      return handleGetSubmission(id, db);
    }
  }

  if (path === "/admin/api/lyrics/library" && method === "GET") {
    return handleListLibrary(url, db);
  }
  if (path === "/admin/api/lyrics/library" && method === "POST") {
    return handleCreateLibraryLyric(request, env);
  }
  if (path.startsWith("/admin/api/lyrics/library/")) {
    const key = decodeURIComponent(path.slice("/admin/api/lyrics/library/".length));
    if (method === "GET") return handleGetLibraryLyric(key, db);
    if (method === "PUT") return handleUpdateLibraryLyric(key, request, env);
    if (method === "DELETE") return handleDeleteLibraryLyric(key, env);
  }

  if (path === "/admin/api/lyrics/requests" && method === "GET") {
    return handleListRequests(url, db);
  }
  if (path.startsWith("/admin/api/lyrics/requests/") && method === "PATCH") {
    const key = decodeURIComponent(path.slice("/admin/api/lyrics/requests/".length));
    return handlePatchRequest(key, request, db);
  }
  if (path === "/admin/api/lyrics/radar" && method === "GET") {
    const limit = Math.min(200, Math.max(1, Math.trunc(Number(url.searchParams.get("limit") || 100))));
    const items = await computeLyricsRadar(db, limit);
    return adminJson({ items });
  }
  if (path === "/admin/api/lyrics/ai/config" && method === "GET") {
    return handleGetLyricsAiConfig(db);
  }
  if (path === "/admin/api/lyrics/ai/config" && method === "PUT") {
    return handleSaveLyricsAiConfig(request, db);
  }
  if (path === "/admin/api/lyrics/ai/search" && method === "GET") {
    return handleSearchLyricsAiAudio(url);
  }
  if (path === "/admin/api/lyrics/ai/lrclib" && method === "GET") {
    return handleSearchLrclib(url);
  }
  if (path === "/admin/api/lyrics/ai/generate" && method === "POST") {
    return handleLyricsAiGenerate(request, db);
  }
  if (path === "/admin/api/lyrics/ai/auto-track" && method === "POST") {
    return handleLyricsAiAutoTrack(request, env);
  }

  // Listening & Wrapped
  if (path === "/admin/api/listening" && method === "GET") {
    return handleListeningAdmin(url, db);
  }

  // Broadcasts, Polls & Two-Way Replies
  if (path === "/admin/api/broadcasts" && method === "GET") {
    return handleListBroadcasts(db);
  }
  if (path === "/admin/api/broadcasts" && method === "POST") {
    return handleCreateBroadcast(request, db);
  }
  if (path.startsWith("/admin/api/broadcasts/")) {
    const rest = path.slice("/admin/api/broadcasts/".length);
    const repliesMatch = /^(\d+)\/replies$/.exec(rest);
    if (repliesMatch && method === "GET") {
      return handleGetBroadcastReplies(Number(repliesMatch[1]), url, db);
    }
    const bid = Number(rest);
    if (!Number.isInteger(bid) || bid <= 0) return adminJson({ error: "invalid broadcast id" }, 400);
    if (method === "PATCH") return handlePatchBroadcast(bid, request, db);
    if (method === "DELETE") return handleDeleteBroadcast(bid, db);
  }

  // Two-Way Inbox Replies (admin -> user)
  if (path === "/admin/api/inbox/unread" && method === "GET") {
    return handleUnreadInboxThreads(db);
  }
  if (path === "/admin/api/messages/reply" && method === "POST") {
    return handleAdminReply(request, db);
  }
  if (path === "/admin/api/messages/mark-read" && method === "POST") {
    return handleAdminMarkRead(request, db);
  }

  // Anonymous Users Directory & Timeline
  if (path === "/admin/api/users" && method === "GET") {
    return handleListUsers(url, db);
  }
  if (path.startsWith("/admin/api/users/") && method === "GET") {
    const hash = decodeURIComponent(path.slice("/admin/api/users/".length)).trim();
    if (!/^[0-9a-f]{8,64}$/i.test(hash)) return adminJson({ error: "invalid user hash" }, 400);
    return handleGetUserTimeline(hash, db);
  }

  // Installs
  if (path === "/admin/api/installs" && method === "GET") {
    return handleInstallsAdmin(env);
  }

  // Accounts (aggregate + manual password reset queue; no per-user listening drilldown)
  if (path === "/admin/api/accounts" && method === "GET") {
    return handleAccountsAdmin(db);
  }
  if (path.startsWith("/admin/api/accounts/reset-requests/") && method === "POST") {
    const rest = path.slice("/admin/api/accounts/reset-requests/".length);
    const approveMatch = /^(\d+)\/approve$/.exec(rest);
    const rejectMatch = /^(\d+)\/reject$/.exec(rest);
    if (approveMatch) return handleApproveResetRequest(Number(approveMatch[1]), request, db);
    if (rejectMatch) return handleRejectResetRequest(Number(rejectMatch[1]), db);
  }
  if (path.startsWith("/admin/api/accounts/") && path.endsWith("/reset-code") && method === "POST") {
    const accountId = decodeURIComponent(path.slice("/admin/api/accounts/".length, -"/reset-code".length)).trim();
    if (!accountId) return adminJson({ error: "invalid accountId" }, 400);
    return handleCreateAccountResetCode(accountId, request, db);
  }

  // Recommender stats
  if (path === "/admin/api/reco" && method === "GET") {
    return handleRecoAdmin(db);
  }

  // Settings & Telegram
  if (path === "/admin/api/settings" && method === "GET") {
    const settings = await getNotificationSettings(db);
    return adminJson({
      settings,
      telegramConfigured: Boolean(env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID),
      recoveryConfigured: Boolean(env.ADMIN_RECOVERY_CODE)
    });
  }
  if (path === "/admin/api/settings" && method === "PUT") {
    const parsed = await parseAdminBody(request, 8192);
    if (parsed.error) return parsed.error;
    const b = parsed.data?.settings || parsed.data || {};
    const notif = {};
    for (const k of Object.keys(DEFAULT_NOTIFICATION_SETTINGS)) {
      if (k === "lyrics_auto_approve") continue;
      if (Object.prototype.hasOwnProperty.call(b, k)) {
        notif[k] = Boolean(b[k]);
      }
    }
    const existingNotif = await getSetting(db, "notifications", {});
    await setSetting(db, "notifications", { ...DEFAULT_NOTIFICATION_SETTINGS, ...existingNotif, ...notif });
    if (Object.prototype.hasOwnProperty.call(b, "lyrics_auto_approve")) {
      await setSetting(db, "lyrics_auto_approve", Boolean(b.lyrics_auto_approve));
    }
    const updated = await getNotificationSettings(db);
    await recordAudit(db, "settings_update", "notifications", JSON.stringify(updated));
    return adminJson({ ok: true, settings: updated });
  }
  if (path === "/admin/api/settings/test-telegram" && method === "POST") {
    const sent = await sendTelegram(env, "LogaRhythm Admin: test notification delivered.");
    return adminJson({ ok: sent }, sent ? 200 : 502);
  }

  // Maintenance & Audit
  if (path === "/admin/api/maintenance/import-legacy" && method === "POST") {
    return handleImportLegacy(request, env);
  }
  if (path === "/admin/api/audit" && method === "GET") {
    const { limit, offset } = parsePagination(url);
    const res = await db.prepare(
      `SELECT id, created_ms, action, target, detail FROM admin_audit ORDER BY created_ms DESC LIMIT ?1 OFFSET ?2`
    ).bind(limit, offset).all();
    return adminJson({ items: res?.results || [] });
  }

  return adminJson({ error: "not found" }, 404);
}

async function handleOverview(env) {
  const db = env.DB;
  const now = Date.now();
  const [
    installStats,
    sparkRows,
    openCrashes,
    regressedCrashes,
    newReports,
    newFeedback,
    pendingLyrics,
    openRequests,
    workerErrors24h,
    unreadReplies,
    activeBroadcasts,
    pendingResets,
    lastCronMs,
    lastBackupMs
  ] = await Promise.all([
    computeStats(env),
    db.prepare(
      `SELECT CAST((first_seen_ms) / 86400000 AS INTEGER) AS day, COUNT(*) AS cnt
       FROM installs WHERE first_seen_ms >= ?1 GROUP BY day ORDER BY day ASC`
    ).bind(now - 30 * DAY_MS).all(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM crash_groups WHERE status IN ('new', 'investigating', 'regressed')`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM crash_groups WHERE status = 'regressed'`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM reports WHERE kind = 'report' AND status = 'new'`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM reports WHERE kind = 'feedback' AND status = 'new'`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM lyrics_submissions WHERE status = 'pending'`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM lyrics_requests WHERE status = 'open'`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM worker_errors WHERE created_ms >= ?1`).bind(now - DAY_MS).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM inbox_messages WHERE sender = 'user' AND read_by_admin = 0`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM broadcasts WHERE active = 1`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_reset_requests WHERE status = 'pending'`).first(),
    getSetting(db, "last_cron_ms", 0),
    getSetting(db, "last_backup_ms", 0)
  ]);

  const sparkMap = new Map();
  for (const r of sparkRows?.results || []) {
    sparkMap.set(Number(r.day), Number(r.cnt) || 0);
  }
  const todayDay = Math.floor(now / DAY_MS);
  const sparkline = [];
  for (let i = 29; i >= 0; i--) {
    const d = todayDay - i;
    sparkline.push({ dayMs: d * DAY_MS, count: sparkMap.get(d) || 0 });
  }

  const tableCounts = [];
  for (const t of EXPORT_TABLES) {
    try {
      const r = await db.prepare(`SELECT COUNT(*) AS cnt FROM ${t}`).first();
      tableCounts.push({ name: t, count: Number(r?.cnt) || 0 });
    } catch {
      tableCounts.push({ name: t, count: 0 });
    }
  }

  return adminJson({
    installs: installStats,
    sparkline,
    counts: {
      openCrashes: Number(openCrashes?.cnt) || 0,
      regressedCrashes: Number(regressedCrashes?.cnt) || 0,
      newReports: Number(newReports?.cnt) || 0,
      newFeedback: Number(newFeedback?.cnt) || 0,
      pendingLyrics: Number(pendingLyrics?.cnt) || 0,
      openRequests: Number(openRequests?.cnt) || 0,
      workerErrors24h: Number(workerErrors24h?.cnt) || 0,
      unreadReplies: Number(unreadReplies?.cnt) || 0,
      activeBroadcasts: Number(activeBroadcasts?.cnt) || 0,
      pendingResets: Number(pendingResets?.cnt) || 0
    },
    health: {
      lastCronMs: Number(lastCronMs) || 0,
      lastBackupMs: Number(lastBackupMs) || 0,
      tableCounts,
      totalRows: tableCounts.reduce((a, b) => a + b.count, 0),
      telegramConfigured: Boolean(env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID)
    }
  });
}

async function handleListCrashes(url, db) {
  const { limit, offset, q, status } = parsePagination(url);
  const version = field(url.searchParams.get("version") || "", 24);
  const where = [];
  const binds = [];
  if (status && status !== "all") {
    binds.push(status);
    where.push(`status = ?${binds.length}`);
  }
  if (version) {
    binds.push(version);
    where.push(`(last_version = ?${binds.length} OR first_version = ?${binds.length})`);
  }
  if (q) {
    binds.push(`%${q}%`);
    const p = `?${binds.length}`;
    where.push(`(exception_type LIKE ${p} OR message LIKE ${p} OR top_frame LIKE ${p} OR fingerprint LIKE ${p})`);
  }
  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const [itemsRes, countRow] = await Promise.all([
    db.prepare(
      `SELECT fingerprint, exception_type, message, top_frame, channel, first_version, last_version,
              last_code, count, install_count, first_seen_ms, last_seen_ms, status, note, fixed_at_code
       FROM crash_groups ${whereSql} ORDER BY last_seen_ms DESC LIMIT ?${binds.length + 1} OFFSET ?${binds.length + 2}`
    ).bind(...binds, limit, offset).all(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM crash_groups ${whereSql}`).bind(...binds).first()
  ]);
  return adminJson({ items: itemsRes?.results || [], total: Number(countRow?.cnt) || 0 });
}

async function handleGetCrash(fp, db) {
  const row = await db.prepare(`SELECT * FROM crash_groups WHERE fingerprint = ?1 LIMIT 1`).bind(fp).first();
  if (!row) return adminJson({ error: "not found" }, 404);
  let sample = {};
  try { sample = JSON.parse(row.sample_json || "{}"); } catch { sample = {}; }
  return adminJson({ ...row, sample });
}

async function handlePatchCrash(fp, request, db) {
  const parsed = await parseAdminBody(request, 8192);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const existing = await db.prepare(`SELECT * FROM crash_groups WHERE fingerprint = ?1 LIMIT 1`).bind(fp).first();
  if (!existing) return adminJson({ error: "not found" }, 404);

  const allowed = new Set(["new", "investigating", "fixed", "ignored", "regressed"]);
  const nextStatus = allowed.has(b.status) ? b.status : existing.status;
  const nextNote = typeof b.note === "string" ? sanitizeMultiline(b.note, 2000) : existing.note;
  let fixedAtCode = Number(existing.fixed_at_code) || 0;
  if (nextStatus === "fixed") {
    if (Number.isFinite(Number(b.fixedAtCode)) && Number(b.fixedAtCode) > 0) {
      fixedAtCode = Math.trunc(Number(b.fixedAtCode));
    } else {
      const maxRow = await db.prepare(`SELECT MAX(code) AS maxCode FROM installs`).first();
      fixedAtCode = Math.max(Number(maxRow?.maxCode) || 0, Number(existing.last_code) || 0);
    }
  }
  await db.prepare(
    `UPDATE crash_groups SET status = ?1, note = ?2, fixed_at_code = ?3 WHERE fingerprint = ?4`
  ).bind(nextStatus, nextNote, fixedAtCode, fp).run();
  await recordAudit(db, "crash_update", fp, `status=${nextStatus},fixedAtCode=${fixedAtCode}`);
  return adminJson({ ok: true, status: nextStatus, note: nextNote, fixed_at_code: fixedAtCode });
}

async function handleDeleteCrash(fp, db) {
  await db.batch([
    db.prepare(`DELETE FROM crash_group_installs WHERE fingerprint = ?1`).bind(fp),
    db.prepare(`DELETE FROM crash_groups WHERE fingerprint = ?1`).bind(fp)
  ]);
  await recordAudit(db, "crash_delete", fp, "");
  return adminJson({ ok: true });
}

async function handleBulkDeleteCrashes(request, db) {
  const parsed = await parseAdminBody(request, 4096);
  if (parsed.error) return parsed.error;
  const scope = String(parsed.data?.scope || "");
  let deleted = 0;

  if (scope === "fixed" || scope === "ignored") {
    const fps = await db.prepare(`SELECT fingerprint FROM crash_groups WHERE status = ?1`).bind(scope).all();
    const list = (fps?.results || []).map((r) => r.fingerprint);
    for (const fp of list) {
      await db.prepare(`DELETE FROM crash_group_installs WHERE fingerprint = ?1`).bind(fp).run();
    }
    const r = await db.prepare(`DELETE FROM crash_groups WHERE status = ?1`).bind(scope).run();
    deleted = Number(r?.meta?.changes) || list.length;
  } else if (scope === "older_than_version") {
    const version = field(parsed.data?.version, 24);
    const code = Number(parsed.data?.code);
    if (!version && !Number.isFinite(code)) {
      return adminJson({ error: "version or code required" }, 400);
    }
    const cond = Number.isFinite(code) && code > 0 ? `last_code < ?1` : `last_version = ?1`;
    const val = Number.isFinite(code) && code > 0 ? Math.trunc(code) : version;
    const fps = await db.prepare(`SELECT fingerprint FROM crash_groups WHERE ${cond}`).bind(val).all();
    for (const row of fps?.results || []) {
      await db.prepare(`DELETE FROM crash_group_installs WHERE fingerprint = ?1`).bind(row.fingerprint).run();
    }
    const r = await db.prepare(`DELETE FROM crash_groups WHERE ${cond}`).bind(val).run();
    deleted = Number(r?.meta?.changes) || 0;
  } else if (scope === "all") {
    await db.prepare(`DELETE FROM crash_group_installs`).run();
    const r = await db.prepare(`DELETE FROM crash_groups`).run();
    deleted = Number(r?.meta?.changes) || 0;
  } else {
    return adminJson({ error: "invalid scope" }, 400);
  }

  await recordAudit(db, "crash_bulk_delete", scope, `deleted=${deleted}`);
  return adminJson({ ok: true, deleted });
}

async function handleListReports(url, db) {
  const { limit, offset, q, status } = parsePagination(url);
  const kind = field(url.searchParams.get("kind") || "", 16);
  const where = [];
  const binds = [];
  if (kind === "report" || kind === "feedback") {
    binds.push(kind);
    where.push(`kind = ?${binds.length}`);
  }
  if (status && status !== "all") {
    binds.push(status);
    where.push(`status = ?${binds.length}`);
  }
  if (q) {
    binds.push(`%${q}%`);
    const p = `?${binds.length}`;
    where.push(`(body LIKE ${p} OR category LIKE ${p} OR device LIKE ${p} OR contact LIKE ${p} OR recent_logs LIKE ${p})`);
  }
  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const [itemsRes, countRow] = await Promise.all([
    db.prepare(
      `SELECT id, kind, created_ms, install_hash, version, code, channel, device, android_version,
              category, body, contact, device_snapshot, recent_logs, status, note, updated_ms,
              (SELECT COUNT(*) FROM inbox_messages m WHERE m.thread_type = reports.kind AND m.thread_id = CAST(reports.id AS TEXT)) AS reply_count,
              (SELECT COUNT(*) FROM inbox_messages m WHERE m.thread_type = reports.kind AND m.thread_id = CAST(reports.id AS TEXT) AND m.sender = 'user' AND m.read_by_admin = 0) AS unread_reply_count
       FROM reports ${whereSql} ORDER BY created_ms DESC LIMIT ?${binds.length + 1} OFFSET ?${binds.length + 2}`
    ).bind(...binds, limit, offset).all(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM reports ${whereSql}`).bind(...binds).first()
  ]);
  const items = (itemsRes?.results || []).map((r) => ({
    ...r,
    anonHandle: r.install_hash ? formatAnonHandle(r.install_hash) : "",
    reply_count: Number(r.reply_count) || 0,
    unread_reply_count: Number(r.unread_reply_count) || 0
  }));
  return adminJson({ items, total: Number(countRow?.cnt) || 0 });
}

async function handleGetReport(id, db) {
  const row = await db.prepare(`SELECT * FROM reports WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!row) return adminJson({ error: "not found" }, 404);
  const msgsRes = await db.prepare(
    `SELECT id, sender, body, created_ms, read_by_admin, read_by_user
     FROM inbox_messages
     WHERE thread_type = ?1 AND thread_id = ?2
     ORDER BY created_ms ASC`
  ).bind(row.kind, String(id)).all();
  // Mark user replies in this thread read when admin opens it
  await db.prepare(
    `UPDATE inbox_messages SET read_by_admin = 1
     WHERE thread_type = ?1 AND thread_id = ?2 AND sender = 'user' AND read_by_admin = 0`
  ).bind(row.kind, String(id)).run();
  return adminJson({
    ...row,
    anonHandle: row.install_hash ? formatAnonHandle(row.install_hash) : "",
    messages: (msgsRes?.results || []).map((m) => ({
      id: Number(m.id),
      sender: m.sender,
      body: m.body,
      createdMs: Number(m.created_ms),
      readByAdmin: Boolean(m.read_by_admin),
      readByUser: Boolean(m.read_by_user)
    }))
  });
}

async function handlePatchReport(id, request, db) {
  const parsed = await parseAdminBody(request, 8192);
  if (parsed.error) return parsed.error;
  const existing = await db.prepare(`SELECT * FROM reports WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!existing) return adminJson({ error: "not found" }, 404);
  const allowed = new Set(["new", "investigating", "fixed", "wontfix"]);
  const nextStatus = allowed.has(parsed.data?.status) ? parsed.data.status : existing.status;
  const nextNote = typeof parsed.data?.note === "string" ? sanitizeMultiline(parsed.data.note, 2000) : existing.note;
  await db.prepare(
    `UPDATE reports SET status = ?1, note = ?2, updated_ms = ?3 WHERE id = ?4`
  ).bind(nextStatus, nextNote, Date.now(), id).run();
  await recordAudit(db, "report_update", String(id), `status=${nextStatus}`);
  return adminJson({ ok: true, status: nextStatus, note: nextNote });
}

async function handleDeleteReport(id, db) {
  await db.prepare(`DELETE FROM reports WHERE id = ?1`).bind(id).run();
  await recordAudit(db, "report_delete", String(id), "");
  return adminJson({ ok: true });
}

async function handleBulkDeleteReports(request, db) {
  const parsed = await parseAdminBody(request, 4096);
  if (parsed.error) return parsed.error;
  const scope = String(parsed.data?.scope || "");
  const kind = parsed.data?.kind === "report" || parsed.data?.kind === "feedback" ? parsed.data.kind : "";
  const kindCond = kind ? ` AND kind = '${kind}'` : "";
  let deleted = 0;

  if (scope === "fixed" || scope === "wontfix") {
    const r = await db.prepare(`DELETE FROM reports WHERE status = ?1${kindCond}`).bind(scope).run();
    deleted = Number(r?.meta?.changes) || 0;
  } else if (scope === "all") {
    const sql = kind ? `DELETE FROM reports WHERE kind = '${kind}'` : `DELETE FROM reports`;
    const r = await db.prepare(sql).run();
    deleted = Number(r?.meta?.changes) || 0;
  } else {
    return adminJson({ error: "invalid scope" }, 400);
  }
  await recordAudit(db, "report_bulk_delete", `${kind || "all"}:${scope}`, `deleted=${deleted}`);
  return adminJson({ ok: true, deleted });
}

async function handleListSubmissions(url, db) {
  const { limit, offset, q, status } = parsePagination(url);
  const where = [];
  const binds = [];
  if (status && status !== "all") {
    binds.push(status);
    where.push(`status = ?${binds.length}`);
  } else if (!status) {
    where.push(`status = 'pending'`);
  }
  if (q) {
    binds.push(`%${q}%`);
    const p = `?${binds.length}`;
    where.push(`(title LIKE ${p} OR artist LIKE ${p} OR album LIKE ${p} OR track_key LIKE ${p})`);
  }
  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const [itemsRes, countRow] = await Promise.all([
    db.prepare(
      `SELECT s.*, (SELECT 1 FROM crowdsourced_lyrics c WHERE c.track_key = s.track_key AND c.status = 'live') AS has_live
       FROM lyrics_submissions s ${whereSql}
       ORDER BY s.updated_at_ms DESC LIMIT ?${binds.length + 1} OFFSET ?${binds.length + 2}`
    ).bind(...binds, limit, offset).all(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM lyrics_submissions ${whereSql}`).bind(...binds).first()
  ]);
  return adminJson({ items: itemsRes?.results || [], total: Number(countRow?.cnt) || 0 });
}

async function handleGetSubmission(id, db) {
  const sub = await db.prepare(`SELECT * FROM lyrics_submissions WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!sub) return adminJson({ error: "not found" }, 404);
  const live = await db.prepare(`SELECT * FROM crowdsourced_lyrics WHERE track_key = ?1 LIMIT 1`).bind(sub.track_key).first();
  return adminJson({ submission: sub, live: live || null });
}

async function handleApproveSubmission(id, request, env) {
  const db = env.DB;
  const sub = await db.prepare(`SELECT * FROM lyrics_submissions WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!sub) return adminJson({ error: "not found" }, 404);
  const parsed = await parseAdminBody(request, MAX_BODY_LYRICS);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};

  const title = field(b.title ?? sub.title, 120) || sub.title;
  const artist = field(b.artist ?? sub.artist, 120);
  const album = field(b.album ?? sub.album, 120);
  const durationMs = Math.max(0, Number(b.durationMs ?? sub.duration_ms) || 0);
  const lrcContent = typeof b.lrcContent === "string" ? b.lrcContent.trim() : sub.lrc_content;
  const locked = Object.prototype.hasOwnProperty.call(b, "locked") ? Boolean(b.locked) : true;
  const supersedeOthers = Boolean(b.supersedeOthers);
  const note = typeof b.note === "string" ? sanitizeMultiline(b.note, 500) : "";

  if (!title || lrcContent.length < 4 || lrcContent.length > MAX_LYRICS_CHARS) {
    return adminJson({ error: "invalid lyrics content" }, 400);
  }
  const trackKey = normalizeLyricsTrackKey(title, artist);
  if (!trackKey) return adminJson({ error: "invalid track key" }, 400);

  const live = await upsertLiveLyric(env, {
    trackKey,
    title,
    artist,
    album,
    durationMs,
    lrcContent,
    source: sub.source || "community",
    locked,
    status: "live",
    adminEdited: lrcContent !== sub.lrc_content,
    incrementContributor: true
  });

  const now = Date.now();
  await db.prepare(
    `UPDATE lyrics_submissions SET status = 'approved', reviewed_at_ms = ?1, review_note = ?2 WHERE id = ?3`
  ).bind(now, note, id).run();
  if (supersedeOthers) {
    await db.prepare(
      `UPDATE lyrics_submissions SET status = 'superseded', reviewed_at_ms = ?1
       WHERE track_key = ?2 AND status = 'pending' AND id != ?3`
    ).bind(now, sub.track_key, id).run();
  }
  await recordAudit(db, "lyrics_approve", trackKey, `submission=${id},locked=${locked}`);
  return adminJson({ ok: true, live });
}

async function handleRejectSubmission(id, request, db) {
  const parsed = await parseAdminBody(request, 4096);
  if (parsed.error) return parsed.error;
  const note = typeof parsed.data?.note === "string" ? sanitizeMultiline(parsed.data.note, 500) : "";
  await db.prepare(
    `UPDATE lyrics_submissions SET status = 'rejected', review_note = ?1, reviewed_at_ms = ?2 WHERE id = ?3`
  ).bind(note, Date.now(), id).run();
  await recordAudit(db, "lyrics_reject", String(id), note);
  return adminJson({ ok: true });
}

async function handleListLibrary(url, db) {
  const { limit, offset, q, status } = parsePagination(url);
  const filter = field(url.searchParams.get("filter") || "", 32);
  const where = [];
  const binds = [];
  if (status === "live" || status === "hidden") {
    binds.push(status);
    where.push(`status = ?${binds.length}`);
  }
  if (filter === "synced") where.push(`synced = 1`);
  if (filter === "plain") where.push(`synced = 0`);
  if (filter === "locked") where.push(`locked = 1`);
  if (filter === "hidden") where.push(`status = 'hidden'`);
  if (q) {
    binds.push(`%${q}%`);
    const p = `?${binds.length}`;
    where.push(`(title LIKE ${p} OR artist LIKE ${p} OR album LIKE ${p} OR track_key LIKE ${p})`);
  }
  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const [itemsRes, countRow] = await Promise.all([
    db.prepare(
      `SELECT track_key, title, artist, album, duration_ms, synced, contributor_count,
              updated_at_ms, status, locked, source, admin_edited_at_ms, LENGTH(lrc_content) AS length
       FROM crowdsourced_lyrics ${whereSql}
       ORDER BY updated_at_ms DESC LIMIT ?${binds.length + 1} OFFSET ?${binds.length + 2}`
    ).bind(...binds, limit, offset).all(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM crowdsourced_lyrics ${whereSql}`).bind(...binds).first()
  ]);
  return adminJson({ items: itemsRes?.results || [], total: Number(countRow?.cnt) || 0 });
}

async function handleGetLibraryLyric(key, db) {
  const row = await db.prepare(`SELECT * FROM crowdsourced_lyrics WHERE track_key = ?1 LIMIT 1`).bind(key).first();
  if (!row) return adminJson({ error: "not found" }, 404);
  return adminJson(row);
}

async function handleCreateLibraryLyric(request, env) {
  const parsed = await parseAdminBody(request, MAX_BODY_LYRICS);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const title = field(b.title, 120);
  const artist = field(b.artist, 120);
  const album = field(b.album, 120);
  const durationMs = Math.max(0, Number(b.durationMs) || 0);
  const lrcContent = typeof b.lrcContent === "string" ? b.lrcContent.trim() : "";
  const locked = Object.prototype.hasOwnProperty.call(b, "locked") ? Boolean(b.locked) : true;
  if (!title || lrcContent.length < 4 || lrcContent.length > MAX_LYRICS_CHARS) {
    return adminJson({ error: "invalid title or lyrics" }, 400);
  }
  const trackKey = normalizeLyricsTrackKey(title, artist);
  if (!trackKey) return adminJson({ error: "invalid track key" }, 400);
  const live = await upsertLiveLyric(env, {
    trackKey,
    title,
    artist,
    album,
    durationMs,
    lrcContent,
    source: "admin",
    locked,
    status: b.status === "hidden" ? "hidden" : "live",
    adminEdited: true
  });
  await recordAudit(env.DB, "lyrics_create", trackKey, `locked=${locked}`);
  return adminJson({ ok: true, live });
}

async function handleUpdateLibraryLyric(oldKey, request, env) {
  const db = env.DB;
  const existing = await db.prepare(`SELECT * FROM crowdsourced_lyrics WHERE track_key = ?1 LIMIT 1`).bind(oldKey).first();
  if (!existing) return adminJson({ error: "not found" }, 404);
  const parsed = await parseAdminBody(request, MAX_BODY_LYRICS);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const title = field(b.title ?? existing.title, 120) || existing.title;
  const artist = field(b.artist ?? existing.artist, 120);
  const album = field(b.album ?? existing.album, 120);
  const durationMs = Math.max(0, Number(b.durationMs ?? existing.duration_ms) || 0);
  const lrcContent = typeof b.lrcContent === "string" ? b.lrcContent.trim() : existing.lrc_content;
  const locked = Object.prototype.hasOwnProperty.call(b, "locked") ? Boolean(b.locked) : Boolean(existing.locked);
  const status = b.status === "hidden" ? "hidden" : (b.status === "live" ? "live" : existing.status);
  const newKey = normalizeLyricsTrackKey(title, artist);
  if (!newKey || lrcContent.length > MAX_LYRICS_CHARS) {
    return adminJson({ error: "invalid update payload" }, 400);
  }
  const live = await upsertLiveLyric(env, {
    trackKey: newKey,
    oldTrackKey: oldKey,
    title,
    artist,
    album,
    durationMs,
    lrcContent,
    source: existing.source || "admin",
    locked,
    status,
    adminEdited: true
  });
  await recordAudit(db, "lyrics_edit", newKey, `oldKey=${oldKey},status=${status},locked=${locked}`);
  return adminJson({ ok: true, live });
}

async function handleDeleteLibraryLyric(key, env) {
  await env.DB.prepare(`DELETE FROM crowdsourced_lyrics WHERE track_key = ?1`).bind(key).run();
  await deleteLyricsKvCache(env, key);
  await recordAudit(env.DB, "lyrics_delete", key, "");
  return adminJson({ ok: true });
}

async function handleListRequests(url, db) {
  const { limit, offset, q, status } = parsePagination(url);
  const where = [];
  const binds = [];
  if (status && status !== "all") {
    binds.push(status);
    where.push(`status = ?${binds.length}`);
  }
  if (q) {
    binds.push(`%${q}%`);
    const p = `?${binds.length}`;
    where.push(`(title LIKE ${p} OR artist LIKE ${p} OR track_key LIKE ${p})`);
  }
  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const [itemsRes, countRow] = await Promise.all([
    db.prepare(
      `SELECT * FROM lyrics_requests ${whereSql}
       ORDER BY request_count DESC, last_requested_ms DESC LIMIT ?${binds.length + 1} OFFSET ?${binds.length + 2}`
    ).bind(...binds, limit, offset).all(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM lyrics_requests ${whereSql}`).bind(...binds).first()
  ]);
  return adminJson({ items: itemsRes?.results || [], total: Number(countRow?.cnt) || 0 });
}

async function handlePatchRequest(key, request, db) {
  const parsed = await parseAdminBody(request, 4096);
  if (parsed.error) return parsed.error;
  const allowed = new Set(["open", "fulfilled", "rejected"]);
  const status = allowed.has(parsed.data?.status) ? parsed.data.status : null;
  if (!status) return adminJson({ error: "invalid status" }, 400);
  const note = typeof parsed.data?.note === "string" ? sanitizeMultiline(parsed.data.note, 500) : "";
  await db.prepare(
    `UPDATE lyrics_requests SET status = ?1, note = ?2, fulfilled_at_ms = CASE WHEN ?1 = 'fulfilled' THEN ?3 ELSE fulfilled_at_ms END WHERE track_key = ?4`
  ).bind(status, note, Date.now(), key).run();
  await recordAudit(db, "lyrics_request_update", key, `status=${status}`);
  return adminJson({ ok: true });
}

async function handleListeningAdmin(url, db) {
  const calendar = url.searchParams.get("calendar") === "gregorian" ? "gregorian" : "jalali";
  const yearParam = Number(url.searchParams.get("year"));
  const year = Number.isInteger(yearParam) && yearParam >= 1390 && yearParam <= 2200
    ? yearParam
    : currentCalendarYear(calendar);

  const [weeklyRes, wrapped, userWeeksRes] = await Promise.all([
    db.prepare(`SELECT week, reporters, total_plays, total_minutes, updated_at_ms FROM weekly_stats ORDER BY week ASC`).all(),
    computeCommunityWrapped(db, calendar, year),
    db.prepare(
      `SELECT week, install_id, install_hash, total_minutes, total_plays, top_tracks_json
       FROM weekly_submissions ORDER BY week DESC, total_minutes DESC LIMIT 200`
    ).all()
  ]);

  const userWeeks = await Promise.all((userWeeksRes?.results || []).map(async (r) => {
    const hash = r.install_hash || (r.install_id ? (await sha256Hex(r.install_id)).slice(0, 24) : "");
    return {
      week: r.week,
      install_hash: hash,
      anonHandle: formatAnonHandle(hash),
      total_minutes: Number(r.total_minutes) || 0,
      total_plays: Number(r.total_plays) || 0,
      topTracks: parseTopTracks(r.top_tracks_json)
    };
  }));

  const weekly = (weeklyRes?.results || []).map((w) => ({
    ...w,
    period: weekToCalendarPeriod(w.week, calendar)
  }));

  const monthRollups = Array(12).fill(null).map((_, i) => ({
    month: i + 1,
    minutes: 0,
    plays: 0,
    reporters: 0
  }));
  const yearsSet = new Set([year]);
  for (const w of weekly) {
    if (!w.period) continue;
    yearsSet.add(w.period.year);
    if (w.period.year === year && w.period.month >= 1 && w.period.month <= 12) {
      const m = monthRollups[w.period.month - 1];
      m.minutes += Number(w.total_minutes) || 0;
      m.plays += Number(w.total_plays) || 0;
      m.reporters += Number(w.reporters) || 0;
    }
  }

  return adminJson({
    calendar,
    year,
    availableYears: Array.from(yearsSet).sort((a, b) => b - a),
    weekly,
    monthRollups,
    wrapped,
    userWeeks
  });
}

// ---------------- Broadcasts, Polls, Two-Way Replies & Anonymous Users ----------------

const VALID_BROADCAST_KINDS = new Set(["announcement", "update", "poll", "tip", "direct"]);
const VALID_BROADCAST_PLATFORMS = new Set(["all", "android", "desktop"]);

async function handleListBroadcasts(db) {
  const [bRes, vRes, mRes] = await Promise.all([
    db.prepare(`SELECT * FROM broadcasts ORDER BY pinned DESC, created_ms DESC LIMIT 100`).all(),
    db.prepare(`SELECT broadcast_id, option_idx, COUNT(*) AS cnt FROM broadcast_votes GROUP BY broadcast_id, option_idx`).all(),
    db.prepare(
      `SELECT thread_id,
              COUNT(*) AS total_msgs,
              COUNT(DISTINCT install_hash) AS unique_users,
              SUM(CASE WHEN sender = 'user' AND read_by_admin = 0 THEN 1 ELSE 0 END) AS unread_msgs
       FROM inbox_messages
       WHERE thread_type = 'broadcast'
       GROUP BY thread_id`
    ).all()
  ]);

  const voteMap = new Map();
  for (const r of vRes?.results || []) {
    const bid = Number(r.broadcast_id);
    if (!voteMap.has(bid)) voteMap.set(bid, new Map());
    voteMap.get(bid).set(Number(r.option_idx), Number(r.cnt) || 0);
  }
  const msgMap = new Map();
  for (const r of mRes?.results || []) {
    msgMap.set(String(r.thread_id), {
      replyCount: Number(r.total_msgs) || 0,
      uniqueRepliers: Number(r.unique_users) || 0,
      unreadReplyCount: Number(r.unread_msgs) || 0
    });
  }

  const items = (bRes?.results || []).map((b) => {
    const id = Number(b.id);
    const pollOptions = parsePollOptions(b.poll_options_json);
    const vm = voteMap.get(id) || new Map();
    const voteCounts = pollOptions.map((_, i) => vm.get(i) || 0);
    const totalVotes = voteCounts.reduce((a, c) => a + c, 0);
    const ms = msgMap.get(String(id)) || { replyCount: 0, uniqueRepliers: 0, unreadReplyCount: 0 };
    return {
      ...b,
      id,
      active: Boolean(b.active),
      pinned: Boolean(b.pinned),
      allow_reply: Boolean(b.allow_reply),
      pollOptions,
      voteCounts,
      totalVotes,
      targetAnonHandle: b.target_install_hash ? formatAnonHandle(b.target_install_hash) : "",
      ...ms
    };
  });

  return adminJson({ items });
}

async function handleCreateBroadcast(request, db) {
  const parsed = await parseAdminBody(request, 16384);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const title = field(b.title, 140);
  const body = sanitizeMultiline(b.body, 3000);
  if (!title || !body) return adminJson({ error: "title and body required" }, 400);

  const kind = VALID_BROADCAST_KINDS.has(b.kind) ? b.kind : "announcement";
  const targetPlatform = VALID_BROADCAST_PLATFORMS.has(b.targetPlatform) ? b.targetPlatform : "all";
  const maxVersionCode = Math.max(0, Math.trunc(Number(b.maxVersionCode) || 0));
  const targetInstallHash = field(b.targetInstallHash || "", 64);
  const ctaLabel = field(b.ctaLabel || "", 48);
  const ctaUrl = safeCtaUrl(b.ctaUrl || "");
  const pollOptions = parsePollOptions(b.pollOptions);
  const allowReply = b.allowReply !== false ? 1 : 0;
  const active = b.active !== false ? 1 : 0;
  const pinned = b.pinned ? 1 : 0;
  const expiresAtMs = Math.max(0, Math.trunc(Number(b.expiresAtMs) || 0));
  const now = Date.now();

  const res = await db.prepare(
    `INSERT INTO broadcasts (
       created_ms, updated_ms, expires_at_ms, title, body, kind,
       target_platform, max_version_code, target_install_hash,
       cta_label, cta_url, poll_options_json, allow_reply, active, pinned
     ) VALUES (?1, ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14)`
  ).bind(
    now,
    expiresAtMs,
    title,
    body,
    kind,
    targetPlatform,
    maxVersionCode,
    targetInstallHash,
    ctaLabel,
    ctaUrl,
    JSON.stringify(pollOptions),
    allowReply,
    active,
    pinned
  ).run();

  const id = Number(res?.meta?.last_row_id || 0);
  await recordAudit(db, "broadcast_create", String(id), `kind=${kind},platform=${targetPlatform}`);
  return adminJson({ ok: true, id });
}

async function handlePatchBroadcast(id, request, db) {
  const existing = await db.prepare(`SELECT * FROM broadcasts WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!existing) return adminJson({ error: "not found" }, 404);
  const parsed = await parseAdminBody(request, 16384);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};

  const title = b.title !== undefined ? field(b.title, 140) : existing.title;
  const body = b.body !== undefined ? sanitizeMultiline(b.body, 3000) : existing.body;
  if (!title || !body) return adminJson({ error: "title and body required" }, 400);

  const kind = b.kind !== undefined && VALID_BROADCAST_KINDS.has(b.kind) ? b.kind : existing.kind;
  const targetPlatform = b.targetPlatform !== undefined && VALID_BROADCAST_PLATFORMS.has(b.targetPlatform)
    ? b.targetPlatform : existing.target_platform;
  const maxVersionCode = b.maxVersionCode !== undefined
    ? Math.max(0, Math.trunc(Number(b.maxVersionCode) || 0)) : existing.max_version_code;
  const targetInstallHash = b.targetInstallHash !== undefined
    ? field(b.targetInstallHash, 64) : existing.target_install_hash;
  const ctaLabel = b.ctaLabel !== undefined ? field(b.ctaLabel, 48) : existing.cta_label;
  const ctaUrl = b.ctaUrl !== undefined ? safeCtaUrl(b.ctaUrl) : existing.cta_url;
  const pollOptionsJson = b.pollOptions !== undefined
    ? JSON.stringify(parsePollOptions(b.pollOptions)) : existing.poll_options_json;
  const allowReply = b.allowReply !== undefined ? (b.allowReply ? 1 : 0) : existing.allow_reply;
  const active = b.active !== undefined ? (b.active ? 1 : 0) : existing.active;
  const pinned = b.pinned !== undefined ? (b.pinned ? 1 : 0) : existing.pinned;
  const expiresAtMs = b.expiresAtMs !== undefined
    ? Math.max(0, Math.trunc(Number(b.expiresAtMs) || 0)) : existing.expires_at_ms;

  await db.prepare(
    `UPDATE broadcasts SET
       updated_ms = ?1, expires_at_ms = ?2, title = ?3, body = ?4, kind = ?5,
       target_platform = ?6, max_version_code = ?7, target_install_hash = ?8,
       cta_label = ?9, cta_url = ?10, poll_options_json = ?11,
       allow_reply = ?12, active = ?13, pinned = ?14
     WHERE id = ?15`
  ).bind(
    Date.now(), expiresAtMs, title, body, kind,
    targetPlatform, maxVersionCode, targetInstallHash,
    ctaLabel, ctaUrl, pollOptionsJson,
    allowReply, active, pinned, id
  ).run();

  await recordAudit(db, "broadcast_update", String(id), `active=${active},pinned=${pinned}`);
  return adminJson({ ok: true });
}

async function handleDeleteBroadcast(id, db) {
  await db.batch([
    db.prepare(`DELETE FROM broadcast_votes WHERE broadcast_id = ?1`).bind(id),
    db.prepare(`DELETE FROM inbox_messages WHERE thread_type = 'broadcast' AND thread_id = ?1`).bind(String(id)),
    db.prepare(`DELETE FROM broadcasts WHERE id = ?1`).bind(id)
  ]);
  await recordAudit(db, "broadcast_delete", String(id), "");
  return adminJson({ ok: true });
}

async function handleGetBroadcastReplies(id, url, db) {
  const b = await db.prepare(`SELECT id, title, body, kind, poll_options_json FROM broadcasts WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!b) return adminJson({ error: "not found" }, 404);
  const res = await db.prepare(
    `SELECT id, install_hash, sender, body, created_ms, read_by_admin, read_by_user
     FROM inbox_messages
     WHERE thread_type = 'broadcast' AND thread_id = ?1
     ORDER BY created_ms ASC`
  ).bind(String(id)).all();

  if (url.searchParams.get("markRead") === "1") {
    await db.prepare(
      `UPDATE inbox_messages SET read_by_admin = 1
       WHERE thread_type = 'broadcast' AND thread_id = ?1 AND sender = 'user' AND read_by_admin = 0`
    ).bind(String(id)).run();
  }

  const byUser = new Map();
  for (const m of res?.results || []) {
    const hash = m.install_hash;
    if (!byUser.has(hash)) {
      byUser.set(hash, {
        installHash: hash,
        anonHandle: formatAnonHandle(hash),
        unreadCount: 0,
        lastMs: 0,
        messages: []
      });
    }
    const g = byUser.get(hash);
    if (m.sender === "user" && !m.read_by_admin) g.unreadCount++;
    g.lastMs = Math.max(g.lastMs, Number(m.created_ms));
    g.messages.push({
      id: Number(m.id),
      sender: m.sender,
      body: m.body,
      createdMs: Number(m.created_ms),
      readByAdmin: Boolean(m.read_by_admin),
      readByUser: Boolean(m.read_by_user)
    });
  }

  const threads = Array.from(byUser.values()).sort((a, c) => c.lastMs - a.lastMs);
  return adminJson({
    broadcast: { ...b, pollOptions: parsePollOptions(b.poll_options_json) },
    threads
  });
}

async function handleUnreadInboxThreads(db) {
  const res = await db.prepare(
    `SELECT thread_type, thread_id, install_hash,
            COUNT(*) AS unread_count,
            MAX(created_ms) AS last_ms
     FROM inbox_messages
     WHERE sender = 'user' AND read_by_admin = 0
     GROUP BY thread_type, thread_id, install_hash
     ORDER BY last_ms DESC
     LIMIT 60`
  ).all();

  const items = (res?.results || []).map((r) => ({
    threadType: r.thread_type,
    threadId: r.thread_id,
    installHash: r.install_hash,
    anonHandle: formatAnonHandle(r.install_hash),
    unreadCount: Number(r.unread_count) || 0,
    lastMs: Number(r.last_ms) || 0
  }));
  return adminJson({ items });
}

async function handleAdminReply(request, db) {
  const parsed = await parseAdminBody(request, 8192);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const threadType = field(b.threadType || "", 20).toLowerCase();
  if (!["broadcast", "report", "feedback", "direct"].includes(threadType)) {
    return adminJson({ error: "invalid threadType" }, 400);
  }
  const body = sanitizeMultiline(b.body, 2500);
  if (!body) return adminJson({ error: "empty reply body" }, 400);

  let installHash = field(b.installHash || "", 64);
  let threadId = field(String(b.threadId ?? ""), 64);

  if (threadType === "report" || threadType === "feedback") {
    const r = await db.prepare(`SELECT id, install_hash, kind FROM reports WHERE id = ?1 LIMIT 1`).bind(Number(threadId)).first();
    if (!r) return adminJson({ error: "report not found" }, 404);
    if (!r.install_hash) return adminJson({ error: "report has no anonymous user id" }, 400);
    installHash = r.install_hash;
    threadId = String(r.id);
  } else if (threadType === "direct") {
    if (!installHash) return adminJson({ error: "installHash required" }, 400);
    threadId = installHash;
  } else {
    if (!threadId || !installHash) return adminJson({ error: "threadId and installHash required" }, 400);
  }

  const now = Date.now();
  const res = await db.prepare(
    `INSERT INTO inbox_messages (thread_type, thread_id, install_hash, sender, body, created_ms, read_by_admin, read_by_user)
     VALUES (?1, ?2, ?3, 'admin', ?4, ?5, 1, 0)`
  ).bind(threadType, threadId, installHash, body, now).run();

  await db.prepare(
    `UPDATE inbox_messages SET read_by_admin = 1
     WHERE thread_type = ?1 AND thread_id = ?2 AND install_hash = ?3 AND sender = 'user' AND read_by_admin = 0`
  ).bind(threadType, threadId, installHash).run();

  if ((threadType === "report" || threadType === "feedback") && ["new", "investigating", "fixed", "wontfix"].includes(b.markStatus)) {
    await db.prepare(`UPDATE reports SET status = ?1, updated_ms = ?2 WHERE id = ?3`)
      .bind(b.markStatus, now, Number(threadId)).run();
  }

  await recordAudit(db, "admin_reply", `${threadType}:${threadId}`, `user=${formatAnonHandle(installHash)}`);
  return adminJson({
    ok: true,
    message: {
      id: Number(res?.meta?.last_row_id || now),
      sender: "admin",
      body,
      createdMs: now,
      readByAdmin: true,
      readByUser: false
    }
  });
}

async function handleAdminMarkRead(request, db) {
  const parsed = await parseAdminBody(request, 4096);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const threadType = field(b.threadType || "", 20).toLowerCase();
  const threadId = field(String(b.threadId ?? ""), 64);
  const installHash = field(b.installHash || "", 64);
  if (!threadType || !threadId) return adminJson({ error: "missing threadType/threadId" }, 400);
  if (installHash) {
    await db.prepare(
      `UPDATE inbox_messages SET read_by_admin = 1
       WHERE thread_type = ?1 AND thread_id = ?2 AND install_hash = ?3 AND sender = 'user'`
    ).bind(threadType, threadId, installHash).run();
  } else {
    await db.prepare(
      `UPDATE inbox_messages SET read_by_admin = 1
       WHERE thread_type = ?1 AND thread_id = ?2 AND sender = 'user'`
    ).bind(threadType, threadId).run();
  }
  return adminJson({ ok: true });
}

async function handleListUsers(url, db) {
  const q = field(url.searchParams.get("q") || "", 64).replace(/^#/, "").toLowerCase();
  const sort = field(url.searchParams.get("sort") || "recent", 24);

  const [weeklyRes, reportsRes, crashRes, msgRes, votesRes] = await Promise.all([
    db.prepare(`SELECT week, install_id, install_hash, total_minutes, total_plays FROM weekly_submissions`).all(),
    db.prepare(`SELECT install_hash, kind, created_ms, version, device FROM reports WHERE install_hash != ''`).all(),
    db.prepare(
      `SELECT ci.install_hash, cg.last_seen_ms, cg.last_version
       FROM crash_group_installs ci
       LEFT JOIN crash_groups cg ON cg.fingerprint = ci.fingerprint
       WHERE ci.install_hash != '' AND ci.install_hash != 'anon' AND ci.install_hash != 'legacy'`
    ).all(),
    db.prepare(`SELECT install_hash, sender, read_by_admin, created_ms FROM inbox_messages WHERE install_hash != ''`).all(),
    db.prepare(`SELECT install_hash, voted_ms FROM broadcast_votes WHERE install_hash != ''`).all()
  ]);

  const users = new Map();
  const getOrCreate = (hash) => {
    if (!users.has(hash)) {
      users.set(hash, {
        installHash: hash,
        anonHandle: formatAnonHandle(hash),
        weeksCount: 0,
        totalMinutes: 0,
        totalPlays: 0,
        reportsCount: 0,
        feedbackCount: 0,
        crashesCount: 0,
        votesCount: 0,
        messagesCount: 0,
        unreadReplies: 0,
        lastVersion: "",
        lastDevice: "",
        lastSeenMs: 0,
        lastWeek: ""
      });
    }
    return users.get(hash);
  };

  for (const r of weeklyRes?.results || []) {
    const hash = r.install_hash || (r.install_id ? (await sha256Hex(r.install_id)).slice(0, 24) : "");
    if (!hash) continue;
    const u = getOrCreate(hash);
    u.weeksCount++;
    u.totalMinutes += Number(r.total_minutes) || 0;
    u.totalPlays += Number(r.total_plays) || 0;
    if (r.week && r.week > u.lastWeek) u.lastWeek = r.week;
  }

  for (const r of reportsRes?.results || []) {
    const u = getOrCreate(r.install_hash);
    if (r.kind === "feedback") u.feedbackCount++;
    else u.reportsCount++;
    const ts = Number(r.created_ms) || 0;
    if (ts >= u.lastSeenMs) {
      u.lastSeenMs = ts;
      if (r.version) u.lastVersion = r.version;
      if (r.device) u.lastDevice = r.device;
    }
  }

  for (const r of crashRes?.results || []) {
    const u = getOrCreate(r.install_hash);
    u.crashesCount++;
    const ts = Number(r.last_seen_ms) || 0;
    if (ts >= u.lastSeenMs) {
      u.lastSeenMs = ts;
      if (r.last_version) u.lastVersion = r.last_version;
    }
  }

  for (const r of msgRes?.results || []) {
    const u = getOrCreate(r.install_hash);
    u.messagesCount++;
    if (r.sender === "user" && !r.read_by_admin) u.unreadReplies++;
    const ts = Number(r.created_ms) || 0;
    if (ts > u.lastSeenMs) u.lastSeenMs = ts;
  }

  for (const r of votesRes?.results || []) {
    const u = getOrCreate(r.install_hash);
    u.votesCount++;
    const ts = Number(r.voted_ms) || 0;
    if (ts > u.lastSeenMs) u.lastSeenMs = ts;
  }

  let list = Array.from(users.values());
  if (q) {
    list = list.filter((u) =>
      u.installHash.toLowerCase().includes(q) ||
      u.anonHandle.toLowerCase().includes(q) ||
      u.lastDevice.toLowerCase().includes(q)
    );
  }

  if (sort === "minutes") {
    list.sort((a, b) => (b.totalMinutes - a.totalMinutes) || (b.lastSeenMs - a.lastSeenMs));
  } else if (sort === "reports") {
    list.sort((a, b) => ((b.reportsCount + b.feedbackCount) - (a.reportsCount + a.feedbackCount)) || (b.lastSeenMs - a.lastSeenMs));
  } else if (sort === "unread") {
    list.sort((a, b) => (b.unreadReplies - a.unreadReplies) || (b.lastSeenMs - a.lastSeenMs));
  } else {
    list.sort((a, b) => (b.unreadReplies - a.unreadReplies) || (b.lastSeenMs - a.lastSeenMs) || (b.totalMinutes - a.totalMinutes));
  }

  return adminJson({
    items: list.slice(0, 200),
    total: list.length
  });
}

async function handleGetUserTimeline(hash, db) {
  const [weeklyAllRes, reportsRes, crashesRes, msgsRes, votesRes] = await Promise.all([
    db.prepare(`SELECT week, install_id, install_hash, total_minutes, total_plays, top_tracks_json FROM weekly_submissions ORDER BY week DESC`).all(),
    db.prepare(`SELECT * FROM reports WHERE install_hash = ?1 ORDER BY created_ms DESC LIMIT 50`).bind(hash).all(),
    db.prepare(
      `SELECT cg.fingerprint, cg.exception_type, cg.top_frame, cg.message, cg.status, cg.last_version, cg.last_seen_ms, cg.count
       FROM crash_group_installs ci
       INNER JOIN crash_groups cg ON cg.fingerprint = ci.fingerprint
       WHERE ci.install_hash = ?1
       ORDER BY cg.last_seen_ms DESC LIMIT 40`
    ).bind(hash).all(),
    db.prepare(
      `SELECT id, thread_type, thread_id, sender, body, created_ms, read_by_admin, read_by_user
       FROM inbox_messages WHERE install_hash = ?1 ORDER BY created_ms ASC LIMIT 300`
    ).bind(hash).all(),
    db.prepare(
      `SELECT v.broadcast_id, v.option_idx, v.voted_ms, b.title, b.poll_options_json
       FROM broadcast_votes v
       LEFT JOIN broadcasts b ON b.id = v.broadcast_id
       WHERE v.install_hash = ?1
       ORDER BY v.voted_ms DESC`
    ).bind(hash).all()
  ]);

  const weeklySubmissions = [];
  for (const r of weeklyAllRes?.results || []) {
    const rowHash = r.install_hash || (r.install_id ? (await sha256Hex(r.install_id)).slice(0, 24) : "");
    if (rowHash === hash) {
      weeklySubmissions.push({
        week: r.week,
        totalMinutes: Number(r.total_minutes) || 0,
        totalPlays: Number(r.total_plays) || 0,
        topTracks: parseTopTracks(r.top_tracks_json)
      });
    }
  }

  const msgsByThread = new Map();
  const directMessages = [];
  for (const m of msgsRes?.results || []) {
    const msg = {
      id: Number(m.id),
      threadType: m.thread_type,
      threadId: m.thread_id,
      sender: m.sender,
      body: m.body,
      createdMs: Number(m.created_ms),
      readByAdmin: Boolean(m.read_by_admin),
      readByUser: Boolean(m.read_by_user)
    };
    if (m.thread_type === "direct") directMessages.push(msg);
    const key = `${m.thread_type}:${m.thread_id}`;
    if (!msgsByThread.has(key)) msgsByThread.set(key, []);
    msgsByThread.get(key).push(msg);
  }

  const reports = (reportsRes?.results || []).map((r) => ({
    ...r,
    messages: msgsByThread.get(`${r.kind}:${r.id}`) || []
  }));

  const votes = (votesRes?.results || []).map((v) => {
    const opts = parsePollOptions(v.poll_options_json);
    return {
      broadcastId: Number(v.broadcast_id),
      title: v.title || `#${v.broadcast_id}`,
      optionIdx: Number(v.option_idx),
      optionLabel: opts[Number(v.option_idx)] || String(v.option_idx),
      votedMs: Number(v.voted_ms)
    };
  });

  const totals = {
    weeks: weeklySubmissions.length,
    totalMinutes: weeklySubmissions.reduce((a, w) => a + w.totalMinutes, 0),
    totalPlays: weeklySubmissions.reduce((a, w) => a + w.totalPlays, 0),
    reports: reports.filter((r) => r.kind !== "feedback").length,
    feedback: reports.filter((r) => r.kind === "feedback").length,
    crashes: (crashesRes?.results || []).length,
    votes: votes.length
  };

  return adminJson({
    installHash: hash,
    anonHandle: formatAnonHandle(hash),
    totals,
    weeklySubmissions,
    reports,
    crashes: crashesRes?.results || [],
    votes,
    directMessages
  });
}

async function handleInstallsAdmin(env) {
  const stats = await computeStats(env);
  const now = Date.now();
  const adoptionRes = await env.DB.prepare(
    `SELECT CAST((first_seen_ms) / 86400000 AS INTEGER) AS day, COUNT(*) AS cnt
     FROM installs WHERE first_seen_ms >= ?1 GROUP BY day ORDER BY day ASC`
  ).bind(now - 60 * DAY_MS).all();
  return adminJson({
    ...stats,
    dailyNew: (adoptionRes?.results || []).map((r) => ({
      dayMs: Number(r.day) * DAY_MS,
      count: Number(r.cnt) || 0
    }))
  });
}

async function handleAccountsAdmin(db) {
  const thirtyDaysAgo = Date.now() - 30 * DAY_MS;
  const [
    accountsRow,
    platformsRes,
    activeRow,
    playlistsRow,
    favoritesRow,
    eventsRow,
    topTracksRes,
    topArtistsRes,
    resetRes,
    accountsListRes
  ] = await Promise.all([
    db.prepare(`SELECT COUNT(*) AS cnt FROM accounts`).first(),
    db.prepare(`SELECT platform, COUNT(*) AS cnt FROM account_tokens GROUP BY platform ORDER BY cnt DESC`).all(),
    db.prepare(`SELECT COUNT(DISTINCT account_id) AS cnt FROM account_tokens WHERE last_seen_ms >= ?1`).bind(thirtyDaysAgo).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_playlists`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_favorites`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM account_play_events`).first(),
    db.prepare(
      `SELECT title, artist, COUNT(*) AS plays, SUM(listened_ms) AS ms
       FROM account_play_events GROUP BY title, artist ORDER BY plays DESC LIMIT 20`
    ).all(),
    db.prepare(
      `SELECT artist, COUNT(*) AS plays, SUM(listened_ms) AS ms
       FROM account_play_events WHERE artist != '' GROUP BY artist ORDER BY plays DESC LIMIT 10`
    ).all(),
    db.prepare(
      `SELECT id, account_id, username, identifier_input, install_hash, contact, note, status,
              reset_code_expires_ms, created_ms, resolved_ms
       FROM account_reset_requests
       ORDER BY CASE WHEN status = 'pending' THEN 0 WHEN status = 'approved' THEN 1 ELSE 2 END, created_ms DESC
       LIMIT 60`
    ).all(),
    db.prepare(
      `SELECT a.account_id, a.username, a.display_name, a.avatar_color, a.email,
              CASE WHEN a.password_hash != '' THEN 1 ELSE 0 END AS has_password,
              a.created_at_ms,
              (SELECT COUNT(*) FROM account_tokens t WHERE t.account_id = a.account_id) AS devices_count,
              (SELECT MAX(t.last_seen_ms) FROM account_tokens t WHERE t.account_id = a.account_id) AS last_seen_ms,
              (SELECT COUNT(*) FROM account_playlists p WHERE p.account_id = a.account_id) AS playlists_count,
              (SELECT COUNT(*) FROM account_favorites f WHERE f.account_id = a.account_id) AS favorites_count
       FROM accounts a
       ORDER BY COALESCE(last_seen_ms, a.created_at_ms) DESC
       LIMIT 150`
    ).all()
  ]);

  return adminJson({
    totalAccounts: Number(accountsRow?.cnt) || 0,
    active30d: Number(activeRow?.cnt) || 0,
    platforms: (platformsRes?.results || []).map((r) => ({ platform: r.platform || "unknown", count: Number(r.cnt) || 0 })),
    totalPlaylists: Number(playlistsRow?.cnt) || 0,
    totalFavorites: Number(favoritesRow?.cnt) || 0,
    totalPlayEvents: Number(eventsRow?.cnt) || 0,
    topTracks: topTracksRes?.results || [],
    topArtists: topArtistsRes?.results || [],
    pendingResets: (resetRes?.results || []).map((r) => ({
      ...r,
      anonHandle: r.install_hash ? formatAnonHandle(r.install_hash) : ""
    })),
    accounts: (accountsListRes?.results || []).map((a) => ({
      ...a,
      avatar_color: safeAvatarColor(a.avatar_color),
      has_password: Boolean(a.has_password),
      devices_count: Number(a.devices_count) || 0,
      playlists_count: Number(a.playlists_count) || 0,
      favorites_count: Number(a.favorites_count) || 0,
      last_seen_ms: Number(a.last_seen_ms) || Number(a.created_at_ms) || 0
    }))
  });
}

async function handleApproveResetRequest(id, request, db) {
  const row = await db.prepare(`SELECT * FROM account_reset_requests WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!row) return adminJson({ error: "reset request not found" }, 404);
  if (!row.account_id) {
    return adminJson({ error: "no matching account linked to this request" }, 400);
  }
  const parsed = await parseAdminBody(request, 4096).catch(() => ({ data: {} }));
  const sendToInbox = Boolean(parsed?.data?.sendToInbox);

  const resetCode = generateResetCode();
  const codeHash = await sha256Hex(cleanCodeForHash(resetCode));
  const now = Date.now();
  const expiresAtMs = now + RESET_CODE_TTL_MS;

  await db.prepare(
    `UPDATE account_reset_requests
     SET status = 'approved', reset_code_hash = ?1, reset_code_expires_ms = ?2, resolved_ms = ?3
     WHERE id = ?4`
  ).bind(codeHash, expiresAtMs, now, id).run();

  let sentToInbox = false;
  if (sendToInbox && row.install_hash) {
    const label = row.username ? `@${row.username}` : row.identifier_input;
    const msgBody = `کد بازنشانی رمز حساب (${label}):\n${resetCode}\n\nاین کد تا ۲۴ ساعت اعتبار دارد و یک‌بارمصرف است.`;
    await db.prepare(
      `INSERT INTO inbox_messages (thread_type, thread_id, install_hash, sender, body, created_ms, read_by_admin, read_by_user)
       VALUES ('direct', ?1, ?1, 'admin', ?2, ?3, 1, 0)`
    ).bind(row.install_hash, msgBody, now).run();
    sentToInbox = true;
  }

  await recordAudit(db, "account_reset_approve", String(id), `account=${row.account_id},sentToInbox=${sentToInbox}`);
  return adminJson({
    ok: true,
    resetCode,
    expiresAtMs,
    username: row.username || "",
    installHash: row.install_hash || "",
    sentToInbox
  });
}

async function handleRejectResetRequest(id, db) {
  const row = await db.prepare(`SELECT id FROM account_reset_requests WHERE id = ?1 LIMIT 1`).bind(id).first();
  if (!row) return adminJson({ error: "reset request not found" }, 404);
  await db.prepare(
    `UPDATE account_reset_requests SET status = 'rejected', reset_code_hash = '', resolved_ms = ?1 WHERE id = ?2`
  ).bind(Date.now(), id).run();
  await recordAudit(db, "account_reset_reject", String(id), "");
  return adminJson({ ok: true });
}

async function handleCreateAccountResetCode(accountId, request, db) {
  const account = await db.prepare(`SELECT account_id, username, email FROM accounts WHERE account_id = ?1 LIMIT 1`).bind(accountId).first();
  if (!account) return adminJson({ error: "account not found" }, 404);

  const resetCode = generateResetCode();
  const codeHash = await sha256Hex(cleanCodeForHash(resetCode));
  const now = Date.now();
  const expiresAtMs = now + RESET_CODE_TTL_MS;

  await db.prepare(
    `INSERT INTO account_reset_requests (
       account_id, username, identifier_input, install_hash, contact, note, status,
       reset_code_hash, reset_code_expires_ms, created_ms, resolved_ms
     ) VALUES (?1, ?2, ?3, '', '', 'Generated manually by admin', 'approved', ?4, ?5, ?6, ?6)`
  ).bind(account.account_id, account.username || "", account.username || account.email || account.account_id, codeHash, expiresAtMs, now).run();

  await recordAudit(db, "account_reset_manual", accountId, `username=${account.username || ""}`);
  return adminJson({ ok: true, resetCode, expiresAtMs, username: account.username || "" });
}

async function handleRecoAdmin(db) {
  const [activeRow, revokedRow, interactionsRow, tracksRow, modelsRes] = await Promise.all([
    db.prepare(`SELECT COUNT(*) AS cnt FROM reco_contributors WHERE revoked_at_ms = 0`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM reco_contributors WHERE revoked_at_ms > 0`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM reco_interactions`).first(),
    db.prepare(`SELECT COUNT(*) AS cnt FROM reco_tracks`).first(),
    db.prepare(`SELECT version, created_at_ms, manifest_json, bundle_key FROM reco_model ORDER BY created_at_ms DESC LIMIT 10`).all()
  ]);
  return adminJson({
    activeContributors: Number(activeRow?.cnt) || 0,
    revokedContributors: Number(revokedRow?.cnt) || 0,
    interactions: Number(interactionsRow?.cnt) || 0,
    tracks: Number(tracksRow?.cnt) || 0,
    models: modelsRes?.results || []
  });
}

async function handleImportLegacy(request, env) {
  if (!env.INSTALLS) return adminJson({ error: "INSTALLS KV is not bound" }, 503);
  const parsed = await parseAdminBody(request, 4096);
  if (parsed.error) return parsed.error;
  const kind = String(parsed.data?.kind || "");
  const cursor = parsed.data?.cursor || undefined;
  const db = env.DB;

  if (kind === "installs") {
    const page = await env.INSTALLS.list({ prefix: "install:", limit: 1000, cursor });
    const writes = [];
    for (const entry of page.keys || []) {
      const installId = entry.name.slice("install:".length);
      const m = entry.metadata || {};
      const firstSeen = Date.parse(m.firstSeen || m.at || "") || Date.now();
      const lastSeen = Date.parse(m.lastSeen || m.at || "") || firstSeen;
      writes.push(
        db.prepare(
          `INSERT INTO installs (install_id, version, code, channel, first_seen_ms, last_seen_ms)
           VALUES (?1, ?2, ?3, ?4, ?5, ?6)
           ON CONFLICT(install_id) DO UPDATE SET
             first_seen_ms = MIN(installs.first_seen_ms, excluded.first_seen_ms),
             last_seen_ms = MAX(installs.last_seen_ms, excluded.last_seen_ms)`
        ).bind(
          installId.slice(0, 64),
          String(m.version || "").slice(0, 24),
          Number(m.code) || 0,
          String(m.channel || "github").slice(0, 24),
          firstSeen,
          lastSeen
        )
      );
    }
    for (let i = 0; i < writes.length; i += 80) {
      await db.batch(writes.slice(i, i + 80));
    }
    return adminJson({
      ok: true,
      kind,
      imported: writes.length,
      nextCursor: page.list_complete ? null : page.cursor,
      done: Boolean(page.list_complete)
    });
  }

  const prefixMap = {
    crash: "crash:",
    report: "report:",
    feedback: "feedback:",
    weekly: "weekly:"
  };
  const prefix = prefixMap[kind];
  if (!prefix) return adminJson({ error: "invalid kind" }, 400);

  // Stay strictly below Cloudflare free plan's 50 subrequest limit
  const page = await env.INSTALLS.list({ prefix, limit: 40, cursor });
  let imported = 0;

  for (const entry of page.keys || []) {
    const val = await env.INSTALLS.get(entry.name, { type: "json" });
    if (!val) {
      await env.INSTALLS.delete(entry.name);
      continue;
    }
    if (kind === "crash") {
      const { fingerprint, topFrame } = await computeCrashFingerprint(val.exceptionType, val.stackTrace);
      const ts = Date.parse(val.at || "") || Date.now();
      const installHash = val.installId ? (await sha256Hex(val.installId)).slice(0, 24) : "legacy";
      await db.prepare(
        `INSERT INTO crash_groups (
           fingerprint, exception_type, message, top_frame, channel, first_version, last_version,
           last_code, count, install_count, first_seen_ms, last_seen_ms, status, note, fixed_at_code, sample_json
         ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6, ?7, 1, 1, ?8, ?8, 'new', '', 0, ?9)
         ON CONFLICT(fingerprint) DO UPDATE SET
           count = crash_groups.count + 1,
           first_seen_ms = MIN(crash_groups.first_seen_ms, excluded.first_seen_ms),
           last_seen_ms = MAX(crash_groups.last_seen_ms, excluded.last_seen_ms)`
      ).bind(
        fingerprint,
        String(val.exceptionType || "").slice(0, 120),
        String(val.message || "").slice(0, 600),
        topFrame,
        String(val.channel || "github").slice(0, 24),
        String(val.version || "").slice(0, 24),
        Number(val.code) || 0,
        ts,
        JSON.stringify(val)
      ).run();
      await db.prepare(
        `INSERT OR IGNORE INTO crash_group_installs (fingerprint, install_hash) VALUES (?1, ?2)`
      ).bind(fingerprint, installHash).run();
    } else if (kind === "report" || kind === "feedback") {
      const ts = Date.parse(val.at || "") || Date.now();
      const installHash = val.installId ? (await sha256Hex(val.installId)).slice(0, 24) : "";
      await db.prepare(
        `INSERT INTO reports (
           kind, created_ms, install_hash, version, code, channel, device, android_version,
           category, body, contact, device_snapshot, recent_logs, status, note, updated_ms
         ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, 'new', '', ?2)`
      ).bind(
        kind,
        ts,
        installHash,
        String(val.version || "").slice(0, 24),
        Number(val.code) || 0,
        String(val.channel || "github").slice(0, 24),
        String(val.device || "").slice(0, 64),
        String(val.androidVersion || "").slice(0, 24),
        String(val.category || kind).slice(0, 48),
        String(val.description || val.text || "").slice(0, 2500),
        String(val.contact || "").slice(0, 120),
        String(val.deviceSnapshot || "").slice(0, 4000),
        String(val.recentLogs || "").slice(0, 8000)
      ).run();
    } else if (kind === "weekly") {
      const week = String(val.week || entry.name.slice("weekly:".length)).slice(0, 16);
      const now = Date.now();
      await db.prepare(
        `INSERT INTO weekly_stats (week, reporters, total_plays, total_minutes, updated_at_ms)
         VALUES (?1, ?2, ?3, ?4, ?5)
         ON CONFLICT(week) DO NOTHING`
      ).bind(week, Number(val.reporters) || 0, Number(val.totalPlays) || 0, Number(val.totalMinutes) || 0, now).run();
      if (val.tracks && typeof val.tracks === "object") {
        for (const [label, plays] of Object.entries(val.tracks)) {
          await db.prepare(
            `INSERT INTO weekly_tracks (week, track_label, plays, updated_at_ms)
             VALUES (?1, ?2, ?3, ?4)
             ON CONFLICT(week, track_label) DO NOTHING`
          ).bind(week, String(label).slice(0, 130), Number(plays) || 0, now).run();
        }
      }
    }
    await env.INSTALLS.delete(entry.name);
    imported++;
  }

  await recordAudit(db, "import_legacy", kind, `imported=${imported}`);
  return adminJson({
    ok: true,
    kind,
    imported,
    nextCursor: page.list_complete ? null : page.cursor,
    done: Boolean(page.list_complete)
  });
}

export async function runScheduledMaintenance(env) {
  if (!env?.DB) return;
  const db = env.DB;
  await ensureD1Schema(db);
  const now = Date.now();
  const recoCutoff = now - 365 * DAY_MS;
  const errCutoff = now - 30 * DAY_MS;
  const rejectedLyricsCutoff = now - 90 * DAY_MS;
  const dayAgo = now - DAY_MS;

  // NOTE: weekly_stats, weekly_tracks, and weekly_submissions are intentionally kept PERMANENT for Nowruz Wrapped.
  await db.batch([
    db.prepare(`DELETE FROM reco_interactions WHERE event_ts < ?1`).bind(recoCutoff),
    db.prepare(`DELETE FROM worker_errors WHERE created_ms < ?1`).bind(errCutoff),
    db.prepare(`DELETE FROM admin_sessions WHERE expires_ms < ?1`).bind(now),
    db.prepare(`DELETE FROM admin_login_challenges WHERE expires_ms < ?1`).bind(now),
    db.prepare(`DELETE FROM admin_rate WHERE expires_ms < ?1`).bind(now),
    db.prepare(`DELETE FROM account_quick_logins WHERE expires_ms < ?1`).bind(now),
    db.prepare(`DELETE FROM account_reset_requests WHERE status IN ('completed', 'rejected') AND resolved_ms < ?1`).bind(rejectedLyricsCutoff),
    db.prepare(`DELETE FROM lyrics_submissions WHERE status IN ('rejected', 'superseded') AND updated_at_ms < ?1`).bind(rejectedLyricsCutoff)
  ]);

  await setSetting(db, "last_cron_ms", now, now);

  if (env.INSTALLS) {
    await env.INSTALLS.put("reco:last_cleanup", String(now), { expirationTtl: 7 * 24 * 3600 });
  }

  // Daily digest (one Telegram message if enabled and there was activity in the last 24h)
  const settings = await getNotificationSettings(db);
  if (settings.daily_digest && env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID) {
    const [newCrashes, regressed, newReports, newFeedback, pendingLyrics, newReqs, errs] = await Promise.all([
      db.prepare(`SELECT COUNT(*) AS cnt FROM crash_groups WHERE first_seen_ms >= ?1`).bind(dayAgo).first(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM crash_groups WHERE status = 'regressed' AND last_seen_ms >= ?1`).bind(dayAgo).first(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM reports WHERE kind = 'report' AND created_ms >= ?1`).bind(dayAgo).first(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM reports WHERE kind = 'feedback' AND created_ms >= ?1`).bind(dayAgo).first(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM lyrics_submissions WHERE status = 'pending'`).first(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM lyrics_requests WHERE status = 'open' AND last_requested_ms >= ?1`).bind(dayAgo).first(),
      db.prepare(`SELECT COUNT(*) AS cnt FROM worker_errors WHERE created_ms >= ?1`).bind(dayAgo).first()
    ]);
    const totalActivity =
      (Number(newCrashes?.cnt) || 0) +
      (Number(regressed?.cnt) || 0) +
      (Number(newReports?.cnt) || 0) +
      (Number(newFeedback?.cnt) || 0) +
      (Number(newReqs?.cnt) || 0) +
      (Number(errs?.cnt) || 0);
    if (totalActivity > 0) {
      const text = [
        "LogaRhythm Daily Digest",
        `• New crash groups: ${Number(newCrashes?.cnt) || 0} (Regressed: ${Number(regressed?.cnt) || 0})`,
        `• Bug reports: ${Number(newReports?.cnt) || 0} · Suggestions: ${Number(newFeedback?.cnt) || 0}`,
        `• Pending lyrics in queue: ${Number(pendingLyrics?.cnt) || 0}`,
        `• New lyric requests: ${Number(newReqs?.cnt) || 0}`,
        `• Worker errors (24h): ${Number(errs?.cnt) || 0}`
      ].join("\n");
      await sendTelegram(env, text);
    }
  }
}

export { splitTrackLabel };
