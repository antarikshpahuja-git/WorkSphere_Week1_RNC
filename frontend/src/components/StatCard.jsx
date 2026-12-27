const TONE_CLASSES = {
  indigo: 'bg-indigo-50 text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-400',
  emerald: 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400',
  amber: 'bg-amber-50 text-amber-600 dark:bg-amber-500/15 dark:text-amber-400',
  rose: 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400',
  sky: 'bg-sky-50 text-sky-600 dark:bg-sky-500/15 dark:text-sky-400',
  violet: 'bg-violet-50 text-violet-600 dark:bg-violet-500/15 dark:text-violet-400',
};

export default function StatCard({
  label,
  value,
  hint,
  hintTone = 'neutral',
  icon: Icon,
  tone = 'indigo',
}) {
  const iconStyle = TONE_CLASSES[tone] || TONE_CLASSES.indigo;
  const hintColor =
    hintTone === 'positive'
      ? 'text-emerald-600 dark:text-emerald-400'
      : hintTone === 'warning'
        ? 'text-amber-600 dark:text-amber-400'
        : hintTone === 'danger'
          ? 'text-rose-600 dark:text-rose-400'
          : 'text-slate-500 dark:text-slate-400';

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs transition-colors hover:border-slate-300 dark:border-slate-800 dark:bg-slate-900 dark:hover:border-slate-700">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-sm font-medium text-slate-500 dark:text-slate-400">{label}</p>
          <p className="mt-2 text-[28px] leading-none font-bold tracking-tight text-slate-900 dark:text-slate-100">
            {value}
          </p>
        </div>
        {Icon && (
          <div className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${iconStyle}`}>
            <Icon className="h-5 w-5" aria-hidden="true" />
          </div>
        )}
      </div>
      {hint && <p className={`mt-3 text-xs font-medium ${hintColor}`}>{hint}</p>}
    </div>
  );
}
