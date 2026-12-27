export default function Logo({ variant = 'light', size = 'md', subtitle = null }) {
  const iconSize = size === 'lg' ? 'h-10 w-10 text-lg' : 'h-8 w-8 text-base';
  const titleColor = variant === 'dark' ? 'text-white' : 'text-slate-900 dark:text-slate-100';
  const subColor = variant === 'dark' ? 'text-indigo-200' : 'text-slate-500 dark:text-slate-400';
  const boxStyle =
    variant === 'dark'
      ? 'bg-white/15 text-white ring-1 ring-white/25'
      : 'bg-indigo-600 text-white shadow-sm';

  return (
    <div className="flex items-center gap-2.5 select-none">
      <div
        className={`flex shrink-0 items-center justify-center rounded-lg font-bold tracking-tight ${iconSize} ${boxStyle}`}
        aria-hidden="true"
      >
        <svg viewBox="0 0 24 24" className="h-5 w-5" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
          <path d="M4 6l3.5 12L12 8.5 16.5 18 20 6" />
        </svg>
      </div>
      <div className="min-w-0 leading-tight">
        <span className={`block font-bold tracking-tight ${size === 'lg' ? 'text-xl' : 'text-lg'} ${titleColor}`}>
          WorkSphere
        </span>
        {subtitle && (
          <span className={`block truncate text-[11px] font-medium ${subColor}`}>
            {subtitle}
          </span>
        )}
      </div>
    </div>
  );
}
