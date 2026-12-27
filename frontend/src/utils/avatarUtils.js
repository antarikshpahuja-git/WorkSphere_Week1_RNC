/**
 * Shared, framework-agnostic avatar helpers:
 * - Initials derivation (single source of truth for userMapper & taskMapper).
 * - Client-side JPEG/PNG & 2 MB upload validation.
 * - Safe relative API path normalization for authenticated avatar retrieval.
 * - Reference-counted, single-flight object-URL cache with safe cleanup.
 */

export const MAX_AVATAR_BYTES = 2 * 1024 * 1024; // 2 MB
export const ALLOWED_AVATAR_MIME_TYPES = ['image/jpeg', 'image/png'];
export const ALLOWED_AVATAR_EXTENSIONS = ['.jpg', '.jpeg', '.png'];

export const AVATAR_PRESETS = [
  { id: 'GIRL_1', label: 'Girl 1', description: 'Short brown hair, indigo sweater' },
  { id: 'GIRL_2', label: 'Girl 2', description: 'Ponytail, emerald blazer' },
  { id: 'BOY_1', label: 'Boy 1', description: 'Short hair, sky-blue shirt' },
  { id: 'BOY_2', label: 'Boy 2', description: 'Navy turban, slate cardigan' },
  { id: 'BOY_3', label: 'Boy 3', description: 'Curly hair, coral sweater' },
  { id: 'BOY_4', label: 'Boy 4', description: 'Glasses, violet sweater' },
];

const AVATAR_PRESET_ID_SET = new Set(AVATAR_PRESETS.map((item) => item.id));

export function isValidAvatarPreset(preset) {
  return typeof preset === 'string' && AVATAR_PRESET_ID_SET.has(preset);
}

/**
 * Resolves which avatar visual should be rendered according to priority:
 * 1. Local unsaved preview URL (inside upload modal)
 * 2. Uploaded personal photo (authenticated Blob object URL)
 * 3. Selected built-in avatar preset
 * 4. Initials fallback
 */
export function resolveAvatarDisplay({
  previewUrl = null,
  uploadedUrl = null,
  uploadedFailed = false,
  presetUrl = null,
  presetFailed = false,
} = {}) {
  if (previewUrl) {
    return { kind: 'preview', src: previewUrl };
  }
  if (uploadedUrl && !uploadedFailed) {
    return { kind: 'uploaded', src: uploadedUrl };
  }
  if (presetUrl && !presetFailed) {
    return { kind: 'preset', src: presetUrl };
  }
  return { kind: 'initials', src: null };
}

const AVATAR_PATH_PREFIX = '/api/profile/avatar/';

export function getInitials(fullName, email, fallback = 'WS') {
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

  return fallback;
}

export function validateAvatarFile(file) {
  if (!file) {
    return { valid: false, error: 'Please select a JPEG or PNG image.' };
  }

  const size = Number(file.size ?? 0);
  if (size <= 0) {
    return { valid: false, error: 'Selected file is empty. Please choose a valid image.' };
  }
  if (size > MAX_AVATAR_BYTES) {
    return { valid: false, error: 'Avatar image must be 2 MB or smaller.' };
  }

  const mimeType = typeof file.type === 'string' ? file.type.trim().toLowerCase() : '';
  const name = typeof file.name === 'string' ? file.name.trim().toLowerCase() : '';
  const hasAllowedExt = ALLOWED_AVATAR_EXTENSIONS.some((ext) => name.endsWith(ext));

  if (mimeType) {
    if (!ALLOWED_AVATAR_MIME_TYPES.includes(mimeType)) {
      return { valid: false, error: 'Only JPEG and PNG avatar images are supported.' };
    }
  } else if (!hasAllowedExt) {
    return { valid: false, error: 'Only JPEG and PNG avatar images are supported.' };
  }

  return { valid: true, error: '' };
}

/**
 * Validates that an avatar URL is a same-origin authenticated WorkSphere avatar endpoint
 * and converts it to a path relative to the Axios baseURL (which already ends with /api).
 */
export function normalizeAvatarApiPath(avatarUrl) {
  if (typeof avatarUrl !== 'string') return null;
  const trimmed = avatarUrl.trim();
  if (!trimmed.startsWith(AVATAR_PATH_PREFIX)) {
    return null;
  }
  // Reject protocol-relative or traversal tricks
  if (trimmed.includes('..') || trimmed.includes('\\')) {
    return null;
  }
  return trimmed.slice('/api'.length);
}

