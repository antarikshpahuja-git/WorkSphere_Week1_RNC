import Avatar from './Avatar';

export default function ActivityFeed({
  title = 'Recent Activity',
  items = [],
  emptyMessage = 'No recent activity available.',
  emptyHint = '',
}) {
  return (
    <section className="rounded-xl border border-slate-200 bg-white shadow-xs dark:border-slate-800 dark:bg-slate-900">
      <div className="border-b border-slate-100 px-5 py-4 dark:border-slate-800">
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">{title}</h2>
      </div>
      {items.length === 0 ? (
        <div className="px-5 py-8 text-center">
          <p className="text-sm font-medium text-slate-600 dark:text-slate-300">{emptyMessage}</p>
          {emptyHint && <p className="mt-1 text-xs text-slate-400 dark:text-slate-500">{emptyHint}</p>}
        </div>
      ) : (
        <ul className="divide-y divide-slate-100 dark:divide-slate-800">
          {items.map((item) => (
            <li key={item.id} className="flex items-start gap-3 px-5 py-3.5">
              <Avatar
                src={item.avatarUrl}
                preset={item.avatarPreset}
                initials={item.initials}
                alt={`${item.actor || 'User'} avatar`}
                size="md"
                fallbackClassName={item.avatarColor || 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300'}
                className="mt-0.5"
              />
              <div className="min-w-0 flex-1">
                <p className="text-sm leading-snug text-slate-700 dark:text-slate-300">
                  <span className="font-semibold text-slate-900 dark:text-slate-100">{item.actor}</span>{' '}
                  {item.action}{' '}
                  <span className="font-medium text-indigo-700 dark:text-indigo-400">{item.target}</span>
                </p>
                <p className="mt-1 text-xs text-slate-400 dark:text-slate-500">{item.time}</p>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
