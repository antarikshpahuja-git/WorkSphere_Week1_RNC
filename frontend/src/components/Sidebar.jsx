import { NavLink, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  KanbanSquare,
  Users,
  FolderKanban,
  Activity,
  BarChart3,
  CheckSquare,
  Clock,
  LogOut,
  X,
} from 'lucide-react';
import Avatar from './Avatar';
import Logo from './Logo';
import { useAuth } from '../context/AuthContext';

const ROLE_QUICK_LINKS = {
  ADMIN: [
    { label: 'Users & Roles', href: '#users-roles', icon: Users },
    { label: 'All Projects', href: '#all-projects', icon: FolderKanban },
    { label: 'Activity Log', href: '#activity-log', icon: Activity },
  ],
  MANAGER: [
    { label: 'Active Projects', href: '#active-projects', icon: FolderKanban },
    { label: 'Team Performance', href: '#team-performance', icon: BarChart3 },
  ],
  EMPLOYEE: [
    { label: 'Assigned Tasks', href: '#assigned-tasks', icon: CheckSquare },
    { label: 'My Deadlines', href: '#progress-summary', icon: Clock },
  ],
};

function SidebarContent({ onClose }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const dashboardPath = user?.dashboardPath || '/unauthorized';
  const scopeLinks = ROLE_QUICK_LINKS[user?.role] || [];

  const handleLogout = async () => {
    await logout();
    onClose?.();
    navigate('/login', { replace: true });
  };

  const navLinkClass = ({ isActive }) =>
    `flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors ${
      isActive
        ? 'bg-indigo-600 text-white shadow-xs'
        : 'text-slate-300 hover:bg-slate-800 hover:text-white'
    }`;

  return (
    <div className="flex h-full flex-col bg-slate-900 text-slate-100 dark:border-r dark:border-slate-800 dark:bg-slate-900">
      {/* Brand header */}
      <div className="flex h-16 items-center justify-between border-b border-slate-800 px-5">
        <Logo variant="dark" subtitle="Project Workspace" />
        {onClose && (
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white lg:hidden"
            aria-label="Close navigation menu"
          >
            <X className="h-5 w-5" />
          </button>
        )}
      </div>

      {/* Primary navigation */}
      <nav className="flex-1 overflow-y-auto px-3 py-5 space-y-6" aria-label="Sidebar Navigation">
        <div>
          <p className="mb-2 px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Navigation
          </p>
          <div className="space-y-1">
            <NavLink to={dashboardPath} onClick={onClose} className={navLinkClass}>
              <LayoutDashboard className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>Dashboard</span>
            </NavLink>
            <NavLink to="/kanban" onClick={onClose} className={navLinkClass}>
              <KanbanSquare className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>Kanban Board</span>
            </NavLink>
          </div>
        </div>

        {/* Role-specific quick anchor links */}
        {scopeLinks.length > 0 && (
          <div>
            <p className="mb-2 px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              {user?.roleLabel} Scope
            </p>
            <div className="space-y-1">
              {scopeLinks.map((item) => {
                const Icon = item.icon;
                return (
                  <a
                    key={item.href}
                    href={`${dashboardPath}${item.href}`}
                    onClick={(e) => {
                      e.preventDefault();
                      navigate(dashboardPath);
                      onClose?.();
                      setTimeout(() => {
                        const targetId = item.href.replace('#', '');
                        const el = document.getElementById(targetId);
                        el?.scrollIntoView({ behavior: 'smooth', block: 'start' });
                      }, 60);
                    }}
                    className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-300 transition-colors hover:bg-slate-800 hover:text-white"
                  >
                    <Icon className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                    <span>{item.label}</span>
                  </a>
                );
              })}
            </div>
          </div>
        )}

      </nav>

      {/* Signed-in account summary & sign out */}
      <div className="border-t border-slate-800 p-3 space-y-2">
        {user && (
          <div className="flex items-center gap-2.5 rounded-lg bg-slate-800/60 px-3 py-2">
            <Avatar
              src={user.avatarUrl}
              preset={user.avatarPreset}
              initials={user.initials || 'WS'}
              alt={`${user.fullName || user.email} avatar`}
              size="md"
              fallbackClassName={user.avatarColor || 'bg-indigo-600 text-white'}
              className="ring-white/15"
            />
            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-semibold text-white">
                {user.fullName || user.email}
              </p>
              <p className="truncate text-[11px] text-slate-400">
                {user.jobTitle || user.roleLabel}
              </p>
            </div>
          </div>
        )}
        <button
          type="button"
          onClick={handleLogout}
          className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-300 transition-colors hover:bg-rose-500/15 hover:text-rose-300"
        >
          <LogOut className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>Sign Out</span>
        </button>
      </div>
    </div>
  );
}

export default function Sidebar({ mobileOpen, onCloseMobile }) {
  return (
    <>
      {/* Desktop persistent sidebar */}
      <aside className="hidden lg:fixed lg:inset-y-0 lg:left-0 lg:z-30 lg:flex lg:w-64 lg:flex-col">
        <SidebarContent />
      </aside>

      {/* Mobile slide-over drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden" role="dialog" aria-modal="true">
          <div
            className="fixed inset-0 bg-slate-900/60 backdrop-blur-[1px] dark:bg-black/70"
            onClick={onCloseMobile}
            aria-hidden="true"
          />
          <aside className="relative flex w-64 max-w-[80vw] flex-1 flex-col shadow-xl">
            <SidebarContent onClose={onCloseMobile} />
          </aside>
        </div>
      )}
    </>
  );
}
