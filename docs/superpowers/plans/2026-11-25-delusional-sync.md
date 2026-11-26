# Delusional Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fabric client mod for Minecraft 26.3 that renders Spotify's current synced lyrics as world-anchored, animated text, plus the Spicetify plugin `delusional_sync_searcher` that feeds it.

**Architecture:** A pure-Java core (`dev.delusional.sync.core`, no `net.minecraft` imports) owns parsing, providers, the playback clock, the WebSocket bridge, Spotify OAuth, settings and animation math; it is compiled and unit-tested on its own. A thin client layer (`dev.delusional.sync.client`) adapts it to Minecraft 26.3: `LevelRenderEvents.COLLECT_SUBMITS` + `SubmitNodeCollector.submitText` for the world, `HudElementRegistry` for the HUD, `ScreenEvents.AFTER_INIT` for the pause-menu button, `GuiGraphicsExtractor` screens for settings.

**Tech Stack:** Java 25 (core kept Java 21-compatible), Fabric Loader 0.20.1, Loom 1.19-SNAPSHOT, Fabric API 0.166.2+26.3, Gradle 9.8.2, JUnit 5; Spicetify extension in plain JS.

**Spec:** `docs/superpowers/specs/2026-11-25-delusional-sync-design.md`

## Global Constraints

- Mod id `delusional_sync`, client-only (`"environment": "client"`), Minecraft `~26.3`.
- Core package must not import `net.minecraft`, `com.mojang` or `net.fabricmc`.
- Bridge: WebSocket on `127.0.0.1:24850` (configurable); only `Origin` absent or `https://xpui.app.spotify.com` accepted.
- Spicy Lyrics: `GET https://api.spicylyrics.org/v1/lyrics/{spotifyId}`, `Authorization: Bearer <key>`; show provider + uploader/maker credit with the lyrics.
- AMLL DB: `https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/spotify-lyrics/{id}.ttml` (CC0), jsDelivr mirror fallback.
- LRCLIB: `GET https://lrclib.net/api/get?track_name&artist_name&album_name&duration` with a descriptive `User-Agent`.
- Premium lock: PBKDF2WithHmacSHA256, 16-byte salt, 120000 iterations, 32-byte key; constant-time compare.
- UI strings in Russian.

## Review Focus

1. Lyrics with overlapping lines (duets, background vocals) must not flicker between lines — resolver picks every line whose window contains `t`.
2. Seeking / pausing in Spotify must move the lyrics immediately (clock snaps on jumps > 400 ms, holds on pause).
3. Missing/invalid Spicy key or provider outage (401/404/503) must fall through to the next provider, not stall.
4. Plugin disconnect (Spotify closed) must clear the lyrics within ~5 s, and reconnect without restarting Minecraft.
5. Malformed TTML/LRC/JSON never throws into the render thread — parsers return empty lyrics.

---

### Task 1: Scaffold
**Files:** `settings.gradle`, `build.gradle`, `gradle.properties`, `gradle/wrapper/*`, `gradlew*`, `src/main/resources/fabric.mod.json`, fonts under `src/main/resources/assets/delusional_sync/font/`, `.github/workflows/build.yml`
- [ ] Copy wrapper from Fabric example mod (Gradle 9.8.2), Loom `net.fabricmc.fabric-loom` 1.19-SNAPSHOT, deps as in Tech Stack, JUnit 5 for `src/test`.
- [ ] Subset + bundle OFL fonts (Fira Sans, Fira Sans Bold, Montserrat Bold instance, Comic Relief) and DejaVu Serif/Mono, each with a `reference` fallback to `minecraft:include/unifont`.

