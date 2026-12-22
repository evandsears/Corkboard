import React, { useState } from 'react';
import { doc, updateDoc } from 'firebase/firestore';
import { db, auth } from '../firebase';
import { CustomMood, Entry } from '../types';
import { GalleryDetailCardDialog } from './GalleryDetailCardDialog';

interface GalleryViewProps {
  entries: Entry[];
  customMoods?: CustomMood[];
  onEdit?: (entry: Entry) => void;
  loading?: boolean;
}

export function GalleryView({
  entries,
  customMoods = [],
  onEdit,
  loading,
}: GalleryViewProps) {
  const [selectedEntryId, setSelectedEntryId] = useState<string | null>(null);
  const photoEntries = entries.filter((e) => e.image && e.image.trim().length > 0);

  const selectedEntry = selectedEntryId
    ? entries.find((e) => e.id === selectedEntryId) || null
    : null;

  const toggleFavorite = async (entry: Entry) => {
    if (!auth.currentUser) return;
    try {
      await updateDoc(doc(db, 'users', auth.currentUser.uid, 'entries', entry.id), {
        favorite: !entry.favorite,
      });
    } catch (error) {
      console.error('Error toggling favorite:', error);
    }
  };

  if (loading) {
    return (
      <div className="pb-24 animate-pulse">
        <div
          className="grid gap-3"
          style={{ gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))' }}
        >
          {Array.from({ length: 12 }).map((_, i) => (
            <div
              key={i}
              className="aspect-square rounded-[20px] bg-md-sys-color-surface-variant/30 border border-md-sys-color-surface-variant/20"
            />
          ))}
        </div>
      </div>
    );
  }

  if (photoEntries.length === 0) {
    return (
      <div className="flex flex-col items-center justify-center py-16 px-4 text-center gap-2">
        <span className="text-[48px] leading-none mb-1">📸</span>
        <h3 className="text-lg font-semibold text-md-sys-color-on-background">
          No photos yet
        </h3>
        <p className="max-w-xs text-[13px] text-md-sys-color-on-surface-variant">
          Add photos to your entries to see your visual memories here.
        </p>
      </div>
    );
  }

  return (
    <div className="pb-24">
      <div
        className="grid gap-3"
        style={{ gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))' }}
      >
        {photoEntries.map((entry) => (
          <button
            key={entry.id}
            type="button"
            onClick={() => setSelectedEntryId(entry.id)}
            className="group relative aspect-square rounded-[20px] overflow-hidden cursor-pointer border border-md-sys-color-surface-variant/40 bg-md-sys-color-surface-variant/20 shadow-2xs hover:shadow-md transition-all focus:outline-none"
          >
            <img
              src={entry.image}
              alt="Gallery memory"
              loading="lazy"
              className="w-full h-full object-cover transition-transform duration-300 group-hover:scale-105"
            />
          </button>
        ))}
      </div>

      {/* Expressive Keepsake Memory Card Dialog (matching Android GalleryDetailCardDialog) */}
      <GalleryDetailCardDialog
        entry={selectedEntry}
        customMoods={customMoods}
        onDismiss={() => setSelectedEntryId(null)}
        onToggleFavorite={toggleFavorite}
        onEdit={(entry) => {
          if (onEdit) onEdit(entry);
        }}
      />
    </div>
  );
}
