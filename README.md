# TA Recruitment System (EBU6304 Group 58)

Desktop application for **Teaching Assistant recruitment** at BUPT International School.  
Coursework project for *EBU6304 – Software Engineering* (JavaFX UI, JSON file persistence).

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

- Profile, PDF CV, browse/apply to modules, track applications

### Module Organiser (MO)

- Post/edit/close modules, review applicants, accept or reject

### Administrator

- Dashboard, reassignment, analytics, optional AI insight (`config.properties`)

## Requirements

- **JDK 11+** (17 recommended)
- **Windows** for the scripts below (project root as working directory)

## Run (after clone)

Open a terminal in the **project root**:

```bat
scripts\setup-fx-deps.bat
```

First time only — downloads JavaFX and Ikonli into `lib/`.  
Also put **Gson** and **JUnit** JARs in `lib/` if missing ([`lib/README.txt`](lib/README.txt)).

```bat
scripts\run.bat
```

Compiles and starts the app.

| Script | When to use |
|--------|-------------|
| `run.bat` | Normal launch |
| `compile.bat` | Build only |
| `test.bat` | Run tests (run `compile.bat` first after changing `src/`) |
| `javadoc.bat` | Generate API docs → `docs/javadoc/` |


## Data

JSON and CVs live under `data/`. Field definitions: [`data/data.md`](data/data.md).  
To reset demo data: stop the app, delete `data/`, restart.

## Tests

132 JUnit cases under `test/java` (backend only, no UI). Same as above: `compile.bat` then `test.bat`.

## Project layout

```
src/          main code
test/java/    tests
data/         runtime JSON + data.md
lib/          dependencies
scripts/      build & run
```
