# SplitSphere

**A Peer Expense Splitting and Transaction Optimization System**  
Team **CodeSync (Group 31)** • FY MCA (2026–2028) • MES IMCC, Pune

> **Current Stage:** Phase 0 — Setup & Freeze (Scaffold Only; Modules M1–M9 Not Implemented Yet)

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | HTML5, CSS3 (Responsive Media Queries), JavaScript (ES6+), Chart.js |
| **Backend** | Java 17 LTS, Jakarta Servlet API 6.0, JDBC |
| **Database** | MySQL 8 (`splitsphere`) |
| **Supporting Libraries** | HikariCP, jBCrypt, Gson, JUnit 5 |
| **Build & Server** | Apache Maven 3.9.x, Apache Tomcat 10.1.x (Same-Origin WAR) |
| **Version Control** | Git & GitHub |

---

## Project Structure

- `docs/` — Frozen API contract (`api-contract.md`) and 13-table database dictionary (`database-dictionary.md`).
- `database/` — MySQL 8 schema (`01_schema.sql`) and indexes (`02_indexes.sql`).
- `frontend/` — Standalone HTML5/CSS3/JS workspace (bundled into the root of `splitsphere.war` by Maven during build).
- `backend/` — Java 17 Maven WAR project targeting Apache Tomcat 10.1 / Jakarta Servlet 6.0.

---

## Local Setup Prerequisites

1. **JDK 17 LTS** (set `JAVA_HOME` and add `%JAVA_HOME%\bin` to `PATH`).
2. **Apache Maven 3.9.x** (set `MAVEN_HOME` and add `%MAVEN_HOME%\bin` to `PATH`).
3. **Apache Tomcat 10.1.x** (set `CATALINA_HOME`).
4. **MySQL Server 8.0** running locally.

### 1. Prepare Database
Execute in MySQL Workbench or MySQL CLI:
```sql
SOURCE database/01_schema.sql;
SOURCE database/02_indexes.sql;
```
Confirm the `splitsphere` database contains 13 tables.

### 2. Configure Backend Properties
Copy `backend/src/main/resources/application.properties.example` to `backend/src/main/resources/application.properties` and set your local MySQL credentials and an **external** `proof.storage.dir` outside Tomcat's `webapps/` folder.  
(`application.properties` is ignored by Git.)

### 3. Build & Deploy Same-Origin WAR
```powershell
cd backend
mvn clean package
```
Copy `backend/target/splitsphere.war` to `%CATALINA_HOME%\webapps\`, start Tomcat 10.1 (`startup.bat`), and open:
- `http://localhost:8080/splitsphere/`

### 4. Independent Frontend Preview (Without Tomcat)
During UI development, open `frontend/index.html` in a browser (with `USE_MOCK: true` in `frontend/js/config.js`). No backend server or CORS setup is required for mock mode.

---

## Team Ownership

- **Developer 1 (Frontend):** `frontend/`
- **Developer 2 (Backend & Database):** `backend/`, `database/`
- **Shared Contract:** `docs/api-contract.md`
