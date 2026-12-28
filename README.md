# Hibiki 響き

<p align="center"><img src="docs/icon.png" width="128" alt="Hibiki icon"></p>

An Android music player with a built-in equalizer, a calm
bottom-wave visualizer, your offline device library — and an
optional Online (YouTube Music) section. Hibiki means
"resonance" — let it resonate.

Hibiki is **fully free, with no premium tier**. Online playback is
**YouTube Music only**; offline playback is your device library and
your downloads.

**Version 0.5.74** · Package `com.dparadox.hibiki` · minSdk 26 · targetSdk 35

> Building with an AI model/agent? Read [AGENTS.md](AGENTS.md) first —
> release build, R8 on, and V1+V2+V3 signing are mandatory.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/online-home.png" width="240" alt="Online home"><br><b>Online</b><br>YouTube Music home, Waifu Theme</td>
    <td align="center"><img src="docs/screenshots/player-video.png" width="240" alt="Player, video mode"><br><b>Player</b><br>Audio/video switch, wave visualizer</td>
    <td align="center"><img src="docs/screenshots/lyrics.png" width="240" alt="Synced lyrics"><br><b>Lyrics</b><br>Synced, saved on device</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/library.png" width="240" alt="Library"><br><b>Library</b><br>Device songs and downloads</td>
    <td align="center"><img src="docs/screenshots/library-list.png" width="240" alt="Library song list"><br><b>Song list</b><br>Offline library</td>
    <td align="center"><img src="docs/screenshots/companion.png" width="240" alt="Companion picker"><br><b>Companion</b><br>Waifu Theme characters</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings.png" width="240" alt="Settings"><br><b>Settings</b><br>Companion, Stats, Appearance and more</td>
    <td align="center"><img src="docs/screenshots/lock-screen.png" width="240" alt="Lock screen player"><br><b>Lock screen</b><br>Player with visualizer</td>
    <td align="center"><img src="docs/screenshots/lock-lyrics.png" width="240" alt="Lock screen lyrics"><br><b>Lock lyrics</b><br>Synced lyrics on lock screen</td>
  </tr>
</table>

## Features

- **Search like YouTube Music**: suggestions while typing
  (debounced, so typing does not spam requests), and results in
  **Songs / Albums / Artists** tabs with exact matches first.
  Albums and artists open their own pages.
- **Stats** (Settings > Stats): listening time by day, week, month
  and year as graphs — audio vs video, in-app vs background, total
  listening time, most active day, and **Top 5 songs / Top 5
  artists**. Tap any graph bar to see that period's own stats.
- **Lyrics ready when you tap**: when an online song starts, its
  lyrics are fetched in the background, so opening the lyrics tab
  shows them right away with no waiting.
- **Resilient online playback**: several client profiles are tried
  with exact user-agent matching; a client that hits HTTP 403 or a
  bot-check is skipped for the rest of the session and playback
  recovers through another client instead of getting stuck. Seek
  uses progressive load-while-playing with a temporary cache that
  is deleted when the song ends.
- **JioSaavn last-resort fallback** (Settings > Library, on by
  default): only if a song cannot be fetched from YouTube at all,
  Hibiki looks for the same song on JioSaavn with a strict
  title/artist/duration match and shows a small popup while it
  plays from there. Weak matches are rejected rather than playing
  the wrong song. No account or API key is needed.
- **Logs** (Settings > Logs): timestamped success/failure events
  for playback, search, lyrics, downloads and sign-in, with
  **Copy all** and **Delete** — handy when reporting a problem.
  Secrets, cookies and signed URLs are never written to the log.
- **Downloads survive reinstall**: songs in `Download/Hibiki` are
  rescanned and adopted back into the library after a reinstall.
- **About shows the real version**: read automatically from the
  installed app info, never hardcoded.

