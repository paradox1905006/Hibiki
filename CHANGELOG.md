# Changelog

## 0.5.101
- **Update check fixed (GitHub API fallback)**: checking for updates failed with "Could not check for updates" on both an old build (0.5.59) and the new one (0.5.100) on the same network, even though the 0.5.100 release was live on GitHub (verified live: the public API returns tag `0.5.100`). The checker only used the unauthenticated GitHub API (`api.github.com/.../releases/latest`), which is rate-limited per IP and can be blocked/throttled on some networks, and it hid the real error. It now falls back to the plain `github.com/.../releases/latest` redirect and parses the tag from the redirect target (handles tags with or without a leading `v`, e.g. `0.5.100` and `v0.5.100`), so a blocked/rate-limited API no longer breaks update checks. Failures now show the actual reason in Settings and are recorded in Settings > Logs (tag "Updates"); successful checks log the latest vs current version. Automatic 3-hour check, notification, Update now / Remind later unchanged; no APK is downloaded by the app. Note: builds older than 0.5.101 still use the API-only checker, so if the API is blocked on your network, install 0.5.101 once manually from the GitHub release page.

## 0.5.100
- **Speed pill at the exact centre in every identity; visible in Hibiki Main and Waifu Theme**: in Blazify the Speed pill sat off toward the like corner instead of the exact centre between the like (left corner) and dislike (right corner) buttons, with empty space beside it (user screenshot) - the pill was start-aligned inside a scrollable row in a weighted middle box, so it was centred neither in the row nor between the corners, and unequal count widths (30K vs 296) shifted that middle box further. The row now gives the like and dislike corner groups equal-weight side boxes with the Speed pill as the unweighted middle, so the pill's centre is the row's exact centre regardless of either count's width. Hibiki Main and Waifu Theme had no visible Speed button in the player (Speed was only in the three-dot menu, user screenshots); they now show the same centred Speed pill as Blazify - same style, same tap-to-cycle speeds (0.25x, 0.5x, 0.75x, 1x, 1.25x, 1.5x, 2x, 3x, 4x), same PlayerController callback and persisted value - and the duplicate three-dot-menu Speed entry in Main / Waifu is removed, so Speed lives in exactly one place (the video-mode settings dialog keeps its own playback-speed picker, as before). A device song or nothing playing still hides the like/dislike thumbs (no YouTube rating exists, none invented), but the centred Speed pill now renders in that case in every identity, not only Blazify. The like/dislike corner buttons and counts stay always visible for YouTube Music songs in Waifu Theme, Hibiki Main and Blazify, Light / Dark / AMOLED; the visualizer still draws over the bottom card, Queue is still a single button, Pitch & Reverse still live in the Equalizer screen (not the player), the waifu signature is untouched, identities are never mixed, and all playback, streaming, lyrics, EQ/presets/preamp, autoplay, rating/count, speed persistence and backup logic are unchanged. Layout-only change.

## 0.5.99
- **Pitch & Reverse moved from Now Playing to the Equalizer screen**: Pitch - / Pitch + and Reverse are removed from the player in every identity - Blazify's pill row between the like/dislike corners now holds only the Speed pill, and the Hibiki Main / Waifu Theme three-dot menu now holds only Speed. Both controls live in a new **Pitch & Reverse** card at the top of the Equalizer screen (Waifu Theme, Hibiki Main and Blazify, Light / Dark / AMOLED alike), reachable from the player's Equalizer button or three-dot menu entry and from the Equalizer tab. UI relocation only, logic untouched: the exact same PlayerController callbacks and state drive them, so pitch keeps its -12..+12 semitone clamp, persisted value (adjustable with no song playing, applies to the next song) and playback effect, and Reverse keeps its current-song-only prepare/restore behaviour, its disabled states (no song / while preparing, "Reversing..." / "Reverse ON" labels) and its video-mode and 12-minute guards with their toasts. Changing pitch/reverse is not an EQ edit - it never makes the preset Custom and never triggers the save/discard prompt. Speed stays exactly where it was in every identity; the like/dislike corner buttons and counts, the visualizer over the bottom card, the single Queue button, and all playback, streaming, search, lyrics, EQ/presets/preamp, autoplay, rating/count and backup logic are unchanged.

