# WorkSphere — Project Plan & Requirements Specification

**Version:** 1.0 (Week 1 Internship Deliverable)  
**Project Type:** Role-Based Project & Task Management SaaS Platform  
**Status:** Day 1 — Planning & Foundation  
**Target Stack:** React.js (Vite, Tailwind CSS, React Router, Axios) · Java Spring Boot (Maven, REST API) · MySQL (Schema Design)

---

## 1. Executive Summary

**WorkSphere** is a modern, role-oriented project and task management web application designed to help organizations coordinate teams, manage projects, and track execution with clarity. Built as a Week 1 Full-Stack Development internship deliverable, WorkSphere pairs a clean, SaaS-grade frontend experience with a modular Spring Boot REST API and a normalized relational database blueprint.

During Week 1, development follows a disciplined three-day delivery cycle focusing on architecture and planning (Day 1), responsive UI prototype with role-based dashboards and a Kanban board (Day 2), and a working Spring Boot Task REST API integrated with the frontend (Day 3).

---

## 2. Problem Statement

Small and mid-sized teams frequently rely on fragmented tools—spreadsheets, chat threads, emails, and ad-hoc documents—to track project deliverables and daily tasks. This fragmentation leads to:

- **Lack of visibility:** Managers struggle to see real-time project progress, overdue tasks, or team workload bottlenecks at a glance.
- **Unclear ownership:** Tasks lack structured assignment, priority indicators, and due dates, resulting in missed deadlines and duplicated effort.
- **Absence of role boundaries:** Administrators, managers, and individual contributors often see the same cluttered interface instead of views tailored to their responsibilities.
- **Poor onboarding and scalability:** Ad-hoc tracking systems do not provide a consistent data model or audit trail as teams and projects grow.

---

## 3. Proposed Solution

**WorkSphere** solves these challenges by providing a centralized, role-based workspace where each stakeholder interacts with a focused, intuitive interface backed by a structured data model:

- **Administrators** govern platform users, roles, teams, and organization-wide project visibility.
- **Managers** create and oversee projects, allocate team members, assign prioritized tasks, and monitor delivery metrics.
- **Employees** focus on their assigned projects and tasks, track deadlines, and update task progress through clear visual workflows including a Kanban board.

> **Week 1 Prototype Note:** Authentication in Week 1 is simulated on the client side for rapid UI demonstration, and the initial Spring Boot REST API uses an in-memory task collection while the full MySQL schema is designed and documented for future persistence. Simulated flows are clearly separated and labeled from production-grade security implementations.

---

## 4. Project Objectives

### Primary Objectives (Week 1)
1. **Establish strong engineering foundations:** Produce complete planning docs, architecture specifications, role wireframes, and a normalized ER diagram.
2. **Deliver a SaaS-quality frontend prototype:** Build a responsive login experience, role-specific dashboards (Admin, Manager, Employee), and a clean three-column Kanban board (`To Do`, `In Progress`, `Done`).
3. **Implement a clean REST API:** Build a Spring Boot backend exposing `GET /api/tasks` and `POST /api/tasks` with proper validation, HTTP status codes, and error handling.
4. **Integrate and verify end-to-end:** Connect the React frontend to the Spring Boot API using Axios with graceful loading, empty, and error states, while preserving static prototype usability if the backend is offline.
5. **Follow professional Git workflows:** Maintain clean commit history across six meaningful, atomic commits with thorough documentation and Postman testing evidence.

### Long-Term Objectives (Post-Week 1)
1. Persist all entities (`users`, `roles`, `teams`, `projects`, `tasks`, `activity_logs`) in MySQL using Spring Data JPA and Flyway migrations.
2. Replace simulated login with Spring Security, BCrypt password hashing, and JWT/session-based role-based access control (RBAC).
3. Support full CRUD workflows, drag-and-drop Kanban state updates, comments, file attachments, and real-time notifications.

---

## 5. User Roles & Permissions Matrix

WorkSphere defines three core user roles:

