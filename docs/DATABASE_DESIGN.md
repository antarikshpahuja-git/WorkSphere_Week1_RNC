# WorkSphere — Database Design & ER Diagram

**Target RDBMS:** MySQL 8.x  
**Design Goal:** Normalized (3NF) relational schema supporting role-based project, team, and task management.

> **Week 1 Scope Note:** As specified for Week 1, the initial Spring Boot REST API uses an **in-memory task collection** rather than connecting to MySQL. This schema serves as the authoritative blueprint for the Week 2+ persistence layer using Spring Data JPA.

---

## 1. Entity–Relationship (ER) Diagram

Core required entities included: **`roles`**, **`users`**, **`teams`**, **`projects`**, and **`tasks`**.  
Supporting junction/audit tables added for relational integrity: **`team_members`**, **`project_members`**, and **`activity_logs`**.

```mermaid
erDiagram
    ROLES ||--o{ USERS : "assigned to"
    USERS ||--o{ TEAMS : "leads"
    USERS ||--o{ TEAM_MEMBERS : "belongs to"
    TEAMS ||--o{ TEAM_MEMBERS : "has"
    USERS ||--o{ PROJECTS : "manages"
    TEAMS ||--o{ PROJECTS : "owns"
    USERS ||--o{ PROJECT_MEMBERS : "works on"
    PROJECTS ||--o{ PROJECT_MEMBERS : "includes"
    PROJECTS ||--o{ TASKS : "contains"
    USERS ||--o{ TASKS : "assigned"
    USERS ||--o{ TASKS : "created"
    USERS ||--o{ ACTIVITY_LOGS : "triggers"

    ROLES {
        int role_id PK
        varchar name UK "ADMIN, MANAGER, EMPLOYEE"
        varchar description
        datetime created_at
    }

    USERS {
        bigint user_id PK
        varchar full_name
        varchar email UK
        varchar password_hash
        int role_id FK
        boolean is_active
        datetime created_at
        datetime updated_at
    }

    TEAMS {
        bigint team_id PK
        varchar name UK
        varchar description
        bigint lead_user_id FK "nullable"
        datetime created_at
    }

    TEAM_MEMBERS {
        bigint team_id PK,FK
        bigint user_id PK,FK
        datetime joined_at
    }

    PROJECTS {
        bigint project_id PK
        varchar name
        text description
        bigint manager_id FK
        bigint team_id FK
        enum status "PLANNING, ACTIVE, AT_RISK, COMPLETED"
        date start_date
        date end_date
        datetime created_at
        datetime updated_at
    }

    PROJECT_MEMBERS {
        bigint project_id PK,FK
        bigint user_id PK,FK
        varchar project_role
        datetime assigned_at
    }

    TASKS {
        bigint task_id PK
        varchar title
        text description
        bigint project_id FK
        bigint assigned_to_id FK "nullable"
        bigint created_by_id FK
        enum priority "LOW, MEDIUM, HIGH"
        enum status "TODO, IN_PROGRESS, DONE"
        date due_date
        datetime created_at
        datetime updated_at
    }

    ACTIVITY_LOGS {
        bigint log_id PK
        bigint actor_user_id FK
        varchar entity_type "USER, PROJECT, TEAM, TASK"
        bigint entity_id
        varchar action
        text details
        datetime created_at
    }
```

---

## 2. Entity Definitions & Constraints

