export default function ActivityFeed({
  title = 'Recent Activity',
  items = [],
  emptyMessage = 'No recent activity available.',
  emptyHint = '',
}) {
  return (
    <section className="rounded-xl border border-slate-200 bg-white shadow-xs">
      <div className="border-b border-slate-100 px-5 py-4">
        <h2 className="text-base font-semibold text-slate-900">{title}</h2>
      </div>
      {items.length === 0 ? (
        <div className="px-5 py-8 text-center">
          <p className="text-sm font-medium text-slate-600">{emptyMessage}</p>
          {emptyHint && <p className="mt-1 text-xs text-slate-400">{emptyHint}</p>}
        </div>
      ) : (
        <ul className="divide-y divide-slate-100">
          {items.map((item) => (
            <li key={item.id} className="flex items-start gap-3 px-5 py-3.5">
              <span
                className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-xs font-bold ${
                  item.avatarColor || 'bg-slate-100 text-slate-700'
                }`}
              >
                {item.initials}
              </span>
              <div className="min-w-0 flex-1">
                <p className="text-sm leading-snug text-slate-700">
                  <span className="font-semibold text-slate-900">{item.actor}</span>{' '}
                  {item.action}{' '}
                  <span className="font-medium text-indigo-700">{item.target}</span>
                </p>
                <p className="mt-1 text-xs text-slate-400">{item.time}</p>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
