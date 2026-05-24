# TA Recruitment System (EBU6304 Group 58)

Desktop application for **Teaching Assistant recruitment** at BUPT International School.  
Coursework project for *EBU6304 – Software Engineering*.

| | |
|---|---|
| UI | JavaFX + Ikonli |
| Persistence | Gson → JSON files under `data/` |
| Entry point | `com.group58.recruit.FxMain` |

## Team

| No | GitHub Name       | QM ID     |
|----|-------------------|-----------|
| 1  | Sodacrane         | 231225395 |
| 2  | Renee959          | 231225384 |
| 3  | hathaway3499-max  | 231226897 |
| 4  | wzdxxhjsj         | 231225421 |
| 5  | bluemore330       | 231226336 |
| 6  | wuxuan884632-bot  | 231226303 |

## Features

### Teaching Assistant (TA)

- Maintain profile (skills, contact, reassignment preference)
- Upload CV (PDF only)
- Browse open modules with search and workload filter
- Apply to modules (eligibility rules, max applications / placements)
- View application history and acceptance notifications

### Module Organiser (MO)

- Create, edit, and close module postings (weekly workload selected from a hours/week dropdown)
- Review applicants (profile, skills, CV)
- Accept or reject applications (reject may send TA to admin reassignment queue)

### Administrator

- Course recruitment and applicant dashboards
- Reassign waiting applications; final reject
- Analytics page (workload, risk alerts, MO backlog)
- Optional AI recruitment insight (remote API via `config.properties`)

## Prerequisites

- **JDK 11+** (17 recommended)
- **Windows** for the provided `.bat` scripts (or mirror the same commands on other OS)
- **Working directory** = project root (so `data/` and `lib/` resolve correctly)

First-time dependencies:

1. `scripts\setup-fx-deps.bat` — downloads JavaFX + Ikonli into `lib/`
2. Place **Gson** and **JUnit** JARs in `lib/` if missing — see [`lib/README.txt`](lib/README.txt)

## Quick start

Open a terminal in the **project root**:

```bat
scripts\setup-fx-deps.bat
scripts\run.bat
```

`run.bat` compiles `src/` to `out/` and launches the JavaFX app.

## Scripts

| Script | Purpose |
|--------|---------|
| `setup-fx-deps.bat` | One-time download of JavaFX / Ikonli JARs |
| `compile.bat` | Clean compile of all main sources → `out/` |
| `run.bat` | `compile.bat` + start `FxMain` |
| `test.bat` | Compile and run JUnit tests → `out-test/` |
| `javadoc.bat` | Generate API HTML → `docs/javadoc/` |

**Note:** After editing `src/`, run `compile.bat` before `test.bat` (tests load classes from `out/`).

## Demo accounts

| Role  | QM ID     | Password   |
|-------|-----------|------------|
| TA    | 231225395 | demo-ta    |
| MO    | 231225421 | demo-mo    |
| Admin | 231226336 | demo-admin |

More accounts exist in `data/users.json`. Passwords are stored as hashes after the first app start (see Security below).

## Data

Runtime files under `data/`:

| File / folder | Purpose |
|---------------|---------|
| `users.json` | Login accounts |
| `profiles.json` | TA profiles |
| `modules.json` | MO postings |
| `applications.json` | TA applications |
| `reassign_logs.json` | Admin audit log |
| `cvs/{qmId}/` | Uploaded PDFs |

**Schema:** [`data/data.md`](data/data.md)

**Plain demo copy (no encryption):** [`data/plain-for-test/`](data/plain-for-test/) — copy into `data/` if you need readable JSON for testing.

### Security (at rest)

On startup the app hashes passwords (PBKDF2) and encrypts selected JSON fields (AES-GCM). A local key file `data/.data-encryption-key` is created automatically (gitignored). Optional: set `DATA_ENCRYPTION_KEY` in `config.properties` — see `config.properties.example`.

## AI recruitment insight (Admin)

Optional feature on the **Admin → AI** page: compares a selected **module posting** with a **TA profile** and returns a match score, matched/missing skills, short rationale, and workload note. Uses a remote **OpenAI-compatible** chat API (`RecruitmentInsightService` in `src/.../service/ai/`).

**Setup**

1. Copy `config.properties.example` → `config.properties` in the project root (`config.properties` is gitignored).
2. Set at least:
   - `AI_API_URL` — full chat-completions URL (e.g. `https://api.openai.com/v1/chat/completions`)
   - `AI_API_KEY` — bearer token  
   Optional: `AI_MODEL` (default `gpt-4o-mini`).
3. Restart the app. Log in as **Admin**, open the **AI** tab, pick module + TA, run insight.

You can use environment variables `AI_API_URL`, `AI_API_KEY`, `AI_MODEL` instead of the file (env wins).

**Without API keys:** the AI page still opens; the app shows a configuration error and does not call the network. Core recruitment (TA / MO / Admin) works without AI.

**Tests:** `RecruitmentInsightServiceTest` and `RemoteRecruitmentInsightClientTest` use a local mock HTTP server — no live API key required for `scripts\test.bat`.

## Tests

139 automated JUnit tests under `test/java` (services and repositories; **no JavaFX UI tests**).  
Manual and matrix test cases are described in [`docs/Testdoc.pdf`](docs/Testdoc.pdf).

```bat
scripts\compile.bat
scripts\test.bat
```

## IDE (optional)

Import the project root, add all `lib/*.jar`, set source roots `src` and `test/java`, run **`com.group58.recruit.FxMain`** with working directory = project root.  
If not using `run.bat`, add VM options: `--module-path lib --add-modules javafx.controls,javafx.fxml`

## Documentation

Project docs live under **`docs/`** (PDF deliverables and generated API HTML).

| Item | Location | Description |
|------|----------|-------------|
| Data schema | [`data/data.md`](data/data.md) | JSON field definitions for `data/*.json` |
| User manual | [`docs/user manual.pdf`](docs/user%20manual.pdf) | End-user guide (TA / MO / Admin workflows) |
| Test documentation | [`docs/Testdoc.pdf`](docs/Testdoc.pdf) | Test plan and cases (auth, TA, MO, Admin, E2E, security/util); maps to `scripts\test.bat` |
| JavaDoc (API) | [`docs/javadoc/index.html`](docs/javadoc/index.html) | Generated API reference — run `scripts\javadoc.bat` to refresh |

## Project layout

```
EBU6304_Group58/
├── src/                 # Application source (com.group58.recruit.*)
├── test/java/           # JUnit tests (run: scripts\test.bat)
├── data/                # Runtime JSON, CVs, data.md
│   └── plain-for-test/  # Plain-text JSON snapshot for testing
├── lib/                 # Gson, JavaFX, JUnit, Ikonli
├── scripts/             # compile, run, test, javadoc, setup-fx-deps
├── docs/
│   ├── user manual.pdf  # User manual (TA / MO / Admin)
│   ├── Testdoc.pdf      # Test documentation (cases + traceability)
│   └── javadoc/         # Generated API HTML (regenerate with javadoc.bat)
└── README.md
```
