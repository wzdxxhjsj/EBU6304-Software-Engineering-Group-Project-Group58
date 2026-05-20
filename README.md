|No|Github Name|QMID|
|-|-|-|
|1|Sodacrane|231225395|
|2|Renee959|231225384|
|3|hathaway3499-max|231226897|
|4|wzdxxhjsj|231225421|
|5|bluemore330|231226336|
|6|wuxuan884632-bot|231226303|

# Java app (JavaFX + JSON)

## TA Recruitment System
A desktop application for **Teaching Assistant (TA) Recruitment** at BUPT International School.  
Developed as the coursework project for *EBU6304 – Software Engineering*.

## Features
### For Teaching Assistants (TA)
- Create and manage personal profile
- Upload CV (PDF or common document formats)
- Browse open module postings
- Apply for available modules
- Track application status (submitted / accepted / rejected)

### For Module Organisers (MO)
- Post new module openings
- Edit existing module information (description, workload, requirements, vacancies)
- Close modules (no further applications accepted)
- Review applicant profiles and CVs
- Accept or reject applications
- View application history (all processed applications)

### For Administrators (planned / partial)
- View overall TA workload
- Analyse the resume
- Basic user management
- AI insight

## Technology Stack
- **JDK**: 11+ recommended. 
- **Dependency**: `lib/gson-2.10.1.jar` (see `lib/README.txt` if missing).
- **IDE**: Add `lib/*.jar` (Gson, JavaFX, JUnit as needed) to the classpath; set source root to `src`; run `com.group58.recruit.FxMain` or `com.group58.recruit.Main` (delegates to `FxMain`). 
- **Working directory** must be the project root so `data/` resolves correctly.
- **Command line (Windows)**: from repo root, `scripts\run.bat` (compiles, then starts JavaFX `com.group58.recruit.FxMain` with `--module-path lib` — run `scripts\setup-fx-deps.bat` once if JavaFX JARs are missing). Use `scripts\compile.bat` alone if you only need to build.
- **Prepare JavaFX + Ikonli libs (Windows)**: run `scripts\setup-fx-deps.bat` once to download required JARs into `lib\`.

Root package: `com.group58.recruit` (`config`, `model`, `repository`, `service`, `ui`). Data schema: `database.md` and `data/README.txt` (`users.json`, `profiles.json`, `modules.json`, `applications.json`, `reassign_logs.json`, `data/cvs/`).

## Getting Started

### Prerequisites
- **JDK 11+** (recommended: OpenJDK 11 or Oracle JDK 17)
- **Git** (optional, for cloning)

### Running the Application
#### Option 1: Using Scripts (Windows)
1. Open a terminal in the project root directory.
2. **First time only**: Run `scripts\setup-fx-deps.bat` to download JavaFX and Ikonli JARs into `lib/`.
3. Run `scripts\run.bat` to compile and start the application.

#### Option 2: Using IDE (IntelliJ IDEA)
1. Open the project folder as a new project.
2. Ensure all JARs in `lib/` are added to the module classpath.
3. Set the source root to `src`.
4. Run the main class: `com.group58.recruit.FxMain`.
5. **Important**: Set the working directory to the project root (where `data/` and `lib/` reside).

#### Option 3: Command Line (Manual)
```bash
# Compile
javac -cp "lib/*;src" -d out src/com/group58/recruit/*.java src/com/group58/recruit/**/*.java

# Run
java -cp "lib/*;out" com.group58.recruit.FxMain
```
### Default Login Accounts
| Role  | QM ID     | Password   |
|-------|-----------|------------|
| MO    | 231225421 | demo-mo    |
| TA    | 231225395 | demo-ta    |
| Admin | 231226336 | demo-admin |
- You can find the account and change passwords or add new users via the application UI or by editing **data/users.json**.

## Data Storage
All application data is stored under the data/ directory in the running folder.
- **users.json**– login credentials and roles
- **profiles.json** – TA profile information (name, email, phone, skills, etc.)
- **modules.json** – module postings (created by MOs)
- **applications.json** – TA applications and their status
- **reassign_logs.json** – logs for TA reassignments (if any)
- **cvs/** – uploaded CV files, organised by {QM_ID}/filename.pdf
- **Reset data** - Delete the entire data/ folder and restart the application – default data will be regenerated.

## Documentation
- **JavaDoc**: [待补充路径] 

- **User Manual**: [待补充路径] 

- **Final Report**: [待补充路径] 