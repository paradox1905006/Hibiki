# Hibiki 響き

<p align="center"><img src="docs/icon.png" width="128" alt="Hibiki icon"></p>

An offline-first Android music player with a built-in equalizer and a calm
bottom-wave visualizer. Hibiki means "resonance" — let it resonate.

**Version 0.5.24** · Package `com.dparadox.hibiki` · minSdk 26 · targetSdk 35

## Screenshots

| Home | Drawer | Companion |
|---|---|---|
| ![Home](docs/screenshots/screenshot-1.png) | ![Drawer](docs/screenshots/screenshot-2.png) | ![Companion](docs/screenshots/screenshot-3.png) |

| Visualizer | Now Playing | Lock Screen |
|---|---|---|
| ![Visualizer](docs/screenshots/screenshot-4.png) | ![Now Playing](docs/screenshots/screenshot-5.png) | ![Lock Screen](docs/screenshots/screenshot-6.png) |

## Features

- **Lyrics**: embedded lyrics, synced .lrc files, and optional
  in-app fetch from LRCLIB saved with each song for offline use.
- **Widgets**: four compact home-screen widgets (main, compact bar,
  square mini, waifu theme) with circular artwork/faces, previous,
  play/pause and next controls on every widget, two-line auto-sizing
  song titles, and background opacity in Settings.
- **Waifu Theme UI** (Settings > Companion): toggle to retheme the whole app after the selected companion - character palette, pose-art hero card, character-voice greeting, and a faint character background with adjustable opacity (0-40%). Auto mode follows the rotating companion.

- **First-launch Terms & Conditions**: a simple, cute terms screen
  on first open (offline-first, no data collection,
  your music stays on your phone, permissions explained, use at
  your own responsibility, GPL-3.0 open source). Accepting is
  remembered; the terms can be re-read anytime in
  Settings > About > Terms & Conditions.
- **Kawaii time-based greeting** in the hero card: cute greetings
  that change with the time of day (late night, early morning,
  morning, afternoon, evening, night, almost midnight), a few
  variants per slot, stable for the day.
- **Companion character**: a cute anime face greets you beside the
  hero greeting (gentle float/tilt animation, no emojis anywhere
  in the app), and also appears in the drawer header, on the
  terms welcome screen and in empty states. Choose in
  Settings > Companion: **Auto** (rotates automatically every few
  minutes) or pin one character - Nezuko Kamado, Mitsuri Kanroji,
  Shinobu Kocho (Demon Slayer), Hinata Hyuga (Naruto),
  Marin Kitagawa (My Dress-Up Darling), Roxy Migurdia
  (Mushoku Tensei), Rem or Ram (Re:Zero), Hatsune Miku or
  Akita Neru (Vocaloid), or Kasane Teto (UTAU). The profile card shows
  the current face, name and series; the choice is remembered.
  Each companion has **happy, shy and angry expressions** that
  follow the time of day (happy in the day, shy in the evening,
  angry pout late at night); tapping the greeting face cycles
  expressions for fun.

- **Offline library** from MediaStore: song list with album art, search,
  All / Favorites / Recent filters, balanced hero card with now-playing.
  Each song has a three-dot menu: Play, Play next, Add to queue,
  Favorite, Song info.
- **Background playback** via Media3 ExoPlayer + MediaSession service:
  media notification, lock-screen controls, queue next/previous,
  shuffle, repeat (off/all/one), seek bar, favorites and recents saved
  on device. Now Playing adds ±10s skip, an **Up Next queue** sheet
  (tap to jump, remove items), a three-dot menu (Play next / Add to
  queue / Favorite / Song info / Equalizer / **sleep timer**
  5/10/15 min, Custom, or end of this song) and queue editing
  through the Media3 timeline.
- **Back behavior**: back from Now Playing, Settings or Equalizer
  returns to the music list first; on the list, the first back shows
  "Press back once more to exit" and a second back within 2 seconds
  exits.
