# LogaRhythm Cloudflare Worker (`install-counter`)

One Cloudflare Worker that backs LogaRhythm: install counter, Release Radar, grouped diagnostics, device sync rooms, Live Jam, moderated community lyrics & requests, Spotify playlist import, cloud accounts, collective recommendations, community Nowruz Wrapped, and the 2FA-protected Admin Studio console.

Stack: **Worker + Workers KV (`INSTALLS`) + Durable Objects (`SYNC_ROOMS` → `SyncRoomDO`, SQLite-backed) + D1 (`DB` → `logarhythm-db`)**.

## Admin Panel (`/admin`)
- Access: `GET /admin` (no CORS headers, strict CSP, `noindex`).
- 2-step authentication: `ADMIN_TOKEN` + 6-digit one-time code sent to Telegram (3-minute TTL). If Telegram is unavailable, `ADMIN_RECOVERY_CODE` acts as fallback.
- Features:
  - First-open language (فارسی RTL / English LTR) & calendar (Jalali default / Gregorian) setup.
  - Grouped crashes with fingerprint deduplication, regression detection, bulk delete (fixed/ignored/all), and zero per-crash Telegram spam by default.
  - Shake bug reports (`/report`), suggestions (`/feedback`), worker 5xx error logs.
  - Lyrics Studio: pending approval queue with LCS diff, LRC editor with timestamp shifting/validation/sorting, live library, user lyric requests (`/lyrics/request`), missing-lyrics Gap Radar, and machine pipeline API (`/admin/api/lyrics/pipeline/*`).
  - Permanent listening stats (`weekly_stats`, `weekly_tracks`, `weekly_submissions`) + `GET /wrapped/community`.
  - Telegram notification toggles + daily digest + optional `lyrics_auto_approve` (OFF by default).
  - Active sessions & revocation, legacy KV→D1 migration tool, audit log, and NDJSON/CSV table exports.

## Backup Tool (`tools/admin-backup.py`)
Incremental local SQLite backup using Python 3.9+ stdlib:
```bash
python tools/admin-backup.py --base-url https://logarhythm-installs.<subdomain>.workers.dev --token "$ADMIN_TOKEN" --db logarhythm-backup.sqlite
```

## Deploy & Secrets
1. `cd server/install-counter`
2. Apply schema (runtime migrations also run automatically):
   ```bash
   npx wrangler d1 execute logarhythm-db --remote --file=schema.sql
   ```
3. Configure secrets:
   ```bash
   npx wrangler secret put TELEGRAM_BOT_TOKEN
   npx wrangler secret put TELEGRAM_CHAT_ID
   npx wrangler secret put ADMIN_TOKEN
   npx wrangler secret put ADMIN_RECOVERY_CODE   # optional emergency 2FA fallback
   ```
4. Deploy (automatically runs `node scripts/build-admin-ui.mjs`):
   ```bash
   npx wrangler deploy
   ```
5. Open `/admin` → **Backup & Maintenance** → run the legacy KV→D1 imports (`installs`, `crash`, `report`, `feedback`, `weekly`).
