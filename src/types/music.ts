export type ReleaseType = 'Album' | 'Single' | 'EP' | 'Compilation';
export type VersionType = 'Original' | 'Remix' | 'Cover' | 'Live' | 'Instrumental' | 'Acoustic' | 'Demo';
export type ExplicitStatus = 'Explicit' | 'Clean' | 'Unknown';
export type TagProvenanceState = 'verified' | 'inferred' | 'unchanged';
export type TagStatus = 'clean' | 'needs_fix' | 'fixed';
export type ArcStrategy = 'steady' | 'ascending' | 'descending' | 'wave';

export interface AudioFeatures {
  bpm: number;
  energy: number; // 0..1
  danceability: number; // 0..1
  valence: number; // 0..1
  loudnessDb: number; // e.g. -14 to -4 dB
  spectralBrightness: number; // 0..1 (spectral centroid proxy)
  rhythmDensity: number; // 0..1
  mood: string;
  keyEstimate: string;
  waveform: number[]; // normalized 0..1 bars
  analyzedLocally: boolean;
}

export interface Track {
  id: string;
  filename: string;
  fileFormat: string;
  bitrateKbps: number;
  durationSeconds: number;
  isrc: string;
  // Current active tags
  title: string;
  artist: string;
  featuredArtists: string[];
  albumArtist: string;
  album: string;
  releaseType: ReleaseType;
  genre: string;
  subgenre: string;
  year: number | null;
  trackNumber: number | null;
  versionType: VersionType;
  explicitStatus: ExplicitStatus;
  coverArt: string;
  // Embedded tags captured before edits
  rawEmbedded: {
    title: string;
    artist: string;
    album: string;
    genre: string;
    year: number | null;
    trackNumber: number | null;
  };
  tagStatus: TagStatus;
  lastTagConfidence: number | null;
  audioFeatures: AudioFeatures;
  // Local behaviour signals
  playCount: number;
  skipCount: number;
  favorite: boolean;
  lastPlayedAt: string | null;
  addedAt: string;
  // Optional in-memory blob URL for user-uploaded real audio files
  audioUrl?: string;
}

export interface TagProposal {
  trackId: string;
  source: 'hybrid' | 'local_offline';
  musicBrainzStatus: 'matched' | 'no_match' | 'unavailable' | 'skipped';
  musicBrainzQuery: string;
  suggested: {
    title: string;
    artist: string;
    featuredArtists: string[];
    albumArtist: string;
    album: string;
    releaseType: ReleaseType;
    genre: string;
    subgenre: string;
    year: number | null;
    trackNumber: number | null;
    versionType: VersionType;
    explicitStatus: ExplicitStatus;
    isrc: string;
    mood: string;
    coverArtUrl: string;
  };
  provenance: {
    title: TagProvenanceState;
    artist: TagProvenanceState;
    album: TagProvenanceState;
    genre: TagProvenanceState;
    year: TagProvenanceState;
    trackNumber: TagProvenanceState;
    versionType: TagProvenanceState;
    explicitStatus: TagProvenanceState;
  };
  confidence: {
    overall: number;
    filenameSignal: number;
    metadataSignal: number;
    databaseSignal: number;
    acousticSignal: number;
  };
  reasoning: string[];
  duplicateWarning: string;
  alternateMatches: Array<{
    mbid: string;
    title: string;
    artist: string;
    album: string;
    year: number | null;
    durationSeconds: number | null;
    score: number;
    coverArtUrl: string | null;
  }>;
}

export interface TagHistoryEntry {
  id: string;
  trackId: string;
  timestamp: string;
  source: 'hybrid' | 'local_offline';
  summary: string;
  appliedFields: string[];
  previousSnapshot: Partial<Track>;
  reverted: boolean;
}

export interface PlaylistIntentProfile {
  moods: string[];
  genres: string[];
  bpmMin: number;
  bpmMax: number;
  energyMin: number;
  energyMax: number;
  valenceTarget: number;
  arcStrategy: ArcStrategy;
  tasteWeightNote: string;
}

export interface SequencedTrackItem {
  trackId: string;
  matchScore: number;
  transitionReason: string;
}

export interface WeeklyRefreshLog {
  timestamp: string;
  summary: string;
  addedCount: number;
  removedCount: number;
}

export interface Playlist {
  id: string;
  title: string;
  description: string;
  prompt: string;
  coverArt: string;
  intentProfile: PlaylistIntentProfile;
  tracks: SequencedTrackItem[];
  autoUpdateWeekly: boolean;
  updateDay: string; // e.g., 'Sunday'
  lastUpdatedAt: string;
  nextUpdateAt: string;
  refreshLogs: WeeklyRefreshLog[];
  createdAt: string;
}

export interface TasteProfileSummary {
  totalPlays: number;
  totalSkips: number;
  favoriteCount: number;
  preferredBpmRange: [number, number];
  averageEnergy: number;
  averageValence: number;
  topArtists: Array<{ name: string; score: number; plays: number; skips: number }>;
  topGenres: Array<{ name: string; share: number; trackCount: number }>;
  topMoods: Array<{ name: string; weight: number }>;
  skipTriggers: Array<{ label: string; reason: string; skipCount: number }>;
}

export interface DuplicateGroup {
  key: string;
  reason: string;
  kind: 'exact_duplicate' | 'alternate_version';
  trackIds: string[];
}

export type ActiveView = 'library' | 'playlists' | 'tagging' | 'taste' | 'architecture';
