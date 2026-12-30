import React, { useState, useMemo, useEffect, useCallback } from 'react';
import { createPortal } from 'react-dom';
import { deleteDoc, doc, updateDoc } from 'firebase/firestore';
import { db, auth } from '../firebase';
import { CustomMood, Entry } from '../types';
import { format } from 'date-fns';
import { SlidersHorizontal, X, Calendar, Check } from 'lucide-react';
import { cn } from '../lib/utils';
import { AnimatePresence, motion } from 'motion/react';
import { areSameMood, getAllAvailableMoods, resolveMood } from '../lib/moods';
import { EntryCard } from './EntryCard';
import { DeleteConfirmDialog } from './DeleteConfirmDialog';
import { ImageViewerDialog } from './ImageViewerDialog';

interface FeedProps {
  entries: Entry[];
  allEntries?: Entry[];
  customMoods?: CustomMood[];
  loading: boolean;
  onEdit: (entry: Entry) => void;
  hasMore?: boolean;
  onLoadMore?: () => void;
}

function useColumnCount() {
  const [cols, setCols] = useState(1);
  useEffect(() => {
    const update = () => {
      if (window.innerWidth >= 1200) setCols(3);
      else if (window.innerWidth >= 720) setCols(2);
      else setCols(1);
    };
    update();
    window.addEventListener('resize', update);
    return () => window.removeEventListener('resize', update);
  }, []);
  return cols;
}

