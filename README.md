# Hibiki 響き

<p align="center"><img src="docs/icon.png" width="128" alt="Hibiki icon"></p>

An Android music player with a built-in equalizer, a calm
bottom-wave visualizer, your offline device library — and an
optional Online (YouTube Music) section. Hibiki means
"resonance" — let it resonate.

**Fully free, no premium tier.** Online playback is YouTube
Music only, with JioSaavn used strictly as a last-resort
fallback when a song cannot be fetched from YouTube at all.

**Version 0.5.100** · Package `com.dparadox.hibiki` · minSdk 26 · targetSdk 35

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

- **Speed pill centred in every identity (0.5.100)**: the
  **Speed** pill now sits at the exact centre of the
  like/dislike row in Waifu Theme, Hibiki Main and Blazify
  alike, Light / Dark / AMOLED. In Blazify it used to sit
  off toward the like corner with empty space beside it;
  the like and dislike corners now live in equal-weight
  side boxes, so neither count's width (30K on one side,
  296 on the other) can push the pill off-centre. Hibiki
  Main and Waifu Theme previously had no visible Speed
  button in the player at all - Speed was hidden in the
  three-dot menu; they now show the same centred pill as
  Blazify, and the duplicate three-dot-menu Speed entry is
  removed, so Speed lives in exactly one place. Tapping
  the pill cycles the same speeds (0.25x to 4x) through
  the same saved setting as before. A device song or no
  song still hides the like/dislike thumbs (no YouTube
  rating exists, none invented), but the centred Speed
  pill still shows in every identity. The like/dislike
  corner buttons and counts, the visualizer over the
  bottom card, the single Queue button, Pitch & Reverse
  in the Equalizer screen, and all playback, streaming,
  lyrics, EQ/presets/preamp, autoplay, rating/count and
  backup logic are unchanged. UI layout only.
- **Pitch & Reverse moved to the Equalizer (0.5.99)**: the
  Pitch - / Pitch + and Reverse controls no longer sit in
  Now Playing - not in Blazify's pill row between the
  like/dislike corners, and not in the Hibiki Main / Waifu
  Theme three-dot menu. They now live in a **Pitch &
  Reverse** card at the top of the Equalizer screen, the
  same in Waifu Theme, Hibiki Main and Blazify, Light /
  Dark / AMOLED alike, reachable from the player's
  Equalizer button/menu entry or the Equalizer tab.
  Nothing about how they work changed: pitch still steps
  by semitones (-12 to +12), is saved automatically and
  applies to the next song too, and Reverse still plays
  the current song backwards (disabled with no song or
  while it is preparing, same video-mode and 12-minute
  guards). **Speed stays exactly where it was** - the
  Blazify pill between the like/dislike corners, and the
  three-dot menu in Main / Waifu. The like/dislike corner
  buttons and counts, the visualizer over the bottom card
  and the single Queue button are unchanged, as are all
  playback, streaming, lyrics, EQ/presets/preamp,
  autoplay, rating/count and backup logic. UI relocation
  only.
- **Compact player: like / dislike at the corners (0.5.98)**:
  YouTube Music style - the like button is fixed at the
  left corner of the player's action row and the dislike
  button at the right corner, in Waifu Theme, Hibiki Main
  and Blazify alike, Light / Dark / AMOLED. Each count
  stays beside its thumb on the inner side, so the thumbs
  anchor the corners whether or not a count has loaded,
  and the weighted middle keeps them pinned at any width
  or font scale (Blazify's speed / pitch / reverse pills
  swipe in that middle space with their exact callbacks,
  and still render full width for a device song, whose
  thumbs stay hidden as before; in Main / Waifu the
  middle stays empty, as in YouTube Music). The seek
  capsule is slightly smaller and more compact - tighter
  padding and corner, a shorter slider, smaller time
  labels - and the like/dislike row sits tight under it,
  pulled up out of the old empty middle space, with the
  artwork cap growing a little so the freed height is
  absorbed by the artwork instead of becoming more empty
  space (short screens / large fonts still shrink the
  artwork first, so the bottom labels never clip). The
  wave visualizer still plays over the bottom card with
  readable Queue / Equalizer / Sleep timer / Lyrics
  labels, Queue is still the single queue entry, and all
  playback, streaming, search, lyrics, EQ/presets/
  preamp, autoplay, rating/count and backup logic are
  untouched. Layout only.
