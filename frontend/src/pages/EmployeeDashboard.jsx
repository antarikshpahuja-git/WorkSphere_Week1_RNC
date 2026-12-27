import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  FolderKanban,
  ListTodo,
  Clock,
  CheckCircle2,
  ArrowRight,
  Calendar,
  Loader2,
  AlertCircle,
  RefreshCw,
  Eye,
} from 'lucide-react';
import StatCard from '../components/StatCard';
import ProjectCard from '../components/ProjectCard';
import ActivityFeed from '../components/ActivityFeed';
import Badge from '../components/Badge';
import ProgressBar from '../components/ProgressBar';
import ProjectDetailModal from '../components/projects/ProjectDetailModal';
import TaskDetailModal from '../components/tasks/TaskDetailModal';
import { useAuth } from '../context/AuthContext';
import {
  extractApiError,
  fetchProjects,
  fetchTasks,
  updateTaskStatus,
} from '../services/api';
import { normalizeTask } from '../utils/taskMapper';

const STATUS_FILTERS = [
  { key: 'ALL', label: 'All' },
  { key: 'TODO', label: 'To Do' },
  { key: 'IN_PROGRESS', label: 'In Progress' },
  { key: 'DONE', label: 'Done' },
];

const STATUS_OPTIONS = [
  { value: 'TODO', label: 'To Do' },
  { value: 'IN_PROGRESS', label: 'In Progress' },
  { value: 'DONE', label: 'Done' },
];