export function Feed({
  entries,
  allEntries,
  customMoods = [],
  loading,
  onEdit,
  hasMore,
  onLoadMore,
}: FeedProps) {
  const [entryToDelete, setEntryToDelete] = useState<Entry | null>(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const [expandedImage, setExpandedImage] = useState<string | null>(null);

  const [filterMonth, setFilterMonth] = useState<string>('all');
  const [filterMood, setFilterMood] = useState<string | null>(null);
  const [filterPhotosOnly, setFilterPhotosOnly] = useState<boolean>(false);
  const [filterFavoritesOnly, setFilterFavoritesOnly] = useState<boolean>(false);
  const [isFilterPanelOpen, setIsFilterPanelOpen] = useState<boolean>(false);

  const columnCount = useColumnCount();
  const loaderRef = React.useRef<HTMLDivElement>(null);

  const allMoodOptions = useMemo(() => getAllAvailableMoods(customMoods), [customMoods]);

  const activeFiltersCount = useMemo(() => {
    let count = 0;
    if (filterMonth !== 'all') count++;
    if (filterMood !== null) count++;
    if (filterPhotosOnly) count++;
    if (filterFavoritesOnly) count++;
    return count;
  }, [filterMonth, filterMood, filterPhotosOnly, filterFavoritesOnly]);

  const clearAllFilters = () => {
    setFilterMonth('all');
    setFilterMood(null);
    setFilterPhotosOnly(false);
    setFilterFavoritesOnly(false);
  };

  const availableMonths = useMemo(() => {
    const map = new Map<string, string>();
    const source = allEntries || entries;
    source.forEach((e) => {
      if (e.createdAt) {
        const d = e.createdAt.toDate();
        map.set(format(d, 'yyyy-MM'), format(d, 'MMMM yyyy'));
      }
    });
    return Array.from(map.entries())
      .map(([value, label]) => ({ value, label }))
      .sort((a, b) => b.value.localeCompare(a.value));
  }, [allEntries, entries]);

  // Android uses full entries stream for filtering & stats
  const sourceEntries = allEntries && allEntries.length >= entries.length ? allEntries : entries;

  const filteredEntries = useMemo(() => {
    const base = activeFiltersCount > 0 ? sourceEntries : entries;
    return base.filter((e) => {
      if (filterMonth !== 'all') {
        if (!e.createdAt) return false;
        if (format(e.createdAt.toDate(), 'yyyy-MM') !== filterMonth) return false;
      }
      if (filterMood !== null) {
        if (!e.mood || !areSameMood(e.mood, filterMood, customMoods)) return false;
      }
      if (filterPhotosOnly && (!e.image || !e.image.trim())) return false;
      if (filterFavoritesOnly && e.favorite !== true) return false;
      return true;
    });
  }, [entries, sourceEntries, activeFiltersCount, filterMonth, filterMood, filterPhotosOnly, filterFavoritesOnly, customMoods]);

  useEffect(() => {
    if (loading || !onLoadMore || !hasMore || activeFiltersCount > 0) return;
    const currentRef = loaderRef.current;
    if (!currentRef) return;

    const observer = new IntersectionObserver(
      (obsEntries) => {
        if (obsEntries[0]?.isIntersecting) {
          onLoadMore();
        }
      },
      { threshold: 0.05, rootMargin: '240px' }
    );

    observer.observe(currentRef);
    return () => {
      observer.disconnect();
    };
  }, [onLoadMore, hasMore, loading, filteredEntries.length, activeFiltersCount]);

  const { totalPosts, totalPhotos, totalMoods } = useMemo(() => {
    let photos = 0;
    const distinctMoods = new Set<string>();
    for (const e of sourceEntries) {
      if (e.image && e.image.trim().length > 0) photos++;
      if (e.mood) distinctMoods.add(e.mood);
    }
    return {
      totalPosts: sourceEntries.length,
      totalPhotos: photos,
      totalMoods: distinctMoods.size,
    };
  }, [sourceEntries]);

  // Distribute items across columns in reading order (like Android LazyVerticalStaggeredGrid)
  const columns = useMemo(() => {
    const buckets: Entry[][] = Array.from({ length: columnCount }, () => []);
    filteredEntries.forEach((entry, idx) => {
      buckets[idx % columnCount].push(entry);
    });
    return buckets;
  }, [filteredEntries, columnCount]);

  const toggleFavorite = useCallback(async (entry: Entry) => {
    if (!auth.currentUser) return;
    try {
      const entryRef = doc(db, 'users', auth.currentUser.uid, 'entries', entry.id);
      await updateDoc(entryRef, { favorite: !entry.favorite });
    } catch (error) {
      console.error('Error toggling favorite:', error);
    }
  }, []);

  const handleDeleteClick = useCallback((entry: Entry) => {
    setEntryToDelete(entry);
  }, []);

  const handleImageClick = useCallback((img: string) => {
    setExpandedImage(img);
  }, []);

  const confirmDelete = async () => {
    if (!auth.currentUser || !entryToDelete) return;
    setIsDeleting(true);
    try {
      await deleteDoc(doc(db, 'users', auth.currentUser.uid, 'entries', entryToDelete.id));
      setEntryToDelete(null);
    } catch (error) {
      console.error('Error deleting entry:', error);
      alert(error instanceof Error ? `Failed to delete entry: ${error.message}` : 'Failed to delete entry.');
    } finally {
      setIsDeleting(false);
    }
  };

  if (loading) {
    return (
      <div className="flex flex-col gap-4 pb-24 animate-pulse">
        {/* Stats Card Skeleton */}
        <div className="flex justify-evenly items-center bg-md-sys-color-surface rounded-[24px] py-[18px] border border-md-sys-color-surface-variant/50">
          {[1, 2, 3].map((i) => (
            <React.Fragment key={i}>
              {i > 1 && <div className="w-px h-7 bg-md-sys-color-surface-variant/60" />}
              <div className="flex flex-col items-center gap-2 flex-1">
                <div className="h-8 w-10 bg-md-sys-color-surface-variant/50 rounded-lg" />
                <div className="h-2.5 w-12 bg-md-sys-color-surface-variant/30 rounded" />
              </div>
            </React.Fragment>
          ))}
        </div>

        {/* Filter Row Skeleton */}
        <div className="flex items-center justify-between">
          <div className="h-8 w-24 bg-md-sys-color-surface-variant/40 rounded-[20px]" />
          <div className="h-3 w-20 bg-md-sys-color-surface-variant/30 rounded" />
        </div>

        {/* Masonry Skeleton Cards */}
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-[18px]">
          {[1, 2, 3, 4].map((i) => (
            <div
              key={i}
              className="bg-md-sys-color-surface p-4 rounded-[20px] border border-md-sys-color-surface-variant/50 flex flex-col gap-3"
            >
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <div className="h-6 w-16 bg-md-sys-color-primary-container/40 rounded-full" />
                  <div className="h-3 w-20 bg-md-sys-color-surface-variant/35 rounded" />
                </div>
                <div className="flex gap-1">
                  <div className="h-8 w-8 bg-md-sys-color-surface-variant/25 rounded-full" />
                  <div className="h-8 w-8 bg-md-sys-color-surface-variant/25 rounded-full" />
                </div>
              </div>
              <div className="flex flex-col gap-2 py-1">
                <div className="h-4 w-[92%] bg-md-sys-color-surface-variant/40 rounded" />
                <div className="h-4 w-[72%] bg-md-sys-color-surface-variant/40 rounded" />
              </div>
              {i === 2 && (
                <div className="h-[180px] w-full bg-md-sys-color-surface-variant/25 rounded-[16px]" />
              )}
            </div>
          ))}
        </div>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-[18px] pb-24">
      {/* Summary Stats Card (Matching Android SummaryStatsCard) */}
      <div className="w-full bg-md-sys-color-surface rounded-[24px] py-[18px] px-4 shadow-xs border border-md-sys-color-surface-variant/50 flex items-center justify-evenly">
        <div className="flex-1 flex flex-col items-center gap-0.5">
          <span className="text-[32px] leading-none font-display text-md-sys-color-primary">
            {totalPosts}
          </span>
          <span className="text-[10px] font-bold tracking-[1px] text-md-sys-color-on-surface-variant/80 uppercase">
            POSTS
          </span>
        </div>

        <div className="w-px h-7 bg-md-sys-color-surface-variant/60 shrink-0" />

        <div className="flex-1 flex flex-col items-center gap-0.5">
          <span className="text-[32px] leading-none font-display text-md-sys-color-primary">
            {totalPhotos}
          </span>
          <span className="text-[10px] font-bold tracking-[1px] text-md-sys-color-on-surface-variant/80 uppercase">
            PHOTOS
          </span>
        </div>

        <div className="w-px h-7 bg-md-sys-color-surface-variant/60 shrink-0" />

        <div className="flex-1 flex flex-col items-center gap-0.5">
          <span className="text-[32px] leading-none font-display text-md-sys-color-primary">
            {totalMoods}
          </span>
          <span className="text-[10px] font-bold tracking-[1px] text-md-sys-color-on-surface-variant/80 uppercase">
            MOODS
          </span>
        </div>
      </div>

      {/* Filters Pill Row */}
      <div className="flex flex-col gap-2">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setIsFilterPanelOpen(true)}
              className={cn(
                'inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-[20px] text-xs font-bold border transition-all active:scale-95 cursor-pointer',
                activeFiltersCount > 0
                  ? 'bg-md-sys-color-primary text-md-sys-color-on-primary border-md-sys-color-primary shadow-xs'
                  : 'bg-md-sys-color-surface text-md-sys-color-on-surface border-md-sys-color-surface-variant hover:bg-md-sys-color-surface-variant/25'
              )}
            >
              <SlidersHorizontal size={14} />
              <span>{activeFiltersCount > 0 ? `Filters (${activeFiltersCount})` : 'Filters'}</span>
            </button>

            {activeFiltersCount > 0 && (
              <button
                type="button"
                onClick={clearAllFilters}
                className="text-[11px] font-bold text-md-sys-color-primary hover:underline px-2 py-1 rounded-lg cursor-pointer"
              >
                Reset
              </button>
            )}
          </div>

          <span className="text-[10px] font-bold tracking-[1px] uppercase text-md-sys-color-on-surface-variant/60">
            {activeFiltersCount > 0 ? `FILTERED (${filteredEntries.length})` : 'SHOWING ALL'}
          </span>
        </div>

        {/* Active Filter Badges */}
        {activeFiltersCount > 0 && (
          <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar py-0.5">
            {filterMood && (() => {
              const info = resolveMood(filterMood, customMoods);
              return (
                <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold bg-md-sys-color-primary-container/40 text-md-sys-color-on-primary-container border border-md-sys-color-primary/30 shrink-0">
                  <span>{info?.emoji || '✨'}</span>
                  <span>{info?.label || filterMood}</span>
                  <button
                    type="button"
                    onClick={() => setFilterMood(null)}
                    className="ml-0.5 hover:opacity-70 cursor-pointer"
                  >
                    <X size={12} />
                  </button>
                </span>
              );
            })()}
            {filterPhotosOnly && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold bg-md-sys-color-primary-container/40 text-md-sys-color-on-primary-container border border-md-sys-color-primary/30 shrink-0">
                <span>📸 Photos Only</span>
                <button
                  type="button"
                  onClick={() => setFilterPhotosOnly(false)}
                  className="ml-0.5 hover:opacity-70 cursor-pointer"
                >
                  <X size={12} />
                </button>
              </span>
            )}
            {filterFavoritesOnly && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold bg-red-500/10 text-red-500 border border-red-500/30 shrink-0">
                <span>❤️ Favorites</span>
                <button
                  type="button"
                  onClick={() => setFilterFavoritesOnly(false)}
                  className="ml-0.5 hover:opacity-70 cursor-pointer"
                >
                  <X size={12} />
                </button>
              </span>
            )}
            {filterMonth !== 'all' && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold bg-md-sys-color-primary-container/40 text-md-sys-color-on-primary-container border border-md-sys-color-primary/30 shrink-0">
                <Calendar size={11} />
                <span>{availableMonths.find((m) => m.value === filterMonth)?.label || filterMonth}</span>
                <button
                  type="button"
                  onClick={() => setFilterMonth('all')}
                  className="ml-0.5 hover:opacity-70 cursor-pointer"
                >
                  <X size={12} />
                </button>
              </span>
            )}
          </div>
        )}
      </div>

      {/* Empty State vs Masonry Feed Grid */}
      {filteredEntries.length === 0 ? (
        <div className="w-full py-14 flex flex-col items-center justify-center text-center gap-2">
          <span className="text-[42px] leading-none mb-1">📌</span>
          <h3 className="text-lg font-semibold text-md-sys-color-on-background">
            {sourceEntries.length === 0 ? 'No entries yet' : 'No matching entries'}
          </h3>
          <p className="text-[13px] text-md-sys-color-on-surface-variant max-w-xs">
            {sourceEntries.length === 0
              ? 'Tap the + button to create your first reflection.'
              : 'Try adjusting or clearing your filters.'}
          </p>
          {activeFiltersCount > 0 && (
            <button
              type="button"
              onClick={clearAllFilters}
              className="mt-3 px-4 py-2 rounded-full bg-md-sys-color-primary-container text-md-sys-color-on-primary-container text-xs font-bold hover:opacity-90 transition-opacity cursor-pointer"
            >
              Reset All Filters
            </button>
          )}
        </div>
      ) : (
        <div className="grid gap-[18px] items-start" style={{ gridTemplateColumns: `repeat(${columnCount}, minmax(0, 1fr))` }}>
          {columns.map((colEntries, colIdx) => (
            <div key={colIdx} className="flex flex-col gap-[18px] min-w-0">
              {colEntries.map((entry) => (
                <EntryCard
                  key={entry.id}
                  entry={entry}
                  customMoods={customMoods}
                  onEdit={onEdit}
                  onToggleFavorite={toggleFavorite}
                  onDelete={handleDeleteClick}
                  onImageClick={handleImageClick}
                />
              ))}
            </div>
          ))}
        </div>
      )}

      {/* Infinite Scroll Loader */}
      {hasMore && activeFiltersCount === 0 && (
        <div ref={loaderRef} className="w-full py-6 flex items-center justify-center">
          <button
            type="button"
            onClick={onLoadMore}
            className="flex items-center gap-1.5 text-xs font-medium text-md-sys-color-on-surface-variant hover:text-md-sys-color-primary transition-colors cursor-pointer px-4 py-2 rounded-full"
          >
            <span className="w-1.5 h-1.5 bg-md-sys-color-primary rounded-full animate-bounce" style={{ animationDelay: '0ms' }} />
            <span className="w-1.5 h-1.5 bg-md-sys-color-primary rounded-full animate-bounce" style={{ animationDelay: '150ms' }} />
            <span className="w-1.5 h-1.5 bg-md-sys-color-primary rounded-full animate-bounce" style={{ animationDelay: '300ms' }} />
            <span className="ml-1.5">Loading more memories...</span>
          </button>
        </div>
      )}

      {/* Filter Modal / Bottom Sheet */}
      {typeof document !== 'undefined' &&
        createPortal(
          <AnimatePresence>
            {isFilterPanelOpen && (
              <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center p-0 sm:p-4">
                <motion.div
                  initial={{ opacity: 0 }}
                  animate={{ opacity: 1 }}
                  exit={{ opacity: 0 }}
                  onClick={() => setIsFilterPanelOpen(false)}
                  className="absolute inset-0 bg-black/45 backdrop-blur-xs cursor-pointer"
                />
                <motion.div
                  initial={{ y: 40, opacity: 0 }}
                  animate={{ y: 0, opacity: 1 }}
                  exit={{ y: 40, opacity: 0 }}
                  transition={{ type: 'spring', stiffness: 360, damping: 28 }}
                  onClick={(e) => e.stopPropagation()}
                  className="relative z-10 w-full max-w-lg bg-md-sys-color-surface rounded-t-[28px] sm:rounded-[28px] p-6 shadow-2xl border border-md-sys-color-surface-variant/40 max-h-[85vh] flex flex-col gap-4 overflow-y-auto"
                >
                  <div className="flex items-center justify-between">
                    <h3 className="text-lg font-bold text-md-sys-color-on-surface">
                      Filter Entries
                    </h3>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={clearAllFilters}
                        className="text-xs font-bold text-md-sys-color-primary hover:underline px-2 py-1 cursor-pointer"
                      >
                        Reset All
                      </button>
                      <button
                        type="button"
                        onClick={() => setIsFilterPanelOpen(false)}
                        className="w-8 h-8 rounded-full flex items-center justify-center text-md-sys-color-on-surface-variant hover:bg-md-sys-color-surface-variant/40 cursor-pointer"
                      >
                        <X size={18} />
                      </button>
                    </div>
                  </div>

                  {/* BY MOOD */}
                  <div className="flex flex-col gap-2">
                    <span className="text-[10px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant">
                      BY MOOD
                    </span>
                    <div className="flex flex-wrap gap-2">
                      {allMoodOptions.map((mood) => {
                        const isSelected = filterMood !== null && areSameMood(filterMood, mood.value, customMoods);
                        return (
                          <button
                            key={mood.value}
                            type="button"
                            onClick={() => setFilterMood(isSelected ? null : mood.value)}
                            className="px-3 py-1.5 rounded-[16px] text-[11px] font-bold flex items-center gap-1.5 transition-all cursor-pointer active:scale-95"
                            style={{
                              backgroundColor: mood.pillBgColor,
                              color: mood.pillTextColor,
                              border: isSelected ? '2px solid var(--md-sys-color-primary)' : '1px solid transparent',
                            }}
                          >
                            <span>{mood.emoji}</span>
                            <span>{mood.label}</span>
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  {/* Toggles */}
                  <div className="grid grid-cols-2 gap-3">
                    <button
                      type="button"
                      onClick={() => setFilterPhotosOnly(!filterPhotosOnly)}
                      className={cn(
                        'p-3 rounded-[16px] text-left text-[13px] font-medium border transition-all cursor-pointer',
                        filterPhotosOnly
                          ? 'bg-md-sys-color-primary-container/40 border-md-sys-color-primary text-md-sys-color-on-surface'
                          : 'bg-md-sys-color-surface border-md-sys-color-surface-variant text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/20'
                      )}
                    >
                      📸 Photos Only
                    </button>

                    <button
                      type="button"
                      onClick={() => setFilterFavoritesOnly(!filterFavoritesOnly)}
                      className={cn(
                        'p-3 rounded-[16px] text-left text-[13px] font-medium border transition-all cursor-pointer',
                        filterFavoritesOnly
                          ? 'bg-md-sys-color-primary-container/40 border-md-sys-color-primary text-md-sys-color-on-surface'
                          : 'bg-md-sys-color-surface border-md-sys-color-surface-variant text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/20'
                      )}
                    >
                      ❤️ Favorites
                    </button>
                  </div>

                  {/* Month Selector */}
                  {availableMonths.length > 0 && (
                    <div className="flex flex-col gap-2">
                      <span className="text-[10px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant">
                        BY MONTH
                      </span>
                      <div className="rounded-[16px] border border-md-sys-color-surface-variant/60 overflow-hidden max-h-40 overflow-y-auto">
                        <button
                          type="button"
                          onClick={() => setFilterMonth('all')}
                          className={cn(
                            'w-full px-4 py-2.5 text-xs font-medium flex items-center justify-between border-b border-md-sys-color-surface-variant/30 cursor-pointer',
                            filterMonth === 'all'
                              ? 'bg-md-sys-color-primary-container/25 text-md-sys-color-primary font-bold'
                              : 'hover:bg-md-sys-color-surface-variant/15'
                          )}
                        >
                          <span>All Time</span>
                          {filterMonth === 'all' && <Check size={14} />}
                        </button>
                        {availableMonths.map((m) => (
                          <button
                            key={m.value}
                            type="button"
                            onClick={() => setFilterMonth(m.value)}
                            className={cn(
                              'w-full px-4 py-2.5 text-xs font-medium flex items-center justify-between border-b last:border-b-0 border-md-sys-color-surface-variant/30 cursor-pointer',
                              filterMonth === m.value
                                ? 'bg-md-sys-color-primary-container/25 text-md-sys-color-primary font-bold'
                                : 'hover:bg-md-sys-color-surface-variant/15'
                            )}
                          >
                            <span>{m.label}</span>
                            {filterMonth === m.value && <Check size={14} />}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}

                  <button
                    type="button"
                    onClick={() => setIsFilterPanelOpen(false)}
                    className="w-full py-3 rounded-full bg-md-sys-color-primary text-md-sys-color-on-primary text-sm font-bold hover:opacity-95 transition-opacity cursor-pointer"
                  >
                    Done
                  </button>
                </motion.div>
              </div>
            )}
          </AnimatePresence>,
          document.body
        )}

      {/* Delete Confirmation Dialog */}
      <DeleteConfirmDialog
        isOpen={Boolean(entryToDelete)}
        isDeleting={isDeleting}
        onCancel={() => setEntryToDelete(null)}
        onConfirm={confirmDelete}
      />

      {/* Fullscreen Image Viewer */}
      <ImageViewerDialog
        image={expandedImage}
        onClose={() => setExpandedImage(null)}
      />
    </div>
  );
}
