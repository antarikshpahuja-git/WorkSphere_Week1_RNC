# WorkSphere — UI Wireframes & Navigation Flows

This document defines the low-fidelity UI wireframes for **WorkSphere**'s Week 1 screens:

1. **Login Page** (Desktop & Mobile)
2. **Admin Dashboard**
3. **Manager Dashboard**
4. **Employee Dashboard**
5. **Shared Navigation & Kanban Board Reference**

These wireframes guide Day 2 frontend implementation to ensure consistent layout, role-specific focus, and SaaS-quality visual hierarchy.

---

## 1. Navigation & Role Flow

```mermaid
flowchart TD
    L["Login Page (/login)<br/>Email + Password + Role Demo Selector"] --> R{"Simulated Role<br/>(Week 1 Prototype)"}
    R -->|Admin| AD["Admin Dashboard (/dashboard/admin)"]
    R -->|Manager| MD["Manager Dashboard (/dashboard/manager)"]
    R -->|Employee| ED["Employee Dashboard (/dashboard/employee)"]
    AD --> KB["Kanban Board (/kanban)"]
    MD --> KB
    ED --> KB
    KB --> L
```

---

## 2. Login Page Wireframe

### Desktop Split-Layout (`>= 1024px`)

```text
+----------------------------------------------------------------------------------+
|                                                                                  |
|  +----------------------------------+   +-------------------------------------+  |
|  |         BRANDING PANEL           |   |            LOGIN CARD               |  |
|  |     (Deep Indigo Gradient)       |   |                                     |  |
|  |                                  |   |  Welcome back                       |  |
|  |  [W] WorkSphere                  |   |  Sign in to access your workspace   |  |
|  |                                  |   |                                     |  |
|  |  "Plan smarter. Align teams.     |   |  [Info Banner: Week 1 Prototype —   |  |
|  |   Deliver every project on time."|   |   Simulated client-side login]      |  |
|  |                                  |   |                                     |  |
|  |  • Role-based dashboards         |   |  Email Address                      |  |
|  |  • Visual Kanban task tracking   |   |  [ name@company.com              ]  |  |
|  |  • Real-time progress clarity    |   |  (inline validation message)        |  |
|  |                                  |   |                                     |  |
|  |  +----------------------------+  |   |  Password                           |  |
|  |  | Mini Preview Card:         |  |   |  [ ••••••••••••••••      [Eye] ]  |  |
|  |  | 12 Projects | 94% On-time  |  |   |  (show/hide toggle + validation)    |  |
|  |  +----------------------------+  |   |                                     |  |
|  |                                  |   |  Select Workspace Role (Demo)       |  |
|  |                                  |   |  ( ) Admin  (•) Manager  ( ) Emp.   |  |
|  |                                  |   |                                     |  |
|  |                                  |   |  [          Sign In              ]  |  |
|  |                                  |   |                                     |  |
|  +----------------------------------+   +-------------------------------------+  |
|                                                                                  |
+----------------------------------------------------------------------------------+
```

### Mobile Layout (`< 768px`)

```text
+----------------------------------+
|  [W] WorkSphere                  |
|  Project & Task Management       |
+----------------------------------+
|  Welcome back                    |
|  [Prototype Notice Banner]       |
|                                  |
|  Email Address                   |
|  [ name@company.com           ]  |
|                                  |
|  Password                        |
|  [ ••••••••••••••       [Eye] ]  |
|                                  |
|  Workspace Role (Demo)           |
|  [ Admin | Manager | Employee ]  |
|                                  |
|  [          Sign In           ]  |
+----------------------------------+
```

**Key UX Notes:**
- Clear brand mark and tagline establish SaaS identity immediately.
- Explicit prototype notice distinguishes Week 1 simulated authentication from production security.
- Inline error states appear below invalid email/password inputs; password input includes an accessible show/hide toggle button.

---

## 3. Admin Dashboard Wireframe

**Purpose:** Organization-wide visibility over users, roles, teams, projects, and system activity.

