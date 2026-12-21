import dotenv from 'dotenv';
dotenv.config();

import express from 'express';
import path from 'path';
import fs from 'fs';
import { GoogleGenAI } from '@google/genai';

const PORT = Number(process.env.PORT) || 3000;
const app = express();
app.use(express.json({ limit: '2mb' }));

// Shared Gemini client initialized lazily on server side only
function getAiClient(): GoogleGenAI | null {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey || apiKey === 'MY_GEMINI_API_KEY') {
    return null;
  }
  return new GoogleGenAI({
    apiKey,
    httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
  });
}

function clampString(value: unknown, maxLen: number): string {
  if (typeof value !== 'string') return '';
  return value.trim().slice(0, maxLen);
}

function clampNumber(value: unknown, min: number, max: number, fallback: number): number {
  const num = Number(value);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(min, Math.min(max, num));
}

function isSafeCoverUrl(url: unknown): boolean {
  if (typeof url !== 'string' || !url) return false;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:' && parsed.hostname === 'coverartarchive.org';
  } catch {
    return false;
  }
}

interface MusicBrainzCandidate {
  mbid: string;
  title: string;
  artist: string;
  album: string;
  releaseId: string;
  year: number | null;
  durationSeconds: number | null;
  score: number;
  coverArtUrl: string | null;
}

