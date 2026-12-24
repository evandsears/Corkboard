import React from 'react';
import { Heart } from 'lucide-react';
import { CustomMood } from '../types';
import { formatRelativeTime, resolveMood } from '../lib/moods';
import { BoardCellSlot, getStickyNotePalette } from '../lib/boardLayout';

export type ShuffleAnimPhase = 'idle' | 'gather' | 'burst-prep' | 'burst';

interface StickyNoteProps {
  slot: BoardCellSlot;
  index: number;
  customMoods: CustomMood[];
  isDark: boolean;
  shufflePhase: ShuffleAnimPhase;
  centerWorldX: number;
  centerWorldY: number;
  prefersReducedMotion: boolean;
}

const WASHI_TAPE_CLIP =
  'polygon(0% 8%, 4% 0%, 96% 0%, 100% 10%, 98% 35%, 100% 65%, 97% 94%, 94% 100%, 5% 100%, 1% 88%, 3% 55%, 0% 25%)';

export const StickyNote = React.memo(function StickyNote({
  slot,
  index,
  customMoods,
  isDark,
  shufflePhase,
  centerWorldX,
  centerWorldY,
  prefersReducedMotion,
}: StickyNoteProps) {
  const { entry, x, y, w, h, rot, tapeRot } = slot;
  const moodInfo = entry.mood ? resolveMood(entry.mood, customMoods) : null;
  const palette = getStickyNotePalette(moodInfo, isDark);
  const isFav = entry.favorite === true;
  const contentText = entry.content?.trim() || '';

  let transform = `rotate(${rot}deg)`;
  let transition = 'transform 240ms cubic-bezier(0.2, 0.9, 0.3, 1.15), box-shadow 200ms ease';
  let opacity = 1;
  let zIndex: number | undefined;

  if (!prefersReducedMotion) {
    if (shufflePhase === 'gather') {
      const dx = centerWorldX - w / 2 - x;
      const dy = centerWorldY - h / 2 - y;
      const fanAngle = ((index % 7) - 3) * 3.2;
      const delay = (index % 5) * 12;
      transform = `translate3d(${dx}px, ${dy}px, 0) rotate(${fanAngle}deg) scale(0.84)`;
      transition = `transform 300ms cubic-bezier(0.32, 0.94, 0.24, 1) ${delay}ms, box-shadow 260ms ease`;
      zIndex = 50 + index;
    } else if (shufflePhase === 'burst-prep') {
      const dx = centerWorldX - w / 2 - x;
      const dy = centerWorldY - h / 2 - y;
      const fanAngle = ((index % 7) - 3) * 3.2;
      transform = `translate3d(${dx}px, ${dy}px, 0) rotate(${fanAngle}deg) scale(0.82)`;
      transition = 'none';
      opacity = 0.92;
      zIndex = 50 + index;
    } else if (shufflePhase === 'burst') {
      const dist = Math.hypot(x + w / 2 - centerWorldX, y + h / 2 - centerWorldY);
      const stagger = Math.min(75, Math.round(dist * 0.09));
      transform = `translate3d(0px, 0px, 0) rotate(${rot}deg) scale(1)`;
      transition = `transform 560ms cubic-bezier(0.22, 1.24, 0.36, 1) ${stagger}ms, opacity 240ms ease ${stagger}ms, box-shadow 300ms ease`;
      opacity = 1;
    }
  }

  const lineCount = contentText ? contentText.split('\n').length : 0;
  const textSizeClass = (() => {
    const len = contentText.length;
    if (entry.image) {
      if (len <= 32 && lineCount <= 1) {
        return 'text-[14px] leading-snug font-medium';
      }
      return 'text-[12.5px] leading-snug font-normal';
    }
    if (len <= 32 && lineCount <= 2) {
      return 'text-[19px] leading-[1.22] font-medium tracking-[-0.01em]';
    }
    if (len <= 70 && lineCount <= 3) {
      return 'text-[15.5px] leading-[1.3] font-normal tracking-[-0.005em]';
    }
    return 'text-[12.5px] leading-snug font-normal';
  })();

  return (
    <article
      data-board-note-id={entry.id}
      style={{
        position: 'absolute',
        left: `${x}px`,
        top: `${y}px`,
        width: `${w}px`,
        backgroundColor: palette.bg,
        color: palette.text,
        border: `1px solid ${palette.border}`,
        boxShadow: palette.shadow,
        transform,
        transition,
        opacity,
        zIndex,
        willChange: 'transform',
      }}
      className="group rounded-[18px] p-3.5 flex flex-col gap-2 cursor-pointer select-none hover:z-40"
    >
      {/* Translucent Washi Tape Strip */}
      <div
        aria-hidden="true"
        style={{
          position: 'absolute',
          top: '-10px',
          left: '50%',
          width: '58px',
          height: '18px',
          borderRadius: '3px',
          background: palette.tape,
          transform: `translateX(-50%) rotate(${tapeRot}deg)`,
          clipPath: WASHI_TAPE_CLIP,
          backdropFilter: 'blur(2px)',
          pointerEvents: 'none',
        }}
      />

      {/* Optional Mood Pill (only if logged) */}
      {moodInfo && (
        <div className="flex items-center pt-0.5">
          <span
            style={{ background: palette.pillBg }}
            className="inline-flex items-center gap-1 text-[11px] font-bold px-2 py-0.5 rounded-full max-w-full truncate"
          >
            <span className="shrink-0">{moodInfo.emoji}</span>
            <span className="truncate">{moodInfo.label}</span>
          </span>
        </div>
      )}

      {/* Optional Photo Attachment */}
      {entry.image && (
        <div className="rounded-xl overflow-hidden border border-black/10 bg-black/5">
          <img
            src={entry.image}
            alt="Memory"
            loading="lazy"
            draggable={false}
            className="w-full h-[104px] object-cover block pointer-events-none"
          />
        </div>
      )}

      {/* Note Text */}
      {contentText.length > 0 && (
        <p
          className={`${textSizeClass} ${
            entry.image ? 'line-clamp-3' : 'line-clamp-4'
          } break-words whitespace-pre-wrap ${
            moodInfo || entry.image ? '' : 'pt-1'
          }`}
        >
          {contentText}
        </p>
      )}

      {/* Footer Row: Relative Timestamp + Optional Favorite Heart */}
      <div className="flex items-center justify-between gap-2">
        <span className="text-[11px] opacity-60 font-medium">
          {formatRelativeTime(entry.createdAt)}
        </span>
        {isFav && (
          <Heart
            size={13}
            className="shrink-0 text-[#EF4444] fill-[#EF4444]"
            aria-label="Favorited"
          />
        )}
      </div>
    </article>
  );
});
