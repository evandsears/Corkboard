import React, { useState, useMemo } from 'react';
import { createPortal } from 'react-dom';
import { collection, addDoc, updateDoc, doc, serverTimestamp, deleteField } from 'firebase/firestore';
import { db, auth } from '../firebase';
import { X, Send, Image as ImageIcon, Loader2, Plus } from 'lucide-react';
import { cn } from '../lib/utils';
import { CustomMood, Entry } from '../types';
import { areSameMood, getAllAvailableMoods, toMoodSlug } from '../lib/moods';
import { AddCustomMoodDialog } from './AddCustomMoodDialog';
import { motion } from 'motion/react';

interface ComposeProps {
  onClose: () => void;
  entryToEdit?: Entry;
  customMoods?: CustomMood[];
  onAddCustomMood?: (label: string, emoji: string, colorHex: string) => Promise<void> | void;
}

export function Compose({
  onClose,
  entryToEdit,
  customMoods = [],
  onAddCustomMood,
}: ComposeProps) {
  const [content, setContent] = useState(entryToEdit?.content || '');
  const [selectedMood, setSelectedMood] = useState<string | undefined>(entryToEdit?.mood);
  const [image, setImage] = useState<string | null>(entryToEdit?.image || null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [showAddMoodDialog, setShowAddMoodDialog] = useState(false);
  const fileInputRef = React.useRef<HTMLInputElement>(null);

  const MAX_CHARS = 280;
  const charsLeft = MAX_CHARS - content.length;

  const allMoods = useMemo(() => getAllAvailableMoods(customMoods), [customMoods]);

  const handleImageUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    const reader = new FileReader();
    reader.onload = (event) => {
      const img = new Image();
      img.onload = () => {
        const canvas = document.createElement('canvas');
        const MAX_WIDTH = 800;
        const MAX_HEIGHT = 800;
        let width = img.width;
        let height = img.height;

        if (width > height) {
          if (width > MAX_WIDTH) {
            height *= MAX_WIDTH / width;
            width = MAX_WIDTH;
          }
        } else {
          if (height > MAX_HEIGHT) {
            width *= MAX_HEIGHT / height;
            height = MAX_HEIGHT;
          }
        }

        canvas.width = width;
        canvas.height = height;
        const ctx = canvas.getContext('2d');
        ctx?.drawImage(img, 0, 0, width, height);

        const dataUrl = canvas.toDataURL('image/jpeg', 0.65);
        setImage(dataUrl);
      };
      img.src = event.target?.result as string;
    };
    reader.readAsDataURL(file);

    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  const handleSubmit = async () => {
    if ((!content.trim() && !image) || charsLeft < 0 || !auth.currentUser || isSubmitting) return;

    setIsSubmitting(true);
    try {
      const entryData: any = {};

      if (content.trim()) {
        entryData.content = content.trim();
      } else if (entryToEdit) {
        entryData.content = deleteField();
      }

      if (selectedMood) {
        entryData.mood = selectedMood;
      } else if (entryToEdit) {
        entryData.mood = deleteField();
      }

      if (image) {
        entryData.image = image;
      } else if (entryToEdit) {
        entryData.image = deleteField();
      }

      if (entryToEdit) {
        await updateDoc(doc(db, 'users', auth.currentUser.uid, 'entries', entryToEdit.id), entryData);
      } else {
        entryData.createdAt = serverTimestamp();
        entryData.uid = auth.currentUser.uid;
        entryData.favorite = false;
        await addDoc(collection(db, 'users', auth.currentUser.uid, 'entries'), entryData);
        import('../lib/notifications').then((m) => m.cancelDailyReminder());
      }

      onClose();
    } catch (error) {
      console.error('Error saving entry:', error);
      alert('Failed to save entry.');
    } finally {
      setIsSubmitting(false);
    }
  };

  return createPortal(
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/45 backdrop-blur-xs p-0 sm:p-4"
    >
      <motion.div
        initial={{ y: 40, opacity: 0 }}
        animate={{ y: 0, opacity: 1 }}
        exit={{ y: 40, opacity: 0 }}
        transition={{ type: 'spring', stiffness: 360, damping: 28 }}
        onClick={(e) => e.stopPropagation()}
        className="bg-md-sys-color-surface w-full max-w-[560px] rounded-t-[28px] sm:rounded-[28px] shadow-2xl border border-md-sys-color-surface-variant/40 overflow-hidden flex flex-col max-h-[92dvh]"
      >
        {/* Drag Handle (mobile visual cue matching Android ModalBottomSheet) */}
        <div className="flex justify-center pt-3 pb-1 sm:hidden">
          <div className="w-8 h-1 rounded-full bg-md-sys-color-on-surface-variant/30" />
        </div>

        {/* Body */}
        <div className="overflow-y-auto px-5 pb-6 pt-2 sm:pt-5 flex flex-col gap-4">
          {/* Header Row: Close (X) & Save Button */}
          <div className="flex items-center justify-between">
            <button
              type="button"
              onClick={onClose}
              className="w-9 h-9 -ml-1.5 rounded-full flex items-center justify-center hover:bg-md-sys-color-surface-variant/40 text-md-sys-color-on-surface transition-colors cursor-pointer"
              aria-label="Cancel"
            >
              <X size={22} />
            </button>

            <button
              type="button"
              onClick={handleSubmit}
              disabled={(!content.trim() && !image) || charsLeft < 0 || isSubmitting}
              className="bg-md-sys-color-primary text-md-sys-color-on-primary px-5 py-2 rounded-[24px] text-sm font-bold flex items-center gap-1.5 disabled:opacity-45 disabled:cursor-not-allowed hover:opacity-95 transition-all active:scale-95 cursor-pointer shadow-xs"
            >
              {isSubmitting ? (
                <Loader2 size={16} className="animate-spin" />
              ) : (
                <Send size={15} />
              )}
              <span>{entryToEdit ? 'Update' : 'Save'}</span>
            </button>
          </div>

          {/* Outlined Text Input */}
          <textarea
            autoFocus
            autoCapitalize="sentences"
            value={content}
            onChange={(e) => setContent(e.target.value)}
            placeholder="What's on your mind? Capture the moment..."
            className="w-full h-[140px] p-4 rounded-[16px] bg-md-sys-color-surface border border-md-sys-color-surface-variant focus:border-md-sys-color-primary outline-none resize-none text-[16px] leading-[24px] text-md-sys-color-on-surface placeholder:text-md-sys-color-on-surface-variant/60 transition-colors"
          />

          {/* Photo Trigger & Character Counter Row */}
          <div className="flex items-center justify-between">
            <input
              type="file"
              accept="image/*"
              className="hidden"
              ref={fileInputRef}
              onChange={handleImageUpload}
            />
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-[20px] bg-md-sys-color-surface-variant/30 border border-md-sys-color-surface-variant hover:bg-md-sys-color-surface-variant/50 text-xs font-bold text-md-sys-color-on-surface transition-colors cursor-pointer active:scale-95"
            >
              <ImageIcon size={17} className="text-md-sys-color-primary" />
              <span>{image ? 'Change Photo' : 'Add Photo'}</span>
            </button>

            <span
              className={cn(
                'text-xs font-bold',
                charsLeft < 0
                  ? 'text-red-500'
                  : charsLeft < 20
                  ? 'text-orange-500'
                  : 'text-md-sys-color-on-surface-variant/70'
              )}
            >
              {charsLeft}
            </span>
          </div>

          {/* Attached Photo Preview */}
          {image && (
            <div className="relative w-full h-[180px] rounded-[16px] overflow-hidden border border-md-sys-color-surface-variant/40">
              <img src={image} alt="Photo Preview" className="w-full h-full object-cover" />
              <button
                type="button"
                onClick={() => setImage(null)}
                className="absolute top-2 right-2 w-7 h-7 rounded-full bg-black/60 hover:bg-black/80 text-white flex items-center justify-center transition-colors cursor-pointer"
                aria-label="Remove photo"
              >
                <X size={15} />
              </button>
            </div>
          )}

          {/* Mood Selector */}
          <div className="flex flex-col gap-2">
            <span className="text-[10px] font-bold tracking-[1px] uppercase text-md-sys-color-on-surface-variant/80">
              HOW ARE YOU FEELING?
            </span>

            <div className="flex flex-wrap items-center gap-2 py-1">
              {allMoods.map((mood) => {
                const isSelected =
                  selectedMood !== undefined &&
                  areSameMood(selectedMood, mood.value, customMoods);

                return (
                  <motion.button
                    key={mood.value}
                    type="button"
                    whileTap={{ scale: 0.94 }}
                    animate={{ scale: isSelected ? 1.06 : 1 }}
                    transition={{ type: 'spring', stiffness: 400, damping: 22 }}
                    onClick={() => setSelectedMood(isSelected ? undefined : mood.value)}
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-[20px] cursor-pointer transition-colors"
                    style={{
                      backgroundColor: mood.pillBgColor,
                      color: mood.pillTextColor,
                      border: isSelected
                        ? '2px solid var(--md-sys-color-primary)'
                        : '1px solid transparent',
                    }}
                  >
                    <span className="text-base leading-none">{mood.emoji}</span>
                    <span className="text-[11px] font-bold leading-none">{mood.label}</span>
                  </motion.button>
                );
              })}

              {/* + Custom Mood Button */}
              <button
                type="button"
                onClick={() => setShowAddMoodDialog(true)}
                className="inline-flex items-center gap-1 px-3 py-2 rounded-[20px] bg-md-sys-color-primary-container/25 border border-md-sys-color-primary/60 text-md-sys-color-primary text-[11px] font-bold hover:bg-md-sys-color-primary-container/45 transition-colors cursor-pointer active:scale-95"
              >
                <Plus size={15} />
                <span>Custom</span>
              </button>
            </div>
          </div>
        </div>
      </motion.div>

      {/* Add Custom Mood Dialog */}
      {showAddMoodDialog && (
        <AddCustomMoodDialog
          onDismiss={() => setShowAddMoodDialog(false)}
          onSaveMood={async (label, emoji, colorHex) => {
            if (onAddCustomMood) {
              await onAddCustomMood(label, emoji, colorHex);
            }
            const slug = toMoodSlug(label);
            setSelectedMood(slug || `custom_${Date.now()}`);
            setShowAddMoodDialog(false);
          }}
        />
      )}
    </div>,
    document.body
  );
}
