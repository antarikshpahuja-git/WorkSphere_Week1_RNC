import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AVATAR_PRESETS,
  MAX_AVATAR_BYTES,
  createAvatarCache,
  getInitials,
  isValidAvatarPreset,
  normalizeAvatarApiPath,
  resolveAvatarDisplay,
  validateAvatarFile,
} from './avatarUtils.js';
import { mapUserProfile } from './userMapper.js';
import { normalizeTask } from './taskMapper.js';

test('getInitials handles full names, single names, emails, and fallbacks', () => {
  assert.equal(getInitials('Jane Doe', 'jane@worksphere.local'), 'JD');
  assert.equal(getInitials('Priya', 'priya@worksphere.local'), 'PR');
  assert.equal(getInitials('', 'admin@worksphere.local'), 'AD');
  assert.equal(getInitials('', ''), 'WS');
  assert.equal(getInitials('', '', '—'), '—');
});

test('validateAvatarFile accepts JPEG and PNG up to 2 MB and rejects invalid types/sizes', () => {
  assert.deepEqual(
    validateAvatarFile({ name: 'avatar.jpg', type: 'image/jpeg', size: 1024 }),
    { valid: true, error: '' }
  );
  assert.deepEqual(
    validateAvatarFile({ name: 'avatar.png', type: 'image/png', size: MAX_AVATAR_BYTES }),
    { valid: true, error: '' }
  );
  assert.deepEqual(
    validateAvatarFile({ name: 'avatar.jpeg', type: '', size: 2048 }),
    { valid: true, error: '' }
  );

  // Missing or empty
  assert.equal(validateAvatarFile(null).valid, false);
  assert.match(validateAvatarFile({ name: 'a.png', type: 'image/png', size: 0 }).error, /empty/i);

  // Oversized (> 2 MB)
  const tooLarge = validateAvatarFile({
    name: 'huge.jpg',
    type: 'image/jpeg',
    size: MAX_AVATAR_BYTES + 1,
  });
  assert.equal(tooLarge.valid, false);
  assert.match(tooLarge.error, /2 MB/i);

  // Unsupported formats (SVG, GIF, PDF, spoofed extension)
  assert.equal(
    validateAvatarFile({ name: 'xss.svg', type: 'image/svg+xml', size: 512 }).valid,
    false
  );
  assert.equal(
    validateAvatarFile({ name: 'anim.gif', type: 'image/gif', size: 512 }).valid,
    false
  );
  assert.equal(
    validateAvatarFile({ name: 'doc.pdf', type: 'application/pdf', size: 512 }).valid,
    false
  );
  assert.equal(
    validateAvatarFile({ name: 'fake.png', type: 'text/plain', size: 512 }).valid,
    false
  );
  assert.equal(
    validateAvatarFile({ name: 'xss.svg', type: '', size: 512 }).valid,
    false
  );
});

test('normalizeAvatarApiPath accepts only relative WorkSphere avatar paths', () => {
  assert.equal(
    normalizeAvatarApiPath('/api/profile/avatar/42?v=abc-123'),
    '/profile/avatar/42?v=abc-123'
  );
  assert.equal(normalizeAvatarApiPath('https://evil.example/api/profile/avatar/1'), null);
  assert.equal(normalizeAvatarApiPath('//evil.example/api/profile/avatar/1'), null);
  assert.equal(normalizeAvatarApiPath('/api/profile/avatar/../admin/users'), null);
  assert.equal(normalizeAvatarApiPath('/api/tasks'), null);
  assert.equal(normalizeAvatarApiPath(null), null);
});

