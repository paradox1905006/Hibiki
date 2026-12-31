# Hibiki 響き

<p align="center"><img src="docs/icon.png" width="128" alt="Hibiki icon"></p>

An Android music player with a built-in equalizer, a calm
bottom-wave visualizer, your offline device library — and an
optional Online (YouTube Music) section. Hibiki means
"resonance" — let it resonate.

**Fully free, no premium tier.** Online playback is YouTube
Music only, with JioSaavn used strictly as a last-resort
fallback when a song cannot be fetched from YouTube at all.

**Version 0.5.101** · Package `com.dparadox.hibiki` · minSdk 26 · targetSdk 35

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

## Main features

- **Three design identities** — Waifu Theme, Hibiki Main and Blazify,
  switchable in Settings > Appearance, each with Light / Dark / AMOLED.
  Waifu Theme puts one of 11 anime companions (happy / shy / angry faces,
  pose backgrounds, character logos) over the Hibiki Main layout;
  Material You colours apply only while Waifu Theme is off.
- **Offline library** — your device songs, albums and artists, playlists,
  favourites, widgets, sleep timer, and a bottom wave visualizer with
  opacity and thickness sliders.
- **Online (YouTube Music)** — home and Quick Picks, search with
  Songs / Albums / Artists tabs and typing suggestions, liked music,
  uploads, like / dislike with real counts, playlist editing, downloads
  to `Download/Hibiki`, endless autoplay of related songs when the queue
  ends, and taste-based suggestions.
- **Player** — circular artwork with progress ring, compact seek slider,
  like at the left corner and dislike at the right (YouTube Music style)
  with a centred Speed pill, double-tap artwork sides to seek -10s / +10s,
  and Queue / Equalizer / Sleep timer / Lyrics in the bottom card, with
  the visualizer playing over it.
- **Equalizer** — allEQ-derived chain with credit, personal presets,
  manual preamp (-12 to +12 dB), plus Pitch (-12 to +12 semitones) and
  Reverse in a card at the top of the Equalizer screen.
- **Lyrics** — local, embedded and `.lrc` lyrics first, then synced
  lyrics from online sources with automatic fallback; shown in the
  player and on the lock screen.
- **Stats** — listening time by day / week / month / year with tappable
  graphs, and Top 5 songs and artists.
- **Backup** — export / import your library, stats, history, settings
  and playlists, with or without your YouTube Music login; a login
  backup is password-encrypted on export and decrypted with that
  password on import.
- **Logs** — Settings > Logs records playback, streaming, search,
  lyrics, download and sign-in events for troubleshooting (secrets and
  stream URLs are redacted).

**Fully free, no premium tier.**

## How it works

- Offline songs play straight from your device; no account is needed.
- The Online section talks to YouTube Music. Sign-in is optional and
  happens once in a WebView; the saved session is reused, so each song
  only asks YouTube for a fresh stream link — it is not a new sign-in.
- If a stream fetch fails, Hibiki retries with other client profiles
  and re-resolves the same song at the same position instead of
  skipping it. Only when YouTube cannot serve the song at all does it
  fall back to JioSaavn (strict title / artist / duration match, a
  3-second notice, and a Settings toggle) — never as the first choice.
- Like / dislike counts come from YouTube first, then Return YouTube
  Dislike; a count is shown only when a real source carries one, never
  invented. Device songs have no YouTube rating, so no thumbs are shown.
- Downloads are saved as audio files in `Download/Hibiki` and join the
  offline library, so they keep playing without a connection.

## Install

Download the APK from the
[GitHub releases](https://github.com/paradox1905006/Hibiki/releases)
and install it (Android 8 / API 26 or newer). No Play Store, no account
needed for the offline player.

## Build

Open the project in Android Studio (AGP 8.5.2, Kotlin 2.0.20,
Compose BOM 2024.09.03, Media3 1.4.1, Gradle 8.7 wrapper included) and
run, or:

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

Release builds use R8 (minify + shrink resources) with keep rules in
`app/proguard-rules.pro`. Debug and release signing both enable
**V1, V2 and V3 signing together**. To sign with your own keystore,
create `keystore.properties` in the project root (`storeFile`,
`storePassword`, `keyAlias`, `keyPassword`) or supply `HIBIKI_KEYSTORE`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` as environment
variables; without either, release builds fall back to the debug key so
the APK still installs for testing. Never commit your keystore or
passwords. Because the app requires Android 8 (API 26), verify V1
explicitly with `apksigner verify --min-sdk-version 21 --verbose
--print-certs app/build/outputs/apk/release/app-release.apk`.

## Credits

Hibiki is written for D.Paradox and builds on open-source projects
(full credit detail in [CHANGELOG.md](CHANGELOG.md)):

- **Lune** — Compose music player: structure and animation feel
  (inspiration only).
- **allEQ** (GPL-3.0) — the equalizer system and the author's own
  preset values. Thank you, allEQ.
- **Metrolist** (GPL-3.0, https://github.com/MetrolistGroup/Metrolist) —
  Online (YouTube Music) protocol patterns, the WebView sign-in flow
  (ported with permission, GPL-3.0 headers kept) and design
  inspiration. Thank you, Metrolist.
- **InterTune** (GPL-3.0, https://github.com/ItzSkyeYT/InterTune) —
  stream-resolver client order and fallback lessons, re-implemented in
  Hibiki's own client. Thank you, InterTune.
- **Blazify** (GPL-3.0, https://github.com/rajendra7169/blazify) —
  design inspiration for the Blazify identity and the ring player;
  implemented Hibiki's own way. Thank you, Blazify.
- **Return YouTube Dislike** (https://returnyoutubedislike.com) — the
  public API behind the dislike count (only the video ID is sent; can
  be turned off in Settings > Library).
- **Shirabe** (GPL-3.0, https://github.com/saha-likhon/shirabe) — a
  Hibiki fork whose instant-play streaming taught exact user-agent
  matching per client and persisted visitorData reuse.

## Online — known limits

- Using the Online section to access YouTube Music may violate
  YouTube's Terms of Service; you use it at your own risk. Signing in
  is optional.
- A track every client serves ciphered-only cannot play (Hibiki has no
  signature decipher); the app says so, and the JioSaavn fallback may
  cover it.
- Stream URLs expire, so a queued Online track restored after the app
  is killed may fail once — re-tap it to re-resolve. Downloaded tracks
  never expire.
- No casting, Listen Together, Last.fm scrobbling or Shazam.

## Changelog

Version history and the detailed feature notes live in
[CHANGELOG.md](CHANGELOG.md).

## License

GPL-3.0 — see [LICENSE](LICENSE).
