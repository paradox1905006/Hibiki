# Changelog

## 0.5.25
- GitHub auto-update (like VaultX): Settings > Updates has a manual "Check for updates" button and an automatic check toggle. When on, Hibiki checks the public GitHub repo every 3 hours and notifies when a newer release is available, with Update now (opens the release page in your browser) and Remind later (snoozes 3 hours). This version is the base: every future release will be offered to users of this version

## 0.5.24
- Up Next now opens scrolled to the current song (YouTube Music style): the next songs are below it, scrolling up shows the previous songs, instead of always starting from the top of the queue
- Miku, Teto and Neru background pose images recreated in pure anime manga-author style (clean lineart, cel shading) same pose, outfit and background, full-bleed with no border; exact same images quality-enhanced to 2048x5120 (2x upscale + detail sharpening, no color or style change) so zooming does not pixelate
- Miku and Teto launcher logos redrawn with Neru-style framing: straight front face, whole head, hair, headphone band and both cups inside the icon with background margin, no cropping by the launcher mask
- Selecting a folder in the side menu no longer shows a folder banner with a Clear button above the song list; the folder's songs just show, and clearing/changing the folder is done from the side menu

## 0.5.23
- Three new companions: Hatsune Miku, Kasane Teto and Akita Neru, with happy/shy/angry expressions, full-body pose art, Waifu Theme palettes, 30 greetings each, headphone logos and launcher icons. Face/logo crops are inset with padding so side hair is not cut off in circles