/**
 * Creates a reference-counted, single-flight object-URL cache for authenticated avatar blobs.
 * - Deduplicates concurrent fetches for the same avatar URL.
 * - Revokes object URLs automatically when the last consumer releases an unused URL
 *   or when clear() runs on logout/auth failure.
 */
export function createAvatarCache({
  fetchBlob,
  createObjectUrl,
  revokeObjectUrl,
}) {
  const entries = new Map(); // url -> { objectUrl, refCount }
  const inflight = new Map(); // url -> { refCount, promise, cancelled }
  const failed = new Set(); // urls known to have failed (404/403/etc.)

  function revokeSafely(objectUrl) {
    if (objectUrl && typeof revokeObjectUrl === 'function') {
      try {
        revokeObjectUrl(objectUrl);
      } catch {
        // Ignore double-revoke errors
      }
    }
  }

  function acquire(avatarUrl) {
    const normalized = normalizeAvatarApiPath(avatarUrl);
    if (!normalized || failed.has(avatarUrl)) {
      return Promise.resolve(null);
    }

    const existing = entries.get(avatarUrl);
    if (existing) {
      existing.refCount += 1;
      return Promise.resolve(existing.objectUrl);
    }

    if (inflight.has(avatarUrl)) {
      const pending = inflight.get(avatarUrl);
      pending.refCount += 1;
      pending.cancelled = false;
      return pending.promise;
    }

    const state = { refCount: 1, promise: null, cancelled: false };
    state.promise = Promise.resolve()
      .then(() => fetchBlob(avatarUrl))
      .then((blob) => {
        if (inflight.get(avatarUrl) !== state) {
          return null;
        }
        if (state.cancelled || state.refCount <= 0) {
          inflight.delete(avatarUrl);
          return null;
        }
        if (!blob) {
          inflight.delete(avatarUrl);
          failed.add(avatarUrl);
          return null;
        }
        const objectUrl = createObjectUrl(blob);
        if (inflight.get(avatarUrl) !== state || state.cancelled || state.refCount <= 0) {
          if (inflight.get(avatarUrl) === state) {
            inflight.delete(avatarUrl);
          }
          revokeSafely(objectUrl);
          return null;
        }
        inflight.delete(avatarUrl);
        entries.set(avatarUrl, { objectUrl, refCount: state.refCount });
        return objectUrl;
      })
      .catch(() => {
        if (inflight.get(avatarUrl) !== state) {
          return null;
        }
        inflight.delete(avatarUrl);
        if (!state.cancelled && state.refCount > 0) {
          failed.add(avatarUrl);
        }
        return null;
      });

    inflight.set(avatarUrl, state);
    return state.promise;
  }

  function release(avatarUrl) {
    if (!avatarUrl) return;

    const existing = entries.get(avatarUrl);
    if (existing) {
      existing.refCount -= 1;
      if (existing.refCount <= 0) {
        entries.delete(avatarUrl);
        revokeSafely(existing.objectUrl);
      }
      return;
    }

    const pending = inflight.get(avatarUrl);
    if (pending) {
      pending.refCount -= 1;
      if (pending.refCount <= 0) {
        pending.cancelled = true;
      }
    }
  }

  function invalidate(avatarUrl) {
    if (!avatarUrl) return;
    failed.delete(avatarUrl);
    const pending = inflight.get(avatarUrl);
    if (pending) {
      pending.cancelled = true;
      inflight.delete(avatarUrl);
    }
    const existing = entries.get(avatarUrl);
    if (existing) {
      entries.delete(avatarUrl);
      revokeSafely(existing.objectUrl);
    }
  }

  function clear() {
    failed.clear();
    for (const pending of inflight.values()) {
      pending.cancelled = true;
    }
    inflight.clear();
    for (const entry of entries.values()) {
      revokeSafely(entry.objectUrl);
    }
    entries.clear();
  }

  function getStats() {
    return {
      cachedCount: entries.size,
      inflightCount: inflight.size,
      failedCount: failed.size,
    };
  }

  return {
    acquire,
    release,
    invalidate,
    clear,
    getStats,
  };
}