- **Lyrics**: embedded lyrics, synced .lrc files, and optional
  in-app fetch saved with each song for offline use. Online
  songs fetch from YouTube Music first — the song's own source,
  synced when YouTube Music has timed lyrics — and LRCLIB is
  only tried when the source has none.
- **Now Playing art mode**: three modes in the 3-dot menu —
  Show thumbnail (the song's own art), Character face (the
  current waifu theme's face, tap to change expression), and
  Hide thumbnail (nothing at all, so the background waifu
  picture shows through). The same mode applies in the
  mini-player and on the lock screen.
- **Widgets**: four compact home-screen widgets (main, compact bar,
  square mini, waifu theme) with circular artwork/faces, previous,
  play/pause and next controls on every widget, two-line auto-sizing
  song titles, and background opacity in Settings.
- **Waifu Theme UI** (Settings > Companion): toggle to retheme the whole app after the selected companion - character palette, pose-art hero card, character-voice greeting, and a faint character background with adjustable opacity (0-40%). Auto mode follows the rotating companion.

- **First-launch Terms & Conditions**: a simple, cute terms screen
  on first open (your device library needs no account and plays
  without internet, the optional Online section, no data collection,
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
- **Online (YouTube Music, Metrolist style)**: the app opens to the
  Online tab when there is internet (Library when offline). Home
  shelves (Quick picks and more) and search come from YouTube Music,
  with the same waifu theme. Signing in is optional and uses your
  Google account inside YouTube Music's own web page (WebView cookie
  capture — there is no Gmail/OAuth login); signed-out browsing
  works as a **guest / temporary session** — the first browse call
  bootstraps a visitor id, no account needed, and the home shows
  playlist / album / mix cards you can tap to open, or Top songs
  when the home feed has no songs for the account. If YouTube
  answers a signed-in request as signed-out, the app says so and
  offers sign-in again or guest browsing instead of a blank
  "couldn't load". Home and search failures show the real reason
  (no connection, HTTP status, expired sign-in) and Retry really
  re-runs the load. Signed in, you can like / dislike / unlike tracks (state
  is kept across restarts), subscribe / unsubscribe to artists,
  create YouTube playlists, add tracks to them from a real playlist
  picker, open your YouTube playlists to remove tracks or delete
  them, and download audio for offline playback. Playing a track
  queues its whole shelf / search list as Up Next, and a queued
  Online track whose stream URL expired is re-resolved before it
  plays. Downloads live in the Library's Downloads corner and play
  offline; downloads show progress and can be cancelled. Online
  favourites and recents show in the Library's Favourites / Recent
  lists too. The landing tab follows connectivity: if the network
  drops or returns while the app is open, the home tab follows it
  (unless you picked a tab yourself).
- **Library corners**: Device and Downloads cards under the hero
  card. Tapping Device opens the current section (All / Favorites /
  Recent / playlist / album / folder — with the same sort order and
  search query) on a screen in the same task as the main window — no
  separate Recents entry, same songs, same player, same EQ and visualizer, same waifu pose
  background. Offline, the Online tab shows Downloads / Device first instead
  of an empty feed.
- **Equalizer & visualizer, same everywhere**: the EQ preset chip
  and visualizer switch (EqQuickBar) sit on the Online, Library,
  Downloads and Device-window screens, all driving the one built-in
  10-band DSP equalizer and the one bottom-wave visualizer — no
  second EQ anywhere. Now Playing keeps its Equalizer menu entry.
- **Background playback** via Media3 ExoPlayer + MediaSession service:
  media notification, lock-screen controls, queue next/previous,
  shuffle, repeat (off/all/one), seek bar, favorites and recents saved
  on device. Now Playing adds ±10s skip, an **Up Next queue** sheet
  (tap to jump, remove items), a three-dot menu (Play next / Add to
  queue / Favorite / Song info / Equalizer / **sleep timer**
  5/10/15 min, Custom, or end of this song) and queue editing
  through the Media3 timeline.
- **Back behavior**: closing Settings, Downloads or the Online
  login returns to the tab you were on when you opened it; back
  from any tab, and closing the Equalizer, returns to the landing
  (home) tab — Online when there is internet, Library when offline.
  On the home tab, the first back shows "Press back once more to
  exit" and a second back within 2 seconds exits.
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
  "Show visualizer anywhere"), **Stats** (above), **Lock screen** toggle, **Library**
  source (below), **Logs**, **Updates**, and About. All settings persist.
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
  visualizer). INTERNET permission is used to fetch lyrics when
  you ask (LRCLIB), to check GitHub for updates, and for the
  optional Online (YouTube Music) section — including its optional
  Google sign-in inside YouTube Music's own web page. The device
  library itself needs no account and sends nothing anywhere.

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