| Capability | Admin | Manager | Employee |
| :--- | :---: | :---: | :---: |
| Sign in to role-oriented dashboard | Yes | Yes | Yes |
| View platform-wide KPIs & system summary | Yes | — | — |
| Manage users and assign roles | Yes | — | — |
| View all projects and teams across organization | Yes | — | — |
| Monitor overall platform activity feed | Yes | Team scope | Personal scope |
| Create and manage projects | View/Oversee | Yes | — |
| Assign employees to projects | View/Oversee | Yes | — |
| Create and assign tasks | View/Oversee | Yes | — |
| Monitor project progress & team performance | Yes | Yes | — |
| View assigned projects | Yes | Yes | Yes |
| View assigned tasks on Kanban board | Yes | Yes | Yes |
| Update own task status / progress | — | Yes | Yes |
| View personal productivity dashboard | — | — | Yes |

*Note: In the Week 1 prototype, permissions are demonstrated via role-specific dashboard views and simulated role selection/login.*

---

## 6. Feature List

### Day 1 — Foundation & Planning (Current Scope)
- Project planning & requirements specification (`docs/PROJECT_PLAN.md`)
- Architecture and folder blueprint (`docs/ARCHITECTURE.md`)
- UI wireframes for Login, Admin, Manager, and Employee dashboards (`docs/WIREFRAMES.md`)
- Relational database schema & ER diagram (`docs/DATABASE_DESIGN.md`)
- Git repository initialization, `.gitignore`, initial `README.md`, and clean `frontend/` + `backend/` scaffolding

### Day 2 — Frontend Prototype
- **Authentication UI:** Responsive WorkSphere login page with branding, email & password fields, show/hide toggle, inline validation, and simulated role login notice.
- **Role-Based Dashboards:**
  - *Admin Dashboard:* Total users, active projects, active teams, task completion rate, platform activity log, user/role overview table, and project/team summary cards.
  - *Manager Dashboard:* Managed projects count, team workload snapshot, overdue/at-risk alerts, active project progress cards, team performance overview, and quick link to Kanban board.
  - *Employee Dashboard:* Personal assigned tasks summary, due soon highlights, assigned projects list, completion progress indicator, and personal task status tracker.
- **Shared Navigation Shell:** Responsive collapsible sidebar, top header with page title, search bar placeholder/scope indicator, and user profile menu with sign-out.
- **Static Kanban Board:** Three columns (`To Do`, `In Progress`, `Done`) displaying realistic task cards with title, description, assignee, priority badge, due date, and status indicator.
- **Responsive Design:** Clean desktop, tablet, and mobile layouts adhering to a cohesive SaaS design system.

### Day 3 — Backend REST API & Integration
- **Spring Boot Application:** Maven project with layered packages (`controller`, `model`, `service`, `repository`, `config`).
- **Task Model:** `id`, `title`, `description`, `assignedTo`, `priority`, `status`, `dueDate`.
- **REST Endpoints:**
  - `GET /api/tasks` — returns the list of tasks from an in-memory collection.
  - `POST /api/tasks` — validates and creates a new task, returning `201 Created`.
- **Error Handling & Validation:** Jakarta Bean Validation annotations, structured JSON error responses, appropriate HTTP status codes (`200`, `201`, `400`, `500`), and CORS configuration for the Vite dev server.
- **Frontend Integration:** Axios service layer connecting the React frontend to `/api/tasks` with loading, empty, and error states plus graceful fallback to static prototype tasks if the API is unreachable.
- **API Verification:** Postman testing of valid/invalid requests with documented examples and final `README.md`.

### Future Scope (Out of Scope for Week 1)
- MySQL persistence layer with Spring Data JPA & migrations
- Real authentication/authorization (Spring Security + JWT + BCrypt)
- Task update (`PUT`/`PATCH`), delete (`DELETE`), filtering, and pagination
- Drag-and-drop Kanban reordering
- Email/in-app notifications, comments, and file attachments
- Automated CI/CD pipeline and containerization (Docker)

---

## 7. User Stories

### Admin User Stories
| ID | User Story | Acceptance Criteria | Priority |
| :--- | :--- | :--- | :---: |
| US-A1 | As an **Admin**, I want to view a platform-wide dashboard so that I can monitor overall organizational activity at a glance. | Dashboard displays total users, active projects, active teams, task completion stats, and a recent activity feed. | High |
| US-A2 | As an **Admin**, I want to view and manage users and their assigned roles so that access aligns with job responsibilities. | User directory displays name, email, role, team, and status; Admin role controls are clearly represented in the UI/data model. | High |
| US-A3 | As an **Admin**, I want to inspect all projects and teams across the organization so that I can identify resource imbalances. | Projects and teams summaries show lead/manager, member count, status, and completion progress. | Medium |
| US-A4 | As an **Admin**, I want to review system-level information and recent audit events so that platform health stays transparent. | System summary card shows prototype environment status and chronological platform events. | Medium |