### 2.1 `roles`
Stores canonical platform roles (`ADMIN`, `MANAGER`, `EMPLOYEE`).

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `role_id` | `INT` | `PK`, `AUTO_INCREMENT` | Unique role identifier |
| `name` | `VARCHAR(30)` | `NOT NULL`, `UNIQUE` | Role code (`ADMIN`, `MANAGER`, `EMPLOYEE`) |
| `description` | `VARCHAR(255)` | `NULL` | Summary of role privileges |
| `created_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Audit creation timestamp |

### 2.2 `users`
Stores user accounts for administrators, managers, and employees.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK`, `AUTO_INCREMENT` | Unique user identifier |
| `full_name` | `VARCHAR(120)` | `NOT NULL` | Display name |
| `email` | `VARCHAR(180)` | `NOT NULL`, `UNIQUE` | Login email address |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | BCrypt/Argon2 hash (never plaintext) |
| `role_id` | `INT` | `NOT NULL`, `FK → roles(role_id)` | Assigned system role |
| `is_active` | `BOOLEAN` | `NOT NULL`, `DEFAULT TRUE` | Enables soft deactivation |
| `created_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Record creation time |
| `updated_at` | `DATETIME` | `NOT NULL`, `ON UPDATE CURRENT_TIMESTAMP` | Last modification time |

### 2.3 `teams`
Represents functional organizational teams (e.g., Core Engineering, Mobile, Design).

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `team_id` | `BIGINT` | `PK`, `AUTO_INCREMENT` | Unique team identifier |
| `name` | `VARCHAR(100)` | `NOT NULL`, `UNIQUE` | Team display name |
| `description` | `VARCHAR(255)` | `NULL` | Team charter/scope |
| `lead_user_id` | `BIGINT` | `NULL`, `FK → users(user_id)` | Optional team lead |
| `created_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Creation timestamp |

### 2.4 `team_members` *(Junction Table)*
Resolves the many-to-many (`M:N`) relationship between `teams` and `users`.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `team_id` | `BIGINT` | `PK`, `FK → teams(team_id)` | Team reference |
| `user_id` | `BIGINT` | `PK`, `FK → users(user_id)` | User reference |
| `joined_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Membership start date |

### 2.5 `projects`
Tracks initiatives owned by a team and overseen by a manager.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `project_id` | `BIGINT` | `PK`, `AUTO_INCREMENT` | Unique project identifier |
| `name` | `VARCHAR(150)` | `NOT NULL` | Project title |
| `description` | `TEXT` | `NULL` | Project scope & goals |
| `manager_id` | `BIGINT` | `NOT NULL`, `FK → users(user_id)` | Responsible manager |
| `team_id` | `BIGINT` | `NOT NULL`, `FK → teams(team_id)` | Owning team |
| `status` | `ENUM` | `NOT NULL`, `DEFAULT 'PLANNING'` | `PLANNING`, `ACTIVE`, `AT_RISK`, `COMPLETED` |
| `start_date` | `DATE` | `NULL` | Planned start date |
| `end_date` | `DATE` | `NULL` | Target deadline |
| `created_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Creation timestamp |
| `updated_at` | `DATETIME` | `NOT NULL`, `ON UPDATE CURRENT_TIMESTAMP` | Last update timestamp |

### 2.6 `project_members` *(Junction Table)*
Resolves the many-to-many (`M:N`) relationship between `projects` and `users` so managers can assign specific employees to projects.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `project_id` | `BIGINT` | `PK`, `FK → projects(project_id)` | Project reference |
| `user_id` | `BIGINT` | `PK`, `FK → users(user_id)` | Assigned employee reference |
| `project_role` | `VARCHAR(60)` | `NULL` | Optional role inside project (e.g., Frontend Dev) |
| `assigned_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Assignment timestamp |

### 2.7 `tasks`
Core unit of work displayed in dashboards and the Kanban board.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `task_id` | `BIGINT` | `PK`, `AUTO_INCREMENT` | Unique task identifier |
| `title` | `VARCHAR(160)` | `NOT NULL` | Concise task title |
| `description` | `TEXT` | `NULL` | Detailed task instructions |
| `project_id` | `BIGINT` | `NOT NULL`, `FK → projects(project_id)` | Parent project |
| `assigned_to_id` | `BIGINT` | `NULL`, `FK → users(user_id)` | Assigned employee (nullable if unassigned) |
| `created_by_id` | `BIGINT` | `NOT NULL`, `FK → users(user_id)` | Creator (typically Manager/Admin) |
| `priority` | `ENUM` | `NOT NULL`, `DEFAULT 'MEDIUM'` | `LOW`, `MEDIUM`, `HIGH` |
| `status` | `ENUM` | `NOT NULL`, `DEFAULT 'TODO'` | `TODO`, `IN_PROGRESS`, `DONE` |
| `due_date` | `DATE` | `NULL` | Target completion date |
| `created_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Creation timestamp |
| `updated_at` | `DATETIME` | `NOT NULL`, `ON UPDATE CURRENT_TIMESTAMP` | Last update timestamp |

