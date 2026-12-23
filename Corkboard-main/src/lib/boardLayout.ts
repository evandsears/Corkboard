import { Entry, MoodInfo } from '../types';

export const CELL_W = 296;
export const CELL_H = 292;
export const NOTE_W = 204;

export interface BoardCellSlot {
  key: string;
  gx: number;
  gy: number;
  entry: Entry;
  x: number;
  y: number;
  w: number;
  h: number;
  rot: number;
  tapeRot: number;
}

export interface StickyNotePalette {
  bg: string;
  text: string;
  border: string;
  tape: string;
  pillBg: string;
  shadow: string;
}

/**
 * Fast deterministic 32-bit hash for infinite 2D world cell coordinates.
 */
function hash2D(x: number, y: number, seed: number): number {
  let h =
    Math.imul(x, 374761393) ^
    Math.imul(y, 668265263) ^
    Math.imul(seed, 2147483647);
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return (h ^ (h >>> 16)) >>> 0;
}

function rand01(x: number, y: number, seed: number, salt: number): number {
  return (hash2D(x + salt * 17, y - salt * 31, seed + salt * 101) & 0xffffff) / 0x1000000;
}

function estimateNoteHeight(entry: Entry): number {
  const len = entry.content?.trim().length ?? 0;
  if (entry.image) return 244;
  if (len > 90) return 174;
  return 150;
}

/**
 * Deterministically generates a single brick-staggered organic macro-cell slot.
 * Guaranteed non-overlapping across cell boundaries with natural organic jitter and tilt.
 */
export function getBoardCellSlot(
  gx: number,
  gy: number,
  entries: Entry[],
  shuffleSeed: number
): BoardCellSlot {
  const n = entries.length;
  const baseIdx = (((gx * 7 + gy * 13) % n) + n) % n;
  const jitterSpan = Math.max(1, Math.min(5, n));
  const jitterIdx = hash2D(gx, gy, shuffleSeed) % jitterSpan;
  const entryIdx = (((baseIdx + jitterIdx * 3 + shuffleSeed) % n) + n) % n;
  const entry = entries[entryIdx];

  const h = estimateNoteHeight(entry);
  const rowStagger = Math.abs(gy) % 2 === 1 ? CELL_W * 0.48 : 0;
  const maxJitterX = CELL_W - NOTE_W - 34;
  const maxJitterY = Math.max(24, CELL_H - h - 34);

  const x = Math.round(gx * CELL_W + rowStagger + 17 + rand01(gx, gy, shuffleSeed, 1) * maxJitterX);
  const y = Math.round(gy * CELL_H + 17 + rand01(gx, gy, shuffleSeed, 2) * maxJitterY);
  const rot = (rand01(gx, gy, shuffleSeed, 3) - 0.5) * 5.6;
  const tapeRot = (rand01(gx, gy, shuffleSeed, 4) - 0.5) * 7.5;

  return {
    key: `${gx},${gy}`,
    gx,
    gy,
    entry,
    x,
    y,
    w: NOTE_W,
    h,
    rot,
    tapeRot,
  };
}

/**
 * Computes only the cells intersecting the current camera viewport (+ preload buffer).
 * Out-of-view cells are omitted so React automatically unmounts them.
 */
export function getVisibleBoardSlots(
  entries: Entry[],
  camX: number,
  camY: number,
  scale: number,
  viewportW: number,
  viewportH: number,
  shuffleSeed: number
): BoardCellSlot[] {
  if (entries.length === 0 || viewportW <= 0 || viewportH <= 0) return [];

  const buffer = 220 / scale;
  const viewLeft = -camX / scale - buffer;
  const viewTop = -camY / scale - buffer;
  const viewRight = (viewportW - camX) / scale + buffer;
  const viewBottom = (viewportH - camY) / scale + buffer;

  const minGx = Math.floor(viewLeft / CELL_W) - 1;
  const maxGx = Math.floor(viewRight / CELL_W) + 1;
  const minGy = Math.floor(viewTop / CELL_H) - 1;
  const maxGy = Math.floor(viewBottom / CELL_H) + 1;

  const slots: BoardCellSlot[] = [];
  for (let gy = minGy; gy <= maxGy; gy++) {
    for (let gx = minGx; gx <= maxGx; gx++) {
      slots.push(getBoardCellSlot(gx, gy, entries, shuffleSeed));
    }
  }
  return slots;
}

/**
 * Returns M3 Expressive light/dark sticky note surface, ink, border, and translucent washi tape colors.
 * Works seamlessly for all built-in moods, custom moods, and entries with no mood logged.
 */
export function getStickyNotePalette(
  moodInfo: MoodInfo | null,
  isDark: boolean
): StickyNotePalette {
  if (!moodInfo) {
    return isDark
      ? {
          bg: '#2B221D',
          text: '#EDE0D9',
          border: 'rgba(230, 190, 174, 0.16)',
          tape: 'rgba(255, 181, 154, 0.24)',
          pillBg: 'rgba(255, 255, 255, 0.09)',
          shadow: '0 4px 14px -2px rgba(0, 0, 0, 0.45), 0 1px 3px rgba(0, 0, 0, 0.30)',
        }
      : {
          bg: '#FFFDFB',
          text: '#221A16',
          border: 'rgba(118, 87, 74, 0.18)',
          tape: 'rgba(156, 65, 20, 0.24)',
          pillBg: 'rgba(255, 255, 255, 0.65)',
          shadow: '0 4px 12px -2px rgba(68, 38, 14, 0.12), 0 1px 3px rgba(68, 38, 14, 0.08)',
        };
  }

  if (isDark) {
    return {
      bg: `color-mix(in srgb, ${moodInfo.chartColor} 20%, #221914)`,
      text: `color-mix(in srgb, ${moodInfo.chartColor} 38%, #F7EFEA)`,
      border: `color-mix(in srgb, ${moodInfo.chartColor} 28%, transparent)`,
      tape: `color-mix(in srgb, ${moodInfo.chartColor} 34%, transparent)`,
      pillBg: 'rgba(255, 255, 255, 0.09)',
      shadow: '0 4px 14px -2px rgba(0, 0, 0, 0.48), 0 1px 3px rgba(0, 0, 0, 0.32)',
    };
  }

  return {
    bg: moodInfo.pillBgColor,
    text: moodInfo.pillTextColor,
    border: `color-mix(in srgb, ${moodInfo.chartColor} 28%, transparent)`,
    tape: `color-mix(in srgb, ${moodInfo.chartColor} 44%, transparent)`,
    pillBg: 'rgba(255, 255, 255, 0.65)',
    shadow: '0 4px 12px -2px rgba(68, 38, 14, 0.12), 0 1px 3px rgba(68, 38, 14, 0.08)',
  };
}
