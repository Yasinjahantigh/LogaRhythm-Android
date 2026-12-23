/**
 * Cloudflare D1 schema initialization & versioned migrations.
 * Keep schema.sql in sync with the final schema here.
 */

const BASE_TABLES = [
  `CREATE TABLE IF NOT EXISTS schema_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS accounts (account_id TEXT PRIMARY KEY, recovery_hash TEXT UNIQUE NOT NULL, email TEXT NOT NULL DEFAULT '', username TEXT NOT NULL DEFAULT '', display_name TEXT NOT NULL DEFAULT '', avatar_color TEXT NOT NULL DEFAULT '#D6B36E', bio TEXT NOT NULL DEFAULT '', password_hash TEXT NOT NULL DEFAULT '', password_updated_ms INTEGER NOT NULL DEFAULT 0, created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS account_reset_requests (id INTEGER PRIMARY KEY AUTOINCREMENT, account_id TEXT NOT NULL DEFAULT '', username TEXT NOT NULL DEFAULT '', identifier_input TEXT NOT NULL, install_hash TEXT NOT NULL DEFAULT '', contact TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', status TEXT NOT NULL DEFAULT 'pending', reset_code_hash TEXT NOT NULL DEFAULT '', reset_code_expires_ms INTEGER NOT NULL DEFAULT 0, created_ms INTEGER NOT NULL, resolved_ms INTEGER NOT NULL DEFAULT 0)`,
  `CREATE INDEX IF NOT EXISTS idx_account_reset_status ON account_reset_requests(status, created_ms)`,
  `CREATE TABLE IF NOT EXISTS account_quick_logins (code_hash TEXT PRIMARY KEY, account_id TEXT NOT NULL, created_ms INTEGER NOT NULL, expires_ms INTEGER NOT NULL, consumed INTEGER NOT NULL DEFAULT 0)`,
  `CREATE TABLE IF NOT EXISTS account_sync_tombstones (account_id TEXT NOT NULL, entity_type TEXT NOT NULL, entity_key TEXT NOT NULL, deleted_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, entity_type, entity_key))`,
  `CREATE TABLE IF NOT EXISTS account_tokens (token_hash TEXT PRIMARY KEY, account_id TEXT NOT NULL, device_id TEXT NOT NULL, device_name TEXT NOT NULL DEFAULT '', platform TEXT NOT NULL DEFAULT 'unknown', created_at_ms INTEGER NOT NULL, last_seen_ms INTEGER NOT NULL)`,
  `CREATE INDEX IF NOT EXISTS idx_account_tokens_account ON account_tokens(account_id)`,
  `CREATE TABLE IF NOT EXISTS account_playlists (account_id TEXT NOT NULL, name TEXT NOT NULL, tracks_json TEXT NOT NULL, updated_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, name))`,
  `CREATE TABLE IF NOT EXISTS account_favorites (account_id TEXT NOT NULL, track_key TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, track_key))`,
  `CREATE TABLE IF NOT EXISTS account_play_events (account_id TEXT NOT NULL, source_device_id TEXT NOT NULL, event_ts INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, listened_ms INTEGER NOT NULL, skipped INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (account_id, source_device_id, event_ts))`,
  `CREATE INDEX IF NOT EXISTS idx_account_events_ts ON account_play_events(account_id, event_ts)`,
  `CREATE TABLE IF NOT EXISTS account_track_tags (account_id TEXT NOT NULL, track_key TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, mood TEXT NOT NULL DEFAULT '', vibe TEXT NOT NULL DEFAULT '', updated_at_ms INTEGER NOT NULL, PRIMARY KEY (account_id, track_key))`,
  `CREATE TABLE IF NOT EXISTS account_sync_state (account_id TEXT PRIMARY KEY, cursor INTEGER NOT NULL DEFAULT 0)`,
  `CREATE TABLE IF NOT EXISTS account_sync_entities (account_id TEXT NOT NULL, entity_type TEXT NOT NULL, entity_key TEXT NOT NULL, entity_id TEXT NOT NULL, revision INTEGER NOT NULL, cursor INTEGER NOT NULL, data_json TEXT NOT NULL, PRIMARY KEY (account_id, entity_type, entity_key), UNIQUE (account_id, entity_id))`,
  `CREATE INDEX IF NOT EXISTS idx_account_sync_entities_cursor ON account_sync_entities(account_id, cursor)`,
  `CREATE TABLE IF NOT EXISTS crowdsourced_lyrics (track_key TEXT PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, lrc_content TEXT NOT NULL, synced INTEGER NOT NULL DEFAULT 1, contributor_count INTEGER NOT NULL DEFAULT 1, updated_at_ms INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'live', locked INTEGER NOT NULL DEFAULT 0, source TEXT NOT NULL DEFAULT 'community', admin_edited_at_ms INTEGER NOT NULL DEFAULT 0, created_at_ms INTEGER NOT NULL DEFAULT 0)`,
  `CREATE TABLE IF NOT EXISTS weekly_stats (week TEXT PRIMARY KEY, reporters INTEGER NOT NULL DEFAULT 0, total_plays INTEGER NOT NULL DEFAULT 0, total_minutes INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS weekly_submissions (week TEXT NOT NULL, install_id TEXT NOT NULL, expires_at_ms INTEGER NOT NULL, total_minutes INTEGER NOT NULL DEFAULT 0, total_plays INTEGER NOT NULL DEFAULT 0, install_hash TEXT NOT NULL DEFAULT '', top_tracks_json TEXT NOT NULL DEFAULT '[]', PRIMARY KEY (week, install_id))`,
  `CREATE TABLE IF NOT EXISTS weekly_tracks (week TEXT NOT NULL, track_label TEXT NOT NULL, plays INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL, PRIMARY KEY (week, track_label))`,
  `CREATE TABLE IF NOT EXISTS reco_contributors (token_hash TEXT PRIMARY KEY, platform TEXT NOT NULL DEFAULT 'unknown', consent_version TEXT NOT NULL DEFAULT '', consented_at_ms INTEGER NOT NULL, revoked_at_ms INTEGER NOT NULL DEFAULT 0, last_seen_ms INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS reco_tracks (track_key TEXT PRIMARY KEY, title TEXT NOT NULL DEFAULT '', artist TEXT NOT NULL DEFAULT '', album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, alias_of TEXT, confidence REAL NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS reco_interactions (contributor_hash TEXT NOT NULL, event_id TEXT NOT NULL, revision INTEGER NOT NULL DEFAULT 1, track_key TEXT NOT NULL, event_ts INTEGER NOT NULL, active_play_ms INTEGER NOT NULL DEFAULT 0, completed INTEGER NOT NULL DEFAULT 0, end_reason TEXT NOT NULL DEFAULT 'unknown', source TEXT NOT NULL DEFAULT 'unknown', weight REAL NOT NULL DEFAULT 0, PRIMARY KEY (contributor_hash, event_id))`,
  `CREATE INDEX IF NOT EXISTS idx_reco_interactions_key ON reco_interactions(track_key, event_ts)`,
  `CREATE INDEX IF NOT EXISTS idx_reco_interactions_ts ON reco_interactions(event_ts)`,
  `CREATE TABLE IF NOT EXISTS reco_model (version TEXT PRIMARY KEY, created_at_ms INTEGER NOT NULL, manifest_json TEXT NOT NULL, bundle_key TEXT NOT NULL)`,
  // Admin & v2 tables
  `CREATE TABLE IF NOT EXISTS installs (install_id TEXT PRIMARY KEY, version TEXT NOT NULL DEFAULT '', code INTEGER NOT NULL DEFAULT 0, channel TEXT NOT NULL DEFAULT 'github', first_seen_ms INTEGER NOT NULL, last_seen_ms INTEGER NOT NULL)`,
  `CREATE INDEX IF NOT EXISTS idx_installs_last_seen ON installs(last_seen_ms)`,
  `CREATE INDEX IF NOT EXISTS idx_installs_first_seen ON installs(first_seen_ms)`,
  `CREATE TABLE IF NOT EXISTS crash_groups (fingerprint TEXT PRIMARY KEY, exception_type TEXT NOT NULL DEFAULT '', message TEXT NOT NULL DEFAULT '', top_frame TEXT NOT NULL DEFAULT '', channel TEXT NOT NULL DEFAULT 'github', first_version TEXT NOT NULL DEFAULT '', last_version TEXT NOT NULL DEFAULT '', last_code INTEGER NOT NULL DEFAULT 0, count INTEGER NOT NULL DEFAULT 1, install_count INTEGER NOT NULL DEFAULT 0, first_seen_ms INTEGER NOT NULL, last_seen_ms INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'new', note TEXT NOT NULL DEFAULT '', fixed_at_code INTEGER NOT NULL DEFAULT 0, sample_json TEXT NOT NULL DEFAULT '{}')`,
  `CREATE INDEX IF NOT EXISTS idx_crash_groups_status_last ON crash_groups(status, last_seen_ms)`,
  `CREATE TABLE IF NOT EXISTS crash_group_installs (fingerprint TEXT NOT NULL, install_hash TEXT NOT NULL, PRIMARY KEY (fingerprint, install_hash))`,
  `CREATE TABLE IF NOT EXISTS reports (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, created_ms INTEGER NOT NULL, install_hash TEXT NOT NULL DEFAULT '', version TEXT NOT NULL DEFAULT '', code INTEGER NOT NULL DEFAULT 0, channel TEXT NOT NULL DEFAULT 'github', device TEXT NOT NULL DEFAULT '', android_version TEXT NOT NULL DEFAULT '', category TEXT NOT NULL DEFAULT '', body TEXT NOT NULL, contact TEXT NOT NULL DEFAULT '', device_snapshot TEXT NOT NULL DEFAULT '', recent_logs TEXT NOT NULL DEFAULT '', status TEXT NOT NULL DEFAULT 'new', note TEXT NOT NULL DEFAULT '', updated_ms INTEGER NOT NULL)`,
  `CREATE INDEX IF NOT EXISTS idx_reports_kind_status ON reports(kind, status, created_ms)`,
  `CREATE TABLE IF NOT EXISTS worker_errors (id INTEGER PRIMARY KEY AUTOINCREMENT, created_ms INTEGER NOT NULL, route TEXT NOT NULL DEFAULT '', method TEXT NOT NULL DEFAULT '', status INTEGER NOT NULL DEFAULT 500, message TEXT NOT NULL DEFAULT '', stack TEXT NOT NULL DEFAULT '')`,
  `CREATE INDEX IF NOT EXISTS idx_worker_errors_created ON worker_errors(created_ms)`,
  `CREATE TABLE IF NOT EXISTS admin_settings (key TEXT PRIMARY KEY, value_json TEXT NOT NULL, updated_ms INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS admin_sessions (id_hash TEXT PRIMARY KEY, csrf TEXT NOT NULL, created_ms INTEGER NOT NULL, expires_ms INTEGER NOT NULL, last_seen_ms INTEGER NOT NULL, ip_hash TEXT NOT NULL DEFAULT '', user_agent TEXT NOT NULL DEFAULT '', remember INTEGER NOT NULL DEFAULT 0)`,
  `CREATE TABLE IF NOT EXISTS admin_login_challenges (id TEXT PRIMARY KEY, code_hash TEXT NOT NULL, created_ms INTEGER NOT NULL, expires_ms INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, ip_hash TEXT NOT NULL DEFAULT '', user_agent TEXT NOT NULL DEFAULT '')`,
  `CREATE TABLE IF NOT EXISTS admin_rate (bucket TEXT PRIMARY KEY, count INTEGER NOT NULL DEFAULT 0, expires_ms INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS admin_audit (id INTEGER PRIMARY KEY AUTOINCREMENT, created_ms INTEGER NOT NULL, action TEXT NOT NULL, target TEXT NOT NULL DEFAULT '', detail TEXT NOT NULL DEFAULT '')`,
  `CREATE TABLE IF NOT EXISTS lyrics_submissions (id INTEGER PRIMARY KEY AUTOINCREMENT, track_key TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL DEFAULT '', album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, lrc_content TEXT NOT NULL, content_hash TEXT NOT NULL, synced INTEGER NOT NULL DEFAULT 0, source TEXT NOT NULL DEFAULT 'community', submit_count INTEGER NOT NULL DEFAULT 1, submitter_hash TEXT NOT NULL DEFAULT '', created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'pending', review_note TEXT NOT NULL DEFAULT '', reviewed_at_ms INTEGER NOT NULL DEFAULT 0)`,
  `CREATE UNIQUE INDEX IF NOT EXISTS idx_lyrics_submissions_unique ON lyrics_submissions(track_key, content_hash)`,
  `CREATE INDEX IF NOT EXISTS idx_lyrics_submissions_status ON lyrics_submissions(status, updated_at_ms)`,
  `CREATE TABLE IF NOT EXISTS lyrics_requests (track_key TEXT PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL DEFAULT '', album TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, request_count INTEGER NOT NULL DEFAULT 1, first_requested_ms INTEGER NOT NULL, last_requested_ms INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'open', fulfilled_at_ms INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '')`,
  `CREATE TABLE IF NOT EXISTS lyrics_request_voters (track_key TEXT NOT NULL, voter_hash TEXT NOT NULL, PRIMARY KEY (track_key, voter_hash))`,
  // Broadcasts, Polls & Two-Way Anonymous Inbox (v3)
  `CREATE TABLE IF NOT EXISTS broadcasts (id INTEGER PRIMARY KEY AUTOINCREMENT, created_ms INTEGER NOT NULL, updated_ms INTEGER NOT NULL, expires_at_ms INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL, body TEXT NOT NULL, kind TEXT NOT NULL DEFAULT 'announcement', target_platform TEXT NOT NULL DEFAULT 'all', max_version_code INTEGER NOT NULL DEFAULT 0, target_install_hash TEXT NOT NULL DEFAULT '', cta_label TEXT NOT NULL DEFAULT '', cta_url TEXT NOT NULL DEFAULT '', poll_options_json TEXT NOT NULL DEFAULT '[]', allow_reply INTEGER NOT NULL DEFAULT 1, active INTEGER NOT NULL DEFAULT 1, pinned INTEGER NOT NULL DEFAULT 0)`,
  `CREATE INDEX IF NOT EXISTS idx_broadcasts_active ON broadcasts(active, pinned, created_ms)`,
  `CREATE TABLE IF NOT EXISTS broadcast_votes (broadcast_id INTEGER NOT NULL, install_hash TEXT NOT NULL, option_idx INTEGER NOT NULL, voted_ms INTEGER NOT NULL, PRIMARY KEY (broadcast_id, install_hash))`,
  `CREATE TABLE IF NOT EXISTS inbox_messages (id INTEGER PRIMARY KEY AUTOINCREMENT, thread_type TEXT NOT NULL, thread_id TEXT NOT NULL, install_hash TEXT NOT NULL, sender TEXT NOT NULL, body TEXT NOT NULL, created_ms INTEGER NOT NULL, read_by_admin INTEGER NOT NULL DEFAULT 0, read_by_user INTEGER NOT NULL DEFAULT 0)`,
  `CREATE INDEX IF NOT EXISTS idx_inbox_thread ON inbox_messages(thread_type, thread_id, created_ms)`,
  `CREATE INDEX IF NOT EXISTS idx_inbox_install ON inbox_messages(install_hash, created_ms)`,
  `CREATE INDEX IF NOT EXISTS idx_inbox_unread_admin ON inbox_messages(read_by_admin, sender)`
];

