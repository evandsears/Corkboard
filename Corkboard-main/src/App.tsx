import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { auth, db } from './firebase';
import { signInWithPopup, GoogleAuthProvider, onAuthStateChanged } from 'firebase/auth';
import {
  doc,
  setDoc,
  getDoc,
  serverTimestamp,
  collection,
  query,
  orderBy,
  onSnapshot,
} from 'firebase/firestore';
import { Feed } from './components/Feed';
import { CalendarView } from './components/CalendarView';
import { GalleryView } from './components/GalleryView';
import { BoardView } from './components/BoardView';
import { AdBanner } from './components/AdBanner';
import { Compose } from './components/Compose';
import { SettingsModal } from './components/SettingsModal';
import { OnboardingAuthScreen } from './components/OnboardingAuthScreen';
import {
  Plus,
  LayoutList,
  PieChart as PieChartIcon,
  Image as ImageIcon,
  Pin,
  Settings,
} from 'lucide-react';
import { AnimatePresence, motion } from 'motion/react';
import { CustomMood, Entry, ThemeMode } from './types';
import { matchesCustomMood, parseCustomMoodsFromDoc, toMoodSlug } from './lib/moods';
import { cn } from './lib/utils';

type TabView = 'feed' | 'gallery' | 'board' | 'calendar';

const fadeThroughVariants = {
  initial: {
    opacity: 0,
    y: 10,
  },
  animate: {
    opacity: 1,
    y: 0,
    transition: {
      duration: 0.24,
      ease: [0.2, 0, 0, 1] as const,
    },
  },
  exit: {
    opacity: 0,
    y: -6,
    transition: {
      duration: 0.14,
      ease: [0.3, 0, 1, 1] as const,
    },
  },
};

const NAV_ITEMS: { id: TabView; label: string; icon: React.ComponentType<{ size?: number; className?: string }> }[] = [
  { id: 'feed', label: 'Home', icon: LayoutList },
  { id: 'gallery', label: 'Gallery', icon: ImageIcon },
  { id: 'board', label: 'Board', icon: Pin },
  { id: 'calendar', label: 'Stats', icon: PieChartIcon },
];

