import { Timestamp } from "firebase/firestore";

export type BuiltInMood =
  | 'happy'
  | 'calm'
  | 'neutral'
  | 'sad'
  | 'anxious'
  | 'angry'
  | 'excited'
  | 'tired'
  | 'focused'
  | 'confused'
  | 'horny';

export type Mood = BuiltInMood | string;

export type ThemeMode = 'system' | 'light' | 'dark';

export interface CustomMood {
  id: string;
  label: string;
  emoji: string;
  colorHex: string;
}

export interface MoodInfo {
  value: string;
  emoji: string;
  label: string;
  pillBgColor: string;
  pillTextColor: string;
  chartColor: string;
  isCustom?: boolean;
}

export interface Entry {
  id: string;
  content?: string;
  image?: string;
  mood?: Mood;
  createdAt: Timestamp;
  uid: string;
  favorite?: boolean;
}

export interface UserProfile {
  uid: string;
  email: string;
  displayName?: string;
  photoURL?: string;
  customMoods?: CustomMood[];
  createdAt: Timestamp;
}
