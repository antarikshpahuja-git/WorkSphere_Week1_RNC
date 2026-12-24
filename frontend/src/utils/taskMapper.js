const AVATAR_BY_NAME = {
  'Rohan Kapoor': 'bg-indigo-100 text-indigo-700',
  'Priya Sharma': 'bg-violet-100 text-violet-700',
  'Vikram Nair': 'bg-sky-100 text-sky-700',
  'Aarav Mehta': 'bg-emerald-100 text-emerald-700',
  'Meera Rao': 'bg-amber-100 text-amber-700',
  'Kabir Das': 'bg-rose-100 text-rose-700',
  'Ananya Iyer': 'bg-teal-100 text-teal-700',
  'Dev Patel': 'bg-slate-200 text-slate-700',
};

const FALLBACK_COLORS = [
  'bg-indigo-100 text-indigo-700',
  'bg-emerald-100 text-emerald-700',
  'bg-amber-100 text-amber-700',
  'bg-violet-100 text-violet-700',
  'bg-sky-100 text-sky-700',
  'bg-rose-100 text-rose-700',
];

function getInitials(name = '') {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'WS';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function getAvatarColor(name = '') {
  if (AVATAR_BY_NAME[name]) return AVATAR_BY_NAME[name];
  const hash = Array.from(name).reduce((sum, ch) => sum + ch.charCodeAt(0), 0);
  return FALLBACK_COLORS[hash % FALLBACK_COLORS.length];
}

/**
 * Normalizes a task returned by GET/POST /api/tasks into the shape expected by TaskCard.
 */
export function normalizeTask(task) {
  const assignedTo = task.assignedTo || 'Unassigned';
  return {
    id: task.id,
    title: task.title,
    description: task.description || '',
    assignedTo,
    assigneeInitials: task.assigneeInitials || getInitials(assignedTo),
    avatarColor: task.avatarColor || getAvatarColor(assignedTo),
    project: task.project || 'General Workspace',
    priority: task.priority || 'MEDIUM',
    status: task.status || 'TODO',
    dueDate: task.dueDate || '',
  };
}
