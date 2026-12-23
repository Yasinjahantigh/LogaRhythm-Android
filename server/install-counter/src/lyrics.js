import {
  MAX_BODY_LYRICS,
  MAX_BODY_SMALL,
  MAX_LYRICS_CHARS,
  checkRateLimitD1,
  clientIp,
  field,
  json,
  parseBody,
  sha256Hex
} from "./lib/http.js";
import { ensureD1Schema } from "./db/schema.js";
import { getSetting, notify } from "./lib/telegram.js";

const LYRICS_RATE_LIMIT_PER_HOUR = 30;
const LYRICS_REQUEST_RATE_LIMIT_PER_HOUR = 20;
const LRC_TIMESTAMP_RE = /\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]/;

export function normalizeLyricsTrackKey(title, artist) {
  const clean = (s) =>
    String(s || "")
      .toLowerCase()
      .replace(/[\(\[\{][^\)\]\}]*[\)\]\}]/g, " ")
      .replace(/[^a-z0-9\u0600-\u06FF]+/g, " ")
      .trim();
  const t = clean(title);
  const a = clean(artist);
  return a ? `${a}::${t}` : t;
}

export function hasLrcTimestamps(content) {
  return LRC_TIMESTAMP_RE.test(String(content || ""));
}

export function normalizeLyricsEntry(raw) {
  if (!raw || typeof raw !== "object") return null;
  const lrcContent = String(raw.lrcContent ?? raw.lrc_content ?? "");
  if (!lrcContent) return null;
  return {
    title: String(raw.title || ""),
    artist: String(raw.artist || ""),
    album: String(raw.album || ""),
    durationMs: Math.max(0, Number(raw.durationMs ?? raw.duration_ms) || 0),
    lrcContent,
    synced: Boolean(raw.synced) && hasLrcTimestamps(lrcContent),
    contributorCount: Math.max(1, Number(raw.contributorCount ?? raw.contributor_count) || 1),
    updatedAtMs: Math.max(0, Number(raw.updatedAtMs ?? raw.updated_at_ms) || 0)
  };
}

export async function deleteLyricsKvCache(env, trackKey) {
  if (!env?.INSTALLS || !trackKey) return;
  try {
    await env.INSTALLS.delete(`cs_lyrics:${trackKey}`);
  } catch {
    // Non-fatal
  }
}

export async function upsertLiveLyric(env, {
  trackKey,
  title,
  artist = "",
  album = "",
  durationMs = 0,
  lrcContent,
  source = "community",
  locked = 1,
  status = "live",
  adminEdited = false,
  incrementContributor = false,
  oldTrackKey = ""
}) {
  const db = env.DB;
  await ensureD1Schema(db);
  const now = Date.now();
  const synced = hasLrcTimestamps(lrcContent) ? 1 : 0;
  const existing = await db.prepare(
    `SELECT track_key, contributor_count, created_at_ms FROM crowdsourced_lyrics WHERE track_key = ?1 LIMIT 1`
  ).bind(trackKey).first();

  const contributorCount = existing
    ? (Number(existing.contributor_count) || 1) + (incrementContributor ? 1 : 0)
    : 1;
  const createdAtMs = existing && Number(existing.created_at_ms) > 0 ? Number(existing.created_at_ms) : now;

  await db.prepare(
    `INSERT INTO crowdsourced_lyrics (
       track_key, title, artist, album, duration_ms, lrc_content, synced,
       contributor_count, updated_at_ms, status, locked, source, admin_edited_at_ms, created_at_ms
     ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14)
     ON CONFLICT(track_key) DO UPDATE SET
       title = excluded.title,
       artist = excluded.artist,
       album = excluded.album,
       duration_ms = excluded.duration_ms,
       lrc_content = excluded.lrc_content,
       synced = excluded.synced,
       contributor_count = excluded.contributor_count,
       updated_at_ms = excluded.updated_at_ms,
       status = excluded.status,
       locked = excluded.locked,
       source = excluded.source,
       admin_edited_at_ms = CASE WHEN excluded.admin_edited_at_ms > 0 THEN excluded.admin_edited_at_ms ELSE crowdsourced_lyrics.admin_edited_at_ms END`
  ).bind(
    trackKey,
    title,
    artist,
    album,
    durationMs,
    lrcContent,
    synced,
    contributorCount,
    now,
    status,
    locked ? 1 : 0,
    source,
    adminEdited ? now : 0,
    createdAtMs
  ).run();

  if (oldTrackKey && oldTrackKey !== trackKey) {
    await db.prepare(`DELETE FROM crowdsourced_lyrics WHERE track_key = ?1`).bind(oldTrackKey).run();
    await deleteLyricsKvCache(env, oldTrackKey);
  }
  // Always clear KV fallback so lookups cannot return a stale copy.
  await deleteLyricsKvCache(env, trackKey);

  // Fulfill any open request for this track
  await db.prepare(
    `UPDATE lyrics_requests SET status = 'fulfilled', fulfilled_at_ms = ?1
     WHERE track_key = ?2 AND status = 'open'`
  ).bind(now, trackKey).run();

  return { trackKey, synced: Boolean(synced), contributorCount, updatedAtMs: now };
}

