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

/**
 * Extracts and trims the password-reset token from a URL search string.
 */
export function extractTokenFromSearch(search = '') {
  const params = new URLSearchParams(String(search || ''));
  return (params.get('token') || '').trim();
}

/**
 * Builds a clean relative URL with only the `token` query parameter removed.
 * Preserves pathname, any unrelated query params, and the URL hash.
 */
export function stripTokenFromUrl({ pathname = '/reset-password', search = '', hash = '' } = {}) {
  const params = new URLSearchParams(String(search || ''));
  if (!params.has('token')) {
    return null;
  }
  params.delete('token');
  const nextSearch = params.toString();
  return `${pathname}${nextSearch ? `?${nextSearch}` : ''}${hash || ''}`;
}

/**
 * Classifies preflight validation errors returned by POST /api/auth/reset-password/validate.
 */
export function classifyTokenCheckError(status, rawMessage = '') {
  const classified = classifyResetError(status, rawMessage);

  if (classified.kind === 'used') {
    return {
      status: 'used',
      title: 'Reset link already used',
      message: classified.message,
      needsNewLink: true,
      retryable: false,
    };
  }
  if (classified.kind === 'expired') {
    return {
      status: 'expired',
      title: 'Reset link expired',
      message: classified.message,
      needsNewLink: true,
      retryable: false,
    };
  }
  if (classified.kind === 'invalid') {
    return {
      status: 'invalid',
      title: 'Invalid reset link',
      message: classified.message,
      needsNewLink: true,
      retryable: false,
    };
  }
  if (classified.kind === 'rate_limited') {
    return {
      status: 'error',
      title: 'Too many attempts',
      message: classified.message,
      needsNewLink: false,
      retryable: true,
    };
  }

  return {
    status: 'error',
    title: 'Unable to verify reset link',
    message: 'We could not verify this password reset link right now. Please try again in a moment.',
    needsNewLink: false,
    retryable: true,
  };
}

/**
 * Single-flight coordinator for preflight reset-token checks.
 * Ensures React StrictMode double-effect execution reuses the in-flight request
 * instead of firing duplicate API calls or dropping the captured token.
 */
export function createResetTokenCheckCoordinator(validateFn) {
  let inflightPromise = null;

  return {
    validate(token) {
      if (!inflightPromise) {
        try {
          inflightPromise = Promise.resolve(validateFn(token));
        } catch (err) {
          inflightPromise = Promise.reject(err);
        }
      }
      return inflightPromise;
    },
    reset() {
      inflightPromise = null;
    },
  };
}

/**
 * Returns cleared state values for sensitive fields after a successful reset
 * or after the backend reports a terminal token rejection.
 */
export function clearSensitiveResetState() {
  return {
    token: '',
    newPassword: '',
    confirmPassword: '',
    showNewPassword: false,
    showConfirmPassword: false,
  };
}
