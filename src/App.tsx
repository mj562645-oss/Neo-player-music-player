import { useEffect, useMemo, useState } from 'react';
import {
  Activity,
  Disc3,
  Layers,
  ListMusic,
  Menu,
  Wand2,
  X,
} from 'lucide-react';
import type { ActiveView, Playlist, TagHistoryEntry, TagProposal, Track } from './types/music';
import { COVER_ASSETS, SEED_LIBRARY, SEED_PLAYLISTS } from './data/seedLibrary';
import { computeTasteProfile } from './intelligence/recommendation';
import { analyzeAudioFileLocally } from './intelligence/localAudioAnalyzer';
import { LibraryView } from './components/LibraryView';
import { TagStudioView } from './components/TagStudioView';
import { PlaylistsView } from './components/PlaylistsView';
import { TasteProfileView } from './components/TasteProfileView';
import { ArchitectureView } from './components/ArchitectureView';
import { PlayerBar } from './components/PlayerBar';

const STORAGE_KEYS = {
  tracks: 'neo_intelligence_tracks_v1',
  playlists: 'neo_intelligence_playlists_v1',
  history: 'neo_intelligence_tag_history_v1',
};

function loadFromStorage<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

const NAV_ITEMS: Array<{ id: ActiveView; label: string; icon: typeof Disc3 }> = [
  { id: 'library', label: 'Library', icon: Disc3 },
  { id: 'playlists', label: 'AI Playlists', icon: ListMusic },
  { id: 'tagging', label: 'Tag Studio', icon: Wand2 },
  { id: 'taste', label: 'Taste Profile', icon: Activity },
  { id: 'architecture', label: 'Architecture', icon: Layers },
];

const VIEW_TITLES: Record<ActiveView, string> = {
  library: 'Library',
  playlists: 'AI Playlists',
  tagging: 'Tag Studio',
  taste: 'Taste Profile',
  architecture: 'Architecture',
};

