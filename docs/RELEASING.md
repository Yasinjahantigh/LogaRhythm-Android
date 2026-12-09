# Releasing

Maintainer checklist for publishing signed LogaRhythm releases to GitHub Releases (Android APKs + Windows desktop installers), Myket, and Telegram.

> Never commit the release keystore (`*.keystore`, `*.jks`) or signing passwords to the repository.

## 1. Required GitHub Secrets (`Settings → Secrets and variables → Actions`)

| Secret | Purpose |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded release keystore (`base64 -w 0 logarhythm-release.keystore`) |
| `KEYSTORE_PASSWORD` | Release keystore password |
| `KEY_ALIAS` | Key alias inside the keystore |
| `KEY_PASSWORD` | Key password |
| `TELEGRAM_BOT_TOKEN` | *(Optional)* Telegram Bot token for `@LogaRhythmApp` announcements |
| `TELEGRAM_CHANNEL_ID` | *(Optional)* Target Telegram channel (`@LogaRhythmApp`) |
| `GEMINI_API_KEY` | *(Optional)* Fallback summarizer when `docs/telegram/<tag>.md` is absent |

## 2. Prepare Release Notes & Channel Announcement

Release notes and Telegram channel posts are maintained separately:

1. **GitHub Release & In-App Updater** (`docs/releases/<tag>.md`):
   - Include a `## What's New` English section first and a `## فارسی` Persian section below it using plain Markdown bullets.
   - GitHub displays the English section at the top; inside the app (`UpdateDialog`), English and Persian users automatically see only the section matching their app language.
   - Keep each language section flat: no `###` sub-headings inside it. The in-app parser treats every heading as a new section, so bullets after an unrecognized heading would be hidden from users.
2. **Telegram Channel Announcement** (`docs/telegram/<tag>.md`):
   - Dedicated Persian announcement for `@LogaRhythmApp` posted alongside the ARM APKs by `.github/scripts/telegram_release.py`.

## 3. Deploy the Backend First

Sync rooms, Live Jam, cloud accounts, community lyrics and the admin UI all run on the Cloudflare Worker in `server/install-counter/`. Ship the server **before** tagging, otherwise the new clients talk to endpoints that do not exist yet.

```bash
cd server/install-counter
wrangler deploy                     # publishes worker.js + the SYNC_ROOMS Durable Object migration
wrangler d1 execute logarhythm-db --remote --file=schema.sql   # optional: the worker also creates tables on first use
wrangler secret put ADMIN_TOKEN     # if not already set
```

Smoke-test after deploying: `GET /stats`, `POST /sync/pair`, `GET /lyrics/lookup?title=…&artist=…`, and `GET /admin` with the admin token.

## 4. Publish a New Release

Push your changes to `main`, then tag and push the release:

```bash
git push origin main
git tag -a v3.0.0 -m "Release v3.0.0"
git push origin v3.0.0
```

Alternatively, trigger **Actions → Build and release APK → Run workflow** on GitHub and enter `3.0.0`. Leaving the version empty only bumps the patch of the latest tag, so a major release always needs the explicit version.

### Automated Workflow Steps
1. Runs `:app:testDebugUnitTest` and `:app:lintDebug`.
2. Builds signed GitHub split APKs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, `universal`) with `versionName` / `versionCode` derived from the tag.
3. Builds the signed Myket universal APK (`-PdistributionChannel=myket`) and asserts `REQUEST_INSTALL_PACKAGES` is absent from `stripInstallPermissionRelease/AndroidManifest.xml`. The Myket APK stays a workflow artifact — upload it to the Myket console by hand after the run.
4. Verifies every APK signature with `apksigner`.
5. Publishes the GitHub Release using `docs/releases/<tag>.md`.
6. Posts the Persian announcement from `docs/telegram/<tag>.md` and ARM APKs to Telegram.
7. A separate Windows job runs `:shared-core:test :desktop:test :desktop:packageMsi :desktop:packageExe` and attaches `LogaRhythm-<tag>-windows.msi` / `.exe` to the same GitHub Release.

## 5. Local Verification & Manual Builds

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease -PdistributionChannel=myket

# Desktop: run, test, and package
./gradlew :desktop:run
./gradlew :shared-core:test :desktop:test
./gradlew :desktop:packageMsi :desktop:packageExe   # Windows
./gradlew :desktop:packageDeb                        # Linux
```

On Windows, `Build-LogaRhythm.bat` (which calls `build-release.ps1`) runs the full local release build, including the desktop installers.

Verify any signed APK locally:

```bash
apksigner verify --verbose --print-certs LogaRhythm-v3.0.0-myket-universal.apk
```

Keep the release keystore backed up securely outside the repo. Losing it prevents in-place updates for existing installs.
