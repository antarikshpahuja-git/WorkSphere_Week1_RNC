/**
 * Shared validation and error-classification helpers for Forgot / Reset Password flows.
 * Rules match backend DTO constraints (CreateUserRequest / ResetPasswordRequest).
 */

export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
export const MIN_PASSWORD_LENGTH = 12;
export const MAX_PASSWORD_LENGTH = 200;

export function validateForgotPasswordEmail(email = '') {
  const trimmed = String(email).trim();
  if (!trimmed) {
    return 'Please enter your work email address.';
  }
  if (!EMAIL_PATTERN.test(trimmed)) {
    return 'Please enter a valid email address (e.g. name@company.com).';
  }
  if (trimmed.length > 180) {
    return 'Email address must be 180 characters or fewer.';
  }
  return '';
}

export function validateResetPasswordForm({ token = '', newPassword = '', confirmPassword = '' } = {}) {
  const errors = {};
  const trimmedToken = String(token).trim();

  if (!trimmedToken) {
    errors.token = 'Reset token is missing from the link.';
  }

  if (!newPassword) {
    errors.newPassword = 'Please enter a new password.';
  } else if (newPassword.length < MIN_PASSWORD_LENGTH) {
    errors.newPassword = `Password must be at least ${MIN_PASSWORD_LENGTH} characters long.`;
  } else if (newPassword.length > MAX_PASSWORD_LENGTH) {
    errors.newPassword = `Password must be ${MAX_PASSWORD_LENGTH} characters or fewer.`;
  }

  if (!confirmPassword) {
    errors.confirmPassword = 'Please confirm your new password.';
  } else if (newPassword !== confirmPassword) {
    errors.confirmPassword = 'Passwords do not match.';
  }

  return errors;
}

export function classifyResetError(status, rawMessage = '') {
  const message = String(rawMessage || '').trim();
  const lower = message.toLowerCase();

  if (status === 429) {
    return {
      kind: 'rate_limited',
      needsNewLink: false,
      message: message || 'Too many reset attempts. Please wait a minute and try again.',
    };
  }
  if (lower.includes('already been used')) {
    return {
      kind: 'used',
      needsNewLink: true,
      message: message || 'This password reset link has already been used. Please request a new one.',
    };
  }
  if (lower.includes('expired')) {
    return {
      kind: 'expired',
      needsNewLink: true,
      message: message || 'This password reset link has expired. Please request a new one.',
    };
  }
  if (status === 400 && lower.includes('invalid')) {
    return {
      kind: 'invalid',
      needsNewLink: true,
      message: message || 'This password reset link is invalid. Please request a new one.',
    };
  }

  return {
    kind: 'other',
    needsNewLink: false,
    message: message || 'Unable to reset your password right now. Please try again.',
  };
}
