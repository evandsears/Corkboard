import { Entry, MoodInfo } from '../types';

export const CELL_W = 272;
export const CELL_H = 282;
export const NOTE_W = 204;

// Minimum visual breathing room between adjacent cards (accounts for washi tape overhang & ±2.8° tilt)
const CELL_INSET_X = 17; // >= 34px card-to-card horizontally
const CELL_INSET_TOP = 18; // 10px washi tape + 8px top margin
const CELL_INSET_BOTTOM = 16; // >= 24px to next card's washi tape (>= 34px card-to-card)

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

export type BoardDecorationKind = 'emoji' | 'squiggle' | 'pushpin';

export interface BoardDecorationSlot {
  key: string;
  kind: BoardDecorationKind;
  x: number;
  y: number;
  w: number;
  h: number;
  rot: number;
  variantIndex: number;
  colorIndex: number;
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

interface EntryDistribution {
  n: number;
  seed: number;
  strideY: number;
  perm: Int32Array;
}

let cachedDist: EntryDistribution | null = null;

/**
 * Computes a deterministic Fisher-Yates permutation of [0..n-1] and an optimal
 * 2D lattice stride `strideY` near sqrt(n) that maximizes the minimum Euclidean
 * distance between any two cells showing the same entry (horizontally, vertically,
 * and diagonally) across the infinite board.
 */
function getEntryDistribution(n: number, seed: number): EntryDistribution {
  if (cachedDist && cachedDist.n === n && cachedDist.seed === seed) {
    return cachedDist;
  }

  // Deterministic Fisher-Yates shuffle seeded by shuffleSeed
  const perm = new Int32Array(n);
  for (let i = 0; i < n; i++) perm[i] = i;
  for (let i = n - 1; i > 0; i--) {
    const j = hash2D(i, n, seed + 911) % (i + 1);
    const tmp = perm[i];
    perm[i] = perm[j];
    perm[j] = tmp;
  }

  // Pick strideY near sqrt(n) that maximizes minimum 2D repeat distance
  let bestStride = 1;
  if (n > 2) {
    const root = Math.sqrt(n);
    const minS = Math.max(2, Math.floor(root) - 1);
    const maxS = Math.min(n - 1, Math.ceil(root) + 2);
    const searchR = Math.min(Math.ceil(root) + 2, 12);
    let bestMinDistSq = -1;

    for (let s = minS; s <= maxS; s++) {
      let minDistSq = Infinity;
      for (let dy = 0; dy <= searchR; dy++) {
        for (let dx = -searchR; dx <= searchR; dx++) {
          if (dx === 0 && dy === 0) continue;
          if ((((dx + s * dy) % n) + n) % n === 0) {
            // Account for slight brick-row stagger on odd dy
            const adjDx = dy % 2 === 1 ? dx + 0.48 : dx;
            const d2 = adjDx * adjDx + dy * dy;
            if (d2 < minDistSq) minDistSq = d2;
          }
        }
      }
      if (minDistSq > bestMinDistSq) {
        bestMinDistSq = minDistSq;
        bestStride = s;
      }
    }
  }

  cachedDist = { n, seed, strideY: bestStride, perm };
  return cachedDist;
}

function estimateNoteHeight(entry: Entry): number {
  const len = entry.content?.trim().length ?? 0;
  const moodH = entry.mood ? 28 : 0;

  if (entry.image) {
    // 28px padding + 106px photo + 16px footer + gaps + 10px safety
    const textH = len === 0 ? 0 : len > 48 ? 54 : 36;
    return 166 + moodH + textH; // max 248px (photo + mood + 3 lines)
  }

  // 28px padding + 16px footer + gaps + 8px safety
  const textH = len === 0 ? 0 : len > 70 ? 72 : len > 32 ? 62 : 48;
  return 62 + moodH + textH; // max 162px (text + mood + 4 lines)
}

/**
 * Deterministically generates a single brick-staggered organic macro-cell slot.
 * Strictly enforces minimum horizontal & vertical card spacing across cell boundaries
 * (accounting for actual note height, washi tape overhang, and organic tilt).
 */
export function getBoardCellSlot(
  gx: number,
  gy: number,
  entries: Entry[],
  shuffleSeed: number
): BoardCellSlot {
  const n = entries.length;
  const dist = getEntryDistribution(n, shuffleSeed);
  const latticeIdx = (((gx + gy * dist.strideY) % n) + n) % n;
  const entryIdx = dist.perm[latticeIdx];
  const entry = entries[entryIdx];

  const h = estimateNoteHeight(entry);
  const rowStagger = Math.abs(gy) % 2 === 1 ? CELL_W * 0.48 : 0;

  // Strict safe insets guarantee >= 34px card-to-card horizontally and >= 24px vertically (including washi tape)
  const maxJitterX = Math.max(0, CELL_W - NOTE_W - CELL_INSET_X * 2);
  const rawJitterY = Math.max(0, CELL_H - h - CELL_INSET_TOP - CELL_INSET_BOTTOM);
  // Center excessive vertical slack on short notes so rhythm stays cohesive without huge empty gaps
  const cappedJitterY = Math.min(64, rawJitterY);
  const centerPadY = Math.floor((rawJitterY - cappedJitterY) / 2);

  const x = Math.round(
    gx * CELL_W + rowStagger + CELL_INSET_X + rand01(gx, gy, shuffleSeed, 1) * maxJitterX
  );
  const y = Math.round(
    gy * CELL_H + CELL_INSET_TOP + centerPadY + rand01(gx, gy, shuffleSeed, 2) * cappedJitterY
  );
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
 * Generates sparse, organically scattered corkboard decorations (Android emoji stickers,
 * app-palette squiggles, and 2.5D pushpins) tucked into empty breathing room between notes.
 * Collision-checked against all visible notes so they never crowd or overlap cards.
 */
export function getVisibleBoardDecorations(
  slots: BoardCellSlot[],
  shuffleSeed: number
): BoardDecorationSlot[] {
  if (slots.length === 0) return [];

  const CLEARANCE = 8;
  const decorations: BoardDecorationSlot[] = [];

  for (const slot of slots) {
    const { gx, gy } = slot;

    // Keep the board airy: only ~46% of cells spawn a decoration
    const spawnRoll = rand01(gx, gy, shuffleSeed, 11);
    if (spawnRoll > 0.46) continue;

    // Balanced mix: ~46% Android emojis, ~36% squiggles, ~18% pushpins
    const kindRoll = rand01(gx, gy, shuffleSeed, 12);
    let kind: BoardDecorationKind;
    let w: number;
    let h: number;

    if (kindRoll < 0.46) {
      kind = 'emoji';
      // 3 distinct size tiers for expressive visual contrast (34px–64px)
      const tierRoll = rand01(gx, gy, shuffleSeed, 13);
      const jitter = rand01(gx, gy, shuffleSeed, 23);
      let size: number;
      if (tierRoll < 0.35) {
        size = Math.round(34 + jitter * 6); // small: 34–40px
      } else if (tierRoll < 0.75) {
        size = Math.round(44 + jitter * 8); // medium: 44–52px
      } else {
        size = Math.round(56 + jitter * 8); // large: 56–64px
      }
      w = size;
      h = size;
    } else if (kindRoll < 0.82) {
      kind = 'squiggle';
      w = Math.round(48 + rand01(gx, gy, shuffleSeed, 13) * 14); // 48–62px
      h = Math.round(w * 0.65);
    } else {
      kind = 'pushpin';
      const size = Math.round(24 + rand01(gx, gy, shuffleSeed, 13) * 6); // 24–30px
      w = size;
      h = size;
    }

    const rowStagger = Math.abs(gy) % 2 === 1 ? CELL_W * 0.48 : 0;
    const cellLeft = gx * CELL_W + rowStagger;
    const cellTop = gy * CELL_H;

    // Pick from natural open pockets in the cell (right gutter, bottom gutter, or diagonal corner)
    const preferRight = rand01(gx, gy, shuffleSeed, 14) < 0.45;
    const candidates: Array<{ cx: number; cy: number }> = [];

    const rightSpace = cellLeft + CELL_W - (slot.x + slot.w);
    const bottomSpace = cellTop + CELL_H - (slot.y + slot.h);

    const rightPocket = {
      cx: slot.x + slot.w + Math.max(24, rightSpace * 0.6) + (rand01(gx, gy, shuffleSeed, 15) - 0.5) * 12,
      cy: slot.y + slot.h * (0.25 + rand01(gx, gy, shuffleSeed, 16) * 0.55),
    };
    const bottomPocket = {
      cx: slot.x + slot.w * (0.18 + rand01(gx, gy, shuffleSeed, 17) * 0.68),
      cy: slot.y + slot.h + Math.max(26, bottomSpace * 0.55) + (rand01(gx, gy, shuffleSeed, 18) - 0.5) * 12,
    };
    const cornerPocket = {
      cx: slot.x + slot.w + Math.max(20, rightSpace * 0.5) + (rand01(gx, gy, shuffleSeed, 24) - 0.5) * 10,
      cy: slot.y + slot.h + Math.max(20, bottomSpace * 0.45) + (rand01(gx, gy, shuffleSeed, 25) - 0.5) * 10,
    };

    if (preferRight) {
      candidates.push(rightPocket, bottomPocket, cornerPocket);
    } else {
      candidates.push(bottomPocket, rightPocket, cornerPocket);
    }

    let placed: { x: number; y: number } | null = null;
    for (const c of candidates) {
      const x = Math.round(c.cx - w / 2);
      const y = Math.round(c.cy - h / 2);

      // Ensure comfortable clearance from every visible note card
      let overlaps = false;
      for (const other of slots) {
        if (
          x < other.x + other.w + CLEARANCE &&
          x + w > other.x - CLEARANCE &&
          y < other.y + other.h + CLEARANCE &&
          y + h > other.y - CLEARANCE
        ) {
          overlaps = true;
          break;
        }
      }
      if (!overlaps) {
        placed = { x, y };
        break;
      }
    }

    if (!placed) continue;

    const rot =
      kind === 'pushpin'
        ? (rand01(gx, gy, shuffleSeed, 19) - 0.5) * 24
        : (rand01(gx, gy, shuffleSeed, 19) - 0.5) * 32;

    decorations.push({
      key: `dec-${gx},${gy}`,
      kind,
      x: placed.x,
      y: placed.y,
      w,
      h,
      rot,
      variantIndex: hash2D(gx, gy, shuffleSeed + 313) % 100,
      colorIndex: hash2D(gx, gy, shuffleSeed + 719) % 100,
    });
  }

  return decorations;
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