### 2.8 `activity_logs`
Supports the Admin/Manager/Employee recent activity feeds with auditable events.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `log_id` | `BIGINT` | `PK`, `AUTO_INCREMENT` | Event identifier |
| `actor_user_id` | `BIGINT` | `NOT NULL`, `FK → users(user_id)` | User who performed the action |
| `entity_type` | `VARCHAR(30)` | `NOT NULL` | Target entity (`USER`, `TEAM`, `PROJECT`, `TASK`) |
| `entity_id` | `BIGINT` | `NOT NULL` | Identifier of affected record |
| `action` | `VARCHAR(60)` | `NOT NULL` | e.g., `TASK_CREATED`, `STATUS_UPDATED` |
| `details` | `TEXT` | `NULL` | Human-readable summary |
| `created_at` | `DATETIME` | `NOT NULL`, `DEFAULT CURRENT_TIMESTAMP` | Event timestamp |

---

## 3. Relationship Summary

| Relationship | Cardinality | Explanation |
| :--- | :---: | :--- |
| `roles` → `users` | `1 : N` | One role can be assigned to many users; each user holds one primary role. |
| `users` → `teams` | `1 : N` | A user may lead zero or more teams (`lead_user_id`). |
| `teams` ↔ `users` | `M : N` | Implemented via `team_members`; users can belong to multiple teams. |
| `users` → `projects` | `1 : N` | A manager oversees multiple projects (`manager_id`). |
| `teams` → `projects` | `1 : N` | A team owns multiple projects (`team_id`). |
| `projects` ↔ `users` | `M : N` | Implemented via `project_members`; employees can work across multiple projects. |
| `projects` → `tasks` | `1 : N` | Each project contains many tasks; deleting a project cascades to its tasks. |
| `users` → `tasks` (assigned) | `1 : N` | A user can be assigned many tasks; a task can have one assignee or remain unassigned. |
| `users` → `tasks` (created) | `1 : N` | Tracks which user created each task. |
| `users` → `activity_logs` | `1 : N` | Tracks which user triggered each platform event. |

---

## 4. Mapping Week 1 In-Memory `Task` Model to MySQL

| Week 1 Java Field (Day 3) | MySQL Column (`tasks`) | Notes |
| :--- | :--- | :--- |
| `id` (`Long`) | `task_id` (`BIGINT`) | Auto-incremented sequentially in memory during Week 1 |
| `title` (`String`) | `title` (`VARCHAR(160)`) | Required, non-blank |
| `description` (`String`) | `description` (`TEXT`) | Optional descriptive text |
| `assignedTo` (`String`) | `assigned_to_id` (`BIGINT FK`) | Flattened to assignee name in Week 1 REST API |
| `priority` (`Enum/String`) | `priority` (`ENUM`) | `LOW`, `MEDIUM`, `HIGH` |
| `status` (`Enum/String`) | `status` (`ENUM`) | `TODO`, `IN_PROGRESS`, `DONE` |
| `dueDate` (`LocalDate`) | `due_date` (`DATE`) | ISO-8601 format (`YYYY-MM-DD`) |

---

## 5. Reference MySQL DDL Script

*Provided for future Week 2 database setup; not executed during Week 1.*

