import { useMemo, useState } from 'react';
import { Calendar, Pause, Play, RefreshCw, Trash2 } from 'lucide-react';
import type { Playlist, TasteProfileSummary, Track } from '../types/music';
import { CoverImage } from './CoverImage';

interface PlaylistsViewProps {
  playlists: Playlist[];
  tracks: Track[];
  tasteProfile: TasteProfileSummary;
  currentTrackId: string | null;
  isPlaying: boolean;
  onPlayTrack: (track: Track) => void;
  onCreatePlaylist: (playlist: Playlist) => void;
  onUpdatePlaylist: (playlist: Playlist) => void;
  onDeletePlaylist: (playlistId: string) => void;
}

const STARTER_PROMPTS = [
  'Dark R&B for a midnight drive',
  'Aggressive music for training',
  'Melancholic songs with atmospheric production',
  'Music that gradually increases in energy',
  'A playlist based on my listening habits',
];

const WEEKDAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

function computeNextWeekdayIso(dayName: string): string {
  const target = WEEKDAYS.indexOf(dayName);
  const now = new Date();
  const diff = (target - now.getDay() + 7) % 7 || 7;
  const next = new Date(now);
  next.setDate(now.getDate() + diff);
  next.setHours(8, 0, 0, 0);
  return next.toISOString();
}

