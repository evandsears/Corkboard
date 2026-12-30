import React, { useEffect } from 'react';
import { createPortal } from 'react-dom';
import { Edit2, Heart, X } from 'lucide-react';
import { format } from 'date-fns';
import { AnimatePresence, motion } from 'motion/react';
import { CustomMood, Entry } from '../types';
import { formatRelativeTime, resolveMood } from '../lib/moods';
import { MoodPill } from './MoodPill';
import { cn } from '../lib/utils';

interface GalleryDetailCardDialogProps {
  entry: Entry | null;
  customMoods?: CustomMood[];
  onDismiss: () => void;
  onToggleFavorite: (entry: Entry) => void;
  onEdit: (entry: Entry) => void;
}

function getDynamicTextClasses(charCount: number): string {
  if (charCount <= 45) return 'text-2xl leading-[34px] font-medium tracking-[-0.015em]';
  if (charCount <= 110) return 'text-xl leading-[28px] font-medium tracking-[-0.01em]';
  if (charCount <= 220) return 'text-[17px] leading-[25px] font-normal';
  return 'text-[15px] leading-[22px] font-normal';
}

function formatShortDate(createdAt: any): string {
  if (!createdAt) return 'Just now';
  const date: Date = createdAt.toDate
    ? createdAt.toDate()
    : new Date(createdAt.seconds ? createdAt.seconds * 1000 : createdAt);
  return format(date, 'EEE, MMM d, yyyy');
}

export function GalleryDetailCardDialog({
  entry,
  customMoods = [],
  onDismiss,
  onToggleFavorite,
  onEdit,
}: GalleryDetailCardDialogProps) {
  useEffect(() => {
    if (!entry) return;
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [entry, onDismiss]);

  if (typeof document === 'undefined') return null;

  const moodInfo = entry ? resolveMood(entry.mood, customMoods) : null;
  const isFav = entry?.favorite === true;
  const contentText = entry?.content?.trim() || '';

  return createPortal(
    <AnimatePresence>
      {entry && (
        <div className="fixed inset-0 z-[70] flex items-center justify-center p-4 sm:p-6">
          {/* Backdrop Scrim */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            onClick={onDismiss}
            className="absolute inset-0 bg-black/75 backdrop-blur-md cursor-pointer"
          />

          {/* Keepsake Card */}
          <motion.div
            initial={{ opacity: 0, scale: 0.92, y: 24 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.94, y: 16 }}
            transition={{ type: 'spring', stiffness: 340, damping: 26 }}
            onClick={(e) => e.stopPropagation()}
            style={
              moodInfo
                ? {
                    borderWidth: '1.5px',
                    borderStyle: 'solid',
                    borderColor: `${moodInfo.chartColor}73`,
                  }
                : undefined
            }
            className={cn(
              'relative z-10 w-full max-w-lg max-h-[90vh] bg-md-sys-color-surface rounded-[28px] shadow-2xl overflow-hidden flex flex-col',
              !moodInfo && 'border border-md-sys-color-surface-variant/60'
            )}
          >
            {/* 1. Hero Image (photo posts) OR Compact Header Bar (text-only posts) */}
            {entry.image ? (
              <div className="relative w-full bg-black/10 shrink-0 overflow-hidden">
                <img
                  src={entry.image}
                  alt="Memory attachment"
                  className="w-full max-h-[54vh] object-contain mx-auto bg-black/5"
                />
                {/* Top-right dark gradient scrim for button contrast */}
                <div className="pointer-events-none absolute inset-x-0 top-0 h-20 bg-gradient-to-b from-black/50 to-transparent" />
                <button
                  type="button"
                  onClick={onDismiss}
                  className="absolute top-3 right-3 w-10 h-10 rounded-full flex items-center justify-center text-white hover:bg-black/30 transition-colors cursor-pointer"
                  aria-label="Close card"
                >
                  <X size={24} />
                </button>
              </div>
            ) : (
              <div className="relative flex items-center justify-end px-3 pt-3 pb-0 shrink-0">
                <div className="absolute left-1/2 -translate-x-1/2 top-3 w-9 h-1 rounded-full bg-md-sys-color-on-surface-variant/25" />
                <button
                  type="button"
                  onClick={onDismiss}
                  className="w-9 h-9 rounded-full flex items-center justify-center text-md-sys-color-on-surface-variant hover:bg-md-sys-color-surface-variant/30 transition-colors cursor-pointer"
                  aria-label="Close card"
                >
                  <X size={20} />
                </button>
              </div>
            )}

            {/* 2. Middle Post Content with Dynamic Typography */}
            <motion.div
              initial={{ opacity: 0, y: 12 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: 0.08, duration: 0.25 }}
              className={cn(
                'overflow-y-auto px-6',
                entry.image ? 'flex-1 py-5' : 'pt-2 pb-6'
              )}
            >
              {contentText.length > 0 ? (
                <p
                  className={cn(
                    'text-md-sys-color-on-background whitespace-pre-wrap break-words',
                    getDynamicTextClasses(contentText.length)
                  )}
                >
                  {contentText}
                </p>
              ) : (
                <div className="flex items-center gap-2 py-1 text-md-sys-color-on-surface-variant/65">
                  <span className="text-lg">✨</span>
                  <span className="italic text-[17px]">
                    A quiet memory captured without words.
                  </span>
                </div>
              )}
            </motion.div>

            {/* 3. Bottom Pinned Footer */}
            <motion.div
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: 0.14, duration: 0.25 }}
              className="px-5 pb-4 pt-2 flex items-center justify-between gap-3 border-t border-md-sys-color-surface-variant/30"
            >
              {/* Left: Mood Pill + Date */}
              <div className="flex items-center gap-2.5 min-w-0">
                {moodInfo && <MoodPill mood={moodInfo} />}
                <div className="flex flex-col min-w-0">
                  <span className="text-xs font-semibold text-md-sys-color-on-surface truncate">
                    {formatShortDate(entry.createdAt)}
                  </span>
                  <span className="text-[10px] text-md-sys-color-on-surface-variant/65 truncate">
                    {formatRelativeTime(entry.createdAt)}
                  </span>
                </div>
              </div>

              {/* Right: Favorite Heart + Edit Note Tonal Pill */}
              <div className="flex items-center gap-1.5 shrink-0">
                <motion.button
                  type="button"
                  whileTap={{ scale: 0.85 }}
                  animate={{ scale: isFav ? [1, 1.25, 1] : 1 }}
                  transition={{ type: 'spring', stiffness: 400, damping: 15 }}
                  onClick={() => onToggleFavorite(entry)}
                  className={cn(
                    'w-9 h-9 rounded-full flex items-center justify-center transition-colors cursor-pointer',
                    isFav
                      ? 'text-[#EF4444] hover:bg-[#EF4444]/10'
                      : 'text-md-sys-color-on-surface-variant/70 hover:bg-md-sys-color-surface-variant/40'
                  )}
                  aria-label="Favorite memory"
                >
                  <Heart size={20} className={cn(isFav && 'fill-[#EF4444]')} />
                </motion.button>

                <button
                  type="button"
                  onClick={() => {
                    onEdit(entry);
                    onDismiss();
                  }}
                  className="h-9 px-3.5 rounded-[16px] bg-md-sys-color-primary-container/75 hover:bg-md-sys-color-primary-container text-md-sys-color-on-primary-container text-xs font-semibold inline-flex items-center gap-1.5 transition-colors active:scale-95 cursor-pointer"
                >
                  <Edit2 size={14} />
                  <span>Edit Note</span>
                </button>
              </div>
            </motion.div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>,
    document.body
  );
}
