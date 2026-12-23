import { MAX_BODY_SMALL, TTL_90_DAYS, field, json, parseBody, sha256Hex } from "./lib/http.js";
import { ensureD1Schema } from "./db/schema.js";
import { currentCalendarYear, weekToCalendarPeriod } from "./lib/jalali.js";
import { notify, sendTelegram } from "./lib/telegram.js";
import { splitTrackLabel } from "./lyrics.js";

export async function submitWeeklyListening(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const week = field(data.week, 16);
  const installId = field(data.installId, 64);
  if (!/^\d{4}-W\d{2}$/.test(week) || !/^[0-9a-f-]{16,64}$/i.test(installId)) {
    return json({ error: "bad weekly payload" }, 400);
  }

  const totalPlays = Math.max(0, Math.min(50000, Math.trunc(Number(data.totalPlays || 0))));
  const totalMinutes = Math.max(0, Math.min(200000, Math.trunc(Number(data.totalMinutes || 0))));
  const topTracksRaw = Array.isArray(data.topTracks) ? data.topTracks.slice(0, 5) : [];
  const now = Date.now();

  const tgText = [
    `📊 Weekly Listening Pulse (${week})`,
    `Plays: ${totalPlays} · Minutes: ${totalMinutes}`,
    topTracksRaw.length ? `\nTop tracks:\n${topTracksRaw.map((t) => {
      const title = field(t?.title, 60);
      const artist = field(t?.artist, 60);
      const plays = Math.max(1, Math.min(5000, Math.trunc(Number(t?.plays || 1))));
      return title ? `• ${artist ? `${artist} — ${title}` : title} (${plays}x)` : "";
    }).filter(Boolean).join("\n")}` : ""
  ].filter(Boolean).join("\n");

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const expiresAtMs = now + TTL_90_DAYS * 1000;
    const installHash = (await sha256Hex(installId)).slice(0, 24);
    const cleanTopTracks = topTracksRaw.map((t) => {
      const title = field(t?.title, 60);
      const artist = field(t?.artist, 60);
      const plays = Math.max(1, Math.min(5000, Math.trunc(Number(t?.plays || 1))));
      return title ? { title, artist, plays } : null;
    }).filter(Boolean);
    const topTracksJson = JSON.stringify(cleanTopTracks);
    const insertSeen = await env.DB.prepare(
      `INSERT OR IGNORE INTO weekly_submissions (week, install_id, expires_at_ms, total_minutes, total_plays, install_hash, top_tracks_json)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)`
    ).bind(week, installId, expiresAtMs, totalMinutes, totalPlays, installHash, topTracksJson).run();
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
      const plays = Math.max(1, Math.min(5000, Math.trunc(Number(t?.plays || 1))));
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

    await notify(env, env.DB, "weekly", tgText);
    return json({ ok: true });
  }

  // Legacy KV fallback when DB is unbound
  const seenKey = `weekly_seen:${week}:${installId}`;
  const weeklyKey = `weekly:${week}`;
  const already = env.INSTALLS ? await env.INSTALLS.get(seenKey) : null;
  if (already) return json({ ok: true, deduplicated: true });

  const existing = (await env.INSTALLS.get(weeklyKey, { type: "json" })) || {
    week, reporters: 0, totalPlays: 0, totalMinutes: 0, tracks: {}
  };
  existing.reporters = (existing.reporters || 0) + 1;
  existing.totalPlays = (existing.totalPlays || 0) + totalPlays;
  existing.totalMinutes = (existing.totalMinutes || 0) + totalMinutes;
  existing.tracks = existing.tracks || {};
  for (const t of topTracksRaw) {
    const title = field(t?.title, 60);
    const artist = field(t?.artist, 60);
    const plays = Math.max(1, Math.min(5000, Math.trunc(Number(t?.plays || 1))));
    if (!title) continue;
    const label = artist ? `${artist} — ${title}` : title;
    existing.tracks[label] = (existing.tracks[label] || 0) + plays;
  }
  await env.INSTALLS.put(weeklyKey, JSON.stringify(existing));
  await env.INSTALLS.put(seenKey, "1", { expirationTtl: TTL_90_DAYS });
  await sendTelegram(env, tgText);
  return json({ ok: true });
}

function percentile(sortedAsc, p) {
  if (!sortedAsc.length) return 0;
  const idx = (sortedAsc.length - 1) * p;
  const lo = Math.floor(idx);
  const hi = Math.ceil(idx);
  if (lo === hi) return Math.round(sortedAsc[lo]);
  return Math.round(sortedAsc[lo] + (sortedAsc[hi] - sortedAsc[lo]) * (idx - lo));
}

