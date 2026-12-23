const VARIANT_STYLES = {
  // Task priorities
  HIGH: 'bg-rose-50 text-rose-700 ring-rose-200/80',
  MEDIUM: 'bg-amber-50 text-amber-700 ring-amber-200/80',
  LOW: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',

  // Task statuses
  TODO: 'bg-slate-100 text-slate-700 ring-slate-200',
  IN_PROGRESS: 'bg-amber-50 text-amber-700 ring-amber-200/80',
  DONE: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',

  // Project statuses
  ACTIVE: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',
  AT_RISK: 'bg-rose-50 text-rose-700 ring-rose-200/80',
  COMPLETED: 'bg-indigo-50 text-indigo-700 ring-indigo-200/80',
  PLANNING: 'bg-sky-50 text-sky-700 ring-sky-200/80',

  // User roles
  ADMIN: 'bg-indigo-50 text-indigo-700 ring-indigo-200/80',
  MANAGER: 'bg-violet-50 text-violet-700 ring-violet-200/80',
  EMPLOYEE: 'bg-slate-100 text-slate-700 ring-slate-200',

  // User & workload statuses
  Active: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',
  Inactive: 'bg-slate-100 text-slate-600 ring-slate-200',
  Normal: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',
  Moderate: 'bg-amber-50 text-amber-700 ring-amber-200/80',
  High: 'bg-rose-50 text-rose-700 ring-rose-200/80',

  // Generic accents
  neutral: 'bg-slate-100 text-slate-700 ring-slate-200',
  indigo: 'bg-indigo-50 text-indigo-700 ring-indigo-200/80',
};

const LABELS = {
  TODO: 'To Do',
  IN_PROGRESS: 'In Progress',
  DONE: 'Done',
  AT_RISK: 'At Risk',
  ACTIVE: 'Active',
  COMPLETED: 'Completed',
  PLANNING: 'Planning',
  HIGH: 'High',
  MEDIUM: 'Medium',
  LOW: 'Low',
  ADMIN: 'Admin',
  MANAGER: 'Manager',
  EMPLOYEE: 'Employee',
};

export default function Badge({ value, label, dot = false, className = '' }) {
  const style = VARIANT_STYLES[value] || VARIANT_STYLES.neutral;
  const display = label || LABELS[value] || value;

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset whitespace-nowrap ${style} ${className}`}
    >
      {dot && <span className="h-1.5 w-1.5 rounded-full bg-current" aria-hidden="true" />}
      {display}
    </span>
  );
}
