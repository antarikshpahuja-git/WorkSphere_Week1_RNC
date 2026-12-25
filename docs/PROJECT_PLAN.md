# WorkSphere — Project Plan & Requirements Specification

**Project Type:** Role-Based Project & Team Management Platform  
**Status:** Full-Stack Implementation Complete (Pre-Deployment Hardening Pending)  
**Stack:** React 18 (Vite 6, Tailwind CSS v4, React Router v6, Axios) · Java 26 / Spring Boot 4.2.1 (Spring Security, Spring Data JPA, Flyway, Maven) · PostgreSQL 17

---

## 1. Executive Summary

**WorkSphere** is a role-based project and team management platform enabling **Administrators**, **Managers**, and **Employees** to manage users, teams, projects, and tasks through authenticated, role-scoped dashboards and a live Kanban board backed by PostgreSQL.

---

## 2. Problem Statement & Solution

Fragmented tracking across spreadsheets, chat threads, and ad-hoc lists obscures project ownership, deadlines, and role boundaries. WorkSphere centralizes teams, projects, and tasks behind a single PostgreSQL-backed API with genuine backend authentication and role/ownership enforcement:

- **Administrators** govern user accounts, roles, activation status, teams, team managers, team membership, and all projects/tasks.
- **Managers** manage projects and tasks within teams assigned to them and inspect live task distribution per assignee.
- **Employees** view projects containing their assigned tasks, track deadlines and weighted progress, and update task status.

---

## 3. Verified Roles & Permissions Matrix

All rules below match the actual Spring Security configuration, `@PreAuthorize` annotations, and service-layer checks.

| Capability | `ADMIN` | `MANAGER` | `EMPLOYEE` |
| :--- | :---: | :---: | :---: |
| Sign in / refresh / logout / `GET /api/auth/me` | Yes | Yes | Yes |
| List / inspect users (`/api/admin/users`) | Yes | — | — |
| Create users (`POST /api/admin/users`) | Yes | — | — |
| Change user roles / activate or deactivate users | Yes *(last-admin & self-deactivate protected)* | — | — |
| View teams and team members | All teams | Managed teams only | — |
| Create teams | Yes | — | — |
| Assign / change / remove team manager | Yes | — | — |
| Add / remove active team members | Yes | — | — |
| View projects | All projects | Projects in managed teams | Projects with ≥ 1 assigned task |
| Create projects | Any team | Managed teams only | — |
| List / view tasks | All tasks | Tasks in managed teams | Assigned tasks only |
| Create / edit (`PUT`) / assign / unassign / delete tasks | Any project/team | Managed teams only | — |
| Update task status (`PATCH /api/tasks/{id}/status`) | Any task | Managed teams only | Assigned tasks only |

*Note: There is no public self-registration and no `project_members` table. Task assignees must be active members of the project's owning team.*

---

## 4. Implementation Status

### Implemented Features
- **PostgreSQL 17 Persistence & Flyway V1:** 7 normalized tables (`roles`, `users`, `refresh_tokens`, `teams`, `team_members`, `projects`, `tasks`), canonical role seeding only, Hibernate `ddl-auto=validate`, `open-in-view=false`.
- **Authentication & Session Security:**
  - `BCryptPasswordEncoder(12)` login with generic `401` responses.
  - Controlled one-time `ADMIN` provisioning via `AdminBootstrapRunner` and environment variables.
  - In-memory HS256 JWT access tokens (`15m` default) verified against DB `is_active`, `token_version`, and role on every request.
  - SHA-256-hashed opaque refresh tokens (`7d` default) in `HttpOnly` cookie with pessimistic-locked rotation, reuse detection, `token_version` revocation, and a bounded `5s` rotation grace window.
  - Cross-tab refresh locking (`navigator.locks`) and per-tab single-flight deduplication (`restoreSessionOnce` + `authGeneration`).
  - Explicit CSRF (`XSRF-TOKEN` / `X-XSRF-TOKEN`) on `/api/auth/refresh` and `/api/auth/logout`.
