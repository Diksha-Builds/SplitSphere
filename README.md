# SplitSphere

**A Household Expense-Sharing Web Application**  
Team **CodeSync (Group 31)** • FY MCA (2026–2028) • MES IMCC, Pune

---

## Implemented Modules

| Module | Status | Description |
| :--- | :--- | :--- |
| **Auth & Account** | Implemented | Registration, login, logout, session rotation, profile editing (`PUT /auth/me`), persisted notification preferences (`GET/PUT /auth/preferences`) |
| **M1 — Household Management** | Implemented | Create/join households, shareable invite codes (create/list/revoke), add member by email, Admin role transfer, Admin-controlled member removal with settlement checks & read-only historical access for former members |
| **M2 — Expenses & Standard Splits** | Implemented | Create, edit, soft-delete, filter expenses; `EQUAL`, `EXACT`, `PERCENTAGE`, `SHARE` splits; payer name & expense type included |
| **M3 — Fairness Splits** | Implemented | Custom criteria (`DAYS_STAYED`, `CUSTOM_USAGE`) with dry-run split preview |
| **M4 — Settlements** | Implemented | Dynamic obligations (`Net Balance`, `You Owe`, `You Are Owed`, `Unpaid Amount`), direct pairwise tracking, split-level allocations, pending vs completed separation, payee verify/reject/cancel |
| **M5 — Transaction Optimization** | Backend preserved / UI retired | Isolated `OptimizationService` / `TransactionOptimizer` preserved with unit tests; removed from normal UI for simplicity |
| **M6 — Payment Proofs** | Implemented | `JPG`/`JPEG`/`PNG`/`PDF` up to 5 MB; magic-byte + MIME + extension validation; external storage outside `webapps/`; inline image preview, replace/remove before submit, versioned history, payer/payee-only streaming |
| **M7 — Monthly Budgets** | Implemented | Admin-managed monthly limits, spending breakdown across 9 categories, 6-month trend using responsive inline SVG charts, crossing-event alert guard |
| **M8 — Notifications** | Implemented | In-app notifications, unread badge counter, mark one/all read |
| **M9 — History & Adjustments** | Implemented | Post-verification linked adjustments, paginated filterable audit trail, read-only historical access up to `left_at` for removed/left members |

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | HTML5, CSS3 (CSS custom properties with Light/Dark mode), vanilla ES6+ JavaScript, inline SVG charts |
| **Backend** | Java 17 LTS, Jakarta Servlet API 6.0, JDBC |
| **Database** | MySQL 8 (`splitsphere`, 14 tables including `user_preferences`) |
| **Supporting Libraries** | HikariCP 5.1, jBCrypt 0.4, Gson 2.11, SLF4J, JUnit 5.10 |
| **Build & Server** | Apache Maven 3.9.x, Apache Tomcat 10.1.x |

---

## Setup & Deployment Instructions

### 1. Database Setup (MySQL 8)
Run in MySQL Workbench or MySQL CLI:
```sql
SOURCE database/01_schema.sql;
SOURCE database/02_indexes.sql;
```
If upgrading an existing v2.0 database, run:
```sql
SOURCE database/03_migrations.sql;
```
Confirm the `splitsphere` database contains 14 tables (`users`, `households`, `household_members`, `household_invitations`, `fairness_criteria`, `expenses`, `expense_splits`, `settlements`, `settlement_allocations`, `payment_proofs`, `monthly_budgets`, `notifications`, `activity_logs`, `user_preferences`).

### 2. External Configuration (Do NOT put secrets inside the WAR)
Copy `backend/src/main/resources/application.properties.example` to an **external** location:
```powershell
Copy-Item backend\src\main\resources\application.properties.example "$env:CATALINA_HOME\conf\splitsphere.properties"
```
Edit `splitsphere.properties` with your local MySQL username/password and an **external** `proof.storage.dir` outside Tomcat's `webapps/` folder (for example, `C:/splitsphere-data/proofs`).

Supported configuration sources (loaded in priority order, with env var overrides):
1. JVM system property: `-Dsplitsphere.config=C:/path/to/splitsphere.properties`
2. Environment variable: `SPLITSPHERE_CONFIG`
3. Tomcat config file: `%CATALINA_HOME%\conf\splitsphere.properties`
4. Individual environment variables: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `PROOF_STORAGE_DIR`, `CORS_ALLOWED_ORIGINS`

Maven explicitly excludes `application.properties` from `target/classes` and `splitsphere.war` so local credentials are never packaged into the WAR.

### 3. Run Tests & Build WAR
Always build the WAR with Maven (never rename a Windows ZIP to `.war`):
```powershell
cd backend
mvn clean package
```
Output: `backend/target/splitsphere.war`

### 4. Deploy to Apache Tomcat 10.1
1. Copy `backend\target\splitsphere.war` to `%CATALINA_HOME%\webapps\`.
2. Start Tomcat (`%CATALINA_HOME%\bin\startup.bat`).
3. Open `http://localhost:8080/splitsphere/`.

### 5. Local Live Server Frontend Development (Optional)
- `frontend/js/config.js` automatically routes API calls to `http://localhost:8080/splitsphere/api/v1` when opened from `localhost:5500` / `127.0.0.1:5500`.
- Add the dev origin to your **external** `splitsphere.properties`:
  ```properties
  cors.allowed.origins=http://localhost:5500,http://127.0.0.1:5500
  ```
- Leave `cors.allowed.origins` empty for same-origin Tomcat deployment.
- To preview offline without Tomcat/MySQL, temporarily set `USE_MOCK: true` in `frontend/js/config.js`.

---

## Security Highlights

- Passwords hashed with `jBCrypt` (salted, work factor 10) and validated server-side (8+ chars, letter + digit).
- Database credentials externalized outside the WAR; `application.properties` ignored by Git and excluded by Maven.
- Session rotation on login, `HttpOnly` + `SameSite=Lax` cookies.
- Allowlist-based CORS (disabled by default; never wildcard `*` with credentials).
- Payment proofs verified by extension, MIME type, **and magic bytes**, stored under UUID names outside `webapps/`, protected against path traversal, and restricted to payer & payee only.
- Removed/left household members retain read-only historical access strictly up to `left_at` and are blocked from all active/write endpoints.