## 0.5.98
- **Compact player - like at the left corner, dislike at the right corner (YouTube Music style)**: the thumbs used to sit together at the left of the action row with the rest of the row empty (Hibiki Main / Waifu Theme) or taken by Blazify's pills. They are now separated to the corners in every identity - Waifu Theme, Hibiki Main and Blazify, Light / Dark / AMOLED alike - like fixed at the left corner, dislike fixed at the right corner, each real count beside its thumb on the inner side so the thumbs anchor the corners whether or not a count has loaded yet. The weighted middle keeps both corners pinned at any width or font scale: Blazify's speed / pitch / reverse pills swipe inside that middle space with their exact callbacks and can never push a thumb off its corner or scroll it away, while in Main / Waifu (where speed / pitch / reverse live in the three-dot menu) the middle stays empty, as in YouTube Music. A device song or nothing playing still hides the thumbs (no YouTube rating exists, none invented) - but Blazify's pills are not part of the rating and still render full width in that case, exactly as before; in Main / Waifu the row collapses to zero height as before. Same rating calls, count fallback chain, persisted like state/counts, tap-again-to-undo toggle and sign-in toast - logic untouched, only the row's geometry changed.
- **Seek slider slightly smaller, like row moved up, empty middle space reduced**: the seek capsule is more compact (tighter padding and corner, a shorter 38 dp slider with the same thumb/track colours and exact scrub logic, smaller elapsed/remaining labels), the like/dislike row sits tight under it (2 dp instead of 4 dp) with tighter spacers around the title and transport (8 dp to 4 dp), and the artwork cap grows a little (Main/Waifu 216 to 232 dp, Blazify 256 to 272 dp; compact screens +12 dp) so the freed height is absorbed by the artwork instead of becoming more empty space around it. The artwork area is still the flexible part bounded by the space left over, so short screens and large font scales shrink the artwork first and the Queue / Equalizer / Sleep timer / Lyrics labels are never squeezed or cut off.
- Waifu signature, Material You only while Waifu Theme is off, identities never mixed, the visualizer over the bottom card with readable labels, the single Queue entry, double-tap seek, and all playback, streaming, search, lyrics, EQ/presets/preamp, autoplay, rating/count and backup logic are untouched. Layout-only change.

## 0.5.97
- **Like/dislike buttons no longer hide after an appearance/identity change**: the player thumbs sometimes disappeared after switching identity/appearance (which recreates the activity) and only returned after a manual song or identity change. Root cause, traced end to end: the like/dislike row resolved the playing song's YouTube videoId imperatively (track registry / watch URI) with no subscription and returned early when it was missing - and only the tapped Online track was ever registered. A queue-advanced Up Next song, an autoplay song, or a downloaded song with no registry entry (never played online, evicted past the registry's 500 cap, restored without it) therefore had no videoId, the whole row hid, and nothing recomposed it when the id later landed. Fixes: queued Online tracks are registered (persisted) when they join the queue, not only the tapped one; downloaded songs resolve their videoId through the download store by the shared OnlineId (adopted public files with a synthetic local id stay unrated - no made-up id is ever rated); watch-page URIs resolve on Music / plain YouTube / youtu.be hosts; and the row collects the registry and download flows, so it appears the moment the videoId resolves, in Waifu Theme, Hibiki Main and Blazify alike, Light/Dark/AMOLED. A device song still hides the thumbs - it has no YouTube rating, and none is invented.
- **Like state and counts survive the recreate**: the filled-thumb state was already persisted (OnlineLikesStore, re-read on activity create) and is unchanged. Counts were memory-only, so an identity switch hid them until the count chain answered again and a transient failure left them hidden for the song; real counts are now persisted per video (LikeCountsStore, same 6 h freshness as the in-memory cache, keyed by the Return YouTube Dislike toggle so toggling it off never resurrects an RYD dislike, bounded to 128 entries, carried in both backup types and re-read on restore). The row seeds from the persisted counts, a failed re-fetch never wipes a real count back to hidden, and the Settings toggle now applies without needing a recreate. Counts still come only from the real chain (YouTube Music /next, plain YouTube WEB /next, Return YouTube Dislike) and stay hidden when no source carries one - never faked, and rating a song does not adjust the shown count by one.
- **Same fix on song change**: the thumbs also hid sometimes when the song changed (queue advance, next/previous, autoplay). Every path that puts a YouTube Music song in the queue now leaves a persisted videoId behind it (tapped track, queued Up Next, play-next/add-to-queue, autoplay, downloads), the row re-resolves reactively if registration lands after the first composition, and a song-change transition where the new item's URI lags its id no longer nulls the current song (the registry/download display copy holds the player up for that tick). The buttons render immediately for every YouTube Music song in every identity; only the counts load asynchronously and fill in beside them - they never gate or hide the buttons.
- Waifu signature, Material You only while Waifu Theme is off, identities never mixed, and all playback, streaming, search, lyrics, EQ/presets/preamp, autoplay, visualizer and backup logic are otherwise untouched.

