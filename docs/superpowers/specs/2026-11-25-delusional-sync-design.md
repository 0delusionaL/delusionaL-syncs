# Delusional Sync — design (agreed in chat, 2026-11-25)

## Intent
Client-side Minecraft Java mod that shows the synced lyrics of the song currently playing in
Spotify as text floating in the Minecraft world (not glued to the screen). Each player sees only
their own lyrics, also on servers.

## Decisions taken with the user
- Minecraft: latest release only (26.3), Fabric. No snapshot build. Older versions later, one at a time.
- Now-playing source: Spicetify plugin **delusional_sync_searcher** (now) + "Spotify Premium" login
  (Spotify Web API, OAuth PKCE) for the future, hidden behind a password menu. Password: 12 random
  characters (letters, digits, special characters); only its PBKDF2 hash lives in the mod.
- Lyrics providers in a user-reorderable priority list (top = first): Spicy Lyrics (user's API key),
  AMLL TTML DB (community word sync), Spotify's own lyrics (through the plugin), LRCLIB.
  Apple's own sync is only reachable through Spicy Lyrics (its API decides the source). Option
  "prefer word sync".
- Display styles from AMLL TTML Tool's preview: Spicy Lyrics, Toxi, Standard (Apple-Music-like),
  plus Simple. Word sync gets small "bouncing" word animation.
- Lines spawn in the world in front of the camera at the chosen distance (also in F5 third person),
  then stay in place and keep their orientation (no billboarding). No collision.
- Settings: button in the bottom corner of the pause menu. Vertical tabs: "Внешний вид" (color,
  palettes, presets, font, letter spacing, animation style), "Атмосфера" (renamed from "Мир":
  distance, size, glow in darkness strength, sun reflection, sunrise/sunset tint, rain droplets
  on/off, shader behaviour), "Источники" (provider priority, Spicy key, plugin status, Premium).
- Shaders: render through vanilla text submission so Iris shader packs light it like other world
  text. Own effects (glow, sun glint, sky tint, droplets) work without shaders too.
- HUD (toggle): top-right album cover + title; long titles scroll continuously in one direction
  and loop (no ping-pong).

## Non-goals
- Multi-version builds, snapshot builds, NeoForge.
- Scraping Apple Music.

## Constraints
- Spicy Lyrics developer API: GET /v1/lyrics/{spotifyId}, Bearer key; attribution must be shown
  with the lyrics (provider, plus uploader/maker for community syncs).
- Spotify Web API dev mode: owner needs Premium, max 5 users.
- Build environment here has no Minecraft/Fabric maven access: code is checked against Fabric API /
  fabric-docs 26.3 sources; the user builds the jar (gradlew build or GitHub Actions).