```text
+------------------+---------------------------------------------------------------+
|  [W] WorkSphere  |  Admin Overview            [Role: Admin]  [AP] Admin User  v  |
|                  +---------------------------------------------------------------+
|  NAVIGATION      |                                                               |
|  > Dashboard     |  +-------------+ +-------------+ +-------------+ +----------+ |
|  • Kanban Board  |  | Total Users | | Active Proj | | Active Teams| | Task Done| |
|                  |  |     48      | |     12      | |      6      | |   78%    | |
|  ADMIN SCOPE     |  | +4 this mo  | | 3 near due  | | 100% active | | +6% wk   | |
|  (Dashboard      |  +-------------+ +-------------+ +-------------+ +----------+ |
|   anchor links)  |                                                               |
|  • Users & Roles |  +----------------------------------+ +---------------------+ |
|  • All Projects  |  |  All Projects & Teams Overview   | |  Recent Platform    | |
|  • Activity Log  |  |----------------------------------| |  Activity           | |
|                  |  | Project       | Team   | Status  | |---------------------| |
|  --------------  |  | Cloud Portal  | Core   | Active  | | • Priya created     | |
|  [Switch Role]   |  | Mobile App v2 | Mobile | At Risk | |   task #104 (10m)   | |
|  [Sign Out]      |  | Billing Sync  | FinOps | Active  | | • Role updated for  | |
|                  |  | Design System | UX     | Done    | |   Rohan (1h ago)    | |
|                  |  +----------------------------------+ | • New team "QA"     | |
|                  |                                       |   added (3h ago)    | |
|                  |  +----------------------------------+ +---------------------+ |
|                  |  |  User & Role Directory           | |  System Information | |
|                  |  |----------------------------------| |---------------------| |
|                  |  | Name       | Role     | Status   | | Mode: Week 1 Demo   | |
|                  |  | Priya S.   | Manager  | Active   | | API:  Spring Boot   | |
|                  |  | Aarav M.   | Employee | Active   | | DB:   MySQL (Spec)  | |
|                  |  | Rohan K.   | Admin    | Active   | | Storage: In-Memory  | |
|                  |  +----------------------------------+ +---------------------+ |
+------------------+---------------------------------------------------------------+
```

**Key Widgets:**
- 4 top KPI cards (`Total Users`, `Active Projects`, `Active Teams`, `Task Completion Rate`).
- Organization-wide Projects & Teams summary table with status badges.
- User & Role Directory table highlighting Admin, Manager, and Employee distribution.
- Chronological Platform Activity Feed & concise System Information card.

---

## 4. Manager Dashboard Wireframe

**Purpose:** Enable managers to steer projects, monitor team performance, and oversee task flow.

```text
+------------------+---------------------------------------------------------------+
|  [W] WorkSphere  |  Manager Dashboard         [Role: Manager] [PS] Priya S.   v  |
|                  +---------------------------------------------------------------+
|  NAVIGATION      |  Good morning, Priya. Here is your project snapshot.          |
|  > Dashboard     |                                                               |
|  • Kanban Board  |  +-------------+ +-------------+ +-------------+ +----------+ |
|                  |  | My Projects | | Open Tasks  | | Overdue     | | Team Vel.| |
|  MANAGER SCOPE   |  |      4      | |     23      | |      2      | |   84%    | |
|  • Projects      |  | 1 at risk   | | 9 in prog   | | Needs focus | | On track | |
|  • Team Perf.    |  +-------------+ +-------------+ +-------------+ +----------+ |
|                  |                                                               |
|  --------------  |  Active Projects                             [View Kanban ->] |
|  [Switch Role]   |  +----------------------+ +----------------------+            |
|  [Sign Out]      |  | Cloud Portal         | | Mobile App v2        |            |
|                  |  | Lead: Priya · 5 mem  | | Lead: Priya · 4 mem  |            |
|                  |  | [========--] 78%     | | [=====-----] 52%     |            |
|                  |  | Due: Jan 15  [Active]| | Due: Jan 08 [At Risk]|            |
|                  |  +----------------------+ +----------------------+            |
|                  |                                                               |
|                  |  +----------------------------------+ +---------------------+ |
|                  |  |  Team Performance & Workload     | |  Recent Team Updates| |
|                  |  |----------------------------------| |---------------------| |
|                  |  | Member    | Done | Prog | Load   | | • Aarav moved task  | |
|                  |  | Aarav M.  |  7   |  2   | Normal | |   to In Progress    | |
|                  |  | Meera R.  |  5   |  4   | High   | | • Kabir completed   | |
|                  |  | Kabir D.  |  8   |  1   | Normal | |   API schema doc    | |
|                  |  +----------------------------------+ +---------------------+ |
+------------------+---------------------------------------------------------------+
```

