import React, { useMemo, useState } from 'react';
import {
  BookOpen,
  Check,
  Heart,
  Moon,
  Music,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
  Share2,
  X,
} from 'lucide-react';
import { BedtimeStory } from '../types';

interface DreamRoomPlayerProps {
  story: BedtimeStory;
  currentChapterIndex: number;
  isPlaying: boolean;
  progressPercent: number;
  currentTimeSec: number;
  durationSec: number;
  lullabyEnabled: boolean;
  sleepTimerMinutes: number | null;
  sleepTimerRemainingSec: number | null;
  onTogglePlay: () => void;
  onSelectChapter: (chapterIdx: number) => void;
  onSeekDelta: (deltaSec: number) => void;
  onSeekPercent: (pct: number) => void;
  onToggleLullaby: () => void;
  onSelectSleepTimer: (mins: number | null) => void;
  onToggleFavorite: (story: BedtimeStory) => void;
  onNotify: (message: string) => void;
}

const WAVEFORM_BARS = [
  28, 46, 62, 38, 78, 92, 54, 42, 70, 86, 64, 48, 84, 96, 58, 40,
  68, 88, 74, 44, 62, 80, 52, 36, 72, 90, 60, 44, 66, 48, 34, 24,
];

function formatTime(totalSeconds: number): string {
  const safe = Math.max(0, Math.floor(totalSeconds));
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${mins}:${secs.toString().padStart(2, '0')}`;
}

export const DreamRoomPlayer: React.FC<DreamRoomPlayerProps> = ({
  story,
  currentChapterIndex,
  isPlaying,
  progressPercent,
  currentTimeSec,
  durationSec,
  lullabyEnabled,
  sleepTimerMinutes,
  sleepTimerRemainingSec,
  onTogglePlay,
  onSelectChapter,
  onSeekDelta,
  onSeekPercent,
  onToggleLullaby,
  onSelectSleepTimer,
  onToggleFavorite,
  onNotify,
}) => {
  const [showReadAlong, setShowReadAlong] = useState(false);

  const activeChapter = story.chapters[currentChapterIndex] || story.chapters[0];
  const activeBarCount = useMemo(
    () => Math.round((Math.min(100, Math.max(0, progressPercent)) / 100) * WAVEFORM_BARS.length),
    [progressPercent]
  );

  const handleShare = async () => {
    const shareText = `${story.title}\n\n${story.characterSummary}\n\n` +
      story.chapters
        .map((c) => `Chapter ${c.chapterNumber}: ${c.title}\n${c.narrative}`)
        .join('\n\n');

    if (navigator.share) {
      try {
        await navigator.share({
          title: story.title,
          text: shareText,
        });
        return;
      } catch {
        // User cancelled or share unsupported for payload; fall back to clipboard
      }
    }

    try {
      await navigator.clipboard.writeText(shareText);
      onNotify('Story copied to clipboard to share with family.');
    } catch {
      onNotify('Story ready to share from your saved library.');
    }
  };

  return (
    <div className="space-y-6 animate-soft-reveal">
      {/* Main Story Showcase Card (Level 1 Surface) */}
      <div className="elevation-1 rounded-3xl p-5 sm:p-8 space-y-6">
        {/* Top Row: Dream Room indicator + clean unboxed metadata */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <span className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-[#1E1B4B] text-[#FDFBF7] text-xs font-semibold">
            <Moon className="w-3.5 h-3.5 text-[#F59E0B] fill-current" />
            Dream Room Active
          </span>

          <div className="flex items-center gap-2 text-xs font-medium text-[#78716C] tabular-nums">
            <span>{story.durationMinutes || 4} min</span>
            <span aria-hidden="true">·</span>
            <span className="capitalize">{story.tone}</span>
            <span aria-hidden="true">·</span>
            <span>{story.narrator} Voice</span>
          </div>
        </div>

        {/* Story Title & Featured Characters */}
        <div className="space-y-1.5">
          <h2 className="font-display text-2xl sm:text-[28px] sm:leading-[36px] font-semibold tracking-tight text-[#1f1b17]">
            {story.title}
          </h2>
          <p className="text-sm sm:text-base text-[#554336] leading-relaxed">
            {story.characterSummary}
          </p>
        </div>

        {/* Multi-Chapter Illustrated Carousel (DESIGN.md 24px corners + 3px cream keepsake frame) */}
        <div
          className={`grid gap-3 sm:gap-4 ${
            story.chapters.length <= 2
              ? 'grid-cols-2'
              : story.chapters.length === 3
              ? 'grid-cols-3'
              : 'grid-cols-2 sm:grid-cols-3 lg:grid-cols-5'
          }`}
        >
          {story.chapters.map((chapter, idx) => {
            const isSelected = idx === currentChapterIndex;
            const photoUrl = story.photos[chapter.photoIndex ?? idx] || story.photos[0];
            return (
              <button
                key={chapter.chapterNumber}
                type="button"
                onClick={() => onSelectChapter(idx)}
                className={`photo-print-frame group relative text-left overflow-hidden transition-all duration-200 cursor-pointer ${
                  isSelected
                    ? 'ring-2 ring-[#D97706] shadow-[0_8px_24px_rgba(217,119,6,0.18)] scale-[1.01]'
                    : 'opacity-80 hover:opacity-100'
                }`}
              >
                <div className="relative aspect-[4/3] w-full rounded-[20px] overflow-hidden bg-[#f6ece6]">
                  {photoUrl ? (
                    <img
                      src={photoUrl}
                      alt={chapter.title}
                      referrerPolicy="no-referrer"
                      className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                    />
                  ) : (
                    <div className="w-full h-full flex items-center justify-center bg-gradient-to-br from-[#fcf2eb] to-[#f0e6e0] text-[#8d4b00]">
                      <Moon className="w-6 h-6" />
                    </div>
                  )}
                  <div className="absolute inset-0 bg-gradient-to-t from-[#1E1B4B]/85 via-[#1E1B4B]/20 to-transparent" />

                  {/* Top-Right Chapter Pill Badge (DESIGN.md Rose Mulberry / Honey Amber) */}
                  <span
                    className={`absolute top-2 right-2 px-2 py-0.5 rounded-full text-[10px] font-bold tracking-wide text-white ${
                      isSelected ? 'bg-[#D97706]' : 'bg-[#BE185D]'
                    }`}
                  >
                    Ch. {chapter.chapterNumber}
                  </span>

                  <div className="absolute bottom-2 left-2.5 right-2.5">
                    <p className="text-[11px] sm:text-xs font-semibold text-white truncate">
                      {chapter.title}
                    </p>
                  </div>
                </div>
              </button>
            );
          })}
        </div>

        {/* Active Chapter Reading Passage (DESIGN.md body-lg 18px/28px for comfortable low-light reading) */}
        {activeChapter && (
          <div className="rounded-2xl bg-[#fcf2eb] border border-[#F3E8D6] p-5 sm:p-6 space-y-2.5">
            <div className="flex items-center justify-between text-xs font-semibold text-[#8d4b00]">
              <span>
                Chapter {activeChapter.chapterNumber} · {activeChapter.title}
              </span>
              <span className="text-[#78716C] tabular-nums">
                {currentChapterIndex + 1} / {story.chapters.length}
              </span>
            </div>
            <p className="text-[17px] sm:text-[18px] leading-[28px] text-[#1f1b17]">
              {activeChapter.narrative}
            </p>
            <p className="text-xs sm:text-sm text-[#554336] italic pt-1">
              Sleepy thought: {activeChapter.moral}
            </p>
          </div>
        )}
      </div>

      {/* DESIGN.md Audio Narration Player Dock (Midnight Indigo #1E1B4B, 24px radius) */}
      <div className="rounded-3xl bg-[#1E1B4B] text-[#FDFBF7] p-5 sm:p-7 shadow-[0_12px_32px_rgba(30,27,75,0.22)] border border-[#FEF3C7]/15 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-xs font-semibold text-[#ffdcc3]">
            <Music className="w-4 h-4 text-[#F59E0B]" />
            <span>Cello & Harp Lullaby {lullabyEnabled ? 'On' : 'Muted'}</span>
          </div>
          <div className="text-xs font-medium text-[#c7c3fe] tabular-nums">
            {formatTime(currentTimeSec)} / {formatTime(durationSec)}
          </div>
        </div>

        {/* Fluid Interactive Waveform Scrubber */}
        <div
          className="flex items-center justify-between gap-1 h-12 px-1 cursor-pointer select-none"
          role="slider"
          aria-label="Audio playback progress"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={Math.round(progressPercent)}
          onClick={(e) => {
            const rect = e.currentTarget.getBoundingClientRect();
            const pct = ((e.clientX - rect.left) / rect.width) * 100;
            onSeekPercent(Math.max(0, Math.min(100, pct)));
          }}
        >
          {WAVEFORM_BARS.map((heightPct, idx) => {
            const isPast = idx < activeBarCount;
            const isChapterMarker = idx === 0 || idx === 11 || idx === 22;
            return (
              <div key={idx} className="relative flex-1 flex items-center justify-center h-full">
                <div
                  className={`w-full max-w-[6px] rounded-full transition-all duration-200 ${
                    isPast
                      ? 'bg-gradient-to-t from-[#D97706] to-[#F59E0B]'
                      : 'bg-white/20'
                  }`}
                  style={{
                    height: `${isPlaying && isPast ? Math.min(100, heightPct + ((idx % 3) * 6)) : heightPct}%`,
                  }}
                />
                {isChapterMarker && (
                  <span className="absolute -bottom-1.5 w-1 h-1 rounded-full bg-[#ffdcc3]/70" />
                )}
              </div>
            );
          })}
        </div>

        {/* Central Transport Controls */}
        <div className="flex items-center justify-center gap-3 sm:gap-5">
          <button
            type="button"
            onClick={onToggleLullaby}
            aria-label={lullabyEnabled ? 'Mute lullaby music' : 'Enable lullaby music'}
            className={`min-h-[44px] min-w-[44px] px-3 rounded-full flex items-center justify-center gap-1.5 text-xs font-semibold transition cursor-pointer ${
              lullabyEnabled
                ? 'bg-white/15 text-[#F59E0B] border border-[#F59E0B]/40'
                : 'bg-white/5 text-white/60 border border-white/15 hover:text-white'
            }`}
          >
            <Music className="w-4 h-4" />
            <span className="hidden sm:inline">Lullaby</span>
          </button>

          <button
            type="button"
            onClick={() => onSeekDelta(-15)}
            aria-label="Rewind 15 seconds"
            className="min-h-[44px] min-w-[44px] px-3 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center gap-1 text-xs font-semibold tabular-nums transition cursor-pointer"
          >
            <RotateCcw className="w-4 h-4" />
            <span>15s</span>
          </button>

          <button
            type="button"
            onClick={onTogglePlay}
            aria-label={isPlaying ? 'Pause bedtime story' : 'Play bedtime story'}
            className="btn-primary-cushion w-16 h-16 rounded-full flex items-center justify-center shrink-0 cursor-pointer"
          >
            {isPlaying ? (
              <Pause className="w-7 h-7 fill-current" />
            ) : (
              <Play className="w-7 h-7 fill-current ml-0.5" />
            )}
          </button>

          <button
            type="button"
            onClick={() => onSeekDelta(15)}
            aria-label="Forward 15 seconds"
            className="min-h-[44px] min-w-[44px] px-3 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center gap-1 text-xs font-semibold tabular-nums transition cursor-pointer"
          >
            <span>15s</span>
            <RotateCw className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => setShowReadAlong(true)}
            aria-label="Read text along"
            className="min-h-[44px] min-w-[44px] px-3 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center gap-1.5 text-xs font-semibold transition cursor-pointer"
          >
            <BookOpen className="w-4 h-4" />
            <span className="hidden sm:inline">Read Along</span>
          </button>
        </div>

        {/* Sleep Timer Bar */}
        <div className="pt-4 border-t border-white/10 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-semibold text-[#c7c3fe]">Sleep Timer</span>
            {[15, 30, 45].map((mins) => {
              const active = sleepTimerMinutes === mins;
              return (
                <button
                  key={mins}
                  type="button"
                  onClick={() => onSelectSleepTimer(active ? null : mins)}
                  className={`min-h-[36px] px-3 rounded-full text-xs font-semibold tabular-nums transition cursor-pointer ${
                    active
                      ? 'bg-[#D97706] text-white'
                      : 'bg-white/10 text-[#FDFBF7]/80 hover:bg-white/20'
                  }`}
                >
                  {mins}m
                  {active && sleepTimerRemainingSec !== null
                    ? ` · ${formatTime(sleepTimerRemainingSec)}`
                    : ''}
                </button>
              );
            })}
          </div>

          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#ffdcc3]">
            <Check className="w-4 h-4 text-[#F59E0B]" />
            Ready Offline
          </span>
        </div>
      </div>

      {/* Story Actions Strip (PRD Step 6: Save to Favorites, Read Text Along, Share with Family) */}
      <div className="elevation-1 rounded-3xl p-2 divide-y divide-[#F3E8D6]">
        <button
          type="button"
          onClick={() => onToggleFavorite(story)}
          className="w-full min-h-[52px] px-4 flex items-center justify-between text-left hover:bg-[#fcf2eb] rounded-2xl transition cursor-pointer"
        >
          <div className="flex items-center gap-3">
            <span className="w-9 h-9 rounded-full bg-[#ffd9e0] text-[#BE185D] flex items-center justify-center">
              <Heart className={`w-4 h-4 ${story.isFavorite ? 'fill-current' : ''}`} />
            </span>
            <div>
              <p className="text-sm font-semibold text-[#1f1b17]">
                {story.isFavorite ? 'Saved in Bedtime Favorites' : 'Save to Bedtime Favorites'}
              </p>
              <p className="text-xs text-[#78716C]">Pin to the top of your evening library</p>
            </div>
          </div>
          <span className="text-xs font-semibold text-[#BE185D]">
            {story.isFavorite ? 'Favorited' : 'Save'}
          </span>
        </button>

        <button
          type="button"
          onClick={() => setShowReadAlong(true)}
          className="w-full min-h-[52px] px-4 flex items-center justify-between text-left hover:bg-[#fcf2eb] rounded-2xl transition cursor-pointer"
        >
          <div className="flex items-center gap-3">
            <span className="w-9 h-9 rounded-full bg-[#ffdcc3] text-[#8d4b00] flex items-center justify-center">
              <BookOpen className="w-4 h-4" />
            </span>
            <div>
              <p className="text-sm font-semibold text-[#1f1b17]">Read Text Along</p>
              <p className="text-xs text-[#78716C]">
                Full {story.chapters.length}-chapter large-type bedtime script
              </p>
            </div>
          </div>
          <span className="text-xs font-semibold text-[#8d4b00]">Open</span>
        </button>

        <button
          type="button"
          onClick={handleShare}
          className="w-full min-h-[52px] px-4 flex items-center justify-between text-left hover:bg-[#fcf2eb] rounded-2xl transition cursor-pointer"
        >
          <div className="flex items-center gap-3">
            <span className="w-9 h-9 rounded-full bg-[#e3dfff] text-[#1E1B4B] flex items-center justify-center">
              <Share2 className="w-4 h-4" />
            </span>
            <div>
              <p className="text-sm font-semibold text-[#1f1b17]">Share with Family</p>
              <p className="text-xs text-[#78716C]">Send this bedtime story text to loved ones</p>
            </div>
          </div>
          <span className="text-xs font-semibold text-[#1E1B4B]">Share</span>
        </button>
      </div>

      {/* Level 3 Bedtime Reader Bottom Sheet Overlay (DESIGN.md 32px top radius + Midnight Indigo scrim) */}
      {showReadAlong && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#1E1B4B]/45 backdrop-blur-xs p-0 sm:p-6"
          onClick={() => setShowReadAlong(false)}
        >
          <div
            className="w-full sm:max-w-2xl max-h-[85vh] flex flex-col rounded-t-[32px] sm:rounded-3xl bg-[#FDFBF7] border border-[#F3E8D6] elevation-3 overflow-hidden"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="px-6 pt-3 pb-4 border-b border-[#F3E8D6] flex flex-col gap-3">
              <div className="w-10 h-1.5 bg-[#dbc2b0] rounded-full mx-auto sm:hidden" />
              <div className="flex items-center justify-between gap-4">
                <div>
                  <p className="text-xs font-semibold text-[#8d4b00]">Read Along</p>
                  <h3 className="font-display text-xl font-semibold text-[#1f1b17]">{story.title}</h3>
                </div>
                <button
                  type="button"
                  onClick={() => setShowReadAlong(false)}
                  className="w-11 h-11 rounded-full bg-[#f6ece6] text-[#554336] flex items-center justify-center cursor-pointer"
                >
                  <X className="w-5 h-5" />
                </button>
              </div>
            </div>

            <div className="p-6 overflow-y-auto space-y-6">
              {story.chapters.map((chapter, idx) => (
                <div
                  key={chapter.chapterNumber}
                  onClick={() => onSelectChapter(idx)}
                  className={`rounded-2xl p-5 border transition cursor-pointer ${
                    idx === currentChapterIndex
                      ? 'bg-white border-[#D97706] shadow-[0_4px_16px_rgba(217,119,6,0.08)]'
                      : 'bg-[#fcf2eb] border-[#F3E8D6]'
                  }`}
                >
                  <p className="text-xs font-bold text-[#8d4b00] mb-1.5">
                    Chapter {chapter.chapterNumber} · {chapter.title}
                  </p>
                  <p className="text-[18px] leading-[28px] text-[#1f1b17]">
                    {chapter.narrative}
                  </p>
                  <p className="text-sm text-[#554336] italic mt-3">
                    {chapter.moral}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
