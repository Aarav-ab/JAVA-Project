# NagrikConnect — Municipal Grievance & Civic Services System

[![Java 17](https://img.shields.io/badge/Java-17-orange)](https://openjdk.org/projects/jdk/17/)
[![JavaFX 21](https://img.shields.io/badge/UI-JavaFX%2021-blue)](https://openjfx.io/)
[![SQLite JDBC](https://img.shields.io/badge/Database-SQLite%20JDBC-003B57)](https://github.com/xerial/sqlite-jdbc)
[![Maven](https://img.shields.io/badge/Build-Maven%203.9-C71A36)](https://maven.apache.org/)

**NagrikConnect** is an object-oriented desktop civic engagement and municipal grievance management application built with **Java 17**, **JavaFX 21**, and **SQLite JDBC**. It connects citizens with municipal departments through structured complaint filing, map-based location tagging, voice and photo/video evidence capture, automated department routing, SLA tracking, and field-crew dispatch management.

---

## ✨ Key Capabilities

### Citizen Portal
- **Role-Based Authentication & Registration**: Secure sign-in and citizen registration with live email, 10-digit phone, 6-digit PIN code, and password strength validation backed by **jBCrypt** hashing.
- **Profile & Password Management**: Modal dialogs to edit residential address/contact details and change account passwords.
- **Citizen Hub Dashboard**: Live complaint summary metrics, quick-access civic service cards, active municipal schedule advisories, and ward emergency helplines.
- **3-Step Grievance Filing Wizard**:
  1. **Evidence Upload & Voice Note**: Drag-and-drop / file-chooser support for images, video, and audio (`MAX 25MB`, up to 5 files), plus built-in **Java Sound API (`javax.sound.sampled`)** WAV voice recording (up to 60s) and playback.
  2. **Interactive Location Pinning**: Pure-JavaFX OpenStreetMap tile canvas with click-to-pin coordinates, zoom controls, GPS ward preset, and live **Nominatim reverse geocoding** via Java `HttpClient` + `Gson`.
  3. **Categorization, Routing & SLA**: Select complaint category (`Pothole / Road`, `Garbage / Waste`, `Streetlight`, `Drainage / Water`), priority (`Low`, `Medium`, `Urgent`), view automated department routing preview, and receive an official reference ID (`GRV-YYYY-WXX-NNNN`).
- **Complaints Log & 4-Step Audit Timeline**: Filter by status (`All`, `Active`, `Resolved`), inspect full timeline history, preview attachments, submit 1–5 star resolution ratings with satisfaction reviews, or delete complaints.

### Municipal Administration Portal
- **Department Complaints Queue**: KPI summary cards, real-time search across complaint ID/keywords/locality, status & category filters, paginated queue, one-click crew dispatch, and resolution remarks modal.
- **Field Workers & Crews**: Add/edit crew members, filter workload, assign active complaints, view assigned tickets, toggle On-Duty/Off-Duty status, and free assigned workers.
- **Department Analytics**: Date-range filtering (`Today`, `Last 7 Days`, `Last 30 Days`, `All Time`), SLA compliance & turnaround distribution (`<24h`, `24–48h`, `>48h`), department workload breakdown, crew utilization, hotspot locality, and peak reporting window.
- **Citizen Hub Schedule Manager**: Create, edit, toggle visibility, and delete daily municipal advisories with live Citizen Hub preview.

---

## 🛠️ Tech Stack

- **Language**: Java 17 (`maven.compiler.release=17`)
- **UI Framework**: JavaFX 21 (`javafx-controls`, `javafx-fxml`, `javafx-media`) + custom CSS theme (`styles.css`)
- **Database**: Embedded SQLite 3 via `org.xerial:sqlite-jdbc` (`3.49.1.0`)
- **Security**: `jBCrypt` (`0.4`) password hashing & thread-local session management (`SessionManager`)
- **HTTP & JSON**: `java.net.http.HttpClient` + `Gson` (`2.11.0`)
- **Audio I/O**: `javax.sound.sampled` (`AudioRecorderUtil`)
- **Build & Testing**: Apache Maven `3.9.9` (Maven Wrapper included) + JUnit 5 (`5.11.4`)

---

## 🏗️ Application Architecture & OOP Design

NagrikConnect follows a layered MVC/Service-Repository architecture organized across `30` source classes and `1` unified test suite (`31` `.java` files total):

```text
View Layer (JavaFX UI Screens, Wizards & Modals)
   │
   ▼
Controller Layer (NavigationController & Async Task Dispatch)
   │
   ▼
Service Layer (AuthService, ComplaintService, RoutingService, CivicAdminService, AnalyticsService, SessionManager)
   │
   ▼
Repository / DAO Layer (CrudRepository<T, ID> -> JdbcUserRepository, JdbcComplaintRepository, JdbcCivicRepository)
   │
   ▼
SQLite JDBC Persistence (DatabaseManager -> data/nagrikconnect.db)
```

### Core OOP Concepts Demonstrated
- **Abstraction & Inheritance**: `BaseEntity` abstract base class (`getDisplaySummary()`), abstract `User` extended by `User.CitizenUser` and `User.AdminUser`, and `NagrikException` hierarchy.
- **Polymorphism**: Role-specific behavior overridden in `CitizenUser` and `AdminUser` (`canManageComplaints()`, `getPortalTitle()`, `getRoleDisplayLabel()`), plus `RoutingService` interface implemented by `RoutingService.SmartRoutingService`.
- **Encapsulation**: Private domain fields with validated getters/setters and nested immutable analytics Java `record`s in `CivicModels.AnalyticsReport`.
- **Interfaces & Generics**: `CrudRepository<T, ID>` generic DAO contract and thread-safe generic `AppConfig.CacheManager`.
- **Exception Handling**: Domain-specific checked exceptions (`AuthenticationException`, `AuthorizationException`, `ValidationException`, `ResourceNotFoundException`, `DatabaseException`, `FileStorageException`).
- **Collections & Streams**: Extensive use of `List`, `Map`, `LinkedHashMap`, `ConcurrentHashMap`, and Java Stream pipelines across routing, filtering, and analytics aggregation.

---

## 📂 Project Structure

```text
JAVA-Project/
├── pom.xml                                  # Maven build configuration (Java 17 + JavaFX 21 + SQLite + JUnit 5)
├── mvnw / mvnw.cmd / .mvn/                  # Maven Wrapper (builds without pre-installed Maven)
├── data/
│   └── uploads/                             # Uploaded photo, video, and audio evidence files
└── src/
    ├── main/
    │   ├── java/com/nagrikconnect/
    │   │   ├── Main.java                    # Application launcher & JavaFX entry point
    │   │   ├── config/
    │   │   │   ├── AppConfig.java           # Runtime configuration & TTL CacheManager
    │   │   │   └── DatabaseManager.java     # SQLite connection setup, schema DDL & demo seeding
    │   │   ├── controller/
    │   │   │   └── NavigationController.java # Screen routing & JavaFX async executor
    │   │   ├── exception/
    │   │   │   └── NagrikException.java     # Custom domain exception hierarchy
    │   │   ├── model/
    │   │   │   ├── BaseEntity.java          # Abstract root domain entity
    │   │   │   ├── User.java                # User, Role enum, CitizenUser, AdminUser
    │   │   │   ├── Complaint.java           # Complaint, Status/Priority enums, Draft, Attachment, TimelineEvent, Feedback
    │   │   │   └── CivicModels.java         # Ward, Department, FieldWorker, Announcement, RoutingSuggestion, AnalyticsReport
    │   │   ├── repository/
    │   │   │   ├── CrudRepository.java      # Generic DAO interface
    │   │   │   ├── JdbcUserRepository.java  # User JDBC queries & mapping
    │   │   │   ├── JdbcComplaintRepository.java # Complaints, attachments, timeline & feedback JDBC DAO
    │   │   │   └── JdbcCivicRepository.java # Wards, departments, crews & announcements JDBC DAO
    │   │   ├── service/
    │   │   │   ├── SessionManager.java      # Active user & wizard draft state
    │   │   │   ├── AuthService.java         # Login, registration, profile & password management
    │   │   │   ├── RoutingService.java      # Routing interface & keyword/category SmartRoutingService
    │   │   │   ├── ComplaintService.java    # Grievance lifecycle, file storage & citizen feedback
    │   │   │   ├── CivicAdminService.java   # Crew CRUD, advisories CRUD & Nominatim geocoding
    │   │   │   └── AnalyticsService.java    # SLA compliance, workload & hotspot analytics
    │   │   ├── util/
    │   │   │   ├── AppUtils.java            # Validation regexes, BCrypt helpers & date formatting
    │   │   │   └── AudioRecorderUtil.java   # Java Sound API microphone recording & WAV playback
    │   │   └── view/
    │   │       ├── LayoutHelper.java        # Shared headers, sidebars, KPI cards, stepper & footer
    │   │       ├── AuthViews.java           # LoginView, RegisterView, EditProfileDialog, ChangePasswordDialog
    │   │       ├── CitizenPortalView.java   # Citizen Hub dashboard
    │   │       ├── ComplaintWizardViews.java # 3-step filing wizard & OSM map view
    │   │       ├── ComplaintsLogView.java   # Citizen complaint tracker, gallery, timeline & rating pane
    │   │       ├── DepartmentPortalView.java # Admin complaints queue & resolution modal
    │   │       ├── FieldWorkersView.java    # Field crew dispatch & status management
    │   │       ├── DepartmentAnalyticsView.java # SLA & operational analytics dashboard
    │   │       └── AdminScheduleView.java   # Municipal schedule & advisory publisher
    │   └── resources/
    │       └── css/styles.css               # JavaFX UI stylesheet
    └── test/
        └── java/com/nagrikconnect/
            └── NagrikConnectTests.java      # 11 JUnit 5 unit & SQLite JDBC integration tests
```

---

## ✅ Prerequisites & Setup

- **JDK 17 or later** (compiled with `--release 17`) with `JAVA_HOME` configured.
- **No external database or Maven installation needed**: SQLite runs embedded via JDBC, and the included `mvnw` / `mvnw.cmd` wrapper provisions Maven automatically.

### Optional Environment Overrides
- `NAGRIK_DB_PATH`: Custom path for the SQLite database file (defaults to `data/nagrikconnect.db`).
- `NAGRIK_UPLOAD_DIR`: Custom directory for uploaded complaint evidence (defaults to `data/uploads/`).

On first launch, `DatabaseManager.initializeDatabase()` creates all 9 relational tables (`wards`, `departments`, `users`, `field_workers`, `complaints`, `attachments`, `timeline_events`, `feedbacks`, `announcements`) with `PRAGMA foreign_keys = ON` and seeds initial departments, wards, crews, sample complaints, and advisories.

---

## 🚀 Running the Application

**Windows (PowerShell):**
```powershell
.\mvnw.cmd javafx:run
```

**macOS / Linux:**
```bash
./mvnw javafx:run
```

### Running Tests & Packaging
```powershell
.\mvnw.cmd clean test package
```

---

## 🧪 Demo Accounts

| Role | Email | Password | Capabilities |
|---|---|---|---|
| **Citizen** | `citizen123@gmail.com` | `Citizen@123` | File 3-step grievances (media + voice + map pin), track timelines, submit ratings, edit profile |
| **Department Admin** | `admin123@gmail.com` | `admin@123` | Manage department complaints, dispatch field crews, mark issues resolved, view analytics, publish schedules |
