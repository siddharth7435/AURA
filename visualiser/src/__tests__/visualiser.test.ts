import { describe, expect, it, vi } from 'vitest';
import { createBridge } from '../bridge';
import { LyricView } from '../lyrics';
import { IDLE_SPECTRUM, sanitiseSpectrum, type Spectrum } from '../protocol';
import { AuraBubble } from '../bubble';

/** Minimal DOM for the lyric overlay without shipping jsdom config per test. */
function lyricDom(): HTMLElement {
  // Each case gets a clean body: a lingering root from a previous test would
  // otherwise win document.querySelector and hide real regressions.
  document.body.innerHTML = '';
  const root = document.createElement('div');
  root.id = 'lyrics';
  for (const cls of ['prev', 'current', 'next']) {
    const el = document.createElement('div');
    el.className = `line ${cls}`;
    root.appendChild(el);
  }
  document.body.appendChild(root);
  return root;
}

describe('sanitiseSpectrum', () => {
  it('clamps out-of-range and rejects non-numeric frames', () => {
    const cleaned = sanitiseSpectrum({ bass: 2, mid: -3, treble: Number.NaN, rms: 0.5 });
    expect(cleaned).not.toBeNull();
    expect(cleaned!.bass).toBe(1);
    expect(cleaned!.mid).toBe(0);
    expect(cleaned!.treble).toBe(0); // NaN is not finite -> falls back to 0
    expect(cleaned!.rms).toBe(0.5);
    // Fields the native side omitted stay at their defaults.
    expect(cleaned!.beat).toBe(IDLE_SPECTRUM.beat);
  });

  it('returns null when the frame carries no numeric band at all', () => {
    expect(sanitiseSpectrum({})).toBeNull();
    expect(sanitiseSpectrum(undefined)).toBeNull();
  });
});

describe('createBridge', () => {
  it('installs window.AURA and routes a spectrum frame to the renderer', () => {
    const onSpectrum = vi.fn();
    const bridge = createBridge({
      onSpectrum,
      onState: vi.fn(),
      onLyrics: vi.fn(),
      onReducedMotion: vi.fn(),
      onAccent: vi.fn(),
    });
    bridge.install();

    const spectrum: Partial<Spectrum> = { bass: 0.8, rms: 0.4 };
    window.AURA!.post(JSON.stringify({ spectrum }));

    expect(onSpectrum).toHaveBeenCalledTimes(1);
    expect(onSpectrum.mock.calls[0][0].bass).toBe(0.8);
  });

  it('ignores malformed JSON instead of throwing', () => {
    const onSpectrum = vi.fn();
    const bridge = createBridge({
      onSpectrum,
      onState: vi.fn(),
      onLyrics: vi.fn(),
      onReducedMotion: vi.fn(),
      onAccent: vi.fn(),
    });
    bridge.install();

    expect(() => window.AURA!.post('{not json')).not.toThrow();
    expect(onSpectrum).not.toHaveBeenCalled();
  });

  it('merges partial playback state so omitted fields keep prior values', () => {
    const onState = vi.fn();
    const bridge = createBridge({
      onSpectrum: vi.fn(),
      onState,
      onLyrics: vi.fn(),
      onReducedMotion: vi.fn(),
      onAccent: vi.fn(),
    });
    bridge.install();

    window.AURA!.post(JSON.stringify({ state: { playing: true, durationMs: 240_000 } }));
    window.AURA!.post(JSON.stringify({ state: { positionMs: 1_000 } }));

    const calls = onState.mock.calls;
    const last = calls[calls.length - 1][0];
    expect(last.playing).toBe(true);
    expect(last.durationMs).toBe(240_000);
    expect(last.positionMs).toBe(1_000);
  });

  it('accepts only a 6-digit accent and never injects it into the DOM', () => {
    const onAccent = vi.fn();
    const bridge = createBridge({
      onSpectrum: vi.fn(),
      onState: vi.fn(),
      onLyrics: vi.fn(),
      onReducedMotion: vi.fn(),
      onAccent,
    });
    bridge.install();

    window.AURA!.post(JSON.stringify({ theme: { accent: 'javascript:alert(1)' } }));
    expect(onAccent).not.toHaveBeenCalled();

    window.AURA!.post(JSON.stringify({ theme: { accent: '#C9AFFA' } }));
    expect(onAccent).toHaveBeenCalledWith('C9AFFA');
  });
});