export function PlaylistsView({
  playlists,
  tracks,
  tasteProfile,
  currentTrackId,
  isPlaying,
  onPlayTrack,
  onCreatePlaylist,
  onUpdatePlaylist,
  onDeletePlaylist,
}: PlaylistsViewProps) {
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string>(playlists[0]?.id || '');
  const [prompt, setPrompt] = useState('');
  const [maxTracks, setMaxTracks] = useState(6);
  const [isGenerating, setIsGenerating] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const selectedPlaylist = useMemo(
    () => playlists.find((p) => p.id === selectedPlaylistId) || playlists[0] || null,
    [playlists, selectedPlaylistId]
  );

  const buildLibraryPayload = () =>
    tracks.map((t) => ({
      id: t.id,
      title: t.title,
      artist: t.artist,
      album: t.album,
      genre: t.genre,
      subgenre: t.subgenre,
      bpm: t.audioFeatures.bpm,
      energy: t.audioFeatures.energy,
      danceability: t.audioFeatures.danceability,
      valence: t.audioFeatures.valence,
      mood: t.audioFeatures.mood,
      durationSeconds: t.durationSeconds,
      playCount: t.playCount,
      skipCount: t.skipCount,
      favorite: t.favorite,
    }));

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = prompt.trim();
    if (!trimmed) {
      setError('Describe a feeling, atmosphere, or activity first.');
      return;
    }

    setIsGenerating(true);
    setError(null);
    setStatusMessage(null);

    try {
      const res = await fetch('/api/playlists/generate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          prompt: trimmed,
          maxTracks,
          libraryTracks: buildLibraryPayload(),
          tasteProfile: {
            preferredBpmRange: tasteProfile.preferredBpmRange,
            averageEnergy: tasteProfile.averageEnergy,
            averageValence: tasteProfile.averageValence,
            topArtists: tasteProfile.topArtists.map((a) => a.name),
            topGenres: tasteProfile.topGenres.map((g) => g.name),
            topMoods: tasteProfile.topMoods.map((m) => m.name),
          },
        }),
      });

      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Could not generate playlist.');
      }

      const sequenced = Array.isArray(data.sequencedTracks) ? data.sequencedTracks : [];
      if (sequenced.length === 0) {
        throw new Error('No matching tracks were returned for that mood. Try a broader description.');
      }

      const firstTrack = tracks.find((t) => t.id === sequenced[0].trackId);
      const nowIso = new Date().toISOString();
      const newPlaylist: Playlist = {
        id: `pl-${Date.now()}`,
        title: data.title || 'Custom Mood Sequence',
        description: data.description || trimmed,
        prompt: trimmed,
        coverArt: firstTrack?.coverArt || tracks[0]?.coverArt || '',
        intentProfile: data.intentProfile,
        tracks: sequenced,
        autoUpdateWeekly: true,
        updateDay: 'Sunday',
        lastUpdatedAt: nowIso,
        nextUpdateAt: computeNextWeekdayIso('Sunday'),
        refreshLogs: [],
        createdAt: nowIso,
      };

      onCreatePlaylist(newPlaylist);
      setSelectedPlaylistId(newPlaylist.id);
      setPrompt('');
      setStatusMessage(`Created "${newPlaylist.title}" with ${newPlaylist.tracks.length} sequenced tracks.`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to generate playlist.');
    } finally {
      setIsGenerating(false);
    }
  };

  const handleWeeklyRefresh = async () => {
    if (!selectedPlaylist) return;
    setIsRefreshing(true);
    setError(null);
    setStatusMessage(null);

    try {
      const res = await fetch('/api/playlists/weekly-refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          playlist: selectedPlaylist,
          libraryTracks: buildLibraryPayload(),
          tasteProfile: {
            preferredBpmRange: tasteProfile.preferredBpmRange,
            averageEnergy: tasteProfile.averageEnergy,
            averageValence: tasteProfile.averageValence,
            topArtists: tasteProfile.topArtists.map((a) => a.name),
            topGenres: tasteProfile.topGenres.map((g) => g.name),
          },
        }),
      });

      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Could not refresh playlist.');
      }

      const nowIso = new Date().toISOString();
      const updatedTracks =
        Array.isArray(data.sequencedTracks) && data.sequencedTracks.length > 0
          ? data.sequencedTracks
          : selectedPlaylist.tracks;

      const updated: Playlist = {
        ...selectedPlaylist,
        tracks: updatedTracks,
        lastUpdatedAt: nowIso,
        nextUpdateAt: computeNextWeekdayIso(selectedPlaylist.updateDay),
        refreshLogs: [
          {
            timestamp: nowIso,
            summary: data.refreshSummary || 'Updated sequence based on latest listening habits.',
            addedCount: Array.isArray(data.addedTrackIds) ? data.addedTrackIds.length : 0,
            removedCount: Array.isArray(data.removedTrackIds) ? data.removedTrackIds.length : 0,
          },
          ...selectedPlaylist.refreshLogs,
        ].slice(0, 6),
      };

      onUpdatePlaylist(updated);
      setStatusMessage(data.refreshSummary || 'Playlist refreshed for the new week.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to refresh playlist.');
    } finally {
      setIsRefreshing(false);
    }
  };

  // Build SVG arc coordinates for selected playlist energy progression
  const energyPoints = useMemo(() => {
    if (!selectedPlaylist) return [];
    return selectedPlaylist.tracks
      .map((item, idx) => {
        const track = tracks.find((t) => t.id === item.trackId);
        if (!track) return null;
        return {
          idx,
          title: track.title,
          energy: track.audioFeatures.energy,
          bpm: track.audioFeatures.bpm,
        };
      })
      .filter((p): p is { idx: number; title: string; energy: number; bpm: number } => p !== null);
  }, [selectedPlaylist, tracks]);

  const chartWidth = 640;
  const chartHeight = 132;
  const padX = 28;
  const padY = 20;

  const polylinePath = energyPoints
    .map((pt, i) => {
      const x =
        energyPoints.length > 1
          ? padX + (i / (energyPoints.length - 1)) * (chartWidth - padX * 2)
          : chartWidth / 2;
      const y = chartHeight - padY - pt.energy * (chartHeight - padY * 2);
      return `${x},${y}`;
    })
    .join(' ');

  return (
    <div className="space-y-8">
      <div className="space-y-2 max-w-2xl">
        <h1 className="text-3xl font-semibold tracking-tight text-white">AI Mood Playlists</h1>
        <p className="text-sm text-zinc-400 leading-relaxed">
          Describe a feeling, setting, or energy trajectory. Neo Intelligence parses the musical profile, ranks your local library against your private listening habits, sequences tempo transitions, and refreshes playlists weekly.
        </p>
      </div>

      {/* Natural-Language Generator Form */}
      <form onSubmit={handleGenerate} className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-5">
        <div className="space-y-2">
          <label htmlFor="playlist-prompt" className="block text-sm font-medium text-white">
            Describe a mood or atmosphere
          </label>
          <textarea
            id="playlist-prompt"
            rows={2}
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            placeholder="e.g., Dark R&B for a midnight drive with subtle basslines and no abrupt tempo jumps"
            className="w-full px-3.5 py-2.5 text-sm bg-[#0B0C0F] border border-white/[0.1] rounded-lg text-white placeholder:text-zinc-500 focus:border-[#E8A33D]/60 focus:outline-none resize-none"
          />
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {STARTER_PROMPTS.map((starter) => (
            <button
              key={starter}
              type="button"
              onClick={() => setPrompt(starter)}
              className="px-3 py-1.5 text-xs text-zinc-300 bg-white/[0.04] border border-white/[0.08] rounded-md hover:bg-white/[0.09] hover:text-white transition-colors cursor-pointer"
            >
              {starter}
            </button>
          ))}
        </div>

        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between pt-2 border-t border-white/[0.06]">
          <div className="flex items-center gap-3 text-xs text-zinc-400">
            <label htmlFor="track-count-range">Target length</label>
            <input
              id="track-count-range"
              type="range"
              min={4}
              max={Math.min(12, Math.max(4, tracks.length))}
              value={maxTracks}
              onChange={(e) => setMaxTracks(Number(e.target.value))}
              className="accent-[#E8A33D] w-28 cursor-pointer"
            />
            <span className="font-mono tabular-nums text-zinc-200">{maxTracks} tracks</span>
          </div>

          <button
            type="submit"
            disabled={isGenerating}
            className="inline-flex items-center justify-center gap-2 px-5 py-2.5 text-sm font-medium bg-[#E8A33D] text-[#0B0C0F] rounded-lg hover:bg-[#F1B457] transition-colors cursor-pointer whitespace-nowrap disabled:opacity-60"
          >
            {isGenerating ? 'Sequencing Playlist...' : 'Create Playlist'}
          </button>
        </div>

        {error && (
          <div className="border border-red-500/30 bg-red-500/10 rounded-lg px-4 py-2.5 text-sm text-red-200">
            {error}
          </div>
        )}
        {statusMessage && (
          <div className="border border-emerald-500/30 bg-emerald-500/10 rounded-lg px-4 py-2.5 text-sm text-emerald-200">
            {statusMessage}
          </div>
        )}
      </form>

      {/* Saved Playlists Split View */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        <div className="lg:col-span-4 border border-white/[0.08] rounded-lg bg-[#111318]">
          <div className="px-4 py-3 border-b border-white/[0.08] flex items-center justify-between">
            <h2 className="text-sm font-medium text-white">Curated Playlists</h2>
            <span className="text-xs text-zinc-400 font-mono tabular-nums">{playlists.length}</span>
          </div>
          <div className="divide-y divide-white/[0.06]">
            {playlists.length === 0 ? (
              <div className="p-6 text-xs text-zinc-500 text-center">No playlists yet. Describe a mood above to build one.</div>
            ) : (
              playlists.map((pl) => {
                const active = selectedPlaylist?.id === pl.id;
                return (
                  <button
                    key={pl.id}
                    type="button"
                    onClick={() => setSelectedPlaylistId(pl.id)}
                    className={`w-full text-left px-4 py-3.5 flex items-center gap-3 transition-colors cursor-pointer ${
                      active ? 'bg-[#E8A33D]/[0.08]' : 'hover:bg-white/[0.03]'
                    }`}
                  >
                    <CoverImage src={pl.coverArt} alt={pl.title} className="w-11 h-11 rounded-md" />
                    <div className="min-w-0 flex-1">
                      <div className={`text-sm font-medium truncate ${active ? 'text-[#F5D29A]' : 'text-zinc-100'}`}>
                        {pl.title}
                      </div>
                      <div className="text-xs text-zinc-400 flex items-center gap-1.5">
                        <span className="font-mono tabular-nums">{pl.tracks.length} tracks</span>
                        <span aria-hidden="true">·</span>
                        <span>{pl.autoUpdateWeekly ? `Auto (${pl.updateDay})` : 'Static'}</span>
                      </div>
                    </div>
                  </button>
                );
              })
            )}
          </div>
        </div>

        {/* Active Playlist Details */}
        <div className="lg:col-span-8">
          {selectedPlaylist ? (
            <div className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-6">
              <div className="flex flex-col sm:flex-row sm:items-start gap-5">
                <CoverImage src={selectedPlaylist.coverArt} alt={selectedPlaylist.title} className="w-24 h-24 rounded-lg" />
                <div className="min-w-0 flex-1 space-y-2">
                  <div className="flex items-start justify-between gap-4">
                    <h2 className="text-2xl font-semibold text-white">{selectedPlaylist.title}</h2>
                    {playlists.length > 1 && (
                      <button
                        type="button"
                        onClick={() => onDeletePlaylist(selectedPlaylist.id)}
                        aria-label={`Delete ${selectedPlaylist.title}`}
                        className="p-1.5 text-zinc-500 hover:text-red-400 rounded-md transition-colors cursor-pointer"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    )}
                  </div>
                  <p className="text-sm text-zinc-400 leading-relaxed">{selectedPlaylist.description}</p>
                  <div className="text-xs text-zinc-500 italic">“{selectedPlaylist.prompt}”</div>
                </div>
              </div>

              {/* Intent Breakdown */}
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 py-4 border-y border-white/[0.08] text-xs">
                <div>
                  <div className="text-zinc-500">BPM Range</div>
                  <div className="mt-1 text-sm font-medium text-white font-mono tabular-nums">
                    {selectedPlaylist.intentProfile.bpmMin}–{selectedPlaylist.intentProfile.bpmMax}
                  </div>
                </div>
                <div>
                  <div className="text-zinc-500">Energy Arc</div>
                  <div className="mt-1 text-sm font-medium text-white capitalize">
                    {selectedPlaylist.intentProfile.arcStrategy}
                  </div>
                </div>
                <div>
                  <div className="text-zinc-500">Target Moods</div>
                  <div className="mt-1 text-sm font-medium text-zinc-200 truncate">
                    {selectedPlaylist.intentProfile.moods.join(', ')}
                  </div>
                </div>
                <div>
                  <div className="text-zinc-500">Valence Target</div>
                  <div className="mt-1 text-sm font-medium text-white font-mono tabular-nums">
                    {Math.round(selectedPlaylist.intentProfile.valenceTarget * 100)}%
                  </div>
                </div>
              </div>

              {/* Weekly Auto-Update Controls */}
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between bg-[#0B0C0F]/60 border border-white/[0.06] rounded-lg px-4 py-3">
                <div className="flex flex-wrap items-center gap-3 text-xs">
                  <Calendar className="w-4 h-4 text-[#E8A33D]" />
                  <label className="inline-flex items-center gap-2 text-zinc-200 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={selectedPlaylist.autoUpdateWeekly}
                      onChange={(e) =>
                        onUpdatePlaylist({
                          ...selectedPlaylist,
                          autoUpdateWeekly: e.target.checked,
                          nextUpdateAt: computeNextWeekdayIso(selectedPlaylist.updateDay),
                        })
                      }
                      className="accent-[#E8A33D] w-4 h-4 cursor-pointer"
                    />
                    <span>Weekly auto-update</span>
                  </label>
                  <select
                    value={selectedPlaylist.updateDay}
                    onChange={(e) =>
                      onUpdatePlaylist({
                        ...selectedPlaylist,
                        updateDay: e.target.value,
                        nextUpdateAt: computeNextWeekdayIso(e.target.value),
                      })
                    }
                    className="bg-[#161922] border border-white/[0.1] rounded px-2 py-1 text-xs text-zinc-200 focus:outline-none cursor-pointer"
                    aria-label="Weekly update day"
                  >
                    {WEEKDAYS.map((day) => (
                      <option key={day} value={day}>
                        Every {day}
                      </option>
                    ))}
                  </select>
                  <span className="text-zinc-500">
                    Next: {new Date(selectedPlaylist.nextUpdateAt).toLocaleDateString()}
                  </span>
                </div>

                <button
                  type="button"
                  onClick={handleWeeklyRefresh}
                  disabled={isRefreshing}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-[#F5D29A] bg-[#E8A33D]/15 border border-[#E8A33D]/35 rounded-md hover:bg-[#E8A33D]/25 transition-colors cursor-pointer whitespace-nowrap disabled:opacity-60"
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin' : ''}`} />
                  {isRefreshing ? 'Refreshing...' : 'Refresh This Week'}
                </button>
              </div>

              {/* Energy & Tempo Curve Visualization */}
              {energyPoints.length >= 2 && (
                <div className="space-y-2">
                  <div className="flex items-center justify-between text-xs text-zinc-400">
                    <span>Sequenced Energy Progression</span>
                    <span className="text-zinc-500">{selectedPlaylist.intentProfile.tasteWeightNote}</span>
                  </div>
                  <div className="border border-white/[0.06] rounded-lg bg-[#0B0C0F]/60 p-3 overflow-x-auto">
                    <svg viewBox={`0 0 ${chartWidth} ${chartHeight}`} className="w-full h-32 min-w-[420px]" role="img" aria-label="Playlist energy curve">
                      <line x1={padX} y1={chartHeight - padY} x2={chartWidth - padX} y2={chartHeight - padY} stroke="rgba(255,255,255,0.08)" />
                      <line x1={padX} y1={chartHeight / 2} x2={chartWidth - padX} y2={chartHeight / 2} stroke="rgba(255,255,255,0.05)" strokeDasharray="4 4" />
                      <line x1={padX} y1={padY} x2={chartWidth - padX} y2={padY} stroke="rgba(255,255,255,0.05)" strokeDasharray="4 4" />
                      <polyline
                        fill="none"
                        stroke="#E8A33D"
                        strokeWidth="2"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        points={polylinePath}
                      />
                      {energyPoints.map((pt, i) => {
                        const x = padX + (i / (energyPoints.length - 1)) * (chartWidth - padX * 2);
                        const y = chartHeight - padY - pt.energy * (chartHeight - padY * 2);
                        return (
                          <g key={`${pt.title}-${i}`}>
                            <circle cx={x} cy={y} r={4} fill="#0B0C0F" stroke="#E8A33D" strokeWidth="2" />
                            <text x={x} y={chartHeight - 4} textAnchor="middle" fill="#9BA1AE" fontSize="10" fontFamily="IBM Plex Mono, monospace">
                              {pt.bpm}
                            </text>
                          </g>
                        );
                      })}
                    </svg>
                  </div>
                </div>
              )}

              {/* Sequenced Tracks */}
              <div className="divide-y divide-white/[0.06] border border-white/[0.08] rounded-lg">
                {selectedPlaylist.tracks.map((item, idx) => {
                  const track = tracks.find((t) => t.id === item.trackId);
                  if (!track) return null;
                  const isCurrent = currentTrackId === track.id;

                  return (
                    <div
                      key={`${item.trackId}-${idx}`}
                      className={`px-4 py-3.5 flex items-start gap-3 transition-colors ${
                        isCurrent ? 'bg-[#E8A33D]/[0.06]' : 'hover:bg-white/[0.02]'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => onPlayTrack(track)}
                        className="mt-1 w-8 h-8 rounded-md flex items-center justify-center text-zinc-300 hover:text-white hover:bg-white/10 shrink-0 cursor-pointer"
                        aria-label={`Play ${track.title}`}
                      >
                        {isCurrent && isPlaying ? (
                          <Pause className="w-4 h-4 text-[#E8A33D]" />
                        ) : (
                          <Play className="w-4 h-4" />
                        )}
                      </button>

                      <div className="min-w-0 flex-1 space-y-1">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div className="flex items-center gap-2 min-w-0">
                            <span className="text-xs font-mono tabular-nums text-zinc-500 w-5">{idx + 1}.</span>
                            <span className={`text-sm font-medium truncate ${isCurrent ? 'text-[#F5D29A]' : 'text-white'}`}>
                              {track.title}
                            </span>
                            <span className="text-xs text-zinc-400 truncate">— {track.artist}</span>
                          </div>
                          <div className="text-xs font-mono tabular-nums text-zinc-400 shrink-0">
                            {track.audioFeatures.bpm} BPM · E {Math.round(track.audioFeatures.energy * 100)}% · Fit {item.matchScore}%
                          </div>
                        </div>
                        <p className="text-xs text-zinc-400 pl-7 leading-relaxed">{item.transitionReason}</p>
                      </div>
                    </div>
                  );
                })}
              </div>

              {/* Weekly Refresh History */}
              {selectedPlaylist.refreshLogs.length > 0 && (
                <div className="space-y-2 pt-2">
                  <h3 className="text-xs font-medium text-zinc-400">Weekly Refresh History</h3>
                  <div className="space-y-2">
                    {selectedPlaylist.refreshLogs.map((log, i) => (
                      <div key={i} className="text-xs text-zinc-400 flex flex-col gap-0.5 sm:flex-row sm:items-center sm:justify-between">
                        <span>{log.summary}</span>
                        <span className="font-mono tabular-nums text-zinc-500 shrink-0">
                          {new Date(log.timestamp).toLocaleDateString()} · +{log.addedCount}/-{log.removedCount}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          ) : null}
        </div>
      </div>
    </div>
  );
}