async function getTableColumns(db, table) {
  try {
    const res = await db.prepare(`PRAGMA table_info(${table})`).all();
    return new Set((res?.results || []).map((r) => r.name));
  } catch {
    return new Set();
  }
}

async function addColumnIfMissing(db, table, col, def) {
  const cols = await getTableColumns(db, table);
  if (cols.size === 0 || cols.has(col)) return;
  await db.prepare(`ALTER TABLE ${table} ADD COLUMN ${col} ${def}`).run();
}

const MIGRATIONS = [
  {
    id: "v2_admin_columns",
    async run(db) {
      await addColumnIfMissing(db, "crowdsourced_lyrics", "status", "TEXT NOT NULL DEFAULT 'live'");
      await addColumnIfMissing(db, "crowdsourced_lyrics", "locked", "INTEGER NOT NULL DEFAULT 0");
      await addColumnIfMissing(db, "crowdsourced_lyrics", "source", "TEXT NOT NULL DEFAULT 'community'");
      await addColumnIfMissing(db, "crowdsourced_lyrics", "admin_edited_at_ms", "INTEGER NOT NULL DEFAULT 0");
      await addColumnIfMissing(db, "crowdsourced_lyrics", "created_at_ms", "INTEGER NOT NULL DEFAULT 0");
      await addColumnIfMissing(db, "weekly_submissions", "total_minutes", "INTEGER NOT NULL DEFAULT 0");
      await addColumnIfMissing(db, "weekly_submissions", "total_plays", "INTEGER NOT NULL DEFAULT 0");
    }
  },
  {
    id: "v3_inbox_and_user_links",
    async run(db) {
      await addColumnIfMissing(db, "weekly_submissions", "install_hash", "TEXT NOT NULL DEFAULT ''");
      await addColumnIfMissing(db, "weekly_submissions", "top_tracks_json", "TEXT NOT NULL DEFAULT '[]'");
      await db.prepare(`CREATE INDEX IF NOT EXISTS idx_weekly_submissions_hash ON weekly_submissions(install_hash)`).run();
    }
  },
  {
    id: "v4_accounts_v2",
    async run(db) {
      await addColumnIfMissing(db, "accounts", "username", "TEXT NOT NULL DEFAULT ''");
      await addColumnIfMissing(db, "accounts", "display_name", "TEXT NOT NULL DEFAULT ''");
      await addColumnIfMissing(db, "accounts", "avatar_color", "TEXT NOT NULL DEFAULT '#D6B36E'");
      await addColumnIfMissing(db, "accounts", "bio", "TEXT NOT NULL DEFAULT ''");
      await addColumnIfMissing(db, "accounts", "password_hash", "TEXT NOT NULL DEFAULT ''");
      await addColumnIfMissing(db, "accounts", "password_updated_ms", "INTEGER NOT NULL DEFAULT 0");
      await db.prepare(`CREATE UNIQUE INDEX IF NOT EXISTS idx_accounts_username ON accounts(username) WHERE username != ''`).run();
    }
  }
];