test('createAvatarCache deduplicates authenticated fetches and revokes object URLs on release/clear', async () => {
  const fetched = [];
  const created = [];
  const revoked = [];
  let seq = 0;

  const cache = createAvatarCache({
    fetchBlob: async (url) => {
      fetched.push(url);
      return { size: 10, type: 'image/png' };
    },
    createObjectUrl: () => {
      seq += 1;
      const url = `blob:mock/${seq}`;
      created.push(url);
      return url;
    },
    revokeObjectUrl: (url) => {
      revoked.push(url);
    },
  });

  const avatarUrl = '/api/profile/avatar/7?v=11111111';

  // Two components acquire simultaneously -> only one fetch & one object URL
  const [u1, u2] = await Promise.all([cache.acquire(avatarUrl), cache.acquire(avatarUrl)]);
  assert.equal(u1, 'blob:mock/1');
  assert.equal(u2, 'blob:mock/1');
  assert.equal(fetched.length, 1);
  assert.equal(created.length, 1);

  // Releasing first consumer keeps URL alive for second consumer
  cache.release(avatarUrl);
  assert.equal(revoked.length, 0);
  assert.equal(cache.getStats().cachedCount, 1);

  // Releasing last consumer revokes object URL cleanly
  cache.release(avatarUrl);
  assert.deepEqual(revoked, ['blob:mock/1']);
  assert.equal(cache.getStats().cachedCount, 0);

  // Logout clear() revokes all remaining cached URLs
  const secondUrl = '/api/profile/avatar/8?v=22222222';
  const u3 = await cache.acquire(secondUrl);
  assert.equal(u3, 'blob:mock/2');
  cache.clear();
  assert.deepEqual(revoked, ['blob:mock/1', 'blob:mock/2']);
  assert.equal(cache.getStats().cachedCount, 0);
});

test('createAvatarCache caches failures without retry loops and supports invalidation', async () => {
  let calls = 0;
  const revoked = [];
  const cache = createAvatarCache({
    fetchBlob: async () => {
      calls += 1;
      if (calls === 1) {
        throw new Error('404');
      }
      return { size: 12, type: 'image/jpeg' };
    },
    createObjectUrl: () => 'blob:mock/recovered',
    revokeObjectUrl: (u) => revoked.push(u),
  });

  const url = '/api/profile/avatar/9?v=33333333';
  assert.equal(await cache.acquire(url), null);
  assert.equal(calls, 1);
  // Cached failure does not spam the API
  assert.equal(await cache.acquire(url), null);
  assert.equal(calls, 1);

  // Explicit invalidation allows fetching again
  cache.invalidate(url);
  assert.equal(await cache.acquire(url), 'blob:mock/recovered');
  assert.equal(calls, 2);

  cache.invalidate(url);
  assert.deepEqual(revoked, ['blob:mock/recovered']);
});

test('createAvatarCache handles StrictMode acquire-release-acquire on in-flight requests', async () => {
  let fetchCalls = 0;
  let resolveFetch;
  const revoked = [];
  let seq = 0;

  const cache = createAvatarCache({
    fetchBlob: () => {
      fetchCalls += 1;
      return new Promise((resolve) => {
        resolveFetch = resolve;
      });
    },
    createObjectUrl: () => {
      seq += 1;
      return `blob:strict/${seq}`;
    },
    revokeObjectUrl: (url) => revoked.push(url),
  });

  const avatarUrl = '/api/profile/avatar/12?v=strict-1';

  // Mount #1 acquires, StrictMode fake unmount releases before fetch resolves,
  // Remount #2 acquires the same in-flight promise before fetch resolves.
  const p1 = cache.acquire(avatarUrl);
  cache.release(avatarUrl);
  const p2 = cache.acquire(avatarUrl);
  assert.equal(p1, p2);

  // Allow the microtask that invokes fetchBlob to register resolveFetch
  await Promise.resolve();
  resolveFetch({ size: 24, type: 'image/png' });
  const [url1, url2] = await Promise.all([p1, p2]);
  assert.equal(url1, 'blob:strict/1');
  assert.equal(url2, 'blob:strict/1');
  assert.equal(fetchCalls, 1);
  assert.equal(cache.getStats().cachedCount, 1);
  assert.equal(revoked.length, 0);

  // Releasing final live consumer revokes the object URL cleanly
  cache.release(avatarUrl);
  assert.deepEqual(revoked, ['blob:strict/1']);
  assert.equal(cache.getStats().cachedCount, 0);
});

