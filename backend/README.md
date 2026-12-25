# WorkSphere — Backend

Spring Boot `4.2.1` REST API for **WorkSphere**, built with Java `26`, Apache Maven, **PostgreSQL 17**, **Flyway**, **Spring Data JPA**, and **Spring Security** (BCrypt + HS256 JWT + rotating HttpOnly refresh cookies + CSRF).

---

## Requirements & Database Setup

- **Java JDK `26`** and **Apache Maven**
- **PostgreSQL `17`** running locally with a database named `worksphere` and a dedicated owner role (e.g., `worksphere_app`).
- **Flyway** (`classpath:db/migration/V1__init_schema.sql`) runs automatically on startup and seeds only the canonical `ADMIN`, `MANAGER`, and `EMPLOYEE` roles (no default users or sample data).
- Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate` and `spring.jpa.open-in-view=false`.

---

## Environment Variables

See [.env.example](.env.example) for a safe placeholder template. **Never commit real credentials or secrets.**

| Variable | Required | Default | Purpose |
| :--- | :---: | :--- | :--- |
| `DB_URL` | **Yes** | — | PostgreSQL JDBC URL (`jdbc:postgresql://localhost:5432/worksphere`) |
| `DB_USERNAME` | **Yes** | — | Database login username |
| `DB_PASSWORD` | **Yes** | — | Database login password |
| `JWT_SECRET` | **Yes** | — | Base64-encoded CSPRNG key (≥ 32 bytes / 256 bits) |
| `JWT_ACCESS_TTL_SECONDS` | No | `900` | Access JWT expiration (15 minutes) |
| `REFRESH_TOKEN_TTL_SECONDS` | No | `604800` | Refresh token expiration (7 days) |
| `REFRESH_TOKEN_REUSE_GRACE_SECONDS` | No | `5` | Bounded grace window for aborted rapid reload retries (`0` disables) |
| `APP_COOKIE_SECURE` | No | `true` | Keep `true` on HTTPS; set `false` only on plain `http://localhost` |
| `APP_COOKIE_SAMESITE` | No | `Lax` | `SameSite` attribute for `worksphere_refresh` and `XSRF-TOKEN` cookies |
| `APP_CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173,http://127.0.0.1:5173` | Comma-separated allow-list (`*` is rejected at startup) |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | First boot | `""` | Initial Admin email (ignored once any `ADMIN` exists) |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | First boot | `""` | Initial Admin password (≥ 12 chars); unset after first startup |
| `APP_BOOTSTRAP_ADMIN_NAME` | No | `WorkSphere Administrator` | Initial Admin display name |

---

## Run Locally

```powershell
cd backend
$env:DB_URL = "jdbc:postgresql://localhost:5432/worksphere"
$env:DB_USERNAME = "worksphere_app"
$env:DB_PASSWORD = "<your-local-password>"
$env:JWT_SECRET = "<base64-32-plus-byte-secret>"
$env:APP_COOKIE_SECURE = "false"
mvn spring-boot:run
```

The API listens on `http://localhost:8080`.

---

## Security & Authentication Architecture

- **Password Hashing:** `BCryptPasswordEncoder(12)` with explicit `DaoAuthenticationProvider` + `ProviderManager` (no self-registration, generic `401` on invalid/inactive/unknown credentials).
- **Access Tokens:** HS256 JWT via Nimbus JOSE+JWT (`iss=worksphere-api`, `sub=userId`, `jti`, `role`, `ver=tokenVersion`, `iat`, `exp`). `JwtAuthenticationFilter` verifies signature, issuer, expiry, **database `is_active`**, and **database `token_version`**, and populates authorities strictly from the database role on every request.
- **Refresh Tokens:** 32-byte CSPRNG opaque tokens sent as `worksphere_refresh` (`HttpOnly`, `Path=/api/auth`, `SameSite=${app.cookie.same-site}`, `Secure=${app.cookie.secure}`). Only SHA-256 hex hashes are stored in PostgreSQL `refresh_tokens`.
- **Rotation, Grace Recovery & Reuse Detection:** `AuthService.refresh()` locks the presented token row (`SELECT ... FOR UPDATE`). If an already-revoked token is replayed within `reuse-grace-seconds` (`5s` default), the user is active, `replaced_by_id != null`, and `findActiveByFamilyIdForUpdate` returns **exactly 1** unexpired active leaf reachable through the forward `replaced_by` chain, rotation proceeds cleanly from that active leaf. Otherwise (expired grace window, logout, deactivation, role change, broken chain, or >1 active leaf), the entire family is revoked, `token_version` is incremented, and `401` is returned (`noRollbackFor = RefreshTokenReuseException.class`).
- **CSRF:** `CookieCsrfTokenRepository.withHttpOnlyFalse()` (`XSRF-TOKEN` cookie at `Path=/`) + `CsrfTokenRequestAttributeHandler`. Enforced strictly on `POST /api/auth/refresh` and `POST /api/auth/logout` via `X-XSRF-TOKEN` header. Ignored on `POST /api/auth/login` (explicit credentials) and Bearer-authenticated resource endpoints (`/api/admin/**`, `/api/teams/**`, `/api/projects/**`, `/api/tasks/**`).
- **CORS:** Configured in `CorsConfig` with explicit origins, `allowCredentials(true)`, methods `GET,POST,PUT,PATCH,DELETE,OPTIONS`, headers `Authorization,Content-Type,Accept,X-XSRF-TOKEN`, exposed header `Location`.
- **Global Lock Ordering:** Consistent pessimistic locking order across services (`users → teams → projects → tasks`) with outer-join-free `FOR UPDATE` queries for PostgreSQL compatibility.
- **Error Responses:** `GlobalExceptionHandler`, `RestAuthEntryPoint`, and `RestAccessDeniedHandler` return structured `ApiError` JSON (`timestamp`, `status`, `error`, `message`, `path`, `fieldErrors`) for `400`, `401`, `403`, `404`, `409`, and `500` without leaking stack traces.

