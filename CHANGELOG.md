# Changelog

## 0.5.75
- Ciphered-only tracks: every client profile is now genuinely tried (v104/Safari, extra profiles, blacklisted clients last) with a per-client outcome log line; muxed-format fallback when audio-only formats are ciphered.
- Fixed re-resolve looping on the failed web client without trying other clients.
- JioSaavn fallback: romaji/English title variants; karaoke/cover/guide-vocal matches rejected.

## 0.5.74

- JioSaavn last-resort fallback: when a song cannot be fetched from YouTube Music at all (every stream client failed), Hibiki now looks for the same song on JioSaavn and plays it from there instead of skipping, with a short popup saying so. Matching is strict (title, artist and duration), so a weak match is never played. Can be turned off in Settings > Library.
- Search suggestions while typing, from YouTube Music, with tap-to-search.
- Stats now shows Top 5 songs and Top 5 artists, and play counting is fixed: a play counts after the song genuinely plays for a few seconds (never on resolve/retry), and replaying a song counts again instead of staying at 1 play forever.
- Search relevance: the exact searched song, album or artist now comes first. User-upload results are no longer dropped, rows in unfamiliar shelf shapes are collected instead of lost, and the artist name no longer shows the row kind ("Song"/"Video").

## 0.5.73

- Media fetches now wear the exact user agent of the client that resolved the link (the VISIONOS variants used to share one), on every path: playback, video and downloads.
- Four more paced fallback client profiles (iOS Producer iPhone/iPad, Samsung TV, Web Safari) join the stream chain with the same session-blacklist rules.
- A refreshed visitorData is now saved and reused across restarts instead of being fetched again every session.

## 0.5.72

- Deep audit fixes: the buffering watchdog now measures real buffered progress (it could reset its own timer forever when a few seconds were already buffered, leaving a stuck song loading), and the resolved-stream cache eviction on a 403 now uses the same lock as cache reads/writes.

## 0.5.71

- A refused stream (HTTP 403) is no longer retried over and over at the same byte: the player now stops that load immediately, blacklists the client for the session, and re-resolves the song through a working client. Queued songs already resolved through a blacklisted client are swapped to a fresh link before they start.

## 0.5.70

- Final stream tuning from real logs: the reliable VISIONOS client gets a longer head start, the bot-checked VR client no longer joins every opening race (it is a paced fallback now), and the extra client profiles also run when the main clients answer with an HTTP error instead of giving up early. Fewer parallel requests means fewer robot checks and throttled first fetches.
- The buffering watchdog now re-resolves after 12 seconds without progress (counting buffered progress too) instead of leaving a song stuck for 20.
- Up Next preparation and lyrics prefetch no longer compete with the tapped song's first fetch; temporary speed-check toasts removed.

## 0.5.69

- Six more stream client profiles (iOS, Android Music, TV embedded, TV, Web Creator, Web) join as paced fallbacks when the main clients fail, each a full client identity with matching user agent. A profile that is bot-checked or whose media fetch is refused (HTTP 403) is blacklisted for the session, so the next song goes straight to a working client.
- Stream requests reuse connections (keep-alive) instead of opening a fresh one every resolve.

## 0.5.68

- A stream client whose media fetch is refused (HTTP 403) is now blacklisted for the rest of the session: resolve, preload and the stream cache all skip it, its cached URLs are evicted, and the reliable VISIONOS client gets a head start in every resolve. No more repeated 403 at the same byte.
- A song whose stream fails mid-playback now keeps re-resolving in place at the same position until all retries are spent, instead of pausing and silently shifting to the next song after one failed re-resolve. Skipping only happens after every retry fails, with a clear message.
- Settings > About now shows the installed app version automatically instead of a hardcoded old version.

## 0.5.66

- The ANDROID_VR stream client is skipped for the rest of the session after its first bot-check refusal, instead of failing in every resolve and filling the log.
- Queue songs resolve at a gentler pace so preparing Up Next no longer hammers YouTube while the tapped song is loading, and duplicate resolves for the same song always share one request.
- Logs now show the real reason a stream fetch failed (HTTP status, byte position, client) and the player error behind each re-resolve.

## 0.5.65

- Online songs stuck loading at 0:00: the media fetch now uses the resolving client's user agent, hanging fetches time out in seconds, a 20-second buffering watchdog re-resolves with a different client (new ANDROID_VR fallback added), and a clear message shows if every retry fails instead of an endless spinner.
- New Settings > Logs page: timestamped app events (stream resolve per client, playback retries, search, lyrics, downloads, sign-in), kept across restarts, with Copy all and Delete. Secrets are redacted before storing.

## 0.5.64

- Tapping a Stats graph bar no longer shows a pale box behind the column.

## 0.5.63

- Search tabs no longer show the previous search's albums or artists, switching tabs does not reload, and offline or failed searches say so instead of showing an empty list.
- Lyrics prefetch retries on the next play if it failed (for example offline at song start) and skips the network when synced lyrics are already saved.
- Reinstall download recovery runs in the background and a deleted download can no longer come back on the next start.

## 0.5.62

- Search results now come in Songs, Albums and Artists tabs, like YouTube Music. Tapping an album or artist opens its page.
- Lyrics for an online song are fetched in the background as soon as it starts playing, so they are ready the moment you open Lyrics.
- Stats graph bars are tappable: tap a day, week, month or year to see that period's listening detail.
- Search bars are lighter and see-through, so the waifu background shows through.
- Downloads in the Download/Hibiki folder are picked up again after a reinstall.

## 0.5.61

- Seek forward holds on the same song much longer instead of skipping to the next: the stream cache key now follows the exact format, so a re-resolved stream never mixes with cached ranges of a different format; the in-place retry budget refills after the song plays steadily, with more attempts and faster recovery from a dead stream URL.
- Stats hero card is compact again, so the graphs and totals are visible right below it.

## 0.5.60

- Seek forward no longer skips the song: streamed songs load ahead while playing into a temporary cache (deleted when the song ends), failed ranges retry in place, and a dead stream is re-resolved up to three times at the same position before giving up.
- New Stats page in Settings: listening time by day, week, month and year with graphs, audio/video and in-app/background totals, most active day and most played song. Counting starts with this update.
- Video button no longer greys out after the audio loads when the song does have a video.
- A momentary audio-focus interruption no longer leaves the song paused forever; playback resumes by itself when nothing else is using audio.

## 0.5.59

- Playback fix release.

## 0.5.58

- Full screen video: double tap left or right to skip 10 seconds.

## 0.5.57

- White borders trimmed from waifu artwork; lock screen lyrics fit; Up Next shows only upcoming songs.

## 0.5.56

- Removed songs stay counted and greyed; full screen swipe for volume and brightness.

