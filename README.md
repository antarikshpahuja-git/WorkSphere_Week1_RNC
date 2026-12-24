# WorkSphere

**WorkSphere** is a role-based Project and Task Management SaaS platform designed for **Administrators**, **Managers**, and **Employees**.

Built as a structured **Week 1 Full-Stack Development Internship Deliverable**, WorkSphere combines a polished React + Tailwind CSS frontend, a Spring Boot 4 REST API, and a normalized MySQL relational database design.

---

## Project Status — Three-Day Schedule

| Phase | Deliverable | Status |
| :--- | :--- | :--- |
| **Day 1** | Planning, architecture, UI wireframes, MySQL ER diagram, repository setup | **Completed** |
| **Day 2** | Responsive Login page, role-based dashboards (Admin/Manager/Employee), static Kanban board | **Completed** |
| **Day 3** | Spring Boot Task REST API (`GET`/`POST /api/tasks`), Postman collection, Axios integration, final docs | **Completed** |

---

## Features

- **Role-Based Dashboards:** Dedicated Admin, Manager, and Employee views with KPI cards, project progress cards, workload tables, activity feeds, and role switching.
- **Responsive Login Experience:** Split desktop / stacked mobile layout with inline validation, show/hide password toggle, demo role selector, and explicit prototype disclaimer.
- **API-Integrated Kanban Board:** Three columns (`To Do`, `In Progress`, `Done`) fetching from Spring Boot `GET /api/tasks`, creating tasks via `POST /api/tasks`, search/priority/assignee filters, loading/empty/error states, and graceful offline fallback.
- **Clean Spring Boot REST API:** Layered `controller → service → repository → model` structure with Jakarta Bean Validation, structured JSON error responses, CORS configuration, and MockMvc tests.
- **Relational Schema Blueprint:** Normalized MySQL 8.x ER diagram and reference DDL covering `roles`, `users`, `teams`, `team_members`, `projects`, `project_members`, `tasks`, and `activity_logs`.

---

## Technology Stack

| Layer | Technology |
| :--- | :--- |
| **Frontend** | React 18, Vite 6, JavaScript, Tailwind CSS v4, React Router v6, Axios, Lucide Icons |
| **Backend** | Java 26, Spring Boot 4.2.1 (`spring-boot-starter-webmvc`, `spring-boot-starter-validation`), Apache Maven 3.10 |
| **API Testing** | Postman Collection v2.1 (`docs/WorkSphere_API.postman_collection.json`) + Spring MockMvc tests |
| **Database** | MySQL 8.x schema designed in [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md); Week 1 API uses **in-memory** storage |
| **Tools** | VS Code, Node.js & npm, JDK 26, Maven, Postman, Git & GitHub |

---

## Project Structure

```text
WorkSphere/
├── frontend/                  # React + Vite + Tailwind CSS application
│   ├── .env.example           # API base URL configuration template
│   ├── public/                # Static assets & favicon
│   └── src/
│       ├── components/        # Reusable UI primitives, Sidebar, Header, TaskCard, CreateTaskModal
│       ├── context/           # Simulated client-side AuthContext (sessionStorage)
│       ├── data/              # Mock projects, users, activities & fallback Kanban tasks
│       ├── layouts/           # Shared dashboard shell
│       ├── pages/             # Login, Admin/Manager/Employee Dashboards, KanbanBoardPage
│       ├── routes/            # React Router route configuration
│       ├── services/          # Axios API client & error extractor
│       ├── styles/            # Tailwind v4 entry & brand tokens
│       └── utils/             # API-to-UI task normalization helper
├── backend/                   # Java Spring Boot 4 + Maven REST API
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/worksphere/
│       │   │   ├── WorkSphereApplication.java
│       │   │   ├── config/        # CorsConfig & GlobalExceptionHandler
│       │   │   ├── controller/    # TaskController (GET/POST /api/tasks)
│       │   │   ├── model/         # Task, CreateTaskRequest, Priority, TaskStatus, ApiError
│       │   │   ├── repository/    # TaskRepository & InMemoryTaskRepository
│       │   │   └── service/       # TaskService
│       │   └── resources/         # application.properties
│       └── test/
│           └── java/com/worksphere/  # TaskControllerTest (MockMvc)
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

## Prerequisites

- **Node.js & npm** (tested with Node `v25.2.1`, npm `11.6.2`)
- **Java JDK 26** (tested with Oracle JDK `26.0.2`)
- **Apache Maven** (tested with `3.10.3`)
- **Git**
- **Postman** *(optional, for importing and running the API collection)*

---

## Installation & Startup

### 1. Start the Backend (Spring Boot)

```bash
cd backend
mvn spring-boot:run
```

The REST API will start at `http://localhost:8080`.

