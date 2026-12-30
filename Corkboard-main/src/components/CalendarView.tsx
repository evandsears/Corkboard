import React, { useState, useMemo } from 'react';
import { startOfYear, endOfYear, eachMonthOfInterval, getDaysInMonth, format } from 'date-fns';
import { CustomMood, Entry, MoodInfo } from '../types';
import { resolveMood } from '../lib/moods';
import { cn } from '../lib/utils';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { AnimatePresence, motion } from 'motion/react';

interface MoodSlice {
  mood: MoodInfo;
  count: number;
  percentage: number;
}

function polarToCartesian(centerX: number, centerY: number, radius: number, angleInDegrees: number) {
  const angleInRadians = (angleInDegrees * Math.PI) / 180.0;
  return {
    x: centerX + radius * Math.cos(angleInRadians),
    y: centerY + radius * Math.sin(angleInRadians),
  };
}

function describeArc(x: number, y: number, radius: number, startAngle: number, endAngle: number) {
  const start = polarToCartesian(x, y, radius, startAngle);
  const end = polarToCartesian(x, y, radius, endAngle);
  const sweep = endAngle - startAngle;
  const largeArcFlag = sweep > 180 ? 1 : 0;
  return `M ${start.x.toFixed(2)} ${start.y.toFixed(2)} A ${radius.toFixed(2)} ${radius.toFixed(2)} 0 ${largeArcFlag} 1 ${end.x.toFixed(2)} ${end.y.toFixed(2)}`;
}

interface BubblyMoodDonutChartProps {
  entriesInYear: Entry[];
  customMoods: CustomMood[];
}

