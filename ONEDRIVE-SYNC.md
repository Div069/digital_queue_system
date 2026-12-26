# OneDrive: keep dependencies off the cloud

**This project lives at `~/Projects/digital-queue-system`** (outside OneDrive). Open that folder in Cursor.

The **official OneDrive Mac app cannot** “skip this subfolder” like `.gitignore` while the rest of `Desktop` syncs.

## Recommended (already scripted): local data + symlinks

Run once from the project root:

```bash
./scripts/move-heavy-data-off-onedrive.sh
```

This moves bulky paths to:

`~/Library/Application Support/digital-queue-system/`

| Symlink in project | Real data (not in OneDrive) |
|--------------------|-----------------------------|
| `.gradle-home/` | Gradle cache & daemons |
| `tools/` | JDK |
| `.docker-data/` | Postgres files |
| `backend/build/` | Compiled JARs |
| `backend/.gradle/` | Gradle project cache |

Source and docs are in `~/Projects/`; Gradle, JDK, Docker DB, and builds stay under `~/Library/Application Support/digital-queue-system/`.

After the script:

```bash
docker compose up -d
source ./env.sh && cd backend && ./gradlew build -x test
```

## Moved off OneDrive (done)

The repo was copied to **`~/Projects/digital-queue-system`**. Delete the old OneDrive folder manually in Finder if it still exists:

`Desktop/RANDOM/digital-queue-system` (see `PROJECT-MOVED.md` there).

Also remove any stale cloud copy via [OneDrive on the web](https://onedrive.live.com) if needed.

## Option: OneDrive file exclusions (work account)

If your OneDrive build has **self-service file exclusions** (Microsoft rollout 2025–2026):

1. Menu bar **OneDrive cloud** → **Settings** / **Preferences**
2. Look for **Sync and backup** → **Excluded files** (or similar)
3. Add patterns such as `*.jar` — this helps but **does not replace** moving `.gradle-home/` or `tools/` (folders need different handling)

**Folder names** (e.g. `.gradle-home`) are usually **IT-admin only** via `EnableODIgnoreFolders` on Mac. Ask McKinsey IT if you need that org-wide.

## Option: pause sync while building

Temporary only: OneDrive menu → **Pause syncing** while running `./gradlew` or `docker compose pull`.

## Already uploaded to the cloud?

If large folders synced **before** you ran the move script, old copies may still exist online. In OneDrive on the web, delete `digital-queue-system/.gradle-home`, `tools`, etc. if you do not want them in the tenant (your docs/source can stay).