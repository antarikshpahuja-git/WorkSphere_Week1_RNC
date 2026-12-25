# WorkSphere — Database Design & ER Diagram

**RDBMS:** PostgreSQL `17`  
**Schema Management:** Flyway (`backend/src/main/resources/db/migration/V1__init_schema.sql`)  
**ORM Mode:** Spring Data JPA / Hibernate (`ddl-auto=validate`, `open-in-view=false`, `jdbc.time_zone=UTC`)

> This document reflects the **exact live PostgreSQL schema** created and validated by `V1__init_schema.sql`. Nonexistent legacy draft tables (`project_members`, `activity_logs`) have been removed.

---

## 1. Entity–Relationship (ER) Diagram

The live schema contains **7 tables**: `roles`, `users`, `refresh_tokens`, `teams`, `team_members`, `projects`, and `tasks`.

```mermaid
erDiagram
    ROLES ||--o{ USERS : "assigned to"
    USERS ||--o{ REFRESH_TOKENS : "owns"
    REFRESH_TOKENS |o--o{ REFRESH_TOKENS : "replaced by"
    USERS |o--o{ TEAMS : "manages"
    USERS ||--o{ TEAM_MEMBERS : "belongs to"
    TEAMS ||--o{ TEAM_MEMBERS : "has"
    TEAMS ||--o{ PROJECTS : "owns"
    PROJECTS ||--o{ TASKS : "contains"
    USERS |o--o{ TASKS : "assigned"
    USERS |o--o{ TASKS : "created"

    ROLES {
        bigserial id PK
        varchar_30 name UK "CHECK: ADMIN, MANAGER, EMPLOYEE"
        varchar_255 description "nullable"
        timestamptz created_at
    }

    USERS {
        bigserial id PK
        varchar_120 full_name
        varchar_180 email UK "CHECK: email = LOWER(email)"
        varchar_255 password_hash
        bigint role_id FK
        varchar_100 job_title "nullable"
        boolean is_active "DEFAULT TRUE"
        integer token_version "DEFAULT 0, CHECK >= 0"
        timestamptz created_at
        timestamptz updated_at
    }

    REFRESH_TOKENS {
        bigserial id PK
        bigint user_id FK "ON DELETE CASCADE"
        uuid family_id
        varchar_64 token_hash UK "SHA-256 hex"
        timestamptz expires_at
        boolean revoked "DEFAULT FALSE"
        timestamptz revoked_at "nullable"
        bigint replaced_by_id FK "nullable, ON DELETE SET NULL"
        timestamptz created_at
    }

    TEAMS {
        bigserial id PK
        varchar_100 name UK
        varchar_255 description "nullable"
        bigint manager_id FK "nullable, ON DELETE SET NULL"
        timestamptz created_at
    }

    TEAM_MEMBERS {
        bigint team_id PK_FK "ON DELETE CASCADE"
        bigint user_id PK_FK "ON DELETE CASCADE"
        timestamptz joined_at
    }

    PROJECTS {
        bigserial id PK
        varchar_150 name
        text description "nullable"
        bigint team_id FK "ON DELETE RESTRICT"
        varchar_20 status "CHECK: PLANNING, ACTIVE, AT_RISK, COMPLETED"
        integer progress "DEFAULT 0, CHECK 0..100"
        date start_date "nullable"
        date end_date "nullable"
        timestamptz created_at
        timestamptz updated_at
    }

    TASKS {
        bigserial id PK
        varchar_160 title
        text description "NOT NULL DEFAULT ''"
        bigint project_id FK "ON DELETE CASCADE"
        bigint assigned_to_id FK "nullable, ON DELETE SET NULL"
        bigint created_by_id FK "nullable, ON DELETE SET NULL"
        varchar_10 priority "CHECK: LOW, MEDIUM, HIGH"
        varchar_20 status "CHECK: TODO, IN_PROGRESS, DONE"
        date due_date "NOT NULL"
        timestamptz created_at
        timestamptz updated_at
    }
```

---

## 2. Table Definitions & Constraints

### 2.1 `roles`
Canonical platform roles seeded by `V1__init_schema.sql` (`ADMIN`, `MANAGER`, `EMPLOYEE`).

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Role identifier |
| `name` | `VARCHAR(30)` | `NOT NULL UNIQUE`, `CHECK (name IN ('ADMIN', 'MANAGER', 'EMPLOYEE'))` | Role code |
| `description` | `VARCHAR(255)` | `NULL` | Role summary |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp |

### 2.2 `users`
User accounts for administrators, managers, and employees.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | User identifier |
| `full_name` | `VARCHAR(120)` | `NOT NULL` | Display name |
| `email` | `VARCHAR(180)` | `NOT NULL UNIQUE`, `CHECK (email = LOWER(email))` | Normalized lowercase login email |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | BCrypt hash (cost 12) |
| `role_id` | `BIGINT` | `NOT NULL FK → roles(id)` | Assigned system role |
| `job_title` | `VARCHAR(100)` | `NULL` | Optional job title |
| `is_active` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | Account activation status |
| `token_version` | `INTEGER` | `NOT NULL DEFAULT 0`, `CHECK (token_version >= 0)` | Incremented on logout, role change, deactivation, or token reuse |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Last update timestamp (maintained by JPA `@PreUpdate`) |

Index: `idx_users_role_id` on `users(role_id)`.