```sql
CREATE DATABASE IF NOT EXISTS worksphere
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE worksphere;

CREATE TABLE roles (
    role_id     INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(30)  NOT NULL UNIQUE,
    description VARCHAR(255) NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE users (
    user_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name     VARCHAR(120) NOT NULL,
    email         VARCHAR(180) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role_id       INT          NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(role_id)
);

CREATE TABLE teams (
    team_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    name         VARCHAR(100) NOT NULL UNIQUE,
    description  VARCHAR(255) NULL,
    lead_user_id BIGINT       NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_teams_lead FOREIGN KEY (lead_user_id) REFERENCES users(user_id)
        ON DELETE SET NULL
);

CREATE TABLE team_members (
    team_id   BIGINT   NOT NULL,
    user_id   BIGINT   NOT NULL,
    joined_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (team_id, user_id),
    CONSTRAINT fk_team_members_team FOREIGN KEY (team_id) REFERENCES teams(team_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_team_members_user FOREIGN KEY (user_id) REFERENCES users(user_id)
        ON DELETE CASCADE
);

CREATE TABLE projects (
    project_id  BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(150) NOT NULL,
    description TEXT         NULL,
    manager_id  BIGINT       NOT NULL,
    team_id     BIGINT       NOT NULL,
    status      ENUM('PLANNING', 'ACTIVE', 'AT_RISK', 'COMPLETED') NOT NULL DEFAULT 'PLANNING',
    start_date  DATE         NULL,
    end_date    DATE         NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_projects_manager FOREIGN KEY (manager_id) REFERENCES users(user_id),
    CONSTRAINT fk_projects_team    FOREIGN KEY (team_id)    REFERENCES teams(team_id)
);

CREATE TABLE project_members (
    project_id   BIGINT      NOT NULL,
    user_id      BIGINT      NOT NULL,
    project_role VARCHAR(60) NULL,
    assigned_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (project_id, user_id),
    CONSTRAINT fk_project_members_project FOREIGN KEY (project_id) REFERENCES projects(project_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_project_members_user    FOREIGN KEY (user_id)    REFERENCES users(user_id)
        ON DELETE CASCADE
);

CREATE TABLE tasks (
    task_id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    title          VARCHAR(160) NOT NULL,
    description    TEXT         NULL,
    project_id     BIGINT       NOT NULL,
    assigned_to_id BIGINT       NULL,
    created_by_id  BIGINT       NOT NULL,
    priority       ENUM('LOW', 'MEDIUM', 'HIGH')         NOT NULL DEFAULT 'MEDIUM',
    status         ENUM('TODO', 'IN_PROGRESS', 'DONE')   NOT NULL DEFAULT 'TODO',
    due_date       DATE         NULL,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_tasks_project     FOREIGN KEY (project_id)     REFERENCES projects(project_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_tasks_assigned_to FOREIGN KEY (assigned_to_id) REFERENCES users(user_id)
        ON DELETE SET NULL,
    CONSTRAINT fk_tasks_created_by  FOREIGN KEY (created_by_id)  REFERENCES users(user_id),
    INDEX idx_tasks_project_status (project_id, status),
    INDEX idx_tasks_assigned_due   (assigned_to_id, due_date)
);

CREATE TABLE activity_logs (
    log_id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT      NOT NULL,
    entity_type   VARCHAR(30) NOT NULL,
    entity_id     BIGINT      NOT NULL,
    action        VARCHAR(60) NOT NULL,
    details       TEXT        NULL,
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_activity_actor FOREIGN KEY (actor_user_id) REFERENCES users(user_id),
    INDEX idx_activity_created_at (created_at)
);
```

### Indexing Strategy Notes
- `idx_tasks_project_status`: Speeds up Kanban board queries grouped by project and column status.
- `idx_tasks_assigned_due`: Speeds up Employee dashboard queries for assigned and upcoming tasks.
- `idx_activity_created_at`: Supports chronological pagination on the platform activity feed.
