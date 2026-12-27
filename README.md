# WorkSphere

### Project & Team Management Platform

WorkSphere is a full-stack, role-based project and team management platform designed to help organizations manage users, teams, projects and tasks through a centralized workspace.

It provides dedicated dashboards and permissions for **Administrators, Managers and Employees**, with a React frontend, Spring Boot REST API and PostgreSQL database.

**Live Application:** https://worksphere-frontend-974.pages.dev/

**Backend API:** https://worksphere-backend-mybu.onrender.com/

**GitHub Repository:** https://github.com/antarikshpahuja-git/WorkSphere_Week1_RNC

---

## Table of Contents

1. [Overview](#overview)
2. [Live Application](#live-application)
3. [Core Features](#core-features)
4. [Role-Based Access Control](#role-based-access-control)
5. [Technology Stack](#technology-stack)
6. [System Architecture](#system-architecture)
7. [Authentication & Security](#authentication--security)
8. [Password Recovery](#password-recovery)
9. [Dynamic Project Progress](#dynamic-project-progress)
10. [Database Architecture](#database-architecture)
11. [Project Structure](#project-structure)
12. [Local Development Setup](#local-development-setup)
13. [Environment Configuration](#environment-configuration)
14. [API Overview](#api-overview)
15. [Testing & Verification](#testing--verification)
16. [Deployment Architecture](#deployment-architecture)
17. [Current Scope & Limitations](#current-scope--limitations)

---

## Overview

WorkSphere is built around three primary user roles:

- **Admin:** Manages users, teams, memberships, roles and organization-wide projects.
- **Manager:** Manages projects and tasks within assigned teams.
- **Employee:** Views assigned projects, manages personal task progress and works through assigned tasks.

The platform uses backend-driven authentication and authorization. All core application data is retrieved from the Spring Boot API and persisted in PostgreSQL.

The application avoids fabricated dashboard metrics and mock operational data. Features without corresponding backend functionality display appropriate empty or unavailable states.

---

## Live Application

| Component | Platform | URL |
|---|---|---|
| Frontend | Cloudflare Pages | https://worksphere-frontend-974.pages.dev/ |
| Backend | Render | https://worksphere-backend-mybu.onrender.com/ |
| Database | Neon PostgreSQL | Managed production database |
| Transactional Email | Brevo | HTTPS Email API |

### Backend Health Checks

- Liveness: https://worksphere-backend-mybu.onrender.com/actuator/health/liveness
- Readiness: https://worksphere-backend-mybu.onrender.com/actuator/health/readiness

The liveness endpoint checks whether the application is running. The readiness endpoint additionally verifies database connectivity.

**Hosting note:** The Render Free instance may spin down after inactivity. The first request after an idle period can experience a cold-start delay.

---

## Core Features

### 1. Authentication & Session Management

- Backend-driven login using email and password.
- BCrypt password hashing.
- Short-lived JWT access tokens.
- HttpOnly refresh-token cookies.
- Automatic refresh-token rotation.
- Refresh-token reuse detection.
- Cross-tab session coordination.
- CSRF protection for cookie-authenticated operations.
- Secure logout and session revocation.

### 2. Admin Dashboard

- Organization-wide user, team and project overview.
- Create and manage users.
- Assign and change user roles.
- Activate and deactivate accounts.
- Create and manage teams.
- Assign or change team managers.
- Add and remove team members.
- Create and inspect organization-wide projects.

### 3. Manager Dashboard

- View managed teams and projects.
- Create projects within managed teams.
- View team task distribution.
- Monitor open tasks and project progress.
- Create and assign tasks.
- Edit tasks and update their status.
- Delete tasks within authorized teams.

### 4. Employee Dashboard

- View assigned projects.
- View assigned tasks.
- Monitor personal task statistics.
- Track task completion progress.
- Update assigned task status.
- View task details and deadlines.

### 5. Kanban Board

A database-backed three-column task workflow:

- To Do
- In Progress
- Done

Additional capabilities:

- Search and filtering.
- Priority filtering.
- Project and assignee filtering.
- Task creation and editing for authorized roles.
- Inline task status updates.
- Role-based task actions.
- Loading, empty, error and retry states.

### 6. Password Recovery

- Forgot Password functionality.
- Reset Password functionality.
- Cryptographically secure reset tokens.
- SHA-256 hashed token storage.
- 15-minute token expiration.
- Single-use reset tokens.
- Generic responses to prevent account enumeration.
- Rate-limited reset requests.
- Existing refresh-session revocation after successful password reset.
- WorkSphere-branded transactional email delivery.

### 7. Dynamic Project Progress

- Automatically derived from associated task statuses (`DONE`, `IN_PROGRESS`, `TODO`).
- Updates live whenever tasks are created, edited, moved between statuses or deleted.
- Calculated centrally on the backend with a single grouped aggregate query (no N+1 queries).
- Reflected consistently across Admin, Manager and Employee project progress indicators.

### 8. Profile Personalization

- Six built-in avatar presets: `GIRL_1`, `GIRL_2`, `BOY_1`, `BOY_2`, `BOY_3`, `BOY_4`.
- Custom JPEG/PNG avatar uploads stored in PostgreSQL.
- Avatar removal and preset selection (uploaded photos take priority over presets, with initials fallback when neither is displayed).
- Persistent theme preferences: `LIGHT`, `DARK`, `SYSTEM`.
- Profile preferences persist across sessions and refreshes.

---

## Role-Based Access Control

| Capability | Admin | Manager | Employee |
|---|:---:|:---:|:---:|
| Login and logout | Yes | Yes | Yes |
| Manage users and roles | Yes | No | No |
| Activate/deactivate users | Yes | No | No |
| Create teams | Yes | No | No |
| Manage team memberships | Yes | No | No |
| Assign team managers | Yes | No | No |
| View organization-wide projects | Yes | No | No |
| View managed team projects | Yes | Yes | No |
| Create projects | Any team | Managed teams | No |
| View assigned projects | Yes | Yes | Yes |
| View tasks | All tasks | Managed teams | Assigned tasks |
| Create and edit tasks | Yes | Managed teams | No |
| Assign tasks | Yes | Managed teams | No |
| Update task status | Yes | Managed teams | Assigned tasks |
| Delete tasks | Yes | Managed teams | No |

All authorization is enforced on the backend through Spring Security, method-level security and service-layer ownership checks. Frontend route guards are an additional navigation layer, not the security boundary.

---

## Technology Stack

| Layer | Technologies |
|---|---|
| Frontend | React 18.3.1, JavaScript |
| Build Tool | Vite 6.4.6 |
| Styling | Tailwind CSS 4.0.6 |
| Routing | React Router 6.28.1 |
| HTTP Client | Axios 1.7.9 |
| Backend | Java 26, Spring Boot 4.2.1 |
| Backend Security | Spring Security 7.2.1 |
| API | Spring Web MVC, REST |
| Persistence | Spring Data JPA, Hibernate |
| Database | PostgreSQL |
| Migrations | Flyway 12.11.0 |
| Authentication | Nimbus JOSE+JWT 10.11.1 |
| Password Hashing | BCrypt |
| Email Delivery | Brevo Transactional Email API |
| HTTP Client | Spring RestClient |
| Containerization | Docker |
| Testing | JUnit 5, Mockito, Spring Boot Test |
| API Testing | Postman |
| Version Control | Git and GitHub |

---

## System Architecture

WorkSphere follows a layered architecture that separates presentation, authentication, business logic and persistence.

```mermaid
flowchart TB
    USER["Admin / Manager / Employee"]

    subgraph FRONTEND["Frontend - Cloudflare Pages"]
        REACT["React + Vite SPA"]
        AUTH["AuthContext + RoleGuard"]
        API_CLIENT["Axios API Client"]
    end

    subgraph BACKEND["Backend - Render"]
        SECURITY["Spring Security"]
        JWT["JWT Authentication + CSRF"]
        CONTROLLERS["REST Controllers"]
        SERVICES["Transactional Service Layer"]
        REPOSITORIES["Spring Data JPA"]
        BREVO["Brevo HTTPS Email API"]
    end

    subgraph DATABASE["Neon PostgreSQL"]
        DB[("Application Database")]
    end

    USER --> REACT
    REACT --> AUTH
    AUTH --> API_CLIENT
    API_CLIENT --> SECURITY
    SECURITY --> JWT
    JWT --> CONTROLLERS
    CONTROLLERS --> SERVICES
    SERVICES --> REPOSITORIES
    REPOSITORIES --> DB
    SERVICES --> BREVO
```

### Architectural Principles

- Separation of frontend and backend responsibilities.
- Server-side authorization.
- Transactional service operations.
- Database-backed persistence.
- Explicit validation and structured API errors.
- Secure token management.
- No frontend mock data for core business entities.

For more details, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Authentication & Security

WorkSphere uses a layered authentication architecture.

### Password Security

Passwords are hashed using BCrypt with a configured strength of 12.

Plain-text passwords are never stored in PostgreSQL.

### Access Tokens

- HS256-signed JWTs.
- Default expiration: 15 minutes.
- Kept in React module memory rather than persistent browser storage.
- Validated by the backend on protected requests.

### Refresh Tokens

- Cryptographically secure opaque refresh tokens.
- Default lifetime: 7 days.
- Only SHA-256 hashes are persisted in PostgreSQL.
- Delivered through HttpOnly cookies.
- Rotated on refresh.
- Reuse detection and token-family revocation.
- Bounded 5-second grace window for rapid browser-aborted refresh requests.

### CSRF Protection

Cookie-authenticated refresh and logout operations remain protected by CSRF using the `XSRF-TOKEN` cookie and `X-XSRF-TOKEN` header. CSRF is not disabled globally; stateless resource endpoints (including `/api/profile/**`) authenticate exclusively via `Authorization: Bearer` JWT headers rather than ambient cookies.

### Authenticated Profile Access

Profile mutation endpoints derive the target user from the authenticated principal on the backend rather than accepting a client-selected user ID.

### Avatar Upload Security

Uploaded profile images are validated and processed in `AvatarImageService`:

- Maximum raw upload: 2 MB.
- Maximum stored image: 512 KB.
- JPEG and PNG only, verified using magic-byte signatures rather than trusting filenames or `Content-Type`.
- Maximum input dimensions: 4096 × 4096 pixels.
- Maximum input resolution: 16 megapixels.
- Processed output: maximum 256 × 256 pixels.
- Images are decoded, resized, and re-encoded in memory (`MemoryCacheImageInputStream` / `MemoryCacheImageOutputStream`).
- PNG images exceeding the 512 KB stored-size limit can fall back to JPEG.
- Concurrent image decoding is limited to two operations (`Semaphore`).

### Authorization

The backend enforces permissions at multiple layers:

- Spring Security request authorization.
- Method-level authorization.
- Service-layer ownership and membership validation.

### Rate Limiting

Authentication and password-recovery endpoints use configurable rate limits to reduce brute-force and abuse attempts.

---

## Password Recovery

Password recovery is implemented using a dedicated token-based workflow.

### Workflow

1. User submits an email address through Forgot Password.
2. Backend checks whether an eligible account exists.
3. A cryptographically secure reset token is generated.
4. Only the token hash is stored in PostgreSQL.
5. The raw token is delivered through a WorkSphere-branded Brevo email.
6. The user opens the reset link.
7. Backend validates the token's existence, expiration and usage status.
8. Password is securely updated.
9. The reset token is marked as used.
10. Existing refresh sessions are revoked.

### Email Integration

WorkSphere uses Brevo's transactional email API over HTTPS.

```text
POST https://api.brevo.com/v3/smtp/email
```

This avoids outbound SMTP port dependencies and supports deployment on Render's Free web service.

Configuration is provided through environment variables:

- `BREVO_API_KEY`
- `BREVO_SENDER_EMAIL`
- `BREVO_SENDER_NAME`

Sensitive credentials are never committed to the repository.

---

## Dynamic Project Progress

Project completion progress is calculated dynamically on the backend from actual associated task statuses rather than relying on a manually maintained percentage.

### Formula

```text
Progress = round(((DONE + 0.5 * IN_PROGRESS) / TOTAL_TASKS) * 100)
```

| Task Status | Contribution |
|---|---|
| `DONE` | `100%` (`1.0`) |
| `IN_PROGRESS` | `50%` (`0.5`) |
| `TODO` | `0%` (`0.0`) |
| No tasks (`TOTAL_TASKS = 0`) | `0%` |

### Implementation Details

- Calculated centrally in `ProjectService` for `listProjects()` and `getProject()`, and returned in `ProjectResponse.progress`.
- Newly created projects start with zero tasks and report `0%`.
- Uses a single grouped JPQL aggregate query (`TaskJpaRepository.countTasksByProjectIdsAndStatus`) across all requested project IDs — no N+1 query pattern is introduced.
- Automatically reflects task creation, edits, status transitions and deletions on every read with no risk of stale cached values.
- Consumed uniformly by all existing UI progress indicators: Admin Dashboard Average Progress KPI and project overview table, Manager and Employee project cards, and the Project Detail modal.
- Required **no** additional Flyway migration; the existing `projects.progress` column remains in place without schema changes.
- The obsolete manual **Progress (%)** input field was removed from `CreateProjectModal.jsx`.

---

## Database Architecture

WorkSphere uses PostgreSQL for persistent application data.

Flyway manages database schema changes through versioned SQL migrations.

| Migration | Purpose |
|---|---|
| V1 | Initial application schema |
| V2 | Password reset token storage |
| V3 | User avatars and theme preferences |
| V4 | User avatar preset |

Hibernate uses schema validation rather than automatically modifying the database schema.

Key database responsibilities include:

- User and role persistence.
- Team and membership relationships.
- Project ownership and associations.
- Task assignments and workflow state.
- Refresh-token persistence.
- Password-reset token persistence.
- User avatar binary storage, preset selections and theme preferences.

Migration files:

```text
backend/src/main/resources/db/migration/
├── V1__init_schema.sql
├── V2__password_reset_tokens.sql
├── V3__user_avatars_and_theme_preference.sql
└── V4__user_avatar_preset.sql
```

See [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) for the database design.

---

## Project Structure

```text
WorkSphere/
│
├── frontend/
│   ├── functions/
│   │   └── api/
│   │       └── [[path]].js
│   ├── public/
│   │   ├── _headers
│   │   ├── _redirects
│   │   └── favicon.svg
│   ├── src/
│   │   ├── components/
│   │   │   ├── admin/
│   │   │   ├── projects/
│   │   │   └── tasks/
│   │   ├── context/
│   │   │   └── AuthContext.jsx
│   │   ├── layouts/
│   │   ├── pages/
│   │   ├── routes/
│   │   ├── services/
│   │   ├── styles/
│   │   └── utils/
│   ├── .env.example
│   ├── package.json
│   ├── README.md
│   └── vite.config.js
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/worksphere/
│   │   │   │   ├── config/
│   │   │   │   ├── controller/
│   │   │   │   ├── dto/
│   │   │   │   ├── entity/
│   │   │   │   ├── exception/
│   │   │   │   ├── model/
│   │   │   │   ├── repository/
│   │   │   │   ├── security/
│   │   │   │   └── service/
│   │   │   └── resources/
│   │   │       ├── application.properties
│   │   │       └── db/migration/
│   │   └── test/
│   ├── Dockerfile
│   ├── maven-settings.xml
│   ├── .dockerignore
│   ├── .env.example
│   ├── pom.xml
│   └── README.md
│
├── docs/
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   ├── PROJECT_PLAN.md
│   ├── WIREFRAMES.md
│   └── WorkSphere_API.postman_collection.json
│
├── .gitignore
└── README.md
```

---

## Local Development Setup

### Prerequisites

Install the following:

- Java JDK 26
- Apache Maven 3.9+
- PostgreSQL 17+
- Node.js and npm
- Git
- Docker Desktop (optional, for container builds)

### 1. Clone the repository

```bash
git clone https://github.com/antarikshpahuja-git/WorkSphere_Week1_RNC.git

cd WorkSphere_Week1_RNC
```

### 2. Configure PostgreSQL

Create a local database named:

```text
worksphere
```

Create a dedicated PostgreSQL application role with appropriate database permissions.

Flyway automatically applies the available migrations when the backend starts.

### 3. Configure backend environment variables

Use `backend/.env.example` as a reference.

Set the following variables in PowerShell:

```powershell
cd backend

$env:DB_URL = "jdbc:postgresql://localhost:5432/worksphere"
$env:DB_USERNAME = "worksphere_app"
$env:DB_PASSWORD = "<your-local-database-password>"

$env:JWT_SECRET = "<base64-encoded-random-secret>"
$env:APP_COOKIE_SECURE = "false"
```

Generate a secure local JWT secret:

```powershell
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
[Convert]::ToBase64String($bytes)
```

Copy the generated value into `JWT_SECRET`.

For initial development, configure the one-time Admin bootstrap variables when no Admin account exists:

```powershell
$env:APP_BOOTSTRAP_ADMIN_EMAIL = "admin@example.com"
$env:APP_BOOTSTRAP_ADMIN_PASSWORD = "<strong-password-of-at-least-12-characters>"
$env:APP_BOOTSTRAP_ADMIN_NAME = "WorkSphere Administrator"
```

These variables are used only when no Admin account exists. Remove the bootstrap password from your environment after initial setup.

### 4. Start the backend

From the `backend/` directory:

```powershell
mvn spring-boot:run
```

Backend:

```text
http://localhost:8080
```

### 5. Start the frontend

Open a separate terminal:

```powershell
cd frontend

npm install

npm run dev
```

Frontend:

```text
http://localhost:5173
```

The frontend uses the local backend API by default.

---

## Environment Configuration

### Backend

| Variable | Required | Purpose |
|---|:---:|---|
| `DB_URL` | Yes | PostgreSQL JDBC connection URL |
| `DB_USERNAME` | Yes | PostgreSQL username |
| `DB_PASSWORD` | Yes | PostgreSQL password |
| `JWT_SECRET` | Yes | Base64-encoded signing secret, at least 256 bits |
| `JWT_ACCESS_TTL_SECONDS` | No | Access token lifetime; default 900 seconds |
| `REFRESH_TOKEN_TTL_SECONDS` | No | Refresh token lifetime; default 604800 seconds |
| `REFRESH_TOKEN_REUSE_GRACE_SECONDS` | No | Refresh rotation grace window; default 5 seconds |
| `APP_COOKIE_SECURE` | No | Cookie Secure attribute; true in production |
| `APP_COOKIE_SAMESITE` | No | Cookie SameSite setting; default Lax |
| `APP_CORS_ALLOWED_ORIGINS` | No | Allowed frontend origins |
| `APP_PUBLIC_FRONTEND_URL` | Yes for email | Public frontend URL used to construct reset links |
| `BREVO_API_KEY` | For email delivery | Brevo API credential |
| `BREVO_SENDER_EMAIL` | For email delivery | Verified sender email |
| `BREVO_SENDER_NAME` | No | Sender display name; default WorkSphere |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | First boot only | Initial Admin email |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | First boot only | Initial Admin password |

For hosted PostgreSQL, include `?sslmode=require` in the JDBC URL when required by the provider.

### Frontend / Edge Proxy

| Variable | Environment | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | Optional build-time | Backend API base URL; defaults to same-origin `/api` in production builds and `http://localhost:8080/api` in local development |
| `BACKEND_ORIGIN` | Cloudflare Pages server-side | Render backend origin (`https://worksphere-backend-mybu.onrender.com`) used by `functions/api/[[path]].js` |

Local development example:

```text
VITE_API_BASE_URL=http://localhost:8080/api
```

Never commit actual database passwords, JWT secrets, Brevo keys or other credentials.

---

## API Overview

Base path (33 endpoints total):

```text
/api
```

### Authentication — `/api/auth`

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/csrf` | Obtain CSRF token |
| POST | `/login` | Authenticate user |
| POST | `/refresh` | Refresh authentication session |
| POST | `/logout` | End session |
| GET | `/me` | Retrieve current user |
| POST | `/forgot-password` | Request password-reset email |
| POST | `/reset-password` | Set a new password |

### Profile — `/api/profile`

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/avatar` | Upload a custom avatar |
| PATCH | `/avatar/preset` | Select a built-in avatar |
| DELETE | `/avatar` | Remove uploaded avatar |
| GET | `/avatar/{userId}` | Retrieve an authorized user's avatar |
| PATCH | `/preferences` | Update theme preference |

Profile mutations operate strictly on the authenticated user derived from the security principal rather than accepting a client-selected user ID.

### Admin Users — `/api/admin/users`

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/` | List users |
| GET | `/{id}` | Get user details |
| POST | `/` | Create user |
| PATCH | `/{id}/role` | Change user role |
| PATCH | `/{id}/status` | Activate/deactivate user |

### Teams — `/api/teams`

- `GET /` — List accessible teams.
- `GET /{id}` — Get team details.
- `POST /` — Create team.
- `PATCH /{id}/manager` — Assign or change manager.
- `GET /{id}/members` — List team members.
- `POST /{id}/members` — Add member.
- `DELETE /{id}/members/{userId}` — Remove member.

### Projects — `/api/projects`

- `GET /` — List accessible projects (with dynamically computed `progress`).
- `GET /{id}` — Get project details (with dynamically computed `progress`).
- `POST /` — Create project (initial dynamic `progress` is `0%`).

### Tasks — `/api/tasks`

- `GET /` — List accessible tasks.
- `GET /{id}` — Get task details.
- `POST /` — Create task.
- `PUT /{id}` — Update task.
- `PATCH /{id}/status` — Update task status.
- `DELETE /{id}` — Delete task.

See the backend README and Postman collection for detailed request payloads, response examples and authorization requirements.

---

## Testing & Verification

WorkSphere has backend unit tests, security tests, service tests and PostgreSQL integration tests.

### Backend

From `backend/`:

```powershell
mvn test
```

PostgreSQL integration tests require the database environment variables to be configured.

### Explicit PostgreSQL Integration Tests

```powershell
mvn test "-Dtest=PasswordResetIntegrationTest,PostgresPersistenceTest,AuthIntegrationTest,AdminUserIntegrationTest,TeamIntegrationTest,ProjectIntegrationTest,TaskIntegrationTest,RefreshTokenCleanupIntegrationTest"
```

### Frontend Unit Tests

From `frontend/`:

```powershell
node --test src/utils/*.test.js
```

### Frontend Production Build

```powershell
npm run build
```

### Docker Build

From `backend/`:

```powershell
docker build -t worksphere-backend:local .
```

### Verified Results

#### Latest Automated Test & Build Results

| Verification | Result |
|---|---|
| Full backend Maven suite (`mvn -B test`) | 159 tests total, 0 failures, 0 errors, 37 skipped (`DB_URL` not configured for database-dependent tests in that run) |
| Focused `SecurityAuthorizationRulesTest` | 11 tests, 0 failures, 0 errors, 0 skipped |
| Frontend tests (`node --test src/utils/*.test.js`) | 33 passed, 0 failed, 0 skipped |
| Frontend production build (`npm run build`) | Successful |

*Note:* The 37 skipped backend tests are PostgreSQL integration tests that require `DB_URL` to be configured; they were skipped rather than executed in the latest Maven run.

#### Earlier Production & Container Verification (December 26, 2026)

| Verification | Result |
|---|---|
| Docker build (Google Asia-Pacific Maven Central mirror) | Passed |
| Forgot Password email delivery via Brevo HTTPS API | Verified |
| Password reset flow completion | Verified |
| Admin login using the newly reset password | Verified |
| Dynamic project progress (task toggled `IN_PROGRESS` → `DONE` and reverted) | Verified |

These results reflect manual verification runs rather than a continuously running CI pipeline.

---

## Deployment Architecture

WorkSphere is deployed using the following services:

| Service | Responsibility |
|---|---|
| Cloudflare Pages | React frontend hosting |
| Render | Spring Boot backend hosting |
| Neon | Managed PostgreSQL database |
| Brevo | Transactional password-reset email delivery |
| Google Cloud Maven mirror | Maven dependency resolution during Docker builds |
| GitHub | Source control and deployment source |

### Production Configuration

The backend runs as a Docker-based Spring Boot application.

The Docker build uses a dedicated Maven settings file:

```text
backend/maven-settings.xml
```

This configures Google's Asia-Pacific Maven Central mirror to improve dependency resolution reliability during container builds.

The Docker image uses:

- Eclipse Temurin Java 26.
- Maven 3.9 build stage.
- Separate Java 26 JRE runtime stage.
- Non-root runtime user.
- JVM memory settings tuned for smaller containers.
- Spring Boot Actuator health endpoints.

### Production Health Checks

```text
GET /actuator/health/liveness
GET /actuator/health/readiness
```

Liveness checks application health without requiring a database query. Readiness verifies database connectivity.

---

## Current Scope & Limitations

WorkSphere currently focuses on user management, team management, projects, tasks, authentication and password recovery.

The following capabilities are not currently implemented as backend features:

- Server-side pagination and search query parameters.
- Full edit/delete operations for users, teams and projects.
- Backend activity and audit-log APIs.
- System diagnostics APIs.
- Task completion timestamp and SLA tracking.

The frontend does not fabricate these values. Unsupported sections display appropriate empty or unavailable states.

---

## Documentation

| Document | Description |
|---|---|
| [Backend README](backend/README.md) | Backend configuration, authentication and API details |
| [Frontend README](frontend/README.md) | Frontend architecture, routing and development |
| [Architecture](docs/ARCHITECTURE.md) | System architecture and authentication flow |
| [Database Design](docs/DATABASE_DESIGN.md) | PostgreSQL schema and relationships |
| [Project Plan](docs/PROJECT_PLAN.md) | Project requirements and implementation scope |
| [Wireframes](docs/WIREFRAMES.md) | UI layouts and design references |
| [Postman Collection](docs/WorkSphere_API.postman_collection.json) | Importable API collection |

---

## Repository

**GitHub:** https://github.com/antarikshpahuja-git/WorkSphere_Week1_RNC

WorkSphere is developed and maintained as a full-stack software engineering project, with an emphasis on secure authentication, backend-driven functionality, database integrity, role-based authorization and production deployment.

**WorkSphere — One Workspace. Every Team. Every Project.**
