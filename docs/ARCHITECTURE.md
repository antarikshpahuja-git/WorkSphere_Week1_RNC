# WorkSphere — System Architecture & Folder Structure

This document describes the **actual implemented architecture**, authentication lifecycle, REST API surface, repository layout, and UI design system for **WorkSphere**.

---

## 1. High-Level Architecture

WorkSphere is a decoupled **React SPA + Spring Boot REST API + PostgreSQL 17** application.

```mermaid
flowchart LR
    U["Users: Admin / Manager / Employee"] --> FE["React 18 + Vite SPA<br/>(Tailwind v4, React Router v6)"]
    subgraph Frontend["Frontend (frontend/src)"]
        FE --> AC["AuthContext + RoleGuard"]
        AC --> API["Axios Clients (api.js)<br/>api + bare authClient"]
    end
    API -- "HTTPS/HTTP JSON<br/>Authorization: Bearer JWT<br/>HttpOnly Cookie + X-XSRF-TOKEN" --> SEC["Spring Security Filter Chain<br/>(CORS, CSRF, JwtAuthenticationFilter)"]
    subgraph Backend["Backend (backend/src)"]
        SEC --> CTRL["REST Controllers<br/>Auth / AdminUser / Team / Project / Task"]
        CTRL --> SVC["Transactional Services<br/>(RBAC, Ownership, Locking)"]
        SVC --> REPO["Spring Data JPA Repositories"]
    end
    REPO --> DB[("PostgreSQL 17<br/>(Flyway V1 Schema)")]
    FLY["Flyway Migrations<br/>(V1__init_schema.sql)"] -. "Runs on startup" .-> DB
```

### Architectural Principles
- **Authoritative Backend Security:** Frontend route guards (`RoleGuard`) and UI visibility improve UX only; every endpoint and object-level permission is enforced in Spring Security, `@PreAuthorize`, and the service layer.
- **Zero Mock Data:** All users, teams, projects, and tasks come live from PostgreSQL. Unavailable metrics (activity logs, system diagnostics, SLA/on-time rate) render honest unavailable states.
- **Consistent Lock Ordering:** Pessimistic locking follows strict global hierarchy (`users → teams → projects → tasks`) with outer-join-free `SELECT ... FOR UPDATE` queries for PostgreSQL safety.
- **Separation of Concerns:** `controller → service → repository → entity`, with explicit validated Java `record` DTOs and centralized `ApiError` exception handling.

---

## 2. Authentication & Refresh-Token Lifecycle

```mermaid
sequenceDiagram
    participant B as Browser (React + api.js)
    participant S as Spring Security / AuthController
    participant A as AuthService
    participant DB as PostgreSQL (users, refresh_tokens)

    Note over B,DB: 1. Sign In
    B->>S: POST /api/auth/login { email, password }
    S->>A: DaoAuthenticationProvider (BCrypt cost 12)
    A->>DB: Load user + role; insert SHA-256 refresh hash
    S-->>B: 200 OK { accessToken, user } + Set-Cookie: worksphere_refresh (HttpOnly)
    B->>B: Store accessToken in JS module memory only
    B->>S: GET /api/auth/csrf (warm up XSRF-TOKEN cookie)

    Note over B,DB: 2. Authenticated Resource Call
    B->>S: GET /api/tasks (Authorization: Bearer JWT)
    S->>DB: Verify JWT sig/exp + DB is_active + DB token_version + DB role
    S-->>B: 200 OK TaskResponse[]

    Note over B,DB: 3. Refresh Rotation (Reload / 401 Retry)
    B->>B: Deduplicate via refreshPromise (tab) + Web Locks (cross-tab)
    B->>S: POST /api/auth/refresh (Cookie: worksphere_refresh + X-XSRF-TOKEN)
    S->>A: SELECT token FOR UPDATE
    alt Token active & unexpired
        A->>DB: Insert T_{n+1}, revoke T_n, link replaced_by_id = T_{n+1}
        S-->>B: 200 OK { accessToken, user } + Set-Cookie: T_{n+1}
    else Token revoked within 5s grace window & single unexpired active leaf reachable
        A->>DB: Lock active leaf, rotate leaf -> T_{n+2}
        S-->>B: 200 OK { accessToken, user } + Set-Cookie: T_{n+2}
    else Reuse outside grace / logged out / inactive / inconsistent chain
        A->>DB: revokeFamily() + user.token_version++ (noRollbackFor commits)
        S-->>B: 401 Unauthorized + clear worksphere_refresh cookie
    end

    Note over B,DB: 4. Logout
    B->>S: POST /api/auth/logout (Cookie + Bearer snapshot + X-XSRF-TOKEN)
    A->>DB: revokeFamily() + revokeAllForUser() + token_version++
    S-->>B: 204 No Content + clear worksphere_refresh cookie
```

