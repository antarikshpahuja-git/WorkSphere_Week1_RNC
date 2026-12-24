import { useEffect, useState } from 'react';
import { X, AlertCircle, Loader2 } from 'lucide-react';
import { createTask, extractApiError } from '../services/api';
import { PROJECTS, USERS_DIRECTORY } from '../data/mockData';

const INITIAL_FORM = {
  title: '',
  description: '',
  assignedTo: 'Aarav Mehta',
  project: 'Cloud Customer Portal',
  priority: 'MEDIUM',
  status: 'TODO',
  dueDate: '2027-01-15',
};

export default function CreateTaskModal({ isOpen, onClose, onCreated }) {
  const [form, setForm] = useState(INITIAL_FORM);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (isOpen) {
      setForm(INITIAL_FORM);
      setFieldErrors({});
      setSubmitError('');
      setSubmitting(false);
    }
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape' && !submitting) onClose();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [isOpen, submitting, onClose]);

  if (!isOpen) return null;

  const updateField = (key, value) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    if (fieldErrors[key]) {
      setFieldErrors((prev) => ({ ...prev, [key]: undefined }));
    }
    if (submitError) setSubmitError('');
  };

  const validateClient = () => {
    const errors = {};
    if (!form.title.trim()) errors.title = 'Title is required.';
    if (!form.assignedTo.trim()) errors.assignedTo = 'Assignee is required.';
    if (!form.dueDate) errors.dueDate = 'Due date is required.';
    return errors;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const clientErrors = validateClient();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});

    try {
      const created = await createTask({
        title: form.title.trim(),
        description: form.description.trim(),
        assignedTo: form.assignedTo.trim(),
        project: form.project.trim(),
        priority: form.priority,
        status: form.status,
        dueDate: form.dueDate,
      });
      onCreated(created);
      onClose();
    } catch (error) {
      const parsed = extractApiError(error);
      setSubmitError(parsed.message);
      if (Object.keys(parsed.fieldErrors).length > 0) {
        setFieldErrors(parsed.fieldErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="create-task-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px]"
        onClick={() => !submitting && onClose()}
        aria-hidden="true"
      />

      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
          <div>
            <h2 id="create-task-title" className="text-lg font-semibold text-slate-900">
              Create New Task
            </h2>
            <p className="text-xs text-slate-500">
              Submits via <code className="font-mono text-indigo-600">POST /api/tasks</code>{' '}
              (in-memory Week 1 store)
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700 disabled:opacity-50"
            aria-label="Close modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-4 px-6 py-5">
          {submitError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          <div>
            <label htmlFor="task-title" className="mb-1 block text-xs font-semibold text-slate-700">
              Task Title *
            </label>
            <input
              id="task-title"
              type="text"
              value={form.title}
              onChange={(e) => updateField('title', e.target.value)}
              placeholder="e.g., Add status filter to API response"
              maxLength={160}
              className={`w-full rounded-lg border px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none ${
                fieldErrors.title
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
              }`}
            />
            {fieldErrors.title && (
              <p className="mt-1 text-xs font-medium text-rose-600">{fieldErrors.title}</p>
            )}
          </div>

          <div>
            <label htmlFor="task-desc" className="mb-1 block text-xs font-semibold text-slate-700">
              Description
            </label>
            <textarea
              id="task-desc"
              rows={3}
              value={form.description}
              onChange={(e) => updateField('description', e.target.value)}
              placeholder="Concise implementation or acceptance details..."
              maxLength={1000}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
            />
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="task-assignee" className="mb-1 block text-xs font-semibold text-slate-700">
                Assigned To *
              </label>
              <input
                id="task-assignee"
                type="text"
                list="worksphere-assignees"
                value={form.assignedTo}
                onChange={(e) => updateField('assignedTo', e.target.value)}
                placeholder="Select or type name"
                className={`w-full rounded-lg border px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none ${
                  fieldErrors.assignedTo
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
                }`}
              />
              <datalist id="worksphere-assignees">
                {USERS_DIRECTORY.map((u) => (
                  <option key={u.id} value={u.name} />
                ))}
              </datalist>
              {fieldErrors.assignedTo && (
                <p className="mt-1 text-xs font-medium text-rose-600">{fieldErrors.assignedTo}</p>
              )}
            </div>

            <div>
              <label htmlFor="task-project" className="mb-1 block text-xs font-semibold text-slate-700">
                Project
              </label>
              <select
                id="task-project"
                value={form.project}
                onChange={(e) => updateField('project', e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
              >
                {PROJECTS.map((p) => (
                  <option key={p.id} value={p.name}>
                    {p.name}
                  </option>
                ))}
                <option value="General Workspace">General Workspace</option>
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label htmlFor="task-priority" className="mb-1 block text-xs font-semibold text-slate-700">
                Priority *
              </label>
              <select
                id="task-priority"
                value={form.priority}
                onChange={(e) => updateField('priority', e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
              >
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
              </select>
            </div>

            <div>
              <label htmlFor="task-status" className="mb-1 block text-xs font-semibold text-slate-700">
                Status *
              </label>
              <select
                id="task-status"
                value={form.status}
                onChange={(e) => updateField('status', e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none"
              >
                <option value="TODO">To Do</option>
                <option value="IN_PROGRESS">In Progress</option>
                <option value="DONE">Done</option>
              </select>
            </div>

            <div>
              <label htmlFor="task-due" className="mb-1 block text-xs font-semibold text-slate-700">
                Due Date *
              </label>
              <input
                id="task-due"
                type="date"
                value={form.dueDate}
                onChange={(e) => updateField('dueDate', e.target.value)}
                className={`w-full rounded-lg border px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none ${
                  fieldErrors.dueDate
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
                }`}
              />
              {fieldErrors.dueDate && (
                <p className="mt-1 text-xs font-medium text-rose-600">{fieldErrors.dueDate}</p>
              )}
            </div>
          </div>

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-lg border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              <span>{submitting ? 'Saving...' : 'Create Task'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