To run backend tests and package the JAR:

```bash
mvn clean test
mvn clean package
```

### 2. Start the Frontend (React + Vite)

In a separate terminal:

```bash
cd frontend
npm install
npm run dev
```

*(Optional)* Copy `frontend/.env.example` to `frontend/.env.local` to customize `VITE_API_BASE_URL` (defaults to `http://localhost:8080/api`).

Open `http://localhost:5173` in your browser.

To create a production build:

```bash
npm run build
npm run preview
```

---

## API Endpoints

Base URL: `http://localhost:8080/api`

| Method | Endpoint | Description | Success | Error Responses |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/tasks` | Retrieve all tasks | `200 OK` | `500 Internal Server Error` |
| `POST` | `/tasks` | Validate and create a new task | `201 Created` (`Location` header set) | `400 Bad Request`, `500 Internal Server Error` |

### Example `POST /api/tasks` Body

```json
{
  "title": "Prepare Week 1 API demo",
  "description": "Verify GET and POST /api/tasks in Postman and React Kanban board.",
  "assignedTo": "Aarav Mehta",
  "project": "Cloud Customer Portal",
  "priority": "HIGH",
  "status": "TODO",
  "dueDate": "2027-01-12"
}
```

### Allowed Enum & Date Values
- `priority`: `LOW`, `MEDIUM`, `HIGH`
- `status`: `TODO`, `IN_PROGRESS`, `DONE`
- `dueDate`: ISO-8601 date (`YYYY-MM-DD`)

---

## Postman Testing Instructions

1. Start the backend (`cd backend && mvn spring-boot:run`).
2. Open **Postman** → **Import** → select [docs/WorkSphere_API.postman_collection.json](docs/WorkSphere_API.postman_collection.json).
3. Run the collection requests against `{{baseUrl}}` (`http://localhost:8080`):
   - **GET All Tasks** → expects `200 OK` with JSON array.
   - **POST Create Task (Valid)** → expects `201 Created` with generated numeric `id`.
   - **POST Create Task (Invalid - Blank Fields)** → expects `400 Bad Request` with structured `fieldErrors`.
   - **POST Create Task (Invalid - Bad Priority)** → expects `400 Bad Request`.
   - **POST Create Task (Invalid - Bad Due Date)** → expects `400 Bad Request`.

---

## Documentation

| Document | Description |
| :--- | :--- |
| [docs/PROJECT_PLAN.md](docs/PROJECT_PLAN.md) | Problem statement, solution, objectives, roles, user stories & requirements |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | System architecture diagram, folder layout, REST API contract & design tokens |
| [docs/WIREFRAMES.md](docs/WIREFRAMES.md) | Login, Admin, Manager, Employee & Kanban wireframes |
| [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) | MySQL 8.x ER diagram, table constraints, cardinality & DDL |
| [docs/WorkSphere_API.postman_collection.json](docs/WorkSphere_API.postman_collection.json) | Importable Postman v2.1 test collection |

---

## Screenshots

*Add screenshots of the Login page, Admin/Manager/Employee dashboards, Kanban board, and Postman test runs here before final internship submission.*

---

## Limitations & Prototype Notice

1. **In-Memory Backend Storage:** Tasks created through `POST /api/tasks` are stored in JVM memory (`InMemoryTaskRepository`). **All created tasks reset when the Spring Boot server restarts.** MySQL persistence is designed in [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) for post-Week 1 implementation.
2. **Simulated Authentication:** Login uses client-side `sessionStorage` to demonstrate role-oriented dashboards. It is not real password/token authentication; Spring Security + BCrypt + JWT is planned post-Week 1.
3. **Read/Create Scope Only:** Week 1 exposes `GET /api/tasks` and `POST /api/tasks`. Task updates (`PUT`/`PATCH`) and deletions (`DELETE`) are out of Week 1 scope.
4. **No Secrets Committed:** `.env*`, credentials, keys, `node_modules/`, `dist/`, and `target/` are excluded via `.gitignore`.
