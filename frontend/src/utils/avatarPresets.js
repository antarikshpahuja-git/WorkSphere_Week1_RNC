import girl1 from '../assets/avatars/girl-1.jpg';
import girl2 from '../assets/avatars/girl-2.jpg';
import boy1 from '../assets/avatars/boy-1.jpg';
import boy2 from '../assets/avatars/boy-2.jpg';
import boy3 from '../assets/avatars/boy-3.jpg';
import boy4 from '../assets/avatars/boy-4.jpg';
import { isValidAvatarPreset } from './avatarUtils';

const PRESET_IMAGE_MAP = {
  GIRL_1: girl1,
  GIRL_2: girl2,
  BOY_1: boy1,
  BOY_2: boy2,
  BOY_3: boy3,
  BOY_4: boy4,
};

export function getPresetAvatarUrl(preset) {
  if (!isValidAvatarPreset(preset)) {
    return null;
  }
  return PRESET_IMAGE_MAP[preset] || null;
}
