# WorkSphere

**WorkSphere** is a role-based Project and Team Management Platform designed for **Administrators**, **Managers**, and **Employees**.

WorkSphere pairs a responsive React + Tailwind CSS single-page application with a Spring Boot 4 REST API backed by **PostgreSQL 17**, **Flyway migrations**, **Spring Data JPA**, and **Spring Security** with BCrypt password hashing, short-lived in-memory JWT access tokens, rotating HttpOnly refresh-token cookies (with a bounded 5-second grace window), CSRF protection, and strict server-side role- and ownership-based authorization.

---

## Platform Capabilities

- **Backend-Driven Authentication & Session Security:**
  - `POST /api/auth/login` verifies email and password against PostgreSQL using `BCryptPasswordEncoder(12)` (no self-registration, no default credentials).
  - Short-lived HS256 JWT access tokens (`900s` / 15 min default) stored strictly in React module memory.
  - Opaque cryptographically secure refresh tokens (`604800s` / 7 days default) persisted exclusively as SHA-256 hex hashes in PostgreSQL and sent in `HttpOnly`, `SameSite=Lax` (configurable) cookies scoped to `Path=/api/auth`.
  - Pessimistic-locked refresh-token rotation with reuse detection, `token_version` revocation, and a configurable bounded 5-second rotation grace window (`REFRESH_TOKEN_REUSE_GRACE_SECONDS`) to recover cleanly from rapid browser-aborted reloads without disabling rotation.
  - Cross-tab refresh coordination via the Web Locks API (`navigator.locks`) with per-tab single-flight deduplication and generation-based logout race guards.
  - Explicit CSRF protection (`XSRF-TOKEN` cookie + `X-XSRF-TOKEN` header) on cookie-authenticated endpoints (`/api/auth/refresh`, `/api/auth/logout`).
- **Role-Based Dashboards & Access Control:**
  - **Admin Dashboard (`/dashboard/admin`):** Live user/project/team KPIs, user provisioning and management (create, inspect, change role, activate/deactivate), team management (create, assign/change/remove manager, add/remove active members), cross-organization project creation and inspection.
  - **Manager Dashboard (`/dashboard/manager`):** Managed project KPIs and cards, project creation inside owned teams, live `Open Tasks` KPI, and live **Team Task Distribution** table calculated from `GET /api/tasks`.
  - **Employee Dashboard (`/dashboard/employee`):** Assigned project cards (projects containing ≥ 1 assigned task), personal task KPIs (`To Do`, `In Progress`, `Completed`), weighted progress, earliest upcoming open deadline, inline status updates, and read-only task detail modal.
  - **Unauthorized View (`/unauthorized`):** Clean `403 Access Denied` screen enforced alongside React `RoleGuard` and authoritative Spring Security / service-layer checks.
- **Live Kanban Board (`/kanban`):** Three-column workflow (`To Do`, `In Progress`, `Done`) backed directly by PostgreSQL via `/api/tasks`, with search, priority filter, ID-based project and assignee filters, inline status updates, loading/empty/error/retry states, and role-appropriate actions (`ADMIN`/`MANAGER`: create, edit, status, delete, details; `EMPLOYEE`: status update and read-only details).
- **Zero Frontend Mock Data:** Users, teams, projects, and tasks come exclusively from the Spring Boot API. Sections without backend endpoints (activity logs, system diagnostics, on-time SLA rates) display honest empty/unavailable states.

---

## Technology Stack

| Layer | Technology |
| :--- | :--- |
| **Frontend** | React `18.3.1`, Vite `6.0.7` (resolved `6.4.6`), JavaScript, Tailwind CSS `4.0.6`, React Router `6.28.1`, Axios `1.7.9`, Lucide React `0.469.0` |
| **Backend** | Java `26`, Spring Boot `4.2.1` (`webmvc`, `validation`, `data-jpa`, `flyway`, `security`), Nimbus JOSE+JWT `10.11.1`, Apache Maven |
| **Database** | PostgreSQL `17`, Flyway schema migrations (`V1__init_schema.sql`), Hibernate schema validation (`ddl-auto=validate`, `open-in-view=false`) |
| **Testing** | JUnit 5, Mockito, Spring Boot Test (`webmvc-test`, `security-test`), live PostgreSQL integration suite (`23` tests), Postman Collection v2.1 |
| **Tools** | VS Code, Node.js & npm, JDK 26, Maven, PostgreSQL 17 / pgAdmin, Postman, Git & GitHub |

