# Changelog

## 0.5.10

- Lyrics online fetch fixed: stronger title cleaning (Artist - Title, Official Video suffixes), extra LRCLIB search variants, relaxed matching, lyrics.ovh fallback source.

## 0.5.9

- Character logos replaced with the approved straight front-face
  designs, both headphone cups visible, fitted in the safe zone.

## 0.5.8

- Approved character headphone logos added as in-app logos and
  launcher icons, fitted inside the adaptive-icon safe zone so the
  whole head and headphones stay visible.

## 0.5.7

- Widgets: album art, companion faces, upcoming thumbnails and the
  Waifu pose are circular, never square or boxy.
- Every widget now has previous, play/pause and next controls.
- Song titles use two lines with auto-sizing text and layouts give
  the title priority, so names stay visible at small widget sizes.
- Widget minimum/resize sizes updated to prevent clipped controls.

## 0.5.6

- Popup menus now use real system backdrop blur on Android 12+
  (dim and gradient scrim fallback on older Android or when
  cross-window blur is disabled).
- Per-character headphone logos for all 8 companions: in-app logo
  follows the character, and Settings can switch the launcher
  icon (with a home-screen shortcut warning).
- Shinobu faces at 1024px, sharper in large art and lock screen.
- Widgets restore the persisted queue, position, shuffle and
  repeat after process death; widget shows the saved queue paused.

## 0.5.5

- Re-check fixes: saved Custom EQ effects survive preset changes;
  preset/import while unsaved asks Save or Discard; EQ curve drag
  locks to the starting band.
- Lyrics: pick a .lrc file in-app, fetch race guard, scroll back
  to top, stricter unknown-artist matching.
- Hero greetings rotate with Waifu Theme on or off; song popup
  shows format and fresher metadata; playlist popup header.
- Lock screen hide-art stays in sync and no-art songs show the
  companion face; Waifu widget face-centred crop, widget resize
  floors, upcoming de-duplication.
- Settings visualizer color controls explain Waifu Theme color;
  drawer button stays pinned.

## 0.5.4

- Visualizer: Auto RGB cycling now only applies in the main theme. With Waifu Theme UI on, the visualizer (in-app, floating, lock screen) stays fixed to the selected character's theme color.


## 0.5.3

- Deep re-check fixes: 240 unique companion greetings (30 each),
  sleep timer now lives in the playback service and survives
  closing the app UI, widget upcoming thumbnails and live progress,
  Waifu widget face crop and opacity direction fixed.
- Lyrics: synced lyrics win over plain ones, re-fetch/remove saved
  lyrics, stricter LRCLIB matching so wrong lyrics are not saved.
- Popup menus flip/clamp on screen, header stays visible; drawer
  swipe conflicts removed; full Waifu color scheme; EQ unsaved
  guard on every exit path, Reset confirmation, curve drag slop.
- Lock screen no longer keeps the screen on forever.

## 0.5.2

- Shinobu companion faces regenerated: sharp, face-centered and
  circle-safe, no blurred fill.
- Hiding album art now leaves the same empty space; player and
  lock-screen controls stay exactly in place. Lock screen mirrors
  the hide-art setting.
- Lock screen shows the companion face for songs without a
  thumbnail, same as the player, instead of a music note.
- Popup menus redesigned: theme-tinted translucent panel, large
  curved corners and accent icon chips on every three-dot menu.

## 0.5.1

- Leaving the equalizer via the bottom Library tab now asks
  Save/Discard for unsaved Custom edits, same as back/close.

## 0.5.0

- Lyrics: embedded lyrics and synced .lrc support, lyrics button in
  Now Playing, and optional in-app fetch from LRCLIB (free source)
  saved with the song for offline use. INTERNET permission is used
  only when you tap fetch.
- Hide or show the Now Playing album-art card from the three-dot menu.
- 30 cute greeting lines per character, rotating every minute.
- Equalizer: bigger compact curve graph with draggable band dots;
  editing a preset becomes Custom (unsaved), leaving asks Save or
  Discard, and saved Custom can be reset. Manual Bass, Loudness and
  Virtualizer changes are now clearly audible.
- Lock screen follows the Waifu Theme character, colors and face
  fallback. Top and bottom bars are transparent and matching.
- Drawer opens with a left-edge swipe as well as the menu button.
- Song three-dot popup redesigned: theme-matching translucent curved
  panel with size, bitrate, sample rate and album metadata.
- Sleep timer: 5/10/15 minutes, custom time, or end of this song.
- Four home-screen widgets (main with favorite, play, next, upcoming
  and progress; compact bar; square mini; waifu theme), with widget
  background opacity in Settings.
- Shinobu face crop fixed; in-app logo follows the character.

## 0.4.3

- Songs without thumbnail now show the selected companion character face in Now Playing (tap it to cycle happy, shy and angry expressions), and in the song list and mini-player placeholders. Real album art still shows whenever a song has it.

## 0.4.2

- Fixed the hero card growing huge on the home screen; it is now a compact fixed height like the prototype, with the character pose art cropped to the right side.

## 0.4.1

- AMOLED stays true black in Waifu Theme UI mode.

## 0.4.0
- Waifu Theme UI: Settings > Companion toggle rethemes the whole app
  to the selected character (Auto follows rotation), prototype hero
  card with pose art and character-voice greeting, faint character
  background with user opacity slider (0-40%).

## 0.3.5

- Library scroll position is preserved: returning from Now Playing,
  Settings or Equalizer goes back to the exact place in the music
  list (search, filter, album, folder and playlist context included)
  instead of jumping to the top. Changing search or filter still
  starts the new list at the top.

## 0.3.4

- Companion faces re-cropped face-centered so every character fits the
  circular Settings tiles and greeting card.
- Side drawer reordered: Folders first, then Albums, then Playlists,
  with Library source at the bottom.

## 0.3.3

- Waifu X, Bankai X and Hoco HC2 Bass presets set to the exact values
  from the author's allEQ export; no preset uses extreme bass anymore.
- Anime OST retuned moderately for earphones and Bluetooth speakers.
- Per-preset preamp, softer DSP limiting, and `.alleq` preset import.

## 0.3.2

- R8 enabled for release builds (minify + shrink resources) with keep
  rules. Debug builds stay unminified.

## 0.3.1

- Companion expressions: happy, shy and angry faces that follow the
  time of day; tapping the greeting face cycles expressions.

## 0.3.0

- Companion characters with Auto rotation or a pinned character,
  kawaii time-based greetings, and a first-launch Terms screen.

## 0.2.0

- Equalizer bands always visible, preset import/export, lock-screen
  seek, floating visualizer, themes (Light / Dark / AMOLED /
  Liquid Glass), library source selection and offline playlists.

## 0.1.x

- First builds: Media3 playback, library, search, favorites, recent,
  built-in equalizer, bottom-wave visualizer, lock-screen visualizer
  and Quick Settings tile.