// Parse basic candidate tokens from a messy filename to query MusicBrainz
function buildMusicBrainzQuery(filename: string, embeddedTitle: string, embeddedArtist: string, isrc: string): string {
  if (isrc && /^[A-Z]{2}[A-Z0-9]{3}\d{7}$/i.test(isrc.trim())) {
    return `isrc:${isrc.trim().toUpperCase()}`;
  }

  const baseName = filename
    .replace(/\.[a-z0-9]{2,5}$/i, '')
    .replace(/[_]+/g, ' ')
    .replace(/\b(final|v\d+|rip|ripped|bootleg|copy|128kbps|320kbps|flac|wav|mp3|master|hq|audio|official|lyric|video|remaster(ed)?)\b/gi, ' ')
    .replace(/^\d{1,3}\s*[-.]?\s*/, '')
    .replace(/\s+/g, ' ')
    .trim();

  const usefulTitle =
    embeddedTitle && !/^(track\s*\d+|untitled|audio\s*\d+|unknown)$/i.test(embeddedTitle)
      ? embeddedTitle
      : '';
  const usefulArtist =
    embeddedArtist && !/^(unknown(\s*artist)?|various|va|untitled)$/i.test(embeddedArtist)
      ? embeddedArtist
      : '';

  if (usefulTitle && usefulArtist) {
    return `recording:"${usefulTitle.replace(/"/g, '')}" AND artist:"${usefulArtist.replace(/"/g, '')}"`;
  }
  if (usefulTitle) {
    return `recording:"${usefulTitle.replace(/"/g, '')}"`;
  }
  if (baseName.includes(' - ')) {
    const parts = baseName.split(' - ');
    const artistPart = parts[0].trim();
    const titlePart = parts.slice(1).join(' ').replace(/[()[\]]/g, ' ').trim();
    if (artistPart && titlePart) {
      return `recording:"${titlePart.replace(/"/g, '')}" AND artist:"${artistPart.replace(/"/g, '')}"`;
    }
  }
  return baseName.replace(/[()[\]"]/g, ' ').trim().slice(0, 80);
}

async function queryMusicBrainz(
  query: string,
  durationSeconds: number | null
): Promise<{ status: 'matched' | 'no_match' | 'unavailable'; candidates: MusicBrainzCandidate[] }> {
  if (!query || query.length < 2) {
    return { status: 'no_match', candidates: [] };
  }

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 3800);

  try {
    const url = new URL('https://musicbrainz.org/ws/2/recording');
    url.searchParams.set('query', query);
    url.searchParams.set('fmt', 'json');
    url.searchParams.set('limit', '4');

    const res = await fetch(url.toString(), {
      headers: {
        'User-Agent': 'NeoIntelligence/1.0 (https://neoplayer.local)',
        Accept: 'application/json',
      },
      signal: controller.signal,
    });

    if (!res.ok) {
      return { status: 'unavailable', candidates: [] };
    }

    const data = (await res.json()) as {
      recordings?: Array<{
        id?: string;
        title?: string;
        score?: number;
        length?: number;
        'artist-credit'?: Array<{ name?: string }>;
        releases?: Array<{ id?: string; title?: string; date?: string }>;
      }>;
    };

    const recordings = Array.isArray(data.recordings) ? data.recordings : [];
    const candidates: MusicBrainzCandidate[] = recordings.slice(0, 4).map((rec) => {
      const release = rec.releases?.[0];
      const dateStr = release?.date || '';
      const parsedYear = /^\d{4}/.test(dateStr) ? Number(dateStr.slice(0, 4)) : null;
      const recDuration = typeof rec.length === 'number' ? Math.round(rec.length / 1000) : null;
      const durationPenalty =
        durationSeconds && recDuration ? Math.min(25, Math.abs(durationSeconds - recDuration)) : 0;

      const releaseId = typeof release?.id === 'string' ? release.id : '';
      return {
        mbid: typeof rec.id === 'string' ? rec.id : '',
        title: typeof rec.title === 'string' ? rec.title : '',
        artist: (rec['artist-credit'] || []).map((a) => a.name || '').filter(Boolean).join(', '),
        album: typeof release?.title === 'string' ? release.title : '',
        releaseId,
        year: parsedYear,
        durationSeconds: recDuration,
        score: Math.max(0, Math.round((rec.score || 0) - durationPenalty)),
        coverArtUrl: releaseId ? `https://coverartarchive.org/release/${encodeURIComponent(releaseId)}/front-250` : null,
      };
    });

    if (candidates.length === 0) {
      return { status: 'no_match', candidates: [] };
    }
    return { status: 'matched', candidates };
  } catch {
    return { status: 'unavailable', candidates: [] };
  } finally {
    clearTimeout(timeout);
  }
}

function extractErrorDetails(err: unknown): { status: number; message: string } {
  const anyErr = err as { status?: number; message?: string; error?: { message?: string } };
  const status = typeof anyErr?.status === 'number' ? anyErr.status : 500;
  const rawMessage = anyErr?.error?.message || anyErr?.message || 'Unexpected server error';
  if (/API_KEY_INVALID|PERMISSION_DENIED/i.test(rawMessage) || status === 403) {
    return {
      status: 403,
      message: 'Please check your Gemini API key in Settings > Secrets and retry.',
    };
  }
  if (/RESOURCE_EXHAUSTED/i.test(rawMessage) || status === 429) {
    return {
      status: 429,
      message: 'Gemini API quota reached. Please wait a moment or check billing in Settings > Secrets.',
    };
  }
  return { status: status >= 400 && status < 600 ? status : 502, message: rawMessage };
}

app.get('/api/health', (_req, res) => {
  const apiKey = process.env.GEMINI_API_KEY;
  res.json({
    status: 'ok',
    aiConfigured: Boolean(apiKey && apiKey !== 'MY_GEMINI_API_KEY'),
  });
});

// 1. Intelligent Tagging / Fix File endpoint
app.post('/api/tagging/identify', async (req, res) => {
  const ai = getAiClient();
  if (!ai) {
    res.status(503).json({
      error: 'Gemini API key is not configured. Use the local offline parser or configure your key in Settings > Secrets.',
    });
    return;
  }

  const body = req.body || {};
  const filename = clampString(body.filename, 260);
  const embeddedTitle = clampString(body.embeddedTitle, 180);
  const embeddedArtist = clampString(body.embeddedArtist, 180);
  const embeddedAlbum = clampString(body.embeddedAlbum, 180);
  const embeddedGenre = clampString(body.embeddedGenre, 100);
  const embeddedYear = body.embeddedYear ? clampNumber(body.embeddedYear, 1900, 2030, 0) || null : null;
  const embeddedTrackNumber = body.embeddedTrackNumber
    ? clampNumber(body.embeddedTrackNumber, 1, 200, 0) || null
    : null;
  const durationSeconds = body.durationSeconds ? clampNumber(body.durationSeconds, 1, 7200, 0) || null : null;
  const isrc = clampString(body.isrc, 32);
  const audioFeatures = body.audioFeatures && typeof body.audioFeatures === 'object' ? body.audioFeatures : {};
  const libraryContext = Array.isArray(body.libraryContext) ? body.libraryContext.slice(0, 12) : [];

  if (!filename && !embeddedTitle && !embeddedArtist) {
    res.status(400).json({ error: 'Provide at least a filename or embedded metadata to analyze.' });
    return;
  }

  const mbQuery = buildMusicBrainzQuery(filename, embeddedTitle, embeddedArtist, isrc);
  const mbResult = await queryMusicBrainz(mbQuery, durationSeconds);

  const schema = {
    type: 'object',
    properties: {
      suggested: {
        type: 'object',
        properties: {
          title: { type: 'string' },
          artist: { type: 'string' },
          featuredArtists: { type: 'array', items: { type: 'string' } },
          albumArtist: { type: 'string' },
          album: { type: 'string' },
          releaseType: { type: 'string', enum: ['Album', 'Single', 'EP', 'Compilation'] },
          genre: { type: 'string' },
          subgenre: { type: 'string' },
          year: { type: 'integer' },
          trackNumber: { type: 'integer' },
          versionType: {
            type: 'string',
            enum: ['Original', 'Remix', 'Cover', 'Live', 'Instrumental', 'Acoustic', 'Demo'],
          },
          explicitStatus: { type: 'string', enum: ['Explicit', 'Clean', 'Unknown'] },
          isrc: { type: 'string' },
          mood: { type: 'string' },
          coverArtUrl: { type: 'string' },
        },
        required: [
          'title',
          'artist',
          'featuredArtists',
          'albumArtist',
          'album',
          'releaseType',
          'genre',
          'subgenre',
          'year',
          'trackNumber',
          'versionType',
          'explicitStatus',
          'isrc',
          'mood',
          'coverArtUrl',
        ],
      },
      provenance: {
        type: 'object',
        properties: {
          title: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          artist: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          album: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          genre: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          year: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          trackNumber: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          versionType: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
          explicitStatus: { type: 'string', enum: ['verified', 'inferred', 'unchanged'] },
        },
        required: ['title', 'artist', 'album', 'genre', 'year', 'trackNumber', 'versionType', 'explicitStatus'],
      },
      confidence: {
        type: 'object',
        properties: {
          overall: { type: 'integer' },
          filenameSignal: { type: 'integer' },
          metadataSignal: { type: 'integer' },
          databaseSignal: { type: 'integer' },
          acousticSignal: { type: 'integer' },
        },
        required: ['overall', 'filenameSignal', 'metadataSignal', 'databaseSignal', 'acousticSignal'],
      },
      reasoning: { type: 'array', items: { type: 'string' } },
      duplicateWarning: { type: 'string' },
    },
    required: ['suggested', 'provenance', 'confidence', 'reasoning', 'duplicateWarning'],
  };

  const prompt = `You are Neo Intelligence's metadata identification and correction engine.
Analyze the following local audio file carefully, even if its filename and embedded tags are corrupted, messy, ripped, or misleading.

Local File Input:
- Filename: ${filename || '(none)'}
- Embedded Title: ${embeddedTitle || '(empty)'}
- Embedded Artist: ${embeddedArtist || '(empty)'}
- Embedded Album: ${embeddedAlbum || '(empty)'}
- Embedded Genre: ${embeddedGenre || '(empty)'}
- Embedded Year: ${embeddedYear ?? '(empty)'}
- Embedded Track #: ${embeddedTrackNumber ?? '(empty)'}
- Duration (seconds): ${durationSeconds ?? '(unknown)'}
- ISRC: ${isrc || '(empty)'}

Measured Local Audio Features:
${JSON.stringify(audioFeatures)}

MusicBrainz Lookup Status: ${mbResult.status}
MusicBrainz Query Used: ${mbQuery || '(none)'}
MusicBrainz Candidates:
${JSON.stringify(mbResult.candidates)}

Other Library Tracks (check for likely duplicates or alternate versions):
${JSON.stringify(libraryContext)}

Rules:
1. Distinguish clearly between "verified" (backed by MusicBrainz match, ISRC, or explicit reliable embedded data) and "inferred" (cleaned from filename patterns, audio features, or musical knowledge). Use "unchanged" when keeping an already-clean embedded value.
2. Clean junk filename tokens like "_FINAL_v2", "(128kbps)", "ripped", "bootleg", "official_audio", underscores, and leading track numbers out of the song title.
3. Properly detect featured artists into featuredArtists, and identify Remix / Live / Instrumental / Acoustic / Cover / Demo versions in versionType.
4. If MusicBrainz returned a strong matching candidate with coverArtUrl, include that exact https://coverartarchive.org/... URL; otherwise return an empty string "".
5. Confidence scores must be realistic integers from 0 to 100. Lower databaseSignal if MusicBrainz had no match or was unavailable.
6. Write 3-4 concise, transparent, plain-English bullet strings in reasoning explaining exactly what was changed and why.
7. If another track in libraryContext looks like the same recording or another version (e.g. live/remix/duplicate), explain that in duplicateWarning; otherwise return "".`;

  try {
    const interaction = await ai.interactions.create({
      model: 'gemini-helium',
      input: prompt,
      system_instruction:
        'You are a meticulous audio library metadata restoration engine. Return only structured JSON adhering strictly to the provided schema. Be conservative and honest about verified versus inferred tags.',
      generation_config: { thinking_level: 'low' },
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema,
      },
      store: false,
    });

    const rawText = interaction.output_text?.trim();
    if (!rawText) {
      res.status(502).json({ error: 'Empty response from Gemini tagging engine.' });
      return;
    }

    const parsed = JSON.parse(rawText);
    if (parsed?.suggested && !isSafeCoverUrl(parsed.suggested.coverArtUrl)) {
      parsed.suggested.coverArtUrl = '';
    }

    res.json({
      source: 'hybrid',
      musicBrainzStatus: mbResult.status,
      musicBrainzQuery: mbQuery,
      alternateMatches: mbResult.candidates,
      result: parsed,
    });
  } catch (err) {
    const details = extractErrorDetails(err);
    res.status(details.status).json({ error: details.message });
  }
});