---

## Architecture Overview

```mermaid
flowchart LR
    U["Admin / Manager / Employee"] --> FE["React + Vite SPA<br/>(AuthContext + RoleGuard)"]
    FE -- "Axios (withCredentials, Bearer JWT, X-XSRF-TOKEN)" --> SEC["Spring Security Filter Chain<br/>(CORS, CSRF, JwtAuthenticationFilter)"]
    SEC --> CTRL["REST Controllers<br/>(Auth, AdminUser, Team, Project, Task)"]
    CTRL --> SVC["Transactional Service Layer<br/>(RBAC, Ownership, Locking)"]
    SVC --> JPA["Spring Data JPA Repositories"]
    JPA --> DB[("PostgreSQL 17<br/>(Flyway V1 Schema)")]
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the full authentication, refresh-token, and layering diagram.

---

## Roles & Permissions Summary

| Capability | `ADMIN` | `MANAGER` | `EMPLOYEE` |
| :--- | :---: | :---: | :---: |
| Sign in / refresh / logout / view `/api/auth/me` | Yes | Yes | Yes |
| Manage users (`GET`, `POST`, role, active status) | Yes | — | — |
| Create teams, assign/change/remove team manager | Yes | — | — |
| Add/remove active team members | Yes | — | — |
| View teams and team members | All teams | Managed teams only | — |
| View projects | All projects | Projects in managed teams | Projects with ≥ 1 assigned task |
| Create projects | Any team | Managed teams only | — |
| List / view tasks | All tasks | Tasks in managed teams | Assigned tasks only |
| Create, edit (`PUT`), assign/unassign, delete tasks | Any project/team | Managed teams only | — |
| Update task status (`PATCH /api/tasks/{id}/status`) | Any task | Managed teams only | Assigned tasks only |

All authorization rules are enforced on the backend at URL, method (`@PreAuthorize`), and service/object layers.

---

## Project Structure

```text
WorkSphere/
├── frontend/                              # React + Vite + Tailwind CSS v4 SPA
│   ├── .env.example                       # VITE_API_BASE_URL template
│   ├── package.json
│   ├── vite.config.js
│   ├── public/                            # Static assets & favicon
│   └── src/
│       ├── components/
│       │   ├── admin/                     # CreateUserModal, CreateTeamModal, UserManagementSection, TeamManagementSection
│       │   ├── projects/                  # CreateProjectModal, ProjectDetailModal
│       │   ├── tasks/                     # TaskDetailModal
│       │   ├── ActivityFeed.jsx           # Reusable empty/unavailable activity card
│       │   ├── Badge.jsx, Logo.jsx, ProgressBar.jsx, StatCard.jsx
│       │   ├── CreateTaskModal.jsx        # Real create & edit task modal (immutable projectId)
│       │   ├── Header.jsx, Sidebar.jsx
│       │   ├── KanbanColumn.jsx, TaskCard.jsx, ProjectCard.jsx
│       ├── context/AuthContext.jsx        # Backend-driven auth & startup restore
│       ├── layouts/DashboardLayout.jsx
│       ├── pages/                         # LoginPage, UnauthorizedPage, Admin/Manager/EmployeeDashboard, KanbanBoardPage
│       ├── routes/AppRoutes.jsx           # RequireAuth, RoleGuard, auth loading gate
│       ├── services/api.js                # Axios instances, memory JWT, CSRF, single-flight + Web Locks refresh
│       ├── styles/index.css
│       └── utils/                         # taskMapper.js, userMapper.js
├── backend/                               # Java 26 + Spring Boot 4.2.1 + Maven
│   ├── .env.example                       # Environment variable template (no real secrets)
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/worksphere/
│       │   │   ├── WorkSphereApplication.java
│       │   │   ├── config/                # AdminBootstrapRunner, CorsConfig, GlobalExceptionHandler, SecurityConfig
│       │   │   ├── controller/            # Auth, AdminUser, Team, Project, Task controllers
│       │   │   ├── dto/                   # 18 validated request/response records
│       │   │   ├── entity/                # 6 JPA entities + ProjectStatus & RoleName enums
│       │   │   ├── exception/             # BadRequestException, ConflictException, ResourceNotFoundException
│       │   │   ├── model/                 # ApiError, Priority, TaskStatus
│       │   │   ├── repository/            # 6 Spring Data JPA repositories
│       │   │   ├── security/              # JWT, filter, handlers, UserDetails, TokenHashUtil, auth exceptions
│       │   │   └── service/               # Auth, AdminUser, Team, Project, Task services
│       │   └── resources/
│       │       ├── application.properties
│       │       └── db/migration/V1__init_schema.sql
│       └── test/
│           ├── java/com/worksphere/       # 6 PostgreSQL ITs + 2 MockMvc contract/security tests + 8 unit test classes
│           └── resources/application-test.properties
├── docs/
│   ├── PROJECT_PLAN.md
│   ├── ARCHITECTURE.md
│   ├── WIREFRAMES.md
│   ├── DATABASE_DESIGN.md
│   └── WorkSphere_API.postman_collection.json
├── .gitignore
└── README.md
```

---

## Local Setup

### Prerequisites
- **PostgreSQL 17** (running locally)
- **Java JDK 26** and **Apache Maven**
- **Node.js & npm**
- **Git** and *(optional)* **Postman**

### 1. PostgreSQL Setup
Create a local database named `worksphere` and a dedicated least-privilege login role (e.g., `worksphere_app`) owning the database. Flyway automatically creates the 7 tables and seeds the `ADMIN`, `MANAGER`, and `EMPLOYEE` roles on startup.

### 2. Backend Environment Variables
Copy placeholders from [backend/.env.example](backend/.env.example) into your local shell environment (never commit real secrets).

| Variable | Required | Default | Description |
| :--- | :---: | :--- | :--- |
| `DB_URL` | **Yes** | — | JDBC URL (local: `jdbc:postgresql://localhost:5432/worksphere`; **hosted PostgreSQL must include `?sslmode=require`**) |
| `DB_USERNAME` | **Yes** | — | PostgreSQL login username |
| `DB_PASSWORD` | **Yes** | — | PostgreSQL login password |
| `JWT_SECRET` | **Yes** | — | Base64-encoded random key (≥ 32 bytes / 256 bits) |
| `JWT_ACCESS_TTL_SECONDS` | No | `900` | Access JWT lifetime in seconds |
| `REFRESH_TOKEN_TTL_SECONDS` | No | `604800` | Refresh token lifetime in seconds |
| `REFRESH_TOKEN_REUSE_GRACE_SECONDS` | No | `5` | Bounded grace window for aborted rapid reloads (`0` disables) |
| `APP_COOKIE_SECURE` | No | `true` | Set `false` **only** on plain `http://localhost` |
| `APP_COOKIE_SAMESITE` | No | `Lax` | Refresh and CSRF cookie `SameSite` attribute |
| `APP_CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173,http://127.0.0.1:5173` | Comma-separated origins (wildcard `*` rejected) |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | First boot | `""` | One-time initial Admin email (only when 0 admins exist) |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | First boot | `""` | One-time initial Admin password (≥ 12 chars); unset after boot |
| `APP_BOOTSTRAP_ADMIN_NAME` | No | `WorkSphere Administrator` | Display name for bootstrapped Admin |