export async function insertLyricsSubmission(env, {
  title,
  artist = "",
  album = "",
  durationMs = 0,
  lrcContent,
  source = "community",
  submitterHash = "",
  allowAutoApprove = true
}) {
  const db = env.DB;
  await ensureD1Schema(db);
  const trackKey = normalizeLyricsTrackKey(title, artist);
  if (!trackKey) return { error: "invalid track key", status: 400 };
  const synced = hasLrcTimestamps(lrcContent);
  const contentHash = (await sha256Hex(lrcContent.replace(/\r\n/g, "\n").trim())).slice(0, 32);
  const now = Date.now();

  const live = await db.prepare(
    `SELECT track_key, lrc_content, locked, status FROM crowdsourced_lyrics WHERE track_key = ?1 LIMIT 1`
  ).bind(trackKey).first();

  if (live && Number(live.locked) === 1 && live.status === "live") {
    const liveHash = (await sha256Hex(String(live.lrc_content || "").replace(/\r\n/g, "\n").trim())).slice(0, 32);
    if (liveHash === contentHash) {
      return { ok: true, status: "ignored_locked", trackKey, synced };
    }
  }

  const existingSub = await db.prepare(
    `SELECT id, submit_count, status FROM lyrics_submissions WHERE track_key = ?1 AND content_hash = ?2 LIMIT 1`
  ).bind(trackKey, contentHash).first();

  let submissionId;
  let submitCount = 1;
  if (existingSub) {
    submitCount = (Number(existingSub.submit_count) || 1) + 1;
    submissionId = existingSub.id;
    await db.prepare(
      `UPDATE lyrics_submissions SET
         submit_count = ?1,
         updated_at_ms = ?2,
         album = CASE WHEN ?3 != '' THEN ?3 ELSE album END,
         duration_ms = CASE WHEN ?4 > 0 THEN ?4 ELSE duration_ms END
       WHERE id = ?5`
    ).bind(submitCount, now, album, durationMs, submissionId).run();
    if (existingSub.status === "approved") {
      return { ok: true, status: "approved", submissionId, trackKey, synced, submitCount };
    }
  } else {
    const ins = await db.prepare(
      `INSERT INTO lyrics_submissions (
         track_key, title, artist, album, duration_ms, lrc_content, content_hash,
         synced, source, submit_count, submitter_hash, created_at_ms, updated_at_ms, status
       ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, 1, ?10, ?11, ?11, 'pending')`
    ).bind(
      trackKey,
      title,
      artist,
      album,
      durationMs,
      lrcContent,
      contentHash,
      synced ? 1 : 0,
      source,
      submitterHash,
      now
    ).run();
    submissionId = ins?.meta?.last_row_id || null;
  }

  // Optional auto-approve: never for auto_pipeline, default OFF, requires synced + no live row + submit_count >= 2
  if (allowAutoApprove && source !== "auto_pipeline") {
    const autoApprove = Boolean(await getSetting(db, "lyrics_auto_approve", false));
    if (autoApprove && synced && !live && submitCount >= 2 && submissionId) {
      await upsertLiveLyric(env, {
        trackKey,
        title,
        artist,
        album,
        durationMs,
        lrcContent,
        source: "community_auto",
        locked: 0,
        status: "live"
      });
      await db.prepare(
        `UPDATE lyrics_submissions SET status = 'approved', reviewed_at_ms = ?1, review_note = 'auto-approved' WHERE id = ?2`
      ).bind(now, submissionId).run();
      return { ok: true, status: "approved", submissionId, trackKey, synced, submitCount, autoApproved: true };
    }
  }

  if (!existingSub) {
    await notify(
      env,
      db,
      "lyrics_submission",
      `New Lyrics Submission (${synced ? "synced" : "plain"})\n${artist ? `${artist} — ` : ""}${title}\nSource: ${source}`
    );
  }

  return { ok: true, status: "pending", submissionId, trackKey, synced, submitCount };
}

