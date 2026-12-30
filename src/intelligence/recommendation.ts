import type { DuplicateGroup, TasteProfileSummary, Track } from '../types/music';

function normalizeToken(value: string): string {
  return value
    .toLowerCase()
    .replace(/\([^)]*\)|\[[^\]]*\]/g, ' ')
    .replace(/\b(live|remix|demo|acoustic|instrumental|edit|radio|bootleg|version|remaster(ed)?)\b/g, ' ')
    .replace(/[^a-z0-9]+/g, ' ')
    .trim();
}

export function computeTasteProfile(tracks: Track[]): TasteProfileSummary {
  if (tracks.length === 0) {
    return {
      totalPlays: 0,
      totalSkips: 0,
      favoriteCount: 0,
      preferredBpmRange: [88, 128],
      averageEnergy: 0.5,
      averageValence: 0.5,
      topArtists: [],
      topGenres: [],
      topMoods: [],
      skipTriggers: [],
    };
  }

  let totalPlays = 0;
  let totalSkips = 0;
  let favoriteCount = 0;
  let weightSum = 0;
  let energySum = 0;
  let valenceSum = 0;
  const weightedBpms: number[] = [];

  const artistMap = new Map<string, { plays: number; skips: number; favs: number }>();
  const genreMap = new Map<string, number>();
  const moodMap = new Map<string, number>();

  for (const track of tracks) {
    totalPlays += track.playCount;
    totalSkips += track.skipCount;
    if (track.favorite) favoriteCount++;

    const affinity = Math.max(0.2, track.playCount * 1.1 + (track.favorite ? 4 : 0) - track.skipCount * 0.9);
    weightSum += affinity;
    energySum += track.audioFeatures.energy * affinity;
    valenceSum += track.audioFeatures.valence * affinity;

    const repeatCount = Math.min(8, Math.max(1, Math.round(affinity)));
    for (let i = 0; i < repeatCount; i++) {
      weightedBpms.push(track.audioFeatures.bpm);
    }

    const artistKey = track.artist || 'Unknown Artist';
    const currArtist = artistMap.get(artistKey) || { plays: 0, skips: 0, favs: 0 };
    currArtist.plays += track.playCount;
    currArtist.skips += track.skipCount;
    if (track.favorite) currArtist.favs += 1;
    artistMap.set(artistKey, currArtist);

    const genreKey = track.genre || 'Unclassified';
    genreMap.set(genreKey, (genreMap.get(genreKey) || 0) + 1);

    const moodPrimary = (track.audioFeatures.mood || 'Balanced').split('/')[0].trim();
    moodMap.set(moodPrimary, (moodMap.get(moodPrimary) || 0) + affinity);
  }

  weightedBpms.sort((a, b) => a - b);
  const lowIdx = Math.floor(weightedBpms.length * 0.25);
  const highIdx = Math.min(weightedBpms.length - 1, Math.floor(weightedBpms.length * 0.78));

  const topArtists = Array.from(artistMap.entries())
    .map(([name, stats]) => ({
      name,
      plays: stats.plays,
      skips: stats.skips,
      score: Math.max(0, Math.round(stats.plays * 1.4 + stats.favs * 6 - stats.skips * 1.1)),
    }))
    .sort((a, b) => b.score - a.score)
    .slice(0, 6);

  const topGenres = Array.from(genreMap.entries())
    .map(([name, count]) => ({
      name,
      trackCount: count,
      share: Math.round((count / tracks.length) * 100),
    }))
    .sort((a, b) => b.trackCount - a.trackCount)
    .slice(0, 6);

  const totalMoodWeight = Array.from(moodMap.values()).reduce((a, b) => a + b, 0) || 1;
  const topMoods = Array.from(moodMap.entries())
    .map(([name, w]) => ({
      name,
      weight: Math.round((w / totalMoodWeight) * 100),
    }))
    .sort((a, b) => b.weight - a.weight)
    .slice(0, 5);

  const skippedTracks = tracks.filter((t) => t.skipCount >= 2).sort((a, b) => b.skipCount - a.skipCount);
  const skipTriggers = skippedTracks.slice(0, 4).map((t) => ({
    label: `${t.title} — ${t.artist}`,
    reason:
      t.audioFeatures.energy > 0.8
        ? 'High loudness/intensity mismatch with typical session.'
        : t.tagStatus === 'needs_fix'
          ? 'Unverified tags or alternate bootleg quality.'
          : 'Repeatedly skipped before completion.',
    skipCount: t.skipCount,
  }));

  return {
    totalPlays,
    totalSkips,
    favoriteCount,
    preferredBpmRange: [weightedBpms[lowIdx] || 88, weightedBpms[highIdx] || 128],
    averageEnergy: Number((energySum / Math.max(0.01, weightSum)).toFixed(2)),
    averageValence: Number((valenceSum / Math.max(0.01, weightSum)).toFixed(2)),
    topArtists,
    topGenres,
    topMoods,
    skipTriggers,
  };
}

