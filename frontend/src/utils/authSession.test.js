import test from 'node:test';
import assert from 'node:assert/strict';
import { createAuthCancelledError, createAuthSession } from './authSession.js';
import { mapUserProfile } from './userMapper.js';

function createDeferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

/**
 * Lightweight harness mirroring api.js + AuthContext.jsx + ProfileAvatarModal.jsx
 * control flow on top of the real createAuthSession() production state machine.
 */
function createAuthHarness() {
  const session = createAuthSession();
  let user = null;
  let loading = true;
  const invalidatedUrls = [];
  let cacheClearCount = 0;

  const clearAvatarCache = () => {
    cacheClearCount += 1;
  };
  const invalidateAvatarUrl = (url) => {
    invalidatedUrls.push(url);
  };

  const updateUser = (backendProfile, expectedGeneration) => {
    if (!session.canApplySessionUpdate(expectedGeneration)) {
      return null;
    }
    const mapped = mapUserProfile(backendProfile);
    if (!mapped) return null;
    user = mapped;
    return mapped;
  };

  const login = async (loginRequest) => {
    const generationBeforeLogin = session.getAuthGeneration();
    const expectedGeneration = generationBeforeLogin + 1;
    const data = await loginRequest();
    if (!data?.accessToken || !data?.user) {
      throw new Error('Invalid login response from server.');
    }
    session.commitLoginSession(generationBeforeLogin, data.accessToken);
    if (session.getAuthGeneration() !== expectedGeneration) {
      throw createAuthCancelledError();
    }
    const mapped = mapUserProfile(data.user);
    if (!mapped) {
      if (session.getAuthGeneration() === expectedGeneration) {
        session.invalidateAuthSession();
      }
      throw new Error('Unable to determine account role from server response.');
    }
    user = mapped;
    return mapped;
  };

  const logout = async (logoutRequest) => {
    session.invalidateAuthSession();
    clearAvatarCache();
    user = null;
    try {
      await logoutRequest();
    } catch {
      // Local sign-out already completed.
    }
  };

  const triggerAuthFailure = () => {
    session.invalidateAuthSession();
    clearAvatarCache();
    user = null;
  };

  const restoreSession = async (restoreRequest) => {
    const generationAtStart = session.getAuthGeneration();
    try {
      const data = await restoreRequest();
      if (generationAtStart !== session.getAuthGeneration()) return;
      const mapped = mapUserProfile(data?.user);
      if (mapped) {
        user = mapped;
      } else {
        session.invalidateAuthSession();
        user = null;
      }
    } catch (error) {
      if (generationAtStart !== session.getAuthGeneration()) return;
      if (error?.code !== 'AUTH_STATE_CHANGED') {
        session.invalidateAuthSession();
        user = null;
      }
    } finally {
      loading = false;
    }
  };

  const refreshUser = async (fetchCurrentUser) => {
    const generationAtStart = session.getAuthGeneration();
    const profile = await fetchCurrentUser();
    if (generationAtStart !== session.getAuthGeneration()) {
      return null;
    }
    const mapped = mapUserProfile(profile);
    if (!mapped) {
      session.invalidateAuthSession();
      clearAvatarCache();
      user = null;
      return null;
    }
    user = mapped;
    return mapped;
  };

  const runAvatarMutation = async (mutation, previousAvatarUrl = null) => {
    const sessionVersion = session.getAuthGeneration();
    const updatedProfile = await mutation();
    if (sessionVersion !== session.getAuthGeneration()) {
      return null;
    }
    if (previousAvatarUrl) {
      invalidateAvatarUrl(previousAvatarUrl);
    }
    return updateUser(updatedProfile, sessionVersion);
  };

  return {
    session,
    getUser: () => user,
    isLoading: () => loading,
    getInvalidatedUrls: () => invalidatedUrls,
    getCacheClearCount: () => cacheClearCount,
    login,
    logout,
    triggerAuthFailure,
    restoreSession,
    refreshUser,
    updateUser,
    runAvatarMutation,
  };
}

const USER_A = {
  id: 1,
  fullName: 'Alice Admin',
  email: 'alice@worksphere.local',
  role: 'ADMIN',
  avatarUrl: '/api/profile/avatar/1?v=a1',
  themePreference: 'DARK',
};

const USER_B = {
  id: 2,
  fullName: 'Bob Employee',
  email: 'bob@worksphere.local',
  role: 'EMPLOYEE',
  avatarUrl: '/api/profile/avatar/2?v=b1',
  themePreference: 'LIGHT',
};

