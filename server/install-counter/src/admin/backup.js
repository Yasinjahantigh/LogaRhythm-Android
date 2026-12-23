import { adminJson } from "../lib/http.js";
import { ensureD1Schema } from "../db/schema.js";
import { setSetting } from "../lib/telegram.js";

/**
 * Explicit whitelist of exportable tables.
 * NEVER includes admin_sessions, admin_login_challenges, or admin_rate.
 */
export const EXPORT_TABLES = [
  "installs",
  "crash_groups",
  "crash_group_installs",
  "reports",
  "worker_errors",
  "crowdsourced_lyrics",
  "lyrics_submissions",
  "lyrics_requests",
  "lyrics_request_voters",
  "weekly_stats",
  "weekly_submissions",
  "weekly_tracks",
  "broadcasts",
  "broadcast_votes",
  "inbox_messages",
  "accounts",
  "account_reset_requests",
  "account_sync_tombstones",
  "account_tokens",
  "account_playlists",
  "account_favorites",
  "account_play_events",
  "account_track_tags",
  "reco_contributors",
  "reco_tracks",
  "reco_interactions",
  "reco_model",
  "admin_settings",
  "admin_audit"
];

const REDACTED_COLUMNS = {
  accounts: new Set(["recovery_hash", "password_hash"]),
  account_tokens: new Set(["token_hash"]),
  account_reset_requests: new Set(["reset_code_hash"])
};

function csvEscape(v) {
  if (v == null) return "";
  const s = String(v);
  if (/[",\r\n]/.test(s)) return `"${s.replace(/"/g, '""')}"`;
  return s;
}

export async function handleExportTables(env) {
  await ensureD1Schema(env.DB);
  const tables = [];
  for (const name of EXPORT_TABLES) {
    try {
      const row = await env.DB.prepare(`SELECT COUNT(*) AS cnt FROM ${name}`).first();
      tables.push({ name, count: Number(row?.cnt) || 0 });
    } catch {
      tables.push({ name, count: 0 });
    }
  }
  return adminJson({ tables, generatedAtMs: Date.now() });
}

export async function handleExportData(url, env) {
  await ensureD1Schema(env.DB);
  const isFinal = url.searchParams.get("final") === "1";
  const table = String(url.searchParams.get("table") || "").trim();
  if (!table && isFinal) {
    await setSetting(env.DB, "last_backup_ms", Date.now());
    return adminJson({ ok: true, markedFinal: true });
  }
  if (!EXPORT_TABLES.includes(table)) {
    return adminJson({ error: "invalid or disallowed table" }, 400);
  }

  const afterRowid = Math.max(0, Math.trunc(Number(url.searchParams.get("afterRowid") || 0)));
  const limit = Math.min(2000, Math.max(1, Math.trunc(Number(url.searchParams.get("limit") || 1000))));
  const format = url.searchParams.get("format") === "csv" ? "csv" : "ndjson";

  const res = await env.DB.prepare(
    `SELECT rowid AS _rowid, * FROM ${table} WHERE rowid > ?1 ORDER BY rowid ASC LIMIT ?2`
  ).bind(afterRowid, limit).all();
  const rows = res?.results || [];
  const redacted = REDACTED_COLUMNS[table] || null;

  const sanitized = rows.map((row) => {
    const out = {};
    for (const [k, v] of Object.entries(row)) {
      if (redacted && redacted.has(k)) continue;
      out[k] = v;
    }
    return out;
  });

  if (isFinal) {
    await setSetting(env.DB, "last_backup_ms", Date.now());
  }

  const nextRowid = rows.length > 0 ? Number(rows[rows.length - 1]._rowid) : afterRowid;
  const done = rows.length < limit;

  if (format === "csv") {
    const cols = sanitized.length > 0 ? Object.keys(sanitized[0]) : [];
    const lines = [];
    if (cols.length > 0) {
      lines.push(cols.map(csvEscape).join(","));
      for (const r of sanitized) {
        lines.push(cols.map((c) => csvEscape(r[c])).join(","));
      }
    }
    return new Response(lines.join("\n"), {
      status: 200,
      headers: {
        "content-type": "text/csv; charset=utf-8",
        "content-disposition": `attachment; filename="${table}.csv"`,
        "x-next-rowid": String(nextRowid),
        "x-done": done ? "1" : "0",
        "cache-control": "no-store",
        "x-robots-tag": "noindex, nofollow"
      }
    });
  }

  const ndjson = sanitized.map((r) => JSON.stringify(r)).join("\n");
  return new Response(ndjson, {
    status: 200,
    headers: {
      "content-type": "application/x-ndjson; charset=utf-8",
      "content-disposition": `attachment; filename="${table}.ndjson"`,
      "x-next-rowid": String(nextRowid),
      "x-done": done ? "1" : "0",
      "cache-control": "no-store",
      "x-robots-tag": "noindex, nofollow"
    }
  });
}