- **Like/dislike no longer disappear (0.5.97)**: the player
  thumbs sometimes hid after an appearance/identity change
  (which recreates the activity) and only came back after a
  manual song/identity change. Root cause: the row resolved
  the song's YouTube videoId imperatively, with no
  subscription, and only the tapped Online track was
  registered - a queue-advanced Up Next song, an autoplay
  song, or a download with no registry entry had no videoId,
  so the whole row hid and nothing recomposed it. Queued
  tracks are now registered (persisted) when they join the
  queue, downloads resolve their videoId through the
  download store, watch-page links (Music / plain YouTube /
  youtu.be) resolve too, and the row collects the registry
  and download flows so it appears the moment the id lands.
  Like state was already persisted and restores across the
  recreate; counts are now persisted too (real answers only,
  same 6 h freshness, keyed by the Return YouTube Dislike
  toggle, carried in backups), so an identity switch shows
  the last real counts at once and a failed re-fetch never
  wipes them back to hidden. Thumbs + counts show for
  YouTube Music songs in Waifu Theme, Hibiki Main and
  Blazify alike, including on song change (queue advance,
  next/previous, autoplay) - the buttons render immediately
  and only the counts fill in asynchronously beside them.
  A device song still hides them (no YouTube
  rating exists to show, and none is invented). Playback,
  streaming, lyrics, EQ/presets/preamp, autoplay,
  visualizer and backup logic are otherwise untouched.
- **One Queue entry + Blazify like/dislike (0.5.96)**: the
  player had two controls doing the same job - an Up Next
  pill (Blazify) / Up Next card (Hibiki Main and Waifu
  Theme), plus an "Up Next queue" three-dot menu entry, all
  opening the same sheet as the bottom Queue button. All
  three duplicates are removed in every identity and theme
  (Light / Dark / AMOLED): the bottom **Queue** button is
  now the one queue entry, and the sheet it opens is titled
  Queue and names the next song ("Next: title - artist") at
  the top, above the tappable/removable queue list, so no
  next-song info is lost. Blazify also gains the player
  like/dislike buttons with counts, matching Hibiki Main
  and Waifu Theme exactly (same YouTube Music rating logic,
  same count source, same tap-again-to-undo toggle): they
  sit fixed at the left of the action row and can no longer
  be scrolled away or crowded out by the speed/pitch/reverse
  pills, which swipe in the space left. Like/dislike show
  for YouTube Music songs, as in the other identities (a
  device song has no YouTube rating to show). The wave
  visualizer still plays over the bottom card with readable
  labels, double-tap seek is unchanged, and playback,
  streaming, lyrics, EQ/presets/preamp, autoplay and backup
  logic are untouched. Layout only.
- **Visualizer over the bottom card again (0.5.95)**: the
  Now Playing wave visualizer draws over the Queue /
  Equalizer / Sleep timer / Lyrics card, as it did in
  0.5.74, in every identity and theme - with the icon/
  label layer above the bars so they stay readable while
  it plays. Layout only.
- **Blazify header truly centred (0.5.94)**: the centred
  Hibiki logo/wordmark in the Blazify top bar sat visibly
  off-centre against the punch-hole camera, because it was
  centred inside the Material TopAppBar title slot (not the
  full screen width) with a start padding that pushed it
  further right. The header is now a plain full-width bar
  and the logo/wordmark group is centred inside symmetric
  side insets that account for the Settings gear, so its
  centre is the exact screen centre. Hibiki Main and Waifu
  Theme keep their left-aligned slim header by design, with
  clearance so the wordmark/tagline truncate instead of
  sliding under the Settings gear at large font scales.
  Layout only - no playback or feature logic changed.
- **Like / dislike counts that actually show (0.5.93)**:
  the count beside the player thumbs still never appeared,
  because the YouTube Music /next answer carries no count
  field at all (confirmed from a real log: likeStatus is
  there, the segmented like button / likeCountEntity /
  accessibility text are not). Counts now come from a real
  fallback chain: YouTube Music /next first, then the
  plain YouTube WEB /next answer (which does carry the
  segmented like button), then Return YouTube Dislike
  (returnyoutubedislike.com) for the dislike count YouTube
  does not publish - shown beside both thumbs, compact
  (1.2K / 4.2M), cached per song, never blocking playback,
  and hidden rather than invented when no source answers.
  The Return YouTube Dislike step sends only the video ID
  (never your account) and can be turned off in
  Settings > Library ("Dislike counts"); Settings > Logs
  records which source each count came from.