Hibiki is written for D.Paradox and builds on open-source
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
- **Metrolist** (GPL-3.0, https://github.com/MetrolistGroup/Metrolist) —
  the Online (YouTube Music) section: the Innertube protocol patterns
  (WEB_REMIX client, SAPISID-cookie session auth, like / subscribe /
  playlist-edit endpoints), the WebView sign-in flow, the
  AudioCacheManager download pattern (audio stream saved as-is, no
  transcoding), and Material 3 Expressive design inspiration for the
  Online home shelves. 0.5.35 followed Metrolist's login discipline
  (no cookie polling, no app-driven navigation); **0.5.38 forks
  Metrolist's login outright, with the user's explicit permission:
  OnlineLoginScreen is ported from Metrolist's LoginScreen.kt +
  LoginWebViewNavigation.kt (+ sanitizeDataSyncId), keeping the
  GPL-3.0 headers, adapted only to Hibiki's package, session store
  (OnlineAuthStore) and plain UI strings — no TV mode, no account
  picker (that needs InnertubeX, an external binary). The stream
  resolver strategy in 0.5.38 is also Metrolist's
  (DefaultStreamResolver.kt: parallel direct race with a 5 s direct
  window, 55 s overall cap, 64-entry stream cache, tokenless
  VISIONOS preferred) — but the player requests themselves stay
  Hibiki's own clean-room Innertube client on HttpURLConnection +
  org.json, because Metrolist's extractor lives in the external
  InnertubeX binary. **0.5.39 ports the maximum that can be
  ported without that binary, with the user's explicit demand:**
  AuthManager's validation shape (account-menu check, sessionIndex
  as the X-Goog-AuthUser value, SAPISID → __Secure-3PAPISID →
  __Secure-1PAPISID preference order), the finalizeLogin app
  restart after a verified sign-in, DefaultStreamResolver's
  failed-client exclusion (120 s TTL) + failure reporting from
  the player + single-flight dedup, and YouTubeAccountParser's
  activeAccountHeaderRenderer parse. Still NOT ported, honestly:
  the InnertubeX extractor itself (SABR streaming, PO-token
  attestation, signature decipher), the account picker /
  accounts list, the delegated (brand-page) session PageId, TV
  mode, and token login. The Online UI keeps Hibiki's own waifu
  theme. Thank you, Metrolist.
