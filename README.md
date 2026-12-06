# 📦 Smart Raktárkezelő Rendszer (Smart WMS)

[![Java](https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2%2B-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![JavaFX](https://img.shields.io/badge/JavaFX-21-007396?style=flat-square&logo=java&logoColor=white)](https://openjfx.io/)
[![Database](https://img.shields.io/badge/Database-MySQL%208%2B%20%7C%20H2-blue?style=flat-square)](#-technol%C3%B3gi%C3%A1k)
[![Maven](https://img.shields.io/badge/Maven-3.9%2B-C71A36?style=flat-square&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg?style=flat-square)](LICENSE)

A **Smart Raktárkezelő Rendszer (Smart WMS)** egy vállalati szintű, elosztott architektúrájú raktárlogisztikai szoftver. A rendszer valós idejű készletnyilvántartást, intelligens polckapacitás-ellenőrzést, best-fit polcajánlást, FIFO/FEFO komissiózási logikát, kétfázisú készletfoglalást, teljes körű feladat-életciklust és audit naplózást, valamint szerepkörökre szabott webes és asztali kezelőfelületeket biztosít.

---

## 🌟 Főbb Funkciók

- **🏢 Dinamikus Raktárhierarchia**: Raktárak, zónák (`NORMAL`, `CHILLED`, `HAZARDOUS`) és polcok (`RACK`, `GROUND`, több szint/`tierLevel`) teljes körű CRUD és inaktiválási kezelése valós idejű súly- és térfogatkorlátokkal.
- **📥 Áruátvétel és Bevételezés**: Bevételezés sarzsszám (*batch/lot*) és lejárati idő követéssel, `BigDecimal` pontosságú kapacitásvalidációval, `(polc, sarzs, szint)` összevonással és best-fit polcajánlással.
- **🔄 Raktári Mozgások, Komissiózás és Selejtezés**:
  - Raktáron belüli áthelyezés (`receivedAt` megőrzésével, azonos polcon belüli szintcserével, kétirányú polcterhelés-frissítéssel és nyitott komissiózó feladatsorok újrakötésével).
  - Kiadási bizonylatok (*Delivery Orders*), konfigurálható **FIFO / FEFO** allokációs stratégiák, feladat-állapotgép (`OPEN` → `IN_PROGRESS` → `COMPLETED` / `CANCELLED`) és kétfázisú készletfoglalás (*soft-reservation*: foglalás, felszabadítás, lezáráskori elkönyvelés, ütemezett lejárat-felszabadítás).
  - Selejtezés kötelező indoklással és a lefoglalt készlet védelmével.
- **🖥️ Kettős Kliens Megközelítés**:
  - **Webes Adminisztrációs Portál**: Vezetői dashboard (kihasználtság, zónaterhelés, kritikus készlet riasztások) és terméktörzs-kezelés (listázás, keresés, zónaszűrés, létrehozás/szerkesztés) Spring Boot + Thymeleaf + Bootstrap 5 alapon.
  - **Raktáros Asztali Terminál**: Ipari stílusú JavaFX 21 alkalmazás (`terminal.css`) bejelentkezéssel (demó és élő HTTP mód), bevételezési és feladat-végrehajtási képernyőkkel, vonalkód-szkenner pufferrel, polc-vonalkód ellenőrzéssel (`ShelfScanVerifier`) és `F1–F12` gyorsbillentyű-útválasztóval.
- **🛡️ Hibakezelés, Audit, Riportok és Biztonság**:
  - Egységes **RFC 7807 `ProblemDetail`** hibaválaszok (`GlobalExceptionHandler`: 400/404/405/409/500), optimista zárolás (`@Version`) és Flyway adatbázis-migrációk (`V1–V5` séma + `V6` `dev` demó seed).
  - Teljes körű készletmozgási és adminisztratív audit naplózás (`stock_movements`, `audit_events`), valamint készlet-összesítő és mozgástörténeti riport végpontok.
  - Felhasználói entitás, `BCrypt` jelszókódolás, `CustomUserDetailsService` és demó felhasználók (`ADMIN`, `DISPATCHER`, `WORKER`) elkészültek; a teljes Spring Security 6 HTTP filter lánc + JWT/RBAC végpontok integrálása folyamatban.

---

## 🏗️ Rendszerarchitektúra

A projekt monorepo felépítésű, többmodulos Maven projekt, amely szigorúan követi a rétegzett **MVC (Model-View-Controller)** tervezési mintát:

```mermaid
graph TD
    subgraph Kliensek
        WEB["🌐 Webes Admin Portál (Thymeleaf + Bootstrap 5)"]
        FX["🖥️ Asztali Kliens (JavaFX 21 Terminál)"]
    end

    subgraph Backend ["⚙️ Spring Boot Backend"]
        SEC["🔐 Biztonság (UserDetails / BCrypt · JWT/RBAC tervezve)"]
        API["📡 REST Controller & Web Controller"]
        SVC["🧠 Üzleti Logika (Kapacitás, FIFO/FEFO, Foglalás, Feladatok, Audit)"]
        REPO["💾 Spring Data JPA Adatelérés"]
    end

    subgraph Perzisztencia ["🗄️ Adatbázis"]
        DB[("MySQL 8+ (dev) / H2 MySQL-mód (test) · Flyway V1–V5 + V6 seed")]
    end

    subgraph Központi ["📁 Központi Shared & Core"]
        SHARED["📂 shared/ (Validációs konstansok, közös sémák)"]
        CORE["📦 warehouse-core (DTO-k, Enumok, Kivételek)"]
    end

    WEB -->|HTTP / SSR| API
    FX -->|REST API / Demó Mock| API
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
* **`warehouse-core`**: Keretrendszer-független Java közös modul (DTO-k, enumok és üzleti kivételek).
* **`warehouse-backend`**: Központi Spring Boot 3 backend (REST API, üzleti logika, Flyway `V1–V5` séma + `V6` dev seed, JPA entitások/repository-k, ütemezett foglalás-felszabadítás, audit/riport szolgáltatások, Thymeleaf admin felület).
* **`warehouse-javafx`**: Önálló JavaFX 21 asztali terminál alkalmazás a raktári dolgozók számára (terminál-héj, bejelentkezés, bevételezés, feladat-végrehajtás, aszinkron HTTP és demó mock API kliens, vonalkód-puffer és gyorsbillentyű-router).

---

## 🛠️ Technológiák

| Terület | Technológia | Leírás |
| :--- | :--- | :--- |
| **Nyelv** | Java 17 LTS | Modern nyelvi elemek (`record`, pattern matching, switch expressions) |
| **Backend** | Spring Boot 3.2.5 | Spring Web MVC, Spring Data JPA, Validation, Scheduling, Spring Security Core (`BCrypt`) |
| **Adatbázis** | MySQL 8+ & H2 | `dev` profilban MySQL 8+, `test` profilban in-memory H2 (MySQL mód), Hibernate `ddl-auto: validate` |
| **Migráció** | Flyway | Verziózott SQL séma (`V1–V5`: 13 tábla, FK/CHECK megszorítások, indexek) + `V6` dev demó seed |
| **Web UI** | Thymeleaf 3 & Bootstrap 5 | Reszponzív szerveroldali adminisztrációs felület (`/admin`, `/admin/products`) |
| **Desktop UI** | OpenJFX (JavaFX) 21.0.6 & Jackson | Asztali terminál FXML felületekkel, ipari CSS-sel és aszinkron `HttpClient` REST klienssel |
| **Build & QA** | Apache Maven 3.9+ & JaCoCo | Multi-module wrapper (`mvnw`), kötelező ≥ 80% utasítás- és elágazás-lefedettségi küszöb |

---

## 🔌 Elérhető Főbb Végpontok

### REST API (`/api/v1`)
| Terület | Végpontok |
| :--- | :--- |
| **Raktárak** | `GET/POST /api/v1/warehouses`, `GET/PUT /api/v1/warehouses/{id}`, `PATCH /api/v1/warehouses/{id}/deactivate` |
| **Zónák** | `GET/POST /api/v1/zones`, `GET/PUT /api/v1/zones/{id}`, `PATCH /api/v1/zones/{id}/deactivate` |
| **Polcok** | `GET/POST /api/v1/shelves`, `GET/PUT /api/v1/shelves/{id}`, `GET /api/v1/shelves/code/{code}`, `PATCH /api/v1/shelves/{id}/deactivate` |
| **Termékek** | `GET/POST /api/v1/products`, `GET/PUT /api/v1/products/{id}`, `GET /api/v1/products/sku/{sku}`, `GET /api/v1/products/barcode/{barcode}`, `PATCH /api/v1/products/{id}/deactivate` |
| **Készletkezelés** | `GET /api/v1/inventory`, `POST /api/v1/inventory/inbound`, `GET /api/v1/inventory/suggest-shelf`, `POST /api/v1/inventory/transfer`, `POST /api/v1/inventory/scrap` |
| **Kiadási bizonylatok** | `GET/POST /api/v1/delivery-orders`, `GET /api/v1/delivery-orders/{id}`, `POST /api/v1/delivery-orders/{id}/cancel` |
| **Feladatok** | `GET/POST /api/v1/tasks`, `GET /api/v1/tasks/my-tasks`, `GET /api/v1/tasks/{id}`, `POST /api/v1/tasks/{id}/accept`, `POST /api/v1/tasks/{id}/complete`, `POST /api/v1/tasks/{id}/cancel` |
| **Audit napló** | `GET /api/v1/audit-log` (készletmozgások), `GET /api/v1/audit-log/events` (adminisztratív események) |
| **Riportok** | `GET /api/v1/reports/inventory-summary`, `GET /api/v1/reports/movement-history` |

### Web Admin Portál
- `GET /admin`, `GET /admin/dashboard` – Vezetői dashboard (kihasználtság, zónaterhelés, kritikus készlet riasztások).
- `GET /admin/products`, `GET /admin/products/new`, `POST /admin/products`, `GET /admin/products/{id}/edit`, `POST /admin/products/{id}` – Terméktörzs katalógus (keresés, zónatípus-szűrés, létrehozás és szerkesztés).

---

## 🚀 Telepítés és Futtatás

### Előfeltételek
- **Java Development Kit (JDK)**: OpenJDK 17 vagy újabb
- **Apache Maven**: nem kötelező – a repóban lévő Maven Wrapper (`mvnw` / `mvnw.cmd`) automatikusan letölti a megfelelő verziót
- **MySQL 8+**: a `dev` profil futtatásához (`smartwms` adatbázis)
- **Git**

> **Windows megjegyzés:** ha a `PATH`-on régebbi Java (pl. 8) van, állítsd a `JAVA_HOME`-ot JDK 17-re, a wrapper azt használja.

### 1. Repository klónozása
```bash
git clone https://github.com/DominikNagy02/Selejt-Management.git
cd Selejt-Management
```

### 2. Projekt fordítása
Fordítás tesztek futtatása nélkül:
```bash
./mvnw -DskipTests compile      # Linux / macOS
.\mvnw.cmd -DskipTests compile  # Windows
```

Teljes multi-module ellenőrzés (`verify`, JaCoCo ≥ 80% küszöbbel):
```bash
./mvnw verify          # Linux / macOS
.\mvnw.cmd verify      # Windows
```

### 3. Backend és Web Portál indítása (`dev` profil – MySQL)
```bash
./mvnw -pl warehouse-backend spring-boot:run
```
*A webes adminisztrációs felület elérhető: `http://localhost:8080/admin`*

> **`dev` demó fiókok (`V6__seed_demo_data.sql`):**
> `admin` / `Admin123!` (`ADMIN`) · `dispatcher` / `Dispatcher123!` (`DISPATCHER`) · `worker` / `Worker123!` (`WORKER`)

### 4. JavaFX asztali kliens indítása
```bash
./mvnw -pl warehouse-javafx javafx:run
```
*Alapértelmezetten beépített demó módban (`MockWmsTerminalApi`) indul; a belépő képernyőn átkapcsolható élő HTTP módra (`WMS_BACKEND_URL`, alapérték: `http://localhost:8080`).*

### Konfiguráció (`application.yml`, `application-dev.yml` & JavaFX)

| Kulcs / Környezeti változó | Alapérték | Leírás |
| :--- | :--- | :--- |
| `wms.picking.strategy` | `FEFO` | Kiadási stratégia: `FIFO` vagy `FEFO` |
| `wms.reservation.timeout-minutes` | `30` | Soft-reservation lejárati ideje percben (pozitív egész) |
| `wms.reservation.cleanup-interval-ms` | `60000` | Lejárt készletfoglalások automatikus felszabadítási időköze (ms) |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `3306` / `smartwms` | MySQL kapcsolat (`dev` profil; felülírható `SPRING_DATASOURCE_URL`-lel) |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / `root` | MySQL hitelesítő adatok (`dev` profil; `SPRING_DATASOURCE_*` is támogatott) |
| `WMS_BACKEND_URL` | `http://localhost:8080` | A JavaFX terminál backend alap URL-je élő HTTP módban |

---

## 🗺️ Útiterv (Roadmap)

| Funkció | Állapot (Backend) | Állapot (Frontend) | Prioritás |
| :--- | :--- | :--- | :--- |
| **Rendszertervezés & Specifikáció** | ☑️ Kész | ☑️ Kész | Magas |
| **Multi-module Maven Architektúra** | ☑️ Kész (`shared`, `core`, `backend`, `javafx`) | ☑️ Kész | Magas |
| **Egységes hibakezelés (RFC 7807 ProblemDetail)** | ☑️ Kész (400/404/405/409/500 + paramétervalidáció) | ☑️ Kész (JavaFX `ProblemDetailParser`) | Magas |
| **Adatbázis Séma & Migrációk (Flyway)** | ☑️ Kész (`V1–V5`, 13 tábla + `V6` dev seed, JPA entitások & repository-k) | — | Magas |
| **Felhasználókezelés & Hitelesítés (JWT / RBAC)** | 🚧 `UserEntity`, `BCrypt`, `CustomUserDetailsService` & seed kész; JWT/RBAC filter és Auth API hátra | 🚧 JavaFX login + session (demó/HTTP) kész; Web login hátra | Magas |
| **Törzsadat-kezelés (Raktárak, Zónák, Polcok)** | ☑️ Kész (CRUD, inaktiválás, lapozás, kódkeresés) | 🚧 Web admin layout & dashboard kész | Magas |
| **Terméktörzs & Vonalkódkezelés** | ☑️ Kész (CRUD, SKU/vonalkód/név keresés, lapozás) | ☑️ Kész (Web `/admin/products` + JavaFX vonalkód-keresés) | Magas |
| **Polckapacitás Ellenőrzés (Súly / Térfogat)** | ☑️ Kész (`BigDecimal`, kettős korlát, rollback) | ☑️ Integrálva (JavaFX bevételezés + `ProblemDetail` visszajelzés) | Magas |
| **Áruátvétel & Bevételezés (Inbound)** | ☑️ Kész (`POST /inbound`, `GET /inventory`, sarzs merge) | ☑️ Kész (JavaFX bevételezési képernyő) | Magas |
| **Intelligens Polchely Ajánlás** | ☑️ Kész (best-fit + `GET /suggest-shelf`) | ☑️ Kész (JavaFX bevételezési nézetbe integrálva) | Közepes |
| **Készletmozgatás & Áthelyezés (Transfer)** | ☑️ Kész (`POST /transfer`, `receivedAt` megőrzés, szintcsere, feladatsor újrakötés) | 📅 Tervezve (JavaFX képernyő) | Magas |
| **Kiadási Bizonylatok & Komissiózás (FIFO / FEFO)** | ☑️ Kész (`/api/v1/delivery-orders`, FIFO/FEFO allokáció, `tierLevel`) | ☑️ Kész (JavaFX komissiózási feladat-végrehajtás) | Magas |
| **Feladat Életciklus Állapotgép** | ☑️ Kész (`/api/v1/tasks`, `accept`/`complete`/`cancel`, rollback) | ☑️ Kész (JavaFX feladatlista, elfogadás, polc-ellenőrzés, lezárás) | Magas |
| **Kétfázisú Készletfoglalás (Soft-Reservation)** | ☑️ Kész (`reserve`/`release`/`consume`, optimista zárolás, ütemezett timeout) | ☑️ Háttérben integrálva (feladat-végrehajtás) | Magas |
| **Selejtezési Folyamat (Scrap Management)** | ☑️ Kész (`POST /scrap`, foglalt tiltása, kötelező indok) | 📅 Tervezve (Web) | Közepes |
| **Audit Naplózás & Mozgástörténet / Riportok** | ☑️ Kész (`stock_movements`, `audit_events`, `/api/v1/audit-log`, `/api/v1/reports`) | 📅 Tervezve (Web) | Közepes |
| **Leltározás & PDF Riport Export** | 📅 Tervezve | 📅 Tervezve (Web) | Alacsony |
| **Vonalkód-olvasó & Gyorsbillentyűk** | — | ☑️ Kész (JavaFX szkenner puffer, `ShelfScanVerifier`, `F1–F12` router) | Alacsony |
| **Külső ERP / Csomagküldő Integráció** | ❔ Ötlet | ❔ Ötlet | Alacsony |

---

## 📄 Licenc

Ez a projekt az **MIT Licenc** feltételei szerint használható és módosítható. Részletek a [LICENSE](LICENSE) fájlban.
