// No audio, URIs, lyrics, arbitrary URLs or provider credentials belong in model input.
export class InputError extends Error {}
const fail = message => { throw new InputError(message); };
const object = v => v !== null && typeof v === 'object' && !Array.isArray(v);
export function text(v, max = 180) {
  if (v === undefined || v === null) return '';
  if (typeof v !== 'string' || v.length > max) fail('Invalid text field');
  return v.trim();
}
function number(v, min, max) {
  if (v === undefined || v === null) return null;
  if (typeof v !== 'number' || !Number.isFinite(v) || v < min || v > max) fail('Invalid numeric field');
  return v;
}
const id = v => {
  if (typeof v !== 'string' || !/^[1-9][0-9]{0,18}$/.test(v) || BigInt(v) > 9223372036854775807n) fail('Invalid local track ID');
  return v;
};
export function playlistInput(body, refresh = false) {
  if (!object(body)) fail('Expected JSON object');
  const prompt = text(refresh ? body.playlist?.prompt : body.prompt, 500);
  if (!prompt) fail('Describe a feeling or atmosphere');
  if (!Array.isArray(body.libraryTracks) || !body.libraryTracks.length || body.libraryTracks.length > 80) fail('Supply 1–80 eligible tracks');
  const ids = new Set();
  const libraryTracks = body.libraryTracks.map(t => {
    if (!object(t)) fail('Invalid track');
    const trackId = id(t.id);
    if (ids.has(trackId)) fail('Duplicate library ID');
    ids.add(trackId);
    const out = { id: trackId };
    for (const key of ['title','artist','album','genre','mood','situation']) out[key] = text(t[key], 300);
    for (const key of ['playCount','plays','completions','skips','replays']) out[key] = number(t[key], 0, 1e9);
    for (const key of ['bpm','energy','valence']) out[key] = number(t[key], 0, key === 'bpm' ? 400 : 1);
    out.favorite = t.favorite === true;
    return out;
  });
  const maxTracks = body.maxTracks === undefined ? Math.min(20, ids.size) : number(body.maxTracks, 1, 20);
  if (!Number.isInteger(maxTracks)) fail('Invalid track limit');
  let currentTrackIds = [];
  if (refresh) {
    if (!Array.isArray(body.playlist?.tracks) || body.playlist.tracks.length > 20) fail('Invalid current playlist');
    currentTrackIds = body.playlist.tracks.map(t => id(typeof t === 'string' ? t : t?.trackId));
    if (new Set(currentTrackIds).size !== currentTrackIds.length) fail('Duplicate playlist ID');
  }
  // Counts stay with submitted tracks; do not forward arbitrary tasteProfile objects.
  return { prompt, libraryTracks, maxTracks: Math.min(maxTracks, ids.size), currentTrackIds };
}
export function taggingInput(body) {
  if (!object(body)) fail('Expected JSON object');
  const out = {};
  for (const key of ['filename','embeddedTitle','embeddedArtist','embeddedAlbum','embeddedGenre','isrc']) out[key] = text(body[key], 300);
  if (!out.filename && !out.embeddedTitle && !out.embeddedArtist) fail('Supply filename or metadata');
  for (const [key, max] of [['embeddedYear',2100],['embeddedTrackNumber',999],['durationSeconds',86400]]) out[key] = number(body[key], 0, max);
  return out;
}
export function validatePlaylist(raw, input, refresh = false) {
  if (!object(raw)) fail('Invalid model output');
  const valid = new Set(input.libraryTracks.map(t => t.id));
  const seen = new Set();
  if (!Array.isArray(raw.sequencedTracks) || !raw.sequencedTracks.length || raw.sequencedTracks.length > input.maxTracks) fail('Invalid sequence length');
  const sequencedTracks = raw.sequencedTracks.map(t => {
    const trackId = id(t?.trackId);
    if (!valid.has(trackId) || seen.has(trackId)) fail('Unknown or duplicate recommendation');
    seen.add(trackId);
    const matchScore = number(t.matchScore, 0, 100);
    const transitionReason = text(t.transitionReason, 300);
    if (!Number.isInteger(matchScore) || !transitionReason) fail('Invalid recommendation');
    return { trackId, matchScore, transitionReason };
  });
  const title = text(raw.title, 100), description = text(raw.description, 1000);
  if (!title || !description) fail('Missing playlist description');
  // Descriptive inference only; never persist invented audio measurements.
  const intentProfile = { moods: [], genres: [], bpmMin: 0, bpmMax: 400, energyMin: 0, energyMax: 1, valenceTarget: 0.5, tasteWeightNote: 'Broad request constraints, not measured audio features; aggregate habits influence ranking.', arcStrategy: ['steady','ascending','descending','wave'].includes(raw.intentProfile?.arcStrategy) ? raw.intentProfile.arcStrategy : 'steady' };
  const result = { title, description, intentProfile, sequencedTracks, source: 'gemini' };
  if (refresh) {
    const old = new Set(input.currentTrackIds);
    result.addedTrackIds = [...seen].filter(v => !old.has(v));
    result.removedTrackIds = [...old].filter(v => !seen.has(v));
    result.refreshSummary = 'Proposed a refreshed sequence. Review before updating your playlist.';
  }
  return result;
}
export function validateTags(raw, input) {
  if (!object(raw?.suggested)) fail('Invalid tag proposal');
  const suggested = {}, provenance = {};
  const originals = { title: input.embeddedTitle, artist: input.embeddedArtist, album: input.embeddedAlbum, genre: input.embeddedGenre };
  for (const key of ['title','artist','album','genre','albumArtist','versionType','explicitStatus','mood','isrc']) {
    suggested[key] = text(raw.suggested[key], 300);
    // A model's own confidence is NOT external verification.
    provenance[key] = suggested[key] === originals[key] ? 'unchanged' : 'inferred';
  }
  if (!suggested.title || !suggested.artist) fail('No usable title/artist');
  for (const [key,max] of [['year',2100],['trackNumber',999]]) {
    const value = number(raw.suggested[key], 0, max);
    if (value !== null && !Number.isInteger(value)) fail('Invalid numeric tag');
    suggested[key] = value;
    provenance[key] = 'inferred';
  }
  // This service has no independent identity lookup yet. No AI-invented artwork or verified fields.
  suggested.coverArtUrl = '';
  suggested.featuredArtists = [];
  const reasoning = ['Gemini suggestion, not a verified recording identity. Review all fields before saving.'];
  return { source: 'hybrid', musicBrainzStatus: 'not_queried', alternateMatches: [], result: {
    suggested, provenance, confidence: { overall: 0 }, reasoning, duplicateWarning: ''
  }};
}
export async function generate(kind, body, invoke) {
  const tag = kind === 'tagging';
  const input = tag ? taggingInput(body) : playlistInput(body, kind === 'weekly');
  const task = tag
    ? 'Suggest cleaned tags from supplied metadata. Preserve live/remix/cover/version markers. Never mistake director, producer or uploader credits for the primary artist. Return {suggested:{title,artist,album,genre,albumArtist,versionType,explicitStatus,mood,isrc,year,trackNumber}}. Unknown strings must be empty; unknown numbers null. Do not invent identity facts.'
    : 'Sequence ONLY supplied local IDs for the requested feeling and listening habits. Reward favourites modestly, penalize skips, space artists, respect known BPM/energy and requested arc. Unknown features stay unknown; reasons must not claim unheard audio analysis. Return {title,description,intentProfile:{arcStrategy},sequencedTracks:[{trackId,matchScore,transitionReason}]}. Scores are integers 0–100. Respect maxTracks. For refresh preserve mood and propose modest rotation.';
  const raw = await invoke(task, input);
  return tag ? validateTags(raw, input) : validatePlaylist(raw, input, kind === 'weekly');
}
