import { useEffect, useMemo, useState } from 'react';
import { ArrowRight, Check, RotateCcw, Search, WifiOff, Wand2 } from 'lucide-react';
import type { DuplicateGroup, TagHistoryEntry, TagProposal, Track } from '../types/music';
import { detectDuplicatesAndVersions } from '../intelligence/recommendation';
import { runLocalOfflineTagParser } from '../intelligence/filenameParser';
import { CoverImage } from './CoverImage';

interface TagStudioViewProps {
  tracks: Track[];
  selectedTrackId: string | null;
  tagHistory: TagHistoryEntry[];
  onSelectTrack: (trackId: string) => void;
  onApplyTags: (trackId: string, proposal: TagProposal, fieldsToApply: string[]) => void;
  onUndoHistory: (historyId: string) => void;
}

const REVIEW_FIELDS = [
  { key: 'title', label: 'Title' },
  { key: 'artist', label: 'Primary Artist' },
  { key: 'album', label: 'Album' },
  { key: 'genre', label: 'Genre' },
  { key: 'year', label: 'Release Year' },
  { key: 'trackNumber', label: 'Track Number' },
  { key: 'versionType', label: 'Version' },
  { key: 'explicitStatus', label: 'Content Flag' },
] as const;

type ReviewFieldKey = (typeof REVIEW_FIELDS)[number]['key'];