---

## REST API Endpoints (26 Total)

### Authentication (`/api/auth`)

| Method | Path | Auth / CSRF | Body | Response |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/auth/csrf` | Public | — | `200 OK` `{ headerName, parameterName }` + `XSRF-TOKEN` cookie |
| `POST` | `/api/auth/login` | Public (CSRF ignored) | `{ email, password }` | `200 OK` `AuthResponse` + `worksphere_refresh` cookie (`401` invalid/inactive) |
| `POST` | `/api/auth/refresh` | Refresh cookie + **`X-XSRF-TOKEN`** | — | `200 OK` `AuthResponse` + rotated cookie (`401` invalid/reused, `403` CSRF) |
| `POST` | `/api/auth/logout` | Cookie and/or Bearer + **`X-XSRF-TOKEN`** | — | `204 No Content` + cleared cookie (`403` CSRF) |
| `GET` | `/api/auth/me` | Bearer JWT | — | `200 OK` `UserProfileResponse` (`401`) |

### Admin User Management (`/api/admin/users` — `ADMIN` only)

| Method | Path | Body | Response |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/admin/users` | — | `200 OK` `AdminUserResponse[]` |
| `GET` | `/api/admin/users/{id}` | — | `200 OK` `AdminUserResponse` (`404`) |
| `POST` | `/api/admin/users` | `CreateUserRequest` (`fullName`, `email`, `password` 12–200 chars, `role`, optional `jobTitle`) | `201 Created` `AdminUserResponse` (`400`, `409`) |
| `PATCH` | `/api/admin/users/{id}/role` | `{ role }` (`ADMIN`/`MANAGER`/`EMPLOYEE`) | `200 OK` `AdminUserResponse` (revokes sessions; protects last active `ADMIN`) |
| `PATCH` | `/api/admin/users/{id}/status` | `{ active }` (`Boolean`) | `200 OK` `AdminUserResponse` (blocks self-deactivation & last active `ADMIN`) |

### Teams & Membership (`/api/teams`)

| Method | Path | Auth | Body | Response |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/teams` | `ADMIN` (all), `MANAGER` (managed) | — | `200 OK` `TeamResponse[]` |
| `GET` | `/api/teams/{id}` | `ADMIN`, owning `MANAGER` | — | `200 OK` `TeamResponse` (`403`, `404`) |
| `POST` | `/api/teams` | `ADMIN` | `CreateTeamRequest` (`name`, optional `description`, optional `managerId`) | `201 Created` `TeamResponse` (`400`, `409`) |
| `PATCH` | `/api/teams/{id}/manager` | `ADMIN` | `{ managerId }` (`Long \| null`) | `200 OK` `TeamResponse` (`400` inactive/non-MANAGER, `404`) |
| `GET` | `/api/teams/{id}/members` | `ADMIN`, owning `MANAGER` | — | `200 OK` `TeamMemberResponse[]` (`403`, `404`) |
| `POST` | `/api/teams/{id}/members` | `ADMIN` | `{ userId }` | `201 Created` `TeamMemberResponse` (`400` inactive, `409` duplicate) |
| `DELETE` | `/api/teams/{id}/members/{userId}` | `ADMIN` | — | `204 No Content` (`404`) |

### Projects (`/api/projects`)

| Method | Path | Auth | Body | Response |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/projects` | `ADMIN` (all), `MANAGER` (managed teams), `EMPLOYEE` (≥ 1 assigned task) | — | `200 OK` `ProjectResponse[]` |
| `GET` | `/api/projects/{id}` | `ADMIN`, owning `MANAGER`, assigned `EMPLOYEE` | — | `200 OK` `ProjectResponse` (`403`, `404`) |
| `POST` | `/api/projects` | `ADMIN`, owning `MANAGER` | `CreateProjectRequest` (`teamId`, `name`, optional `description`/`status`/`progress` 0–100/`startDate`/`endDate`) | `201 Created` `ProjectResponse` (`400`, `403`, `404`, `409`) |

