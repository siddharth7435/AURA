/**
 * Line-synchronised lyric display for the bubble.
 *
 * Only three lines are ever in the DOM. That is a deliberate limit: a wall of
 * text inside a sphere is unreadable, and it keeps relayout cost flat.
 * Timestamps come from the provider's own LRC/timed lyrics; when a track has no
 * timed lyrics the overlay stays empty instead of guessing.
 */
import type { LyricLine } from './protocol';

export class LyricView {
  private readonly prevEl: HTMLElement;
  private readonly currentEl: HTMLElement;
  private readonly nextEl: HTMLElement;
  private readonly root: HTMLElement;

  private lines: LyricLine[] = [];
  private activeIndex = -1;
  private offsetMs = 0;

  constructor(root: HTMLElement) {
    this.root = root;
    this.prevEl = root.querySelector<HTMLElement>('.line.prev') as HTMLElement;
    this.currentEl = root.querySelector<HTMLElement>('.line.current') as HTMLElement;
    this.nextEl = root.querySelector<HTMLElement>('.line.next') as HTMLElement;
  }

  setLines(lines: LyricLine[] | null): void {
    this.lines = (lines ?? [])
      .filter((l) => Number.isFinite(l.t) && typeof l.text === 'string' && l.text.trim().length > 0)
      .sort((a, b) => a.t - b.t);
    this.activeIndex = -1;
    if (this.lines.length === 0) {
      this.root.classList.remove('has-lyrics');
      this.prevEl.textContent = '';
      this.currentEl.textContent = '';
      this.nextEl.textContent = '';
    } else {
      this.root.classList.add('has-lyrics');
    }
  }

  hasLines(): boolean {
    return this.lines.length > 0;
  }

  setOffset(offsetMs: number): void {
    this.offsetMs = Number.isFinite(offsetMs) ? offsetMs : 0;
  }

  /** Binary search: a 6-minute track runs this every frame. */
  private indexFor(positionMs: number): number {
    const t = positionMs + this.offsetMs;
    let lo = 0;
    let hi = this.lines.length - 1;
    let found = -1;
    while (lo <= hi) {
      const mid = (lo + hi) >> 1;
      if (this.lines[mid].t <= t) {
        found = mid;
        lo = mid + 1;
      } else {
        hi = mid - 1;
      }
    }
    return found;
  }

  update(positionMs: number): void {
    if (this.lines.length === 0) return;
    const index = this.indexFor(positionMs);
    if (index === this.activeIndex) return;
    this.activeIndex = index;

    const at = (i: number): string => (i >= 0 && i < this.lines.length ? this.lines[i].text : '');
    this.prevEl.textContent = at(index - 1);
    this.currentEl.textContent = at(index);
    this.nextEl.textContent = at(index + 1);
  }
}
