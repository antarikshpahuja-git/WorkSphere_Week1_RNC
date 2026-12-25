import TaskCard from './TaskCard';

const COLUMN_ACCENT = {
  TODO: { dot: 'bg-slate-400', count: 'bg-slate-200/80 text-slate-700' },
  IN_PROGRESS: { dot: 'bg-amber-500', count: 'bg-amber-100 text-amber-800' },
  DONE: { dot: 'bg-emerald-500', count: 'bg-emerald-100 text-emerald-800' },
};

export default function KanbanColumn({
  title,
  status,
  tasks = [],
  canManage = false,
  busyTaskId = null,
  onStatusChange,
  onViewDetails,
  onEdit,
  onDelete,
}) {
  const accent = COLUMN_ACCENT[status] || COLUMN_ACCENT.TODO;

  return (
    <section
      className="flex flex-col rounded-2xl border border-slate-200 bg-slate-100/75 p-3.5"
      aria-label={`${title} column`}
    >
      <header className="mb-3 flex items-center justify-between px-1">
        <div className="flex items-center gap-2">
          <span className={`h-2.5 w-2.5 rounded-full ${accent.dot}`} aria-hidden="true" />
          <h2 className="text-sm font-semibold tracking-tight text-slate-800">{title}</h2>
        </div>
        <span className={`rounded-full px-2 py-0.5 text-xs font-semibold ${accent.count}`}>
          {tasks.length}
        </span>
      </header>

      <div className="flex flex-1 flex-col gap-3">
        {tasks.length === 0 ? (
          <div className="flex flex-1 items-center justify-center rounded-xl border border-dashed border-slate-300 bg-white/50 px-4 py-10 text-center text-xs text-slate-500">
            No tasks match the current filter.
          </div>
        ) : (
          tasks.map((task) => (
            <TaskCard
              key={task.id}
              task={task}
              canManage={canManage}
              isBusy={busyTaskId === task.id}
              onStatusChange={onStatusChange}
              onViewDetails={onViewDetails}
              onEdit={onEdit}
              onDelete={onDelete}
            />
          ))
        )}
      </div>
    </section>
  );
}