const readyDbs = new WeakSet();

export async function ensureD1Schema(db) {
  if (!db || readyDbs.has(db)) return;
  // Support minimal mock DBs used by legacy unit tests that don't implement pragma/migrations
  await db.batch(BASE_TABLES.map((s) => db.prepare(s)));
  for (const m of MIGRATIONS) {
    let applied = null;
    try {
      applied = await db.prepare(`SELECT value FROM schema_meta WHERE key = ?1 LIMIT 1`).bind(`mig:${m.id}`).first();
    } catch {
      applied = null;
    }
    if (applied && applied.value === "1") continue;
    try {
      await m.run(db);
      await db.prepare(
        `INSERT OR REPLACE INTO schema_meta (key, value) VALUES (?1, '1')`
      ).bind(`mig:${m.id}`).run();
    } catch {
      // Minimal test mocks may not implement PRAGMA table_info
    }
  }
  readyDbs.add(db);
}

export async function recordAudit(db, action, target = "", detail = "", now = Date.now()) {
  if (!db) return;
  try {
    await db.prepare(
      `INSERT INTO admin_audit (created_ms, action, target, detail) VALUES (?1, ?2, ?3, ?4)`
    ).bind(now, String(action).slice(0, 64), String(target).slice(0, 200), String(detail).slice(0, 1000)).run();
  } catch {
    // Audit logging should never break primary action
  }
}

export function resetSchemaCacheForTests() {
  // WeakSet naturally isolates per db object; kept for compatibility if needed
}
