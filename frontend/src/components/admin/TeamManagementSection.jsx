import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Plus,
  RefreshCw,
  AlertCircle,
  CheckCircle2,
  Loader2,
  Users,
  UserPlus,
  UserMinus,
  UserCog,
  X,
} from 'lucide-react';
import Badge from '../Badge';
import CreateTeamModal from './CreateTeamModal';
import {
  addTeamMember,
  extractApiError,
  fetchTeam,
  fetchTeamMembers,
  removeTeamMember,
  updateTeamManager,
} from '../../services/api';
import { getAvatarColorForRole, getInitials } from '../../utils/userMapper';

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

export default function TeamManagementSection({
  teams,
  teamsLoading,
  teamsError,
  users,
  selectedTeamId,
  onSelectTeam,
  onRefreshTeams,
}) {
  const [createOpen, setCreateOpen] = useState(false);
  const [feedback, setFeedback] = useState(null);

  const [teamDetail, setTeamDetail] = useState(null);
  const [members, setMembers] = useState([]);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');

  const [memberUserId, setMemberUserId] = useState('');
  const [addingMember, setAddingMember] = useState(false);
  const [removingUserId, setRemovingUserId] = useState(null);

  const [managerDraftId, setManagerDraftId] = useState('');
  const [updatingManager, setUpdatingManager] = useState(false);

  const detailRequestSeq = useRef(0);

  const eligibleManagers = useMemo(
    () => users.filter((u) => u.active && u.role === 'MANAGER'),
    [users]
  );

  const availableUsersToAdd = useMemo(() => {
    const memberIds = new Set(members.map((m) => m.id));
    return users.filter((u) => u.active && !memberIds.has(u.id));
  }, [users, members]);

  const loadTeamDetails = useCallback(async (teamId) => {
    if (!teamId) {
      setTeamDetail(null);
      setMembers([]);
      setDetailError('');
      setDetailLoading(false);
      return;
    }

    const requestId = ++detailRequestSeq.current;
    setDetailLoading(true);
    setDetailError('');
    setMemberUserId('');

    try {
      const [detail, memberList] = await Promise.all([
        fetchTeam(teamId),
        fetchTeamMembers(teamId),
      ]);
      if (requestId !== detailRequestSeq.current) return;
      setTeamDetail(detail);
      setMembers(Array.isArray(memberList) ? memberList : []);
      setManagerDraftId(
        detail?.managerId !== null && detail?.managerId !== undefined
          ? String(detail.managerId)
          : ''
      );
    } catch (err) {
      if (requestId !== detailRequestSeq.current) return;
      const parsed = extractApiError(err);
      setDetailError(parsed.message);
      setTeamDetail(null);
      setMembers([]);
    } finally {
      if (requestId === detailRequestSeq.current) {
        setDetailLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    loadTeamDetails(selectedTeamId);
  }, [selectedTeamId, loadTeamDetails]);

  const handleTeamCreated = async (created) => {
    setFeedback({
      type: 'success',
      message: `Created team "${created.name}".`,
    });
    await onRefreshTeams();
    onSelectTeam(created.id);
  };

  const handleAddMember = async (e) => {
    e.preventDefault();
    if (!selectedTeamId || !memberUserId || addingMember) return;

    setAddingMember(true);
    setFeedback(null);
    try {
      const added = await addTeamMember(selectedTeamId, Number(memberUserId));
      setFeedback({
        type: 'success',
        message: `Added ${added.fullName} to ${teamDetail?.name || 'the team'}.`,
      });
      setMemberUserId('');
      await Promise.all([loadTeamDetails(selectedTeamId), onRefreshTeams()]);
    } catch (err) {
      const parsed = extractApiError(err);
      setFeedback({ type: 'error', message: parsed.message });
    } finally {
      setAddingMember(false);
    }
  };

  const handleRemoveMember = async (member) => {
    if (!selectedTeamId || removingUserId !== null) return;
    if (
      !window.confirm(
        `Remove ${member.fullName} from ${teamDetail?.name || 'this team'}?`
      )
    ) {
      return;
    }

    setRemovingUserId(member.id);
    setFeedback(null);
    try {
      await removeTeamMember(selectedTeamId, member.id);
      setFeedback({
        type: 'success',
        message: `Removed ${member.fullName} from ${teamDetail?.name || 'the team'}.`,
      });
      await Promise.all([loadTeamDetails(selectedTeamId), onRefreshTeams()]);
    } catch (err) {
      const parsed = extractApiError(err);
      setFeedback({ type: 'error', message: parsed.message });
    } finally {
      setRemovingUserId(null);
    }
  };

  const currentManagerIdStr =
    teamDetail?.managerId !== null && teamDetail?.managerId !== undefined
      ? String(teamDetail.managerId)
      : '';

  const currentManagerIneligible =
    Boolean(currentManagerIdStr) &&
    !eligibleManagers.some((m) => String(m.id) === currentManagerIdStr);

  const managerChanged = managerDraftId !== currentManagerIdStr;

  const handleUpdateManager = async (e) => {
    e.preventDefault();
    if (!selectedTeamId || updatingManager || !managerChanged) return;

    const nextManagerId = managerDraftId ? Number(managerDraftId) : null;
    setUpdatingManager(true);
    setFeedback(null);

    try {
      const updated = await updateTeamManager(selectedTeamId, nextManagerId);
      setTeamDetail(updated);
      setManagerDraftId(
        updated.managerId !== null && updated.managerId !== undefined
          ? String(updated.managerId)
          : ''
      );
      setFeedback({
        type: 'success',
        message: updated.managerName
          ? `Assigned ${updated.managerName} as manager of ${updated.name}.`
          : `Removed manager assignment from ${updated.name}.`,
      });
      await Promise.all([loadTeamDetails(selectedTeamId), onRefreshTeams()]);
    } catch (err) {
      const parsed = extractApiError(err);
      setFeedback({ type: 'error', message: parsed.message });
    } finally {
      setUpdatingManager(false);
    }
  };

  return (
    <section
      id="teams-management"
      className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs"
    >
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
        <div>
          <h2 className="text-base font-semibold text-slate-900">Teams &amp; Membership</h2>
          <p className="text-xs text-slate-500">
            Create teams, inspect ownership, and manage active team members
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => {
              onRefreshTeams();
              if (selectedTeamId) loadTeamDetails(selectedTeamId);
            }}
            disabled={teamsLoading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-50 disabled:opacity-50"
            aria-label="Refresh teams"
          >
            <RefreshCw
              className={`h-3.5 w-3.5 ${teamsLoading ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            <span>Refresh</span>
          </button>
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Create Team</span>
          </button>
        </div>
      </div>

      {/* Feedback Banner */}
      {feedback && (
        <div
          role={feedback.type === 'error' ? 'alert' : 'status'}
          className={`mx-5 mt-4 flex items-start justify-between gap-2.5 rounded-lg border px-3.5 py-2.5 text-xs font-medium ${
            feedback.type === 'error'
              ? 'border-rose-200 bg-rose-50 text-rose-700'
              : 'border-emerald-200 bg-emerald-50 text-emerald-700'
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

      {/* Teams Load Error */}
      {teamsError && (
        <div className="mx-5 my-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700">
          <div className="flex items-start gap-2">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{teamsError}</span>
          </div>
          <button
            type="button"
            onClick={onRefreshTeams}
            className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-rose-700 ring-1 ring-rose-200 hover:bg-rose-100"
          >
            Retry
          </button>
        </div>
      )}

      {/* Loading State */}
      {teamsLoading && teams.length === 0 && (
        <div className="flex items-center justify-center gap-2 px-5 py-10 text-sm text-slate-500">
          <Loader2 className="h-4 w-4 animate-spin text-indigo-600" aria-hidden="true" />
          <span>Loading teams from backend...</span>
        </div>
      )}

      {/* Empty State */}
      {!teamsLoading && !teamsError && teams.length === 0 && (
        <div className="px-5 py-10 text-center">
          <p className="text-sm font-medium text-slate-700">No teams created yet.</p>
          <p className="mt-1 text-xs text-slate-500">
            Click Create Team to add your first organization team.
          </p>
        </div>
      )}

      {/* Teams List & Selected Team Panel */}
      {teams.length > 0 && (
        <div className="grid grid-cols-1 divide-y divide-slate-100 lg:grid-cols-12 lg:divide-x lg:divide-y-0">
          {/* Team List */}
          <div className="lg:col-span-5">
            <ul className="divide-y divide-slate-100" aria-label="Teams list">
              {teams.map((team) => {
                const isSelected = selectedTeamId === team.id;
                return (
                  <li key={team.id}>
                    <button
                      type="button"
                      onClick={() => onSelectTeam(team.id)}
                      className={`flex w-full items-start justify-between gap-3 px-5 py-3.5 text-left transition-colors ${
                        isSelected
                          ? 'bg-indigo-50/80'
                          : 'hover:bg-slate-50'
                      }`}
                    >
                      <div className="min-w-0">
                        <p
                          className={`truncate text-sm font-semibold ${
                            isSelected ? 'text-indigo-700' : 'text-slate-900'
                          }`}
                        >
                          {team.name}
                        </p>
                        <p className="mt-0.5 truncate text-xs text-slate-500">
                          Manager: {team.managerName || 'Unassigned'}
                        </p>
                      </div>
                      <span
                        className={`inline-flex shrink-0 items-center gap-1 rounded-full px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${
                          isSelected
                            ? 'bg-indigo-100 text-indigo-700 ring-indigo-200'
                            : 'bg-slate-100 text-slate-600 ring-slate-200'
                        }`}
                      >
                        <Users className="h-3 w-3" aria-hidden="true" />
                        {team.memberCount}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          </div>

          {/* Selected Team Details & Membership */}
          <div className="p-5 lg:col-span-7">
            {!selectedTeamId && (
              <div className="flex h-full min-h-[160px] flex-col items-center justify-center text-center">
                <Users className="h-8 w-8 text-slate-300" aria-hidden="true" />
                <p className="mt-2 text-sm font-medium text-slate-600">Select a team</p>
                <p className="mt-0.5 text-xs text-slate-400">
                  Choose a team on the left to view details and manage members.
                </p>
              </div>
            )}

            {selectedTeamId && detailLoading && (
              <div className="flex min-h-[160px] items-center justify-center gap-2 text-sm text-slate-500">
                <Loader2 className="h-4 w-4 animate-spin text-indigo-600" aria-hidden="true" />
                <span>Loading team details...</span>
              </div>
            )}

            {selectedTeamId && !detailLoading && detailError && (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700">
                <div className="flex items-start gap-2">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{detailError}</span>
                </div>
                <button
                  type="button"
                  onClick={() => loadTeamDetails(selectedTeamId)}
                  className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-rose-700 ring-1 ring-rose-200 hover:bg-rose-100"
                >
                  Retry
                </button>
              </div>
            )}

            {selectedTeamId && !detailLoading && !detailError && teamDetail && (
              <div className="space-y-4">
                <div>
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <h3 className="text-base font-semibold text-slate-900">{teamDetail.name}</h3>
                    <span className="text-xs text-slate-500">
                      Created {formatDate(teamDetail.createdAt)}
                    </span>
                  </div>
                  <p className="mt-1 text-xs text-slate-600">
                    {teamDetail.description || 'No description provided.'}
                  </p>
                  <p className="mt-2 text-xs text-slate-500">
                    Manager:{' '}
                    <span className="font-medium text-slate-800">
                      {teamDetail.managerName || 'Unassigned'}
                    </span>{' '}
                    · Members:{' '}
                    <span className="font-medium text-slate-800">{teamDetail.memberCount}</span>
                  </p>
                </div>

                {/* Assign / Change / Remove Team Manager */}
                <form
                  onSubmit={handleUpdateManager}
                  className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3"
                >
                  <label
                    htmlFor="team-manager-select"
                    className="flex items-center gap-1.5 text-xs font-semibold text-slate-700"
                  >
                    <UserCog className="h-3.5 w-3.5 text-indigo-600" aria-hidden="true" />
                    <span>Team Manager</span>
                  </label>
                  <div className="flex flex-col gap-2 sm:flex-row">
                    <select
                      id="team-manager-select"
                      aria-label="Assign or change team manager"
                      value={managerDraftId}
                      onChange={(e) => setManagerDraftId(e.target.value)}
                      disabled={updatingManager}
                      className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-100 disabled:text-slate-400"
                    >
                      <option value="">Unassigned (no manager)</option>
                      {currentManagerIneligible && (
                        <option value={currentManagerIdStr}>
                          {teamDetail.managerName || `User #${currentManagerIdStr}`} (inactive / ineligible)
                        </option>
                      )}
                      {eligibleManagers.map((manager) => (
                        <option key={manager.id} value={manager.id}>
                          {manager.fullName} ({manager.email})
                        </option>
                      ))}
                    </select>
                    <button
                      type="submit"
                      disabled={updatingManager || !managerChanged}
                      className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300"
                    >
                      {updatingManager && (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                      )}
                      <span>
                        {updatingManager
                          ? 'Saving...'
                          : !managerDraftId
                            ? 'Remove Manager'
                            : currentManagerIdStr
                              ? 'Change Manager'
                              : 'Assign Manager'}
                      </span>
                    </button>
                  </div>
                  {eligibleManagers.length === 0 && (
                    <p className="text-[11px] text-slate-500">
                      No active MANAGER accounts are available. Create or activate a MANAGER user
                      first.
                    </p>
                  )}
                </form>

                {/* Add Member Form */}
                <form
                  onSubmit={handleAddMember}
                  className="flex flex-col gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3 sm:flex-row"
                >
                  <select
                    aria-label="Select active user to add"
                    value={memberUserId}
                    onChange={(e) => setMemberUserId(e.target.value)}
                    disabled={addingMember || availableUsersToAdd.length === 0}
                    className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-100 disabled:text-slate-400"
                  >
                    <option value="">
                      {availableUsersToAdd.length > 0
                        ? 'Select an active user to add...'
                        : 'No additional active users available'}
                    </option>
                    {availableUsersToAdd.map((user) => (
                      <option key={user.id} value={user.id}>
                        {user.fullName} — {user.role} ({user.email})
                      </option>
                    ))}
                  </select>
                  <button
                    type="submit"
                    disabled={!memberUserId || addingMember}
                    className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300"
                  >
                    {addingMember ? (
                      <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                    ) : (
                      <UserPlus className="h-3.5 w-3.5" aria-hidden="true" />
                    )}
                    <span>Add Member</span>
                  </button>
                </form>

                {/* Member List */}
                <div>
                  <h4 className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Team Members ({members.length})
                  </h4>
                  {members.length === 0 ? (
                    <p className="rounded-lg border border-dashed border-slate-200 px-4 py-5 text-center text-xs text-slate-500">
                      This team has no members yet. Add an active user above.
                    </p>
                  ) : (
                    <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                      {members.map((member) => {
                        const isRemoving = removingUserId === member.id;
                        return (
                          <li
                            key={member.id}
                            className="flex items-center justify-between gap-3 px-3 py-2.5"
                          >
                            <div className="flex min-w-0 items-center gap-2.5">
                              <span
                                className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-[11px] font-bold ${getAvatarColorForRole(
                                  member.role
                                )}`}
                              >
                                {getInitials(member.fullName, member.email)}
                              </span>
                              <div className="min-w-0">
                                <p className="truncate text-xs font-semibold text-slate-900">
                                  {member.fullName}
                                </p>
                                <p className="truncate text-[11px] text-slate-500">
                                  {member.email}
                                  {member.jobTitle ? ` · ${member.jobTitle}` : ''}
                                </p>
                              </div>
                            </div>
                            <div className="flex shrink-0 items-center gap-2">
                              <span className="hidden sm:inline-flex">
                                <Badge value={member.role} />
                              </span>
                              {!member.active && <Badge value="Inactive" dot />}
                              <button
                                type="button"
                                onClick={() => handleRemoveMember(member)}
                                disabled={isRemoving || removingUserId !== null}
                                title={`Remove ${member.fullName}`}
                                aria-label={`Remove ${member.fullName}`}
                                className="inline-flex items-center gap-1 rounded-lg border border-rose-200 bg-rose-50 px-2 py-1 text-[11px] font-medium text-rose-700 transition-colors hover:bg-rose-100 disabled:cursor-not-allowed disabled:opacity-50"
                              >
                                {isRemoving ? (
                                  <Loader2 className="h-3 w-3 animate-spin" aria-hidden="true" />
                                ) : (
                                  <UserMinus className="h-3 w-3" aria-hidden="true" />
                                )}
                                <span>Remove</span>
                              </button>
                            </div>
                          </li>
                        );
                      })}
                    </ul>
                  )}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      <CreateTeamModal
        isOpen={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={handleTeamCreated}
        eligibleManagers={eligibleManagers}
      />
    </section>
  );
}
