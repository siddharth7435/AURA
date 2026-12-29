import { defineConfig } from 'vite';
import { viteSingleFile } from 'vite-plugin-singlefile';

/**
 * Builds one self-contained HTML file with inlined CSS and JS.
 *
 * Android loads this from file:///android_asset/aura-visualiser/index.html.
 * A WebView on file:// blocks subresource fetches and ES module imports, so
 * inlining every asset removes all network reads: the visualiser is fully
 * offline after install and needs no WebViewAssetLoader or INTERNET access.
 */
export default defineConfig({
  plugins: [viteSingleFile()],
  base: './',
  build: {
    target: 'es2019',
    cssCodeSplit: false,
    assetsInlineLimit: 100_000_000,
    reportCompressedSize: false,
    outDir: 'dist',
    emptyOutDir: true,
  },
});
