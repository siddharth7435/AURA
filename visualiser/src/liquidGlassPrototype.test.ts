/// <reference types="vite/client" />
import prototype from '../liquid-glass-prototype.html?raw';
import { describe, expect, it } from 'vitest';

describe('liquid glass HTML/CSS prototype', () => {
  it('contains the native-glass visual layers and fluid motion', () => {
    expect(prototype).toContain('backdrop-filter: blur');
    expect(prototype).toContain('@keyframes wave-flow');
    expect(prototype).toContain('@keyframes specular');
    expect(prototype).toContain('radial-gradient');
  });

  it('offers reduced-motion behavior and generated-content labeling', () => {
    expect(prototype).toContain('prefers-reduced-motion: reduce');
    expect(prototype).toContain('AURA ORIGINAL · GENERATED');
  });
});
