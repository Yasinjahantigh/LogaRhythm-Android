/**
 * Public anonymous two-way inbox, broadcasts, and quick polls endpoints.
 * Users are identified strictly by SHA-256(installId).slice(0, 24) ("install_hash"),
 * displayed to the admin as a short anonymous handle like #A4F2C1.
 */

import {
  MAX_BODY_SMALL,
  checkRateLimitD1,
  field,
  json,
  parseBody,
  sanitizeMultiline,
  sha256Hex
} from "./lib/http.js";
import { ensureD1Schema } from "./db/schema.js";
import { notify } from "./lib/telegram.js";

const VALID_PLATFORMS = new Set(["android", "desktop", "all"]);
const VALID_THREAD_TYPES = new Set(["broadcast", "report", "feedback", "direct"]);
const REPLY_RATE_LIMIT_PER_HOUR = 25;
const HOUR_MS = 60 * 60 * 1000;

export function formatAnonHandle(installHash) {
  const h = String(installHash || "").trim();
  if (!h) return "#ANON";
  return `#${h.slice(0, 6).toUpperCase()}`;
}

export async function hashInstallId(installId) {
  const id = field(installId, 64);
  if (!/^[0-9a-f-]{16,64}$/i.test(id)) return "";
  return (await sha256Hex(id)).slice(0, 24);
}

