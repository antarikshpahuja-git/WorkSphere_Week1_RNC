# WorkSphere — UI Wireframes & Navigation Flows

This document reflects the **actual implemented WorkSphere UI** across all routes, dashboards, modals, and role-based controls. Obsolete prototype controls (role selector, role switcher, mock activity items, fake metrics, and static diagnostics) have been removed.

---

## 1. Navigation & Route Guard Flow

```mermaid
flowchart TD
    L["Login Page (/login)<br/>Email + Password (Backend Auth)"] --> API["POST /api/auth/login<br/>DB role & HttpOnly refresh cookie"]
    API -->|ADMIN| AD["Admin Dashboard (/dashboard/admin)<br/>RoleGuard(['ADMIN'])"]
    API -->|MANAGER| MD["Manager Dashboard (/dashboard/manager)<br/>RoleGuard(['MANAGER'])"]
    API -->|EMPLOYEE| ED["Employee Dashboard (/dashboard/employee)<br/>RoleGuard(['EMPLOYEE'])"]
    AD --> KB["Kanban Board (/kanban)<br/>RequireAuth"]
    MD --> KB
    ED --> KB
    AD -. "Unauthorized URL" .-> U["403 Unauthorized (/unauthorized)"]
    MD -. "Unauthorized URL" .-> U
    ED -. "Unauthorized URL" .-> U
    U --> L
```

On reload, `AppRoutes` renders a centered `AuthLoadingScreen` while `AuthProvider` executes `restoreSessionOnce()`. Unauthenticated users are redirected to `/login`.

---

## 2. Login Page (`/login`)

```text
+----------------------------------------------------------------------------------+
|  +----------------------------------+   +-------------------------------------+  |
|  |         BRANDING PANEL           |   |            LOGIN CARD               |  |
|  |     (Deep Indigo Gradient)       |   |                                     |  |
|  |  [W] WorkSphere                  |   |  Welcome back                       |  |
|  |  Project & Task Management       |   |  Sign in with your work credentials |  |
|  |                                  |   |  [Server Error Banner if 401/403]   |  |
|  |  • Role-oriented dashboards      |   |                                     |  |
|  |  • Visual 3-column Kanban board  |   |  Email Address                      |  |
|  |  • Project progress & RBAC       |   |  [ name@company.com              ]  |  |
|  |                                  |   |                                     |  |
|  |  +----------------------------+  |   |  Password                           |  |
|  |  | Platform Capabilities      |  |   |  [ ••••••••••••••••      [Eye] ]  |  |
|  |  | RBAC   | Kanban  | JWT     |  |   |                                     |  |
|  |  | 3 Roles| 3 Cols  | API     |  |   |  [          Sign In              ]  |  |
|  |  +----------------------------+  |   |  Secure access to your workspace.   |  |
|  +----------------------------------+   +-------------------------------------+  |
+----------------------------------------------------------------------------------+
```

- Mobile (`< 1024px`) stacks the brand logo above the centered sign-in card.
- No role selector, no pre-filled credentials, duplicate-submit protection with spinner.

---

## 3. Admin Dashboard (`/dashboard/admin`)

