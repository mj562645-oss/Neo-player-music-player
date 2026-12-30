import { useEffect, useRef, useState } from 'react';
import { Heart, Pause, Play, SkipBack, SkipForward, Volume2, VolumeX } from 'lucide-react';
import type { Track } from '../types/music';
import { CoverImage } from './CoverImage';

interface PlayerBarProps {
  track: Track | null;
  isPlaying: boolean;
  onTogglePlay: () => void;
  onPrev: () => void;
  onSkip: () => void;
  onToggleFavorite: (trackId: string) => void;
}

function formatTime(secs: number): string {
  const safe = Math.max(0, Math.floor(secs));
  return `${Math.floor(safe / 60)}:${(safe % 60).toString().padStart(2, '0')}`;
}

function getRootFreq(keyEstimate: string): number {
  const base: Record<string, number> = {
    C: 130.81,
    D: 146.83,
    E: 164.81,
    F: 174.61,
    G: 196.0,
    A: 220.0,
    B: 246.94,
  };
  const letter = (keyEstimate || 'C').charAt(0).toUpperCase();
  return base[letter] || 130.81;
}

export function PlayerBar({ track, isPlaying, onTogglePlay, onPrev, onSkip, onToggleFavorite }: PlayerBarProps) {
  const [elapsed, setElapsed] = useState(0);
  const [volume, setVolume] = useState(0.55);
  const [muted, setMuted] = useState(false);

  const audioRef = useRef<HTMLAudioElement | null>(null);
  const synthRef = useRef<{
    ctx: AudioContext;
    gain: GainNode;
    osc1: OscillatorNode;
    osc2: OscillatorNode;
  } | null>(null);

  // Reset elapsed when track changes
  useEffect(() => {
    setElapsed(0);
  }, [track?.id]);

  // Real HTML5 audio playback when the user imported an actual file
  useEffect(() => {
    const audio = audioRef.current;
    if (!audio || !track?.audioUrl) return;
    audio.volume = muted ? 0 : volume;
    if (isPlaying) {
      audio.play().catch(() => {});
    } else {
      audio.pause();
    }
  }, [isPlaying, track?.id, track?.audioUrl, volume, muted]);

  // Subtle ambient harmonic chord synthesizer for catalog tracks without uploaded audio files
  useEffect(() => {
    const shouldSynth = Boolean(track && !track.audioUrl && isPlaying);
    if (!shouldSynth || !track) {
      if (synthRef.current) {
        try {
          synthRef.current.gain.gain.setTargetAtTime(0.0001, synthRef.current.ctx.currentTime, 0.08);
          const ref = synthRef.current;
          setTimeout(() => {
            try {
              ref.osc1.stop();
              ref.osc2.stop();
              ref.ctx.close();
            } catch {
              // ignore already closed
            }
          }, 180);
        } catch {
          // ignore
        }
        synthRef.current = null;
      }
      return;
    }

    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      const ctx = new AudioCtx();
      const gain = ctx.createGain();
      const filter = ctx.createBiquadFilter();
      filter.type = 'lowpass';
      filter.frequency.value = 340 + track.audioFeatures.spectralBrightness * 420;

      const root = getRootFreq(track.audioFeatures.keyEstimate);
      const isMinor = track.audioFeatures.keyEstimate.toLowerCase().includes('min');

      const osc1 = ctx.createOscillator();
      osc1.type = 'sine';
      osc1.frequency.value = root;

      const osc2 = ctx.createOscillator();
      osc2.type = 'triangle';
      osc2.frequency.value = root * (isMinor ? 1.1892 : 1.2599);

      const level = muted ? 0 : volume * 0.055;
      gain.gain.setValueAtTime(0.0001, ctx.currentTime);
      gain.gain.exponentialRampToValueAtTime(Math.max(0.0002, level), ctx.currentTime + 0.35);

      osc1.connect(filter);
      osc2.connect(filter);
      filter.connect(gain);
      gain.connect(ctx.destination);

      osc1.start();
      osc2.start();

      synthRef.current = { ctx, gain, osc1, osc2 };
    } catch {
      synthRef.current = null;
    }

    return () => {
      if (synthRef.current) {
        try {
          synthRef.current.osc1.stop();
          synthRef.current.osc2.stop();
          synthRef.current.ctx.close();
        } catch {
          // ignore
        }
        synthRef.current = null;
      }
    };
  }, [track?.id, track?.audioUrl, isPlaying]);

  // Adjust synth volume live
  useEffect(() => {
    if (synthRef.current) {
      const level = muted ? 0.0001 : Math.max(0.0001, volume * 0.055);
      synthRef.current.gain.gain.setTargetAtTime(level, synthRef.current.ctx.currentTime, 0.06);
    }
  }, [volume, muted]);

  // Progress timer for catalog previews
  useEffect(() => {
    if (!track || track.audioUrl || !isPlaying) return;
    const timer = window.setInterval(() => {
      setElapsed((prev) => {
        if (prev + 1 >= track.durationSeconds) return 0;
        return prev + 1;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [track, isPlaying]);

  if (!track) return null;

  const progress = track.durationSeconds > 0 ? Math.min(100, (elapsed / track.durationSeconds) * 100) : 0;

  return (
    <footer className="fixed bottom-0 left-0 right-0 z-30 h-20 bg-[#0D0F14]/95 backdrop-blur border-t border-white/[0.08] px-4 md:px-6 flex items-center justify-between gap-4">
      {track.audioUrl && (
        <audio
          ref={audioRef}
          src={track.audioUrl}
          onTimeUpdate={(e) => setElapsed(e.currentTarget.currentTime)}
          onEnded={onSkip}
        />
      )}

      {/* Track Info */}
      <div className="flex items-center gap-3 min-w-0 w-[260px] lg:w-[320px]">
        <CoverImage src={track.coverArt} alt={track.title} className="w-11 h-11 rounded-md" />
        <div className="min-w-0 flex-1">
          <div className="text-sm font-medium text-white truncate">{track.title}</div>
          <div className="text-xs text-zinc-400 truncate">
            {track.artist || 'Unknown Artist'} · {track.audioFeatures.bpm} BPM
          </div>
        </div>
        <button
          type="button"
          onClick={() => onToggleFavorite(track.id)}
          aria-label={track.favorite ? 'Remove favorite' : 'Add favorite'}
          className={`p-1.5 rounded-md cursor-pointer ${track.favorite ? 'text-[#E8A33D]' : 'text-zinc-500 hover:text-zinc-200'}`}
        >
          <Heart className="w-4 h-4" fill={track.favorite ? 'currentColor' : 'none'} />
        </button>
      </div>

      {/* Center Transport & Waveform Scrubber */}
      <div className="flex-1 max-w-xl hidden sm:flex flex-col items-center gap-1.5">
        <div className="flex items-center gap-4">
          <button
            type="button"
            onClick={onPrev}
            aria-label="Previous track"
            className="text-zinc-400 hover:text-white transition-colors cursor-pointer"
          >
            <SkipBack className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onTogglePlay}
            aria-label={isPlaying ? 'Pause' : 'Play'}
            className="w-9 h-9 rounded-full bg-white text-[#0B0C0F] flex items-center justify-center hover:bg-[#F5D29A] transition-colors cursor-pointer"
          >
            {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4 ml-0.5" />}
          </button>
          <button
            type="button"
            onClick={onSkip}
            aria-label="Skip track"
            title="Skip (updates local taste profile)"
            className="text-zinc-400 hover:text-white transition-colors cursor-pointer"
          >
            <SkipForward className="w-4 h-4" />
          </button>
        </div>

        <div className="w-full flex items-center gap-3">
          <span className="text-[11px] font-mono tabular-nums text-zinc-500 w-9 text-right">{formatTime(elapsed)}</span>
          <input
            type="range"
            min={0}
            max={track.durationSeconds}
            value={elapsed}
            onChange={(e) => {
              const next = Number(e.target.value);
              setElapsed(next);
              if (audioRef.current && track.audioUrl) {
                audioRef.current.currentTime = next;
              }
            }}
            className="flex-1 h-1 accent-[#E8A33D] cursor-pointer"
            aria-label="Seek track"
          />
          <span className="text-[11px] font-mono tabular-nums text-zinc-500 w-9">{formatTime(track.durationSeconds)}</span>
        </div>
      </div>

      {/* Compact Mobile Play */}
      <div className="flex sm:hidden items-center gap-2">
        <button
          type="button"
          onClick={onTogglePlay}
          aria-label={isPlaying ? 'Pause' : 'Play'}
          className="w-9 h-9 rounded-full bg-white text-[#0B0C0F] flex items-center justify-center cursor-pointer"
        >
          {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4 ml-0.5" />}
        </button>
        <button
          type="button"
          onClick={onSkip}
          aria-label="Skip track"
          className="p-2 text-zinc-400 hover:text-white cursor-pointer"
        >
          <SkipForward className="w-4 h-4" />
        </button>
      </div>

      {/* Volume */}
      <div className="hidden md:flex items-center gap-2.5 w-36 justify-end">
        <button
          type="button"
          onClick={() => setMuted((m) => !m)}
          aria-label={muted ? 'Unmute' : 'Mute'}
          className="text-zinc-400 hover:text-white cursor-pointer"
        >
          {muted || volume === 0 ? <VolumeX className="w-4 h-4" /> : <Volume2 className="w-4 h-4" />}
        </button>
        <input
          type="range"
          min={0}
          max={1}
          step={0.01}
          value={muted ? 0 : volume}
          onChange={(e) => {
            setMuted(false);
            setVolume(Number(e.target.value));
          }}
          className="w-24 h-1 accent-zinc-300 cursor-pointer"
          aria-label="Volume"
        />
        <span className="sr-only">{Math.round(progress)}% played</span>
      </div>
    </footer>
  );
}
