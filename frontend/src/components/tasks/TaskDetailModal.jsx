import { useEffect, useState } from 'react';
import { X, Loader2, AlertCircle, Pencil, Trash2 } from 'lucide-react';
import Badge from '../Badge';
import { deleteTask, extractApiError, fetchTask } from '../../services/api';
import { normalizeTask } from '../../utils/taskMapper';

function formatLocalDate(isoDate) {
  if (!isoDate) return '—';
  const date = new Date(`${isoDate}T00:00:00`);
  if (Number.isNaN(date.getTime())) return isoDate;
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

function formatDateTime(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date);
}

export default function TaskDetailModal({
  taskId,
  canManage = false,
  onClose,
  onEdit,
  onDeleted,
}) {
  const [task, setTask] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [deleting, setDeleting] = useState(false);
  const [actionError, setActionError] = useState('');

  useEffect(() => {
    if (!taskId) return undefined;
    let active = true;

    async function load() {
      setLoading(true);
      setError('');
      setActionError('');
      setTask(null);
      try {
        const data = await fetchTask(taskId);
        if (active) setTask(normalizeTask(data));
      } catch (err) {
        if (active) setError(extractApiError(err).message);
      } finally {
        if (active) setLoading(false);
      }
    }

    load();

    return () => {
      active = false;
    };
  }, [taskId]);

  useEffect(() => {
    if (!taskId) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape' && !deleting) onClose();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [taskId, deleting, onClose]);

  if (!taskId) return null;

  const handleDelete = async () => {
    if (!task || deleting) return;
    if (!window.confirm(`Delete task #${task.id} "${task.title}"? This cannot be undone.`)) {
      return;
    }

    setDeleting(true);
    setActionError('');
    try {
      await deleteTask(task.id);
      onDeleted?.(task.id, task.title);
      onClose();
    } catch (err) {
      setActionError(extractApiError(err).message);
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="task-detail-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={() => !deleting && onClose()}
        aria-hidden="true"
      />
      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4 dark:border-slate-800">
          <h3 id="task-detail-title" className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Task Details
          </h3>
          <button
            type="button"
            onClick={onClose}
            disabled={deleting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close task details dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="px-6 py-5">
          {loading && (
            <div className="flex items-center justify-center gap-2 py-8 text-sm text-slate-500 dark:text-slate-400">
              <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
              <span>Loading task details...</span>
            </div>
          )}

          {!loading && error && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-3 text-xs font-medium text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{error}</span>
            </div>
          )}

          {!loading && !error && task && (
            <div className="space-y-4">
              {actionError && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
                >
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{actionError}</span>
                </div>
              )}

              <div className="flex flex-wrap items-start justify-between gap-2">
                <div className="min-w-0">
                  <p className="font-mono text-xs text-slate-400 dark:text-slate-500">#{task.id}</p>
                  <h4 className="text-lg font-semibold text-slate-900 dark:text-slate-100">{task.title}</h4>
                </div>
                <div className="flex shrink-0 items-center gap-1.5">
                  <Badge value={task.priority} />
                  <Badge value={task.status} dot />
                </div>
              </div>

              <p className="whitespace-pre-wrap text-sm leading-relaxed text-slate-600 dark:text-slate-300">
                {task.description || 'No description provided.'}
              </p>

              <dl className="divide-y divide-slate-100 text-sm dark:divide-slate-800">
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Project</dt>
                  <dd className="text-right font-medium text-slate-900 dark:text-slate-100">
                    {task.project || `Project #${task.projectId}`}
                  </dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Team ID</dt>
                  <dd className="font-mono text-xs font-semibold text-slate-800 dark:text-slate-200">
                    {task.teamId !== null ? `#${task.teamId}` : '—'}
                  </dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Assignee</dt>
                  <dd className="text-right font-medium text-slate-900 dark:text-slate-100">{task.assigneeLabel}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Created By</dt>
                  <dd className="text-right text-slate-800 dark:text-slate-200">{task.createdByName || '—'}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Due Date</dt>
                  <dd className="text-right font-medium text-slate-900 dark:text-slate-100">
                    {formatLocalDate(task.dueDate)}
                  </dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Created At</dt>
                  <dd className="text-right text-xs text-slate-700 dark:text-slate-300">
                    {formatDateTime(task.createdAt)}
                  </dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Updated At</dt>
                  <dd className="text-right text-xs text-slate-700 dark:text-slate-300">
                    {formatDateTime(task.updatedAt)}
                  </dd>
                </div>
              </dl>

              {canManage && (
                <div className="flex flex-wrap items-center justify-end gap-2 border-t border-slate-100 pt-4 dark:border-slate-800">
                  <button
                    type="button"
                    onClick={() => onEdit?.(task)}
                    disabled={deleting}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 transition-colors hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
                  >
                    <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Edit Task</span>
                  </button>
                  <button
                    type="button"
                    onClick={handleDelete}
                    disabled={deleting}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-1.5 text-xs font-semibold text-rose-700 transition-colors hover:bg-rose-100 disabled:opacity-50 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300 dark:hover:bg-rose-500/25"
                  >
                    {deleting ? (
                      <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                    ) : (
                      <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                    )}
                    <span>{deleting ? 'Deleting...' : 'Delete Task'}</span>
                  </button>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