test('createAvatarCache prevents invalidate and clear from resurrecting stale in-flight requests', async () => {
  const resolvers = [];
  const created = [];
  const revoked = [];

  const cache = createAvatarCache({
    fetchBlob: () =>
      new Promise((resolve) => {
        resolvers.push(resolve);
      }),
    createObjectUrl: () => {
      const url = `blob:stale/${created.length + 1}`;
      created.push(url);
      return url;
    },
    revokeObjectUrl: (url) => revoked.push(url),
  });

  const url = '/api/profile/avatar/15?v=stale-1';

  // 1. invalidate() removes stale in-flight fetch; resolving it must not cache or return a blob URL
  const staleInvalidated = cache.acquire(url);
  cache.invalidate(url);
  const freshAfterInvalidate = cache.acquire(url);
  assert.notEqual(staleInvalidated, freshAfterInvalidate);

  // Wait a tick so both fetchBlob callbacks have been registered
  await Promise.resolve();
  resolvers[0]({ size: 10, type: 'image/jpeg' });
  assert.equal(await staleInvalidated, null);
  assert.equal(cache.getStats().cachedCount, 0);

  resolvers[1]({ size: 10, type: 'image/jpeg' });
  assert.equal(await freshAfterInvalidate, 'blob:stale/1');
  assert.equal(cache.getStats().cachedCount, 1);

  // 2. clear() revokes cached URLs and cancels any in-flight fetch
  const url2 = '/api/profile/avatar/16?v=stale-2';
  const staleCleared = cache.acquire(url2);
  await Promise.resolve();
  cache.clear();
  assert.deepEqual(revoked, ['blob:stale/1']);
  assert.equal(cache.getStats().cachedCount, 0);

  resolvers[2]({ size: 10, type: 'image/png' });
  assert.equal(await staleCleared, null);
  assert.equal(cache.getStats().cachedCount, 0);
  assert.equal(created.length, 1);
});

function createDeferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

test('createAvatarCache invalidate A, start B, resolve A first preserves B inflight and cache entry', async () => {
  const deferreds = [];
  const created = [];
  const revoked = [];

  const cache = createAvatarCache({
    fetchBlob: () => {
      const deferred = createDeferred();
      deferreds.push(deferred);
      return deferred.promise;
    },
    createObjectUrl: () => {
      const url = `blob:inv-resolve/${created.length + 1}`;
      created.push(url);
      return url;
    },
    revokeObjectUrl: (url) => revoked.push(url),
  });

  const url = '/api/profile/avatar/20?v=race-1';
  const reqA = cache.acquire(url);
  await Promise.resolve();
  cache.invalidate(url);
  const reqB = cache.acquire(url);
  await Promise.resolve();

  assert.equal(deferreds.length, 2);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });

  // Resolve stale A first: must return null and must not remove B from inflight
  deferreds[0].resolve({ size: 10, type: 'image/png' });
  assert.equal(await reqA, null);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });
  assert.equal(created.length, 0);
  assert.deepEqual(revoked, []);

  // Resolve active B: succeeds and stays cached until final release
  deferreds[1].resolve({ size: 20, type: 'image/jpeg' });
  assert.equal(await reqB, 'blob:inv-resolve/1');
  assert.deepEqual(cache.getStats(), { cachedCount: 1, inflightCount: 0, failedCount: 0 });
  assert.deepEqual(revoked, []);

  cache.release(url);
  assert.deepEqual(revoked, ['blob:inv-resolve/1']);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 0, failedCount: 0 });
});

test('createAvatarCache invalidate A, start B, reject A does not poison failure cache or delete B', async () => {
  const deferreds = [];
  const created = [];
  const revoked = [];

  const cache = createAvatarCache({
    fetchBlob: () => {
      const deferred = createDeferred();
      deferreds.push(deferred);
      return deferred.promise;
    },
    createObjectUrl: () => {
      const url = `blob:inv-reject/${created.length + 1}`;
      created.push(url);
      return url;
    },
    revokeObjectUrl: (url) => revoked.push(url),
  });

  const url = '/api/profile/avatar/21?v=race-2';
  const reqA = cache.acquire(url);
  await Promise.resolve();
  cache.invalidate(url);
  const reqB = cache.acquire(url);
  await Promise.resolve();

  // Reject stale A: must not mark URL as failed or remove B from inflight
  deferreds[0].reject(new Error('network error from stale A'));
  assert.equal(await reqA, null);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });

  // Active B resolves successfully
  deferreds[1].resolve({ size: 15, type: 'image/png' });
  assert.equal(await reqB, 'blob:inv-reject/1');
  assert.deepEqual(cache.getStats(), { cachedCount: 1, inflightCount: 0, failedCount: 0 });

  cache.release(url);
  assert.deepEqual(revoked, ['blob:inv-reject/1']);

  // Also ensure a stale A resolving to null after invalidate() cannot poison failed
  const reqC = cache.acquire(url);
  await Promise.resolve();
  cache.invalidate(url);
  const reqD = cache.acquire(url);
  await Promise.resolve();

  deferreds[2].resolve(null);
  assert.equal(await reqC, null);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });

  deferreds[3].resolve({ size: 18, type: 'image/png' });
  assert.equal(await reqD, 'blob:inv-reject/2');
  assert.deepEqual(cache.getStats(), { cachedCount: 1, inflightCount: 0, failedCount: 0 });

  cache.release(url);
  assert.deepEqual(revoked, ['blob:inv-reject/1', 'blob:inv-reject/2']);
});

