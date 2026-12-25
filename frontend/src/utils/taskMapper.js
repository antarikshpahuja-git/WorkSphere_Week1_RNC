const AVATAR_PALETTE = [
  'bg-indigo-100 text-indigo-700',
  'bg-emerald-100 text-emerald-700',
  'bg-amber-100 text-amber-700',
  'bg-violet-100 text-violet-700',
  'bg-sky-100 text-sky-700',
  'bg-rose-100 text-rose-700',
  'bg-teal-100 text-teal-700',
];

function getInitials(name) {
  if (!name || typeof name !== 'string') return '—';
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return '—';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function getAvatarColor(name, assignedToId) {
  if (!assignedToId && !name) {
    return 'bg-slate-100 text-slate-500';
  }
  const seed = String(assignedToId ?? name);
  const hash = Array.from(seed).reduce((sum, ch) => sum + ch.charCodeAt(0), 0);
  return AVATAR_PALETTE[hash % AVATAR_PALETTE.length];
}

/**
 * Normalizes a TaskResponse from /api/tasks while preserving every backend field.
 * Adds UI-only presentation properties (assigneeLabel, assigneeInitials, avatarColor).
 */
export function normalizeTask(task) {
  const isAssigned = task.assignedToId !== null && task.assignedToId !== undefined;
  const assignedTo = isAssigned ? task.assignedTo || null : null;
  const assigneeLabel = isAssigned ? assignedTo || `User #${task.assignedToId}` : 'Unassigned';

  return {
    // Backend TaskResponse fields
    id: task.id,
    title: task.title || '',
    description: task.description ?? '',
    assignedTo,
    assignedToId: isAssigned ? task.assignedToId : null,
    project: task.project || '',
    projectId: task.projectId ?? null,
    teamId: task.teamId ?? null,
    createdById: task.createdById ?? null,
    createdByName: task.createdByName ?? null,
    priority: task.priority || 'MEDIUM',
    status: task.status || 'TODO',
    dueDate: task.dueDate || '',
    createdAt: task.createdAt ?? null,
    updatedAt: task.updatedAt ?? null,
    // UI-only presentation helpers
    assigneeLabel,
    assigneeInitials: isAssigned ? getInitials(assignedTo || assigneeLabel) : '—',
    avatarColor: getAvatarColor(assignedTo, task.assignedToId),
  };
}
