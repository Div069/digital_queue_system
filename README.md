# TokenLine (digital queue)

**Project path:** `~/Projects/digital-queue-system`

**Start here for interviews:** [WALKTHROUGH.md](WALKTHROUGH.md) — plain-English end-to-end flow, file map, Render notes.

## Run locally

```bash
cd ~/Projects/digital-queue-system
./scripts/dev-up.sh
```

Stop: `./scripts/dev-down.sh`

### Windows

1. Install [Python 3](https://www.python.org/downloads/) (check “Add to PATH”).
2. Clone repo, open **PowerShell** in the folder:

```powershell
git clone https://github.com/Div069/digital_queue_system.git
cd digital_queue_system
python scripts\windows-setup.py
```

After Docker Desktop is running:

```powershell
python scripts\windows-setup.py --skip-winget --run
```

Or: `powershell -ExecutionPolicy Bypass -File scripts\dev-up.ps1`

**App:** http://127.0.0.1:8080/

| Screen | Route |
|--------|--------|
| Front page for business owners | `/` |
| Set up a business | `/setup` (invite code `local-invite`) |
| Owner dashboard and sign-in | `/dashboard` |
| Queue board, owners and staff | `/dashboard/queue` |
| A business's page, where customers join or order | `/b/<business>` |
| A business's TV display | `/b/<business>/tv` |

The demo business is at `/b/demo`. Its logins are `admin` / `admin-dev` (owner) and `staff` / `staff-dev`.
The older `/join`, `/staff`, `/tv`, `/admin` and `/token/…` links still work and go to the matching new pages.

UI lives in `backend/src/main/resources/static/ui/` (served by Spring Boot; no npm required).

## Stack

Spring Boot · Postgres · Redis · Kafka · built-in SPA

Deep design (optional): `DOCUMENTATION.md` · API list: `backend/API.md`