### Key Security Details
- **Access JWT:** HS256 (`nimbus-jose-jwt`), 15-minute default (`900s`), stored strictly in memory (never `localStorage`/`sessionStorage`).
- **Refresh Cookie:** `worksphere_refresh` (`HttpOnly`, `Path=/api/auth`, `SameSite=Lax` default, `Secure=true` default). Only SHA-256 hex hashes exist in PostgreSQL.
- **CSRF:** `CookieCsrfTokenRepository.withHttpOnlyFalse()` (`XSRF-TOKEN` at `Path=/`), enforced strictly on `POST /api/auth/refresh` and `POST /api/auth/logout`.
- **Admin Bootstrap:** `AdminBootstrapRunner` provisions an initial `ADMIN` only when `0` admin rows exist and both `APP_BOOTSTRAP_ADMIN_EMAIL` and `APP_BOOTSTRAP_ADMIN_PASSWORD` (≥ 12 chars) are supplied.

---

## 3. Repository Folder Structure

```text
WorkSphere/
├── frontend/
│   ├── .env.example
│   ├── index.html
│   ├── package.json
│   ├── vite.config.js
│   ├── public/
│   └── src/
│       ├── App.jsx
│       ├── main.jsx
│       ├── components/
│       │   ├── admin/
│       │   │   ├── CreateTeamModal.jsx
│       │   │   ├── CreateUserModal.jsx
│       │   │   ├── TeamManagementSection.jsx
│       │   │   └── UserManagementSection.jsx
│       │   ├── projects/
│       │   │   ├── CreateProjectModal.jsx
│       │   │   └── ProjectDetailModal.jsx
│       │   ├── tasks/
│       │   │   └── TaskDetailModal.jsx
│       │   ├── ActivityFeed.jsx
│       │   ├── Badge.jsx
│       │   ├── CreateTaskModal.jsx
│       │   ├── Header.jsx
│       │   ├── KanbanColumn.jsx
│       │   ├── Logo.jsx
│       │   ├── ProgressBar.jsx
│       │   ├── ProjectCard.jsx
│       │   ├── Sidebar.jsx
│       │   ├── StatCard.jsx
│       │   └── TaskCard.jsx
│       ├── context/AuthContext.jsx
│       ├── layouts/DashboardLayout.jsx
│       ├── pages/
│       │   ├── AdminDashboard.jsx
│       │   ├── EmployeeDashboard.jsx
│       │   ├── KanbanBoardPage.jsx
│       │   ├── LoginPage.jsx
│       │   ├── ManagerDashboard.jsx
│       │   └── UnauthorizedPage.jsx
│       ├── routes/AppRoutes.jsx
│       ├── services/api.js
│       ├── styles/index.css
│       └── utils/
│           ├── taskMapper.js
│           └── userMapper.js
├── backend/
│   ├── .env.example
│   ├── pom.xml
│   ├── README.md
│   └── src/
│       ├── main/
│       │   ├── java/com/worksphere/
│       │   │   ├── WorkSphereApplication.java
│       │   │   ├── config/                # AdminBootstrapRunner, CorsConfig, GlobalExceptionHandler, SecurityConfig
│       │   │   ├── controller/            # AuthController, AdminUserController, TeamController, ProjectController, TaskController
│       │   │   ├── dto/                   # 18 request/response records
│       │   │   ├── entity/                # ProjectEntity, ProjectStatus, RefreshTokenEntity, RoleEntity, RoleName, TaskEntity, TeamEntity, UserEntity
│       │   │   ├── exception/             # BadRequestException, ConflictException, ResourceNotFoundException
│       │   │   ├── model/                 # ApiError, Priority, TaskStatus
│       │   │   ├── repository/            # ProjectRepository, RefreshTokenRepository, RoleRepository, TaskJpaRepository, TeamRepository, UserRepository
│       │   │   ├── security/              # AuthenticatedUser, CustomUserDetailsService, InvalidRefreshTokenException, JwtAuthenticationFilter, JwtService, RefreshTokenReuseException, RestAccessDeniedHandler, RestAuthEntryPoint, TokenHashUtil
│       │   │   └── service/               # AdminUserService, AuthService, ProjectService, TaskService, TeamService
│       │   └── resources/
│       │       ├── application.properties
│       │       └── db/migration/V1__init_schema.sql
│       └── test/
│           ├── java/com/worksphere/
│           │   ├── AdminUserIntegrationTest.java
│           │   ├── AuthIntegrationTest.java
│           │   ├── PostgresPersistenceTest.java
│           │   ├── ProjectIntegrationTest.java
│           │   ├── SecurityAuthorizationRulesTest.java
│           │   ├── TaskControllerTest.java
│           │   ├── TaskIntegrationTest.java
│           │   ├── TeamIntegrationTest.java
│           │   ├── config/                # AdminBootstrapRunnerTest, GlobalExceptionHandlerTest, SecurityConfigAuthManagerTest
│           │   ├── security/JwtServiceTest.java
│           │   └── service/               # AdminUser, Auth, Project, Task, Team service tests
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

## 4. REST API Contract Summary

Base URL (local): `http://localhost:8080/api`. All endpoints except `/api/auth/csrf`, `/api/auth/login`, `/api/auth/refresh`, and `/api/auth/logout` require `Authorization: Bearer <accessToken>`.

