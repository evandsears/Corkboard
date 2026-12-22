import React, { useState, useEffect, useMemo } from 'react';
import { deleteDoc, doc, updateDoc } from 'firebase/firestore';
import { db, auth } from '../firebase';
import { CustomMood, Entry } from '../types';
import { Shuffle } from 'lucide-react';
import { motion } from 'motion/react';
import { EntryCard } from './EntryCard';
import { DeleteConfirmDialog } from './DeleteConfirmDialog';
import { ImageViewerDialog } from './ImageViewerDialog';

interface RandomViewProps {
  entries: Entry[];
  customMoods?: CustomMood[];
  onEdit: (entry: Entry) => void;
  loading?: boolean;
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

export function RandomView({
  entries,
  customMoods = [],
  onEdit,
  loading,
}: RandomViewProps) {
  const [shuffledIds, setShuffledIds] = useState<string[]>([]);
  const [expandedImage, setExpandedImage] = useState<string | null>(null);
  const [entryToDelete, setEntryToDelete] = useState<Entry | null>(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const [isShuffling, setIsShuffling] = useState(false);

  const columnCount = useColumnCount();

  const shuffleEntries = (animate = false) => {
    if (animate) {
      setIsShuffling(true);
      setTimeout(() => setIsShuffling(false), 380);
    }
    const ids = entries.map((e) => e.id);
    for (let i = ids.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [ids[i], ids[j]] = [ids[j], ids[i]];
    }
    setShuffledIds(ids);
  };

  useEffect(() => {
    if (entries.length === 0) {
      setShuffledIds([]);
    } else if (shuffledIds.length === 0) {
      shuffleEntries(false);
    } else {
      // Keep current shuffled order while merging newly created entries & removing deleted ones
      const existingSet = new Set(entries.map((e) => e.id));
      const kept = shuffledIds.filter((id) => existingSet.has(id));
      const keptSet = new Set(kept);
      const newlyAdded = entries.filter((e) => !keptSet.has(e.id)).map((e) => e.id);
      if (kept.length !== shuffledIds.length || newlyAdded.length > 0) {
        setShuffledIds([...kept, ...newlyAdded]);
      }
    }
  }, [entries]);

  const displayEntries = useMemo(
    () =>
      shuffledIds
        .map((id) => entries.find((e) => e.id === id))
        .filter((e): e is Entry => e !== undefined),
    [shuffledIds, entries]
  );

  const columns = useMemo(() => {
    const buckets: Entry[][] = Array.from({ length: columnCount }, () => []);
    displayEntries.forEach((entry, idx) => {
      buckets[idx % columnCount].push(entry);
    });
    return buckets;
  }, [displayEntries, columnCount]);

  const confirmDelete = async () => {
    if (!entryToDelete || !auth.currentUser) return;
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

  const toggleFavorite = async (entry: Entry) => {
    if (!auth.currentUser) return;
    try {
      await updateDoc(doc(db, 'users', auth.currentUser.uid, 'entries', entry.id), {
        favorite: !entry.favorite,
      });
    } catch (error) {
      console.error('Error updating favorite status:', error);
    }
  };

  if (loading) {
    return (
      <div className="flex flex-col gap-5 pb-24 animate-pulse">
        <div className="flex items-center justify-between">
          <div className="flex flex-col gap-1.5">
            <div className="h-8 w-44 bg-md-sys-color-surface-variant/40 rounded-lg" />
            <div className="h-3 w-52 bg-md-sys-color-surface-variant/25 rounded" />
          </div>
          <div className="h-9 w-24 bg-md-sys-color-surface-variant/35 rounded-full" />
        </div>
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-[18px]">
          {[1, 2, 3].map((i) => (
            <div
              key={i}
              className="bg-md-sys-color-surface p-4 rounded-[20px] border border-md-sys-color-surface-variant/50 h-44"
            />
          ))}
        </div>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-[18px] pb-24">
      {/* Header Row matching Android RandomScreen */}
      <div className="flex items-center justify-between gap-3">
        <div className="flex flex-col gap-0.5">
          <h2 className="text-[26px] sm:text-[28px] leading-tight font-display text-md-sys-color-on-background">
            Random Memory
          </h2>
          <p className="text-[11px] sm:text-xs text-md-sys-color-on-surface-variant/75">
            Tap shuffle to rediscover memories 🎲
          </p>
        </div>

        {entries.length > 0 && (
          <motion.button
            type="button"
            whileTap={{ scale: 0.94 }}
            onClick={() => shuffleEntries(true)}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-full bg-md-sys-color-primary-container text-md-sys-color-on-primary-container text-xs font-bold shadow-2xs hover:opacity-90 transition-all cursor-pointer shrink-0"
          >
            <Shuffle size={14} className={isShuffling ? 'animate-spin' : ''} />
            <span>Shuffle</span>
          </motion.button>
        )}
      </div>

      {displayEntries.length === 0 ? (
        <div className="w-full py-14 flex flex-col items-center justify-center text-center gap-2">
          <span className="text-[42px] leading-none mb-1">🎲</span>
          <h3 className="text-lg font-semibold text-md-sys-color-on-background">
            No memories yet
          </h3>
          <p className="text-[13px] text-md-sys-color-on-surface-variant max-w-xs">
            Write your first micro-journal entry to start shuffling memories.
          </p>
        </div>
      ) : (
        <motion.div
          animate={{ opacity: isShuffling ? 0.55 : 1, scale: isShuffling ? 0.99 : 1 }}
          transition={{ duration: 0.18 }}
          className="grid gap-[18px] items-start"
          style={{ gridTemplateColumns: `repeat(${columnCount}, minmax(0, 1fr))` }}
        >
          {columns.map((colEntries, colIdx) => (
            <div key={colIdx} className="flex flex-col gap-[18px] min-w-0">
              {colEntries.map((entry) => (
                <EntryCard
                  key={entry.id}
                  entry={entry}
                  customMoods={customMoods}
                  onEdit={onEdit}
                  onToggleFavorite={toggleFavorite}
                  onDelete={(e) => setEntryToDelete(e)}
                  onImageClick={(img) => setExpandedImage(img)}
                />
              ))}
            </div>
          ))}
        </motion.div>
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