export default function App() {
  const [activeView, setActiveView] = useState<ActiveView>('library');
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const [tracks, setTracks] = useState<Track[]>(() => loadFromStorage(STORAGE_KEYS.tracks, SEED_LIBRARY));
  const [playlists, setPlaylists] = useState<Playlist[]>(() => loadFromStorage(STORAGE_KEYS.playlists, SEED_PLAYLISTS));
  const [tagHistory, setTagHistory] = useState<TagHistoryEntry[]>(() => loadFromStorage(STORAGE_KEYS.history, []));

  const [selectedTagTrackId, setSelectedTagTrackId] = useState<string | null>(
    () => SEED_LIBRARY.find((t) => t.tagStatus === 'needs_fix')?.id || SEED_LIBRARY[0]?.id || null
  );

  const [currentTrackId, setCurrentTrackId] = useState<string | null>(SEED_LIBRARY[1]?.id || null);
  const [isPlaying, setIsPlaying] = useState(false);

  const [isImporting, setIsImporting] = useState(false);
  const [importError, setImportError] = useState<string | null>(null);

  // Persist locally (omitting transient blob URLs)
  useEffect(() => {
    try {
      const serializable = tracks.map(({ audioUrl: _omit, ...rest }) => rest);
      window.localStorage.setItem(STORAGE_KEYS.tracks, JSON.stringify(serializable));
    } catch {
      // ignore storage quota errors
    }
  }, [tracks]);

  useEffect(() => {
    try {
      window.localStorage.setItem(STORAGE_KEYS.playlists, JSON.stringify(playlists));
    } catch {
      // ignore
    }
  }, [playlists]);

  useEffect(() => {
    try {
      window.localStorage.setItem(STORAGE_KEYS.history, JSON.stringify(tagHistory));
    } catch {
      // ignore
    }
  }, [tagHistory]);

  const tasteProfile = useMemo(() => computeTasteProfile(tracks), [tracks]);
  const currentTrack = useMemo(() => tracks.find((t) => t.id === currentTrackId) || null, [tracks, currentTrackId]);
  const pendingFixesCount = useMemo(() => tracks.filter((t) => t.tagStatus === 'needs_fix').length, [tracks]);

  const dueWeeklyPlaylists = useMemo(() => {
    const now = Date.now();
    return playlists.filter((pl) => pl.autoUpdateWeekly && new Date(pl.nextUpdateAt).getTime() <= now);
  }, [playlists]);

  const handlePlayTrack = (track: Track) => {
    if (currentTrackId === track.id) {
      setIsPlaying((p) => !p);
      return;
    }
    setCurrentTrackId(track.id);
    setIsPlaying(true);
    setTracks((prev) =>
      prev.map((t) =>
        t.id === track.id
          ? {
              ...t,
              playCount: t.playCount + 1,
              lastPlayedAt: new Date().toISOString(),
            }
          : t
      )
    );
  };

  const handleSkipTrack = () => {
    if (tracks.length === 0) return;
    if (currentTrackId && isPlaying) {
      setTracks((prev) =>
        prev.map((t) => (t.id === currentTrackId ? { ...t, skipCount: t.skipCount + 1 } : t))
      );
    }
    const idx = tracks.findIndex((t) => t.id === currentTrackId);
    const next = tracks[(idx + 1) % tracks.length];
    setCurrentTrackId(next.id);
    setIsPlaying(true);
  };

  const handlePrevTrack = () => {
    if (tracks.length === 0) return;
    const idx = tracks.findIndex((t) => t.id === currentTrackId);
    const prevTrack = tracks[(idx - 1 + tracks.length) % tracks.length];
    setCurrentTrackId(prevTrack.id);
    setIsPlaying(true);
  };

  const handleToggleFavorite = (trackId: string) => {
    setTracks((prev) => prev.map((t) => (t.id === trackId ? { ...t, favorite: !t.favorite } : t)));
  };

  const handleFixFile = (track: Track) => {
    setSelectedTagTrackId(track.id);
    setActiveView('tagging');
  };

  const handleApplyTags = (trackId: string, proposal: TagProposal, fieldsToApply: string[]) => {
    const target = tracks.find((t) => t.id === trackId);
    if (!target) return;

    const previousSnapshot: Partial<Track> = {
      title: target.title,
      artist: target.artist,
      featuredArtists: target.featuredArtists,
      albumArtist: target.albumArtist,
      album: target.album,
      releaseType: target.releaseType,
      genre: target.genre,
      subgenre: target.subgenre,
      year: target.year,
      trackNumber: target.trackNumber,
      versionType: target.versionType,
      explicitStatus: target.explicitStatus,
      coverArt: target.coverArt,
      tagStatus: target.tagStatus,
      lastTagConfidence: target.lastTagConfidence,
    };

    const nextPatch: Partial<Track> = {
      tagStatus: 'fixed',
      lastTagConfidence: proposal.confidence.overall,
    };

    for (const field of fieldsToApply) {
      if (field === 'title') nextPatch.title = proposal.suggested.title;
      if (field === 'artist') {
        nextPatch.artist = proposal.suggested.artist;
        nextPatch.albumArtist = proposal.suggested.albumArtist || proposal.suggested.artist;
      }
      if (field === 'featuredArtists') nextPatch.featuredArtists = proposal.suggested.featuredArtists;
      if (field === 'album') {
        nextPatch.album = proposal.suggested.album;
        nextPatch.releaseType = proposal.suggested.releaseType;
      }
      if (field === 'genre') {
        nextPatch.genre = proposal.suggested.genre;
        nextPatch.subgenre = proposal.suggested.subgenre;
      }
      if (field === 'year') nextPatch.year = proposal.suggested.year;
      if (field === 'trackNumber') nextPatch.trackNumber = proposal.suggested.trackNumber;
      if (field === 'versionType') nextPatch.versionType = proposal.suggested.versionType;
      if (field === 'explicitStatus') nextPatch.explicitStatus = proposal.suggested.explicitStatus;
      if (field === 'coverArtUrl' && proposal.suggested.coverArtUrl) {
        nextPatch.coverArt = proposal.suggested.coverArtUrl;
      }
    }

    setTracks((prev) => prev.map((t) => (t.id === trackId ? { ...t, ...nextPatch } : t)));

    const entry: TagHistoryEntry = {
      id: `hist-${Date.now()}`,
      trackId,
      timestamp: new Date().toISOString(),
      source: proposal.source,
      summary: `${target.title} → ${proposal.suggested.title} (${proposal.suggested.artist})`,
      appliedFields: fieldsToApply,
      previousSnapshot,
      reverted: false,
    };
    setTagHistory((prev) => [entry, ...prev].slice(0, 20));
  };

  const handleUndoHistory = (historyId: string) => {
    const entry = tagHistory.find((h) => h.id === historyId);
    if (!entry || entry.reverted) return;

    setTracks((prev) =>
      prev.map((t) => (t.id === entry.trackId ? { ...t, ...entry.previousSnapshot } : t))
    );
    setTagHistory((prev) => prev.map((h) => (h.id === historyId ? { ...h, reverted: true } : h)));
  };

  const handleImportFiles = async (fileList: FileList) => {
    const files = Array.from(fileList).filter(
      (f) => f.type.startsWith('audio/') || /\.(mp3|wav|flac|m4a|ogg)$/i.test(f.name)
    );
    if (files.length === 0) {
      setImportError('Please select valid audio files (MP3, WAV, FLAC, M4A, or OGG).');
      return;
    }

    setIsImporting(true);
    setImportError(null);
    const imported: Track[] = [];

    try {
      for (const file of files.slice(0, 6)) {
        const ext = file.name.split('.').pop()?.toUpperCase() || 'AUDIO';
        const baseName = file.name.replace(/\.[a-z0-9]{2,5}$/i, '');
        const audioUrl = URL.createObjectURL(file);

        let durationSeconds = 180;
        let audioFeatures = SEED_LIBRARY[0].audioFeatures;

        try {
          const analysis = await analyzeAudioFileLocally(file);
          durationSeconds = analysis.durationSeconds;
          audioFeatures = analysis.audioFeatures;
        } catch {
          // Some browsers cannot decode certain lossless codecs (e.g. FLAC/ALAC); preserve file with defaults
          audioFeatures = {
            ...SEED_LIBRARY[0].audioFeatures,
            analyzedLocally: false,
            mood: 'Pending acoustic scan',
          };
        }

        const bitrateEstimate = Math.max(64, Math.min(1411, Math.round((file.size * 8) / Math.max(1, durationSeconds) / 1000)));
        const coverPool = Object.values(COVER_ASSETS);
        const chosenCover = coverPool[(tracks.length + imported.length) % coverPool.length];

        imported.push({
          id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
          filename: file.name,
          fileFormat: ext,
          bitrateKbps: bitrateEstimate,
          durationSeconds,
          isrc: '',
          title: baseName,
          artist: 'Unknown Artist',
          featuredArtists: [],
          albumArtist: 'Unknown Artist',
          album: 'Imported Files',
          releaseType: 'Single',
          genre: '',
          subgenre: '',
          year: null,
          trackNumber: null,
          versionType: 'Original',
          explicitStatus: 'Unknown',
          coverArt: chosenCover,
          rawEmbedded: {
            title: baseName,
            artist: 'Unknown Artist',
            album: 'Imported Files',
            genre: '',
            year: null,
            trackNumber: null,
          },
          tagStatus: 'needs_fix',
          lastTagConfidence: null,
          audioFeatures,
          playCount: 0,
          skipCount: 0,
          favorite: false,
          lastPlayedAt: null,
          addedAt: new Date().toISOString(),
          audioUrl,
        });
      }

      if (imported.length > 0) {
        setTracks((prev) => [...imported, ...prev]);
        setSelectedTagTrackId(imported[0].id);
      }
    } catch (err) {
      setImportError(err instanceof Error ? err.message : 'Unable to import selected audio files.');
    } finally {
      setIsImporting(false);
    }
  };

  const handleResetHabits = () => {
    setTracks((prev) =>
      prev.map((t) => ({
        ...t,
        playCount: 0,
        skipCount: 0,
        favorite: false,
      }))
    );
  };

  return (
    <div className="min-h-screen bg-[#0B0C0F] text-[#F2F3F5] flex">
      {/* Desktop Sidebar */}
      <aside className="hidden md:flex md:flex-col md:w-60 shrink-0 border-r border-white/[0.08] bg-[#0E1015] sticky top-0 h-screen">
        <div className="h-14 px-5 flex items-center border-b border-white/[0.08]">
          <button
            type="button"
            onClick={() => setActiveView('library')}
            className="text-lg font-semibold tracking-tight text-white font-display whitespace-nowrap cursor-pointer"
          >
            Neo Player
          </button>
        </div>

        <nav className="flex-1 p-3 space-y-1" aria-label="Main navigation">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveView(item.id)}
                className={`w-full flex items-center justify-between gap-3 px-3 py-2.5 text-sm font-medium rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
                  active ? 'bg-[#1A1D26] text-white' : 'text-zinc-400 hover:text-zinc-200 hover:bg-white/[0.03]'
                }`}
              >
                <span className="flex items-center gap-2.5">
                  <Icon className={`w-4 h-4 ${active ? 'text-[#E8A33D]' : 'text-zinc-500'}`} />
                  {item.label}
                </span>
                {item.id === 'tagging' && pendingFixesCount > 0 && (
                  <span className="text-xs font-mono tabular-nums text-[#E8A33D]">{pendingFixesCount}</span>
                )}
              </button>
            );
          })}
        </nav>

        <div className="p-4 pb-24 border-t border-white/[0.08] text-xs text-zinc-500 space-y-1">
          <div className="text-zinc-300 font-medium">Local-first library</div>
          <div>
            {tracks.length} indexed · {playlists.filter((p) => p.autoUpdateWeekly).length} weekly mixes
          </div>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 md:hidden flex">
          <div className="fixed inset-0 bg-black/60" onClick={() => setMobileMenuOpen(false)} />
          <aside className="relative w-64 max-w-[80vw] bg-[#0E1015] border-r border-white/[0.08] flex flex-col h-full">
            <div className="h-14 px-5 flex items-center justify-between border-b border-white/[0.08]">
              <span className="text-lg font-semibold text-white font-display">Neo Player</span>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                aria-label="Close navigation"
                className="p-1 text-zinc-400 hover:text-white cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>
            <nav className="flex-1 p-3 space-y-1">
              {NAV_ITEMS.map((item) => {
                const Icon = item.icon;
                const active = activeView === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => {
                      setActiveView(item.id);
                      setMobileMenuOpen(false);
                    }}
                    className={`w-full flex items-center justify-between px-3 py-2.5 text-sm font-medium rounded-lg cursor-pointer ${
                      active ? 'bg-[#1A1D26] text-white' : 'text-zinc-400 hover:text-white'
                    }`}
                  >
                    <span className="flex items-center gap-2.5">
                      <Icon className={`w-4 h-4 ${active ? 'text-[#E8A33D]' : 'text-zinc-500'}`} />
                      {item.label}
                    </span>
                    {item.id === 'tagging' && pendingFixesCount > 0 && (
                      <span className="text-xs font-mono tabular-nums text-[#E8A33D]">{pendingFixesCount}</span>
                    )}
                  </button>
                );
              })}
            </nav>
          </aside>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex-1 min-w-0 flex flex-col">
        <header className="h-14 px-4 md:px-8 border-b border-white/[0.08] bg-[#0B0C0F]/95 backdrop-blur sticky top-0 z-20 flex items-center justify-between gap-8">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation"
              className="md:hidden p-1.5 text-zinc-400 hover:text-white cursor-pointer"
            >
              <Menu className="w-5 h-5" />
            </button>
            <div className="flex items-center gap-2 text-sm truncate">
              <span className="text-zinc-500 hidden sm:inline">Neo Intelligence</span>
              <span className="text-zinc-600 hidden sm:inline">/</span>
              <span className="text-zinc-100 font-medium">{VIEW_TITLES[activeView]}</span>
            </div>
          </div>

          <div className="flex items-center gap-3 shrink-0">
            {activeView !== 'playlists' ? (
              <button
                type="button"
                onClick={() => setActiveView('playlists')}
                className="px-3.5 py-1.5 text-xs font-medium bg-white/[0.06] text-zinc-100 border border-white/[0.1] rounded-lg hover:bg-white/[0.12] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Create Playlist
              </button>
            ) : (
              <button
                type="button"
                onClick={() => setActiveView('tagging')}
                className="px-3.5 py-1.5 text-xs font-medium bg-white/[0.06] text-zinc-100 border border-white/[0.1] rounded-lg hover:bg-white/[0.12] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Open Tag Studio
              </button>
            )}
          </div>
        </header>

        <main className="flex-1 w-full max-w-[1280px] mx-auto px-4 md:px-8 py-8 pb-28 space-y-6">
          {dueWeeklyPlaylists.length > 0 && activeView !== 'playlists' && (
            <div className="border border-[#E8A33D]/30 bg-[#E8A33D]/[0.07] rounded-lg px-4 py-3 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between text-xs">
              <span className="text-[#F5D29A]">
                {dueWeeklyPlaylists.length} auto-updating{' '}
                {dueWeeklyPlaylists.length === 1 ? 'playlist is' : 'playlists are'} ready for a weekly refresh based on your recent listening.
              </span>
              <button
                type="button"
                onClick={() => setActiveView('playlists')}
                className="font-medium text-white underline underline-offset-2 hover:text-[#F5D29A] shrink-0 self-start sm:self-auto cursor-pointer"
              >
                Review playlists
              </button>
            </div>
          )}

          {activeView === 'library' && (
            <LibraryView
              tracks={tracks}
              currentTrackId={currentTrackId}
              isPlaying={isPlaying}
              isImporting={isImporting}
              importError={importError}
              onPlayTrack={handlePlayTrack}
              onToggleFavorite={handleToggleFavorite}
              onFixFile={handleFixFile}
              onImportFiles={handleImportFiles}
            />
          )}

          {activeView === 'tagging' && (
            <TagStudioView
              tracks={tracks}
              selectedTrackId={selectedTagTrackId}
              tagHistory={tagHistory}
              onSelectTrack={setSelectedTagTrackId}
              onApplyTags={handleApplyTags}
              onUndoHistory={handleUndoHistory}
            />
          )}

          {activeView === 'playlists' && (
            <PlaylistsView
              playlists={playlists}
              tracks={tracks}
              tasteProfile={tasteProfile}
              currentTrackId={currentTrackId}
              isPlaying={isPlaying}
              onPlayTrack={handlePlayTrack}
              onCreatePlaylist={(pl) => setPlaylists((prev) => [pl, ...prev])}
              onUpdatePlaylist={(pl) => setPlaylists((prev) => prev.map((item) => (item.id === pl.id ? pl : item)))}
              onDeletePlaylist={(id) => setPlaylists((prev) => prev.filter((item) => item.id !== id))}
            />
          )}

          {activeView === 'taste' && (
            <TasteProfileView profile={tasteProfile} tracks={tracks} onResetHabits={handleResetHabits} />
          )}

          {activeView === 'architecture' && <ArchitectureView />}
        </main>
      </div>

      {/* Persistent Audio Player */}
      <PlayerBar
        track={currentTrack}
        isPlaying={isPlaying}
        onTogglePlay={() => setIsPlaying((p) => !p)}
        onPrev={handlePrevTrack}
        onSkip={handleSkipTrack}
        onToggleFavorite={handleToggleFavorite}
      />
    </div>
  );
}
