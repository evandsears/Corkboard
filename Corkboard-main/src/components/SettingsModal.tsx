import React, { useState, useRef } from 'react';
import { createPortal } from 'react-dom';
import { auth, db } from '../firebase';
import { updateProfile } from 'firebase/auth';
import {
  doc,
  updateDoc,
  writeBatch,
  collection,
  getDocs,
  getDoc,
  query,
  orderBy,
  Timestamp,
  serverTimestamp,
} from 'firebase/firestore';
import {
  X,
  LogOut,
  Trash2,
  Loader2,
  AlertTriangle,
  Upload,
  Download,
  Shield,
  ChevronDown,
  ChevronUp,
  Edit2,
  Image as ImageIcon,
  Sun,
  Moon,
  Monitor,
  Check,
} from 'lucide-react';
import { motion, AnimatePresence } from 'motion/react';
import { CustomMood, ThemeMode } from '../types';
import { customMoodToInfo } from '../lib/moods';
import { cn } from '../lib/utils';

interface SettingsModalProps {
  onClose: () => void;
  onUserUpdate: (updatedUser: any) => void;
  themeMode: ThemeMode;
  onThemeModeChange: (mode: ThemeMode) => void;
  customMoods?: CustomMood[];
  onDeleteCustomMood?: (mood: CustomMood) => Promise<void> | void;
}

const PRESET_EMOJIS = [
  '🤠', '🧙‍♂️', '👩‍🚀', '🐻', '🐱', '🦊',
  '🐨', '🐼', '🦁', '🐯', '🤖', '👽',
  '🦖', '🍕', '🌟', '🎨', '💼', '🏡',
  '☕', '🧠', '🚲', '⚽', '🎯',
];

function renderAvatarPreview(photoURL: string | null | undefined) {
  if (!photoURL) {
    return (
      <div className="w-14 h-14 rounded-full bg-md-sys-color-primary-container text-md-sys-color-on-primary-container flex items-center justify-center text-2xl border-2 border-md-sys-color-primary-container">
        👤
      </div>
    );
  }
  const isEmoji =
    !photoURL.startsWith('http') &&
    !photoURL.startsWith('data:') &&
    !photoURL.includes('/');
  if (isEmoji) {
    return (
      <div className="w-14 h-14 rounded-full bg-md-sys-color-primary-container/70 border-2 border-md-sys-color-primary-container flex items-center justify-center text-[26px] leading-none select-none">
        {photoURL}
      </div>
    );
  }
  return (
    <img
      src={photoURL}
      alt="Profile avatar"
      className="w-14 h-14 rounded-full object-cover border-2 border-md-sys-color-primary-container"
      referrerPolicy="no-referrer"
    />
  );
}

