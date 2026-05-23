# Data model (JSON persistence)

The application stores all persistent state in **this directory** (`data/`) as UTF-8 JSON files (plus binary CVs under `cvs/`).  
This document is the **schema reference** for developers and report appendices.

Field names use **camelCase** in JSON to match Java beans and Gson (e.g. `qmId`, `moUserId`).

## Files in this folder

| File | Java type | Purpose |
|------|-----------|---------|
| `users.json` | `User` | Login accounts (TA / MO / ADMIN) |
| `profiles.json` | `TAProfile` | TA-only profile, skills, CV path, adjustment preference |
| `modules.json` | `ModulePosting` | Module vacancies posted by MOs |
| `applications.json` | `RecruitmentApplication` | TA applications and workflow status |
| `reassign_logs.json` | `ReassignLog` | Admin reassignment / final-reject audit trail |
| `cvs/{qmId}/` | — | PDF files; paths stored in profile or application rows |

## Relationships

- `User.qmId` → `TAProfile.qmId` (TA accounts only; one profile per TA).
- `User.qmId` → `ModulePosting.moUserId` (MO owns postings).
- `RecruitmentApplication.taUserId` → `User.qmId`; `moduleId` → `ModulePosting.moduleId`.
- `ReassignLog.applicationId` → `RecruitmentApplication.applicationId`.

---

## 1. `users.json` — `User`

Array of account records used by `AuthService`.

| Field | Type | Description |
|-------|------|-------------|
| `qmId` | string | Unique QM identifier (login id) |
| `password` | string | Plain-text demo password (course prototype only) |
| `role` | enum | `TA`, `MO`, or `ADMIN` |
| `name` | string | Display name |
| `email` | string | Contact email |

---

## 2. `profiles.json` — `TAProfile`

TA extended profile (not used for MO/ADMIN logins).

| Field | Type | Description |
|-------|------|-------------|
| `profileId` | string | Stable profile row id (e.g. `prof-{qmId}`) |
| `qmId` | string | FK to `User.qmId` |
| `name` | string | TA display name (may mirror user name) |
| `phone` | string | Digits only (validated in UI/service) |
| `email` | string | TA contact email |
| `skills` | string[] | Skill tags for matching / AI insight |
| `cvFilePath` | string | Relative path under `data/` (e.g. `cvs/{qmId}/cv-….pdf`) |
| `allowAdjustment` | boolean | Whether TA accepts admin reassignment after MO reject |
| `updatedAt` | string | ISO-8601 local date-time |

---

## 3. `modules.json` — `ModulePosting`

Module vacancy postings (job description, not course-catalog metadata).

| Field | Type | Description |
|-------|------|-------------|
| `moduleId` | string | Stable posting id |
| `moduleCode` | string | Short code (e.g. `CS101`) |
| `moduleName` | string | Title shown in UI |
| `description` | string | **Role / duties** description for the TA post |
| `workload` | string | Free-text workload (e.g. `4 hours/week`; parsed for analytics) |
| `requirements` | string | Skills / prerequisites text |
| `vacanciesTotal` | number | Total TA slots |
| `vacanciesFilled` | number | Slots filled (accepted + reassigned placements) |
| `moUserId` | string | Owning MO (`User.qmId`) |
| `status` | enum | `OPEN`, `CLOSED`, or `FINISHED` |
| `createdAt` | string | ISO-8601 local date-time |
| `updatedAt` | string | ISO-8601 local date-time |

---

## 4. `applications.json` — `RecruitmentApplication`

One row per TA application to a module.

| Field | Type | Description |
|-------|------|-------------|
| `applicationId` | string | Unique application id |
| `taUserId` | string | Applicant (`User.qmId`) |
| `moduleId` | string | Target `ModulePosting.moduleId` |
| `status` | enum | See [Application status](#application-status) |
| `cvSnapshotPath` | string | Optional copy path at submit time (legacy / optional) |
| `cvFilePath` | string | CV path used for MO review (often profile CV) |
| `moDecisionBy` | string | MO qmId or `SYSTEM` for auto-reject |
| `decisionTime` | string | ISO-8601 when MO/admin last changed status |
| `taNotificationShownAt` | string | When TA UI acknowledged accept/reassign popup; empty = unread |
| `createdAt` | string | ISO-8601 |
| `updatedAt` | string | ISO-8601 |

### Application status

| Value | Meaning |
|-------|---------|
| `SUBMITTED` | TA applied; awaiting MO review |
| `ACCEPTED` | MO accepted (counts toward TA placement cap) |
| `REJECTED` | MO or admin rejected, or system auto-reject |
| `WAITING_FOR_ASSIGNMENT` | MO rejected but TA opted in to admin reassignment |
| `REASSIGNED` | Admin moved application to another module (counts as filled placement) |

---

## 5. `reassign_logs.json` — `ReassignLog`

Audit log for admin actions (analytics and traceability).

| Field | Type | Description |
|-------|------|-------------|
| `logId` | string | Unique log id |
| `applicationId` | string | Affected application |
| `fromModuleId` | string | Source module |
| `toModuleId` | string | Target module (`FINAL_REJECT` may reuse or leave empty per implementation) |
| `actionType` | enum | `REASSIGN` or `FINAL_REJECT` |
| `adminUserId` | string | Admin `User.qmId` |
| `reason` | string | Optional note |
| `createdAt` | string | ISO-8601 |

---

## 6. `cvs/` directory

- Binary **PDF** uploads only (enforced in `TAService`).
- Layout: `cvs/{qmId}/{filename}.pdf` (paths in JSON are relative to `data/`, e.g. `cvs/231225395/cv-123.pdf`).
- Referenced by `TAProfile.cvFilePath` and optionally `RecruitmentApplication.cvFilePath`.

---

## Security at rest

| Concern | Implementation |
|---------|----------------|
| Passwords | **PBKDF2-HMAC-SHA256** (`PasswordHasher`); never stored in plaintext after migration |
| Sensitive JSON fields | **AES-256-GCM** (`FieldEncryption`), prefix `enc:v1:` |
| Encryption key | `data/.data-encryption-key` (auto-created, gitignored) or `DATA_ENCRYPTION_KEY` in env / `config.properties` |

Encrypted on disk (when key is present): `User.email`; `TAProfile.phone`, `TAProfile.email`; `RecruitmentApplication.cvFilePath`, `cvSnapshotPath`.  
`SecurityBootstrap.initialize()` runs on app start to hash legacy passwords and encrypt plain fields.

---

## See also

- [`../README.md`](../README.md) — build, run, and test instructions  
- Generated API docs: `../docs/javadoc/index.html` (after `scripts\javadoc.bat`)