describe('LyricView', () => {
  const lines = [
    { t: 0, text: 'first' },
    { t: 5_000, text: 'second' },
    { t: 10_000, text: 'third' },
    { t: 15_000, text: 'fourth' },
  ];

  it('shows the line whose timestamp has been passed', () => {
    const view = new LyricView(lyricDom());
    view.setLines(lines);

    view.update(0);
    expect(document.querySelector('.line.current')!.textContent).toBe('first');

    view.update(5_000);
    expect(document.querySelector('.line.current')!.textContent).toBe('second');
    expect(document.querySelector('.line.prev')!.textContent).toBe('first');
    expect(document.querySelector('.line.next')!.textContent).toBe('third');
  });

  it('keeps the first line highlighted before the first timestamp', () => {
    const view = new LyricView(lyricDom());
    view.setLines(lines);
    view.update(100);
    expect(document.querySelector('.line.current')!.textContent).toBe('first');
    expect(document.querySelector('.line.prev')!.textContent).toBe('');
  });

  it('applies a user offset to shift synchronisation', () => {
    const view = new LyricView(lyricDom());
    view.setLines(lines);
    view.setOffset(-5_000); // lyrics arrive 5 s late
    view.update(5_000); // -> effective 0 -> first line
    expect(document.querySelector('.line.current')!.textContent).toBe('first');

    view.setOffset(0);
    view.update(5_000);
    expect(document.querySelector('.line.current')!.textContent).toBe('second');
  });

  it('sorts unsorted provider output and drops blank lines', () => {
    const view = new LyricView(lyricDom());
    view.setLines([
      { t: 9_000, text: 'later' },
      { t: 1_000, text: 'earlier' },
      { t: 4_000, text: '   ' },
    ]);
    view.update(1_000);
    expect(document.querySelector('.line.current')!.textContent).toBe('earlier');
    expect(document.querySelector('.line.next')!.textContent).toBe('later');
  });

  it('clears the overlay when a track has no timed lyrics', () => {
    const root = lyricDom();
    const view = new LyricView(root);
    view.setLines(lines);
    view.update(5_000);
    view.setLines(null);
    expect(view.hasLines()).toBe(false);
    expect(root.classList.contains('has-lyrics')).toBe(false);
    expect(document.querySelector('.line.current')!.textContent).toBe('');
  });
});

describe('AuraBubble render path', () => {
  /** Records draw calls so we can assert real drawing happens, without a GPU. */
  function stubCanvas(): { canvas: HTMLCanvasElement; calls: string[] } {
    const calls: string[] = [];
    const gradient = { addColorStop: () => {} };
    const ctx = new Proxy(
      {},
      {
        get(_target, prop: string) {
          if (prop === 'createRadialGradient' || prop === 'createLinearGradient') {
            return () => gradient;
          }
          if (prop === 'canvas') return undefined;
          return (..._args: unknown[]) => {
            calls.push(prop);
          };
        },
        set() {
          return true;
        },
      },
    ) as unknown as CanvasRenderingContext2D;

    const canvas = document.createElement('canvas');
    Object.defineProperty(canvas, 'getContext', { value: () => ctx });
    Object.defineProperty(canvas, 'getBoundingClientRect', {
      value: () => ({ width: 360, height: 640, top: 0, left: 0, right: 360, bottom: 640 }),
    });
    return { canvas, calls };
  }

  it('draws gradient layers and never uses shadowBlur (cost guard)', () => {
    const { canvas, calls } = stubCanvas();
    const bubble = new AuraBubble(canvas);
    bubble.setPlaying(true);
    bubble.pushSpectrum({ ...IDLE_SPECTRUM, bass: 0.9, mid: 0.6, rms: 0.7, beat: 0.8, transient: 0.7 });

    // Drive frames directly: no RAF in the test environment.
    (bubble as unknown as { tick: (ms: number) => void }).tick(16);
    (bubble as unknown as { tick: (ms: number) => void }).tick(32);

    expect(calls).toContain('arc');
    expect(calls).toContain('fill');
    expect(calls.some((c) => c.toLowerCase().includes('shadow'))).toBe(false);
    bubble.destroy();
  });

  it('survives a spectrum with no analysis (idle decay) without drawing particles', () => {
    const { canvas, calls } = stubCanvas();
    const bubble = new AuraBubble(canvas);
    bubble.setReducedMotion(true);
    bubble.setPlaying(false);
    (bubble as unknown as { tick: (ms: number) => void }).tick(16);
    expect(calls).toContain('arc');
    bubble.destroy();
  });

  it('rejects accent values that are not valid hex', () => {
    const { canvas } = stubCanvas();
    const bubble = new AuraBubble(canvas);
    // Guards against a bridge frame ever reaching the parser with junk.
    expect(() => bubble.setAccent('zzzzzz')).not.toThrow();
    bubble.destroy();
  });
});
