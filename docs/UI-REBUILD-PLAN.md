# UI rebuild plan: keep LastWave's backend, replace its UI

## Why this document exists

The first pass imported LastWave 5.5.2 wholesale and rebranded it. The numbers
are not flattering and should be stated plainly:

| | Count |
|---|---|
| Files imported from upstream | 2,200 (462,709 lines) |
| Kotlin files in `app/` | 924 |
| Files written for AURA (bubble, FFT, bridge, analyser) | 11 Kotlin + 6 TypeScript |

So ~98% of the application is upstream code with AURA naming. That is a
LastWave build with a new name, not an AURA product. The stated intent — reuse
the *source backend and login*, build AURA's own app on top — was only half met.

## What is kept

These layers work, are GPL-3.0-compatible, and are the reason for reusing
upstream at all:

- `data/music/` — YouTube Music / InnerTube: search, browse, stream URLs.
- `data/jiosaavn/` — JioSaavn: search, strict version matching, streams.
- Login/session: cookie jar, account sync, `data/ytmusic/YtMusicAccount*`.
- `playback/` — Media3 engine, `MusicPlaybackService`, queue, media session,
  audio focus, DSP/EQ/AutoEQ, crossfade, gapless.
- `data/lyrics/` — the provider chain (LRCLIB, Kugou, NetEase, Genius, YouTube…).
- `data/local/` — Room database, migrations, DataStore settings.
- Downloads, scrobbling, sync.

## What is replaced

Everything under `ui/`: home, search, library, playlists, artist, album,
settings, player chrome. These are LastWave's design, and reskinning them cannot
produce AURA's identity.

## Phases

Each phase ends in a build that runs and is shippable; no phase leaves an
unreachable placeholder screen behind.

### Phase 0 — foundations (no user-visible change yet)

1. `ui/aura/design/` — AURA tokens: AMOLED black `#000000`, charcoal surfaces
   `#121116` / `#1A181F`, lavender accent `#C9AFFA`, text `#F4F1FB` /
   `rgba(244,241,251,.62)`. Type scale with a 14sp floor.
2. `ui/aura/components/` — the primitives screens are built from: surface,
   list row, media card, section header, transport bar, empty state, sheet.
3. Delete nothing yet; the old UI keeps running beside it.

### Phase 1 — shell and Home

4. `AuraShell` — bottom navigation (Home, Search, Library, Settings) + mini
   player, driven by the existing navigation graph.
5. Home screen: greeting, recently played, quick picks, new releases — read
   from the existing home ViewModel/repositories. Cards open real content.

DoD: Home is reachable, populated from real data, and the old Home is removed
from the graph in the same change.

### Phase 2 — Search and Library

6. Search: query field, suggestions, results (songs/albums/artists/playlists),
   using the existing search ViewModel.
7. Library: playlists, downloads, local files, tabs with real counts.

### Phase 3 — Now Playing

8. Rebuild Now Playing in AURA's language: artwork, transport, seekbar, queue
   sheet, lyrics sheet, AURA bubble entry point. Reuses `MusicPlayer` and the
   existing playback state.

### Phase 4 — Settings, playlists, artist/album

9. Settings rebuilt on the same DataStore keys (no data loss).
10. Playlist detail, artist, album screens.

### Phase 5 — deletion pass

11. Remove the LastWave UI files that are no longer referenced, update
    `docs/MODIFICATIONS.md` (GPL §5) and the tests that referenced them.

## Rules held throughout

- No placeholder screens, no dead controls: a screen ships when it is wired to
  real data, or it does not ship.
- Existing DataStore keys and Room schema are never renamed, so upgrading does
  not lose anything.
- Visualiser, analyser and the lyrics feed are already AURA code: untouched.
- GPL-3.0 obligations: upstream copyright notices stay, modifications recorded.

## Risk

This is a large, multi-phase job. Phases 1–3 change the app's face; Phases 4–5
are cleanup. Nothing here can be verified on a device from this environment, so
each phase is validated by CI compile + unit tests, and runtime verification
remains the user's step.
