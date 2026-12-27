import { fetchAvatarBlobApi } from '../services/api';
import { createAvatarCache } from './avatarUtils';

const avatarCache = createAvatarCache({
  fetchBlob: fetchAvatarBlobApi,
  createObjectUrl: (blob) => URL.createObjectURL(blob),
  revokeObjectUrl: (objectUrl) => URL.revokeObjectURL(objectUrl),
});

export function acquireAvatarUrl(avatarUrl) {
  return avatarCache.acquire(avatarUrl);
}

export function releaseAvatarUrl(avatarUrl) {
  avatarCache.release(avatarUrl);
}

export function invalidateAvatarUrl(avatarUrl) {
  avatarCache.invalidate(avatarUrl);
}

export function clearAvatarCache() {
  avatarCache.clear();
}