## 0.5.55

- Download progress in app and notification permission; one playlist box with already-added ticks.

## 0.5.54

- Download 403 fix; timed lyrics preferred, translate removed, see-through sheet on Waifu theme; player Add to playlist uses YouTube playlists.

## 0.5.53

- Audio or video download; new lyrics sheet; sign-in welcome page; removed songs shown grey.

## 0.5.52

- Fresh lyrics for streamed songs; search shows YouTube Music top result; playing mark in lists; themed sort menu.

## 0.5.51

- Audio/video switch is one atomic change; full screen rebuilds after rotation.

## 0.5.50

- Fixed video dropping back to audio after loading.

## 0.5.49

- Seeking into a part not loaded yet shows a loading ring; a failed stream resumes at the same position.
- Search lists songs only (music videos, episodes and Shorts removed).
- Video button greys out when a song has no video.
- Bigger video with rounded corners.
- A playing video continues on the lock screen.
- Full screen video, with quality and speed settings in and out of full screen.
- YouTube Music song links now load; links reuse the running app.

## 0.5.48

- Video requests sent signed-out; video button stays active and shows the reason on failure.

## 0.5.47

- Video playback reworked; switch centred; Google account photo.

## 0.5.46

- Audio/video switch is now a pill at the top of the player.

## 0.5.45

- Loading spinner while buffering; search returns songs only; audio/video switch; thumbnail mode only in Now Playing; YouTube Music links.

## 0.5.44

- Faster online start (ranged streaming, shorter start buffer), temporary load-time toasts.

## Unreleased

- Online song menu: Play next, Add to queue; playlists continue from the tapped song.
- Online: pull to refresh and a refresh icon; playlist changes show at once.
- Playlists load every page (not only the first ~100 songs).
- Like and dislike on the player; downloads saved only in Download/Hibiki (played from there); lyrics fetched on play.
- Lock screen player: waifu background on top, controls at the bottom; works with the visualizer off.
- Lock screen player now starts at screen off; online thumbnails restored; duplicate Your Library entries removed; compact action row on the player.
- Online home: Library and Downloads on top, recent grid, suggestion shelves; EQ/visualizer bar removed from list screens.
- Downloads are saved as M4A when available.
- Faster ranged downloads with a progress notification; player opens over Downloads; back gesture matches the Downloads arrow.
- Your Library: liked albums, liked videos and uploads.
- Online tab keeps its open view and scroll position; back no longer exits from inside it.
- Fixed online retry crash (player read off the main thread).
- Device songs no longer borrow album-level artwork from another song.
- Pending lock-screen full-screen notification is cancelled on unlock and screen off.
- Library search: keyboard closes on tapping a song.

## 0.5.41 — play-one-more-song crash guards, Liked Music count, Library back rule, crash report popup

- CRASH GUARDS (no single certain cause was found in code — the play
  path is already heavily guarded; the holes below are the real
  unguarded spots on the second-tap path, and each now fails safe
  instead of killing the app): playOnlineTrack's launch had no
  catch-all, so any throw escaped the composition scope uncaught;
  MediaController calls in PlayerController.runOrQueue could throw
  IllegalStateException when the session dropped between the
  isConnected check and the call, and refresh()/refreshPosition()
  read the controller unguarded (getMediaItemAt can throw when the
  timeline shifts mid-read while a second tap replaces the queue);
  the stream-expiry re-resolve LaunchedEffect and the PlaybackService
  in-place retry both called streamUrl unguarded. All five spots now
  catch (CancellationException still rethrows) and fall back to a
  toast / skip / last-good-state instead of a crash.
- LIKED MUSIC COUNT — the FEmusic_liked_playlists tile for Liked
  Music carries no track count in its subtitle, so "Your playlists"
  showed "0 tracks" while opening it listed every liked song. The LM
  entry is now patched with the real count from the playlist itself
  (one browse, only while the stored count is 0, cache kept in
  step), the open-playlist patch reuses the already-loaded tracks,
  and the detail header shows the loaded track count when the stored
  count is 0. No other playlist, loading, or ordering changed.
- BACK BUTTON — back from inside the Online tab now walks its own
  sub-views first (browse tile, open playlist, Your Library, search)
  via a back-stack bridge into MainActivity's BackHandler; back from
  anywhere in Library (library, Downloads, Settings) goes to the
  Online section when data/WiFi is on, or opens the device Downloads
  section when offline — and a further back from Downloads opened
  that way exits with the existing double-press confirm instead of
  looping to Library.
- CRASH REPORT POPUP (new) — a global uncaught-exception handler
  (HibikiApp, installed before anything else runs) saves a report
  to app-private storage before the process dies: time, app version,
  device, thread, what was playing, full stack trace with causes.
  The next launch shows it immediately in a popup with one-tap Copy
  (clipboard), Dismiss and Clear (both delete the saved report so it
  shows once).

## 0.5.40 — SERIOUS final pass: the SAPISIDHASH origin fix, instant tap-to-play, full library pages