| Group | Endpoints |
| :--- | :--- |
| **Auth** | `GET /auth/csrf`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me` |
| **Admin Users** | `GET /admin/users`, `GET /admin/users/{id}`, `POST /admin/users`, `PATCH /admin/users/{id}/role`, `PATCH /admin/users/{id}/status` |
| **Teams** | `GET /teams`, `GET /teams/{id}`, `POST /teams`, `PATCH /teams/{id}/manager`, `GET /teams/{id}/members`, `POST /teams/{id}/members`, `DELETE /teams/{id}/members/{userId}` |
| **Projects** | `GET /projects`, `GET /projects/{id}`, `POST /projects` |
| **Tasks** | `GET /tasks`, `GET /tasks/{id}`, `POST /tasks`, `PUT /tasks/{id}`, `PATCH /tasks/{id}/status`, `DELETE /tasks/{id}` |

See [backend/README.md](../backend/README.md) for complete request/response schemas, validation rules, and HTTP status codes.

---

## 5. UI Design System

### Color Palette
| Token | Hex | Usage |
| :--- | :--- | :--- |
| Primary Indigo | `#4F46E5` | Primary buttons, active navigation highlight, brand accent |
| Primary Hover | `#4338CA` | Interactive hover states |
| Slate Dark | `#0F172A` | Primary headings, high-emphasis text, sidebar surface |
| Slate Body | `#334155` | Body copy and table cells |
| Slate Muted | `#64748B` | Captions, metadata, placeholders |
| Surface Light | `#F8FAFC` | Application background canvas |
| Card White | `#FFFFFF` | Cards, Kanban items, top header |
| Border Subtle | `#E2E8F0` | Dividers, card outlines, input borders |
| Success Emerald | `#10B981` | `Done` / `Active` / positive indicators |
| Warning Amber | `#F59E0B` | `In Progress` / `Medium` priority |
| Danger Rose | `#EF4444` | `High` priority, `At Risk`, errors, destructive actions |

### Typography & Layout
- **Font Family:** `Inter` (loaded in `frontend/index.html`) with system sans-serif fallback.
- **Responsive Shell:** Collapsible mobile drawer sidebar (`< 1024px`), persistent desktop sidebar (`>= 1024px`), sticky top header with role badge and account menu.
