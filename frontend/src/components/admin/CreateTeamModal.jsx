import { useEffect, useState } from 'react';
import { X, AlertCircle, Loader2 } from 'lucide-react';
import { createTeam, extractApiError } from '../../services/api';

const INITIAL_FORM = {
  name: '',
  description: '',
  managerId: '',
};

export default function CreateTeamModal({ isOpen, onClose, onCreated, eligibleManagers }) {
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
    const trimmedName = form.name.trim();
    const trimmedDesc = form.description.trim();

    if (!trimmedName) {
      errors.name = 'Team name is required.';
    } else if (trimmedName.length > 100) {
      errors.name = 'Team name must be 100 characters or fewer.';
    }

    if (trimmedDesc.length > 255) {
      errors.description = 'Description must be 255 characters or fewer.';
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
        name: form.name.trim(),
        description: form.description.trim() || null,
        managerId: form.managerId ? Number(form.managerId) : null,
      };
      const created = await createTeam(payload);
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
      aria-labelledby="create-team-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={() => !submitting && onClose()}
        aria-hidden="true"
      />

      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4 dark:border-slate-800">
          <div>
            <h2 id="create-team-title" className="text-lg font-semibold text-slate-900 dark:text-slate-100">
              Create Team
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Add a new organization team via POST /api/teams
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close create team dialog"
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
            <label htmlFor="new-team-name" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Team Name <span className="text-rose-500">*</span>
            </label>
            <input
              id="new-team-name"
              type="text"
              value={form.name}
              onChange={(e) => updateField('name', e.target.value)}
              disabled={submitting}
              maxLength={100}
              placeholder="e.g. Core Platform"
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
            <label htmlFor="new-team-description" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Description <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
            </label>
            <textarea
              id="new-team-description"
              rows={3}
              value={form.description}
              onChange={(e) => updateField('description', e.target.value)}
              disabled={submitting}
              maxLength={255}
              placeholder="Brief summary of the team's ownership and responsibilities"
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
            <label htmlFor="new-team-manager" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Assigned Manager <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
            </label>
            <select
              id="new-team-manager"
              value={form.managerId}
              onChange={(e) => updateField('managerId', e.target.value)}
              disabled={submitting}
              className="block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:ring-indigo-500/20 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500"
            >
              <option value="">Unassigned</option>
              {eligibleManagers.map((manager) => (
                <option key={manager.id} value={manager.id}>
                  {manager.fullName} ({manager.email})
                </option>
              ))}
            </select>
            <p className="mt-1 text-[11px] text-slate-400 dark:text-slate-500">
              {eligibleManagers.length > 0
                ? 'Only active users with the MANAGER role can be assigned.'
                : 'No active MANAGER accounts available yet. You can leave this unassigned.'}
            </p>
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
              disabled={submitting}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-400 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              <span>{submitting ? 'Creating...' : 'Create Team'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