**Key Widgets:**
- Manager KPI row (`Managed Projects`, `Open Tasks`, `Overdue`, `Team Completion %`).
- Project overview cards with visual progress bars, member counts, due dates, and health badges.
- Team Performance & Workload table showing per-member distribution.
- Direct CTA to the Kanban Board for task oversight.

---

## 5. Employee Dashboard Wireframe

**Purpose:** Give individual contributors immediate clarity on assigned projects, priorities, and deadlines.

```text
+------------------+---------------------------------------------------------------+
|  [W] WorkSphere  |  My Workspace            [Role: Employee]  [AM] Aarav M.   v  |
|                  +---------------------------------------------------------------+
|  NAVIGATION      |  Welcome back, Aarav. Focus on your top priorities today.     |
|  > Dashboard     |                                                               |
|  • Kanban Board  |  +-------------+ +-------------+ +-------------+ +----------+ |
|                  |  | My Projects | | To Do       | | In Progress | | Completed| |
|  MY WORKSPACE    |  |      2      | |      3      | |      2      | |    9     | |
|  • Assigned      |  | Active      | | 1 high prio | | On schedule | | This mo  | |
|  • Deadlines     |  +-------------+ +-------------+ +-------------+ +----------+ |
|                  |                                                               |
|  --------------  |  +----------------------------------+ +---------------------+ |
|  [Switch Role]   |  |  My Assigned Tasks               | |  Assigned Projects  | |
|  [Sign Out]      |  |----------------------------------| |---------------------| |
|                  |  | Task          | Prio | Due | St. | | Cloud Portal        | |
|                  |  | Build Sidebar | HIGH | 12/28| IP | | Role: Frontend Dev  | |
|                  |  | Auth Form UI  | MED  | 12/30| TD | | [=======---] 78%    | |
|                  |  | Unit Tests    | LOW  | 01/04| DN | |---------------------| |
|                  |  |               [Open Kanban ->]   | | Design System       | |
|                  |  +----------------------------------+ | Role: Contributor   | |
|                  |                                       | [=========-] 90%    | |
|                  |  +----------------------------------+ +---------------------+ |
|                  |  |  Personal Progress Summary       | |  Recent Activity    | |
|                  |  |  [============---] 64% Complete  | | • You updated task  | |
|                  |  |  Next deadline: Dec 28 (2 days)  | | • Manager commented | |
|                  |  +----------------------------------+ +---------------------+ |
+------------------+---------------------------------------------------------------+
```

**Key Widgets:**
- Personal KPI row (`Assigned Projects`, `To Do`, `In Progress`, `Completed`).
- Focused `My Assigned Tasks` table with priority badge, due date, and status indicator.
- `Assigned Projects` sidebar card with progress bars.
- Personal completion bar highlighting the next upcoming deadline.

---

## 6. Kanban Board Reference (Shared Across Roles)

```text
+-------------------------------------------------------------------------------+
|  Kanban Task Board                          [Status: Static / Live API Badge] |
|  +-----------------------+ +-----------------------+ +----------------------+ |
|  | TO DO            (3)  | | IN PROGRESS      (2)  | | DONE            (3)  | |
|  |-----------------------| |-----------------------| |----------------------| |
|  | +-------------------+ | | +-------------------+ | | +------------------+ | |
|  | | [HIGH]            | | | | [HIGH]            | | | | [LOW]            | | |
|  | | Auth Form Valid.  | | | | Build Sidebar Nav | | | | ER Diagram Spec  | | |
|  | | Inline email &    | | | | Responsive shell  | | | | Normalize MySQL  | | |
|  | | pwd validation... | | | | for 3 user roles  | | | | schema & keys    | | |
|  | | [AM] · Dec 30     | | | | [AM] · Dec 28     | | | | [PS] · Dec 23    | | |
|  | | Status: To Do     | | | | Status: In Prog.  | | | | Status: Done     | | |
|  | +-------------------+ | | +-------------------+ | | +------------------+ | |
|  +-----------------------+ +-----------------------+ +----------------------+ |
+-------------------------------------------------------------------------------+
```

- On mobile (`< 768px`), columns stack vertically with clear column headers and task counts so cards remain readable without cramped horizontal scrolling.
- The sidebar collapses into a slide-out mobile drawer opened from a hamburger button in the top header.
