import { useMemo, useState } from 'react';
import { Search, RotateCcw, Database } from 'lucide-react';
import KanbanColumn from '../components/KanbanColumn';
import { KANBAN_TASKS } from '../data/mockData';

const COLUMNS = [
  { key: 'TODO', title: 'To Do' },
  { key: 'IN_PROGRESS', title: 'In Progress' },
  { key: 'DONE', title: 'Done' },
];

export default function KanbanBoardPage() {
  const [searchQuery, setSearchQuery] = useState('');
  const [priorityFilter, setPriorityFilter] = useState('ALL');
  const [assigneeFilter, setAssigneeFilter] = useState('ALL');

  const assignees = useMemo(() => {
    return Array.from(new Set(KANBAN_TASKS.map((t) => t.assignedTo))).sort();
  }, []);

  const filteredTasks = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return KANBAN_TASKS.filter((task) => {
      const matchesQuery =
        !query ||
        task.title.toLowerCase().includes(query) ||
        task.description.toLowerCase().includes(query) ||
        task.project.toLowerCase().includes(query);
      const matchesPriority = priorityFilter === 'ALL' || task.priority === priorityFilter;
      const matchesAssignee = assigneeFilter === 'ALL' || task.assignedTo === assigneeFilter;
      return matchesQuery && matchesPriority && matchesAssignee;
    });
  }, [searchQuery, priorityFilter, assigneeFilter]);

  const hasFilters =
    searchQuery.trim() !== '' || priorityFilter !== 'ALL' || assigneeFilter !== 'ALL';

  const resetFilters = () => {
    setSearchQuery('');
    setPriorityFilter('ALL');
    setAssigneeFilter('ALL');
  };

  return (
    <div className="space-y-5">
      {/* Toolbar & Dataset Status */}
      <section className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-white p-4 shadow-xs lg:flex-row lg:items-center lg:justify-between">
        <div className="flex flex-1 flex-col gap-3 sm:flex-row sm:items-center">
          {/* Search Input */}
          <div className="relative flex-1 sm:max-w-xs">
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

        <div className="flex items-center gap-2 self-start lg:self-auto">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-indigo-50 px-3 py-1 text-xs font-medium text-indigo-700 ring-1 ring-inset ring-indigo-200">
            <Database className="h-3.5 w-3.5" aria-hidden="true" />
            Static Prototype · {filteredTasks.length} Tasks
          </span>
        </div>
      </section>

      {/* Three-Column Kanban Grid */}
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

      <p className="text-center text-xs text-slate-400">
        Day 2 displays a static read-only Kanban board. Spring Boot API integration (
        <code className="rounded bg-slate-100 px-1 py-0.5 font-mono text-slate-600">
          GET / POST /api/tasks
        </code>
        ) is scheduled for Day 3.
      </p>
    </div>
  );
}
