import React, { useState } from 'react';
import { BoardDecorationSlot } from '../lib/boardLayout';
import { ShuffleAnimPhase } from './StickyNote';

interface BoardDecorationProps {
  slot: BoardDecorationSlot;
  isDark: boolean;
  shufflePhase: ShuffleAnimPhase;
  prefersReducedMotion: boolean;
}

/**
 * Curated mix of the latest Android Noto Color Emojis (Unicode 16.0 & 17.0)
 * and popular expressive/journaling favorites, served directly from Google's
 * official Noto Color Emoji CDN so they render as authentic Android emojis everywhere.
 */
const ANDROID_EMOJI_STICKERS: ReadonlyArray<{ code: string; label: string }> = [
  // Unicode 16.0 & 17.0 latest Android Noto hits
  { code: '1fae9', label: 'Face with bags under eyes' },
  { code: '1fadf', label: 'Paint splatter' },
  { code: '1faea', label: 'Distorted face' },
  { code: '1faef', label: 'Fight cloud' },
  { code: '1fa8e', label: 'Treasure chest' },
  // Popular aesthetic & journaling Android Noto favorites
  { code: '1fae0', label: 'Melting face' },
  { code: '1f979', label: 'Face holding back tears' },
  { code: '1fae7', label: 'Bubbles' },
  { code: '1faa9', label: 'Mirror ball' },
  { code: '1f380', label: 'Ribbon bow' },
  { code: '2728', label: 'Sparkles' },
  { code: '1f340', label: 'Four leaf clover' },
  { code: '2615', label: 'Coffee' },
  { code: '1f338', label: 'Cherry blossom' },
  { code: '1f98b', label: 'Butterfly' },
];

// App Material 3 palette accents for squiggles & pushpins
const LIGHT_PALETTE = [
  '#9C4114', // primary terracotta
  '#D96B38', // warm coral-terracotta
  '#76574A', // secondary warm brown
  '#7E7538', // tertiary olive gold
  '#C48B3B', // warm ochre
];

const DARK_PALETTE = [
  '#FFB59A', // primary peach
  '#E58E6B', // soft terracotta
  '#E6BEAE', // secondary sand
  '#D2C895', // tertiary soft gold
  '#F0A88C', // warm apricot
];

function SquiggleArt({
  variantIndex,
  color,
}: {
  variantIndex: number;
  color: string;
}) {
  const variant = variantIndex % 5;

  switch (variant) {
    case 0:
      // Gentle hand-drawn wave
      return (
        <svg viewBox="0 0 60 36" className="w-full h-full overflow-visible">
          <path
            d="M 6 20 C 13 8, 21 30, 30 18 C 39 6, 47 28, 54 16"
            fill="none"
            stroke={color}
            strokeWidth="5.2"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      );
    case 1:
      // Playful curlicue loop
      return (
        <svg viewBox="0 0 60 36" className="w-full h-full overflow-visible">
          <path
            d="M 6 26 C 17 26, 26 9, 19 8 C 12 7, 14 26, 28 24 C 38 22, 44 12, 54 15"
            fill="none"
            stroke={color}
            strokeWidth="4.8"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      );
    case 2:
      // Rounded zig-zag doodle
      return (
        <svg viewBox="0 0 60 36" className="w-full h-full overflow-visible">
          <path
            d="M 7 25 L 17 11 L 28 24 L 39 10 L 52 22"
            fill="none"
            stroke={color}
            strokeWidth="5"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      );
    case 3:
      // Double-arc scallop squiggle
      return (
        <svg viewBox="0 0 60 36" className="w-full h-full overflow-visible">
          <path
            d="M 7 24 Q 18 6, 30 22 T 53 16"
            fill="none"
            stroke={color}
            strokeWidth="5.2"
            strokeLinecap="round"
          />
          <circle cx="53" cy="26" r="2.8" fill={color} />
        </svg>
      );
    default:
      // Little coiled spring / spiral
      return (
        <svg viewBox="0 0 56 36" className="w-full h-full overflow-visible">
          <path
            d="M 28 18 C 28 13, 35 13, 35 18 C 35 24, 24 25, 22 18 C 20 10, 32 7, 39 13 C 45 18, 41 28, 31 29"
            fill="none"
            stroke={color}
            strokeWidth="4.5"
            strokeLinecap="round"
          />
        </svg>
      );
  }
}