test('createAvatarCache clear A, start B, resolve A first preserves B inflight and cache entry', async () => {
  const deferreds = [];
  const created = [];
  const revoked = [];

  const cache = createAvatarCache({
    fetchBlob: () => {
      const deferred = createDeferred();
      deferreds.push(deferred);
      return deferred.promise;
    },
    createObjectUrl: () => {
      const url = `blob:clear-resolve/${created.length + 1}`;
      created.push(url);
      return url;
    },
    revokeObjectUrl: (url) => revoked.push(url),
  });

  const url = '/api/profile/avatar/22?v=race-3';
  const reqA = cache.acquire(url);
  await Promise.resolve();
  cache.clear();
  const reqB = cache.acquire(url);
  await Promise.resolve();

  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });

  // Resolve stale A first: must not delete B's inflight entry or create an object URL
  deferreds[0].resolve({ size: 10, type: 'image/png' });
  assert.equal(await reqA, null);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });
  assert.equal(created.length, 0);

  // Resolve active B: succeeds and remains cached until final release
  deferreds[1].resolve({ size: 22, type: 'image/jpeg' });
  assert.equal(await reqB, 'blob:clear-resolve/1');
  assert.deepEqual(cache.getStats(), { cachedCount: 1, inflightCount: 0, failedCount: 0 });
  assert.deepEqual(revoked, []);

  cache.release(url);
  assert.deepEqual(revoked, ['blob:clear-resolve/1']);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 0, failedCount: 0 });
});

test('createAvatarCache clear A, start B, reject A does not poison failure cache for B', async () => {
  const deferreds = [];
  const created = [];
  const revoked = [];

  const cache = createAvatarCache({
    fetchBlob: () => {
      const deferred = createDeferred();
      deferreds.push(deferred);
      return deferred.promise;
    },
    createObjectUrl: () => {
      const url = `blob:clear-reject/${created.length + 1}`;
      created.push(url);
      return url;
    },
    revokeObjectUrl: (url) => revoked.push(url),
  });

  const url = '/api/profile/avatar/23?v=race-4';
  const reqA = cache.acquire(url);
  await Promise.resolve();
  cache.clear();
  const reqB = cache.acquire(url);
  await Promise.resolve();

  deferreds[0].reject(new Error('network error from cleared A'));
  assert.equal(await reqA, null);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 1, failedCount: 0 });

  deferreds[1].resolve({ size: 25, type: 'image/png' });
  assert.equal(await reqB, 'blob:clear-reject/1');
  assert.deepEqual(cache.getStats(), { cachedCount: 1, inflightCount: 0, failedCount: 0 });

  // Second consumer hits the cached entry cleanly
  const reqB2 = await cache.acquire(url);
  assert.equal(reqB2, 'blob:clear-reject/1');
  cache.release(url);
  assert.deepEqual(revoked, []);
  cache.release(url);
  assert.deepEqual(revoked, ['blob:clear-reject/1']);
  assert.deepEqual(cache.getStats(), { cachedCount: 0, inflightCount: 0, failedCount: 0 });
});

