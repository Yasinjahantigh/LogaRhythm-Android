/**
 * LogaRhythm backend worker (Cloudflare Worker + KV + Telegram Bot notifications).
 *
 * Routes:
 *   POST /hit               1-time anonymous install counter
 *   GET  /stats             Aggregated public install stats JSON
 *   GET  /badge             shields.io JSON badge
 *   GET  /releases          Release Radar (iTunes Artist Lookup + Deezer Artist Albums, sorted desc by releaseDate)
 *   POST /crash             Sanitized crash report -> KV (30d TTL) + Telegram alert
 *   POST /report            Shake-to-report bug -> KV (30d TTL) + Telegram alert
 *   POST /feedback          In-app Suggestions -> KV (30d TTL) + Telegram alert
 *   POST /listening-weekly  Anonymous weekly play summary -> KV aggregate + Telegram alert
 *   POST /sync/pair         Create / join / invite / leave Sync room (Durable Object)
 *   POST /sync/push         Push device listening state, history & metadata library snapshot
 *   GET  /sync/pull         Pull Sync room snapshot & pending remote commands
 *   POST /sync/jam          Host / update / stop Live Jam session
 *   GET  /sync/jam          Poll Live Jam session (strongly consistent)
 *   POST /sync/command      Send remote playback command / handoff to a paired device
 *   GET  /spotify/playlist  Extract public Spotify playlist / album tracklist via embed
 *   POST /lyrics/contribute Anonymous crowdsourced lyrics submission (rate-limited, size-capped)
 *   GET  /lyrics/lookup     Lookup crowdsourced lyrics
 *   POST /account/create    Create passwordless Offline-First account with Recovery Code (D1)
 *   POST /account/recover   Recover account via Recovery Code -> new device authToken (D1)
 *   POST /account/sync      Delta sync playlists, favorites, playEvents & trackTags (D1)
 *   GET  /admin/*           ADMIN_TOKEN-protected endpoints (/admin/summary, /admin/crashes, /admin/reports, /admin/feedback, /admin/weekly)
 *   GET  /                  Minimal public install counter dashboard
 */

const MAX_BODY_SMALL = 4096;
const MAX_BODY_REPORT = 24576;
const MAX_BODY_LYRICS = 40960;
const MAX_LYRICS_CHARS = 32000;
const LYRICS_RATE_LIMIT_PER_HOUR = 30;
const MAX_FIELD = 64;
const DAY_MS = 24 * 60 * 60 * 1000;
const TTL_30_DAYS = 30 * 24 * 60 * 60;
const TTL_90_DAYS = 90 * 24 * 60 * 60;

const MAX_BODY_RECO = 262144;
const RECO_MAX_EVENTS = 200;
const RECO_RATE_LIMIT_PER_HOUR = 120;
const RECO_RETENTION_DAYS = 365;
const RECO_MIN_TRACK_CONTRIBUTORS = 5;

const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, POST, OPTIONS",
  "access-control-allow-headers": "content-type, authorization, x-admin-token"
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });

    if (url.pathname === "/hit" && request.method === "POST") return hit(request, env);
    if (url.pathname === "/stats" && request.method === "GET") return stats(env);
    if (url.pathname === "/badge" && request.method === "GET") return badge(env);
    if (url.pathname === "/releases" && request.method === "GET") return releases(url);
    if (url.pathname === "/crash" && request.method === "POST") return submitCrash(request, env);
    if (url.pathname === "/report" && request.method === "POST") return submitReport(request, env);
    if (url.pathname === "/feedback" && request.method === "POST") return submitFeedback(request, env);
    if (url.pathname === "/listening-weekly" && request.method === "POST") return submitWeeklyListening(request, env);

    if (url.pathname === "/sync/pair" && request.method === "POST") return handleSyncPair(request, env);
    if (url.pathname === "/sync/push" && request.method === "POST") return handleSyncPush(request, env);
    if (url.pathname === "/sync/pull" && request.method === "GET") return handleSyncPull(url, request, env);
    if (url.pathname === "/sync/jam" && request.method === "POST") return handleSyncJamPost(request, env);
    if (url.pathname === "/sync/jam" && request.method === "GET") return handleSyncJamGet(url, request, env);
    if (url.pathname === "/sync/command" && request.method === "POST") return handleSyncCommand(request, env);
    if (url.pathname === "/sync/command/ack" && request.method === "POST") return handleSyncCommandAck(request, env);
    if (url.pathname === "/sync/cursor/ack" && request.method === "POST") return handleSyncCursorAck(request, env);

    if (url.pathname === "/spotify/playlist" && request.method === "GET") return handleSpotifyPlaylist(url, env);
    if (url.pathname === "/lyrics/contribute" && request.method === "POST") return handleLyricsContribute(request, env);
    if (url.pathname === "/lyrics/lookup" && request.method === "GET") return handleLyricsLookup(url, env);

    if (url.pathname === "/account/create" && request.method === "POST") return handleAccountCreate(request, env);
    if (url.pathname === "/account/recover" && request.method === "POST") return handleAccountRecover(request, env);
    if (url.pathname === "/account/sync" && request.method === "POST") return handleAccountSync(request, env);

    // Collective learning: anonymous, consent-gated, never routed through Sync.
    if (url.pathname === "/reco/enroll" && request.method === "POST") return handleRecoEnroll(request, env);
    if (url.pathname === "/reco/contribute" && request.method === "POST") return handleRecoContribute(request, env);
    if (url.pathname === "/reco/optout" && request.method === "POST") return handleRecoOptOut(request, env);
    if (url.pathname === "/reco/neighbors" && request.method === "GET") return handleRecoNeighbors(url, env);

    if ((url.pathname === "/admin" || url.pathname === "/admin/") && request.method === "GET") {
      return adminDashboard();
    }
    if (url.pathname.startsWith("/admin/") && request.method === "GET") {
      return handleAdmin(url, request, env);
    }
    if (url.pathname.startsWith("/admin/") && request.method === "POST") {
      return handleAdmin(url, request, env);
    }

    if (url.pathname === "/" && request.method === "GET") return dashboard(env);
    return json({ error: "not found" }, 404);
  },

  /**
   * Daily retention job. Recommendation interactions are deleted after one year so the table
   * cannot grow without bound. Account and lyrics data are untouched.
   */
  async scheduled(event, env, ctx) {
    if (!env.DB) return;
    ctx.waitUntil((async () => {
      await ensureD1Schema(env.DB);
      const cutoff = Date.now() - RECO_RETENTION_DAYS * DAY_MS;
      await env.DB.prepare(`DELETE FROM reco_interactions WHERE event_ts < ?1`).bind(cutoff).run();
      const weeklyCutoff = Date.now() - TTL_90_DAYS * 1000;
      await env.DB.batch([
        env.DB.prepare(`DELETE FROM weekly_submissions WHERE expires_at_ms < ?1`).bind(weeklyCutoff),
        env.DB.prepare(`DELETE FROM weekly_tracks WHERE updated_at_ms < ?1`).bind(weeklyCutoff),
        env.DB.prepare(`DELETE FROM weekly_stats WHERE updated_at_ms < ?1`).bind(weeklyCutoff)
      ]);
      if (env.INSTALLS) {
        await env.INSTALLS.put("reco:last_cleanup", String(Date.now()), { expirationTtl: 7 * 24 * 3600 });
      }
    })());
  }
};

async function parseBody(request, maxBytes) {
  const text = await request.text();
  if (text.length > maxBytes) {
    return { error: json({ error: "too large" }, 413) };
  }
  try {
    return { data: JSON.parse(text) };
  } catch {
    return { error: json({ error: "bad json" }, 400) };
  }
}

async function hit(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const installId = field(data.installId, 64);
  if (!/^[0-9a-f-]{16,64}$/i.test(installId)) return json({ error: "bad id" }, 400);

  const key = `install:${installId}`;
  const existing = await env.INSTALLS.getWithMetadata(key, { type: "json" });
  const nowIso = new Date().toISOString();
  const prevMeta = existing.metadata || (existing.value && typeof existing.value === "object" ? existing.value : null);

  const channel = field(data.channel, 24).toLowerCase() || "github";
  const record = {
    version: field(data.version, 24),
    code: Number.isFinite(Number(data.code)) ? Number(data.code) : 0,
    channel,
    firstSeen: prevMeta?.firstSeen || prevMeta?.at || nowIso,
    lastSeen: nowIso
  };

  await env.INSTALLS.put(key, "1", { metadata: record });
  return json({ ok: true, existing: Boolean(prevMeta) });
}

async function computeStats(env) {
  let cursor = undefined;
  let totalKeys = 0;
  let active24h = 0;
  let active7d = 0;
  let active30d = 0;
  const versionCounts = new Map();
  const channelCounts = new Map();
  const now = Date.now();

  do {
    const page = await env.INSTALLS.list({ prefix: "install:", cursor, limit: 1000 });
    totalKeys += page.keys.length;
    for (const entry of page.keys) {
      const m = entry.metadata;
      if (!m) continue;
      const last = Date.parse(m.lastSeen || m.at || "");
      if (Number.isFinite(last)) {
        const age = now - last;
        if (age <= DAY_MS) active24h++;
        if (age <= 7 * DAY_MS) active7d++;
        if (age <= 30 * DAY_MS) active30d++;
      }
      if (m.version) versionCounts.set(m.version, (versionCounts.get(m.version) || 0) + 1);
      const ch = m.channel || "github";
      channelCounts.set(ch, (channelCounts.get(ch) || 0) + 1);
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);

  const legacyTotal = parseInt((await env.INSTALLS.get("total")) ?? "0", 10) || 0;
  const installs = Math.max(totalKeys, legacyTotal);

  const versions = [...versionCounts.entries()]
    .map(([version, count]) => ({ version, count }))
    .sort((a, b) => b.count - a.count)
    .slice(0, 25);

  const channels = [...channelCounts.entries()]
    .map(([channel, count]) => ({ channel, count }))
    .sort((a, b) => b.count - a.count);

  return { installs, active24h, active7d, active30d, versions, channels };
}

async function stats(env) {
  return json(await computeStats(env));
}

async function badge(env) {
  const { installs } = await computeStats(env);
  return json({
    schemaVersion: 1,
    label: "installs",
    message: String(installs),
    color: "2ea44f"
  });
}

async function dashboard(env) {
  const s = await computeStats(env);
  const esc = (v) => String(v).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c]));
  const versionRows = s.versions.map((v) => `<tr><td>v${esc(v.version)}</td><td>${v.count}</td></tr>`).join("");
  const channelRows = s.channels.map((c) => `<tr><td>${esc(c.channel)}</td><td>${c.count}</td></tr>`).join("");
  const html = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>LogaRhythm Installs</title>
<style>body{font-family:system-ui,sans-serif;background:#0e1013;color:#f3f4f6;margin:0;padding:24px;max-width:760px;margin:auto}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:12px;margin:16px 0}
.card{background:#181b20;border-radius:14px;padding:16px}.num{font-size:28px;font-weight:700;color:#f4b266}
table{width:100%;border-collapse:collapse;background:#181b20;border-radius:14px;overflow:hidden;margin-top:12px}
td,th{padding:10px 14px;text-align:left;border-bottom:1px solid #262930}th{color:#9ca3af;font-size:12px;text-transform:uppercase}
</style></head><body><h1>LogaRhythm Install Stats</h1>
<div class="grid">
  <div class="card"><div>Total Unique</div><div class="num">${s.installs}</div></div>
  <div class="card"><div>Active 7d</div><div class="num">${s.active7d}</div></div>
  <div class="card"><div>Active 30d</div><div class="num">${s.active30d}</div></div>
</div>
<h2>Versions</h2><table><tr><th>Version</th><th>Users</th></tr>${versionRows || "<tr><td colspan=2>No data yet</td></tr>"}</table>
<h2>Channels</h2><table><tr><th>Channel</th><th>Users</th></tr>${channelRows || "<tr><td colspan=2>No data yet</td></tr>"}</table>
</body></html>`;
  return new Response(html, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } });
}

/**
 * Release Radar endpoint:
 * 1) Resolves canonical artist ID on iTunes (`entity=musicArtist`), then queries `/lookup?entity=song&sort=recent`
 *    and `/lookup?entity=album&sort=recent` so tracks/singles carry accurate ISO-8601 `releaseDate`.
 * 2) Resolves canonical artist ID on Deezer and queries `/artist/{id}/albums` for accurate `release_date`.
 * 3) Deduplicates and sorts strictly descending by releaseDate timestamp.
 */
async function releases(url) {
  const artist = field(url.searchParams.get("artist") || "", 80);
  if (!artist) return json({ error: "missing artist" }, 400);

  const q = normalizeArtist(artist);
  const headers = {
    accept: "application/json",
    "user-agent": "LogaRhythm/2.1 (ReleaseRadar)"
  };

  const collected = [];

  // 1. iTunes canonical artist lookup
  try {
    const artistSearchUrl = `https://itunes.apple.com/search?term=${encodeURIComponent(artist)}&entity=musicArtist&limit=5`;
    const artistResp = await fetch(artistSearchUrl, {
      headers,
      cf: { cacheTtl: 1800, cacheEverything: true }
    });
    if (artistResp.ok) {
      const artistJson = await artistResp.json();
      const artistHits = Array.isArray(artistJson?.results) ? artistJson.results : [];
      const matchedArtist = artistHits.find((a) => artistMatches(a?.artistName, q));
      if (matchedArtist?.artistId) {
        const artistId = matchedArtist.artistId;
        const [songsResp, albumsResp] = await Promise.all([
          fetch(`https://itunes.apple.com/lookup?id=${artistId}&entity=song&limit=25&sort=recent`, {
            headers,
            cf: { cacheTtl: 1800, cacheEverything: true }
          }),
          fetch(`https://itunes.apple.com/lookup?id=${artistId}&entity=album&limit=15&sort=recent`, {
            headers,
            cf: { cacheTtl: 1800, cacheEverything: true }
          })
        ]);

        if (songsResp.ok) {
          const body = await songsResp.json();
          const raw = Array.isArray(body?.results) ? body.results : [];
          for (const item of raw) {
            if (!item || item.wrapperType !== "track" || !item.trackId || !item.trackName) continue;
            if (!artistMatches(item.artistName, q)) continue;
            const releaseDate = String(item.releaseDate || "").trim();
            if (!releaseDate) continue;
            collected.push({
              id: `it_${item.trackId}`,
              title: String(item.trackName),
              artist: String(item.artistName || matchedArtist.artistName || artist),
              album: String(item.collectionName || ""),
              artworkUrl: String(item.artworkUrl100 || "").replace("100x100bb", "600x600bb"),
              durationMs: Number(item.trackTimeMillis || 0),
              releaseDate,
              trackViewUrl: String(item.trackViewUrl || item.collectionViewUrl || "")
            });
          }
        }

        if (albumsResp.ok) {
          const body = await albumsResp.json();
          const raw = Array.isArray(body?.results) ? body.results : [];
          for (const item of raw) {
            if (!item || item.wrapperType !== "collection" || !item.collectionId || !item.collectionName) continue;
            if (!artistMatches(item.artistName, q)) continue;
            const releaseDate = String(item.releaseDate || "").trim();
            if (!releaseDate) continue;
            collected.push({
              id: `it_alb_${item.collectionId}`,
              title: String(item.collectionName),
              artist: String(item.artistName || matchedArtist.artistName || artist),
              album: String(item.collectionName),
              artworkUrl: String(item.artworkUrl100 || "").replace("100x100bb", "600x600bb"),
              durationMs: 0,
              releaseDate,
              collectionViewUrl: String(item.collectionViewUrl || "")
            });
          }
        }
      }
    }
  } catch {
    // Fall through cleanly to Deezer
  }

  // 2. Deezer canonical artist albums (also gives accurate release_date)
  try {
    const artistSearchUrl = `https://api.deezer.com/search/artist?q=${encodeURIComponent(artist)}&limit=5`;
    const artistResp = await fetch(artistSearchUrl, {
      headers,
      cf: { cacheTtl: 1800, cacheEverything: true }
    });
    if (artistResp.ok) {
      const artistBody = await artistResp.json();
      const artistHits = Array.isArray(artistBody?.data) ? artistBody.data : [];
      const matched = artistHits.find((a) => artistMatches(a?.name, q));
      if (matched?.id) {
        const albumsUrl = `https://api.deezer.com/artist/${matched.id}/albums?limit=25`;
        const albumsResp = await fetch(albumsUrl, {
          headers,
          cf: { cacheTtl: 1800, cacheEverything: true }
        });
        if (albumsResp.ok) {
          const albumsBody = await albumsResp.json();
          const albumsRaw = Array.isArray(albumsBody?.data) ? albumsBody.data : [];
          for (const item of albumsRaw) {
            if (!item || !item.id || !item.title) continue;
            const releaseDate = String(item.release_date || "").trim();
            if (!releaseDate) continue;
            collected.push({
              id: `dz_alb_${item.id}`,
              title: String(item.title),
              artist: String(matched.name || artist),
              album: String(item.title),
              artworkUrl: String(item.cover_xl || item.cover_big || item.cover_medium || ""),
              durationMs: 0,
              releaseDate,
              collectionViewUrl: String(item.link || "")
            });
          }
        }
      }
    }
  } catch {
    // Keep collected iTunes items if Deezer fails
  }

  // Deduplicate by normalized artist + title, keeping earliest-parsed most-precise timestamp
  const byKey = new Map();
  for (const item of collected) {
    const key = `${normalizeArtist(item.artist)}::${normalizeArtist(item.title)}`;
    const ts = Date.parse(item.releaseDate);
    if (!Number.isFinite(ts)) continue;
    const prev = byKey.get(key);
    if (!prev || ts > prev._ts || (ts === prev._ts && item.durationMs > prev.durationMs)) {
      byKey.set(key, { ...item, _ts: ts });
    }
  }

  const sorted = [...byKey.values()]
    .sort((a, b) => b._ts - a._ts)
    .slice(0, 30)
    .map(({ _ts, ...rest }) => rest);

  return new Response(JSON.stringify({ tracks: sorted }), {
    status: 200,
    headers: { ...CORS, "content-type": "application/json; charset=utf-8", "cache-control": "public, max-age=1800" }
  });
}

async function submitCrash(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_REPORT);
  if (error) return error;

  const entry = {
    type: "crash",
    at: new Date().toISOString(),
    installId: field(data.installId, 64),
    version: field(data.version, 24),
    code: Number(data.code || 0),
    channel: field(data.channel, 24) || "github",
    exceptionType: field(data.exceptionType, 120),
    message: sanitizeMultiline(data.message, 600),
    stackTrace: sanitizeMultiline(data.stackTrace, 6000),
    recentLogs: sanitizeMultiline(data.recentLogs, 6000),
    androidVersion: field(data.androidVersion, 24),
    abi: field(data.abi, 24)
  };
  if (!entry.exceptionType && !entry.stackTrace) return json({ error: "missing crash data" }, 400);

  const key = `crash:${Date.now()}:${crypto.randomUUID().slice(0, 8)}`;
  await env.INSTALLS.put(key, JSON.stringify(entry), {
    expirationTtl: TTL_30_DAYS,
    metadata: {
      at: entry.at,
      version: entry.version,
      channel: entry.channel,
      exceptionType: entry.exceptionType,
      message: entry.message.slice(0, 140)
    }
  });

  const tgText = [
    `💥 LogaRhythm Crash (${entry.channel} v${entry.version})`,
    `Exception: ${entry.exceptionType}`,
    entry.message ? `Message: ${entry.message.slice(0, 280)}` : "",
    `Android: ${entry.androidVersion || "?"} (${entry.abi || "?"})`,
    entry.stackTrace ? `\nStack:\n${entry.stackTrace.slice(0, 1200)}` : ""
  ].filter(Boolean).join("\n");
  await sendTelegram(env, tgText);

  return json({ ok: true, id: key });
}

async function submitReport(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_REPORT);
  if (error) return error;

  const description = sanitizeMultiline(data.description, 2500);
  if (!description) return json({ error: "missing description" }, 400);

  const entry = {
    type: "report",
    at: new Date().toISOString(),
    installId: field(data.installId, 64),
    version: field(data.version, 24),
    code: Number(data.code || 0),
    channel: field(data.channel, 24) || "github",
    device: field(data.device, 64),
    androidVersion: field(data.androidVersion, 24),
    category: field(data.category, 48) || "bug",
    description,
    contact: field(data.contact, 120),
    deviceSnapshot: sanitizeMultiline(data.deviceSnapshot, 4000),
    recentLogs: sanitizeMultiline(data.recentLogs, 8000)
  };

  const key = `report:${Date.now()}:${crypto.randomUUID().slice(0, 8)}`;
  await env.INSTALLS.put(key, JSON.stringify(entry), {
    expirationTtl: TTL_30_DAYS,
    metadata: {
      at: entry.at,
      version: entry.version,
      channel: entry.channel,
      category: entry.category,
      summary: description.slice(0, 140)
    }
  });

  const tgText = [
    `🫨 Shake Bug Report (${entry.channel} v${entry.version})`,
    `Category: ${entry.category}`,
    entry.device || entry.androidVersion ? `Device: ${entry.device || "?"} | Android ${entry.androidVersion || "?"}` : "",
    entry.contact ? `Contact: ${entry.contact}` : "",
    `\n${description.slice(0, 1200)}`,
    entry.deviceSnapshot ? `\nState:\n${entry.deviceSnapshot.slice(0, 1500)}` : "",
    entry.recentLogs ? `\nRecent logs (tail):\n${entry.recentLogs.slice(-800)}` : ""
  ].filter(Boolean).join("\n");
  await sendTelegram(env, tgText);

  return json({ ok: true, id: key });
}