test('logout during avatar upload ignores stale profile and does not invalidate avatar cache', async () => {
  const h = createAuthHarness();
  await h.login(() => Promise.resolve({ accessToken: 'tok-a', user: USER_A }));
  const uploadDeferred = createDeferred();
  const logoutDeferred = createDeferred();

  const uploadTask = h.runAvatarMutation(() => uploadDeferred.promise, USER_A.avatarUrl);
  const logoutTask = h.logout(() => logoutDeferred.promise);

  // Local state clears immediately before remote logout completes
  assert.equal(h.getUser(), null);
  assert.equal(h.session.getAccessToken(), null);
  assert.equal(h.getCacheClearCount(), 1);

  uploadDeferred.resolve({ ...USER_A, avatarUrl: '/api/profile/avatar/1?v=a2' });
  assert.equal(await uploadTask, null);
  assert.equal(h.getUser(), null);
  assert.equal(h.session.getAccessToken(), null);
  assert.deepEqual(h.getInvalidatedUrls(), []);

  logoutDeferred.resolve();
  await logoutTask;
  assert.equal(h.getUser(), null);
});

test('logout and login as another user ignores stale upload, delete, and preset responses', async () => {
  const h = createAuthHarness();
  await h.login(() => Promise.resolve({ accessToken: 'tok-a', user: USER_A }));

  const uploadDeferred = createDeferred();
  const deleteDeferred = createDeferred();
  const presetDeferred = createDeferred();

  const staleUpload = h.runAvatarMutation(() => uploadDeferred.promise, USER_A.avatarUrl);
  const staleDelete = h.runAvatarMutation(() => deleteDeferred.promise, USER_A.avatarUrl);
  const stalePreset = h.runAvatarMutation(() => presetDeferred.promise);

  await h.logout(() => Promise.resolve());
  await h.login(() => Promise.resolve({ accessToken: 'tok-b', user: USER_B }));

  uploadDeferred.resolve({ ...USER_A, avatarUrl: '/api/profile/avatar/1?v=new' });
  deleteDeferred.resolve({ ...USER_A, avatarUrl: null });
  presetDeferred.resolve({ ...USER_A, avatarPreset: 'BOY_2' });

  assert.equal(await staleUpload, null);
  assert.equal(await staleDelete, null);
  assert.equal(await stalePreset, null);

  assert.equal(h.getUser()?.id, USER_B.id);
  assert.equal(h.getUser()?.avatarUrl, USER_B.avatarUrl);
  assert.equal(h.session.getAccessToken(), 'tok-b');
  assert.deepEqual(h.getInvalidatedUrls(), []);
});

test('same-user logout and re-login rejects stale mutation and protects new cached avatar', async () => {
  const h = createAuthHarness();
  await h.login(() => Promise.resolve({ accessToken: 'tok-a-1', user: USER_A }));
  const gen1 = h.session.getAuthGeneration();

  const oldUpload = createDeferred();
  const staleTask = h.runAvatarMutation(() => oldUpload.promise, USER_A.avatarUrl);

  await h.logout(() => Promise.resolve());
  await h.login(() => Promise.resolve({ accessToken: 'tok-a-2', user: USER_A }));
  const gen2 = h.session.getAuthGeneration();
  assert.ok(gen2 > gen1);

  oldUpload.resolve({ ...USER_A, fullName: 'Stale Alice', avatarUrl: '/api/profile/avatar/1?v=stale' });
  assert.equal(await staleTask, null);

  // Even though user.id is identical, the old generation must not overwrite state or evict the avatar cache
  assert.equal(h.getUser()?.fullName, USER_A.fullName);
  assert.equal(h.getUser()?.avatarUrl, USER_A.avatarUrl);
  assert.equal(h.session.getAccessToken(), 'tok-a-2');
  assert.deepEqual(h.getInvalidatedUrls(), []);

  // Even direct updateUser with old generation is rejected
  assert.equal(h.updateUser({ ...USER_A, fullName: 'Should Fail' }, gen1), null);
  assert.equal(h.getUser()?.fullName, USER_A.fullName);
});

test('stale refreshUser valid and invalid responses cannot resurrect or wipe newer session', async () => {
  const h = createAuthHarness();
  await h.login(() => Promise.resolve({ accessToken: 'tok-a', user: USER_A }));

  // 1. Valid stale response after logout must not resurrect user
  const refreshAfterLogout = createDeferred();
  const staleRefresh1 = h.refreshUser(() => refreshAfterLogout.promise);
  await h.logout(() => Promise.resolve());
  refreshAfterLogout.resolve(USER_A);
  assert.equal(await staleRefresh1, null);
  assert.equal(h.getUser(), null);
  assert.equal(h.session.getAccessToken(), null);

  // 2. Invalid stale response after User B logs in must not wipe User B
  await h.login(() => Promise.resolve({ accessToken: 'tok-a-2', user: USER_A }));
  const invalidRefresh = createDeferred();
  const staleRefresh2 = h.refreshUser(() => invalidRefresh.promise);

  await h.logout(() => Promise.resolve());
  await h.login(() => Promise.resolve({ accessToken: 'tok-b', user: USER_B }));

  invalidRefresh.resolve({});
  assert.equal(await staleRefresh2, null);
  assert.equal(h.getUser()?.id, USER_B.id);
  assert.equal(h.session.getAccessToken(), 'tok-b');
  assert.equal(h.getCacheClearCount(), 2); // Only the two explicit logouts
});

