import { useEffect, useState } from 'react';
import { acquireAvatarUrl, releaseAvatarUrl } from '../utils/avatarCache';
import { getPresetAvatarUrl } from '../utils/avatarPresets';
import { resolveAvatarDisplay } from '../utils/avatarUtils';

const SIZE_CLASSES = {
  xs: 'h-6 w-6 text-[10px]',
  sm: 'h-7 w-7 text-[11px]',
  md: 'h-8 w-8 text-xs',
  lg: 'h-12 w-12 text-base',
  xl: 'h-20 w-20 text-2xl',
};

/**
 * Reusable authenticated avatar component following strict priority:
 * 1. Local unsaved file preview (previewUrl)
 * 2. Uploaded personal photo (src fetched via Axios + Bearer JWT blob cache)
 * 3. Built-in selected avatar preset (preset bundled locally)
 * 4. Initials fallback
 */
export default function Avatar({
  src = null,
  preset = null,
  previewUrl = null,
  initials = 'WS',
  alt = '',
  title,
  size = 'md',
  fallbackClassName = 'bg-indigo-600 text-white',
  className = '',
}) {
  const [loadedSrc, setLoadedSrc] = useState(null);
  const [failedSrc, setFailedSrc] = useState(null);
  const [failedPresetUrl, setFailedPresetUrl] = useState(null);

  const presetUrl = getPresetAvatarUrl(preset);

  useEffect(() => {
    if (previewUrl || !src) {
      setLoadedSrc(null);
      setFailedSrc(null);
      return undefined;
    }

    let active = true;
    setFailedSrc(null);

    acquireAvatarUrl(src).then((objectUrl) => {
      if (!active) return;
      if (objectUrl) {
        setLoadedSrc({ key: src, url: objectUrl });
      } else {
        setLoadedSrc(null);
        setFailedSrc(src);
      }
    });

    return () => {
      active = false;
      releaseAvatarUrl(src);
    };
  }, [src, previewUrl]);

  useEffect(() => {
    setFailedPresetUrl(null);
  }, [presetUrl]);

  const sizeClass = SIZE_CLASSES[size] || SIZE_CLASSES.md;
  const uploadedUrl = src && loadedSrc?.key === src ? loadedSrc.url : null;
  const display = resolveAvatarDisplay({
    previewUrl,
    uploadedUrl,
    uploadedFailed: Boolean(src && failedSrc === src),
    presetUrl,
    presetFailed: Boolean(presetUrl && failedPresetUrl === presetUrl),
  });

  if (display.src) {
    return (
      <img
        src={display.src}
        alt={alt}
        title={title}
        onError={() => {
          if (display.kind === 'uploaded' && src) {
            setFailedSrc(src);
          } else if (display.kind === 'preset' && presetUrl) {
            setFailedPresetUrl(presetUrl);
          }
        }}
        className={`shrink-0 rounded-full object-cover ring-1 ring-slate-200/80 dark:ring-slate-700/80 ${sizeClass} ${className}`}
      />
    );
  }

  return (
    <span
      title={title}
      aria-label={alt || undefined}
      className={`flex shrink-0 items-center justify-center rounded-full font-bold select-none ${sizeClass} ${fallbackClassName} ${className}`}
    >
      {initials}
    </span>
  );
}