export async function computeCommunityWrapped(db, calendar = "jalali", requestedYear = null) {
  await ensureD1Schema(db);
  const cal = calendar === "gregorian" ? "gregorian" : "jalali";
  const year = Number.isInteger(requestedYear) && requestedYear > 0
    ? requestedYear
    : currentCalendarYear(cal);

  const [statsRes, tracksRes, subsRes] = await Promise.all([
    db.prepare(`SELECT week, reporters, total_plays, total_minutes FROM weekly_stats ORDER BY week ASC`).all(),
    db.prepare(`SELECT week, track_label, plays FROM weekly_tracks`).all(),
    db.prepare(`SELECT week, install_id, total_minutes FROM weekly_submissions`).all()
  ]);

  const weekPeriodMap = new Map();
  const yearWeeks = new Set();
  const monthlyMinutes = Array(12).fill(0);
  let totalMinutes = 0;
  let totalPlays = 0;

  for (const row of statsRes?.results || []) {
    const p = weekToCalendarPeriod(row.week, cal);
    if (!p) continue;
    weekPeriodMap.set(row.week, p);
    if (p.year !== year) continue;
    yearWeeks.add(row.week);
    const mins = Number(row.total_minutes) || 0;
    const plays = Number(row.total_plays) || 0;
    totalMinutes += mins;
    totalPlays += plays;
    if (p.month >= 1 && p.month <= 12) {
      monthlyMinutes[p.month - 1] += mins;
    }
  }

  const trackTotals = new Map();
  const artistTotals = new Map();
  for (const row of tracksRes?.results || []) {
    if (!yearWeeks.has(row.week)) continue;
    const plays = Number(row.plays) || 0;
    const label = String(row.track_label || "").trim();
    if (!label || plays <= 0) continue;
    trackTotals.set(label, (trackTotals.get(label) || 0) + plays);
    const { artist } = splitTrackLabel(label);
    if (artist) {
      artistTotals.set(artist, (artistTotals.get(artist) || 0) + plays);
    }
  }

  const topTracks = Array.from(trackTotals.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 20)
    .map(([label, plays], i) => {
      const { artist, title } = splitTrackLabel(label);
      return { artist, title, plays, rank: i + 1 };
    });

  const topArtists = Array.from(artistTotals.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 10)
    .map(([artist, plays]) => ({ artist, plays }));

  const listenerSet = new Set();
  const minutesByInstall = new Map();
  for (const row of subsRes?.results || []) {
    if (!yearWeeks.has(row.week)) continue;
    if (row.install_id) listenerSet.add(row.install_id);
    const m = Number(row.total_minutes) || 0;
    if (m > 0 && row.install_id) {
      minutesByInstall.set(row.install_id, (minutesByInstall.get(row.install_id) || 0) + m);
    }
  }

  let percentiles = null;
  if (minutesByInstall.size >= 20) {
    const sorted = Array.from(minutesByInstall.values()).sort((a, b) => a - b);
    percentiles = {
      p50: percentile(sorted, 0.5),
      p75: percentile(sorted, 0.75),
      p90: percentile(sorted, 0.9),
      p95: percentile(sorted, 0.95),
      p99: percentile(sorted, 0.99)
    };
  }

  return {
    calendar: cal,
    year,
    listeners: listenerSet.size,
    totalMinutes,
    totalPlays,
    monthlyMinutes,
    topTracks,
    topArtists,
    percentiles,
    generatedAtMs: Date.now()
  };
}

export async function handleCommunityWrapped(url, env, ctx) {
  if (!env.DB) return json({ error: "D1 database (DB) is not bound" }, 503);
  const calendar = url.searchParams.get("calendar") === "gregorian" ? "gregorian" : "jalali";
  const yearParam = Number(url.searchParams.get("year"));
  const year = Number.isInteger(yearParam) && yearParam >= 1390 && yearParam <= 2200
    ? yearParam
    : currentCalendarYear(calendar);

  const hasCaches = typeof caches !== "undefined" && caches?.default;
  const cacheKey = new Request(`${url.origin}/wrapped/community?calendar=${calendar}&year=${year}`, { method: "GET" });
  if (hasCaches) {
    const cached = await caches.default.match(cacheKey);
    if (cached) return cached;
  }

  const data = await computeCommunityWrapped(env.DB, calendar, year);
  const response = new Response(JSON.stringify(data), {
    status: 200,
    headers: {
      "access-control-allow-origin": "*",
      "content-type": "application/json; charset=utf-8",
      "cache-control": "public, max-age=21600"
    }
  });

  if (hasCaches && ctx?.waitUntil) {
    ctx.waitUntil(caches.default.put(cacheKey, response.clone()));
  }
  return response;
}
