# WorkSphere — Frontend

Responsive React + Vite + Tailwind CSS + React Router + Axios frontend prototype for **WorkSphere**.

**Current Status:** Day 2 complete (simulated login, Admin/Manager/Employee dashboards, static Kanban board). Spring Boot API integration begins on **Day 3**.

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
- `/kanban` — Static three-column Kanban board (`To Do`, `In Progress`, `Done`) with search, priority & assignee filters

> **Prototype Note:** Authentication on Day 2 is simulated in client-side `sessionStorage` and is clearly labeled in the UI.
