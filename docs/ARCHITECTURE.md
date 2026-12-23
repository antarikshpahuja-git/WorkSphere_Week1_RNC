# WorkSphere — System Architecture & Folder Structure

This document defines the high-level architecture, repository layout, planned REST API contract, and UI design tokens for **WorkSphere**.

---

## 1. High-Level Architecture

WorkSphere follows a clean, decoupled **client–server architecture** separating the React SPA frontend from the Spring Boot REST backend.

```mermaid
flowchart LR
    User["Users: Admin / Manager / Employee"] --> FE["React + Vite Frontend<br/>(Tailwind CSS, React Router, Axios)"]
    FE -- "HTTP / JSON<br/>GET, POST /api/tasks" --> BE["Spring Boot REST API<br/>(Spring Web, Validation, CORS)"]
    subgraph BackendLayers["Backend Layers (Week 1)"]
        BE --> C["TaskController"]
        C --> S["TaskService"]
        S --> M["Task Model &<br/>In-Memory Collection"]
    end
    S -. "Post-Week 1<br/>Spring Data JPA" .-> DB[("MySQL Database<br/>(Designed Schema)")]
```

### Architectural Principles
- **Separation of Concerns:** Frontend presentation, routing, and API access live independently under `frontend/`; backend HTTP handling, business logic, and data models live under `backend/`.
- **Graceful Degradation (Week 1):** The frontend uses an Axios service module targeting `/api/tasks` and gracefully falls back to curated mock data when the backend is offline so the UI prototype remains reviewable.
- **Swappable Persistence Layer:** Isolating task storage behind `TaskService` (and an optional `TaskRepository` interface) allows replacing the in-memory collection with Spring Data JPA + MySQL later with minimal controller changes.

---

## 2. Repository Folder Structure

```text
WorkSphere/                    # Repository root (opened workspace: Week1)
├── frontend/                  # React + Vite + Tailwind CSS application (built on Day 2)
│   ├── public/                # Static assets (favicon, icons)
│   ├── src/
│   │   ├── assets/            # Brand logos, illustrations
│   │   ├── components/        # Reusable UI primitives (StatCard, Badge, TaskCard, etc.)
│   │   ├── data/              # Mock projects, users, activities, fallback Kanban tasks
│   │   ├── layouts/           # Shared dashboard shell (Sidebar + Topbar + Outlet)
│   │   ├── pages/             # Route-level pages (Login, Admin/Manager/Employee Dashboards, Kanban)
│   │   ├── routes/            # React Router route configuration
│   │   ├── services/          # Axios API client and task service functions
│   │   └── styles/            # Tailwind entry stylesheet & design tokens
│   └── README.md              # Frontend architecture notes
│
├── backend/                   # Java Spring Boot + Maven application (built on Day 3)
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/worksphere/
│   │   │   │   ├── config/        # CORS & application configuration
│   │   │   │   ├── controller/    # REST controllers (TaskController)
│   │   │   │   ├── model/         # Domain models / DTOs (Task, ApiError)
│   │   │   │   ├── repository/    # Optional storage abstraction (future JPA ready)
│   │   │   │   └── service/       # Business logic & in-memory task store (TaskService)
│   │   │   └── resources/         # application.properties (server port, logging)
│   │   └── test/
│   │       └── java/com/worksphere/  # Unit & MockMvc integration tests
│   └── README.md              # Backend architecture notes
│
├── docs/                      # Day 1 planning, architecture, wireframes & DB docs
│   ├── PROJECT_PLAN.md        # Problem statement, roles, features, user stories, requirements
│   ├── ARCHITECTURE.md        # This file: architecture, folder layout, API preview, design system
│   ├── WIREFRAMES.md          # Login + Admin/Manager/Employee dashboard wireframes
│   └── DATABASE_DESIGN.md     # ER diagram, table definitions, relationships & MySQL DDL
│
├── .gitignore                 # Excludes node_modules, target, dist, .env, IDE & OS files
└── README.md                  # Root overview, roadmap status, documentation links & setup guide
```

---

## 3. Planned REST API Contract (Day 3 Preview)

*These endpoints are specified for Day 3 implementation. No backend code exists yet on Day 1.*

Base URL (local development): `http://localhost:8080/api`

| Method | Endpoint | Description | Request Body | Success Status | Error Statuses |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `GET` | `/tasks` | Retrieve all tasks from the in-memory store | None | `200 OK` | `500 Internal Server Error` |
| `POST` | `/tasks` | Validate and add a new task | JSON `Task` payload (without `id`) | `201 Created` | `400 Bad Request`, `500 Internal Server Error` |

### Planned `Task` JSON Shape
```json
{
  "id": 1,
  "title": "Design role-based navigation sidebar",
  "description": "Create responsive sidebar supporting Admin, Manager, and Employee views.",
  "assignedTo": "Aarav Mehta",
  "priority": "HIGH",
  "status": "IN_PROGRESS",
  "dueDate": "2026-12-30"
}
```

Allowed values:
- `priority`: `LOW`, `MEDIUM`, `HIGH`
- `status`: `TODO`, `IN_PROGRESS`, `DONE`
- `dueDate`: ISO-8601 date (`YYYY-MM-DD`)

---

## 4. UI Design System (Guide for Day 2)

To deliver a cohesive, modern SaaS appearance rather than a generic CRUD layout:

### Color Palette
| Token | Hex | Usage |
| :--- | :--- | :--- |
| Primary Indigo | `#4F46E5` | Primary buttons, active navigation highlight, brand accent |
| Primary Hover | `#4338CA` | Interactive hover states |
| Slate Dark | `#0F172A` | Primary headings, high-emphasis text, dark brand sidebar option |
| Slate Body | `#334155` | Body copy and table cells |
| Slate Muted | `#64748B` | Captions, metadata, placeholders |
| Surface Light | `#F8FAFC` | Application background canvas |
| Card White | `#FFFFFF` | Cards, Kanban items, top header |
| Border Subtle | `#E2E8F0` | Dividers, card outlines, input borders |
| Success Emerald | `#10B981` | `Done` status, positive trend badges |
| Warning Amber | `#F59E0B` | `In Progress` / `Medium` priority |
| Danger Rose | `#EF4444` | `High` priority, overdue alerts, validation errors |

### Typography & Spacing
- **Font Family:** `Inter` (with system UI sans-serif fallback)
- **Hierarchy:** Page title `24px / 700`, Section title `16px / 600`, Card KPI value `28px / 700`, Body `14px / 400`, Metadata/Badge `12px / 500`
- **Grid & Radius:** 8px spacing rhythm, `12px` card corner radius, `8px` button/input radius, subtle `1px` borders with soft elevation instead of heavy drop shadows.
