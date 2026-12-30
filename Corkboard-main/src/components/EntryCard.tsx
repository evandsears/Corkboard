import React, { useMemo } from 'react';
import { Heart, Trash2 } from 'lucide-react';
import { motion } from 'motion/react';
import { CustomMood, Entry } from '../types';
import { formatRelativeTime, resolveMood } from '../lib/moods';
import { MoodPill } from './MoodPill';
import { cn } from '../lib/utils';

interface EntryCardProps {
  entry: Entry;
  customMoods?: CustomMood[];
  onEdit: (entry: Entry) => void;
  onToggleFavorite: (entry: Entry) => void;
  onDelete: (entry: Entry) => void;
  onImageClick: (image: string) => void;
  className?: string;
}

export const EntryCard = React.memo(function EntryCard({
  entry,
  customMoods = [],
  onEdit,
  onToggleFavorite,
  onDelete,
  onImageClick,
  className,
}: EntryCardProps) {
  const moodInfo = useMemo(() => resolveMood(entry.mood, customMoods), [entry.mood, customMoods]);
  const relativeTime = useMemo(() => formatRelativeTime(entry.createdAt), [entry.createdAt]);
  const isFav = entry.favorite === true;

  const borderStyle = useMemo(
    () =>
      moodInfo
        ? {
            borderWidth: '1.5px',
            borderStyle: 'solid' as const,
            borderColor: `${moodInfo.chartColor}73`, // ~45% alpha matching Android 0.45f
          }
        : undefined,
    [moodInfo]
  );

  return (
    <article
      onClick={() => onEdit(entry)}
      style={borderStyle}
      className={cn(
        'bg-md-sys-color-surface rounded-[20px] p-4 flex flex-col gap-3 shadow-xs hover:shadow-md transition-all cursor-pointer group break-inside-avoid',
        !moodInfo && 'border border-md-sys-color-surface-variant/50',
        className
      )}
    >
      {/* Header Row: Mood pill, Timestamp, Favorite, Delete */}
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 min-w-0">
          {moodInfo && <MoodPill mood={moodInfo} />}
          <span className="text-[11px] font-normal text-md-sys-color-on-surface-variant/75 truncate">
            {relativeTime}
          </span>
        </div>

        <div className="flex items-center shrink-0 select-none">
          <motion.button
            type="button"
            whileTap={{ scale: 0.85 }}
            animate={{ scale: isFav ? [1, 1.25, 1] : 1 }}
            transition={{ type: 'spring', stiffness: 400, damping: 15 }}
            onClick={(e) => {
              e.stopPropagation();
              onToggleFavorite(entry);
            }}
            className={cn(
              'w-[38px] h-[38px] flex items-center justify-center rounded-full transition-colors cursor-pointer',
              isFav
                ? 'text-[#EF4444] hover:bg-[#EF4444]/10'
                : 'text-md-sys-color-on-surface-variant/60 hover:bg-md-sys-color-surface-variant/40 hover:text-md-sys-color-on-surface'
            )}
            title={isFav ? 'Unfavorite' : 'Favorite'}
            aria-label={isFav ? 'Unfavorite' : 'Favorite'}
          >
            <Heart size={19} className={cn(isFav && 'fill-[#EF4444]')} />
          </motion.button>

          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onDelete(entry);
            }}
            className="w-[38px] h-[38px] flex items-center justify-center rounded-full text-md-sys-color-on-surface-variant/60 hover:bg-md-sys-color-error-container hover:text-md-sys-color-error transition-colors active:scale-90 cursor-pointer"
            title="Delete entry"
            aria-label="Delete entry"
          >
            <Trash2 size={19} />
          </button>
        </div>
      </div>

      {/* Text Content */}
      {entry.content && entry.content.trim().length > 0 && (
        <p className="text-[16px] leading-[24px] tracking-[0.015em] text-md-sys-color-on-background whitespace-pre-wrap py-0.5 break-words">
          {entry.content}
        </p>
      )}

      {/* Attached Photo */}
      {entry.image && (
        <div
          onClick={(e) => {
            e.stopPropagation();
            onImageClick(entry.image!);
          }}
          className="w-full h-[200px] rounded-[16px] overflow-hidden bg-md-sys-color-surface-variant/20 cursor-pointer relative"
        >
          <img
            src={entry.image}
            alt="Attached photo"
            loading="lazy"
            className="w-full h-full object-cover transition-transform duration-500 group-hover:scale-[1.03]"
          />
        </div>
      )}
    </article>
  );
});