### 3. Start the Backend
```powershell
cd backend
$env:APP_COOKIE_SECURE = "false"
mvn spring-boot:run
```
API starts at `http://localhost:8080`. Keep `localhost` consistent between frontend and backend so cookies and CSRF work properly.

### 4. Start the Frontend
```powershell
cd frontend
npm install
npm run dev
```
*(Optional)* Copy `frontend/.env.example` to `frontend/.env.local` to override `VITE_API_BASE_URL` (default `http://localhost:8080/api`). Open `http://localhost:5173`.

---

## API Endpoint Overview

Base URL: `http://localhost:8080/api` (26 endpoints total)

- **Auth (`/api/auth`):** `GET /csrf`, `POST /login`, `POST /refresh`, `POST /logout`, `GET /me`
- **Admin Users (`/api/admin/users`):** `GET /`, `GET /{id}`, `POST /`, `PATCH /{id}/role`, `PATCH /{id}/status`
- **Teams (`/api/teams`):** `GET /`, `GET /{id}`, `POST /`, `PATCH /{id}/manager`, `GET /{id}/members`, `POST /{id}/members`, `DELETE /{id}/members/{userId}`
- **Projects (`/api/projects`):** `GET /`, `GET /{id}`, `POST /`
- **Tasks (`/api/tasks`):** `GET /`, `GET /{id}`, `POST /`, `PUT /{id}`, `PATCH /{id}/status`, `DELETE /{id}`