### 2.3 `refresh_tokens`
SHA-256 hashes of opaque refresh tokens supporting rotation, family reuse detection, and bounded 5-second grace recovery. Plaintext tokens are never persisted.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Token row identifier |
| `user_id` | `BIGINT` | `NOT NULL FK → users(id) ON DELETE CASCADE` | Owning user |
| `family_id` | `UUID` | `NOT NULL` | Session rotation chain identifier |
| `token_hash` | `VARCHAR(64)` | `NOT NULL UNIQUE` | SHA-256 hex digest of raw refresh token |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Expiration timestamp (default +7 days) |
| `revoked` | `BOOLEAN` | `NOT NULL DEFAULT FALSE` | Revocation flag |
| `revoked_at` | `TIMESTAMPTZ` | `NULL` | Timestamp when revoked/rotated (used for grace window check) |
| `replaced_by_id` | `BIGINT` | `NULL FK → refresh_tokens(id) ON DELETE SET NULL` | Forward link to rotated replacement token (`NULL` on active leaf or non-rotation revocation) |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp |

Indexes: `idx_refresh_tokens_user_id`, `idx_refresh_tokens_family_id`, `idx_refresh_tokens_expires_at`.

### 2.4 `teams`
Organizational teams optionally overseen by a `MANAGER`.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Team identifier |
| `name` | `VARCHAR(100)` | `NOT NULL UNIQUE` | Team name (checked case-insensitively in service layer) |
| `description` | `VARCHAR(255)` | `NULL` | Optional team description |
| `manager_id` | `BIGINT` | `NULL FK → users(id) ON DELETE SET NULL` | Assigned active `MANAGER` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp |

Index: `idx_teams_manager_id` on `teams(manager_id)`.

### 2.5 `team_members` *(Junction Table)*
Many-to-many membership between `teams` and `users`. Only active users may be added; only `ADMIN` may mutate membership.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `team_id` | `BIGINT` | `PRIMARY KEY`, `FK → teams(id) ON DELETE CASCADE` | Team reference |
| `user_id` | `BIGINT` | `PRIMARY KEY`, `FK → users(id) ON DELETE CASCADE` | User reference |
| `joined_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Membership timestamp |

Index: `idx_team_members_user_id` on `team_members(user_id)`.

### 2.6 `projects`
Initiatives owned by a team. Project manager ownership is derived through `projects.team_id → teams.manager_id` (there is no separate `manager_id` column on `projects`).

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Project identifier |
| `name` | `VARCHAR(150)` | `NOT NULL` | Project name (`UNIQUE (team_id, name)`) |
| `description` | `TEXT` | `NULL` | Optional project scope |
| `team_id` | `BIGINT` | `NOT NULL FK → teams(id) ON DELETE RESTRICT` | Owning team |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'ACTIVE'`, `CHECK (status IN ('PLANNING', 'ACTIVE', 'AT_RISK', 'COMPLETED'))` | Project lifecycle status |
| `progress` | `INTEGER` | `NOT NULL DEFAULT 0`, `CHECK (progress >= 0 AND progress <= 100)` | Persisted completion percentage |
| `start_date` | `DATE` | `NULL` | Optional start date |
| `end_date` | `DATE` | `NULL` | Optional end date (`>= start_date` validated in service) |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Last update timestamp |

Unique constraint: `uq_projects_team_name (team_id, name)`.  
Index: `idx_projects_team_id` on `projects(team_id)`.

### 2.7 `tasks`
Work items belonging to a project and optionally assigned to one active member of the project's team.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Task identifier |
| `title` | `VARCHAR(160)` | `NOT NULL` | Concise task title |
| `description` | `TEXT` | `NOT NULL DEFAULT ''` | Task description |
| `project_id` | `BIGINT` | `NOT NULL FK → projects(id) ON DELETE CASCADE` | Parent project (immutable on update) |
| `assigned_to_id` | `BIGINT` | `NULL FK → users(id) ON DELETE SET NULL` | Single optional assignee |
| `created_by_id` | `BIGINT` | `NULL FK → users(id) ON DELETE SET NULL` | Authenticated creator |
| `priority` | `VARCHAR(10)` | `NOT NULL DEFAULT 'MEDIUM'`, `CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH'))` | Task priority |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'TODO'`, `CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE'))` | Kanban column status |
| `due_date` | `DATE` | `NOT NULL` | Required ISO-8601 due date |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Last update timestamp |

Indexes: `idx_tasks_project_status (project_id, status)`, `idx_tasks_assigned_due (assigned_to_id, due_date)`.

---

## 3. Relationship Summary

| Relationship | Cardinality | On Delete |
| :--- | :---: | :--- |
| `roles` → `users` | `1 : N` | Restrict (default) |
| `users` → `refresh_tokens` | `1 : N` | `CASCADE` |
| `refresh_tokens` → `refresh_tokens` (`replaced_by_id`) | `0..1 : N` | `SET NULL` |
| `users` → `teams` (`manager_id`) | `1 : N` (nullable) | `SET NULL` |
| `teams` ↔ `users` (`team_members`) | `M : N` | `CASCADE` |
| `teams` → `projects` (`team_id`) | `1 : N` | `RESTRICT` |
| `projects` → `tasks` (`project_id`) | `1 : N` | `CASCADE` |
| `users` → `tasks` (`assigned_to_id`) | `1 : N` (nullable) | `SET NULL` |
| `users` → `tasks` (`created_by_id`) | `1 : N` (nullable) | `SET NULL` |

---

## 4. Seed Data Policy

`V1__init_schema.sql` inserts **only** the three canonical roles (`ADMIN`, `MANAGER`, `EMPLOYEE`) with `ON CONFLICT (name) DO NOTHING`. No default users, passwords, teams, projects, or tasks are seeded. Initial `ADMIN` creation is handled exclusively via `AdminBootstrapRunner` and environment variables.

---

## 5. Authoritative Migration File

Do not copy a separate DDL here that could drift. The single source of truth is:
[backend/src/main/resources/db/migration/V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql).
