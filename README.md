# 📦 Smart Raktárkezelő Rendszer (Smart WMS)

[![Java](https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2%2B-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![JavaFX](https://img.shields.io/badge/JavaFX-17%2B-007396?style=flat-square&logo=java&logoColor=white)](https://openjfx.io/)
[![Database](https://img.shields.io/badge/Database-H2%20Local%20%7C%20MySQL%208%2B-blue?style=flat-square)](#-technol%C3%B3gi%C3%A1k)
[![Maven](https://img.shields.io/badge/Maven-3.9%2B-C71A36?style=flat-square&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg?style=flat-square)](LICENSE)

A **Smart Raktárkezelő Rendszer (Smart WMS)** egy vállalati szintű, elosztott architektúrájú raktárlogisztikai szoftver. A rendszer valós idejű készletnyilvántartást, intelligens polckapacitás-ellenőrzést, best-fit polcajánlást, FIFO/FEFO komissiózási logikát, kétfázisú készletfoglalást, valamint szerepkörökre szabott webes és asztali kezelőfelületeket biztosít — **egyetlen közös adatbázisra bekötve**, külső MySQL nélkül is azonnal indítható lokális H2 profillal.

---

## 🌟 Főbb Funkciók

- **🏢 Dinamikus Raktárhierarchia**: Raktárak, zónák (`NORMAL`, `CHILLED`, `HAZARDOUS`) és polcok (`RACK`, `GROUND`, több szint/`tierLevel`) teljes körű CRUD és inaktiválási kezelése valós idejű súly- és térfogatkorlátokkal.
- **📥 Áruátvétel és Bevételezés**: Bevételezés sarzsszám (*batch/lot*) és lejárati idő követéssel, `BigDecimal` pontosságú kapacitásvalidációval, `(polc, sarzs, szint)` összevonással és best-fit polcajánlással.
- **🔄 Raktári Mozgások, Feladatok és Selejtezés**:
  - Raktáron belüli áthelyezés (`receivedAt` megőrzésével, azonos polcon belüli szintcserével és kétirányú polcterhelés-frissítéssel).
  - Selejtezés kötelező indoklással és a lefoglalt készlet védelmével.
  - Konfigurálható **FIFO / FEFO** allokációs stratégiák, kiszállítási megbízások (DO), feladat-állapotgép (`PENDING → IN_PROGRESS → COMPLETED / CANCELLED`) és automatikus lejáratú kétfázisú készletfoglalás (*soft-reservation*, `@Scheduled` timeout).
- **🖥️ Kettős Kliens – Közös Élő Adatbázison**:
  - **Webes Adminisztrációs Portál**: Vezetők, adminisztrátorok és diszpécserek számára élő `LiveAdminViewFacade` mögötti dashboard, törzsadat-, leltár-, selejt-, audit-, felhasználókezelés és UTF-8 PDF / nyomtatható leltárív (Spring Boot + Thymeleaf + Bootstrap 5).
  - **Raktáros Asztali Terminál**: Fizikai munkát végzőknek optimalizált, gyorsbillentyű- (`F1–F12`, `ENTER`, `ESCAPE`) és vonalkód-központú asztali alkalmazás (JavaFX 17), amely alapértelmezetten az élő REST API-hoz csatlakozik JWT hitelesítéssel (opcionális offline demó kapcsolóval).
- **🛡️ Biztonság, Hibakezelés és Audit**:
  - **Spring Security 6 + állapotmentes JWT + metódusszintű `@PreAuthorize` RBAC** (`ADMIN`, `DISPATCHER`, `WORKER`), CSRF-védett Web Admin űrlap-bejelentkezés és POST kijelentkezés, OWASP-kompatibilis egységes 401 válasz.
  - Egységes **RFC 7807 `ProblemDetail`** hibaválaszok (`GlobalExceptionHandler`), optimista zárolás (`@Version`), `@EntityGraph`/DB-szintű lekérdezések (N+1 mentes) és Flyway adatbázis-migrációk (`V1–V5`, `V7–V8` + `V6` gazdag demó seed).
  - Teljes körű készletmozgási és adminisztrációs/biztonsági audit naplózás (`stock_movements`, `audit_events`) + aggregált riportok és OpenPDF export.

---

## 🏗️ Rendszerarchitektúra

A projekt monorepo felépítésű, többmodulos Maven projekt, amely szigorúan követi a rétegzett **MVC (Model-View-Controller)** tervezési mintát:

```mermaid
graph TD
    subgraph Kliensek
        WEB["🌐 Webes Admin Portál (Thymeleaf + Bootstrap 5 · LiveAdminViewFacade)"]
        FX["🖥️ Asztali Kliens (JavaFX 17 Terminál · HttpWmsTerminalApi)"]
    end

    subgraph Backend ["⚙️ Spring Boot 3.2.5 Backend"]
        SEC["🔐 Spring Security 6 (JWT + Form Login + @PreAuthorize RBAC)"]
        API["📡 REST Controller & Web Admin Controller"]
        SVC["🧠 Üzleti Logika (Kapacitás, FIFO/FEFO, Foglalás, Audit, PDF)"]
        REPO["💾 Spring Data JPA (@EntityGraph & Specification)"]
    end

    subgraph Perzisztencia ["🗄️ Adatbázis"]
        DB[("H2 fájlalapú (local, default) / MySQL 8+ (dev) / H2 mem (test) · Flyway V1–V8")]
    end

    subgraph Központi ["📁 Központi Shared & Core"]
        SHARED["📂 shared/ (Validációs konstansok, közös sémák)"]
        CORE["📦 warehouse-core (DTO-k, Enumok, Kivételek)"]
    end

    WEB -->|HTTP / SSR + Session| API
    FX -->|REST API + JWT Bearer| API
    API --> SEC
    SEC --> SVC
    SVC --> REPO
    REPO --> DB
    Backend -.->|Függőség| CORE
    FX -.->|Függőség| CORE
    CORE -.->|Függőség| SHARED
```

### Modulok felépítése:
* **`shared/`**: Keretrendszer-független központi modul (közös validációs konstansok és sémák).
* **`warehouse-core`**: Keretrendszer-független Java közös modul (DTO-k, enumok és üzleti kivételek, JaCoCo ≥ 80%).
* **`warehouse-backend`**: Központi Spring Boot 3 backend (REST API, Spring Security 6 + JWT + RBAC, üzleti logika, Flyway `V1–V5` + `V7–V8` + `V6` seed, JPA entitások/repository-k, audit & riportok, OpenPDF export, Thymeleaf élő admin felület).
* **`warehouse-javafx`**: Önálló JavaFX 17 asztali terminál alkalmazás a raktári dolgozók számára (bejelentkezés, bevételezés + polcajánlás, feladat-végrehajtás polckód-ellenőrzéssel, készletáthelyezés).

---

## 🛠️ Technológiák

| Terület | Technológia | Leírás |
| :--- | :--- | :--- |
| **Nyelv** | Java 17 LTS | Modern nyelvi elemek (`record`, pattern matching, switch expressions) |
| **Backend** | Spring Boot 3.2.5 | Spring Web MVC, Spring Security 6, JJWT 0.12.6, Spring Data JPA, Validation |
| **Adatbázis** | H2 & MySQL 8+ | `local` (alapértelmezett): fájlalapú H2 (`./data/smartwms.mv.db`, MySQL mód); `dev`: MySQL 8+; `test`: in-memory H2; `ddl-auto: validate` |
| **Migráció** | Flyway | Verziózott SQL séma (`V1–V5`, `V7–V8`: 13 tábla, `requires_expiry`, `ON DELETE RESTRICT` FK/CHECK megszorítások, indexek; `db/seed/V6`: gazdag demó adatok `local`/`dev` profilban) |
| **Web UI** | Thymeleaf 3 & Bootstrap 5 | Reszponzív szerveroldali adminisztrációs felület (`/admin`) + OpenPDF 1.3.39 |
| **Desktop UI** | OpenJFX (JavaFX) 17.0.6 | Asztali terminál FXML felületekkel és `HttpClient` alapú aszinkron REST klienssel |
| **Build & QA** | Apache Maven 3.9+ & JaCoCo | Multi-module wrapper (`mvnw`), kötelező ≥ 80% utasítás- és elágazás-lefedettség |
| **Tesztelés** | JUnit 5, Mockito & MockMvc | **404 automatizált teszt** (`warehouse-core`: 7, `warehouse-backend`: 328, `warehouse-javafx`: 69) |

---

## 🔌 Elérhető Főbb Végpontok

### REST API (`/api/v1`)
| Terület | Végpontok | Jogosultság |
| :--- | :--- | :--- |
| **Hitelesítés & Felhasználók** | `POST /api/v1/auth/login`, `GET/POST /api/v1/users` (`PageResponse`), `PUT /api/v1/users/{id}` | Publikus (`/login`), `ADMIN` (`/users`) |
| **Raktárak & Zónák** | `GET/POST /api/v1/{warehouses,zones}`, `GET/PUT /{id}`, `PATCH /{id}/deactivate` | `GET`: `ADMIN`/`DISPATCHER`, írás: `ADMIN` |
| **Polcok & Termékek** | `GET/POST /api/v1/{shelves,products}`, `GET /code/{code}`, `/sku/{sku}`, `/barcode/{barcode}`, `PUT`, `PATCH /deactivate` | `GET`: minden szerepkör, írás: `ADMIN` |
| **Készletkezelés** | `GET /api/v1/inventory`, `POST /inbound`, `GET /suggest-shelf`, `POST /transfer`, `POST /scrap` | `ADMIN`/`DISPATCHER`/`WORKER` (`/scrap`: `ADMIN`/`DISPATCHER`) |
| **Kiszállítási megbízások (DO)** | `GET/POST /api/v1/delivery-orders`, `GET /{id}`, `POST /{id}/cancel` | `ADMIN`/`DISPATCHER` (`GET /{id}`: `WORKER` is) |
| **Feladatkezelés** | `GET/POST /api/v1/tasks`, `GET /my-tasks`, `GET /{id}`, `POST /{id}/{accept,complete,cancel}` | `PROJEKT_TERV` 6.1 RBAC mátrix szerint |
| **Audit & Riportok** | `GET /api/v1/audit-log`, `/audit-log/events`, `GET /api/v1/reports/{inventory-summary,movement-history,inventory-pdf}` | `ADMIN`, `DISPATCHER` |

### Web Admin Portál (`/admin/**`)
- `GET /login`, `POST /logout` – Spring Security űrlap-bejelentkezés és CSRF-védett kijelentkezés.
- `GET /admin`, `GET /admin/dashboard` – Vezetői dashboard (kihasználtság, zónaterhelés, kritikus készlet-, lejárati és alacsony-készlet riasztások).
- `GET/POST /admin/products` – Terméktörzs katalógus, keresés, magyar zónaszűrés (`ADMIN` + `DISPATCHER`), létrehozás/szerkesztés (`ADMIN`).
- `GET/POST /admin/warehouses` – Raktár–zóna–polc hierarchia, telítettségi sávok (`<70%`, `70–90%`, `>90%`) (`ADMIN` + `DISPATCHER`), űrlapok és aktiválás/inaktiválás (`ADMIN`).
- `GET/POST /admin/inventory`, `/admin/inventory/new`, `/admin/scrap` – Élő leltár, bevételezés polcajánlással, lejárt tételek és selejtezés.
- `GET /admin/audit`, `GET/POST /admin/users`, `GET /admin/reports/{inventory-pdf,print-sheet}` – Szűrhető audit napló, felhasználókezelés (`ADMIN`), UTF-8 PDF és nyomtatható leltárív.

---

## 🚀 Telepítés és Futtatás (Külső DB nélkül azonnal működik!)

### Előfeltételek
- **Java Development Kit (JDK)**: OpenJDK 17 vagy újabb (`JAVA_HOME` JDK 17-re állítva)
- **Apache Maven**: nem kötelező – a repóban lévő Maven Wrapper (`mvnw` / `mvnw.cmd`) automatikusan használható
- **MySQL 8+**: csak opcionális, ha a `dev` profillal szeretnéd futtatni; az alapértelmezett **`local`** profil külső adatbázis nélkül, beágyazott fájlalapú H2-vel (`./data/smartwms.mv.db`) indul és automatikusan betölti a `V1–V8` (köztük `V6` seed) adatokat!

### 1. Projekt fordítása, tesztelése és JaCoCo ellenőrzés
```powershell
.\mvnw.cmd clean verify      # Windows (PowerShell)
./mvnw clean verify          # Linux / macOS
```
*Lefedettségi riportok: `warehouse-core/target/site/jacoco/index.html`, `warehouse-backend/target/site/jacoco/index.html`, `warehouse-javafx/target/site/jacoco/index.html`.*

### 2. Backend és Web Admin Portál indítása (Alapértelmezett `local` H2 profil)
```powershell
.\mvnw.cmd -pl warehouse-backend spring-boot:run
```
*(vagy előre lefordított JAR-ból JDK 17-tel: `& "$env:JAVA_HOME\bin\java.exe" -jar warehouse-backend\target\warehouse-backend-1.0-SNAPSHOT.jar`)*

- **Web Admin Portál URL:** `http://localhost:8080/login` (sikeres belépés után automatikusan `/admin/dashboard`)
- **Adatbázis fájl helye:** `./data/smartwms.mv.db` (újraindítások között megőrzi az adatokat; a `data/` mappa törlésével bármikor alaphelyzetbe állítható a `V6` seedre)
- **MySQL (`dev` profil) használata esetén:**
  ```powershell
  .\mvnw.cmd -pl warehouse-backend spring-boot:run "-Dspring-boot.run.profiles=dev"
  ```

### 3. JavaFX Raktáros Terminál indítása (Élő módban a lokális backendhez kötve)
Egy második terminálablakban (miközben a backend fut a `http://localhost:8080` címen):
```powershell
.\mvnw.cmd -pl warehouse-javafx javafx:run
```
- Alapértelmezetten **élő módban** indul (`WMS_BACKEND_URL` alapérték: `http://localhost:8080`).
- **Gyorsbillentyűk belépés után:** `F2` Bevételezés (`F8` vonalkód szimuláció: `5991000000011`), `F3` Saját feladatok (a `worker` fióknak 3 aktív feladata van), `F4` Áthelyezés (`F8`: `S-NORM-01` → `S-NORM-02`), `F12` Kijelentkezés.
- A belépő képernyőn a „Demó mód” jelölőnégyzettel bármikor átváltható offline mock módra (`worker / worker123`).

### 4. Előre feltöltött (Seed) Felhasználói Fiókok (`V6__seed_demo_data.sql`)

| Felhasználónév | Jelszó | Teljes név | Szerepkör | Státusz | Ajánlott felület |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `admin` | `Admin123!` | Rendszer Adminisztrátor | `ADMIN` | Aktív | Web Admin + JavaFX |
| `varga.eszter` | `Admin123!` | Varga Eszter | `ADMIN` | Aktív | Web Admin + JavaFX |
| `dispatcher` | `Dispatcher123!` | Központi Diszpécser | `DISPATCHER` | Aktív | Web Admin + REST API |
| `nagy.petra` | `Dispatcher123!` | Nagy Petra | `DISPATCHER` | Aktív | Web Admin + REST API |
| `worker` | `Worker123!` | Raktári Operátor | `WORKER` | Aktív | JavaFX Terminál (3 aktív feladat!) |
| `toth.bence` | `Worker123!` | Tóth Bence | `WORKER` | Aktív | JavaFX Terminál (1 áthelyezési feladat) |
| `kiss.laszlo` | `Worker123!` | Kiss László | `WORKER` | Aktív | JavaFX Terminál |
| `inaktiv.user` | `Worker123!` | Horváth Márton (Inaktív) | `WORKER` | **Inaktív** | Tiltott belépés (401) demonstrálására |

### Backend konfiguráció (`application.yml`, `application-local.yml`, `application-dev.yml`)

| Kulcs / Környezeti változó | Alapérték | Leírás |
| :--- | :--- | :--- |
| `spring.profiles.default` | `local` | Alapértelmezett profil: fájlalapú H2 (`./data/smartwms.mv.db`) + `V1–V8` (`V6` seed) |
| `wms.picking.strategy` | `FEFO` | Kiadási stratégia: `FIFO` vagy `FEFO` |
| `wms.reservation.timeout-minutes` | `30` | Soft-reservation lejárati ideje percben |
| `wms.timezone` | `Europe/Budapest` | Rendszeridőzóna (`ClockConfig`) |
| `JWT_SECRET` | profilfüggő (`local`/`dev`) | HMAC-SHA256 aláírókulcs (éles `prod` profilban kötelező környezeti változó) |
| `WMS_BACKEND_URL` | `http://localhost:8080` | JavaFX terminál cél backend URL-je |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `3306` / `smartwms` | MySQL kapcsolat (`dev` profil; felülírható `SPRING_DATASOURCE_URL`-lel) |

---

## 🗺️ Útiterv (Roadmap) *(Frissítve: 2026-12-11)*

| Funkció | Állapot (Backend) | Állapot (Frontend) | Prioritás |
| :--- | :--- | :--- | :--- |
| **Rendszertervezés & Specifikáció** | ☑️ Kész | ☑️ Kész | Magas |
| **Multi-module Maven Architektúra** | ☑️ Kész (`shared`, `core`, `backend`, `javafx`) | ☑️ Kész | Magas |
| **Egységes hibakezelés (RFC 7807 ProblemDetail)** | ☑️ Kész (400/401/403/404/405/409/500 + OWASP auth + optimistic lock) | ☑️ Kész (JavaFX `ProblemDetailParser` + Web flash/űrlap hibák) | Magas |
| **Adatbázis Séma & Migrációk (Flyway)** | ☑️ Kész (`V1–V5`, `V7–V8` + gazdag `V6` seed, `local` H2 + `dev` MySQL) | — | Magas |
| **Felhasználókezelés & Hitelesítés (JWT / RBAC)** | ☑️ Kész (C5–C7 + F11 `@PreAuthorize`, `AuthenticatedUserProvider`, RBAC tesztek) | ☑️ Kész (Web `/login` + CSRF POST `/logout` + `/admin/users`; JavaFX JWT login) | Magas |
| **Törzsadat-kezelés (Raktárak, Zónák, Polcok)** | ☑️ Kész (CRUD, inaktiválás, lapozás, kódkeresés, audit, N+1 optimalizálás) | ☑️ Kész (Web `/admin/warehouses` élő hierarchia, telítettség, CRUD) | Magas |
| **Terméktörzs & Vonalkódkezelés** | ☑️ Kész (CRUD, SKU/vonalkód/név keresés, lapozás, audit) | ☑️ Kész (Web `/admin/products` élő CRUD + JavaFX vonalkód-keresés) | Magas |
| **Polckapacitás Ellenőrzés (Súly / Térfogat)** | ☑️ Kész (`BigDecimal`, kettős korlát, rollback) | ☑️ Kész (JavaFX 409 kapacitás/zóna hiba + Web telítettségi sávok & validáció) | Magas |
| **Áruátvétel & Bevételezés (Inbound)** | ☑️ Kész (`POST /inbound`, `GET /inventory`, sarzs merge, audit) | ☑️ Kész (JavaFX FX4 + Web `/admin/inventory` & `/new` élő DB-n) | Magas |
| **Intelligens Polchely Ajánlás** | ☑️ Kész (best-fit + `GET /suggest-shelf` + `@EntityGraph`) | ☑️ Kész (JavaFX FX4 + Web `/admin/inventory/new` best-fit panel) | Közepes |
| **Készletmozgatás & Áthelyezés (Transfer)** | ☑️ Kész (`POST /transfer`, `receivedAt` megőrzés, szintcsere, foglalás-átkötés) | ☑️ Kész (JavaFX FX6 képernyő + élő frissítés + kliensoldali validáció) | Magas |
| **Komissiózás (FIFO / FEFO Kigyűjtés)** | ☑️ Kész (FIFO/FEFO + `tierLevel` + DO & Task API) | ☑️ Kész (JavaFX FX5 feladat-végrehajtás élő `my-tasks` adatokkal) | Magas |
| **Feladat Életciklus Állapotgép** | ☑️ Kész (`TaskStateMachine`, `/tasks`, `/my-tasks`, `/accept`, `/complete`, `/cancel`) | ☑️ Kész (JavaFX FX5 `ShelfScanVerifier` polckód-ellenőrzéssel) | Magas |
| **Kétfázisú Készletfoglalás (Soft-Reservation)** | ☑️ Kész (`reserve`/`release`/`consume`, `@Version`, `@Scheduled` timeout) | ☑️ Kész (élő seedelt aktív foglalásokkal demonstrálható) | Magas |
| **Selejtezési Folyamat (Scrap Management)** | ☑️ Kész (`POST /scrap`, foglalt tiltása, kötelező indok, audit) | ☑️ Kész (Web `/admin/scrap` élő lejárt tételekkel és előzményekkel) | Közepes |
| **Audit Naplózás & Mozgástörténet** | ☑️ Kész (`AuditService`, `stock_movements` + `audit_events`, DB-szintű szűrés) | ☑️ Kész (Web `/admin/audit` élő szűrhető mozgásnapló) | Közepes |
| **Leltározás & PDF Riport Export** | ☑️ Kész (`/inventory-summary`, `/movement-history`, `/inventory-pdf` RBAC-kal) | ☑️ Kész (Web UTF-8 PDF export `ő`/`ű` támogatással + nyomtatható ív) | Alacsony |
| **Vonalkód-olvasó & Gyorsbillentyűk** | — | ☑️ Kész (JavaFX FX0–FX6: `BarcodeScannerBuffer`, `ShortcutRouter`, `ShelfScanVerifier`) | Alacsony |
| **Automatizált Tesztelés (JaCoCo ≥ 80%)** | ☑️ Aktív – **335 teszt** (`core`: 7, `backend`: 328, JaCoCo ≥ 80%) | ☑️ Aktív – **69 JavaFX teszt** + Web MockMvc/RBAC & élő E2E füstteszt (összesen **404 teszt**) | Magas |
| **Külső ERP / Csomagküldő Integráció** | ❔ Ötlet | ❔ Ötlet | Alacsony |

---

## 📄 Licenc

Ez a projekt az **MIT Licenc** feltételei szerint használható és módosítható. Részletek a [LICENSE](LICENSE) fájlban.
