import type { AudioFeatures } from '../types/music';

const KEYS = ['C min', 'D min', 'E min', 'F min', 'G min', 'A min', 'B min', 'C maj', 'D maj', 'E maj', 'F maj', 'G maj', 'A maj'];

function clamp(v: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, v));
}

function estimateBpmFromBuffer(samples: Float32Array, sampleRate: number): number {
  // Compute downsampled energy envelope (~100 Hz)
  const hop = Math.max(1, Math.floor(sampleRate / 100));
  const envelopeLength = Math.floor(samples.length / hop);
  if (envelopeLength < 200) return 112;

  const envelope = new Float32Array(envelopeLength);
  for (let i = 0; i < envelopeLength; i++) {
    let sum = 0;
    const start = i * hop;
    const end = Math.min(samples.length, start + hop);
    for (let j = start; j < end; j++) {
      const s = samples[j];
      sum += s * s;
    }
    envelope[i] = Math.sqrt(sum / (end - start));
  }

  // Onset strength (positive half-wave rectified difference)
  const onsets = new Float32Array(envelopeLength - 1);
  for (let i = 1; i < envelopeLength; i++) {
    onsets[i - 1] = Math.max(0, envelope[i] - envelope[i - 1]);
  }

  // Autocorrelation across 70–175 BPM
  const minLag = Math.floor((60 / 175) * 100);
  const maxLag = Math.min(Math.floor((60 / 70) * 100), Math.floor(onsets.length / 3));
  let bestLag = Math.floor((60 / 118) * 100);
  let bestScore = -1;

  for (let lag = minLag; lag <= maxLag; lag++) {
    let corr = 0;
    const limit = Math.min(onsets.length - lag, 2400);
    for (let i = 0; i < limit; i++) {
      corr += onsets[i] * onsets[i + lag];
    }
    if (corr > bestScore) {
      bestScore = corr;
      bestLag = lag;
    }
  }

  const bpm = Math.round((60 * 100) / bestLag);
  return clamp(bpm, 68, 178);
}

function estimateMood(energy: number, valence: number, brightness: number): string {
  if (energy > 0.72 && valence < 0.45) return 'Aggressive / Driving';
  if (energy > 0.68 && valence >= 0.45) return 'Euphoric / Energetic';
  if (energy <= 0.42 && valence < 0.42) return 'Melancholic / Atmospheric';
  if (energy <= 0.55 && brightness < 0.45) return 'Nocturnal / Moody';
  if (energy <= 0.45 && valence >= 0.5) return 'Warm / Intimate';
  if (valence >= 0.6) return 'Luminous / Uplifting';
  return 'Focused / Hypnotic';
}

function buildWaveform(samples: Float32Array, bars = 48): number[] {
  const chunkSize = Math.max(1, Math.floor(samples.length / bars));
  const raw: number[] = [];
  let maxVal = 0.001;

  for (let i = 0; i < bars; i++) {
    const start = i * chunkSize;
    const end = Math.min(samples.length, start + chunkSize);
    let peak = 0;
    const step = Math.max(1, Math.floor((end - start) / 200));
    for (let j = start; j < end; j += step) {
      const abs = Math.abs(samples[j]);
      if (abs > peak) peak = abs;
    }
    raw.push(peak);
    if (peak > maxVal) maxVal = peak;
  }

  return raw.map((v) => Number(clamp(v / maxVal, 0.08, 1).toFixed(2)));
}

export async function analyzeAudioFileLocally(file: File): Promise<{
  durationSeconds: number;
  audioFeatures: AudioFeatures;
}> {
  const arrayBuffer = await file.arrayBuffer();
  const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
  const ctx = new AudioCtx();

  try {
    const decoded = await ctx.decodeAudioData(arrayBuffer.slice(0));
    const channelData = decoded.getChannelData(0);
    const sampleRate = decoded.sampleRate;
    const durationSeconds = Math.max(1, Math.round(decoded.duration));

    // Analyze up to first 60s for low-latency CPU efficiency
    const analyzeLength = Math.min(channelData.length, sampleRate * 60);
    const slice = channelData.subarray(0, analyzeLength);

    let sumSquares = 0;
    let zeroCrossings = 0;
    const step = Math.max(1, Math.floor(slice.length / 60000));
    let count = 0;
    let prev = slice[0] || 0;

    for (let i = 0; i < slice.length; i += step) {
      const s = slice[i];
      sumSquares += s * s;
      if ((s >= 0 && prev < 0) || (s < 0 && prev >= 0)) {
        zeroCrossings++;
      }
      prev = s;
      count++;
    }

    const rms = Math.sqrt(sumSquares / Math.max(1, count));
    const loudnessDb = Number(clamp(20 * Math.log10(Math.max(rms, 0.0001)), -36, -2).toFixed(1));
    const energy = Number(clamp((loudnessDb + 26) / 21, 0.12, 0.98).toFixed(2));
    const zcrRate = zeroCrossings / Math.max(1, count);
    const spectralBrightness = Number(clamp(zcrRate * 3.8, 0.15, 0.95).toFixed(2));
    const bpm = estimateBpmFromBuffer(slice, sampleRate);
    const danceability = Number(clamp(0.45 + (bpm >= 95 && bpm <= 132 ? 0.3 : 0.08) + energy * 0.18, 0.18, 0.95).toFixed(2));
    const valence = Number(clamp(spectralBrightness * 0.55 + energy * 0.25 + 0.1, 0.12, 0.92).toFixed(2));
    const rhythmDensity = Number(clamp(energy * 0.6 + (bpm - 65) / 180, 0.15, 0.96).toFixed(2));
    const keyIndex = Math.abs(Math.round(spectralBrightness * 100 + bpm)) % KEYS.length;

    return {
      durationSeconds,
      audioFeatures: {
        bpm,
        energy,
        danceability,
        valence,
        loudnessDb,
        spectralBrightness,
        rhythmDensity,
        mood: estimateMood(energy, valence, spectralBrightness),
        keyEstimate: KEYS[keyIndex],
        waveform: buildWaveform(channelData, 48),
        analyzedLocally: true,
      },
    };
  } finally {
    await ctx.close().catch(() => {});
  }
}
