# 📦 Smart Raktárkezelő Rendszer (Smart WMS)

[![Java](https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2%2B-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![JavaFX](https://img.shields.io/badge/JavaFX-17%2B-007396?style=flat-square&logo=java&logoColor=white)](https://openjfx.io/)
[![Database](https://img.shields.io/badge/Database-MySQL%208%2B%20%7C%20H2-blue?style=flat-square)](#-technol%C3%B3gi%C3%A1k)
[![Maven](https://img.shields.io/badge/Maven-3.9%2B-C71A36?style=flat-square&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg?style=flat-square)](LICENSE)

A **Smart Raktárkezelő Rendszer (Smart WMS)** egy vállalati szintű, elosztott architektúrájú raktárlogisztikai szoftver. A rendszer valós idejű készletnyilvántartást, intelligens polckapacitás-ellenőrzést, best-fit polcajánlást, FIFO/FEFO komissiózási logikát, kétfázisú készletfoglalást, valamint szerepkörökre szabott webes és asztali kezelőfelületeket biztosít.

---

## 🌟 Főbb Funkciók

- **🏢 Dinamikus Raktárhierarchia**: Raktárak, zónák (`NORMAL`, `CHILLED`, `HAZARDOUS`) és polcok (`RACK`, `GROUND`, több szint/`tierLevel`) teljes körű CRUD és inaktiválási kezelése valós idejű súly- és térfogatkorlátokkal.
- **📥 Áruátvétel és Bevételezés**: Bevételezés sarzsszám (*batch/lot*) és lejárati idő követéssel, `BigDecimal` pontosságú kapacitásvalidációval, `(polc, sarzs, szint)` összevonással és best-fit polcajánlással.
- **🔄 Raktári Mozgások, Feladatok és Selejtezés**:
  - Raktáron belüli áthelyezés (`receivedAt` megőrzésével, azonos polcon belüli szintcserével és kétirányú polcterhelés-frissítéssel).
  - Selejtezés kötelező indoklással és a lefoglalt készlet védelmével.
  - Konfigurálható **FIFO / FEFO** allokációs stratégiák, kiszállítási megbízások (DO), feladat-állapotgép (`PENDING → IN_PROGRESS → COMPLETED / CANCELLED`) és automatikus lejáratú kétfázisú készletfoglalás (*soft-reservation*, `@Scheduled` timeout).
- **🖥️ Kettős Kliens Megközelítés**:
  - **Webes Adminisztrációs Portál**: Vezetők és adminisztrátorok számára dashboard, törzsadat-kezelés és riportok (Spring Boot + Thymeleaf + Bootstrap 5).
  - **Raktáros Asztali Terminál**: Fizikai munkát végzőknek optimalizált, gyorsbillentyű- (`F1–F12`, `ENTER`, `ESCAPE`) és vonalkód-központú asztali alkalmazás (JavaFX).
- **🛡️ Biztonság, Hibakezelés és Audit**:
  - Egységes **RFC 7807 `ProblemDetail`** hibaválaszok (`GlobalExceptionHandler`), optimista zárolás (`@Version`) és Flyway adatbázis-migrációk (`V1–V5` + `dev` seed `V6`).
  - Teljes körű készletmozgási és adminisztrációs audit naplózás (`stock_movements`, `audit_events`) + aggregált riportok; BCrypt felhasználói réteg (`UserEntity`, `CustomUserDetailsService`), előkészítve a Spring Security 6 + JWT / RBAC (`ADMIN`, `DISPATCHER`, `WORKER`) réteghez.

---

## 🏗️ Rendszerarchitektúra

A projekt monorepo felépítésű, többmodulos Maven projekt, amely szigorúan követi a rétegzett **MVC (Model-View-Controller)** tervezési mintát:

```mermaid
graph TD
    subgraph Kliensek
        WEB["🌐 Webes Admin Portál (Thymeleaf + Bootstrap 5)"]
        FX["🖥️ Asztali Kliens (JavaFX Terminál)"]
    end

    subgraph Backend ["⚙️ Spring Boot Backend"]
        SEC["🔐 Spring Security (JWT / RBAC)"]
        API["📡 REST Controller & Web Controller"]
        SVC["🧠 Üzleti Logika (Kapacitás, FIFO/FEFO, Foglalás)"]
        REPO["💾 Spring Data JPA Adatelérés"]
    end

    subgraph Perzisztencia ["🗄️ Adatbázis"]
        DB[("MySQL 8+ (dev) / H2 MySQL-mód (test) · Flyway V1–V5 + dev seed V6")]
    end

    subgraph Központi ["📁 Központi Shared & Core"]
        SHARED["📂 shared/ (Validációs konstansok, közös sémák)"]
        CORE["📦 warehouse-core (DTO-k, Enumok, Kivételek)"]
    end

    WEB -->|HTTP / SSR| API
    FX -->|REST API + JWT| API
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
* **`warehouse-core`**: Keretrendszer-független Java közös modul (DTO-k, enumok és üzleti kivételek, 100% JaCoCo lefedettséggel).
* **`warehouse-backend`**: Központi Spring Boot 3 backend (REST API, üzleti logika, Flyway `V1–V5` migrációk + `dev` seed `V6`, JPA entitások/repository-k, audit & riportok, Thymeleaf admin felület).
* **`warehouse-javafx`**: Önálló JavaFX asztali terminál alkalmazás a raktári dolgozók számára.

---

## 🛠️ Technológiák

| Terület | Technológia | Leírás |
| :--- | :--- | :--- |
| **Nyelv** | Java 17 LTS | Modern nyelvi elemek (`record`, pattern matching, switch expressions) |
| **Backend** | Spring Boot 3.2.5 | Spring Web MVC, Spring Data JPA, Validation, Transaction Management |
| **Adatbázis** | MySQL 8+ & H2 | `dev` profilban MySQL 8+, `test` profilban in-memory H2 (MySQL mód), Hibernate `ddl-auto: validate` |
| **Migráció** | Flyway | Verziózott SQL séma (`V1–V5`: 13 tábla, FK/CHECK megszorítások, indexek; `db/seed/V6` csak `dev` profilban) |
| **Web UI** | Thymeleaf 3 & Bootstrap 5 | Reszponzív szerveroldali adminisztrációs felület (`/admin`) |
| **Desktop UI** | OpenJFX (JavaFX) 17+ | Asztali terminál FXML felületekkel |
| **Build & QA** | Apache Maven 3.9+ & JaCoCo | Multi-module wrapper (`mvnw`), kötelező ≥ 80% utasítás- és elágazás-lefedettség |
| **Tesztelés** | JUnit 5, Mockito & MockMvc | Egység-, JPA repository-, WebMVC- és `@SpringBootTest` integrációs tesztek |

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
| **Kiszállítási megbízások (DO)** | `GET/POST /api/v1/delivery-orders`, `GET /api/v1/delivery-orders/{id}`, `POST /api/v1/delivery-orders/{id}/cancel` |
| **Feladatkezelés** | `GET/POST /api/v1/tasks`, `GET /api/v1/tasks/my-tasks`, `GET /api/v1/tasks/{id}`, `POST /api/v1/tasks/{id}/{accept,complete,cancel}` |
| **Audit & Riportok** | `GET /api/v1/audit-log`, `GET /api/v1/audit-log/events`, `GET /api/v1/reports/inventory-summary`, `GET /api/v1/reports/movement-history` |

### Web Admin Portál
- `GET /admin`, `GET /admin/dashboard` – Vezetői dashboard (kihasználtság, zónaterhelés, kritikus készlet riasztások).
- `GET/POST /admin/products` – Terméktörzs katalógus, keresés, zónaszűrés, létrehozás/szerkesztés.
- `GET/POST /admin/warehouses` – Raktár–zóna–polc hierarchia, telítettségi sávok, űrlapok, aktiválás/inaktiválás.
- `GET/POST /admin/inventory`, `/admin/inventory/new`, `/admin/scrap` – Leltár, bevételezés polcajánlással, selejtezés.
- `GET /admin/audit`, `GET/POST /admin/users`, `GET /admin/reports/{inventory-pdf,print-sheet}` – Audit napló, felhasználók, PDF & nyomtatható leltárív.
- `GET /admin/products`, `/admin/products/new`, `/admin/products/{id}/edit` – Terméktörzs katalógus, szűrés (`ZoneType`) és létrehozás/szerkesztés.

---

## 🚀 Telepítés és Futtatás

### Előfeltételek
- **Java Development Kit (JDK)**: OpenJDK 17 vagy újabb
- **Apache Maven**: nem kötelező – a repóban lévő Maven Wrapper (`mvnw` / `mvnw.cmd`) automatikusan letölti a megfelelő verziót
- **MySQL 8+**: a `dev` profil futtatásához (`smartwms` adatbázis); a tesztek (`test` profil) külső adatbázis nélkül, in-memory H2-n futnak
- **Git**

> **Windows megjegyzés:** ha a `PATH`-on régebbi Java (pl. 8) van, állítsd a `JAVA_HOME`-ot JDK 17-re, a wrapper azt használja.

### 1. Repository klónozása
```bash
git clone https://github.com/DominikNagy02/Selejt-Management.git
cd Selejt-Management
```

### 2. Projekt fordítása, tesztelése és JaCoCo ellenőrzés
Teljes multi-module ellenőrzés (fordítás + minden teszt + kötelező ≥ 80% JaCoCo):
```bash
./mvnw verify          # Linux / macOS
.\mvnw.cmd verify      # Windows
```

Csak a backend és függőségei:
```bash
./mvnw -pl warehouse-backend -am verify
```
*Lefedettségi riportok: `warehouse-core/target/site/jacoco/index.html` és `warehouse-backend/target/site/jacoco/index.html`.*

### 3. Backend és Web Portál indítása
**MySQL-lel (`dev` profil – automatikus `V1–V6` demó seed):**
```bash
v
```
**MySQL nélkül, in-memory H2-vel (`test` profil):**
```bash
.\mvnw.cmd -pl warehouse-backend spring-boot:run "-Dspring-boot.run.useTestClasspath=true" "-Dspring-boot.run.profiles=test"
```
*A webes adminisztrációs felület elérhető: `http://localhost:8080/admin`*

### 4. JavaFX asztali kliens indítása
```bash
./mvnw -pl warehouse-javafx javafx:run
```

### Backend konfiguráció (`application.yml` & `application-dev.yml`)

| Kulcs / Környezeti változó | Alapérték | Leírás |
| :--- | :--- | :--- |
| `wms.picking.strategy` | `FEFO` | Kiadási stratégia: `FIFO` vagy `FEFO` |
| `wms.reservation.timeout-minutes` | `30` | Soft-reservation lejárati ideje percben (pozitív egész) |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `3306` / `smartwms` | MySQL kapcsolat (`dev` profil; felülírható `SPRING_DATASOURCE_URL`-lel) |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / `root` | MySQL hitelesítő adatok (`dev` profil; `SPRING_DATASOURCE_*` is támogatott) |

---

## 🗺️ Útiterv (Roadmap) *(Frissítve: 2026-12-06)*

| Funkció | Állapot (Backend) | Állapot (Frontend) | Prioritás |
| :--- | :--- | :--- | :--- |
| **Rendszertervezés & Specifikáció** | ☑️ Kész | ☑️ Kész | Magas |
| **Multi-module Maven Architektúra** | ☑️ Kész (`shared`, `core`, `backend`, `javafx`) | ☑️ Kész | Magas |
| **Egységes hibakezelés (RFC 7807 ProblemDetail)** | ☑️ Kész (400/403/404/405/409/500 + paramétervalidáció + optimistic lock) | ☑️ Kész (JavaFX `ProblemDetailParser`, PR #19) | Magas |
| **Adatbázis Séma & Migrációk (Flyway)** | ☑️ Kész (`V1–V5` + `dev` seed `V6`, 13 tábla, JPA entitások + repository-k) | — | Magas |
| **Felhasználókezelés & Hitelesítés (JWT / RBAC)** | 🚧 `UserEntity`, `BCrypt`, `CustomUserDetailsService` kész (PR #15); JWT/Security (`C6–C7`) és RBAC (`F11`) hátra | ☑️ JavaFX terminál login + `TerminalSession` + demó/élő mód kész (PR #19, #21) | Magas |
| **Törzsadat-kezelés (Raktárak, Zónák, Polcok)** | ☑️ Kész (CRUD, inaktiválás, lapozás, kódkeresés, audit) | 🚧 Admin layout & dashboard kész (Web PR #11) | Magas |
| **Terméktörzs & Vonalkódkezelés** | ☑️ Kész (CRUD, SKU/vonalkód/név keresés, lapozás, audit) | ☑️ Web terméktörzs CRUD kész (PR #16) + JavaFX vonalkód keresés | Magas |
| **Polckapacitás Ellenőrzés (Súly / Térfogat)** | ☑️ Kész (`BigDecimal`, kettős korlát, rollback) | ☑️ JavaFX FX4 409 kapacitáshiba-kijelzés kész (PR #22) | Magas |
| **Áruátvétel & Bevételezés (Inbound)** | ☑️ Kész (`POST /inbound`, `GET /inventory`, sarzs merge, audit) | ☑️ JavaFX FX4 bevételezési képernyő kész (PR #22); Web (`WF3`) hátra | Magas |
| **Intelligens Polchely Ajánlás** | ☑️ Kész (best-fit + `GET /suggest-shelf`) | ☑️ JavaFX FX4 polcajánlási lista kész (PR #22); Web (`WF3`) hátra | Közepes |
| **Készletmozgatás & Áthelyezés (Transfer)** | ☑️ Kész (`POST /transfer`, `receivedAt` megőrzés, szintcsere, audit) | 📅 Tervezve (JavaFX UI hátra, REST kliens kész PR #19) | Magas |
| **Komissiózás (FIFO / FEFO Kigyűjtés)** | ☑️ Kész (FIFO/FEFO + `tierLevel` + DO & Task API, PR #20) | ☑️ JavaFX FX5 feladat-végrehajtási képernyő kész (PR #23) | Magas |
| **Feladat Életciklus Állapotgép** | ☑️ Kész (`TaskStateMachine`, `/tasks`, `/my-tasks`, `/accept`, `/complete`, `/cancel`, PR #20) | ☑️ JavaFX FX5 polckód-ellenőrzés & feladat-lezárás kész (PR #23) | Magas |
| **Kétfázisú Készletfoglalás (Soft-Reservation)** | ☑️ Kész (`reserve`/`release`/`consume`, `@Version`, `@Scheduled` timeout, teljes áthelyezés átkötés, PR #20) | 📅 Tervezve | Magas |
| **Selejtezési Folyamat (Scrap Management)** | ☑️ Kész (`POST /scrap`, foglalt tiltása, kötelező indok, audit) | 📅 Tervezve (Web) | Közepes |
| **Audit Naplózás & Mozgástörténet** | ☑️ Kész (`AuditService`, `stock_movements` + `audit_events`, `/api/v1/audit-log`, PR #20) | 📅 Tervezve (Web) | Közepes |
| **Leltározás & PDF Riport Export** | 🚧 `/api/v1/reports/{inventory-summary,movement-history}` kész (PR #20); PDF export hátra | 📅 Tervezve (Web) | Alacsony |
| **Vonalkód-olvasó & Gyorsbillentyűk** | — | ☑️ Kész (JavaFX FX0–FX3: `BarcodeScannerBuffer`, `ShortcutRouter`, `ShelfScanVerifier`, ipari CSS & főkeret, PR #14, #19, #21) | Alacsony |
| **Automatizált Tesztelés (JaCoCo ≥ 80%)** | ☑️ Aktív – **183 teszt** (Core + Backend, JaCoCo ≥ 80%) | ☑️ JavaFX FX0–FX3 + Web dashboard/termék MockMvc tesztek (JaCoCo ≥ 80%) | Magas |
| **Külső ERP / Csomagküldő Integráció** | ❔ Ötlet | ❔ Ötlet | Alacsony |

---

## 📄 Licenc

Ez a projekt az **MIT Licenc** feltételei szerint használható és módosítható. Részletek a [LICENSE](LICENSE) fájlban.
