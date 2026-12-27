import { useEffect, useState } from 'react';
import { X, Loader2, AlertCircle } from 'lucide-react';
import Badge from '../Badge';
import ProgressBar from '../ProgressBar';
import { extractApiError, fetchProject } from '../../services/api';

function formatLocalDate(isoDate) {
  if (!isoDate) return 'TBD';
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

export default function ProjectDetailModal({ projectId, onClose }) {
  const [project, setProject] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!projectId) return undefined;
    let active = true;

    async function load() {
      setLoading(true);
      setError('');
      setProject(null);
      try {
        const data = await fetchProject(projectId);
        if (active) setProject(data);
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
  }, [projectId]);

  useEffect(() => {
    if (!projectId) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [projectId, onClose]);

  if (!projectId) return null;

  const barTone =
    project?.status === 'COMPLETED'
      ? 'emerald'
      : project?.status === 'AT_RISK'
        ? 'rose'
        : project?.status === 'PLANNING'
          ? 'amber'
          : 'indigo';

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="project-detail-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={onClose}
        aria-hidden="true"
      />
      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4 dark:border-slate-800">
          <h3 id="project-detail-title" className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Project Details
          </h3>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close project details dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="px-6 py-5">
          {loading && (
            <div className="flex items-center justify-center gap-2 py-8 text-sm text-slate-500 dark:text-slate-400">
              <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
              <span>Loading project details...</span>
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

          {!loading && !error && project && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <p className="font-mono text-xs text-slate-400 dark:text-slate-500">#{project.id}</p>
                  <h4 className="text-lg font-semibold text-slate-900 dark:text-slate-100">{project.name}</h4>
                </div>
                <Badge value={project.status} dot />
              </div>

              <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
                {project.description || 'No description provided.'}
              </p>

              <div className="rounded-lg border border-slate-100 bg-slate-50 p-3.5 dark:border-slate-700 dark:bg-slate-800/60">
                <div className="mb-1.5 flex items-center justify-between text-xs">
                  <span className="font-medium text-slate-500 dark:text-slate-400">Progress</span>
                  <span className="font-semibold text-slate-900 dark:text-slate-100">{project.progress}%</span>
                </div>
                <ProgressBar value={project.progress} tone={barTone} label={`${project.name} progress`} />
              </div>

              <dl className="divide-y divide-slate-100 text-sm dark:divide-slate-800">
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Team</dt>
                  <dd className="text-right font-medium text-slate-900 dark:text-slate-100">{project.teamName}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Team Manager</dt>
                  <dd className="text-right font-medium text-slate-900 dark:text-slate-100">
                    {project.managerName || 'Unassigned'}
                  </dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Start Date</dt>
                  <dd className="text-right text-slate-800 dark:text-slate-200">{formatLocalDate(project.startDate)}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">End Date</dt>
                  <dd className="text-right text-slate-800 dark:text-slate-200">{formatLocalDate(project.endDate)}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Created At</dt>
                  <dd className="text-right text-xs text-slate-700 dark:text-slate-300">
                    {formatDateTime(project.createdAt)}
                  </dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2.5">
                  <dt className="text-slate-500 dark:text-slate-400">Updated At</dt>
                  <dd className="text-right text-xs text-slate-700 dark:text-slate-300">
                    {formatDateTime(project.updatedAt)}
                  </dd>
                </div>
              </dl>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
