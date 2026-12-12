-- LogaRhythm Cloudflare D1 Schema (Offline-First Accounts + Anonymous Crowdsourced Lyrics)
-- Apply with: wrangler d1 execute logarhythm-db --remote --file=schema.sql

CREATE TABLE IF NOT EXISTS accounts (
  account_id TEXT PRIMARY KEY,
  recovery_hash TEXT UNIQUE NOT NULL,
  email TEXT NOT NULL DEFAULT '',
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS account_tokens (
  token_hash TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  device_id TEXT NOT NULL,
  device_name TEXT NOT NULL DEFAULT '',
  platform TEXT NOT NULL DEFAULT 'unknown',
  created_at_ms INTEGER NOT NULL,
  last_seen_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_account_tokens_account ON account_tokens(account_id);

CREATE TABLE IF NOT EXISTS account_playlists (
  account_id TEXT NOT NULL,
  name TEXT NOT NULL,
  tracks_json TEXT NOT NULL,
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (account_id, name)
);

CREATE TABLE IF NOT EXISTS account_favorites (
  account_id TEXT NOT NULL,
  track_key TEXT NOT NULL,
  title TEXT NOT NULL,
  artist TEXT NOT NULL,
  album TEXT NOT NULL DEFAULT '',
  duration_ms INTEGER NOT NULL DEFAULT 0,
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (account_id, track_key)
);

CREATE TABLE IF NOT EXISTS account_play_events (
  account_id TEXT NOT NULL,
  source_device_id TEXT NOT NULL,
  event_ts INTEGER NOT NULL,
  title TEXT NOT NULL,
  artist TEXT NOT NULL,
  album TEXT NOT NULL DEFAULT '',
  duration_ms INTEGER NOT NULL DEFAULT 0,
  listened_ms INTEGER NOT NULL,
  skipped INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (account_id, source_device_id, event_ts)
);
CREATE INDEX IF NOT EXISTS idx_account_events_ts ON account_play_events(account_id, event_ts);

CREATE TABLE IF NOT EXISTS account_track_tags (
  account_id TEXT NOT NULL,
  track_key TEXT NOT NULL,
  title TEXT NOT NULL,
  artist TEXT NOT NULL,
  album TEXT NOT NULL DEFAULT '',
  duration_ms INTEGER NOT NULL DEFAULT 0,
  mood TEXT NOT NULL DEFAULT '',
  vibe TEXT NOT NULL DEFAULT '',
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (account_id, track_key)
);

CREATE TABLE IF NOT EXISTS account_sync_state (
  account_id TEXT PRIMARY KEY,
  cursor INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS account_sync_entities (
  account_id TEXT NOT NULL,
  entity_type TEXT NOT NULL,
  entity_key TEXT NOT NULL,
  entity_id TEXT NOT NULL,
  revision INTEGER NOT NULL,
  cursor INTEGER NOT NULL,
  data_json TEXT NOT NULL,
  PRIMARY KEY (account_id, entity_type, entity_key),
  UNIQUE (account_id, entity_id)
);
CREATE INDEX IF NOT EXISTS idx_account_sync_entities_cursor
  ON account_sync_entities(account_id, cursor);

CREATE TABLE IF NOT EXISTS crowdsourced_lyrics (
  track_key TEXT PRIMARY KEY,
  title TEXT NOT NULL,
  artist TEXT NOT NULL,
  album TEXT NOT NULL DEFAULT '',
  duration_ms INTEGER NOT NULL DEFAULT 0,
  lrc_content TEXT NOT NULL,
  synced INTEGER NOT NULL DEFAULT 1,
  contributor_count INTEGER NOT NULL DEFAULT 1,
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS weekly_stats (
  week TEXT PRIMARY KEY,
  reporters INTEGER NOT NULL DEFAULT 0,
  total_plays INTEGER NOT NULL DEFAULT 0,
  total_minutes INTEGER NOT NULL DEFAULT 0,
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS weekly_submissions (
  week TEXT NOT NULL,
  install_id TEXT NOT NULL,
  expires_at_ms INTEGER NOT NULL,
  PRIMARY KEY (week, install_id)
);

CREATE TABLE IF NOT EXISTS weekly_tracks (
  week TEXT NOT NULL,
  track_label TEXT NOT NULL,
  plays INTEGER NOT NULL DEFAULT 0,
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (week, track_label)
);

-- Collective learning (anonymous contributors; never linked to accounts). Keep in sync with ensureD1Schema in worker.js.
CREATE TABLE IF NOT EXISTS reco_contributors (
  token_hash TEXT PRIMARY KEY,
  platform TEXT NOT NULL DEFAULT 'unknown',
  consent_version TEXT NOT NULL DEFAULT '',
  consented_at_ms INTEGER NOT NULL,
  revoked_at_ms INTEGER NOT NULL DEFAULT 0,
  last_seen_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS reco_tracks (
  track_key TEXT PRIMARY KEY,
  title TEXT NOT NULL DEFAULT '',
  artist TEXT NOT NULL DEFAULT '',
  album TEXT NOT NULL DEFAULT '',
  duration_ms INTEGER NOT NULL DEFAULT 0,
  alias_of TEXT,
  confidence REAL NOT NULL DEFAULT 0,
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS reco_interactions (
  contributor_hash TEXT NOT NULL,
  event_id TEXT NOT NULL,
  revision INTEGER NOT NULL DEFAULT 1,
  track_key TEXT NOT NULL,
  event_ts INTEGER NOT NULL,
  active_play_ms INTEGER NOT NULL DEFAULT 0,
  completed INTEGER NOT NULL DEFAULT 0,
  end_reason TEXT NOT NULL DEFAULT 'unknown',
  source TEXT NOT NULL DEFAULT 'unknown',
  weight REAL NOT NULL DEFAULT 0,
  PRIMARY KEY (contributor_hash, event_id)
);

CREATE INDEX IF NOT EXISTS idx_reco_interactions_key ON reco_interactions(track_key, event_ts);
CREATE INDEX IF NOT EXISTS idx_reco_interactions_ts ON reco_interactions(event_ts);

CREATE TABLE IF NOT EXISTS reco_model (
  version TEXT PRIMARY KEY,
  created_at_ms INTEGER NOT NULL,
  manifest_json TEXT NOT NULL,
  bundle_key TEXT NOT NULL
);
