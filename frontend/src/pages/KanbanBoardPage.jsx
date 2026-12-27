import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Search,
  RotateCcw,
  Plus,
  RefreshCw,
  Loader2,
  AlertCircle,
  CheckCircle2,
  X,
} from 'lucide-react';
import KanbanColumn from '../components/KanbanColumn';
import CreateTaskModal from '../components/CreateTaskModal';
import TaskDetailModal from '../components/tasks/TaskDetailModal';
import { useAuth } from '../context/AuthContext';
import {
  API_BASE_URL,
  deleteTask,
  extractApiError,
  fetchProjects,
  fetchTasks,
  updateTaskStatus,
} from '../services/api';
import { normalizeTask } from '../utils/taskMapper';

const COLUMNS = [
  { key: 'TODO', title: 'To Do' },
  { key: 'IN_PROGRESS', title: 'In Progress' },
  { key: 'DONE', title: 'Done' },
];

export default function KanbanBoardPage() {
  const { user } = useAuth();
  const canManage = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [tasks, setTasks] = useState([]);
  const [projects, setProjects] = useState([]);
  const [loading, setLoading] = useState(true);
  const [apiError, setApiError] = useState('');
  const [actionError, setActionError] = useState('');
  const [successNotice, setSuccessNotice] = useState('');
  const [busyTaskId, setBusyTaskId] = useState(null);

  const [modalOpen, setModalOpen] = useState(false);
  const [editingTask, setEditingTask] = useState(null);
  const [detailTaskId, setDetailTaskId] = useState(null);

  const [searchQuery, setSearchQuery] = useState('');
  const [priorityFilter, setPriorityFilter] = useState('ALL');
  const [projectFilter, setProjectFilter] = useState('ALL');
  const [assigneeFilter, setAssigneeFilter] = useState('ALL');

  const loadBoardData = useCallback(async () => {
    setLoading(true);
    setApiError('');
    setActionError('');

    try {
      const requests = canManage ? [fetchTasks(), fetchProjects()] : [fetchTasks()];
      const results = await Promise.all(requests);
      const taskData = results[0];
      setTasks(Array.isArray(taskData) ? taskData.map(normalizeTask) : []);
      if (canManage) {
        const projectData = results[1];
        setProjects(Array.isArray(projectData) ? projectData : []);
      }
    } catch (error) {
      setApiError(extractApiError(error).message);
      setTasks([]);
    } finally {
      setLoading(false);
    }
  }, [canManage]);

  useEffect(() => {
    let active = true;

    async function loadInitial() {
      setLoading(true);
      setApiError('');
      try {
        const requests = canManage ? [fetchTasks(), fetchProjects()] : [fetchTasks()];
        const results = await Promise.all(requests);
        if (!active) return;

        setTasks(Array.isArray(results[0]) ? results[0].map(normalizeTask) : []);
        if (canManage) {
          setProjects(Array.isArray(results[1]) ? results[1] : []);
        }
      } catch (error) {
        if (!active) return;
        setApiError(extractApiError(error).message);
        setTasks([]);
      } finally {
        if (active) setLoading(false);
      }
    }

    loadInitial();

    return () => {
      active = false;
    };
  }, [canManage]);

  useEffect(() => {
    if (!successNotice) return undefined;
    const timer = setTimeout(() => setSuccessNotice(''), 4000);
    return () => clearTimeout(timer);
  }, [successNotice]);

  const assigneeOptions = useMemo(() => {
    const map = new Map();
    let hasUnassigned = false;
    for (const task of tasks) {
      if (task.assignedToId === null) {
        hasUnassigned = true;
      } else if (!map.has(String(task.assignedToId))) {
        map.set(String(task.assignedToId), task.assigneeLabel);
      }
    }
    const list = Array.from(map.entries())
      .map(([value, label]) => ({ value, label }))
      .sort((a, b) => a.label.localeCompare(b.label));
    if (hasUnassigned) {
      list.unshift({ value: 'UNASSIGNED', label: 'Unassigned' });
    }
    return list;
  }, [tasks]);

  const projectFilterOptions = useMemo(() => {
    const map = new Map();
    for (const task of tasks) {
      if (task.projectId !== null && !map.has(String(task.projectId))) {
        map.set(String(task.projectId), task.project || `Project #${task.projectId}`);
      }
    }
    return Array.from(map.entries())
      .map(([value, label]) => ({ value, label }))
      .sort((a, b) => a.label.localeCompare(b.label));
  }, [tasks]);

  const filteredTasks = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return tasks.filter((task) => {
      const matchesQuery =
        !query ||
        task.title.toLowerCase().includes(query) ||
        task.description.toLowerCase().includes(query) ||
        task.project.toLowerCase().includes(query);
      const matchesPriority = priorityFilter === 'ALL' || task.priority === priorityFilter;
      const matchesProject =
        projectFilter === 'ALL' || String(task.projectId) === projectFilter;
      const matchesAssignee =
        assigneeFilter === 'ALL' ||
        (assigneeFilter === 'UNASSIGNED'
          ? task.assignedToId === null
          : String(task.assignedToId) === assigneeFilter);
      return matchesQuery && matchesPriority && matchesProject && matchesAssignee;
    });
  }, [tasks, searchQuery, priorityFilter, projectFilter, assigneeFilter]);

  const hasFilters =
    searchQuery.trim() !== '' ||
    priorityFilter !== 'ALL' ||
    projectFilter !== 'ALL' ||
    assigneeFilter !== 'ALL';

  const resetFilters = () => {
    setSearchQuery('');
    setPriorityFilter('ALL');
    setProjectFilter('ALL');
    setAssigneeFilter('ALL');
  };

  const handleOpenCreate = () => {
    setEditingTask(null);
    setModalOpen(true);
  };

  const handleOpenEdit = (task) => {
    setDetailTaskId(null);
    setEditingTask(task);
    setModalOpen(true);
  };

  const handleTaskSaved = (saved, isEdit) => {
    const normalized = normalizeTask(saved);
    setActionError('');
    setTasks((prev) =>
      isEdit
        ? prev.map((item) => (item.id === normalized.id ? normalized : item))
        : [...prev, normalized]
    );
    setSuccessNotice(
      isEdit
        ? `Task #${normalized.id} "${normalized.title}" updated.`
        : `Task #${normalized.id} "${normalized.title}" created.`
    );
  };

  const handleStatusChange = async (task, nextStatus) => {
    if (nextStatus === task.status || busyTaskId !== null) return;
    setBusyTaskId(task.id);
    setActionError('');
    try {
      const updated = await updateTaskStatus(task.id, nextStatus);
      const normalized = normalizeTask(updated);
      setTasks((prev) => prev.map((item) => (item.id === normalized.id ? normalized : item)));
      setSuccessNotice(`Updated status of task #${normalized.id} to ${normalized.status}.`);
    } catch (error) {
      setActionError(extractApiError(error).message);
    } finally {
      setBusyTaskId(null);
    }
  };

  const handleDeleteTask = async (task) => {
    if (!canManage || busyTaskId !== null) return;
    if (!window.confirm(`Delete task #${task.id} "${task.title}"? This cannot be undone.`)) {
      return;
    }

    setBusyTaskId(task.id);
    setActionError('');
    try {
      await deleteTask(task.id);
      setTasks((prev) => prev.filter((item) => item.id !== task.id));
      setSuccessNotice(`Deleted task #${task.id} "${task.title}".`);
    } catch (error) {
      setActionError(extractApiError(error).message);
    } finally {
      setBusyTaskId(null);
    }
  };

  const handleDeletedFromModal = (taskId, title) => {
    setTasks((prev) => prev.filter((item) => item.id !== taskId));
    setSuccessNotice(`Deleted task #${taskId} "${title}".`);
  };

  return (
    <div className="space-y-5">
      {/* Toolbar */}
      <section className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-white p-4 shadow-xs xl:flex-row xl:items-center xl:justify-between dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-1 flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-center">
          {/* Search Input */}
          <div className="relative flex-1 sm:min-w-[180px] sm:max-w-xs">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400 dark:text-slate-500"
              aria-hidden="true"
            />
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search tasks or projects..."
              aria-label="Search tasks or projects"
              className="w-full rounded-lg border border-slate-300 bg-white py-2 pr-3 pl-9 text-sm text-slate-900 placeholder-slate-400 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:focus:ring-indigo-500/20"
            />
          </div>

          {/* Priority Filter */}
          <select
            value={priorityFilter}
            onChange={(e) => setPriorityFilter(e.target.value)}
            aria-label="Filter by priority"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:focus:ring-indigo-500/20"
          >
            <option value="ALL">All Priorities</option>
            <option value="HIGH">High Priority</option>
            <option value="MEDIUM">Medium Priority</option>
            <option value="LOW">Low Priority</option>
          </select>

          {/* Project Filter (ID-based) */}
          <select
            value={projectFilter}
            onChange={(e) => setProjectFilter(e.target.value)}
            aria-label="Filter by project"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:focus:ring-indigo-500/20"
          >
            <option value="ALL">All Projects</option>
            {projectFilterOptions.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>

          {/* Assignee Filter (ID-based) */}
          <select
            value={assigneeFilter}
            onChange={(e) => setAssigneeFilter(e.target.value)}
            aria-label="Filter by assignee"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:focus:ring-indigo-500/20"
          >
            <option value="ALL">All Assignees</option>
            {assigneeOptions.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>

          {hasFilters && (
            <button
              type="button"
              onClick={resetFilters}
              className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
            >
              <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
              Reset
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {!loading && !apiError && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-indigo-50 px-3 py-1 text-xs font-medium text-indigo-700 ring-1 ring-inset ring-indigo-200 dark:bg-indigo-500/15 dark:text-indigo-300 dark:ring-indigo-500/30">
              {filteredTasks.length} {filteredTasks.length === 1 ? 'Task' : 'Tasks'}
            </span>
          )}

          <button
            type="button"
            onClick={loadBoardData}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
            title="Reload tasks from backend"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
            Refresh
          </button>

          {canManage && (
            <button
              type="button"
              onClick={handleOpenCreate}
              disabled={loading || Boolean(apiError) || projects.length === 0}
              title={
                projects.length === 0
                  ? 'Create an authorized project first before creating tasks'
                  : 'Create a new task'
              }
              className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-slate-300 dark:disabled:bg-slate-700 dark:disabled:text-slate-400"
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              New Task
            </button>
          )}
        </div>
      </section>

      {/* Success Toast */}
      {successNotice && (
        <div
          role="status"
          className="flex items-center justify-between gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-medium text-emerald-800 dark:border-emerald-500/30 dark:bg-emerald-500/15 dark:text-emerald-300"
        >
          <div className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600 dark:text-emerald-400" aria-hidden="true" />
            <span>{successNotice}</span>
          </div>
          <button
            type="button"
            onClick={() => setSuccessNotice('')}
            className="rounded p-0.5 text-emerald-700 opacity-70 hover:opacity-100 dark:text-emerald-300"
            aria-label="Dismiss notice"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Action Error Banner */}
      {actionError && (
        <div
          role="alert"
          className="flex items-start justify-between gap-2 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
        >
          <div className="flex items-start gap-2">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{actionError}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionError('')}
            className="rounded p-0.5 opacity-70 hover:opacity-100"
            aria-label="Dismiss error"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Load Error Banner (No mock fallback!) */}
      {!loading && apiError && (
        <div
          role="alert"
          className="flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-4 text-sm text-rose-800 sm:flex-row sm:items-center sm:justify-between dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
        >
          <div className="flex items-start gap-2.5">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600 dark:text-rose-400" aria-hidden="true" />
            <div>
              <p className="font-semibold">Unable to load tasks</p>
              <p className="text-xs text-rose-700 dark:text-rose-300/90">{apiError}</p>
            </div>
          </div>
          <button
            type="button"
            onClick={loadBoardData}
            className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-rose-300 bg-white px-3 py-1.5 text-xs font-semibold text-rose-800 hover:bg-rose-100 dark:border-rose-500/40 dark:bg-slate-900 dark:text-rose-300 dark:hover:bg-rose-500/20"
          >
            Retry
          </button>
        </div>
      )}

      {/* Loading State */}
      {loading && (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-slate-200 bg-white py-20 text-center shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <Loader2 className="h-7 w-7 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
          <p className="mt-3 text-sm font-medium text-slate-700 dark:text-slate-200">Loading tasks from PostgreSQL...</p>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
            GET <code className="font-mono">{API_BASE_URL}/tasks</code>
          </p>
        </div>
      )}

      {/* Empty State */}
      {!loading && !apiError && tasks.length === 0 && (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300 bg-white py-20 text-center dark:border-slate-700 dark:bg-slate-900">
          <p className="text-base font-semibold text-slate-900 dark:text-slate-100">No tasks found</p>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            {canManage
              ? projects.length > 0
                ? 'Create your first task to populate the Kanban board.'
                : 'No authorized projects exist yet. Create a project before adding tasks.'
              : 'You do not have any tasks assigned yet.'}
          </p>
          {canManage && projects.length > 0 && (
            <button
              type="button"
              onClick={handleOpenCreate}
              className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              Create First Task
            </button>
          )}
        </div>
      )}

      {/* Three-Column Kanban Grid */}
      {!loading && !apiError && tasks.length > 0 && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3 lg:items-start">
          {COLUMNS.map((column) => (
            <KanbanColumn
              key={column.key}
              title={column.title}
              status={column.key}
              tasks={filteredTasks.filter((task) => task.status === column.key)}
              canManage={canManage}
              busyTaskId={busyTaskId}
              onStatusChange={handleStatusChange}
              onViewDetails={setDetailTaskId}
              onEdit={handleOpenEdit}
              onDelete={handleDeleteTask}
            />
          ))}
        </div>
      )}

      <p className="text-center text-xs text-slate-400 dark:text-slate-500">
        {canManage
          ? 'Tasks are persisted in PostgreSQL and scoped to your role permissions.'
          : 'Showing tasks assigned to your account. You can view details and update task status.'}
      </p>

      {canManage && (
        <CreateTaskModal
          isOpen={modalOpen}
          onClose={() => {
            setModalOpen(false);
            setEditingTask(null);
          }}
          onSaved={handleTaskSaved}
          projects={projects}
          task={editingTask}
        />
      )}

      <TaskDetailModal
        taskId={detailTaskId}
        canManage={canManage}
        onClose={() => setDetailTaskId(null)}
        onEdit={handleOpenEdit}
        onDeleted={handleDeletedFromModal}
      />
    </div>
  );
}
