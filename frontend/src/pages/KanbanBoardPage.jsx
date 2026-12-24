import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Search,
  RotateCcw,
  Plus,
  RefreshCw,
  Loader2,
  AlertTriangle,
  Wifi,
  WifiOff,
  CheckCircle2,
} from 'lucide-react';
import KanbanColumn from '../components/KanbanColumn';
import CreateTaskModal from '../components/CreateTaskModal';
import { KANBAN_TASKS } from '../data/mockData';
import { API_BASE_URL, extractApiError, fetchTasks } from '../services/api';
import { normalizeTask } from '../utils/taskMapper';

const COLUMNS = [
  { key: 'TODO', title: 'To Do' },
  { key: 'IN_PROGRESS', title: 'In Progress' },
  { key: 'DONE', title: 'Done' },
];

export default function KanbanBoardPage() {
  const [tasks, setTasks] = useState([]);
  const [loading, setLoading] = useState(true);
  const [isLiveApi, setIsLiveApi] = useState(false);
  const [apiError, setApiError] = useState('');
  const [successNotice, setSuccessNotice] = useState('');
  const [modalOpen, setModalOpen] = useState(false);

  const [searchQuery, setSearchQuery] = useState('');
  const [priorityFilter, setPriorityFilter] = useState('ALL');
  const [assigneeFilter, setAssigneeFilter] = useState('ALL');

  const loadTasks = useCallback(async () => {
    setLoading(true);
    setApiError('');
    try {
      const data = await fetchTasks();
      const normalized = Array.isArray(data) ? data.map(normalizeTask) : [];
      setTasks(normalized);
      setIsLiveApi(true);
    } catch (error) {
      const parsed = extractApiError(error);
      setApiError(parsed.message);
      setTasks(KANBAN_TASKS.map(normalizeTask));
      setIsLiveApi(false);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadTasks();
  }, [loadTasks]);

  useEffect(() => {
    if (!successNotice) return undefined;
    const timer = setTimeout(() => setSuccessNotice(''), 4000);
    return () => clearTimeout(timer);
  }, [successNotice]);

  const handleTaskCreated = (created) => {
    const normalized = normalizeTask(created);
    setTasks((prev) => [...prev, normalized]);
    setSuccessNotice(`Task #${normalized.id} "${normalized.title}" created via POST /api/tasks.`);
  };

  const assignees = useMemo(() => {
    return Array.from(new Set(tasks.map((t) => t.assignedTo))).sort();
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
      const matchesAssignee = assigneeFilter === 'ALL' || task.assignedTo === assigneeFilter;
      return matchesQuery && matchesPriority && matchesAssignee;
    });
  }, [tasks, searchQuery, priorityFilter, assigneeFilter]);

  const hasFilters =
    searchQuery.trim() !== '' || priorityFilter !== 'ALL' || assigneeFilter !== 'ALL';

  const resetFilters = () => {
    setSearchQuery('');
    setPriorityFilter('ALL');
    setAssigneeFilter('ALL');
  };

  return (
    <div className="space-y-5">
      {/* Toolbar & API Status */}
      <section className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-white p-4 shadow-xs xl:flex-row xl:items-center xl:justify-between">
        <div className="flex flex-1 flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-center">
          {/* Search Input */}
          <div className="relative flex-1 sm:min-w-[200px] sm:max-w-xs">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search tasks or projects..."
              aria-label="Search tasks or projects"
              className="w-full rounded-lg border border-slate-300 bg-white py-2 pr-3 pl-9 text-sm text-slate-900 placeholder-slate-400 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
            />
          </div>

          {/* Priority Select */}
          <select
            value={priorityFilter}
            onChange={(e) => setPriorityFilter(e.target.value)}
            aria-label="Filter by priority"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
          >
            <option value="ALL">All Priorities</option>
            <option value="HIGH">High Priority</option>
            <option value="MEDIUM">Medium Priority</option>
            <option value="LOW">Low Priority</option>
          </select>

          {/* Assignee Select */}
          <select
            value={assigneeFilter}
            onChange={(e) => setAssigneeFilter(e.target.value)}
            aria-label="Filter by assignee"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
          >
            <option value="ALL">All Assignees</option>
            {assignees.map((name) => (
              <option key={name} value={name}>
                {name}
              </option>
            ))}
          </select>

          {hasFilters && (
            <button
              type="button"
              onClick={resetFilters}
              className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100"
            >
              <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
              Reset
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {!loading && isLiveApi && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-medium text-emerald-700 ring-1 ring-inset ring-emerald-200">
              <Wifi className="h-3.5 w-3.5" aria-hidden="true" />
              Live API · {filteredTasks.length} Tasks
            </span>
          )}

          {!loading && !isLiveApi && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-3 py-1 text-xs font-medium text-amber-800 ring-1 ring-inset ring-amber-200">
              <WifiOff className="h-3.5 w-3.5" aria-hidden="true" />
              Offline Fallback · {filteredTasks.length} Tasks
            </span>
          )}

          <button
            type="button"
            onClick={loadTasks}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60"
            title="Reload tasks from API"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
            Refresh
          </button>

          <button
            type="button"
            onClick={() => setModalOpen(true)}
            disabled={loading || !isLiveApi}
            title={
              isLiveApi
                ? 'Create a new task via POST /api/tasks'
                : 'Start the Spring Boot backend to create new tasks'
            }
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-slate-300"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            New Task
          </button>
        </div>
      </section>

      {/* Success Toast */}
      {successNotice && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-medium text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{successNotice}</span>
        </div>
      )}

      {/* Fallback / Error Banner */}
      {!loading && apiError && (
        <div
          role="alert"
          className="flex flex-col gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900 sm:flex-row sm:items-center sm:justify-between"
        >
          <div className="flex items-start gap-2.5">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
            <div>
              <p className="font-semibold">Backend unreachable — showing static fallback tasks</p>
              <p className="text-xs text-amber-800">
                {apiError} (Endpoint:{' '}
                <code className="font-mono">{API_BASE_URL}/tasks</code>)
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={loadTasks}
            className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-amber-300 bg-white px-3 py-1.5 text-xs font-semibold text-amber-900 hover:bg-amber-100"
          >
            Retry Connection
          </button>
        </div>
      )}

      {/* Loading State */}
      {loading && (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-slate-200 bg-white py-20 text-center shadow-xs">
          <Loader2 className="h-7 w-7 animate-spin text-indigo-600" aria-hidden="true" />
          <p className="mt-3 text-sm font-medium text-slate-700">Loading tasks from API...</p>
          <p className="mt-1 text-xs text-slate-500">
            GET <code className="font-mono">{API_BASE_URL}/tasks</code>
          </p>
        </div>
      )}

      {/* Empty State (Backend returned zero tasks) */}
      {!loading && tasks.length === 0 && (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300 bg-white py-20 text-center">
          <p className="text-base font-semibold text-slate-900">No tasks found</p>
          <p className="mt-1 text-sm text-slate-500">
            The backend returned an empty task list. Create your first task to populate the board.
          </p>
          {isLiveApi && (
            <button
              type="button"
              onClick={() => setModalOpen(true)}
              className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              Create First Task
            </button>
          )}
        </div>
      )}

      {/* Three-Column Kanban Grid */}
      {!loading && tasks.length > 0 && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3 lg:items-start">
          {COLUMNS.map((column) => (
            <KanbanColumn
              key={column.key}
              title={column.title}
              status={column.key}
              tasks={filteredTasks.filter((task) => task.status === column.key)}
            />
          ))}
        </div>
      )}

      <p className="text-center text-xs text-slate-400">
        Connected via Axios to{' '}
        <code className="rounded bg-slate-100 px-1 py-0.5 font-mono text-slate-600">
          {API_BASE_URL}/tasks
        </code>
        . Week 1 backend uses in-memory storage (created tasks reset when Spring Boot restarts).
      </p>

      <CreateTaskModal
        isOpen={modalOpen}
        onClose={() => setModalOpen(false)}
        onCreated={handleTaskCreated}
      />
    </div>
  );
}
