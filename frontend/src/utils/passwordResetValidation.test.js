import test from 'node:test';
import assert from 'node:assert/strict';
import {
  classifyResetError,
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
