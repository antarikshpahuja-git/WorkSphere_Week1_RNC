# WorkSphere — Frontend

Responsive React + Vite + Tailwind CSS + React Router + Axios frontend for **WorkSphere**.

**Current Status:** Day 3 complete (simulated login, Admin/Manager/Employee dashboards, and Kanban board integrated with Spring Boot `GET`/`POST /api/tasks` plus graceful static fallback when offline).

## Environment Configuration

Copy `.env.example` to `.env.local` if you need to change the backend URL:

```bash
cp .env.example .env.local
```

Default API base URL:

```env
VITE_API_BASE_URL=http://localhost:8080/api
```

## Run Locally

```bash
cd frontend
npm install
npm run dev
```

Open the URL printed by Vite (default: `http://localhost:5173`).

## Production Build

```bash
npm run build
npm run preview
```

## Available Routes

- `/login` — Responsive simulated login page with validation, password toggle & role selector
- `/dashboard/admin` — Organization KPIs, all projects/teams table, filterable user directory, activity log & system info
- `/dashboard/manager` — Managed project cards, team performance/workload table & updates
- `/dashboard/employee` — Personal KPIs, filterable assigned tasks, assigned projects & sprint progress summary
- `/kanban` — Three-column Kanban board (`To Do`, `In Progress`, `Done`) connected to Spring Boot `GET /api/tasks` and `POST /api/tasks` with loading, error, empty, and offline fallback states

> **Prototype Note:** Authentication is simulated in client-side `sessionStorage`, and Week 1 backend task storage is in-memory (resets on backend restart).
