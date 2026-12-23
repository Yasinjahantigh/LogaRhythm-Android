import { DAY_MS, MAX_BODY_SMALL, field, json, parseBody } from "./lib/http.js";
import { ensureD1Schema } from "./db/schema.js";
import { getSetting, setSetting } from "./lib/telegram.js";

export async function handleHit(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_SMALL);
  if (error) return error;

  const installId = field(data.installId, 64);
  if (!/^[0-9a-f-]{16,64}$/i.test(installId)) return json({ error: "bad id" }, 400);

  const version = field(data.version, 24);
  const code = Number.isFinite(Number(data.code)) ? Math.trunc(Number(data.code)) : 0;
  const channel = field(data.channel, 24).toLowerCase() || "github";
  const nowMs = Date.now();

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const existing = await env.DB.prepare(
      `SELECT install_id FROM installs WHERE install_id = ?1 LIMIT 1`
    ).bind(installId).first();
    await env.DB.prepare(
      `INSERT INTO installs (install_id, version, code, channel, first_seen_ms, last_seen_ms)
       VALUES (?1, ?2, ?3, ?4, ?5, ?5)
       ON CONFLICT(install_id) DO UPDATE SET
         version = CASE WHEN excluded.version != '' THEN excluded.version ELSE installs.version END,
         code = CASE WHEN excluded.code > 0 THEN excluded.code ELSE installs.code END,
         channel = CASE WHEN excluded.channel != '' THEN excluded.channel ELSE installs.channel END,
         last_seen_ms = excluded.last_seen_ms`
    ).bind(installId, version, code, channel, nowMs).run();
    return json({ ok: true, existing: Boolean(existing) });
  }

  const key = `install:${installId}`;
  const existing = await env.INSTALLS.getWithMetadata(key, { type: "json" });
  const nowIso = new Date(nowMs).toISOString();
  const prevMeta = existing.metadata || (existing.value && typeof existing.value === "object" ? existing.value : null);

  const record = {
    version,
    code,
    channel,
    firstSeen: prevMeta?.firstSeen || prevMeta?.at || nowIso,
    lastSeen: nowIso
  };
  await env.INSTALLS.put(key, "1", { metadata: record });
  return json({ ok: true, existing: Boolean(prevMeta) });
}

export async function computeStats(env) {
  const now = Date.now();
  let legacyTotal = 0;
  if (env.INSTALLS) {
    try {
      legacyTotal = parseInt((await env.INSTALLS.get("total")) ?? "0", 10) || 0;
    } catch {
      legacyTotal = 0;
    }
  }

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const [totals, versionsRes, channelsRes] = await Promise.all([
      env.DB.prepare(
        `SELECT
           COUNT(*) AS total,
           SUM(CASE WHEN last_seen_ms >= ?1 THEN 1 ELSE 0 END) AS active24h,
           SUM(CASE WHEN last_seen_ms >= ?2 THEN 1 ELSE 0 END) AS active7d,
           SUM(CASE WHEN last_seen_ms >= ?3 THEN 1 ELSE 0 END) AS active30d
         FROM installs`
      ).bind(now - DAY_MS, now - 7 * DAY_MS, now - 30 * DAY_MS).first(),
      env.DB.prepare(
        `SELECT version, COUNT(*) AS count FROM installs
         WHERE version != ''
         GROUP BY version ORDER BY count DESC LIMIT 25`
      ).all(),
      env.DB.prepare(
        `SELECT COALESCE(NULLIF(channel, ''), 'github') AS channel, COUNT(*) AS count FROM installs
         GROUP BY channel ORDER BY count DESC`
      ).all()
    ]);

    const total = Number(totals?.total) || 0;
    let kvCount = 0;
    if (env.INSTALLS) {
      try {
        const cached = await getSetting(env.DB, "kv_install_count_cache", null);
        if (cached && typeof cached.count === "number" && (now - Number(cached.atMs || 0)) < 10 * 60 * 1000) {
          kvCount = cached.count;
        } else {
          let cursor = undefined;
          do {
            const page = await env.INSTALLS.list({ prefix: "install:", cursor, limit: 1000 });
            kvCount += page.keys.length;
            cursor = page.list_complete ? undefined : page.cursor;
          } while (cursor);
          await setSetting(env.DB, "kv_install_count_cache", { count: kvCount, atMs: now }, now);
        }
      } catch {
        kvCount = 0;
      }
    }
    return {
      installs: Math.max(total, legacyTotal, kvCount),
      d1Total: total,
      kvUnmigrated: Math.max(0, kvCount - total),
      active24h: Number(totals?.active24h) || 0,
      active7d: Number(totals?.active7d) || 0,
      active30d: Number(totals?.active30d) || 0,
      versions: (versionsRes?.results || []).map((r) => ({ version: r.version, count: Number(r.count) || 0 })),
      channels: (channelsRes?.results || []).map((r) => ({ channel: r.channel, count: Number(r.count) || 0 }))
    };
  }

  let cursor = undefined;
  let totalKeys = 0;
  let active24h = 0;
  let active7d = 0;
  let active30d = 0;
  const versionCounts = new Map();
  const channelCounts = new Map();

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
