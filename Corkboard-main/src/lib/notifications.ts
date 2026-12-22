import { LocalNotifications } from '@capacitor/local-notifications';
import { Capacitor } from '@capacitor/core';
import {
  collection,
  doc,
  getDocFromServer,
  getDocsFromServer,
  limit,
  query,
  runTransaction,
  serverTimestamp,
  Timestamp,
  where,
} from 'firebase/firestore';
import { db } from '../firebase';

export const FIELD_LAST_REMINDER_DATE = 'lastReminderDate';
export const FIELD_LAST_REMINDER_SENT_AT = 'lastReminderSentAt';

const DEFAULT_REMINDER_HOUR = 20; // 8:00 PM local time (matches Android default)
const DEFAULT_REMINDER_MINUTE = 0;

export type JournalCheckResult = 'journaled' | 'not_journaled' | 'unverified';
export type ReminderClaimResult = 'claimed' | 'already_claimed' | 'failed';

export const isDateToday = (date: Date): boolean => {
  const today = new Date();
  return (
    date.getDate() === today.getDate() &&
    date.getMonth() === today.getMonth() &&
    date.getFullYear() === today.getFullYear()
  );
};

export const getLocalDateKey = (date: Date = new Date()): string => {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
};

/**
 * Checks Firestore SERVER directly for any entry created today by this account
 * across any device (never trusts stale local IndexedDB cache).
 */
export const checkUserJournaledTodayOnServer = async (
  uid: string
): Promise<JournalCheckResult> => {
  if (!uid) return 'not_journaled';

  try {
    const startOfDay = new Date();
    startOfDay.setHours(0, 0, 0, 0);

    const q = query(
      collection(db, 'users', uid, 'entries'),
      where('createdAt', '>=', Timestamp.fromDate(startOfDay)),
      limit(1)
    );
    const snapshot = await getDocsFromServer(q);
    return snapshot.empty ? 'not_journaled' : 'journaled';
  } catch (err) {
    console.warn('Failed to verify today entries from Firestore server:', err);
    return 'unverified';
  }
};

/**
 * Atomically claims today's account-wide reminder slot on `users/{uid}` so at most
 * one device fires a reminder per calendar day (shared schema with Android).
 */
export const claimDailyReminderSlot = async (
  uid: string,
  todayKey: string = getLocalDateKey()
): Promise<ReminderClaimResult> => {
  if (!uid) return 'claimed';

  try {
    const userRef = doc(db, 'users', uid);
    const claimed = await runTransaction(db, async (tx) => {
      const snap = await tx.get(userRef);
      const existingDate = snap.exists() ? snap.data()?.[FIELD_LAST_REMINDER_DATE] : null;
      if (existingDate === todayKey) {
        return false;
      }
      tx.set(
        userRef,
        {
          [FIELD_LAST_REMINDER_DATE]: todayKey,
          [FIELD_LAST_REMINDER_SENT_AT]: serverTimestamp(),
        },
        { merge: true }
      );
      return true;
    });
    return claimed ? 'claimed' : 'already_claimed';
  } catch (err) {
    console.warn('Failed to claim account-wide daily reminder slot:', err);
    return 'failed';
  }
};

export const cancelDailyReminder = async () => {
  if (!Capacitor.isNativePlatform()) {
    return;
  }

  try {
    const pending = await LocalNotifications.getPending();
    const reminders = pending.notifications.filter((n) => n.id === 1);
    if (reminders.length > 0) {
      await LocalNotifications.cancel({
        notifications: reminders,
      });
    }
  } catch (err) {
    console.error('Error cancelling notification:', err);
  }
};

export const scheduleDailyReminder = async (uid?: string) => {
  if (!Capacitor.isNativePlatform()) {
    return;
  }

  try {
    let permStatus = await LocalNotifications.checkPermissions();

    if (permStatus.display === 'prompt') {
      permStatus = await LocalNotifications.requestPermissions();
    }

    if (permStatus.display !== 'granted') {
      return;
    }

    // Cancel any existing reminder before deciding whether to schedule
    await cancelDailyReminder();

    const todayKey = getLocalDateKey();
    let skipToday = false;

    if (uid) {
      const journalCheck = await checkUserJournaledTodayOnServer(uid);
      if (journalCheck === 'journaled') {
        skipToday = true;
      } else if (journalCheck === 'unverified') {
        // Offline / couldn't verify cross-device posts — avoid scheduling a false reminder
        return;
      }

      if (!skipToday) {
        try {
          const userSnap = await getDocFromServer(doc(db, 'users', uid));
          if (userSnap.exists() && userSnap.data()?.[FIELD_LAST_REMINDER_DATE] === todayKey) {
            skipToday = true;
          }
        } catch (err) {
          console.warn('Failed to read account reminder state from server:', err);
          return;
        }
      }
    }

    // Schedule for 8:00 PM local time (today if not skipped and still ahead, otherwise tomorrow)
    const now = new Date();
    const target = new Date();
    target.setHours(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE, 0, 0);
    if (skipToday || target.getTime() <= now.getTime() + 60_000) {
      target.setDate(target.getDate() + 1);
    }

    await LocalNotifications.schedule({
      notifications: [
        {
          title: 'Time to reflect ✍️',
          body: "You haven't added an entry today. Take a quick moment for yourself.",
          id: 1,
          schedule: { at: target },
        },
      ],
    });
  } catch (err) {
    console.error('Error scheduling notification:', err);
  }
};
