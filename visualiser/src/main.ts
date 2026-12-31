import './style.css';
import { BubbleRenderer } from './bubble';
import { AudioFrame, LyricLine, VisualizerUpdate, idleAudio } from './protocol';

const canvas = document.querySelector<HTMLCanvasElement>('#bubble');
if (!canvas) throw new Error('AURA canvas is missing');
const renderer = new BubbleRenderer(canvas);
let latest: VisualizerUpdate = {
  audio: idleAudio,
  lyrics: [],
  positionMs: 0,
  playing: false,
  visible: true,
};

function publish(update: VisualizerUpdate): void {
  latest = update;
  renderer.update(update.audio, update.lyrics, update.positionMs, update.playing, update.visible);
}

// Native code calls this function with a JSON payload over the local WebView bridge.
declare global {
  interface Window {
    AURA: {
      update: (payload: string) => void;
      setVisible: (visible: boolean) => void;
    };
  }
}

window.AURA = {
  update(payload: string): void {
    try {
      const value = JSON.parse(payload) as Partial<VisualizerUpdate>;
      publish({
        audio: value.audio ?? idleAudio,
        lyrics: (value.lyrics ?? []) as LyricLine[],
        positionMs: typeof value.positionMs === 'number' ? value.positionMs : 0,
        playing: value.playing === true,
        visible: value.visible !== false,
        title: value.title,
        artist: value.artist,
      });
    } catch {
      // Invalid native payloads leave the last valid frame untouched.
    }
  },
  setVisible(visible: boolean): void {
    publish({ ...latest, visible });
  },
};

window.addEventListener('resize', () => renderer.resize());
document.addEventListener('visibilitychange', () => {
  renderer.update(latest.audio, latest.lyrics, latest.positionMs, latest.playing, latest.visible && !document.hidden);
});
publish(latest);
