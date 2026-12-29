/**
 * Wire format shared with AuraVisualiserBridge.kt.
 *
 * Every field is normalised to 0..1 by the native analyser (AuraSpectrumAnalyser)
 * from real post-DSP PCM. Nothing here is synthesised on the JS side: if native
 * analysis stops arriving, the renderer decays to idle instead of inventing beats.
 */

export type Band = 'bass' | 'lowMid' | 'mid' | 'highMid' | 'treble';

export interface Spectrum {
  /** Sub/bass energy, ~20-120 Hz. */
  bass: number;
  /** Low-mid, ~120-400 Hz. */
  lowMid: number;
  /** Mid, ~400-1.5 kHz. */
  mid: number;
  /** High-mid, ~1.5-5 kHz. */
  highMid: number;
  /** Treble, ~5-16 kHz. */
  treble: number;
  /** Overall RMS amplitude. */
  rms: number;
  /** 0..1 beat envelope (onset detector output, decays each frame). */
  beat: number;
  /** 0..1 transient/attack envelope. */
  transient: number;
}

export interface LyricLine {
  /** Line start in milliseconds, already offset-corrected by native. */
  t: number;
  text: string;
}

export interface PlaybackState {
  playing: boolean;
  positionMs: number;
  durationMs: number;
  /** Track title / artist for the idle label. */
  title?: string;
  artist?: string;
}

export interface AuraHandshake {
  /** Asset version, so a stale packaged bundle is visible in logs. */
  v: string;
  /** Native reports whether real PCM analysis is currently flowing. */
  analysing: boolean;
}

/** Messages the page receives. All optional; native sends only what changed. */
export interface AuraInbound {
  spectrum?: Partial<Spectrum>;
  state?: Partial<PlaybackState>;
  lyrics?: { lines: LyricLine[] | null };
  /** Reduced-motion override from AURA settings. */
  motion?: { reduced: boolean };
  /** Theme accent, hex without '#' (native passes the user's chosen accent). */
  theme?: { accent?: string };
}

export const IDLE_SPECTRUM: Spectrum = {
  bass: 0,
  lowMid: 0,
  mid: 0,
  highMid: 0,
  treble: 0,
  rms: 0,
  beat: 0,
  transient: 0,
};

export const clamp01 = (n: number): number =>
  Number.isFinite(n) ? (n < 0 ? 0 : n > 1 ? 1 : n) : 0;

/** Normalises whatever the bridge sent so a malformed frame cannot poison the renderer. */
export function sanitiseSpectrum(input: Partial<Spectrum> | undefined): Spectrum | null {
  if (!input) return null;
  const out: Spectrum = { ...IDLE_SPECTRUM };
  let seen = false;
  for (const key of Object.keys(IDLE_SPECTRUM) as Array<keyof Spectrum>) {
    const value = input[key];
    if (typeof value === 'number') {
      out[key] = clamp01(value);
      seen = true;
    }
  }
  return seen ? out : null;
}
