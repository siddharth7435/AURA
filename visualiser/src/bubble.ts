import { AudioFrame, LyricLine, currentLyricIndex, finiteUnit, idleAudio } from './protocol';

interface Particle { x: number; y: number; depth: number; phase: number; }

/** Canvas2D renderer: restrained forms, no glow, no random per-frame particles. */
export class BubbleRenderer {
  private canvas: HTMLCanvasElement;
  private context: CanvasRenderingContext2D;
  private width = 0;
  private height = 0;
  private particles: Particle[] = [];
  private frame: number | null = null;
  private audio: AudioFrame = idleAudio;
  private lyrics: LyricLine[] = [];
  private positionMs = 0;
  private playing = false;
  private visible = true;

  constructor(canvas: HTMLCanvasElement) {
    const context = canvas.getContext('2d');
    if (!context) throw new Error('Canvas2D is unavailable');
    this.canvas = canvas;
    this.context = context;
    this.resize();
    // Fixed seed keeps depth stable across frames and WebView recreations.
    this.particles = Array.from({ length: 16 }, (_, index) => ({
      x: ((index * 47) % 100) / 100,
      y: ((index * 73 + 17) % 100) / 100,
      depth: 0.25 + ((index * 31) % 70) / 100,
      phase: index * 0.73,
    }));
  }

  resize(): void {
    const ratio = Math.min(window.devicePixelRatio || 1, 2);
    this.width = window.innerWidth;
    this.height = window.innerHeight;
    this.canvas.width = Math.round(this.width * ratio);
    this.canvas.height = Math.round(this.height * ratio);
    this.canvas.style.width = `${this.width}px`;
    this.canvas.style.height = `${this.height}px`;
    this.context.setTransform(ratio, 0, 0, ratio, 0, 0);
    this.draw();
  }

  update(audio: AudioFrame, lyrics: LyricLine[], positionMs: number, playing: boolean, visible: boolean): void {
    this.audio = audio.available ? audio : idleAudio;
    this.lyrics = lyrics;
    this.positionMs = positionMs;
    this.playing = playing;
    this.visible = visible;
    if (!playing || !visible) this.stop();
    this.draw();
    if (playing && visible) this.start();
  }

  dispose(): void {
    this.stop();
  }

  private start(): void {
    if (this.frame !== null) return;
    const tick = () => {
      this.frame = null;
      if (!this.playing || !this.visible || document.hidden) { this.draw(); return; }
      this.draw();
      this.frame = requestAnimationFrame(tick);
    };
    this.frame = requestAnimationFrame(tick);
  }

  private stop(): void {
    if (this.frame !== null) cancelAnimationFrame(this.frame);
    this.frame = null;
  }

  private draw(): void {
    const ctx = this.context;
    const { width: w, height: h } = this;
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = '#050508';
    ctx.fillRect(0, 0, w, h);
    const active = this.audio.available && this.playing;
    const low = finiteUnit(this.audio.low);
    const mid = finiteUnit(this.audio.mid);
    const high = finiteUnit(this.audio.high);
    const amplitude = finiteUnit(this.audio.amplitude);
    const radius = Math.min(w, h) * (0.29 + (active ? amplitude * 0.018 : 0));
    const cx = w / 2;
    const cy = h * 0.37;

    // Quiet depth particles are deterministic and freeze when audio is unavailable.
    this.particles.forEach((particle) => {
      const drift = active ? Math.sin(particle.phase + amplitude * 4) * 5 * particle.depth : 0;
      const x = particle.x * w + drift;
      const y = particle.y * h * 0.65 + drift * 0.4;
      ctx.beginPath();
      ctx.arc(x, y, 0.7 + particle.depth, 0, Math.PI * 2);
      ctx.fillStyle = `rgba(190, 174, 220, ${0.08 + particle.depth * 0.12})`;
      ctx.fill();
    });

    const bubble = ctx.createRadialGradient(cx - radius * 0.25, cy - radius * 0.3, radius * 0.1, cx, cy, radius);
    bubble.addColorStop(0, active ? '#302a3d' : '#17151e');
    bubble.addColorStop(0.65, active ? '#1c1927' : '#100e16');
    bubble.addColorStop(1, '#09080e');
    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.fillStyle = bubble;
    ctx.fill();
    ctx.lineWidth = 1.2;
    ctx.strokeStyle = active ? 'rgba(201,184,255,0.48)' : 'rgba(160,151,178,0.22)';
    ctx.stroke();

    // Three independent layers respond to low, mid and high energy respectively.
    this.layer(cx, cy, radius * 0.82, low, active ? 0.11 : 0.025, '#8f7eb5');
    this.layer(cx, cy, radius * 0.62, mid, active ? 0.08 : 0.02, '#b7a5d4');
    this.layer(cx, cy, radius * 0.40, high, active ? 0.06 : 0.015, '#ddd2ed');

    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    const index = currentLyricIndex(this.lyrics, this.positionMs);
    const current = index >= 0 ? this.lyrics[index] : undefined;
    const previous = index > 0 ? this.lyrics[index - 1] : undefined;
    const next = index >= 0 ? this.lyrics[index + 1] : undefined;
    ctx.fillStyle = '#8f899b';
    ctx.font = '14px -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';
    if (previous) ctx.fillText(previous.text, cx, cy - 54, radius * 1.25);
    ctx.fillStyle = '#f7f5fa';
    ctx.font = '600 25px Georgia, serif';
    if (current) this.wrapText(current.text, cx, cy, radius * 1.45, 32);
    else {
      ctx.fillStyle = '#b9b2c5';
      ctx.font = '18px -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';
      ctx.fillText('AURA', cx, cy);
    }
    ctx.fillStyle = '#a49baa';
    ctx.font = '14px -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';
    if (next) ctx.fillText(next.text, cx, cy + 58, radius * 1.25);
  }

  private layer(cx: number, cy: number, radius: number, energy: number, amplitude: number, color: string): void {
    const ctx = this.context;
    ctx.beginPath();
    const points = 72;
    for (let i = 0; i <= points; i += 1) {
      const angle = (i / points) * Math.PI * 2;
      const wave = Math.sin(angle * 3 + energy * 5) * radius * amplitude * energy;
      const r = radius + wave;
      const x = cx + Math.cos(angle) * r;
      const y = cy + Math.sin(angle) * r;
      if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    }
    ctx.closePath();
    ctx.strokeStyle = color;
    ctx.globalAlpha = 0.18 + energy * 0.35;
    ctx.lineWidth = 1;
    ctx.stroke();
    ctx.globalAlpha = 1;
  }

  private wrapText(text: string, x: number, y: number, maxWidth: number, lineHeight: number): void {
    const words = text.split(/\s+/);
    const lines: string[] = [];
    let line = '';
    words.forEach((word) => {
      const candidate = line ? `${line} ${word}` : word;
      if (this.context.measureText(candidate).width > maxWidth && line) {
        lines.push(line);
        line = word;
      } else line = candidate;
    });
    if (line) lines.push(line);
    const start = y - ((lines.length - 1) * lineHeight) / 2;
    lines.forEach((value, index) => this.context.fillText(value, x, start + index * lineHeight, maxWidth));
  }
}