export async function handleLyricsContribute(request, env) {
  const parsed = await parseBody(request, MAX_BODY_LYRICS);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const title = field(body.title, 120);
  const artist = field(body.artist, 120);
  const album = field(body.album, 120);
  const durationMs = Math.max(0, Number(body.durationMs) || 0);
  const lrcContent = typeof body.lrcContent === "string" ? body.lrcContent.trim() : "";

  if (!title || lrcContent.length < 16) {
    return json({ error: "title and lyrics content required" }, 400);
  }
  if (lrcContent.length > MAX_LYRICS_CHARS) {
    return json({ error: "lyrics exceed 32KB limit" }, 413);
  }

  const ip = clientIp(request);
  const hourBucket = Math.floor(Date.now() / 3600000);
  const ipHash = (await sha256Hex(`${ip}:${hourBucket}`)).slice(0, 32);

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const rl = await checkRateLimitD1(env.DB, `lyrics:${ipHash}`, LYRICS_RATE_LIMIT_PER_HOUR, 3600000);
    if (!rl.allowed) return json({ error: "rate limit exceeded" }, 429);

    const submitterHash = (await sha256Hex(`sub:${ip}`)).slice(0, 24);
    const result = await insertLyricsSubmission(env, {
      title,
      artist,
      album,
      durationMs,
      lrcContent,
      source: "community",
      submitterHash,
      allowAutoApprove: true
    });
    if (result.error) return json({ error: result.error }, result.status || 400);
    return json(result);
  }

  // Fallback without DB (legacy minimal test)
  if (env.INSTALLS) {
    const rlKey = `rl:lyrics:${ipHash}`;
    const cur = Number(await env.INSTALLS.get(rlKey)) || 0;
    if (cur >= LYRICS_RATE_LIMIT_PER_HOUR) return json({ error: "rate limit exceeded" }, 429);
    await env.INSTALLS.put(rlKey, String(cur + 1), { expirationTtl: 3700 });
  }
  const trackKey = normalizeLyricsTrackKey(title, artist);
  if (!trackKey) return json({ error: "invalid track key" }, 400);
  const synced = hasLrcTimestamps(lrcContent);
  return json({ ok: true, status: "pending", trackKey, synced });
}

