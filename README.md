# WorkSphere

**WorkSphere** is a role-based Project and Task Management SaaS platform designed for **Administrators**, **Managers**, and **Employees**.

Built as a structured **Week 1 Full-Stack Development Internship Deliverable**, the project follows a clean three-day development schedule combining modern frontend engineering, a Spring Boot REST API, and a normalized MySQL database design.

---

## Project Status — Three-Day Schedule

| Phase | Deliverable | Status |
| :--- | :--- | :--- |
| **Day 1** | Planning, architecture, UI wireframes, MySQL ER diagram, repository setup | **Completed** |
| **Day 2** | Responsive Login page, role-based dashboards (Admin/Manager/Employee), static Kanban board | Pending |
| **Day 3** | Spring Boot Task REST API (`GET`/`POST /api/tasks`), Postman tests, Axios integration, final docs | Pending |

---

## Documentation (Day 1)

| Document | Description |
| :--- | :--- |
| [docs/PROJECT_PLAN.md](docs/PROJECT_PLAN.md) | Problem statement, solution, objectives, 3 roles, feature list, user stories, functional & non-functional requirements |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | System architecture diagram, folder structure, planned REST API contract, UI design tokens |
| [docs/WIREFRAMES.md](docs/WIREFRAMES.md) | Wireframes for Login page, Admin/Manager/Employee dashboards, and Kanban board |
| [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) | Normalized MySQL ER diagram, table constraints, relationships, and reference DDL |

---

## User Roles

- **Admin:** Manages users and roles, oversees all projects and teams, and monitors platform-wide activity.
- **Manager:** Creates and oversees projects, assigns team members, creates/assigns tasks, and tracks team performance.
- **Employee:** Views assigned projects and tasks, tracks status on the Kanban board, and monitors personal deadlines.

---

## Technology Stack

- **Frontend:** React.js, Vite, JavaScript, Tailwind CSS, React Router, Axios *(Day 2)*
- **Backend:** Java, Spring Boot, Spring Web, Maven, REST API *(Day 3)*
- **Database:** MySQL (schema & ER diagram designed on Day 1; in-memory collection used for initial Week 1 REST API)
- **Tools:** VS Code, Node.js & npm, JDK, Postman, Git & GitHub

---

## Project Structure

```text
WorkSphere/
├── frontend/                  # React + Vite + Tailwind CSS app (scaffolding on Day 1)
│   ├── public/
│   └── src/
│       ├── assets/
│       ├── components/
│       ├── data/
│       ├── layouts/
│       ├── pages/
│       ├── routes/
│       ├── services/
│       └── styles/
├── backend/                   # Java Spring Boot + Maven API (scaffolding on Day 1)
│   └── src/
│       ├── main/
│       │   ├── java/com/worksphere/
│       │   │   ├── config/
│       │   │   ├── controller/
│       │   │   ├── model/
│       │   │   ├── repository/
│       │   │   └── service/
│       │   └── resources/
│       └── test/
│           └── java/com/worksphere/
├── docs/                      # Planning, architecture, wireframes & ER diagram
│   ├── PROJECT_PLAN.md
│   ├── ARCHITECTURE.md
│   ├── WIREFRAMES.md
│   └── DATABASE_DESIGN.md
├── .gitignore
└── README.md
```

---

## Setup Instructions

Setup and startup commands for both the React frontend and Spring Boot backend will be added upon completion of Day 2 and Day 3 implementation.

### Current Prerequisites
- Node.js & npm
- JDK & Apache Maven
- Git
- Postman (for Day 3 API testing)

---

## Security & Prototype Notice

- **Week 1 Authentication:** Client-side simulated login will be clearly labeled as a prototype in Day 2. Production authentication (Spring Security, BCrypt, JWT) is planned outside Week 1 scope.
- **No Secrets in Source Control:** Environment variables, credentials, keys, and local build artifacts are excluded via `.gitignore`.
