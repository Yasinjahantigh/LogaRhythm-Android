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