## 0.5.96
- **One Queue entry in the player (duplicate Up Next removed)**: Now Playing had two controls doing the same job in every identity - an "Up Next (N)" pill in Blazify, an Up Next next-song card in Hibiki Main and Waifu Theme, and an "Up Next queue" entry in the three-dot menu, all opening the exact same sheet as the bottom Queue button (user screenshot). All three duplicates are removed, Light/Dark/AMOLED alike; the bottom **Queue** button is now the single queue entry. No next-song info is lost: the sheet is titled Queue, shows the queue count ("1 song in queue" grammar fixed), and names the next song at the top ("Next: title — artist", single line with ellipsis) above the existing tappable/removable queue rows; an empty queue keeps its honest "No more songs in the queue." state. "Play next" / "Add to queue" in the menu are different actions and stay.
- **Blazify like/dislike buttons + counts**: Blazify's player now shows the like/dislike thumbs with counts matching Hibiki Main and Waifu Theme - the identical LikeDislikeRow, so the same YouTube Music rating calls, the same count fallback chain (YouTube Music /next, plain YouTube WEB /next, Return YouTube Dislike), the same persisted state and tap-again-to-undo toggle, and the same sign-in toast when signed out. They are fixed at the left of the action row, outside Blazify's swipeable speed/pitch/reverse pill row, so they cannot be scrolled off or crowded out; the pills swipe in the remaining width and keep their exact callbacks. As in the other identities, the thumbs show for YouTube Music songs (a device song has no YouTube rating/count to show, and none is invented). Removing the Up Next card also frees its height in Main/Waifu, which the flexible artwork area absorbs - no other row moves or resizes.
- Waifu signature, Material You only while Waifu Theme is off, identities never mixed, visualizer over the bottom card with readable labels, double-tap seek, and all playback, streaming, search, lyrics, EQ/presets/preamp, autoplay and backup logic are untouched. Layout-only change.

## 0.5.95
- **Visualizer draws over the bottom action card again, as in 0.5.74**: in 0.5.92-0.5.94 the Now Playing wave visualizer sat behind the controls column, so the Queue / Equalizer / Sleep timer / Lyrics card covered the bars' lower part and the wave looked like it went inside the card (user screenshots, all identities). The visualizer is now an overlay drawn after the controls column, so the bars play over the bottom card exactly as they did in 0.5.74, in Waifu Theme, Hibiki Main and Blazify, Light/Dark/AMOLED alike. The icon/label layer is redrawn above the bars with identical geometry, so the four labels stay fully readable while the wave plays over the card; the redraw is decorative (semantics cleared, no click handling) and the Canvas has no pointer input, so taps and screen readers still see exactly one action bar. The readability scrim stays behind everything, and all visualizer settings (enabled, opacity, thickness, size, style, colour, speed) behave exactly as before; outside Now Playing, the lock screen, Settings preview and the floating overlay are unchanged.
- Waifu signature, Material You only while Waifu Theme is off, identities never mixed, and all playback, streaming, search, lyrics, EQ/presets/preamp, autoplay and backup logic are untouched. Layout-only change.

