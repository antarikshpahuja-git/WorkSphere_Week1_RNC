import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Users,
  FolderKanban,
  Layers,
  CheckCircle2,
  ArrowRight,
  Server,
  AlertCircle,
  Plus,
  RefreshCw,
  Loader2,
  Eye,
  X,
} from 'lucide-react';
import StatCard from '../components/StatCard';
import Badge from '../components/Badge';
import ProgressBar from '../components/ProgressBar';
import ActivityFeed from '../components/ActivityFeed';
import UserManagementSection from '../components/admin/UserManagementSection';
import TeamManagementSection from '../components/admin/TeamManagementSection';
import CreateProjectModal from '../components/projects/CreateProjectModal';
import ProjectDetailModal from '../components/projects/ProjectDetailModal';
import { extractApiError, fetchAdminUsers, fetchProjects, fetchTeams } from '../services/api';

export default function AdminDashboard() {
  const [users, setUsers] = useState([]);
  const [usersLoading, setUsersLoading] = useState(true);
  const [usersError, setUsersError] = useState('');

  const [teams, setTeams] = useState([]);
  const [teamsLoading, setTeamsLoading] = useState(true);
  const [teamsError, setTeamsError] = useState('');
  const [selectedTeamId, setSelectedTeamId] = useState(null);

  const [projects, setProjects] = useState([]);
  const [projectsLoading, setProjectsLoading] = useState(true);
  const [projectsError, setProjectsError] = useState('');
  const [projectFeedback, setProjectFeedback] = useState(null);
  const [createProjectOpen, setCreateProjectOpen] = useState(false);
  const [detailProjectId, setDetailProjectId] = useState(null);

  const loadUsers = useCallback(async () => {
    setUsersLoading(true);
    setUsersError('');
    try {
      const data = await fetchAdminUsers();
      setUsers(Array.isArray(data) ? data : []);
    } catch (error) {
      setUsersError(extractApiError(error).message);
    } finally {
      setUsersLoading(false);
    }
  }, []);

  const loadTeams = useCallback(async () => {
    setTeamsLoading(true);
    setTeamsError('');
    try {
      const data = await fetchTeams();
      const list = Array.isArray(data) ? data : [];
      setTeams(list);
      setSelectedTeamId((prev) => {
        if (prev && list.some((t) => t.id === prev)) return prev;
        return list.length > 0 ? list[0].id : null;
      });
    } catch (error) {
      setTeamsError(extractApiError(error).message);
    } finally {
      setTeamsLoading(false);
    }
  }, []);

  const loadProjects = useCallback(async () => {
    setProjectsLoading(true);
    setProjectsError('');
    try {
      const data = await fetchProjects();
      setProjects(Array.isArray(data) ? data : []);
    } catch (error) {
      setProjectsError(extractApiError(error).message);
    } finally {
      setProjectsLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;

    async function loadInitialAdminData() {
      const [usersResult, teamsResult, projectsResult] = await Promise.allSettled([
        fetchAdminUsers(),
        fetchTeams(),
        fetchProjects(),
      ]);

      if (!active) return;

      if (usersResult.status === 'fulfilled') {
        setUsers(Array.isArray(usersResult.value) ? usersResult.value : []);
        setUsersError('');
      } else {
        setUsersError(extractApiError(usersResult.reason).message);
      }
      setUsersLoading(false);

      if (teamsResult.status === 'fulfilled') {
        const list = Array.isArray(teamsResult.value) ? teamsResult.value : [];
        setTeams(list);
        setSelectedTeamId(list.length > 0 ? list[0].id : null);
        setTeamsError('');
      } else {
        setTeamsError(extractApiError(teamsResult.reason).message);
      }
      setTeamsLoading(false);

      if (projectsResult.status === 'fulfilled') {
        setProjects(Array.isArray(projectsResult.value) ? projectsResult.value : []);
        setProjectsError('');
      } else {
        setProjectsError(extractApiError(projectsResult.reason).message);
      }
      setProjectsLoading(false);
    }

    loadInitialAdminData();

    return () => {
      active = false;
    };
  }, []);

  const activeUsersCount = useMemo(() => users.filter((u) => u.active).length, [users]);
  const inactiveUsersCount = users.length - activeUsersCount;
  const totalSeats = useMemo(
    () => teams.reduce((sum, team) => sum + Number(team.memberCount || 0), 0),
    [teams]
  );

  const activeProjectsCount = useMemo(
    () => projects.filter((p) => p.status !== 'COMPLETED').length,
    [projects]
  );
  const atRiskCount = useMemo(
    () => projects.filter((p) => p.status === 'AT_RISK').length,
    [projects]
  );
  const completedProjectsCount = useMemo(
    () => projects.filter((p) => p.status === 'COMPLETED').length,
    [projects]
  );
  const avgProjectProgress = useMemo(() => {
    if (projects.length === 0) return null;
    return Math.round(
      projects.reduce((acc, p) => acc + Number(p.progress || 0), 0) / projects.length
    );
  }, [projects]);

  const handleProjectCreated = async (created) => {
    setProjectFeedback({
      type: 'success',
      message: `Created project "${created.name}" in ${created.teamName}.`,
    });
    await loadProjects();
  };

  const handleSelectTeamFromSidebar = (teamId) => {
    setSelectedTeamId(teamId);
    const el = document.getElementById('teams-management');
    el?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  return (
    <div className="space-y-6">
      {/* KPI Row */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="Platform Statistics">
        <StatCard
          label="Total Users"
          value={usersLoading && users.length === 0 ? '—' : usersError ? '!' : users.length}
          hint={
            usersLoading && users.length === 0
              ? 'Loading accounts...'
              : usersError
                ? 'Unable to load users'
                : `${activeUsersCount} active · ${inactiveUsersCount} inactive`
          }
          hintTone={usersError ? 'danger' : 'positive'}
          icon={Users}
          tone="indigo"
        />
        <StatCard
          label="Active Projects"
          value={projectsLoading && projects.length === 0 ? '—' : projectsError ? '!' : activeProjectsCount}
          hint={
            projectsLoading && projects.length === 0
              ? 'Loading projects...'
              : projectsError
                ? 'Unable to load projects'
                : `${atRiskCount} project${atRiskCount === 1 ? '' : 's'} at risk`
          }
          hintTone={projectsError || atRiskCount > 0 ? 'danger' : 'positive'}
          icon={FolderKanban}
          tone="violet"
        />
        <StatCard
          label="Active Teams"
          value={teamsLoading && teams.length === 0 ? '—' : teamsError ? '!' : teams.length}
          hint={
            teamsLoading && teams.length === 0
              ? 'Loading teams...'
              : teamsError
                ? 'Unable to load teams'
                : `${totalSeats} total assigned seat${totalSeats === 1 ? '' : 's'}`
          }
          hintTone={teamsError ? 'danger' : undefined}
          icon={Layers}
          tone="sky"
        />
        <StatCard
          label="Avg. Progress"
          value={
            projectsLoading && projects.length === 0
              ? '—'
              : projectsError || avgProjectProgress === null
                ? '—'
                : `${avgProjectProgress}%`
          }
          hint={
            projectsLoading && projects.length === 0
              ? 'Loading projects...'
              : projectsError
                ? 'Unable to load projects'
                : `${completedProjectsCount}/${projects.length} projects completed`
          }
          hintTone={projectsError ? 'danger' : 'positive'}
          icon={CheckCircle2}
          tone="emerald"
        />
      </section>

      {/* Main Grid */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        {/* Left 2 Columns */}
        <div className="space-y-6 xl:col-span-2">
          {/* All Projects & Teams Overview */}
          <section
            id="all-projects"
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs dark:border-slate-800 dark:bg-slate-900"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4 dark:border-slate-800">
              <div>
                <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  All Projects &amp; Teams Overview
                </h2>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Cross-organization portfolio progress and ownership
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={loadProjects}
                  disabled={projectsLoading}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
                  aria-label="Refresh projects"
                >
                  <RefreshCw
                    className={`h-3.5 w-3.5 ${projectsLoading ? 'animate-spin' : ''}`}
                    aria-hidden="true"
                  />
                  <span>Refresh</span>
                </button>
                <button
                  type="button"
                  onClick={() => setCreateProjectOpen(true)}
                  disabled={teamsLoading || teams.length === 0}
                  title={
                    teams.length === 0
                      ? 'Create a team first before creating a project.'
                      : 'Create a new project'
                  }
                  className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
                >
                  <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Create Project</span>
                </button>
                <Link
                  to="/kanban"
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300"
                >
                  Open Kanban
                  <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                </Link>
              </div>
            </div>

            {projectFeedback && (
              <div
                role={projectFeedback.type === 'error' ? 'alert' : 'status'}
                className={`mx-5 mt-4 flex items-start justify-between gap-2.5 rounded-lg border px-3.5 py-2.5 text-xs font-medium ${
                  projectFeedback.type === 'error'
                    ? 'border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300'
                    : 'border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-500/30 dark:bg-emerald-500/15 dark:text-emerald-300'
                }`}
              >
                <div className="flex items-start gap-2">
                  {projectFeedback.type === 'error' ? (
                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  ) : (
                    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  )}
                  <span>{projectFeedback.message}</span>
                </div>
                <button
                  type="button"
                  onClick={() => setProjectFeedback(null)}
                  className="rounded p-0.5 opacity-70 hover:opacity-100"
                  aria-label="Dismiss message"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              </div>
            )}

            {projectsError && (
              <div className="mx-5 my-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300">
                <div className="flex items-start gap-2">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{projectsError}</span>
                </div>
                <button
                  type="button"
                  onClick={loadProjects}
                  className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-rose-700 ring-1 ring-rose-200 hover:bg-rose-100 dark:bg-slate-900 dark:text-rose-300 dark:ring-rose-500/40 dark:hover:bg-rose-500/20"
                >
                  Retry
                </button>
              </div>
            )}

            {projectsLoading && projects.length === 0 && (
              <div className="flex items-center justify-center gap-2 px-5 py-10 text-sm text-slate-500 dark:text-slate-400">
                <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
                <span>Loading projects from backend...</span>
              </div>
            )}

            {!projectsLoading && !projectsError && projects.length === 0 && (
              <div className="px-5 py-10 text-center">
                <p className="text-sm font-medium text-slate-700 dark:text-slate-200">No projects created yet.</p>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  {teams.length === 0
                    ? 'Create a team first, then click Create Project.'
                    : 'Click Create Project to add your first project.'}
                </p>
              </div>
            )}

            {projects.length > 0 && (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:bg-slate-800/70 dark:text-slate-400">
                    <tr>
                      <th className="px-4 py-3">Project</th>
                      <th className="px-4 py-3">Team</th>
                      <th className="hidden px-4 py-3 md:table-cell">Manager</th>
                      <th className="px-4 py-3">Progress</th>
                      <th className="px-4 py-3">Status</th>
                      <th className="px-4 py-3 text-right">Details</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {projects.map((project) => (
                      <tr key={project.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/50">
                        <td className="px-4 py-3 font-medium text-slate-900 dark:text-slate-100">{project.name}</td>
                        <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{project.teamName}</td>
                        <td className="hidden px-4 py-3 text-slate-600 md:table-cell dark:text-slate-300">
                          {project.managerName || 'Unassigned'}
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex w-24 items-center gap-2">
                            <ProgressBar
                              value={project.progress}
                              tone={
                                project.status === 'COMPLETED'
                                  ? 'emerald'
                                  : project.status === 'AT_RISK'
                                    ? 'rose'
                                    : project.status === 'PLANNING'
                                      ? 'amber'
                                      : 'indigo'
                              }
                              label={`${project.name} completion`}
                            />
                            <span className="w-8 text-right text-xs font-semibold text-slate-700 dark:text-slate-300">
                              {project.progress}%
                            </span>
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          <Badge value={project.status} dot />
                        </td>
                        <td className="px-4 py-3 text-right">
                          <button
                            type="button"
                            onClick={() => setDetailProjectId(project.id)}
                            className="inline-flex items-center justify-center rounded-lg border border-slate-200 bg-white p-1.5 text-slate-500 transition-colors hover:bg-slate-50 hover:text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400 dark:hover:bg-slate-700 dark:hover:text-slate-200"
                            title={`View details for ${project.name}`}
                            aria-label={`View details for ${project.name}`}
                          >
                            <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Real Backend User & Role Management */}
          <UserManagementSection
            users={users}
            loading={usersLoading}
            error={usersError}
            onRefresh={loadUsers}
            onUserChanged={loadUsers}
          />

          {/* Real Backend Teams & Membership Management */}
          <TeamManagementSection
            teams={teams}
            teamsLoading={teamsLoading}
            teamsError={teamsError}
            users={users}
            selectedTeamId={selectedTeamId}
            onSelectTeam={setSelectedTeamId}
            onRefreshTeams={loadTeams}
          />
        </div>

        {/* Right Sidebar Column */}
        <div className="space-y-6">
          <div id="activity-log" className="scroll-mt-20">
            <ActivityFeed
              title="Recent Platform Activity"
              items={[]}
              emptyMessage="Platform activity tracking is not available yet."
              emptyHint="No backend activity log endpoint is currently configured."
            />
          </div>

          {/* System Information */}
          <section className="rounded-xl border border-slate-200 bg-white shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <div className="flex items-center gap-2 border-b border-slate-100 px-5 py-4 dark:border-slate-800">
              <Server className="h-4 w-4 text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
              <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">System Information</h2>
            </div>
            <div className="px-5 py-6 text-center">
              <p className="text-sm font-medium text-slate-600 dark:text-slate-300">
                System diagnostics are unavailable.
              </p>
              <p className="mt-1 text-xs text-slate-400 dark:text-slate-500">
                No backend system-info endpoint is currently configured.
              </p>
            </div>
          </section>

          {/* Real Teams Snapshot */}
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">Teams Snapshot</h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">Live member counts across teams</p>
            <div className="mt-4 space-y-2.5">
              {teamsLoading && teams.length === 0 && (
                <p className="text-xs text-slate-500 dark:text-slate-400">Loading teams...</p>
              )}
              {!teamsLoading && teamsError && (
                <p className="flex items-center gap-1.5 text-xs text-rose-600 dark:text-rose-400">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span>{teamsError}</span>
                </p>
              )}
              {!teamsLoading && !teamsError && teams.length === 0 && (
                <p className="text-xs text-slate-500 dark:text-slate-400">No teams created yet.</p>
              )}
              {teams.slice(0, 6).map((team) => (
                <button
                  key={team.id}
                  type="button"
                  onClick={() => handleSelectTeamFromSidebar(team.id)}
                  className="flex w-full items-center justify-between gap-3 rounded-lg border border-slate-100 px-3 py-2 text-left text-xs transition-colors hover:border-indigo-200 hover:bg-indigo-50/50 dark:border-slate-800 dark:hover:border-indigo-500/40 dark:hover:bg-indigo-500/10"
                >
                  <span className="min-w-0">
                    <span className="block truncate font-semibold text-slate-800 dark:text-slate-100">{team.name}</span>
                    <span className="block truncate text-[11px] text-slate-500 dark:text-slate-400">
                      {team.managerName || 'Unassigned'}
                    </span>
                  </span>
                  <span className="shrink-0 rounded-full bg-slate-100 px-2 py-0.5 font-semibold text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                    {team.memberCount} {team.memberCount === 1 ? 'member' : 'members'}
                  </span>
                </button>
              ))}
            </div>
          </section>
        </div>
      </div>

      <CreateProjectModal
        isOpen={createProjectOpen}
        onClose={() => setCreateProjectOpen(false)}
        onCreated={handleProjectCreated}
        teams={teams}
      />

      <ProjectDetailModal
        projectId={detailProjectId}
        onClose={() => setDetailProjectId(null)}
      />
    </div>
  );
}
