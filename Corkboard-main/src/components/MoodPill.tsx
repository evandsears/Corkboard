import React from 'react';
import { MoodInfo } from '../types';
import { cn } from '../lib/utils';

interface MoodPillProps {
  mood: MoodInfo;
  className?: string;
}

export function MoodPill({ mood, className }: MoodPillProps) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 px-2.5 py-1 rounded-[20px] select-none shrink-0',
        className
      )}
      style={{
        backgroundColor: mood.pillBgColor,
        color: mood.pillTextColor,
      }}
    >
      <span className="text-xs leading-none">{mood.emoji}</span>
      <span className="text-[11px] font-bold leading-none tracking-tight">{mood.label}</span>
    </span>
  );
}
