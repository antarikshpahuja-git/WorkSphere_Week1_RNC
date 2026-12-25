# WorkSphere — Frontend

Responsive React `18`, Vite `6`, Tailwind CSS `v4`, React Router `v6`, and Axios single-page application for **WorkSphere**, integrated with the Spring Boot + PostgreSQL REST API.

---

## Environment Configuration

Copy `.env.example` to `.env.local` if you need to override the backend API URL:

```powershell
cp .env.example .env.local
```

```env
VITE_API_BASE_URL=http://localhost:8080/api
```

Keep the frontend and backend hostnames consistent during local development (e.g., both `localhost`, not mixed `localhost` and `127.0.0.1`) so `HttpOnly` refresh cookies and `XSRF-TOKEN` cookies are sent and readable properly.

---

## Run & Build Commands

```powershell
cd frontend
npm install
npm run dev      # Dev server at http://localhost:5173
npm run build    # Production bundle in frontend/dist/
npm run preview  # Preview production bundle locally
```

---

## Project Structure

```text
frontend/src/
├── components/
│   ├── admin/                # CreateUserModal, CreateTeamModal, UserManagementSection, TeamManagementSection
│   ├── projects/             # CreateProjectModal, ProjectDetailModal
│   ├── tasks/                # TaskDetailModal
│   ├── ActivityFeed.jsx      # Reusable card showing honest unavailable/empty state
│   ├── Badge.jsx, Logo.jsx, ProgressBar.jsx, StatCard.jsx
│   ├── CreateTaskModal.jsx   # Create & edit task modal (real projects + active team members)
│   ├── Header.jsx, Sidebar.jsx
│   ├── KanbanColumn.jsx, TaskCard.jsx, ProjectCard.jsx
├── context/AuthContext.jsx   # Backend-driven session state & startup restore
├── layouts/DashboardLayout.jsx
├── pages/                    # LoginPage, UnauthorizedPage, Admin/Manager/EmployeeDashboard, KanbanBoardPage
├── routes/AppRoutes.jsx      # RequireAuth, RoleGuard, AuthLoadingScreen
├── services/api.js           # Axios clients, in-memory JWT, CSRF, single-flight & Web Locks refresh
├── styles/index.css
└── utils/                    # userMapper.js, taskMapper.js
```

---

## Authentication, Token & CSRF Architecture

- **Memory-only access tokens:** Short-lived JWT access tokens live strictly inside module scope in `src/services/api.js` (never written to `localStorage` or `sessionStorage`).
- **HttpOnly refresh cookie:** Managed exclusively by the backend (`worksphere_refresh` at `Path=/api/auth`). Sent automatically via `withCredentials: true`.
- **Startup session restoration:** `AuthProvider` calls `restoreSessionOnce()` on mount while `AppRoutes` displays an `AuthLoadingScreen` gate. React 18 `<StrictMode>` stays enabled; `restoreSessionOnce()` deduplicates StrictMode's double-mount into one `POST /api/auth/refresh`.
- **Single-flight & cross-tab coordination:** Concurrent `401` responses inside a tab share one `refreshPromise`; `navigator.locks` (`worksphere-auth-refresh`) serializes concurrent refreshes across multiple tabs (with graceful fallback when unavailable). `authGeneration` discards stale refreshes if logout or a new login occurs mid-flight.
- **Explicit CSRF handling:** `api.js` reads the `XSRF-TOKEN` cookie explicitly and attaches `X-XSRF-TOKEN` on `POST /api/auth/refresh` and `POST /api/auth/logout`, calling `GET /api/auth/csrf` first if missing and retrying once on CSRF `403`.
- **Error isolation:** Auth lifecycle requests use a separate bare `authClient` Axios instance so they never recurse through the `401` retry interceptor. Resource requests retry at most once after a successful refresh.

---

## Application Routes

| Path | Access | Description |
| :--- | :--- | :--- |
| `/login` | Public | Email/password sign-in; redirects authenticated users to their role dashboard |
| `/unauthorized` | Authenticated | `403 Access Denied` screen with link back to the user's own dashboard and sign-out |
| `/dashboard/admin` | `RoleGuard(['ADMIN'])` | Live KPIs, Projects overview + create/details, User Management, Teams & Membership (+ Manager assignment) |
| `/dashboard/manager` | `RoleGuard(['MANAGER'])` | Managed project KPIs & cards (+ create/details), live `Open Tasks` KPI, live Team Task Distribution |
| `/dashboard/employee` | `RoleGuard(['EMPLOYEE'])` | Assigned projects (read-only details), personal task KPIs, inline status updates, progress summary & next deadline |
| `/kanban` | `RequireAuth` | Three-column Kanban board (`To Do`, `In Progress`, `Done`) with real API data and role-scoped controls |
| `/` and `*` | Any | Redirects to `user.dashboardPath` if authenticated, else `/login` |

Frontend route guards are strictly for navigation UX; Spring Security and service-layer checks remain authoritative.

---

## API Integration & Data Notes

- **Zero mock data or offline fallbacks:** All users, teams, projects, and tasks come strictly from the Spring Boot REST API (`src/services/api.js`). Failed requests show explicit error banners with Retry actions.
- **Role-specific Kanban behavior:**
  - `ADMIN` / `MANAGER`: create, edit (project immutable), update status, delete (with confirmation), and inspect task details.
  - `EMPLOYEE`: view details and update status of assigned tasks only (create/edit/delete hidden).
- **Honest unavailable states:** Activity feeds (`Recent Platform Activity`, `Recent Team Updates`, `My Recent Activity`), Admin `System Information`, and Manager `Team On-Time Rate` display clear unavailable states because no corresponding backend endpoints or completion-timestamp fields exist.
- **Production hosting & proxy configuration:**
  - In production builds (`import.meta.env.PROD`), `resolveApiBaseUrl()` in `src/services/api.js` defaults to same-origin `/api` (never silently falls back to `localhost`). Local dev continues to default to `http://localhost:8080/api`.
  - `public/_redirects` configures SPA deep-link fallback (`/* /index.html 200`) and `public/_headers` applies CSP (preserving Google Fonts), `Referrer-Policy`, `Permissions-Policy`, `X-Content-Type-Options`, and `X-Frame-Options` on Cloudflare Pages.
  - `functions/api/[[path]].js` proxies `/api/*` to the server-side `BACKEND_ORIGIN` environment variable, forwarding allowlisted auth/CSRF headers and preserving multiple `Set-Cookie` headers independently via `Headers.getSetCookie()`.
  - `authClient` uses a `70s` wake timeout for cold-start resilience (normal API calls use `15s`); `AuthLoadingScreen` and `LoginPage` show a delayed wake message after `4s` without infinite retries.
  - Top-level `ErrorBoundary` in `src/components/ErrorBoundary.jsx` provides a clean recovery UI without exposing internal stack traces.
- **Note on `react-router-dom`:** `6.30.6` remains installed (see Phase 2A audit: the 4 advisories in `npm audit` do not affect this client-only `BrowserRouter` SPA with allowlisted internal routes; upgrade to `7.x` in a dedicated migration task with E2E routing tests).