- **Admin User Management:** List, view details, create, change role, and activate/deactivate users with session revocation and last-active-ADMIN/self-deactivation safeguards.
- **Teams & Manager Assignment:** List/view teams and members, create teams, assign/change/remove team manager (`PATCH /api/teams/{id}/manager`), add/remove active team members with global `users → teams` lock ordering.
- **Projects Management:** Role-scoped listing/details and creation (`ADMIN` and owning `MANAGER`) with case-insensitive uniqueness per team, `progress` (0–100), and date range validation.
- **Tasks & Live Kanban Integration:** Full CRUD + dedicated status endpoint (`GET`, `GET /{id}`, `POST`, `PUT` immutable `projectId`, `PATCH /{id}/status`, `DELETE`), single optional active team-member assignee, live Kanban board (`To Do`, `In Progress`, `Done`) with search/priority/project/assignee filters, role-scoped UI, and create/edit/detail modals.
- **Zero Frontend Mock Data:** All mock datasets removed; unavailable features display honest empty/unavailable states.
- **Stage 5.7 Verification:** All 23 live PostgreSQL integration tests passed (`0` failures, `0` errors, `0` skipped); 100 rapid browser refreshes stayed authenticated; logout followed by immediate refresh stayed logged out; simultaneous two-tab reloads stayed authenticated.

### Partially Implemented / Deferred Features
- **Manager Team Performance:** Displays real per-assignee task counts (`Done`, `In Progress`, `To Do`, `Total`) from `GET /api/tasks`; on-time SLA rate and capacity/workload ratings are unavailable because `tasks` has no `completed_at` timestamp or capacity model.
- **Production Packaging & Hardening (Stage 6.2+):** `Dockerfile`, Maven Wrapper (`mvnw`), `/actuator/health`, `server.forward-headers-strategy`, Hikari pool tuning, SPA rewrite rules, auth rate limiting, refresh-token pruning job, security headers (CSP/Referrer-Policy), cross-origin CSRF/cookie deployment strategy, React `ErrorBoundary`, and `react-router-dom` upgrade.

### Future Enhancements (Not Implemented)
- Edit/delete endpoints for users, teams, and projects.
- Self-service password reset / change-password endpoints.
- Server-side pagination, sorting, and filtering query parameters.
- Persistent activity/audit-log table and API.
- System diagnostics endpoint.
- Task comments, attachments, notifications, and drag-and-drop Kanban.
- Automated frontend tests (Vitest / Playwright) and CI/CD pipeline.

---

## 5. Functional Requirements Status

| ID | Requirement | Status |
| :--- | :--- | :--- |
| FR-01 | Responsive email/password login UI with validation and password toggle | **Implemented** |
| FR-02 | Spring Security + BCrypt + JWT + refresh cookie + CSRF auth service | **Implemented** |
| FR-03 | Protected routes, `RoleGuard`, `/unauthorized`, and auth loading gate | **Implemented** |
| FR-04 | Admin user provisioning, role updates, activation/deactivation | **Implemented** |
| FR-05 | Team creation, manager assignment, and active member management | **Implemented** |
| FR-06 | Role-scoped project listing, details, and creation | **Implemented** |
| FR-07 | Full PostgreSQL Task CRUD (`GET`, `GET /{id}`, `POST`, `PUT`, `PATCH /status`, `DELETE`) | **Implemented** |
| FR-08 | Live 3-column Kanban board with filters and role-appropriate actions | **Implemented** |
| FR-09 | PostgreSQL 17 + Flyway V1 schema (`7` tables) | **Implemented** |
| FR-10 | Activity feed / audit log API | **Future** |
| FR-11 | Server-side pagination & task completion SLA tracking | **Future** |
| FR-12 | Production deployment packaging, rate limiting & health checks | **Planned (Stage 6.2+)** |

---

## 6. Non-Functional Requirements

- **Security:** Stateless JWT auth, BCrypt(12), SHA-256 refresh hashes, CSRF on cookie auth endpoints, strict CORS allow-list, parameterized JPQL (SQLi-safe), generic `401` responses, `.env*` and logs excluded via `.gitignore`.
- **Reliability:** Pessimistic row locking with global `users → teams → projects → tasks` ordering, 5s refresh rotation grace window, cross-tab Web Locks, structured `ApiError` JSON responses.
- **Responsiveness:** Desktop (`>= 1024px`) persistent sidebar and mobile drawer layout using Tailwind CSS v4.
- **Maintainability:** Layered backend architecture, reusable React components/modals, validated DTOs, zero mock fallbacks.
- **Zero-Cost Constraint:** Built exclusively with free/open-source tooling (PostgreSQL 17, Spring Boot, React, Vite, Maven, npm).