export default function App() {
  const [user, setUser] = useState(auth.currentUser);
  const [isAuthReady, setIsAuthReady] = useState(false);
  const [isGoogleLoading, setIsGoogleLoading] = useState(false);
  const [googleError, setGoogleError] = useState<string | null>(null);

  const [isComposeOpen, setIsComposeOpen] = useState(false);
  const [isSettingsOpen, setIsSettingsOpen] = useState(false);
  const [editingEntry, setEditingEntry] = useState<Entry | null>(null);

  const [allEntries, setAllEntries] = useState<Entry[]>([]);
  const [loadingAllEntries, setLoadingAllEntries] = useState(true);
  const [customMoods, setCustomMoods] = useState<CustomMood[]>([]);
  const [lastReminderDate, setLastReminderDate] = useState<string | null>(null);
  const [postsLimit, setPostsLimit] = useState(20);
  const [view, setView] = useState<TabView>('feed');

  const entries = useMemo(() => allEntries.slice(0, postsLimit), [allEntries, postsLimit]);
  const hasMore = allEntries.length > postsLimit;
  const loadingEntries = loadingAllEntries;

  const [themeMode, setThemeMode] = useState<ThemeMode>(() => {
    if (typeof window === 'undefined') return 'system';
    const saved = localStorage.getItem('corkboard_theme_mode');
    if (saved === 'light' || saved === 'dark' || saved === 'system') return saved;
    return 'system';
  });

  useEffect(() => {
    if (typeof document === 'undefined') return;
    localStorage.setItem('corkboard_theme_mode', themeMode);
    if (themeMode === 'system') {
      document.documentElement.removeAttribute('data-theme');
    } else {
      document.documentElement.setAttribute('data-theme', themeMode);
    }
  }, [themeMode]);

  const touchStartX = useRef<number | null>(null);
  const touchStartY = useRef<number | null>(null);
  const TABS: TabView[] = ['feed', 'gallery', 'board', 'calendar'];

  const handleTouchStart = (e: React.TouchEvent) => {
    if (view === 'board') return;
    touchStartX.current = e.touches[0].clientX;
    touchStartY.current = e.touches[0].clientY;
  };

  const handleTouchEnd = (e: React.TouchEvent) => {
    if (view === 'board') return;
    if (touchStartX.current === null || touchStartY.current === null) return;
    const diffX = touchStartX.current - e.changedTouches[0].clientX;
    const diffY = touchStartY.current - e.changedTouches[0].clientY;
    touchStartX.current = null;
    touchStartY.current = null;

    if (Math.abs(diffX) > 60 && Math.abs(diffX) > Math.abs(diffY) * 1.6) {
      const currentIndex = TABS.indexOf(view);
      if (diffX > 0 && currentIndex < TABS.length - 1) {
        setView(TABS[currentIndex + 1]);
      } else if (diffX < 0 && currentIndex > 0) {
        setView(TABS[currentIndex - 1]);
      }
    }
  };

  const handleLoadMore = useCallback(() => {
    setPostsLimit((prev) => Math.min(prev + 20, 9990));
  }, []);

  const handleSelectTab = useCallback(
    (tabId: TabView) => {
      if (view !== tabId) {
        setView(tabId);
      } else if (window.scrollY > 0) {
        const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        window.scrollTo({ top: 0, behavior: prefersReducedMotion ? 'auto' : 'smooth' });
      }
    },
    [view]
  );

  useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, (currentUser) => {
      setUser(currentUser);
      setIsAuthReady(true);
      if (currentUser) {
        setPostsLimit(20);
      } else {
        setAllEntries([]);
        setCustomMoods([]);
        setLastReminderDate(null);
        import('./lib/notifications').then((m) => m.cancelDailyReminder());
      }
    });
    return () => unsubscribe();
  }, []);

  // All entries live subscription (used by feed pagination, stats, gallery, random, and filtering)
  useEffect(() => {
    if (!user) return;
    setLoadingAllEntries(true);
    const q = query(
      collection(db, 'users', user.uid, 'entries'),
      orderBy('createdAt', 'desc')
    );
    const unsubscribe = onSnapshot(
      q,
      (snapshot) => {
        const newEntries = snapshot.docs.map((d) => ({
          id: d.id,
          ...d.data(),
        })) as Entry[];
        setAllEntries(newEntries);
        setLoadingAllEntries(false);
      },
      (error) => {
        console.error('Error fetching all entries:', error);
        setLoadingAllEntries(false);
      }
    );
    return () => unsubscribe();
  }, [user]);

  // User profile, Custom Moods & account-wide reminder state live sync (matching Android AuthRepository)
  useEffect(() => {
    if (!user) return;
    const userRef = doc(db, 'users', user.uid);
    const unsubscribe = onSnapshot(
      userRef,
      (snapshot) => {
        if (snapshot.exists()) {
          const data = snapshot.data();
          const rawList = data.customMoods ?? data.custom_moods;
          setCustomMoods(parseCustomMoodsFromDoc(rawList));
          setLastReminderDate(
            typeof data.lastReminderDate === 'string' ? data.lastReminderDate : null
          );
          if (data.photoURL && data.photoURL !== user.photoURL) {
            setUser((prev) => (prev ? { ...prev, photoURL: data.photoURL } : prev));
          }
        } else {
          setCustomMoods([]);
          setLastReminderDate(null);
        }
      },
      (error) => {
        console.error('Error observing user profile:', error);
      }
    );
    return () => unsubscribe();
  }, [user?.uid]);

  const hasJournaledToday = useMemo(
    () =>
      allEntries.some((entry) => {
        if (!entry.createdAt) return false;
        const date = (entry.createdAt as any).toDate
          ? (entry.createdAt as any).toDate()
          : new Date((entry.createdAt as any).seconds * 1000);
        return new Date().toDateString() === date.toDateString();
      }),
    [allEntries]
  );

  // Keep local reminder state aligned with account-wide entries & cross-device reminder claim
  useEffect(() => {
    if (!user || loadingAllEntries) return;

    import('./lib/notifications').then((m) => {
      const remindedTodayElsewhere = lastReminderDate === m.getLocalDateKey();
      if (hasJournaledToday || remindedTodayElsewhere) {
        m.cancelDailyReminder();
      } else {
        m.scheduleDailyReminder(user.uid);
      }
    });
  }, [user?.uid, hasJournaledToday, loadingAllEntries, lastReminderDate]);

  const handleAddCustomMood = async (label: string, emoji: string, colorHex: string) => {
    if (!user) return;
    const slug = toMoodSlug(label);
    const id = slug || `custom_${Date.now()}`;
    const newMood: CustomMood = { id, label: label.trim(), emoji: emoji.trim() || '✨', colorHex };
    const updated = [
      ...customMoods.filter(
        (cm) => !matchesCustomMood(cm, id) && cm.label.toLowerCase() !== newMood.label.toLowerCase()
      ),
      newMood,
    ];
    await setDoc(doc(db, 'users', user.uid), { customMoods: updated }, { merge: true });
  };

  const handleDeleteCustomMood = async (moodToRemove: CustomMood) => {
    if (!user) return;
    const remaining = customMoods.filter(
      (cm) =>
        !matchesCustomMood(cm, moodToRemove.id) &&
        cm.label.toLowerCase() !== moodToRemove.label.toLowerCase()
    );
    await setDoc(doc(db, 'users', user.uid), { customMoods: remaining }, { merge: true });
  };

  const handleSignIn = async () => {
    const provider = new GoogleAuthProvider();
    try {
      setIsGoogleLoading(true);
      setGoogleError(null);
      const result = await signInWithPopup(auth, provider);

      const userRef = doc(db, 'users', result.user.uid);
      const userSnap = await getDoc(userRef);

      if (!userSnap.exists()) {
        const userData: any = {
          uid: result.user.uid,
          email: result.user.email,
          createdAt: serverTimestamp(),
        };
        if (result.user.displayName) userData.displayName = result.user.displayName;
        if (result.user.photoURL) userData.photoURL = result.user.photoURL;
        await setDoc(userRef, userData);
      }
    } catch (error: any) {
      console.error('Error signing in', error);
      if (error?.code !== 'auth/popup-closed-by-user') {
        setGoogleError(error?.message || 'Google Sign-In failed. Please try again.');
      }
    } finally {
      setIsGoogleLoading(false);
    }
  };

  if (!isAuthReady) {
    return (
      <div className="min-h-screen flex flex-col items-center justify-center bg-md-sys-color-background">
        <motion.div
          initial={{ scale: 0.85, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ duration: 0.4, ease: 'easeOut' }}
          className="flex flex-col items-center gap-5"
        >
          <motion.img
            animate={{ y: [0, -8, 0] }}
            transition={{ duration: 2, repeat: Infinity, ease: 'easeInOut' }}
            src="/favicon.png"
            alt="Corkboard Logo"
            className="w-20 h-20 object-contain drop-shadow-md"
          />
          <div className="flex flex-col items-center gap-2">
            <h2 className="text-2xl font-display text-md-sys-color-on-background">Corkboard</h2>
            <div className="flex gap-1.5">
              {[0, 1, 2].map((i) => (
                <motion.div
                  key={i}
                  animate={{ opacity: [0.3, 1, 0.3] }}
                  transition={{ duration: 1.4, repeat: Infinity, delay: i * 0.2 }}
                  className="w-2 h-2 rounded-full bg-md-sys-color-primary"
                />
              ))}
            </div>
          </div>
        </motion.div>
      </div>
    );
  }

  if (!user) {
    return (
      <OnboardingAuthScreen
        onGoogleSignIn={handleSignIn}
        isGoogleLoading={isGoogleLoading}
        googleError={googleError}
      />
    );
  }

  const renderHeaderAvatar = (photoURL: string | null | undefined) => {
    if (!photoURL) {
      return (
        <div className="w-[30px] h-[30px] rounded-full bg-md-sys-color-primary-container text-md-sys-color-on-primary-container flex items-center justify-center text-sm">
          👤
        </div>
      );
    }

    const isEmoji = !photoURL.startsWith('http') && !photoURL.startsWith('data:') && !photoURL.includes('/');
    if (isEmoji) {
      return (
        <div className="w-[30px] h-[30px] rounded-full bg-md-sys-color-primary-container/80 border border-md-sys-color-surface-variant/40 flex items-center justify-center select-none text-[16px] leading-none">
          {photoURL}
        </div>
      );
    }

    return (
      <img
        src={photoURL}
        alt="Profile"
        className="w-[30px] h-[30px] rounded-full object-cover border border-md-sys-color-surface-variant/60"
        referrerPolicy="no-referrer"
      />
    );
  };

  return (
    <div className="min-h-screen flex bg-md-sys-color-background text-md-sys-color-on-background font-sans selection:bg-md-sys-color-primary-container selection:text-md-sys-color-on-primary-container">
      {/* Desktop / Tablet Left NavigationRail (matching Android MainScreen.kt isTablet) */}
      <aside className="hidden md:flex flex-col items-center w-[88px] shrink-0 sticky top-0 h-screen bg-md-sys-color-background/80 backdrop-blur-md border-r border-md-sys-color-surface-variant/40 py-5 z-40">
        {/* Top Compose FAB inside NavigationRail */}
        <button
          type="button"
          onClick={() => {
            setEditingEntry(null);
            setIsComposeOpen(true);
          }}
          className="w-[54px] h-[54px] rounded-[18px] bg-md-sys-color-primary text-md-sys-color-on-primary shadow-md hover:shadow-lg hover:-translate-y-0.5 active:scale-95 transition-all flex items-center justify-center cursor-pointer mb-7"
          title="Add Entry"
          aria-label="Add Entry"
        >
          <Plus size={26} />
        </button>

        {/* Navigation Items */}
        <nav className="flex flex-col items-center gap-3 w-full px-2">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = view === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => handleSelectTab(id)}
                className="w-full flex flex-col items-center gap-1 py-1 group cursor-pointer"
              >
                <div
                  className={cn(
                    'w-14 h-8 rounded-full flex items-center justify-center transition-colors',
                    active
                      ? 'bg-md-sys-color-primary-container/60 text-md-sys-color-primary'
                      : 'text-md-sys-color-on-surface-variant group-hover:bg-md-sys-color-surface-variant/35 group-hover:text-md-sys-color-on-surface'
                  )}
                >
                  <Icon size={21} />
                </div>
                <span
                  className={cn(
                    'text-[11px] font-medium transition-colors',
                    active
                      ? 'text-md-sys-color-primary font-semibold'
                      : 'text-md-sys-color-on-surface-variant'
                  )}
                >
                  {label}
                </span>
              </button>
            );
          })}
        </nav>
      </aside>

      {/* Main Column */}
      <div
        className={cn(
          'flex-1 min-w-0 flex flex-col',
          view === 'board' ? 'h-screen overflow-hidden' : 'min-h-screen'
        )}
      >
        {/* Sticky Frosted Glass AppHeader (matching Android AppHeader.kt) */}
        <header className="sticky top-0 z-30 bg-md-sys-color-background/80 backdrop-blur-md border-b border-md-sys-color-surface-variant/40">
          <div className="max-w-6xl mx-auto px-4 sm:px-6 h-[60px] flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <img
                src="/favicon.png"
                alt="Corkboard Logo"
                className="w-9 h-9 object-contain drop-shadow-2xs"
              />
              <h1 className="text-[26px] leading-none font-display text-md-sys-color-on-background">
                Corkboard
              </h1>
            </div>

            <button
              type="button"
              onClick={() => setIsSettingsOpen(true)}
              className="flex items-center gap-1.5 px-1.5 py-1 rounded-[24px] border border-md-sys-color-surface-variant hover:bg-md-sys-color-surface-variant/30 transition-all active:scale-95 cursor-pointer"
              title="Settings"
              aria-label="Open Settings"
            >
              {renderHeaderAvatar(user.photoURL)}
              <Settings size={17} className="text-md-sys-color-on-surface-variant mr-1" />
            </button>
          </div>
        </header>

        {/* Main Content */}
        <main
          onTouchStart={handleTouchStart}
          onTouchEnd={handleTouchEnd}
          className={cn(
            'flex-1 w-full',
            view === 'board'
              ? 'relative overflow-hidden'
              : 'max-w-6xl mx-auto px-4 sm:px-6 pt-5 pb-8'
          )}
        >
          {view !== 'board' && <AdBanner />}

          <AnimatePresence mode="wait">
            <motion.div
              key={view}
              variants={fadeThroughVariants}
              initial="initial"
              animate="animate"
              exit="exit"
              className={cn('focus:outline-none', view === 'board' && 'w-full h-full')}
            >
              {view === 'feed' && (
                <Feed
                  entries={entries}
                  allEntries={allEntries}
                  customMoods={customMoods}
                  loading={loadingEntries}
                  hasMore={hasMore}
                  onLoadMore={handleLoadMore}
                  onEdit={(entry) => {
                    setEditingEntry(entry);
                    setIsComposeOpen(true);
                  }}
                />
              )}
              {view === 'calendar' && (
                <CalendarView
                  entries={allEntries}
                  customMoods={customMoods}
                  loading={loadingAllEntries}
                />
              )}
              {view === 'gallery' && (
                <GalleryView
                  entries={allEntries}
                  customMoods={customMoods}
                  loading={loadingAllEntries}
                  onEdit={(entry) => {
                    setEditingEntry(entry);
                    setIsComposeOpen(true);
                  }}
                />
              )}
              {view === 'board' && (
                <BoardView
                  entries={allEntries}
                  customMoods={customMoods}
                  loading={loadingAllEntries}
                  onEdit={(entry) => {
                    setEditingEntry(entry);
                    setIsComposeOpen(true);
                  }}
                />
              )}
            </motion.div>
          </AnimatePresence>
        </main>
      </div>

      {/* Mobile Floating Action Button */}
      <div className="md:hidden fixed bottom-20 right-4 z-40">
        <button
          type="button"
          onClick={() => {
            setEditingEntry(null);
            setIsComposeOpen(true);
          }}
          className="w-[60px] h-[60px] bg-md-sys-color-primary text-md-sys-color-on-primary rounded-[20px] shadow-lg hover:shadow-xl active:scale-95 transition-all flex items-center justify-center cursor-pointer"
          aria-label="Add Entry"
        >
          <Plus size={28} />
        </button>
      </div>

      {/* Mobile Frosted Glass Bottom Navigation Bar */}
      <nav className="md:hidden fixed bottom-0 left-0 right-0 bg-md-sys-color-background/85 backdrop-blur-md border-t border-md-sys-color-surface-variant/45 z-40">
        <div className="max-w-md mx-auto flex justify-around items-center h-16 px-2">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = view === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => handleSelectTab(id)}
                className="flex flex-col items-center justify-center flex-1 h-full gap-1 cursor-pointer"
              >
                <div
                  className={cn(
                    'w-12 h-7 rounded-full flex items-center justify-center transition-colors',
                    active
                      ? 'bg-md-sys-color-primary-container/50 text-md-sys-color-primary'
                      : 'text-md-sys-color-on-surface-variant'
                  )}
                >
                  <Icon size={22} />
                </div>
                <span
                  className={cn(
                    'text-[10px]',
                    active
                      ? 'text-md-sys-color-primary font-semibold'
                      : 'text-md-sys-color-on-surface-variant font-medium'
                  )}
                >
                  {label}
                </span>
              </button>
            );
          })}
        </div>
      </nav>

      {/* Compose Modal */}
      <AnimatePresence>
        {isComposeOpen && (
          <Compose
            entryToEdit={editingEntry || undefined}
            customMoods={customMoods}
            onAddCustomMood={handleAddCustomMood}
            onClose={() => {
              setIsComposeOpen(false);
              setEditingEntry(null);
            }}
          />
        )}
      </AnimatePresence>

      {/* Settings Modal */}
      <AnimatePresence>
        {isSettingsOpen && (
          <SettingsModal
            onClose={() => setIsSettingsOpen(false)}
            onUserUpdate={(updatedUser) => setUser(updatedUser)}
            themeMode={themeMode}
            onThemeModeChange={setThemeMode}
            customMoods={customMoods}
            onDeleteCustomMood={handleDeleteCustomMood}
          />
        )}
      </AnimatePresence>
    </div>
  );
}