export function TagStudioView({
  tracks,
  selectedTrackId,
  tagHistory,
  onSelectTrack,
  onApplyTags,
  onUndoHistory,
}: TagStudioViewProps) {
  const [proposal, setProposal] = useState<TagProposal | null>(null);
  const [isScanning, setIsScanning] = useState(false);
  const [scanError, setScanError] = useState<string | null>(null);
  const [selectedFields, setSelectedFields] = useState<Record<string, boolean>>({});
  const [appliedBanner, setAppliedBanner] = useState<string | null>(null);

  const selectedTrack = useMemo(
    () => tracks.find((t) => t.id === selectedTrackId) || tracks.find((t) => t.tagStatus === 'needs_fix') || tracks[0] || null,
    [tracks, selectedTrackId]
  );

  const duplicates: DuplicateGroup[] = useMemo(() => detectDuplicatesAndVersions(tracks), [tracks]);

  useEffect(() => {
    setProposal(null);
    setScanError(null);
    setAppliedBanner(null);
  }, [selectedTrack?.id]);

  const initFieldSelection = (nextProposal: TagProposal, track: Track) => {
    const map: Record<string, boolean> = {};
    for (const f of REVIEW_FIELDS) {
      const currentVal = String(track[f.key] ?? '');
      const suggestedVal = String(nextProposal.suggested[f.key] ?? '');
      map[f.key] = currentVal !== suggestedVal && suggestedVal !== '' && suggestedVal !== '0';
    }
    if (nextProposal.suggested.coverArtUrl) {
      map.coverArtUrl = true;
    }
    if (nextProposal.suggested.featuredArtists.length > 0) {
      map.featuredArtists = true;
    }
    setSelectedFields(map);
  };

  const handleHybridFix = async () => {
    if (!selectedTrack) return;
    setIsScanning(true);
    setScanError(null);
    setAppliedBanner(null);

    try {
      const libraryContext = tracks
        .filter((t) => t.id !== selectedTrack.id)
        .slice(0, 10)
        .map((t) => ({
          title: t.title,
          artist: t.artist,
          durationSeconds: t.durationSeconds,
          versionType: t.versionType,
          isrc: t.isrc,
        }));

      const res = await fetch('/api/tagging/identify', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          filename: selectedTrack.filename,
          embeddedTitle: selectedTrack.rawEmbedded.title,
          embeddedArtist: selectedTrack.rawEmbedded.artist,
          embeddedAlbum: selectedTrack.rawEmbedded.album,
          embeddedGenre: selectedTrack.rawEmbedded.genre,
          embeddedYear: selectedTrack.rawEmbedded.year,
          embeddedTrackNumber: selectedTrack.rawEmbedded.trackNumber,
          durationSeconds: selectedTrack.durationSeconds,
          isrc: selectedTrack.isrc,
          audioFeatures: {
            bpm: selectedTrack.audioFeatures.bpm,
            energy: selectedTrack.audioFeatures.energy,
            valence: selectedTrack.audioFeatures.valence,
            loudnessDb: selectedTrack.audioFeatures.loudnessDb,
            mood: selectedTrack.audioFeatures.mood,
          },
          libraryContext,
        }),
      });

      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Could not identify tags right now.');
      }

      const nextProposal: TagProposal = {
        trackId: selectedTrack.id,
        source: 'hybrid',
        musicBrainzStatus: data.musicBrainzStatus,
        musicBrainzQuery: data.musicBrainzQuery || '',
        suggested: {
          ...data.result.suggested,
          year: data.result.suggested.year ? Number(data.result.suggested.year) : null,
          trackNumber: data.result.suggested.trackNumber ? Number(data.result.suggested.trackNumber) : null,
        },
        provenance: data.result.provenance,
        confidence: data.result.confidence,
        reasoning: Array.isArray(data.result.reasoning) ? data.result.reasoning : [],
        duplicateWarning: data.result.duplicateWarning || '',
        alternateMatches: Array.isArray(data.alternateMatches) ? data.alternateMatches : [],
      };

      setProposal(nextProposal);
      initFieldSelection(nextProposal, selectedTrack);
    } catch (err) {
      setScanError(err instanceof Error ? err.message : 'Unable to reach tagging backend.');
    } finally {
      setIsScanning(false);
    }
  };

  const handleOfflineFix = () => {
    if (!selectedTrack) return;
    setScanError(null);
    setAppliedBanner(null);
    const localProposal = runLocalOfflineTagParser(selectedTrack, tracks);
    setProposal(localProposal);
    initFieldSelection(localProposal, selectedTrack);
  };

  const handleApplyCandidate = (candidate: TagProposal['alternateMatches'][number]) => {
    if (!proposal || !selectedTrack) return;
    const next: TagProposal = {
      ...proposal,
      suggested: {
        ...proposal.suggested,
        title: candidate.title || proposal.suggested.title,
        artist: candidate.artist || proposal.suggested.artist,
        album: candidate.album || proposal.suggested.album,
        year: candidate.year ?? proposal.suggested.year,
        coverArtUrl: candidate.coverArtUrl || proposal.suggested.coverArtUrl,
      },
      provenance: {
        ...proposal.provenance,
        title: 'verified',
        artist: 'verified',
        album: candidate.album ? 'verified' : proposal.provenance.album,
        year: candidate.year ? 'verified' : proposal.provenance.year,
      },
    };
    setProposal(next);
    initFieldSelection(next, selectedTrack);
  };

  const handleCommitChanges = () => {
    if (!proposal || !selectedTrack) return;
    const fields = Object.entries(selectedFields)
      .filter(([, checked]) => checked)
      .map(([key]) => key);
    if (fields.length === 0) return;

    onApplyTags(selectedTrack.id, proposal, fields);
    setAppliedBanner(`Applied ${fields.length} non-destructive tag updates to "${proposal.suggested.title}". You can revert anytime below.`);
    setProposal(null);
  };

  const getFieldLabel = (key: ReviewFieldKey, track: Track) => {
    const val = track[key];
    return val === null || val === undefined || val === '' ? '—' : String(val);
  };

  const getSuggestedLabel = (key: ReviewFieldKey, prop: TagProposal) => {
    const val = prop.suggested[key];
    return val === null || val === undefined || val === '' || val === 0 ? '—' : String(val);
  };

  return (
    <div className="space-y-8">
      <div className="space-y-2 max-w-2xl">
        <h1 className="text-3xl font-semibold tracking-tight text-white">Intelligent Tag Studio</h1>
        <p className="text-sm text-zinc-400 leading-relaxed">
          Restore corrupted or poorly saved audio files by combining filename parsing, embedded metadata, MusicBrainz matching, and acoustic signals. Every change distinguishes verified from inferred data and remains reversible.
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left column: Track picker queue */}
        <div className="lg:col-span-4 space-y-6">
          <div className="border border-white/[0.08] rounded-lg bg-[#111318]">
            <div className="px-4 py-3 border-b border-white/[0.08] flex items-center justify-between">
              <h2 className="text-sm font-medium text-white">Library Queue</h2>
              <span className="text-xs text-zinc-400 font-mono tabular-nums">
                {tracks.filter((t) => t.tagStatus === 'needs_fix').length} pending
              </span>
            </div>
            <div className="divide-y divide-white/[0.06] max-h-[460px] overflow-y-auto">
              {tracks.map((track) => {
                const active = selectedTrack?.id === track.id;
                return (
                  <button
                    key={track.id}
                    type="button"
                    onClick={() => onSelectTrack(track.id)}
                    className={`w-full text-left px-4 py-3 flex items-center gap-3 transition-colors cursor-pointer ${
                      active ? 'bg-[#E8A33D]/[0.08]' : 'hover:bg-white/[0.03]'
                    }`}
                  >
                    <CoverImage src={track.coverArt} alt={track.title} className="w-9 h-9 rounded-md" />
                    <div className="min-w-0 flex-1">
                      <div className={`text-sm font-medium truncate ${active ? 'text-[#F5D29A]' : 'text-zinc-200'}`}>
                        {track.title}
                      </div>
                      <div className="text-xs text-zinc-500 font-mono truncate">{track.filename}</div>
                    </div>
                    <span
                      className={`text-[11px] font-medium shrink-0 ${
                        track.tagStatus === 'needs_fix'
                          ? 'text-[#E8A33D]'
                          : track.tagStatus === 'fixed'
                            ? 'text-emerald-400'
                            : 'text-zinc-500'
                      }`}
                    >
                      {track.tagStatus === 'needs_fix' ? 'Needs Fix' : track.tagStatus === 'fixed' ? 'Fixed' : 'Clean'}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Duplicate & Version Detection */}
          <div className="border border-white/[0.08] rounded-lg bg-[#111318]">
            <div className="px-4 py-3 border-b border-white/[0.08] flex items-center justify-between">
              <h2 className="text-sm font-medium text-white">Identity & Version Matches</h2>
              <span className="text-xs text-zinc-400 font-mono tabular-nums">{duplicates.length}</span>
            </div>
            <div className="p-4 space-y-4">
              {duplicates.length === 0 ? (
                <p className="text-xs text-zinc-500">No duplicate recordings or alternate versions detected.</p>
              ) : (
                duplicates.map((group) => (
                  <div key={group.key} className="space-y-1.5 pb-3 border-b border-white/[0.06] last:border-b-0 last:pb-0">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-medium text-zinc-200 truncate">{group.key}</span>
                      <span className="text-[11px] text-zinc-400 shrink-0">
                        {group.kind === 'exact_duplicate' ? 'Duplicate' : 'Alternate Version'}
                      </span>
                    </div>
                    <p className="text-xs text-zinc-500">{group.reason}</p>
                    <div className="pt-1 space-y-1">
                      {group.trackIds.map((id) => {
                        const tr = tracks.find((t) => t.id === id);
                        if (!tr) return null;
                        return (
                          <button
                            key={id}
                            type="button"
                            onClick={() => onSelectTrack(id)}
                            className="block w-full text-left text-xs font-mono text-zinc-400 hover:text-[#F5D29A] truncate cursor-pointer"
                          >
                            {tr.filename} · {tr.fileFormat} {tr.bitrateKbps}k
                          </button>
                        );
                      })}
                    </div>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>

        {/* Right column: Active inspection & diff table */}
        <div className="lg:col-span-8 space-y-6">
          {selectedTrack && (
            <div className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-6">
              {/* File header */}
              <div className="flex flex-col sm:flex-row sm:items-start gap-5">
                <CoverImage
                  src={proposal?.suggested.coverArtUrl || selectedTrack.coverArt}
                  alt={selectedTrack.title}
                  className="w-20 h-20 rounded-lg"
                />
                <div className="min-w-0 flex-1 space-y-1.5">
                  <div className="text-xs text-zinc-400 font-mono truncate">{selectedTrack.filename}</div>
                  <h2 className="text-xl font-semibold text-white truncate">{selectedTrack.title}</h2>
                  <div className="text-sm text-zinc-400 flex flex-wrap items-center gap-x-2 gap-y-1">
                    <span>{selectedTrack.artist || 'Unknown Artist'}</span>
                    <span aria-hidden="true">·</span>
                    <span className="font-mono tabular-nums">{selectedTrack.fileFormat}</span>
                    <span aria-hidden="true">·</span>
                    <span className="font-mono tabular-nums">{selectedTrack.bitrateKbps} kbps</span>
                    <span aria-hidden="true">·</span>
                    <span className="font-mono tabular-nums">{selectedTrack.audioFeatures.bpm} BPM</span>
                    <span aria-hidden="true">·</span>
                    <span>{selectedTrack.audioFeatures.mood}</span>
                  </div>
                </div>
              </div>

              {/* Action Controls */}
              <div className="flex flex-wrap items-center gap-3 pt-1">
                <button
                  type="button"
                  onClick={handleHybridFix}
                  disabled={isScanning}
                  className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium bg-[#E8A33D] text-[#0B0C0F] rounded-lg hover:bg-[#F1B457] transition-colors cursor-pointer disabled:opacity-60"
                >
                  <Wand2 className="w-4 h-4" />
                  {isScanning ? 'Identifying Track...' : 'Fix File (Hybrid AI + MusicBrainz)'}
                </button>

                <button
                  type="button"
                  onClick={handleOfflineFix}
                  disabled={isScanning}
                  className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium bg-white/[0.05] text-zinc-200 border border-white/[0.1] rounded-lg hover:bg-white/[0.1] transition-colors cursor-pointer disabled:opacity-60"
                >
                  <WifiOff className="w-4 h-4" />
                  Run Offline Parser
                </button>
              </div>

              {scanError && (
                <div className="border border-red-500/30 bg-red-500/10 rounded-lg px-4 py-3 text-sm text-red-200 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                  <span>{scanError}</span>
                  <button
                    type="button"
                    onClick={handleOfflineFix}
                    className="text-xs font-medium underline underline-offset-2 text-red-100 hover:text-white shrink-0 cursor-pointer"
                  >
                    Use offline parser
                  </button>
                </div>
              )}

              {appliedBanner && (
                <div className="border border-emerald-500/30 bg-emerald-500/10 rounded-lg px-4 py-3 text-sm text-emerald-200 flex items-center gap-2">
                  <Check className="w-4 h-4 shrink-0" />
                  <span>{appliedBanner}</span>
                </div>
              )}

              {/* Loading skeleton */}
              {isScanning && (
                <div className="space-y-3 py-4 border-t border-white/[0.08]" aria-live="polite">
                  <div className="text-xs text-zinc-400">
                    Querying MusicBrainz recording index, checking cover art, and scoring candidate matches...
                  </div>
                  <div className="space-y-2 animate-pulse">
                    <div className="h-9 bg-white/[0.05] rounded-md" />
                    <div className="h-9 bg-white/[0.05] rounded-md" />
                    <div className="h-9 bg-white/[0.05] rounded-md" />
                  </div>
                </div>
              )}

              {/* Proposal Review Table */}
              {proposal && !isScanning && (
                <div className="space-y-6 pt-5 border-t border-white/[0.08]">
                  {/* Confidence & Provenance Summary */}
                  <div className="grid grid-cols-2 sm:grid-cols-5 gap-4">
                    <div>
                      <div className="text-xs text-zinc-400">Overall Match</div>
                      <div className="mt-1 text-xl font-semibold text-[#E8A33D] font-mono tabular-nums">
                        {proposal.confidence.overall}%
                      </div>
                    </div>
                    <div>
                      <div className="text-xs text-zinc-400">Filename</div>
                      <div className="mt-1 text-base font-medium text-zinc-200 font-mono tabular-nums">
                        {proposal.confidence.filenameSignal}%
                      </div>
                    </div>
                    <div>
                      <div className="text-xs text-zinc-400">Metadata</div>
                      <div className="mt-1 text-base font-medium text-zinc-200 font-mono tabular-nums">
                        {proposal.confidence.metadataSignal}%
                      </div>
                    </div>
                    <div>
                      <div className="text-xs text-zinc-400">MusicBrainz</div>
                      <div className="mt-1 text-base font-medium text-zinc-200 font-mono tabular-nums">
                        {proposal.confidence.databaseSignal}%
                      </div>
                    </div>
                    <div>
                      <div className="text-xs text-zinc-400">Acoustics</div>
                      <div className="mt-1 text-base font-medium text-zinc-200 font-mono tabular-nums">
                        {proposal.confidence.acousticSignal}%
                      </div>
                    </div>
                  </div>

                  {/* Metadata source line */}
                  <div className="flex flex-wrap items-center gap-2 text-xs text-zinc-400">
                    <span>Engine: {proposal.source === 'hybrid' ? 'Hybrid AI + MusicBrainz' : 'Local Offline Parser'}</span>
                    <span aria-hidden="true">·</span>
                    <span>
                      Database:{' '}
                      {proposal.musicBrainzStatus === 'matched'
                        ? 'Matched release'
                        : proposal.musicBrainzStatus === 'skipped'
                          ? 'Skipped (offline)'
                          : 'No direct match'}
                    </span>
                    {proposal.suggested.featuredArtists.length > 0 && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span>Featured: {proposal.suggested.featuredArtists.join(', ')}</span>
                      </>
                    )}
                  </div>

                  {proposal.duplicateWarning && (
                    <div className="border border-amber-500/30 bg-amber-500/10 rounded-lg px-4 py-2.5 text-xs text-amber-200">
                      {proposal.duplicateWarning}
                    </div>
                  )}

                  {/* Diff Table */}
                  <div className="overflow-x-auto border border-white/[0.08] rounded-lg">
                    <table className="w-full text-left border-collapse text-sm">
                      <thead>
                        <tr className="border-b border-white/[0.08] text-xs font-medium text-zinc-400 bg-white/[0.02]">
                          <th className="py-2.5 pl-4 pr-2 w-10">Use</th>
                          <th className="py-2.5 px-3 w-36">Field</th>
                          <th className="py-2.5 px-3">Current</th>
                          <th className="py-2.5 px-2 w-6"></th>
                          <th className="py-2.5 px-3">Proposed Tag</th>
                          <th className="py-2.5 pl-3 pr-4 text-right w-28">Basis</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-white/[0.06]">
                        {REVIEW_FIELDS.map((field) => {
                          const prov = proposal.provenance[field.key];
                          const currentVal = getFieldLabel(field.key, selectedTrack);
                          const proposedVal = getSuggestedLabel(field.key, proposal);
                          const changed = currentVal !== proposedVal;

                          return (
                            <tr key={field.key} className={changed ? 'bg-[#E8A33D]/[0.03]' : ''}>
                              <td className="py-2.5 pl-4 pr-2">
                                <input
                                  type="checkbox"
                                  checked={Boolean(selectedFields[field.key])}
                                  onChange={(e) =>
                                    setSelectedFields((prev) => ({ ...prev, [field.key]: e.target.checked }))
                                  }
                                  className="accent-[#E8A33D] w-4 h-4 cursor-pointer"
                                  aria-label={`Apply ${field.label}`}
                                />
                              </td>
                              <td className="py-2.5 px-3 text-zinc-400 text-xs font-medium">{field.label}</td>
                              <td className="py-2.5 px-3 text-zinc-500 truncate max-w-[160px]">{currentVal}</td>
                              <td className="py-2.5 px-2 text-zinc-600">
                                <ArrowRight className="w-3.5 h-3.5" />
                              </td>
                              <td className={`py-2.5 px-3 font-medium truncate max-w-[190px] ${changed ? 'text-white' : 'text-zinc-400'}`}>
                                {proposedVal}
                              </td>
                              <td className="py-2.5 pl-3 pr-4 text-right text-xs">
                                <span
                                  className={
                                    prov === 'verified'
                                      ? 'text-emerald-400'
                                      : prov === 'inferred'
                                        ? 'text-[#E8A33D]'
                                        : 'text-zinc-500'
                                  }
                                >
                                  {prov === 'verified' ? 'Verified' : prov === 'inferred' ? 'Inferred' : 'Unchanged'}
                                </span>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>

                  {/* Reasoning List */}
                  <div className="space-y-2">
                    <h3 className="text-xs font-medium text-zinc-400">Why these changes were proposed</h3>
                    <ul className="space-y-1.5 text-sm text-zinc-300">
                      {proposal.reasoning.map((line, i) => (
                        <li key={i} className="leading-relaxed">
                          <span className="text-zinc-500 mr-2 font-mono">{i + 1}.</span>
                          {line}
                        </li>
                      ))}
                    </ul>
                  </div>

                  {/* Alternate MusicBrainz Matches */}
                  {proposal.alternateMatches.length > 0 && (
                    <div className="space-y-2.5 pt-2 border-t border-white/[0.06]">
                      <div className="flex items-center gap-1.5 text-xs font-medium text-zinc-400">
                        <Search className="w-3.5 h-3.5" />
                        <span>MusicBrainz Release Candidates</span>
                      </div>
                      <div className="divide-y divide-white/[0.06] border border-white/[0.08] rounded-lg">
                        {proposal.alternateMatches.map((cand) => (
                          <div key={cand.mbid} className="px-3 py-2.5 flex items-center justify-between gap-3 text-xs">
                            <div className="min-w-0">
                              <div className="text-zinc-200 font-medium truncate">
                                {cand.title} — {cand.artist}
                              </div>
                              <div className="text-zinc-500 truncate">
                                {cand.album || 'Single'} · {cand.year || 'Year unknown'} · Score{' '}
                                <span className="font-mono tabular-nums">{cand.score}</span>
                              </div>
                            </div>
                            <button
                              type="button"
                              onClick={() => handleApplyCandidate(cand)}
                              className="px-2.5 py-1 text-xs font-medium text-zinc-200 bg-white/[0.06] rounded hover:bg-white/[0.12] shrink-0 cursor-pointer"
                            >
                              Use Match
                            </button>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}

                  {/* Apply / Discard Footer */}
                  <div className="flex flex-wrap items-center justify-end gap-3 pt-2">
                    <button
                      type="button"
                      onClick={() => setProposal(null)}
                      className="px-4 py-2 text-sm font-medium text-zinc-300 hover:text-white transition-colors cursor-pointer"
                    >
                      Discard
                    </button>
                    <button
                      type="button"
                      onClick={handleCommitChanges}
                      className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium bg-[#E8A33D] text-[#0B0C0F] rounded-lg hover:bg-[#F1B457] transition-colors cursor-pointer"
                    >
                      <Check className="w-4 h-4" />
                      Apply Selected Tags
                    </button>
                  </div>
                </div>
              )}

              {/* Empty state before clicking Fix */}
              {!proposal && !isScanning && (
                <div className="pt-5 border-t border-white/[0.08] grid grid-cols-1 sm:grid-cols-2 gap-6 text-sm">
                  <div>
                    <h3 className="text-xs font-medium text-zinc-400 mb-2">Current Embedded Metadata</h3>
                    <dl className="space-y-1.5 text-xs">
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Title</dt>
                        <dd className="text-zinc-300 truncate">{selectedTrack.rawEmbedded.title || '—'}</dd>
                      </div>
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Artist</dt>
                        <dd className="text-zinc-300 truncate">{selectedTrack.rawEmbedded.artist || '—'}</dd>
                      </div>
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Album</dt>
                        <dd className="text-zinc-300 truncate">{selectedTrack.rawEmbedded.album || '—'}</dd>
                      </div>
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Year / Track #</dt>
                        <dd className="text-zinc-300 font-mono tabular-nums">
                          {selectedTrack.rawEmbedded.year ?? '—'} / {selectedTrack.rawEmbedded.trackNumber ?? '—'}
                        </dd>
                      </div>
                    </dl>
                  </div>
                  <div>
                    <h3 className="text-xs font-medium text-zinc-400 mb-2">Cached Acoustic Features</h3>
                    <dl className="space-y-1.5 text-xs">
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Tempo / Key</dt>
                        <dd className="text-zinc-300 font-mono tabular-nums">
                          {selectedTrack.audioFeatures.bpm} BPM · {selectedTrack.audioFeatures.keyEstimate}
                        </dd>
                      </div>
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Energy / Danceability</dt>
                        <dd className="text-zinc-300 font-mono tabular-nums">
                          {Math.round(selectedTrack.audioFeatures.energy * 100)}% /{' '}
                          {Math.round(selectedTrack.audioFeatures.danceability * 100)}%
                        </dd>
                      </div>
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Valence / Loudness</dt>
                        <dd className="text-zinc-300 font-mono tabular-nums">
                          {Math.round(selectedTrack.audioFeatures.valence * 100)}% /{' '}
                          {selectedTrack.audioFeatures.loudnessDb} dB
                        </dd>
                      </div>
                      <div className="flex justify-between gap-4">
                        <dt className="text-zinc-500">Estimated Mood</dt>
                        <dd className="text-zinc-300 truncate">{selectedTrack.audioFeatures.mood}</dd>
                      </div>
                    </dl>
                  </div>
                </div>
              )}
            </div>
          )}

          {/* Reversible Tag History / Undo Log */}
          <div className="border border-white/[0.08] rounded-lg bg-[#111318]">
            <div className="px-5 py-3.5 border-b border-white/[0.08] flex items-center justify-between">
              <h2 className="text-sm font-medium text-white">Reversible Edit History</h2>
              <span className="text-xs text-zinc-400 font-mono tabular-nums">{tagHistory.length} records</span>
            </div>
            <div className="divide-y divide-white/[0.06]">
              {tagHistory.length === 0 ? (
                <div className="px-5 py-8 text-xs text-zinc-500 text-center">
                  Applied tag corrections are snapshotted here so you can undo any change safely.
                </div>
              ) : (
                tagHistory.slice(0, 6).map((entry) => (
                  <div key={entry.id} className="px-5 py-3.5 flex items-center justify-between gap-4 text-xs">
                    <div className="min-w-0 space-y-0.5">
                      <div className="text-zinc-200 font-medium truncate">{entry.summary}</div>
                      <div className="text-zinc-500 flex items-center gap-2">
                        <span>{new Date(entry.timestamp).toLocaleString()}</span>
                        <span aria-hidden="true">·</span>
                        <span>{entry.appliedFields.join(', ')}</span>
                        {entry.reverted && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span className="text-zinc-400">Reverted</span>
                          </>
                        )}
                      </div>
                    </div>
                    {!entry.reverted && (
                      <button
                        type="button"
                        onClick={() => onUndoHistory(entry.id)}
                        className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-xs font-medium text-zinc-200 bg-white/[0.06] rounded-md hover:bg-white/[0.12] shrink-0 cursor-pointer"
                      >
                        <RotateCcw className="w-3.5 h-3.5" />
                        Undo
                      </button>
                    )}
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
