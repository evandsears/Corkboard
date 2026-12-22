import { CustomMood, MoodInfo } from '../types';
import { format } from 'date-fns';

export interface MoodColorPreset {
  name: string;
  hex: string;
  chartColor: string;
  pillBgColor: string;
  pillTextColor: string;
}

export const MOOD_COLOR_PRESETS: MoodColorPreset[] = [
  { name: 'Amber', hex: '#F59E0B', chartColor: '#F59E0B', pillBgColor: '#FEF3C7', pillTextColor: '#92400E' },
  { name: 'Rose', hex: '#EF4444', chartColor: '#EF4444', pillBgColor: '#FEE2E2', pillTextColor: '#991B1B' },
  { name: 'Coral', hex: '#FB923C', chartColor: '#FB923C', pillBgColor: '#FFEDD5', pillTextColor: '#9A3412' },
  { name: 'Emerald', hex: '#10B981', chartColor: '#10B981', pillBgColor: '#D1FAE5', pillTextColor: '#065F46' },
  { name: 'Teal', hex: '#14B8A6', chartColor: '#14B8A6', pillBgColor: '#CCFBF1', pillTextColor: '#115E59' },
  { name: 'Sky', hex: '#06B6D4', chartColor: '#06B6D4', pillBgColor: '#CFFAFE', pillTextColor: '#155E75' },
  { name: 'Blue', hex: '#3B82F6', chartColor: '#3B82F6', pillBgColor: '#DBEAFE', pillTextColor: '#1E40AF' },
  { name: 'Indigo', hex: '#6366F1', chartColor: '#6366F1', pillBgColor: '#E0E7FF', pillTextColor: '#3730A3' },
  { name: 'Purple', hex: '#8B5CF6', chartColor: '#8B5CF6', pillBgColor: '#EDE9FE', pillTextColor: '#5B21B6' },
  { name: 'Pink', hex: '#EC4899', chartColor: '#EC4899', pillBgColor: '#FCE7F3', pillTextColor: '#9D174D' },
  { name: 'Slate', hex: '#64748B', chartColor: '#64748B', pillBgColor: '#F1F5F9', pillTextColor: '#334155' },
];

export const BUILT_IN_MOODS: MoodInfo[] = [
  { value: 'happy', emoji: '✨', label: 'Happy', pillBgColor: '#FEF9C3', pillTextColor: '#854D0E', chartColor: '#FACC15', isCustom: false },
  { value: 'calm', emoji: '🍃', label: 'Calm', pillBgColor: '#DCFCE7', pillTextColor: '#166534', chartColor: '#4ADE80', isCustom: false },
  { value: 'neutral', emoji: '☁️', label: 'Neutral', pillBgColor: '#F3F4F6', pillTextColor: '#374151', chartColor: '#9CA3AF', isCustom: false },
  { value: 'sad', emoji: '🌧️', label: 'Sad', pillBgColor: '#DBEAFE', pillTextColor: '#1E40AF', chartColor: '#60A5FA', isCustom: false },
  { value: 'anxious', emoji: '⚡', label: 'Anxious', pillBgColor: '#F3E8FF', pillTextColor: '#6B21A8', chartColor: '#C084FC', isCustom: false },
  { value: 'angry', emoji: '🔥', label: 'Angry', pillBgColor: '#FEE2E2', pillTextColor: '#991B1B', chartColor: '#F87171', isCustom: false },
  { value: 'excited', emoji: '🌟', label: 'Excited', pillBgColor: '#FFEDD5', pillTextColor: '#9A3412', chartColor: '#FB923C', isCustom: false },
  { value: 'tired', emoji: '🥱', label: 'Tired', pillBgColor: '#F1F5F9', pillTextColor: '#334155', chartColor: '#94A3B8', isCustom: false },
  { value: 'focused', emoji: '🎯', label: 'Focused', pillBgColor: '#D1FAE5', pillTextColor: '#065F46', chartColor: '#34D399', isCustom: false },
  { value: 'confused', emoji: '🤔', label: 'Confused', pillBgColor: '#E0E7FF', pillTextColor: '#3730A3', chartColor: '#818CF8', isCustom: false },
  { value: 'horny', emoji: '😈', label: 'Horny', pillBgColor: '#FCE7F3', pillTextColor: '#9D174D', chartColor: '#F472B6', isCustom: false },
];

export function parseMoodLabel(raw?: string | null): string {
  if (!raw || !raw.trim()) return '';
  let text = raw.trim();
  text = text.replace(/^custom_{1,2}/i, '');
  text = text.replace(/_{1,2}\d+$/, '');
  text = text.replace(/[_\-]+/g, ' ').trim();
  if (!text) return raw.trim();
  return text
    .split(/\s+/)
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1).toLowerCase())
    .join(' ');
}

export function toMoodSlug(raw?: string | null): string {
  const label = parseMoodLabel(raw);
  return label
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
}