function PushpinArt({
  color,
  isDark,
  idSuffix,
}: {
  color: string;
  isDark: boolean;
  idSuffix: string;
}) {
  const gradId = `pin-grad-${idSuffix}`;
  return (
    <svg viewBox="0 0 28 28" className="w-full h-full overflow-visible">
      <defs>
        <radialGradient id={gradId} cx="35%" cy="30%" r="65%">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.65" />
          <stop offset="35%" stopColor={color} stopOpacity="1" />
          <stop offset="100%" stopColor="#2A140B" stopOpacity="0.45" />
        </radialGradient>
      </defs>
      {/* Cast shadow on corkboard */}
      <ellipse
        cx="16"
        cy="17.5"
        rx="8.5"
        ry="7.5"
        fill={isDark ? 'rgba(0,0,0,0.52)' : 'rgba(68, 38, 14, 0.24)'}
      />
      {/* Metallic needle tip */}
      <line
        x1="14"
        y1="14"
        x2="18.5"
        y2="20"
        stroke={isDark ? '#D7C2B9' : '#85736B'}
        strokeWidth="2"
        strokeLinecap="round"
      />
      {/* Base pin rim */}
      <circle cx="13" cy="13" r="8.5" fill={color} />
      {/* 2.5D glossy dome highlight */}
      <circle cx="13" cy="13" r="8.5" fill={`url(#${gradId})`} />
      {/* Inner recessed top cap */}
      <circle
        cx="12.2"
        cy="12.2"
        r="4.2"
        fill="none"
        stroke="rgba(255,255,255,0.35)"
        strokeWidth="1.2"
      />
      <circle cx="10.5" cy="10.2" r="1.7" fill="rgba(255,255,255,0.75)" />
    </svg>
  );
}

export const BoardDecoration = React.memo(function BoardDecoration({
  slot,
  isDark,
  shufflePhase,
  prefersReducedMotion,
}: BoardDecorationProps) {
  const [imgFailed, setImgFailed] = useState(false);

  if (slot.kind === 'emoji' && imgFailed) return null;

  const palette = isDark ? DARK_PALETTE : LIGHT_PALETTE;
  const color = palette[slot.colorIndex % palette.length];
  const stickerFilter = isDark
    ? 'url(#board-sticker-dark)'
    : 'url(#board-sticker-light)';

  const isHiddenDuringShuffle =
    !prefersReducedMotion &&
    (shufflePhase === 'gather' || shufflePhase === 'burst-prep');

  const scale = isHiddenDuringShuffle ? 0.55 : 1;
  const opacity = isHiddenDuringShuffle ? 0 : 1;

  return (
    <div
      aria-hidden="true"
      style={{
        position: 'absolute',
        left: `${slot.x}px`,
        top: `${slot.y}px`,
        width: `${slot.w}px`,
        height: `${slot.h}px`,
        transform: `rotate(${slot.rot}deg) scale(${scale})`,
        opacity,
        transition: prefersReducedMotion
          ? 'none'
          : 'transform 320ms cubic-bezier(0.22, 1.24, 0.36, 1), opacity 220ms ease',
        pointerEvents: 'none',
        userSelect: 'none',
      }}
    >
      {slot.kind === 'emoji' && (() => {
        const emoji =
          ANDROID_EMOJI_STICKERS[slot.variantIndex % ANDROID_EMOJI_STICKERS.length];
        return (
          <img
            src={`https://fonts.gstatic.com/s/e/notoemoji/latest/${emoji.code}/emoji.svg`}
            alt=""
            loading="lazy"
            draggable={false}
            onError={() => setImgFailed(true)}
            style={{
              width: '100%',
              height: '100%',
              objectFit: 'contain',
              filter: stickerFilter,
            }}
          />
        );
      })()}

      {slot.kind === 'squiggle' && (
        <div
          style={{
            width: '100%',
            height: '100%',
            filter: stickerFilter,
          }}
        >
          <SquiggleArt variantIndex={slot.variantIndex} color={color} />
        </div>
      )}

      {slot.kind === 'pushpin' && (
        <PushpinArt
          color={color}
          isDark={isDark}
          idSuffix={slot.key.replace(/[^a-zA-Z0-9_-]/g, '_')}
        />
      )}
    </div>
  );
});
