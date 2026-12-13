# Leistungsverzeichnis import

Upload one Excel file with a cleaning catalog (area types, categories, performance types), see every problem in it, and import it only when it is clean. The imported catalog is stored in Postgres and survives restarts.

## Quick start

Needs Docker.

```
docker compose up --build
```

Open http://localhost:8080.

Demo with the files in [`samples/`](samples/):

1. Upload `leistungsverzeichnis-invalid.xlsx`. The report shows 10 errors and 2 warnings, each with its cell and a hint, and Import stays disabled.
2. Upload `leistungsverzeichnis-valid.xlsx`, click Import and confirm.
3. The Catalog page lists the area types with their categories. Click one to see its performance types.
4. Run `docker compose restart api` and refresh: the catalog and the report are still there.

`docker compose down -v` deletes all data.

```mermaid
flowchart LR
  A([Choose an .xlsx file]) --> B[Upload]
  B --> C{Any errors?}
  C -- yes --> D[See every issue<br/>with its cell and a hint]
  D --> E[Fix it in Excel]
  E --> B
  C -- no --> F[Check the warnings<br/>and counts]
  F --> G[Import<br/>and confirm]
  G --> H([Browse the catalog])
  classDef bad fill:#FFF5F5,stroke:#C92A2A,color:#7A1414
  classDef good fill:#EBFBEE,stroke:#2F9E44,color:#14532D
  class D,E bad
  class G,H good
```

## The file

One `.xlsx` file with three sheets, each with a header row. Headers are words like the sheet names: `Estimated Duration Minutes`, not `estimated_duration_minutes`. Sheet names, headers, unique values and references ignore case, so `küche` finds `Küche`.

| Sheet | Column | Rule |
|---|---|---|
| Area Types | `Name` | required, unique |
| Categories | `Name` | required, unique |
| | `Code` | optional, unique, up to 20 of `A-Z`, `0-9`, `_` |
| | `Sort Order` | optional number |
| | `Cleaning Area Type` | required, the name of an area type |
| Performance Types | `Name` | required, unique |
| | `Cleaning Category` | required, the name of a category |
| | `Cleaning Schedule` | `DAILY`, `WEEKLY`, `BIWEEKLY` or `MONTHLY`, recommended |
| | `Active` | true or false (also yes/no, ja/nein, 1/0), blank means true |
| | `Estimated Duration Minutes` | number above 0, recommended |

## Validation

Errors block the import, warnings don't. Nothing is imported until the whole file is clean.

```mermaid
flowchart LR
  subgraph F ["File"]
    direction TB
    A["1 Receive<br/>.xlsx only, 5 MB"] --> B["2 Parse<br/>sheets, headers,<br/>merged cells, row limit"]
  end
  subgraph C ["Cells"]
    direction TB
    N["3 Clean<br/>NFC, NBSP,<br/>spaces"] --> V["4 Check values<br/>required, length,<br/>type, range, enum"]
  end
  subgraph X ["Across rows"]
    direction TB
    I["5 Duplicates<br/>names, codes"] --> R["6 References<br/>by name"]
  end
  REP(["7 Report<br/>errors first, counted,<br/>500 shown"])
  F --> C --> X --> REP
  F -. structure errors .-> REP
```

- **File and structure:** not an .xlsx, empty, more than 20 MB once unzipped, a missing sheet or column, a duplicate column, merged cells, more than 5,000 rows in a sheet. When one of these is found, rows aren't checked, so the report isn't flooded with follow-up errors.
- **Cells:** a missing required value, text over 255 characters or with a line break, a malformed code, a number that isn't a number or is out of range, an unknown schedule, a value that isn't true or false.
- **Across rows:** a name or code that appears twice, a reference to an area type or category that isn't in the file.
- **Warnings:** an ignored sheet or column (often a typo in the header), a hidden row (it is still imported), a missing schedule or duration.

The report lists errors first and shows at most 500 issues. The counts include all of them.

## Import

- The upload stores the file and its report. Import checks those same bytes again, so what you saw is what gets imported.
- Pending uploads are kept in Redis for 24 hours, so abandoned ones expire on their own. Redis saves to disk, so a restart keeps them. Redis is capped at 512 MB; when it's full, the uploads closest to expiry are dropped first.
- Import replaces the whole catalog in one transaction. If anything fails, the old catalog stays.
- An upload can be imported once. A second click gets 409, also while the first import is still running.
- Two imports at the same moment run one after the other, so the catalog is never a mix of two files.

