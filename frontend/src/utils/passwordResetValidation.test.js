import test from 'node:test';
import assert from 'node:assert/strict';
import {
  classifyResetError,
  classifyTokenCheckError,
  clearSensitiveResetState,
  createResetTokenCheckCoordinator,
  extractTokenFromSearch,
  stripTokenFromUrl,
  validateForgotPasswordEmail,
  validateResetPasswordForm,
} from './passwordResetValidation.js';

test('validateForgotPasswordEmail rejects blank, malformed, and overly long emails', () => {
  assert.match(validateForgotPasswordEmail(''), /enter your work email/i);
  assert.match(validateForgotPasswordEmail('   '), /enter your work email/i);
  assert.match(validateForgotPasswordEmail('not-an-email'), /valid email/i);
  assert.match(validateForgotPasswordEmail(`${'a'.repeat(175)}@example.com`), /180 characters/i);
  assert.equal(validateForgotPasswordEmail('user@worksphere.example'), '');
});

test('validateResetPasswordForm enforces missing token, length policy, and confirmation match', () => {
  const missingToken = validateResetPasswordForm({
    token: '',
    newPassword: 'ValidPassword!123',
    confirmPassword: 'ValidPassword!123',
  });
  assert.match(missingToken.token, /missing/i);

  const shortPassword = validateResetPasswordForm({
    token: 'tok123',
    newPassword: 'short',
    confirmPassword: 'short',
  });
  assert.match(shortPassword.newPassword, /12 characters/i);

  const mismatch = validateResetPasswordForm({
    token: 'tok123',
    newPassword: 'ValidPassword!123',
    confirmPassword: 'DifferentPassword!456',
  });
  assert.match(mismatch.confirmPassword, /do not match/i);

  const valid = validateResetPasswordForm({
    token: 'tok123',
    newPassword: 'ValidPassword!123',
    confirmPassword: 'ValidPassword!123',
  });
  assert.deepEqual(valid, {});
});

test('classifyResetError classifies expired, used, invalid, and rate-limited responses', () => {
  const expired = classifyResetError(400, 'This password reset link has expired. Please request a new one.');
  assert.equal(expired.kind, 'expired');
  assert.equal(expired.needsNewLink, true);

  const used = classifyResetError(400, 'This password reset link has already been used. Please request a new one.');
  assert.equal(used.kind, 'used');
  assert.equal(used.needsNewLink, true);

  const invalid = classifyResetError(400, 'This password reset link is invalid.');
  assert.equal(invalid.kind, 'invalid');
  assert.equal(invalid.needsNewLink, true);

  const rateLimited = classifyResetError(429, 'Too many authentication requests.');
  assert.equal(rateLimited.kind, 'rate_limited');
  assert.equal(rateLimited.needsNewLink, false);
});

test('extractTokenFromSearch and stripTokenFromUrl remove only the token query param', () => {
  assert.equal(extractTokenFromSearch('?token=%20abc-123%20&source=mail'), 'abc-123');
  assert.equal(extractTokenFromSearch(''), '');

  assert.equal(
    stripTokenFromUrl({ pathname: '/reset-password', search: '?token=secret123', hash: '' }),
    '/reset-password',
  );
  assert.equal(
    stripTokenFromUrl({ pathname: '/reset-password', search: '?token=secret123&ref=email', hash: '#top' }),
    '/reset-password?ref=email#top',
  );
  assert.equal(
    stripTokenFromUrl({ pathname: '/reset-password', search: '?ref=email', hash: '' }),
    null,
  );
});

test('classifyTokenCheckError maps used, expired, invalid, rate-limited, and transient failures to non-form states', () => {
  const used = classifyTokenCheckError(400, 'This password reset link has already been used. Please request a new one.');
  assert.equal(used.status, 'used');
  assert.equal(used.needsNewLink, true);
  assert.equal(used.retryable, false);

  const expired = classifyTokenCheckError(400, 'This password reset link has expired. Please request a new one.');
  assert.equal(expired.status, 'expired');
  assert.equal(expired.needsNewLink, true);
  assert.equal(expired.retryable, false);

  const invalid = classifyTokenCheckError(400, 'This password reset link is invalid.');
  assert.equal(invalid.status, 'invalid');
  assert.equal(invalid.needsNewLink, true);
  assert.equal(invalid.retryable, false);

  const rateLimited = classifyTokenCheckError(429, 'Too many authentication requests.');
  assert.equal(rateLimited.status, 'error');
  assert.equal(rateLimited.needsNewLink, false);
  assert.equal(rateLimited.retryable, true);

  const networkErr = classifyTokenCheckError(0, 'Network Error');
  assert.equal(networkErr.status, 'error');
  assert.equal(networkErr.needsNewLink, false);
  assert.equal(networkErr.retryable, true);
});

test('createResetTokenCheckCoordinator shares one in-flight request across StrictMode double effects', async () => {
  let callCount = 0;
  let capturedToken = '';
  let resolveValidation;

  const coordinator = createResetTokenCheckCoordinator((tok) => {
    callCount += 1;
    capturedToken = tok;
    return new Promise((resolve) => {
      resolveValidation = resolve;
    });
  });

  // Simulate mount #1 and StrictMode remount #2
  const firstPromise = coordinator.validate('opaque-token-1');
  const secondPromise = coordinator.validate('opaque-token-1');

  assert.equal(callCount, 1);
  assert.equal(capturedToken, 'opaque-token-1');
  assert.equal(firstPromise, secondPromise);

  resolveValidation({ valid: true });
  const [res1, res2] = await Promise.all([firstPromise, secondPromise]);
  assert.deepEqual(res1, { valid: true });
  assert.deepEqual(res2, { valid: true });

  // Reset allows a fresh check after transient failure retry
  coordinator.reset();
  const thirdPromise = coordinator.validate('opaque-token-1');
  assert.notEqual(thirdPromise, firstPromise);
  assert.equal(callCount, 2);
  resolveValidation({ valid: true });
  await thirdPromise;
});

test('clearSensitiveResetState wipes token, passwords, and visibility flags', () => {
  assert.deepEqual(clearSensitiveResetState(), {
    token: '',
    newPassword: '',
    confirmPassword: '',
    showNewPassword: false,
    showConfirmPassword: false,
  });
});