export async function handleLyricsRequest(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const title = field(body.title, 120);
  const artist = field(body.artist, 120);
  const album = field(body.album, 120);
  const durationMs = Math.max(0, Number(body.durationMs) || 0);
  if (!title) return json({ error: "title required" }, 400);

  const trackKey = normalizeLyricsTrackKey(title, artist);
  if (!trackKey) return json({ error: "invalid track key" }, 400);

  const ip = clientIp(request);
  const hourBucket = Math.floor(Date.now() / 3600000);
  const rlKey = `lyrics_req:${(await sha256Hex(`${ip}:${hourBucket}`)).slice(0, 24)}`;
  const rl = await checkRateLimitD1(env.DB, rlKey, LYRICS_REQUEST_RATE_LIMIT_PER_HOUR, 3600000);
  if (!rl.allowed) return json({ error: "rate limit exceeded" }, 429);

  // If live lyrics already exist, return available right away
  const live = await env.DB.prepare(
    `SELECT track_key FROM crowdsourced_lyrics WHERE track_key = ?1 AND status = 'live' LIMIT 1`
  ).bind(trackKey).first();
  if (live) {
    return json({ ok: true, status: "available", trackKey, requestCount: 0 });
  }

  const now = Date.now();
  const voterHash = (await sha256Hex(`${ip}|${trackKey}`)).slice(0, 32);
  const vote = await env.DB.prepare(
    `INSERT OR IGNORE INTO lyrics_request_voters (track_key, voter_hash) VALUES (?1, ?2)`
  ).bind(trackKey, voterHash).run();
  const isNewVoter = (vote?.meta?.changes ?? 0) > 0;

  const existing = await env.DB.prepare(
    `SELECT request_count, status FROM lyrics_requests WHERE track_key = ?1 LIMIT 1`
  ).bind(trackKey).first();

  if (!existing) {
    await env.DB.prepare(
      `INSERT INTO lyrics_requests (
         track_key, title, artist, album, duration_ms, request_count,
         first_requested_ms, last_requested_ms, status
       ) VALUES (?1, ?2, ?3, ?4, ?5, 1, ?6, ?6, 'open')`
    ).bind(trackKey, title, artist, album, durationMs, now).run();
    await notify(env, env.DB, "lyrics_request", `Lyrics Request\n${artist ? `${artist} — ` : ""}${title}`);
    return json({ ok: true, status: "open", trackKey, requestCount: 1 });
  }

  let requestCount = Number(existing.request_count) || 1;
  if (isNewVoter) {
    requestCount += 1;
    await env.DB.prepare(
      `UPDATE lyrics_requests SET request_count = request_count + 1, last_requested_ms = ?1 WHERE track_key = ?2`
    ).bind(now, trackKey).run();
  }
  return json({ ok: true, status: existing.status || "open", trackKey, requestCount });
}

export async function handleLyricsLookup(url, env) {
  const title = field(url.searchParams.get("title") || "", 120);
  const artist = field(url.searchParams.get("artist") || "", 120);
  if (!title) return json({ found: false }, 400);
  const trackKey = normalizeLyricsTrackKey(title, artist);
  const titleOnlyKey = normalizeLyricsTrackKey(title, "");

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const row = (await env.DB.prepare(
      `SELECT title, artist, album, duration_ms, lrc_content, synced, contributor_count, status
       FROM crowdsourced_lyrics
       WHERE (track_key = ?1 OR track_key = ?2)
       ORDER BY CASE WHEN track_key = ?1 THEN 0 ELSE 1 END,
         CASE WHEN status = 'live' THEN 0 ELSE 1 END,
         synced DESC,
         LENGTH(lrc_content) DESC,
         contributor_count DESC,
         updated_at_ms DESC
       LIMIT 1`
    ).bind(trackKey, titleOnlyKey).first()) || null;
    if (row) {
      if (row.status !== "live") {
        // Explicitly hidden by admin — do not fall back to KV
        return json({ found: false });
      }
      return json({
        found: true,
        title: row.title,
        artist: row.artist,
        album: row.album,
        durationMs: row.duration_ms,
        lrcContent: row.lrc_content,
        synced: hasLrcTimestamps(row.lrc_content),
        contributorCount: row.contributor_count
      });
    }
  }

  if (env.INSTALLS) {
    const hit = await env.INSTALLS.get(`cs_lyrics:${trackKey}`, { type: "json" })
      || await env.INSTALLS.get(`cs_lyrics:${titleOnlyKey}`, { type: "json" });
    if (hit && hit.lrcContent) {
      return json({ found: true, ...hit, synced: hasLrcTimestamps(hit.lrcContent) });
    }
  }
  return json({ found: false });
}