## 0.5.22
- Search bar auto-hides while scrolling down and comes back scrolling up (like VaultX), instead of staying sticky; always shown at the top, while typing, and while a search is active
- First install now asks where songs come from: choose a folder (only that folder's songs), allow all audio, or skip for now. Existing installs never see it
- Library source moved to the top of the side menu: All, Internal and SD card expand to their audio folders, tapping a folder shows only that folder's songs with a Material 3 checkmark on the selected folder, and the choice is remembered
- Sort icon in the top corner of the music list: name, date and size orders, remembered until changed (Recent keeps recency order). Date/size come from the scan, so existing libraries need one manual refresh for them to fill in

## 0.5.21
- Search bar is now sticky: scrolling a bit past the hero pins it to the top, so it stays visible however deep the library is scrolled instead of forcing a trip back to the top to search. Typing keeps results right below the pinned bar
- Playing a song found through search now queues the full library context in order, so the songs below it are Up Next (previously only the searched song(s) queued and playback ended). Popup Play uses the same queue
- Popup menus now always open in the same fixed place, centered in the visible area between the status/navigation bars, whichever song or button opened them (previously anchored to each row's 3-dot button, so the panel jumped around the screen). Height cap is the same for every opener; item list scrolls inside it
- Song popup menu no longer cut off at the bottom: card is clamped between the status/navigation bars, height-capped to the visible area, item list scrolls inside the cap, and dialog-origin offset is corrected (3rd song 3-dot menu fix)

## 0.5.20
- EQ verified against allEQ and the author's allEQ preset export, mismatches fixed: x5, Waifu X, cop, Bankai X, Hoco HC2 Bass and Hoco HC2 Loud Safe now carry the exact exported band gains (full precision), bass boost % and preamp, with virtualizer/loudness at 0 like allEQ (they previously added a little of both, and x5/cop/Loud Safe were missing). Imported .alleq presets no longer get invented virtualizer/loudness either. Manual preamp range widened to allEQ's -12 to +12 dB (0.5 dB steps)
- Manual Preamp slider in the equalizer Effects section (-12 to +12 dB in 0.5 dB steps, value shown), like allEQ's preamp fader. Presets already carried their own preamp (e.g. Bankai X -3 dB); now it can also be adjusted by hand. Moving it becomes an unsaved Custom edit with the usual Save/Discard flow, and it persists with saved Custom/user presets and export/import
- Equalizer now uses allEQ's chain same to same (credited in README): bass shelf folded into the band curve with allEQ's +15 dB ceiling, vocal-preservation boost, preamp-only gain staging, and allEQ's brickwall limiter (threshold -1.5 dBFS, ratio 15:1, attack 1.5 ms, release 35 ms) with lookahead, running in the PCM pipeline. Fixes torn/cracked vocals and bass on Bankai X: the old separate bass shelf stacked ~+16 dB of low end into a tanh soft clipper that saturated constantly
- Auto-refresh fully off: library list persists on disk, cold start shows the cached list instantly; rescan only by manual refresh button or full pull-to-refresh (150dp threshold)
- Final pre-build audit: QS tile contentDescription guarded for API 26-28
- SD card ejected no longer prunes SD playlist/favorite/recent entries; mounted-but-empty SD still prunes stale entries
- Player error skip only resumes playback if it was playing (paused restore stays paused)

## 0.5.19
- Deep audit fixes: master visualizer switch gates lock screen, bars clear/settle on pause and mute, speed affects preview/RGB, floating no double speed, BOX reaches full height, real neighbour blending
- QS tile restores persisted queue after process death; controller reconnect races fixed
- Refresh: playlist stale pruning in every mode, favorites protected from empty scans, pull-refresh coalesced with running scan, stale album/folder selection cleared, terms gate


## 0.5.18
- Visualizer is now symmetric: bass in the centre, mids/vocals moving outward, treble at both corners, mirrored left/right (previously bass-to-treble left-to-right, so only one side jumped).
- Spectral tilt compensation so treble corners actually move; faster attack so bars kick with the rhythm.
- Bar height scales with output volume (including Bluetooth absolute volume on most devices).
- Removed the centre envelope that suppressed edge bars on in-app, lock-screen and floating visualizers; settings preview is symmetric too.

## 0.5.17

- Library refresh on re-enter no longer clears the list or breaks
  playback: the old list stays visible during the scan and missing
  songs are removed only after it finishes. Duplicate auto-refresh
  triggers no longer stack overlapping scans, and favorites /
  playlist pruning is deferred while playing and moved off the
  main thread.
- Selected-folders mode with no folder chosen now falls back to
  All instead of showing 0 songs.
- QS / notification play keeps working after closing or
  backgrounding the app: the session stays alive while a queue
  exists, and a recreated service restores the persisted queue
  paused so play resumes the same song.

## 0.5.16

- Lock screen visualizer reliability: full-screen intent is now
  used on Android 13 and below too, and on Android 14+ the lock
  toggle offers the system grant screen instead of failing
  silently. Lock content respects system bar insets.
- Popup menu no-blur fallback (Android 11 / blur disabled) is
  more opaque with a stronger dim.
- Widget song titles can shrink further (6sp floor) so long
  names stay visible; hero greeting card can grow instead of
  clipping; lyrics sheet height adapts to short screens.
- Re-importing an EQ preset no longer overwrites the earlier
  imported copy; it gets a unique "(imported 2)" name.

## 0.5.15

- Re-audit fixes: lock screen plain lyrics can now fetch synced
  lyrics; fetched-but-unsaved lyrics survive toggling and warn on
  the lock screen; lock loading no longer sticks; lock layout
  shrinks on short/landscape screens so controls do not clip.
- Lyrics hardening: corrupt embedded tags can no longer crash
  loading, UTF-16/BOM .lrc files decode correctly, local lyrics
  are cached, and cancelled fetches no longer save afterwards.
- Synced lyrics auto-scroll pauses while you scroll manually and
  first/last lines can reach the highlight position.
- Playlist detail now supports pull-to-refresh; release builds
  warn loudly when signing falls back to the debug key.

## 0.5.14

- Lock screen lyrics: a Lyrics button on the lock screen shows
  synced lyrics without unlocking (local .lrc / saved / embedded,
  with online fetch when none exist); the toggle is remembered.
- YouTube Music style highlighting in player and lock screen:
  the current line is large, bold and bright, sung lines fade
  back, upcoming lines stay grey, with smooth auto-scroll.
  Tapping a synced line seeks to it.

## 0.5.13

- Deep-audit fixes: folder/mode change during a library scan is no
  longer dropped (and can no longer wipe favorites/recents);
  songs in a chosen folder no longer duplicate in All mode;
  stale source filter clears itself; removing a folder no longer
  deletes its playlist entries; audio permission is rechecked on
  resume; lyrics.ovh fallback now actually runs when LRCLIB
  search fails, and dash-suffix titles (Nightcore/Remix) search
  correctly; imported EQ "NaN" values can no longer poison the
  DSP, import no longer silently overwrites your presets, export
  no longer reports false success; a deleted/corrupt song is
  skipped instead of stalling the queue; end-of-song sleep
  survives widget queue-restore; scrub state resets on track
  change; visualizer analysis stops when disabled; duplicate
  refresh button removed; stale offline/terms text corrected.

## 0.5.12

- Library folders: pick exactly which folders Hibiki shows songs
  from. Settings and the side menu list each chosen folder with
  its full path, a "Selected folders only" toggle switches between
  all songs and only the chosen folders, and "Clear selection"
  removes every chosen folder. Selection persists across restarts
  and refresh (pull-to-refresh, button, resume) respects it.

## 0.5.11

- Library refresh: pull down on the library or tap the refresh
  button to rescan. Songs from deleted folders/files are removed
  (stale MediaStore rows are filtered out), favorites/recent
  counts and playlist entries for missing files are cleaned up,
  and the library also rescans automatically when Hibiki resumes.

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