### Tasks (`/api/tasks`)

| Method | Path | Auth | Body | Response |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/tasks` | `ADMIN` (all), `MANAGER` (managed teams), `EMPLOYEE` (assigned only) | — | `200 OK` `TaskResponse[]` (ordered by `id ASC`) |
| `GET` | `/api/tasks/{id}` | `ADMIN`, owning `MANAGER`, assigned `EMPLOYEE` | — | `200 OK` `TaskResponse` (`403`, `404`) |
| `POST` | `/api/tasks` | `ADMIN`, owning `MANAGER` | `CreateTaskRequest` | `201 Created` `TaskResponse` (`400`, `403`, `404`) |
| `PUT` | `/api/tasks/{id}` | `ADMIN`, owning `MANAGER` | `UpdateTaskRequest` (`projectId` immutable; `assignedToId: null` unassigns) | `200 OK` `TaskResponse` (`400`, `403`, `404`) |
| `PATCH` | `/api/tasks/{id}/status` | `ADMIN`, owning `MANAGER`, assigned `EMPLOYEE` | `{ status }` (`TODO`/`IN_PROGRESS`/`DONE`) | `200 OK` `TaskResponse` (`400`, `403`, `404`) |
| `DELETE` | `/api/tasks/{id}` | `ADMIN`, owning `MANAGER` | — | `204 No Content` (`403`, `404`) |

### Example Request (`POST /api/tasks`)

```json
{
  "projectId": 1,
  "assignedToId": 2,
  "title": "Implement API verification checklist",
  "description": "Verify CRUD and RBAC rules against PostgreSQL.",
  "priority": "HIGH",
  "status": "TODO",
  "dueDate": "2027-01-12"
}
```

### Example Response (`TaskResponse`)

```json
{
  "id": 10,
  "title": "Implement API verification checklist",
  "description": "Verify CRUD and RBAC rules against PostgreSQL.",
  "assignedTo": "Assigned User",
  "assignedToId": 2,
  "project": "Customer Portal",
  "projectId": 1,
  "teamId": 1,
  "createdById": 1,
  "createdByName": "Administrator",
  "priority": "HIGH",
  "status": "TODO",
  "dueDate": "2027-01-12",
  "createdAt": "2026-12-25T10:00:00Z",
  "updatedAt": "2026-12-25T10:00:00Z"
}
```

Allowed enum values:
- `role`: `ADMIN`, `MANAGER`, `EMPLOYEE`
- `project.status`: `PLANNING`, `ACTIVE`, `AT_RISK`, `COMPLETED`
- `task.priority`: `LOW`, `MEDIUM`, `HIGH`
- `task.status`: `TODO`, `IN_PROGRESS`, `DONE`
- Dates: ISO-8601 `YYYY-MM-DD`

---

## Testing

```powershell
# Unit & MockMvc tests (live PostgreSQL integration tests skip automatically if DB_URL is unset)
mvn clean test

# Live PostgreSQL integration suite (requires DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET)
mvn test "-Dtest=PostgresPersistenceTest,AuthIntegrationTest,AdminUserIntegrationTest,TeamIntegrationTest,ProjectIntegrationTest,TaskIntegrationTest"
```

Import [../docs/WorkSphere_API.postman_collection.json](../docs/WorkSphere_API.postman_collection.json) into Postman for manual endpoint verification.

---

## Operational Notes

- **Not yet configured for public production:** No `Dockerfile` or Maven Wrapper (`mvnw`), no `spring-boot-starter-actuator` health endpoint, no `server.forward-headers-strategy`, no rate limiting on auth endpoints, no Hikari pool tuning, no refresh-token pruning job, and no pagination on list endpoints.
- **No edit/delete endpoints exist** for users, teams, or projects; no activity-log, system-info, or task `completedAt`/SLA endpoints exist.