Detailed payloads, status codes, and rules are documented in [backend/README.md](backend/README.md) and [docs/WorkSphere_API.postman_collection.json](docs/WorkSphere_API.postman_collection.json).

---

## Testing

```powershell
# Backend unit + MockMvc tests (live PostgreSQL ITs run automatically when DB_URL/DB_USERNAME/DB_PASSWORD/JWT_SECRET are set)
cd backend
mvn clean test

# Run the 7 live PostgreSQL integration test classes explicitly
mvn test "-Dtest=PostgresPersistenceTest,AuthIntegrationTest,AdminUserIntegrationTest,TeamIntegrationTest,ProjectIntegrationTest,TaskIntegrationTest,RefreshTokenCleanupIntegrationTest"

# Frontend production build
cd ..\frontend
npm run build
```

Verified Stage 5.7 evidence: all **23** PostgreSQL integration tests passed (`0` failures, `0` errors, `0` skipped), 100 rapid browser refreshes stayed authenticated, logout followed by immediate refresh stayed logged out, and simultaneous reloads in two tabs stayed authenticated.

---

## Documentation Index

| Document | Description |
| :--- | :--- |
| [backend/README.md](backend/README.md) | Backend config, security details, all 26 endpoints & DTO examples |
| [frontend/README.md](frontend/README.md) | Frontend architecture, routes, AuthContext, CSRF & build commands |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | System architecture, auth & refresh-token lifecycle, folder layout & design system |
| [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) | Authoritative PostgreSQL ER diagram, 7-table schema & Flyway V1 reference |
| [docs/PROJECT_PLAN.md](docs/PROJECT_PLAN.md) | Requirements, implemented vs. planned features & verified permissions matrix |
| [docs/WIREFRAMES.md](docs/WIREFRAMES.md) | Wireframes matching the current UI and modals |
| [docs/WorkSphere_API.postman_collection.json](docs/WorkSphere_API.postman_collection.json) | Importable Postman v2.1 collection covering all 5 API groups |

---

## Current Limitations & Deployment Status

- **Production-readiness packaging completed (Phase 2A/2B), pending cloud provisioning & live verification:** Added `backend/Dockerfile` (Java 26, explicit `worksphere-backend-*.jar` check, non-root user, `-Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=64m -Xss512k`, `TOMCAT_THREADS_MAX=25`), `backend/.dockerignore`, Spring Boot Actuator (`/actuator/health`, `/actuator/health/liveness` for Render probes without DB ping, `/actuator/health/readiness` with `db`, details hidden), `server.forward-headers-strategy=framework`, Hikari pool tuning (`5`/`1`), single-instance auth rate limiting (`429`), `400`/`405`/`409` exception handlers, scheduled expired/long-revoked refresh-token cleanup, CSP/`Referrer-Policy`/`Permissions-Policy` headers, Cloudflare Pages `public/_redirects` + `public/_headers` + `functions/api/[[path]].js` same-origin proxy, production `/api` URL resolution, cold-start timeout handling (`70s` auth / `15s` API), and a top-level React `ErrorBoundary`.
- **Remaining before/during live deployment:** Provision Neon Free Postgres, Render Free Web Service, and Cloudflare Pages (with `BACKEND_ORIGIN` set); run Docker build in a Docker-capable environment; verify live Cloudflare Pages Functions `Set-Cookie` forwarding and Render cold-start timing; consider edge rate limiting (Cloudflare/WAF) since backend rate limiting is single-instance and proxy egress IPs may be shared; plan a dedicated `react-router-dom` `7.x` migration (current `6.30.6` advisories are not exploitable in this client-only `BrowserRouter` SPA with allowlisted internal routes).
- **Missing backend capabilities (not faked in UI):** No server-side pagination/search query params, no edit/delete endpoints for users/teams/projects, no self-service password reset, no activity/audit-log API, no system diagnostics API, and no task `completedAt` / SLA tracking.
- **No frontend automated test suite** is installed (`npm run build` validates bundling only).
