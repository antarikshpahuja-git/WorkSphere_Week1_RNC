import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import DashboardLayout from '../layouts/DashboardLayout';
import LoginPage from '../pages/LoginPage';
import StatCard from '../components/StatCard';
import { FolderKanban, Users, CheckSquare, TrendingUp } from 'lucide-react';

function RequireAuth({ children }) {
  const { isAuthenticated } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  return children;
}

function DashboardShellOverview() {
  const { user } = useAuth();
  return (
    <div className="space-y-6">
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
        <h2 className="text-lg font-semibold text-slate-900">
          Welcome, {user?.name || 'Workspace User'}
        </h2>
        <p className="mt-1 text-sm text-slate-500">
          Shared WorkSphere navigation shell initialized for {user?.roleLabel} role.
        </p>
      </div>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard label="Active Projects" value="6" hint="Organization snapshot" icon={FolderKanban} tone="indigo" />
        <StatCard label="Team Members" value="48" hint="Across 6 teams" icon={Users} tone="violet" />
        <StatCard label="Tracked Tasks" value="9" hint="Static dataset loaded" icon={CheckSquare} tone="amber" />
        <StatCard label="Completion Rate" value="78%" hint="+6% this week" hintTone="positive" icon={TrendingUp} tone="emerald" />
      </div>
    </div>
  );
}

export default function AppRoutes() {
  const { isAuthenticated, user } = useAuth();
  const homePath = isAuthenticated ? user?.dashboardPath || '/dashboard/manager' : '/login';

  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />

      <Route
        element={
          <RequireAuth>
            <DashboardLayout />
          </RequireAuth>
        }
      >
        <Route path="/dashboard/admin" element={<DashboardShellOverview />} />
        <Route path="/dashboard/manager" element={<DashboardShellOverview />} />
        <Route path="/dashboard/employee" element={<DashboardShellOverview />} />
        <Route path="/kanban" element={<DashboardShellOverview />} />
      </Route>

      <Route path="/" element={<Navigate to={homePath} replace />} />
      <Route path="*" element={<Navigate to={homePath} replace />} />
    </Routes>
  );
}
