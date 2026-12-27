import { useEffect, useState } from 'react';
import { X, AlertCircle, Loader2 } from 'lucide-react';
import { createProject, extractApiError } from '../../services/api';

const PROJECT_STATUSES = [
  { value: 'PLANNING', label: 'Planning' },
  { value: 'ACTIVE', label: 'Active' },
  { value: 'AT_RISK', label: 'At Risk' },
  { value: 'COMPLETED', label: 'Completed' },
];

function getInitialForm(teams) {
  return {
    teamId: teams.length > 0 ? String(teams[0].id) : '',
    name: '',
    description: '',
    status: 'ACTIVE',
    startDate: '',
    endDate: '',
  };
}

export default function CreateProjectModal({ isOpen, onClose, onCreated, teams = [] }) {
  const [form, setForm] = useState(() => getInitialForm(teams));
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (isOpen) {
      setForm(getInitialForm(teams));
      setFieldErrors({});
      setSubmitError('');
      setSubmitting(false);
    }
  }, [isOpen, teams]);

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
    const trimmedName = form.name.trim();
    const trimmedDesc = form.description.trim();

    if (!form.teamId) {
      errors.teamId = 'Team is required.';
    }

    if (!trimmedName) {
      errors.name = 'Project name is required.';
    } else if (trimmedName.length > 150) {
      errors.name = 'Project name must be 150 characters or fewer.';
    }

    if (trimmedDesc.length > 4000) {
      errors.description = 'Description must be 4000 characters or fewer.';
    }

    if (form.startDate && form.endDate && form.endDate < form.startDate) {
      errors.endDate = 'End date cannot be earlier than start date.';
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

    try {
      const payload = {
        teamId: Number(form.teamId),
        name: form.name.trim(),
        description: form.description.trim() || null,
        status: form.status || 'ACTIVE',
        startDate: form.startDate || null,
        endDate: form.endDate || null,
      };
      const created = await createProject(payload);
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
      aria-labelledby="create-project-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={() => !submitting && onClose()}
        aria-hidden="true"
      />

      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4 dark:border-slate-800">
          <div>
            <h2 id="create-project-title" className="text-lg font-semibold text-slate-900 dark:text-slate-100">
              Create Project
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Create a project in an authorized team via POST /api/projects
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close create project dialog"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-4 px-6 py-5">
          {submitError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          <div>
            <label htmlFor="new-project-team" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Team <span className="text-rose-500">*</span>
            </label>
            <select
              id="new-project-team"
              value={form.teamId}
              onChange={(e) => updateField('teamId', e.target.value)}
              disabled={submitting || teams.length === 0}
              className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none disabled:bg-slate-50 disabled:text-slate-400 dark:bg-slate-800 dark:text-slate-100 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.teamId
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            >
              <option value="">
                {teams.length > 0 ? 'Select a team...' : 'No teams available'}
              </option>
              {teams.map((team) => (
                <option key={team.id} value={team.id}>
                  {team.name}
                  {team.managerName ? ` — ${team.managerName}` : ''}
                </option>
              ))}
            </select>
            {fieldErrors.teamId && (
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.teamId}</p>
            )}
          </div>

          <div>
            <label htmlFor="new-project-name" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Project Name <span className="text-rose-500">*</span>
            </label>
            <input
              id="new-project-name"
              type="text"
              value={form.name}
              onChange={(e) => updateField('name', e.target.value)}
              disabled={submitting}
              maxLength={150}
              placeholder="e.g. Customer Portal Refresh"
              className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.name
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            />
            {fieldErrors.name && (
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.name}</p>
            )}
          </div>

          <div>
            <label htmlFor="new-project-description" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Description <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
            </label>
            <textarea
              id="new-project-description"
              rows={3}
              value={form.description}
              onChange={(e) => updateField('description', e.target.value)}
              disabled={submitting}
              maxLength={4000}
              placeholder="Scope, goals, and key deliverables"
              className={`block w-full resize-none rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.description
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            />
            {fieldErrors.description && (
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.description}</p>
            )}
          </div>

          <div>
            <label htmlFor="new-project-status" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Status
            </label>
            <select
              id="new-project-status"
              value={form.status}
              onChange={(e) => updateField('status', e.target.value)}
              disabled={submitting}
              className="block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:ring-indigo-500/20 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500"
            >
              {PROJECT_STATUSES.map((status) => (
                <option key={status.value} value={status.value}>
                  {status.label}
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="new-project-start" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Start Date <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
              </label>
              <input
                id="new-project-start"
                type="date"
                value={form.startDate}
                onChange={(e) => updateField('startDate', e.target.value)}
                disabled={submitting}
                className="block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:ring-indigo-500/20 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500"
              />
            </div>

            <div>
              <label htmlFor="new-project-end" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                End Date <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
              </label>
              <input
                id="new-project-end"
                type="date"
                value={form.endDate}
                onChange={(e) => updateField('endDate', e.target.value)}
                disabled={submitting}
                className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  fieldErrors.endDate
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              />
              {fieldErrors.endDate && (
                <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.endDate}</p>
              )}
            </div>
          </div>

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4 dark:border-slate-800">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting || teams.length === 0}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              <span>{submitting ? 'Creating...' : 'Create Project'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
