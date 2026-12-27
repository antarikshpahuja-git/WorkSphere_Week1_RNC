import { useMemo, useState } from 'react';
import {
  UserPlus,
  RefreshCw,
  AlertCircle,
  CheckCircle2,
  Loader2,
  Eye,
  X,
  Power,
} from 'lucide-react';
import Avatar from '../Avatar';
import Badge from '../Badge';
import CreateUserModal from './CreateUserModal';
import {
  extractApiError,
  fetchAdminUser,
  updateAdminUserRole,
  updateAdminUserStatus,
} from '../../services/api';
import { getAvatarColorForRole, getInitials } from '../../utils/userMapper';
import { useAuth } from '../../context/AuthContext';

const ROLE_FILTERS = ['ALL', 'ADMIN', 'MANAGER', 'EMPLOYEE'];
const ASSIGNABLE_ROLES = ['ADMIN', 'MANAGER', 'EMPLOYEE'];

function formatDate(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  }).format(date);
}

function formatDateTime(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date);
}

export default function UserManagementSection({
  users,
  loading,
  error,
  onRefresh,
  onUserChanged,
}) {
  const { user: currentUser, logout } = useAuth();
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [createOpen, setCreateOpen] = useState(false);
  const [busyUserId, setBusyUserId] = useState(null);
  const [feedback, setFeedback] = useState(null);

  const [detailOpen, setDetailOpen] = useState(false);
  const [detailUser, setDetailUser] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');

  const filteredUsers = useMemo(() => {
    if (roleFilter === 'ALL') return users;
    return users.filter((u) => u.role === roleFilter);
  }, [users, roleFilter]);

  const handleOpenDetails = async (userId) => {
    setDetailOpen(true);
    setDetailUser(null);
    setDetailError('');
    setDetailLoading(true);
    try {
      const data = await fetchAdminUser(userId);
      setDetailUser(data);
    } catch (err) {
      const parsed = extractApiError(err);
      setDetailError(parsed.message);
    } finally {
      setDetailLoading(false);
    }
  };

  const handleRoleChange = async (targetUser, nextRole) => {
    if (nextRole === targetUser.role || busyUserId !== null) return;

    const isSelf = currentUser?.id === targetUser.id;
    const message = isSelf
      ? `Change your own role from ${targetUser.role} to ${nextRole}? Your active session will be revoked immediately and you will need to sign in again.`
      : `Change ${targetUser.fullName}'s role from ${targetUser.role} to ${nextRole}? Their active sessions will be revoked immediately.`;

    if (!window.confirm(message)) return;

    setBusyUserId(targetUser.id);
    setFeedback(null);
    try {
      const updated = await updateAdminUserRole(targetUser.id, nextRole);
      if (isSelf) {
        await logout();
        return;
      }
      setFeedback({
        type: 'success',
        message: `Updated ${updated.fullName}'s role to ${updated.role}. Existing sessions were revoked.`,
      });
      await onUserChanged();
    } catch (err) {
      const parsed = extractApiError(err);
      setFeedback({ type: 'error', message: parsed.message });
    } finally {
      setBusyUserId(null);
    }
  };

  const handleToggleStatus = async (targetUser) => {
    if (busyUserId !== null) return;

    const nextActive = !targetUser.active;
    if (!nextActive && currentUser?.id === targetUser.id) {
      setFeedback({
        type: 'error',
        message: 'You cannot deactivate your own account.',
      });
      return;
    }

    const actionLabel = nextActive ? 'activate' : 'deactivate';
    const note = nextActive
      ? ''
      : ' Their active sessions will be revoked immediately.';
    if (!window.confirm(`Are you sure you want to ${actionLabel} ${targetUser.fullName}?${note}`)) {
      return;
    }

    setBusyUserId(targetUser.id);
    setFeedback(null);
    try {
      const updated = await updateAdminUserStatus(targetUser.id, nextActive);
      setFeedback({
        type: 'success',
        message: `${updated.fullName} is now ${updated.active ? 'Active' : 'Inactive'}.`,
      });
      await onUserChanged();
    } catch (err) {
      const parsed = extractApiError(err);
      setFeedback({ type: 'error', message: parsed.message });
    } finally {
      setBusyUserId(null);
    }
  };

  const handleUserCreated = async (created) => {
    setFeedback({
      type: 'success',
      message: `Created ${created.role} account for ${created.fullName} (${created.email}).`,
    });
    await onUserChanged();
  };

  return (
    <section
      id="users-roles"
      className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs dark:border-slate-800 dark:bg-slate-900"
    >
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4 dark:border-slate-800">
        <div>
          <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">User &amp; Role Directory</h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Manage organization accounts, assigned roles, and active status
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onRefresh}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
            aria-label="Refresh users"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
            <span>Refresh</span>
          </button>
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
          >
            <UserPlus className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Create User</span>
          </button>
        </div>
      </div>

      {/* Role Filter Pills */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-3 dark:border-slate-800">
        <div className="flex flex-wrap gap-1.5" role="group" aria-label="Filter users by role">
          {ROLE_FILTERS.map((role) => (
            <button
              key={role}
              type="button"
              onClick={() => setRoleFilter(role)}
              aria-pressed={roleFilter === role}
              className={`rounded-lg px-2.5 py-1 text-xs font-medium transition-colors ${
                roleFilter === role
                  ? 'bg-indigo-600 text-white'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
              }`}
            >
              {role === 'ALL' ? 'All' : role.charAt(0) + role.slice(1).toLowerCase()}
            </button>
          ))}
        </div>
        {!loading && !error && (
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Showing {filteredUsers.length} of {users.length} users
          </p>
        )}
      </div>

      {/* Action Feedback */}
      {feedback && (
        <div
          role={feedback.type === 'error' ? 'alert' : 'status'}
          className={`mx-5 mt-4 flex items-start justify-between gap-2.5 rounded-lg border px-3.5 py-2.5 text-xs font-medium ${
            feedback.type === 'error'
              ? 'border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300'
              : 'border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-500/30 dark:bg-emerald-500/15 dark:text-emerald-300'
          }`}
        >
          <div className="flex items-start gap-2">
            {feedback.type === 'error' ? (
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            ) : (
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            )}
            <span>{feedback.message}</span>
          </div>
          <button
            type="button"
            onClick={() => setFeedback(null)}
            className="rounded p-0.5 opacity-70 hover:opacity-100"
            aria-label="Dismiss message"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {/* Load Error */}
      {error && (
        <div className="mx-5 my-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300">
          <div className="flex items-start gap-2">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={onRefresh}
            className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-rose-700 ring-1 ring-rose-200 hover:bg-rose-100 dark:bg-slate-900 dark:text-rose-300 dark:ring-rose-500/40 dark:hover:bg-rose-500/20"
          >
            Retry
          </button>
        </div>
      )}

      {/* Loading State */}
      {loading && users.length === 0 && (
        <div className="flex items-center justify-center gap-2 px-5 py-10 text-sm text-slate-500 dark:text-slate-400">
          <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
          <span>Loading users from backend...</span>
        </div>
      )}

      {/* Empty State */}
      {!loading && !error && filteredUsers.length === 0 && (
        <div className="px-5 py-10 text-center">
          <p className="text-sm font-medium text-slate-700 dark:text-slate-200">
            {users.length === 0 ? 'No users found in the database.' : 'No users match this role filter.'}
          </p>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
            {users.length === 0
              ? 'Use Create User to provision an account.'
              : 'Select another role filter to view more accounts.'}
          </p>
        </div>
      )}

      {/* Users Table */}
      {filteredUsers.length > 0 && (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:bg-slate-800/70 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">User</th>
                <th className="hidden px-4 py-3 sm:table-cell">Job Title</th>
                <th className="px-4 py-3">Role</th>
                <th className="px-4 py-3">Status</th>
                <th className="hidden px-4 py-3 2xl:table-cell">Created</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {filteredUsers.map((person) => {
                const isSelf = currentUser?.id === person.id;
                const isBusy = busyUserId === person.id;
                return (
                  <tr key={person.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/50">
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-2.5">
                        <Avatar
                          src={person.avatarUrl}
                          preset={person.avatarPreset}
                          initials={getInitials(person.fullName, person.email)}
                          alt={`${person.fullName} avatar`}
                          size="md"
                          fallbackClassName={getAvatarColorForRole(person.role)}
                        />
                        <div className="min-w-0">
                          <p className="truncate font-medium text-slate-900 dark:text-slate-100">
                            {person.fullName}
                            {isSelf && (
                              <span className="ml-1.5 rounded bg-indigo-50 px-1.5 py-0.5 text-[10px] font-semibold text-indigo-700 dark:bg-indigo-500/15 dark:text-indigo-300">
                                You
                              </span>
                            )}
                          </p>
                          <p className="truncate text-xs text-slate-500 dark:text-slate-400">{person.email}</p>
                        </div>
                      </div>
                    </td>
                    <td className="hidden px-4 py-3 text-xs text-slate-600 sm:table-cell dark:text-slate-300">
                      {person.jobTitle || '—'}
                    </td>
                    <td className="px-4 py-3">
                      <select
                        aria-label={`Change role for ${person.fullName}`}
                        value={person.role}
                        disabled={isBusy}
                        onChange={(e) => handleRoleChange(person, e.target.value)}
                        className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-xs font-medium text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:focus:ring-indigo-500/20"
                      >
                        {ASSIGNABLE_ROLES.map((role) => (
                          <option key={role} value={role}>
                            {role}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className="px-4 py-3">
                      <Badge value={person.active ? 'Active' : 'Inactive'} dot />
                    </td>
                    <td className="hidden px-4 py-3 text-xs text-slate-500 2xl:table-cell dark:text-slate-400">
                      {formatDate(person.createdAt)}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => handleOpenDetails(person.id)}
                          className="inline-flex items-center justify-center rounded-lg border border-slate-200 bg-white p-1.5 text-slate-500 transition-colors hover:bg-slate-50 hover:text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400 dark:hover:bg-slate-700 dark:hover:text-slate-200"
                          title={`View details for ${person.fullName}`}
                          aria-label={`View details for ${person.fullName}`}
                        >
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          onClick={() => handleToggleStatus(person)}
                          disabled={isBusy || (isSelf && person.active)}
                          title={
                            isSelf && person.active
                              ? 'You cannot deactivate your own account.'
                              : person.active
                                ? `Deactivate ${person.fullName}`
                                : `Activate ${person.fullName}`
                          }
                          className={`inline-flex items-center gap-1 rounded-lg border px-2 py-1 text-xs font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${
                            person.active
                              ? 'border-rose-200 bg-rose-50 text-rose-700 hover:bg-rose-100 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300 dark:hover:bg-rose-500/25'
                              : 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100 dark:border-emerald-500/30 dark:bg-emerald-500/15 dark:text-emerald-300 dark:hover:bg-emerald-500/25'
                          }`}
                        >
                          {isBusy ? (
                            <Loader2 className="h-3 w-3 animate-spin" aria-hidden="true" />
                          ) : (
                            <Power className="h-3 w-3" aria-hidden="true" />
                          )}
                          <span>{person.active ? 'Deactivate' : 'Activate'}</span>
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <CreateUserModal
        isOpen={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={handleUserCreated}
      />

      {/* User Details Modal */}
      {detailOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="user-detail-title"
        >
          <div
            className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
            onClick={() => setDetailOpen(false)}
            aria-hidden="true"
          />
          <div className="relative z-10 w-full max-w-md rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
            <div className="flex items-center justify-between border-b border-slate-100 px-5 py-4 dark:border-slate-800">
              <h3 id="user-detail-title" className="text-base font-semibold text-slate-900 dark:text-slate-100">
                User Details
              </h3>
              <button
                type="button"
                onClick={() => setDetailOpen(false)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
                aria-label="Close user details dialog"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="px-5 py-4">
              {detailLoading && (
                <div className="flex items-center justify-center gap-2 py-6 text-sm text-slate-500 dark:text-slate-400">
                  <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
                  <span>Loading user details...</span>
                </div>
              )}

              {!detailLoading && detailError && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2.5 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
                >
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{detailError}</span>
                </div>
              )}

              {!detailLoading && !detailError && detailUser && (
                <dl className="divide-y divide-slate-100 text-sm dark:divide-slate-800">
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">User ID</dt>
                    <dd className="font-mono text-xs font-semibold text-slate-900 dark:text-slate-100">
                      #{detailUser.id}
                    </dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Full Name</dt>
                    <dd className="text-right font-medium text-slate-900 dark:text-slate-100">{detailUser.fullName}</dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Email</dt>
                    <dd className="text-right text-slate-900 dark:text-slate-100">{detailUser.email}</dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Role</dt>
                    <dd>
                      <Badge value={detailUser.role} />
                    </dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Job Title</dt>
                    <dd className="text-right text-slate-900 dark:text-slate-100">{detailUser.jobTitle || '—'}</dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Status</dt>
                    <dd>
                      <Badge value={detailUser.active ? 'Active' : 'Inactive'} dot />
                    </dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Created At</dt>
                    <dd className="text-right text-xs text-slate-700 dark:text-slate-300">
                      {formatDateTime(detailUser.createdAt)}
                    </dd>
                  </div>
                  <div className="flex items-center justify-between gap-3 py-2.5">
                    <dt className="text-slate-500 dark:text-slate-400">Updated At</dt>
                    <dd className="text-right text-xs text-slate-700 dark:text-slate-300">
                      {formatDateTime(detailUser.updatedAt)}
                    </dd>
                  </div>
                </dl>
              )}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
