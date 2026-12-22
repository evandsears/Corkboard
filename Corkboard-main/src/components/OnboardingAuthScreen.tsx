import React, { useState } from 'react';
import { Camera, FileEdit, Heart, Loader2, Lock } from 'lucide-react';
import { AnimatePresence, motion } from 'motion/react';
import { BUILT_IN_MOODS } from '../lib/moods';
import { MoodInfo } from '../types';
import { MoodPill } from './MoodPill';
import { EmailAuth } from './EmailAuth';
import { cn } from '../lib/utils';

interface VibeSample {
  mood: MoodInfo;
  sampleText: string;
  memoryTag: string;
  timeLabel: string;
}

const findMood = (val: string) => BUILT_IN_MOODS.find((m) => m.value === val) || BUILT_IN_MOODS[0];

const VIBE_SAMPLES: VibeSample[] = [
  {
    mood: findMood('happy'),
    sampleText:
      'Morning run along the lake, followed by hot coffee. Feeling deeply grateful for these simple quiet moments.',
    memoryTag: '📸 Lake Sunrise',
    timeLabel: '8:30 AM',
  },
  {
    mood: findMood('calm'),
    sampleText:
      'Put my phone down for an hour and listened to the rain on the porch. Tension completely melted away.',
    memoryTag: '☕ Porch Tea',
    timeLabel: '10:15 AM',
  },
  {
    mood: findMood('excited'),
    sampleText:
      'Milestone achieved today! Still riding the adrenaline wave—so proud of how far this project has come.',
    memoryTag: '🎉 Launch Day',
    timeLabel: '2:00 PM',
  },
  {
    mood: findMood('focused'),
    sampleText:
      'Three uninterrupted hours of heads-down deep flow. Knocked out the hardest problem on the board.',
    memoryTag: '💻 Flow State',
    timeLabel: '11:45 AM',
  },
];

interface OnboardingAuthScreenProps {
  onGoogleSignIn: () => Promise<void>;
  isGoogleLoading?: boolean;
  googleError?: string | null;
}