- **Built-in equalizer** (allEQ chain, credited below): the
  equalizer curve, bass-shelf ceiling, vocal preservation and
  brickwall limiter follow allEQ's DynamicsEngine same to same,
  running as a 10-band DSP EQ (31 Hz - 16 kHz) inside the player's
  PCM pipeline instead of Android DynamicsProcessing, so it is
  audible on every device - some phones silently ignore Android's
  audiofx session effects. Band sliders **always show** with Hz and
  dB. Preloaded presets - Flat, **Anime OST** (openings/OST),
  **x5**, **Waifu X** (kawaii/Japanese cute songs, sweet vocals),
  **cop**, **Bankai X** (strong bass),
  **Hoco HC2 Bass**, **Hoco HC2 Loud Safe**, Bass, Vocal, Pop, Rock, Hip Hop,
  EDM, Jazz, Lo-fi, Night - each shows a short description of what
  it is for, and selecting one also auto-tunes preamp, bass boost,
  virtualizer and loudness to match. A manual **preamp slider**
  (-12 to +12 dB, like allEQ's) sits with the effects; moving it
  away from a preset becomes an unsaved Custom edit. Moving any band or effect
  switches to Custom (saved automatically); you can also **save
  your own named presets** and delete them. **Preset export/import
  as JSON** (bands + effects + description) through the system file
  picker, and **allEQ `.alleq` preset packs can be imported**
  directly. x5, Waifu X, cop, Bankai X, Hoco HC2 Bass and Hoco HC2
  Loud Safe are the author's own allEQ export same to same
  (bands, bass boost %, preamp; no added virtualizer/loudness,
  because allEQ presets have none), so they give the same
  result as in allEQ on earphones and Bluetooth speakers.
  The Equalizer tab is EQ-only.
- **Settings screen** (gear icon, top corner): everything else lives
  there, in sections - **Companion** (character selector, above),
  **Appearance** (Light / Dark / **AMOLED**
  true-black theme, **Liquid Glass** translucent cards with an
  animated sheen), **Visualizer** (on/off, Beam/Box style, static
  color or Auto RGB, size and speed sliders, live preview, and
  "Show visualizer anywhere"), **Lock screen** toggle, **Library**
  source (below), and About. All settings persist.
- **Library source selection** (Settings > Library): **All**,
  **Internal storage only**, **SD card only**, or **specific
  folder(s)** picked with the system folder picker (SAF
  `OpenDocumentTree`, read permission persisted across restarts;
  subfolders scanned, depth/count capped). Only songs from the
  selected source appear and play. Internal vs SD is decided by the
  MediaStore volume name (Android 10+; path fallback on older).
  With **All**, section chips (All sources / Internal / SD card /
  each folder, with counts) appear above the song list. Folder songs
  get title/artist/duration from file metadata when available,
  otherwise the file name. Note: a very large folder can take a
  while to scan the first time.
- **Playlists** (offline): create, rename and delete playlists from
  the library screen; add songs from any song's three-dot menu or
  the Now Playing menu; open a playlist to play it all, tap a song,
  or remove songs. Stored locally as JSON (song URI + title
  snapshot, so folder songs work too). If a song file is later
  deleted or its folder permission revoked, that entry simply will
  not play until the file is back.
- **Bottom wave visualizer on every screen** while playing (library,
  equalizer, settings, now playing, lock screen) unless turned off in
  Settings: bars along the bottom edge (no circle), driven by a
  **real FFT tap** of the player's own PCM stream through a
  pass-through `AudioProcessor` - no microphone permission needed.
  **Beam** (one long smooth bar per band) or **Box / Cube** (stacked
  LED-style boxes); static color or **Auto RGB**; size and
  bounce-speed sliders apply in-app, on the lock screen and floating.
- **Floating visualizer anywhere** (opt-in, Settings > Visualizer):
  draws the wave over other apps while music plays, locked to the
  bottom of the screen. It hides while Hibiki itself is open (the
  in-app wave covers that), when paused, and on the lock screen.
  The overlay is **fully non-touchable** - touches pass straight
  through to the app and navigation buttons below, so tapping the
  wave never opens Hibiki by accident. Needs Android's "Display
  over other apps" (`SYSTEM_ALERT_WINDOW`) permission - Hibiki
  explains first, then opens the system permission screen; nothing
  is drawn without it.
- **Side drawer** (swipe from the left edge or the menu button),
  in order: **folders** first, then albums, then playlists
  (create/rename/delete), with library source at the bottom.
  Folders are grouped
  file-manager style under **Internal storage** and **SD card**
  (folder name, path and song count - tapping a folder shows only
  that folder's songs; it never browses non-music files), and
  library source selection.
- **Quick Settings tile**: add Hibiki from the Quick Settings edit
  panel. The tile shows playing/paused state (and the song title while
  playing); tap toggles play/pause without opening the app, long-press
  opens Hibiki. If nothing is loaded yet, tap opens the app so you can
  pick a song. (TileService, API 24+; Hibiki minSdk is 26.)
- **Material 3 design**: dynamic color (Light/Dark), AMOLED true
  black, optional Liquid Glass, spring animations, animated
  play/pause and screen transitions, marquee titles, mini-player,
  kawaii headphone launcher icon.
- **Lock screen visualizer**: while music plays, locking the phone
  shows an ambient screen over the keyguard - album art, title/artist,
  **draggable seek bar with position/duration**, ±10s, play/pause +
  next/previous and the same bottom-wave FFT visualizer. Toggle:
  Settings > Lock screen > "Lock screen visualizer" (default ON). It
  uses `showWhenLocked`, so it displays over a secure PIN/pattern
  lock without unlocking the phone. Honest limits: Android restricts
  background activity starts, so Hibiki also posts a
  full-screen-intent notification; on Android 14+ that permission is
  only auto-granted to calling/alarm apps - if the visualizer does
  not appear, grant it in system Settings > Apps > Hibiki >
  Full-screen notifications (wording varies by OEM). Some OEM battery
  savers may also block it.
- **Permissions, plainly**: music access (library), notifications
  (playback controls), full-screen intent (lock visualizer), and -
  only if you turn it on - display over other apps (floating
  visualizer). INTERNET permission is used only when you tap
  Fetch lyrics (LRCLIB); otherwise nothing leaves the phone.
  No accounts, no tracking.

## Build

Open the project in Android Studio (AGP 8.5.2, Kotlin 2.0.20,
Compose BOM 2024.09.03, Media3 1.4.1, Gradle 8.7 wrapper included) and
run, or:

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

### Signing (V1 + V2 + V3)

Debug and release signing both enable **V1, V2 and V3 signing together** so strict
installers accept the APK. To sign with your own keystore, create
`keystore.properties` in the project root:

```properties
storeFile=../mykeystore.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without that file, release builds fall back to the debug key so the APK
still installs for testing. Never commit your keystore or passwords.

## Credits

Hibiki is written for D.Paradox and builds on two open-source
projects:

- **Lune** — Compose music player: structure, animation feel and
  signing-fallback ideas (inspiration only).
- **allEQ** (GPL-3.0) — the equalizer system: the effective-curve
  calculation (bass shelf folded into the bands with its +15 dB
  ceiling, vocal-preservation boost) and the brickwall limiter
  parameters (threshold -1.5 dBFS, ratio 15:1, attack 1.5 ms,
  release 35 ms) are adapted from allEQ's DynamicsEngine, and
  x5 / Waifu X / cop / Bankai X / Hoco HC2 Bass / Hoco HC2
  Loud Safe use the author's own allEQ preset values. Thank you, allEQ.

## License

GPL-3.0 — see [LICENSE](LICENSE).

## Release build

R8 is enabled for release builds (minify + shrink resources) with keep
rules in `app/proguard-rules.pro`. Debug builds stay unminified.
Always test a release APK before publishing.

## Private release signing from environment variables

The build also accepts `HIBIKI_KEYSTORE` (absolute keystore path),
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`. These take precedence
over `keystore.properties`. Supply passwords privately; do not commit them.

```bash
export HIBIKI_KEYSTORE="/absolute/path/to/mykeystore"
export KEY_ALIAS="key0"
read -rs -p "Keystore password: " KEYSTORE_PASSWORD; echo
export KEYSTORE_PASSWORD
read -rs -p "Key password: " KEY_PASSWORD; echo
export KEY_PASSWORD
./gradlew :app:assembleRelease --no-daemon --max-workers=2
```

V1, V2, and V3 are enabled. Because the app requires Android 8 (API 26),
verify V1 explicitly using the verifier's older-platform override:

```bash
apksigner verify --min-sdk-version 21 --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

This verification override does not change the app's minimum Android version.
