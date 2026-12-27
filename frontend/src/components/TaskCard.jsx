import { Calendar, Eye, Loader2, Pencil, Trash2 } from 'lucide-react';
import Avatar from './Avatar';
import Badge from './Badge';

const PRIORITY_BORDER = {
  HIGH: 'border-l-rose-500',
  MEDIUM: 'border-l-amber-400',
  LOW: 'border-l-emerald-500',
};

const STATUS_OPTIONS = [
  { value: 'TODO', label: 'To Do' },
  { value: 'IN_PROGRESS', label: 'In Progress' },
  { value: 'DONE', label: 'Done' },
];

function formatDueDate(isoDate) {
  if (!isoDate) return 'No due date';
  const date = new Date(`${isoDate}T00:00:00`);
  if (Number.isNaN(date.getTime())) return isoDate;
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

export default function TaskCard({
  task,
  canManage = false,
  isBusy = false,
  onStatusChange,
  onViewDetails,
  onEdit,
  onDelete,
}) {
  const accent = PRIORITY_BORDER[task.priority] || 'border-l-slate-300';

  return (
    <article
      className={`rounded-xl border border-slate-200 border-l-4 bg-white p-4 shadow-xs transition-all hover:border-slate-300 hover:shadow-sm dark:border-slate-800 dark:bg-slate-900 dark:hover:border-slate-700 ${accent}`}
    >
      <div className="flex items-center justify-between gap-2">
        <Badge value={task.priority} />
        <div className="flex items-center gap-1">
          <span className="mr-1 text-[11px] font-medium text-slate-400 dark:text-slate-500">#{task.id}</span>
          {onViewDetails && (
            <button
              type="button"
              onClick={() => onViewDetails(task.id)}
              className="rounded-md p-1 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-200"
              title={`View details for task #${task.id}`}
              aria-label={`View details for ${task.title}`}
            >
              <Eye className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          )}
          {canManage && onEdit && (
            <button
              type="button"
              onClick={() => onEdit(task)}
              disabled={isBusy}
              className="rounded-md p-1 text-slate-400 transition-colors hover:bg-indigo-50 hover:text-indigo-700 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-indigo-500/15 dark:hover:text-indigo-300"
              title={`Edit task #${task.id}`}
              aria-label={`Edit ${task.title}`}
            >
              <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          )}
          {canManage && onDelete && (
            <button
              type="button"
              onClick={() => onDelete(task)}
              disabled={isBusy}
              className="rounded-md p-1 text-slate-400 transition-colors hover:bg-rose-50 hover:text-rose-700 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-rose-500/15 dark:hover:text-rose-300"
              title={`Delete task #${task.id}`}
              aria-label={`Delete ${task.title}`}
            >
              {isBusy ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
              ) : (
                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              )}
            </button>
          )}
        </div>
      </div>

      <h3 className="mt-3 text-sm font-semibold leading-snug text-slate-900 dark:text-slate-100">{task.title}</h3>
      {task.description && (
        <p className="mt-1.5 line-clamp-3 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
          {task.description}
        </p>
      )}

      {task.project && (
        <p className="mt-3 truncate text-[11px] font-medium text-indigo-600 dark:text-indigo-400">{task.project}</p>
      )}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3 dark:border-slate-800">
        <div className="flex min-w-0 items-center gap-2">
          <Avatar
            src={task.assignedToAvatarUrl}
            preset={task.assignedToAvatarPreset}
            initials={task.assigneeInitials}
            alt={task.assigneeLabel}
            title={task.assigneeLabel}
            size="xs"
            fallbackClassName={task.avatarColor || 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300'}
          />
          <span className="truncate text-xs font-medium text-slate-700 dark:text-slate-300">{task.assigneeLabel}</span>
        </div>

        <span className="inline-flex shrink-0 items-center gap-1 text-xs text-slate-500 dark:text-slate-400">
          <Calendar className="h-3.5 w-3.5 text-slate-400 dark:text-slate-500" aria-hidden="true" />
          {formatDueDate(task.dueDate)}
        </span>
      </div>

      <div className="mt-2.5 flex items-center justify-between gap-2">
        <label htmlFor={`task-status-${task.id}`} className="text-[11px] text-slate-400 dark:text-slate-500">
          Status
        </label>
        {onStatusChange ? (
          <div className="flex items-center gap-1.5">
            {isBusy && <Loader2 className="h-3 w-3 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />}
            <select
              id={`task-status-${task.id}`}
              value={task.status}
              disabled={isBusy}
              onChange={(e) => onStatusChange(task, e.target.value)}
              className="rounded-md border border-slate-200 bg-slate-50 px-2 py-0.5 text-xs font-medium text-slate-700 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:focus:ring-indigo-500/20"
            >
              {STATUS_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>
        ) : (
          <Badge value={task.status} dot />
        )}
      </div>
    </article>
  );
}