## 0.5.94
- **Blazify header truly centred**: the centred Hibiki logo/wordmark sat visibly off-centre against the punch-hole camera, because it was centred inside the Material TopAppBar title slot - which is not the full screen width (it starts after a title inset and ends before the Settings action) - and a 48 dp start padding meant to balance the Settings gear pushed it further right. The app header is now a plain full-width bar: the Blazify logo/wordmark group is centred inside symmetric 56 dp side insets (the Settings gear's 48 dp touch target plus clearance), so its centre is the exact screen centre regardless of the gear on the right. The wordmark ellipsizes within those insets at very large font scales instead of sliding under the gear, the status-bar inset is applied explicitly so nothing overlaps the punch hole or status icons, and the bar grows past 64 dp instead of clipping at large fonts.
- **Hibiki Main / Waifu Theme header audited**: their slim header is left-aligned by design (ringed/character logo, wordmark, tagline, outline-circle Settings), so there was no centring to fix; they keep the same look and now get explicit end clearance so the wordmark/tagline truncate instead of running under the Settings gear at large font scales. The Now Playing header (centred title between equal Close / menu buttons) and centred player title (start padding balancing the favourite circle) were checked and were already correctly centred - untouched.
- Waifu signature, Material You only while Waifu Theme is off, identities never mixed, and all playback, streaming, search, lyrics, EQ/presets/preamp, autoplay and backup logic are untouched. Layout-only change.

## 0.5.93
- **Like / dislike count fix (real fallback chain)**: the count beside the player thumbs still never showed. A real log (2026-12-31) proved why: the YouTube Music /next answer has playerOverlays, likeButtonRenderer, toggleButtonRenderer and likeStatus=LIKE, but no videoActionBar, segmentedLikeDislikeButtonViewModel, likeCountEntity or accessibility text - the Music answer simply carries no count. Counts now resolve through a chain, each step only filling what is still missing: (1) YouTube Music /next, parsed exactly as before; (2) the plain YouTube WEB client /next (www.youtube.com, anonymous - no account cookie or SAPISIDHASH is sent there), parsed with the same likeCountEntity / segmented-button / accessibility-text parser; (3) Return YouTube Dislike (returnyoutubedislikeapi.com/votes, only the videoId sent) for the dislike count YouTube does not publish, and the like count if both YouTube answers had none. Shown beside both thumbs in every identity, compact (1.2K / 4.2M), cached per video in memory (6 h, 10 min for "no count anywhere"), 5 s timeouts, off the playback path, failures silent and counts hidden rather than invented (an all-zero Return YouTube Dislike answer counts as no data). New Settings > Library toggle "Dislike counts (Return YouTube Dislike)", default on; off means YouTube-only counts and a hidden dislike side. Settings > Logs records the source of each count (YTM / WEB / Return YouTube Dislike) or, when nothing answers, which fields the Music answer carried - field names only, no URLs, cookies or response content. Credited in the README and Settings > About.
- **Visualizer bars no longer fade pale at the top, in any identity or theme**: the alpha gradient (beam style) and brightness ramp (box style) washed the bar tops out, worst against a light background (user screenshot). The bars are now one solid colour at the visualizer opacity slider's value over their full height, in both styles, in the player / app / lock screen / Settings preview and the floating overlay, for Waifu, Hibiki Main and Blazify in Light, Dark and AMOLED alike; the player's readability scrim now sits behind the bars instead of washing background colour over their lower part. The opacity slider is the only thing that sets bar alpha, and it behaves the same everywhere.
- Playback, streaming, search, lyrics, EQ/presets/preamp, autoplay, backup and identity layouts are untouched.

## 0.5.92
- **Visualizer plays in the player in every identity**: the bottom wave visualizer is now drawn inside Now Playing, above every identity background (Blazify artwork gradient, waifu pose picture, Main canvas) and behind the controls, with a subtle scrim over its lower part for readability. In Blazify it never appeared before, because the player's opaque gradient covered the copy drawn behind the screen. Existing visualizer settings (enabled, opacity, thickness, size, style, colour, speed) are respected exactly; outside Now Playing and in Settings preview it behaves as before.
- **Bottom bar labels never cut off**: the player column's artwork area is now the flexible part - header, title, seek capsule, actions, Up Next, transport and the Queue / Equalizer / Sleep timer / Lyrics bar are measured at full height first, and the artwork shrinks to the space left over. The old fixed artwork size overflowed the column on 720x1600 phones, squeezing the bottom-bar labels to nothing shortly after opening. The bar keeps a 64 dp minimum height, single-line labels and clear space above the gesture bar (real navigation-bar inset), safe on small screens and large font scales.
- **Bottom card lightened**: the bottom action card is now a lifted theme surface (surfaceContainerHighest; a see-through tint in Waifu Theme) instead of a near-black background slab, with onSurface labels - readable contrast in Light, Dark and AMOLED in all identities. The seek capsule outside Waifu Theme is likewise a lifted surface, and the Blazify player gradient ends in a deep artwork tint instead of near-black (AMOLED keeps true black).
- Waifu signature, Material You only while Waifu Theme is off, identities never mixed, single Lyrics / Sleep timer entries, like counts, ring player, mini-player ring and scroll-hide navigation are unchanged. Playback, streaming, search, lyrics, EQ/presets/preamp, autoplay and backup logic are untouched.

## 0.5.91
- Build fix on 0.5.90: two closing braces were missing on the Online home (shortcut chip row and shelf tiles), so the release build failed to compile. Layout and behaviour are as designed in 0.5.90.

## 0.5.90
- **Waifu Theme now uses the Hibiki Main layout/structure as its base**, with the waifu signature layered over it. Structure: slim top bar (ringed logo, wordmark, outline-circle Settings), slim Online hero, Metrolist-style shortcut chip row, compact search pill ("Search songs, artists, albums..."), Quick picks swipe cards (artwork on top, title/artist under it, first card ringed with a play pill), section headers with a subtitle pill ("Made for you" / "Curated", shelf item counts), compact Made for you rows with the duration on the right, shelf/grid cards with titles under the artwork, floating pill nav with a filled selected tab, mini player with circular thumbnail + progress ring, slim progress line, shuffle, filled play/pause circle, next and favourite, and the Main player ("Hibiki / NOW PLAYING" header with the audio/video switch centred under it, ring artwork with elapsed / remaining time above it, centred title/artist, seek capsule with remaining time, like/dislike counts, Up Next card, filled play button, single Queue / Equalizer / Sleep timer / Lyrics bottom bar; speed/pitch/reverse in the three-dot menu, same callbacks). Lyrics and Sleep timer now appear exactly once in Waifu Theme too, in the bottom bar (the Sleep timer sheet keeps every option).
- **Waifu signature kept**: companion colours (never sakura, never Material You), pose background and player wallpaper, character logos (the ringed top-bar logo is the character's, with the waifu tagline), face greetings, and transparency - cards, rows, chips, search, shelf pill, suggestions, Up Next card and the sleep-timer sheet are light see-through tints over the background so text stays readable in Light, Dark and AMOLED. Existing visualizers and EQ/presets/preamp are untouched.
- **Hibiki Main and Blazify are unchanged.** Identity persistence, backup format and migration are unchanged: the stored identity is still WAIFU, so existing installs and restored backups open Waifu Theme in the new layout with no migration; switching identity still recreates the activity. The old Waifu-only layout branches (overlay Quick picks pager/tiles, accent-bar shelf header, duplicate Lyrics/Sleep entries) are removed, not left as dead code.
- **Like count fix**: the count beside the player thumbs never showed - the parser only looked for "likeCount"/"dislikeCount" keys and "N likes" labels, which the WEB_REMIX /next answer does not carry. It now reads the real source, playerOverlays' segmented like button: likeCountEntity.likeCountIf{Indifferent,Liked,Disliked}Number, picking the field that matches likeButtonRenderer's likeStatus so the count is never off by one, formatted compactly (1.2K / 4.2M). Fallbacks scoped to the like/dislike button subtrees: numeric button title, accessibility text ("like this video along with N other people"), toggleButtonRenderer text, and legacy likeCount inside those subtrees - a comment count can never be picked up. The count shows beside the thumbs in all identities and re-fetches when sign-in state lands. YouTube publishes no public dislike count, so that side stays hidden unless the answer carries one. Counts are never invented: when no field carries a count, Settings > Logs gets an entry naming which fields were present/absent (playerOverlays, videoActionBar, segmentedLikeDislikeButtonViewModel, likeCountEntity, likeButtonRenderer, toggleButtonRenderer, accessibilityText, likeStatus) - field names and the status enum only, no URLs, cookies or response content.
- Playback, streaming, search, lyrics fetching, EQ, autoplay and backup logic unchanged.

## 0.5.89
- **Player bottom bar clipping fix (Hibiki Main + Blazify)**: the Queue / Equalizer / Sleep timer / Lyrics labels were cut off at the bottom edge. The Now Playing column now applies the real navigation-bar inset (the Scaffold bottom bar is hidden there, so nothing else reserved it), the bottom action bar keeps clear space above the gesture bar in both identities, each action has a 60 dp minimum height, and the artwork shrinks on short screens (<780 dp) or large font scales (>1.15) so the bar is never pushed off-screen.
- **Visualizer readability**: in Now Playing the bottom wave visualizer now draws behind the screen content instead of over the controls, and the bottom action bar sits on a soft background scrim (55% to 92%), so icons and labels stay clearly readable while the wave plays. Outside Now Playing the visualizer is an overlay exactly as before; Settings still has only its own preview.
- Waifu Theme untouched. Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged.

## 0.5.88
- **Hibiki Main sakura redesign**: Hibiki Main is now its own sakura-pink / plum identity from the approved mockup, structurally different from Blazify and never mixed with Waifu Theme. Slim top bar (ringed logo, wordmark, "Music, quietly yours", outline-circle Settings), slim Online hero so songs show on the first screen, shortcut chip row, compact filled search pill ("Search songs, artists, albums..."), Quick picks as swipeable sakura cards (artwork on top, title/artist under it, first card ringed with a play pill), section headers with a subtitle pill ("Made for you" / "Curated"), compact Made for you rows with duration on the right, shelf/grid tiles as plum cards with titles under the artwork, floating pill nav with a filled sakura selected tab (scroll hide/show unchanged, comfortable 68 dp pill), and a mini player with circular thumbnail + progress ring, slim progress line, shuffle, filled sakura play/pause circle, next and favourite. Player: "Hibiki / NOW PLAYING" header, ring artwork with elapsed / remaining time above it, centred title/artist with favourite circle, seek capsule with remaining time, like/dislike counts, Up Next card (next song with artwork, tap opens the queue; honest "Nothing queued" empty state), filled sakura play button, Queue / Equalizer / Sleep timer / Lyrics bottom bar and the bottom wave visualizer below it. Speed, pitch and reverse moved into the three-dot menu in this identity (same callbacks). Sakura surfaces in Light (blush), Dark (plum) and AMOLED (true black, dim plum containers, paired on-colours for contrast); Material You still applies only while Waifu Theme is off and is warmed into the sakura accent here.
- **Metrolist patterns**: the Online home / player UI patterns (shelf headers with subtitle, chip row, Quick picks cards, search suggestions/tabs) are inspired by Metrolist (https://github.com/MetrolistGroup/Metrolist, GPL-3.0), implemented Hibiki's own way and credited in the README and Settings > About; no Metrolist source code was copied.
- **Duplicate fix (Main + Blazify)**: Lyrics and Sleep timer each appear exactly once in the player, in the bottom bar. The duplicate title-row lyrics button and the three-dot menu Lyrics/Sleep entries are removed in both identities; the one Sleep timer button opens a sheet with every option (5/10/15 min, Custom, end of this song, cancel), so no function is lost. Blazify is otherwise unchanged.
- Waifu Theme is untouched (backgrounds, logos, transparency, character colours, visualizers, EQ/presets/preamp). Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged.

## 0.5.87
- The third design identity is replaced by **Blazify**, a completely different layout structure (design inspiration: Blazify, https://github.com/rajendra7169/blazify, GPL-3.0 - screenshots/design only, implemented Hibiki's own way; no Blazify source code was copied). The previous third identity is removed entirely, including its credit. Home: centred logo wordmark, colourful greeting card with a "For you" chip, outline shortcut chips, pill search, Quick picks as plain list rows, "Jump back in" tiles and shelf artwork with titles under it. Library: "Yours" header with summary tiles and plain song rows. Player: deep artwork-colour gradient, "Now Playing" header, signature ring player (circular artwork in a progress ring, elapsed / total time above it, dot at the current position), capsule seek bar, big rounded-square play button and a Queue / Equalizer / Sleep timer / Lyrics bottom bar. Navigation: flat bottom bar (Home / Library / Equalizer, selected pill behind the icon only) under a capsule mini player with ring artwork and outline-circle transport buttons. Warm ember accent on a near-black (pure black AMOLED) or warm off-white canvas, rounder shapes, no waifu art in this identity.
- Switching design identity (Settings > Appearance, the Waifu Theme toggle, or a backup restore that changes identity) recreates the activity, so the whole UI changes layout cleanly in one go and feels like a different app.
- Migration: installs that had the previous third identity selected land in Blazify automatically, and restoring an older backup that names it also restores as Blazify - no crash, no silent fallback. Identity persistence and backup format are otherwise unchanged.
- Waifu Theme and Hibiki Main layouts are unchanged. Material You still applies only while Waifu Theme is off and never mixes with it; in Blazify it is warmed into the ember accent. Liquid Glass can now be used in Blazify too. Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged.

## 0.5.86
- Build fix on 0.5.85: the Online home section-title check read the design identity outside a composable, so the release build failed to compile. The value is now read just above the list; layout and behaviour are as designed in 0.5.85.

## 0.5.85
- Bottom navigation comfort fix: the floating pill is now a proper 68 dp tall (24 dp icons, padded labels, selected pill behind icon and label), with 16 dp side margins aligned with the mini player, a 10 dp gap above it, and clearance above the system gesture bar by its real inset plus 12 dp - labels are no longer cramped under the gesture pill. The mini player is slimmer and aligned to the same margins. Scroll hide/show (0.5.84) is unchanged, and content bottom padding follows the measured bottom stack in both the shown and hidden states (the old extra 110 dp list padding is gone).
- The third design identity gained a genuinely different layout structure, not just different colours (superseded by Blazify in 0.5.87).
- Switching to or from the third identity (Settings > Appearance, the Waifu Theme toggle, or a backup restore that changes identity) recreates the activity so the whole UI changes layout cleanly in one go. Identity persistence, backup and migration are unchanged; existing installs keep their current identity.
- Waifu Theme and Hibiki Main layouts are unchanged. Material You still applies only while Waifu Theme is off and never mixes with it; Liquid Glass did not apply in that identity. Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged.

## 0.5.84
- Floating bottom navigation: the nav pill hides with a smooth slide/fade while scrolling down through any tab's list (Online, Library, Equalizer) and floats back on scroll up. Direction changes reset the scroll accumulator, so small jitter never flickers it, and horizontal carousels do not toggle it. The mini player always stays visible and slides down into the freed space - no overlap, playback controls never disappear. Switching tab or returning from Settings/Downloads/Now Playing always brings the nav back.
- Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged.

## 0.5.83
- Bottom navigation compacted: slim floating pill (custom row instead of the tall Material NavigationBar), no empty space below the Online / Library / Equalizer labels; same tabs and logic.
- Player: the +/-10 second buttons are removed. Double-tap the left side of the artwork for -10s and the right side for +10s, with a circular -10s/+10s feedback badge; the centre stays free so single taps and the companion face tap are unchanged. Video double-tap seek is unchanged.
- Like/dislike counts: shown next to the thumbs exactly as YouTube Music's own answer reports them (for example "1.2K"); when the answer carries no counts they stay hidden - never invented.
- Contrast fix: selected design-identity rows (Settings > Appearance) now use onPrimaryContainer text/check on the primaryContainer background, fixing white-on-white unreadable text with Material You + Hibiki Main in Light; verified paired colours for all identities in Light/Dark/AMOLED.
- Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged.

## 0.5.82
- Deep-audit fixes on 0.5.81 (design identities + compact heroes; playback, streaming, search, lyrics fetching, EQ, autoplay and backup logic unchanged):
- Third identity + AMOLED is true black again: its containers/surfaceVariant now dim hard toward black in AMOLED like the Waifu/Main schemes, instead of solid grey cards lifting off the black background.
- Player art mode in the third identity: "Hide thumbnail" stays hidden (0.5.81 forced the ring thumbnail back, disagreeing with the mini-player); only a stored character-face mode shows the thumbnail there. The player menu no longer offers "Character face" in that identity, and its check mark shows the mode actually displayed.
- The third identity no longer leaks elsewhere: the lock screen uses its neutral surfaces instead of the Main purple gradient, and a Terms re-show in that identity shows the default logo alone (no companion logo).
- Library and Stats heroes grow slightly with large accessibility font sizes so text never clips inside the fixed-height cards; size at normal font scale is unchanged.
- Settings identity rows are fully solid in the third identity, matching its solid-surface rule.

## 0.5.81
- Smaller, calmer premium design: the Online Quick Picks hero carousel is now a compact 192 dp card (216 dp in the third identity) instead of a near-square card filling the first screen, shelf tiles are 152 dp, and artist/album/playlist artwork headers are 168-176 dp, so songs are visible immediately. The Library greeting hero is a fixed compact 168 dp card (it previously stretched to most of the viewport), the Stats hero is 160 dp, and the Liked Music artwork collage shrinks with its cards. Carousel, dedupe and collage logic are unchanged.
- Player: the colour wash/tint overlay over the character and thumbnail is removed. Waifu and Hibiki Main show the clean background/waifu picture as before, with the artwork accent only on the ring, slider and play button; the ring player and mini-player ring are unchanged. The lyrics sheet in Waifu Theme is a plain see-through surface with no accent wash.
- Design identities (Settings > Appearance), one complete look at a time, never mixed, persisted across restarts and included in backups: Waifu Theme (the signature companion design, untouched), Hibiki Main (the existing non-waifu look), and a third identity with no waifu art anywhere in the app (neutral avatar instead of companion faces; the Settings companion picker still shows the real faces) - replaced by Blazify in 0.5.87. Existing installs keep their current look on update. Material You still applies only while Waifu Theme is off.
- Playback, streaming, search, lyrics fetching, EQ, autoplay and backup logic are unchanged.

## 0.5.80
- Deep-audit fixes on 0.5.79: dedupe keys now keep Japanese/Bangla and other non-Latin titles (they previously normalised to empty and distinct songs/playlists could collapse into one); Quick Picks dedupe uses title plus meaningful subtitle so same-title songs by different artists both show; search results dedupe by video id only, so live/remix versions are no longer hidden.
- Liked Music collage pools no longer include the Liked Music thumbs-up thumbnail itself (Your Library and shelf collages).
- Waifu artwork backdrop fade now composites offscreen, so the fade cannot punch a transparent hole through the waifu background.
- Playback, streaming, search, lyrics, EQ, autoplay and backup logic unchanged from the fixed 0.5.78 base except the dedupe fixes above.

## 0.5.79
- Real redesign pass (design inspiration: Blazify for the ring player - inspiration only, implemented Hibiki's own way; no Blazify code was copied): Quick Picks is now a horizontal pager/carousel of large full-bleed artwork cards (artwork fills the card, gradient scrim, title/artist overlaid, round play button, peek of the next card, page dots), with the remaining picks in a grid below. Shelf tiles are larger (196 dp) with gradient scrims, and section headers got an accent bar and subtitle.
- Liked Music no longer shows YouTube's giant purple thumbs-up thumbnail: it uses a 2x2 collage of real playlist/track artwork (gradient with a small heart when no artwork is available yet), in Quick Picks, shelf tiles, Your Library and the playlist header. Missing-thumbnail placeholders are capped at a small glyph everywhere.
- Duplicate fix: playlists, albums, artists and songs are deduped by id first, then by normalised title+artist, across Quick Picks, shelves, Your Library and search - the same playlist no longer appears twice.
- Player: full-screen blurred artwork backdrop now also shows in Waifu Theme, fading into the waifu background picture instead of covering her (background, character colours, logos, transparency, visualizer and EQ untouched); artwork-derived accent strengthened and now tints the ring, slider and play button in both modes. Ring progress interpolates smoothly between position updates.
- Mini player: circular thumbnail with a smoothly filling progress ring around it (rounded cap, accent colour), replacing the plain bottom progress line.
- Lyrics sheet gets an artwork-derived gradient backdrop; artist/album/playlist headers are big full-bleed artwork with overlaid titles. Bottom navigation is a floating translucent pill with a selected-tab indicator.
- Material You wallpaper colours still apply only while Waifu Theme is off and never mix with it. Playback, streaming, downloads, lyrics fetching and EQ logic are unchanged.

## 0.5.78
- Deep-audit fixes on 0.5.77 (built on the user's fixed 0.5.76 base): autoplay no longer queues songs already in the queue, device-song autoplay requires a strict title/artist match before taking related songs, and a failed/empty autoplay fetch retries after 60 s instead of never.
- Backup: restored EQ now applies live (previously the old in-memory EQ kept playing and could overwrite the restored preset); corrupt backup entries (wrong value types, invalid base64 lyrics) are rejected at validation instead of restoring empty; clearing the login on a no-login restore is checked; a mistyped import password reopens the password dialog instead of forcing a file re-pick.
- Lyrics: only the chosen chain result is cached - plain answers from providers that lost to a synced result (or to YouTube Music plain) no longer overwrite the saved store; TTML lines whose begin time is on the first word span are parsed instead of dropped.
- Player/Online: play-button icon colour follows artwork-accent luminance; Quick Picks hero is taller (4:3, closer to the reference); shelf tiles clip their ripple to the rounded tile; "Made for you" no longer repeats Quick Picks songs.

## 0.5.77
- Redesign (design inspiration: Blazify, implemented Hibiki's own way): big full-thumbnail Quick Picks hero card and shelf tiles on the Online home, full-screen artwork player background with gradient, artwork-derived accent colours, and a ring player - circular artwork inside a progress ring with elapsed / total time. Waifu Theme designs, backgrounds, logos, transparency, character colours, visualizers and EQ are untouched; Material You colours apply only while Waifu Theme is off (new toggle in Settings > Appearance) and never mix with it. Cards, rows and search are lighter see-through in Waifu Theme.
- Visualizer opacity and thickness sliders in Settings > Visualizer, with live preview, persisted; position unchanged. They apply to the in-app, lock-screen and floating visualizers.
- Endless autoplay: when a queue or playlist ends, related songs keep playing until you stop (toggle in Settings > Library, on by default). Repeat and the sleep timer still win. Works in the background.
- "Made for you" shelf on the Online home: suggestions based on your Stats top artists and songs, on top of the signed-in YouTube Music home shelves.
- Backup export/import in Settings > Backup, two types: without login (settings, stats, history, playlists, favourites, saved lyrics; restoring signs you out for a fresh sign-in) and with login details (includes the YouTube Music session, whole file password-encrypted with AES-256-GCM + PBKDF2, with an account-access warning). Import validates the file and version, confirms the overwrite, and rolls back if a write fails.
- Lyrics providers join the internal auto-fallback chain (no provider settings to manage): YouTube Music and local lyrics keep their priority, then LRCLIB, BetterLyrics, LyricsPlus, Paxsenix (Apple Music) and Lyrics.ovh as plain-text last resort. First synced lyrics win, results cached on-device (strict title/artist/duration matching where the provider returns metadata, e.g. Paxsenix), failures fall through silently.

## 0.5.76
- User's fixed base release (streaming fixes); 0.5.77 is built on this source.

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

---

# Detailed notes moved from the README (0.5.100)

The README was trimmed to the main features and how the app works; the detailed per-version feature notes, full credits, build/signing detail and known-limits write-up that used to live there are kept below, unchanged.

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