// 2. AI Playlist Generation endpoint
app.post('/api/playlists/generate', async (req, res) => {
  const ai = getAiClient();
  if (!ai) {
    res.status(503).json({
      error: 'Gemini API key is not configured. Please check Settings > Secrets.',
    });
    return;
  }

  const body = req.body || {};
  const userPrompt = clampString(body.prompt, 500);
  const libraryTracks = Array.isArray(body.libraryTracks) ? body.libraryTracks.slice(0, 80) : [];
  const tasteProfile = body.tasteProfile && typeof body.tasteProfile === 'object' ? body.tasteProfile : {};
  const maxTracks = clampNumber(body.maxTracks, 3, Math.min(20, libraryTracks.length || 12), 8);

  if (!userPrompt) {
    res.status(400).json({ error: 'Describe a mood, atmosphere, activity, or listening intention first.' });
    return;
  }
  if (libraryTracks.length === 0) {
    res.status(400).json({ error: 'Your local library has no tracks available to sequence.' });
    return;
  }

  const validTrackIds = new Set(libraryTracks.map((t: { id?: string }) => String(t.id || '')));

  const schema = {
    type: 'object',
    properties: {
      title: { type: 'string' },
      description: { type: 'string' },
      intentProfile: {
        type: 'object',
        properties: {
          moods: { type: 'array', items: { type: 'string' } },
          genres: { type: 'array', items: { type: 'string' } },
          bpmMin: { type: 'integer' },
          bpmMax: { type: 'integer' },
          energyMin: { type: 'number' },
          energyMax: { type: 'number' },
          valenceTarget: { type: 'number' },
          arcStrategy: { type: 'string', enum: ['steady', 'ascending', 'descending', 'wave'] },
          tasteWeightNote: { type: 'string' },
        },
        required: [
          'moods',
          'genres',
          'bpmMin',
          'bpmMax',
          'energyMin',
          'energyMax',
          'valenceTarget',
          'arcStrategy',
          'tasteWeightNote',
        ],
      },
      sequencedTracks: {
        type: 'array',
        items: {
          type: 'object',
          properties: {
            trackId: { type: 'string' },
            matchScore: { type: 'integer' },
            transitionReason: { type: 'string' },
          },
          required: ['trackId', 'matchScore', 'transitionReason'],
        },
      },
    },
    required: ['title', 'description', 'intentProfile', 'sequencedTracks'],
  };

  const prompt = `You are Neo Intelligence's Playlist Generation and Sequencing Engine.
Convert the listener's natural-language request into a structured musical profile, search the supplied local library, rank tracks, and sequence them intentionally.

Listener Request:
"${userPrompt}"

Target Track Count: Up to ${maxTracks} tracks (choose the strongest coherent sequence, minimum 3 tracks).

Private Local Taste Profile (learned from play history, skips, and favorites):
${JSON.stringify(tasteProfile)}

Available Local Library Tracks:
${JSON.stringify(libraryTracks)}

Sequencing Rules:
1. Only include exact trackId values present in Available Local Library Tracks. Never invent track IDs.
2. Respect the requested energy arc (e.g., gradual build = ascending, late-night wind-down = descending, drive/focus = steady or wave).
3. Avoid placing the same primary artist consecutively whenever possible.
4. Penalize heavily skipped tracks unless the prompt explicitly demands that style, and reward favorites/high-play artists subtly.
5. Check BPM and energy compatibility between consecutive tracks; write a concise 1-sentence transitionReason explaining why each track fits this exact slot (e.g. tempo bridge, texture continuity, mood shift, or taste match).
6. Keep title crisp, evocative, and natural (2-5 words, title case, no buzzwords).`;

  try {
    const interaction = await ai.interactions.create({
      model: 'gemini-helium',
      input: prompt,
      system_instruction:
        'You are an expert music curator and audio sequencer. Return strictly valid JSON matching the schema.',
      generation_config: { thinking_level: 'low' },
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema,
      },
      store: false,
    });

    const rawText = interaction.output_text?.trim();
    if (!rawText) {
      res.status(502).json({ error: 'Empty response from Gemini playlist engine.' });
      return;
    }

    const parsed = JSON.parse(rawText);
    const seen = new Set<string>();
    const filteredTracks = (Array.isArray(parsed.sequencedTracks) ? parsed.sequencedTracks : []).filter(
      (item: { trackId?: string }) => {
        const id = String(item?.trackId || '');
        if (!validTrackIds.has(id) || seen.has(id)) return false;
        seen.add(id);
        return true;
      }
    );

    res.json({
      ...parsed,
      sequencedTracks: filteredTracks,
    });
  } catch (err) {
    const details = extractErrorDetails(err);
    res.status(details.status).json({ error: details.message });
  }
});