export function splitTrackLabel(label) {
  const s = String(label || "").trim();
  const idx = s.indexOf(" — ");
  if (idx >= 0) {
    return { artist: s.slice(0, idx).trim(), title: s.slice(idx + 3).trim() };
  }
  const idx2 = s.indexOf(" - ");
  if (idx2 >= 0) {
    return { artist: s.slice(0, idx2).trim(), title: s.slice(idx2 + 3).trim() };
  }
  return { artist: "", title: s };
}

export async function computeLyricsRadar(db, limit = 100) {
  await ensureD1Schema(db);
  const [weeklyRes, recoRes, liveRes, reqRes] = await Promise.all([
    db.prepare(
      `SELECT track_label, SUM(plays) AS plays FROM weekly_tracks
       GROUP BY track_label ORDER BY plays DESC LIMIT 300`
    ).all(),
    db.prepare(
      `SELECT t.track_key, t.title, t.artist, t.album, t.duration_ms, COUNT(i.event_id) AS interactions
       FROM reco_tracks t
       JOIN reco_interactions i ON i.track_key = t.track_key
       GROUP BY t.track_key ORDER BY interactions DESC LIMIT 200`
    ).all(),
    db.prepare(`SELECT track_key FROM crowdsourced_lyrics WHERE status = 'live'`).all(),
    db.prepare(`SELECT track_key, request_count, status FROM lyrics_requests`).all()
  ]);

  const liveKeys = new Set((liveRes?.results || []).map((r) => r.track_key));
  const reqMap = new Map();
  for (const r of reqRes?.results || []) {
    reqMap.set(r.track_key, { requestCount: Number(r.request_count) || 0, status: r.status });
  }

  const byKey = new Map();
  for (const r of weeklyRes?.results || []) {
    const { artist, title } = splitTrackLabel(r.track_label);
    if (!title) continue;
    const key = normalizeLyricsTrackKey(title, artist);
    if (!key || liveKeys.has(key)) continue;
    const cur = byKey.get(key) || {
      trackKey: key,
      title,
      artist,
      album: "",
      durationMs: 0,
      weeklyPlays: 0,
      recoInteractions: 0,
      requestCount: reqMap.get(key)?.requestCount || 0,
      requestStatus: reqMap.get(key)?.status || ""
    };
    cur.weeklyPlays += Number(r.plays) || 0;
    byKey.set(key, cur);
  }
  for (const r of recoRes?.results || []) {
    if (!r.title) continue;
    const key = normalizeLyricsTrackKey(r.title, r.artist);
    if (!key || liveKeys.has(key)) continue;
    const cur = byKey.get(key) || {
      trackKey: key,
      title: r.title,
      artist: r.artist || "",
      album: r.album || "",
      durationMs: Number(r.duration_ms) || 0,
      weeklyPlays: 0,
      recoInteractions: 0,
      requestCount: reqMap.get(key)?.requestCount || 0,
      requestStatus: reqMap.get(key)?.status || ""
    };
    cur.recoInteractions += Number(r.interactions) || 0;
    if (!cur.album && r.album) cur.album = r.album;
    if (!cur.durationMs && r.duration_ms) cur.durationMs = Number(r.duration_ms) || 0;
    byKey.set(key, cur);
  }

  const items = Array.from(byKey.values())
    .map((item) => ({
      ...item,
      score: item.weeklyPlays * 2 + item.recoInteractions + item.requestCount * 15
    }))
    .sort((a, b) => b.score - a.score)
    .slice(0, limit);

  return items;
}