```text
+------------------+---------------------------------------------------------------+
|  [W] WorkSphere  |  Admin Overview            [ADMIN]  [XX] Full Name         v  |
|                  +---------------------------------------------------------------+
|  NAVIGATION      |  +-------------+ +-------------+ +-------------+ +----------+ |
|  > Dashboard     |  | Total Users | | Active Proj | | Active Teams| | Avg Prog | |
|  • Kanban Board  |  |  (live DB)  | |  (live DB)  | |  (live DB)  | | (live DB)| |
|                  |  +-------------+ +-------------+ +-------------+ +----------+ |
|  ADMIN SCOPE     |                                                               |
|  • Users & Roles |  +----------------------------------+ +---------------------+ |
|  • All Projects  |  | All Projects & Teams Overview    | | Recent Platform     | |
|  • Activity Log  |  | [Refresh] [Create Project] [KB→] | | Activity            | |
|                  |  | Project | Team | Mgr | Prog | St | | (Unavailable state: | |
|  --------------  |  | ...live rows + [View] button...  | |  no backend API)    | |
|  [XX] Full Name  |  +----------------------------------+ +---------------------+ |
|  Job / Role      |                                                               |
|  [Sign Out]      |  +----------------------------------+ +---------------------+ |
|                  |  | User & Role Directory            | | System Information  | |
|                  |  | [Refresh] [Create User]          | | (Unavailable state: | |
|                  |  | [All][Admin][Manager][Employee]  | |  no diagnostics API)| |
|                  |  | User | Title | Role▼ | St | Acts | +---------------------+ |
|                  |  | ...[Eye Details][Act/Deact]...   |                         |
|                  |  +----------------------------------+ +---------------------+ |
|                  |                                       | Teams Snapshot      | |
|                  |  +----------------------------------+ | Live member counts  | |
|                  |  | Teams & Membership               | | (click scrolls to   | |
|                  |  | [Refresh] [Create Team]          | |  selected team)     | |
|                  |  | Team List  | Selected Team Panel | +---------------------+ |
|                  |  |  (live)    | • Team Manager [▼]  |                         |
|                  |  |            |   [Assign/Chg/Rem]  |                         |
|                  |  |            | • Add Member [▼][+] |                         |
|                  |  |            | • Member list [Rem] |                         |
|                  |  +----------------------------------+                         |
+------------------+---------------------------------------------------------------+
```

- **Modals:** `CreateUserModal` (name, email, password 12–200 chars, role, optional job title), User Details modal (`GET /api/admin/users/{id}`), `CreateTeamModal` (name, optional description, optional active `MANAGER`), `CreateProjectModal`, `ProjectDetailModal`.
- **Safety:** Current admin cannot deactivate their own account; changing a user's role or deactivating warns that active sessions are revoked.

---

## 4. Manager Dashboard (`/dashboard/manager`)

```text
+------------------+---------------------------------------------------------------+
|  [W] WorkSphere  |  Manager Dashboard        [MANAGER] [XX] Full Name         v  |
|                  +---------------------------------------------------------------+
|  NAVIGATION      |  Good morning, <FirstName>                 [View Kanban →]    |
|  > Dashboard     |                                                               |
|  • Kanban Board  |  +-------------+ +-------------+ +-------------+ +----------+ |
|                  |  | Managed Proj| | Open Tasks  | | At-Risk Proj| | On-Time  | |
|  MANAGER SCOPE   |  |  (live DB)  | |  (live DB)  | |  (live DB)  | |    —     | |
|  • Active Proj.  |  +-------------+ +-------------+ +-------------+ +----------+ |
|  • Team Perf.    |                                                               |
|                  |  Active Projects        [Refresh] [Create Project] [Tasks →]  |
|  --------------  |  +----------------------+ +----------------------+            |
|  [XX] Full Name  |  | Live ProjectCard     | | Live ProjectCard     |            |
|  Job / Role      |  | Team · Lead · Status | | Progress Bar · End   |            |
|  [Sign Out]      |  | [View details →]     | | [View details →]     |            |
|                  |  +----------------------+ +----------------------+            |
|                  |                                                               |
|                  |  +----------------------------------+ +---------------------+ |
|                  |  | Team Task Distribution (live)    | | Recent Team Updates | |
|                  |  | Assignee | Done | Prog | ToDo | T| | (Unavailable state: | |
|                  |  | (computed from GET /api/tasks)   | |  no backend API)    | |
|                  |  +----------------------------------+ +---------------------+ |
+------------------+---------------------------------------------------------------+
```

- `Create Project` is enabled only when the manager owns at least one team.
- `Team On-Time Rate` shows `—` (`Not tracked by backend yet`) because tasks have no completion-timestamp/SLA field.

---

## 5. Employee Dashboard (`/dashboard/employee`)