### Manager User Stories
| ID | User Story | Acceptance Criteria | Priority |
| :--- | :--- | :--- | :---: |
| US-M1 | As a **Manager**, I want to oversee my active projects with progress indicators so that I can keep deliverables on schedule. | Manager dashboard displays project cards with completion percentage, deadline, status, and team size. | High |
| US-M2 | As a **Manager**, I want to create and assign tasks with priority and due dates so that responsibilities are clear. | Task model and `POST /api/tasks` accept title, description, assignee, priority, status, and due date with validation. | High |
| US-M3 | As a **Manager**, I want to monitor team performance and workload distribution so that I can prevent burnout and bottlenecks. | Dashboard shows task breakdown by status and member workload summary. | Medium |
| US-M4 | As a **Manager**, I want to assign employees to projects so that every project has the right skills staffed. | Project-member assignment is captured in the relational schema and reflected in project views. | Medium |

### Employee User Stories
| ID | User Story | Acceptance Criteria | Priority |
| :--- | :--- | :--- | :---: |
| US-E1 | As an **Employee**, I want to view my personal dashboard so that I immediately know what needs my attention today. | Employee dashboard highlights assigned tasks, due-soon items, completion metrics, and assigned projects. | High |
| US-E2 | As an **Employee**, I want to browse tasks on a Kanban board grouped by status (`To Do`, `In Progress`, `Done`) so that I can understand workflow state visually. | Each card displays title, description, assignee, priority badge, due date, and status. | High |
| US-E3 | As an **Employee**, I want to track and update task progress so that managers have accurate status visibility. | Status states are clearly modeled and documented; Week 1 shows static/API-backed task status views, with full update persistence planned post-Week 1. | Medium |
| US-E4 | As an **Employee**, I want to sign in through a clean, responsive login screen so that I can access my workspace on desktop or mobile. | Login page validates inputs, toggles password visibility, adapts cleanly to mobile screens, and clearly labels prototype simulation. | High |

---

## 8. Functional Requirements

| ID | Category | Requirement | Week 1 Status |
| :--- | :--- | :--- | :--- |
| FR-01 | Auth UI | Provide a login interface with email, password, show/hide toggle, inline validation, and responsive styling. | Planned (Day 2) |
| FR-02 | Auth Note | Clearly label simulated login as a Week 1 prototype rather than production authentication. | Planned (Day 2) |
| FR-03 | Routing | Support clean client-side navigation between Login, role dashboards, and the Kanban board without broken routes. | Planned (Day 2) |
| FR-04 | Admin View | Display organization-wide KPIs, user/role overview, teams/projects overview, and recent activity feed. | Planned (Day 2) |
| FR-05 | Manager View | Display project statistics, active project cards, task distribution, and team performance summary. | Planned (Day 2) |
| FR-06 | Employee View | Display personal KPIs, assigned projects, assigned tasks list, and upcoming deadlines. | Planned (Day 2) |
| FR-07 | Kanban Board | Render tasks across three columns (`To Do`, `In Progress`, `Done`) with title, description, assignee, priority, due date, and status. | Planned (Day 2) |
| FR-08 | Task Retrieval | Expose `GET /api/tasks` returning JSON array of tasks with HTTP `200 OK`. | Planned (Day 3) |
| FR-09 | Task Creation | Expose `POST /api/tasks` accepting a validated task payload and returning the created task with HTTP `201 Created`. | Planned (Day 3) |
| FR-10 | Validation | Reject invalid task payloads (e.g., blank title, invalid priority/status, malformed due date) with HTTP `400 Bad Request` and clear error messages. | Planned (Day 3) |
| FR-11 | API Integration | Connect React frontend to Spring Boot API via Axios, handling loading, empty, and error states cleanly. | Planned (Day 3) |
| FR-12 | Graceful Fallback | Keep the static Kanban prototype usable even when the backend server is unavailable, showing a clear status notice. | Planned (Day 3) |
| FR-13 | DB Blueprint | Document a normalized MySQL ER diagram covering `roles`, `users`, `teams`, `projects`, `tasks`, and association tables. | Completed (Day 1) |
| FR-14 | UI Wireframes | Document wireframes for Login, Admin, Manager, and Employee dashboards. | Completed (Day 1) |

