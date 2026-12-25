/**
 * Maps backend UserProfileResponse objects to UI display fields.
 * Derived fields (initials, roleLabel, avatarColor, dashboardPath) are strictly
 * for presentation and navigation UX; backend authorization remains authoritative.
 */

const ROLE_UI_META = {
  ADMIN: {
    roleLabel: 'Admin',
    dashboardPath: '/dashboard/admin',
    avatarColor: 'bg-indigo-600 text-white',
  },
  MANAGER: {
    roleLabel: 'Manager',
    dashboardPath: '/dashboard/manager',
    avatarColor: 'bg-violet-600 text-white',
  },
  EMPLOYEE: {
    roleLabel: 'Employee',
    dashboardPath: '/dashboard/employee',
    avatarColor: 'bg-emerald-600 text-white',
  },
};

export function getDashboardPathForRole(role) {
  return ROLE_UI_META[role]?.dashboardPath || '/unauthorized';
}

export function getRoleLabel(role) {
  return ROLE_UI_META[role]?.roleLabel || 'User';
}

export function getAvatarColorForRole(role) {
  return ROLE_UI_META[role]?.avatarColor || 'bg-slate-600 text-white';
}

export function getInitials(fullName, email) {
  const name = typeof fullName === 'string' ? fullName.trim() : '';
  if (name) {
    const parts = name.split(/\s+/).filter(Boolean);
    if (parts.length >= 2) {
      return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
    }
    return parts[0].slice(0, 2).toUpperCase();
  }

  const mail = typeof email === 'string' ? email.trim() : '';
  if (mail) {
    return mail.slice(0, 2).toUpperCase();
  }

  return 'WS';
}

export function mapUserProfile(backendUser) {
  if (!backendUser || typeof backendUser !== 'object' || !backendUser.role) {
    return null;
  }

  const role = String(backendUser.role).toUpperCase();
  if (!ROLE_UI_META[role]) {
    return null;
  }

  return {
    // Backend-backed identity fields
    id: backendUser.id ?? null,
    fullName: backendUser.fullName || '',
    email: backendUser.email || '',
    role,
    jobTitle: backendUser.jobTitle || '',
    // Derived UI-only presentation fields
    roleLabel: getRoleLabel(role),
    initials: getInitials(backendUser.fullName, backendUser.email),
    avatarColor: getAvatarColorForRole(role),
    dashboardPath: getDashboardPathForRole(role),
  };
}
