import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Menu, ChevronDown, LogOut, ShieldCheck, ArrowLeftRight } from 'lucide-react';
import Badge from './Badge';
import { useAuth } from '../context/AuthContext';
import { ROLE_PROFILES } from '../data/mockData';

function getPageMeta(pathname, roleLabel) {
  if (pathname.startsWith('/dashboard/admin')) {
    return { title: 'Admin Overview', subtitle: 'Organization-wide visibility across users, teams & projects' };
  }
  if (pathname.startsWith('/dashboard/manager')) {
    return { title: 'Manager Dashboard', subtitle: 'Track active projects, team workload & delivery pace' };
  }
  if (pathname.startsWith('/dashboard/employee')) {
    return { title: 'My Workspace', subtitle: 'Focus on assigned projects, priorities & upcoming deadlines' };
  }
  if (pathname.startsWith('/kanban')) {
    return { title: 'Kanban Task Board', subtitle: `Visual workflow grouped by status · ${roleLabel || 'Workspace'} View` };
  }
  return { title: 'WorkSphere', subtitle: 'Project & Task Management' };
}

export default function Header({ onOpenMobileMenu }) {
  const { user, switchRole, logout } = useAuth();
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  const meta = getPageMeta(pathname, user?.roleLabel);

  useEffect(() => {
    function handleOutsideClick(event) {
      if (menuRef.current && !menuRef.current.contains(event.target)) {
        setMenuOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  const handleSwitchRole = (role) => {
    const updated = switchRole(role);
    setMenuOpen(false);
    if (updated) navigate(updated.dashboardPath);
  };

  const handleLogout = () => {
    setMenuOpen(false);
    logout();
    navigate('/login');
  };

  return (
    <header className="sticky top-0 z-20 flex h-16 items-center justify-between gap-4 border-b border-slate-200 bg-white/95 px-4 backdrop-blur-xs sm:px-6 lg:px-8">
      <div className="flex min-w-0 items-center gap-3">
        <button
          type="button"
          onClick={onOpenMobileMenu}
          className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-slate-200 text-slate-600 hover:bg-slate-50 hover:text-slate-900 lg:hidden"
          aria-label="Open navigation menu"
        >
          <Menu className="h-5 w-5" />
        </button>

        <div className="min-w-0">
          <h1 className="truncate text-lg font-bold tracking-tight text-slate-900 sm:text-xl">
            {meta.title}
          </h1>
          <p className="hidden truncate text-xs text-slate-500 sm:block">{meta.subtitle}</p>
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-3">
        <span className="hidden items-center gap-1.5 rounded-full bg-amber-50 px-2.5 py-1 text-[11px] font-medium text-amber-700 ring-1 ring-inset ring-amber-200 md:inline-flex">
          <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
          Prototype Mode
        </span>

        {user?.role && (
          <div className="hidden sm:block">
            <Badge value={user.role} dot />
          </div>
        )}

        {/* User Profile Dropdown */}
        <div className="relative" ref={menuRef}>
          <button
            type="button"
            onClick={() => setMenuOpen((prev) => !prev)}
            className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-white py-1.5 pr-2.5 pl-1.5 text-left transition-colors hover:bg-slate-50"
            aria-expanded={menuOpen}
            aria-haspopup="menu"
          >
            <span
              className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-xs font-bold ${
                user?.avatarColor || 'bg-indigo-600 text-white'
              }`}
            >
              {user?.initials || 'WS'}
            </span>
            <span className="hidden min-w-0 sm:block">
              <span className="block truncate text-xs font-semibold text-slate-900">
                {user?.name || 'Workspace User'}
              </span>
              <span className="block truncate text-[11px] text-slate-500">
                {user?.title || user?.roleLabel}
              </span>
            </span>
            <ChevronDown className="h-4 w-4 text-slate-400" aria-hidden="true" />
          </button>

          {menuOpen && (
            <div
              role="menu"
              className="absolute right-0 mt-2 w-60 rounded-xl border border-slate-200 bg-white p-1.5 shadow-lg"
            >
              <div className="border-b border-slate-100 px-3 py-2">
                <p className="text-sm font-semibold text-slate-900">{user?.name}</p>
                <p className="truncate text-xs text-slate-500">{user?.email}</p>
              </div>

              <div className="border-b border-slate-100 py-1.5">
                <p className="flex items-center gap-1.5 px-3 py-1 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  <ArrowLeftRight className="h-3 w-3" aria-hidden="true" />
                  Switch Demo Role
                </p>
                {Object.values(ROLE_PROFILES).map((profile) => (
                  <button
                    key={profile.role}
                    type="button"
                    role="menuitem"
                    onClick={() => handleSwitchRole(profile.role)}
                    className={`flex w-full items-center justify-between rounded-lg px-3 py-1.5 text-sm transition-colors ${
                      user?.role === profile.role
                        ? 'bg-indigo-50 font-semibold text-indigo-700'
                        : 'text-slate-700 hover:bg-slate-50'
                    }`}
                  >
                    <span>{profile.roleLabel}</span>
                    <span className="text-[11px] text-slate-400">{profile.name}</span>
                  </button>
                ))}
              </div>

              <div className="pt-1.5">
                <button
                  type="button"
                  role="menuitem"
                  onClick={handleLogout}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium text-rose-600 transition-colors hover:bg-rose-50"
                >
                  <LogOut className="h-4 w-4" aria-hidden="true" />
                  Sign Out
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </header>
  );
}