### Task 2: Core lyrics + parsers
**Files:** `core/json/Json.java`, `core/lyrics/*.java`, `core/lyrics/parse/*.java`; tests `JsonTest`, `LrcParserTest`, `TtmlParserTest`, `SpicyLyricsJsonTest`, `SpotifyLyricsJsonTest`
**Produces:** `Lyrics(SyncType type, List<LyricLine> lines, String providerId, String sourceLabel, Attribution attribution)`, `LyricLine(long startMs, long endMs, List<Syllable> lead, List<Syllable> background, boolean oppositeAligned)`, `Syllable(String text, long startMs, long endMs, boolean partOfWord)`; `TtmlParser.parse(String) -> Lyrics`, `LrcParser.parse(String) -> Lyrics`, `SpicyLyricsJson.parse(Object json) -> Lyrics`, `SpotifyLyricsJson.parse(Object json) -> Lyrics`.
- [ ] Tests: TTML spans separated by spaces become separate words, adjacent spans join (`partOfWord`), `x-bg` goes to `background`, `x-translation` ignored, times `1:02.345`/`23.9`/`00:01:02.345`; enhanced LRC `<00:01.20>` gives WORD sync; Spicy `Syllable`/`Line`/`Static` bodies (seconds→ms), `Body` wrapper accepted.

### Task 3: Providers, resolver, clock, settings, lock
**Files:** `core/provider/*.java`, `core/playback/*.java`, `core/settings/*.java`, `core/security/PremiumLock.java`; tests `ProviderResolverTest`, `PlaybackClockTest`, `SettingsStoreTest`, `PremiumLockTest`
**Produces:** `LyricsProvider { String id(); String displayName(); Lyrics fetch(TrackInfo t) throws Exception; }`, `ProviderResolver.resolve(TrackInfo, List<LyricsProvider> ordered, boolean preferWord) -> Lyrics`, `PlaybackClock.update(PlaybackState, long nowMs)`, `PlaybackClock.positionMs(long nowMs)`, `ModSettings` (public fields + defaults), `SettingsStore.load/save(Path)`, `PremiumLock.verify(char[])`.
- [ ] Tests: provider order respected; WORD beats earlier LINE when `preferWord`; exception in one provider falls through; clock interpolates while playing, holds when paused, snaps on seek, eases small drift; settings round-trip keeps unknown-safe defaults; lock accepts the generated password and rejects others.

### Task 4: Bridge + Spotify Web API
**Files:** `core/bridge/BridgeServer.java`, `core/bridge/WebSocketCodec.java`, `core/spotify/*.java`; test `BridgeServerTest` (real `java.net.http.WebSocket` client)
- [ ] Test: handshake, `state` message updates the clock listener, server→client request/response for Spotify lyrics, bad Origin rejected with 403.

### Task 5: Spicetify plugin
**Files:** `spicetify/delusional_sync_searcher.js`
- [ ] Sends `hello`, `state` (songchange, play/pause, seek, 1 s heartbeat), answers `getSpotifyLyrics` with the color-lyrics JSON; reconnects with backoff. `node --check` passes.

### Task 6: World renderer
**Files:** `client/render/*.java`, `core/anim/*.java`, `core/color/*.java`; tests `GlyphAnimatorTest`, `LineLayoutTest`, `SkyTintTest`
- [ ] Placement from `camera.position()` + `camera.forwardVector()`, third person offset, wall clip via `level.clip(ClipContext)`, fixed orientation captured at spawn, back side drawn mirrored-correct when the camera is behind.
- [ ] Light via `LightCoordsUtil.pack(block, sky)`, glow raises block light with darkness, outline glow; sun angle from `mainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, pt)`; rain from `getRainLevel` + biome precipitation; droplets + `ParticleTypes.DRIPPING_WATER`.

### Task 7: GUI + HUD
**Files:** `client/gui/*.java`, `client/hud/*.java`, `client/SyncClient.java`, lang `ru_ru.json`/`en_us.json`
- [ ] Pause-menu corner button, three vertical tabs, palette chips, HSV picker + hex + preset swatches, font cycle + custom id, sliders, provider rows with ▲▼ and on/off, Spicy key field, password screen, Premium screen, HUD cover + looping marquee.

### Task 8: Verify + deliver
- [ ] Compile core with `javac --release 21`, run all core tests; `node --check` plugin; grep every client API call against the 26.3 reference corpus; README (RU); zip and send.