export function detectDuplicatesAndVersions(tracks: Track[]): DuplicateGroup[] {
  const byBaseKey = new Map<string, Track[]>();
  const byIsrc = new Map<string, Track[]>();

  for (const track of tracks) {
    if (track.isrc) {
      const key = track.isrc.trim().toUpperCase();
      byIsrc.set(key, [...(byIsrc.get(key) || []), track]);
    }
    const baseTitle = normalizeToken(track.title);
    if (baseTitle.length >= 4) {
      const groupKey = baseTitle;
      byBaseKey.set(groupKey, [...(byBaseKey.get(groupKey) || []), track]);
    }
  }

  const groups: DuplicateGroup[] = [];
  const seenSignatures = new Set<string>();

  for (const [isrc, list] of byIsrc.entries()) {
    if (list.length > 1) {
      const ids = list.map((t) => t.id).sort();
      const sig = ids.join('|');
      seenSignatures.add(sig);
      groups.push({
        key: `ISRC ${isrc}`,
        reason: 'Identical ISRC recording identifier detected across multiple files.',
        kind: 'exact_duplicate',
        trackIds: ids,
      });
    }
  }

  for (const [normTitle, list] of byBaseKey.entries()) {
    if (list.length > 1) {
      const ids = list.map((t) => t.id).sort();
      const sig = ids.join('|');
      if (seenSignatures.has(sig)) continue;
      seenSignatures.add(sig);

      const durations = list.map((t) => t.durationSeconds);
      const spread = Math.max(...durations) - Math.min(...durations);
      const hasDifferentVersion = new Set(list.map((t) => t.versionType)).size > 1;

      groups.push({
        key: normTitle.replace(/\b\w/g, (c) => c.toUpperCase()),
        reason:
          hasDifferentVersion || spread > 12
            ? `Same core composition with distinct version or duration spread (${spread}s).`
            : `Near-identical title and duration within ${spread}s.`,
        kind: hasDifferentVersion || spread > 12 ? 'alternate_version' : 'exact_duplicate',
        trackIds: ids,
      });
    }
  }

  return groups;
}

export function computeTrackSimilarity(a: Track, b: Track): number {
  const bpmScore = Math.max(0, 1 - Math.abs(a.audioFeatures.bpm - b.audioFeatures.bpm) / 60);
  const energyScore = 1 - Math.abs(a.audioFeatures.energy - b.audioFeatures.energy);
  const valenceScore = 1 - Math.abs(a.audioFeatures.valence - b.audioFeatures.valence);
  const genreBonus = a.genre.toLowerCase() === b.genre.toLowerCase() ? 0.16 : 0;
  return Math.min(1, Number((bpmScore * 0.35 + energyScore * 0.3 + valenceScore * 0.25 + genreBonus).toFixed(2)));
}