export function SettingsModal({
  onClose,
  onUserUpdate,
  themeMode,
  onThemeModeChange,
  customMoods = [],
  onDeleteCustomMood,
}: SettingsModalProps) {
  const user = auth.currentUser;
  const [isAvatarExpanded, setIsAvatarExpanded] = useState(false);
  const [isSavingAvatar, setIsSavingAvatar] = useState(false);
  const [isExporting, setIsExporting] = useState(false);
  const [isImporting, setIsImporting] = useState(false);
  const [statusMessage, setStatusMessage] = useState<{ type: 'success' | 'error'; text: string } | null>(null);
  const [showPrivacyPolicy, setShowPrivacyPolicy] = useState(false);
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);

  const avatarFileInputRef = useRef<HTMLInputElement>(null);
  const importFileInputRef = useRef<HTMLInputElement>(null);

  if (!user || typeof document === 'undefined') return null;

  const handleSelectEmoji = async (emoji: string) => {
    try {
      setIsSavingAvatar(true);
      setStatusMessage(null);
      await updateProfile(user, { photoURL: emoji });
      await updateDoc(doc(db, 'users', user.uid), { photoURL: emoji });
      onUserUpdate({ ...user, photoURL: emoji });
    } catch (err) {
      console.error(err);
      setStatusMessage({ type: 'error', text: 'Failed to update profile icon.' });
    } finally {
      setIsSavingAvatar(false);
    }
  };

  const handleAvatarImageUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setStatusMessage({ type: 'error', text: 'Please select a valid image file.' });
      return;
    }

    setIsSavingAvatar(true);
    setStatusMessage(null);

    const reader = new FileReader();
    reader.onload = (event) => {
      const img = new Image();
      img.onload = async () => {
        try {
          const canvas = document.createElement('canvas');
          const maxDim = 160;
          let width = img.width;
          let height = img.height;
          if (width > height && width > maxDim) {
            height = Math.round((height * maxDim) / width);
            width = maxDim;
          } else if (height > maxDim) {
            width = Math.round((width * maxDim) / height);
            height = maxDim;
          }
          canvas.width = width;
          canvas.height = height;
          const ctx = canvas.getContext('2d');
          ctx?.drawImage(img, 0, 0, width, height);
          const dataUrl = canvas.toDataURL('image/jpeg', 0.85);

          await updateProfile(user, { photoURL: dataUrl });
          await updateDoc(doc(db, 'users', user.uid), { photoURL: dataUrl });
          onUserUpdate({ ...user, photoURL: dataUrl });
        } catch (err) {
          console.error(err);
          setStatusMessage({ type: 'error', text: 'Failed to update profile image.' });
        } finally {
          setIsSavingAvatar(false);
        }
      };
      img.src = event.target?.result as string;
    };
    reader.readAsDataURL(file);
    if (avatarFileInputRef.current) avatarFileInputRef.current.value = '';
  };

  const handleExportJson = async () => {
    try {
      setIsExporting(true);
      setStatusMessage(null);
      const q = query(
        collection(db, 'users', user.uid, 'entries'),
        orderBy('createdAt', 'desc')
      );
      const snap = await getDocs(q);
      const payload = snap.docs.map((d) => {
        const data = d.data();
        const item: Record<string, any> = {
          id: d.id,
          uid: data.uid || user.uid,
          favorite: data.favorite === true,
        };
        if (data.content) item.content = data.content;
        if (data.mood) item.mood = data.mood;
        if (data.image) item.image = data.image;
        if (data.createdAt?.toDate) {
          item.createdAtMs = data.createdAt.toDate().getTime();
        }
        return item;
      });

      const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      const now = new Date();
      const stamp = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}`;
      a.href = url;
      a.download = `corkboard_backup_${stamp}.json`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
      setStatusMessage({ type: 'success', text: `Exported ${payload.length} entries!` });
    } catch (err: any) {
      console.error(err);
      setStatusMessage({ type: 'error', text: err?.message || 'Export failed.' });
    } finally {
      setIsExporting(false);
    }
  };

  const handleImportJson = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setIsImporting(true);
    setStatusMessage(null);

    try {
      const text = await file.text();
      const parsed = JSON.parse(text);
      if (!Array.isArray(parsed)) {
        throw new Error('Invalid backup format. Expected a JSON array of entries.');
      }

      const entriesRef = collection(db, 'users', user.uid, 'entries');
      let imported = 0;

      // Batch in chunks of 400 (Firestore max batch is 500)
      for (let i = 0; i < parsed.length; i += 400) {
        const batch = writeBatch(db);
        const chunk = parsed.slice(i, i + 400);
        for (const obj of chunk) {
          if (typeof obj !== 'object' || obj === null) continue;
          const entryData: Record<string, any> = {
            uid: user.uid,
            favorite: Boolean(obj.favorite),
            createdAt: typeof obj.createdAtMs === 'number'
              ? Timestamp.fromMillis(obj.createdAtMs)
              : serverTimestamp(),
          };
          if (typeof obj.content === 'string' && obj.content.trim()) {
            entryData.content = obj.content;
          }
          if (typeof obj.mood === 'string' && obj.mood.trim()) {
            entryData.mood = obj.mood;
          }
          if (typeof obj.image === 'string' && obj.image.trim()) {
            entryData.image = obj.image;
          }
          if (!entryData.content && !entryData.image) continue;

          const newDocRef = doc(entriesRef);
          batch.set(newDocRef, entryData);
          imported++;
        }
        await batch.commit();
      }

      setStatusMessage({ type: 'success', text: `Successfully restored ${imported} entries!` });
    } catch (err: any) {
      console.error(err);
      setStatusMessage({ type: 'error', text: err?.message || 'Failed to import backup file.' });
    } finally {
      setIsImporting(false);
      if (importFileInputRef.current) importFileInputRef.current.value = '';
    }
  };

  const handleDeleteAllData = async () => {
    try {
      setIsDeleting(true);
      const entriesSnap = await getDocs(collection(db, 'users', user.uid, 'entries'));
      const batch = writeBatch(db);
      entriesSnap.docs.forEach((d) => batch.delete(d.ref));
      const userRef = doc(db, 'users', user.uid);
      const userSnap = await getDoc(userRef);
      if (userSnap.exists()) batch.delete(userRef);
      await batch.commit();

      try {
        await user.delete();
      } catch {
        await auth.signOut();
      }
      onClose();
    } catch (err: any) {
      console.error(err);
      setStatusMessage({ type: 'error', text: err?.message || 'Failed to delete data.' });
      setShowDeleteConfirm(false);
    } finally {
      setIsDeleting(false);
    }
  };

  const handleSignOut = async () => {
    await auth.signOut();
    onClose();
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
        className="bg-md-sys-color-surface w-full max-w-[560px] rounded-t-[28px] sm:rounded-[28px] shadow-2xl border border-md-sys-color-surface-variant/40 overflow-hidden flex flex-col max-h-[90dvh]"
      >
        {/* Drag Handle (mobile) */}
        <div className="flex justify-center pt-3 pb-1 sm:hidden">
          <div className="w-8 h-1 rounded-full bg-md-sys-color-on-surface-variant/30" />
        </div>

        {/* Scrollable Content */}
        <div className="overflow-y-auto px-5 py-5 flex flex-col gap-5">
          {/* Header Row */}
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-xl font-bold text-md-sys-color-on-surface">Settings</h2>
              <p className="text-xs text-md-sys-color-on-surface-variant">
                Preferences &amp; corkboard configuration
              </p>
            </div>
            <button
              type="button"
              onClick={onClose}
              className="w-9 h-9 rounded-full bg-md-sys-color-surface-variant/50 hover:bg-md-sys-color-surface-variant flex items-center justify-center text-md-sys-color-on-surface-variant transition-colors cursor-pointer"
              aria-label="Close settings"
            >
              <X size={18} />
            </button>
          </div>

          {statusMessage && (
            <div
              className={cn(
                'px-3.5 py-2.5 rounded-[14px] text-xs font-medium',
                statusMessage.type === 'success'
                  ? 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300 border border-emerald-500/30'
                  : 'bg-md-sys-color-error-container text-md-sys-color-on-error-container'
              )}
            >
              {statusMessage.text}
            </div>
          )}

          {/* 1. Hero Profile Card */}
          <div className="rounded-[24px] bg-md-sys-color-surface-variant/35 border border-md-sys-color-surface-variant/60 p-4 flex flex-col gap-3.5">
            <div className="flex items-center gap-3.5">
              <div className="relative shrink-0">
                {renderAvatarPreview(user.photoURL)}
                <button
                  type="button"
                  onClick={() => setIsAvatarExpanded(!isAvatarExpanded)}
                  className="absolute -bottom-0.5 -right-0.5 w-5 h-5 rounded-full bg-md-sys-color-primary text-md-sys-color-on-primary flex items-center justify-center shadow-xs cursor-pointer"
                  aria-label="Edit avatar"
                >
                  <Edit2 size={10} />
                </button>
              </div>

              <div className="flex-1 min-w-0 flex flex-col gap-1">
                <span className="text-base font-bold text-md-sys-color-on-surface truncate">
                  {user.displayName || user.email || 'Micro-Journaler'}
                </span>
                {user.displayName && user.email && (
                  <span className="text-xs text-md-sys-color-on-surface-variant truncate">
                    {user.email}
                  </span>
                )}
                <span className="self-start px-2 py-0.5 rounded-[12px] bg-md-sys-color-surface-variant text-[10px] font-semibold text-md-sys-color-on-surface-variant">
                  Cloud Sync Active
                </span>
              </div>

              <button
                type="button"
                onClick={() => setIsAvatarExpanded(!isAvatarExpanded)}
                className="px-3 py-1.5 rounded-[14px] bg-md-sys-color-secondary-container text-md-sys-color-on-secondary-container text-xs font-bold hover:opacity-90 transition-opacity cursor-pointer shrink-0"
              >
                {isAvatarExpanded ? 'Done' : 'Change'}
              </button>
            </div>

            <AnimatePresence>
              {isAvatarExpanded && (
                <motion.div
                  initial={{ opacity: 0, height: 0 }}
                  animate={{ opacity: 1, height: 'auto' }}
                  exit={{ opacity: 0, height: 0 }}
                  className="overflow-hidden flex flex-col gap-2.5 pt-2 border-t border-md-sys-color-surface-variant/50"
                >
                  <span className="text-[10px] font-bold tracking-wider uppercase text-md-sys-color-primary">
                    CHOOSE ICON OR UPLOAD PHOTO
                  </span>
                  <div className="flex flex-wrap gap-2">
                    {PRESET_EMOJIS.map((emoji) => {
                      const isSelected = user.photoURL === emoji;
                      return (
                        <button
                          key={emoji}
                          type="button"
                          disabled={isSavingAvatar}
                          onClick={() => handleSelectEmoji(emoji)}
                          className={cn(
                            'w-10 h-10 rounded-full flex items-center justify-center text-xl transition-all cursor-pointer',
                            isSelected
                              ? 'bg-md-sys-color-primary-container border-2 border-md-sys-color-primary scale-105'
                              : 'bg-md-sys-color-surface border border-md-sys-color-surface-variant/50 hover:scale-105'
                          )}
                        >
                          {emoji}
                        </button>
                      );
                    })}

                    <input
                      ref={avatarFileInputRef}
                      type="file"
                      accept="image/*"
                      className="hidden"
                      onChange={handleAvatarImageUpload}
                    />
                    <button
                      type="button"
                      disabled={isSavingAvatar}
                      onClick={() => avatarFileInputRef.current?.click()}
                      className="w-10 h-10 rounded-full bg-md-sys-color-primary-container/50 border border-md-sys-color-primary/50 text-md-sys-color-primary flex items-center justify-center hover:bg-md-sys-color-primary-container transition-colors cursor-pointer"
                      title="Upload custom photo"
                    >
                      {isSavingAvatar ? <Loader2 size={18} className="animate-spin" /> : <ImageIcon size={18} />}
                    </button>
                  </div>
                </motion.div>
              )}
            </AnimatePresence>
          </div>

          {/* 2. APPEARANCE GROUP */}
          <div className="flex flex-col gap-2">
            <span className="px-1 text-[10px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
              APPEARANCE
            </span>
            <div className="rounded-[22px] bg-md-sys-color-surface-variant/25 border border-md-sys-color-surface-variant/50 p-4 flex flex-col gap-3">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-[12px] bg-md-sys-color-primary-container/60 text-md-sys-color-primary flex items-center justify-center shrink-0">
                  {themeMode === 'light' ? (
                    <Sun size={20} />
                  ) : themeMode === 'dark' ? (
                    <Moon size={20} />
                  ) : (
                    <Monitor size={20} />
                  )}
                </div>
                <div>
                  <h4 className="text-sm font-semibold text-md-sys-color-on-surface">Theme</h4>
                  <p className="text-xs text-md-sys-color-on-surface-variant">
                    {themeMode === 'system'
                      ? 'Follows device system settings'
                      : themeMode === 'light'
                      ? 'Cozy light corkboard canvas'
                      : 'Rich warm dark mode'}
                  </p>
                </div>
              </div>

              {/* M3 Segmented Button Row */}
              <div className="grid grid-cols-3 rounded-full border border-md-sys-color-outline/40 overflow-hidden bg-md-sys-color-surface">
                {(['system', 'light', 'dark'] as ThemeMode[]).map((mode, idx) => {
                  const active = themeMode === mode;
                  const label = mode === 'system' ? 'System' : mode === 'light' ? 'Light' : 'Dark';
                  return (
                    <button
                      key={mode}
                      type="button"
                      onClick={() => onThemeModeChange(mode)}
                      className={cn(
                        'py-2 px-2 text-xs flex items-center justify-center gap-1.5 transition-colors cursor-pointer',
                        idx > 0 && 'border-l border-md-sys-color-outline/30',
                        active
                          ? 'bg-md-sys-color-secondary-container text-md-sys-color-on-secondary-container font-bold'
                          : 'text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/30 font-medium'
                      )}
                    >
                      {active && <Check size={14} />}
                      <span>{label}</span>
                    </button>
                  );
                })}
              </div>
            </div>
          </div>

          {/* 3. DATA & MEMORIES GROUP */}
          <div className="flex flex-col gap-2">
            <span className="px-1 text-[10px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
              DATA &amp; MEMORIES
            </span>
            <div className="rounded-[22px] bg-md-sys-color-surface-variant/25 border border-md-sys-color-surface-variant/50 overflow-hidden divide-y divide-md-sys-color-surface-variant/40">
              {/* Export */}
              <div className="p-4 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="w-10 h-10 rounded-[12px] bg-md-sys-color-primary-container/60 text-md-sys-color-primary flex items-center justify-center shrink-0">
                    <Download size={19} />
                  </div>
                  <div className="min-w-0">
                    <h4 className="text-sm font-semibold text-md-sys-color-on-surface">
                      Export Micro-Journal
                    </h4>
                    <p className="text-xs text-md-sys-color-on-surface-variant truncate">
                      Download full entries &amp; mood log as JSON
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  disabled={isExporting}
                  onClick={handleExportJson}
                  className="px-3.5 py-1.5 rounded-[14px] border border-md-sys-color-outline/40 text-xs font-bold text-md-sys-color-primary hover:bg-md-sys-color-primary-container/20 transition-colors cursor-pointer shrink-0"
                >
                  {isExporting ? 'Saving...' : 'Export'}
                </button>
              </div>

              {/* Import */}
              <div className="p-4 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="w-10 h-10 rounded-[12px] bg-md-sys-color-primary-container/60 text-md-sys-color-primary flex items-center justify-center shrink-0">
                    <Upload size={19} />
                  </div>
                  <div className="min-w-0">
                    <h4 className="text-sm font-semibold text-md-sys-color-on-surface">
                      Import &amp; Restore
                    </h4>
                    <p className="text-xs text-md-sys-color-on-surface-variant truncate">
                      Restore entries from a JSON backup file
                    </p>
                  </div>
                </div>
                <input
                  ref={importFileInputRef}
                  type="file"
                  accept="application/json,.json"
                  className="hidden"
                  onChange={handleImportJson}
                />
                <button
                  type="button"
                  disabled={isImporting}
                  onClick={() => importFileInputRef.current?.click()}
                  className="px-3.5 py-1.5 rounded-[14px] bg-md-sys-color-secondary-container text-md-sys-color-on-secondary-container text-xs font-bold hover:opacity-90 transition-opacity cursor-pointer shrink-0"
                >
                  {isImporting ? 'Restoring...' : 'Import'}
                </button>
              </div>
            </div>
          </div>

          {/* 4. CUSTOM MOODS GROUP (if any exist) */}
          {customMoods.length > 0 && (
            <div className="flex flex-col gap-2">
              <span className="px-1 text-[10px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
                CUSTOM MOODS ({customMoods.length})
              </span>
              <div className="rounded-[22px] bg-md-sys-color-surface-variant/25 border border-md-sys-color-surface-variant/50 p-4 flex flex-col gap-2.5">
                <p className="text-xs text-md-sys-color-on-surface-variant">
                  Moods synced across Android and Web. Click X to remove.
                </p>
                <div className="flex flex-wrap gap-2">
                  {customMoods.map((cm) => {
                    const info = customMoodToInfo(cm);
                    return (
                      <div
                        key={cm.id}
                        className="inline-flex items-center gap-1.5 pl-2.5 pr-1 py-1 rounded-[16px]"
                        style={{
                          backgroundColor: info.pillBgColor,
                          color: info.pillTextColor,
                          border: `1px solid ${info.pillTextColor}33`,
                        }}
                      >
                        <span className="text-sm">{info.emoji}</span>
                        <span className="text-[11px] font-bold">{info.label}</span>
                        {onDeleteCustomMood && (
                          <button
                            type="button"
                            onClick={() => onDeleteCustomMood(cm)}
                            className="w-5 h-5 rounded-full flex items-center justify-center hover:bg-black/10 transition-colors cursor-pointer"
                            aria-label={`Delete ${info.label}`}
                          >
                            <X size={12} />
                          </button>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          {/* 5. ABOUT & LEGAL GROUP */}
          <div className="flex flex-col gap-2">
            <span className="px-1 text-[10px] font-bold tracking-wider uppercase text-md-sys-color-on-surface-variant/80">
              ABOUT &amp; LEGAL
            </span>
            <div className="rounded-[22px] bg-md-sys-color-surface-variant/25 border border-md-sys-color-surface-variant/50 overflow-hidden divide-y divide-md-sys-color-surface-variant/40">
              <button
                type="button"
                onClick={() => setShowPrivacyPolicy(!showPrivacyPolicy)}
                className="w-full p-4 flex flex-col gap-2 text-left cursor-pointer hover:bg-md-sys-color-surface-variant/20 transition-colors"
              >
                <div className="flex items-center justify-between w-full">
                  <div className="flex items-center gap-3">
                    <div className="w-10 h-10 rounded-[12px] bg-md-sys-color-primary-container/60 text-md-sys-color-primary flex items-center justify-center shrink-0">
                      <Shield size={19} />
                    </div>
                    <div>
                      <h4 className="text-sm font-semibold text-md-sys-color-on-surface">
                        Privacy &amp; Data Safety
                      </h4>
                      <p className="text-xs text-md-sys-color-on-surface-variant">
                        100% private, zero-tracking architecture
                      </p>
                    </div>
                  </div>
                  {showPrivacyPolicy ? <ChevronUp size={18} /> : <ChevronDown size={18} />}
                </div>
                {showPrivacyPolicy && (
                  <p className="text-xs text-md-sys-color-on-surface-variant bg-md-sys-color-surface-variant/40 p-3 rounded-[14px] leading-relaxed">
                    Corkboard is engineered with zero-trust local and cloud privacy. Your journal notes, reflections, emotions, and attached photos belong solely to you. Your data is never sold, trained on, or shared with third parties.
                  </p>
                )}
              </button>

              <div className="px-4 py-3.5 flex items-center justify-between text-xs">
                <span className="text-md-sys-color-on-surface-variant font-medium">Version</span>
                <span className="text-md-sys-color-outline font-medium">
                  2.2 • Web Synced Edition
                </span>
              </div>
            </div>
          </div>

          {/* 6. DANGER ZONE */}
          <div className="flex flex-col gap-2">
            <span className="px-1 text-[10px] font-bold tracking-wider uppercase text-md-sys-color-error">
              DANGER ZONE
            </span>
            <div className="rounded-[22px] bg-md-sys-color-error-container/25 border border-md-sys-color-error/25 p-4 flex flex-col gap-3">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-[12px] bg-md-sys-color-error/15 text-md-sys-color-error flex items-center justify-center shrink-0">
                  <AlertTriangle size={20} />
                </div>
                <div>
                  <h4 className="text-sm font-semibold text-md-sys-color-error">Wipe All Data</h4>
                  <p className="text-xs text-md-sys-color-error/80">
                    Irreversibly delete all memories, notes, and profile data
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setShowDeleteConfirm(true)}
                className="w-full py-2.5 rounded-[14px] bg-md-sys-color-error text-md-sys-color-on-error text-xs font-bold flex items-center justify-center gap-2 hover:opacity-90 transition-opacity cursor-pointer"
              >
                <Trash2 size={16} />
                <span>Delete All Journal Data</span>
              </button>
            </div>
          </div>

          {/* 7. SIGN OUT */}
          <button
            type="button"
            onClick={handleSignOut}
            className="w-full py-3 rounded-[16px] border border-md-sys-color-outline/40 text-sm font-bold text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/30 flex items-center justify-center gap-2 transition-colors cursor-pointer"
          >
            <LogOut size={17} />
            <span>Sign Out</span>
          </button>
        </div>
      </motion.div>

      {/* Delete Confirmation Alert */}
      {showDeleteConfirm && (
        <div
          onClick={() => !isDeleting && setShowDeleteConfirm(false)}
          className="fixed inset-0 z-[70] flex items-center justify-center bg-black/55 backdrop-blur-xs p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="bg-md-sys-color-surface w-full max-w-sm rounded-[24px] p-6 shadow-2xl border border-md-sys-color-surface-variant/50 flex flex-col gap-4"
          >
            <div className="flex items-center gap-2.5 text-md-sys-color-error">
              <AlertTriangle size={24} />
              <h3 className="text-lg font-bold">Wipe All Journal Data?</h3>
            </div>
            <p className="text-sm text-md-sys-color-on-surface-variant leading-relaxed">
              This will permanently erase all journal entries, photos, moods, and profile settings. This action is absolute and cannot be undone.
            </p>
            <div className="flex justify-end gap-2 mt-2">
              <button
                type="button"
                disabled={isDeleting}
                onClick={() => setShowDeleteConfirm(false)}
                className="px-4 py-2 rounded-[16px] text-sm font-semibold text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/40 cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isDeleting}
                onClick={handleDeleteAllData}
                className="px-4 py-2 rounded-[16px] bg-md-sys-color-error text-md-sys-color-on-error text-sm font-bold hover:opacity-90 cursor-pointer"
              >
                {isDeleting ? 'Wiping...' : 'Wipe Everything'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>,
    document.body
  );
}
