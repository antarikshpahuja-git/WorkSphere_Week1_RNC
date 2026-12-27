import { Layers, Calendar } from 'lucide-react';
import Badge from './Badge';
import ProgressBar from './ProgressBar';

function formatShortDate(isoDate) {
  if (!isoDate) return 'TBD';
  const date = new Date(`${isoDate}T00:00:00`);
  if (Number.isNaN(date.getTime())) return isoDate;
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

export default function ProjectCard({ project, onViewDetails = null }) {
  const barTone =
    project.status === 'COMPLETED'
      ? 'emerald'
      : project.status === 'AT_RISK'
        ? 'rose'
        : project.status === 'PLANNING'
          ? 'amber'
          : 'indigo';

  const teamName = project.teamName || 'Unassigned Team';
  const managerName = project.managerName || 'Unassigned';

  return (
    <article className="flex h-full flex-col rounded-xl border border-slate-200 bg-white p-5 shadow-xs transition-colors hover:border-indigo-200 dark:border-slate-800 dark:bg-slate-900 dark:hover:border-indigo-500/40">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 className="text-[15px] font-semibold leading-snug text-slate-900 dark:text-slate-100">{project.name}</h3>
          <p className="mt-0.5 text-xs font-medium text-slate-500 dark:text-slate-400">
            {teamName} · Lead: {managerName}
          </p>
        </div>
        <Badge value={project.status} dot />
      </div>

      {project.description && (
        <p className="mt-3 line-clamp-2 text-sm leading-relaxed text-slate-600 dark:text-slate-400">
          {project.description}
        </p>
      )}

      <div className="mt-auto pt-4">
        <div className="mb-1.5 flex items-center justify-between text-xs">
          <span className="font-medium text-slate-500 dark:text-slate-400">Progress</span>
          <span className="font-semibold text-slate-900 dark:text-slate-100">{project.progress}%</span>
        </div>
        <ProgressBar value={project.progress} tone={barTone} label={`${project.name} progress`} />

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3 text-xs text-slate-500 dark:border-slate-800 dark:text-slate-400">
          <span className="inline-flex items-center gap-1.5">
            <Layers className="h-3.5 w-3.5 text-slate-400 dark:text-slate-500" aria-hidden="true" />
            {teamName}
          </span>
          <span className="inline-flex items-center gap-1.5">
            <Calendar className="h-3.5 w-3.5 text-slate-400 dark:text-slate-500" aria-hidden="true" />
            End {formatShortDate(project.endDate)}
          </span>
        </div>

        {onViewDetails && (
          <div className="mt-3 flex justify-end">
            <button
              type="button"
              onClick={() => onViewDetails(project.id)}
              className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300"
            >
              View details →
            </button>
          </div>
        )}
      </div>
    </article>
  );
}
