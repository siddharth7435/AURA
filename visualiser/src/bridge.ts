/**
 * JS side of the AURA bridge.
 *
 * Native -> JS arrives through `window.AURA.post(json)` (evaluateJavascript).
 * JS -> native uses the single injected object `AuraNative`, which exposes only
 * @JavascriptInterface methods whitelisted in AuraVisualiserBridge.kt.
 *
 * Every outbound call is guarded: outside the Android shell (a browser preview)
 * `AuraNative` is undefined and the page simply runs on synthetic idle values.
 */
import { sanitiseSpectrum, type AuraInbound, type LyricLine, type PlaybackState, type Spectrum } from './protocol';

export interface BridgeHandlers {
  onSpectrum: (spectrum: Spectrum) => void;
  onState: (state: PlaybackState) => void;
  onLyrics: (lines: LyricLine[] | null) => void;
  onReducedMotion: (reduced: boolean) => void;
  onAccent: (hex: string) => void;
}

interface NativeSurface {
  ready?: (version: string) => void;
  requestAnalysis?: (enabled: boolean) => void;
  onError?: (message: string) => void;
}

declare global {
  interface Window {
    AURA?: { post: (json: string) => void };
    AuraNative?: NativeSurface;
  }
}

const native = (): NativeSurface | undefined =>
  typeof window !== 'undefined' ? window.AuraNative : undefined;

export const isNativeShell = (): boolean => native() !== undefined;

export function createBridge(handlers: BridgeHandlers): {
  install: () => void;
  ready: () => void;
  requestAnalysis: (enabled: boolean) => void;
  fail: (message: string) => void;
} {
  const state: PlaybackState = { playing: false, positionMs: 0, durationMs: 0 };

  function apply(payload: AuraInbound): void {
    const spectrum = sanitiseSpectrum(payload.spectrum);
    if (spectrum) handlers.onSpectrum(spectrum);

    if (payload.state) {
      // Merge: native only sends deltas, so absent fields keep their old value.
      Object.assign(state, payload.state);
      handlers.onState({ ...state });
    }

    if (payload.lyrics) {
      handlers.onLyrics(payload.lyrics.lines ?? null);
    }

    if (payload.motion) handlers.onReducedMotion(!!payload.motion.reduced);

    if (payload.theme?.accent) {
      const hex = payload.theme.accent.replace('#', '');
      if (/^[0-9a-fA-F]{6}$/.test(hex)) handlers.onAccent(hex);
    }
  }

  function install(): void {
    window.AURA = {
      post(json: string): void {
        let parsed: unknown;
        try {
          parsed = JSON.parse(json);
        } catch {
          return; // Malformed frame: drop it, never throw into the native bridge.
        }
        if (parsed && typeof parsed === 'object') apply(parsed as AuraInbound);
      },
    };
  }

  return {
    install,
    ready: () => native()?.ready?.('1.0.0'),
    requestAnalysis: (enabled: boolean) => native()?.requestAnalysis?.(enabled),
    fail: (message: string) => native()?.onError?.(message),
  };
}
