import { useEffect, useMemo, useRef, useState } from 'react';
import { X, AlertCircle, Loader2 } from 'lucide-react';
import {
  createTask,
  extractApiError,
  fetchTeamMembers,
  updateTask,
} from '../services/api';

function buildInitialForm(task, projects) {
  if (task) {
    return {
      projectId: task.projectId !== null && task.projectId !== undefined ? String(task.projectId) : '',
      assignedToId:
        task.assignedToId !== null && task.assignedToId !== undefined
          ? String(task.assignedToId)
          : '',
      title: task.title || '',
      description: task.description || '',
      priority: task.priority || 'MEDIUM',
      status: task.status || 'TODO',
      dueDate: task.dueDate || '',
    };
  }

  return {
    projectId: projects.length > 0 ? String(projects[0].id) : '',
    assignedToId: '',
    title: '',
    description: '',
    priority: 'MEDIUM',
    status: 'TODO',
    dueDate: '',
  };
}

export default function CreateTaskModal({
  isOpen,
  onClose,
  onSaved,
  projects = [],
  task = null,
}) {
  const isEditMode = Boolean(task);
  const [form, setForm] = useState(() => buildInitialForm(task, projects));
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const [teamMembers, setTeamMembers] = useState([]);
  const [membersLoading, setMembersLoading] = useState(false);
  const [membersError, setMembersError] = useState('');

  const membersCacheRef = useRef(new Map());
  const membersRequestSeq = useRef(0);

  const selectedProject = useMemo(() => {
    if (isEditMode && task) {
      return (
        projects.find((p) => String(p.id) === String(task.projectId)) || {
          id: task.projectId,
          name: task.project,
          teamId: task.teamId,
        }
      );
    }
    return projects.find((p) => String(p.id) === String(form.projectId)) || null;
  }, [isEditMode, task, projects, form.projectId]);

  const activeTeamId = selectedProject?.teamId ?? null;

  useEffect(() => {
    if (isOpen) {
      setForm(buildInitialForm(task, projects));
      setFieldErrors({});
      setSubmitError('');
      setSubmitting(false);
      setMembersError('');
    }
  }, [isOpen, task, projects]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape' && !submitting) onClose();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [isOpen, submitting, onClose]);

  useEffect(() => {
    if (!isOpen) return;
    if (!activeTeamId) {
      setTeamMembers([]);
      setMembersLoading(false);
      setMembersError('');
      return;
    }

    const cached = membersCacheRef.current.get(activeTeamId);
    if (cached) {
      setTeamMembers(cached);
      setMembersLoading(false);
      setMembersError('');
      return;
    }

    const requestId = ++membersRequestSeq.current;
    setMembersLoading(true);
    setMembersError('');
    setTeamMembers([]);

    fetchTeamMembers(activeTeamId)
      .then((list) => {
        if (requestId !== membersRequestSeq.current) return;
        const activeMembers = (Array.isArray(list) ? list : []).filter((m) => m.active);
        membersCacheRef.current.set(activeTeamId, activeMembers);
        setTeamMembers(activeMembers);
      })
      .catch((error) => {
        if (requestId !== membersRequestSeq.current) return;
        setMembersError(extractApiError(error).message);
      })
      .finally(() => {
        if (requestId === membersRequestSeq.current) {
          setMembersLoading(false);
        }
      });
  }, [isOpen, activeTeamId]);

  if (!isOpen) return null;

  const updateField = (key, value) => {
    setForm((prev) => {
      const next = { ...prev, [key]: value };
      // Reset assignee when changing project so invalid cross-team IDs cannot be submitted.
      if (key === 'projectId' && value !== prev.projectId) {
        next.assignedToId = '';
      }
      return next;
    });
    if (fieldErrors[key]) {
      setFieldErrors((prev) => ({ ...prev, [key]: undefined }));
    }
    if (key === 'projectId' && fieldErrors.assignedToId) {
      setFieldErrors((prev) => ({ ...prev, assignedToId: undefined }));
    }
    if (submitError) setSubmitError('');
  };

  const currentAssigneeMissing =
    isEditMode &&
    !membersLoading &&
    !membersError &&
    form.assignedToId !== '' &&
    !teamMembers.some((m) => String(m.id) === String(form.assignedToId));

  const validateClient = () => {
    const errors = {};
    const trimmedTitle = form.title.trim();

    if (!isEditMode && !form.projectId) {
      errors.projectId = 'Project is required.';
    }

    if (!trimmedTitle) {
      errors.title = 'Title is required.';
    } else if (trimmedTitle.length > 160) {
      errors.title = 'Title must be 160 characters or fewer.';
    }

    if (form.description.length > 4000) {
      errors.description = 'Description must be 4000 characters or fewer.';
    }

    if (!['LOW', 'MEDIUM', 'HIGH'].includes(form.priority)) {
      errors.priority = 'Priority is required (LOW, MEDIUM, or HIGH).';
    }

    if (!['TODO', 'IN_PROGRESS', 'DONE'].includes(form.status)) {
      errors.status = 'Status is required (TODO, IN_PROGRESS, or DONE).';
    }

    if (!form.dueDate) {
      errors.dueDate = 'Due date is required in YYYY-MM-DD format.';
    }

    return errors;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;

    const clientErrors = validateClient();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});

    const payload = {
      projectId: isEditMode ? task.projectId : Number(form.projectId),
      assignedToId: form.assignedToId ? Number(form.assignedToId) : null,
      title: form.title.trim(),
      description: form.description.trim(),
      priority: form.priority,
      status: form.status,
      dueDate: form.dueDate,
    };

    try {
      const saved = isEditMode
        ? await updateTask(task.id, payload)
        : await createTask(payload);
      onSaved(saved, isEditMode);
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
      aria-labelledby="task-modal-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={() => !submitting && onClose()}
        aria-hidden="true"
      />

      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4 dark:border-slate-800">
          <div>
            <h2 id="task-modal-title" className="text-lg font-semibold text-slate-900 dark:text-slate-100">
              {isEditMode ? `Edit Task #${task.id}` : 'Create New Task'}
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {isEditMode
                ? 'Update task details via PUT /api/tasks/{id} (project cannot be changed)'
                : 'Creates a task persisted in PostgreSQL via POST /api/tasks'}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-4 px-6 py-5">
          {submitError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          <div>
            <label htmlFor="task-title" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Task Title *
            </label>
            <input
              id="task-title"
              type="text"
              value={form.title}
              onChange={(e) => updateField('title', e.target.value)}
              disabled={submitting}
              placeholder="e.g., Implement API pagination"
              maxLength={160}
              className={`w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.title
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            />
            {fieldErrors.title && (
              <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.title}</p>
            )}
          </div>

          <div>
            <label htmlFor="task-desc" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Description
            </label>
            <textarea
              id="task-desc"
              rows={3}
              value={form.description}
              onChange={(e) => updateField('description', e.target.value)}
              disabled={submitting}
              placeholder="Implementation scope or acceptance criteria..."
              maxLength={4000}
              className={`w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.description
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            />
            {fieldErrors.description && (
              <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.description}</p>
            )}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="task-project" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Project *
              </label>
              {isEditMode ? (
                <div className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-700 dark:border-slate-700 dark:bg-slate-800/60 dark:text-slate-300">
                  {selectedProject?.name || task?.project || `Project #${task?.projectId}`}
                </div>
              ) : (
                <select
                  id="task-project"
                  value={form.projectId}
                  onChange={(e) => updateField('projectId', e.target.value)}
                  disabled={submitting || projects.length === 0}
                  className={`w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none disabled:bg-slate-50 disabled:text-slate-400 dark:bg-slate-800 dark:text-slate-100 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                    fieldErrors.projectId
                      ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                      : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                  }`}
                >
                  <option value="">
                    {projects.length > 0 ? 'Select a project...' : 'No projects available'}
                  </option>
                  {projects.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name}
                      {p.teamName ? ` (${p.teamName})` : ''}
                    </option>
                  ))}
                </select>
              )}
              {fieldErrors.projectId && (
                <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.projectId}</p>
              )}
            </div>

            <div>
              <label htmlFor="task-assignee" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Assigned To <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
              </label>
              <select
                id="task-assignee"
                value={form.assignedToId}
                onChange={(e) => updateField('assignedToId', e.target.value)}
                disabled={submitting || !activeTeamId || membersLoading}
                className={`w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none disabled:bg-slate-50 disabled:text-slate-400 dark:bg-slate-800 dark:text-slate-100 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  fieldErrors.assignedToId
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              >
                <option value="">
                  {membersLoading ? 'Loading team members...' : 'Unassigned'}
                </option>
                {currentAssigneeMissing && (
                  <option value={form.assignedToId}>
                    {task?.assignedTo || `User #${form.assignedToId}`} (inactive / not in team)
                  </option>
                )}
                {teamMembers.map((member) => (
                  <option key={member.id} value={member.id}>
                    {member.fullName} ({member.role})
                  </option>
                ))}
              </select>
              {membersError && (
                <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">
                  Unable to load team members: {membersError}
                </p>
              )}
              {!membersLoading && !membersError && activeTeamId && teamMembers.length === 0 && (
                <p className="mt-1 text-[11px] text-slate-500 dark:text-slate-400">
                  No active members in this project&apos;s team. Task can remain unassigned.
                </p>
              )}
              {currentAssigneeMissing && (
                <p className="mt-1 text-[11px] text-amber-700 dark:text-amber-400">
                  Current assignee is inactive or no longer on this team. Select an active member or Unassigned before saving.
                </p>
              )}
              {fieldErrors.assignedToId && (
                <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.assignedToId}</p>
              )}
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label htmlFor="task-priority" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Priority *
              </label>
              <select
                id="task-priority"
                value={form.priority}
                onChange={(e) => updateField('priority', e.target.value)}
                disabled={submitting}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:ring-indigo-500/20 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500"
              >
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
              </select>
              {fieldErrors.priority && (
                <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.priority}</p>
              )}
            </div>

            <div>
              <label htmlFor="task-status" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Status *
              </label>
              <select
                id="task-status"
                value={form.status}
                onChange={(e) => updateField('status', e.target.value)}
                disabled={submitting}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:ring-indigo-500/20 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500"
              >
                <option value="TODO">To Do</option>
                <option value="IN_PROGRESS">In Progress</option>
                <option value="DONE">Done</option>
              </select>
              {fieldErrors.status && (
                <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.status}</p>
              )}
            </div>

            <div>
              <label htmlFor="task-due" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Due Date *
              </label>
              <input
                id="task-due"
                type="date"
                value={form.dueDate}
                onChange={(e) => updateField('dueDate', e.target.value)}
                disabled={submitting}
                className={`w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  fieldErrors.dueDate
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              />
              {fieldErrors.dueDate && (
                <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">{fieldErrors.dueDate}</p>
              )}
            </div>
          </div>

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4 dark:border-slate-800">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-lg border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting || (!isEditMode && projects.length === 0)}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              <span>
                {submitting
                  ? 'Saving...'
                  : isEditMode
                    ? 'Save Changes'
                    : 'Create Task'}
              </span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
