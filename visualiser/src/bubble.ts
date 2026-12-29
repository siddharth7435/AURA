/**
 * AURA music bubble renderer.
 *
 * Rendering rules that matter:
 *  - Canvas2D gradients only. No shadowBlur: it costs a full-surface blur pass per
 *    draw on mid-range GPUs and would stutter the player.
 *  - Everything is clipped to the sphere, so internal layers never leak past the
 *    silhouette.
 *  - Alpha budget is capped: composite layers stay below ~0.35 total, which keeps
 *    the look translucent instead of glowing.
 *  - Motion is driven by real band energy. When native analysis stops, energy
 *    decays to idle rather than faking a beat.
 *  - Adaptive quality drops layer/particle counts if frames run long.
 */
import { IDLE_SPECTRUM, type Spectrum } from './protocol';

const BLOB_COUNT = 5;
const BLOB_COUNT_LOW = 3;
const PARTICLE_CAP = 28;
const PARTICLE_CAP_LOW = 10;
const DPR_CAP = 2;

interface Blob {
  phase: number;
  speed: number;
  orbit: number;
  band: keyof Spectrum;
  baseRadius: number;
  /** Index into the accent gradient bench. */
  tint: number;
}

interface Particle {
  angle: number;
  radius: number;
  vx: number;
  vy: number;
  life: number;
  maxLife: number;
  size: number;
}

const clamp01 = (v: number): number => (v < 0 ? 0 : v > 1 ? 1 : v);

/** Frame-rate independent exponential approach. */
const approach = (current: number, target: number, rate: number, dt: number): number =>
  current + (target - current) * (1 - Math.exp(-rate * dt));

export class AuraBubble {
  private readonly canvas: HTMLCanvasElement;
  private readonly ctx: CanvasRenderingContext2D;

  private width = 0;
  private height = 0;
  private dpr = 1;

  private accent = { r: 201, g: 175, b: 250 };
  private smooth: Spectrum = { ...IDLE_SPECTRUM };
  private target: Spectrum = { ...IDLE_SPECTRUM };
  private lastAnalysisAt = 0;
  private nowMs = 0;

  private blobs: Blob[] = [];
  private particles: Particle[] = [];

  private reducedMotion = false;
  private playing = false;
  private hasLyrics = false;

  private rafId = 0;
  private lastFrame = 0;
  private qualityLow = false;
  private slowFrames = 0;
  private destroyed = false;

  constructor(canvas: HTMLCanvasElement) {
    const ctx = canvas.getContext('2d', { alpha: true, desynchronized: true });
    if (!ctx) throw new Error('AURA visualiser requires a 2D canvas context');
    this.canvas = canvas;
    this.ctx = ctx;
    this.buildBlobs();
    this.resize();
  }

  /* ------------------------------------------------------------------ setup */

  private buildBlobs(): void {
    const bands: Array<keyof Spectrum> = ['bass', 'lowMid', 'mid', 'highMid', 'treble'];
    const count = this.qualityLow ? BLOB_COUNT_LOW : BLOB_COUNT;
    this.blobs = Array.from({ length: count }, (_, i) => ({
      phase: (i / count) * Math.PI * 2,
      speed: 0.16 + i * 0.055,
      orbit: 0.12 + ((i * 0.37) % 0.26),
      band: bands[i % bands.length],
      baseRadius: 0.3 + ((i * 0.21) % 0.24),
      tint: i % 3,
    }));
  }

  setAccent(hex: string): void {
    const value = parseInt(hex, 16);
    if (!Number.isFinite(value)) return;
    this.accent = {
      r: (value >> 16) & 0xff,
      g: (value >> 8) & 0xff,
      b: value & 0xff,
    };
  }

  setReducedMotion(reduced: boolean): void {
    if (this.reducedMotion === reduced) return;
    this.reducedMotion = reduced;
    if (reduced) this.particles.length = 0;
  }

  setPlaying(playing: boolean): void {
    this.playing = playing;
  }

  setHasLyrics(hasLyrics: boolean): void {
    this.hasLyrics = hasLyrics;
  }

