import React, { useState, useEffect, useMemo, useRef, useCallback } from 'react';
import { doc, updateDoc } from 'firebase/firestore';
import { Shuffle } from 'lucide-react';
import { db, auth } from '../firebase';
import { CustomMood, Entry } from '../types';
import { getVisibleBoardDecorations, getVisibleBoardSlots } from '../lib/boardLayout';
import { ShuffleAnimPhase, StickyNote } from './StickyNote';
import { BoardDecoration } from './BoardDecoration';
import { GalleryDetailCardDialog } from './GalleryDetailCardDialog';

interface BoardViewProps {
  entries: Entry[];
  customMoods?: CustomMood[];
  onEdit: (entry: Entry) => void;
  loading?: boolean;
}

const MIN_SCALE = 0.45;
const MAX_SCALE = 1.5;
const DEFAULT_SCALE = 0.94;

function useIsDarkTheme(): boolean {
  const getDark = () => {
    if (typeof document === 'undefined') return false;
    const attr = document.documentElement.getAttribute('data-theme');
    if (attr === 'dark') return true;
    if (attr === 'light') return false;
    return window.matchMedia('(prefers-color-scheme: dark)').matches;
  };

  const [isDark, setIsDark] = useState<boolean>(getDark);

  useEffect(() => {
    const update = () => setIsDark(getDark());
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    mq.addEventListener('change', update);

    const observer = new MutationObserver(update);
    observer.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ['data-theme'],
    });

    return () => {
      mq.removeEventListener('change', update);
      observer.disconnect();
    };
  }, []);

  return isDark;
}