## Architecture

```mermaid
flowchart LR
  U["Browser<br/>React + TypeScript"] --> W["web: nginx<br/>static build, proxies /api"]
  subgraph API ["api: Spring Boot 4.2, Java 25"]
    IC["ImportController<br/>/api/imports"] --> IS["ImportService"]
    IS --> PV["XlsxImportParser<br/>CatalogValidator"]
    IS --> CS["CatalogService"]
    CC["CatalogController<br/>/api/area-types"] --> CS
  end
  W --> IC
  W --> CC
  IS --> R[("Redis 8.6<br/>pending uploads")]
  CS --> DB[("PostgreSQL 18<br/>catalog")]
```

```mermaid
erDiagram
  CLEANING_AREA_TYPE ||--o{ CLEANING_CATEGORY : "is referenced by"
  CLEANING_CATEGORY ||--o{ CLEANING_PERFORMANCE_TYPE : "is referenced by"
  CLEANING_AREA_TYPE {
    bigint id PK
    varchar name UK "unique ignoring case"
  }
  CLEANING_CATEGORY {
    bigint id PK
    varchar name UK "unique ignoring case"
    varchar code UK "optional, A-Z 0-9 _"
    int sort_order "optional"
    bigint cleaning_area_type_id FK
  }
  CLEANING_PERFORMANCE_TYPE {
    bigint id PK
    varchar name UK "unique ignoring case"
    bigint cleaning_category_id FK
    varchar cleaning_schedule "optional, DAILY WEEKLY BIWEEKLY MONTHLY"
    boolean active "default true"
    int estimated_duration_minutes "optional, above 0"
  }
```

Names are unique through indexes on `lower(name)`, so `Büro` and `BÜRO` can't both be stored.

## Assumptions

- **Names are unique in all three sheets.** The spec's field tables say so; its diagram only marks `code`. References are by name, so names must be unique.
- **A reference to a row further down the file is fine.** The spec can be read either way. Sheets are found by name and parents are read first, so the order of sheets and rows doesn't matter.
- **Only `Name` and the two references are required.** A blank schedule or duration gives a warning, because the task can't be planned without it. A blank `Active` means true, without a warning.
- **Fractions are rounded** without a warning: 2.5 minutes become 3.
- **`BIWEEKLY` is read as every two weeks.** It can also mean twice a week. The value is only stored, so nothing depends on it yet.
- **A category belongs to one area type,** and its name is unique in the whole file, as in the spec's model. The product's screenshot shows categories shared between area types.
- **Single tenant.** A tenant id would go on every table and into every unique index.

## Left out on purpose

- **Formula checks.** A formula imports as its last saved result. A broken one (`#REF!`) fails the normal checks of its column.
- **No warning** for suspicious durations (600 minutes) or for dates typed into text columns.
- **No "did you mean …?"** suggestions for unknown references.
- **No import history.** A failed import leaves the upload ready to try again, and an older upload can still be imported after a newer one.
- **No login.** Anyone who can reach port 8080 can replace the catalog. A real deployment would sit behind the product's login, with imports allowed only for admins.
- **No Swagger UI.**
- **No browser end-to-end tests and no load tests.**

## API

| Method | Path | |
|---|---|---|
| POST | `/api/imports` | upload (multipart field `file`), returns the report |
| GET | `/api/imports/{id}` | the report |
| POST | `/api/imports/{id}/commit` | import |
| GET | `/api/area-types` | the catalog as a tree |

Errors are Problem Details (RFC 9457) with a readable `detail`. Uploads are limited to 5 MB.

## Development

Backend (Java 25, Spring Boot 4.2, Gradle):

```
cd backend
./gradlew bootRun    # also starts Postgres and Redis from the root compose.yaml
./gradlew build      # the tests use Testcontainers, so Docker must be running
```

Frontend (React 19, TypeScript, Vite):

```
cd frontend
npm ci
npm run dev          # http://localhost:5173, /api goes to localhost:8080
npm test
```