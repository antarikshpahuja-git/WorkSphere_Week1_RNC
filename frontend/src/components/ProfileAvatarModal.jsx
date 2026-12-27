import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import {
  AlertCircle,
  Camera,
  Check,
  CheckCircle2,
  Loader2,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import Avatar from './Avatar';
import { useAuth } from '../context/AuthContext';
import {
  deleteAvatarApi,
  extractApiError,
  updateAvatarPresetApi,
  uploadAvatarApi,
} from '../services/api';
import { invalidateAvatarUrl } from '../utils/avatarCache';
import { getPresetAvatarUrl } from '../utils/avatarPresets';
import { AVATAR_PRESETS, validateAvatarFile } from '../utils/avatarUtils';

/**
 * Self-service profile avatar modal (rendered in a document.body portal so sticky/blurred
 * ancestors like Header never clip or confine fixed positioning).
 * Supports choosing a built-in preset avatar plus uploading/replacing/removing a personal photo.
 */
export default function ProfileAvatarModal({ isOpen, onClose }) {
  const { user, updateUser, getSessionVersion } = useAuth();
  const fileInputRef = useRef(null);
  const presetButtonRefs = useRef([]);

  const [selectedFile, setSelectedFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState(null);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');
  const [uploading, setUploading] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [savingPreset, setSavingPreset] = useState(null);

  const busy = uploading || removing || Boolean(savingPreset);

  const revokePreview = (url) => {
    if (url) {
      try {
        URL.revokeObjectURL(url);
      } catch {
        // Ignore already-revoked preview URL
      }
    }
  };

  const resetSelection = () => {
    setSelectedFile(null);
    setPreviewUrl((prev) => {
      revokePreview(prev);
      return null;
    });
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  // Revoke any active preview object URL whenever it changes or unmounts
  useEffect(() => {
    return () => {
      revokePreview(previewUrl);
    };
  }, [previewUrl]);

  // Reset modal transient state when closed
  useEffect(() => {
    if (!isOpen) {
      setError('');
      setFeedback('');
      resetSelection();
    }
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape' && !busy) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [isOpen, busy, onClose]);

  if (!isOpen || !user) return null;

  const handleFileChange = (event) => {
    const file = event.target.files?.[0] || null;
    setError('');
    setFeedback('');

    if (!file) {
      resetSelection();
      return;
    }

    const validation = validateAvatarFile(file);
    if (!validation.valid) {
      resetSelection();
      setError(validation.error);
      return;
    }

    const nextPreview = URL.createObjectURL(file);
    setSelectedFile(file);
    setPreviewUrl((prev) => {
      revokePreview(prev);
      return nextPreview;
    });
  };

  const handlePresetSelect = async (presetId) => {
    if (busy || user.avatarPreset === presetId) return;

    const sessionVersion = getSessionVersion();
    setSavingPreset(presetId);
    setError('');
    setFeedback('');

    try {
      const updatedProfile = await updateAvatarPresetApi(presetId);
      if (sessionVersion !== getSessionVersion()) {
        return;
      }
      updateUser(updatedProfile, sessionVersion);
      setFeedback(
        updatedProfile.avatarUrl
          ? 'Avatar saved. Remove your uploaded photo to display it.'
          : 'Avatar updated successfully.'
      );
    } catch (err) {
      if (sessionVersion !== getSessionVersion()) {
        return;
      }
      const parsed = extractApiError(err);
      setError(parsed.message);
    } finally {
      if (sessionVersion === getSessionVersion()) {
        setSavingPreset(null);
      }
    }
  };

  const handlePresetKeyDown = (event, index) => {
    const count = AVATAR_PRESETS.length;
    let nextIndex = null;
    if (event.key === 'ArrowRight' || event.key === 'ArrowDown') {
      nextIndex = (index + 1) % count;
    } else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') {
      nextIndex = (index - 1 + count) % count;
    } else if (event.key === 'Home') {
      nextIndex = 0;
    } else if (event.key === 'End') {
      nextIndex = count - 1;
    }
    if (nextIndex !== null) {
      event.preventDefault();
      presetButtonRefs.current[nextIndex]?.focus();
    }
  };

  const handleUpload = async () => {
    if (!selectedFile || busy) return;

    const validation = validateAvatarFile(selectedFile);
    if (!validation.valid) {
      setError(validation.error);
      return;
    }

    const previousAvatarUrl = user.avatarUrl;
    const sessionVersion = getSessionVersion();
    setUploading(true);
    setError('');
    setFeedback('');

    try {
      const updatedProfile = await uploadAvatarApi(selectedFile);
      if (sessionVersion !== getSessionVersion()) {
        return;
      }
      if (previousAvatarUrl) {
        invalidateAvatarUrl(previousAvatarUrl);
      }
      updateUser(updatedProfile, sessionVersion);
      resetSelection();
      setFeedback('Profile photo updated successfully.');
    } catch (err) {
      if (sessionVersion !== getSessionVersion()) {
        return;
      }
      const parsed = extractApiError(err);
      setError(parsed.message);
    } finally {
      if (sessionVersion === getSessionVersion()) {
        setUploading(false);
      }
    }
  };

  const handleRemove = async () => {
    if (!user.avatarUrl || busy) return;
    if (!window.confirm('Remove your uploaded photo? Your selected avatar will be shown instead.')) {
      return;
    }

    const previousAvatarUrl = user.avatarUrl;
    const sessionVersion = getSessionVersion();
    setRemoving(true);
    setError('');
    setFeedback('');

    try {
      const updatedProfile = await deleteAvatarApi();
      if (sessionVersion !== getSessionVersion()) {
        return;
      }
      invalidateAvatarUrl(previousAvatarUrl);
      updateUser(updatedProfile, sessionVersion);
      resetSelection();
      setFeedback('Uploaded photo removed. Showing your selected avatar.');
    } catch (err) {
      if (sessionVersion !== getSessionVersion()) {
        return;
      }
      const parsed = extractApiError(err);
      setError(parsed.message);
    } finally {
      if (sessionVersion === getSessionVersion()) {
        setRemoving(false);
      }
    }
  };

  const hasSelectedPreset = AVATAR_PRESETS.some((item) => item.id === user.avatarPreset);

  const modalContent = (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 sm:p-6"
      role="dialog"
      aria-modal="true"
      aria-labelledby="profile-avatar-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={() => !busy && onClose()}
        aria-hidden="true"
      />
      <div className="relative z-10 flex max-h-[calc(100vh-2rem)] w-full max-w-lg flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xl sm:max-h-[calc(100vh-3rem)] dark:border-slate-800 dark:bg-slate-900">
        {/* Pinned Header */}
        <div className="flex shrink-0 items-center justify-between border-b border-slate-100 px-5 py-4 sm:px-6 dark:border-slate-800">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-400">
              <Camera className="h-4 w-4" aria-hidden="true" />
            </div>
            <div>
              <h2 id="profile-avatar-title" className="text-base font-semibold text-slate-900 dark:text-slate-100">
                Profile Photo
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">Choose an avatar or upload JPEG/PNG (max 2 MB)</p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={busy}
            className="rounded-lg p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-600 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close profile photo dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {/* Scrollable Body */}
        <div className="flex-1 space-y-5 overflow-y-auto px-5 py-5 sm:px-6">
          {/* Current Avatar Preview */}
          <div className="flex flex-col items-center gap-2.5 text-center">
            <Avatar
              src={user.avatarUrl}
              preset={user.avatarPreset}
              previewUrl={previewUrl}
              initials={user.initials}
              alt={`${user.fullName || 'Your'} profile avatar`}
              size="xl"
              fallbackClassName={user.avatarColor || 'bg-indigo-600 text-white'}
            />
            <div>
              <p className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                {user.fullName || 'Workspace User'}
              </p>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                {previewUrl && selectedFile
                  ? `Preview ready: ${selectedFile.name}`
                  : user.avatarUrl
                    ? 'Showing uploaded photo'
                    : hasSelectedPreset
                      ? 'Showing selected avatar'
                      : 'Showing initials fallback'}
              </p>
            </div>
          </div>

          {error && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{error}</span>
            </div>
          )}

          {feedback && (
            <div
              role="status"
              className="flex items-start gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs font-medium text-emerald-700 dark:border-emerald-500/30 dark:bg-emerald-500/15 dark:text-emerald-300"
            >
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{feedback}</span>
            </div>
          )}

          {/* Built-in Avatar Selection Grid */}
          <section aria-labelledby="choose-avatar-heading">
            <div className="mb-2.5 flex items-center justify-between gap-2">
              <h3 id="choose-avatar-heading" className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                Choose an Avatar
              </h3>
              {savingPreset && (
                <span className="inline-flex items-center gap-1 text-[11px] font-medium text-indigo-600 dark:text-indigo-400">
                  <Loader2 className="h-3 w-3 animate-spin" aria-hidden="true" />
                  Saving...
                </span>
              )}
            </div>

            <div
              role="radiogroup"
              aria-labelledby="choose-avatar-heading"
              className="grid grid-cols-3 gap-2.5 sm:gap-3"
            >
              {AVATAR_PRESETS.map((preset, index) => {
                const isSelected = user.avatarPreset === preset.id;
                const isSaving = savingPreset === preset.id;
                const imageUrl = getPresetAvatarUrl(preset.id);

                return (
                  <button
                    key={preset.id}
                    ref={(el) => {
                      presetButtonRefs.current[index] = el;
                    }}
                    type="button"
                    role="radio"
                    aria-checked={isSelected}
                    aria-label={`${preset.label}: ${preset.description}`}
                    disabled={busy}
                    onClick={() => handlePresetSelect(preset.id)}
                    onKeyDown={(e) => handlePresetKeyDown(e, index)}
                    className={`group relative flex items-center justify-center rounded-xl border p-3 transition-all focus:ring-2 focus:ring-indigo-500 focus:ring-offset-1 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 dark:focus:ring-offset-slate-900 ${
                      isSelected
                        ? 'border-indigo-500 bg-indigo-50/70 ring-1 ring-indigo-500/30 dark:border-indigo-400 dark:bg-indigo-500/15 dark:ring-indigo-400/30'
                        : 'border-slate-200 bg-white hover:border-slate-300 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800/70 dark:hover:border-slate-600 dark:hover:bg-slate-800'
                    }`}
                  >
                    <div className="relative">
                      <img
                        src={imageUrl}
                        alt=""
                        className="h-16 w-16 rounded-full object-cover ring-1 ring-slate-200/80 sm:h-[72px] sm:w-[72px] dark:ring-slate-700"
                      />
                      {isSelected && (
                        <span
                          className="absolute -right-0.5 -bottom-0.5 flex h-5 w-5 items-center justify-center rounded-full bg-indigo-600 text-white ring-2 ring-white dark:ring-slate-900"
                          aria-hidden="true"
                        >
                          <Check className="h-3 w-3 stroke-[3]" />
                        </span>
                      )}
                      {isSaving && (
                        <span
                          className="absolute inset-0 flex items-center justify-center rounded-full bg-white/70 dark:bg-slate-900/70"
                          aria-hidden="true"
                        >
                          <Loader2 className="h-5 w-5 animate-spin text-indigo-600 dark:text-indigo-400" />
                        </span>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>

            {user.avatarUrl && (
              <p className="mt-2.5 text-center text-[11px] text-slate-500 dark:text-slate-400">
                Your uploaded photo takes priority. Remove it below to display your selected avatar.
              </p>
            )}
          </section>

          {/* Upload / Remove Custom Photo */}
          <div className="border-t border-slate-100 pt-4 dark:border-slate-800">
            <p className="mb-2.5 text-center text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Or Upload Your Own Photo
            </p>
            <input
              ref={fileInputRef}
              type="file"
              accept="image/jpeg,image/png,.jpg,.jpeg,.png"
              onChange={handleFileChange}
              disabled={busy}
              className="hidden"
              aria-label="Choose profile photo file"
            />

            <div className="flex flex-wrap items-center justify-center gap-2">
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                disabled={busy}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition-colors hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
              >
                <Upload className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{user.avatarUrl || selectedFile ? 'Choose Another' : 'Upload Photo'}</span>
              </button>

              {selectedFile && (
                <button
                  type="button"
                  onClick={() => {
                    setError('');
                    resetSelection();
                  }}
                  disabled={busy}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
                >
                  <span>Cancel Preview</span>
                </button>
              )}

              {user.avatarUrl && !selectedFile && (
                <button
                  type="button"
                  onClick={handleRemove}
                  disabled={busy}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-semibold text-rose-700 transition-colors hover:bg-rose-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300 dark:hover:bg-rose-500/25"
                >
                  {removing ? (
                    <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                  ) : (
                    <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                  )}
                  <span>{removing ? 'Removing...' : 'Remove Photo'}</span>
                </button>
              )}
            </div>
          </div>
        </div>

        {/* Pinned Footer */}
        <div className="flex shrink-0 items-center justify-end gap-2 border-t border-slate-100 bg-slate-50/50 px-5 py-3.5 sm:px-6 dark:border-slate-800 dark:bg-slate-800/40">
          <button
            type="button"
            onClick={onClose}
            disabled={busy}
            className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 transition-colors hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            Close
          </button>
          <button
            type="button"
            onClick={handleUpload}
            disabled={!selectedFile || busy}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
          >
            {uploading && <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />}
            <span>{uploading ? 'Uploading...' : 'Save Photo'}</span>
          </button>
        </div>
      </div>
    </div>
  );

  return typeof document !== 'undefined'
    ? createPortal(modalContent, document.body)
    : modalContent;
}
