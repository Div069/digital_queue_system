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

**App:** http://127.0.0.1:8080/ui/index.html#/

| Screen | Route |
|--------|--------|
| Join | `#/join` |
| Staff | `#/staff` (`staff` / `staff-dev`) |
| TV | `#/tv` |
| Entrance QR | `#/admin` → links to `#/join` |

UI lives in `backend/src/main/resources/static/ui/` (served by Spring Boot; no npm required).

## Stack

Spring Boot · Postgres · Redis · Kafka · built-in SPA

Deep design (optional): `DOCUMENTATION.md` · API list: `backend/API.md`