export function BoardView({
  entries,
  customMoods = [],
  onEdit,
  loading,
}: BoardViewProps) {
  const isDark = useIsDarkTheme();
  const viewportRef = useRef<HTMLDivElement | null>(null);

  const [viewportSize, setViewportSize] = useState({ width: 0, height: 0 });
  const [camera, setCamera] = useState({ x: 0, y: 0, scale: DEFAULT_SCALE });
  const cameraRef = useRef(camera);
  cameraRef.current = camera;

  const hasCenteredRef = useRef(false);
  const [shuffleSeed, setShuffleSeed] = useState(() =>
    Math.floor(Math.random() * 1_000_000)
  );
  const [shufflePhase, setShufflePhase] = useState<ShuffleAnimPhase>('idle');
  const [shuffleSpinDeg, setShuffleSpinDeg] = useState(0);
  const [shuffleCenter, setShuffleCenter] = useState({ x: 0, y: 0 });
  const shuffleTimersRef = useRef<number[]>([]);

  const [selectedEntryId, setSelectedEntryId] = useState<string | null>(null);

  const prefersReducedMotion = useMemo(() => {
    if (typeof window === 'undefined') return false;
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }, []);

  // Measure viewport & center camera on first layout
  useEffect(() => {
    const el = viewportRef.current;
    if (!el) return;

    const updateSize = () => {
      const w = el.clientWidth;
      const h = el.clientHeight;
      setViewportSize({ width: w, height: h });
      if (!hasCenteredRef.current && w > 0 && h > 0) {
        hasCenteredRef.current = true;
        setCamera({ x: w / 2, y: h / 2, scale: DEFAULT_SCALE });
      }
    };

    updateSize();
    const ro = new ResizeObserver(updateSize);
    ro.observe(el);
    return () => ro.disconnect();
  }, []);

  // Cleanup any pending shuffle animation timers on unmount
  useEffect(() => {
    return () => {
      shuffleTimersRef.current.forEach((id) => window.clearTimeout(id));
    };
  }, []);

  // Desktop wheel zoom toward cursor (non-passive so page doesn't scroll)
  useEffect(() => {
    const el = viewportRef.current;
    if (!el) return;

    const onWheel = (e: WheelEvent) => {
      e.preventDefault();
      const rect = el.getBoundingClientRect();
      const mx = e.clientX - rect.left;
      const my = e.clientY - rect.top;
      const factor = e.deltaY < 0 ? 1.1 : 0.91;

      setCamera((prev) => {
        const nextScale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, prev.scale * factor));
        const ratio = nextScale / prev.scale;
        return {
          x: mx - (mx - prev.x) * ratio,
          y: my - (my - prev.y) * ratio,
          scale: nextScale,
        };
      });
    };

    el.addEventListener('wheel', onWheel, { passive: false });
    return () => el.removeEventListener('wheel', onWheel);
  }, []);

  // Multi-pointer pan (1 finger / mouse) + pinch-to-zoom (2 fingers)
  const pointersRef = useRef<Map<number, { x: number; y: number }>>(new Map());
  const gestureRef = useRef<{
    startX: number;
    startY: number;
    origCamX: number;
    origCamY: number;
    moved: boolean;
    noteId: string | null;
    pinchStartDist: number | null;
    pinchStartScale: number;
    pinchStartMidX: number;
    pinchStartMidY: number;
    pinchOrigCamX: number;
    pinchOrigCamY: number;
  } | null>(null);

  const [isDragging, setIsDragging] = useState(false);

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    const el = viewportRef.current;
    if (!el) return;

    el.setPointerCapture(e.pointerId);
    pointersRef.current.set(e.pointerId, { x: e.clientX, y: e.clientY });

    const pointers = Array.from(pointersRef.current.values());
    const cam = cameraRef.current;

    if (pointers.length === 1) {
      const target = e.target as HTMLElement | null;
      const noteEl = target?.closest<HTMLElement>('[data-board-note-id]');
      setIsDragging(true);
      gestureRef.current = {
        startX: e.clientX,
        startY: e.clientY,
        origCamX: cam.x,
        origCamY: cam.y,
        moved: false,
        noteId: noteEl?.dataset.boardNoteId ?? null,
        pinchStartDist: null,
        pinchStartScale: cam.scale,
        pinchStartMidX: 0,
        pinchStartMidY: 0,
        pinchOrigCamX: cam.x,
        pinchOrigCamY: cam.y,
      };
    } else if (pointers.length === 2) {
      const rect = el.getBoundingClientRect();
      const [p1, p2] = pointers;
      const dist = Math.hypot(p2.x - p1.x, p2.y - p1.y);
      const midX = (p1.x + p2.x) / 2 - rect.left;
      const midY = (p1.y + p2.y) / 2 - rect.top;
      gestureRef.current = {
        startX: midX,
        startY: midY,
        origCamX: cam.x,
        origCamY: cam.y,
        moved: true,
        noteId: null,
        pinchStartDist: Math.max(10, dist),
        pinchStartScale: cam.scale,
        pinchStartMidX: midX,
        pinchStartMidY: midY,
        pinchOrigCamX: cam.x,
        pinchOrigCamY: cam.y,
      };
    }
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!pointersRef.current.has(e.pointerId) || !gestureRef.current) return;
    pointersRef.current.set(e.pointerId, { x: e.clientX, y: e.clientY });

    const pointers = Array.from(pointersRef.current.values());
    const g = gestureRef.current;

    if (pointers.length === 2 && g.pinchStartDist !== null) {
      const el = viewportRef.current;
      if (!el) return;
      const rect = el.getBoundingClientRect();
      const [p1, p2] = pointers;
      const dist = Math.hypot(p2.x - p1.x, p2.y - p1.y);
      const midX = (p1.x + p2.x) / 2 - rect.left;
      const midY = (p1.y + p2.y) / 2 - rect.top;

      const nextScale = Math.max(
        MIN_SCALE,
        Math.min(MAX_SCALE, g.pinchStartScale * (dist / g.pinchStartDist))
      );
      const ratio = nextScale / g.pinchStartScale;
      const nextX = midX - (g.pinchStartMidX - g.pinchOrigCamX) * ratio;
      const nextY = midY - (g.pinchStartMidY - g.pinchOrigCamY) * ratio;

      setCamera({ x: nextX, y: nextY, scale: nextScale });
      return;
    }

    if (pointers.length === 1 && g.pinchStartDist === null) {
      const dx = e.clientX - g.startX;
      const dy = e.clientY - g.startY;
      if (Math.hypot(dx, dy) > 6) g.moved = true;
      if (g.moved) {
        setCamera((prev) => ({
          ...prev,
          x: g.origCamX + dx,
          y: g.origCamY + dy,
        }));
      }
    }
  };

  const handlePointerEnd = (e: React.PointerEvent<HTMLDivElement>) => {
    const el = viewportRef.current;
    if (el && el.hasPointerCapture(e.pointerId)) {
      el.releasePointerCapture(e.pointerId);
    }
    pointersRef.current.delete(e.pointerId);

    if (pointersRef.current.size === 0) {
      setIsDragging(false);
      const g = gestureRef.current;
      gestureRef.current = null;
      if (g && !g.moved && g.noteId && shufflePhase === 'idle') {
        setSelectedEntryId(g.noteId);
      }
    } else if (pointersRef.current.size === 1) {
      // Transition cleanly from 2-finger pinch back to 1-finger pan
      const remaining = Array.from(pointersRef.current.values())[0];
      const cam = cameraRef.current;
      gestureRef.current = {
        startX: remaining.x,
        startY: remaining.y,
        origCamX: cam.x,
        origCamY: cam.y,
        moved: true,
        noteId: null,
        pinchStartDist: null,
        pinchStartScale: cam.scale,
        pinchStartMidX: 0,
        pinchStartMidY: 0,
        pinchOrigCamX: cam.x,
        pinchOrigCamY: cam.y,
      };
    }
  };

  // M3 Expressive Shuffle: Gather to screen center → Re-seed → Spring Burst Scatter
  const handleShuffle = useCallback(() => {
    if (shufflePhase !== 'idle' || entries.length === 0) return;

    setShuffleSpinDeg((d) => d + 360);

    if (prefersReducedMotion) {
      setShuffleSeed(Math.floor(Math.random() * 1_000_000));
      return;
    }

    const cam = cameraRef.current;
    const centerWorldX = (viewportSize.width / 2 - cam.x) / cam.scale;
    const centerWorldY = (viewportSize.height / 2 - cam.y) / cam.scale;
    setShuffleCenter({ x: centerWorldX, y: centerWorldY });
    setShufflePhase('gather');

    const t1 = window.setTimeout(() => {
      setShuffleSeed(Math.floor(Math.random() * 1_000_000));
      setShufflePhase('burst-prep');

      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          setShufflePhase('burst');
          const t2 = window.setTimeout(() => {
            setShufflePhase('idle');
          }, 640);
          shuffleTimersRef.current.push(t2);
        });
      });
    }, 360);

    shuffleTimersRef.current.push(t1);
  }, [shufflePhase, entries.length, prefersReducedMotion, viewportSize.width, viewportSize.height]);

  const toggleFavorite = useCallback(async (entry: Entry) => {
    if (!auth.currentUser) return;
    try {
      await updateDoc(doc(db, 'users', auth.currentUser.uid, 'entries', entry.id), {
        favorite: !entry.favorite,
      });
    } catch (error) {
      console.error('Error updating favorite status:', error);
    }
  }, []);

  // Infinite tiled virtualization: only visible cells (+ buffer) are mounted
  const visibleSlots = useMemo(
    () =>
      getVisibleBoardSlots(
        entries,
        camera.x,
        camera.y,
        camera.scale,
        viewportSize.width,
        viewportSize.height,
        shuffleSeed
      ),
    [entries, camera.x, camera.y, camera.scale, viewportSize.width, viewportSize.height, shuffleSeed]
  );

  const visibleDecorations = useMemo(
    () => getVisibleBoardDecorations(visibleSlots, shuffleSeed),
    [visibleSlots, shuffleSeed]
  );

  const selectedEntry = useMemo(
    () => (selectedEntryId ? entries.find((e) => e.id === selectedEntryId) ?? null : null),
    [selectedEntryId, entries]
  );

  // World-space locked corkboard grain pattern (pans 1:1 with notes & scales with zoom)
  const s1 = 22 * camera.scale;
  const s2 = 34 * camera.scale;
  const boardSurfaceStyle: React.CSSProperties = {
    backgroundColor: isDark ? '#1A130F' : '#EFE4D8',
    backgroundImage: isDark
      ? 'radial-gradient(rgba(255, 181, 154, 0.07) 1px, transparent 1px), radial-gradient(rgba(230, 190, 174, 0.04) 1px, transparent 1px)'
      : 'radial-gradient(rgba(156, 65, 20, 0.10) 1px, transparent 1px), radial-gradient(rgba(118, 87, 74, 0.06) 1px, transparent 1px)',
    backgroundSize: `${s1}px ${s1}px, ${s2}px ${s2}px`,
    backgroundPosition: `${camera.x}px ${camera.y}px, ${camera.x + 11 * camera.scale}px ${camera.y + 11 * camera.scale}px`,
    touchAction: 'none',
  };

  if (loading) {
    return (
      <div
        className="w-full h-full flex items-center justify-center"
        style={{ backgroundColor: isDark ? '#1A130F' : '#EFE4D8' }}
      >
        <div className="flex gap-3 animate-pulse">
          {[0, 1, 2].map((i) => (
            <div
              key={i}
              className="w-36 h-32 rounded-[18px] bg-md-sys-color-surface/50 border border-md-sys-color-surface-variant/40"
              style={{ transform: `rotate(${(i - 1) * 3}deg)` }}
            />
          ))}
        </div>
      </div>
    );
  }

  if (entries.length === 0) {
    return (
      <div
        className="w-full h-full flex flex-col items-center justify-center text-center px-6 gap-2"
        style={boardSurfaceStyle}
      >
        <span className="text-[42px] leading-none mb-1">📌</span>
        <h3 className="text-lg font-semibold text-md-sys-color-on-background">
          Your corkboard is empty
        </h3>
        <p className="text-[13px] text-md-sys-color-on-surface-variant max-w-xs">
          Write your first micro-journal entry to pin it to your infinite board.
        </p>
      </div>
    );
  }

  return (
    <div className="relative w-full h-full overflow-hidden">
      {/* Shared SVG Filters for 2.5D Die-Cut Vinyl Sticker Effect */}
      <svg
        width="0"
        height="0"
        aria-hidden="true"
        style={{ position: 'absolute', pointerEvents: 'none' }}
      >
        <defs>
          <filter id="board-sticker-light" x="-35%" y="-35%" width="170%" height="170%">
            <feMorphology in="SourceAlpha" operator="dilate" radius="2.4" result="dilated" />
            <feGaussianBlur in="dilated" stdDeviation="0.8" result="blurred" />
            <feComponentTransfer in="blurred" result="crispBorder">
              <feFuncA type="linear" slope="10" intercept="-3.5" />
            </feComponentTransfer>
            <feFlood floodColor="#FFFDFB" result="stickerFill" />
            <feComposite in="stickerFill" in2="crispBorder" operator="in" result="whiteBase" />
            <feDropShadow
              dx="0"
              dy="1"
              stdDeviation="0.35"
              floodColor="#44260E"
              floodOpacity="0.22"
              result="bevel"
            />
            <feDropShadow
              dx="0"
              dy="3"
              stdDeviation="2.4"
              floodColor="#44260E"
              floodOpacity="0.18"
              result="shadowed"
            />
            <feMerge>
              <feMergeNode in="shadowed" />
              <feMergeNode in="SourceGraphic" />
            </feMerge>
          </filter>

          <filter id="board-sticker-dark" x="-35%" y="-35%" width="170%" height="170%">
            <feMorphology in="SourceAlpha" operator="dilate" radius="2.4" result="dilated" />
            <feGaussianBlur in="dilated" stdDeviation="0.8" result="blurred" />
            <feComponentTransfer in="blurred" result="crispBorder">
              <feFuncA type="linear" slope="10" intercept="-3.5" />
            </feComponentTransfer>
            <feFlood floodColor="#F5ECE6" result="stickerFill" />
            <feComposite in="stickerFill" in2="crispBorder" operator="in" result="whiteBase" />
            <feDropShadow
              dx="0"
              dy="1"
              stdDeviation="0.35"
              floodColor="#000000"
              floodOpacity="0.45"
              result="bevel"
            />
            <feDropShadow
              dx="0"
              dy="3.5"
              stdDeviation="2.8"
              floodColor="#000000"
              floodOpacity="0.42"
              result="shadowed"
            />
            <feMerge>
              <feMergeNode in="shadowed" />
              <feMergeNode in="SourceGraphic" />
            </feMerge>
          </filter>
        </defs>
      </svg>

      {/* Infinite Full-Bleed Corkboard Canvas */}
      <div
        ref={viewportRef}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerEnd}
        onPointerCancel={handlePointerEnd}
        style={boardSurfaceStyle}
        className={`absolute inset-0 w-full h-full overflow-hidden select-none ${
          isDragging ? 'cursor-grabbing' : 'cursor-grab'
        }`}
      >
        <div
          style={{
            position: 'absolute',
            top: 0,
            left: 0,
            transformOrigin: '0 0',
            transform: `translate3d(${camera.x}px, ${camera.y}px, 0) scale(${camera.scale})`,
            willChange: 'transform',
          }}
        >
          {visibleDecorations.map((dec) => (
            <BoardDecoration
              key={dec.key}
              slot={dec}
              isDark={isDark}
              shufflePhase={shufflePhase}
              prefersReducedMotion={prefersReducedMotion}
            />
          ))}
          {visibleSlots.map((slot, index) => (
            <StickyNote
              key={slot.key}
              slot={slot}
              index={index}
              customMoods={customMoods}
              isDark={isDark}
              shufflePhase={shufflePhase}
              centerWorldX={shuffleCenter.x}
              centerWorldY={shuffleCenter.y}
              prefersReducedMotion={prefersReducedMotion}
            />
          ))}
        </div>
      </div>

      {/* Super Light Floating Shuffle Icon Button (stacked cleanly above '+' FAB on mobile, bottom-right on desktop) */}
      <button
        type="button"
        onClick={handleShuffle}
        disabled={shufflePhase !== 'idle'}
        title="Shuffle Board"
        aria-label="Shuffle Board"
        style={{
          backgroundColor: isDark
            ? 'rgba(36, 27, 22, 0.82)'
            : 'rgba(255, 248, 245, 0.86)',
          color: isDark ? '#FFB59A' : '#9C4114',
          borderColor: isDark
            ? 'rgba(255, 181, 154, 0.18)'
            : 'rgba(156, 65, 20, 0.16)',
        }}
        className="fixed bottom-[152px] right-[22px] md:bottom-6 md:right-6 z-40 w-11 h-11 rounded-2xl backdrop-blur-md shadow-sm border flex items-center justify-center transition-transform active:scale-90 hover:brightness-95 cursor-pointer disabled:opacity-75"
      >
        <Shuffle
          size={18}
          style={{
            transform: `rotate(${shuffleSpinDeg}deg)`,
            transition: prefersReducedMotion
              ? 'none'
              : 'transform 620ms cubic-bezier(0.22, 1.32, 0.36, 1)',
          }}
        />
      </button>

      {/* Keepsake Detail Modal on Note Tap */}
      <GalleryDetailCardDialog
        entry={selectedEntry}
        customMoods={customMoods}
        onDismiss={() => setSelectedEntryId(null)}
        onToggleFavorite={toggleFavorite}
        onEdit={onEdit}
      />
    </div>
  );
}