const BubblyMoodDonutChart = React.memo(function BubblyMoodDonutChart({
  entriesInYear,
  customMoods,
}: BubblyMoodDonutChartProps) {
  const [selectedSliceKey, setSelectedSliceKey] = useState<string | null>(null);
  const [isOtherExpanded, setIsOtherExpanded] = useState(false);

  const { totalCount, displaySlices, otherSubSlices } = useMemo(() => {
    const resolvedMap = new Map<string, { mood: MoodInfo; count: number }>();
    let total = 0;

    entriesInYear.forEach((e) => {
      if (!e.mood) return;
      const resolved = resolveMood(e.mood, customMoods);
      if (!resolved) return;
      total++;
      const key = resolved.label.toLowerCase();
      const existing = resolvedMap.get(key);
      if (existing) {
        existing.count += 1;
      } else {
        resolvedMap.set(key, { mood: resolved, count: 1 });
      }
    });

    if (total === 0) {
      return { totalCount: 0, displaySlices: [] as MoodSlice[], otherSubSlices: [] as MoodSlice[] };
    }

    const sorted: MoodSlice[] = Array.from(resolvedMap.values())
      .map(({ mood, count }) => ({
        mood,
        count,
        percentage: count / total,
      }))
      .sort((a, b) => b.count - a.count);

    if (sorted.length > 6) {
      const top5 = sorted.slice(0, 5);
      const rest = sorted.slice(5);
      const otherTotal = rest.reduce((sum, s) => sum + s.count, 0);
      const otherSlice: MoodSlice = {
        mood: {
          value: 'other',
          emoji: '🎨',
          label: `Other (${rest.length})`,
          pillBgColor: '#F1F5F9',
          pillTextColor: '#475569',
          chartColor: '#94A3B8',
          isCustom: false,
        },
        count: otherTotal,
        percentage: otherTotal / total,
      };
      return {
        totalCount: total,
        displaySlices: [...top5, otherSlice],
        otherSubSlices: rest,
      };
    }

    return {
      totalCount: total,
      displaySlices: sorted,
      otherSubSlices: [] as MoodSlice[],
    };
  }, [entriesInYear, customMoods]);

  const selectedSlice = useMemo(
    () => displaySlices.find((s) => s.mood.value === selectedSliceKey) || null,
    [displaySlices, selectedSliceKey]
  );

  // Donut geometry constants matching Android MoodDonutChart.kt
  const size = 256;
  const cx = size / 2;
  const cy = size / 2;
  const strokeWidth = 24;
  const radius = (size - strokeWidth - 16) / 2;

  const arcSegments = useMemo(() => {
    if (displaySlices.length <= 1) return [];
    const capAngleDeg = Math.asin(Math.min(1, strokeWidth / 2 / radius)) * (180 / Math.PI);
    const visualGapDeg = displaySlices.length <= 3 ? 9 : displaySlices.length <= 5 ? 7.5 : 6.5;
    const gapBetweenCentersDeg = 2 * capAngleDeg + visualGapDeg;
    const totalGapDeg = displaySlices.length * gapBetweenCentersDeg;
    const availableSweepDeg = Math.max(60, 360 - totalGapDeg);

    const minSweep = 4;
    const rawSweeps = displaySlices.map((s) => s.percentage * availableSweepDeg);
    const hasSmall = rawSweeps.some((s) => s < minSweep);
    const smallCount = rawSweeps.filter((s) => s < minSweep).length;
    const remainingPctSum =
      displaySlices
        .filter((s) => s.percentage * availableSweepDeg >= minSweep)
        .reduce((acc, s) => acc + s.percentage, 0) || 0.001;
    const remainingDeg = availableSweepDeg - smallCount * minSweep;

    const sweeps = displaySlices.map((s) => {
      if (hasSmall) {
        return s.percentage * availableSweepDeg < minSweep
          ? minSweep
          : (s.percentage / remainingPctSum) * remainingDeg;
      }
      return s.percentage * availableSweepDeg;
    });

    let currentAngle = -90;
    return displaySlices.map((slice, i) => {
      const sweep = sweeps[i];
      const startAngle = currentAngle + capAngleDeg;
      const endAngle = startAngle + sweep;
      const pathData = describeArc(cx, cy, radius, startAngle, endAngle);
      currentAngle += sweep + gapBetweenCentersDeg;
      return { slice, pathData };
    });
  }, [displaySlices, cx, cy, radius, strokeWidth]);

  if (totalCount === 0) {
    return (
      <div className="py-10 text-center flex flex-col items-center gap-1">
        <p className="text-[13px] font-medium text-md-sys-color-on-surface-variant/75">
          No mood data yet for this period.
        </p>
        <p className="text-[11px] text-md-sys-color-on-surface-variant/55">
          Add entries with moods to see your stats.
        </p>
      </div>
    );
  }

  return (
    <div className="w-full flex flex-col items-center gap-6">
      {/* Bubbly Donut Centerpiece */}
      <div className="relative flex items-center justify-center select-none w-[240px] h-[240px] sm:w-[256px] sm:h-[256px]">
        <svg viewBox={`0 0 ${size} ${size}`} className="w-full h-full">
          {displaySlices.length === 1 ? (
            <circle
              cx={cx}
              cy={cy}
              r={radius}
              fill="none"
              stroke={displaySlices[0].mood.chartColor}
              strokeWidth={strokeWidth}
              className="transition-all duration-300 cursor-pointer"
              onClick={() =>
                setSelectedSliceKey(
                  selectedSliceKey === displaySlices[0].mood.value ? null : displaySlices[0].mood.value
                )
              }
            />
          ) : (
            arcSegments.map(({ slice, pathData }) => {
              const isSelected = selectedSliceKey === slice.mood.value;
              const hasSelection = selectedSliceKey !== null;
              const opacity = hasSelection ? (isSelected ? 1 : 0.35) : 1;
              const currentStroke = isSelected ? strokeWidth * 1.16 : strokeWidth;

              return (
                <path
                  key={slice.mood.value}
                  d={pathData}
                  fill="none"
                  stroke={slice.mood.chartColor}
                  strokeWidth={currentStroke}
                  strokeLinecap="round"
                  strokeOpacity={opacity}
                  className="transition-all duration-200 cursor-pointer"
                  onClick={() =>
                    setSelectedSliceKey(isSelected ? null : slice.mood.value)
                  }
                />
              );
            })
          )}
        </svg>

        {/* Center Content */}
        <div
          onClick={() => setSelectedSliceKey(null)}
          className="absolute inset-0 flex flex-col items-center justify-center text-center cursor-pointer max-w-[165px] mx-auto px-2"
        >
          {selectedSlice ? (
            <>
              <span
                className="text-xs font-bold flex items-center gap-1 max-w-[155px] truncate"
                style={{ color: selectedSlice.mood.chartColor }}
              >
                <span>{selectedSlice.mood.emoji}</span>
                <span className="truncate">{selectedSlice.mood.label}</span>
              </span>
              <span className="text-[36px] leading-tight font-extrabold text-md-sys-color-on-surface">
                {selectedSlice.count}
              </span>
              <span
                className="px-2 py-0.5 rounded-[12px] text-[10px] font-semibold mt-0.5"
                style={{
                  backgroundColor: `${selectedSlice.mood.chartColor}2E`,
                  color: selectedSlice.mood.chartColor,
                }}
              >
                {Math.round(selectedSlice.percentage * 100)}% • tap reset
              </span>
            </>
          ) : (
            <>
              <span className="text-[11px] font-bold uppercase tracking-[0.8px] text-md-sys-color-on-surface-variant/75">
                TOTAL MOODS
              </span>
              <span className="text-[38px] leading-tight font-extrabold text-md-sys-color-on-surface">
                {totalCount}
              </span>
              <span className="text-[11px] text-md-sys-color-on-surface-variant/60">
                {totalCount === 1 ? 'entry logged' : 'entries logged'}
              </span>
            </>
          )}
        </div>
      </div>

      {/* Bubbly Mood Breakdown List */}
      <div className="w-full flex flex-col gap-2">
        {displaySlices.map((slice) => {
          const isSelected = selectedSliceKey === slice.mood.value;
          const isOther = slice.mood.value === 'other';
          const pct = Math.round(slice.percentage * 100);

          return (
            <div key={slice.mood.value} className="flex flex-col gap-1.5">
              <button
                type="button"
                onClick={() => {
                  if (isOther && otherSubSlices.length > 0) {
                    setIsOtherExpanded(!isOtherExpanded);
                  }
                  setSelectedSliceKey(isSelected ? null : slice.mood.value);
                }}
                style={{
                  backgroundColor: isSelected ? `${slice.mood.chartColor}24` : undefined,
                  borderColor: isSelected ? slice.mood.chartColor : undefined,
                  borderWidth: isSelected ? '1.5px' : '1px',
                }}
                className={cn(
                  'w-full flex items-center justify-between px-3.5 py-2.5 rounded-[16px] transition-all text-left cursor-pointer',
                  !isSelected &&
                    'bg-md-sys-color-surface-variant/35 hover:bg-md-sys-color-surface-variant/50 border-md-sys-color-surface-variant/45'
                )}
              >
                {/* Left: Circle Emoji Icon + Label */}
                <div className="flex items-center gap-2.5 min-w-0">
                  <div
                    className="w-[34px] h-[34px] rounded-full flex items-center justify-center text-base shrink-0"
                    style={{
                      backgroundColor: `${slice.mood.chartColor}38`,
                      border: `1px solid ${slice.mood.chartColor}80`,
                    }}
                  >
                    {slice.mood.emoji}
                  </div>
                  <div className="flex flex-col min-w-0">
                    <span className="text-[13px] font-semibold text-md-sys-color-on-surface truncate">
                      {slice.mood.label}
                    </span>
                    <span className="text-[10px] text-md-sys-color-on-surface-variant/70 truncate">
                      {isOther && otherSubSlices.length > 0
                        ? isOtherExpanded
                          ? 'Tap to collapse breakdown'
                          : `Tap to view ${otherSubSlices.length} moods`
                        : `${slice.count} ${slice.count === 1 ? 'entry' : 'entries'}`}
                    </span>
                  </div>
                </div>

                {/* Right: Count + Percentage Pill */}
                <div className="flex items-center gap-2 shrink-0">
                  <span className="text-base font-bold text-md-sys-color-on-surface">
                    {slice.count}
                  </span>
                  <span
                    className="text-xs font-bold px-2 py-0.5 rounded-[10px]"
                    style={{
                      backgroundColor: `${slice.mood.chartColor}2E`,
                      color: slice.mood.chartColor,
                    }}
                  >
                    {pct}%
                  </span>
                </div>
              </button>

              {/* Expandable sub-moods for 'Other' */}
              <AnimatePresence>
                {isOther && isOtherExpanded && otherSubSlices.length > 0 && (
                  <motion.div
                    initial={{ opacity: 0, height: 0 }}
                    animate={{ opacity: 1, height: 'auto' }}
                    exit={{ opacity: 0, height: 0 }}
                    className="pl-5 pr-1 flex flex-col gap-1.5 overflow-hidden"
                  >
                    {otherSubSlices.map((sub) => (
                      <div
                        key={sub.mood.value}
                        className="flex items-center justify-between px-3 py-1.5 rounded-[12px] bg-md-sys-color-surface-variant/20 text-xs"
                      >
                        <div className="flex items-center gap-2">
                          <span>{sub.mood.emoji}</span>
                          <span className="font-medium text-md-sys-color-on-surface">
                            {sub.mood.label}
                          </span>
                        </div>
                        <div className="flex items-center gap-1.5 text-md-sys-color-on-surface-variant">
                          <span className="font-semibold">{sub.count}</span>
                          <span className="text-[10px] opacity-65">
                            ({Math.round(sub.percentage * 100)}%)
                          </span>
                        </div>
                      </div>
                    ))}
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          );
        })}
      </div>
    </div>
  );
});

interface CalendarViewProps {
  entries: Entry[];
  customMoods?: CustomMood[];
  loading?: boolean;
}

const MONTH_LETTERS = ['J', 'F', 'M', 'A', 'M', 'J', 'J', 'A', 'S', 'O', 'N', 'D'];

interface PixelCell {
  monthIndex: number;
  valid: boolean;
  color?: string;
  hasEntries?: boolean;
  tooltip?: string;
}

export function CalendarView({ entries, customMoods = [], loading }: CalendarViewProps) {
  const [year, setYear] = useState(new Date().getFullYear());
  const [yearDir, setYearDir] = useState(1);

  const months = useMemo(
    () =>
      eachMonthOfInterval({
        start: startOfYear(new Date(year, 0, 1)),
        end: endOfYear(new Date(year, 0, 1)),
      }),
    [year]
  );

  // Single-pass filter + day-key indexing for the selected year (matching Android StatsScreen.kt)
  const { entriesInYear, entriesByDayKey } = useMemo(() => {
    const filtered: Entry[] = [];
    const byDayKey = new Map<number, Entry[]>();
    for (const e of entries) {
      if (!e.createdAt) continue;
      const d = e.createdAt.toDate ? e.createdAt.toDate() : new Date((e.createdAt as any).seconds * 1000);
      if (d.getFullYear() !== year) continue;
      filtered.push(e);
      const dayKey = d.getMonth() * 32 + d.getDate();
      const arr = byDayKey.get(dayKey);
      if (arr) {
        arr.push(e);
      } else {
        byDayKey.set(dayKey, [e]);
      }
    }
    return { entriesInYear: filtered, entriesByDayKey: byDayKey };
  }, [entries, year]);

  // Precompute the 31x12 Year-in-Pixels matrix once per year / entries / customMoods change
  const pixelRows = useMemo(() => {
    const monthLengths = months.map((mDate) => getDaysInMonth(mDate));
    const rows: { dayNumber: number; cells: PixelCell[] }[] = [];

    for (let dayIndex = 0; dayIndex < 31; dayIndex++) {
      const dayNumber = dayIndex + 1;
      const cells: PixelCell[] = [];

      for (let monthIndex = 0; monthIndex < 12; monthIndex++) {
        if (dayNumber > monthLengths[monthIndex]) {
          cells.push({ monthIndex, valid: false });
          continue;
        }

        const dayEntries = entriesByDayKey.get(monthIndex * 32 + dayNumber);
        const latestMoodRaw = dayEntries?.find((e) => e.mood)?.mood;
        const moodInfo = latestMoodRaw ? resolveMood(latestMoodRaw, customMoods) : null;
        const dateLabel = format(new Date(year, monthIndex, dayNumber), 'MMM d, yyyy');
        const entryCount = dayEntries ? dayEntries.length : 0;

        const tooltip = moodInfo
          ? `${dateLabel}: ${moodInfo.emoji} ${moodInfo.label}`
          : entryCount > 0
          ? `${dateLabel}: ${entryCount} ${entryCount === 1 ? 'entry' : 'entries'}`
          : dateLabel;

        cells.push({
          monthIndex,
          valid: true,
          color: moodInfo?.chartColor,
          hasEntries: entryCount > 0,
          tooltip,
        });
      }

      rows.push({ dayNumber, cells });
    }

    return rows;
  }, [months, entriesByDayKey, customMoods, year]);

  const changeYear = (delta: number) => {
    setYearDir(delta);
    setYear((y) => y + delta);
  };

  if (loading) {
    return (
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-4 pb-24 animate-pulse">
        <div className="lg:col-span-5 flex flex-col gap-4">
          <div className="h-[68px] bg-md-sys-color-surface rounded-[24px] border border-md-sys-color-surface-variant/50" />
          <div className="h-[380px] bg-md-sys-color-surface rounded-[24px] border border-md-sys-color-surface-variant/50" />
        </div>
        <div className="lg:col-span-7">
          <div className="h-[520px] bg-md-sys-color-surface rounded-[24px] border border-md-sys-color-surface-variant/50" />
        </div>
      </div>
    );
  }

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-4 items-start pb-24">
      {/* Left Column (Year Selector + Mood Distribution Donut Chart) */}
      <div className="lg:col-span-5 flex flex-col gap-4">
        {/* Year Selector Card */}
        <div className="w-full bg-md-sys-color-surface rounded-[24px] px-4 py-3 shadow-xs border border-md-sys-color-surface-variant/50 flex items-center justify-between">
          <button
            type="button"
            onClick={() => changeYear(-1)}
            className="w-10 h-10 rounded-full flex items-center justify-center hover:bg-md-sys-color-surface-variant/40 text-md-sys-color-on-surface-variant transition-colors cursor-pointer"
            aria-label="Previous Year"
          >
            <ChevronLeft size={22} />
          </button>

          <div className="overflow-hidden h-10 flex items-center justify-center">
            <AnimatePresence mode="wait">
              <motion.span
                key={year}
                initial={{ y: yearDir > 0 ? 16 : -16, opacity: 0 }}
                animate={{ y: 0, opacity: 1 }}
                exit={{ y: yearDir > 0 ? -16 : 16, opacity: 0 }}
                transition={{ duration: 0.16 }}
                className="text-[32px] leading-none font-display text-md-sys-color-primary select-none"
              >
                {year}
              </motion.span>
            </AnimatePresence>
          </div>

          <button
            type="button"
            onClick={() => changeYear(1)}
            className="w-10 h-10 rounded-full flex items-center justify-center hover:bg-md-sys-color-surface-variant/40 text-md-sys-color-on-surface-variant transition-colors cursor-pointer"
            aria-label="Next Year"
          >
            <ChevronRight size={22} />
          </button>
        </div>

        {/* Mood Donut Chart Card */}
        <div className="w-full bg-md-sys-color-surface rounded-[24px] p-5 shadow-xs border border-md-sys-color-surface-variant/50 flex flex-col items-center gap-4">
          <h3 className="text-lg font-bold text-md-sys-color-on-background">Mood Distribution</h3>
          <BubblyMoodDonutChart entriesInYear={entriesInYear} customMoods={customMoods} />
        </div>
      </div>

      {/* Right Column (Year in Pixels Card) */}
      <div className="lg:col-span-7 w-full bg-md-sys-color-surface rounded-[24px] p-4 sm:p-5 shadow-xs border border-md-sys-color-surface-variant/50 flex flex-col gap-2">
        <h3 className="text-lg font-bold text-md-sys-color-on-background mb-1">Year in Pixels</h3>

        {/* Month Headers: J F M A M J J A S O N D */}
        <div className="flex items-center w-full">
          <div className="w-6 shrink-0" />
          <div className="flex-1 grid grid-cols-12">
            {MONTH_LETTERS.map((letter, idx) => (
              <div
                key={idx}
                className="flex items-center justify-center text-[10px] font-bold text-md-sys-color-on-surface-variant/70"
              >
                {letter}
              </div>
            ))}
          </div>
        </div>

        {/* 31 Day Rows */}
        <div className="flex flex-col gap-[3px]">
          {pixelRows.map(({ dayNumber, cells }) => (
            <div key={dayNumber} className="flex items-center w-full h-[15px]">
              <div className="w-6 shrink-0 text-[10px] font-bold text-md-sys-color-on-surface-variant/60">
                {dayNumber}
              </div>
              <div className="flex-1 grid grid-cols-12 items-center">
                {cells.map((cell) => {
                  if (!cell.valid) {
                    return <div key={cell.monthIndex} className="h-[14px]" />;
                  }
                  return (
                    <div key={cell.monthIndex} className="flex items-center justify-center h-[14px]">
                      <div
                        title={cell.tooltip}
                        style={cell.color ? { backgroundColor: cell.color } : undefined}
                        className={cn(
                          'w-[11px] h-[11px] sm:w-[12px] sm:h-[12px] rounded-full transition-transform hover:scale-125',
                          !cell.color &&
                            (cell.hasEntries
                              ? 'bg-md-sys-color-primary'
                              : 'bg-md-sys-color-surface-variant/40')
                        )}
                      />
                    </div>
                  );
                })}
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