export function safeCtaUrl(raw) {
  const s = String(raw || "").trim().slice(0, 400);
  if (!s) return "";
  if (/^https?:\/\//i.test(s)) return s;
  return "";
}

export function parsePollOptions(raw) {
  try {
    const arr = Array.isArray(raw) ? raw : JSON.parse(String(raw || "[]"));
    if (!Array.isArray(arr)) return [];
    return arr
      .map((s) => field(String(s ?? ""), 80))
      .filter(Boolean)
      .slice(0, 4);
  } catch {
    return [];
  }
}

export function parseTopTracks(raw) {
  try {
    const arr = Array.isArray(raw) ? raw : JSON.parse(String(raw || "[]"));
    if (!Array.isArray(arr)) return [];
    return arr.slice(0, 10).map((t) => ({
      title: field(t?.title || "", 80),
      artist: field(t?.artist || "", 80),
      plays: Math.max(0, Math.trunc(Number(t?.plays || 0)))
    })).filter((t) => t.title);
  } catch {
    return [];
  }
}

function broadcastMatchesClient(b, platform, code, installHash, now) {
  if (!b.active) return false;
  const exp = Number(b.expires_at_ms) || 0;
  if (exp > 0 && exp < now) return false;
  const tp = VALID_PLATFORMS.has(b.target_platform) ? b.target_platform : "all";
  if (tp !== "all" && platform && tp !== platform) return false;
  const maxCode = Number(b.max_version_code) || 0;
  if (maxCode > 0 && code > 0 && code > maxCode) return false;
  const targetHash = String(b.target_install_hash || "").trim();
  if (targetHash && targetHash !== installHash) return false;
  return true;
}

export async function handleGetInbox(url, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(env.DB);
  const db = env.DB;

  const installHash = await hashInstallId(url.searchParams.get("installId") || "");
  if (!installHash) return json({ error: "invalid installId" }, 400);

  const rawPlatform = field(url.searchParams.get("platform") || "android", 24).toLowerCase();
  const platform = rawPlatform === "desktop" ? "desktop" : "android";
  const code = Math.max(0, Math.trunc(Number(url.searchParams.get("code") || 0)));
  const now = Date.now();

  const [broadcastRes, reportsRes, msgsRes, votesRes] = await Promise.all([
    db.prepare(
      `SELECT id, created_ms, updated_ms, expires_at_ms, title, body, kind,
              target_platform, max_version_code, target_install_hash,
              cta_label, cta_url, poll_options_json, allow_reply, active, pinned
       FROM broadcasts
       WHERE active = 1
       ORDER BY pinned DESC, created_ms DESC
       LIMIT 60`
    ).all(),
    db.prepare(
      `SELECT id, kind, created_ms, updated_ms, category, body, status, version
       FROM reports
       WHERE install_hash = ?1
       ORDER BY updated_ms DESC
       LIMIT 40`
    ).bind(installHash).all(),
    db.prepare(
      `SELECT id, thread_type, thread_id, sender, body, created_ms, read_by_user
       FROM inbox_messages
       WHERE install_hash = ?1
       ORDER BY created_ms ASC
       LIMIT 300`
    ).bind(installHash).all(),
    db.prepare(
      `SELECT broadcast_id, option_idx
       FROM broadcast_votes
       WHERE install_hash = ?1`
    ).bind(installHash).all()
  ]);

  const matchedBroadcasts = (broadcastRes?.results || []).filter((b) =>
    broadcastMatchesClient(b, platform, code, installHash, now)
  );

  // Aggregate vote counts only for matching poll broadcasts
  const pollBroadcastIds = matchedBroadcasts
    .filter((b) => parsePollOptions(b.poll_options_json).length >= 2)
    .map((b) => Number(b.id));

  const pollCountsMap = new Map();
  if (pollBroadcastIds.length > 0) {
    const placeholders = pollBroadcastIds.map((_, i) => `?${i + 1}`).join(",");
    const allVotesRes = await db.prepare(
      `SELECT broadcast_id, option_idx, COUNT(*) AS cnt
       FROM broadcast_votes
       WHERE broadcast_id IN (${placeholders})
       GROUP BY broadcast_id, option_idx`
    ).bind(...pollBroadcastIds).all();
    for (const row of allVotesRes?.results || []) {
      const bid = Number(row.broadcast_id);
      if (!pollCountsMap.has(bid)) pollCountsMap.set(bid, new Map());
      pollCountsMap.get(bid).set(Number(row.option_idx), Number(row.cnt) || 0);
    }
  }

  const myVotes = new Map();
  for (const v of votesRes?.results || []) {
    myVotes.set(Number(v.broadcast_id), Number(v.option_idx));
  }

  // Group messages by thread_type:thread_id
  const threadMsgs = new Map();
  const directMessages = [];
  let unreadReplies = 0;
  let unreadDirect = 0;

  for (const m of msgsRes?.results || []) {
    const msgObj = {
      id: Number(m.id),
      sender: m.sender === "admin" ? "admin" : "user",
      body: m.body,
      createdMs: Number(m.created_ms),
      read: Boolean(m.read_by_user)
    };
    if (m.sender === "admin" && !m.read_by_user) {
      unreadReplies++;
    }
    if (m.thread_type === "direct") {
      directMessages.push(msgObj);
      if (m.sender === "admin" && !m.read_by_user) unreadDirect++;
    } else {
      const key = `${m.thread_type}:${m.thread_id}`;
      if (!threadMsgs.has(key)) threadMsgs.set(key, []);
      threadMsgs.get(key).push(msgObj);
    }
  }

  const broadcasts = matchedBroadcasts.map((b) => {
    const id = Number(b.id);
    const pollOptions = parsePollOptions(b.poll_options_json);
    const countsByIdx = pollCountsMap.get(id) || new Map();
    const pollCounts = pollOptions.map((_, idx) => countsByIdx.get(idx) || 0);
    const totalVotes = pollCounts.reduce((a, c) => a + c, 0);
    const replies = threadMsgs.get(`broadcast:${id}`) || [];
    const unreadAdmin = replies.filter((r) => r.sender === "admin" && !r.read).length;
    return {
      id,
      title: b.title,
      body: b.body,
      kind: b.kind || "announcement",
      pinned: Boolean(b.pinned),
      allowReply: Boolean(b.allow_reply),
      targeted: Boolean(b.target_install_hash),
      ctaLabel: b.cta_label || "",
      ctaUrl: safeCtaUrl(b.cta_url),
      pollOptions,
      pollCounts,
      totalVotes,
      myVote: myVotes.has(id) ? myVotes.get(id) : null,
      createdMs: Number(b.created_ms),
      expiresAtMs: Number(b.expires_at_ms) || 0,
      replies,
      unreadAdmin
    };
  });

  const threads = (reportsRes?.results || []).map((r) => {
    const id = Number(r.id);
    const kind = r.kind === "feedback" ? "feedback" : "report";
    const messages = threadMsgs.get(`${kind}:${id}`) || [];
    const unreadAdmin = messages.filter((m) => m.sender === "admin" && !m.read).length;
    return {
      id,
      kind,
      category: r.category || kind,
      body: r.body || "",
      status: r.status || "new",
      version: r.version || "",
      createdMs: Number(r.created_ms),
      updatedMs: Number(r.updated_ms),
      messages,
      unreadAdmin
    };
  });

  return json({
    anonHandle: formatAnonHandle(installHash),
    unreadCount: unreadReplies,
    unreadDirect,
    broadcasts,
    threads,
    directMessages
  });
}

export async function handleInboxReply(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(env.DB);
  const db = env.DB;

  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const installHash = await hashInstallId(data.installId || "");
  if (!installHash) return json({ error: "invalid installId" }, 400);

  const threadType = field(data.threadType || "", 20).toLowerCase();
  if (!VALID_THREAD_TYPES.has(threadType)) {
    return json({ error: "invalid threadType" }, 400);
  }

  const body = sanitizeMultiline(data.body, 2000);
  if (!body) return json({ error: "empty message" }, 400);

  let threadId = "";
  let contextLabel = "";

  if (threadType === "broadcast") {
    const bid = Number(data.threadId);
    if (!Number.isInteger(bid) || bid <= 0) return json({ error: "invalid broadcast id" }, 400);
    const b = await db.prepare(
      `SELECT id, title, active, allow_reply, target_install_hash FROM broadcasts WHERE id = ?1 LIMIT 1`
    ).bind(bid).first();
    if (!b || !b.active) return json({ error: "broadcast not found" }, 404);
    if (!b.allow_reply) return json({ error: "replies disabled" }, 403);
    if (b.target_install_hash && b.target_install_hash !== installHash) {
      return json({ error: "forbidden" }, 403);
    }
    threadId = String(bid);
    contextLabel = `Broadcast: ${b.title}`;
  } else if (threadType === "report" || threadType === "feedback") {
    const rid = Number(data.threadId);
    if (!Number.isInteger(rid) || rid <= 0) return json({ error: "invalid report id" }, 400);
    const r = await db.prepare(
      `SELECT id, kind, category, install_hash FROM reports WHERE id = ?1 LIMIT 1`
    ).bind(rid).first();
    if (!r || r.install_hash !== installHash) {
      return json({ error: "thread not found" }, 404);
    }
    threadId = String(rid);
    contextLabel = `${r.kind === "feedback" ? "Suggestion" : "Bug Report"} #${rid} (${r.category})`;
  } else {
    threadId = installHash;
    contextLabel = "Direct Message";
  }

  const now = Date.now();
  const allowed = await checkRateLimitD1(db, `inbox_reply:${installHash}`, REPLY_RATE_LIMIT_PER_HOUR, HOUR_MS, now);
  if (!allowed) return json({ error: "too many replies, try again later" }, 429);

  const res = await db.prepare(
    `INSERT INTO inbox_messages (thread_type, thread_id, install_hash, sender, body, created_ms, read_by_admin, read_by_user)
     VALUES (?1, ?2, ?3, 'user', ?4, ?5, 0, 1)`
  ).bind(threadType, threadId, installHash, body, now).run();

  if (threadType === "report" || threadType === "feedback") {
    await db.prepare(`UPDATE reports SET updated_ms = ?1 WHERE id = ?2`).bind(now, Number(threadId)).run();
  }

  const handle = formatAnonHandle(installHash);
  await notify(
    env,
    db,
    "user_reply",
    `💬 User Reply from ${handle}\n${contextLabel}\n\n${body.slice(0, 1200)}`
  );

  return json({
    ok: true,
    message: {
      id: Number(res?.meta?.last_row_id || now),
      sender: "user",
      body,
      createdMs: now,
      read: true
    }
  });
}

export async function handleInboxVote(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(env.DB);
  const db = env.DB;

  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const installHash = await hashInstallId(data.installId || "");
  if (!installHash) return json({ error: "invalid installId" }, 400);

  const bid = Number(data.broadcastId);
  const optionIdx = Number(data.optionIdx);
  if (!Number.isInteger(bid) || bid <= 0) return json({ error: "invalid broadcastId" }, 400);

  const b = await db.prepare(
    `SELECT id, active, expires_at_ms, poll_options_json, target_install_hash FROM broadcasts WHERE id = ?1 LIMIT 1`
  ).bind(bid).first();
  if (!b || !b.active) return json({ error: "poll not found" }, 404);
  const exp = Number(b.expires_at_ms) || 0;
  if (exp > 0 && exp < Date.now()) return json({ error: "poll expired" }, 410);
  if (b.target_install_hash && b.target_install_hash !== installHash) {
    return json({ error: "forbidden" }, 403);
  }

  const options = parsePollOptions(b.poll_options_json);
  if (options.length < 2) return json({ error: "broadcast has no poll" }, 400);
  if (!Number.isInteger(optionIdx) || optionIdx < 0 || optionIdx >= options.length) {
    return json({ error: "invalid optionIdx" }, 400);
  }

  const now = Date.now();
  await db.prepare(
    `INSERT INTO broadcast_votes (broadcast_id, install_hash, option_idx, voted_ms)
     VALUES (?1, ?2, ?3, ?4)
     ON CONFLICT(broadcast_id, install_hash) DO UPDATE SET
       option_idx = excluded.option_idx,
       voted_ms = excluded.voted_ms`
  ).bind(bid, installHash, optionIdx, now).run();

  const countsRes = await db.prepare(
    `SELECT option_idx, COUNT(*) AS cnt FROM broadcast_votes WHERE broadcast_id = ?1 GROUP BY option_idx`
  ).bind(bid).all();
  const byIdx = new Map();
  for (const r of countsRes?.results || []) byIdx.set(Number(r.option_idx), Number(r.cnt) || 0);
  const pollCounts = options.map((_, i) => byIdx.get(i) || 0);
  const totalVotes = pollCounts.reduce((a, c) => a + c, 0);

  return json({ ok: true, myVote: optionIdx, pollCounts, totalVotes });
}

export async function handleInboxRead(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound" }, 503);
  await ensureD1Schema(env.DB);
  const db = env.DB;

  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const installHash = await hashInstallId(data.installId || "");
  if (!installHash) return json({ error: "invalid installId" }, 400);

  const threadType = field(data.threadType || "all", 20).toLowerCase();
  const threadId = field(String(data.threadId ?? ""), 64);

  if (threadType === "all") {
    await db.prepare(
      `UPDATE inbox_messages SET read_by_user = 1 WHERE install_hash = ?1 AND sender = 'admin' AND read_by_user = 0`
    ).bind(installHash).run();
  } else if (VALID_THREAD_TYPES.has(threadType)) {
    const tid = threadType === "direct" ? installHash : threadId;
    if (!tid) return json({ error: "missing threadId" }, 400);
    await db.prepare(
      `UPDATE inbox_messages SET read_by_user = 1
       WHERE install_hash = ?1 AND thread_type = ?2 AND thread_id = ?3 AND sender = 'admin'`
    ).bind(installHash, threadType, tid).run();
  } else {
    return json({ error: "invalid threadType" }, 400);
  }

  return json({ ok: true });
}