export function suggestMoodEmoji(label?: string | null): string {
  const slug = toMoodSlug(label);
  if (slug.includes('annoy') || slug.includes('irritat') || slug.includes('bother')) return '😤';
  if (slug.includes('cringe') || slug.includes('awkward')) return '😬';
  if (slug.includes('sleep') || slug.includes('drowsy') || slug.includes('nap')) return '😴';
  if (slug.includes('tired') || slug.includes('exhaust') || slug.includes('drain')) return '🥱';
  if (slug.includes('grate') || slug.includes('thank') || slug.includes('bless')) return '🙏';
  if (slug.includes('love') || slug.includes('heart') || slug.includes('adore')) return '💖';
  if (slug.includes('cozy') || slug.includes('warm') || slug.includes('tea') || slug.includes('coffee')) return '☕';
  if (slug.includes('silly') || slug.includes('goof') || slug.includes('crazy')) return '🤪';
  if (slug.includes('peace') || slug.includes('zen') || slug.includes('meditat') || slug.includes('chill')) return '🧘';
  if (slug.includes('relax') || slug.includes('calm') || slug.includes('nature')) return '🍃';
  if (slug.includes('hope') || slug.includes('dream') || slug.includes('wish')) return '🌈';
  if (slug.includes('party') || slug.includes('celebrat') || slug.includes('cheer')) return '🥳';
  if (slug.includes('bored') || slug.includes('meh')) return '😐';
  if (slug.includes('nervous') || slug.includes('anxious') || slug.includes('stress') || slug.includes('panic')) return '😰';
  if (slug.includes('sick') || slug.includes('unwell') || slug.includes('fever')) return '🤒';
  if (slug.includes('sad') || slug.includes('cry') || slug.includes('depress')) return '🌧️';
  if (slug.includes('angr') || slug.includes('furious') || slug.includes('rage')) return '🔥';
  if (slug.includes('work') || slug.includes('productiv') || slug.includes('focus')) return '💼';
  if (slug.includes('creat') || slug.includes('art') || slug.includes('design')) return '🎨';
  if (slug.includes('motivat') || slug.includes('hustle') || slug.includes('rocket')) return '🚀';
  if (slug.includes('proud') || slug.includes('win') || slug.includes('success')) return '🦁';
  if (slug.includes('horny') || slug.includes('spicy') || slug.includes('naughty')) return '😈';
  if (slug.includes('happy') || slug.includes('joy') || slug.includes('smile')) return '✨';
  return '✨';
}

function javaStringHashCode(str: string): number {
  let hash = 0;
  for (let i = 0; i < str.length; i++) {
    hash = (hash * 31 + str.charCodeAt(i)) | 0;
  }
  return Math.abs(hash);
}

export function pickMoodPreset(text?: string | null): MoodColorPreset {
  const key = toMoodSlug(text) || text?.trim() || 'amber';
  const index = javaStringHashCode(key) % MOOD_COLOR_PRESETS.length;
  return MOOD_COLOR_PRESETS[index];
}

export function customMoodToInfo(cm: CustomMood): MoodInfo {
  const cleanLabel =
    cm.label && cm.label.trim() && !cm.label.toLowerCase().startsWith('custom__')
      ? cm.label.trim()
      : parseMoodLabel(cm.id || cm.label);

  const preset =
    MOOD_COLOR_PRESETS.find((p) => p.hex.toLowerCase() === (cm.colorHex || '').toLowerCase()) ||
    pickMoodPreset(cleanLabel);

  const cleanEmoji = cm.emoji && cm.emoji.trim() && cm.emoji !== '✨' ? cm.emoji : suggestMoodEmoji(cleanLabel);

  return {
    value: cm.id || toMoodSlug(cleanLabel),
    emoji: cleanEmoji,
    label: cleanLabel || 'Custom',
    pillBgColor: preset.pillBgColor,
    pillTextColor: preset.pillTextColor,
    chartColor: preset.chartColor,
    isCustom: true,
  };
}

export function matchesCustomMood(cm: CustomMood, value?: string | null): boolean {
  if (!value || !value.trim()) return false;
  const v = value.trim().toLowerCase();
  if ((cm.id || '').toLowerCase() === v) return true;
  if ((cm.label || '').toLowerCase() === v) return true;
  const vSlug = toMoodSlug(value);
  if (vSlug) {
    if (toMoodSlug(cm.id) === vSlug) return true;
    if (toMoodSlug(cm.label) === vSlug) return true;
  }
  return false;
}

export function resolveMood(value?: string | null, customMoods: CustomMood[] = []): MoodInfo | null {
  if (!value || !value.trim()) return null;
  const builtIn = BUILT_IN_MOODS.find((m) => m.value.toLowerCase() === value.trim().toLowerCase());
  if (builtIn) return builtIn;

  const custom = customMoods.find((cm) => matchesCustomMood(cm, value));
  if (custom) return customMoodToInfo(custom);

  const cleanLabel = parseMoodLabel(value);
  const fallbackPreset = pickMoodPreset(cleanLabel);
  const emoji = suggestMoodEmoji(cleanLabel);
  return {
    value: value.trim(),
    emoji,
    label: cleanLabel || 'Custom',
    pillBgColor: fallbackPreset.pillBgColor,
    pillTextColor: fallbackPreset.pillTextColor,
    chartColor: fallbackPreset.chartColor,
    isCustom: true,
  };
}