---

## 9. Non-Functional Requirements

| Category | Requirement | Target / Practice |
| :--- | :--- | :--- |
| **Usability** | Intuitive SaaS navigation, strong visual hierarchy, consistent spacing, accessible contrast ratios (WCAG AA target). | Role-oriented layouts with clear status/priority badges and zero dead controls. |
| **Responsiveness** | Seamless layout across desktop (`>= 1280px`), tablet (`768px–1279px`), and mobile (`< 768px`). | Fluid CSS grid/flexbox via Tailwind CSS with collapsible mobile navigation drawer. |
| **Performance** | Fast page loads and snappy REST responses for prototype dataset. | Vite optimized bundling; API response time `< 200ms` locally for in-memory operations. |
| **Maintainability** | Modular components, layered backend packages, clear naming, minimal dependencies. | React functional components + reusable UI primitives; Spring `controller → service → model` separation. |
| **Reliability** | Predictable behavior under empty data or backend downtime. | Global exception handler on backend; frontend loading/empty/error states with fallback dataset. |
| **Security** | Safe repository hygiene and honest prototype boundaries. | No secrets/credentials in Git; input validation on API; strict CORS allow-list; `.env` ignored. |
| **Portability** | Reproducible local setup on Windows/macOS/Linux. | Standard `npm` and Maven (`mvn`) workflows with documented commands and versions. |
| **Scalability** | Clean path from Week 1 prototype to full relational platform. | Repository/service boundary allows swapping in-memory storage for MySQL/JPA without rewriting controllers. |

---

## 10. Technology Stack

| Layer | Technology | Rationale |
| :--- | :--- | :--- |
| **Frontend Framework** | React.js (JavaScript) | Component-based architecture ideal for reusable dashboard cards and Kanban UI. |
| **Build Tool** | Vite | Fast dev server startup, instant HMR, and clean production bundling. |
| **Styling** | Tailwind CSS | Utility-first styling for consistent design tokens, spacing, and responsive layouts. |
| **Routing** | React Router | Standard client-side routing for Login, role dashboards, and Kanban views. |
| **HTTP Client** | Axios | Clean promise-based API communication with interceptors and structured error handling. |
| **Backend Framework** | Java + Spring Boot (Spring Web) | Enterprise-standard REST API development with clean layered architecture. |
| **Build & Dependency Mgr** | Apache Maven | Standard, deterministic Java project build and dependency management. |
| **Database (Designed)** | MySQL | Reliable relational DBMS suited for structured entities (`users`, `roles`, `projects`, `teams`, `tasks`). |
| **Week 1 API Storage** | In-Memory Collection | Permitted by assignment scope to focus Week 1 on REST design and validation before persistence. |
| **Tooling** | VS Code, Node.js/npm, JDK, Postman, Git/GitHub | Industry-standard local development, API verification, and version control stack. |

---

## 11. Three-Day Delivery Schedule

| Phase | Focus Area | Planned Git Commits | Status |
| :--- | :--- | :--- | :--- |
| **Day 1** | Planning, architecture, wireframes, ER diagram, repo setup | 1. `docs: add WorkSphere project planning and requirements`<br>2. `chore: initialize frontend and backend project structure` | **In Progress** |
| **Day 2** | Responsive login UI, role-based dashboards, static Kanban board | 3. `feat: implement responsive WorkSphere login and dashboard UI`<br>4. `feat: add role-based dashboard layouts and Kanban task board` | Pending |
| **Day 3** | Spring Boot Task REST API, Postman tests, Axios integration, final docs | 5. `feat: implement Spring Boot task REST API`<br>6. `docs: finalize setup instructions and API documentation` | Pending |

---

## 12. Security & Scope Disclaimer

1. **Simulated Authentication (Week 1):** The login screen demonstrates UX and role-based routing using client-side state only. It does **not** perform cryptographic password verification, issue real tokens, or enforce server-side authorization. Real authentication requires Spring Security + BCrypt + JWT/HTTPS in subsequent weeks.
2. **In-Memory Data Storage (Week 1):** Task records created via `POST /api/tasks` live in memory and reset when the Spring Boot server restarts. Persistent storage is specified in `docs/DATABASE_DESIGN.md` for future implementation.
3. **No Secrets Committed:** No passwords, API keys, tokens, or `.env` files are stored in source control.
