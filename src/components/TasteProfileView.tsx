import { Download, RotateCcw } from 'lucide-react';
import type { TasteProfileSummary, Track } from '../types/music';

interface TasteProfileViewProps {
  profile: TasteProfileSummary;
  tracks: Track[];
  onResetHabits: () => void;
}

export function TasteProfileView({ profile, tracks, onResetHabits }: TasteProfileViewProps) {
  const handleExportProfile = () => {
    const payload = {
      exportedAt: new Date().toISOString(),
      privacy: 'Generated and stored exclusively on this device.',
      profile,
      trackCount: tracks.length,
    };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'neo-taste-profile.json';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-8">
      <div className="flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
        <div className="space-y-2 max-w-2xl">
          <h1 className="text-3xl font-semibold tracking-tight text-white">Local Taste Profile</h1>
          <p className="text-sm text-zinc-400 leading-relaxed">
            Built privately from your local play counts, skip signals, and favorites. No listening history is stored in the cloud — this profile feeds the AI playlist sequencer and weekly refresh cycle.
          </p>
        </div>

        <div className="flex items-center gap-3 shrink-0">
          <button
            type="button"
            onClick={handleExportProfile}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-zinc-200 bg-white/[0.05] border border-white/[0.1] rounded-lg hover:bg-white/[0.1] cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" />
            Export JSON
          </button>
          <button
            type="button"
            onClick={onResetHabits}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-zinc-400 hover:text-white transition-colors cursor-pointer"
          >
            <RotateCcw className="w-3.5 h-3.5" />
            Reset Habits
          </button>
        </div>
      </div>

      {/* Top Stats Strip */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-6 py-5 border-y border-white/[0.08]">
        <div>
          <div className="text-xs text-zinc-400">Recorded Plays</div>
          <div className="mt-1 text-2xl font-semibold text-white font-mono tabular-nums">{profile.totalPlays}</div>
        </div>
        <div>
          <div className="text-xs text-zinc-400">Skipped Tracks</div>
          <div className="mt-1 text-2xl font-semibold text-white font-mono tabular-nums">{profile.totalSkips}</div>
        </div>
        <div>
          <div className="text-xs text-zinc-400">Preferred Tempo</div>
          <div className="mt-1 text-2xl font-semibold text-[#E8A33D] font-mono tabular-nums">
            {profile.preferredBpmRange[0]}–{profile.preferredBpmRange[1]}
          </div>
        </div>
        <div>
          <div className="text-xs text-zinc-400">Energy / Valence</div>
          <div className="mt-1 text-2xl font-semibold text-white font-mono tabular-nums">
            {Math.round(profile.averageEnergy * 100)}% / {Math.round(profile.averageValence * 100)}%
          </div>
        </div>
      </div>

      {/* Distributions */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-8">
        {/* Top Artists */}
        <section className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-4">
          <h2 className="text-base font-medium text-white">Highest-Affinity Artists</h2>
          <div className="space-y-3.5">
            {profile.topArtists.map((artist) => {
              const maxScore = Math.max(1, profile.topArtists[0]?.score || 1);
              const pct = Math.max(8, Math.round((artist.score / maxScore) * 100));
              return (
                <div key={artist.name} className="space-y-1.5">
                  <div className="flex items-center justify-between text-sm">
                    <span className="text-zinc-100 truncate">{artist.name}</span>
                    <span className="text-xs text-zinc-400 font-mono tabular-nums">
                      {artist.plays} plays · {artist.skips} skips
                    </span>
                  </div>
                  <div className="h-1.5 bg-white/[0.06] rounded-full overflow-hidden">
                    <div className="h-full bg-[#E8A33D] rounded-full" style={{ width: `${pct}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </section>

        {/* Genre Balance */}
        <section className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-4">
          <h2 className="text-base font-medium text-white">Library Genre Composition</h2>
          <div className="space-y-3.5">
            {profile.topGenres.map((genre) => (
              <div key={genre.name} className="space-y-1.5">
                <div className="flex items-center justify-between text-sm">
                  <span className="text-zinc-100">{genre.name}</span>
                  <span className="text-xs text-zinc-400 font-mono tabular-nums">
                    {genre.trackCount} tracks · {genre.share}%
                  </span>
                </div>
                <div className="h-1.5 bg-white/[0.06] rounded-full overflow-hidden">
                  <div className="h-full bg-zinc-300 rounded-full" style={{ width: `${Math.max(6, genre.share)}%` }} />
                </div>
              </div>
            ))}
          </div>
        </section>

        {/* Mood Affinity */}
        <section className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-4">
          <h2 className="text-base font-medium text-white">Mood Affinity Weights</h2>
          <div className="divide-y divide-white/[0.06]">
            {profile.topMoods.map((mood) => (
              <div key={mood.name} className="py-2.5 flex items-center justify-between text-sm">
                <span className="text-zinc-200">{mood.name}</span>
                <span className="font-mono tabular-nums text-[#E8A33D]">{mood.weight}%</span>
              </div>
            ))}
          </div>
        </section>

        {/* Skip Signals */}
        <section className="border border-white/[0.08] rounded-lg bg-[#111318] p-6 space-y-4">
          <h2 className="text-base font-medium text-white">Observed Skip Signals</h2>
          {profile.skipTriggers.length === 0 ? (
            <p className="text-xs text-zinc-500">
              No repeated skip patterns detected yet. Skipping tracks during playback automatically refines recommendations.
            </p>
          ) : (
            <div className="divide-y divide-white/[0.06]">
              {profile.skipTriggers.map((item) => (
                <div key={item.label} className="py-2.5 space-y-1">
                  <div className="flex items-center justify-between gap-3 text-sm">
                    <span className="text-zinc-100 truncate">{item.label}</span>
                    <span className="text-xs font-mono tabular-nums text-zinc-400 shrink-0">
                      {item.skipCount} skips
                    </span>
                  </div>
                  <p className="text-xs text-zinc-500">{item.reason}</p>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