test('auth failure invalidates generation and prevents stale responses from resurrecting user', async () => {
  const h = createAuthHarness();
  await h.login(() => Promise.resolve({ accessToken: 'tok-a', user: USER_A }));
  const genBeforeFailure = h.session.getAuthGeneration();

  const uploadDeferred = createDeferred();
  const refreshDeferred = createDeferred();
  const pendingUpload = h.runAvatarMutation(() => uploadDeferred.promise, USER_A.avatarUrl);
  const pendingRefresh = h.refreshUser(() => refreshDeferred.promise);

  h.triggerAuthFailure();
  assert.ok(h.session.getAuthGeneration() > genBeforeFailure);
  assert.equal(h.getUser(), null);
  assert.equal(h.session.getAccessToken(), null);

  uploadDeferred.resolve({ ...USER_A, avatarUrl: '/api/profile/avatar/1?v=zombie' });
  refreshDeferred.resolve(USER_A);

  assert.equal(await pendingUpload, null);
  assert.equal(await pendingRefresh, null);
  assert.equal(h.getUser(), null);
  assert.deepEqual(h.getInvalidatedUrls(), []);

  // Unguarded updateUser without expectedGeneration must also fail closed when signed out
  assert.equal(h.updateUser(USER_A), null);
  assert.equal(h.getUser(), null);
});

test('slow older logout request cannot destroy a newer login session', async () => {
  const h = createAuthHarness();
  await h.login(() => Promise.resolve({ accessToken: 'tok-a', user: USER_A }));

  const slowLogout = createDeferred();
  const logoutTask = h.logout(() => slowLogout.promise);

  // Immediately cleared before remote logout finishes
  assert.equal(h.getUser(), null);
  assert.equal(h.session.getAccessToken(), null);
  assert.equal(h.getCacheClearCount(), 1);

  // User B logs in while User A's remote logout HTTP call is still pending
  await h.login(() => Promise.resolve({ accessToken: 'tok-b', user: USER_B }));
  assert.equal(h.getUser()?.id, USER_B.id);
  assert.equal(h.session.getAccessToken(), 'tok-b');

  // When old logout finally resolves (or rejects), User B remains untouched
  slowLogout.resolve();
  await logoutTask;
  assert.equal(h.getUser()?.id, USER_B.id);
  assert.equal(h.session.getAccessToken(), 'tok-b');
  assert.equal(h.getCacheClearCount(), 1);
});

test('overlapping login vs logout and overlapping login A vs login B reject stale login', async () => {
  // 1. Login A starts, logout occurs before Login A resolves -> AUTH_STATE_CHANGED
  const h1 = createAuthHarness();
  const loginADeferred = createDeferred();
  const loginATask = h1.login(() => loginADeferred.promise);

  await h1.logout(() => Promise.resolve());
  loginADeferred.resolve({ accessToken: 'tok-a', user: USER_A });

  await assert.rejects(loginATask, (err) => err?.code === 'AUTH_STATE_CHANGED');
  assert.equal(h1.getUser(), null);
  assert.equal(h1.session.getAccessToken(), null);

  // 2. Slow Login A vs fast Login B -> Login B wins, Login A rejected
  const h2 = createAuthHarness();
  const slowLoginA = createDeferred();
  const fastLoginB = createDeferred();

  const taskA = h2.login(() => slowLoginA.promise);
  const taskB = h2.login(() => fastLoginB.promise);

  fastLoginB.resolve({ accessToken: 'tok-b', user: USER_B });
  await taskB;
  assert.equal(h2.getUser()?.id, USER_B.id);
  assert.equal(h2.session.getAccessToken(), 'tok-b');

  slowLoginA.resolve({ accessToken: 'tok-a', user: USER_A });
  await assert.rejects(taskA, (err) => err?.code === 'AUTH_STATE_CHANGED');
  assert.equal(h2.getUser()?.id, USER_B.id);
  assert.equal(h2.session.getAccessToken(), 'tok-b');
});

test('startup restoreSession invalid payload or error after login does not wipe new session', async () => {
  const h = createAuthHarness();
  const restoreInvalid = createDeferred();
  const restoreTask = h.restoreSession(() => restoreInvalid.promise);

  await h.login(() => Promise.resolve({ accessToken: 'tok-b', user: USER_B }));

  restoreInvalid.resolve({ accessToken: 'bad', user: null });
  await restoreTask;
  assert.equal(h.getUser()?.id, USER_B.id);
  assert.equal(h.session.getAccessToken(), 'tok-b');
  assert.equal(h.isLoading(), false);

  const h2 = createAuthHarness();
  const restoreErr = createDeferred();
  const restoreErrTask = h2.restoreSession(() => restoreErr.promise);

  await h2.login(() => Promise.resolve({ accessToken: 'tok-b', user: USER_B }));

  restoreErr.reject(new Error('network failure'));
  await restoreErrTask;
  assert.equal(h2.getUser()?.id, USER_B.id);
  assert.equal(h2.session.getAccessToken(), 'tok-b');
});