- **Visualizer bars solid full height (0.5.93)**: the
  bottom wave bars faded pale toward their tops (worst in
  Light). They are now one solid colour at the opacity
  slider's value over their full height - both bar styles,
  in-app and the floating overlay, in every identity
  (Waifu / Main / Blazify) and theme (Light / Dark /
  AMOLED) - and the player's readability scrim now sits
  behind the bars instead of washing over them. The
  opacity slider is the only thing that sets bar alpha.

- **Player visualizer + bottom bar fix (0.5.92)**: the bottom
  wave visualizer now plays inside the player in every
  identity - Hibiki Main, Waifu Theme and Blazify - drawn
  behind the controls with a subtle scrim, respecting the
  existing visualizer opacity / thickness / size / style /
  colour settings. (In Blazify it never showed: the player's
  opaque artwork gradient covered the copy drawn behind the
  screen.) The Queue / Equalizer / Sleep timer / Lyrics
  bottom bar is measured at its full height first and the
  artwork area flexibly shrinks to the space left over, so
  the labels are never cut off or squeezed away on short
  screens or large font scales, and the bar sits clear of
  the gesture bar. The bottom card (and the seek capsule
  outside Waifu Theme) is a lifted theme surface instead of
  a near-black slab, readable in Light, Dark and AMOLED;
  the Blazify gradient now ends in a deep artwork tint
  (AMOLED keeps true black). Waifu signature, ring player,
  mini-player ring, like counts, scroll-hide navigation and
  the single Lyrics / Sleep timer entries are unchanged, as
  are playback, streaming, search, lyrics, EQ/presets/
  preamp, autoplay and backup logic.

- **Waifu Theme on the Hibiki Main layout (0.5.90)**: Waifu
  Theme now uses the Hibiki Main layout/structure as its
  base - slim top bar, slim Online hero, shortcut chip row,
  compact search pill ("Search songs, artists, albums..."),
  Quick picks swipe cards, section headers with a subtitle
  pill, compact Made for you rows with the duration on the
  right, shelf/grid cards with titles under the artwork, a
  floating pill nav with a filled selected tab, a mini
  player with circular thumbnail + progress ring, slim
  progress line, shuffle, filled play/pause circle, next
  and favourite, and the Main player ("Hibiki / NOW
  PLAYING" header, ring artwork with elapsed / remaining
  time, centred title/artist, seek capsule, Up Next card,
  filled play button, single Queue / Equalizer / Sleep
  timer / Lyrics bottom bar; speed/pitch/reverse in the
  three-dot menu). The waifu signature stays over that
  structure: companion colours, pose background and player
  wallpaper, character logos (the ringed top-bar logo is
  hers), face greetings, and light see-through
  cards/rows/chips/search so she shows through while text
  stays readable in Light, Dark and AMOLED. Material You
  still never applies in Waifu Theme. Hibiki Main and
  Blazify are unchanged; identity persistence and backups
  are unchanged (a saved Waifu Theme simply opens in the
  new layout). Playback, streaming, search, lyrics, EQ,
  autoplay and backup logic are unchanged, and the
  existing visualizers and EQ/presets/preamp are untouched.
- **Like count fix (0.5.90)**: the like count beside the
  player thumbs never showed because the parser looked for
  fields the YouTube Music /next answer does not carry. It
  now reads the real source - the segmented like button's
  likeCountEntity (likeCountIfIndifferent/Liked/Disliked
  Number, matched to your likeStatus), with the button
  title, accessibility text and older toggle-button text
  as fallbacks, all scoped to the like button so a comment
  count can never leak in. The count shows beside the
  thumbs in every identity when YouTube reports it.
  YouTube does not publish a public dislike count, so that
  side stays hidden unless the answer carries one; counts
  are never invented. If no count field is present,
  Settings > Logs records which fields were present/absent
  (field names only, no URLs or account data).