async function submitFeedback(request, env) {
  const { data, error } = await parseBody(request, 8192);
  if (error) return error;

  const text = sanitizeMultiline(data.text, 2500);
  if (!text) return json({ error: "missing feedback text" }, 400);

  const entry = {
    type: "feedback",
    at: new Date().toISOString(),
    installId: field(data.installId, 64),
    version: field(data.version, 24),
    code: Number(data.code || 0),
    channel: field(data.channel, 24) || "github",
    category: field(data.category, 48) || "suggestion",
    text,
    contact: field(data.contact, 120)
  };

  const key = `feedback:${Date.now()}:${crypto.randomUUID().slice(0, 8)}`;
  await env.INSTALLS.put(key, JSON.stringify(entry), {
    expirationTtl: TTL_30_DAYS,
    metadata: {
      at: entry.at,
      version: entry.version,
      channel: entry.channel,
      category: entry.category,
      summary: text.slice(0, 140)
    }
  });

  const tgText = [
    `💡 User Suggestion (${entry.channel} v${entry.version})`,
    `Topic: ${entry.category}`,
    entry.contact ? `Contact: ${entry.contact}` : "",
    `\n${text.slice(0, 1800)}`
  ].filter(Boolean).join("\n");
  await sendTelegram(env, tgText);

  return json({ ok: true, id: key });
}

async function submitWeeklyListening(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const week = field(data.week, 16);
  const installId = field(data.installId, 64);
  if (!/^\d{4}-W\d{2}$/.test(week) || !/^[0-9a-f-]{16,64}$/i.test(installId)) {
    return json({ error: "bad weekly payload" }, 400);
  }

  const seenKey = `weekly_seen:${week}:${installId}`;
  const totalPlays = Math.max(0, Math.min(50000, Number(data.totalPlays || 0)));
  const totalMinutes = Math.max(0, Math.min(200000, Number(data.totalMinutes || 0)));
  const topTracksRaw = Array.isArray(data.topTracks) ? data.topTracks.slice(0, 5) : [];

  const weeklyKey = `weekly:${week}`;
  const now = Date.now();
  if (env.DB) {
    await ensureD1Schema(env.DB);
    const expiresAtMs = now + TTL_90_DAYS * 1000;
    const insertSeen = await env.DB.prepare(
      `INSERT OR IGNORE INTO weekly_submissions (week, install_id, expires_at_ms)
       VALUES (?1, ?2, ?3)`
    ).bind(week, installId, expiresAtMs).run();
    if (insertSeen?.meta?.changes === 0) {
      return json({ ok: true, deduplicated: true });
    }

    const writes = [
      env.DB.prepare(
        `INSERT INTO weekly_stats (week, reporters, total_plays, total_minutes, updated_at_ms)
         VALUES (?1, 1, ?2, ?3, ?4)
         ON CONFLICT(week) DO UPDATE SET
           reporters = weekly_stats.reporters + 1,
           total_plays = weekly_stats.total_plays + excluded.total_plays,
           total_minutes = weekly_stats.total_minutes + excluded.total_minutes,
           updated_at_ms = excluded.updated_at_ms`
      ).bind(week, totalPlays, totalMinutes, now)
    ];
    for (const t of topTracksRaw) {
      const title = field(t?.title, 60);
      const artist = field(t?.artist, 60);
      const plays = Math.max(1, Math.min(5000, Number(t?.plays || 1)));
      if (!title) continue;
      const label = artist ? `${artist} — ${title}` : title;
      writes.push(
        env.DB.prepare(
          `INSERT INTO weekly_tracks (week, track_label, plays, updated_at_ms)
           VALUES (?1, ?2, ?3, ?4)
           ON CONFLICT(week, track_label) DO UPDATE SET
             plays = weekly_tracks.plays + excluded.plays,
             updated_at_ms = excluded.updated_at_ms`
        ).bind(week, label, plays, now)
      );
    }
    for (let i = 0; i < writes.length; i += 80) {
      await env.DB.batch(writes.slice(i, i + 80));
    }

    const aggregate = await env.DB.prepare(
      `SELECT reporters, total_plays, total_minutes FROM weekly_stats WHERE week = ?1`
    ).bind(week).first();
    const tgText = [
      `📊 Weekly Listening Pulse (${week})`,
      `Plays: ${totalPlays} · Minutes: ${totalMinutes} · Reporters this week: ${aggregate?.reporters || 1}`,
      topTracksRaw.length ? `\nTop tracks:\n${topTracksRaw.map((t) => {
        const title = field(t?.title, 60);
        const artist = field(t?.artist, 60);
        const plays = Math.max(1, Math.min(5000, Number(t?.plays || 1)));
        return title ? `• ${artist ? `${artist} — ${title}` : title} (${plays}x)` : "";
      }).filter(Boolean).join("\n")}` : ""
    ].filter(Boolean).join("\n");
    await sendTelegram(env, tgText);
    return json({ ok: true });
  }

  const already = env.INSTALLS ? await env.INSTALLS.get(seenKey) : null;
  if (already) return json({ ok: true, deduplicated: true });

  const existing = (await env.INSTALLS.get(weeklyKey, { type: "json" })) || {
    week,
    reporters: 0,
    totalPlays: 0,
    totalMinutes: 0,
    tracks: {}
  };

  existing.reporters = (existing.reporters || 0) + 1;
  existing.totalPlays = (existing.totalPlays || 0) + totalPlays;
  existing.totalMinutes = (existing.totalMinutes || 0) + totalMinutes;
  existing.tracks = existing.tracks || {};

  const trackSummaryLines = [];
  for (const t of topTracksRaw) {
    const title = field(t?.title, 60);
    const artist = field(t?.artist, 60);
    const plays = Math.max(1, Math.min(5000, Number(t?.plays || 1)));
    if (!title) continue;
    const label = artist ? `${artist} — ${title}` : title;
    existing.tracks[label] = (existing.tracks[label] || 0) + plays;
    trackSummaryLines.push(`• ${label} (${plays}x)`);
  }

  await env.INSTALLS.put(weeklyKey, JSON.stringify(existing), { expirationTtl: TTL_90_DAYS });
  await env.INSTALLS.put(seenKey, "1", { expirationTtl: TTL_90_DAYS });

  const tgText = [
    `📊 Weekly Listening Pulse (${week})`,
    `Plays: ${totalPlays} · Minutes: ${totalMinutes} · Reporters this week: ${existing.reporters}`,
    trackSummaryLines.length ? `\nTop tracks:\n${trackSummaryLines.join("\n")}` : ""
  ].filter(Boolean).join("\n");
  await sendTelegram(env, tgText);

  return json({ ok: true });
}

async function handleAdmin(url, request, env) {
  if (!env.ADMIN_TOKEN) return json({ error: "admin disabled" }, 503);
  const auth = request.headers.get("authorization") || "";
  const bearer = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  const headerToken = request.headers.get("x-admin-token")?.trim() || "";
  const token = bearer || headerToken;
  if (!token || !timingSafeEqual(token, env.ADMIN_TOKEN)) {
    return json({ error: "unauthorized" }, 401);
  }

  const limit = Math.max(1, Math.min(100, Number(url.searchParams.get("limit") || 25)));
  if (url.pathname === "/admin/summary") {
    const s = await computeStats(env);
    const [crashes, reports, feedback, weekly] = await Promise.all([
      listPrefix(env, "crash:", 10),
      listPrefix(env, "report:", 10),
      listPrefix(env, "feedback:", 10),
      listPrefix(env, "weekly:", 8)
    ]);
    return json({ stats: s, recentCrashes: crashes, recentReports: reports, recentFeedback: feedback, weekly });
  }
  if (url.pathname === "/admin/crashes") return json({ items: await listPrefix(env, "crash:", limit) });
  if (url.pathname === "/admin/reports") return json({ items: await listPrefix(env, "report:", limit) });
  if (url.pathname === "/admin/feedback") return json({ items: await listPrefix(env, "feedback:", limit) });
  if (url.pathname === "/admin/weekly") return json({ items: await listPrefix(env, "weekly:", limit) });
  if (url.pathname === "/admin/reco/export" && env.DB) {
    await ensureD1Schema(env.DB);
    return recoExport(url, env);
  }
  if (url.pathname === "/admin/reco/publish" && request.method === "POST") return recoPublish(request, env);

  return json({ error: "not found" }, 404);
}

async function listPrefix(env, prefix, limit) {
  const keys = [];
  let cursor = undefined;
  do {
    const page = await env.INSTALLS.list({ prefix, limit: 1000, cursor });
    keys.push(...(page.keys || []));
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  const sortedKeys = keys
    .sort((a, b) => (a.name < b.name ? 1 : -1))
    .slice(0, limit);
  const items = await Promise.all(
    sortedKeys.map(async (k) => {
      const value = await env.INSTALLS.get(k.name, { type: "json" });
      return { id: k.name, metadata: k.metadata || null, value };
    })
  );
  return items;
}

async function sendTelegram(env, text) {
  if (!env.TELEGRAM_BOT_TOKEN || !env.TELEGRAM_CHAT_ID) return;
  const endpoint = `https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`;
  try {
    await fetch(endpoint, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        chat_id: env.TELEGRAM_CHAT_ID,
        text: String(text).slice(0, 3900),
        disable_web_page_preview: true
      })
    });
  } catch {
    // Non-fatal: never fail client submission if Telegram is temporarily unreachable.
  }
}

function timingSafeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) diff |= ab[i] ^ bb[i];
  return diff === 0;
}

function normalizeArtist(name) {
  return String(name || "")
    .normalize("NFKD")
    .replace(/[\u064A\u0649]/g, "\u06CC")
    .replace(/\u0643/g, "\u06A9")
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
}

function artistMatches(candidate, normalizedTarget) {
  const c = normalizeArtist(candidate);
  if (!c || !normalizedTarget) return false;
  return c === normalizedTarget || c.includes(normalizedTarget) || normalizedTarget.includes(c);
}

function field(value, max = MAX_FIELD) {
  return typeof value === "string"
    ? value.replace(/[\r\n\t]/g, " ").trim().slice(0, max)
    : "";
}

function sanitizeMultiline(value, max) {
  return typeof value === "string"
    ? value.replace(/\r\n/g, "\n").trim().slice(0, max)
    : "";
}

