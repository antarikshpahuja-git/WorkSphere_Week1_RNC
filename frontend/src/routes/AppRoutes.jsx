import { useEffect, useState } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import DashboardLayout from '../layouts/DashboardLayout';
import LoginPage from '../pages/LoginPage';
import ForgotPasswordPage from '../pages/ForgotPasswordPage';
import ResetPasswordPage from '../pages/ResetPasswordPage';
import UnauthorizedPage from '../pages/UnauthorizedPage';
import AdminDashboard from '../pages/AdminDashboard';
import ManagerDashboard from '../pages/ManagerDashboard';
import EmployeeDashboard from '../pages/EmployeeDashboard';
import KanbanBoardPage from '../pages/KanbanBoardPage';
import Logo from '../components/Logo';

function AuthLoadingScreen() {
  const [slowWake, setSlowWake] = useState(false);

  useEffect(() => {
    const timer = setTimeout(() => setSlowWake(true), 4000);
    return () => clearTimeout(timer);
  }, []);

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 dark:bg-slate-950">
      <Logo variant="light" size="lg" subtitle="Project & Task Management" />
      <div className="mt-6 flex items-center gap-2.5 text-sm font-medium text-slate-600 dark:text-slate-300">
        <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
        <span>Verifying session...</span>
      </div>
      {slowWake && (
        <p className="mt-2 max-w-xs text-center text-xs text-slate-500 dark:text-slate-400">
          Waking up the server — the first request after idle may take up to a minute.
        </p>
      )}
    </div>
  );
}

function RequireAuth({ children }) {
  const { isAuthenticated, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return <AuthLoadingScreen />;
  }
  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }
  return children;
}

function RoleGuard({ allowedRoles, children }) {
  const { isAuthenticated, loading, user } = useAuth();
  const location = useLocation();

  if (loading) {
    return <AuthLoadingScreen />;
  }
  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }
  if (!user?.role || !allowedRoles.includes(user.role)) {
    return <Navigate to="/unauthorized" replace />;
  }
  return children;
}

export default function AppRoutes() {
  const { isAuthenticated, loading, user } = useAuth();

  if (loading) {
    return <AuthLoadingScreen />;
  }

  const homePath =
    isAuthenticated && user?.dashboardPath ? user.dashboardPath : '/login';

  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />

      <Route
        path="/unauthorized"
        element={
          <RequireAuth>
            <UnauthorizedPage />
          </RequireAuth>
        }
      />

      <Route
        element={
          <RequireAuth>
            <DashboardLayout />
          </RequireAuth>
        }
      >
        <Route
          path="/dashboard/admin"
          element={
            <RoleGuard allowedRoles={['ADMIN']}>
              <AdminDashboard />
            </RoleGuard>
          }
        />
        <Route
          path="/dashboard/manager"
          element={
            <RoleGuard allowedRoles={['MANAGER']}>
              <ManagerDashboard />
            </RoleGuard>
          }
        />
        <Route
          path="/dashboard/employee"
          element={
            <RoleGuard allowedRoles={['EMPLOYEE']}>
              <EmployeeDashboard />
            </RoleGuard>
          }
        />
        <Route path="/kanban" element={<KanbanBoardPage />} />
      </Route>

      <Route path="/" element={<Navigate to={homePath} replace />} />
      <Route path="*" element={<Navigate to={homePath} replace />} />
    </Routes>
  );
}