```text
+------------------+---------------------------------------------------------------+
|  [W] WorkSphere  |  My Workspace            [EMPLOYEE] [XX] Full Name         v  |
|                  +---------------------------------------------------------------+
|  NAVIGATION      |  Welcome back, <FirstName>                 [Open Kanban →]    |
|  > Dashboard     |                                                               |
|  • Kanban Board  |  +-------------+ +-------------+ +-------------+ +----------+ |
|                  |  | Assigned Prj| | To Do       | | In Progress | | Completed| |
|  EMPLOYEE SCOPE  |  |  (live DB)  | |  (live DB)  | |  (live DB)  | | (live DB)| |
|  • Assigned Tasks|  +-------------+ +-------------+ +-------------+ +----------+ |
|  • My Deadlines  |                                                               |
|                  |  +----------------------------------+ +---------------------+ |
|  --------------  |  | My Assigned Tasks  [Refresh]     | | Assigned Projects   | |
|  [XX] Full Name  |  | [All][To Do][In Progress][Done]  | | [Refresh]           | |
|  Job / Role      |  | Task | Priority | Due | St▼ |Eye | | Live ProjectCards   | |
|  [Sign Out]      |  +----------------------------------+ | [View details →]    | |
|                  |                                       +---------------------+ |
|                  |  +----------------------------------+ +---------------------+ |
|                  |  | Personal Progress Summary        | | My Recent Activity  | |
|                  |  | Weighted % bar (live tasks)      | | (Unavailable state: | |
|                  |  | Earliest open deadline (live)    | |  no backend API)    | |
|                  |  +----------------------------------+ +---------------------+ |
+------------------+---------------------------------------------------------------+
```

- Inline status dropdown updates via `PATCH /api/tasks/{id}/status`. Read-only `TaskDetailModal` and `ProjectDetailModal` open on click. No create/edit/delete controls.

---

## 6. Kanban Board (`/kanban`)

```text
+----------------------------------------------------------------------------------+
|  [Search tasks/projects] [Priority▼] [Project▼] [Assignee▼] [Reset]              |
|  [N Tasks] [Refresh] [New Task (ADMIN/MANAGER only)]                             |
+----------------------------------------------------------------------------------+
|  +------------------------+ +------------------------+ +----------------------+  |
|  | TO DO              (n) | | IN PROGRESS        (n) | | DONE             (n) |  |
|  |------------------------| |------------------------| |----------------------|  |
|  | +--------------------+ | | +--------------------+ | | +------------------+ |  |
|  | | [PRIO] #id [Eye]   | | | | [PRIO] #id [Eye]   | | | | [PRIO] #id [Eye] | |  |
|  | |    [Edit][Del]*    | | | |    [Edit][Del]*    | | | |    [Edit][Del]*  | |  |
|  | | Title & Desc       | | | | Title & Desc       | | | | Title & Desc     | |  |
|  | | Project name       | | | | Project name       | | | | Project name     | |  |
|  | | [XX] Assignee  Due | | | | [XX] Assignee  Due | | | | [XX] Assignee Due| |  |
|  | | Status: [Select ▼] | | | | Status: [Select ▼] | | | | Status:[Select ▼]| |  |
|  | +--------------------+ | | +--------------------+ | | +------------------+ |  |
|  +------------------------+ +------------------------+ +----------------------+  |
+----------------------------------------------------------------------------------+
```

`*` Edit and Delete buttons render only for `ADMIN` and `MANAGER`.
- **Filters:** Project filter keyed by `projectId`; assignee filter keyed by `assignedToId` (with `UNASSIGNED` sentinel for `null`).
- **Modals:** `CreateTaskModal` (handles both create and edit modes; loads active team members from `GET /api/teams/{teamId}/members`; keeps `projectId` immutable in edit mode) and `TaskDetailModal` (`GET /api/tasks/{id}`, shows creator, team ID, timestamps, and role-scoped Edit/Delete).
- **States:** Loading spinner, explicit error banner + Retry (no fake fallback), empty state.

---

## 7. Future UI Concepts (Not Yet Implemented)

- Drag-and-drop Kanban reordering.
- Activity feed entries and audit log viewer.
- Live system diagnostics panel.
- Self-service password change / reset screens.
- In-app confirmation modals replacing `window.confirm`.
- Server-side pagination controls.