- SIGN-IN REJECTED — ROOT CAUSE FOUND IN CODE (independent audit
  vs Metrolist/InterTune lineage, 2026-12-24): Hibiki's
  SAPISIDHASH was computed as SHA-1("<seconds> <SAPISID>") with
  NO origin. The public spec (ytmusicapi / InterTune's
  InnerTube.kt) is SHA-1("<seconds> <SAPISID>
  https://music.youtube.com") — without the origin the hash can
  never match what YouTube computes, so EVERY authenticated call
  (account menu, browse, player) was treated as unauthenticated
  and answered logged_in=0, while signed-out calls worked fine.
  That is exactly the reported symptom. Fixed: the origin is now
  in the hash, the hash is built from the PLAIN SAPISID cookie
  only (a __Secure-3PAPISID value is not a SAPISID), and the
  Authorization header now carries all three schemes
  (SAPISIDHASH + SAPISID1PHASH + SAPISID3PHASH), like the
  lineage code. Second auth bug fixed in the same pass: the
  request body sent a "dataSyncId" field that does not exist —
  the account identity goes in "user.onBehalfOfUser" (only when
  signed in). Also added: X-Origin + X-YouTube-Client-Name /
  X-YouTube-Client-Version headers on every call, cookie
  sanitization at save (last value per name wins), and the
  ANDROID player attempt now sends its own app UA instead of
  the desktop-Chrome UA.
- TAP-TO-PLAY: (1) generation re-check AFTER the resolve returns
  — a slow tap A could finish after a fast tap B had started
  and steal playback back to A. (2) In-place player retry cap
  raised 6 s → 30 s (the old cap was shorter than a slow
  resolve, so the retry expired and the player skipped to the
  next song). (3) Single-flight waiters now time out at 55 s
  instead of hanging forever. Timed live probes with the exact
  app requests, 2026-12-24: VISIONOS 0.28–0.72 s / ANDROID
  0.31–0.63 s to direct audio for ER DRIFT, Avash, Fairytale
  (5–6 direct audio URLs each, Range GET HTTP 206 audio/mp4);
  Santa Tell Me answers LOGIN_REQUIRED on VISIONOS without
  fresh visitorData but OK on ANDROID in 0.31 s (6 direct audio
  URLs) — the parallel race is what makes this track play.
- LIBRARY: playlists now follow shelf continuations (up to 4
  pages) — Liked Music and long playlists used to stop at the
  first page and silently lose the rest. Still NOT ported,
  honestly: Liked videos / Liked albums / uploads endpoints and
  the account picker / brand-page (PageId) session — those need
  InnertubeX's accounts-list code.
- INNERTUBEX DECISION (user-authorized, investigated 2026-12-24):
  NOT added in this version. Metrolist 14.2.0 pins
  innertubex@1956379e0a4518760b667e673e5ab60460314842 (JitPack),
  but it would NOT fix sign-in (it only consumes cookies — the
  WebView capture stays Hibiki's), and wiring it needs Ktor +
  kotlinx-serialization + a Kotlin 2.5.0 plugin upgrade (Hibiki
  is on Kotlin 2.0.20 with no Ktor at all) plus Metrolist's
  BotGuard poToken minter for full parity — none of that can be
  verified without a Gradle build, and an unverified dependency
  + toolchain upgrade is exactly how a build breaks. The
  VISIONOS/ANDROID chain already returns direct audio for every
  probed track, so the extractor is not the blocker. This stays
  a separate, build-verified step.
- NOT VERIFIED LIVE HERE (no Java/Android SDK — no Gradle build
  was run; no real Google account was available): the signed-in
  end-to-end (account-menu verification, restart, signed-in
  library) and in-app tap timing. The auth fix is proven
  against the public SAPISIDHASH spec and the InterTune lineage
  code, and the player chain is live-probed — but the device
  test is still the user's build in Android Studio.

## 0.5.39 — Maximum Metrolist port: session verified by the account menu, tapped song stays put

- SESSION STILL REJECTED (live 2026-12-24 21:31: hero "sign-in
  rejected", banner "guest home", toast "session expired or was
  refused") — three real divergences from Metrolist found in code,
  all fixed, with the user's explicit permission to port Metrolist
  as completely as possible (GPL-3.0, credit in README):
  (1) `X-Goog-AuthUser` was hardcoded "0" while the real
  SESSION_INDEX was captured and stored but never sent — for any
  account that is not the device's first Google account, YouTube
  saw a cookie for account N presented as account 0 and answered
  logged_in=0. It now sends the captured sessionIndex, exactly
  like Metrolist's AuthManager (authUser = SESSION_INDEX).
  (2) The SAPISID hash used whichever SAP cookie happened to come
  first in the cookie string — the same session could hash with a
  different cookie on different sign-ins. It now follows
  Metrolist's fixed order: SAPISID, then __Secure-3PAPISID, then
  __Secure-1PAPISID.
  (3) Verification used the home browse's logged_in flag alone and
  never ran Metrolist's account check. It now verifies the way
  Metrolist's validateAndSaveCredentials does: POST
  account/account_menu first (live-probed: HTTP 200, and the
  activeAccountHeaderRenderer parse is ported from Metrolist's
  YouTubeAccountParser) — a header there proves the session
  belongs to a real account, whose name/email are saved and shown
  in the hero ("Signed in as …"); only then does the home
  logged_in flag decide as a fallback. And after a verified
  sign-in the app now RESTARTS, exactly like Metrolist's
  finalizeLogin (launch intent, CLEAR_TASK), so no stale guest
  home cache, stream cache, or guest auth snapshot can shadow
  the signed-in feed.
  (4) The login navigation now follows Metrolist's LIVE
  LoginScreen.kt, which allows ANY https host on port 443 — the
  0.5.38 port had used the stricter LoginWebViewNavigation.kt
  variant (youtube/google hosts only), which could still block a
  Google step passing through another host. The two Metrolist
  files disagree; the live screen is the permissive one.
  (5) COMPILE FIX: OnlineLoginScreen used Modifier.background
  without importing it — the 0.5.38 file would not compile.
  Fixed, and the 0.5.38 claim that "every divergence was
  removed" was wrong on this point.
  What is still NOT ported, honestly: the InnertubeX extractor
  (SABR, PO-token attestation, signature decipher), the account
  picker / accounts list, the delegated (brand-page) session
  PageId, TV mode, token login — all of those live in the
  external InnertubeX binary, whose source is not in this
  workspace. No Gradle build could be run here (no Java/Android
  SDK), and no real Google account was available to live-test
  the sign-in end to end — the account-menu endpoint, the home
  logged_in flag, and the player clients were live-probed
  signed-out only.
- TAPPED SONG DOESN'T PLAY, GOES BACK TO THE PREVIOUS SONG
  (live 2026-12-24 21:31: search, tap, no play, old song keeps
  playing; Next then plays the tapped song) — fixed three ways.
  (a) The resolver never learned about player failures:
  Metrolist's DefaultStreamResolver.reportPlaybackFailure is now
  ported — when the player reports a failed URL, the cached URL
  is evicted and the client that produced it is excluded for
  that video for 120 s, so the next resolve uses a different
  client instead of handing back the same dead URL.
  (b) PlaybackService now retries IN PLACE: on an Online item's
  error it re-resolves once (bounded to 6 s, only while the item
  is still current) and swaps the fresh URL into the same queue
  slot and plays it — the tapped song stays the current song
  instead of the player silently skipping to another one. A
  second failure on the same item, or a device/downloaded file,
  skips as before.
  (c) MainActivity now guards the tap: 2.5 s after a tap, if the
  player is still on the previous song, the queue is re-issued
  once — a lost queue replace can no longer leave the old song
  playing with the tapped song sitting behind it as "next".
  Also ported from DefaultStreamResolver: single-flight dedup
  (concurrent resolves for one video share one result) and
  tighter player timeouts (4 s connect / 8 s read, 4 s direct
  window). Live-probed after the change: VISIONOS 1.02, ANDROID
  and WEB_REMIX (with sts) answer in ~0.4–0.6 s per track for
  ER DRIFT, the Avash episode and Fairytale; the 30–40 s delays
  were the slow paths stacking (sts fetch, homepage fetch,
  sequential clients), already removed in 0.5.38 — no per-play
  blocking fetch remains on the tap path.
- PROFILE MENU HEADER CLIPPED (screenshot 2026-12-24 21:34:
  "Sign-in rejected — try again" cut off at the top of the
  popup) — the shared HibikiPopupMenu header sat flush against
  the card's top edge with no padding. The header is now wrapped
  in a padded box (16 dp sides/top) so the full text is visible
  and wraps; the account header text also fills the width.
- Version 0.5.39 / versionCode 59.

## 0.5.38 — Metrolist login fork + fast playback (parallel race, no more 30–40 s tap-to-play)

- GOOGLE SIGN-IN — FORKED FROM METROLIST, with the user's explicit
  permission and credit. OnlineLoginScreen is now ported from
  Metrolist's LoginScreen.kt + LoginWebViewNavigation.kt (+
  sanitizeDataSyncId), GPL-3.0 headers kept, adapted only to
  Hibiki's package, OnlineAuthStore session, and plain UI strings.
  It runs Metrolist's flow exactly: Scaffold + TopAppBar (the old
  bare Column drew its top line under the status bar — that is why
  the status text overlapped the time/battery); configureForLogin
  WebSettings on the main view AND on popups; navigation rules
  that allow google.com, every *.google.com host, and regional
  accounts.google.* hosts (the old screen BLOCKED bare google.com
  — a Google step that passes through it, like "Set a home
  address", could never complete, so Skip/Save looked dead);
  about:blank popups load in the popup and forward later (the old
  screen blocked them); no 20-second watchdog destroying popups
  still in use; shouldOverrideUrlLoading only for main-frame
  navigations; stage machine with single extraction on
  music.youtube.com (5 s timeout, origin-checked config reads);
  and a TopAppBar "Complete sign-in" action for YouTube Music SPA
  navigations that never fire onPageFinished. No TV mode, no
  account picker (that needs InnertubeX, an external binary not
  in this workspace) — the account Google signs in with is used
  as-is, and MainActivity still verifies it with YouTube
  (homeDetailed, logged_in=1) before the hero claims "signed in".
  The exact JavaScript-level cause inside Google's page could not
  be proven without a live WebView here — what is proven is that
  Hibiki now runs Metrolist's working flow, with every divergence
  from it removed.
- PLAYBACK DELAY (30–40 s after tapping Play) — root cause found
  and fixed. Every client answers in ~0.4–0.8 s when healthy
  (live-probed), so the delay was the slow paths adding up: the
  sts fetch (home page + ~2.8 MB base.js) ran BEFORE the first
  player call, a homepage fetch ran inside the chain on
  LOGIN_REQUIRED, and five sequential attempts at 10 s connect /
  15 s read each could stack to over a minute. Fixes, following
  Metrolist's DefaultStreamResolver strategy (in-tree, GPL-3.0 —
  the extractor itself lives in the external InnertubeX binary
  and is NOT ported): VISIONOS 1.02 + ANDROID now race in
  parallel with a 5 s direct window (first success wins, loser
  cancelled), then 1.04 / Safari join the race if neither
  answered; player attempts use short timeouts (5 s connect /
  10 s read); the whole resolve is capped at 55 s with a real
  timeout message; resolved streams are cached (64 entries, ~4 h
  TTL) so repeat plays and re-resolves are instant; fresh
  visitorData is kept in memory instead of re-fetching the
  homepage per LOGIN_REQUIRED; and the sts fetch is OFF the
  critical path entirely — VISIONOS and ANDROID never needed it,
  the last-resort WEB_REMIX attempt takes the cached-or-fallback
  value, and the fresh sts is fetched in the background for the
  next track. Live-probed race: first success in 0.56–0.73 s
  wall time for ER DRIFT, Avash, and Fairytale (vs the sequential
  sum before). Downloads use the same fast path.
- SILENT TAPS ARE GONE: a tap used to show nothing at all until
  the stream URL came back, so a slow resolve looked like a dead
  tap. The bottom bar now shows "Loading <title>…" with a
  spinner the moment a track is tapped, clearing on play or on
  failure — and a failure toasts its real reason.
- Not live-verified here: no Java/Android SDK on this machine,
  so no Gradle build was run; the real Google sign-in (including
  the home-address step) and in-app tap-to-play timing were not
  testable with a live account here. Build in Android Studio
  (SDK 35 + JDK 17), sign in, tap Skip on the home-address step,
  and time a first tap on a song.


## 0.5.37 — "Show thumbnail" now really shows the song's art (audit fix)

- SHOW THUMBNAIL (audit FAIL fix): an online song in SHOW mode
  showed the waifu face, not the song's art. Root cause: the
  YTM thumbnail never reached the playing Song — `OnlineTrack`
  carried it, but `toSong` dropped it and `albumId` is 0 for
  online songs, so `albumArtUri` was always null and the art
  loader had nothing to load. Now `Song` carries `thumbnailUrl`,
  `toSong` passes it through, and SHOW mode loads it over HTTP
  (same pattern as the list thumbnails) in Now Playing, the
  mini-player, and the lock screen (media metadata artwork is
  now the thumbnail URL, and the lock-screen art loader fetches
  http(s) URLs). Downloaded online songs keep their thumbnail
  in the download record too. CHARACTER_FACE and HIDDEN are
  unchanged.
- PLAYLIST DOWNLOAD (nit): a user-cancelled download was
  counted as failed, so the summary could read "0 downloaded,
  1 failed (cancelled)". Cancellations are now counted and
  reported as cancelled, never as failed.
- Not live-verified here: no Java/Android SDK on this machine,
  so no Gradle build was run; the in-app rendering was
  code-verified only. Build in Android Studio (SDK 35 + JDK 17)
  and check an online song in SHOW mode in Now Playing,
  mini-player, and lock screen.

## 0.5.36 — Three thumbnail modes + lyrics from the song's own source (YouTube Music)

- THUMBNAIL — THREE MODES, and the old inverted behaviour is
  gone. The old single toggle said "Hide thumbnail (character
  face)" while showing the face, and hiding never showed the
  face. Now the Now Playing 3-dot menu has three items, each
  named for exactly what it shows (the active one carries a
  check icon): "Show thumbnail" — the playing song's ORIGINAL
  thumbnail/art (a song with no art at all still falls back to
  the companion face, there is nothing else to show); "Character
  face" — the CURRENT waifu theme's character face in the
  circle, and tapping it still cycles her expression happy ->
  shy -> angry; "Hide thumbnail" (new) — NOTHING: no face, no
  thumbnail, the art area is fully transparent so the background
  waifu picture is clearly visible, and the controls below stay
  in place. One shared setting (ThumbnailModeStore, persisted
  in hibiki_prefs, old boolean migrated once), read by AlbumArt
  itself — so the mode applies in Now Playing, the mini-player
  and the lock screen consistently.
