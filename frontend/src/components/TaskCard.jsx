import { Calendar } from 'lucide-react';
import Badge from './Badge';

const PRIORITY_BORDER = {
  HIGH: 'border-l-rose-500',
  MEDIUM: 'border-l-amber-400',
  LOW: 'border-l-emerald-500',
};

function formatDueDate(isoDate) {
  if (!isoDate) return 'No due date';
  const date = new Date(`${isoDate}T00:00:00`);
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}

export default function TaskCard({ task }) {
  const accent = PRIORITY_BORDER[task.priority] || 'border-l-slate-300';

  return (
    <article
      className={`rounded-xl border border-slate-200 border-l-4 bg-white p-4 shadow-xs transition-all hover:border-slate-300 hover:shadow-sm ${accent}`}
    >
      <div className="flex items-center justify-between gap-2">
        <Badge value={task.priority} />
        <span className="text-[11px] font-medium text-slate-400">#{task.id}</span>
      </div>

      <h3 className="mt-3 text-sm font-semibold leading-snug text-slate-900">{task.title}</h3>
      <p className="mt-1.5 text-xs leading-relaxed text-slate-600">{task.description}</p>

      {task.project && (
        <p className="mt-3 truncate text-[11px] font-medium text-indigo-600">{task.project}</p>
      )}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3">
        <div className="flex min-w-0 items-center gap-2">
          <span
            className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[10px] font-bold ${
              task.avatarColor || 'bg-slate-100 text-slate-700'
            }`}
            title={task.assignedTo}
          >
            {task.assigneeInitials}
          </span>
          <span className="truncate text-xs font-medium text-slate-700">{task.assignedTo}</span>
        </div>

        <span className="inline-flex shrink-0 items-center gap-1 text-xs text-slate-500">
          <Calendar className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
          {formatDueDate(task.dueDate)}
        </span>
      </div>

      <div className="mt-2.5 flex items-center justify-between">
        <span className="text-[11px] text-slate-400">Status</span>
        <Badge value={task.status} dot />
      </div>
    </article>
  );
}