- **InterTune** (GPL-3.0, https://github.com/ItzSkyeYT/InterTune) —
  the 0.5.34 player chain: the VISIONOS client (Apple Vision Pro,
  client id 101, no proof-of-origin token, no signature
  deobfuscation) tried first for audio, with the 1.04 and Safari
  variants as fallbacks, then ANDROID, then WEB_REMIX with the
  account only when every anonymous way was refused ("Use my
  account to play" pattern), and the rule that audio is always
  asked signed-out first even while signed in. No InterTune code
  was copied: the client parameters and fallback order were read
  from InterTune's public docs (docs/403.md, FAQ) and
  YouTubeClient.kt on the web, and re-implemented in Hibiki's own
  Innertube client. Thank you, InterTune.
- **Shirabe** (GPL-3.0, https://github.com/saha-likhon/shirabe) — a
  Hibiki fork whose stream lessons came back upstream: exact
  user-agent matching for the resolving client, a wider client
  fallback list (iOS Producer, Samsung TV, Web Safari) and
  persisted visitorData reuse. Thank you, Shirabe.

## Online — known limits

- Using the Online section to access YouTube Music may violate
  YouTube's Terms of Service. You use it at your own risk; no
  reports of bans have been received for Metrolist, but that does
  not guarantee your account's safety. Signing in is optional.
- Playback and downloads only work for tracks YouTube serves with
  a direct audio URL (usually Opus/AAC). The player sends the
  current signatureTimestamp from base.js (0.5.31, live-verified):
  without it YouTube answers UNPLAYABLE with no formats at all.
  CORRECTION (0.5.33): ciphered-only tracks DO play now. When
  WEB_REMIX returns only ciphered formats, the player retries
  the same videoId with the ANDROID player client (20.10.38),
  which returns direct audio URLs for those tracks — live-probed
  2026-12-24 for ER DRIFT, the Avash episode and a direct track
  (all returned direct URLs, and a Range GET answered HTTP 206
  audio/mp4). No signature decipher or PO token is needed for
  this path. Only if BOTH clients answer ciphered-only does a
  track fail, and the app says so on the track.
  CORRECTION (0.5.34, InterTune lesson, live-probed 2026-12-24):
  VISIONOS (Apple Vision Pro, client id 101) is now tried FIRST,
  before ANDROID: with a fresh visitorData from the
  music.youtube.com homepage it returned direct audio URLs for
  ER DRIFT (5 formats), the Avash episode (5) and the direct
  track (2), and a Range GET on the first URL answered HTTP 206
  audio/mp4. Without any visitorData the same request answers
  LOGIN_REQUIRED ("Sign in to confirm you're not a bot"), so
  the player refreshes the visitorData from the homepage and
  retries once. The chain is VISIONOS 1.02 → VISIONOS 1.04 →
  VISIONOS Safari → ANDROID → WEB_REMIX (account, last resort).
- Sign-in is verified by YouTube's own answer: the app only
  claims "signed in" after a browse/player call comes back
  logged_in=1 with the captured session. If YouTube answers
  logged_in=0, the app says the sign-in was rejected and offers
  guest browsing instead of showing a signed-in hero over a
  guest home.
- The Online home is cached for 30 minutes per session, so
  switching between the Library and Online tabs does not
  re-fetch it; Retry, pull-to-refresh, sign-in/out and a
  rejected session reload it.
- Stream URLs expire: an Online track added to the queue may fail
  to resume after the app is killed and restored (a fresh queue
  re-resolves the next track before it plays, and downloaded tracks
  never expire). A track restored from a saved queue after process
  death still has its old URL and may fail once — re-tap it to
  re-resolve.
- The Online client is a minimal port, not the full Metrolist app:
  no Listen Together, casting, Last.fm scrobbling, Shazam, or
  Metrolist's KMP shared code — only the home/search,
  like, subscribe, playlist edits and audio downloads listed above.
  Like state shown in the UI is the locally persisted state (the
  server has no cheap per-track like-status endpoint for the web
  client); it is written only after a successful like call.
  Playlist edits (browse/edit_playlist, ACTION_ADD_VIDEO /
  ACTION_REMOVE_VIDEO) and the like/subscribe endpoints were
  verified against the public ytmusicapi protocol and Metrolist's
  repository patterns. Live-verified 2026-12-24 from this
  machine: a signed-out home browse and search both return
  HTTP 200 (home = playlist cards, search = track rows), and a
  playlist-card browse returns its tracks — the home/search
  parsing in this version is built on those real responses. A
  signed-in home has NOT been verified live yet (no account
  session was available here); if YouTube rejects the session,
  the app now detects the signed-out answer and says so.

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
