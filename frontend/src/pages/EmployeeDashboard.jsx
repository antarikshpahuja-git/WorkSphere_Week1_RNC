import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { FolderKanban, ListTodo, Clock, CheckCircle2, ArrowRight, Calendar } from 'lucide-react';
import StatCard from '../components/StatCard';
import ProjectCard from '../components/ProjectCard';
import ActivityFeed from '../components/ActivityFeed';
import Badge from '../components/Badge';
import ProgressBar from '../components/ProgressBar';
import { useAuth } from '../context/AuthContext';
import { PROJECTS, KANBAN_TASKS, EMPLOYEE_ACTIVITIES } from '../data/mockData';

const STATUS_FILTERS = [
  { key: 'ALL', label: 'All' },
  { key: 'TODO', label: 'To Do' },
  { key: 'IN_PROGRESS', label: 'In Progress' },
  { key: 'DONE', label: 'Done' },
];

export default function EmployeeDashboard() {
  const { user } = useAuth();
  const [statusFilter, setStatusFilter] = useState('ALL');

  const assignedProjects = PROJECTS.filter((p) => p.assignedToEmployee);
  const myTasks = useMemo(
    () => KANBAN_TASKS.filter((t) => t.assignedTo === 'Aarav Mehta'),
    []
  );

  const visibleTasks = useMemo(() => {
    if (statusFilter === 'ALL') return myTasks;
    return myTasks.filter((t) => t.status === statusFilter);
  }, [myTasks, statusFilter]);

  const todoCount = myTasks.filter((t) => t.status === 'TODO').length;
  const inProgressCount = myTasks.filter((t) => t.status === 'IN_PROGRESS').length;
  const completedCount = myTasks.filter((t) => t.status === 'DONE').length;
  const completionPct = myTasks.length
    ? Math.round(((completedCount + inProgressCount * 0.5) / myTasks.length) * 100)
    : 0;

  return (
    <div className="space-y-6">
      {/* Personal Welcome Banner */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white px-5 py-4 shadow-xs">
        <div>
          <h2 className="text-lg font-semibold text-slate-900">
            Welcome back, {user?.name?.split(' ')[0] || 'Aarav'}
          </h2>
          <p className="mt-0.5 text-sm text-slate-500">
            Focus on your top-priority deliverables across {assignedProjects.length} assigned
            projects.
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
          value={assignedProjects.length}
          hint="Active contributions"
          icon={FolderKanban}
          tone="indigo"
        />
        <StatCard
          label="To Do"
          value={todoCount}
          hint="1 high priority"
          hintTone="danger"
          icon={ListTodo}
          tone="rose"
        />
        <StatCard
          label="In Progress"
          value={inProgressCount}
          hint="On schedule"
          hintTone="warning"
          icon={Clock}
          tone="amber"
        />
        <StatCard
          label="Completed"
          value={completedCount + 8}
          hint="Including prior sprints"
          hintTone="positive"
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
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
              <div>
                <h2 className="text-base font-semibold text-slate-900">My Assigned Tasks</h2>
                <p className="text-xs text-slate-500">
                  Track status and upcoming deadlines for your active tasks
                </p>
              </div>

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
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {f.label}
                  </button>
                ))}
              </div>
            </div>

            {visibleTasks.length === 0 ? (
              <div className="px-5 py-10 text-center text-sm text-slate-500">
                No tasks currently in this status. Try selecting another filter or check the{' '}
                <Link to="/kanban" className="font-semibold text-indigo-600 hover:underline">
                  Kanban board
                </Link>
                .
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[540px] text-left text-sm">
                  <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-5 py-3">Task</th>
                      <th className="px-5 py-3">Priority</th>
                      <th className="px-5 py-3">Due Date</th>
                      <th className="px-5 py-3 text-right">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {visibleTasks.map((task) => (
                      <tr key={task.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3.5">
                          <p className="font-medium text-slate-900">{task.title}</p>
                          <p className="mt-0.5 text-xs text-slate-500">{task.project}</p>
                        </td>
                        <td className="px-5 py-3.5">
                          <Badge value={task.priority} />
                        </td>
                        <td className="px-5 py-3.5 text-xs font-medium text-slate-600">
                          {new Date(`${task.dueDate}T00:00:00`).toLocaleDateString('en-US', {
                            month: 'short',
                            day: 'numeric',
                            year: 'numeric',
                          })}
                        </td>
                        <td className="px-5 py-3.5 text-right">
                          <Badge value={task.status} dot />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Personal Progress Summary */}
          <section
            id="progress-summary"
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white p-5 shadow-xs"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-base font-semibold text-slate-900">
                  Personal Progress Summary
                </h2>
                <p className="text-xs text-slate-500">
                  Combined progress across current sprint assignments
                </p>
              </div>
              <span className="text-sm font-bold text-indigo-700">{completionPct}% weighted</span>
            </div>

            <div className="mt-4">
              <ProgressBar
                value={completionPct}
                tone="indigo"
                label="Personal sprint progress"
              />
            </div>

            <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-slate-50 px-4 py-3 text-xs text-slate-600">
              <span className="inline-flex items-center gap-2 font-medium text-slate-800">
                <Calendar className="h-4 w-4 text-indigo-600" aria-hidden="true" />
                Next deadline: Dec 28 — Build responsive sidebar &amp; top header shell
              </span>
              <Badge value="HIGH" label="High Priority" />
            </div>
          </section>
        </div>

        {/* Right Column */}
        <div className="space-y-6">
          <section className="space-y-3">
            <h2 className="text-base font-semibold text-slate-900">Assigned Projects</h2>
            {assignedProjects.map((project) => (
              <ProjectCard
                key={project.id}
                project={project}
                roleLabel={project.employeeRole}
              />
            ))}
          </section>

          <ActivityFeed title="My Recent Activity" items={EMPLOYEE_ACTIVITIES} />
        </div>
      </div>
    </div>
  );
}