// 3. Weekly Auto-Update Playlist Refresh endpoint
app.post('/api/playlists/weekly-refresh', async (req, res) => {
  const ai = getAiClient();
  if (!ai) {
    res.status(503).json({
      error: 'Gemini API key is not configured. Please check Settings > Secrets.',
    });
    return;
  }

  const body = req.body || {};
  const playlist = body.playlist && typeof body.playlist === 'object' ? body.playlist : null;
  const libraryTracks = Array.isArray(body.libraryTracks) ? body.libraryTracks.slice(0, 80) : [];
  const tasteProfile = body.tasteProfile && typeof body.tasteProfile === 'object' ? body.tasteProfile : {};

  if (!playlist || !playlist.prompt) {
    res.status(400).json({ error: 'Valid playlist context is required to run weekly refresh.' });
    return;
  }

  const validTrackIds = new Set(libraryTracks.map((t: { id?: string }) => String(t.id || '')));

  const schema = {
    type: 'object',
    properties: {
      refreshSummary: { type: 'string' },
      addedTrackIds: { type: 'array', items: { type: 'string' } },
      removedTrackIds: { type: 'array', items: { type: 'string' } },
      sequencedTracks: {
        type: 'array',
        items: {
          type: 'object',
          properties: {
            trackId: { type: 'string' },
            matchScore: { type: 'integer' },
            transitionReason: { type: 'string' },
          },
          required: ['trackId', 'matchScore', 'transitionReason'],
        },
      },
    },
    required: ['refreshSummary', 'addedTrackIds', 'removedTrackIds', 'sequencedTracks'],
  };

  const prompt = `You are Neo Intelligence's weekly playlist refresh scheduler.
Refresh this existing playlist for a new listening week while preserving its core mood and atmosphere.

Existing Playlist:
${JSON.stringify({
  title: playlist.title,
  prompt: playlist.prompt,
  intentProfile: playlist.intentProfile,
  currentTracks: playlist.tracks,
})}

Updated Local Taste Profile:
${JSON.stringify(tasteProfile)}

Full Local Library:
${JSON.stringify(libraryTracks)}

Refresh Rules:
1. Rotate out 1–3 tracks (preferring higher skip counts or stale repetition) and replace them with fresh compatible tracks from the library that fit the BPM, energy arc, and mood.
2. Re-sequence the final list for smooth transitions and artist spacing.
3. Only use exact trackId values from Full Local Library.
4. Explain what changed and why in a concise 1–2 sentence refreshSummary.`;

  try {
    const interaction = await ai.interactions.create({
      model: 'gemini-helium',
      input: prompt,
      system_instruction: 'Return strictly valid JSON describing the refreshed weekly sequence.',
      generation_config: { thinking_level: 'low' },
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema,
      },
      store: false,
    });

    const rawText = interaction.output_text?.trim();
    if (!rawText) {
      res.status(502).json({ error: 'Empty response from weekly refresh engine.' });
      return;
    }

    const parsed = JSON.parse(rawText);
    const seen = new Set<string>();
    const sequencedTracks = (Array.isArray(parsed.sequencedTracks) ? parsed.sequencedTracks : []).filter(
      (item: { trackId?: string }) => {
        const id = String(item?.trackId || '');
        if (!validTrackIds.has(id) || seen.has(id)) return false;
        seen.add(id);
        return true;
      }
    );

    res.json({
      refreshSummary: clampString(parsed.refreshSummary, 400),
      addedTrackIds: Array.isArray(parsed.addedTrackIds)
        ? parsed.addedTrackIds.filter((id: string) => validTrackIds.has(String(id)))
        : [],
      removedTrackIds: Array.isArray(parsed.removedTrackIds)
        ? parsed.removedTrackIds.filter((id: string) => validTrackIds.has(String(id)))
        : [],
      sequencedTracks,
    });
  } catch (err) {
    const details = extractErrorDetails(err);
    res.status(details.status).json({ error: details.message });
  }
});

// Mount Vite in development or static dist/ in production
async function startServer() {
  const isProd = process.env.NODE_ENV === 'production';

  if (!isProd) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(process.cwd(), 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      const indexFile = path.join(distDir, 'index.html');
      if (fs.existsSync(indexFile)) {
        res.sendFile(indexFile);
      } else {
        res.status(404).send('Build output not found. Run npm run build first.');
      }
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Neo Intelligence server listening on http://localhost:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