test('userMapper and taskMapper preserve avatarUrl and themePreference with initials fallback', () => {
  const mappedUser = mapUserProfile({
    id: 42,
    fullName: 'Alex Rivera',
    email: 'alex@worksphere.local',
    role: 'ADMIN',
    jobTitle: 'Lead',
    avatarUrl: '/api/profile/avatar/42?v=aaa',
    themePreference: 'DARK',
  });
  assert.equal(mappedUser.avatarUrl, '/api/profile/avatar/42?v=aaa');
  assert.equal(mappedUser.themePreference, 'DARK');
  assert.equal(mappedUser.initials, 'AR');

  const noAvatarUser = mapUserProfile({
    id: 43,
    fullName: 'Sam Lee',
    email: 'sam@worksphere.local',
    role: 'EMPLOYEE',
  });
  assert.equal(noAvatarUser.avatarUrl, null);
  assert.equal(noAvatarUser.themePreference, 'LIGHT');
  assert.equal(noAvatarUser.initials, 'SL');

  const task = normalizeTask({
    id: 1,
    title: 'Wire avatars',
    project: 'WorkSphere',
    projectId: 10,
    assignedTo: 'Alex Rivera',
    assignedToId: 42,
    assignedToAvatarUrl: '/api/profile/avatar/42?v=aaa',
    createdById: 9,
    createdByName: 'Manager One',
    createdByAvatarUrl: '/api/profile/avatar/9?v=bbb',
    status: 'TODO',
    priority: 'HIGH',
    dueDate: '2026-12-30',
  });
  assert.equal(task.assignedToAvatarUrl, '/api/profile/avatar/42?v=aaa');
  assert.equal(task.createdByAvatarUrl, '/api/profile/avatar/9?v=bbb');
  assert.equal(task.assigneeInitials, 'AR');

  const unassignedTask = normalizeTask({
    id: 2,
    title: 'Unassigned',
    project: 'WorkSphere',
    projectId: 10,
    assignedTo: null,
    assignedToId: null,
    assignedToAvatarUrl: '/api/profile/avatar/99?v=ignored',
    assignedToAvatarPreset: 'BOY_2',
    status: 'TODO',
    priority: 'LOW',
    dueDate: '2026-12-30',
  });
  assert.equal(unassignedTask.assignedToAvatarUrl, null);
  assert.equal(unassignedTask.assignedToAvatarPreset, null);
  assert.equal(unassignedTask.assigneeInitials, '—');
});

test('AVATAR_PRESETS defines six valid unique presets and enforces exact display priority', () => {
  assert.equal(AVATAR_PRESETS.length, 6);
  const ids = AVATAR_PRESETS.map((p) => p.id);
  assert.deepEqual(ids, ['GIRL_1', 'GIRL_2', 'BOY_1', 'BOY_2', 'BOY_3', 'BOY_4']);
  for (const id of ids) {
    assert.equal(isValidAvatarPreset(id), true);
  }
  assert.equal(isValidAvatarPreset('UNKNOWN'), false);
  assert.equal(isValidAvatarPreset(null), false);

  // 1. Preview overrides everything
  assert.deepEqual(
    resolveAvatarDisplay({
      previewUrl: 'blob:preview',
      uploadedUrl: 'blob:uploaded',
      presetUrl: '/assets/boy-2.jpg',
    }),
    { kind: 'preview', src: 'blob:preview' }
  );

  // 2. Uploaded photo overrides preset
  assert.deepEqual(
    resolveAvatarDisplay({
      uploadedUrl: 'blob:uploaded',
      presetUrl: '/assets/boy-2.jpg',
    }),
    { kind: 'uploaded', src: 'blob:uploaded' }
  );

  // 3. Failed or missing uploaded photo falls back to preset
  assert.deepEqual(
    resolveAvatarDisplay({
      uploadedUrl: 'blob:uploaded',
      uploadedFailed: true,
      presetUrl: '/assets/boy-2.jpg',
    }),
    { kind: 'preset', src: '/assets/boy-2.jpg' }
  );
  assert.deepEqual(
    resolveAvatarDisplay({ presetUrl: '/assets/boy-2.jpg' }),
    { kind: 'preset', src: '/assets/boy-2.jpg' }
  );

  // 4. Failed or missing preset falls back to initials
  assert.deepEqual(
    resolveAvatarDisplay({ presetUrl: '/assets/boy-2.jpg', presetFailed: true }),
    { kind: 'initials', src: null }
  );
  assert.deepEqual(resolveAvatarDisplay({}), { kind: 'initials', src: null });

  // Mapper preserves valid preset and drops invalid values
  const withPreset = mapUserProfile({
    id: 10,
    fullName: 'Asha Rao',
    email: 'asha@worksphere.local',
    role: 'MANAGER',
    avatarPreset: 'GIRL_2',
  });
  assert.equal(withPreset.avatarPreset, 'GIRL_2');

  const withInvalidPreset = mapUserProfile({
    id: 11,
    fullName: 'Bad Preset',
    email: 'bad@worksphere.local',
    role: 'EMPLOYEE',
    avatarPreset: 'INVALID',
  });
  assert.equal(withInvalidPreset.avatarPreset, null);
});
