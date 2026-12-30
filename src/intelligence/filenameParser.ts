import type { ExplicitStatus, TagProposal, Track, VersionType } from '../types/music';

const JUNK_TOKEN_REGEX =
  /\b(final|v\d+|rip|ripped|bootleg|copy|128kbps|192kbps|256kbps|320kbps|flac|wav|mp3|m4a|master|hq|audio|official|lyric|video|remaster(ed)?|radio\s*edit)\b/gi;

function toTitleCase(input: string): string {
  const minor = new Set(['a', 'an', 'the', 'and', 'but', 'for', 'or', 'in', 'on', 'at', 'to', 'of']);
  return input
    .trim()
    .split(/\s+/)
    .map((word, idx) => {
      const lower = word.toLowerCase();
      if (idx > 0 && minor.has(lower)) return lower;
      return lower.charAt(0).toUpperCase() + lower.slice(1);
    })
    .join(' ');
}

function detectVersion(raw: string): VersionType {
  if (/\bremix\b/i.test(raw)) return 'Remix';
  if (/\blive\b|\bbootleg\b/i.test(raw)) return 'Live';
  if (/\binstrumental\b/i.test(raw)) return 'Instrumental';
  if (/\bacoustic\b/i.test(raw)) return 'Acoustic';
  if (/\bcover\b/i.test(raw)) return 'Cover';
  if (/\bdemo\b/i.test(raw)) return 'Demo';
  return 'Original';
}

function detectExplicit(raw: string): ExplicitStatus {
  if (/\bexplicit\b|\(e\)|\[e\]/i.test(raw)) return 'Explicit';
  if (/\bclean\b|\bradio\s*edit\b/i.test(raw)) return 'Clean';
  return 'Unknown';
}

function extractFeatured(raw: string): { cleaned: string; featured: string[] } {
  const featMatch = raw.match(/(?:\(|\[|\s)(?:feat\.?|ft\.?|featuring)\s+([^)\]]+)/i);
  if (!featMatch) return { cleaned: raw, featured: [] };
  const featured = featMatch[1]
    .split(/,|&|\band\b/i)
    .map((s) => toTitleCase(s.replace(/[()[\]]/g, '')))
    .filter(Boolean);
  const cleaned = raw.replace(featMatch[0], ' ').replace(/\s+/g, ' ').trim();
  return { cleaned, featured };
}

/**
 * Local-first offline fallback mirroring FilenameParser.kt and ConfidenceScorer.kt.
 * Works completely without internet access or cloud API keys.
 */