  resize(): void {
    const rect = this.canvas.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, DPR_CAP);
    const w = Math.max(1, Math.round(rect.width));
    const h = Math.max(1, Math.round(rect.height));
    if (w === this.width && h === this.height && dpr === this.dpr) return;
    this.width = w;
    this.height = h;
    this.dpr = dpr;
    this.canvas.width = Math.round(w * dpr);
    this.canvas.height = Math.round(h * dpr);
  }

  /* --------------------------------------------------------------- lifecycle */

  start(): void {
    if (this.destroyed || this.rafId) return;
    this.lastFrame = 0;
    const loop = (t: number): void => {
      this.rafId = requestAnimationFrame(loop);
      this.tick(t);
    };
    this.rafId = requestAnimationFrame(loop);
  }

  stop(): void {
    if (this.rafId) cancelAnimationFrame(this.rafId);
    this.rafId = 0;
  }

  destroy(): void {
    this.destroyed = true;
    this.stop();
    this.particles.length = 0;
  }

  /** Feed a frame from native analysis. Stale data decays instead of freezing. */
  pushSpectrum(spectrum: Spectrum): void {
    this.target = spectrum;
    this.lastAnalysisAt = this.nowMs;
  }

  /* ------------------------------------------------------------------ render */

  private tick(timestamp: number): void {
    const dt = this.lastFrame ? Math.min((timestamp - this.lastFrame) / 1000, 0.1) : 1 / 60;
    this.lastFrame = timestamp;
    this.nowMs = timestamp;

    // Analysis older than 900 ms means playback stopped or the service detached.
    if (this.lastAnalysisAt && this.nowMs - this.lastAnalysisAt > 900) {
      this.target = { ...IDLE_SPECTRUM };
    }

    this.measure(dt);
    this.render(dt, timestamp / 1000);
  }

  private measure(dt: number): void {
    if (this.playing) {
      // Fast attack, slow release: transients punch, bodies breathe.
      this.smooth.bass = approach(this.smooth.bass, this.target.bass, 14, dt);
      this.smooth.lowMid = approach(this.smooth.lowMid, this.target.lowMid, 10, dt);
      this.smooth.mid = approach(this.smooth.mid, this.target.mid, 9, dt);
      this.smooth.highMid = approach(this.smooth.highMid, this.target.highMid, 11, dt);
      this.smooth.treble = approach(this.smooth.treble, this.target.treble, 13, dt);
      this.smooth.rms = approach(this.smooth.rms, this.target.rms, 8, dt);
    } else {
      // Paused: settle smoothly, never snap.
      for (const key of Object.keys(this.smooth) as Array<keyof Spectrum>) {
        this.smooth[key] = approach(this.smooth[key], 0, 2.2, dt);
      }
      this.target = { ...IDLE_SPECTRUM };
    }
    this.smooth.beat = approach(this.smooth.beat, this.target.beat, 7, dt);
    this.smooth.transient = approach(this.smooth.transient, this.target.transient, 16, dt);
  }

  private measureQuality(dt: number): boolean {
    if (dt > 0.028) this.slowFrames += 1;
    else this.slowFrames = Math.max(0, this.slowFrames - 1);

    return this.slowFrames > 90;
  }

  private render(dt: number, seconds: number): void {
    const ctx = this.ctx;
    const w = this.width;
    const h = this.height;
    if (w <= 1 || h <= 1) return;

    if (!this.qualityLow && this.measureQuality(dt)) {
      this.qualityLow = true;
      this.buildBlobs();
    }

    ctx.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);

    const energy = clamp01(this.smooth.rms * 0.55 + this.smooth.mid * 0.3 + this.smooth.bass * 0.25);
    const cx = w / 2;
    const cy = h / 2;
    // Bass "breath" is deliberately tiny: presence, not pumping.
    const breath = this.reducedMotion ? 1 : 1 + this.smooth.bass * 0.035;
    const base = Math.min(w, h) * 0.315;
    const radius = base * breath;
    const { r, g, b } = this.accent;

    // Ambient depth under the sphere. Very low alpha: no glow.
    const ambient = ctx.createRadialGradient(cx, cy, radius * 0.6, cx, cy, radius * 1.55);
    ambient.addColorStop(0, `rgba(${r},${g},${b},${0.05 + energy * 0.05})`);
    ambient.addColorStop(0.55, `rgba(${r},${g},${b},0.022)`);
    ambient.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = ambient;
    ctx.beginPath();
    ctx.arc(cx, cy, radius * 1.55, 0, Math.PI * 2);
    ctx.fill();

    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.clip();

    // Glass body.
    const body = ctx.createRadialGradient(
      cx - radius * 0.34,
      cy - radius * 0.42,
      radius * 0.05,
      cx,
      cy,
      radius * 1.12,
    );
    body.addColorStop(0, 'rgba(255,255,255,0.085)');
    body.addColorStop(0.32, `rgba(${r},${g},${b},${0.1 + energy * 0.045})`);
    body.addColorStop(0.72, 'rgba(24,20,32,0.5)');
    body.addColorStop(1, 'rgba(8,6,12,0.72)');
    ctx.fillStyle = body;
    ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);

    if (!this.reducedMotion) this.drawFluid(ctx, cx, cy, radius, seconds);

    // Legibility scrim behind lyrics if they are showing.
    if (this.hasLyrics) {
      const scrim = ctx.createRadialGradient(cx, cy, 0, cx, cy, radius * 0.95);
      scrim.addColorStop(0, 'rgba(0,0,0,0.22)');
      scrim.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = scrim;
      ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);
    }

    ctx.restore();

    if (!this.reducedMotion) this.drawParticles(ctx, dt, cx, cy, radius);

    // Rim light: one thin gradient ring, brighter on the lit side.
    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, radius - 0.6, 0, Math.PI * 2);
    const rim = ctx.createLinearGradient(cx - radius, cy - radius, cx + radius, cy + radius);
    rim.addColorStop(0, `rgba(255,255,255,${0.3 + energy * 0.18})`);
    rim.addColorStop(0.45, `rgba(${r},${g},${b},${0.16 + energy * 0.14})`);
    rim.addColorStop(1, `rgba(${r},${g},${b},0.05)`);
    ctx.strokeStyle = rim;
    ctx.lineWidth = 1.15;
    ctx.stroke();
    ctx.restore();

    // Specular highlight.
    ctx.save();
    ctx.globalAlpha = 0.1 + energy * 0.05;
    const spec = ctx.createRadialGradient(
      cx - radius * 0.42,
      cy - radius * 0.5,
      0,
      cx - radius * 0.42,
      cy - radius * 0.5,
      radius * 0.5,
    );
    spec.addColorStop(0, 'rgba(255,255,255,0.9)');
    spec.addColorStop(1, 'rgba(255,255,255,0)');
    ctx.fillStyle = spec;
    ctx.beginPath();
    ctx.arc(cx - radius * 0.42, cy - radius * 0.5, radius * 0.5, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  private drawFluid(
    ctx: CanvasRenderingContext2D,
    cx: number,
    cy: number,
    radius: number,
    seconds: number,
  ): void {
    ctx.save();
    ctx.globalCompositeOperation = 'lighter';
    const tints = [
      [201, 175, 250],
      [168, 148, 232],
      [236, 226, 255],
    ] as const;

    for (const blob of this.blobs) {
      const energy = clamp01(this.smooth[blob.band]);
      const slow = this.playing ? seconds : seconds * 0.25;
      const angle = blob.phase + slow * blob.speed * Math.PI * 2;
      const orbit = radius * blob.orbit * (1 + energy * 0.22);
      const bx = cx + Math.cos(angle) * orbit;
      const by = cy + Math.sin(angle * 0.85 + blob.phase) * orbit * 0.82;
      const br = radius * (blob.baseRadius + energy * 0.3);

      const tint = tints[blob.tint];
      const grad = ctx.createRadialGradient(bx, by, 0, bx, by, br);
      grad.addColorStop(0, `rgba(${tint[0]},${tint[1]},${tint[2]},${0.05 + energy * 0.075})`);
      grad.addColorStop(0.55, `rgba(${tint[0]},${tint[1]},${tint[2]},${0.03 + energy * 0.04})`);
      grad.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.arc(bx, by, br, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.restore();
  }

  private drawParticles(
    ctx: CanvasRenderingContext2D,
    dt: number,
    cx: number,
    cy: number,
    radius: number,
  ): void {
    const cap = this.qualityLow ? PARTICLE_CAP_LOW : PARTICLE_CAP;

    // Spawn only on a real detected onset, never on a timer.
    if (this.playing && this.smooth.beat > 0.52 && this.smooth.transient > 0.3) {
      const spawn = Math.round(this.smooth.beat * 2);
      for (let i = 0; i < spawn && this.particles.length < cap; i += 1) {
        const angle = Math.random() * Math.PI * 2;
        this.particles.push({
          angle,
          radius: radius * (0.72 + Math.random() * 0.24),
          vx: Math.cos(angle) * (6 + Math.random() * 14),
          vy: Math.sin(angle) * (6 + Math.random() * 14) - 8,
          life: 0,
          maxLife: 0.9 + Math.random() * 0.9,
          size: 0.7 + Math.random() * 1.1,
        });
      }
    }

    const { r, g, b } = this.accent;
    for (let i = this.particles.length - 1; i >= 0; i -= 1) {
      const p = this.particles[i];
      p.life += dt;
      if (p.life >= p.maxLife) {
        this.particles.splice(i, 1);
        continue;
      }
      p.radius += (p.vx * dt) * 0.35;
      p.vy += 9 * dt; // slight settling, not gravity-driven streaking
      const t = p.life / p.maxLife;
      const alpha = (1 - t) * 0.28;
      const x = cx + Math.cos(p.angle) * p.radius;
      const y = cy + Math.sin(p.angle) * p.radius + p.vy * t;
      ctx.fillStyle = `rgba(${Math.min(255, r + 30)},${Math.min(255, g + 30)},${Math.min(255, b + 20)},${alpha})`;
      ctx.beginPath();
      ctx.arc(x, y, p.size, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}
