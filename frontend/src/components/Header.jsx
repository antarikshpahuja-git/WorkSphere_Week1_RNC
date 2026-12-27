import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Menu, ChevronDown, LogOut, Camera } from 'lucide-react';
import Avatar from './Avatar';
import Badge from './Badge';
import ProfileAvatarModal from './ProfileAvatarModal';
import ThemeToggle from './ThemeToggle';
import { useAuth } from '../context/AuthContext';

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
  const { user, logout } = useAuth();
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);
  const [avatarModalOpen, setAvatarModalOpen] = useState(false);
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

  const handleLogout = async () => {
    setMenuOpen(false);
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <header className="sticky top-0 z-20 flex h-16 items-center justify-between gap-4 border-b border-slate-200 bg-white/95 px-4 backdrop-blur-xs sm:px-6 lg:px-8 dark:border-slate-800 dark:bg-slate-900/95">
      <div className="flex min-w-0 items-center gap-3">
        <button
          type="button"
          onClick={onOpenMobileMenu}
          className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-slate-200 text-slate-600 hover:bg-slate-50 hover:text-slate-900 lg:hidden dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800 dark:hover:text-slate-100"
          aria-label="Open navigation menu"
        >
          <Menu className="h-5 w-5" />
        </button>

        <div className="min-w-0">
          <h1 className="truncate text-lg font-bold tracking-tight text-slate-900 sm:text-xl dark:text-slate-100">
            {meta.title}
          </h1>
          <p className="hidden truncate text-xs text-slate-500 sm:block dark:text-slate-400">{meta.subtitle}</p>
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-2 sm:gap-3">
        <ThemeToggle />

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
            className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-white py-1.5 pr-2.5 pl-1.5 text-left transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:hover:bg-slate-700/80"
            aria-expanded={menuOpen}
            aria-haspopup="menu"
          >
            <Avatar
              src={user?.avatarUrl}
              preset={user?.avatarPreset}
              initials={user?.initials || 'WS'}
              alt={`${user?.fullName || 'Workspace User'} avatar`}
              size="sm"
              fallbackClassName={user?.avatarColor || 'bg-indigo-600 text-white'}
            />
            <span className="hidden min-w-0 sm:block">
              <span className="block truncate text-xs font-semibold text-slate-900 dark:text-slate-100">
                {user?.fullName || 'Workspace User'}
              </span>
              <span className="block truncate text-[11px] text-slate-500 dark:text-slate-400">
                {user?.jobTitle || user?.roleLabel}
              </span>
            </span>
            <ChevronDown className="h-4 w-4 text-slate-400 dark:text-slate-500" aria-hidden="true" />
          </button>

          {menuOpen && (
            <div
              role="menu"
              className="absolute right-0 mt-2 w-60 rounded-xl border border-slate-200 bg-white p-1.5 shadow-lg dark:border-slate-700 dark:bg-slate-900"
            >
              <div className="border-b border-slate-100 px-3 py-2 dark:border-slate-800">
                <p className="truncate text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {user?.fullName || 'Workspace User'}
                </p>
                <p className="truncate text-xs text-slate-500 dark:text-slate-400">{user?.email}</p>
                {user?.roleLabel && (
                  <p className="mt-1 text-[11px] font-medium text-indigo-600 dark:text-indigo-400">
                    {user.roleLabel}
                    {user.jobTitle ? ` · ${user.jobTitle}` : ''}
                  </p>
                )}
              </div>

              <div className="pt-1.5 space-y-0.5">
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    setAvatarModalOpen(true);
                  }}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-slate-800"
                >
                  <Camera className="h-4 w-4 text-slate-400 dark:text-slate-500" aria-hidden="true" />
                  Profile Photo
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={handleLogout}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium text-rose-600 transition-colors hover:bg-rose-50 dark:text-rose-400 dark:hover:bg-rose-500/15"
                >
                  <LogOut className="h-4 w-4" aria-hidden="true" />
                  Sign Out
                </button>
              </div>
            </div>
          )}
        </div>
      </div>

      <ProfileAvatarModal
        isOpen={avatarModalOpen}
        onClose={() => setAvatarModalOpen(false)}
      />
    </header>
  );
}
