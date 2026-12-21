import { useMemo, useRef, useState } from 'react';
import { Heart, Pause, Play, Search, Upload, Wand2 } from 'lucide-react';
import type { Track } from '../types/music';
import { CoverImage } from './CoverImage';

interface LibraryViewProps {
  tracks: Track[];
  currentTrackId: string | null;
  isPlaying: boolean;
  isImporting: boolean;
  importError: string | null;
  onPlayTrack: (track: Track) => void;
  onToggleFavorite: (trackId: string) => void;
  onFixFile: (track: Track) => void;
  onImportFiles: (files: FileList) => void;
}

type FilterTab = 'all' | 'needs_fix' | 'favorites' | 'clean';

function formatDuration(seconds: number): string {
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins}:${secs.toString().padStart(2, '0')}`;
}

export function LibraryView({
  tracks,
  currentTrackId,
  isPlaying,
  isImporting,
  importError,
  onPlayTrack,
  onToggleFavorite,
  onFixFile,
  onImportFiles,
}: LibraryViewProps) {
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<FilterTab>('all');
  const [isDragging, setIsDragging] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const counts = useMemo(() => {
    return {
      all: tracks.length,
      needs_fix: tracks.filter((t) => t.tagStatus === 'needs_fix').length,
      favorites: tracks.filter((t) => t.favorite).length,
      clean: tracks.filter((t) => t.tagStatus !== 'needs_fix').length,
    };
  }, [tracks]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return tracks.filter((t) => {
      if (filter === 'needs_fix' && t.tagStatus !== 'needs_fix') return false;
      if (filter === 'favorites' && !t.favorite) return false;
      if (filter === 'clean' && t.tagStatus === 'needs_fix') return false;
      if (!q) return true;
      return (
        t.title.toLowerCase().includes(q) ||
        t.artist.toLowerCase().includes(q) ||
        t.album.toLowerCase().includes(q) ||
        t.genre.toLowerCase().includes(q) ||
        t.filename.toLowerCase().includes(q) ||
        t.audioFeatures.mood.toLowerCase().includes(q)
      );
    });
  }, [tracks, query, filter]);

  const averageBpm = useMemo(() => {
    if (tracks.length === 0) return 0;
    return Math.round(tracks.reduce((sum, t) => sum + t.audioFeatures.bpm, 0) / tracks.length);
  }, [tracks]);

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    setIsDragging(false);
    if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
      onImportFiles(e.dataTransfer.files);
    }
  };

  return (
    <div
      className="space-y-8"
      onDragOver={(e) => {
        e.preventDefault();
        setIsDragging(true);
      }}
      onDragLeave={() => setIsDragging(false)}
      onDrop={handleDrop}
    >
      {/* Header Summary */}
      <div className="flex flex-col gap-6 lg:flex-row lg:items-end lg:justify-between">
        <div className="space-y-2 max-w-2xl">
          <h1 className="text-3xl font-semibold tracking-tight text-white">Local Music Library</h1>
          <p className="text-sm text-zinc-400 leading-relaxed">
            Indexed locally with acoustic feature analysis. Select any track with messy tags to run the tag finder, or drop audio files directly onto the catalog to extract tempo, loudness, and energy in your browser.
          </p>
        </div>

        <div className="flex items-center gap-3 shrink-0">
          <input
            ref={fileInputRef}
            type="file"
            accept="audio/*,.mp3,.wav,.flac,.m4a,.ogg"
            multiple
            className="hidden"
            onChange={(e) => {
              if (e.target.files && e.target.files.length > 0) {
                onImportFiles(e.target.files);
                e.target.value = '';
              }
            }}
          />
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            disabled={isImporting}
            className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium bg-[#E8A33D] text-[#0B0C0F] rounded-lg hover:bg-[#F1B457] transition-colors cursor-pointer whitespace-nowrap disabled:opacity-60"
          >
            <Upload className="w-4 h-4" />
            {isImporting ? 'Analyzing Audio...' : 'Import Local Audio'}
          </button>
        </div>
      </div>

      {/* Compact Metrics Strip — Unboxed with hairline dividers */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-6 py-5 border-y border-white/[0.08]">
        <div>
          <div className="text-xs text-zinc-400">Indexed Tracks</div>
          <div className="mt-1 text-2xl font-semibold text-white font-mono tabular-nums">{tracks.length}</div>
        </div>
        <div>
          <div className="text-xs text-zinc-400">Needs Tag Fix</div>
          <div className="mt-1 text-2xl font-semibold text-[#E8A33D] font-mono tabular-nums">{counts.needs_fix}</div>
        </div>
        <div>
          <div className="text-xs text-zinc-400">Average Tempo</div>
          <div className="mt-1 text-2xl font-semibold text-white font-mono tabular-nums">{averageBpm} BPM</div>
        </div>
        <div>
          <div className="text-xs text-zinc-400">Analyzed Locally</div>
          <div className="mt-1 text-2xl font-semibold text-white font-mono tabular-nums">
            {tracks.filter((t) => t.audioFeatures.analyzedLocally).length}
          </div>
        </div>
      </div>

      {isDragging && (
        <div className="border border-dashed border-[#E8A33D] bg-[#E8A33D]/[0.06] rounded-lg p-6 text-center text-sm text-[#F5D29A]">
          Drop MP3, WAV, FLAC, M4A, or OGG files to analyze tempo, loudness, and energy locally.
        </div>
      )}

      {importError && (
        <div className="border border-red-500/30 bg-red-500/10 rounded-lg px-4 py-3 text-sm text-red-200">
          {importError}
        </div>
      )}

      {/* Search + Segmented Filter Toolbar */}
      <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
        <div className="relative w-full md:max-w-sm">
          <Search className="w-4 h-4 text-zinc-500 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search title, artist, filename, mood..."
            className="w-full pl-9 pr-3 py-2 text-sm bg-[#12141A] border border-white/[0.08] rounded-lg text-white placeholder:text-zinc-500 focus:border-[#E8A33D]/60 focus:outline-none transition-colors"
          />
        </div>

        <div className="flex items-center gap-1 p-1 bg-[#12141A] border border-white/[0.08] rounded-lg self-start overflow-x-auto max-w-full">
          {(
            [
              { id: 'all', label: `All (${counts.all})` },
              { id: 'needs_fix', label: `Needs Fix (${counts.needs_fix})` },
              { id: 'favorites', label: `Favorites (${counts.favorites})` },
              { id: 'clean', label: `Verified (${counts.clean})` },
            ] as const
          ).map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setFilter(tab.id)}
              className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                filter === tab.id ? 'bg-[#1F2430] text-white' : 'text-zinc-400 hover:text-zinc-200'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {/* High-Density Track Table */}
      <div className="border border-white/[0.08] rounded-lg bg-[#111318] overflow-x-auto">
        <table className="w-full text-left border-collapse min-w-[820px]">
          <thead>
            <tr className="border-b border-white/[0.08] text-xs font-medium text-zinc-400">
              <th className="py-3 pl-4 pr-2 w-12"></th>
              <th className="py-3 px-3">Track & Source File</th>
              <th className="py-3 px-3">Album / Genre</th>
              <th className="py-3 px-3">Audio Profile</th>
              <th className="py-3 px-3 text-right">BPM</th>
              <th className="py-3 px-3 text-right">Plays</th>
              <th className="py-3 px-3 text-right">Time</th>
              <th className="py-3 pl-3 pr-4 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-white/[0.06] text-sm">
            {filtered.length === 0 ? (
              <tr>
                <td colSpan={8} className="py-14 text-center text-zinc-400">
                  <div className="space-y-3">
                    <p className="text-sm">No tracks match the current filter.</p>
                    <button
                      type="button"
                      onClick={() => {
                        setQuery('');
                        setFilter('all');
                      }}
                      className="px-3 py-1.5 text-xs font-medium bg-[#1C2029] text-white rounded-md hover:bg-[#252A36] cursor-pointer"
                    >
                      Reset Filter
                    </button>
                  </div>
                </td>
              </tr>
            ) : (
              filtered.map((track) => {
                const isCurrent = currentTrackId === track.id;
                const needsFix = track.tagStatus === 'needs_fix';

                return (
                  <tr
                    key={track.id}
                    className={`group transition-colors ${isCurrent ? 'bg-[#E8A33D]/[0.06]' : 'hover:bg-white/[0.025]'}`}
                  >
                    <td className="py-3 pl-4 pr-2">
                      <button
                        type="button"
                        onClick={() => onPlayTrack(track)}
                        aria-label={isCurrent && isPlaying ? `Pause ${track.title}` : `Play ${track.title}`}
                        className="w-8 h-8 rounded-md flex items-center justify-center text-zinc-300 hover:text-white hover:bg-white/10 transition-colors cursor-pointer"
                      >
                        {isCurrent && isPlaying ? (
                          <Pause className="w-4 h-4 text-[#E8A33D]" />
                        ) : (
                          <Play className="w-4 h-4" />
                        )}
                      </button>
                    </td>
                    <td className="py-3 px-3">
                      <div className="flex items-center gap-3 min-w-0">
                        <CoverImage src={track.coverArt} alt={track.title} className="w-10 h-10 rounded-md" />
                        <div className="min-w-0">
                          <div className={`font-medium truncate max-w-[260px] ${isCurrent ? 'text-[#F5D29A]' : 'text-zinc-100'}`}>
                            {track.title}
                            {track.featuredArtists.length > 0 && (
                              <span className="text-zinc-400 font-normal"> feat. {track.featuredArtists.join(', ')}</span>
                            )}
                          </div>
                          <div className="text-xs text-zinc-400 truncate max-w-[260px] flex items-center gap-1.5">
                            <span>{track.artist || 'Unknown Artist'}</span>
                            <span aria-hidden="true">·</span>
                            <span className="font-mono text-[11px] text-zinc-500 truncate">{track.filename}</span>
                          </div>
                        </div>
                      </div>
                    </td>
                    <td className="py-3 px-3">
                      <div className="text-zinc-200 truncate max-w-[180px]">{track.album || 'Unknown Album'}</div>
                      <div className="text-xs text-zinc-500 flex items-center gap-1.5">
                        <span>{track.genre || 'Unclassified'}</span>
                        {track.year && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span className="font-mono tabular-nums">{track.year}</span>
                          </>
                        )}
                        {track.versionType !== 'Original' && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span>{track.versionType}</span>
                          </>
                        )}
                      </div>
                    </td>
                    <td className="py-3 px-3">
                      <div className="text-xs text-zinc-300">{track.audioFeatures.mood}</div>
                      <div className="mt-1 flex items-center gap-2 text-[11px] text-zinc-500 font-mono tabular-nums">
                        <span>E {Math.round(track.audioFeatures.energy * 100)}%</span>
                        <span aria-hidden="true">·</span>
                        <span>V {Math.round(track.audioFeatures.valence * 100)}%</span>
                        <span aria-hidden="true">·</span>
                        <span>{track.audioFeatures.keyEstimate}</span>
                      </div>
                    </td>
                    <td className="py-3 px-3 text-right font-mono tabular-nums text-zinc-200">
                      {track.audioFeatures.bpm}
                    </td>
                    <td className="py-3 px-3 text-right font-mono tabular-nums text-zinc-400">
                      {track.playCount}
                    </td>
                    <td className="py-3 px-3 text-right font-mono tabular-nums text-zinc-400">
                      {formatDuration(track.durationSeconds)}
                    </td>
                    <td className="py-3 pl-3 pr-4">
                      <div className="flex items-center justify-end gap-2">
                        <button
                          type="button"
                          onClick={() => onToggleFavorite(track.id)}
                          aria-label={track.favorite ? `Remove ${track.title} from favorites` : `Favorite ${track.title}`}
                          className={`p-1.5 rounded-md transition-colors cursor-pointer ${
                            track.favorite ? 'text-[#E8A33D]' : 'text-zinc-500 hover:text-zinc-200'
                          }`}
                        >
                          <Heart className="w-4 h-4" fill={track.favorite ? 'currentColor' : 'none'} />
                        </button>
                        <button
                          type="button"
                          onClick={() => onFixFile(track)}
                          className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                            needsFix
                              ? 'bg-[#E8A33D]/15 text-[#F5D29A] border border-[#E8A33D]/35 hover:bg-[#E8A33D]/25'
                              : 'bg-white/[0.04] text-zinc-300 border border-white/[0.08] hover:bg-white/[0.09] hover:text-white'
                          }`}
                        >
                          <Wand2 className="w-3.5 h-3.5" />
                          {needsFix ? 'Fix File' : 'Inspect'}
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