export function areSameMood(moodA?: string | null, moodB?: string | null, customMoods: CustomMood[] = []): boolean {
  if (!moodA || !moodB) return moodA === moodB;
  if (moodA.toLowerCase() === moodB.toLowerCase()) return true;

  const builtInA = BUILT_IN_MOODS.find((m) => m.value.toLowerCase() === moodA.toLowerCase());
  const builtInB = BUILT_IN_MOODS.find((m) => m.value.toLowerCase() === moodB.toLowerCase());
  if (builtInA || builtInB) return builtInA?.value === builtInB?.value;

  const slugA = toMoodSlug(moodA);
  const slugB = toMoodSlug(moodB);
  if (slugA && slugA === slugB) return true;

  const customA = customMoods.find((cm) => matchesCustomMood(cm, moodA));
  const customB = customMoods.find((cm) => matchesCustomMood(cm, moodB));
  if (customA && customB) {
    return matchesCustomMood(customA, customB.id) || customA.label.toLowerCase() === customB.label.toLowerCase();
  }
  return false;
}

export function getAllAvailableMoods(customMoods: CustomMood[] = []): MoodInfo[] {
  const seenSlugs = new Set<string>(BUILT_IN_MOODS.map((m) => toMoodSlug(m.label)));
  const uniqueCustom: MoodInfo[] = [];

  for (const cm of customMoods) {
    const info = customMoodToInfo(cm);
    const slug = toMoodSlug(info.label);
    if (slug && !seenSlugs.has(slug)) {
      seenSlugs.add(slug);
      uniqueCustom.push(info);
    }
  }
  return [...BUILT_IN_MOODS, ...uniqueCustom];
}

export function parseCustomMoodsFromDoc(rawList: unknown): CustomMood[] {
  if (!Array.isArray(rawList)) return [];
  const parsed: CustomMood[] = [];
  const seenSlugs = new Set<string>();

  for (const item of rawList) {
    let cm: CustomMood | null = null;
    if (typeof item === 'object' && item !== null) {
      const obj = item as Record<string, unknown>;
      const rawId = typeof obj.id === 'string' ? obj.id : '';
      const rawLabel = typeof obj.label === 'string' ? obj.label : '';
      const rawEmoji = typeof obj.emoji === 'string' ? obj.emoji : '✨';
      const rawColor = typeof obj.colorHex === 'string' ? obj.colorHex : '';

      const cleanLabel =
        rawLabel.trim() && !rawLabel.toLowerCase().startsWith('custom__')
          ? rawLabel.trim()
          : parseMoodLabel(rawId || rawLabel);
      const id = rawId.trim() || toMoodSlug(cleanLabel);
      const emoji = rawEmoji.trim() && rawEmoji !== '✨' ? rawEmoji : suggestMoodEmoji(cleanLabel);
      const colorHex = rawColor.trim() || pickMoodPreset(cleanLabel).hex;
      if (id || cleanLabel) {
        cm = { id, label: cleanLabel || 'Custom', emoji, colorHex };
      }
    } else if (typeof item === 'string' && item.trim()) {
      const cleanLabel = parseMoodLabel(item);
      cm = {
        id: item.trim(),
        label: cleanLabel || 'Custom',
        emoji: suggestMoodEmoji(cleanLabel),
        colorHex: pickMoodPreset(cleanLabel).hex,
      };
    }

    if (cm) {
      const slug = toMoodSlug(cm.label) || cm.id.toLowerCase();
      if (!seenSlugs.has(slug)) {
        seenSlugs.add(slug);
        parsed.push(cm);
      }
    }
  }
  return parsed;
}

export function formatRelativeTime(createdAt: any): string {
  if (!createdAt) return 'just now';
  const date: Date = createdAt.toDate ? createdAt.toDate() : new Date(createdAt.seconds ? createdAt.seconds * 1000 : createdAt);
  const diff = Date.now() - date.getTime();
  const minutes = Math.floor(diff / (1000 * 60));
  const hours = Math.floor(diff / (1000 * 60 * 60));
  const days = Math.floor(diff / (1000 * 60 * 60 * 24));

  if (minutes < 1) return 'less than a minute ago';
  if (minutes < 60) return `${minutes} minute${minutes === 1 ? '' : 's'} ago`;
  if (hours < 24) return `${hours} hour${hours === 1 ? '' : 's'} ago`;
  if (days < 7) return `${days} day${days === 1 ? '' : 's'} ago`;
  return format(date, 'MMM d');
}