function adminDashboard() {
  const html = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>LogaRhythm Admin</title>
<style>
  :root { color-scheme: dark; --bg:#0d1117; --card:#161b22; --border:#30363d; --text:#e6edf3; --muted:#8b949e; --accent:#34d399; --danger:#f87171; --warn:#fbbf24; }
  * { box-sizing:border-box; }
  body { margin:0; font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif; background:var(--bg); color:var(--text); line-height:1.5; }
  .wrap { max-width:1040px; margin:0 auto; padding:20px 16px 48px; }
  header { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:12px; margin-bottom:20px; }
  h1 { font-size:20px; margin:0; display:flex; align-items:center; gap:8px; }
  .badge { font-size:12px; padding:2px 8px; border-radius:999px; background:#1f2937; color:var(--accent); border:1px solid var(--border); }
  .card { background:var(--card); border:1px solid var(--border); border-radius:12px; padding:16px; margin-bottom:14px; }
  .login { max-width:420px; margin:64px auto; }
  .row { display:flex; gap:8px; flex-wrap:wrap; align-items:center; }
  input[type=password], input[type=text] { flex:1; min-width:180px; background:#0b0f14; color:var(--text); border:1px solid var(--border); border-radius:8px; padding:10px 12px; font-size:14px; }
  button { background:var(--accent); color:#052e16; border:0; border-radius:8px; padding:9px 14px; font-weight:600; cursor:pointer; font-size:13px; }
  button.sec { background:#21262d; color:var(--text); border:1px solid var(--border); }
  button:disabled { opacity:.6; cursor:default; }
  .stats { display:grid; grid-template-columns:repeat(auto-fit,minmax(140px,1fr)); gap:10px; margin-bottom:16px; }
  .stat { background:var(--card); border:1px solid var(--border); border-radius:10px; padding:12px; }
  .stat .k { font-size:12px; color:var(--muted); }
  .stat .v { font-size:22px; font-weight:700; margin-top:2px; }
  .tabs { display:flex; gap:8px; flex-wrap:wrap; margin-bottom:14px; }
  .tab { background:#161b22; color:var(--muted); border:1px solid var(--border); border-radius:999px; padding:7px 14px; font-size:13px; cursor:pointer; }
  .tab.active { background:var(--accent); color:#052e16; border-color:var(--accent); font-weight:600; }
  .meta { display:flex; flex-wrap:wrap; gap:8px; align-items:center; font-size:12px; color:var(--muted); margin-bottom:8px; }
  .pill { padding:2px 8px; border-radius:6px; background:#21262d; color:var(--text); border:1px solid var(--border); }
  .pill.warn { color:var(--warn); }
  .pill.danger { color:var(--danger); }
  pre { background:#0b0f14; border:1px solid var(--border); border-radius:8px; padding:12px; overflow:auto; max-height:360px; font-size:12px; white-space:pre-wrap; word-break:break-word; margin:8px 0 0; }
  details { margin-top:8px; }
  summary { cursor:pointer; color:var(--accent); font-size:13px; font-weight:600; }
  .err { color:var(--danger); font-size:13px; margin-top:8px; }
  .empty { color:var(--muted); text-align:center; padding:32px 12px; }
</style>
</head>
<body>
<div class="wrap">
  <div id="loginView" class="card login">
    <h1 style="margin-bottom:8px">LogaRhythm Admin</h1>
    <p style="color:var(--muted);font-size:13px;margin:0 0 14px">Enter your ADMIN_TOKEN to view crash reports, shake bug logs, suggestions, and weekly stats.</p>
    <form id="loginForm" class="row">
      <input id="tokenInput" type="password" placeholder="ADMIN_TOKEN" autocomplete="current-password" required>
      <button type="submit">Sign in</button>
    </form>
    <div id="loginErr" class="err"></div>
  </div>

  <div id="appView" style="display:none">
    <header>
      <h1>LogaRhythm Admin <span class="badge" id="statusBadge">Connected</span></h1>
      <div class="row">
        <button class="sec" id="refreshBtn">Refresh</button>
        <button class="sec" id="logoutBtn">Log out</button>
      </div>
    </header>
    <div class="stats" id="statsGrid"></div>
    <div class="tabs" id="tabs">
      <button class="tab active" data-tab="reports">Bug Reports</button>
      <button class="tab" data-tab="crashes">Crashes</button>
      <button class="tab" data-tab="feedback">Suggestions</button>
      <button class="tab" data-tab="weekly">Weekly Stats</button>
    </div>
    <div id="list"></div>
  </div>
</div>
<script>
const KEY = "lr_admin_token";
let activeTab = "reports";
const el = id => document.getElementById(id);
const esc = s => String(s ?? "").replace(/[&<>"]/g, c => ({ "&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;" }[c]));

function getToken() { return sessionStorage.getItem(KEY) || ""; }

async function api(path) {
  const res = await fetch(path, { headers: { "x-admin-token": getToken() } });
  if (res.status === 401) throw new Error("unauthorized");
  if (!res.ok) throw new Error("HTTP " + res.status);
  return res.json();
}

function fmtDate(iso) {
  if (!iso) return "";
  try { return new Date(iso).toLocaleString(); } catch { return iso; }
}

function renderStats(s) {
  const versions = (s.versions || []).slice(0, 4).map(v => v.version + ": " + v.count).join(" · ") || "—";
  const channels = (s.channels || []).map(c => c.channel + ": " + c.count).join(" · ") || "—";
  el("statsGrid").innerHTML = [
    ["Installs", s.installs ?? 0],
    ["Active 24h", s.active24h ?? 0],
    ["Active 7d", s.active7d ?? 0],
    ["Active 30d", s.active30d ?? 0],
    ["Versions", versions],
    ["Channels", channels]
  ].map(([k, v]) => '<div class="stat"><div class="k">' + esc(k) + '</div><div class="v" style="' + (typeof v === "string" ? "font-size:13px;font-weight:600" : "") + '">' + esc(v) + '</div></div>').join("");
}

function renderItems(items) {
  if (!items || !items.length) {
    el("list").innerHTML = '<div class="card empty">No entries yet.</div>';
    return;
  }
  el("list").innerHTML = items.map((item, idx) => {
    const v = item.value || {};
    if (activeTab === "weekly") {
      const tracks = (v.topTracks || []).map(t => "• " + t.title + " — " + t.artist + " (" + t.plays + ")").join("\\n");
      return '<div class="card">' +
        '<div class="meta"><span class="pill">' + esc(v.week || item.id) + '</span><span>Reporters: ' + esc(v.reporters) + '</span><span>Plays: ' + esc(v.totalPlays) + '</span><span>Minutes: ' + esc(v.totalMinutes) + '</span></div>' +
        (tracks ? '<pre>' + esc(tracks) + '</pre>' : '') +
      '</div>';
    }
    const body = v.description || v.text || v.message || "";
    const stateSnap = v.deviceSnapshot || "";
    const logs = v.recentLogs || v.stack || "";
    const combinedLogs = stateSnap && !logs.includes("=== DEVICE & SYSTEM ===")
      ? stateSnap + (logs ? "\n\n" + logs : "")
      : logs;
    const pillClass = activeTab === "crashes" ? "danger" : (activeTab === "reports" ? "warn" : "");
    return '<div class="card">' +
      '<div class="meta">' +
        '<span class="pill ' + pillClass + '">' + esc(v.category || v.exception || activeTab) + '</span>' +
        '<span class="pill">' + esc((v.channel || "github") + " v" + (v.version || "?")) + '</span>' +
        (v.device ? '<span>' + esc(v.device) + '</span>' : '') +
        (v.contact ? '<span>Contact: ' + esc(v.contact) + '</span>' : '') +
        '<span>' + esc(fmtDate(v.at)) + '</span>' +
      '</div>' +
      (body ? '<div style="white-space:pre-wrap;font-size:14px">' + esc(body) + '</div>' : '') +
      (combinedLogs ? '<details><summary>View State Snapshot & Logs</summary><div style="margin-top:8px"><button class="sec" onclick="copyPre(' + idx + ')">Copy</button></div><pre id="pre_' + idx + '">' + esc(combinedLogs) + '</pre></details>' : '') +
    '</div>';
  }).join("");
}

window.copyPre = async function(idx) {
  const node = document.getElementById("pre_" + idx);
  if (!node) return;
  await navigator.clipboard.writeText(node.textContent);
};

async function loadAll() {
  el("statusBadge").textContent = "Loading...";
  try {
    const [summary, listRes] = await Promise.all([
      api("/admin/summary?limit=10"),
      api("/admin/" + activeTab + "?limit=50")
    ]);
    renderStats(summary.stats || {});
    renderItems(listRes.items || []);
    el("loginView").style.display = "none";
    el("appView").style.display = "block";
    el("statusBadge").textContent = "Connected";
  } catch (e) {
    if (e.message === "unauthorized") {
      sessionStorage.removeItem(KEY);
      el("appView").style.display = "none";
      el("loginView").style.display = "block";
      el("loginErr").textContent = "Invalid ADMIN_TOKEN.";
    } else {
      el("statusBadge").textContent = "Error: " + e.message;
    }
  }
}

el("loginForm").addEventListener("submit", async ev => {
  ev.preventDefault();
  el("loginErr").textContent = "";
  sessionStorage.setItem(KEY, el("tokenInput").value.trim());
  await loadAll();
});
el("logoutBtn").addEventListener("click", () => {
  sessionStorage.removeItem(KEY);
  el("tokenInput").value = "";
  el("appView").style.display = "none";
  el("loginView").style.display = "block";
});
el("refreshBtn").addEventListener("click", loadAll);
el("tabs").addEventListener("click", async ev => {
  const btn = ev.target.closest(".tab");
  if (!btn) return;
  document.querySelectorAll(".tab").forEach(b => b.classList.remove("active"));
  btn.classList.add("active");
  activeTab = btn.dataset.tab;
  const listRes = await api("/admin/" + activeTab + "?limit=50");
  renderItems(listRes.items || []);
});

if (getToken()) loadAll();
</script>
</body>
</html>`;
  return new Response(html, {
    status: 200,
    headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" }
  });
}

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS, "content-type": "application/json; charset=utf-8", "cache-control": "no-store" }
  });
}

// ---------------- Cross-Platform Sync, Live Jam & Device Handoff (Durable Objects) ----------------

const SYNC_MAX_DEVICES = 6;
const SYNC_PAIR_TTL_SEC = 600;
const SYNC_JAM_TTL_MS = 24 * 60 * 60 * 1000;
const SYNC_COMMAND_TTL_MS = 45 * 1000;
const SYNC_BODY_LARGE = 320 * 1024;
const SYNC_BODY_SMALL = 32 * 1024;
const SYNC_PROTOCOL_VERSION = 1;
const SYNC_CAPABILITIES = new Set([
  "sync_entity_ids_v1",
  "sync_command_ack_v1",
  "sync_tombstones_v1",
  "sync_cursor_v1"
]);
const SYNC_TOMBSTONE_RETENTION_MS = 90 * DAY_MS;
const SYNC_DEVICE_ACTIVE_MS = 30 * DAY_MS;
const SYNC_COMMAND_IDEMPOTENCY_TTL_MS = DAY_MS;
const SYNC_COMMAND_MAX_ATTEMPTS = 5;
const SYNC_COMMAND_MAX_BACKOFF_MS = 15 * 1000;
const SYNC_COMMAND_TTL_BY_TYPE_MS = {
  seek: 15 * 1000,
  play: SYNC_COMMAND_TTL_MS,
  pause: SYNC_COMMAND_TTL_MS,
  next: SYNC_COMMAND_TTL_MS,
  previous: SYNC_COMMAND_TTL_MS,
  handoff: 90 * 1000
};

function randomHex(bytesLen) {
  const bytes = new Uint8Array(bytesLen);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function generatePairCode() {
  const alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  let raw = "";
  for (let i = 0; i < 8; i++) {
    raw += alphabet[bytes[i] % alphabet.length];
  }
  return `${raw.slice(0, 4)}-${raw.slice(4)}`;
}

function normalizePairCode(code) {
  return String(code || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
}

function extractBearer(request) {
  const auth = request.headers.get("authorization") || "";
  if (auth.toLowerCase().startsWith("bearer ")) return auth.slice(7).trim();
  return "";
}

function syncNegotiation(source) {
  const isQuery = source instanceof URLSearchParams;
  const hasVersion = isQuery
    ? source.has("protocolVersion")
    : Object.prototype.hasOwnProperty.call(source || {}, "protocolVersion");
  if (!hasVersion) {
    const hasCapabilities = isQuery
      ? source.has("capabilities")
      : Object.prototype.hasOwnProperty.call(source || {}, "capabilities");
    if (hasCapabilities) {
      return { error: json({ error: "protocolVersion is required with capabilities" }, 400) };
    }
    return { version: 0, capabilities: new Set() };
  }

  const rawVersion = isQuery ? Number(source.get("protocolVersion")) : source.protocolVersion;
  if (!Number.isSafeInteger(rawVersion)) {
    return { error: json({ error: "protocolVersion must be an integer" }, 400) };
  }
  if (rawVersion !== SYNC_PROTOCOL_VERSION) {
    return { error: json({ error: `unsupported protocolVersion: ${rawVersion}` }, 426) };
  }

  const rawCapabilities = isQuery
    ? (source.get("capabilities") || "").split(",").filter(Boolean)
    : (source.capabilities ?? []);
  if (!Array.isArray(rawCapabilities) || rawCapabilities.some((capability) => typeof capability !== "string")) {
    return { error: json({ error: "capabilities must be an array of strings" }, 400) };
  }
  return {
    version: rawVersion,
    capabilities: new Set(rawCapabilities.filter((capability) => SYNC_CAPABILITIES.has(capability)))
  };
}

function syncProtocolError(source) {
  return syncNegotiation(source).error || null;
}

function publicRoom(stored) {
  return {
    roomId: stored.roomId,
    createdAtMs: stored.createdAtMs,
    updatedAtMs: stored.updatedAtMs,
    devices: Array.isArray(stored.devices) ? stored.devices : []
  };
}

function sanitizeSyncTrack(t) {
  if (!t || typeof t !== "object") return null;
  const title = field(t.title, 120);
  if (!title) return null;
  const out = {
    title,
    artist: field(t.artist, 120),
    album: field(t.album, 120),
    durationMs: Math.max(0, Number(t.durationMs) || 0)
  };
  if (typeof t.isFavorite === "boolean") out.isFavorite = t.isFavorite;
  const mood = field(t.mood, 40);
  const vibe = field(t.vibe, 40);
  if (mood) out.mood = mood;
  if (vibe) out.vibe = vibe;
  if (typeof t.entityId === "string") out.entityId = field(t.entityId, 128);
  if (t.revision !== undefined) out.revision = Number(t.revision);
  if (t.cursor !== undefined) out.cursor = Number(t.cursor);
  return out;
}

function sanitizeSyncTrackList(arr, limit) {
  if (!Array.isArray(arr)) return [];
  const out = [];
  for (let i = 0; i < arr.length && out.length < limit; i++) {
    const item = sanitizeSyncTrack(arr[i]);
    if (item) out.push(item);
  }
  return out;
}

function sanitizeSyncPlaylists(arr) {
  if (!Array.isArray(arr)) return [];
  const out = [];
  for (let i = 0; i < arr.length && out.length < 100; i++) {
    const p = arr[i];
    if (!p || typeof p !== "object") continue;
    const name = field(p.name, 80);
    if (!name) continue;
    const playlist = {
      name,
      tracks: sanitizeSyncTrackList(p.tracks, 500)
    };
    if (typeof p.entityId === "string") playlist.entityId = field(p.entityId, 128);
    if (p.revision !== undefined) playlist.revision = Number(p.revision);
    if (p.cursor !== undefined) playlist.cursor = Number(p.cursor);
    out.push(playlist);
  }
  return out;
}

function sanitizeRecentHistory(arr, now) {
  if (!Array.isArray(arr)) return [];
  const out = [];
  for (let i = 0; i < arr.length && out.length < 30; i++) {
    const h = arr[i];
    if (!h || typeof h !== "object") continue;
    const title = field(h.title, 120);
    if (!title) continue;
    const artworkUrl = typeof h.artworkUrl === "string" && h.artworkUrl.startsWith("https://")
      ? h.artworkUrl.slice(0, 400)
      : "";
    out.push({
      title,
      artist: field(h.artist, 120),
      album: field(h.album, 120),
      durationMs: Math.max(0, Number(h.durationMs) || 0),
      positionMs: Math.max(0, Number(h.positionMs) || 0),
      playedAtMs: Number(h.playedAtMs) || now,
      artworkUrl
    });
  }
  return out;
}

function sanitizeListeningState(ls, now) {
  if (!ls || typeof ls !== "object") return null;
  const title = field(ls.title, 120);
  if (!title) return null;
  const artworkUrl = typeof ls.artworkUrl === "string" && ls.artworkUrl.startsWith("https://")
    ? ls.artworkUrl.slice(0, 400)
    : "";
  const rawQueue = Array.isArray(ls.queue) ? ls.queue : [];
  const queue = [];
  for (let i = 0; i < rawQueue.length && queue.length < 40; i++) {
    const qt = sanitizeJamTrack(rawQueue[i]);
    if (qt) queue.push(qt);
  }
  return {
    title,
    artist: field(ls.artist, 120),
    album: field(ls.album, 120),
    durationMs: Math.max(0, Number(ls.durationMs) || 0),
    positionMs: Math.max(0, Number(ls.positionMs) || 0),
    isPlaying: Boolean(ls.isPlaying),
    updatedAtMs: Number(ls.updatedAtMs) || now,
    artworkUrl,
    queue,
    queueIndex: Math.max(0, Number(ls.queueIndex) || 0),
    queueOffset: Math.max(0, Number(ls.queueOffset) || 0)
  };
}

function sanitizePlayEvents(arr, fallbackDeviceId) {
  if (!Array.isArray(arr)) return [];
  const out = [];
  for (let i = 0; i < arr.length && out.length < 1000; i++) {
    const e = arr[i];
    if (!e || typeof e !== "object") continue;
    const title = field(e.title, 120);
    const ts = Number(e.timestamp) || 0;
    const listenedMs = Math.max(0, Number(e.listenedMs) || 0);
    if (!title || ts <= 0 || listenedMs <= 0) continue;
    out.push({
      sourceDeviceId: field(e.sourceDeviceId, 80) || fallbackDeviceId,
      title,
      artist: field(e.artist, 120),
      album: field(e.album, 120),
      durationMs: Math.max(0, Number(e.durationMs) || 0),
      timestamp: ts,
      listenedMs,
      skipped: Boolean(e.skipped)
    });
  }
  return out;
}

function mergePlayEvents(existingArr, incomingArr, fallbackDeviceId) {
  const map = new Map();
  const add = (list) => {
    for (const e of list || []) {
      const dev = field(e.sourceDeviceId, 80) || fallbackDeviceId;
      const ts = Number(e.timestamp) || 0;
      if (ts <= 0) continue;
      map.set(`${dev}:${ts}`, e);
    }
  };
  add(existingArr);
  add(sanitizePlayEvents(incomingArr, fallbackDeviceId));
  return Array.from(map.values())
    .sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0))
    .slice(0, 1500);
}

function sanitizeJamTrack(t) {
  if (!t || typeof t !== "object") return null;
  const title = field(t.title, 120);
  if (!title) return null;
  return {
    title,
    artist: field(t.artist, 120),
    album: field(t.album, 120),
    durationMs: Math.max(0, Number(t.durationMs) || 0),
    artworkUrl: typeof t.artworkUrl === "string" && t.artworkUrl.startsWith("https://")
      ? t.artworkUrl.slice(0, 400)
      : ""
  };
}

function roomStub(env, roomId) {
  return env.SYNC_ROOMS.get(env.SYNC_ROOMS.idFromName(`room:${roomId}`));
}

function pairStub(env, normCode) {
  return env.SYNC_ROOMS.get(env.SYNC_ROOMS.idFromName(`pair:${normCode}`));
}

async function handleSyncPair(request, env) {
  const parsed = await parseBody(request, SYNC_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const protocolError = syncProtocolError(body);
  if (protocolError) return protocolError;
  const action = field(body.action, 24);
  const now = Date.now();

  if (action === "create") {
    const deviceId = field(body.deviceId, 80);
    if (!deviceId) return json({ error: "invalid deviceId" }, 400);
    const roomId = randomHex(12);
    const roomSecret = randomHex(24);
    const pairCode = generatePairCode();
    const pairCodeExpiresAtMs = now + SYNC_PAIR_TTL_SEC * 1000;

    const doRes = await roomStub(env, roomId).fetch("https://do/create", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ ...body, roomId, roomSecret })
    });
    if (!doRes.ok) return doRes;
    const roomPayload = await doRes.json();

    await pairStub(env, normalizePairCode(pairCode)).fetch("https://do/pair-put", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ roomId, roomSecret, expiresAtMs: pairCodeExpiresAtMs })
    });

    return json({
      roomId,
      roomSecret,
      pairCode,
      pairCodeExpiresAtMs,
      serverTimeMs: roomPayload.serverTimeMs || now,
      room: roomPayload.room
    });
  }

  if (action === "join") {
    const deviceId = field(body.deviceId, 80);
    if (!deviceId) return json({ error: "invalid deviceId" }, 400);
    let targetRoomId = "";
    let targetSecret = "";

    if (body.pairCode) {
      const normCode = normalizePairCode(body.pairCode);
      if (!normCode) return json({ error: "pair code invalid" }, 404);
      const pRes = await pairStub(env, normCode).fetch("https://do/pair-consume", { method: "POST" });
      if (!pRes.ok) {
        // Fallback to legacy KV pair codes if created before DO migration
        const pairKey = `sync:pair:${normCode}`;
        const pairRecord = await env.INSTALLS.get(pairKey, { type: "json" });
        if (!pairRecord || (pairRecord.expiresAtMs && pairRecord.expiresAtMs < now)) {
          return json({ error: "pair code invalid or expired" }, 404);
        }
        await env.INSTALLS.delete(pairKey);
        targetRoomId = pairRecord.roomId;
        targetSecret = pairRecord.roomSecret;
      } else {
        const pairRecord = await pRes.json();
        targetRoomId = pairRecord.roomId;
        targetSecret = pairRecord.roomSecret;
      }
    } else if (body.roomId && body.roomSecret) {
      targetRoomId = field(body.roomId, 64);
      targetSecret = String(body.roomSecret || "").trim();
    } else {
      return json({ error: "invalid input" }, 400);
    }

    return roomStub(env, targetRoomId).fetch("https://do/join", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ ...body, roomId: targetRoomId, roomSecret: targetSecret })
    });
  }

  if (action === "invite") {
    const cleanRoomId = field(body.roomId, 64);
    if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
    const auth = request.headers.get("authorization") || "";
    const verifyRes = await roomStub(env, cleanRoomId).fetch("https://do/verify", {
      method: "POST",
      headers: { authorization: auth, "content-type": "application/json" },
      body: JSON.stringify({ roomId: cleanRoomId })
    });
    if (!verifyRes.ok) return verifyRes;
    const { roomSecret } = await verifyRes.json();
    const pairCode = generatePairCode();
    const pairCodeExpiresAtMs = now + SYNC_PAIR_TTL_SEC * 1000;
    await pairStub(env, normalizePairCode(pairCode)).fetch("https://do/pair-put", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ roomId: cleanRoomId, roomSecret, expiresAtMs: pairCodeExpiresAtMs })
    });
    return json({
      roomId: cleanRoomId,
      pairCode,
      pairCodeExpiresAtMs,
      serverTimeMs: now
    });
  }

  if (action === "leave") {
    const cleanRoomId = field(body.roomId, 64);
    if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
    return roomStub(env, cleanRoomId).fetch("https://do/leave", {
      method: "POST",
      headers: {
        authorization: request.headers.get("authorization") || "",
        "content-type": "application/json"
      },
      body: JSON.stringify(body)
    });
  }

  return json({ error: "unsupported action" }, 400);
}

async function handleSyncPush(request, env) {
  const parsed = await parseBody(request, SYNC_BODY_LARGE);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const protocolError = syncProtocolError(body);
  if (protocolError) return protocolError;
  const cleanRoomId = field(body.roomId, 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  return roomStub(env, cleanRoomId).fetch("https://do/push", {
    method: "POST",
    headers: {
      authorization: request.headers.get("authorization") || "",
      "content-type": "application/json"
    },
    body: JSON.stringify(body)
  });
}

async function handleSyncPull(url, request, env) {
  const cleanRoomId = field(url.searchParams.get("room") || "", 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  const protocolError = syncProtocolError(url.searchParams);
  if (protocolError) return protocolError;
  const deviceId = field(url.searchParams.get("deviceId") || "", 80);
  const query = new URLSearchParams({ room: cleanRoomId });
  if (deviceId) query.set("deviceId", deviceId);
  for (const key of ["protocolVersion", "capabilities", "afterCursor"]) {
    if (url.searchParams.has(key)) query.set(key, url.searchParams.get(key));
  }
  return roomStub(env, cleanRoomId).fetch(`https://do/pull?${query.toString()}`, {
    method: "GET",
    headers: { authorization: request.headers.get("authorization") || "" }
  });
}

async function handleSyncJamPost(request, env) {
  const parsed = await parseBody(request, SYNC_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const protocolError = syncProtocolError(body);
  if (protocolError) return protocolError;
  const cleanRoomId = field(body.roomId, 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  return roomStub(env, cleanRoomId).fetch("https://do/jam", {
    method: "POST",
    headers: {
      authorization: request.headers.get("authorization") || "",
      "content-type": "application/json"
    },
    body: JSON.stringify(body)
  });
}

async function handleSyncJamGet(url, request, env) {
  const cleanRoomId = field(url.searchParams.get("room") || "", 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  const protocolError = syncProtocolError(url.searchParams);
  if (protocolError) return protocolError;
  return roomStub(env, cleanRoomId).fetch(`https://do/jam?room=${encodeURIComponent(cleanRoomId)}`, {
    method: "GET",
    headers: { authorization: request.headers.get("authorization") || "" }
  });
}

async function handleSyncCommand(request, env) {
  const parsed = await parseBody(request, SYNC_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const protocolError = syncProtocolError(body);
  if (protocolError) return protocolError;
  const cleanRoomId = field(body.roomId, 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  return roomStub(env, cleanRoomId).fetch("https://do/command", {
    method: "POST",
    headers: {
      authorization: request.headers.get("authorization") || "",
      "content-type": "application/json"
    },
    body: JSON.stringify(body)
  });
}

async function handleSyncCommandAck(request, env) {
  const parsed = await parseBody(request, SYNC_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const negotiation = syncNegotiation(body);
  if (negotiation.error) return negotiation.error;
  if (!negotiation.capabilities.has("sync_command_ack_v1")) {
    return json({ error: "sync_command_ack_v1 capability required" }, 400);
  }
  const cleanRoomId = field(body.roomId, 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  return roomStub(env, cleanRoomId).fetch("https://do/command/ack", {
    method: "POST",
    headers: {
      authorization: request.headers.get("authorization") || "",
      "content-type": "application/json"
    },
    body: JSON.stringify(body)
  });
}

async function handleSyncCursorAck(request, env) {
  const parsed = await parseBody(request, SYNC_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const negotiation = syncNegotiation(body);
  if (negotiation.error) return negotiation.error;
  if (!negotiation.capabilities.has("sync_cursor_v1") ||
      !negotiation.capabilities.has("sync_tombstones_v1")) {
    return json({ error: "sync_cursor_v1 and sync_tombstones_v1 capabilities required" }, 400);
  }
  const cleanRoomId = field(body.roomId, 64);
  if (!cleanRoomId) return json({ error: "invalid roomId" }, 400);
  return roomStub(env, cleanRoomId).fetch("https://do/cursor/ack", {
    method: "POST",
    headers: {
      authorization: request.headers.get("authorization") || "",
      "content-type": "application/json"
    },
    body: JSON.stringify(body)
  });
}

async function sha256Hex(input) {
  const bytes = new TextEncoder().encode(String(input || ""));
  const buf = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(buf))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function normalizeLyricsTrackKey(title, artist) {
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

const LRC_TIMESTAMP_RE = /\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]/;

function hasLrcTimestamps(content) {
  return LRC_TIMESTAMP_RE.test(String(content || ""));
}

function normalizeLyricsEntry(raw) {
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

function pickPreferredLyricsEntry(a, b) {
  if (!a) return b;
  if (!b) return a;
  if (a.synced !== b.synced) return a.synced ? a : b;
  if (a.lrcContent.length !== b.lrcContent.length) {
    return a.lrcContent.length > b.lrcContent.length ? a : b;
  }
  if (a.contributorCount !== b.contributorCount) {
    return a.contributorCount > b.contributorCount ? a : b;
  }
  return a.updatedAtMs >= b.updatedAtMs ? a : b;
}

function shouldAcceptLyrics(existing, incoming) {
  if (!existing) return true;
  if (incoming.synced !== existing.synced) return incoming.synced;
  return incoming.lrcContent.length >= existing.lrcContent.length;
}

function normalizeTrackRefKey(t) {
  return `${String(t.title || "").trim().toLowerCase()}::${String(t.artist || "").trim().toLowerCase()}`;
}

function syncEntityKey(entityType, ref) {
  if (entityType === "playlist") {
    return `playlist:${String(ref.name || "").normalize("NFKC").toLowerCase().trim()}`;
  }
  return `${entityType}:${normalizeTrackRefKey(ref)}`;
}

function syncEntityData(entityType, ref) {
  if (entityType === "playlist") {
    return {
      name: ref.name,
      tracks: (ref.tracks || []).map((track) => track.entityId)
    };
  }
  const data = {
    title: ref.title,
    artist: ref.artist,
    album: ref.album,
    durationMs: ref.durationMs,
    mood: ref.mood || "",
    vibe: ref.vibe || ""
  };
  if (typeof ref.isFavorite === "boolean") data.isFavorite = ref.isFavorite;
  return data;
}

let d1SchemaReady = false;
async function ensureD1Schema(db) {
  if (!db || d1SchemaReady) return;
  const stmts = [
    `CREATE TABLE IF NOT EXISTS accounts (account_id TEXT PRIMARY KEY, recovery_hash TEXT UNIQUE NOT NULL, email TEXT NOT NULL DEFAULT '', created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS account_tokens (token_hash TEXT PRIMARY KEY, account_id TEXT NOT NULL, device_id TEXT NOT NULL, device_name TEXT NOT NULL DEFAULT '', platform TEXT NOT NULL DEFAULT 'unknown', created_at_ms INTEGER NOT NULL, last_seen_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS account_playlists (account_id TEXT NOT NULL, name TEXT NOT NULL, tracks_json TEXT NOT NULL, updated_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, name))`,
    `CREATE TABLE IF NOT EXISTS account_favorites (account_id TEXT NOT NULL, track_key TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, track_key))`,
    `CREATE TABLE IF NOT EXISTS account_play_events (account_id TEXT NOT NULL, source_device_id TEXT NOT NULL, event_ts INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, listened_ms INTEGER NOT NULL, skipped INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (account_id, source_device_id, event_ts))`,
    `CREATE TABLE IF NOT EXISTS account_track_tags (account_id TEXT NOT NULL, track_key TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, mood TEXT NOT NULL DEFAULT '', vibe TEXT NOT NULL DEFAULT '', updated_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, track_key))`,
    `CREATE TABLE IF NOT EXISTS account_sync_state (account_id TEXT PRIMARY KEY, cursor INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS account_sync_entities (account_id TEXT NOT NULL, entity_type TEXT NOT NULL, entity_key TEXT NOT NULL, entity_id TEXT NOT NULL, revision INTEGER NOT NULL, cursor INTEGER NOT NULL, data_json TEXT NOT NULL, PRIMARY KEY (account_id, entity_type, entity_key), UNIQUE (account_id, entity_id))`,
    `CREATE INDEX IF NOT EXISTS idx_account_sync_entities_cursor ON account_sync_entities(account_id, cursor)`,
    `CREATE TABLE IF NOT EXISTS crowdsourced_lyrics (track_key TEXT PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, lrc_content TEXT NOT NULL, synced INTEGER NOT NULL DEFAULT 1, contributor_count INTEGER NOT NULL DEFAULT 1, updated_at_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS weekly_stats (week TEXT PRIMARY KEY, reporters INTEGER NOT NULL DEFAULT 0, total_plays INTEGER NOT NULL DEFAULT 0, total_minutes INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS weekly_submissions (week TEXT NOT NULL, install_id TEXT NOT NULL, expires_at_ms INTEGER NOT NULL, PRIMARY KEY (week, install_id))`,
    `CREATE TABLE IF NOT EXISTS weekly_tracks (week TEXT NOT NULL, track_label TEXT NOT NULL, plays INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL, PRIMARY KEY (week, track_label))`,
    `CREATE INDEX IF NOT EXISTS idx_account_events_ts ON account_play_events(account_id, event_ts)`,
    `CREATE TABLE IF NOT EXISTS reco_contributors (token_hash TEXT PRIMARY KEY, platform TEXT NOT NULL DEFAULT 'unknown', consent_version TEXT NOT NULL DEFAULT '', consented_at_ms INTEGER NOT NULL, revoked_at_ms INTEGER NOT NULL DEFAULT 0, last_seen_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS reco_tracks (track_key TEXT PRIMARY KEY, title TEXT NOT NULL DEFAULT '', artist TEXT NOT NULL DEFAULT '', album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, alias_of TEXT, confidence REAL NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS reco_interactions (contributor_hash TEXT NOT NULL, event_id TEXT NOT NULL, revision INTEGER NOT NULL DEFAULT 1, track_key TEXT NOT NULL, event_ts INTEGER NOT NULL, active_play_ms INTEGER NOT NULL DEFAULT 0, completed INTEGER NOT NULL DEFAULT 0, end_reason TEXT NOT NULL DEFAULT 'unknown', source TEXT NOT NULL DEFAULT 'unknown', weight REAL NOT NULL DEFAULT 0, PRIMARY KEY (contributor_hash, event_id))`,
    `CREATE INDEX IF NOT EXISTS idx_reco_interactions_key ON reco_interactions(track_key, event_ts)`,
    `CREATE INDEX IF NOT EXISTS idx_reco_interactions_ts ON reco_interactions(event_ts)`,
    `CREATE TABLE IF NOT EXISTS reco_model (version TEXT PRIMARY KEY, created_at_ms INTEGER NOT NULL, manifest_json TEXT NOT NULL, bundle_key TEXT NOT NULL)`
  ];
  await db.batch(stmts.map((s) => db.prepare(s)));
  d1SchemaReady = true;
}

async function handleSpotifyPlaylist(url, env) {
  let type = field(url.searchParams.get("type") || "", 16).toLowerCase();
  let id = field(url.searchParams.get("id") || "", 32);
  const rawUrl = url.searchParams.get("url") || "";
  if ((!type || !id) && rawUrl) {
    const m = rawUrl.match(/open\.spotify\.com\/(?:intl-[a-z-]+\/)?(?:embed\/)?(playlist|album)\/([A-Za-z0-9]{22})/i);
    if (m) {
      type = m[1].toLowerCase();
      id = m[2];
    }
  }
  if (!/^(playlist|album)$/.test(type) || !/^[A-Za-z0-9]{22}$/.test(id)) {
    return json({ ok: false, error: "invalid spotify playlist or album link" }, 400);
  }

  const cacheKey = `sp_cache:${type}:${id}`;
  if (env.INSTALLS) {
    const cached = await env.INSTALLS.get(cacheKey, { type: "json" });
    if (cached && Array.isArray(cached.tracks) && cached.tracks.length > 0) {
      return json(cached);
    }
  }

  const res = await fetch(`https://open.spotify.com/embed/${type}/${id}`, {
    headers: {
      "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
      accept: "text/html,application/xhtml+xml"
    }
  });
  if (!res.ok) {
    return json({ ok: false, error: `spotify returned HTTP ${res.status}` }, res.status === 404 ? 404 : 502);
  }
  const html = await res.text();
  const nextDataMatch = html.match(/<script\s+id="__NEXT_DATA__"[^>]*>([\s\S]*?)<\/script>/i);
  if (!nextDataMatch) {
    return json({ ok: false, error: "spotify embed payload missing" }, 404);
  }

  let nextJson;
  try {
    nextJson = JSON.parse(nextDataMatch[1]);
  } catch {
    return json({ ok: false, error: "malformed spotify embed json" }, 502);
  }

  const entity = nextJson?.props?.pageProps?.state?.data?.entity;
  const trackList = Array.isArray(entity?.trackList) ? entity.trackList : [];
  if (trackList.length === 0) {
    return json({ ok: false, error: "playlist or album is empty or private" }, 404);
  }

  const coverSources = entity?.coverArt?.sources || entity?.visualIdentity?.image || [];
  let bestArt = "";
  let bestWidth = -1;
  for (const s of coverSources) {
    if (typeof s?.url === "string" && s.url.startsWith("https://") && (s.width || 0) >= bestWidth) {
      bestWidth = s.width || 0;
      bestArt = s.url;
    }
  }

  const isAlbum = type === "album";
  const containerTitle = String(entity?.name || entity?.title || "Spotify Playlist").trim();
  const subtitle = String(entity?.subtitle || "").trim();
  const pickSourcesArt = (sources) => {
    if (!Array.isArray(sources)) return "";
    let url = "";
    let width = -1;
    for (const s of sources) {
      if (typeof s?.url === "string" && s.url.startsWith("https://") && (s.width || 0) >= width) {
        width = s.width || 0;
        url = s.url;
      }
    }
    return url;
  };
  const tracks = [];
  for (let i = 0; i < trackList.length; i++) {
    const row = trackList[i];
    const tTitle = String(row?.title || row?.name || "").trim();
    if (!tTitle) continue;
    const tArtist = String(row?.subtitle || "").replace(/\u00A0/g, " ").trim();
    const durationMs = Math.max(0, Number(row?.duration) || 0);
    const uri = String(row?.uri || row?.uid || "");
    const tid = uri.split(":").pop() || `sp_${i}`;
    const trackAlbum = isAlbum
      ? containerTitle
      : String(row?.album || row?.albumOfTrack?.name || "").trim();
    const rowArt = pickSourcesArt(
      row?.coverArt?.sources || row?.albumOfTrack?.coverArt?.sources || row?.visualIdentity?.image
    ) || (typeof row?.artworkUrl === "string" && row.artworkUrl.startsWith("https://") ? row.artworkUrl : "");
    tracks.push({
      id: tid,
      title: tTitle,
      artist: tArtist,
      durationMs,
      artworkUrl: rowArt || (isAlbum ? bestArt : ""),
      album: trackAlbum
    });
  }

  const payload = {
    ok: true,
    type,
    id,
    title: containerTitle,
    subtitle,
    artworkUrl: bestArt,
    totalCount: tracks.length,
    source: "worker",
    tracks
  };
  if (env.INSTALLS && tracks.length > 0) {
    await env.INSTALLS.put(cacheKey, JSON.stringify(payload), { expirationTtl: 3600 });
  }
  return json(payload);
}

async function handleLyricsContribute(request, env) {
  const parsed = await parseBody(request, MAX_BODY_LYRICS);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const title = field(body.title, 120);
  const artist = field(body.artist, 120);
  const album = field(body.album, 120);
  const durationMs = Math.max(0, Number(body.durationMs) || 0);
  const lrcContent = typeof body.lrcContent === "string" ? body.lrcContent.trim() : "";
  // Never trust a client-provided flag over actual LRC timestamps.
  const synced = hasLrcTimestamps(lrcContent);
  if (!title || lrcContent.length < 16) {
    return json({ error: "title and lyrics content required" }, 400);
  }
  if (lrcContent.length > MAX_LYRICS_CHARS) {
    return json({ error: "lyrics exceed 32KB limit" }, 413);
  }

  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  if (env.INSTALLS) {
    const hourBucket = Math.floor(Date.now() / 3600000);
    const rlKey = `rl:lyrics:${await sha256Hex(`${ip}:${hourBucket}`)}`;
    const cur = Number(await env.INSTALLS.get(rlKey)) || 0;
    if (cur >= LYRICS_RATE_LIMIT_PER_HOUR) {
      return json({ error: "rate limit exceeded" }, 429);
    }
    await env.INSTALLS.put(rlKey, String(cur + 1), { expirationTtl: 3700 });
  }

  const trackKey = normalizeLyricsTrackKey(title, artist);
  if (!trackKey) return json({ error: "invalid track key" }, 400);
  const now = Date.now();
  const kvKey = `cs_lyrics:${trackKey}`;
  const incoming = normalizeLyricsEntry({
    title,
    artist,
    album,
    durationMs,
    lrcContent,
    synced,
    contributorCount: 1,
    updatedAtMs: now
  });

  let existingD1 = null;
  if (env.DB) {
    await ensureD1Schema(env.DB);
    const row = (await env.DB.prepare(
      `SELECT title, artist, album, duration_ms, lrc_content, synced, contributor_count, updated_at_ms
       FROM crowdsourced_lyrics WHERE track_key = ?1 LIMIT 1`
    ).bind(trackKey).first()) || null;
    existingD1 = normalizeLyricsEntry(row);
  }
  let existingKv = null;
  if (env.INSTALLS) {
    existingKv = normalizeLyricsEntry(await env.INSTALLS.get(kvKey, { type: "json" }));
  }

  const existing = pickPreferredLyricsEntry(existingD1, existingKv);
  const accepted = !existing || shouldAcceptLyrics(existing, incoming);
  const finalEntry = existing && accepted
    ? {
      title: existing.title || incoming.title,
      artist: existing.artist || incoming.artist,
      album: incoming.album || existing.album,
      durationMs: incoming.durationMs > 0 ? incoming.durationMs : existing.durationMs,
      lrcContent: incoming.lrcContent,
      synced: incoming.synced,
      contributorCount: existing.contributorCount + 1,
      updatedAtMs: now
    }
    : existing || incoming;

  // Both stores receive the exact same winning entry so lookup cannot return stale lower-quality lyrics.
  if (env.DB) {
    await env.DB.prepare(
      `INSERT INTO crowdsourced_lyrics (track_key, title, artist, album, duration_ms, lrc_content, synced, contributor_count, updated_at_ms)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
       ON CONFLICT(track_key) DO UPDATE SET
         title = excluded.title,
         artist = excluded.artist,
         album = excluded.album,
         duration_ms = excluded.duration_ms,
         lrc_content = excluded.lrc_content,
         synced = excluded.synced,
         contributor_count = excluded.contributor_count,
         updated_at_ms = excluded.updated_at_ms`
    )
      .bind(
        trackKey,
        finalEntry.title,
        finalEntry.artist,
        finalEntry.album,
        finalEntry.durationMs,
        finalEntry.lrcContent,
        finalEntry.synced ? 1 : 0,
        finalEntry.contributorCount,
        finalEntry.updatedAtMs
      )
      .run();
  }

  if (env.INSTALLS) {
    await env.INSTALLS.put(kvKey, JSON.stringify(finalEntry));
  }
  return json({
    ok: true,
    trackKey,
    retainedExisting: Boolean(existing) && !accepted,
    synced: finalEntry.synced
  });
}

async function handleLyricsLookup(url, env) {
  const title = field(url.searchParams.get("title") || "", 120);
  const artist = field(url.searchParams.get("artist") || "", 120);
  if (!title) return json({ found: false }, 400);
  const trackKey = normalizeLyricsTrackKey(title, artist);
  const titleOnlyKey = normalizeLyricsTrackKey(title, "");

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const row = (await env.DB.prepare(
      `SELECT title, artist, album, duration_ms, lrc_content, synced, contributor_count
       FROM crowdsourced_lyrics WHERE track_key = ?1 OR track_key = ?2
       ORDER BY CASE WHEN track_key = ?1 THEN 0 ELSE 1 END,
         synced DESC,
         LENGTH(lrc_content) DESC,
         contributor_count DESC,
         updated_at_ms DESC
       LIMIT 1`
    ).bind(trackKey, titleOnlyKey).first()) || null;
    if (row) {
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

function generateRecoveryCode() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = new Uint8Array(12);
  crypto.getRandomValues(bytes);
  let raw = "";
  for (let i = 0; i < 12; i++) raw += alphabet[bytes[i] % alphabet.length];
  return `LG-${raw.slice(0, 4)}-${raw.slice(4, 8)}-${raw.slice(8, 12)}`;
}

async function handleAccountCreate(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const deviceId = field(body.deviceId, 80);
  if (!deviceId) return json({ error: "deviceId required" }, 400);

  const accountId = randomHex(12);
  const recoveryCode = generateRecoveryCode();
  const recoveryHash = await sha256Hex(recoveryCode.replace(/[^A-Z0-9]/gi, "").toUpperCase());
  const authToken = randomHex(24);
  const tokenHash = await sha256Hex(authToken);
  const email = field(body.email, 120);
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

  return json({ accountId, recoveryCode, authToken, email, createdAtMs: now });
}

async function handleAccountRecover(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const deviceId = field(body.deviceId, 80);
  const cleanCode = String(body.recoveryCode || "").replace(/[^A-Z0-9]/gi, "").toUpperCase();
  if (!deviceId || cleanCode.length < 10) return json({ error: "invalid recovery code" }, 400);

  const recoveryHash = await sha256Hex(cleanCode);
  const account = await env.DB.prepare(
    `SELECT account_id, email, created_at_ms FROM accounts WHERE recovery_hash = ?1 LIMIT 1`
  ).bind(recoveryHash).first();
  if (!account) return json({ error: "invalid recovery code" }, 404);

  const authToken = randomHex(24);
  const tokenHash = await sha256Hex(authToken);
  const now = Date.now();
  await env.DB.prepare(
    `INSERT INTO account_tokens (token_hash, account_id, device_id, device_name, platform, created_at_ms, last_seen_ms)
     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)`
  ).bind(tokenHash, account.account_id, deviceId, field(body.deviceName, 48) || "Device", field(body.platform, 24) || "android", now).run();

  return json({
    accountId: account.account_id,
    recoveryCode: body.recoveryCode,
    authToken,
    email: account.email || "",
    createdAtMs: account.created_at_ms
  });
}

async function allocateAccountSyncCursor(db, accountId) {
  await db.prepare(
    `INSERT OR IGNORE INTO account_sync_state (account_id, cursor) VALUES (?1, 0)`
  ).bind(accountId).run();
  const row = await db.prepare(
    `UPDATE account_sync_state SET cursor = cursor + 1 WHERE account_id = ?1 RETURNING cursor`
  ).bind(accountId).first();
  if (!Number.isSafeInteger(row?.cursor) || row.cursor <= 0) {
    throw new Error("failed to allocate account sync cursor");
  }
  return row.cursor;
}

async function upsertAccountSyncEntity(db, accountId, entityType, ref, data = ref) {
  if (Object.prototype.hasOwnProperty.call(ref, "cursor")) {
    return { error: json({ error: "cursor must not be sent in push" }, 400) };
  }
  const hasEntityId = Object.prototype.hasOwnProperty.call(ref, "entityId");
  const hasRevision = Object.prototype.hasOwnProperty.call(ref, "revision");
  if (hasEntityId !== hasRevision) {
    return { error: json({ error: "entityId and revision must be supplied together" }, 400) };
  }
  if (hasEntityId && (!ref.entityId || typeof ref.entityId !== "string" ||
      !Number.isSafeInteger(ref.revision) || ref.revision <= 0)) {
    return { error: json({ error: "invalid entity precondition" }, 400) };
  }

  const entityKey = syncEntityKey(entityType, ref);
  const record = hasEntityId
    ? await db.prepare(
      `SELECT account_id, entity_type, entity_key, entity_id, revision, cursor, data_json
       FROM account_sync_entities WHERE account_id = ?1 AND entity_id = ?2 LIMIT 1`
    ).bind(accountId, ref.entityId).first()
    : await db.prepare(
      `SELECT account_id, entity_type, entity_key, entity_id, revision, cursor, data_json
       FROM account_sync_entities WHERE account_id = ?1 AND entity_type = ?2 AND entity_key = ?3 LIMIT 1`
    ).bind(accountId, entityType, entityKey).first();
  if (hasEntityId && (!record || record.entity_type !== entityType || record.revision !== ref.revision)) {
    return {
      error: json({
        error: "entity revision conflict",
        entityId: ref.entityId,
        expectedRevision: record?.revision || null
      }, 409)
    };
  }
  if (!record && hasEntityId) {
    return { error: json({ error: "entity not found", entityId: ref.entityId }, 409) };
  }

  const storedData = record ? JSON.parse(record.data_json || "{}") : {};
  const mergedData = { ...storedData, ...data };
  if (typeof data.isFavorite !== "boolean" && typeof storedData.isFavorite === "boolean") {
    mergedData.isFavorite = storedData.isFavorite;
  }
  const serializedData = JSON.stringify(mergedData);
  if (record && JSON.stringify(JSON.parse(record.data_json || "{}")) === serializedData) {
    return {
      value: {
        ...ref,
        entityId: record.entity_id,
        revision: record.revision,
        cursor: record.cursor
      }
    };
  }

  const cursor = await allocateAccountSyncCursor(db, accountId);
  if (!record) {
    const entityId = randomHex(16);
    const inserted = await db.prepare(
      `INSERT INTO account_sync_entities
         (account_id, entity_type, entity_key, entity_id, revision, cursor, data_json)
       VALUES (?1, ?2, ?3, ?4, 1, ?5, ?6)
       ON CONFLICT(account_id, entity_type, entity_key) DO NOTHING`
    ).bind(accountId, entityType, entityKey, entityId, cursor, serializedData).run();
    if (inserted?.meta?.changes === 0) {
      const current = await db.prepare(
        `SELECT entity_id, revision, cursor, data_json FROM account_sync_entities
         WHERE account_id = ?1 AND entity_type = ?2 AND entity_key = ?3 LIMIT 1`
      ).bind(accountId, entityType, entityKey).first();
      if (!current) return { error: json({ error: "entity write conflict" }, 409) };
      return upsertAccountSyncEntity(db, accountId, entityType, {
        ...ref,
        entityId: current.entity_id,
        revision: current.revision
      }, data);
    }
    return { value: { ...ref, entityId, revision: 1, cursor } };
  }

  const updated = await db.prepare(
    `UPDATE account_sync_entities
     SET entity_key = ?1, revision = revision + 1, cursor = ?2, data_json = ?3
     WHERE account_id = ?4 AND entity_id = ?5 AND revision = ?6`
  ).bind(entityKey, cursor, serializedData, accountId, record.entity_id, record.revision).run();
  if (updated?.meta?.changes === 0) {
    return { error: json({ error: "entity revision conflict", entityId: record.entity_id }, 409) };
  }
  return {
    value: {
      ...ref,
      entityId: record.entity_id,
      revision: record.revision + 1,
      cursor
    }
  };
}

async function decorateAccountSyncEntities(db, accountId, body) {
  const seen = new Map();
  const decorate = async (entityType, ref, data = ref) => {
    const key = Object.prototype.hasOwnProperty.call(ref, "entityId")
      ? `${entityType}:id:${ref.entityId}`
      : syncEntityKey(entityType, ref);
    if (seen.has(key) && typeof ref.isFavorite !== "boolean") {
      return { value: { ...ref, ...seen.get(key) } };
    }
    if (seen.has(key)) {
      const current = seen.get(key);
      ref = { ...ref, entityId: current.entityId, revision: current.revision };
    }
    const result = await upsertAccountSyncEntity(db, accountId, entityType, ref, data);
    if (result.value) {
      const metadata = {
        entityId: result.value.entityId,
        revision: result.value.revision,
        cursor: result.value.cursor
      };
      seen.set(key, metadata);
    }
    return result;
  };

  const playlists = Array.isArray(body.playlists) ? sanitizeSyncPlaylists(body.playlists) : null;
  if (playlists) {
    for (let i = 0; i < playlists.length; i++) {
      const playlist = playlists[i];
      for (let j = 0; j < playlist.tracks.length; j++) {
        const track = playlist.tracks[j];
        const result = await decorate("track", track);
        if (result.error) return result;
        playlist.tracks[j] = result.value;
      }
      const result = await decorate("playlist", playlist, {
        name: playlist.name,
        tracks: playlist.tracks
      });
      if (result.error) return result;
      playlists[i] = result.value;
    }
  }

  const favorites = Array.isArray(body.favorites) ? sanitizeSyncTrackList(body.favorites, 1000) : null;
  if (favorites) {
    for (let i = 0; i < favorites.length; i++) {
      if (typeof favorites[i].isFavorite !== "boolean") favorites[i].isFavorite = true;
      const result = await decorate("track", favorites[i]);
      if (result.error) return result;
      favorites[i] = result.value;
    }
  }
  return { playlists, favorites };
}

async function bootstrapAccountSyncEntities(db, accountId) {
  const count = await db.prepare(
    `SELECT COUNT(*) AS count FROM account_sync_entities WHERE account_id = ?1`
  ).bind(accountId).first();
  if (Number(count?.count) > 0) return null;

  const [playlistRows, favoriteRows] = await Promise.all([
    db.prepare(
      `SELECT name, tracks_json FROM account_playlists WHERE account_id = ?1 LIMIT 100`
    ).bind(accountId).all(),
    db.prepare(
      `SELECT title, artist, album, duration_ms FROM account_favorites WHERE account_id = ?1 LIMIT 1000`
    ).bind(accountId).all()
  ]);
  const playlists = (playlistRows.results || []).map((row) => ({
    name: row.name,
    tracks: JSON.parse(row.tracks_json || "[]")
  }));
  const favorites = (favoriteRows.results || []).map((row) => ({
    title: row.title,
    artist: row.artist,
    album: row.album,
    durationMs: row.duration_ms,
    isFavorite: true
  }));
  for (const playlist of playlists) {
    delete playlist.entityId;
    delete playlist.revision;
    delete playlist.cursor;
    for (const track of playlist.tracks) {
      delete track.entityId;
      delete track.revision;
      delete track.cursor;
    }
  }
  for (const favorite of favorites) {
    delete favorite.entityId;
    delete favorite.revision;
    delete favorite.cursor;
  }
  const result = await decorateAccountSyncEntities(db, accountId, {
    playlists,
    favorites
  });
  return result.error || null;
}

async function handleAccountSync(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const token = extractBearer(request);
  if (!token) return json({ error: "unauthorized" }, 401);
  const tokenHash = await sha256Hex(token);
  const tokRow = await env.DB.prepare(
    `SELECT account_id, device_id FROM account_tokens WHERE token_hash = ?1 LIMIT 1`
  ).bind(tokenHash).first();
  if (!tokRow) return json({ error: "unauthorized" }, 401);

  const parsed = await parseBody(request, 262144);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const negotiation = syncNegotiation(body);
  if (negotiation.error) return negotiation.error;
  const accountId = tokRow.account_id;
  const deviceId = field(body.deviceId, 80) || tokRow.device_id;
  const sinceMs = Math.max(0, Number(body.sinceMs) || 0);
  const sinceCursor = body.sinceCursor === undefined ? 0 : Number(body.sinceCursor);
  if (!Number.isSafeInteger(sinceCursor) || sinceCursor < 0) {
    return json({ error: "sinceCursor must be a non-negative safe integer" }, 400);
  }
  const usesEntityIds = negotiation.capabilities.has("sync_entity_ids_v1");
  if (usesEntityIds) {
    const bootstrapError = await bootstrapAccountSyncEntities(env.DB, accountId);
    if (bootstrapError) return bootstrapError;
  }
  const syncEntities = usesEntityIds
    ? await decorateAccountSyncEntities(env.DB, accountId, body)
    : null;
  if (syncEntities?.error) return syncEntities.error;
  const now = Date.now();

  const writes = [
    env.DB.prepare(`UPDATE account_tokens SET last_seen_ms = ?1 WHERE token_hash = ?2`).bind(now, tokenHash)
  ];

  if (Array.isArray(body.playlists)) {
    for (const pl of syncEntities?.playlists || sanitizeSyncPlaylists(body.playlists)) {
      writes.push(
        env.DB.prepare(
          `INSERT INTO account_playlists (account_id, name, tracks_json, updated_at_ms)
           VALUES (?1, ?2, ?3, ?4)
           ON CONFLICT(account_id, name) DO UPDATE SET tracks_json = excluded.tracks_json, updated_at_ms = excluded.updated_at_ms`
        ).bind(accountId, pl.name, JSON.stringify(pl.tracks), now)
      );
    }
  }

  if (Array.isArray(body.favorites)) {
    for (const fav of syncEntities?.favorites || sanitizeSyncTrackList(body.favorites, 1000)) {
      const k = normalizeTrackRefKey(fav);
      if (fav.isFavorite === false) {
        writes.push(
          env.DB.prepare(
            `DELETE FROM account_favorites WHERE account_id = ?1 AND track_key = ?2`
          ).bind(accountId, k)
        );
        continue;
      }
      writes.push(
        env.DB.prepare(
          `INSERT INTO account_favorites (account_id, track_key, title, artist, album, duration_ms, updated_at_ms)
           VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
           ON CONFLICT(account_id, track_key) DO UPDATE SET album = excluded.album, updated_at_ms = excluded.updated_at_ms`
        ).bind(accountId, k, fav.title, fav.artist, fav.album, fav.durationMs, now)
      );
    }
  }

  if (Array.isArray(body.playEvents)) {
    for (const ev of sanitizePlayEvents(body.playEvents, deviceId).slice(0, 500)) {
      writes.push(
        env.DB.prepare(
          `INSERT INTO account_play_events (account_id, source_device_id, event_ts, title, artist, album, duration_ms, listened_ms, skipped)
           VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
           ON CONFLICT(account_id, source_device_id, event_ts) DO NOTHING`
        ).bind(accountId, ev.sourceDeviceId, ev.timestamp, ev.title, ev.artist, ev.album, ev.durationMs, ev.listenedMs, ev.skipped ? 1 : 0)
      );
    }
  }

  if (Array.isArray(body.trackTags)) {
    for (const tag of body.trackTags.slice(0, 500)) {
      const title = field(tag?.title, 120);
      if (!title) continue;
      const artist = field(tag?.artist, 120);
      const k = normalizeTrackRefKey({ title, artist });
      writes.push(
        env.DB.prepare(
          `INSERT INTO account_track_tags (account_id, track_key, title, artist, album, duration_ms, mood, vibe, updated_at_ms)
           VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
           ON CONFLICT(account_id, track_key) DO UPDATE SET
             mood = CASE WHEN excluded.updated_at_ms >= account_track_tags.updated_at_ms THEN excluded.mood ELSE account_track_tags.mood END,
             vibe = CASE WHEN excluded.updated_at_ms >= account_track_tags.updated_at_ms THEN excluded.vibe ELSE account_track_tags.vibe END,
             updated_at_ms = MAX(account_track_tags.updated_at_ms, excluded.updated_at_ms)`
        ).bind(accountId, k, title, artist, field(tag?.album, 120), Math.max(0, Number(tag?.durationMs) || 0), field(tag?.mood, 40), field(tag?.vibe, 40), Number(tag?.updatedAtMs) || now)
      );
    }
  }

  if (writes.length > 0) {
    // D1 batch executes up to ~100 statements comfortably per call
    for (let i = 0; i < writes.length; i += 80) {
      await env.DB.batch(writes.slice(i, i + 80));
    }
  }

  const [entityRows, plRows, favRows, evRows, tagRows, accountSyncState] = await Promise.all([
    usesEntityIds
      ? env.DB.prepare(
        `SELECT entity_type, entity_id, revision, cursor, data_json FROM account_sync_entities
         WHERE account_id = ?1 AND cursor > ?2 ORDER BY cursor ASC LIMIT 1000`
      ).bind(accountId, sinceCursor).all()
      : Promise.resolve({ results: [] }),
    usesEntityIds
      ? Promise.resolve({ results: [] })
      : env.DB.prepare(`SELECT name, tracks_json FROM account_playlists WHERE account_id = ?1 AND updated_at_ms >= ?2`).bind(accountId, sinceMs).all(),
    usesEntityIds
      ? Promise.resolve({ results: [] })
      : env.DB.prepare(`SELECT title, artist, album, duration_ms FROM account_favorites WHERE account_id = ?1 AND updated_at_ms >= ?2`).bind(accountId, sinceMs).all(),
    env.DB.prepare(`SELECT source_device_id, event_ts, title, artist, album, duration_ms, listened_ms, skipped FROM account_play_events WHERE account_id = ?1 AND event_ts > ?2 ORDER BY event_ts ASC LIMIT 1000`).bind(accountId, sinceMs).all(),
    env.DB.prepare(`SELECT title, artist, album, duration_ms, mood, vibe, updated_at_ms FROM account_track_tags WHERE account_id = ?1 AND updated_at_ms >= ?2`).bind(accountId, sinceMs).all(),
    usesEntityIds || negotiation.capabilities.has("sync_cursor_v1")
      ? env.DB.prepare(`SELECT cursor FROM account_sync_state WHERE account_id = ?1 LIMIT 1`).bind(accountId).first()
      : Promise.resolve(null)
  ]);

  const entityResults = entityRows.results || [];
  const readEntities = (type) => entityResults
    .filter((row) => row.entity_type === type)
    .map((row) => ({
      ...JSON.parse(row.data_json || "{}"),
      entityId: row.entity_id,
      revision: row.revision,
      cursor: row.cursor
    }));
  const trackEntities = usesEntityIds ? readEntities("track") : [];
  const tracksById = new Map(trackEntities.map((track) => [track.entityId, track]));
  const response = {
    serverTimeMs: now,
    playlists: usesEntityIds
      ? readEntities("playlist").map((playlist) => ({
          ...playlist,
          tracks: (playlist.tracks || []).map((track) => tracksById.get(track.entityId) || track)
        }))
      : (plRows.results || []).map((r) => ({ name: r.name, tracks: JSON.parse(r.tracks_json || "[]") })),
    favorites: usesEntityIds
      ? trackEntities.filter((track) => typeof track.isFavorite === "boolean")
      : (favRows.results || []).map((r) => ({ title: r.title, artist: r.artist, album: r.album, durationMs: r.duration_ms, isFavorite: true })),
    playEvents: (evRows.results || []).map((r) => ({
      sourceDeviceId: r.source_device_id,
      timestamp: r.event_ts,
      title: r.title,
      artist: r.artist,
      album: r.album,
      durationMs: r.duration_ms,
      listenedMs: r.listened_ms,
      skipped: Boolean(r.skipped)
    })),
    trackTags: (tagRows.results || []).map((r) => ({
      title: r.title,
      artist: r.artist,
      album: r.album,
      durationMs: r.duration_ms,
      mood: r.mood,
      vibe: r.vibe,
      updatedAtMs: r.updated_at_ms
    }))
  };
  if (usesEntityIds) response.tracks = trackEntities;
  if (negotiation.version === SYNC_PROTOCOL_VERSION) {
    response.protocolVersion = SYNC_PROTOCOL_VERSION;
    response.capabilities = [...negotiation.capabilities];
  }
  if (negotiation.capabilities.has("sync_cursor_v1")) {
    const currentCursor = Number(accountSyncState?.cursor) || 0;
    response.nextCursor = entityResults.length === 1000
      ? Number(entityResults[entityResults.length - 1].cursor)
      : currentCursor;
  }
  return json(response);
}

// ---------------- Collective learning (anonymous, consent-gated) ----------------

async function recoContributor(request, env) {
  const token = extractBearer(request);
  if (!token || token.length < 16) return null;
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare(
    `SELECT token_hash, platform, consent_version, consented_at_ms, revoked_at_ms FROM reco_contributors WHERE token_hash = ?1 LIMIT 1`
  ).bind(tokenHash).first();
  if (!row || (row.revoked_at_ms || 0) > 0) return null;
  return { tokenHash, row };
}

function recoWeight(ev) {
  if (ev.endReason === "error") return 0;
  const ratio = ev.durationMs > 0 ? Math.min(1, Math.max(0, ev.activePlayMs / ev.durationMs)) : 0;
  let base;
  if (ev.completed) base = 1.0;
  else if (durationKnown(ev) && ratio < 0.15) base = -0.4;
  else base = 0.3;
  // Auto-filled and jam playback are weaker evidence than an explicit pick.
  const multiplier = ev.source === "auto_queue" || ev.source === "jam" || ev.source === "unknown" ? 0.6 : 1.0;
  return base * multiplier;
}

function durationKnown(ev) {
  return Number(ev.durationMs) > 0;
}

function sanitizeRecoEvents(arr, limit) {
  if (!Array.isArray(arr)) return [];
  const out = [];
  for (let i = 0; i < arr.length && out.length < limit; i++) {
    const raw = arr[i];
    if (!raw || typeof raw !== "object") continue;
    if (raw.isLocalOrigin === false) continue;
    const eventId = field(raw.eventId, 64);
    const title = field(raw.title, 120);
    const trackKey = field(raw.trackKey, 200);
    const eventTs = Number(raw.startedAtMs) || 0;
    const activePlayMs = Math.max(0, Number(raw.activePlayMs) || 0);
    if (!/^[A-Za-z0-9:_-]{8,64}$/.test(eventId)) continue;
    if (!title || !trackKey.startsWith("rk:") || trackKey.length < 8) continue;
    if (eventTs <= 0 || activePlayMs <= 0) continue;
    const ev = {
      eventId,
      revision: Math.max(1, Math.min(1000, Number(raw.revision) || 1)),
      trackKey,
      title,
      artist: field(raw.artist, 120),
      album: field(raw.album, 120),
      durationMs: Math.max(0, Number(raw.durationMs) || 0),
      eventTs,
      activePlayMs,
      completed: Boolean(raw.completed),
      endReason: field(raw.endReason, 24) || "unknown",
      source: field(raw.source, 24) || "unknown"
    };
    ev.weight = recoWeight(ev);
    if (ev.weight === 0) continue;
    out.push(ev);
  }
  return out;
}

async function handleRecoEnroll(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const parsed = await parseBody(request, MAX_BODY_SMALL);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  if (env.INSTALLS) {
    const rlKey = `rl:reco_enroll:${await sha256Hex(`${ip}:${Math.floor(Date.now() / 3600000)}`)}`;
    const cur = Number(await env.INSTALLS.get(rlKey)) || 0;
    if (cur >= 10) return json({ error: "rate limit exceeded" }, 429);
    await env.INSTALLS.put(rlKey, String(cur + 1), { expirationTtl: 3700 });
  }
  const token = randomHex(24);
  const tokenHash = await sha256Hex(token);
  const now = Date.now();
  await env.DB.prepare(
    `INSERT INTO reco_contributors (token_hash, platform, consent_version, consented_at_ms, revoked_at_ms, last_seen_ms)
     VALUES (?1, ?2, ?3, ?4, 0, ?4)`
  ).bind(
    tokenHash,
    field(body.platform, 24) || "unknown",
    field(body.consentVersion, 32) || "",
    now
  ).run();
  return json({ contributorToken: token, enrolledAtMs: now, serverTimeMs: now });
}

async function handleRecoContribute(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const contributor = await recoContributor(request, env);
  if (!contributor) return json({ error: "unauthorized" }, 401);

  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  const hourBucket = Math.floor(Date.now() / 3600000);
  if (env.INSTALLS) {
    const rlKey = `rl:reco:${await sha256Hex(`${ip}:${hourBucket}`)}`;
    const cur = Number(await env.INSTALLS.get(rlKey)) || 0;
    if (cur >= RECO_RATE_LIMIT_PER_HOUR) return json({ error: "rate limit exceeded" }, 429);
    await env.INSTALLS.put(rlKey, String(cur + 1), { expirationTtl: 3700 });
  }

  const parsed = await parseBody(request, MAX_BODY_RECO);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const events = sanitizeRecoEvents(body.events, RECO_MAX_EVENTS);
  if (events.length === 0) return json({ ok: true, accepted: 0 });

  const now = Date.now();
  const writes = [
    env.DB.prepare(
      `UPDATE reco_contributors SET last_seen_ms = ?1, consent_version = ?2 WHERE token_hash = ?3`
    ).bind(now, field(body.consentVersion, 32) || contributor.row.consent_version || "", contributor.tokenHash)
  ];
  const seenTrack = new Set();
  for (const ev of events) {
    if (!seenTrack.has(ev.trackKey)) {
      seenTrack.add(ev.trackKey);
      writes.push(
        env.DB.prepare(
          `INSERT INTO reco_tracks (track_key, title, artist, album, duration_ms, alias_of, confidence, updated_at_ms)
           VALUES (?1, ?2, ?3, ?4, ?5, NULL, 0.5, ?6)
           ON CONFLICT(track_key) DO NOTHING`
        ).bind(ev.trackKey, ev.title, ev.artist, ev.album, ev.durationMs, now)
      );
    }
    writes.push(
      env.DB.prepare(
        `INSERT INTO reco_interactions (contributor_hash, event_id, revision, track_key, event_ts, active_play_ms, completed, end_reason, source, weight)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
         ON CONFLICT(contributor_hash, event_id) DO UPDATE SET
           revision = excluded.revision,
           active_play_ms = excluded.active_play_ms,
           completed = excluded.completed,
           end_reason = excluded.end_reason,
           source = excluded.source,
           weight = excluded.weight
         WHERE excluded.revision > reco_interactions.revision`
      ).bind(
        contributor.tokenHash,
        ev.eventId,
        ev.revision,
        ev.trackKey,
        ev.eventTs,
        ev.activePlayMs,
        ev.completed ? 1 : 0,
        ev.endReason,
        ev.source,
        ev.weight
      )
    );
  }
  for (let i = 0; i < writes.length; i += 80) {
    await env.DB.batch(writes.slice(i, i + 80));
  }

  await maybeRecoCleanup(env, now);
  return json({ ok: true, accepted: events.length, serverTimeMs: now });
}

async function handleRecoOptOut(request, env) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound on worker" }, 503);
  await ensureD1Schema(env.DB);
  const contributor = await recoContributor(request, env);
  if (!contributor) return json({ error: "unauthorized" }, 401);
  const now = Date.now();
  await env.DB.batch([
    env.DB.prepare(`UPDATE reco_contributors SET revoked_at_ms = ?1, last_seen_ms = ?1 WHERE token_hash = ?2`)
      .bind(now, contributor.tokenHash),
    env.DB.prepare(`DELETE FROM reco_interactions WHERE contributor_hash = ?1`).bind(contributor.tokenHash)
  ]);
  return json({ ok: true, serverTimeMs: now });
}

async function handleRecoNeighbors(url, env) {
  if (!env.INSTALLS) return json({ version: "", items: {}, popularity: {}, artists: {} });
  const keys = String(url.searchParams.get("keys") || "")
    .split(",")
    .map((k) => k.trim())
    .filter((k) => k.startsWith("rk:") && k.length >= 8 && k.length <= 200)
    .slice(0, 60);
  if (keys.length === 0) return json({ version: "", items: {}, popularity: {}, artists: {} });
  const version = field(url.searchParams.get("v") || "latest", 32) || "latest";
  const bundle = await env.INSTALLS.get(`reco:bundle:${version}`, { type: "json" });
  if (!bundle || typeof bundle !== "object") return json({ version: "", items: {}, popularity: {}, artists: {} });

  const items = {};
  const popularity = {};
  const artists = {};
  const wanted = new Set(keys);
  for (const key of keys) {
    const list = Array.isArray(bundle.items?.[key]) ? bundle.items[key].slice(0, 20) : [];
    if (list.length > 0) items[key] = list;
    if (bundle.popularity && bundle.popularity[key] != null) popularity[key] = bundle.popularity[key];
    for (const pair of list) {
      if (Array.isArray(pair) && typeof pair[0] === "string") wanted.add(pair[0]);
    }
  }
  if (bundle.artists) {
    // Track keys look like rk:<artist>::<title>[::<version>]; only send artists for the rows requested.
    const artistKeys = new Set();
    for (const key of wanted) {
      const parts = key.split("::");
      if (parts.length >= 3 && parts[1]) artistKeys.add(parts[1]);
    }
    for (const artist of artistKeys) {
      if (bundle.artists[artist] != null) artists[artist] = bundle.artists[artist];
    }
  }
  return json({
    version: field(bundle.version, 32) || version,
    generatedAtMs: Number(bundle.generatedAtMs) || 0,
    items,
    popularity,
    artists
  });
}

async function maybeRecoCleanup(env, now) {
  if (!env.DB || !env.INSTALLS) return;
  try {
    const key = "reco:last_cleanup";
    const last = Number(await env.INSTALLS.get(key)) || 0;
    if (now - last < DAY_MS) return;
    await env.INSTALLS.put(key, String(now), { expirationTtl: 7 * 24 * 3600 });
    const cutoff = now - RECO_RETENTION_DAYS * DAY_MS;
    await env.DB.prepare(`DELETE FROM reco_interactions WHERE event_ts < ?1`).bind(cutoff).run();
  } catch {
    // Cleanup is best-effort; never fail a contribution because of it.
  }
}

async function recoExport(url, env) {
  const since = Math.max(0, Number(url.searchParams.get("since")) || 0);
  const until = Math.max(0, Number(url.searchParams.get("until")) || Date.now());
  const limit = Math.min(5000, Math.max(1, Number(url.searchParams.get("limit")) || 2000));
  const rows = await env.DB.prepare(
    `SELECT i.contributor_hash, i.track_key, i.event_ts, i.active_play_ms, i.completed, i.end_reason, i.source, i.weight,
            t.title, t.artist, t.album, t.duration_ms
     FROM reco_interactions i
     JOIN reco_tracks t ON t.track_key = i.track_key
     JOIN reco_contributors c ON c.token_hash = i.contributor_hash AND c.revoked_at_ms = 0
     WHERE i.event_ts >= ?1 AND i.event_ts <= ?2 AND i.weight != 0
       AND i.track_key IN (
         SELECT i2.track_key
         FROM reco_interactions i2
         JOIN reco_contributors c2 ON c2.token_hash = i2.contributor_hash
         WHERE c2.revoked_at_ms = 0
         GROUP BY i2.track_key
         HAVING COUNT(DISTINCT i2.contributor_hash) >= ?3
       )
     ORDER BY i.event_ts ASC
     LIMIT ?4`
  ).bind(since, until, RECO_MIN_TRACK_CONTRIBUTORS, limit).all();
  return json({
    since,
    until,
    minContributors: RECO_MIN_TRACK_CONTRIBUTORS,
    rows: rows.results || []
  });
}

async function recoPublish(request, env) {
  if (!env.INSTALLS) return json({ error: "KV namespace (INSTALLS) is not bound on worker" }, 503);
  const parsed = await parseBody(request, 9 * 1024 * 1024);
  if (parsed.error) return parsed.error;
  const body = parsed.data || {};
  const version = field(body.version, 32);
  if (!/^[A-Za-z0-9._-]{1,32}$/.test(version)) return json({ error: "invalid version" }, 400);
  const items = body.items;
  if (!items || typeof items !== "object" || Array.isArray(items)) return json({ error: "invalid items" }, 400);
  const payload = {
    version,
    generatedAtMs: Number(body.generatedAtMs) || Date.now(),
    items,
    popularity: body.popularity && typeof body.popularity === "object" ? body.popularity : {},
    artists: body.artists && typeof body.artists === "object" ? body.artists : {}
  };
  const serialized = JSON.stringify(payload);
  if (serialized.length > 8 * 1024 * 1024) return json({ error: "bundle too large" }, 413);
  await env.INSTALLS.put(`reco:bundle:${version}`, serialized);
  await env.INSTALLS.put("reco:bundle:latest", serialized);
  if (env.DB) {
    await ensureD1Schema(env.DB);
    await env.DB.prepare(
      `INSERT INTO reco_model (version, created_at_ms, manifest_json, bundle_key)
       VALUES (?1, ?2, ?3, ?4)
       ON CONFLICT(version) DO UPDATE SET created_at_ms = excluded.created_at_ms, manifest_json = excluded.manifest_json, bundle_key = excluded.bundle_key`
    ).bind(version, payload.generatedAtMs, JSON.stringify({
      itemCount: Object.keys(items).length,
      bytes: serialized.length
    }), `reco:bundle:${version}`).run();
  }
  return json({ ok: true, version, bytes: serialized.length, itemCount: Object.keys(items).length });
}

export class SyncRoomDO {
  constructor(state, env) {
    this.state = state;
    this.env = env;
    this.room = null;
    this.jam = null;
    this.jamStoppedAtMs = 0;
    this.pair = null;
    this.commands = {};
    this.commandReceipts = {};
    this.loaded = false;
  }

  async ensureLoaded(roomIdForMigration = "") {
    if (this.loaded) return;
    await this.state.blockConcurrencyWhile(async () => {
      if (this.loaded) return;
      const [room, jam, jamStoppedAtMs, pair, commands, commandReceipts] = await Promise.all([
        this.state.storage.get("room"),
        this.state.storage.get("jam"),
        this.state.storage.get("jamStoppedAtMs"),
        this.state.storage.get("pair"),
        this.state.storage.get("commands"),
        this.state.storage.get("commandReceipts")
      ]);
      this.room = room || null;
      this.jam = jam || null;
      this.jamStoppedAtMs = Number(jamStoppedAtMs) || 0;
      this.pair = pair || null;
      this.commands = commands || {};
      this.commandReceipts = commandReceipts || {};

      // Seamless one-time migration from legacy KV rooms
      if (!this.room && roomIdForMigration && this.env.INSTALLS) {
        const kvRoom = await this.env.INSTALLS.get(`sync:room:${roomIdForMigration}`, { type: "json" });
        if (kvRoom) {
          this.room = kvRoom;
          await this.state.storage.put("room", kvRoom);
          if (!this.jam) {
            const kvJam = await this.env.INSTALLS.get(`sync:jam:${roomIdForMigration}`, { type: "json" });
            if (kvJam) {
              this.jam = kvJam;
              await this.state.storage.put("jam", kvJam);
            }
          }
        }
      }
      this.loaded = true;
    });
  }

  authorize(request) {
    if (!this.room) return json({ error: "room not found" }, 404);
    const secret = extractBearer(request);
    if (!secret || !timingSafeEqual(secret, this.room.roomSecret || "")) {
      return json({ error: "unauthorized" }, 401);
    }
    return null;
  }

  popCommands(deviceId, now) {
    if (!deviceId || !this.commands || !Array.isArray(this.commands[deviceId])) return [];
    const list = this.commands[deviceId].filter((c) => now - c.createdAtMs <= SYNC_COMMAND_TTL_MS);
    delete this.commands[deviceId];
    return list;
  }

  ensureSyncState() {
    this.room.syncCursor = Number.isSafeInteger(this.room.syncCursor) && this.room.syncCursor >= 0
      ? this.room.syncCursor
      : 0;
    this.room.minRetainedCursor = Number.isSafeInteger(this.room.minRetainedCursor) && this.room.minRetainedCursor >= 0
      ? this.room.minRetainedCursor
      : 0;
    this.room.entityRegistry = this.room.entityRegistry && typeof this.room.entityRegistry === "object"
      ? this.room.entityRegistry
      : { byId: {}, byKey: {} };
    this.room.entityRegistry.byId = this.room.entityRegistry.byId || {};
    this.room.entityRegistry.byKey = this.room.entityRegistry.byKey || {};
    this.room.tombstones = Array.isArray(this.room.tombstones) ? this.room.tombstones : [];
  }

  advanceSyncCursor() {
    this.room.syncCursor = (Number(this.room.syncCursor) || 0) + 1;
    return this.room.syncCursor;
  }

  entityKey(entityType, ref) {
    return syncEntityKey(entityType, ref);
  }

  entityData(entityType, ref) {
    return syncEntityData(entityType, ref);
  }

  upsertSyncEntity(entityType, ref, seen) {
    if (Object.prototype.hasOwnProperty.call(ref, "cursor")) {
      return { error: json({ error: "cursor must not be sent in push" }, 400) };
    }
    const hasEntityId = Object.prototype.hasOwnProperty.call(ref, "entityId");
    const hasRevision = Object.prototype.hasOwnProperty.call(ref, "revision");
    if (hasEntityId !== hasRevision) {
      return { error: json({ error: "entityId and revision must be supplied together" }, 400) };
    }
    if (hasEntityId && (!ref.entityId || typeof ref.entityId !== "string" ||
        !Number.isSafeInteger(ref.revision) || ref.revision <= 0)) {
      return { error: json({ error: "invalid entity precondition" }, 400) };
    }

    const entityKey = this.entityKey(entityType, ref);
    const seenKey = hasEntityId ? `${entityType}:id:${ref.entityId}` : entityKey;
    const registry = this.room.entityRegistry;
    if (seen.has(seenKey)) {
      const current = seen.get(seenKey);
      const record = registry.byId[current.entityId];
      if (record && entityType === "track") {
        const data = { ...record.data, ...this.entityData(entityType, ref) };
        if (typeof ref.isFavorite !== "boolean" && typeof record.data.isFavorite === "boolean") {
          data.isFavorite = record.data.isFavorite;
        }
        if (JSON.stringify(record.data) !== JSON.stringify(data)) {
          record.data = data;
          record.revision += 1;
          record.cursor = this.advanceSyncCursor();
        }
        current.revision = record.revision;
        current.cursor = record.cursor;
      }
      return { value: { ...ref, ...current } };
    }

    let record = hasEntityId
      ? registry.byId[ref.entityId]
      : registry.byId[registry.byKey[entityKey]];
    if (record && record.deletedAtMs) {
      return { error: json({ error: "entity deleted", entityId: record.entityId }, 410) };
    }
    if (hasEntityId && (!record || record.entityType !== entityType || record.revision !== ref.revision)) {
      return {
        error: json({
          error: "entity revision conflict",
          entityId: ref.entityId,
          expectedRevision: record?.revision || null
        }, 409)
      };
    }

    const data = this.entityData(entityType, ref);
    if (record && entityType === "track" && typeof ref.isFavorite !== "boolean" &&
        typeof record.data.isFavorite === "boolean") {
      data.isFavorite = record.data.isFavorite;
    }
    if (!record) {
      const entityId = randomHex(16);
      record = {
        entityType,
        entityId,
        entityKey,
        revision: 1,
        cursor: this.advanceSyncCursor(),
        data
      };
      registry.byId[entityId] = record;
      registry.byKey[entityKey] = entityId;
    } else if (JSON.stringify(record.data) !== JSON.stringify(data)) {
      if (registry.byKey[record.entityKey] === record.entityId && record.entityKey !== entityKey) {
        delete registry.byKey[record.entityKey];
      }
      record.entityKey = entityKey;
      record.revision += 1;
      record.cursor = this.advanceSyncCursor();
      record.data = data;
      registry.byKey[entityKey] = record.entityId;
    }

    const value = {
      entityId: record.entityId,
      revision: record.revision,
      cursor: record.cursor
    };
    seen.set(seenKey, value);
    return { value: { ...ref, ...value } };
  }

  applyEntityFields(device, body, capabilities) {
    const withIds = capabilities.has("sync_entity_ids_v1");
    if (!withIds) {
      return {
        tracks: Array.isArray(body.tracks) ? sanitizeSyncTrackList(body.tracks, 2000) : (device.tracks || []),
        playlists: Array.isArray(body.playlists) ? sanitizeSyncPlaylists(body.playlists) : (device.playlists || []),
        favorites: Array.isArray(body.favorites) ? sanitizeSyncTrackList(body.favorites, 1000) : (device.favorites || [])
      };
    }

    this.ensureSyncState();
    const seen = new Map();
    const assignTrack = (track, entityType = "track") => {
      const sanitized = sanitizeSyncTrack(track);
      if (!sanitized) return null;
      return this.upsertSyncEntity(entityType, sanitized, seen);
    };
    const tracks = Array.isArray(body.tracks)
      ? sanitizeSyncTrackList(body.tracks, 2000).map((track) => assignTrack(track))
      : (device.tracks || []).map((track) => this.hydrateEntityRef("track", track, seen));
    const favorites = Array.isArray(body.favorites)
      ? sanitizeSyncTrackList(body.favorites, 1000).map((track) => assignTrack({
          ...track,
          isFavorite: typeof track.isFavorite === "boolean" ? track.isFavorite : true
        }, "track"))
      : (device.favorites || []).map((track) => this.hydrateEntityRef("track", track, seen));
    const playlists = Array.isArray(body.playlists)
      ? sanitizeSyncPlaylists(body.playlists)
      : (device.playlists || []).map((playlist) => this.hydrateEntityRef("playlist", playlist, seen)).filter(Boolean);

    for (let i = 0; i < playlists.length; i++) {
      const playlist = playlists[i];
      const assignedTracks = [];
      for (const track of playlist.tracks || []) {
        // Rehydrated refs carry server cursors; upserts must never receive one.
        const trackRef = { ...track };
        delete trackRef.cursor;
        const assigned = assignTrack(trackRef);
        if (assigned.error) return assigned;
        if (assigned.value) assignedTracks.push(assigned.value);
      }
      playlist.tracks = assignedTracks;
      const playlistRef = { ...playlist };
      delete playlistRef.cursor;
      const assignedPlaylist = this.upsertSyncEntity("playlist", playlistRef, seen);
      if (assignedPlaylist.error) return assignedPlaylist;
      playlists[i] = assignedPlaylist.value;
    }

    for (const list of [tracks, favorites]) {
      for (let i = 0; i < list.length; i++) {
        if (list[i].error) return list[i];
        if (list[i].value) list[i] = list[i].value;
      }
    }
    return { tracks, playlists, favorites };
  }

  hydrateEntityRef(entityType, ref, seen) {
    const sanitized = entityType === "playlist"
      ? { ...ref, name: field(ref?.name, 80), tracks: Array.isArray(ref?.tracks) ? ref.tracks : [] }
      : sanitizeSyncTrack(ref);
    if (!sanitized) return null;
    if (entityType === "playlist") {
      sanitized.tracks = sanitized.tracks
        .map((track) => this.hydrateEntityRef("track", track, seen))
        .filter(Boolean);
    }
    const registry = this.room.entityRegistry;
    const entityId = sanitized.entityId || registry.byKey[this.entityKey(entityType, sanitized)];
    let record = entityId ? registry.byId[entityId] : null;
    if (!record) {
      const input = { ...sanitized };
      delete input.cursor;
      if (!input.entityId) delete input.revision;
      const created = this.upsertSyncEntity(entityType, input, seen);
      if (created.error) return null;
      record = registry.byId[created.value.entityId];
    }
    if (!record || record.deletedAtMs || record.entityType !== entityType) return null;
    if (entityType === "playlist") {
      const tracks = [];
      for (const trackId of record.data.tracks || []) {
        const trackRecord = registry.byId[trackId];
        if (!trackRecord || trackRecord.deletedAtMs || trackRecord.entityType !== "track") continue;
        tracks.push({
          ...trackRecord.data,
          entityId: trackRecord.entityId,
          revision: trackRecord.revision,
          cursor: trackRecord.cursor
        });
      }
      return {
        name: record.data.name,
        tracks,
        entityId: record.entityId,
        revision: record.revision,
        cursor: record.cursor
      };
    }
    return {
      ...record.data,
      entityId: record.entityId,
      revision: record.revision,
      cursor: record.cursor
    };
  }

  hydrateRoomEntities() {
    this.ensureSyncState();
    const seen = new Map();
    for (const device of this.room.devices || []) {
      device.tracks = (device.tracks || [])
        .map((track) => this.hydrateEntityRef("track", track, seen))
        .filter(Boolean);
      device.favorites = (device.favorites || [])
        .map((track) => this.hydrateEntityRef("track", track, seen))
        .filter(Boolean);
      device.playlists = (device.playlists || [])
        .map((playlist) => this.hydrateEntityRef("playlist", playlist, seen))
        .filter(Boolean);
    }
  }

  addTombstone(input, deviceId, now) {
    const entityType = field(input.entityType, 24);
    const entityId = field(input.entityId, 128);
    const sourceDeviceId = field(input.deviceId, 80);
    if (!["track", "playlist", "favorite"].includes(entityType) ||
        !entityId || !sourceDeviceId || sourceDeviceId !== deviceId) {
      return { error: json({ error: "invalid tombstone" }, 400) };
    }
    if (entityType === "favorite") {
      return { error: json({ error: "favorites are versioned state and do not use tombstones" }, 400) };
    }
    const requestedTombstoneId = field(input.tombstoneId, 64);
    if (requestedTombstoneId && !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(requestedTombstoneId)) {
      return { error: json({ error: "tombstoneId must be a UUID" }, 400) };
    }
    const duplicateById = requestedTombstoneId
      ? this.room.tombstones.find((item) => item.tombstoneId === requestedTombstoneId)
      : null;
    if (duplicateById) {
      if (duplicateById.entityType !== entityType || duplicateById.entityId !== entityId ||
          duplicateById.deviceId !== deviceId) {
        return { error: json({ error: "tombstoneId already used" }, 409) };
      }
      return { value: duplicateById };
    }

    const registry = this.room.entityRegistry;
    const record = registry.byId[entityId];
    if (!record || record.entityType !== entityType) {
      return { error: json({ error: "entity not found" }, 404) };
    }
    if (record.deletedAtMs) {
      const duplicate = this.room.tombstones.find((item) =>
        item.entityType === entityType && item.entityId === entityId
      );
      return duplicate
        ? { value: duplicate }
        : { error: json({ error: "entity not found" }, 404) };
    }
    record.deletedAtMs = now;
    delete registry.byKey[record.entityKey];

    const cursor = this.advanceSyncCursor();
    const tombstone = {
      entityType,
      entityId,
      deviceId,
      deletedAtMs: now,
      tombstoneId: requestedTombstoneId || crypto.randomUUID(),
      cursor
    };
    record.cursor = cursor;
    this.room.tombstones.push(tombstone);
    return { value: tombstone };
  }

  pruneTombstones(now) {
    this.ensureSyncState();
    const activeDevices = (this.room.devices || []).filter(
      (device) => now - (Number(device.lastSeenAtMs) || 0) <= SYNC_DEVICE_ACTIVE_MS
    );
    const kept = [];
    for (const tombstone of this.room.tombstones) {
      const allActiveDevicesAcked = activeDevices.length > 0 &&
        activeDevices.every((device) => (Number(device.syncCursor) || 0) >= tombstone.cursor);
      const expired = now - tombstone.deletedAtMs >= SYNC_TOMBSTONE_RETENTION_MS;
      if (allActiveDevicesAcked || expired) {
        this.room.minRetainedCursor = Math.max(this.room.minRetainedCursor, tombstone.cursor);
      } else {
        kept.push(tombstone);
      }
    }
    this.room.tombstones = kept;
  }

  // Normalize commands created by pre-ACK clients so they can still be delivered
  // and acknowledged by negotiated receivers instead of being silently dropped.
  normalizeLegacyCommand(command, now) {
    if (!command.commandId) {
      command.commandId = command.id || crypto.randomUUID();
      command.legacy = true;
    }
    if (!Number.isSafeInteger(command.attempts) || command.attempts < 0) command.attempts = 0;
    if (!Number.isSafeInteger(command.retryAtMs)) command.retryAtMs = 0;
    if (!Number.isSafeInteger(command.expiresAtMs)) {
      command.expiresAtMs = (Number.isSafeInteger(command.createdAtMs) ? command.createdAtMs : now) +
        SYNC_COMMAND_TTL_MS;
    }
    return command;
  }

  deliverCommands(deviceId, now) {
    const pending = Array.isArray(this.commands[deviceId]) ? this.commands[deviceId] : [];
    const deliver = [];
    const keep = [];
    for (const rawCommand of pending) {
      const command = this.normalizeLegacyCommand(rawCommand, now);
      const receiptKey = `${deviceId}:${command.commandId}`;
      let receipt = this.commandReceipts[receiptKey];
      if (!receipt) {
        // Synthesize a receipt so /sync/command/ack can settle this delivery.
        receipt = {
          commandId: command.commandId,
          targetDeviceId: deviceId,
          payloadKey: JSON.stringify({
            fromDeviceId: command.fromDeviceId,
            targetDeviceId: deviceId,
            command: command.command,
            positionMs: Math.max(0, Number(command.positionMs) || 0),
            track: command.track || null
          }),
          status: "pending",
          expiresAtMs: now + SYNC_COMMAND_IDEMPOTENCY_TTL_MS
        };
        this.commandReceipts[receiptKey] = receipt;
      }
      if (receipt.status !== "pending" || now >= command.expiresAtMs ||
          command.attempts >= SYNC_COMMAND_MAX_ATTEMPTS) {
        if (receipt.status === "pending") receipt.status = "expired";
        continue;
      }
      if (now < (command.retryAtMs || 0)) {
        keep.push(command);
        continue;
      }
      command.attempts += 1;
      command.lastDeliveredAtMs = now;
      command.retryAtMs = Math.min(
        command.expiresAtMs,
        now + Math.min(1000 * (2 ** (command.attempts - 1)), SYNC_COMMAND_MAX_BACKOFF_MS)
      );
      deliver.push(command);
      keep.push(command);
    }
    if (keep.length) this.commands[deviceId] = keep;
    else delete this.commands[deviceId];
    return deliver;
  }

  async fetch(request) {
    const url = new URL(request.url);
    const now = Date.now();

    if (url.pathname === "/pair-put" && request.method === "POST") {
      await this.ensureLoaded();
      const body = await request.json();
      this.pair = {
        roomId: body.roomId,
        roomSecret: body.roomSecret,
        expiresAtMs: body.expiresAtMs
      };
      await this.state.storage.put("pair", this.pair);
      return json({ ok: true });
    }

    if (url.pathname === "/pair-consume" && request.method === "POST") {
      await this.ensureLoaded();
      if (!this.pair || (this.pair.expiresAtMs && this.pair.expiresAtMs < now)) {
        this.pair = null;
        await this.state.storage.delete("pair");
        return json({ error: "pair code invalid or expired" }, 404);
      }
      const out = this.pair;
      this.pair = null;
      await this.state.storage.delete("pair");
      return json(out);
    }

    if (url.pathname === "/create" && request.method === "POST") {
      const body = await request.json();
      const negotiation = syncNegotiation(body);
      if (negotiation.error) return negotiation.error;
      this.room = {
        roomId: body.roomId,
        roomSecret: body.roomSecret,
        createdAtMs: now,
        updatedAtMs: now,
        syncCursor: 0,
        minRetainedCursor: 0,
        entityRegistry: { byId: {}, byKey: {} },
        tombstones: [],
        devices: [
          {
            deviceId: field(body.deviceId, 80),
            deviceName: field(body.deviceName, 48) || "LogaRhythm Device",
            platform: field(body.platform, 24) || "android",
            appVersion: field(body.appVersion, 24),
            joinedAtMs: now,
            lastSeenAtMs: now,
            syncCursor: 0,
            ...(negotiation.version === SYNC_PROTOCOL_VERSION
              ? {
                  protocolVersion: SYNC_PROTOCOL_VERSION,
                  capabilities: [...negotiation.capabilities]
                }
              : {}),
            listeningState: null,
            recentHistory: [],
            tracks: [],
            playlists: [],
            favorites: []
          }
        ]
      };
      this.jam = null;
      this.commands = {};
      this.commandReceipts = {};
      this.loaded = true;
      await this.state.storage.put({
        room: this.room,
        commands: this.commands,
        commandReceipts: this.commandReceipts
      });
      await this.state.storage.delete("jam");
      const response = { serverTimeMs: now, room: publicRoom(this.room) };
      if (negotiation.version === SYNC_PROTOCOL_VERSION) {
        response.protocolVersion = SYNC_PROTOCOL_VERSION;
        response.capabilities = [...negotiation.capabilities];
      }
      return json(response);
    }

    if (url.pathname === "/join" && request.method === "POST") {
      const body = await request.json();
      const negotiation = syncNegotiation(body);
      if (negotiation.error) return negotiation.error;
      await this.ensureLoaded(field(body.roomId, 64));
      if (!this.room) return json({ error: "room not found" }, 404);
      if (!timingSafeEqual(String(body.roomSecret || "").trim(), this.room.roomSecret || "")) {
        return json({ error: "unauthorized" }, 401);
      }
      const deviceId = field(body.deviceId, 80);
      const devices = Array.isArray(this.room.devices) ? this.room.devices : [];
      const idx = devices.findIndex((d) => d.deviceId === deviceId);
      if (idx === -1 && devices.length >= SYNC_MAX_DEVICES) {
        return json({ error: "room full" }, 409);
      }
      const existing = idx >= 0 ? devices[idx] : {};
      const updated = {
        ...existing,
        deviceId,
        deviceName: field(body.deviceName, 48) || existing.deviceName || "LogaRhythm Device",
        platform: field(body.platform, 24) || existing.platform || "android",
        appVersion: field(body.appVersion, 24) || existing.appVersion || "",
        joinedAtMs: existing.joinedAtMs || now,
        lastSeenAtMs: now,
        syncCursor: Number(existing.syncCursor) || 0,
        ...(negotiation.version === SYNC_PROTOCOL_VERSION
          ? {
              protocolVersion: SYNC_PROTOCOL_VERSION,
              capabilities: [...negotiation.capabilities]
            }
          : {}),
        listeningState: existing.listeningState ?? null,
        recentHistory: Array.isArray(existing.recentHistory) ? existing.recentHistory : [],
        tracks: Array.isArray(existing.tracks) ? existing.tracks : [],
        playlists: Array.isArray(existing.playlists) ? existing.playlists : [],
        favorites: Array.isArray(existing.favorites) ? existing.favorites : []
      };
      if (idx >= 0) devices[idx] = updated;
      else devices.push(updated);
      this.room.devices = devices;
      this.room.updatedAtMs = now;
      await this.state.storage.put("room", this.room);
      const response = {
        roomId: this.room.roomId,
        roomSecret: this.room.roomSecret,
        serverTimeMs: now,
        room: publicRoom(this.room)
      };
      if (negotiation.version === SYNC_PROTOCOL_VERSION) {
        response.protocolVersion = SYNC_PROTOCOL_VERSION;
        response.capabilities = [...negotiation.capabilities];
      }
      return json(response);
    }

    if (url.pathname === "/verify" && request.method === "POST") {
      const body = await request.json();
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;
      return json({ roomId: this.room.roomId, roomSecret: this.room.roomSecret });
    }

    if (url.pathname === "/leave" && request.method === "POST") {
      const body = await request.json();
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;
      const deviceId = field(body.deviceId, 80);
      const remaining = (this.room.devices || []).filter((d) => d.deviceId !== deviceId);
      if (remaining.length === 0) {
        this.room = null;
        this.jam = null;
        this.commands = {};
        await this.state.storage.deleteAll();
      } else {
        this.room.devices = remaining;
        this.room.updatedAtMs = now;
        delete this.commands[deviceId];
        await this.state.storage.put({ room: this.room, commands: this.commands });
      }
      return json({ ok: true, serverTimeMs: now });
    }

    if (url.pathname === "/push" && request.method === "POST") {
      const body = await request.json();
      const negotiation = syncNegotiation(body);
      if (negotiation.error) return negotiation.error;
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;
      const deviceId = field(body.deviceId, 80);
      if (!deviceId) return json({ error: "invalid deviceId" }, 400);
      if (negotiation.capabilities.has("sync_tombstones_v1") &&
          !negotiation.capabilities.has("sync_cursor_v1")) {
        return json({ error: "sync_tombstones_v1 requires sync_cursor_v1" }, 400);
      }
      if (negotiation.capabilities.has("sync_tombstones_v1") && body.tombstones !== undefined &&
          !Array.isArray(body.tombstones)) {
        return json({ error: "tombstones must be an array" }, 400);
      }
      const originalRoom = this.room;
      if (negotiation.capabilities.has("sync_entity_ids_v1") ||
          negotiation.capabilities.has("sync_tombstones_v1")) {
        this.room = structuredClone(this.room);
        this.ensureSyncState();
      }
      if (negotiation.capabilities.has("sync_entity_ids_v1")) this.hydrateRoomEntities();
      const devices = Array.isArray(this.room.devices) ? this.room.devices : [];
      const idx = devices.findIndex((d) => d.deviceId === deviceId);
      if (idx === -1 && devices.length >= SYNC_MAX_DEVICES) {
        this.room = originalRoom;
        return json({ error: "room full" }, 409);
      }
      const existing = idx >= 0 ? devices[idx] : {};
      const entityFields = this.applyEntityFields(existing, body, negotiation.capabilities);
      if (entityFields.error) {
        this.room = originalRoom;
        return entityFields.error;
      }
      const updated = {
        ...existing,
        deviceId,
        deviceName: field(body.deviceName, 48) || existing.deviceName || "LogaRhythm Device",
        platform: field(body.platform, 24) || existing.platform || "android",
        appVersion: field(body.appVersion, 24) || existing.appVersion || "",
        joinedAtMs: existing.joinedAtMs || now,
        lastSeenAtMs: now,
        listeningState: body.clearListeningState === true
          ? null
          : (body.listeningState !== undefined ? sanitizeListeningState(body.listeningState, now) : (existing.listeningState ?? null)),
        recentHistory: Array.isArray(body.recentHistory)
          ? sanitizeRecentHistory(body.recentHistory, now)
          : (Array.isArray(existing.recentHistory) ? existing.recentHistory : []),
        playEvents: Array.isArray(body.playEvents)
          ? mergePlayEvents(existing.playEvents, body.playEvents, deviceId)
          : (Array.isArray(existing.playEvents) ? existing.playEvents : []),
        tracks: entityFields.tracks,
        playlists: entityFields.playlists,
        favorites: entityFields.favorites,
        ...(negotiation.version === SYNC_PROTOCOL_VERSION
          ? {
              protocolVersion: SYNC_PROTOCOL_VERSION,
              capabilities: [...negotiation.capabilities]
            }
          : {})
      };
      // Auto-tombstoning a playlist absent from the pushed list is only safe when the
      // client explicitly certifies the playlist list is a complete snapshot. Partial
      // pushes (limits, errors, favorite-only pushes) must never delete server state.
      const playlistSnapshotComplete = body.playlistSnapshotComplete === true;
      if (playlistSnapshotComplete && negotiation.capabilities.has("sync_tombstones_v1") &&
          Array.isArray(body.playlists)) {
        const oldPlaylists = Array.isArray(existing.playlists) ? existing.playlists : [];
        const newPlaylistsById = new Map((updated.playlists || []).map((playlist) => [playlist.entityId, playlist]));
        for (const oldPlaylist of oldPlaylists) {
          if (!oldPlaylist.entityId) continue;
          const currentPlaylist = newPlaylistsById.get(oldPlaylist.entityId);
          if (!currentPlaylist) {
            const result = this.addTombstone({
              entityType: "playlist",
              entityId: oldPlaylist.entityId,
              deviceId
            }, deviceId, now);
            if (result.error) {
              this.room = originalRoom;
              return result.error;
            }
            continue;
          }
        }
      }
      if (idx >= 0) devices[idx] = updated;
      else devices.push(updated);
      this.room.devices = devices;
      this.room.updatedAtMs = now;

      if (negotiation.capabilities.has("sync_tombstones_v1")) {
        for (const tombstone of body.tombstones || []) {
          const result = this.addTombstone(tombstone, deviceId, now);
          if (result.error) {
            this.room = originalRoom;
            return result.error;
          }
        }
      }
      if (negotiation.capabilities.has("sync_entity_ids_v1")) this.hydrateRoomEntities();
      this.pruneTombstones(now);
      const pendingCommands = negotiation.capabilities.has("sync_command_ack_v1")
        ? this.deliverCommands(deviceId, now)
        : this.popCommands(deviceId, now);
      await this.state.storage.put({
        room: this.room,
        commands: this.commands,
        commandReceipts: this.commandReceipts
      });
      const response = {
        serverTimeMs: now,
        room: publicRoom(this.room),
        pendingCommands
      };
      if (negotiation.version === SYNC_PROTOCOL_VERSION) {
        response.protocolVersion = SYNC_PROTOCOL_VERSION;
        response.capabilities = [...negotiation.capabilities];
      }
      if (negotiation.capabilities.has("sync_cursor_v1")) {
        response.nextCursor = this.room.syncCursor;
      }
      if (negotiation.capabilities.has("sync_tombstones_v1")) {
        response.tombstones = this.room.tombstones.filter((tombstone) => tombstone.cursor > 0);
        response.fullSnapshotRequired = false;
      }
      return json(response);
    }

    if (url.pathname === "/pull" && request.method === "GET") {
      const roomId = field(url.searchParams.get("room") || "", 64);
      const deviceId = field(url.searchParams.get("deviceId") || "", 80);
      const negotiation = syncNegotiation(url.searchParams);
      if (negotiation.error) return negotiation.error;
      await this.ensureLoaded(roomId);
      const err = this.authorize(request);
      if (err) return err;
      const afterCursorRaw = url.searchParams.has("afterCursor")
        ? Number(url.searchParams.get("afterCursor"))
        : 0;
      if (!Number.isSafeInteger(afterCursorRaw) || afterCursorRaw < 0) {
        return json({ error: "invalid afterCursor" }, 400);
      }
      if (negotiation.capabilities.has("sync_tombstones_v1") &&
          !negotiation.capabilities.has("sync_cursor_v1")) {
        return json({ error: "sync_tombstones_v1 requires sync_cursor_v1" }, 400);
      }
      if (negotiation.capabilities.has("sync_entity_ids_v1") ||
          negotiation.capabilities.has("sync_tombstones_v1")) {
        this.room = structuredClone(this.room);
        this.ensureSyncState();
      }
      if (negotiation.capabilities.has("sync_entity_ids_v1")) this.hydrateRoomEntities();
      this.pruneTombstones(now);
      const pendingCommands = negotiation.capabilities.has("sync_command_ack_v1")
        ? this.deliverCommands(deviceId, now)
        : this.popCommands(deviceId, now);
      const response = {
        serverTimeMs: now,
        room: publicRoom(this.room),
        pendingCommands
      };
      if (negotiation.version === SYNC_PROTOCOL_VERSION) {
        response.protocolVersion = SYNC_PROTOCOL_VERSION;
        response.capabilities = [...negotiation.capabilities];
      }
      if (negotiation.capabilities.has("sync_cursor_v1")) {
        response.nextCursor = this.room.syncCursor || 0;
      }
      if (negotiation.capabilities.has("sync_tombstones_v1")) {
        response.tombstones = this.room.tombstones.filter(
          (tombstone) => tombstone.cursor > afterCursorRaw
        );
        response.fullSnapshotRequired = afterCursorRaw < (this.room.minRetainedCursor || 0);
      }
      await this.state.storage.put({
        room: this.room,
        commands: this.commands,
        commandReceipts: this.commandReceipts
      });
      return json(response);
    }

    if (url.pathname === "/command/ack" && request.method === "POST") {
      const body = await request.json();
      const negotiation = syncNegotiation(body);
      if (negotiation.error) return negotiation.error;
      if (!negotiation.capabilities.has("sync_command_ack_v1")) {
        return json({ error: "sync_command_ack_v1 capability required" }, 400);
      }
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;
      const commandId = field(body.commandId, 128);
      const targetDeviceId = field(body.targetDeviceId, 80);
      const outcome = field(body.outcome, 24);
      if (!commandId || !targetDeviceId ||
          !["applied", "accepted", "rejected", "unsupported", "retryable"].includes(outcome)) {
        return json({ error: "invalid command ACK" }, 400);
      }

      const receiptKey = `${targetDeviceId}:${commandId}`;
      const receipt = this.commandReceipts[receiptKey];
      if (!receipt || receipt.targetDeviceId !== targetDeviceId) {
        return json({ error: "command not found" }, 404);
      }
      if (receipt.status !== "pending") {
        return json({
          ok: true,
          commandId,
          ackedAtMs: receipt.ackedAtMs
        });
      }
      const commands = Array.isArray(this.commands[targetDeviceId])
        ? this.commands[targetDeviceId]
        : [];
      const command = commands.find((item) => item.commandId === commandId);
      if (!command) return json({ error: "command not found" }, 404);
      const previousAck = receipt.lastAck;
      if (previousAck && previousAck.outcome === outcome &&
          previousAck.attempts === command.attempts) {
        return json({
          ok: true,
          commandId,
          ackedAtMs: previousAck.ackedAtMs
        });
      }

      const ackedAtMs = now;
      const detail = field(body.detail, 240);
      receipt.lastAck = { outcome, attempts: command.attempts, ackedAtMs, detail };
      if (outcome === "retryable") {
        const backoffMs = Math.min(
          1000 * (2 ** Math.max(0, command.attempts - 1)),
          SYNC_COMMAND_MAX_BACKOFF_MS
        );
        command.retryAtMs = Math.min(command.expiresAtMs, now + backoffMs);
        if (command.attempts >= SYNC_COMMAND_MAX_ATTEMPTS) {
          receipt.status = "exhausted";
          receipt.ackedAtMs = ackedAtMs;
          this.commands[targetDeviceId] = commands.filter((item) => item !== command);
        }
      } else {
        receipt.status = "terminal";
        receipt.outcome = outcome;
        receipt.ackedAtMs = ackedAtMs;
        receipt.detail = detail;
        this.commands[targetDeviceId] = commands.filter((item) => item !== command);
      }
      await this.state.storage.put({
        commands: this.commands,
        commandReceipts: this.commandReceipts
      });
      const response = { ok: true, commandId, ackedAtMs };
      if (detail) response.detail = detail;
      return json(response);
    }

    if (url.pathname === "/cursor/ack" && request.method === "POST") {
      const body = await request.json();
      const negotiation = syncNegotiation(body);
      if (negotiation.error) return negotiation.error;
      if (!negotiation.capabilities.has("sync_cursor_v1") ||
          !negotiation.capabilities.has("sync_tombstones_v1")) {
        return json({ error: "sync_cursor_v1 and sync_tombstones_v1 capabilities required" }, 400);
      }
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;
      this.ensureSyncState();
      const deviceId = field(body.deviceId, 80);
      const cursor = Number(body.cursor);
      const device = (this.room.devices || []).find((item) => item.deviceId === deviceId);
      if (!device || !Number.isSafeInteger(cursor) || cursor < 0 || cursor > this.room.syncCursor) {
        return json({ error: "invalid cursor acknowledgement" }, 400);
      }
      device.syncCursor = Math.max(Number(device.syncCursor) || 0, cursor);
      this.pruneTombstones(now);
      await this.state.storage.put("room", this.room);
      return json({ ok: true, deviceId, cursor: device.syncCursor });
    }

    if (url.pathname === "/jam" && request.method === "POST") {
      const body = await request.json();
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;
      const action = field(body.action, 24).toLowerCase();
      if (action === "stop" || action === "end") {
        this.jam = null;
        this.jamStoppedAtMs = now;
        await this.state.storage.delete("jam");
        await this.state.storage.put("jamStoppedAtMs", now);
        return json({ serverTimeMs: now, jam: null });
      }
      if (this.jam && now - this.jam.serverTimeMs > SYNC_JAM_TTL_MS) {
        this.jam = null;
        await this.state.storage.delete("jam");
      }
      // Prevent delayed background heartbeats ("update") from reviving a Jam that was stopped.
      if (action !== "start" && (!this.jam || (this.jamStoppedAtMs > 0 && now - this.jamStoppedAtMs < 2500))) {
        return json({ serverTimeMs: now, jam: null });
      }
      const deviceId = field(body.deviceId, 80);
      if (!deviceId) return json({ error: "invalid deviceId" }, 400);

      const track = sanitizeJamTrack(body.track) || (action === "update" ? this.jam?.track : null) || null;
      if (!track) return json({ error: "track required" }, 400);

      const isNewSession = action === "start" || !this.jam;
      const hostDeviceId = isNewSession ? deviceId : (this.jam.hostDeviceId || deviceId);
      const hostDeviceName = isNewSession
        ? (field(body.deviceName, 48) || "LogaRhythm Device")
        : (this.jam.hostDeviceName || "LogaRhythm Device");
      const hostPlatform = isNewSession
        ? (field(body.platform, 24) || "android")
        : (this.jam.hostPlatform || "android");

      const rawQueue = Array.isArray(body.queue) ? body.queue : null;
      let jamQueue = Array.isArray(this.jam?.queue) ? this.jam.queue : [];
      if (rawQueue !== null) {
        jamQueue = [];
        for (let i = 0; i < rawQueue.length && jamQueue.length < 40; i++) {
          const qt = sanitizeJamTrack(rawQueue[i]);
          if (qt) jamQueue.push(qt);
        }
      }
      const jamQueueIndex = body.queueIndex !== undefined
        ? Math.max(0, Number(body.queueIndex) || 0)
        : (Number(this.jam?.queueIndex) || 0);
      const jamQueueOffset = body.queueOffset !== undefined
        ? Math.max(0, Number(body.queueOffset) || 0)
        : (Number(this.jam?.queueOffset) || 0);

      const speedNum = Number(body.playbackSpeed);
      this.jamStoppedAtMs = 0;
      await this.state.storage.delete("jamStoppedAtMs");
      this.jam = {
        roomId: this.room.roomId,
        hostDeviceId,
        hostDeviceName,
        hostPlatform,
        track,
        queue: jamQueue,
        queueIndex: jamQueueIndex,
        queueOffset: jamQueueOffset,
        isPlaying: Boolean(body.isPlaying),
        positionMs: Math.max(0, Number(body.positionMs) || 0),
        playbackSpeed: Number.isFinite(speedNum) ? Math.min(2.0, Math.max(0.5, speedNum)) : 1.0,
        serverTimeMs: now,
        rev: (Number(this.jam?.rev) || 0) + 1
      };
      await this.state.storage.put("jam", this.jam);
      return json({ serverTimeMs: now, jam: this.jam });
    }

    if (url.pathname === "/jam" && request.method === "GET") {
      const roomId = field(url.searchParams.get("room") || "", 64);
      await this.ensureLoaded(roomId);
      const err = this.authorize(request);
      if (err) return err;
      if (this.jam && now - this.jam.serverTimeMs > SYNC_JAM_TTL_MS) {
        this.jam = null;
        await this.state.storage.delete("jam");
      }
      return json({ serverTimeMs: now, jam: this.jam || null });
    }

    if (url.pathname === "/command" && request.method === "POST") {
      const body = await request.json();
      const negotiation = syncNegotiation(body);
      if (negotiation.error) return negotiation.error;
      await this.ensureLoaded(field(body.roomId, 64));
      const err = this.authorize(request);
      if (err) return err;

      const fromDeviceId = field(body.fromDeviceId, 80);
      const targetDeviceId = field(body.targetDeviceId, 80);
      const command = field(body.command, 32).toLowerCase();
      if (!fromDeviceId || !targetDeviceId || !command) {
        return json({ error: "invalid command payload" }, 400);
      }

      const ackProtocol = negotiation.capabilities.has("sync_command_ack_v1");
      const commandId = field(body.commandId, 128);
      if (ackProtocol && !commandId) {
        return json({ error: "commandId required for sync_command_ack_v1" }, 400);
      }
      if (ackProtocol) {
        const devices = this.room.devices || [];
        if (!devices.some((device) => device.deviceId === targetDeviceId)) {
          return json({ error: "target device not in room" }, 404);
        }
        if (!devices.some((device) => device.deviceId === fromDeviceId)) {
          return json({ error: "sender device not in room" }, 404);
        }
        const receiptKey = `${targetDeviceId}:${commandId}`;
        const existingReceipt = this.commandReceipts[receiptKey];
        const payloadKey = JSON.stringify({
          fromDeviceId,
          targetDeviceId,
          command,
          positionMs: Math.max(0, Number(body.positionMs) || 0),
          track: sanitizeJamTrack(body.track)
        });
        if (existingReceipt && existingReceipt.expiresAtMs > now) {
          if (existingReceipt.payloadKey !== payloadKey) {
            return json({ error: "commandId already used with a different payload" }, 409);
          }
          return json({
            ok: true,
            commandId,
            duplicate: true,
            serverTimeMs: now
          });
        }
        for (const [key, receipt] of Object.entries(this.commandReceipts)) {
          if (receipt.expiresAtMs <= now) delete this.commandReceipts[key];
        }
        const ttlMs = SYNC_COMMAND_TTL_BY_TYPE_MS[command] || SYNC_COMMAND_TTL_MS;
        const cmdObj = {
          id: commandId,
          commandId,
          fromDeviceId,
          fromDeviceName: field(body.fromDeviceName, 48) || "LogaRhythm Device",
          targetDeviceId,
          command,
          positionMs: Math.max(0, Number(body.positionMs) || 0),
          track: sanitizeJamTrack(body.track),
          createdAtMs: now,
          expiresAtMs: now + ttlMs,
          attempts: 0,
          retryAtMs: 0
        };
        const existingList = Array.isArray(this.commands[targetDeviceId])
          ? this.commands[targetDeviceId].filter((item) => item.expiresAtMs > now)
          : [];
        if (existingList.length >= 10) return json({ error: "command queue full" }, 429);
        existingList.push(cmdObj);
        this.commands[targetDeviceId] = existingList;
        this.commandReceipts[receiptKey] = {
          commandId,
          targetDeviceId,
          payloadKey,
          status: "pending",
          expiresAtMs: now + SYNC_COMMAND_IDEMPOTENCY_TTL_MS
        };
        await this.state.storage.put({
          commands: this.commands,
          commandReceipts: this.commandReceipts
        });
        return json({ ok: true, serverTimeMs: now, commandId });
      }

      const cmdObj = {
        id: randomHex(8),
        commandId: "",
        fromDeviceId,
        fromDeviceName: field(body.fromDeviceName, 48) || "LogaRhythm Device",
        targetDeviceId,
        command,
        positionMs: Math.max(0, Number(body.positionMs) || 0),
        track: sanitizeJamTrack(body.track),
        createdAtMs: now
      };
      const existingList = Array.isArray(this.commands[targetDeviceId])
        ? this.commands[targetDeviceId].filter((c) => now - c.createdAtMs <= SYNC_COMMAND_TTL_MS)
        : [];
      existingList.push(cmdObj);
      this.commands[targetDeviceId] = existingList.slice(-10);
      await this.state.storage.put("commands", this.commands);
      return json({ ok: true, serverTimeMs: now, commandId: cmdObj.id });
    }

    return json({ error: "not found" }, 404);
  }
}