function formatShortDate(isoDate) {
  if (!isoDate) return '—';
  const date = new Date(`${isoDate}T00:00:00`);
  if (Number.isNaN(date.getTime())) return isoDate;
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

export default function EmployeeDashboard() {
  const { user } = useAuth();
  const [statusFilter, setStatusFilter] = useState('ALL');

  const [projects, setProjects] = useState([]);
  const [projectsLoading, setProjectsLoading] = useState(true);
  const [projectsError, setProjectsError] = useState('');
  const [detailProjectId, setDetailProjectId] = useState(null);

  const [tasks, setTasks] = useState([]);
  const [tasksLoading, setTasksLoading] = useState(true);
  const [tasksError, setTasksError] = useState('');
  const [taskActionError, setTaskActionError] = useState('');
  const [busyTaskId, setBusyTaskId] = useState(null);
  const [detailTaskId, setDetailTaskId] = useState(null);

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

  const loadTasks = useCallback(async () => {
    setTasksLoading(true);
    setTasksError('');
    setTaskActionError('');
    try {
      const data = await fetchTasks();
      setTasks(Array.isArray(data) ? data.map(normalizeTask) : []);
    } catch (error) {
      setTasksError(extractApiError(error).message);
    } finally {
      setTasksLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;

    async function loadInitial() {
      const [projectsResult, tasksResult] = await Promise.allSettled([
        fetchProjects(),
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

      if (tasksResult.status === 'fulfilled') {
        setTasks(Array.isArray(tasksResult.value) ? tasksResult.value.map(normalizeTask) : []);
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

  const handleStatusChange = async (task, nextStatus) => {
    if (nextStatus === task.status || busyTaskId !== null) return;
    setBusyTaskId(task.id);
    setTaskActionError('');
    try {
      const updated = await updateTaskStatus(task.id, nextStatus);
      const normalized = normalizeTask(updated);
      setTasks((prev) => prev.map((item) => (item.id === normalized.id ? normalized : item)));
    } catch (error) {
      setTaskActionError(extractApiError(error).message);
    } finally {
      setBusyTaskId(null);
    }
  };

  const visibleTasks = useMemo(() => {
    if (statusFilter === 'ALL') return tasks;
    return tasks.filter((t) => t.status === statusFilter);
  }, [tasks, statusFilter]);

  const todoCount = useMemo(() => tasks.filter((t) => t.status === 'TODO').length, [tasks]);
  const highPriorityTodoCount = useMemo(
    () => tasks.filter((t) => t.status === 'TODO' && t.priority === 'HIGH').length,
    [tasks]
  );
  const inProgressCount = useMemo(
    () => tasks.filter((t) => t.status === 'IN_PROGRESS').length,
    [tasks]
  );
  const completedCount = useMemo(() => tasks.filter((t) => t.status === 'DONE').length, [tasks]);
  const completionPct = useMemo(
    () =>
      tasks.length
        ? Math.round(((completedCount + inProgressCount * 0.5) / tasks.length) * 100)
        : 0,
    [tasks.length, completedCount, inProgressCount]
  );

  const nextDeadlineTask = useMemo(() => {
    const openWithDates = tasks
      .filter((t) => t.status !== 'DONE' && Boolean(t.dueDate))
      .sort((a, b) => a.dueDate.localeCompare(b.dueDate));
    return openWithDates[0] || null;
  }, [tasks]);

  return (
    <div className="space-y-6">
      {/* Personal Welcome Banner */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white px-5 py-4 shadow-xs dark:border-slate-800 dark:bg-slate-900">
        <div>
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Welcome back, {user?.fullName?.split(' ')[0] || 'there'}
          </h2>
          <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
            {projectsLoading && projects.length === 0
              ? 'Loading your assigned projects...'
              : projectsError
                ? 'Focus on your top-priority deliverables.'
                : `Focus on your top-priority deliverables across ${projects.length} assigned project${projects.length === 1 ? '' : 's'}.`}
          </p>
        </div>
        <Link
          to="/kanban"
          className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
        >
          <span>Open Kanban Board</span>
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>

      {/* KPI Row */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="Personal Statistics">
        <StatCard
          label="Assigned Projects"
          value={projectsLoading && projects.length === 0 ? '—' : projectsError ? '!' : projects.length}
          hint={
            projectsLoading && projects.length === 0
              ? 'Loading projects...'
              : projectsError
                ? 'Unable to load projects'
                : 'Projects with assigned tasks'
          }
          hintTone={projectsError ? 'danger' : undefined}
          icon={FolderKanban}
          tone="indigo"
        />
        <StatCard
          label="To Do"
          value={tasksLoading && tasks.length === 0 ? '—' : tasksError ? '!' : todoCount}
          hint={
            tasksLoading && tasks.length === 0
              ? 'Loading tasks...'
              : tasksError
                ? 'Unable to load tasks'
                : `${highPriorityTodoCount} high priority`
          }
          hintTone={tasksError || highPriorityTodoCount > 0 ? 'danger' : undefined}
          icon={ListTodo}
          tone="rose"
        />
        <StatCard
          label="In Progress"
          value={tasksLoading && tasks.length === 0 ? '—' : tasksError ? '!' : inProgressCount}
          hint={
            tasksLoading && tasks.length === 0
              ? 'Loading tasks...'
              : tasksError
                ? 'Unable to load tasks'
                : 'Currently active'
          }
          hintTone={tasksError ? 'danger' : inProgressCount > 0 ? 'warning' : undefined}
          icon={Clock}
          tone="amber"
        />
        <StatCard
          label="Completed"
          value={tasksLoading && tasks.length === 0 ? '—' : tasksError ? '!' : completedCount}
          hint={
            tasksLoading && tasks.length === 0
              ? 'Loading tasks...'
              : tasksError
                ? 'Unable to load tasks'
                : `Of ${tasks.length} assigned task${tasks.length === 1 ? '' : 's'}`
          }
          hintTone={tasksError ? 'danger' : 'positive'}
          icon={CheckCircle2}
          tone="emerald"
        />
      </section>

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        {/* Left Main Area */}
        <div className="space-y-6 xl:col-span-2">
          {/* Assigned Tasks Table */}
          <section
            id="assigned-tasks"
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs dark:border-slate-800 dark:bg-slate-900"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4 dark:border-slate-800">
              <div>
                <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">My Assigned Tasks</h2>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Track status and upcoming deadlines for your active tasks
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={loadTasks}
                  disabled={tasksLoading}
                  className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2 py-1 text-[11px] font-medium text-slate-600 hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
                  aria-label="Refresh assigned tasks"
                >
                  <RefreshCw
                    className={`h-3 w-3 ${tasksLoading ? 'animate-spin' : ''}`}
                    aria-hidden="true"
                  />
                  <span>Refresh</span>
                </button>
                <div className="flex flex-wrap gap-1.5" role="group" aria-label="Filter tasks by status">
                  {STATUS_FILTERS.map((f) => (
                    <button
                      key={f.key}
                      type="button"
                      onClick={() => setStatusFilter(f.key)}
                      aria-pressed={statusFilter === f.key}
                      className={`rounded-lg px-2.5 py-1 text-xs font-medium transition-colors ${
                        statusFilter === f.key
                          ? 'bg-indigo-600 text-white'
                          : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
                      }`}
                    >
                      {f.label}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {taskActionError && (
              <div
                role="alert"
                className="mx-5 mt-4 flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{taskActionError}</span>
              </div>
            )}

            {tasksLoading && tasks.length === 0 && (
              <div className="flex items-center justify-center gap-2 px-5 py-10 text-sm text-slate-500 dark:text-slate-400">
                <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
                <span>Loading your assigned tasks...</span>
              </div>
            )}

            {!tasksLoading && tasksError && (
              <div className="mx-5 my-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300">
                <div className="flex items-start gap-2">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{tasksError}</span>
                </div>
                <button
                  type="button"
                  onClick={loadTasks}
                  className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-rose-700 ring-1 ring-rose-200 hover:bg-rose-100 dark:bg-slate-900 dark:text-rose-300 dark:ring-rose-500/40 dark:hover:bg-rose-500/20"
                >
                  Retry
                </button>
              </div>
            )}

            {!tasksLoading && !tasksError && visibleTasks.length === 0 && (
              <div className="px-5 py-10 text-center text-sm text-slate-500 dark:text-slate-400">
                {tasks.length === 0
                  ? 'You currently have no tasks assigned.'
                  : 'No tasks currently in this status. Try selecting another filter.'}
              </div>
            )}

            {!tasksError && visibleTasks.length > 0 && (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[580px] text-left text-sm">
                  <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:bg-slate-800/70 dark:text-slate-400">
                    <tr>
                      <th className="px-5 py-3">Task</th>
                      <th className="px-5 py-3">Priority</th>
                      <th className="px-5 py-3">Due Date</th>
                      <th className="px-5 py-3 text-right">Status</th>
                      <th className="px-5 py-3 text-right">Details</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {visibleTasks.map((task) => {
                      const isBusy = busyTaskId === task.id;
                      return (
                        <tr key={task.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/50">
                          <td className="px-5 py-3.5">
                            <p className="font-medium text-slate-900 dark:text-slate-100">{task.title}</p>
                            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">{task.project}</p>
                          </td>
                          <td className="px-5 py-3.5">
                            <Badge value={task.priority} />
                          </td>
                          <td className="px-5 py-3.5 text-xs font-medium text-slate-600 dark:text-slate-300">
                            {formatShortDate(task.dueDate)}
                          </td>
                          <td className="px-5 py-3.5 text-right">
                            <select
                              aria-label={`Update status for ${task.title}`}
                              value={task.status}
                              disabled={isBusy}
                              onChange={(e) => handleStatusChange(task, e.target.value)}
                              className="rounded-md border border-slate-200 bg-white px-2 py-1 text-xs font-medium text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:opacity-60 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:focus:ring-indigo-500/20"
                            >
                              {STATUS_OPTIONS.map((opt) => (
                                <option key={opt.value} value={opt.value}>
                                  {opt.label}
                                </option>
                              ))}
                            </select>
                          </td>
                          <td className="px-5 py-3.5 text-right">
                            <button
                              type="button"
                              onClick={() => setDetailTaskId(task.id)}
                              className="inline-flex items-center justify-center rounded-lg border border-slate-200 bg-white p-1.5 text-slate-500 transition-colors hover:bg-slate-50 hover:text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400 dark:hover:bg-slate-700 dark:hover:text-slate-200"
                              title={`View details for ${task.title}`}
                              aria-label={`View details for ${task.title}`}
                            >
                              <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                            </button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Personal Progress Summary */}
          <section
            id="progress-summary"
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                  Personal Progress Summary
                </h2>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Weighted progress across your assigned tasks
                </p>
              </div>
              <span className="text-sm font-bold text-indigo-700 dark:text-indigo-400">
                {tasksLoading && tasks.length === 0 ? '—' : tasksError ? '—' : `${completionPct}% weighted`}
              </span>
            </div>

            <div className="mt-4">
              <ProgressBar
                value={tasksError ? 0 : completionPct}
                tone="indigo"
                label="Personal task progress"
              />
            </div>

            <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-slate-50 px-4 py-3 text-xs text-slate-600 dark:bg-slate-800/70 dark:text-slate-300">
              {nextDeadlineTask ? (
                <>
                  <span className="inline-flex items-center gap-2 font-medium text-slate-800 dark:text-slate-100">
                    <Calendar className="h-4 w-4 text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
                    Next deadline: {formatShortDate(nextDeadlineTask.dueDate)} — {nextDeadlineTask.title}
                  </span>
                  <Badge value={nextDeadlineTask.priority} />
                </>
              ) : (
                <span className="inline-flex items-center gap-2 font-medium text-slate-600 dark:text-slate-300">
                  <Calendar className="h-4 w-4 text-slate-400 dark:text-slate-500" aria-hidden="true" />
                  {tasksLoading && tasks.length === 0
                    ? 'Calculating upcoming deadlines...'
                    : tasksError
                      ? 'Deadlines unavailable until tasks load.'
                      : 'No upcoming open deadlines.'}
                </span>
              )}
            </div>
          </section>
        </div>

        {/* Right Column */}
        <div className="space-y-6">
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">Assigned Projects</h2>
              <button
                type="button"
                onClick={loadProjects}
                disabled={projectsLoading}
                className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2 py-1 text-[11px] font-medium text-slate-600 hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
                aria-label="Refresh assigned projects"
              >
                <RefreshCw
                  className={`h-3 w-3 ${projectsLoading ? 'animate-spin' : ''}`}
                  aria-hidden="true"
                />
                <span>Refresh</span>
              </button>
            </div>

            {projectsLoading && projects.length === 0 && (
              <div className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-6 text-xs text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
                <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
                <span>Loading projects...</span>
              </div>
            )}

            {!projectsLoading && projectsError && (
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-3 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300">
                <div className="flex items-start gap-2">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{projectsError}</span>
                </div>
                <button
                  type="button"
                  onClick={loadProjects}
                  className="rounded-md bg-white px-2 py-1 text-[11px] font-semibold text-rose-700 ring-1 ring-rose-200 hover:bg-rose-100 dark:bg-slate-900 dark:text-rose-300 dark:ring-rose-500/40 dark:hover:bg-rose-500/20"
                >
                  Retry
                </button>
              </div>
            )}

            {!projectsLoading && !projectsError && projects.length === 0 && (
              <div className="rounded-xl border border-dashed border-slate-200 bg-white px-4 py-6 text-center text-xs text-slate-500 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-400">
                No projects currently have tasks assigned to you.
              </div>
            )}

            {projects.map((project) => (
              <ProjectCard
                key={project.id}
                project={project}
                onViewDetails={setDetailProjectId}
              />
            ))}
          </section>

          <ActivityFeed
            title="My Recent Activity"
            items={[]}
            emptyMessage="Personal activity tracking is not available yet."
            emptyHint="No backend activity log endpoint is currently configured."
          />
        </div>
      </div>

      <ProjectDetailModal
        projectId={detailProjectId}
        onClose={() => setDetailProjectId(null)}
      />

      <TaskDetailModal
        taskId={detailTaskId}
        canManage={false}
        onClose={() => setDetailTaskId(null)}
      />
    </div>
  );
}
