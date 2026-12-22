import React, { useState } from 'react';
import { createPortal } from 'react-dom';
import { Check, X } from 'lucide-react';
import { MOOD_COLOR_PRESETS, MoodColorPreset } from '../lib/moods';
import { cn } from '../lib/utils';
import { motion } from 'motion/react';

const QUICK_EMOJIS = ['✨', '🙏', '☕', '🤪', '🌈', '🍕', '🥳', '💖', '🥱', '😴', '🌸', '🧘', '🚀', '💡', '🐶', '🍻'];

interface AddCustomMoodDialogProps {
  onDismiss: () => void;
  onSaveMood: (label: string, emoji: string, colorHex: string) => void;
}

export function AddCustomMoodDialog({ onDismiss, onSaveMood }: AddCustomMoodDialogProps) {
  const [label, setLabel] = useState('');
  const [emoji, setEmoji] = useState('✨');
  const [selectedPreset, setSelectedPreset] = useState<MoodColorPreset>(MOOD_COLOR_PRESETS[0]);

  if (typeof document === 'undefined') return null;

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    if (!label.trim()) return;
    onSaveMood(label.trim(), emoji.trim() || '✨', selectedPreset.hex);
    onDismiss();
  };

  return createPortal(
    <div className="fixed inset-0 z-[70] flex items-center justify-center p-4">
      <motion.div
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={{ opacity: 0 }}
        onClick={onDismiss}
        className="absolute inset-0 bg-black/45 backdrop-blur-xs cursor-pointer"
      />
      <motion.div
        initial={{ scale: 0.92, opacity: 0, y: 12 }}
        animate={{ scale: 1, opacity: 1, y: 0 }}
        exit={{ scale: 0.92, opacity: 0, y: 12 }}
        transition={{ type: 'spring', stiffness: 380, damping: 28 }}
        onClick={(e) => e.stopPropagation()}
        className="relative bg-md-sys-color-surface w-full max-w-md rounded-[24px] shadow-2xl p-6 border border-md-sys-color-surface-variant/50 z-10"
      >
        <form onSubmit={handleSave} className="flex flex-col gap-4">
          {/* Header */}
          <div className="flex items-center justify-between">
            <h3 className="text-base font-bold text-md-sys-color-on-surface">New Custom Mood</h3>
            <button
              type="button"
              onClick={onDismiss}
              className="w-8 h-8 rounded-full flex items-center justify-center text-md-sys-color-on-surface-variant hover:bg-md-sys-color-surface-variant/40 transition-colors cursor-pointer"
              aria-label="Close"
            >
              <X size={18} />
            </button>
          </div>

          {/* Live Preview Pill Box */}
          <div className="w-full rounded-[16px] bg-md-sys-color-surface-variant/35 py-4 flex items-center justify-center">
            <div
              className="inline-flex items-center gap-2 px-3.5 py-2 rounded-[20px] shadow-2xs transition-colors"
              style={{
                backgroundColor: selectedPreset.pillBgColor,
                color: selectedPreset.pillTextColor,
              }}
            >
              <span className="text-lg leading-none">{emoji.trim() || '✨'}</span>
              <span className="text-xs font-bold leading-none">
                {label.trim() || 'Mood Preview'}
              </span>
            </div>
          </div>

          {/* Mood Name Input */}
          <div className="flex flex-col gap-1.5">
            <label className="text-[11px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
              Mood Name
            </label>
            <input
              type="text"
              value={label}
              maxLength={20}
              onChange={(e) => setLabel(e.target.value)}
              placeholder="e.g. Grateful, Cozy, Silly..."
              autoFocus
              className="w-full px-3.5 py-2.5 rounded-[12px] bg-transparent border border-md-sys-color-surface-variant focus:border-md-sys-color-primary outline-none text-sm text-md-sys-color-on-surface placeholder:text-md-sys-color-outline"
            />
          </div>

          {/* Emoji Selection */}
          <div className="flex flex-col gap-2">
            <div className="flex items-center justify-between">
              <label className="text-[11px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
                Choose Emoji
              </label>
              <input
                type="text"
                value={emoji}
                maxLength={4}
                onChange={(e) => setEmoji(e.target.value)}
                className="w-16 h-9 text-center rounded-[8px] bg-transparent border border-md-sys-color-surface-variant focus:border-md-sys-color-primary outline-none text-base"
                aria-label="Custom emoji"
              />
            </div>

            <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar py-1">
              {QUICK_EMOJIS.map((qe) => {
                const isSelected = emoji === qe;
                return (
                  <button
                    key={qe}
                    type="button"
                    onClick={() => setEmoji(qe)}
                    className={cn(
                      'w-9 h-9 rounded-full shrink-0 flex items-center justify-center text-base transition-all cursor-pointer',
                      isSelected
                        ? 'bg-md-sys-color-primary-container/50 border-2 border-md-sys-color-primary scale-105'
                        : 'bg-md-sys-color-surface-variant/40 border border-transparent hover:bg-md-sys-color-surface-variant/70'
                    )}
                  >
                    {qe}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Color Selection */}
          <div className="flex flex-col gap-2">
            <label className="text-[11px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
              Theme Color
            </label>
            <div className="flex items-center gap-2 overflow-x-auto no-scrollbar py-1">
              {MOOD_COLOR_PRESETS.map((preset) => {
                const isSelected = selectedPreset.hex === preset.hex;
                return (
                  <button
                    key={preset.hex}
                    type="button"
                    onClick={() => setSelectedPreset(preset)}
                    className={cn(
                      'w-[34px] h-[34px] rounded-full shrink-0 flex items-center justify-center transition-transform cursor-pointer',
                      isSelected ? 'ring-2 ring-offset-2 ring-md-sys-color-on-surface scale-105' : 'hover:scale-105'
                    )}
                    style={{ backgroundColor: preset.chartColor }}
                    title={preset.name}
                    aria-label={preset.name}
                  >
                    {isSelected && <Check size={16} className="text-white stroke-[3]" />}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Action Buttons */}
          <div className="flex gap-3 pt-2">
            <button
              type="button"
              onClick={onDismiss}
              className="flex-1 py-2.5 rounded-[14px] border border-md-sys-color-outline/40 text-sm font-semibold text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/30 transition-colors cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={!label.trim()}
              className="flex-1 py-2.5 rounded-[14px] bg-md-sys-color-primary text-md-sys-color-on-primary text-sm font-bold hover:opacity-95 disabled:opacity-45 transition-all cursor-pointer active:scale-98"
            >
              Save Mood
            </button>
          </div>
        </form>
      </motion.div>
    </div>,
    document.body
  );
}
