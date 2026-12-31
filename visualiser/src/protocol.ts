export interface AudioFrame {
  available: boolean;
  low: number;
  mid: number;
  high: number;
  amplitude: number;
  beat: number;
  sampleRateHz: number;
}

export interface LyricLine {
  startMs: number;
  text: string;
}

export interface VisualizerUpdate {
  audio: AudioFrame;
  lyrics: LyricLine[];
  positionMs: number;
  playing: boolean;
  visible: boolean;
  title?: string;
  artist?: string;
}

export const idleAudio: AudioFrame = {
  available: false,
  low: 0,
  mid: 0,
  high: 0,
  amplitude: 0,
  beat: 0,
  sampleRateHz: 0,
};

export function currentLyricIndex(lines: LyricLine[], positionMs: number): number {
  if (lines.length === 0) return -1;
  let index = 0;
  for (let i = 0; i < lines.length; i += 1) {
    if (lines[i].startMs <= positionMs) index = i;
    else break;
  }
  return positionMs < lines[0].startMs ? -1 : index;
}

export function finiteUnit(value: unknown): number {
  return typeof value === 'number' && Number.isFinite(value) ? Math.max(0, Math.min(1, value)) : 0;
}
