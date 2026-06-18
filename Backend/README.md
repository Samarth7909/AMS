# AMS — Account Management System (Java / Spring Boot)

Full rewrite of the PHP AMS project in **Java 21 + Spring Boot 3 + Thymeleaf + Spring Data JPA**.

## Stack

| Layer | Technology |
|---|---|
| Framework | Spring Boot 3.2 |
| Views | Thymeleaf 3 |
| Data | Spring Data JPA (Hibernate) |
| Security | Spring Security 6 |
| Database | MySQL / MariaDB **or** SQLite |
| Build | Maven 3.9 |
| Java | 21 |

## Requirements

- Java 21 (`C:\Program Files\Java\jdk-21.0.10` or adjust `run.bat`)
- Maven 3.9 (adjust path in `run.bat` if needed)
- MySQL/MariaDB **or** SQLite (chosen during web install)

## Quick start

```bat
cd AMS-Java
run.bat
```

Then open **http://localhost:8080/install** in your browser.

The installer will:
1. Write `config/application.properties` with your database connection
2. Run Hibernate DDL to create all 9 tables
3. Create the super-admin account
4. Seed default settings

**After install, restart the application** so Spring picks up the new datasource config:

```bat
run.bat
```

Then sign in at **http://localhost:8080/login**.

## Manual build & run

```bat
set JAVA_HOME=C:\Program Files\Java\jdk-21.0.10
set PATH=%JAVA_HOME%\bin;%PATH%
"C:\Program Files\apache\apache-maven-3.9.9\apache-maven\src\bin\mvn.cmd" package -DskipTests
java -jar target\ams-2.5.0.jar
```

## Features

- Web installer (MySQL/MariaDB or SQLite)
- Role-based access: `user`, `manager`, `it`, `admin`, `super-admin`
- Local sign-in + Google SAML SP (ACS at `/saml/acs`, metadata at `/saml/metadata`)
- REST API (`/api/v1/users`, `/api/v1/webhooks/inbound`) with Bearer / X-API-Key auth
- Outbound webhooks with HMAC-SHA256 signatures and retry queue
- Provisioning: Google Workspace, Microsoft 365 / Entra ID, HubSpot, Zoho Cliq
- ZIP update installer with file backup and SQL migration support
- `@Scheduled` background workers (webhook retries + provisioning queue, every 60s)
- Audit log, responsive admin UI, documentation and development pages

## Project structure

```
src/main/java/com/ams/
├── AmsApplication.java          Spring Boot entry point
├── config/                      SecurityConfig, WebMvcConfig, AppConfig, GlobalControllerAdvice
├── controller/                  Web controllers (Install, Dashboard, Users, Settings, Webhooks,
│   │                            Provisioning, Updates, Documentation, SAML, Error)
│   └── api/                     REST ApiController
├── model/                       9 JPA entities
├── repository/                  Spring Data JPA repositories
├── security/                    Role enum, AmsUserDetails, AmsUserDetailsService
├── service/                     UserService, WebhookService, ApiTokenService, SettingService,
│   │                            AuditService, UpdaterService, InstallService
│   └── provisioning/            ProvisioningService + 4 connectors
└── scheduler/                   BackgroundWorkers (@Scheduled)

src/main/resources/
├── application.properties       Default pre-install config (H2 in-memory)
├── templates/                   Thymeleaf HTML templates
│   ├── fragments/layout.html    Responsive admin shell with sidebar
│   ├── install/                 Web installer
│   ├── auth/                    Login page
│   ├── admin/                   Dashboard, Users, Settings, Webhooks,
│   │                            Provisioning, Updates, Documentation
│   └── error/                   403, 404
└── static/
    ├── css/app.css              Responsive stylesheet
    └── js/app.js                Mobile drawer JS
```

## API

Use a Bearer token from **Settings → API tokens**.

```
GET    /api/v1/users
POST   /api/v1/users
GET    /api/v1/users/{id}
PUT    /api/v1/users/{id}
DELETE /api/v1/users/{id}
POST   /api/v1/webhooks/inbound   (X-AMS-Signature: sha256=<hmac>)
```

## Database tables

`users`, `settings`, `api_tokens`, `webhooks`, `webhook_events`,
`audit_logs`, `updates`, `provisioning_links`, `provisioning_jobs`

All tables are created automatically by Hibernate (`ddl-auto=update`).