export function runLocalOfflineTagParser(track: Track, allTracks: Track[]): TagProposal {
  const reasoning: string[] = [];
  const rawBase = track.filename.replace(/\.[a-z0-9]{2,5}$/i, '');
  const versionType = detectVersion(`${rawBase} ${track.rawEmbedded.title}`);
  const explicitStatus = detectExplicit(`${rawBase} ${track.rawEmbedded.title}`);

  const trackNoMatch = rawBase.match(/^(\d{1,2})[\s._-]+(.+)$/);
  const parsedTrackNumber = trackNoMatch ? Number(trackNoMatch[1]) : track.rawEmbedded.trackNumber;
  const withoutTrackNo = trackNoMatch ? trackNoMatch[2] : rawBase;

  const yearMatch = withoutTrackNo.match(/\b(19\d{2}|20[0-2]\d)\b/);
  const parsedYear = yearMatch ? Number(yearMatch[1]) : track.rawEmbedded.year;

  let cleaned = withoutTrackNo
    .replace(/[_]+/g, ' ')
    .replace(/[()[\]]/g, ' ')
    .replace(JUNK_TOKEN_REGEX, ' ')
    .replace(/\b(19\d{2}|20[0-2]\d)\b/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();

  const { cleaned: withoutFeat, featured } = extractFeatured(cleaned);
  cleaned = withoutFeat;

  let parsedArtist = track.rawEmbedded.artist;
  let parsedTitle = track.rawEmbedded.title;
  let artistWasInferred = false;
  let titleWasInferred = false;

  const isJunkArtist = !parsedArtist || /^(unknown(\s*artist)?|various|va|untitled)$/i.test(parsedArtist);
  const isJunkTitle = !parsedTitle || /^(track\s*\d+|untitled|audio\s*\d+|unknown)$/i.test(parsedTitle);

  if (cleaned.includes(' - ')) {
    const parts = cleaned.split(' - ');
    if (isJunkArtist && parts[0]?.trim()) {
      parsedArtist = toTitleCase(parts[0]);
      artistWasInferred = true;
    }
    if (isJunkTitle && parts.slice(1).join(' ').trim()) {
      parsedTitle = toTitleCase(parts.slice(1).join(' '));
      titleWasInferred = true;
    }
  } else {
    if (isJunkTitle && cleaned) {
      parsedTitle = toTitleCase(cleaned);
      titleWasInferred = true;
    }
    if (isJunkArtist) {
      parsedArtist = 'Unknown Artist';
    }
  }

  // Strip noisy tags from existing title if present
  if (!titleWasInferred) {
    const stripped = parsedTitle
      .replace(/[_]+/g, ' ')
      .replace(JUNK_TOKEN_REGEX, ' ')
      .replace(/[()[\]]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim();
    if (stripped && stripped.toLowerCase() !== parsedTitle.toLowerCase()) {
      parsedTitle = toTitleCase(stripped);
      titleWasInferred = true;
    }
  }

  const genre =
    track.rawEmbedded.genre && !/^(unknown|other|misc)$/i.test(track.rawEmbedded.genre)
      ? track.rawEmbedded.genre
      : track.audioFeatures.bpm >= 122 && track.audioFeatures.energy > 0.65
        ? 'Electronic'
        : track.audioFeatures.energy < 0.45
          ? 'Ambient'
          : 'Alternative R&B';

  const album =
    track.rawEmbedded.album && !/^(unknown|ripped|downloads|misc|singles)$/i.test(track.rawEmbedded.album)
      ? track.rawEmbedded.album
      : versionType === 'Live'
        ? `${parsedTitle} (Live Session)`
        : `${parsedTitle} - Single`;

  if (titleWasInferred) {
    reasoning.push(`Cleaned noisy filename tokens and formatting to propose title "${parsedTitle}".`);
  }
  if (artistWasInferred) {
    reasoning.push(`Extracted artist "${parsedArtist}" from the structured filename delimiter.`);
  }
  if (versionType !== 'Original') {
    reasoning.push(`Detected "${versionType}" version marker inside filename or embedded tags.`);
  }
  if (parsedTrackNumber && parsedTrackNumber !== track.rawEmbedded.trackNumber) {
    reasoning.push(`Recovered track number #${parsedTrackNumber} from leading filename digits.`);
  }
  reasoning.push(
    'Offline local parser active: external MusicBrainz and cover art lookup were skipped. Connect online for verified release matching.'
  );

  const duplicate = allTracks.find(
    (other) =>
      other.id !== track.id &&
      other.title.toLowerCase().includes(parsedTitle.toLowerCase().slice(0, 8)) &&
      parsedTitle.length >= 5
  );

  const filenameSignal = cleaned.includes(' - ') ? 82 : 62;
  const metadataSignal = isJunkArtist && isJunkTitle ? 24 : 58;
  const acousticSignal = track.audioFeatures.analyzedLocally ? 80 : 65;
  const overall = Math.round(filenameSignal * 0.45 + metadataSignal * 0.3 + acousticSignal * 0.25);

  return {
    trackId: track.id,
    source: 'local_offline',
    musicBrainzStatus: 'skipped',
    musicBrainzQuery: '',
    suggested: {
      title: parsedTitle,
      artist: parsedArtist,
      featuredArtists: featured,
      albumArtist: parsedArtist,
      album,
      releaseType: versionType === 'Live' ? 'Album' : 'Single',
      genre,
      subgenre: track.subgenre || track.audioFeatures.mood.split('/')[0].trim(),
      year: parsedYear,
      trackNumber: parsedTrackNumber,
      versionType,
      explicitStatus,
      isrc: track.isrc,
      mood: track.audioFeatures.mood,
      coverArtUrl: '',
    },
    provenance: {
      title: titleWasInferred ? 'inferred' : 'unchanged',
      artist: artistWasInferred ? 'inferred' : 'unchanged',
      album: album !== track.rawEmbedded.album ? 'inferred' : 'unchanged',
      genre: genre !== track.rawEmbedded.genre ? 'inferred' : 'unchanged',
      year: parsedYear !== track.rawEmbedded.year ? 'inferred' : 'unchanged',
      trackNumber: parsedTrackNumber !== track.rawEmbedded.trackNumber ? 'inferred' : 'unchanged',
      versionType: versionType !== track.versionType ? 'inferred' : 'unchanged',
      explicitStatus: explicitStatus !== track.explicitStatus ? 'inferred' : 'unchanged',
    },
    confidence: {
      overall,
      filenameSignal,
      metadataSignal,
      databaseSignal: 0,
      acousticSignal,
    },
    reasoning,
    duplicateWarning: duplicate
      ? `Possible version match with "${duplicate.title}" by ${duplicate.artist} (${duplicate.versionType}).`
      : '',
    alternateMatches: [],
  };
}
