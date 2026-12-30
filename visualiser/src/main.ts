/**
 * AURA visualiser entry point.
 *
 * Owns: bridge wiring, the animation lifecycle, and the playback clock used to
 * advance lyrics between native state pushes. Native pushes state a few times a
 * second; the lyric highlight is interpolated locally so lines switch on time
 * without a 60 Hz stream of bridge traffic.
 */
import './style.css';
import { AuraBubble } from './bubble';
import { createBridge, isNativeShell } from './bridge';
import { LyricView } from './lyrics';
import type { PlaybackState } from './protocol';

const canvas = document.getElementById('bubble') as HTMLCanvasElement | null;
const lyricsEl = document.getElementById('lyrics') as HTMLElement | null;
const idleEl = document.getElementById('idle-hint') as HTMLElement | null;

if (!canvas || !lyricsEl || !idleEl) {
  throw new Error('AURA visualiser markup is incomplete');
}

const bubble = new AuraBubble(canvas);
const lyrics = new LyricView(lyricsEl);

/** Local clock so lyrics advance smoothly between native position updates. */
const clock = {
  playing: false,
  positionMs: 0,
  durationMs: 0,
  anchoredAt: performance.now(),
};

function setMotionClass(reduced: boolean): void {
  document.body.classList.toggle('reduced-motion', reduced);
  bubble.setReducedMotion(reduced);
}

function setIdleVisible(visible: boolean, label?: string): void {
  idleEl!.textContent = label ?? 'Waiting for playback';
  idleEl!.classList.toggle('visible', visible);
}

function onState(state: PlaybackState): void {
  const wasPlaying = clock.playing;
  clock.playing = state.playing;
  clock.durationMs = state.durationMs || clock.durationMs;

  // Re-anchor only when native sends a new position; avoids drift back to a
  // stale value on every delta frame.
  if (typeof state.positionMs === 'number' && state.positionMs >= 0) {
    clock.positionMs = state.positionMs;
    clock.anchoredAt = performance.now();
  }
  if (state.playing && !wasPlaying) clock.anchoredAt = performance.now();

  bubble.setPlaying(state.playing);
  // An idle bubble must say why it is idle. Silently hiding the hint left the
  // screen showing a dim sphere on black, which reads as a broken screen.
  if (state.playing) {
    idleEl!.classList.remove('visible');
  } else if (!lyrics.hasLines()) {
    setIdleVisible(true, state.title ? `${state.title} \u00b7 paused` : 'Nothing playing');
  }
}

const bridge = createBridge({
  onSpectrum: (spectrum) => bubble.pushSpectrum(spectrum),
  onState,
  onLyrics: (lines) => {
    lyrics.setLines(lines);
    bubble.setHasLyrics(lyrics.hasLines());
    if (!lyrics.hasLines() && clock.playing) setIdleVisible(true, 'No synced lyrics');
    else if (lyrics.hasLines()) idleEl!.classList.remove('visible');
  },
  onReducedMotion: setMotionClass,
  onAccent: (hex) => bubble.setAccent(hex),
});

bridge.install();
bridge.requestAnalysis(true);

/* ------------------------------------------------------------------ frames */

function frame(): void {
  if (clock.playing) {
    const elapsed = performance.now() - clock.anchoredAt;
    const position = clock.positionMs + elapsed;
    // Stop the interpolation at the track end instead of running past it.
    if (clock.durationMs && position > clock.durationMs) {
      clock.positionMs = clock.durationMs;
      clock.anchoredAt = performance.now();
    }
    lyrics.update(Math.min(position, clock.durationMs || position));
  }
}

let frameTimer = window.setInterval(frame, 100);

/* ------------------------------------------------------------------ layout */

const resizeTargets: Element[] = [canvas];
const observer = new ResizeObserver(() => bubble.resize());
for (const target of resizeTargets) observer.observe(target);
window.addEventListener('resize', () => bubble.resize());
window.addEventListener('orientationchange', () => window.setTimeout(() => bubble.resize(), 120));

/* --------------------------------------------------------------- lifecycle */

// The native side hides the WebView when the bubble is not on screen; the page
// must also stop its own RAF loop so a backgrounded player never burns battery.
function onVisibility(): void {
  if (document.hidden) {
    bubble.stop();
    window.clearInterval(frameTimer);
  } else {
    bubble.start();
    window.clearInterval(frameTimer);
    frameTimer = window.setInterval(frame, 100);
  }
}
document.addEventListener('visibilitychange', onVisibility);

window.addEventListener('error', (event) => {
  bridge.fail(String(event.message || 'visualiser error'));
});

if (isNativeShell()) {
  setIdleVisible(true, 'Waiting for playback');
  bridge.ready();
} else {
  // Browser preview (npm run dev) without the Android shell: show the idle
  // state rather than pretending audio is playing.
  setIdleVisible(true, 'Preview mode - no native audio');
  setMotionClass(window.matchMedia('(prefers-reduced-motion: reduce)').matches);
}

bubble.start();
