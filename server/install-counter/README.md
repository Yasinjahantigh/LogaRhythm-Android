# LogaRhythm Cloudflare Worker (`install-counter`)

One Cloudflare Worker that backs the whole app. The name is historical — it started as an install counter and now also handles Release Radar, diagnostics, device sync rooms, Live Jam, community lyrics, Spotify playlist import, and optional cloud accounts.

Stack: **Worker + Workers KV (`INSTALLS`) + Durable Objects (`SYNC_ROOMS` → `SyncRoomDO`, SQLite-backed) + D1 (`DB` → `logarhythm-db`)**.

## Endpoints

### Install stats & Release Radar
- `POST /hit` — anonymous install ping (`installId`, `version`, `code`, `channel`). The Android client sends it once per install; the server also refreshes `lastSeen` so active-24h/7d/30d windows work.
- `GET /stats`, `GET /badge`, `GET /` — aggregate stats JSON, shields.io badge, and a public HTML dashboard.
- `GET /releases?artist=...` — Release Radar relay aggregating iTunes Artist Lookup + Deezer Artist Albums, sorted by verified release date, cached 30 minutes.

### Diagnostics & feedback (opt-in)
- `POST /crash`, `POST /report`, `POST /feedback` — sanitized crash reports, shake-to-report bugs, and Settings → Suggestions. Stored in KV with a 30-day TTL and forwarded to a Telegram bot.
- `POST /listening-weekly` — anonymous per-ISO-week aggregate (90-day TTL), only sent when the user enabled weekly stats.
- `GET /admin` — password-protected admin web UI (paste the `ADMIN_TOKEN`). Shows install stats plus tabs for bug reports, crashes, suggestions, and weekly stats with expandable log snapshots.
- `GET /admin/summary|crashes|reports|feedback|weekly` — the same data as JSON, authenticated via `Authorization: Bearer <token>` or `X-Admin-Token` (constant-time comparison). Admin is disabled (503) when `ADMIN_TOKEN` is unset.

### Device sync, Live Jam & remote control
Rooms live in a SQLite Durable Object (one instance per room), so state is strongly consistent. Max 6 devices per room.

- `POST /sync/pair` — create / join / invite / leave. Creating a room returns a `roomId`, a random `roomSecret` (bearer token for all later calls), and a single-use 8-character pair code valid for 10 minutes. When the last device leaves, all room storage is wiped.
- `POST /sync/push` — device listening state (track, position, queue ≤40), recent history (≤30), play events (merged ≤1500/device), and library snapshot (tracks ≤2000, playlists ≤100×500, favorites ≤1000). Metadata only — no audio, no file paths; artwork must be HTTPS URLs. Body cap 320 KB.
- `GET /sync/pull` — room snapshot + pending remote commands for this device.
- `POST/GET /sync/jam` — host/update/stop and poll a Live Jam session (track, queue, position, speed, server timestamp, revision). Backend removes inactive Jam state after 24 h without updates. Some clients apply a shorter freshness window, so the server may retain state clients have already stopped treating as active or rejoinable.
- `POST /sync/command` — queue a remote playback command or handoff for a paired device (max 10 pending, 45 s TTL).

### Community lyrics
- `POST /lyrics/contribute` — anonymous LRC contribution, rate-limited to 30/hour per hashed IP, 32 KB cap.
- `GET /lyrics/lookup` — crowdsourced lyrics lookup by artist/title/duration.

### Spotify import & cloud accounts (D1)
- `GET /spotify/playlist?url=...` — extracts a public Spotify playlist/album via the embed page, cached 1 hour in KV. No Spotify login involved.
- `POST /account/create` — passwordless account; returns a recovery code. Only a SHA-256 hash of the code (and of device tokens) is stored; email is optional.
- `POST /account/recover` — exchange a recovery code for a new device token.
- `POST /account/sync` — delta sync of playlists, favorites, play events, and Mood/Vibe track tags.