- LYRICS FROM THE SONG'S SOURCE — tapping Lyrics on an online
  song no longer goes straight to LRCLIB. Online songs come
  from YouTube Music, so their lyrics are fetched from YouTube
  Music first, the same flow Metrolist uses (Metrolist 14.2.0
  shared/.../api/lyrics/YouTubeLyricsProvider.kt +
  YouTubeLyricsApi.kt, GPL-3.0, protocol pattern only, no code
  copied): /next for the videoId, take the Lyrics tab's
  browseId (MPLYt...), browse it — ANDROID_MUSIC (8.25.52)
  for timedLyricsData (synced lyrics) first, then WEB_REMIX
  for the plain lyrics in the musicDescriptionShelfRenderer.
  Live-probed 2026-12-24 with the exact app request:
  "Fairytale" (Alexander Rybak) — WEB_REMIX browse answered
  200 with the full plain lyrics in the description shelf, and
  ANDROID_MUSIC browse answered 200 with timedLyricsData.
  LRCLIB is only tried when YouTube Music has no lyrics for
  the song; device songs still go straight to LRCLIB. Fetched
  lyrics are saved on-device for offline use, and "Pick .lrc
  file" is unchanged. When neither source has lyrics, the
  sheet says so honestly ("Neither YouTube Music nor LRCLIB
  has lyrics for this song.") instead of a bare not-found. No
  Spotify / Apple Music lyrics fetch was invented — online
  songs are YouTube Music songs.
- NOT VERIFIED LIVE: no Java/Android SDK on this machine, so
  the build was not run and the new in-app lyrics fetch and
  thumbnail modes were not verified on a device here. The
  YouTube Music lyrics endpoints were live-probed from this
  machine (see above); the signed-in lyrics path and the
  Compose rendering were verified in code only.

## 0.5.35 — Metrolist-style sign-in (no polling, no app navigation), themed Online popup, whole-playlist download

- SIGN-IN — RESET BUG FIXED (root cause found in code, 2026-12-24):
  the 0.5.33/0.5.34 cookie-polling loop watched for a SAPISID
  cookie on accounts.google.com and music.youtube.com every 1.5 s
  and yanked the WebView to YouTube Music the moment it saw one —
  but Google sets a SAPISID cookie for any visitor session, before
  the user has even typed an email, so the loop pulled the user
  off the sign-in page mid-typing; YouTube Music (not signed in
  yet) redirected back to ServiceLogin and the loop repeated. The
  "Done" button navigating to YouTube Music mid-2FA made it worse.
  Fixed the Metrolist way (Metrolist 14.2.0 LoginScreen.kt +
  LoginWebViewNavigation.kt, read from the user-supplied source):
  no cookie polling, no app-driven navigation, no "Done navigates
  to YouTube Music". The WebView is left alone until it lands on
  music.youtube.com; a small stage machine (Authenticating →
  Checking → Done) runs extraction once, only on that exact host,
  and only then saves the session. Popups are forwarded into the
  main WebView the same way Metrolist does (https + allowed hosts
  only). "Done" now only checks when already on YouTube Music;
  "Start fresh" is the only explicit reload.
- SIGN-IN NOTE — the big heavy "Sign in to YouTube Music / Warning:
  may violate ToS…" card at the top is gone. One short line under
  the WebView now: "Sign in with Google on YouTube Music's own
  page. May violate YouTube's ToS — your risk."
- KEYBOARD — tapping the keyboard's Search button in the Online
  search bar (and tapping a search result) now hides the keyboard
  and clears focus. The Library search had the same bug (no
  imeAction at all) and is fixed the same way.
- ONLINE 3-DOT POPUP — the plain black DropdownMenu is replaced by
  the same themed HibikiPopupMenu the Library/Device song menu
  uses (theme-tinted translucent panel, large curved corners,
  header with track art, title, artist and duration), with the
  Online actions inside: Play, Like/Unlike, Dislike/Remove
  dislike, Download/Cancel download, Add to YouTube playlist,
  Remove from this playlist, Subscribe/Unsubscribe. The profile
  account menu uses the same themed popup now too.
- WHOLE-PLAYLIST DOWNLOAD — a "Download all" button in the
  YouTube playlist header downloads every track in one tap:
  progress ("Downloading x of y"), already-downloaded tracks are
  skipped, one track failing never stops the rest, Cancel stops
  after the current track, and the final toast reports downloaded
  / already downloaded / failed counts.
- SIGNED-IN PLAYLISTS — "Your playlists" on the home feed and
  Your Library now reload the moment YouTube confirms the session
  (sessionVerified flips true). Before, signedIn was already true
  when the login screen saved the session, so the signedIn effect
  never re-ran and both kept showing the guest feed after a
  successful sign-in.
- NOT VERIFIED LIVE: no Java/Android SDK on this machine, so the
  build was not run and the real Google 2FA completion, signed-in
  home/playback and signed-in library parsing were not verified
  live here. Signed-out home/search/playback were live-probed in
  0.5.34 and the code paths are unchanged except for the fixes
  above.

## 0.5.34 — VISIONOS player first (InterTune lesson), 2FA poll watches Google too

- PLAYBACK — VISIONOS FIRST, live-probed 2026-12-24: InterTune
  (GPL-3.0, https://github.com/ItzSkyeYT/InterTune, docs/403.md +
  FAQ + YouTubeClient.kt, read on the web — protocol patterns
  only, no code copied) plays audio with the Apple Vision Pro
  client (VISIONOS, client id 101), which YouTube does not ask a
  proof-of-origin token from and which needs no signature
  deobfuscation. Hibiki's player chain is now VISIONOS 1.02 →
  VISIONOS 1.04 → VISIONOS Safari → ANDROID → WEB_REMIX (account,
  last resort). Live probe with the exact app request: with a
  fresh visitorData from the music.youtube.com homepage, VISIONOS
  returned direct audio URLs for ER DRIFT (5 formats), the Avash
  episode (5) and the direct track (2), and a Range GET on the
  first URL answered HTTP 206 audio/mp4. Without any visitorData
  the same request answers LOGIN_REQUIRED ("Sign in to confirm
  you're not a bot"), so the player refreshes the visitorData
  from the homepage and retries once. Audio is asked signed-out
  first even while signed in; the account is only used for
  library / likes / playlists, and for playback when every
  anonymous way was refused ("Use my account to play").
- 2FA — the sign-in cookie poll now also watches
  accounts.google.com: after the 2-Step code, Google sets the
  SAPISID session on its own domain first, and the YouTube Music
  cookie may only appear once the WebView is navigated there. A
  SAPISID on Google alone is now enough to navigate to YouTube
  Music and capture the session.
- YOUR LIBRARY — unchanged from 0.5.33 (profile picture →
  Liked Music, playlists, subscribed artists with subscriber
  counts; guest sees a sign-in prompt). The signed-in library
  browse was probed signed-out only; the signed-in shape is not
  live-verified here.

## 0.5.33 — 2FA sign-in fixed, ciphered tracks play, Your Library

- 2FA STUCK — root cause: after the 2-Step code, Google sets the
  session cookies and redirects, but the login screen only ever
  checked on a music.youtube.com page load — if that redirect
  stalled or went through a popup, no check ever ran and the
  page spun forever. Now a cookie poll watches for the SAPISID
  cookie every 1.5 s and navigates to YouTube Music the moment
  it appears (once), the "Done — check sign-in" button navigates
  there first instead of doing nothing off YouTube Music, and a
  60-second stall shows a hint with Retry / Start fresh. The
  popup is now destroyed only by forwardPopupUrl() once its URL
  has been handed to the main view — the old code destroyed it
  on any main-view navigation, which could kill Google's 2FA
  handshake while it was still using the popup.
- CIPHERED PLAYBACK — SOLVED, live-probed 2026-12-24: WEB_REMIX
  returns only ciphered formats for many tracks, but the ANDROID
  player client (20.10.38, androidSdkVersion 34, Pixel 8) returns
  direct audio URLs for the same videoIds — ER DRIFT, the Avash
  episode and a direct track all returned direct URLs (itags
  139/140/249/251/599/600), and a Range GET answered HTTP 206
  audio/mp4. streamUrlDetailed() now falls back to ANDROID
  whenever WEB_REMIX answers CIPHERED_ONLY. No signature
  decipher, no PO token, no new dependency. Only if BOTH clients
  answer ciphered-only does a track fail, and the app says so.
- YOUR LIBRARY — from the top-corner profile picture: "Your
  Library" in the account menu opens the signed-in account's
  library — Liked Music, the user's playlists, subscribed
  artists (with subscriber counts where YouTube shows them),
  each tappable to open. Guest mode shows a sign-in prompt
  there instead, never a library. The library browse shapes
  were probed signed-out only; the signed-in parse reuses the
  home/playlist parsers and degrades to fewer rows on a
  reshuffled answer, so it was not live-verified signed-in here.

## 0.5.32 — No more "offline-only" wording anywhere, login popup hardened

- AUDIT FIX — offline-only wording, removed everywhere it
  presented Hibiki as an offline-only app:
  fastlane full_description.txt (the old offline-only
  phrasing -> "Your device library needs no account and
  plays without internet"), CONTRIBUTING.md (the old
  offline-only phrasing -> same rewording), README Terms
  bullet (offline-only framing -> device library needs no
  account and plays without internet, plus the optional
  Online section), README Library-corners Device line (it
  is NOT "a new window — its own Recents entry" since
  0.5.29 — it is a screen in the same task, no separate
  Recents entry), and the same wording in HomeScreen.kt's
  LibraryCornersRow doc comment. Repo-wide grep after the
  edits: zero hits for the offline-only phrases in any
  current claim. Remaining "offline" hits are all scoped
  and accurate (device library plays without internet,
  lyrics/downloads saved for offline use, the "You're
  offline" card shown only when actually offline, the
  offline Downloads/Device fallback). The only such
  strings left in the repo are inside CHANGELOG history
  entries, quoting what older versions said when that
  wording was the bug being fixed — history, not a claim
  about this version.
- LOGIN POPUP — the sign-in popup WebView (OnlineLoginScreen)
  is now tracked and hardened: it is configured with
  JavaScript + DOM storage (a fresh WebView has both off, and
  Google's sign-in page cannot run without them), its URL is
  forwarded to the main WebView and the popup is destroyed
  right after (destroy is posted, never done inside the
  popup's own callback), it is destroyed when the main view
  navigates and on screen dispose, and a 20-second watchdog
  surfaces "The sign-in window did not open. Tap Retry to
  try again." instead of a silent stall. The Metrolist
  recipe (ServiceLogin URL, popups in the main view) is
  unchanged.
- CIPHERED-ONLY PLAYBACK — checked again, no fake fix: the
  signature decipher and PO-token attestation Metrolist uses
  live in its external InnertubeX library
  (com.github.MetrolistGroup.innertubex, ../innertubex in
  their repo — not in this workspace), plus SABR streaming
  and a separate :potoken WebView process for BotGuard
  attestation. There is no verifiable clean-room decipher /
  PO-token path buildable from here, so the honest
  CIPHERED_ONLY handling and the README/CHANGELOG wording
  stay as-is: tracks that return only ciphered formats
  cannot play or download yet, and the app says so on the
  track.
- HONEST LIMITS (unchanged): no Gradle build was run here
  (no Java/Android SDK on this machine); the WebView sign-in
  flow and a signed-in session were not verified live with a
  real Google account.

## 0.5.31 — Sign-in page actually opens, session stops lying, one song at a time

- BUG 1 — sign-in black screen, fixed: the login WebView loaded
  music.youtube.com and waited for a sign-in popup it could not
  open (no WebChromeClient, no multiple-window support), with no
  CookieManager setup, no loading indicator and no error UI — so
  a page that never loaded looked like a black screen. Now the
  login goes straight to Google sign-in (Metrolist's ServiceLogin
  URL), popups load in the main WebView, third-party cookies are
  accepted, and the screen always shows a spinner, the real error
  with Retry, or the page itself. Back goes back inside the
  WebView first.
- BUG 2 — "session rejected" after a real sign-in, fixed at three
  places: (a) the old capture refused to save the session unless
  DATASYNC_ID was non-blank — Metrolist does not require it, and
  it is often empty right after sign-in, so good sign-ins were
  thrown away (now cookie + visitorData are the only hard
  requirements, dataSyncId optional); (b) OnlineAuth.sapisid
  could not return __Secure-1PAPISID even though the session was
  saved as signed-in with it, so authenticated calls went out
  with no SAPISIDHASH and YouTube answered logged_in=0; (c)
  "Sign in again" now clears the saved auth AND the WebView
  cookies first (login screen has a "Start fresh" button too),
  because a stale session made every verification answer
  logged_in=0 forever. loggedInFlag also reads
  mainAppWebResponseContext.loggedIn as a fallback. The auth
  capture now retries a few times with a delay — the YouTube
  Music SPA fills window.yt.config_ after page-finished — and
  reads each config key separately instead of the old fragile
  JSON-string cleaning.
- BUG 3 — no song plays: the 0.5.30 sts fix was real but PARTIAL,
  and this version says so honestly in code and README. sts
  fixes the missing-formats case (UNPLAYABLE, zero formats), and
  official YouTube Music songs with a direct URL now play. But
  live probes with the exact app request (2026-12-24) prove many
  tracks genuinely return ONLY ciphered formats even with the
  current sts — channel-upload videos and podcast episodes
  ("ER DRIFT", "Avash" episode: 4 audio formats, 0 direct, all
  ciphered; no playlist context, client version or HLS fallback
  changes that). The current base.js is heavily obfuscated and no
  decipher entry point could be found and verified from here, so
  those tracks still cannot play or download — the app now says
  exactly that on the track instead of "Try downloading it
  instead" (downloads use the same stream resolve, so that was a
  lie). What DID change: playback now resolves ONLY the tapped
  track first and starts it; Up Next resolves lazily in the
  background and silently appends, so one tap can never again
  toast "31 tracks couldn't play". A tapped track that fails
  shows its own real reason. A NOT_PLAYABLE answer retries once
  with a freshly fetched sts (OnlineStsStore.refresh).
- BUG 4 — "offline" text: the literal "fully offline" claims were
  already gone, but the app's headline texts still presented it
  as an offline-only player. README intro, Fastlane short and
  full descriptions and the Terms title now lead with both sides
  (offline device library + optional Online section). Terms
  version bumped 4 -> 5, so the updated Terms show once.
- NEW — sign-in from the top-corner profile picture: tapping the
  companion face in the Online hero opens the account menu, with
  "Google Sign in" below (plus "Browse as guest"; when signed in
  it shows the signed-in state with "Switch account" and
  "Sign out"). The face keeps the waifu-theme art, with a small
  account badge marking it tappable.
- HONEST LIMITS (unchanged, stated again): no Gradle build was
  run here (no Java/Android SDK on this machine); the signed-in
  session and the new WebView flow were not verified live with a
  real Google account; ciphered-only tracks cannot play yet.

## 0.5.30 — Online actually plays, sign-in tells the truth, no tab refresh

- Built on the user's own 0.5.29 fixed base (his two
  InnertubeClient.kt build fixes — `!isNullOrBlank()` on the
  playlist-edit status and the playability status — kept verbatim).
- BUG 1 — sign-in contradiction, fixed: the login screen toasted
  "Signed in to YouTube Music" from cookies alone, while home()
  then reported the session rejected (logged_in=0), so the hero
  said "signed in" and the screen said "guest home" at the same
  time. Now one field decides: OnlineAuthState has
  sessionVerified / sessionRejected, set ONLY by a YouTube
  answer. MainActivity verifies the fresh session with a real
  home call before any toast (logged_in=1 = verified + "Signed
  in", logged_in=0 = rejected + a clear message, unknown =
  "not yet confirmed"). The hero shows "signed in" only when
  verified, "sign-in rejected" when rejected, and "not yet
  confirmed" in between — it can never disagree with the banner
  again. A rejected home also marks the session rejected in the
  store. Signed-in calls now also send X-Goog-AuthUser: 0.
- BUG 2 — "fully offline" UI, fixed: every remaining false claim
  swept (Terms first section, Settings About, drawer song count,
  manifest comment, Downloads comment) — they now say the device
  library plays without internet and the Online section is
  optional. HIBIKI_TERMS_VERSION 3 -> 4, so users see the terms
  once again.
- BUG 3 — no song plays ("ciphered"), fixed at the root cause:
  live-verified 2026-12-24, the WEB_REMIX player returns
  UNPLAYABLE ("The page needs to be reloaded") with ZERO formats
  when the request has no signatureTimestamp — the formats were
  never ciphered, they were never sent. streamUrl() now sends
  the current sts from base.js (new OnlineStsStore: fetched from
  the home page's jsUrl, cached 24 h, last-known fallback 20802)
  and the same request returns playability OK with direct audio
  URLs (itag 140/251). Failures now return a real reason
  (streamUrlDetailed: transport / HTTP / not-playable with
  YouTube's reason / ciphered-only / no-audio-format) instead of
  a bare null blamed on "ciphered", and the play/download toasts
  show that reason. Truly ciphered-only and SABR-only tracks
  still cannot play (no signature decipher / PO token) — that
  limit is stated honestly in the README.
- BUG 4 — tab-switch refresh, fixed: `when (tab)` destroys
  OnlineScreen on every switch, so its remember state died and
  the home re-fetched. The home, playlists and last search now
  live in OnlineHomeCache outside any composition (like
  LibraryCache): returning to Online restores the loaded feed
  instantly, no network call. Invalidated only by Retry /
  pull-to-refresh, sign-in/out, a rejected session, or a
  30-minute age. The device library stays manual-refresh-only.
- Signing V1+V2+V3, R8 minify+shrinkResources on. One complete
  zip. Compile/runtime untested here (no Java/Android SDK) —
  build in Android Studio (SDK 35 + JDK 17); a signed-in home
  has not been verified live from this build.

## 0.5.29 — Device opens in the same task, back works

- Root cause, live-tested by the user: tapping Device opened a
  NEW document task every time — `LibraryWindowActivity` was
  launched with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_MULTIPLE_TASK`
  and `documentLaunchMode="always"` in the manifest, so each tap
  got its own Recents entry (three taps = three "apps") and the
  window sat at the root of its own task with no back stack to
  the Library, so the back button / swipe-back had nowhere to
  return to.
- Device now opens in the same task as the main window: the
  documentLaunchMode is removed, launch() uses
  `FLAG_ACTIVITY_REORDER_TO_FRONT` only, and a second Device tap
  brings the one open window forward instead of opening another
  (onNewIntent() re-applies the section to that window, so the
  list updates instead of duplicating). Recents shows one Hibiki
  entry, always.
- Back works: an explicit BackHandler finishes the Device window
  and returns to the Library underneath it in the same task, so
  both the back button and the swipe-back gesture work.
- Layout: the window now calls enableEdgeToEdge() like
  MainActivity and keeps its content clear of the status bar and
  the gesture bar (statusBarsPadding / navigationBarsPadding),
  while the waifu pose background + Liquid Glass gradient still
  fill the whole screen behind. The LockScreenActivity keeps its
  own task on purpose (lock screen, excluded from Recents) and
  was not changed; Downloads / login are composables inside
  MainActivity, not separate tasks.
- The user's 0.5.27 build fix in OnlineConnectivity.kt (explicit
  () -> Unit lambdas) is still kept verbatim.

## 0.5.28 — Online home actually loads (live-tested failure)

- Root cause, verified with a live probe using the exact request
  Hibiki sends: the first home page is NOT a track list. For a
  signed-out / new / low-history account it is playlist and album
  cards (two-row tiles with a browse endpoint, no watch endpoint).
  The old home parser only kept playable tracks and dropped every
  card, so a successful HTTP 200 parsed to zero shelves, and
  Retry re-ran the same request and got the same empty parse.
  The failure itself was also invisible — every transport, HTTP
  and JSON failure collapsed into one null.
- Home now keeps playlist / album / artist / mix cards as
  tappable tiles (tap one to open its tracks), follows one
  section continuation when the first page has no tracks, and
  falls back to the Top-songs feed (FEmusic_charts) when the home
  feed has no songs for the account, saying so on screen.
- Home and search now return a diagnosis (no connection, HTTP
  status, expired sign-in, cards-only feed) instead of a bare
  "couldn't load", and Retry is a nonce that really re-runs the
  load. A failed load keeps the old shelves instead of blanking
  them. Search never runs offline, and submitting from the
  keyboard runs it immediately.
- Signed-out answers are detected: if YouTube answers a signed-in
  request as signed-out (GFEEDBACK logged_in=0 — YouTube silently
  treats a stale session as anonymous instead of erroring), the
  app shows a banner with "Sign in again" and "Continue as
  guest" instead of pretending the sign-in worked.
- Guest / temporary session: signed-out browsing bootstraps a
  visitor id from the first browse response and keeps it — no
  account, no sign-in needed. The hero shows "guest browsing
  (temporary session)", and the sign-in card has an explicit
  "Browse as guest" button.
- Playlist-card browsing now reads the two-column response shape
  (secondaryContents) that playlist pages use; search now parses
  itemSectionRenderer / musicCardShelfRenderer rows instead of
  relying on the JSON walker alone.
- Terms updated (v3): the first section no longer says "Offline
  first, always / your music plays fully offline" — it now says
  the library is offline-first and the optional Online section
  needs internet and works as a guest session. Users who accepted
  v2 will see the terms once again.
- Merged onto the user's own fixed 0.5.27 base: his build fix in
  OnlineConnectivity.observe() (explicit `() -> Unit` types for
  the unregister/noop lambdas) is kept verbatim — the 0.5.28
  concise form is the one his compiler rejected, so this build
  keeps his form. No other file of his base was changed by him.

## 0.5.27 — Online (YouTube Music, Metrolist style)
- Online tab is now the default landing screen when there is
  internet (Library when offline): Metrolist-style home shelves
  and search from YouTube Music, in Hibiki's own waifu theme.
  Signed-out browsing works; optional sign-in uses your Google
  account inside YouTube Music's own web page (WebView cookie
  capture — no Gmail/OAuth login).
- Signed in, you can like/unlike tracks, subscribe to artists,
  create YouTube playlists and add tracks to them (new playlist
  or existing playlist ID).
- Audio downloads: download Online tracks from their menu; they
  save as-is (Opus/AAC, no transcoding) under filesDir/downloads
  and play offline from the Library's Downloads corner.
- Library corners: Device and Downloads cards under the hero
  card. Device opens the current section in a new window (own
  Recents entry, same player/EQ/visualizer). Offline, the Online
  tab shows Downloads / Device first.
- EQ & visualizer are the same everywhere now: the EqQuickBar
  (current preset + visualizer switch) is on Online, Library,
  Downloads and the Device window, all driving the one built-in
  DSP equalizer — no second EQ.
- Terms updated (v2): the "no sign-up" line is gone, since
  optional YouTube Music sign-in now exists; the ToS warning for
  Online is in Terms, the login screen and the README.
- Limits, stated honestly: ciphered/SABR-only streams cannot
  play or download yet (no PO-token attestation or signature
  decipher); Online stream URLs expire, so a queued Online track
  may not resume after process death; the port covers only
  home/search, like, subscribe, playlist edits and downloads —

  not Metrolist's Listen Together, casting, scrobbling, Shazam
  or video playback.

## 0.5.27 — fixes (audit follow-up, same version)

- Online was broken without ACCESS_NETWORK_STATE: the
  permission is now in the manifest, so the online/offline
  check works and the landing tab follows connectivity changes
  instead of being decided once at startup.
- Device-window EQ button: MainActivity now handles onNewIntent
  (singleTop reorder), so the Equalizer tab opens even when the
  main window was already alive.
- Home shelves now parse musicCarouselShelfRenderer /
  musicTwoRowItemRenderer too (Quick Picks etc. were coming back
  empty), tabs are found by scanning instead of taking tabs[0],
  and a JSON walker falls back so a reshuffled home still shows
  its tracks instead of an empty screen. Same for playlists.
- Like / subscribe / playlist calls now check the Innertube
  response body (status / playlistEditResults / error), not just
  HTTP 200. Playlist edits were corrected to browse/edit_playlist
  with ACTION_ADD_VIDEO / ACTION_REMOVE_VIDEO (the old
  browse + ACTION_ADD_VIDEO_TO_PLAYLIST shape was wrong).
- Like / dislike / unlike and subscribe / unsubscribe state is
  now persisted across restarts and written only after the server
  call succeeds — no longer in-memory-only in one screen.
- Add-to-playlist is now a real playlist picker (your YouTube
  playlists + create-new) instead of typing a playlist ID. Your
  YouTube playlists can be opened to remove tracks from them, and
  deleted with confirmation. removeFromPlaylist / deletePlaylist /
  getPlaylist now have real call sites.
- Online favourites and recents now resolve in the Library
  (Favourites / Recent, with counts) through a persisted track
  registry; downloaded copies win over stream copies. Online
  track ids moved to a disjoint range below the SAF folder range
  (old ids could collide with folder songs).
- Playing an Online track now queues its whole shelf / search
  list as Up Next (resolving in the background, downloaded tracks
  play from file), and a queued track whose stream URL expired is
  re-resolved before it plays. Ciphered tracks are skipped with
  one summary toast instead of failing silently.
- Search debounce is 300 ms in code and comment (was 300 vs 400).
- Sign-in only reports signed-in when the session is complete
  (SAP cookie + visitorData + dataSyncId); a half-captured
  session no longer counts.
- Back / close destinations are now one documented rule:
  overlays close back to the tab they opened from; Back from a
  tab and closing the Equalizer return to the landing (home) tab.
- Device window now opens with the same sort order and search
  query, reads the disk library cache instead of rescanning on
  every open, has the waifu pose background + Liquid Glass
  gradient, and its mini-player / visualizer stay visible when
  the playing track is online or downloaded (not in the list).
- Downloads show progress with a cancel button, and resume /
  rename failures are reported with a reason instead of a silent
  null. Thumbnail loader disconnects on decode errors too.
- Library now has the EqQuickBar (it was claimed but missing);
  Online and Downloads have a waifu hero card (companion face +
  glass). One EQ and one visualizer bus throughout — verified,
  no duplicate introduced.
- Settings About text and the manifest INTERNET comment no
  longer say "offline, no accounts" — Online exists now.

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