export function OnboardingAuthScreen({
  onGoogleSignIn,
  isGoogleLoading = false,
  googleError = null,
}: OnboardingAuthScreenProps) {
  const [selectedIndex, setSelectedIndex] = useState(0);
  const [isSampleFavorited, setIsSampleFavorited] = useState(false);
  const [showEmailAuth, setShowEmailAuth] = useState(false);

  const currentSample = VIBE_SAMPLES[selectedIndex];

  return (
    <div className="min-h-screen flex flex-col items-center justify-center bg-md-sys-color-background text-md-sys-color-on-background px-4 py-6 sm:p-6">
      <div className="w-full max-w-[460px] flex flex-col items-center gap-5 sm:gap-6">
        {/* 1. Brand Header */}
        <div className="flex flex-col items-center text-center gap-1.5">
          <motion.div
            initial={{ scale: 0.9, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            transition={{ duration: 0.35 }}
            className="flex items-center gap-2.5"
          >
            <img
              src="/favicon.png"
              alt="Corkboard Logo"
              className="w-9 h-9 sm:w-10 sm:h-10 object-contain drop-shadow-xs"
            />
            <h1 className="text-[30px] sm:text-[34px] font-display text-md-sys-color-on-background leading-none">
              Corkboard
            </h1>
          </motion.div>
          <p className="text-[13px] sm:text-[13.5px] text-md-sys-color-on-surface-variant/85 max-w-sm leading-snug px-2">
            Your cozy space to pin thoughts, photos, and daily reflections.
          </p>
        </div>

        {/* 2. Unified Interactive Showcase Card */}
        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.06, duration: 0.35 }}
          className="w-full bg-md-sys-color-surface rounded-[24px] border border-md-sys-color-surface-variant/60 p-4 sm:p-5 flex flex-col gap-3.5 shadow-sm"
        >
          {/* Header Row */}
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-[14px] sm:text-[15.5px] font-bold text-md-sys-color-on-surface">
              How are you feeling right now?
            </h2>
            <span className="text-[11px] sm:text-xs font-bold text-md-sys-color-primary shrink-0">
              Tap a vibe:
            </span>
          </div>

          {/* 4 Interactive Vibe Selector Chips */}
          <div className="grid grid-cols-4 gap-1.5 sm:gap-2">
            {VIBE_SAMPLES.map((sample, index) => {
              const isSelected = selectedIndex === index;
              const mood = sample.mood;
              return (
                <motion.button
                  key={mood.value}
                  type="button"
                  whileTap={{ scale: 0.95 }}
                  animate={{ scale: isSelected ? 1.04 : 1 }}
                  transition={{ type: 'spring', stiffness: 400, damping: 22 }}
                  onClick={() => setSelectedIndex(index)}
                  className="rounded-[14px] py-2 px-1 flex items-center justify-center gap-1 cursor-pointer transition-colors overflow-hidden"
                  style={{
                    backgroundColor: isSelected ? mood.pillBgColor : `${mood.pillBgColor}73`,
                    color: mood.pillTextColor,
                    border: isSelected
                      ? `1.5px solid ${mood.chartColor}`
                      : '1px solid transparent',
                  }}
                >
                  <span className="text-[13px] sm:text-[14px] leading-none shrink-0">
                    {mood.emoji}
                  </span>
                  <span
                    className={cn(
                      'text-[11px] sm:text-xs truncate',
                      isSelected ? 'font-bold' : 'font-medium'
                    )}
                  >
                    {mood.label}
                  </span>
                </motion.button>
              );
            })}
          </div>

          {/* Pinned Note Preview Card */}
          <div
            className="w-full rounded-[18px] bg-md-sys-color-surface p-3.5 flex flex-col justify-between gap-2.5 shadow-2xs transition-colors min-h-[145px]"
            style={{
              border: `1.2px solid ${currentSample.mood.chartColor}80`,
            }}
          >
            {/* Top Row: Mood Pill + Time + Favorite + Pin */}
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-1.5 min-w-0">
                <MoodPill mood={currentSample.mood} />
                <span className="text-[11px] text-md-sys-color-on-surface-variant/70 truncate">
                  Today • {currentSample.timeLabel}
                </span>
              </div>

              <div className="flex items-center gap-1 shrink-0">
                <motion.button
                  type="button"
                  whileTap={{ scale: 0.8 }}
                  animate={{ scale: isSampleFavorited ? [1, 1.25, 1] : 1 }}
                  transition={{ type: 'spring', stiffness: 420, damping: 16 }}
                  onClick={() => setIsSampleFavorited(!isSampleFavorited)}
                  className="w-7 h-7 rounded-full flex items-center justify-center hover:bg-md-sys-color-surface-variant/30 transition-colors cursor-pointer"
                  aria-label="Toggle sample favorite"
                >
                  <Heart
                    size={16}
                    className={cn(
                      isSampleFavorited
                        ? 'text-[#EF4444] fill-[#EF4444]'
                        : 'text-md-sys-color-on-surface-variant/50'
                    )}
                  />
                </motion.button>
                <span className="text-sm sm:text-base select-none">📌</span>
              </div>
            </div>

            {/* Animated Reflection Body */}
            <div className="overflow-hidden min-h-[54px] flex items-center">
              <AnimatePresence mode="wait">
                <motion.p
                  key={currentSample.mood.value}
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.18 }}
                  className="text-[13.5px] sm:text-[14.5px] leading-[20px] sm:leading-[21px] text-md-sys-color-on-surface text-left"
                >
                  {currentSample.sampleText}
                </motion.p>
              </AnimatePresence>
            </div>

            {/* Context Row: Attached Memory Tag + Pin Badge */}
            <div className="flex items-center justify-between gap-2 pt-0.5">
              <span
                className="px-2 py-0.5 rounded-[8px] text-[10px] sm:text-[11px] font-bold"
                style={{
                  backgroundColor: `${currentSample.mood.pillBgColor}99`,
                  color: currentSample.mood.pillTextColor,
                }}
              >
                {currentSample.memoryTag}
              </span>
              <span className="text-[10px] sm:text-[11px] font-medium text-md-sys-color-on-surface-variant/70">
                📌 Pinned to board
              </span>
            </div>
          </div>

          {/* Subtle Divider */}
          <div className="h-px w-full bg-md-sys-color-surface-variant/50" />

          {/* 3 Core Pillars */}
          <div className="flex items-center justify-evenly py-1">
            <div className="flex-1 flex flex-col items-center text-center px-1">
              <div className="flex items-center gap-1">
                <FileEdit size={14} className="text-md-sys-color-primary shrink-0" />
                <span className="text-[11px] sm:text-xs font-bold text-md-sys-color-on-surface truncate">
                  Micro-Notes
                </span>
              </div>
              <span className="text-[9.5px] sm:text-[10px] text-md-sys-color-on-surface-variant/75">
                30-sec entries
              </span>
            </div>

            <div className="w-px h-6 bg-md-sys-color-surface-variant/60 shrink-0" />

            <div className="flex-1 flex flex-col items-center text-center px-1">
              <div className="flex items-center gap-1">
                <Camera size={14} className="text-md-sys-color-primary shrink-0" />
                <span className="text-[11px] sm:text-xs font-bold text-md-sys-color-on-surface truncate">
                  Visual Board
                </span>
              </div>
              <span className="text-[9.5px] sm:text-[10px] text-md-sys-color-on-surface-variant/75">
                Photos &amp; vibes
              </span>
            </div>

            <div className="w-px h-6 bg-md-sys-color-surface-variant/60 shrink-0" />

            <div className="flex-1 flex flex-col items-center text-center px-1">
              <div className="flex items-center gap-1">
                <Lock size={14} className="text-md-sys-color-primary shrink-0" />
                <span className="text-[11px] sm:text-xs font-bold text-md-sys-color-on-surface truncate">
                  100% Private
                </span>
              </div>
              <span className="text-[9.5px] sm:text-[10px] text-md-sys-color-on-surface-variant/75">
                Only for you
              </span>
            </div>
          </div>
        </motion.div>

        {/* 3. Action & Authentication Section */}
        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.14, duration: 0.35 }}
          className="w-full flex flex-col items-center gap-2.5"
        >
          <button
            type="button"
            onClick={onGoogleSignIn}
            disabled={isGoogleLoading}
            className="w-full h-[50px] bg-md-sys-color-primary text-md-sys-color-on-primary rounded-[20px] text-[15px] font-bold hover:opacity-95 active:scale-[0.98] transition-all flex items-center justify-center gap-2.5 shadow-sm hover:shadow-md cursor-pointer disabled:opacity-70"
          >
            {isGoogleLoading ? (
              <>
                <Loader2 size={18} className="animate-spin" />
                <span>Connecting...</span>
              </>
            ) : (
              <>
                <div className="w-6 h-6 rounded-full bg-white flex items-center justify-center shadow-2xs shrink-0">
                  <img
                    src="https://www.gstatic.com/firebasejs/ui/2.0.0/images/auth/google.svg"
                    alt="Google"
                    className="w-4 h-4"
                  />
                </div>
                <span>Continue with Google</span>
              </>
            )}
          </button>

          {googleError && !showEmailAuth && (
            <div className="w-full rounded-[10px] bg-md-sys-color-error-container/75 text-md-sys-color-on-error-container text-xs font-medium text-center py-2 px-3">
              {googleError}
            </div>
          )}

          {/* Email Login Toggle */}
          <div className="w-full flex items-center gap-3 py-1">
            <div className="h-px flex-1 bg-md-sys-color-surface-variant" />
            <button
              type="button"
              onClick={() => setShowEmailAuth(!showEmailAuth)}
              className="text-xs font-bold text-md-sys-color-primary hover:underline px-2 py-1 rounded-[8px] cursor-pointer select-none"
            >
              {showEmailAuth ? 'Hide Email Login' : 'Or use Email & Password'}
            </button>
            <div className="h-px flex-1 bg-md-sys-color-surface-variant" />
          </div>

          <AnimatePresence initial={false}>
            {showEmailAuth && (
              <motion.div
                initial={{ opacity: 0, height: 0 }}
                animate={{ opacity: 1, height: 'auto' }}
                exit={{ opacity: 0, height: 0 }}
                transition={{ duration: 0.24, ease: 'easeInOut' }}
                className="w-full overflow-hidden"
              >
                <EmailAuth />
              </motion.div>
            )}
          </AnimatePresence>

          <p className="text-[11px] text-md-sys-color-on-surface-variant/75 text-center leading-normal px-3 select-none">
            🔒 Your reflections are private &amp; encrypted • Free to reflect &amp; grow
          </p>
        </motion.div>
      </div>
    </div>
  );
}