### Collective recommendations (D1 + KV, opt-in)
- `POST /reco/enroll` — issues a random anonymous contributor token (only its SHA-256 hash is stored). No account, device ID, or hardware fingerprint.
- `POST /reco/contribute` — up to 200 listening sessions per batch, idempotent on `(contributor, eventId)` with revision-aware updates, 120 batches/hour per hashed IP, 256 KB body cap. Playback errors are dropped, early skips get a small negative weight, auto-queued/jam plays count less.
- `POST /reco/optout` — marks the contributor revoked and deletes their interaction rows.
- `GET /reco/neighbors?keys=rk:...&v=latest` — returns only the requested neighbour rows from the versioned bundle (max 60 keys, 20 neighbours each).
- `GET /admin/reco/export?since=&until=&limit=` — admin-only export for the offline trainer; tracks need at least 5 distinct contributors and revoked contributors are excluded.
- `POST /admin/reco/publish` — admin-only upload of a trained bundle (≤ 8 MB) into KV, mirrored as `latest` and recorded in `reco_model`.
- `reco_interactions` has a one-year retention: a daily cron (`[triggers] crons` in `wrangler.toml`) deletes older rows, plus a best-effort lazy cleanup on write.

## Data Minimality & Privacy

- `/hit` receives only a random UUID, version, code, and channel — no hardware or device model IDs, no accounts, no recurring pings from the client.
- Crash/report/feedback payloads are length-capped and sanitized (tokens, cookies, and file paths stripped client-side). Bug reports may include a device model and an optional user-provided contact, and are forwarded to Telegram. All expire after 30 days (weekly aggregates: 90 days).
- Sync rooms store only capped metadata, protected by the random room secret. Data persists until the last device leaves the room, then it is deleted. Payloads are plaintext JSON over HTTPS (no end-to-end encryption) — self-host the worker if you want full control.
- Account data in D1 (hashed recovery code, token hashes, playlists/favorites/play events/tags) has no TTL; signing out removes the device token.
- Community lyrics contributions are anonymous; rate-limit keys use a hashed IP (~1 h TTL).
- Collective learning rows are keyed by a hash of a random installation token and never joined to accounts, Sync rooms, or emails. Audio files and file paths are never accepted. Rows expire after 365 days, and `POST /reco/optout` deletes them immediately. Export is admin-only and requires a track to have at least 5 contributors.

## Setup & Secrets

1. Create the KV namespace (or verify the `id` in `wrangler.toml`):
   ```bash
   cd server/install-counter
   npx wrangler login
   npx wrangler kv namespace create INSTALLS
   ```
2. Create the D1 database and apply the schema (accounts, community lyrics, collective recommendations):
   ```bash
   npx wrangler d1 create logarhythm-db
   # put the returned database_id into wrangler.toml (binding DB)
   npx wrangler d1 execute logarhythm-db --remote --file=schema.sql
   ```
   The worker also self-creates missing tables at runtime; account endpoints return 503 if `DB` is unbound.
3. The `SYNC_ROOMS` Durable Object binding and its SQLite migration (`v1`) are declared in `wrangler.toml` and applied automatically on deploy.
4. Configure the 3 Worker secrets (all optional — features degrade gracefully without them):
   ```bash
   npx wrangler secret put TELEGRAM_BOT_TOKEN   # alerts skipped if unset
   npx wrangler secret put TELEGRAM_CHAT_ID
   npx wrangler secret put ADMIN_TOKEN          # /admin disabled if unset
   ```
5. Deploy:
   ```bash
   npx wrangler deploy
   ```
6. Smoke test:
   ```bash
   curl -X POST https://logarhythm-installs.<subdomain>.workers.dev/hit \
     -H "content-type: application/json" \
     -d '{"installId":"11111111-2222-3333-4444-555555555555","version":"2.2.0","code":20200,"channel":"github"}'

   curl https://logarhythm-installs.<subdomain>.workers.dev/stats
   ```
7. Optionally set the repository Actions variable `INSTALL_ENDPOINT` to your deployed `https://.../hit` URL (otherwise the app defaults to the production worker URL in `app/build.gradle.kts`). For sync, users can point the app at a self-hosted worker from the Sync settings screen.
