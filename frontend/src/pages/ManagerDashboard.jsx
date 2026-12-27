import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  FolderKanban,
  CheckSquare,
  AlertTriangle,
  TrendingUp,
  ArrowRight,
  Plus,
  RefreshCw,
  Loader2,
  AlertCircle,
  CheckCircle2,
  X,
} from 'lucide-react';
import Avatar from '../components/Avatar';
import StatCard from '../components/StatCard';
import ProjectCard from '../components/ProjectCard';
import ActivityFeed from '../components/ActivityFeed';
import CreateProjectModal from '../components/projects/CreateProjectModal';
import ProjectDetailModal from '../components/projects/ProjectDetailModal';
import { useAuth } from '../context/AuthContext';
import { extractApiError, fetchProjects, fetchTasks, fetchTeams } from '../services/api';
import { normalizeTask } from '../utils/taskMapper';

export default function ManagerDashboard() {
  const { user } = useAuth();
  const [projects, setProjects] = useState([]);
  const [projectsLoading, setProjectsLoading] = useState(true);
  const [projectsError, setProjectsError] = useState('');

  const [teams, setTeams] = useState([]);
  const [teamsLoading, setTeamsLoading] = useState(true);
  const [teamsError, setTeamsError] = useState('');

  const [tasks, setTasks] = useState([]);
  const [tasksLoading, setTasksLoading] = useState(true);
  const [tasksError, setTasksError] = useState('');

  const [createOpen, setCreateOpen] = useState(false);
  const [detailProjectId, setDetailProjectId] = useState(null);
  const [feedback, setFeedback] = useState(null);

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

    async function loadInitial() {
      const [projectsResult, teamsResult, tasksResult] = await Promise.allSettled([
        fetchProjects(),
        fetchTeams(),
        fetchTasks(),
      ]);

      if (!active) return;

      if (projectsResult.status === 'fulfilled') {
        setProjects(Array.isArray(projectsResult.value) ? projectsResult.value : []);
        setProjectsError('');
      } else {
        setProjectsError(extractApiError(projectsResult.reason).message);
      }
      setProjectsLoading(false);

      if (teamsResult.status === 'fulfilled') {
        setTeams(Array.isArray(teamsResult.value) ? teamsResult.value : []);
        setTeamsError('');
      } else {
        setTeamsError(extractApiError(teamsResult.reason).message);
      }
      setTeamsLoading(false);

      if (tasksResult.status === 'fulfilled') {
        setTasks(Array.isArray(tasksResult.value) ? tasksResult.value : []);
        setTasksError('');
      } else {
        setTasksError(extractApiError(tasksResult.reason).message);
      }
      setTasksLoading(false);
    }

    loadInitial();

    return () => {
      active = false;
    };
  }, []);

  const atRiskCount = useMemo(
    () => projects.filter((p) => p.status === 'AT_RISK').length,
    [projects]
  );
  const openTasksCount = useMemo(
    () => tasks.filter((t) => t.status !== 'DONE').length,
    [tasks]
  );

  // Derive real task distribution directly from GET /api/tasks (no invented SLA or capacity ratings).
  const taskDistributionByAssignee = useMemo(() => {
    const groups = new Map();
    for (const rawTask of tasks) {
      const task = normalizeTask(rawTask);
      const key = task.assignedToId !== null ? String(task.assignedToId) : 'UNASSIGNED';
      if (!groups.has(key)) {
        groups.set(key, {
          key,
          label: task.assigneeLabel,
          initials: task.assigneeInitials,
          avatarColor: task.avatarColor,
          avatarUrl: task.assignedToAvatarUrl,
          avatarPreset: task.assignedToAvatarPreset,
          done: 0,
          inProgress: 0,
          todo: 0,
          total: 0,
        });
      }
      const entry = groups.get(key);
      if (task.status === 'DONE') entry.done += 1;
      else if (task.status === 'IN_PROGRESS') entry.inProgress += 1;
      else entry.todo += 1;
      entry.total += 1;
    }
    return Array.from(groups.values()).sort((a, b) => {
      if (a.key === 'UNASSIGNED') return 1;
      if (b.key === 'UNASSIGNED') return -1;
      return a.label.localeCompare(b.label);
    });
  }, [tasks]);

  const handleProjectCreated = async (created) => {
    setFeedback({
      type: 'success',
      message: `Created project "${created.name}" in ${created.teamName}.`,
    });
    await loadProjects();
  };

  return (
    <div className="space-y-6">
      {/* Greeting Header */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white px-5 py-4 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div>
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Good morning, {user?.fullName?.split(' ')[0] || 'Manager'}
          </h2>
          <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
            {projectsLoading && projects.length === 0
              ? 'Loading your managed projects...'
              : projectsError
                ? 'Unable to load managed project counts right now.'
                : `Here is the live snapshot of your ${projects.length} managed project${projects.length === 1 ? '' : 's'} and team capacity.`}
          </p>
        </div>
        <Link
          to="/kanban"
          className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
        >
          <span>View Kanban Board</span>
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>

      {/* KPI Row */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="Manager Statistics">
        <StatCard
          label="Managed Projects"
          value={projectsLoading && projects.length === 0 ? '—' : projectsError ? '!' : projects.length}
          hint={
            projectsLoading && projects.length === 0
              ? 'Loading projects...'
              : projectsError
                ? 'Unable to load projects'
                : `${atRiskCount} marked at risk`
          }
          hintTone={projectsError || atRiskCount > 0 ? 'danger' : 'positive'}
          icon={FolderKanban}
          tone="indigo"
        />
        <StatCard
          label="Open Tasks"
          value={tasksLoading && tasks.length === 0 ? '—' : tasksError ? '!' : openTasksCount}
          hint={
            tasksLoading && tasks.length === 0
              ? 'Loading tasks...'
              : tasksError
                ? 'Unable to load tasks'
                : `Of ${tasks.length} total task${tasks.length === 1 ? '' : 's'}`
          }
          hintTone={tasksError ? 'danger' : undefined}
          icon={CheckSquare}
          tone="amber"
        />
        <StatCard
          label="At-Risk Projects"
          value={projectsLoading && projects.length === 0 ? '—' : projectsError ? '!' : atRiskCount}
          hint={
            projectsError
              ? 'Unable to load projects'
              : atRiskCount > 0
                ? 'Needs schedule review'
                : 'No projects at risk'
          }
          hintTone={projectsError ? 'danger' : atRiskCount > 0 ? 'warning' : 'positive'}
          icon={AlertTriangle}
          tone="rose"
        />
        <StatCard
          label="Team On-Time Rate"
          value="—"
          hint="Not tracked by backend yet"
          icon={TrendingUp}
          tone="emerald"
        />
      </section>

      {/* Active Projects Grid */}
      <section id="active-projects" className="scroll-mt-20 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">Active Projects</h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">Projects across teams you manage</p>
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
              onClick={() => setCreateOpen(true)}
              disabled={teamsLoading || teams.length === 0}
              title={
                teamsError
                  ? teamsError
                  : teams.length === 0
                    ? 'No managed teams are assigned to your account.'
                    : 'Create a project in one of your managed teams'
              }
              className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Create Project</span>
            </button>
            <Link
              to="/kanban"
              className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300"
            >
              Inspect Tasks →
            </Link>
          </div>
        </div>

        {feedback && (
          <div
            role={feedback.type === 'error' ? 'alert' : 'status'}
            className={`flex items-start justify-between gap-2.5 rounded-lg border px-3.5 py-2.5 text-xs font-medium ${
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

        {projectsError && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300">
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
          <div className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-5 py-10 text-sm text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
            <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
            <span>Loading managed projects...</span>
          </div>
        )}

        {!projectsLoading && !projectsError && projects.length === 0 && (
          <div className="rounded-xl border border-dashed border-slate-200 bg-white px-5 py-10 text-center dark:border-slate-700 dark:bg-slate-900">
            <p className="text-sm font-medium text-slate-700 dark:text-slate-200">No managed projects found.</p>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              {teams.length === 0
                ? 'An administrator must assign you as a team manager before you can create projects.'
                : 'Click Create Project to add a project to one of your managed teams.'}
            </p>
          </div>
        )}

        {projects.length > 0 && (
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {projects.map((project) => (
              <ProjectCard
                key={project.id}
                project={project}
                onViewDetails={setDetailProjectId}
              />
            ))}
          </div>
        )}
      </section>

      {/* Bottom Split: Real Task Distribution + Activity Placeholder */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        <section
          id="team-performance"
          className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs xl:col-span-2 dark:border-slate-800 dark:bg-slate-900"
        >
          <div className="border-b border-slate-100 px-5 py-4 dark:border-slate-800">
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              Team Task Distribution
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Live task counts per assignee across your managed teams. On-time rate and workload
              ratings are unavailable until completion-history tracking is added.
            </p>
          </div>

          {tasksLoading && tasks.length === 0 ? (
            <div className="flex items-center justify-center gap-2 px-5 py-10 text-sm text-slate-500 dark:text-slate-400">
              <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
              <span>Loading task distribution...</span>
            </div>
          ) : tasksError ? (
            <div className="px-5 py-8 text-center">
              <p className="text-sm font-medium text-rose-700 dark:text-rose-300">Unable to load task distribution.</p>
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{tasksError}</p>
            </div>
          ) : taskDistributionByAssignee.length === 0 ? (
            <div className="px-5 py-10 text-center">
              <p className="text-sm font-medium text-slate-600 dark:text-slate-300">No tasks found for your teams.</p>
              <p className="mt-1 text-xs text-slate-400 dark:text-slate-500">
                Create tasks on the Kanban board to see live distribution here.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[480px] text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:bg-slate-800/70 dark:text-slate-400">
                  <tr>
                    <th className="px-5 py-3">Assignee</th>
                    <th className="px-5 py-3 text-center">Done</th>
                    <th className="px-5 py-3 text-center">In Progress</th>
                    <th className="px-5 py-3 text-center">To Do</th>
                    <th className="px-5 py-3 text-right">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {taskDistributionByAssignee.map((entry) => (
                    <tr key={entry.key} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/50">
                      <td className="px-5 py-3.5">
                        <div className="flex items-center gap-3">
                          <Avatar
                            src={entry.avatarUrl}
                            preset={entry.avatarPreset}
                            initials={entry.initials}
                            alt={`${entry.label} avatar`}
                            size="md"
                            fallbackClassName={entry.avatarColor}
                          />
                          <p className="font-medium text-slate-900 dark:text-slate-100">{entry.label}</p>
                        </div>
                      </td>
                      <td className="px-5 py-3.5 text-center font-semibold text-emerald-700 dark:text-emerald-400">
                        {entry.done}
                      </td>
                      <td className="px-5 py-3.5 text-center font-medium text-amber-700 dark:text-amber-400">
                        {entry.inProgress}
                      </td>
                      <td className="px-5 py-3.5 text-center text-slate-600 dark:text-slate-300">{entry.todo}</td>
                      <td className="px-5 py-3.5 text-right font-semibold text-slate-900 dark:text-slate-100">
                        {entry.total}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <ActivityFeed
          title="Recent Team Updates"
          items={[]}
          emptyMessage="Team activity tracking is not available yet."
          emptyHint="No backend activity log endpoint is currently configured."
        />
      </div>

      <CreateProjectModal
        isOpen={createOpen}
        onClose={() => setCreateOpen(false)}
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