- **Player bottom bar fix (0.5.89)**: Queue / Equalizer / Sleep timer / Lyrics labels no longer clip at the bottom in Hibiki Main (or Blazify) — the player now respects the system navigation-bar inset, keeps clear space above the gesture bar, and shrinks the artwork on short screens / large font scales. The wave visualizer draws behind the player controls with a soft scrim behind the bottom bar, so icons and labels stay readable while playing.
- **Hibiki Main sakura redesign (0.5.88)**: Hibiki Main is
  now its own sakura-pink / plum identity (approved mockup),
  structurally different from Blazify and never mixed with
  Waifu Theme. Slim top bar (ringed logo, wordmark, "Music,
  quietly yours", outline-circle Settings), a slim Online
  hero so songs show on the first screen, a Metrolist-style
  shortcut chip row, a compact filled search pill ("Search
  songs, artists, albums..."), Quick picks as swipeable
  sakura cards (artwork on top, title/artist under it, first
  card ringed with a play pill), section headers with a
  subtitle pill ("Made for you" / "Curated"), compact Made
  for you rows with the duration on the right, shelf/grid
  tiles as plum cards with titles under the artwork, a
  floating pill nav with a filled sakura selected tab, and
  a mini player with circular thumbnail + progress ring, a
  slim progress line, shuffle, a filled sakura play/pause
  circle, next and favourite. Player: "Hibiki / NOW
  PLAYING" header, ring artwork with elapsed / remaining
  time above it, centred title/artist, seek capsule with
  remaining time, like/dislike counts, an Up Next card
  (next song, tap for the queue), filled sakura play
  button, a Queue / Equalizer / Sleep timer / Lyrics bottom
  bar and the bottom wave visualizer below it; speed, pitch
  and reverse moved into the three-dot menu in this
  identity. Sakura surfaces in Light (blush), Dark (plum)
  and AMOLED (true black, dim plum containers); Material
  You still applies only while Waifu Theme is off and is
  warmed into the sakura accent here. Design inspiration
  for the Online home / player patterns (shelf headers,
  chip row, Quick picks cards, search suggestions):
  Metrolist (https://github.com/MetrolistGroup/Metrolist,
  GPL-3.0), implemented Hibiki's own way; no Metrolist
  source code was copied.
- **Single Lyrics / single Sleep timer (0.5.88)**: in
  Hibiki Main and Blazify, Lyrics and Sleep timer each
  appear exactly once, in the player bottom bar - the
  duplicate title-row lyrics button and the three-dot menu
  entries are removed. The one Sleep timer button opens a
  sheet with every option (5/10/15 min, Custom, end of
  this song, cancel), so nothing is lost. Blazify is
  otherwise unchanged; Waifu Theme is untouched.
- **Comfortable bottom nav (0.5.85, Waifu Theme / Hibiki Main)**: the floating
  navigation pill is a proper 68 dp tall with real icon and
  label padding, sits above the gesture bar with a clear
  margin (labels are never cramped under the gesture pill),
  and the mini player above it has a balanced gap. It still
  hides smoothly while you scroll down through any tab's
  list and floats back when you scroll up; the mini player
  always stays visible and slides down into the freed
  space, so playback controls never disappear.
- **Blazify identity (0.5.87)**: the third design identity
  is now **Blazify**, a completely different layout structure
  that feels like a different app - switching identity
  restarts the app screen so the whole UI changes in one go.
  Home: centred logo wordmark, a colourful greeting card
  with a "For you" chip, outline shortcut chips, a pill
  search bar, Quick picks as plain list rows, a "Jump back
  in" tile grid and shelf artwork with titles under it.
  Library: a "Yours" header with summary tiles and plain
  song rows. Player: a deep artwork-colour gradient, "Now
  Playing" header, the signature ring player (circular
  artwork inside a progress ring, elapsed / total time above
  it, dot at the current position), capsule seek bar, a big
  rounded-square play button and a Queue / Equalizer / Sleep
  timer / Lyrics bottom bar. Navigation: a flat bottom bar
  (Home / Library / Equalizer, selected pill behind the icon
  only) under a capsule mini player with ring artwork and
  outline-circle transport buttons. Warm ember accent over a
  near-black (pure black in AMOLED) or warm off-white canvas;
  Material You still applies only while Waifu Theme is off
  and is warmed into the ember accent here. No waifu art in
  this identity. Waifu Theme layout is unchanged (Hibiki
  Main got its own sakura redesign in 0.5.88). Design
  inspiration: Blazify
  (https://github.com/rajendra7169/blazify, GPL-3.0),
  implemented Hibiki's own way; no Blazify source code was
  copied. If you were using the previous third identity, you
  land in Blazify automatically after updating - including
  when restoring an older backup.
- **Player and nav polish (0.5.83)**: the bottom navigation
  is a compact slim pill with no empty space below the
  labels; the +/-10 second buttons are gone - double-tap
  the left or right side of the player artwork to seek
  -10s / +10s with on-artwork feedback (single taps and the
  companion face tap are unchanged); like/dislike show the
  real counts from YouTube Music when its answer carries
  them, and hide the counts when it does not (never faked);
  selected design-identity rows use paired on-colours, so
  text stays readable with Material You in Light, Dark and
  AMOLED across all identities.
- **Design identities (0.5.81, audited in 0.5.82)**: pick one complete look in
  Settings > Appearance, never mixed - **Waifu Theme** (the
  signature companion design), **Hibiki Main** (the classic
  non-waifu look), or the third identity (replaced by
  **Blazify** in 0.5.87 - see above). Heroes and cards
  are compact and premium-minimal, so songs show on the
  first screen: Quick Picks is a swipeable artwork carousel,
  Liked Music shows a collage of your real artwork instead
  of YouTube's giant thumbs-up, duplicates are deduped
  everywhere, the player has a clean background with no
  colour wash over the character/thumbnail (ring player and
  mini-player ring kept), and the bottom nav is a floating
  pill. Design inspiration: Blazify,
  implemented Hibiki's own way; no other app's source was
  read or copied.
- **Audit fixes (0.5.78)**: autoplay never queues a song
  already in your queue, device-song autoplay needs a strict
  title/artist match, and a failed autoplay fetch retries
  after a minute; backup restore now applies the restored
  EQ live and rejects corrupt entries instead of restoring
  them empty, and a mistyped import password no longer
  forces re-picking the file; only the chosen lyrics result
  is cached (plain provider answers no longer overwrite the
  saved store on the way), and TTML lines whose timing sits
  on the first word span are kept.
- **New look (0.5.77)**: big full-thumbnail Quick Picks hero
  card and shelf tiles on the Online home, full-screen artwork
  player background with gradient, artwork-derived accent
  colours, and a ring player (circular artwork inside a
  progress ring with elapsed / total time). Design inspiration:
  Blazify, implemented Hibiki's own way.
  Waifu Theme designs stay exactly as they were; Material You
  wallpaper colours apply only while Waifu Theme is off
  (Settings > Appearance) and never mix with it.
- **Endless autoplay (0.5.77)**: when a queue or playlist
  ends, related songs keep playing until you stop, like
  YouTube Music. Toggle in Settings > Library (on by
  default); repeat and the sleep timer still win.
- **Made for you (0.5.77)**: an Online home shelf suggested
  from your own listening taste (Stats top artists and
  songs), alongside the signed-in YouTube Music shelves.
- **Backup (0.5.77)** (Settings > Backup): export settings,
  stats, history, playlists, favourites and saved lyrics.
  Two types: **without login** (plain file; restoring signs
  you out, fresh sign-in needed) or **with login details**
  (includes your YouTube Music session, whole file encrypted
  with your password - AES-256-GCM + PBKDF2; anyone with the
  file and password can access the account, so keep both
  safe). Import validates the file, shows what it contains,
  and confirms before replacing anything; a failed restore
  keeps your previous data. Downloaded song files stay in
  Download/Hibiki and are not in the backup.
- **Visualizer sliders (0.5.77)**: opacity and thickness in
  Settings > Visualizer, live preview, position unchanged.
- **More lyrics sources (0.5.77)**: local and YouTube Music
  lyrics keep their priority, then an internal auto-fallback
  chain - LRCLIB, BetterLyrics, LyricsPlus, Paxsenix
  (Apple Music) and Lyrics.ovh (plain, last resort). No
  provider settings: first synced lyrics win, cached
  on-device (Paxsenix matching is strict title/artist/
  duration; the other providers are queried by cleaned
  title + artist and cannot always be verified). Thanks to those free public
  lyrics services.

- **Search (Online)**: Songs / Albums / Artists tabs like
  YouTube Music, search suggestions while typing (debounced, so
  typing does not spam requests), and the exact searched song,
  album or artist ranked first. Tapping an album or artist opens
  its page.
- **Stats** (Settings > Stats): listening time by day, week,
  month and year with Digital-Wellbeing-style graphs — audio vs
  video, in-app vs background, total listening time, most active
  day, and **Top 5 songs / Top 5 artists**. Tap any graph bar to
  see that period's individual stats.
- **Lyrics prefetch**: an online song's lyrics are fetched in
  the background as soon as it starts playing, so they are ready
  the moment you open Lyrics — no fetch tap, no waiting.
- **Resilient streaming**: many client profiles with exact
  user-agent matching per resolving client, session blacklist
  for clients that hit HTTP 403 or bot-check, a ciphered-track
  sweep that genuinely tries every profile (blacklisted last)
  with a muxed-format fallback, in-place re-resolve at the same
  position instead of silently skipping, and a buffering
  watchdog. Seek forward loads ahead into a temporary cache that
  is deleted when the song ends.
- **JioSaavn last-resort fallback**: only when YouTube cannot
  serve a song at all, Hibiki looks for the same song on
  JioSaavn (strict title/artist/duration match; karaoke, cover
  and guide-vocal matches are rejected) and plays it with a
  short popup saying so. Toggle in Settings > Library.
- **Logs** (Settings > Logs): timestamped app events (stream
  resolve per client, playback retries, search, lyrics,
  downloads, sign-in) kept across restarts, with Copy all and
  Delete. Secrets are redacted before storing.
- **Downloads survive reinstall**: songs in Download/Hibiki are
  picked up again after a reinstall; a deleted download does
  not come back.
- **About** shows the installed app version automatically.

- **Lyrics**: embedded lyrics, synced .lrc files, and optional
  in-app fetch saved with each song for offline use. Online
  songs fetch from YouTube Music first — the song's own source,
  synced when YouTube Music has timed lyrics — then the
  internal provider chain above fills any gap.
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
- **Waifu Theme UI** (Settings > Companion): toggle to retheme the whole app after the selected companion - the Hibiki Main layout with character palette, pose-art hero card, character logos, character-voice greeting, see-through surfaces, and a faint character background with adjustable opacity (0-40%) over it. Auto mode follows the rotating companion. Material You never applies in Waifu Theme.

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
- **Online (YouTube Music, Metrolist-inspired patterns, credited above)**: the app opens to the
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
  on device. Now Playing adds double-tap ±10s seek, like/dislike
  with counts for YouTube Music songs, and a single bottom action
  bar - **Queue** (the one queue entry; its sheet names the next
  song, tap a row to jump, remove items), Equalizer, **Sleep
  timer** (5/10/15 min, Custom, or end of this song) and Lyrics -
  plus a three-dot menu (Play next / Add to queue / Favorite /
  Song info / Equalizer) and queue editing through the Media3
  timeline.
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
  The Equalizer screen also holds the Pitch - / Pitch +
  and Reverse controls (0.5.99, moved out of Now Playing;
  see above) - they are playback effects, not part of any
  EQ preset, and changing them never makes the preset
  Custom or asks to save.
- **Settings screen** (gear icon, top corner): everything else lives
  there, in sections - **Companion** (character selector, above),
  **Stats**, **Logs**, **Updates**, **Appearance** (Light / Dark / **AMOLED**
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
- **Blazify** (GPL-3.0, https://github.com/rajendra7169/blazify) —
  design inspiration for the Blazify identity (0.5.87) and the
  ring player (0.5.77): greeting-card home, Quick picks list,
  flat bottom navigation, capsule mini player, artwork-colour
  player gradient and the circular-artwork progress ring with
  the time above it. Inspiration only, from its screenshots
  and design; implemented Hibiki's own way, no Blazify source
  code was copied. Thank you, Blazify.
- **Return YouTube Dislike** (https://returnyoutubedislike.com) —
  the public API behind the dislike count beside the player
  thumbs (0.5.93), and the like count when YouTube's own
  answer carries none. Only the video ID is sent; it can be
  turned off in Settings > Library. Thank you, Return
  YouTube Dislike.
- **Shirabe** (GPL-3.0, https://github.com/saha-likhon/shirabe) —
  a Hibiki fork whose instant-play streaming taught two lessons
  adopted here: exact user-agent matching per resolving client
  (a mismatch is a classic HTTP 403 cause) and persisted
  visitorData reuse. Thank you, Shirabe.

## Online — known limits

- Using the Online section to access YouTube Music may violate
  YouTube's Terms of Service. You use it at your own risk; no
  reports of bans have been received for Metrolist, but that does
  not guarantee your account's safety. Signing in is optional.
- Playback and downloads only work for tracks YouTube serves with
  a direct audio URL (usually Opus/AAC). The player sends the
  current signatureTimestamp from base.js (0.5.31, live-verified):
  without it YouTube answers UNPLAYABLE with no formats at all.
  Ciphered-only tracks are retried across every client profile
  (0.5.75 sweep, blacklisted clients last) with a muxed-format
  fallback; Hibiki has no signature decipher, so a track every
  client serves ciphered-only still cannot play, and the app
  says so — then the JioSaavn fallback may cover it.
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
