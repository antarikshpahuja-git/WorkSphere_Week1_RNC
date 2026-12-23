import { Users, Calendar } from 'lucide-react';
import Badge from './Badge';
import ProgressBar from './ProgressBar';

function formatShortDate(isoDate) {
  if (!isoDate) return 'TBD';
  const date = new Date(`${isoDate}T00:00:00`);
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

export default function ProjectCard({ project, roleLabel = null }) {
  const barTone =
    project.status === 'COMPLETED'
      ? 'emerald'
      : project.status === 'AT_RISK'
        ? 'rose'
        : project.status === 'PLANNING'
          ? 'amber'
          : 'indigo';

  return (
    <article className="flex h-full flex-col rounded-xl border border-slate-200 bg-white p-5 shadow-xs transition-colors hover:border-indigo-200">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 className="text-[15px] font-semibold leading-snug text-slate-900">{project.name}</h3>
          <p className="mt-0.5 text-xs font-medium text-slate-500">
            {roleLabel ? `Role: ${roleLabel}` : `${project.team} · Lead: ${project.manager}`}
          </p>
        </div>
        <Badge value={project.status} dot />
      </div>

      {project.description && (
        <p className="mt-3 line-clamp-2 text-sm leading-relaxed text-slate-600">
          {project.description}
        </p>
      )}

      <div className="mt-auto pt-4">
        <div className="mb-1.5 flex items-center justify-between text-xs">
          <span className="font-medium text-slate-500">Progress</span>
          <span className="font-semibold text-slate-900">{project.progress}%</span>
        </div>
        <ProgressBar value={project.progress} tone={barTone} label={`${project.name} progress`} />

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3 text-xs text-slate-500">
          <span className="inline-flex items-center gap-1.5">
            <Users className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
            {project.members} members
          </span>
          <span className="inline-flex items-center gap-1.5">
            <Calendar className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
            Due {formatShortDate(project.dueDate)}
          </span>
        </div>
      </div>
    </article>
  );
}
