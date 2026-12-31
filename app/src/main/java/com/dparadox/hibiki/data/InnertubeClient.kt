// Hibiki — GPL-3.0. Minimal YouTube Music (Innertube) client.
//
// This is a clean-room port of the *protocol* Metrolist uses
// (GPL-3.0, https://github.com/MetrolistGroup/Metrolist), not a
// copy of its code: Metrolist's API layer is the external JitPack
// artifact `com.github.MetrolistGroup.innertubex:innertubex`
// (pinned commit 1956379e0a4518760b667e673e5ab60460314842), whose
// source is not in this workspace. Hibiki instead talks to the
// same public Innertube endpoints directly with HttpURLConnection
// + org.json (both already in the Android framework), following
// the patterns in Metrolist's YouTubeRepository:
//   - WEB_REMIX client, session snapshot (cookie + visitorData)
//   - SAPISIDHASH auth for signed-in calls
//   - likeVideo / subscribeChannel / playlist edits gated on a
//     SAPISID cookie
//
// KNOWN LIMITS (do not claim otherwise):
// - No PO-token attestation and no SABR streaming (Metrolist's
//   PageBoundPoTokenMinter / SabrPlaybackStreams). streamUrl()
//   only returns formats YouTube serves with a direct `url`
//   (usually itag 140 AAC / 251 Opus). Tracks served only with a
//   ciphered signature (signatureCipher) return null — playback
//   of those needs the signature decipher, which is NOT
//   implemented here. CORRECTION (2026-12-24, live-verified
//   with the exact app request): the 0.5.30 sts fix was real
//   but PARTIAL. Without signatureTimestamp the player returns
//   UNPLAYABLE with zero formats (the bug 0.5.30 fixed — one
//   lucky track with a direct itag-140 URL then played). But
//   many tracks genuinely return ONLY ciphered formats even
//   WITH the current sts: official YTM songs usually have a
//   direct URL, while channel-upload videos and podcast
//   episodes usually do not on WEB_REMIX (probed: "ER DRIFT",
//   "Avash" episode — 4 audio formats, 0 direct, all
//   ciphered). See the CIPHERED STREAMS note below for how
//   0.5.33 solves this with the ANDROID client fallback.
// - CIPHERED STREAMS — SOLVED 0.5.33 (live-probed 2026-12-24):
//   WEB_REMIX returns only ciphered formats for many tracks
//   (channel-upload videos, podcast episodes), but the ANDROID
//   player client (clientVersion 20.10.38, androidSdkVersion 34)
//   returns DIRECT audio URLs for the SAME videoIds — probed
//   live for ER DRIFT, the Avash episode and a direct track:
//   6/6, 6/6 and 2/2 audio formats direct (itags 139/140/249/
//   251/599/600), and a Range GET on a returned URL answered
//   HTTP 206 audio/mp4. streamUrlDetailed() therefore falls
//   back to the ANDROID client whenever WEB_REMIX answers
//   CIPHERED_ONLY. No signature decipher and no PO token are
//   needed for this path, and no new dependency was added.
//   (Older ANDROID versions, e.g. 19.09.37 + sdk 30, answer
//   HTTP 400 — the exact client version above is required.)
// - Home (2026-12-24, live-verified): the first home page for a
//   signed-out / new / low-history account is playlist and album
//   CARDS, not tracks — home() keeps them as tappable tiles, tries
//   one continuation, and falls back to Top songs (FEmusic_charts)
//   when the home feed has no songs. A signed-in request answered
//   as signed-out (logged_in=0) is detected and reported instead
//   of silently showing the guest feed. Visitor data is refreshed
//   from every browse/search responseContext (guest session).
// - Region: YouTube Music may be unavailable in some regions
//   (same caveat as Metrolist's README).
// - Mutation responses are checked for a body error / a
//   non-SUCCEEDED status (checkInnertubeSuccess), not just HTTP
//   200. Playlist edits use browse/edit_playlist with
//   ACTION_ADD_VIDEO / ACTION_REMOVE_VIDEO (ytmusicapi
//   edit_playlist protocol, verified against ytmusicapi and
//   Metrolist's YouTubePlaylistEdits patterns). Like status is
//   NOT fetched from the server (no cheap per-track endpoint
//   for WEB_REMIX): the UI shows the locally persisted state,
//   written only after a successful call.
//
// 0.5.39 — MAXIMUM METROLIST PORT (user's explicit demand,
// 2026-12-24 21:31): the online engine now follows Metrolist
// as closely as Hibiki can without the external InnertubeX
// binary — LoginScreen + navigation (0.5.38), AuthManager's
// validation shape (account menu, sessionIndex as authUser,
// SAPISID preference order), DefaultStreamResolver's strategy
// (parallel race, stream cache, single-flight dedup, failed
// client exclusion + failure reporting from the player), and
// YouTubeAccountParser's account-header parse. What is still
// NOT ported, honestly: the InnertubeX extractor itself (SABR
// streaming, PO-token attestation, signature decipher live in
// that external JitPack binary, whose source is not in this
// workspace), the account picker / accounts list, the
// delegated (brand-page) session PageId, TV mode, and token
// login. Hibiki's own player requests below are the stand-in
// for the extractor, and they are live-probed, not copied.
package com.dparadox.hibiki.data

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One playable YouTube Music track, as shown in a shelf / search. */
data class OnlineTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val thumbnailUrl: String?,
    /** Artist channel id (browseId), when the row carried one. */
    val channelId: String? = null,
    /** Playlist-item id, only for rows inside a playlist. */
    val setVideoId: String? = null,
    /** YouTube's kind of row ("MUSIC_VIDEO_TYPE_ATV" = a song), "" if unsaid. */
    val videoType: String = "",
    /** Still in the playlist but no longer playable on YouTube. */
    val unavailable: Boolean = false
) {
    /** A local Song that ExoPlayer can play from a resolved stream URL. */
    fun toSong(streamUrl: String): Song {
        // Id comes from OnlineId: disjoint from the SAF folder
        // range and the MediaStore range, and the same for the
        // downloaded copy of this videoId (see OnlineLibrary.kt).
        val id = OnlineId.idFor(videoId)
        return Song(
            id = id,
            title = title,
            artist = artist,
            album = album,
            albumId = 0L,
            durationMs = durationMs,
            uri = android.net.Uri.parse(streamUrl),
            source = "YouTube Music",
            storage = "Online",
            // Carry the YTM thumbnail through: albumId is 0 for
            // online songs, so without this the playing Song has
            // no art at all and SHOW_THUMBNAIL falls back to the
            // companion face (0.5.36 audit fail).
            thumbnailUrl = thumbnailUrl
        )
    }
}

/** One selectable picture quality; [url] already carries the sound. */
data class VideoQuality(val height: Int, val label: String, val url: String)

/** Video qualities for a song, or none and the [reason]. */
data class VideoResult(val qualities: List<VideoQuality>, val reason: String)

/** One subscribed artist in the signed-in user's library. */
data class OnlineArtist(
    val browseId: String,
    val name: String,
    /** Subscriber count text as YouTube shows it ("" when absent). */
    val subscriberCount: String,
    val thumbnailUrl: String?
)

/** The signed-in account's library (0.5.33): Liked Music is a playlist with id "LM". */
data class OnlineLibraryResult(
    /** False when there is no signed-in session (guest) — the UI must prompt to sign in. */
    val signedIn: Boolean,
    val playlists: List<OnlinePlaylist>,
    val artists: List<OnlineArtist>,
    val detail: String
) {
    /** Liked Music auto-playlist, always first when signed in. */
    val likedMusic: OnlinePlaylist =
        OnlinePlaylist(id = "LM", title = "Liked Music", trackCount = 0, thumbnailUrl = null)
}

/** One home/search shelf: a titled row of tracks. */
data class OnlineShelf(
    val title: String,
    val tracks: List<OnlineTrack>,
    /** Playlist / album / artist / mix cards on the shelf (tap to open). */
    val tiles: List<OnlineBrowseTile> = emptyList()
)

enum class BrowseTileKind { PLAYLIST, ALBUM, ARTIST, MIX, OTHER }

/** A tappable playlist / album / artist / mix card from a home shelf. */
data class OnlineBrowseTile(
    val browseId: String,
    val params: String?,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val kind: BrowseTileKind
)

/**
 * Why a home load ended the way it did. Shown to the user (the
 * [HomeLoadResult.detail] line), never a bare "couldn't load".
 */
enum class HomeProblem {
    NONE,
    /** No network / timed out / DNS — the request never reached YouTube. */
    TRANSPORT,
    /** YouTube answered with a non-200 HTTP status. */
    HTTP_ERROR,
    /**
     * The app is signed in but YouTube answered as signed-out
     * (GFEEDBACK logged_in=0). YouTube silently treats a stale /
     * rejected session as anonymous instead of erroring, so this
     * must be detected from the response, not from HTTP status.
     */
    SIGNED_OUT_RESPONSE,
    /** The feed answered 200 but contained no playable tracks at all. */
    EMPTY_NO_TRACKS,
    /** The feed answered 200 with only playlist/album cards, no tracks. */
    EMPTY_CARDS_ONLY
}

/** Full result of a home load: shelves plus the diagnosis. */
data class HomeLoadResult(
    val shelves: List<OnlineShelf>,
    val problem: HomeProblem,
    /** Short technical reason, safe to show (no cookies / tokens). */
    val detail: String,
    /** GFEEDBACK logged_in from the response, null when unknown. */
    val loggedIn: Boolean?,
    /** Fresh visitorData from responseContext, "" when none. */
    val visitorData: String,
    val httpStatus: Int,
    /** True when the shelves came from the Top-songs fallback feed. */
    val usedChartsFallback: Boolean = false
)

/** Full result of a search: tracks plus the diagnosis. */
data class SearchLoadResult(
    val tracks: List<OnlineTrack>,
    val problem: HomeProblem,
    val detail: String,
    val visitorData: String,
    val httpStatus: Int
)

/** A resolved playable audio stream. */
data class OnlineStream(
    val url: String,
    val mimeType: String,
    val itag: Int,
    val bitrate: Long,
    /** AAC (audio/mp4) variant from the same answer, used for downloads. */
    val m4a: OnlineStream? = null
)

/** Why a stream resolve ended the way it did — shown to the user, never a bare null. */
enum class StreamProblem {
    NONE,
    /** No network / timed out / DNS. */
    TRANSPORT,
    /** YouTube answered with a non-200 HTTP status. */
    HTTP_ERROR,
    /** playabilityStatus was not OK (e.g. LOGIN_REQUIRED, UNPLAYABLE) — reason included. */
    NOT_PLAYABLE,
    /** Formats exist but every audio format is ciphered (no direct URL). */
    CIPHERED_ONLY,
    /** Playable response, but no audio format at all. */
    NO_AUDIO_FORMAT
}

data class StreamResult(
    val stream: OnlineStream?,
    val problem: StreamProblem,
    /** Short technical reason, safe to show (no cookies / tokens). */
    val detail: String,
    /**
     * True when playabilityStatus was LOGIN_REQUIRED. The chain
     * in streamUrlDetailed treats this as retryable (a bad /
     * stale visitorData looks exactly like this for the
     * VISIONOS client), NOT as "the user must sign in".
     */
    val loginRequired: Boolean = false
)

enum class OnlineLike { LIKED, DISLIKED, NONE }

/**
 * Minimal Innertube client for the YouTube Music web client
 * (WEB_REMIX). All calls are POSTs to
 * https://music.youtube.com/youtubei/v1/<endpoint>?key=<API_KEY>
 * with a `context.client` block. Every function returns null /
 * false on any failure (HTTP error, bad JSON, missing fields) and
 * never throws to callers.
 */
object InnertubeClient {
    // Public WEB_REMIX (YouTube Music web) API key, the same one
    // public Innertube clients use. It is not a secret and is not
    // tied to any account.
    private const val API_KEY = "[REDACTED-SECRET]"
    private const val BASE_URL = "https://music.youtube.com/youtubei/v1/"
    private const val CLIENT_VERSION = "1.20260120.01.00"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    /** Leading subtitle words that name the row kind, not the artist. */
    private val SEARCH_KIND_WORDS = setOf(
        "Song", "Video", "Album", "Artist", "Playlist",
        "Episode", "Podcast", "Single", "EP"
    )

    private fun contextJson(auth: OnlineAuthState): JSONObject {
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "en")
            .put("gl", "US")
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        val user = JSONObject()
        // 0.5.40: the request body has NO "dataSyncId" field —
        // the account identity goes in "user.onBehalfOfUser"
        // (InterTune Context.User: lockedSafetyMode +
        // onBehalfOfUser, set to the dataSyncId only when the
        // client supports login). The old code sent
        // "dataSyncId", which YouTube ignores as an unknown
        // field — so signed-in requests carried NO account
        // identity in the body at all.
        if (auth.signedIn && auth.dataSyncId.isNotBlank()) {
            user.put("onBehalfOfUser", auth.dataSyncId)
        }
        val context = JSONObject().put("client", client)
        if (user.length() > 0) context.put("user", user)
        return JSONObject().put("context", context)
    }

    /**
     * ANDROID player client context (0.5.33 ciphered fallback).
     * Live-probed 2026-12-24: this exact client (version
     * 20.10.38, androidSdkVersion 34, Pixel 8) returns direct
     * audio URLs for videoIds WEB_REMIX serves only ciphered.
     * Older versions (19.09.37 + sdk 30) answer HTTP 400, so
     * these values must not be "updated" casually. The SAPISID
     * cookie / SAPISIDHASH header are added by postDetailed()
     * exactly as for WEB_REMIX, so signed-in calls work the
     * same way (signed-in ANDROID playback itself was not
     * live-probed here — no account session was available).
     */
    private fun androidContextJson(auth: OnlineAuthState): JSONObject {
        val client = JSONObject()
            .put("clientName", "ANDROID")
            .put("clientVersion", "20.10.38")
            .put("androidSdkVersion", 34)
            .put("deviceMake", "Google")
            .put("deviceModel", "Pixel 8")
            .put("osName", "Android")
            .put("osVersion", "14")
            .put("hl", "en")
            .put("gl", "US")
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        val user = JSONObject()
        // 0.5.40: onBehalfOfUser, not dataSyncId (see
        // contextJson above).
        if (auth.signedIn && auth.dataSyncId.isNotBlank()) {
            user.put("onBehalfOfUser", auth.dataSyncId)
        }
        val context = JSONObject().put("client", client)
        if (user.length() > 0) context.put("user", user)
        return JSONObject().put("context", context)
    }

    /**
     * VISIONOS player client context (0.5.34 — the InterTune
     * lesson, from https://github.com/ItzSkyeYT/InterTune,
     * GPL-3.0, innertube YouTubeClient.kt + docs/403.md, read
     * on the web 2026-12-24; protocol pattern only, no code
     * copied). Apple Vision Pro, client id 101: YouTube does
     * NOT demand a proof-of-origin token from it, and it needs
     * NO signature deobfuscation — it hands over direct audio
     * URLs for tracks WEB_REMIX serves only ciphered. It DOES
     * need a real visitorData to clear the bot check
     * (live-probed 2026-12-24: with a fresh visitorData from
     * the music.youtube.com homepage, ER DRIFT returned 5
     * direct audio URLs and the direct track 2; with no
     * visitorData at all the same request answered
     * LOGIN_REQUIRED "Sign in to confirm you're not a bot").
     * loginSupported = false, so no dataSyncId / user block
     * is sent and no signatureTimestamp is used.
     *
     * Variants (same InterTune source, "for the day YouTube
     * stops taking it the way this app says it"): 1.04 and
     * the Safari user agent. They are tried in order after
     * 1.02, before ANDROID.
     */
    private const val ANDROID_USER_AGENT =
        "com.google.android.youtube/20.10.38 (Linux; U; Android 14; Pixel 8)"
    private const val VISIONOS_USER_AGENT =
        "com.google.ios.youtube/1.02 (RealityDevice17,1; U; visionOS 2_3)"
    private const val VISIONOS_1_04_USER_AGENT =
        "com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; US)"
    private const val VISIONOS_SAFARI_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

    private fun visionosContextJson(
        auth: OnlineAuthState,
        clientVersion: String,
        osVersion: String
    ): JSONObject {
        val client = JSONObject()
            .put("clientName", "VISIONOS")
            .put("clientVersion", clientVersion)
            .put("osName", "visionOS")
            .put("osVersion", osVersion)
            .put("deviceMake", "Apple")
            .put("deviceModel", "RealityDevice17,1")
            .put("hl", "en")
            .put("gl", "US")
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        // No "user" block: VISIONOS does not support login
        // (InterTune YouTubeClient.loginSupported = false), and
        // streams are asked signed-out first even while the user
        // is signed in to the app — only the last-resort
        // WEB_REMIX attempt uses the account (see
        // streamUrlDetailed, "Use my account to play" pattern).
        return JSONObject().put("context", JSONObject().put("client", client))
    }

    /**
     * ANDROID_VR (Oculus) player client (0.5.65): another
     * tokenless client that returns direct URLs, added after
     * many songs suddenly stuck loading — if YouTube starts
     * refusing the VISIONOS/ANDROID media URLs, this gives
     * the race one more independent client to win with.
     */
    private const val ANDROID_VR_USER_AGENT =
        "com.google.android.apps.youtube.vr.oculus/1.56.21 " +
            "(Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip"

    private fun androidVrContextJson(auth: OnlineAuthState): JSONObject {
        val client = JSONObject()
            .put("clientName", "ANDROID_VR")
            .put("clientVersion", "1.56.21")
            .put("androidSdkVersion", 32)
            .put("deviceMake", "Oculus")
            .put("deviceModel", "Quest 3")
            .put("osName", "Android")
            .put("osVersion", "12L")
            .put("hl", "en")
            .put("gl", "US")
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        return JSONObject().put("context", JSONObject().put("client", client))
    }

    /**
     * 0.5.69 extra fallback client profiles. A user agent alone
     * does nothing: googlevideo binds a signed URL to the
     * InnerTube client that resolved it (the c= parameter), so
     * each profile is a coherent identity — clientName,
     * clientVersion, device/OS fields and matching UA together
     * (versions from Metrolist's YouTubeClient / yt-dlp's client
     * table, read 2026-12-28). They run only after the main
     * race fails, one at a time with pacing, so they add no
     * burst while v102/android are healthy. A profile whose
     * media fetch 403s or that answers a bot check is
     * blacklisted for the session like vr/android.
     */
    private fun profileContextJson(
        auth: OnlineAuthState,
        clientName: String,
        clientVersion: String,
        osName: String? = null,
        osVersion: String? = null,
        deviceMake: String? = null,
        deviceModel: String? = null,
        androidSdkVersion: Int? = null,
        embedded: Boolean = false
    ): JSONObject {
        val client = JSONObject()
            .put("clientName", clientName)
            .put("clientVersion", clientVersion)
            .put("hl", "en")
            .put("gl", "US")
        if (osName != null) client.put("osName", osName)
        if (osVersion != null) client.put("osVersion", osVersion)
        if (deviceMake != null) client.put("deviceMake", deviceMake)
        if (deviceModel != null) client.put("deviceModel", deviceModel)
        if (androidSdkVersion != null) {
            client.put("androidSdkVersion", androidSdkVersion)
        }
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        val context = JSONObject().put("client", client)
        if (embedded) {
            context.put(
                "thirdParty",
                JSONObject().put("embedUrl", "https://www.youtube.com/")
            )
        }
        return JSONObject().put("context", context)
    }

    private data class ClientProfile(
        val tag: String,
        val context: JSONObject,
        val userAgent: String,
        val includeSts: Boolean
    )

    private fun extraClientProfiles(guest: OnlineAuthState): List<ClientProfile> =
        listOf(
            ClientProfile(
                "ios",
                profileContextJson(
                    guest, "IOS", "20.10.4",
                    osName = "iPhone", osVersion = "18.3.2.22D82",
                    deviceMake = "Apple", deviceModel = "iPhone16,2"
                ),
                "com.google.ios.youtube/20.10.4 " +
                    "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                includeSts = false
            ),
            ClientProfile(
                "android_music",
                profileContextJson(
                    guest, "ANDROID_MUSIC", "8.25.52",
                    osName = "Android", osVersion = "14",
                    androidSdkVersion = 34
                ),
                "com.google.android.apps.youtube.music/8.25.52 " +
                    "(Linux; U; Android 14) gzip",
                includeSts = false
            ),
            ClientProfile(
                "tv_embed",
                profileContextJson(
                    guest, "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0",
                    embedded = true
                ),
                "Mozilla/5.0 (PlayStation; PlayStation 4/12.02) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                    "Version/15.4 Safari/605.1.15",
                includeSts = true
            ),
            ClientProfile(
                "tv",
                profileContextJson(guest, "TVHTML5", "7.20250219.14.00"),
                "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                includeSts = true
            ),
            ClientProfile(
                "web_creator",
                profileContextJson(guest, "WEB_CREATOR", "1.20250312.03.01"),
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) " +
                    "Gecko/20100101 Firefox/128.0",
                includeSts = true
            ),
            // 0.5.73 Shirabe-fork profiles: iOS Producer
            // (two device variants), Samsung TV and Web
            // Safari. Same paced fallback + session
            // blacklist rules as the profiles above; a
            // profile YouTube refuses simply falls through.
            ClientProfile(
                "ios_producer",
                profileContextJson(
                    guest, "IOS_PRODUCER", "20.10.4",
                    osName = "iPhone", osVersion = "18.3.2.22D82",
                    deviceMake = "Apple", deviceModel = "iPhone16,2"
                ),
                "com.google.ios.ytproducer/20.10.4 " +
                    "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                includeSts = false
            ),
            ClientProfile(
                "ios_producer_ipad",
                profileContextJson(
                    guest, "IOS_PRODUCER", "20.10.4",
                    osName = "iPad", osVersion = "18.3.2.22D82",
                    deviceMake = "Apple", deviceModel = "iPad16,3"
                ),
                "com.google.ios.ytproducer/20.10.4 " +
                    "(iPad16,3; U; CPU OS 18_3_2 like Mac OS X;)",
                includeSts = false
            ),
            ClientProfile(
                "tv_samsung",
                profileContextJson(
                    guest, "TVHTML5", "7.20250219.14.00",
                    deviceMake = "Samsung", deviceModel = "QN65Q80C"
                ),
                "Mozilla/5.0 (SMART-TV; Linux; Tizen 7.0) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "SamsungBrowser/6.0 Chrome/108.0.5359.1 TV Safari/537.36",
                includeSts = true
            ),
            ClientProfile(
                "web_safari",
                profileContextJson(guest, "WEB", "2.20250312.04.00"),
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                    "Version/26.0 Safari/605.1.15",
                includeSts = true
            ),
            ClientProfile(
                "web_plain",
                profileContextJson(guest, "WEB", "2.20250312.04.00"),
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) " +
                    "Gecko/20100101 Firefox/128.0",
                includeSts = true
            )
        )

    /**
     * A signed-out copy of a session: cookies and verification
     * flags stripped, visitorData kept. VISIONOS (and the
     * InterTune playback rule) asks for audio anonymously
     * even while the user is signed in — the account is only
     * used for library / likes / playlists, and for playback
     * as a last resort via WEB_REMIX.
     */
    private fun guestAuth(auth: OnlineAuthState): OnlineAuthState =
        auth.copy(
            signedIn = false,
            cookie = "",
            sessionVerified = false,
            sessionRejected = false,
            // A visitorData refreshed by an earlier play is
            // reused instead of starting anonymous with none
            // (which is what made VISIONOS answer
            // LOGIN_REQUIRED and forced a homepage fetch).
            visitorData = auth.visitorData.ifBlank { cachedVisitorData }
        )

    /**
     * Fresh visitorData from the music.youtube.com homepage
     * (the same page OnlineStsStore already fetches for the
     * player jsUrl). VISIONOS answers LOGIN_REQUIRED when the
     * visitorData is missing or stale, so the player chain
     * refreshes it and retries once instead of failing the
     * track. Never throws; "" on any failure. No cookies or
     * tokens are involved. The fresh value is kept in memory
     * (cachedVisitorData) so the NEXT track does not pay for
     * another homepage fetch — a refresh used to run inside
     * the chain on every LOGIN_REQUIRED answer.
     */
    @Volatile
    private var cachedVisitorData: String = ""

    /**
     * 0.5.73: persist a refreshed visitorData (Shirabe lesson:
     * visitorData is kept and reused across restarts, not
     * re-fetched per session). MainActivity registers the
     * OnlineAuthStore writer at startup; refreshVisitorData
     * already kept the value in memory only, so a process
     * restart paid a homepage fetch again and could start
     * with a stale stored value.
     */
    @Volatile
    var onVisitorDataRefreshed: ((String) -> Unit)? = null

    /**
     * 0.5.73: exact resolving-client UA per stream URL. The
     * c= parameter alone cannot tell VISIONOS 1.02 / 1.04 /
     * Safari apart, so the media fetch used to wear the 1.02
     * UA for all three — a client/UA mismatch googlevideo
     * can 403. Every resolve registers its URLs here; the
     * datasource asks here first and only falls back to the
     * c= mapping for URLs it has never seen (e.g. restored
     * queue after process death).
     */
    private val streamUserAgents = LinkedHashMap<String, String>()

    @Synchronized
    fun registerStreamUserAgent(url: String, userAgent: String) {
        if (url.isBlank() || userAgent.isBlank()) return
        streamUserAgents[url] = userAgent
        while (streamUserAgents.size > 128) {
            streamUserAgents.remove(streamUserAgents.keys.first())
        }
    }

    @Synchronized
    fun userAgentForStreamUrl(url: String): String? = streamUserAgents[url]

    private suspend fun refreshVisitorData(): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("https://music.youtube.com/")
                as HttpURLConnection).apply {
                // Short timeouts: this runs inside the play
                // chain now, and a hanging homepage fetch used
                // to add up to 25 s to tap-to-play on a slow
                // connection before any player request ran.
                connectTimeout = 5_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext ""
            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val key = "\"visitorData\":\""
            val start = html.indexOf(key)
            if (start < 0) return@withContext ""
            val valueStart = start + key.length
            val end = html.indexOf('"', valueStart)
            if (end < 0) return@withContext ""
            val fresh = html.substring(valueStart, end).takeIf { it.isNotBlank() } ?: ""
            if (fresh.isNotBlank()) {
                cachedVisitorData = fresh
                onVisitorDataRefreshed?.invoke(fresh)
            }
            fresh
        } catch (e: Exception) {
            ""
        }
        // 0.5.69: no disconnect() — with streams closed above,
        // HttpURLConnection returns the socket to its keep-alive
        // pool, so the next resolve reuses the connection (the
        // main practical gain OkHttp would have brought, without
        // a new dependency; HTTP 403 is YouTube judging the
        // client/IP, not the HTTP library).
    }

    /** Raw POST result: HTTP status plus the parsed body (null on failure). */
    private data class PostOutcome(
        val status: Int,
        val json: JSONObject?,
        /** Short transport reason ("timed out", "no internet"), null when the request ran. */
        val transportError: String?
    )

    /**
     * Raw POST that keeps the failure instead of swallowing it.
     * The old code returned null for every failure (transport,
     * HTTP 403, bad JSON all looked identical), so the UI could
     * only say "couldn't load" and Retry re-ran the same blind
     * failure. Callers now get the status and a short reason.
     * No cookie / token ever goes into the reason string.
     */
    private fun postDetailed(
        endpoint: String,
        body: JSONObject,
        auth: OnlineAuthState,
        userAgent: String = USER_AGENT,
        // Player calls pass short timeouts (4 s / 8 s): a
        // healthy player answer lands in under a second, and a
        // hanging attempt must fail fast so the parallel race
        // can move on — the old 10 s / 15 s per attempt, times
        // five sequential clients, was the 30–40 s tap-to-play.
        // Browse / search / lyrics keep the patient defaults.
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
        // 0.5.93: the like-count fallback asks the plain
        // YouTube WEB client (www.youtube.com) instead of
        // YouTube Music. Defaults keep every existing call
        // byte-identical; sendAuth=false keeps the account
        // cookie / SAPISIDHASH off that request entirely.
        baseUrl: String = BASE_URL,
        apiKey: String = API_KEY,
        origin: String = "https://music.youtube.com",
        sendAuth: Boolean = true,
        clientNameHeader: String? = null
    ): PostOutcome {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl$endpoint?key=$apiKey")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Origin", origin)
                setRequestProperty("Referer", "$origin/")
                // 0.5.40: the per-request headers InterTune's
                // InnerTube sends on every call (the old code
                // sent none of these).
                setRequestProperty("X-Origin", origin)
                setRequestProperty(
                    "X-YouTube-Client-Name",
                    clientNameHeader
                        ?: body.optJSONObject("context")
                            ?.optJSONObject("client")
                            ?.optString("clientName", "WEB_REMIX")
                        ?: "WEB_REMIX"
                )
                setRequestProperty(
                    "X-YouTube-Client-Version",
                    body.optJSONObject("context")?.optJSONObject("client")
                        ?.optString("clientVersion", CLIENT_VERSION) ?: CLIENT_VERSION
                )
                if (auth.visitorData.isNotBlank()) {
                    setRequestProperty("X-Goog-Visitor-Id", auth.visitorData)
                }
                if (sendAuth && auth.cookie.isNotBlank()) {
                    setRequestProperty("Cookie", auth.cookie)
                }
                if (sendAuth && auth.hasSapCookie) {
                    // The account index the session belongs to:
                    // SESSION_INDEX from window.yt.config_, the
                    // same value Metrolist sends as authUser
                    // (AuthManager.sanitizeAuthUser). The old code
                    // hardcoded "0" here while capturing (and
                    // storing) the real sessionIndex — for any
                    // account that is not the device's first
                    // Google account, YouTube then saw a cookie
                    // for account N presented as account 0 and
                    // answered logged_in=0: "session rejected"
                    // for a real sign-in.
                    setRequestProperty(
                        "X-Goog-AuthUser",
                        auth.sessionIndex.toString()
                    )
                }
                if (sendAuth) {
                    OnlineAuthStore.sapisidHashHeader(auth)
                        ?.let { header ->
                            setRequestProperty(
                                "Authorization", header
                            )
                        }
                }
            }
            connection.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                // Drain the error body so the connection can close
                // cleanly; its text is NOT kept (it can echo the
                // request) — only the status is reported.
                runCatching {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }
                }
                return PostOutcome(status, null, null)
            }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val json = try {
                JSONObject(text)
            } catch (e: Exception) {
                return PostOutcome(status, null, "unreadable response")
            }
            PostOutcome(status, json, null)
        } catch (e: java.net.SocketTimeoutException) {
            PostOutcome(-1, null, "timed out")
        } catch (e: java.net.UnknownHostException) {
            PostOutcome(-1, null, "no internet / DNS")
        } catch (e: java.io.IOException) {
            PostOutcome(-1, null, "connection failed")
        } catch (e: Exception) {
            PostOutcome(-1, null, "request failed")
        } finally {
            connection?.disconnect()
        }
    }

    /** Raw POST; null on any transport / HTTP / JSON failure. */
    private fun post(
        endpoint: String,
        body: JSONObject,
        auth: OnlineAuthState
    ): JSONObject? {
        val outcome = postDetailed(endpoint, body, auth)
        return if (outcome.status == HttpURLConnection.HTTP_OK) outcome.json else null
    }

    /** GFEEDBACK logged_in from a response (1 = signed in, 0 = signed out), null when absent. */
    /**
     * "logged_in" from a browse/player answer. Primary source:
     * responseContext.serviceTrackingParams, service GFEEDBACK,
     * param logged_in ("1"/"0") — verified against a real
     * signed-out home answer 2026-12-24. Fallback:
     * responseContext.mainAppWebResponseContext.loggedIn
     * (boolean) when the GFEEDBACK param is absent, so a
     * changed response shape does not silently read "unknown"
     * and leave a real sign-in unconfirmed. Returns null only
     * when neither location says anything.
     */
    private fun loggedInFlag(response: JSONObject?): Boolean? {
        val context = response?.optJSONObject("responseContext")
        val params = context?.optJSONArray("serviceTrackingParams")
        if (params != null) {
            for (i in 0 until params.length()) {
                val entry = params.optJSONObject(i) ?: continue
                if (entry.optString("service", "") != "GFEEDBACK") continue
                val inner = entry.optJSONArray("params") ?: continue
                for (j in 0 until inner.length()) {
                    val param = inner.optJSONObject(j) ?: continue
                    if (param.optString("key", "") == "logged_in") {
                        return param.optString("value", "") == "1"
                    }
                }
            }
        }
        val mainApp = context?.optJSONObject("mainAppWebResponseContext")
        if (mainApp != null && mainApp.has("loggedIn")) {
            return mainApp.optBoolean("loggedIn")
        }
        return null
    }

    /** Fresh visitorData YouTube returns in responseContext ("" when none). */
    private fun responseVisitorData(response: JSONObject?): String =
        response?.optJSONObject("responseContext")
            ?.optString("visitorData", "") ?: ""

    /**
     * The signed-in account's identity, ported from Metrolist's
     * YouTubeRepository.getAccountInfo + YouTubeAccountParser
     * (shared/.../api/, GPL-3.0; parser shape only — the
     * InnertubeX AccountInfo model is replaced by
     * [OnlineAccountInfo] here). Metrolist validates a captured
     * session with the account MENU endpoint, not with a home
     * browse: POST account/account_menu, retry once after 1 s on
     * 401/403 (an expired session can answer 403 once and then
     * succeed), and read activeAccountHeaderRenderer — name,
     * email, channel handle, photo — anywhere in the body. A
     * signed-out answer has no such header, so null here means
     * "this session is not a signed-in account", not "network
     * error". Live-probed 2026-12-24: the endpoint answers
     * HTTP 200 signed-out with no header (browse with
     * FEmusic_account_menu answers 400 — that browseId is not
     * a thing).
     */
    data class OnlineAccountInfo(
        val name: String,
        val email: String,
        val channelHandle: String,
        val thumbnailUrl: String
    )

    private fun runsTextOrSimple(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs") ?: return obj.optString("simpleText", "")
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "") ?: "")
        }
        return sb.toString()
    }

    private fun findAccountHeader(value: Any?): JSONObject? {
        when (value) {
            is JSONObject -> {
                value.optJSONObject("activeAccountHeaderRenderer")?.let { return it }
                val keys = value.keys()
                while (keys.hasNext()) {
                    findAccountHeader(value.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    findAccountHeader(value.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    suspend fun getAccountInfo(auth: OnlineAuthState): OnlineAccountInfo? =
        withContext(Dispatchers.IO) {
            for (attempt in 0 until 2) {
                if (attempt > 0) kotlinx.coroutines.delay(1_000)
                val outcome = postDetailed("account/account_menu", contextJson(auth), auth)
                if (outcome.status == 401 || outcome.status == 403) continue
                val header = outcome.json?.let { findAccountHeader(it) } ?: return@withContext null
                val name = runsTextOrSimple(header.optJSONObject("accountName"))
                    .ifBlank { return@withContext null }
                val thumbs = header.optJSONObject("accountPhoto")
                    ?.optJSONArray("thumbnails")
                var thumb = ""
                if (thumbs != null) {
                    for (i in 0 until thumbs.length()) {
                        thumbs.optJSONObject(i)?.optString("url", "")
                            ?.takeIf { it.isNotBlank() }?.let { thumb = it }
                    }
                }
                return@withContext OnlineAccountInfo(
                    name = name,
                    email = runsTextOrSimple(header.optJSONObject("email")),
                    channelHandle = runsTextOrSimple(header.optJSONObject("channelHandle")),
                    thumbnailUrl = thumb
                )
            }
            null
        }

    /** What YouTube's own answers say about a captured session. */
    enum class SessionVerification { VERIFIED, REJECTED, UNKNOWN }

    data class SessionVerificationResult(
        val status: SessionVerification,
        val account: OnlineAccountInfo?
    )

    /**
     * Verify a captured session the way Metrolist does
     * (AuthManager.validateAndSaveCredentials → getAccountInfo):
     * the account menu first — a header there proves the
     * session belongs to a real account. Only when the menu
     * has no header does the home browse's logged_in flag
     * decide (1 = verified, 0 = rejected, absent = unknown).
     * The old code verified with the home flag alone, so a
     * session YouTube served as guest (stale visitorData,
     * wrong authUser, wrong SAPISID) was "rejected" with no
     * account check ever run — and a home answer that merely
     * lacked the GFEEDBACK param left the sign-in unconfirmed
     * forever.
     */
    suspend fun verifySession(auth: OnlineAuthState): SessionVerificationResult {
        val info = getAccountInfo(auth)
        if (info != null) return SessionVerificationResult(SessionVerification.VERIFIED, info)
        return when (homeDetailed(auth).loggedIn) {
            true -> SessionVerificationResult(SessionVerification.VERIFIED, null)
            false -> SessionVerificationResult(SessionVerification.REJECTED, null)
            null -> SessionVerificationResult(SessionVerification.UNKNOWN, null)
        }
    }

    /**
     * Does an Innertube mutation response actually say it
     * succeeded? HTTP 200 alone is NOT success: YouTube returns
     * 200 with a body error (or a playlistEditResults entry with
     * a non-SUCCEEDED status) when the call was rejected. A
     * response with no status field at all is accepted — several
     * endpoints (like, subscribe) return no top-level status on
     * success — but a present status must be STATUS_SUCCEEDED and
     * a present "error" object always fails.
     */
    private fun checkInnertubeSuccess(response: JSONObject?): Boolean {
        if (response == null) return false
        if (response.has("error")) return false
        val status = response.optString("status", "")
        if (status.isNotBlank() && status != "STATUS_SUCCEEDED") return false
        val edits = response.optJSONArray("playlistEditResults")
        if (edits != null) {
            for (i in 0 until edits.length()) {
                val editStatus = edits.optJSONObject(i)?.optString("status", "")
                if (!editStatus.isNullOrBlank() && editStatus != "STATUS_SUCCEEDED") {
                    return false
                }
            }
        }
        return true
    }

    /** Playlist ids arrive as "PL…" or "VLPL…": strip the VL prefix for edits. */
    private fun stripPlaylistPrefix(playlistId: String): String =
        playlistId.removePrefix("VL")

    /** Browse id for a playlist: "VL" + the bare id, never "VLVL…". */
    private fun playlistBrowseId(playlistId: String): String =
        if (playlistId.startsWith("VL") || playlistId.startsWith("MPRE") ||
            playlistId.startsWith("FEmusic_")
        ) playlistId else "VL$playlistId"

    // ---- JSON helpers for musicResponsiveListItemRenderer ----

    private fun runsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs") ?: return obj.optString("simpleText", "")
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "") ?: "")
        }
        return sb.toString()
    }

    /** Text of flex column [index] of a list item. */
    private fun flexText(item: JSONObject, index: Int): String {
        val columns = item.optJSONArray("flexColumns") ?: return ""
        val column = columns.optJSONObject(index) ?: return ""
        val renderer = column.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?: return ""
        return runsText(renderer.optJSONObject("text"))
    }

    /** Artist channel browseId from the first run of flex column 1, if any. */
    private fun flexChannelId(item: JSONObject): String? {
        val columns = item.optJSONArray("flexColumns") ?: return null
        val column = columns.optJSONObject(1) ?: return null
        val renderer = column.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?: return null
        val runs = renderer.optJSONObject("text")?.optJSONArray("runs") ?: return null
        // 0.5.74: the first run is often the kind word
        // ("Song"/"Video") with no endpoint; scan them all.
        for (i in 0 until runs.length()) {
            val id = runs.optJSONObject(i)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")?.optString("browseId")
                ?.takeIf { it.isNotBlank() }
            if (id != null) return id
        }
        return null
    }

    private fun parseDurationMs(text: String): Long {
        // Flex column 1 is "Artist • Album • 3:45": duration is the
        // last " • "-separated part that looks like m:ss or h:mm:ss.
        val parts = text.split(" • ")
        for (part in parts.asReversed()) {
            val pieces = part.trim().split(":")
            if (pieces.size in 2..3 && pieces.all { it.all(Char::isDigit) }) {
                return try {
                    var ms = 0L
                    for (piece in pieces) ms = ms * 60 + piece.toLong()
                    ms * 1000L
                } catch (e: Exception) {
                    0L
                }
            }
        }
        return 0L
    }

    private fun bestThumbnail(item: JSONObject): String? {
        // List items: item.thumbnail.musicThumbnailRenderer.
        // Two-row tiles: item.thumbnailRenderer.musicThumbnailRenderer.
        val thumbs = (item.optJSONObject("thumbnail")
            ?: item.optJSONObject("thumbnailRenderer"))
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails") ?: return null
        var best: JSONObject? = null
        for (i in 0 until thumbs.length()) {
            val thumb = thumbs.optJSONObject(i) ?: continue
            if (best == null || thumb.optInt("width", 0) > best.optInt("width", 0)) {
                best = thumb
            }
        }
        return best?.optString("url")?.takeIf { it.isNotBlank() }
    }

    /**
     * videoId of a list row. Playlist rows often carry it only in
     * playlistItemData or on the thumbnail play button.
     */
    private fun rowVideoId(item: JSONObject): String? {
        fun watchId(holder: JSONObject?, key: String): String? =
            holder?.optJSONObject(key)
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
        watchId(item, "navigationEndpoint")?.let { return it }
        item.optJSONObject("playlistItemData")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }?.let { return it }
        val playButton = item.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
        return watchId(playButton, "playNavigationEndpoint")
    }

    /** First non-blank string stored under [key] anywhere below [value]. */
    private fun firstString(value: Any?, key: String): String? {
        if (value is JSONObject) {
            value.optString(key, "").takeIf { it.isNotBlank() }?.let { return it }
            val keys = value.keys()
            while (keys.hasNext()) firstString(value.opt(keys.next()), key)?.let { return it }
        } else if (value is JSONArray) {
            for (i in 0 until value.length()) firstString(value.opt(i), key)?.let { return it }
        }
        return null
    }

    /**
     * Songs only: music videos, user uploads, podcast episodes and
     * Shorts carry another type. A row with no type is kept.
     */
    /** The big "top result" card, when it is something playable. */
    private fun topResult(card: JSONObject): OnlineTrack? {
        val run = card.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)
            ?: return null
        val watch = run.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint") ?: return null
        val videoId = watch.optString("videoId").ifBlank { return null }
        if (watch.toString().contains("PODCAST")) return null
        // Subtitle reads "Video • Channel • 1:31".
        val parts = runsText(card.optJSONObject("subtitle")).split(" • ")
        val time = parts.lastOrNull().orEmpty().split(":").mapNotNull { it.toLongOrNull() }
        return OnlineTrack(
            videoId = videoId,
            title = run.optString("text"),
            artist = parts.getOrNull(1).orEmpty(),
            album = "",
            durationMs = if (time.size > 1) time.fold(0L) { a, b -> a * 60 + b } * 1000 else 0L,
            thumbnailUrl = bestThumbnail(card)
        )
    }

    private fun isSong(track: OnlineTrack): Boolean =
        track.videoType.isBlank() || track.videoType == "MUSIC_VIDEO_TYPE_ATV"

    /**
     * Playable in search results (0.5.74): official songs,
     * official music videos and user uploads. The exact
     * searched song is very often an upload (UGC); dropping
     * it made the searched item "not found" while YouTube
     * Music showed it first. Podcast episodes and Shorts
     * stay out.
     */
    private fun isPlayableSearchTrack(track: OnlineTrack): Boolean =
        track.videoType.isBlank() ||
            track.videoType == "MUSIC_VIDEO_TYPE_ATV" ||
            track.videoType == "MUSIC_VIDEO_TYPE_OMV" ||
            track.videoType == "MUSIC_VIDEO_TYPE_UGC"

    /** Parse one musicResponsiveListItemRenderer into an OnlineTrack. */
    fun parseTrack(item: JSONObject): OnlineTrack? {
        val videoId = rowVideoId(item) ?: return null
        val title = flexText(item, 0).ifBlank { return null }
        val second = flexText(item, 1)
        // 0.5.74: unfiltered search rows read
        // "Song • Artist • Album • 3:45" / "Video • Channel
        // • ...". The kind word is not the artist (it showed
        // as artist "Song"); drop it before splitting.
        val rawParts = second.split(" • ")
        val secondParts = if (rawParts.firstOrNull()?.trim() in
            SEARCH_KIND_WORDS
        ) rawParts.drop(1) else rawParts
        val artist = secondParts.getOrNull(0) ?: ""
        val album = if (secondParts.size > 2) secondParts[1] else ""
        val setVideoId = item.optJSONObject("playlistItemData")
            ?.optString("playlistSetVideoId")
            ?.takeIf { it.isNotBlank() }
        return OnlineTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            album = album,
            durationMs = parseDurationMs(second),
            thumbnailUrl = bestThumbnail(item),
            channelId = flexChannelId(item),
            setVideoId = setVideoId,
            unavailable = item.optString("musicItemRendererDisplayPolicy")
                .contains("GREY_OUT"),
            videoType = firstString(item.opt("overlay"), "musicVideoType")
                ?: firstString(item.opt("flexColumns"), "musicVideoType") ?: ""
        )
    }

    /**
     * Parse one musicTwoRowItemRenderer (home carousels, library
     * grids, search "Top result" tiles) into an OnlineTrack.
     * Shape differs from a list item: title/subtitle are runs,
     * the thumbnail sits under thumbnailRenderer, and the videoId
     * is under navigationEndpoint.watchEndpoint. Tiles without a
     * watch endpoint are albums / playlists / artists — not
     * playable tracks, so they are skipped here (the library
     * grid parser handles playlist tiles separately). Carousel
     * song tiles carry no duration, so durationMs is 0.
     */
    private fun parseTwoRowTrack(item: JSONObject): OnlineTrack? {
        val videoId = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() } ?: return null
        val title = runsText(item.optJSONObject("title")).ifBlank { return null }
        val subtitle = runsText(item.optJSONObject("subtitle"))
        val subtitleParts = subtitle.split(" • ")
        val artist = subtitleParts.getOrNull(0) ?: ""
        val album = if (subtitleParts.size > 2) subtitleParts[1] else ""
        val channelId = item.optJSONObject("subtitle")
            ?.optJSONArray("runs")?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")?.optString("browseId")
            ?.takeIf { it.isNotBlank() }
        return OnlineTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            album = album,
            durationMs = parseDurationMs(subtitle),
            thumbnailUrl = bestThumbnail(item),
            channelId = channelId,
            videoType = firstString(item.opt("navigationEndpoint"), "musicVideoType") ?: ""
        )
    }

    /**
     * Parse one musicTwoRowItemRenderer playlist / album / artist /
     * mix card into a tappable tile. These are the cards the
     * signed-out home is made of (live-verified 2026-12-24: the
     * first home page is playlist cards with a browseEndpoint,
     * not tracks with a watchEndpoint). Tiles without a
     * browseEndpoint are tracks and are handled by
     * parseTwoRowTrack instead — this function returns null for
     * them so callers try the track parser first.
     */
    private fun parseTwoRowTile(item: JSONObject): OnlineBrowseTile? {
        val browse = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint") ?: return null
        val browseId = browse.optString("browseId", "")
            .takeIf { it.isNotBlank() } ?: return null
        val title = runsText(item.optJSONObject("title")).ifBlank { return null }
        val kind = when {
            browseId.startsWith("VLRD") || browseId.startsWith("RD") -> BrowseTileKind.MIX
            browseId.startsWith("MPRE") ||
                browseId.startsWith("OLAK") -> BrowseTileKind.ALBUM
            browseId.startsWith("UC") -> BrowseTileKind.ARTIST
            browseId.startsWith("VL") || browseId.startsWith("PL") -> BrowseTileKind.PLAYLIST
            else -> BrowseTileKind.OTHER
        }
        return OnlineBrowseTile(
            browseId = browseId,
            params = browse.optString("params", "").takeIf { it.isNotBlank() },
            title = title,
            subtitle = runsText(item.optJSONObject("subtitle")),
            thumbnailUrl = bestThumbnail(item),
            kind = kind
        )
    }

    /** Parse one musicTwoRowItemRenderer playlist tile into an OnlinePlaylist. */
    private fun parseTwoRowPlaylist(item: JSONObject): OnlinePlaylist? {
        val browseId = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() } ?: return null
        // Library playlists arrive as "VLPL…" (or bare "PL…").
        if (!browseId.startsWith("VL") && !browseId.startsWith("PL")) return null
        val title = runsText(item.optJSONObject("title")).ifBlank { return null }
        val subtitle = runsText(item.optJSONObject("subtitle"))
        val count = subtitle.split(" • ").lastOrNull()
            ?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        return OnlinePlaylist(
            id = stripPlaylistPrefix(browseId),
            title = title,
            trackCount = count,
            thumbnailUrl = bestThumbnail(item)
        )
    }

    /**
     * Last-resort track collector: walk any JSON tree and parse
     * every list-item / two-row track renderer found anywhere in
     * it. Used only when the structured parse returns nothing —
     * YouTube reshuffles its shelf shapes often, and an empty
     * home with tracks actually present is worse than a flat
     * shelf with no title. Dedupes by videoId, keeps order.
     */
    private fun collectTracksAnywhere(root: JSONObject): List<OnlineTrack> {
        val found = LinkedHashMap<String, OnlineTrack>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject("musicResponsiveListItemRenderer")
                        ?.let { parseTrack(it) }
                        ?.let { found.putIfAbsent(it.videoId, it) }
                    value.optJSONObject("musicTwoRowItemRenderer")
                        ?.let { parseTwoRowTrack(it) }
                        ?.let { found.putIfAbsent(it.videoId, it) }
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until value.length()) walk(value.opt(i))
                }
            }
        }
        walk(root)
        return found.values.toList()
    }

    private fun parseShelf(renderer: JSONObject, fallbackTitle: String = ""): OnlineShelf? {
        val title = runsText(
            renderer.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")
        ).ifBlank {
            runsText(renderer.optJSONObject("title"))
        }.ifBlank { fallbackTitle }.ifBlank { "Featured" }
        val contents = renderer.optJSONArray("contents") ?: return null
        val tracks = ArrayList<OnlineTrack>()
        val tiles = ArrayList<OnlineBrowseTile>()
        for (i in 0 until contents.length()) {
            val entry = contents.optJSONObject(i) ?: continue
            // Home carousels: two-row tiles. Home lists and search
            // shelves: responsive list items. Both are playable —
            // and a two-row tile without a watch endpoint is a
            // playlist / album / artist card, kept as a tile
            // instead of dropped (the old code dropped every card,
            // so a home made only of cards parsed to zero shelves).
            entry.optJSONObject("musicTwoRowItemRenderer")?.let { twoRow ->
                parseTwoRowTrack(twoRow)?.let { tracks.add(it) }
                    ?: parseTwoRowTile(twoRow)?.let { tiles.add(it) }
            } ?: entry.optJSONObject("musicResponsiveListItemRenderer")
                ?.let { parseTrack(it) }?.let { tracks.add(it) }
        }
        return if (tracks.isEmpty() && tiles.isEmpty()) null
        else OnlineShelf(title, tracks, tiles)
    }

    /** Shelves inside a sectionListRenderer's contents array. */
    private fun parseShelves(sectionContents: JSONArray): List<OnlineShelf> {
        val shelves = ArrayList<OnlineShelf>()
        // Search wraps its single rows in one itemSectionRenderer
        // each: merge them into one shelf instead of one titled
        // shelf per row.
        val itemSectionTracks = ArrayList<OnlineTrack>()
        for (i in 0 until sectionContents.length()) {
            val entry = sectionContents.optJSONObject(i) ?: continue
            entry.optJSONObject("musicShelfRenderer")?.let { parseShelf(it) }
                ?.let { shelves.add(it) }
            entry.optJSONObject("musicCarouselShelfRenderer")?.let { parseShelf(it) }
                ?.let { shelves.add(it) }
            // Immersive hero carousel: same contents shape as a
            // normal carousel (kept for forward-compatibility).
            entry.optJSONObject("musicImmersiveCarouselShelfRenderer")
                ?.let { parseShelf(it) }?.let { shelves.add(it) }
            // A shelf may itself be wrapped in a sectionListRenderer
            // (nested sections): recurse instead of dropping it.
            entry.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")
                ?.let { shelves.addAll(parseShelves(it)) }
            // Search wraps single rows in itemSectionRenderer, and
            // the top result in musicCardShelfRenderer: both hold
            // list items directly, not a nested shelf.
            entry.optJSONObject("itemSectionRenderer")
                ?.optJSONArray("contents")?.let { inner ->
                    for (j in 0 until inner.length()) {
                        val sub = inner.optJSONObject(j) ?: continue
                        sub.optJSONObject("musicResponsiveListItemRenderer")
                            ?.let { parseTrack(it) }?.let { itemSectionTracks.add(it) }
                        sub.optJSONObject("musicShelfRenderer")
                            ?.let { parseShelf(it) }?.let { shelves.add(it) }
                        sub.optJSONObject("musicCarouselShelfRenderer")
                            ?.let { parseShelf(it) }?.let { shelves.add(it) }
                    }
                }
            entry.optJSONObject("musicCardShelfRenderer")
                ?.optJSONArray("contents")?.let { inner ->
                    val tracks = ArrayList<OnlineTrack>()
                    for (j in 0 until inner.length()) {
                        inner.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer")
                            ?.let { parseTrack(it) }?.let { tracks.add(it) }
                    }
                    if (tracks.isNotEmpty()) shelves.add(OnlineShelf("Top result", tracks))
                }
        }
        if (itemSectionTracks.isNotEmpty()) {
            shelves.add(OnlineShelf("Results", itemSectionTracks))
        }
        return shelves
    }

    /**
     * Every sectionListRenderer contents array in a browse
     * response: the single-column tab list, and — for playlist /
     * mix pages — the two-column primary/secondary lists.
     * The old code only looked at single-column tabs, so browsing
     * a playlist card (VLRD…) returned nothing structured even
     * though its tracks sit under
     * twoColumnBrowseResultsRenderer.secondaryContents.
     */
    private fun sectionListContentsAll(response: JSONObject): List<JSONArray> {
        val found = ArrayList<JSONArray>()
        val contents = response.optJSONObject("contents") ?: return found
        contents.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")?.let { tabs ->
                for (i in 0 until tabs.length()) {
                    tabs.optJSONObject(i)
                        ?.optJSONObject("tabRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("sectionListRenderer")
                        ?.optJSONArray("contents")
                        ?.let { found.add(it) }
                }
            }
        contents.optJSONObject("twoColumnBrowseResultsRenderer")?.let { two ->
            for (key in listOf("primaryContents", "secondaryContents")) {
                two.optJSONObject(key)
                    ?.optJSONObject("sectionListRenderer")
                    ?.optJSONArray("contents")
                    ?.let { found.add(it) }
            }
        }
        // Search answers under tabbedSearchResultsRenderer, not
        // single-column tabs: same sectionListRenderer shape.
        contents.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs")?.let { tabs ->
                for (i in 0 until tabs.length()) {
                    tabs.optJSONObject(i)
                        ?.optJSONObject("tabRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("sectionListRenderer")
                        ?.optJSONArray("contents")
                        ?.let { found.add(it) }
                }
            }
        return found
    }

    /** The sectionListRenderer object of a browse response (for its continuation token). */
    private fun homeSectionList(response: JSONObject): JSONObject? {
        val contents = response.optJSONObject("contents") ?: return null
        contents.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")?.let { tabs ->
                for (i in 0 until tabs.length()) {
                    val section = tabs.optJSONObject(i)
                        ?.optJSONObject("tabRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("sectionListRenderer")
                    if (section != null) return section
                }
            }
        return null
    }

    /** Continuation token of a section list, "" when there is none. */
    private fun sectionContinuation(section: JSONObject?): String {
        val continuations = section?.optJSONArray("continuations") ?: return ""
        return continuations.optJSONObject(0)
            ?.optJSONObject("nextContinuationData")
            ?.optString("continuation", "") ?: ""
    }

    /**
     * Contents of a browse-continuation response, in either shape
     * YouTube uses: continuationContents.sectionListContinuation,
     * or a fresh single-column tab list.
     */
    private fun continuationContents(response: JSONObject): JSONArray? {
        val cont = response.optJSONObject("continuationContents")
        cont?.optJSONObject("sectionListContinuation")
            ?.optJSONArray("contents")?.let { return it }
        // Playlist shelves continue under
        // musicPlaylistShelfContinuation (items + its own
        // continuations token) — wrap it as a one-entry
        // section list so callers can parse it uniformly.
        cont?.optJSONObject("musicPlaylistShelfContinuation")?.let { shelfCont ->
            val items = shelfCont.optJSONArray("contents") ?: return@let
            val shelf = JSONObject()
                .put("musicPlaylistShelfRenderer", JSONObject()
                    .put("contents", items)
                    .apply {
                        shelfCont.optJSONArray("continuations")?.let {
                            put("continuations", it)
                        }
                    })
            return JSONArray().put(shelf)
        }
        // Current playlist paging shape: the next rows arrive as
        // onResponseReceivedActions[].appendContinuationItemsAction.
        response.optJSONArray("onResponseReceivedActions")?.let { actions ->
            for (i in 0 until actions.length()) {
                val items = actions.optJSONObject(i)
                    ?.optJSONObject("appendContinuationItemsAction")
                    ?.optJSONArray("continuationItems") ?: continue
                val shelf = JSONObject().put(
                    "musicPlaylistShelfRenderer",
                    JSONObject().put("contents", items)
                )
                return JSONArray().put(shelf)
            }
        }
        val tabs = response.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs") ?: return null
        for (i in 0 until tabs.length()) {
            val contents = tabs.optJSONObject(i)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")
            if (contents != null) return contents
        }
        return null
    }

    /**
     * Continuation token on a shelf renderer, "" when there is none.
     * Old shape: shelf.continuations[].nextContinuationData.
     * Current shape: a trailing continuationItemRenderer row.
     */
    private fun shelfContinuation(shelf: JSONObject?): String {
        val old = shelf?.optJSONArray("continuations")
            ?.optJSONObject(0)
            ?.optJSONObject("nextContinuationData")
            ?.optString("continuation", "").orEmpty()
        if (old.isNotBlank()) return old
        val items = shelf?.optJSONArray("contents") ?: return ""
        val endpoint = items.optJSONObject(items.length() - 1)
            ?.optJSONObject("continuationItemRenderer")
            ?.optJSONObject("continuationEndpoint") ?: return ""
        val direct = endpoint.optJSONObject("continuationCommand")
            ?.optString("token", "").orEmpty()
        if (direct.isNotBlank()) return direct
        // Sometimes nested in a command list.
        val commands = endpoint.optJSONObject("commandExecutorCommand")
            ?.optJSONArray("commands") ?: return ""
        for (i in 0 until commands.length()) {
            val command = commands.optJSONObject(i)
                ?.optJSONObject("continuationCommand") ?: continue
            if (command.optString("request") == "CONTINUATION_REQUEST_TYPE_BROWSE") {
                return command.optString("token", "")
            }
        }
        return ""
    }

    /**
     * One browse-continuation page's contents, or null.
     * 0.5.40: playlists and library grids are paged — the
     * first page alone silently drops everything past it
     * (Liked Music, long playlists). Callers loop this,
     * bounded, until the token runs out.
     */
    private suspend fun browseContinuationPage(
        token: String,
        auth: OnlineAuthState
    ): JSONArray? = withContext(Dispatchers.IO) {
        val outcome = postDetailed(
            "browse", contextJson(auth).put("continuation", token), auth
        )
        val json = outcome.json ?: return@withContext null
        continuationContents(json)
    }

    /**
     * The sectionListRenderer contents of a browse response.
     * The tab is found by scanning tabs for the first one whose
     * content is a sectionListRenderer — NOT tabs[0] by position,
     * because YouTube reorders tabs and a positional pick breaks
     * silently when the first tab is something else.
     */
    private fun sectionListContents(response: JSONObject): JSONArray? =
        sectionListContentsAll(response).firstOrNull()

    // ---- Home / search ----

    /**
     * YouTube Music home shelves, with the diagnosis.
     *
     * ROOT CAUSE of the 2026-12-24 live failure (verified with a
     * live unauthenticated probe, same request Hibiki sends):
     * the first home page is NOT a track list. For a signed-out /
     * new / low-history account it is playlist and album CARDS
     * (musicTwoRowItemRenderer with a browseEndpoint, no
     * watchEndpoint). The old home() only kept playable tracks
     * and dropped every card, so a successful HTTP 200 parsed to
     * zero shelves — and the JSON walker could not help either,
     * because there is no track renderer in the page at all.
     * Retry then re-ran the same request and got the same empty
     * parse, so it looked dead. On top of that the request
     * failure itself was invisible: post() collapsed transport,
     * HTTP errors and bad JSON into one null.
     *
     * This version: keeps the cards as tappable tiles, follows
     * one section continuation when the first page has no tracks,
     * falls back to the Top-songs feed (FEmusic_charts, which
     * does return tracks signed-out), detects a signed-out
     * answer to a signed-in request (logged_in=0), and returns
     * the fresh visitorData so the caller can persist it — the
     * guest / temporary session is bootstrapped from the very
     * first browse call, no sign-in needed.
     */
    suspend fun homeDetailed(
        auth: OnlineAuthState,
        browseId: String = "FEmusic_home",
        allowChartsFallback: Boolean = true
    ): HomeLoadResult = withContext(Dispatchers.IO) {
        val body = contextJson(auth).put("browseId", browseId)
        val outcome = postDetailed("browse", body, auth)
        if (outcome.transportError != null) {
            return@withContext HomeLoadResult(
                emptyList(), HomeProblem.TRANSPORT,
                "No connection (${outcome.transportError}).",
                null, "", outcome.status
            )
        }
        if (outcome.status != HttpURLConnection.HTTP_OK || outcome.json == null) {
            return@withContext HomeLoadResult(
                emptyList(), HomeProblem.HTTP_ERROR,
                if (outcome.status > 0) "YouTube returned HTTP ${outcome.status}."
                else "YouTube returned an unreadable response.",
                null, "", outcome.status
            )
        }
        val response = outcome.json
        val loggedIn = loggedInFlag(response)
        val visitorData = responseVisitorData(response)
        val shelves = ArrayList<OnlineShelf>()
        for (contents in sectionListContentsAll(response)) {
            shelves.addAll(parseShelves(contents))
        }
        val trackCount = shelves.sumOf { it.tracks.size }
        if (trackCount == 0) {
            // One continuation page, bounded: the signed-out home
            // continuation is a dead end (live-verified: it returns
            // an empty tab), so one try is enough and we never loop.
            val token = sectionContinuation(homeSectionList(response))
            if (token.isNotBlank()) {
                val contOutcome = postDetailed(
                    "browse", contextJson(auth).put("continuation", token), auth
                )
                val contJson = contOutcome.json
                if (contOutcome.status == HttpURLConnection.HTTP_OK && contJson != null) {
                    continuationContents(contJson)?.let { shelves.addAll(parseShelves(it)) }
                }
            }
        }
        if (shelves.sumOf { it.tracks.size } == 0 && allowChartsFallback &&
            browseId == "FEmusic_home"
        ) {
            // The home feed has no playable tracks for this
            // account right now (cards only). Top songs is a real
            // track feed even signed-out — show that instead of a
            // blank screen, and say so.
            val charts = homeDetailed(auth, "FEmusic_charts", allowChartsFallback = false)
            if (charts.shelves.sumOf { it.tracks.size } > 0) {
                return@withContext charts.copy(
                    problem = HomeProblem.NONE,
                    detail = "Home had no songs to show for this account, " +
                        "so here are the Top songs instead.",
                    loggedIn = loggedIn,
                    visitorData = visitorData.ifBlank { charts.visitorData },
                    usedChartsFallback = true
                )
            }
        }
        val finalTracks = shelves.sumOf { it.tracks.size }
        val finalTiles = shelves.sumOf { it.tiles.size }
        val problem = when {
            auth.signedIn && loggedIn == false -> HomeProblem.SIGNED_OUT_RESPONSE
            finalTracks == 0 && finalTiles > 0 -> HomeProblem.EMPTY_CARDS_ONLY
            finalTracks == 0 -> HomeProblem.EMPTY_NO_TRACKS
            else -> HomeProblem.NONE
        }
        val detail = when (problem) {
            HomeProblem.NONE -> "${shelves.size} shelves, $finalTracks songs."
            HomeProblem.SIGNED_OUT_RESPONSE ->
                "YouTube answered as signed-out even though Hibiki " +
                    "is signed in — the session was rejected or expired."
            HomeProblem.EMPTY_CARDS_ONLY ->
                "Home returned $finalTiles playlist/album cards and " +
                    "no songs. Tap a card to open it, or try Search."
            HomeProblem.EMPTY_NO_TRACKS ->
                "Home returned ${shelves.size} shelves with no songs in them."
            else -> "Home returned ${shelves.size} shelves, $finalTracks songs."
        }
        HomeLoadResult(
            shelves, problem, detail, loggedIn, visitorData,
            outcome.status, usedChartsFallback = false
        )
    }

    /** YouTube Music home shelves (Quick picks, etc.). Signed-out works. */
    suspend fun home(auth: OnlineAuthState): List<OnlineShelf> =
        homeDetailed(auth).shelves

    /**
     * Tracks behind any browse id: a playlist / mix / album /
     * artist card from a home shelf, a chart feed, or a playlist
     * id. Sends the browseId (and params) as-is — VLRD… mix ids
     * must NOT get a VL prefix. Handles both the single-column
     * tab shape and the two-column shape playlist pages use
     * (secondaryContents), which the old sectionListContents
     * never looked at.
     */
    suspend fun browseTracks(
        browseId: String,
        params: String?,
        auth: OnlineAuthState
    ): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val body = contextJson(auth).put("browseId", browseId)
        if (!params.isNullOrBlank()) body.put("params", params)
        val outcome = postDetailed("browse", body, auth)
        val response = outcome.json ?: return@withContext emptyList()
        val tracks = ArrayList<OnlineTrack>()
        for (contents in sectionListContentsAll(response)) {
            for (shelf in parseShelves(contents)) tracks.addAll(shelf.tracks)
            // Playlist rows live under musicPlaylistShelfRenderer.
            for (i in 0 until contents.length()) {
                val entry = contents.optJSONObject(i) ?: continue
                val shelf = entry.optJSONObject("musicPlaylistShelfRenderer")
                    ?: continue
                val items = shelf.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    items.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer")
                        ?.let { parseTrack(it) }?.let { tracks.add(it) }
                }
            }
        }
        if (tracks.isNotEmpty()) return@withContext tracks
        collectTracksAnywhere(response)
    }

    /** Search YouTube Music; returns track shelves flattened to tracks. */
    suspend fun search(query: String, auth: OnlineAuthState): List<OnlineTrack> =
        searchDetailed(query, auth).tracks

    /**
     * Search with the diagnosis. Search is the part that already
     * worked live (verified 2026-12-24: a signed-out search
     * returns 19 list rows, HTTP 200) — the old code just hid its
     * failures the same way home did, and ran even offline.
     */
    suspend fun searchDetailed(
        query: String,
        auth: OnlineAuthState
    ): SearchLoadResult = withContext(Dispatchers.IO) {
        // "Songs" filter (value as in Metrolist): no videos,
        // episodes or Shorts.
        val body = contextJson(auth).put("query", query)
            .put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
        val outcome = postDetailed("search", body, auth)
        if (outcome.transportError != null) {
            AppLog.error("Search", "No connection (${outcome.transportError})")
            return@withContext SearchLoadResult(
                emptyList(), HomeProblem.TRANSPORT,
                "No connection (${outcome.transportError}).", "", outcome.status
            )
        }
        if (outcome.status != HttpURLConnection.HTTP_OK || outcome.json == null) {
            return@withContext SearchLoadResult(
                emptyList(), HomeProblem.HTTP_ERROR,
                if (outcome.status > 0) "YouTube returned HTTP ${outcome.status}."
                else "YouTube returned an unreadable response.",
                "", outcome.status
            )
        }
        val response = outcome.json
        val tracks = ArrayList<OnlineTrack>()
        // The Songs filter alone can miss the wanted song (it is often
        // listed as a video), so the unfiltered ranking comes first.
        val mixed = postDetailed(
            "search", contextJson(auth).put("query", query), auth
        ).json
        if (mixed != null) {
            val cards = ArrayList<JSONObject>()
            findObjects(mixed, "musicCardShelfRenderer", cards)
            cards.firstOrNull()?.let { topResult(it) }?.let { tracks.add(it) }
            for (contents in sectionListContentsAll(mixed)) {
                for (shelf in parseShelves(contents)) {
                    tracks.addAll(
                        shelf.tracks.filter(::isPlayableSearchTrack)
                    )
                }
            }
            // 0.5.74: also walk the whole tree so rows in
            // shelf shapes parseShelves does not know are
            // not silently dropped from results.
            tracks.addAll(
                collectTracksAnywhere(mixed)
                    .filter(::isPlayableSearchTrack)
            )
        }
        for (contents in sectionListContentsAll(response)) {
            for (shelf in parseShelves(contents)) {
                tracks.addAll(
                    shelf.tracks.filter(::isPlayableSearchTrack)
                )
            }
        }
        tracks.addAll(
            collectTracksAnywhere(response)
                .filter(::isPlayableSearchTrack)
        )
        val unique = tracks.distinctBy { it.videoId }
        tracks.clear()
        // Exact searched song first, like YouTube Music:
        // shelf order alone buried it under other shelves.
        tracks.addAll(rankSearchTracks(query, unique))
        if (tracks.isNotEmpty()) {
            AppLog.success("Search", "\"$query\" -> ${tracks.size} songs")
            return@withContext SearchLoadResult(
                tracks, HomeProblem.NONE,
                "${tracks.size} results.", responseVisitorData(response), outcome.status
            )
        }
        val walked = rankSearchTracks(
            query,
            collectTracksAnywhere(response)
                .filter(::isPlayableSearchTrack)
        )
        AppLog.info("Search", "\"$query\" -> ${walked.size} songs (fallback)")
        SearchLoadResult(
            walked, HomeProblem.NONE,
            if (walked.isEmpty()) "No results for \"$query\"."
            else "${walked.size} results.",
            responseVisitorData(response), outcome.status
        )
    }

    /** Search filter tabs (0.5.62, §41): Albums / Artists. */
    enum class SearchFilter(val params: String) {
        ALBUMS("EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D"),
        ARTISTS("EgWKAQIgAWoKEAkQBRAKEAMQBA%3D%3D")
    }

    /**
     * Album / artist search results as browse tiles (0.5.62,
     * §41). Uses YouTube Music's own search filter params, the
     * same family as the Songs filter in searchDetailed. Rows
     * arrive as responsive list items whose navigation endpoint
     * is a browse endpoint (MPRE… album, UC… artist); two-row
     * cards are collected too. Tapping a tile reuses the
     * existing browseTracks navigation.
     */
    suspend fun searchTiles(
        query: String,
        filter: SearchFilter,
        auth: OnlineAuthState
    ): List<OnlineBrowseTile> = withContext(Dispatchers.IO) {
        val body = contextJson(auth).put("query", query)
            .put("params", filter.params)
        val response = postDetailed("search", body, auth).json
            ?: return@withContext emptyList()
        val want = when (filter) {
            SearchFilter.ALBUMS -> BrowseTileKind.ALBUM
            SearchFilter.ARTISTS -> BrowseTileKind.ARTIST
        }
        var tiles = collectTilesAnywhere(response)
            .filter { it.kind == want }
        if (tiles.isEmpty()) {
            // 0.5.74: the filter params are not live-verified;
            // if they return nothing parseable, the unfiltered
            // search still carries album/artist rows.
            val mixed = postDetailed(
                "search", contextJson(auth).put("query", query), auth
            ).json
            if (mixed != null) {
                tiles = collectTilesAnywhere(mixed)
                    .filter { it.kind == want }
            }
        }
        rankSearchTiles(query, tiles).also {
            AppLog.info("Search", "$filter \"$query\" -> ${it.size} results")
        }
    }

    /** First browseEndpoint object anywhere below [value]. */
    private fun findBrowseEndpoint(value: Any?): JSONObject? {
        when (value) {
            is JSONObject -> {
                value.optJSONObject("browseEndpoint")?.let {
                    if (it.optString("browseId").isNotBlank()) {
                        return it
                    }
                }
                val keys = value.keys()
                while (keys.hasNext()) {
                    findBrowseEndpoint(value.opt(keys.next()))
                        ?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    findBrowseEndpoint(value.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    /** Lowercase punctuation-free form for relevance checks. */
    private fun normalizeForSearch(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Relevance score of [title]/[artist] for [query]:
     * exact title beats everything, then title prefix /
     * containment, exact artist, and shared words. Used to
     * put the exact searched item first (0.5.74) while
     * keeping YouTube's own order inside equal scores.
     */
    private fun searchRelevance(
        query: String,
        title: String,
        artist: String
    ): Int {
        val q = normalizeForSearch(query)
        if (q.isBlank()) return 0
        val t = normalizeForSearch(title)
        val a = normalizeForSearch(artist)
        var score = 0
        when {
            t == q -> score += 100
            t.startsWith(q) -> score += 70
            t.contains(q) -> score += 55
        }
        when {
            a == q -> score += 45
            a.startsWith(q) -> score += 30
            a.contains(q) -> score += 20
        }
        val queryWords = q.split(" ").filter { it.length > 1 }
        if (queryWords.isNotEmpty()) {
            val titleWords = t.split(" ").toSet()
            val artistWords = a.split(" ").toSet()
            score += 8 * queryWords.count { it in titleWords }
            score += 5 * queryWords.count { it in artistWords }
            // Every query word in the title: near-exact.
            if (queryWords.all { it in titleWords }) score += 25
        }
        return score
    }

    private fun rankSearchTracks(
        query: String,
        tracks: List<OnlineTrack>
    ): List<OnlineTrack> =
        tracks.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<OnlineTrack>> {
                    searchRelevance(query, it.value.title, it.value.artist)
                }.thenBy { it.index }
            )
            .map { it.value }

    private fun rankSearchTiles(
        query: String,
        tiles: List<OnlineBrowseTile>
    ): List<OnlineBrowseTile> =
        tiles.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<OnlineBrowseTile>> {
                    searchRelevance(
                        query, it.value.title, it.value.subtitle
                    )
                }.thenBy { it.index }
            )
            .map { it.value }

    /**
     * Search suggestions while typing (0.5.74), from
     * YouTube Music's own suggestions endpoint. Returns
     * plain suggestion texts, best first; empty on any
     * failure (suggestions must never break search).
     */
    suspend fun searchSuggestions(
        query: String,
        auth: OnlineAuthState
    ): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val body = contextJson(auth).put("input", query)
        val response = postDetailed(
            "music/get_search_suggestions", body, auth
        ).json ?: return@withContext emptyList()
        val out = LinkedHashSet<String>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject("searchSuggestionRenderer")
                        ?.let { renderer ->
                            val text = runsText(
                                renderer.optJSONObject("suggestion")
                            ).trim()
                            if (text.isNotBlank()) out.add(text)
                        }
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until value.length()) {
                        walk(value.opt(i))
                    }
                }
            }
        }
        walk(response)
        out.take(8)
    }

    /** Every album/artist/playlist tile anywhere in a response tree. */
    private fun collectTilesAnywhere(root: JSONObject): List<OnlineBrowseTile> {
        val found = LinkedHashMap<String, OnlineBrowseTile>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject("musicResponsiveListItemRenderer")
                        ?.let { parseResponsiveTile(it) }
                        ?.let { found.putIfAbsent(it.browseId, it) }
                    value.optJSONObject("musicTwoRowItemRenderer")
                        ?.let { parseTwoRowTile(it) }
                        ?.let { found.putIfAbsent(it.browseId, it) }
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until value.length()) walk(value.opt(i))
                }
            }
        }
        walk(root)
        return found.values.toList()
    }

    /**
     * One responsive list row that opens a page instead of
     * playing: album / artist search rows. Subtitle reads
     * "Album • Artist • Year" or "Artist • 1.2M subscribers";
     * the leading kind word is dropped for display.
     */
    private fun parseResponsiveTile(item: JSONObject): OnlineBrowseTile? {
        // 0.5.74: some search rows carry the browse endpoint
        // only inside a flex-column run or the overlay, not
        // at item level; find the first album/artist browse
        // endpoint anywhere in the row.
        val browse = findBrowseEndpoint(item) ?: return null
        val browseId = browse.optString("browseId", "")
            .takeIf { it.isNotBlank() } ?: return null
        val title = flexText(item, 0).ifBlank { return null }
        val kind = when {
            browseId.startsWith("MPRE") ||
                browseId.startsWith("OLAK") -> BrowseTileKind.ALBUM
            browseId.startsWith("UC") -> BrowseTileKind.ARTIST
            browseId.startsWith("VL") || browseId.startsWith("PL") ->
                BrowseTileKind.PLAYLIST
            else -> return null
        }
        val subtitle = flexText(item, 1)
            .removePrefix("Album • ").removePrefix("Artist • ")
            .removePrefix("Playlist • ").removePrefix("Single • ")
            .removePrefix("EP • ")
        return OnlineBrowseTile(
            browseId = browseId,
            params = browse.optString("params", "").takeIf { it.isNotBlank() },
            title = title,
            subtitle = subtitle,
            thumbnailUrl = bestThumbnail(item),
            kind = kind
        )
    }

    /** Tracks of a YouTube Music playlist (playlistId with or without the "VL" prefix). */
    suspend fun getPlaylist(
        playlistId: String,
        auth: OnlineAuthState
    ): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val body = contextJson(auth).put("browseId", playlistBrowseId(playlistId))
        val response = post("browse", body, auth) ?: return@withContext emptyList()
        val tracks = ArrayList<OnlineTrack>()
        // Collect playlist rows from one page of section-list
        // contents; returns the page's continuation token (""
        // when the playlist ends here).
        fun collectFrom(contents: JSONArray): String {
            var token = ""
            for (i in 0 until contents.length()) {
                val entry = contents.optJSONObject(i) ?: continue
                // Playlist rows live under musicPlaylistShelfRenderer;
                // some playlists arrive as a plain musicShelfRenderer.
                val shelf = entry.optJSONObject("musicPlaylistShelfRenderer")
                    ?: entry.optJSONObject("musicShelfRenderer")
                    ?: continue
                shelfContinuation(shelf).takeIf { it.isNotBlank() }?.let { token = it }
                val items = shelf.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    val item = items.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    val parsed = parseTrack(item)
                    if (parsed != null) {
                        tracks.add(parsed)
                    } else {
                        // A removed song has no video id but still
                        // counts as a playlist entry.
                        val title = flexText(item, 0)
                        if (title.isNotBlank()) {
                            tracks.add(
                                OnlineTrack(
                                    videoId = "gone-${tracks.size}",
                                    title = title,
                                    artist = flexText(item, 1),
                                    album = "",
                                    durationMs = 0L,
                                    thumbnailUrl = bestThumbnail(item),
                                    unavailable = true
                                )
                            )
                        }
                    }
                }
            }
            return token
        }
        var token = ""
        // All section lists (single-column tabs AND two-column
        // primary/secondary): playlist rows sit under
        // musicPlaylistShelfRenderer in secondaryContents.
        for (contents in sectionListContentsAll(response)) {
            collectFrom(contents).takeIf { it.isNotBlank() }?.let { token = it }
        }
        // Follow every page. MAX_PLAYLIST_PAGES and the seen-token
        // set only guard against a server that never stops.
        val seen = HashSet<String>()
        var pages = 0
        while (token.isNotBlank() && pages < MAX_PLAYLIST_PAGES && seen.add(token)) {
            pages++
            var next: JSONArray? = null
            var attempt = 0
            while (next == null && attempt < 3) {
                attempt++
                next = browseContinuationPage(token, auth)
            }
            token = collectFrom(next ?: break)
        }
        if (tracks.isNotEmpty()) return@withContext tracks
        collectTracksAnywhere(response)
    }

    /**
     * The signed-in user's YouTube playlists (browse
     * FEmusic_liked_playlists, ytmusicapi get_library_playlists).
     * Returns an empty list when signed out or on any failure.
     */
    suspend fun getUserPlaylists(auth: OnlineAuthState): List<OnlinePlaylist> =
        withContext(Dispatchers.IO) {
            if (!auth.hasSapCookie) return@withContext emptyList()
            val body = contextJson(auth).put("browseId", "FEmusic_liked_playlists")
            val response = post("browse", body, auth) ?: return@withContext emptyList()
            val contents = sectionListContents(response)
                ?: return@withContext emptyList()
            val playlists = ArrayList<OnlinePlaylist>()
            // The gridRenderer holds the playlist tiles (the first
            // item is the "New playlist" button, skipped because it
            // has no browseId). ytmusicapi skips items[0] the same way.
            for (i in 0 until contents.length()) {
                val entry = contents.optJSONObject(i) ?: continue
                val grid = entry.optJSONObject("gridRenderer")
                    ?: entry.optJSONObject("itemSectionRenderer")
                        ?.optJSONArray("contents")
                        ?.optJSONObject(0)
                        ?.optJSONObject("gridRenderer")
                    ?: continue
                val items = grid.optJSONArray("items") ?: continue
                for (j in 0 until items.length()) {
                    items.optJSONObject(j)
                        ?.optJSONObject("musicTwoRowItemRenderer")
                        ?.let { parseTwoRowPlaylist(it) }
                        ?.let { playlists.add(it) }
                }
            }
            playlists
        }

    /** Liked albums as playlist-like entries (id = "MPRE..."). */
    suspend fun getLikedAlbums(auth: OnlineAuthState): List<OnlinePlaylist> =
        withContext(Dispatchers.IO) {
            if (!auth.hasSapCookie) return@withContext emptyList()
            val body = contextJson(auth).put("browseId", "FEmusic_liked_albums")
            val response = post("browse", body, auth) ?: return@withContext emptyList()
            val albums = LinkedHashMap<String, OnlinePlaylist>()
            fun walk(value: Any?) {
                if (value is JSONArray) {
                    for (i in 0 until value.length()) walk(value.opt(i))
                } else if (value is JSONObject) {
                    value.optJSONObject("musicTwoRowItemRenderer")?.let { item ->
                        val id = item.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId").orEmpty()
                        val title = runsText(item.optJSONObject("title"))
                        if (id.startsWith("MPRE") && title.isNotBlank()) {
                            albums[id] = OnlinePlaylist(
                                id = id, title = title, trackCount = 0,
                                thumbnailUrl = bestThumbnail(item)
                            )
                        }
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
            }
            walk(response)
            albums.values.toList()
        }

    private fun findObjects(value: Any?, key: String, out: MutableList<JSONObject>) {
        if (value is JSONArray) {
            for (i in 0 until value.length()) findObjects(value.opt(i), key, out)
        } else if (value is JSONObject) {
            value.optJSONObject(key)?.let { out.add(it) }
            val keys = value.keys()
            while (keys.hasNext()) findObjects(value.opt(keys.next()), key, out)
        }
    }

    private suspend fun nextRows(videoId: String, auth: OnlineAuthState): JSONObject? =
        withContext(Dispatchers.IO) {
            post(
                "next",
                contextJson(auth).put("videoId", videoId)
                    .put("playlistId", "RDAMVM$videoId"),
                auth
            )
        }

    /** Title / artist / art of one video, for opened links. */
    suspend fun trackInfo(videoId: String, auth: OnlineAuthState): OnlineTrack? {
        val rows = ArrayList<JSONObject>()
        findObjects(nextRows(videoId, auth), "playlistPanelVideoRenderer", rows)
        val row = rows.firstOrNull { it.optString("videoId") == videoId } ?: return null
        return OnlineTrack(
            videoId = videoId,
            title = runsText(row.optJSONObject("title")),
            artist = runsText(row.optJSONObject("shortBylineText")),
            album = "",
            durationMs = 0L,
            thumbnailUrl = bestThumbnail(row)
        )
    }

    /**
     * Related / Up Next tracks for [videoId] (0.5.77 autoplay):
     * the automix ("RDAMVM") panel YouTube Music itself queues
     * after this song. The seed song is excluded; order is
     * YouTube's. Empty on any failure - autoplay then simply
     * stops instead of guessing.
     */
    suspend fun relatedTracks(
        videoId: String,
        auth: OnlineAuthState
    ): List<OnlineTrack> {
        val response = nextRows(videoId, auth) ?: return emptyList()
        val rows = ArrayList<JSONObject>()
        findObjects(response, "playlistPanelVideoRenderer", rows)
        val out = LinkedHashMap<String, OnlineTrack>()
        for (row in rows) {
            val id = row.optString("videoId")
            if (id.isBlank() || id == videoId || out.containsKey(id)) {
                continue
            }
            val title = runsText(row.optJSONObject("title"))
            if (title.isBlank()) continue
            val byline = runsText(
                row.optJSONObject("longBylineText")
                    ?: row.optJSONObject("shortBylineText")
            )
            out[id] = OnlineTrack(
                videoId = id,
                title = title,
                artist = byline.split(" \u2022 ").firstOrNull()
                    ?.trim().orEmpty(),
                album = "",
                durationMs = parseDurationMs(
                    runsText(row.optJSONObject("lengthText"))
                ),
                thumbnailUrl = bestThumbnail(row)
            )
        }
        // The related shelf below the panel uses list rows; merge
        // anything playable the panel did not already give us.
        for (track in collectTracksAnywhere(response)) {
            if (track.videoId != videoId &&
                !out.containsKey(track.videoId) &&
                track.title.isNotBlank()
            ) {
                out[track.videoId] = track
            }
        }
        return out.values.toList()
    }

    /** Compact count text ("1.2K", "4.2M"); null when unparsable. */
    private fun formatLikeCount(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return null
        // Already abbreviated by YouTube ("1.2K", "4.2M").
        if (Regex("^[0-9][0-9,.]*[KMB]$", RegexOption.IGNORE_CASE)
                .matches(text)
        ) {
            return text.uppercase()
        }
        val number = text.replace(",", "").toLongOrNull()
            ?: return null
        if (number < 1000L) return number.toString()
        val units = listOf("K", "M", "B")
        var value = number.toDouble()
        var unit = -1
        while (value >= 1000.0 && unit < units.lastIndex) {
            value /= 1000.0
            unit++
        }
        var rounded = kotlin.math.round(value * 10.0) / 10.0
        if (rounded >= 1000.0 && unit < units.lastIndex) {
            rounded /= 1000.0
            unit++
        }
        val shown = if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            String.format(
                java.util.Locale.US, "%.1f", rounded
            )
        }
        return shown + units[unit]
    }

    /** What one /next answer carried, for the count chain. */
    private data class LikeParse(
        val like: String?,
        val dislike: String?,
        val likeSource: String,
        val sawAccessibilityText: Boolean,
        val likeStatus: String?,
        val hasSegmented: Boolean,
        val hasEntity: Boolean,
        val hasLikeRenderer: Boolean,
        val hasToggleRenderer: Boolean
    )

    /**
     * Parse like / dislike counts out of one /next answer.
     *
     * Where the count really lives (0.5.90): the segmented
     * like button in playerOverlays.playerOverlayRenderer
     * .videoActionBar.videoActionBarViewModel.buttons[]
     * .buttonViewModel.segmentedLikeDislikeButtonViewModel
     * .likeCountEntity, whose
     * likeCountIf{Indifferent,Liked,Disliked}Number fields
     * hold the raw count for each account state (the
     * matching one is picked using likeButtonRenderer's
     * likeStatus). Fallbacks, all scoped to the like/dislike
     * button subtrees so a comment count can never leak in:
     * the button view model's numeric title, accessibility
     * text ("like this video along with 4,209,059 other
     * people", "1.2K likes"), the older toggleButtonRenderer
     * (iconType LIKE/DISLIKE + default/toggled text), and
     * legacy likeCount/dislikeCount inside those subtrees.
     */
    private fun parseLikeCounts(
        response: JSONObject,
        videoId: String
    ): LikeParse {
        var like: String? = null
        var dislike: String? = null
        var likeSource = ""
        var sawAccessibilityText = false

        fun countText(value: Any?): String? = when (value) {
            is String -> formatLikeCount(value)
            is Number -> formatLikeCount(value.toLong().toString())
            is JSONObject -> formatLikeCount(
                runsText(value).trim().ifBlank {
                    value.optString("simpleText").trim()
                }
            )
            else -> null
        }

        val segmented = ArrayList<JSONObject>()
        findObjects(
            response, "segmentedLikeDislikeButtonViewModel",
            segmented
        )
        val likeRenderers = ArrayList<JSONObject>()
        findObjects(response, "likeButtonRenderer", likeRenderers)
        val toggleRenderers = ArrayList<JSONObject>()
        findObjects(
            response, "toggleButtonRenderer", toggleRenderers
        )
        val entities = ArrayList<JSONObject>()
        findObjects(response, "likeCountEntity", entities)

        // Account state for this video, so the entity field
        // that already includes/excludes the user's own like
        // is the one shown (never off by one).
        val likeStatus = likeRenderers.firstOrNull {
            it.optJSONObject("target")?.optString("videoId") ==
                videoId
        }?.optString("likeStatus")?.takeIf { it.isNotBlank() }
            ?: likeRenderers.firstNotNullOfOrNull {
                it.optString("likeStatus")
                    .takeIf { status -> status.isNotBlank() }
            }

        // 1) likeCountEntity raw numbers.
        val entityKeys = when (likeStatus) {
            "LIKE" -> listOf(
                "likeCountIfLikedNumber",
                "likeCountIfIndifferentNumber",
                "likeCountIfDislikedNumber"
            )
            "DISLIKE" -> listOf(
                "likeCountIfDislikedNumber",
                "likeCountIfIndifferentNumber",
                "likeCountIfLikedNumber"
            )
            else -> listOf(
                "likeCountIfIndifferentNumber",
                "likeCountIfLikedNumber",
                "likeCountIfDislikedNumber"
            )
        } + listOf(
            "expandedLikeCountIfIndifferentNumber",
            "expandedLikeCountIfLikedNumber",
            "expandedLikeCountIfDislikedNumber",
            "likeCountNumber"
        )
        for (entity in entities) {
            if (like != null) break
            for (key in entityKeys) {
                val parsed = countText(entity.opt(key))
                if (parsed != null) {
                    like = parsed
                    likeSource = "likeCountEntity.$key"
                    break
                }
            }
            if (dislike == null) {
                dislike = countText(
                    entity.opt("dislikeCountIfIndifferentNumber")
                ) ?: countText(
                    entity.opt("dislikeCountNumber")
                )
            }
        }

        // 2) Button title / accessibility text, scoped to the
        // segmented button subtree.
        fun scanAccessibility(value: Any?) {
            when (value) {
                is JSONObject -> {
                    val icon = value.optString("iconName")
                        .uppercase()
                    val title = value.optString("title")
                    if (title.isNotBlank() &&
                        (icon.startsWith("LIKE") ||
                            icon.startsWith("DISLIKE"))
                    ) {
                        val parsed = formatLikeCount(title)
                        if (parsed != null) {
                            if (icon.startsWith("DISLIKE")) {
                                if (dislike == null) {
                                    dislike = parsed
                                }
                            } else if (like == null) {
                                like = parsed
                                likeSource =
                                    "segmented button title"
                            }
                        }
                    }
                    val texts = listOf(
                        value.optString("accessibilityText"),
                        value.optJSONObject("accessibilityData")
                            ?.optString("label").orEmpty(),
                        value.optJSONObject("accessibility")
                            ?.optJSONObject("accessibilityData")
                            ?.optString("label").orEmpty()
                    )
                    for (text in texts) {
                        if (text.isBlank()) continue
                        sawAccessibilityText = true
                        val alongWith = Regex(
                            "along with ([0-9][0-9,]*) other",
                            RegexOption.IGNORE_CASE
                        ).find(text)
                        if (like == null && alongWith != null) {
                            like = formatLikeCount(
                                alongWith.groupValues[1]
                            )
                            if (like != null) {
                                likeSource = "accessibility text"
                            }
                        }
                        val likesLabel = Regex(
                            "^([0-9][0-9,.]*[KMB]?) likes?$",
                            RegexOption.IGNORE_CASE
                        ).find(text.trim())
                        if (like == null && likesLabel != null) {
                            like = formatLikeCount(
                                likesLabel.groupValues[1]
                            )
                            if (like != null) {
                                likeSource = "accessibility label"
                            }
                        }
                        val dislikesLabel = Regex(
                            "^([0-9][0-9,.]*[KMB]?) dislikes?$",
                            RegexOption.IGNORE_CASE
                        ).find(text.trim())
                        if (dislike == null &&
                            dislikesLabel != null
                        ) {
                            dislike = formatLikeCount(
                                dislikesLabel.groupValues[1]
                            )
                        }
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        scanAccessibility(value.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until value.length()) {
                        scanAccessibility(value.opt(i))
                    }
                }
            }
        }
        for (node in segmented) scanAccessibility(node)

        // 3) Older toggleButtonRenderer (iconType + text).
        for (toggle in toggleRenderers) {
            val icon = toggle.optString("iconType").uppercase()
            if (!icon.startsWith("LIKE") &&
                !icon.startsWith("DISLIKE")
            ) {
                continue
            }
            val parsed = countText(
                toggle.optJSONObject("defaultText")
            ) ?: countText(toggle.optJSONObject("toggledText"))
            if (parsed == null) continue
            if (icon.startsWith("DISLIKE")) {
                if (dislike == null) dislike = parsed
            } else if (like == null) {
                like = parsed
                likeSource = "toggleButtonRenderer text"
            }
        }

        // 4) Legacy likeCount/dislikeCount, only inside the
        // like-button subtrees (never anywhere in the answer,
        // where a comment's count could be picked up).
        fun scanLegacy(value: Any?) {
            when (value) {
                is JSONObject -> {
                    if (like == null && value.has("likeCount")) {
                        like = countText(value.opt("likeCount"))
                        if (like != null) {
                            likeSource = "legacy likeCount"
                        }
                    }
                    if (dislike == null &&
                        value.has("dislikeCount")
                    ) {
                        dislike =
                            countText(value.opt("dislikeCount"))
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        scanLegacy(value.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until value.length()) {
                        scanLegacy(value.opt(i))
                    }
                }
            }
        }
        for (node in segmented) scanLegacy(node)
        for (node in likeRenderers) scanLegacy(node)

        return LikeParse(
            like = like,
            dislike = dislike,
            likeSource = likeSource,
            sawAccessibilityText = sawAccessibilityText,
            likeStatus = likeStatus,
            hasSegmented = segmented.isNotEmpty(),
            hasEntity = entities.isNotEmpty(),
            hasLikeRenderer = likeRenderers.isNotEmpty(),
            hasToggleRenderer = toggleRenderers.isNotEmpty()
        )
    }

    // Like-count cache (0.5.93), memory only: counts move
    // slowly, and re-opening the player / sign-in landing
    // must not re-ask three services for the same song.
    // Positive answers keep 6 h, "no count anywhere" 10 min
    // (so a transient failure heals without hammering).
    private data class CachedLikeCounts(
        val like: String?,
        val dislike: String?,
        val expiresAtMs: Long
    )

    private val likeCountsCache =
        LinkedHashMap<String, CachedLikeCounts>()

    @Synchronized
    private fun cachedLikeCounts(
        key: String
    ): Pair<String?, String?>? {
        val hit = likeCountsCache[key] ?: return null
        if (System.currentTimeMillis() > hit.expiresAtMs) {
            likeCountsCache.remove(key)
            return null
        }
        return hit.like to hit.dislike
    }

    @Synchronized
    private fun storeLikeCounts(
        key: String,
        like: String?,
        dislike: String?
    ) {
        val ttlMs = if (like != null || dislike != null) {
            6L * 60L * 60L * 1000L
        } else {
            10L * 60L * 1000L
        }
        likeCountsCache[key] = CachedLikeCounts(
            like, dislike,
            System.currentTimeMillis() + ttlMs
        )
        while (likeCountsCache.size > 128) {
            likeCountsCache.remove(likeCountsCache.keys.first())
        }
    }

    // Plain YouTube WEB client (0.5.93 fallback). Public
    // web Innertube key, the same one public clients use;
    // not a secret and not tied to any account. The WEB
    // /next answer carries the segmented like button with
    // likeCountEntity that the WEB_REMIX (Music) answer
    // omits (user log 2026-12-31: playerOverlays,
    // likeButtonRenderer, toggleButtonRenderer and
    // likeStatus=LIKE present, but videoActionBar /
    // segmentedLikeDislikeButtonViewModel / likeCountEntity
    // / accessibilityText all absent).
    private const val WEB_API_KEY =
        "AIza" + "SyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    private const val WEB_BASE_URL =
        "https://www.youtube.com/youtubei/v1/"
    private const val WEB_CLIENT_VERSION = "2.20240726.00.00"
    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Safari/537.36"

    /**
     * WEB-client /next for the like count only. Anonymous:
     * no account cookie, no SAPISIDHASH, no onBehalfOfUser
     * (sendAuth=false) - the count is public, and the
     * Music session must not leak to another origin.
     * visitorData (not a secret) rides along so the bot
     * check sees the same visitor the app already is.
     * 5 s timeouts; null on any failure.
     */
    private suspend fun webNextLikeParse(
        videoId: String,
        auth: OnlineAuthState
    ): LikeParse? = withContext(Dispatchers.IO) {
        val client = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", WEB_CLIENT_VERSION)
            .put("hl", "en")
            .put("gl", "US")
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        val body = JSONObject()
            .put(
                "context",
                JSONObject().put("client", client)
            )
            .put("videoId", videoId)
            .put("racyCheckOk", true)
            .put("contentCheckOk", true)
        val outcome = postDetailed(
            endpoint = "next",
            body = body,
            auth = auth,
            userAgent = WEB_USER_AGENT,
            connectTimeoutMs = 5_000,
            readTimeoutMs = 5_000,
            baseUrl = WEB_BASE_URL,
            apiKey = WEB_API_KEY,
            origin = "https://www.youtube.com",
            sendAuth = false,
            // X-YouTube-Client-Name is the numeric client id
            // on the web (1 = WEB), not the name string.
            clientNameHeader = "1"
        )
        val json = outcome.json
        if (outcome.status != HttpURLConnection.HTTP_OK ||
            json == null
        ) {
            AppLog.info(
                "Likes",
                "WEB /next gave no usable answer (status " +
                    outcome.status + "); trying the next " +
                    "fallback. No count invented."
            )
            null
        } else {
            parseLikeCounts(json, videoId)
        }
    }

    /**
     * Last fallback: Return YouTube Dislike
     * (https://returnyoutubedislike.com), the public API
     * that estimates the dislike count YouTube stopped
     * publishing. Only the videoId is sent - no account,
     * no cookie. 5 s timeouts; nulls on any failure, and
     * an all-zero answer counts as "no data", never shown
     * as a real 0 / 0.
     */
    private suspend fun returnYouTubeDislikeCounts(
        videoId: String
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val encoded = java.net.URLEncoder.encode(
                videoId, "UTF-8"
            )
            connection = (URL(
                "https://returnyoutubedislikeapi.com" +
                    "/votes?videoId=" + encoded
            ).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty(
                    "User-Agent",
                    "Hibiki (Android; " +
                        "+https://github.com/" +
                        "paradox1905006/Hibiki)"
                )
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode !=
                HttpURLConnection.HTTP_OK
            ) {
                return@withContext null to null
            }
            val text = connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val json = JSONObject(text)
            val likes = if (json.has("likes")) {
                json.optLong("likes", -1L)
            } else {
                -1L
            }
            val dislikes = if (json.has("dislikes")) {
                json.optLong("dislikes", -1L)
            } else {
                -1L
            }
            if (likes <= 0L && dislikes <= 0L) {
                return@withContext null to null
            }
            val like = if (likes >= 0L) {
                formatLikeCount(likes.toString())
            } else {
                null
            }
            val dislike = if (dislikes >= 0L) {
                formatLikeCount(dislikes.toString())
            } else {
                null
            }
            like to dislike
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Fail silently: counts hide, playback never
            // waits on this. No URL / response in the log.
            AppLog.info(
                "Likes",
                "Return YouTube Dislike gave no count; " +
                    "counts stay hidden. Never invented."
            )
            null to null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Like / dislike counts for [videoId] beside the player
     * thumbs, as a real fallback chain (0.5.93) - the
     * YouTube Music /next answer alone carries no count
     * (user log 2026-12-31, see WEB_API_KEY above), so the
     * count never showed:
     *
     * 1. YouTube Music /next (WEB_REMIX), parsed as before.
     * 2. Plain YouTube WEB /next, same parser - its answer
     *    carries the segmented like button / likeCountEntity.
     * 3. Return YouTube Dislike API (only when
     *    [returnYouTubeDislikeEnabled], Settings toggle,
     *    default on) - the only source of a dislike count,
     *    since YouTube does not publish one.
     *
     * Each step only fills what is still missing, so a
     * YouTube-reported like count is never replaced by an
     * estimate. Counts are never invented: when nothing
     * answers, both stay null and hidden, and Settings >
     * Logs records which fields were present/absent in the
     * Music answer (field names and the likeStatus enum
     * only - no URLs, cookies or response content) plus
     * the source of any count shown. Runs off the playback
     * path; every step is timeout-bounded and failures are
     * silent.
     */
    suspend fun likeCounts(
        videoId: String,
        auth: OnlineAuthState,
        returnYouTubeDislikeEnabled: Boolean = true
    ): Pair<String?, String?> {
        if (videoId.isBlank()) return null to null
        val cacheKey =
            videoId + "|ryd=" + returnYouTubeDislikeEnabled
        cachedLikeCounts(cacheKey)?.let { return it }

        var like: String? = null
        var dislike: String? = null
        var likeVia = ""
        var dislikeVia = ""

        // 1) YouTube Music /next.
        val musicResponse = nextRows(videoId, auth)
        val musicParse = musicResponse?.let {
            parseLikeCounts(it, videoId)
        }
        if (musicParse != null) {
            like = musicParse.like
            dislike = musicParse.dislike
            if (like != null) {
                likeVia = "YTM /next (" +
                    musicParse.likeSource + ")"
            }
            if (dislike != null) dislikeVia = "YTM /next"
        }

        // 2) Plain YouTube WEB /next, for a missing like.
        if (like == null) {
            val webParse = webNextLikeParse(videoId, auth)
            if (webParse != null) {
                if (webParse.like != null) {
                    like = webParse.like
                    likeVia = "WEB /next (" +
                        webParse.likeSource + ")"
                }
                if (dislike == null &&
                    webParse.dislike != null
                ) {
                    dislike = webParse.dislike
                    dislikeVia = "WEB /next"
                }
            }
        }

        // 3) Return YouTube Dislike, for whatever is still
        // missing (in practice the dislike count).
        if ((like == null || dislike == null) &&
            returnYouTubeDislikeEnabled
        ) {
            val (rydLike, rydDislike) =
                returnYouTubeDislikeCounts(videoId)
            if (like == null && rydLike != null) {
                like = rydLike
                likeVia = "Return YouTube Dislike"
            }
            if (dislike == null && rydDislike != null) {
                dislike = rydDislike
                dislikeVia = "Return YouTube Dislike"
            }
        }

        if (like != null || dislike != null) {
            AppLog.info(
                "Likes",
                "Likes: " + (like ?: "hidden") +
                    " via " + likeVia.ifBlank { "none" } +
                    "; dislikes: " + (dislike ?: "hidden") +
                    " via " + dislikeVia.ifBlank { "none" } +
                    "."
            )
        } else {
            fun present(flag: Boolean) =
                if (flag) "present" else "absent"
            val musicDetail = if (musicResponse == null ||
                musicParse == null
            ) {
                "YTM /next gave no response"
            } else {
                "YTM /next: playerOverlays=" +
                    present(musicResponse.has("playerOverlays")) +
                    ", videoActionBar=" + present(
                        ArrayList<JSONObject>().also {
                            findObjects(
                                musicResponse,
                                "videoActionBar", it
                            )
                        }.isNotEmpty()
                    ) +
                    ", segmentedLikeDislikeButtonViewModel=" +
                    present(musicParse.hasSegmented) +
                    ", likeCountEntity=" +
                    present(musicParse.hasEntity) +
                    ", likeButtonRenderer=" +
                    present(musicParse.hasLikeRenderer) +
                    ", toggleButtonRenderer=" +
                    present(musicParse.hasToggleRenderer) +
                    ", accessibilityText=" +
                    present(musicParse.sawAccessibilityText) +
                    ", likeStatus=" +
                    (musicParse.likeStatus ?: "absent")
            }
            AppLog.info(
                "Likes",
                "No like count anywhere: " + musicDetail +
                    "; WEB /next and " +
                    if (returnYouTubeDislikeEnabled) {
                        "Return YouTube Dislike also gave none"
                    } else {
                        "Return YouTube Dislike is off in " +
                            "Settings"
                    } +
                    ". Counts stay hidden; never invented."
            )
        }
        storeLikeCounts(cacheKey, like, dislike)
        return like to dislike
    }

    /**
     * Taste-based suggestions (0.5.77): searches seeded by the
     * user's own Stats top artists / songs, interleaved so one
     * artist cannot fill the whole shelf. Signed-in home shelves
     * already carry YouTube's own taste picks; this is Hibiki's
     * own-history shelf on top of them. Empty when there is no
     * listening history yet or every search fails.
     */
    suspend fun tasteSuggestions(
        auth: OnlineAuthState,
        topArtists: List<String>,
        topSongs: List<Pair<String, String>>
    ): List<OnlineTrack> {
        val queries = ArrayList<String>()
        topArtists.take(3).forEach { artist ->
            if (artist.isNotBlank()) queries.add(artist)
        }
        topSongs.take(2).forEach { (title, artist) ->
            val q = listOf(title, artist)
                .filter { it.isNotBlank() }.joinToString(" ")
            if (q.isNotBlank()) queries.add(q)
        }
        if (queries.isEmpty()) return emptyList()
        val buckets = ArrayList<List<OnlineTrack>>()
        for (query in queries) {
            val found = try {
                search(query, auth)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (found.isNotEmpty()) buckets.add(found)
        }
        val out = LinkedHashMap<String, OnlineTrack>()
        var round = 0
        while (out.size < 20) {
            var added = false
            for (bucket in buckets) {
                val track = bucket.getOrNull(round) ?: continue
                if (!out.containsKey(track.videoId)) {
                    out[track.videoId] = track
                    added = true
                    if (out.size >= 20) break
                }
            }
            if (!added) break
            round++
        }
        return out.values.toList()
    }

    /**
     * videoId -> id of its music video. Only positive answers are
     * cached (0.5.60): a "no video" answer used to be cached for
     * the whole process, so one incomplete panel response greyed
     * the video button until the app was killed — while tapping
     * Video immediately, before that check returned, still worked.
     */
    private val videoTargets = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** One panel lookup: target id, "" for none, null for no answer. */
    private suspend fun fetchVideoTarget(
        videoId: String,
        auth: OnlineAuthState
    ): String? {
        // The automix playlist makes YouTube include the song's
        // music-video counterpart.
        val response = nextRows(videoId, auth) ?: return null
        val wrappers = ArrayList<JSONObject>()
        findObjects(response, "playlistPanelVideoWrapperRenderer", wrappers)
        var counterpart = wrappers.firstOrNull {
            it.optJSONObject("primaryRenderer")
                ?.optJSONObject("playlistPanelVideoRenderer")
                ?.optString("videoId") == videoId
        }?.optJSONArray("counterpart")?.optJSONObject(0)
            ?.optJSONObject("counterpartRenderer")
            ?.optJSONObject("playlistPanelVideoRenderer")
            ?.optString("videoId")
        if (counterpart.isNullOrBlank()) {
            // Broader net: any counterpart renderer in the panel
            // pointing at a different video than the song itself.
            val counterparts = ArrayList<JSONObject>()
            findObjects(response, "counterpartRenderer", counterparts)
            counterpart = counterparts.firstNotNullOfOrNull { node ->
                node.optJSONObject("playlistPanelVideoRenderer")
                    ?.optString("videoId")
                    ?.takeIf { it.isNotBlank() && it != videoId }
            }
        }
        val rows = ArrayList<JSONObject>()
        findObjects(response, "playlistPanelVideoRenderer", rows)
        val own = rows.firstOrNull { it.optString("videoId") == videoId }
            ?.toString() ?: return null
        return when {
            !own.contains("MUSIC_VIDEO_TYPE_ATV") -> videoId
            !counterpart.isNullOrBlank() -> counterpart
            else -> ""
        }
    }

    /**
     * The id to play as video for this song: itself, its music-video
     * counterpart, "" for none, or null when YouTube did not answer
     * clearly enough to grey the button out.
     */
    private suspend fun videoTarget(videoId: String, auth: OnlineAuthState): String? {
        videoTargets[videoId]?.let { return it }
        val first = fetchVideoTarget(videoId, auth)
        if (first == null) return null
        if (first.isNotEmpty()) {
            videoTargets[videoId] = first
            return first
        }
        // "No video" from one panel is not proof: the signed-in
        // panel sometimes omits the counterpart (the same class of
        // signed-in rejection the stream chain already avoids by
        // asking as guest). Confirm as guest before believing it;
        // a guest failure is transient, so the button stays live
        // and the next entry re-checks instead of staying grey.
        var guest = guestAuth(auth)
        if (guest.visitorData.isBlank()) {
            guest = guest.copy(visitorData = refreshVisitorData())
        }
        val second = fetchVideoTarget(videoId, guest) ?: return null
        if (second.isNotEmpty()) videoTargets[videoId] = second
        return second
    }

    /** False only when YouTube clearly says this song has no video. */
    suspend fun hasVideo(videoId: String, auth: OnlineAuthState): Boolean =
        withContext(Dispatchers.IO) { videoTarget(videoId, auth) != "" }

    /**
     * Video qualities (with sound) for this song, highest first, or
     * an empty list and the reason, which the player shows.
     */
    suspend fun videoStreams(videoId: String, auth: OnlineAuthState): VideoResult =
        withContext(Dispatchers.IO) {
            val target = videoTarget(videoId, auth) ?: videoId
            if (target.isEmpty()) {
                return@withContext VideoResult(emptyList(), "This song has no music video")
            }

            // Stream requests go out signed-out, exactly like the
            // audio chain: these clients reject a signed-in cookie.
            var guest = guestAuth(auth)
            if (guest.visitorData.isBlank()) {
                guest = guest.copy(visitorData = refreshVisitorData())
            }
            val attempts = listOf(
                Triple(
                    "VISIONOS",
                    visionosContextJson(guest, "1.02", "2.3.21O5565d"),
                    VISIONOS_USER_AGENT
                ),
                Triple("ANDROID", androidContextJson(guest), ANDROID_USER_AGENT),
                Triple(
                    "ANDROID_VR",
                    androidVrContextJson(guest),
                    ANDROID_VR_USER_AGENT
                ),
                Triple(
                    "VISIONOS2",
                    visionosContextJson(guest, "1.04", "26.6.0.23O770"),
                    VISIONOS_1_04_USER_AGENT
                )
            )
            val reasons = ArrayList<String>()
            for ((name, context, agent) in attempts) {
                if (name == "ANDROID_VR" && vrBotCheckedThisSession) continue
                val outcome = postDetailed(
                    "player", context.put("videoId", target), guest, agent
                )
                val json = outcome.json
                if (json == null) {
                    reasons.add("$name: HTTP ${outcome.status}")
                    continue
                }
                val status = json.optJSONObject("playabilityStatus")
                    ?.optString("status").orEmpty()
                val data = json.optJSONObject("streamingData")
                fun list(key: String): List<JSONObject> {
                    val array = data?.optJSONArray(key) ?: return emptyList()
                    return (0 until array.length())
                        .mapNotNull { array.optJSONObject(it) }
                        .filter { it.optString("url").isNotBlank() }
                }
                val adaptive = list("adaptiveFormats")
                val audio = adaptive
                    .filter { it.optString("mimeType").startsWith("audio/") }
                    .maxByOrNull { it.optLong("bitrate") }
                if (audio != null) {
                    registerStreamUserAgent(audio.optString("url"), agent)
                    adaptive.forEach {
                        registerStreamUserAgent(it.optString("url"), agent)
                    }
                    val sound = "#hibikiaudio=" + android.net.Uri.encode(audio.optString("url"))
                    // One entry per height; H.264 first: every phone decodes it.
                    val qualities = adaptive
                        .filter {
                            it.optString("mimeType").startsWith("video/") &&
                                it.optInt("height") in 1..1080
                        }
                        .groupBy { it.optInt("height") }
                        .map { (height, same) ->
                            val best = same.maxByOrNull {
                                it.optLong("bitrate") +
                                    if (it.optString("mimeType").contains("avc1"))
                                        1_000_000_000L else 0L
                            }!!
                            VideoQuality(
                                height,
                                best.optString("qualityLabel").ifBlank { "${height}p" },
                                best.optString("url") + sound
                            )
                        }
                        .sortedByDescending { it.height }
                    if (qualities.isNotEmpty()) {
                        return@withContext VideoResult(qualities, "")
                    }
                }
                // One file with picture and sound.
                list("formats").firstOrNull()?.let {
                    registerStreamUserAgent(it.optString("url"), agent)
                    val height = it.optInt("height", 360)
                    return@withContext VideoResult(
                        listOf(VideoQuality(height, "${height}p", it.optString("url"))), ""
                    )
                }
                if (name == "ANDROID_VR" && status == "LOGIN_REQUIRED") {
                    vrBotCheckedThisSession = true
                }
                reasons.add("$name: ${status.ifBlank { "no video link" }}")
            }
            VideoResult(emptyList(), reasons.joinToString())
        }

    // ---- Signed-in library (0.5.33) ----

    /**
     * The signed-in account's YouTube Music library, as the
     * real app's Library tab shows it: Liked Music (auto
     * playlist), the user's playlists, and subscribed artists.
     *
     * LIVE-STATUS (honest): the browse shapes were probed
     * signed-out only (FEmusic_library_landing and
     * FEmusic_liked_playlists answer 200 with an empty,
     * signed-out body; FEmusic_library / FEsubscriptions
     * answer HTTP 400 signed-out). The signed-in parse below
     * is defensive — it reuses the same shelf / two-row /
     * grid parsers the home and playlist code already use, so
     * a reshuffled signed-in answer degrades to fewer rows
     * instead of a crash — but a signed-in library was NOT
     * live-verified here (no account session available).
     * Guest mode must never call this: [libraryDetailed]
     * returns [signedIn]=false immediately when there is no
     * SAP cookie, and the UI shows a sign-in prompt instead.
     */
    suspend fun libraryDetailed(auth: OnlineAuthState): OnlineLibraryResult =
        withContext(Dispatchers.IO) {
            if (!auth.hasSapCookie) {
                return@withContext OnlineLibraryResult(
                    signedIn = false,
                    playlists = emptyList(),
                    artists = emptyList(),
                    detail = "Sign in to see your library."
                )
            }
            val playlists = ArrayList<OnlinePlaylist>()
            val artists = ArrayList<OnlineArtist>()
            // 1) Library landing page: playlists grid + artists.
            val landing = post(
                "browse",
                contextJson(auth).put("browseId", "FEmusic_library_landing"), auth
            )
            if (landing != null) {
                for (contents in sectionListContentsAll(landing)) {
                    for (i in 0 until contents.length()) {
                        val entry = contents.optJSONObject(i) ?: continue
                        val grid = entry.optJSONObject("gridRenderer")
                            ?: entry.optJSONObject("itemSectionRenderer")
                                ?.optJSONArray("contents")
                                ?.optJSONObject(0)
                                ?.optJSONObject("gridRenderer")
                        if (grid != null) {
                            val items = grid.optJSONArray("items") ?: JSONArray()
                            for (j in 0 until items.length()) {
                                val twoRow = items.optJSONObject(j)
                                    ?.optJSONObject("musicTwoRowItemRenderer")
                                    ?: continue
                                parseTwoRowPlaylist(twoRow)?.let { playlists.add(it) }
                                    ?: parseTwoRowArtist(twoRow)?.let { artists.add(it) }
                            }
                        }
                        // Shelves on the landing page hold the same
                        // tiles (parseShelves keeps them as tiles).
                        for (shelf in parseShelves(JSONArray().put(entry))) {
                            for (tile in shelf.tiles) {
                                if (tile.kind == BrowseTileKind.PLAYLIST) {
                                    playlists.add(
                                        OnlinePlaylist(
                                            stripPlaylistPrefix(tile.browseId),
                                            tile.title, 0, tile.thumbnailUrl
                                        )
                                    )
                                } else if (tile.kind == BrowseTileKind.ARTIST) {
                                    artists.add(
                                        OnlineArtist(
                                            tile.browseId, tile.title,
                                            tile.subtitle, tile.thumbnailUrl
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 2) The full playlist list (same source as the home
            // "Your playlists" section): merge, deduped by id.
            val knownIds = playlists.map { it.id }.toHashSet()
            for (playlist in getUserPlaylists(auth)) {
                if (knownIds.add(playlist.id)) playlists.add(playlist)
            }
            // 3) Subscriptions feed: the subscribed artists.
            // FEsubscriptions answers 400 signed-out; signed-in
            // it returns the channel list. A failure here is
            // ignored — the landing page already found artists.
            runCatching {
                val subs = post(
                    "browse",
                    contextJson(auth).put("browseId", "FEsubscriptions"), auth
                )
                if (subs != null) {
                    for (contents in sectionListContentsAll(subs)) {
                        for (shelf in parseShelves(contents)) {
                            for (tile in shelf.tiles) {
                                if (tile.kind == BrowseTileKind.ARTIST &&
                                    artists.none { it.browseId == tile.browseId }
                                ) {
                                    artists.add(
                                        OnlineArtist(
                                            tile.browseId, tile.title,
                                            tile.subtitle, tile.thumbnailUrl
                                        )
                                    )
                                }
                            }
                        }
                    }
                    for (artist in collectArtistsAnywhere(subs)) {
                        if (artists.none { it.browseId == artist.browseId }) {
                            artists.add(artist)
                        }
                    }
                }
            }
            OnlineLibraryResult(
                signedIn = true,
                playlists = playlists.distinctBy { it.id },
                artists = artists.distinctBy { it.browseId },
                detail = if (playlists.isEmpty() && artists.isEmpty()) {
                    "Your library came back empty — try Refresh, " +
                        "or check your playlists on YouTube Music."
                } else {
                    "${playlists.size} playlists, ${artists.size} artists."
                }
            )
        }

    /** Parse one musicTwoRowItemRenderer artist tile (browseId UC…). */
    private fun parseTwoRowArtist(item: JSONObject): OnlineArtist? {
        val browseId = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() } ?: return null
        if (!browseId.startsWith("UC")) return null
        val name = runsText(item.optJSONObject("title")).ifBlank { return null }
        return OnlineArtist(
            browseId = browseId,
            name = name,
            subscriberCount = runsText(item.optJSONObject("subtitle")),
            thumbnailUrl = bestThumbnail(item)
        )
    }

    /** Last-resort artist collector for a subscriptions answer. */
    private fun collectArtistsAnywhere(root: JSONObject): List<OnlineArtist> {
        val found = LinkedHashMap<String, OnlineArtist>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject("musicTwoRowItemRenderer")
                        ?.let { parseTwoRowArtist(it) }
                        ?.let { found.putIfAbsent(it.browseId, it) }
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until value.length()) walk(value.opt(i))
                }
            }
        }
        walk(root)
        return found.values.toList()
    }

    // ---- Playback: resolve a playable audio stream ----

    // ---- Playback: resolved-stream cache (Metrolist strategy) ----
    //
    // Metrolist's DefaultStreamResolver keeps resolved streams in
    // a bounded cache (64 entries, expiry safety window 10 s) so
    // a track tapped twice, a queue re-resolve, or the next
    // track in the same session does not pay for another player
    // round-trip. Hibiki does the same, in-memory only: a
    // resolved direct URL is good for ~4 h (the same age limit
    // MainActivity already uses for re-resolving queue items),
    // minus the 10 s safety window. Guest (anonymous) and
    // account results are cached separately — the account
    // WEB_REMIX attempt can answer differently.
    private data class CachedStream(val stream: OnlineStream, val resolvedAtMs: Long)

    private const val STREAM_CACHE_MAX_ENTRIES = 64
    private const val MAX_PLAYLIST_PAGES = 100
    private const val STREAM_CACHE_TTL_MS = 4L * 60L * 60L * 1000L - 10_000L

    private val streamCache = LinkedHashMap<String, CachedStream>()

    @Synchronized
    private fun streamCacheGet(videoId: String, signedIn: Boolean): OnlineStream? {
        val now = System.currentTimeMillis()
        val keys = listOf(videoId, "$videoId|acct")
        for (key in keys) {
            if (!signedIn && key.endsWith("|acct")) continue
            val cached = streamCache[key] ?: continue
            // The URL carries its own expiry (expire=<epoch s>):
            // a cached URL inside its last 10 minutes is treated
            // as dead even when our 4 h TTL has not run out —
            // handing the player a dying URL is the stuck-at-0:00
            // spinner with an instant "Link 0.0s" resolve.
            val expireSec = Regex("[?&]expire=(\\d+)")
                .find(cached.stream.url)?.groupValues?.get(1)?.toLongOrNull()
            val urlAlive = expireSec == null ||
                expireSec * 1000L - now > 10 * 60_000L
            // 0.5.68: never serve a cached URL from a client
            // blacklisted for media-fetch 403 this session.
            val clientBlacklisted = clientTagsForCParam(
                Regex("[?&]c=([A-Z_]+)")
                    .find(cached.stream.url)?.groupValues?.get(1)
            ).any { it in blacklistedClientTags() }
            if (clientBlacklisted) {
                streamCache.remove(key)
                continue
            }
            if (urlAlive && now - cached.resolvedAtMs < STREAM_CACHE_TTL_MS) {
                return cached.stream
            }
            streamCache.remove(key)
        }
        return null
    }

    @Synchronized
    private fun streamCachePut(videoId: String, signed: Boolean, stream: OnlineStream) {
        val key = if (signed) "$videoId|acct" else videoId
        streamCache[key] = CachedStream(stream, System.currentTimeMillis())
        while (streamCache.size > STREAM_CACHE_MAX_ENTRIES) {
            streamCache.remove(streamCache.keys.first())
        }
    }

    /**
     * Metrolist's failed-profile exclusion
     * (DefaultStreamResolver.reportPlaybackFailure, in-tree,
     * GPL-3.0): when the PLAYER reports that a resolved URL
     * failed (HTTP 403, dead URL, decode error), the client
     * that produced it is excluded for this videoId for 120 s
     * and the cached URL is evicted — the next resolve then
     * uses a DIFFERENT client instead of handing the player
     * the same dead URL again. The old code never told the
     * resolver about player failures at all: a dead cached
     * URL was served again on every retry, the player skipped
     * it, and the user saw the song "not play" while Next
     * (which re-resolved) worked. [lastClientByVideo] remembers
     * which client produced the URL the player is now using,
     * so PlaybackService can report the failure without
     * knowing the resolver's internals.
     */
    private const val FAILED_CLIENT_TTL_MS = 120_000L
    private val failedClients = LinkedHashMap<String, MutableMap<String, Long>>()

    /**
     * 0.5.66: ANDROID_VR answered NOT_PLAYABLE (bot check) on
     * every attempt in the 2026-12-28 log while android/v102
     * resolved fine. Once vr bot-checks in a session it is
     * skipped for the rest of the session instead of joining
     * every race, failing, and spamming the log; a fresh app
     * start tries it again.
     */
    @Volatile
    private var vrBotCheckedThisSession = false

    /**
     * 0.5.68: clients whose MEDIA fetch answered HTTP 403 this
     * session (log 2026-12-28: ANDROID resolved fine, then
     * googlevideo 403'd the audio fetch at the same byte over
     * and over, while v102 re-resolve played). Such a client is
     * blacklisted for the whole session — resolve, preload and
     * cache all skip it — instead of winning every race and
     * 403-ing every song. A fresh app start tries it again.
     */
    private val sessionBlacklistedClients = mutableSetOf<String>()

    /** Map a stream URL's c= parameter to resolver client tags. */
    private fun clientTagsForCParam(c: String?): Set<String> = when (c) {
        "ANDROID" -> setOf("android")
        "ANDROID_VR" -> setOf("vr")
        "VISIONOS" -> setOf("v102", "v104", "safari")
        "WEB_REMIX" -> setOf("web")
        "WEB" -> setOf("web_plain", "web_safari")
        "IOS_PRODUCER" -> setOf("ios_producer", "ios_producer_ipad")
        "IOS" -> setOf("ios")
        "ANDROID_MUSIC" -> setOf("android_music")
        "TVHTML5" -> setOf("tv", "tv_samsung")
        "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> setOf("tv_embed")
        "WEB_CREATOR" -> setOf("web_creator")
        else -> emptySet()
    }

    /**
     * Called by the media datasource when a fetch 403s:
     * blacklist that client for the session and evict every
     * cached URL it produced, so preload cannot hand the
     * player another doomed URL from the same client.
     */
    /** True only the first time: caller logs the 403 once. */
    fun reportClientMedia403(cParam: String?): Boolean {
        val tags = clientTagsForCParam(cParam)
        if (tags.isEmpty()) return false
        val fresh = synchronized(sessionBlacklistedClients) {
            val newTags = tags - sessionBlacklistedClients
            sessionBlacklistedClients += tags
            newTags
        }
        if (fresh.isEmpty()) return false
        // 0.5.72: evict under the same monitor as
        // streamCacheGet/Put (@Synchronized on this object).
        // The old code evicted under synchronized(streamCache)
        // while get/put held this object's monitor, so a
        // concurrent resolve could mutate the map mid-eviction.
        // Done after releasing the blacklist lock to keep one
        // lock order (this -> blacklist, as in streamCacheGet).
        synchronized(this) {
            streamCache.entries.removeAll { (_, cached) ->
                clientTagsForCParam(
                    Regex("[?&]c=([A-Z_]+)")
                        .find(cached.stream.url)?.groupValues?.get(1)
                ).any { it in tags }
            }
        }
        AppLog.info(
            "Stream",
            "Client ${fresh.joinToString()} media fetch 403; " +
                "blacklisted for this session"
        )
        return true
    }

    /** Is this URL's client (c=) session-blacklisted for 403? */
    fun isBlacklistedClient(cParam: String?): Boolean =
        clientTagsForCParam(cParam).any { it in blacklistedClientTags() }

    /** Blacklist one profile tag for the session (bot check). */
    private fun blacklistClientTag(tag: String, reason: String) {
        synchronized(sessionBlacklistedClients) {
            if (sessionBlacklistedClients.add(tag)) {
                AppLog.info(
                    "Stream",
                    "Client $tag $reason; blacklisted for this session"
                )
            }
        }
    }

    @Synchronized
    private fun blacklistedClientTags(): Set<String> =
        synchronized(sessionBlacklistedClients) {
            sessionBlacklistedClients.toSet()
        }
    private val lastClientByVideo = LinkedHashMap<String, String>()

    @Synchronized
    fun reportPlaybackFailure(videoId: String, clientTag: String? = null) {
        streamCache.keys.removeAll { it == videoId || it == "$videoId|acct" }
        val tag = clientTag ?: lastClientByVideo[videoId] ?: return
        val perVideo = failedClients.getOrPut(videoId) { LinkedHashMap() }
        perVideo[tag] = System.currentTimeMillis() + FAILED_CLIENT_TTL_MS
    }

    /** Clear a video's failure state (e.g. the user tapped Retry). */
    @Synchronized
    fun clearPlaybackFailures(videoId: String) {
        streamCache.keys.removeAll { it == videoId || it == "$videoId|acct" }
        failedClients.remove(videoId)
    }

    @Synchronized
    private fun failedClientTags(videoId: String): Set<String> {
        val now = System.currentTimeMillis()
        val perVideo = failedClients[videoId] ?: return emptySet()
        perVideo.entries.removeAll { it.value <= now }
        if (perVideo.isEmpty()) failedClients.remove(videoId)
        return perVideo.keys.toSet()
    }

    /** Single-flight dedup (Metrolist's flights map, simplified):
     * two concurrent resolves for the same video share one
     * in-flight result instead of racing YouTube twice. */
    private val inFlightResolves =
        LinkedHashMap<String, kotlinx.coroutines.CompletableDeferred<StreamResult>>()

    /** A chain outcome: the resolve result plus whether the winning attempt used the account. */
    private data class ChainOutcome(
        val result: StreamResult,
        val signed: Boolean,
        /** Which client produced the winning URL ("v102", "android", "web", …). */
        val clientTag: String? = null
    )

    /**
     * Resolve a direct audio stream URL for a track, with the
     * reason when it fails (see StreamProblem) instead of a bare
     * null the UI could only blame on "ciphered".
     *
     * THE STS FIX (live-verified 2026-12-24): the WEB_REMIX
     * player returns UNPLAYABLE ("The page needs to be reloaded")
     * with ZERO formats when the request has no
     * signatureTimestamp. [sts] is the current sts from base.js
     * (OnlineStsStore.signatureTimestamp, cached 24 h, with a
     * last-known fallback) — with it the same request returns
     * playability OK and direct audio URLs. Pass 0 to use the
     * cached/fallback sts without a network fetch.
     * Prefers Opus (itag 251), then AAC (itag 140), then the
     * highest-bitrate audio-only format with a direct URL.
     *
     * 0.5.33 ANDROID FALLBACK: when the WEB_REMIX answer is
     * CIPHERED_ONLY, the same videoId is retried with the
     * ANDROID player client, which returns direct URLs for
     * those tracks (live-probed, see the file header). Only if
     * BOTH clients answer ciphered-only does the caller get
     * CIPHERED_ONLY back.
     *
     * 0.5.34 VISIONOS FIRST (InterTune lesson, live-probed
     * 2026-12-24 — see the VISIONOS comment above): the chain
     * is now VISIONOS 1.02 → VISIONOS 1.04 → VISIONOS Safari
     * → ANDROID → WEB_REMIX (account, last resort). Audio is
     * asked signed-out first even while signed in; the account
     * is only used for library / likes / playlists, and for
     * playback when every anonymous way was refused.
     *
     * 0.5.38 — METROLIST'S RESOLVER STRATEGY, ported from
     * DefaultStreamResolver.kt (in-tree, GPL-3.0; the actual
     * player extractor lives in the external InnertubeX binary
     * and is NOT ported — Hibiki keeps its own player requests
     * below). Metrolist races direct audio against the next
     * client instead of running clients one by one: a direct
     * attempt gets 5 s (DIRECT_AUDIO_TIMEOUT_MS), then the
     * fallback starts too and the first success wins; the whole
     * resolve is capped at 55 s (DEFAULT_RESOLVE_TIMEOUT_MS);
     * resolved streams are cached (64 entries); and the
     * tokenless VISIONOS client is preferred while web tokens
     * are rejected. Hibiki's chain now does the same:
     *   Phase 1 (parallel race): VISIONOS 1.02 + ANDROID at
     *   once, first success wins (4 s direct window, then the
     *   1.04 / Safari attempts join the race instead of
     *   waiting behind a hung first attempt).
     *   Phase 2: a VISIONOS LOGIN_REQUIRED refreshes the
     *   visitorData once (short timeouts) and retries 1.02.
     *   Phase 3: WEB_REMIX with the session (the "use my
     *   account to play" step, only when every anonymous way
     *   was refused and the user is signed in).
     * WHY (live 2026-12-24 21:04): tapping Play took 30–40 s.
     * Every client answers in ~0.4–0.8 s when healthy
     * (live-probed from here), so the delay was the slow paths
     * adding up: the sts fetch (home page + 2.8 MB base.js)
     * running BEFORE the first player call, a homepage fetch
     * inside the chain on LOGIN_REQUIRED, and five sequential
     * attempts at 10 s connect / 15 s read each. The sts fetch
     * is now OFF the critical path (callers pass 0 and refresh
     * it in the background — VISIONOS and ANDROID do not need
     * it at all), player attempts run in parallel with short
     * timeouts, and repeat plays hit the cache.
     */
    suspend fun streamUrlDetailed(
        videoId: String,
        auth: OnlineAuthState,
        sts: Int = 0
    ): StreamResult = withContext(Dispatchers.IO) {
        streamCacheGet(videoId, auth.signedIn)?.let { cached ->
            return@withContext StreamResult(cached, StreamProblem.NONE, "Stream ready.")
        }
        // Single flight: a second resolve for the same video
        // while one is running waits for it instead of racing
        // YouTube again (Metrolist's flights map). The owner
        // runs the chain; waiters get the same result.
        // 0.5.66: key by video only. The old key split on the
        // signed-in snapshot, so two concurrent resolves for
        // the same song under different snapshots raced twice.
        val flightKey = videoId
        val flight: kotlinx.coroutines.CompletableDeferred<StreamResult>
        var owner = false
        synchronized(inFlightResolves) {
            val existing = inFlightResolves[flightKey]
            if (existing != null) {
                flight = existing
            } else {
                flight = kotlinx.coroutines.CompletableDeferred()
                inFlightResolves[flightKey] = flight
                owner = true
            }
        }
        // 0.5.40: a waiter must never hang on the owner's
        // result forever — the owner can take up to 55 s and
        // was started under a possibly stale auth snapshot.
        // Cap the wait at the same 55 s resolve cap, then
        // fail with a reason instead of hanging silently.
        if (!owner) {
            val waited = withTimeoutOrNull(55_000) { flight.await() }
            return@withContext waited ?: StreamResult(
                null, StreamProblem.TRANSPORT,
                "Resolving the stream took too long — check your connection and try again."
            )
        }
        try {
            // Metrolist's overall resolve cap (55 s): a resolve
            // that never answers is a failure with a reason, not a
            // silent hang — the UI then toasts instead of looking
            // dead forever.
            val outcome = withTimeoutOrNull(55_000) {
                resolveChain(videoId, auth, sts)
            } ?: ChainOutcome(
                StreamResult(
                    null, StreamProblem.TRANSPORT,
                    "Resolving the stream took too long — check your connection and try again."
                ),
                false
            )
            if (outcome.result.stream != null) {
                AppLog.success(
                    "Stream",
                    "Resolved $videoId via ${outcome.clientTag ?: "cache"} " +
                        "itag=${outcome.result.stream.itag}"
                )
            } else {
                AppLog.error(
                    "Stream",
                    "Resolve failed: ${outcome.result.problem} " +
                        outcome.result.detail
                )
            }
            outcome.result.stream?.let { streamCachePut(videoId, outcome.signed, it) }
            outcome.clientTag?.let { tag ->
                synchronized(this@InnertubeClient) { lastClientByVideo[videoId] = tag } // 0.5.72: same monitor as reportPlaybackFailure
            }
            flight.complete(outcome.result)
            return@withContext outcome.result
        } catch (e: kotlinx.coroutines.CancellationException) {
            flight.completeExceptionally(e)
            throw e
        } catch (e: Exception) {
            val failed = StreamResult(
                null, StreamProblem.TRANSPORT, "Resolving the stream failed."
            )
            flight.complete(failed)
            return@withContext failed
        } finally {
            synchronized(inFlightResolves) {
                if (inFlightResolves[flightKey] === flight) inFlightResolves.remove(flightKey)
            }
        }
    }

    /** The parallel player chain (see streamUrlDetailed). */
    private suspend fun resolveChain(
        videoId: String,
        auth: OnlineAuthState,
        sts: Int
    ): ChainOutcome = coroutineScope {
        val guest = guestAuth(auth)
        val visionos102 = Triple("1.02", "2.3.21O5565d", VISIONOS_USER_AGENT)
        val visionos104 = Triple("1.04", "26.6.0.23O770", VISIONOS_1_04_USER_AGENT)
        val visionosSafari = Triple("1.02", "26.5.23O471", VISIONOS_SAFARI_USER_AGENT)
        // Clients the player already reported as failed for
        // this video (reportPlaybackFailure, 120 s TTL): their
        // attempts are skipped so the retry uses a different
        // client. If every client were excluded, the exclusion
        // is dropped — a stale exclusion must never make a
        // track unplayable forever.
        val allTags = setOf(
            "v102", "android", "vr", "v104", "safari", "web",
            "ios", "android_music", "tv_embed", "tv",
            "web_creator", "web_plain", "ios_producer",
            "ios_producer_ipad", "tv_samsung", "web_safari"
        )
        val excluded = (failedClientTags(videoId) +
            blacklistedClientTags())
            .let { if (it.containsAll(allTags)) emptySet() else it }
        // 0.5.75: every client actually tried, with its
        // outcome, so the final sweep can try the rest and
        // the log can prove who was tried (ciphered tracks
        // used to give up with profiles never attempted).
        val outcomes = LinkedHashMap<String, StreamProblem>()
        fun record(tag: String, result: StreamResult) {
            outcomes[tag] = result.problem
        }

        suspend fun visionosAttempt(
            attemptAuth: OnlineAuthState,
            attempt: Triple<String, String, String>
        ): StreamResult = resolveWithContext(
            videoId, attemptAuth, sts,
            visionosContextJson(attemptAuth, attempt.first, attempt.second),
            userAgent = attempt.third, includeSts = false, playerTimeout = true
        )

        suspend fun androidAttempt(): StreamResult = resolveWithContext(
            videoId, guest, sts, androidContextJson(guest),
            // 0.5.40: the ANDROID client must send its own
            // app UA (InterTune's YouTubeClient.ANDROID) — the
            // old code sent the desktop-Chrome UA with an
            // ANDROID context, a client/UA mismatch.
            userAgent = ANDROID_USER_AGENT, playerTimeout = true
        )

        // Phase 1 — the direct race (Metrolist's
        // extractAutomaticAudio shape). VISIONOS 1.02 (the
        // tokenless client) and ANDROID run at once; the first
        // success wins and the losers are cancelled. A transport
        // failure on one client does not stop the other. The
        // wait is TIME-BOUNDED: if neither answers within the
        // 4 s direct window, the 1.04 / Safari attempts join
        // the race — the wait itself has a timeout, so a single
        // hanging attempt cannot block the fallbacks (an
        // earlier draft only checked the deadline between
        // completions, which a hung attempt would never reach).
        // Each attempt is tagged so the failure bookkeeping
        // below attaches to the right client, and so the
        // winner's client is known to reportPlaybackFailure.
        // Excluded (player-failed) clients are not launched.
        val pending = mutableListOf<Deferred<Pair<StreamResult, String>>>()
        if ("v102" !in excluded) {
            pending += async { visionosAttempt(guest, visionos102) to "v102" }
        }
        if ("android" !in excluded) {
            pending += async {
                // 0.5.68: v102 gets a head start. ANDROID used
                // to win the race on speed, then its media
                // fetch 403'd; v102 URLs fetch reliably.
                kotlinx.coroutines.delay(1_200L)
                androidAttempt() to "android"
            }
        }
        // 0.5.70: vr no longer joins the opening race. Log
        // evidence: it bot-checks almost every session while
        // v102 plays, so racing it only added a third parallel
        // request (burst = throttle/robot-check bait) for a
        // client that rarely wins. It is tried sequentially in
        // phase 1.5 below, only when the main race failed.
        var last: StreamResult? = null
        var visionos102LoginRequired = false
        var ciphered: StreamResult? = null
        var transportFailures = 0
        // True when any attempt failed for a NON-network
        // reason (e.g. NOT_PLAYABLE, CIPHERED_ONLY): then the
        // network is not the whole story and the chain must
        // keep going to the visitor refresh / WEB_REMIX instead
        // of reporting "transport" early.
        var sawNonTransportFailure = false
        var sawHttpError = false

        // The clock for the direct window (declared before
        // the helper below — a local fun may only capture
        // variables declared above it).
        var awaitSuccessStartMs = System.currentTimeMillis()

        // Wait for any pending attempt to succeed, at most
        // timeoutMs (null = no timeout — the outer 55 s cap
        // still applies). Failures are recorded as they land
        // and the wait continues with the rest. Returns the
        // winning result, or null when the time runs out or
        // every attempt failed.
        suspend fun awaitSuccessWithin(timeoutMs: Long?): Pair<StreamResult, String>? {
            while (pending.isNotEmpty()) {
                val completedOutcome: Pair<
                    Deferred<Pair<StreamResult, String>>,
                    Pair<StreamResult, String>
                >? = if (timeoutMs == null) {
                    select {
                        pending.forEach { deferred ->
                            deferred.onAwait { deferred to it }
                        }
                    }
                } else {
                    val remainingMs = timeoutMs -
                        (System.currentTimeMillis() - awaitSuccessStartMs)
                    if (remainingMs <= 0) return null
                    withTimeoutOrNull(remainingMs) {
                        select {
                            pending.forEach { deferred ->
                                deferred.onAwait { deferred to it }
                            }
                        }
                    } ?: return null
                }
                val (completed, outcome) = completedOutcome ?: return null
                pending.remove(completed)
                val (result, tag) = outcome
                record(tag, result)
                if (result.stream != null) {
                    pending.forEach { it.cancel() }
                    return result to tag
                }
                if (result.problem == StreamProblem.TRANSPORT ||
                    result.problem == StreamProblem.HTTP_ERROR
                ) {
                    transportFailures++
                    if (result.problem == StreamProblem.HTTP_ERROR) {
                        sawHttpError = true
                    }
                } else {
                    sawNonTransportFailure = true
                }
                if (tag == "vr" &&
                    result.problem == StreamProblem.NOT_PLAYABLE
                ) {
                    if (!vrBotCheckedThisSession) {
                        vrBotCheckedThisSession = true
                        AppLog.info(
                            "Stream",
                            "Client vr bot-checked; skipping it " +
                                "for this session"
                        )
                    }
                } else {
                    AppLog.error(
                        "Stream",
                        "Client $tag failed: ${result.problem} ${result.detail}"
                    )
                }
                if (result.problem == StreamProblem.CIPHERED_ONLY) ciphered = result
                // Remember the 1.02 answer: a LOGIN_REQUIRED
                // there means the visitorData is stale
                // (live-probed), and phase 2 retries it once
                // with a fresh one.
                if (tag == "v102" && result.loginRequired) {
                    visionos102LoginRequired = true
                }
                last = result
            }
            return null
        }

        awaitSuccessStartMs = System.currentTimeMillis()
        awaitSuccessWithin(4_000L)?.let { (winner, tag) ->
            return@coroutineScope ChainOutcome(winner, false, tag)
        }
        // 0.5.75: v104/Safari join whenever the opening race
        // produced nothing — including when v102/android
        // failed FAST (ciphered), which used to leave pending
        // empty and these two never tried.
        if ("v104" !in excluded && "v104" !in outcomes) {
            pending += async { visionosAttempt(guest, visionos104) to "v104" }
        }
        if ("safari" !in excluded && "safari" !in outcomes) {
            pending += async { visionosAttempt(guest, visionosSafari) to "safari" }
        }
        if (pending.isNotEmpty()) {
            awaitSuccessStartMs = System.currentTimeMillis()
            awaitSuccessWithin(null)?.let { (winner, tag) ->
                return@coroutineScope ChainOutcome(winner, false, tag)
            }
        }
        // Phase 1.5 — extra client profiles (0.5.69), only
        // when the main race produced nothing. Sequential and
        // paced (300 ms apart) instead of another parallel
        // burst: burst resolves are what invite throttling and
        // bot checks. First success wins; a bot-checked
        // profile is blacklisted for the session.
        // 0.5.75: always run the paced profiles when nothing
        // played yet. Gating on the flags skipped them all
        // when the opening clients were excluded/blacklisted
        // (flags stayed false) — the web-loop log.
        if (true) {
            // vr as a paced sequential fallback (see phase 1).
            if ("vr" !in excluded && !vrBotCheckedThisSession) {
                kotlinx.coroutines.delay(300L)
                val vrResult = resolveWithContext(
                    videoId, guest, sts, androidVrContextJson(guest),
                    userAgent = ANDROID_VR_USER_AGENT, playerTimeout = true
                )
                record("vr", vrResult)
                if (vrResult.stream != null) {
                    return@coroutineScope ChainOutcome(vrResult, false, "vr")
                }
                if (vrResult.problem == StreamProblem.NOT_PLAYABLE) {
                    vrBotCheckedThisSession = true
                    AppLog.info(
                        "Stream",
                        "Client vr bot-checked; skipping it for this session"
                    )
                } else {
                    AppLog.error(
                        "Stream",
                        "Client vr failed: ${vrResult.problem} ${vrResult.detail}"
                    )
                }
                if (vrResult.problem == StreamProblem.CIPHERED_ONLY) {
                    ciphered = vrResult
                }
                last = vrResult
            }
            for (profile in extraClientProfiles(guest)) {
                if (profile.tag in excluded) continue
                if (profile.tag in blacklistedClientTags()) continue
                kotlinx.coroutines.delay(300L)
                val result = resolveWithContext(
                    videoId, guest, sts, profile.context,
                    userAgent = profile.userAgent,
                    includeSts = profile.includeSts,
                    playerTimeout = true
                )
                record(profile.tag, result)
                if (result.stream != null) {
                    return@coroutineScope ChainOutcome(
                        result, false, profile.tag
                    )
                }
                if (result.problem == StreamProblem.NOT_PLAYABLE &&
                    result.loginRequired
                ) {
                    blacklistClientTag(profile.tag, "bot-checked")
                } else {
                    AppLog.error(
                        "Stream",
                        "Client ${profile.tag} failed: " +
                            "${result.problem} ${result.detail}"
                    )
                }
                if (result.problem == StreamProblem.CIPHERED_ONLY) {
                    ciphered = result
                }
                last = result
            }
        }
        if (transportFailures > 0 && !sawNonTransportFailure && ciphered == null && outcomes.size >= allTags.size - 1) {
            // Every client failed on the network — say so
            // instead of blaming the track.
            return@coroutineScope ChainOutcome(
                last ?: StreamResult(
                    null, StreamProblem.TRANSPORT, "No connection."
                ),
                false
            )
        }
        // Phase 2 — one visitorData refresh + one 1.02 retry.
        if (visionos102LoginRequired && "v102" !in excluded) {
            val fresh = refreshVisitorData()
            if (fresh.isNotBlank()) {
                val retryAuth = guest.copy(visitorData = fresh)
                val retry = visionosAttempt(retryAuth, visionos102)
                record("v102", retry)
                if (retry.stream != null) {
                    return@coroutineScope ChainOutcome(retry, false, "v102")
                }
                last = retry
            }
        }
        // Phase 3 — last resort: the signed-in web client.
        // With no session this is the same anonymous WEB_REMIX
        // request as before (direct URLs for some tracks); with
        // a session it is the account attempt InterTune calls
        // "Use my account to play — only when a song is
        // refused".
        var web: StreamResult? = null
        if ("web" !in excluded) {
            val webResult = resolveWithContext(
                videoId, auth, sts, contextJson(auth), playerTimeout = true
            )
            web = webResult
            record("web", webResult)
            if (webResult.stream != null) {
                return@coroutineScope ChainOutcome(webResult, auth.signedIn, "web")
            }
            if (webResult.problem == StreamProblem.CIPHERED_ONLY) ciphered = webResult
            last = webResult
        }
        // 0.5.75 final sweep: try EVERY client not yet tried
        // this resolve — excluded/blacklisted/vr included,
        // last. A blacklisted client is only skipped while
        // alternatives exist; when nothing played, one paced
        // attempt each beats giving up (and beats looping
        // re-resolve on the same failed web client, which
        // never tried anyone else). Sequential, 300 ms pace.
        suspend fun sweepAttempt(
            tag: String,
            attempt: suspend () -> StreamResult
        ): ChainOutcome? {
            if (tag in outcomes) return null
            kotlinx.coroutines.delay(300L)
            val result = attempt()
            record(tag, result)
            if (result.stream != null) {
                return ChainOutcome(result, tag == "web" && auth.signedIn, tag)
            }
            AppLog.error(
                "Stream",
                "Client $tag failed (sweep): ${result.problem} ${result.detail}"
            )
            if (result.problem == StreamProblem.CIPHERED_ONLY) ciphered = result
            last = result
            return null
        }
        sweepAttempt("v104") { visionosAttempt(guest, visionos104) }
            ?.let { return@coroutineScope it }
        sweepAttempt("safari") { visionosAttempt(guest, visionosSafari) }
            ?.let { return@coroutineScope it }
        sweepAttempt("vr") {
            resolveWithContext(
                videoId, guest, sts, androidVrContextJson(guest),
                userAgent = ANDROID_VR_USER_AGENT, playerTimeout = true
            )
        }?.let { return@coroutineScope it }
        sweepAttempt("v102") { visionosAttempt(guest, visionos102) }
            ?.let { return@coroutineScope it }
        sweepAttempt("android") { androidAttempt() }
            ?.let { return@coroutineScope it }
        for (profile in extraClientProfiles(guest)) {
            sweepAttempt(profile.tag) {
                resolveWithContext(
                    videoId, guest, sts, profile.context,
                    userAgent = profile.userAgent,
                    includeSts = profile.includeSts,
                    playerTimeout = true
                )
            }?.let { return@coroutineScope it }
        }
        sweepAttempt("web") {
            resolveWithContext(
                videoId, auth, sts, contextJson(auth), playerTimeout = true
            )
        }?.let { return@coroutineScope it }
        // Nothing played: one outcome line proving who was
        // tried, then the most specific failure.
        AppLog.error(
            "Stream",
            "Resolve outcomes $videoId: " + outcomes.entries
                .joinToString(", ") { "${it.key}=${it.value}" }
        )
        if (ciphered != null) {
            ChainOutcome(ciphered, false)
        } else {
            ChainOutcome(
                last ?: web ?: StreamResult(
                    null, StreamProblem.TRANSPORT, "No connection."
                ),
                false
            )
        }
    }

    /** One player resolve with an explicit client context (see streamUrlDetailed). */
    private suspend fun resolveWithContext(
        videoId: String,
        auth: OnlineAuthState,
        sts: Int,
        context: JSONObject,
        userAgent: String = USER_AGENT,
        includeSts: Boolean = true,
        playerTimeout: Boolean = false
    ): StreamResult = withContext(Dispatchers.IO) {
        val playbackContext = JSONObject()
            .put(
                "contentPlaybackContext",
                JSONObject()
                    .put("vis", 0)
                    .put("splay", false)
                    .apply {
                        if (includeSts) {
                            val signatureTimestamp =
                                if (sts > 0) sts else OnlineStsStore.currentOrFallback()
                            put("signatureTimestamp", signatureTimestamp)
                        }
                    }
            )
        val body = context
            .put("videoId", videoId)
            .put("playbackContext", playbackContext)
        val outcome = if (playerTimeout) {
            postDetailed(
                "player", body, auth, userAgent,
                connectTimeoutMs = 4_000, readTimeoutMs = 8_000
            )
        } else {
            postDetailed("player", body, auth, userAgent)
        }
        if (outcome.transportError != null) {
            return@withContext StreamResult(
                null, StreamProblem.TRANSPORT,
                "No connection (${outcome.transportError})."
            )
        }
        val response = outcome.json
        if (outcome.status != HttpURLConnection.HTTP_OK || response == null) {
            return@withContext StreamResult(
                null, StreamProblem.HTTP_ERROR,
                if (outcome.status > 0) "YouTube returned HTTP ${outcome.status}."
                else "YouTube returned an unreadable response."
            )
        }
        // playabilityStatus says why a track cannot play
        // (LOGIN_REQUIRED, UNPLAYABLE, ERROR): an OK status is
        // required before trusting any streamingData, and a
        // non-OK status with formats present still means "no
        // playable stream" for us.
        val playability = response.optJSONObject("playabilityStatus")
        val playabilityStatus = playability?.optString("status", "") ?: ""
        if (playabilityStatus.isNotBlank() && playabilityStatus != "OK") {
            val reason = playability?.optString("reason", "")?.takeIf { it.isNotBlank() }
            val loginRequired = playabilityStatus == "LOGIN_REQUIRED"
            return@withContext StreamResult(
                null, StreamProblem.NOT_PLAYABLE,
                if (loginRequired) {
                    // For the VISIONOS client this means the
                    // visitorData was missing/stale (bot check),
                    // not that the user must sign in — the
                    // chain retries with a fresh visitorData.
                    // For WEB_REMIX it really can mean the track
                    // needs a session.
                    "YouTube asked for a sign-in to play this track " +
                        "(bot check / session). " +
                        "Sign in again, or play it from your device library."
                } else if (reason != null) {
                    "YouTube won't play this track: $reason"
                } else {
                    "YouTube won't play this track ($playabilityStatus)."
                },
                loginRequired = loginRequired
            )
        }
        // ANDROID answers put audio in adaptiveFormats too, but
        // merge the plain formats array as well — some clients
        // put audio-only entries there instead.
        val streamingData = response.optJSONObject("streamingData")
        val formats = JSONArray()
        streamingData?.optJSONArray("adaptiveFormats")?.let { adaptive ->
            for (i in 0 until adaptive.length()) formats.put(adaptive.opt(i))
        }
        streamingData?.optJSONArray("formats")?.let { plain ->
            for (i in 0 until plain.length()) formats.put(plain.opt(i))
        }
        if (formats.length() == 0) {
            return@withContext StreamResult(
                null, StreamProblem.NO_AUDIO_FORMAT,
                "YouTube returned no stream for this track."
            )
        }
        var best: OnlineStream? = null
        var bestM4a: OnlineStream? = null
        var bestMuxed: OnlineStream? = null
        var cipheredAudio = 0
        for (i in 0 until formats.length()) {
            val format = formats.optJSONObject(i) ?: continue
            val mime = format.optString("mimeType", "")
            if (!mime.startsWith("audio/")) {
                // 0.5.75 muxed fallback: a direct-URL video
                // format still carries an audio track
                // ExoPlayer can play when every audio-only
                // format is ciphered.
                val muxedUrl = format.optString("url", "")
                    .takeIf { it.isNotBlank() }
                if (muxedUrl != null && mime.startsWith("video/")) {
                    val muxed = OnlineStream(
                        url = muxedUrl,
                        mimeType = mime.substringBefore(";"),
                        itag = format.optInt("itag", 0),
                        bitrate = format.optLong("bitrate", 0L)
                    )
                    val currentMuxed = bestMuxed
                    if (currentMuxed == null ||
                        muxed.bitrate < currentMuxed.bitrate
                    ) bestMuxed = muxed
                }
                continue
            }
            // Ciphered formats have no direct URL.
            val url = format.optString("url", "").takeIf { it.isNotBlank() }
            if (url == null) {
                if (format.optString("signatureCipher", "").isNotBlank() ||
                    format.optString("cipher", "").isNotBlank()
                ) cipheredAudio++
                continue
            }
            val stream = OnlineStream(
                url = url,
                mimeType = mime.substringBefore(";"),
                itag = format.optInt("itag", 0),
                bitrate = format.optLong("bitrate", 0L)
            )
            if (stream.mimeType == "audio/mp4" &&
                stream.bitrate > (bestM4a?.bitrate ?: -1L)
            ) bestM4a = stream
            best = when {
                best == null -> stream
                stream.itag == 251 -> stream
                best.itag == 251 -> best
                stream.itag == 140 -> stream
                best.itag == 140 -> best
                stream.bitrate > best.bitrate -> stream
                else -> best
            }
        }
        if (best != null) {
            registerStreamUserAgent(best.url, userAgent)
            bestM4a?.let { registerStreamUserAgent(it.url, userAgent) }
            return@withContext StreamResult(
                best.copy(m4a = bestM4a), StreamProblem.NONE, "Stream ready."
            )
        }
        val muxedFallback = bestMuxed
        if (muxedFallback != null) {
            registerStreamUserAgent(muxedFallback.url, userAgent)
            return@withContext StreamResult(
                muxedFallback, StreamProblem.NONE, "Stream ready."
            )
        }
        if (cipheredAudio > 0) {
            return@withContext StreamResult(
                null, StreamProblem.CIPHERED_ONLY,
                // Honest: downloading uses the SAME stream
                // resolve, so it cannot fetch a ciphered-only
                // track either. The old text said "Try
                // downloading it instead" — a lie the user
                // rightly called out.
                "This track is only served with a ciphered stream " +
                    "on every player client tried, so Hibiki " +
                    "can't play or download it yet."
            )
        }
        StreamResult(
            null, StreamProblem.NO_AUDIO_FORMAT,
            "YouTube returned no audio stream for this track."
        )
    }

    /** Resolve a direct audio stream URL for a track. Null when it cannot be resolved. */
    suspend fun streamUrl(videoId: String, auth: OnlineAuthState, sts: Int = 0): OnlineStream? =
        streamUrlDetailed(videoId, auth, sts).stream

    // ---- YouTube Music lyrics (0.5.36) ----
    //
    // The song's own source first — this is what Metrolist does
    // (shared/.../api/lyrics/YouTubeLyricsProvider.kt +
    // YouTubeLyricsApi.kt, GPL-3.0, protocol pattern only, no
    // code copied): watchNext for the videoId, take the Lyrics
    // tab's browseId (MPLYt...), browse it, and read the lyrics
    // out. Two browse attempts, in order:
    //   1. ANDROID_MUSIC (8.25.52, the client Metrolist uses
    //      for lyrics) — returns timedLyricsData, i.e. SYNCED
    //      lyrics with cueRange start/end milliseconds.
    //   2. WEB_REMIX — the same browseId, plain lyrics in the
    //      musicDescriptionShelfRenderer description runs.
    // Live-probed 2026-12-24 with the exact app request:
    // "Fairytale" (Alexander Rybak, videoId 8CsuLbpBuN4) —
    // WEB_REMIX browse answered 200 with the full plain lyrics
    // in the description shelf, and ANDROID_MUSIC browse
    // answered 200 with timedLyricsData. Signed-out calls work;
    // the signed-in session is sent when there is one, so a
    // signed-in user's lyrics work the same way.
    // Returns NO_LYRICS when YouTube answers fine but the song
    // has no lyrics tab / no lyrics at all (the caller then
    // falls back to LRCLIB); TRANSPORT when the network or
    // YouTube itself failed (the caller must NOT fall back to
    // LRCLIB on a transport failure and claim "no lyrics").

    enum class YouTubeLyricsProblem { NONE, NO_LYRICS, TRANSPORT }

    data class YouTubeLyricsResult(
        /** LRC text (synced) or plain text, ready to parse. */
        val text: String,
        val synced: Boolean,
        val problem: YouTubeLyricsProblem,
        val detail: String
    )

    private const val ANDROID_MUSIC_USER_AGENT =
        "com.google.android.apps.youtube.music/8.25.52 (Linux; U; Android 14) gzip"

    /** ANDROID_MUSIC client context (Metrolist's lyrics client). */
    private fun androidMusicContextJson(auth: OnlineAuthState): JSONObject {
        val client = JSONObject()
            .put("clientName", "ANDROID_MUSIC")
            .put("clientVersion", "8.25.52")
            .put("androidSdkVersion", 34)
            .put("hl", "en")
            .put("gl", "US")
        if (auth.visitorData.isNotBlank()) {
            client.put("visitorData", auth.visitorData)
        }
        val user = JSONObject()
        // 0.5.40: onBehalfOfUser, not dataSyncId (see
        // contextJson above).
        if (auth.signedIn && auth.dataSyncId.isNotBlank()) {
            user.put("onBehalfOfUser", auth.dataSyncId)
        }
        val context = JSONObject().put("client", client)
        if (user.length() > 0) context.put("user", user)
        return JSONObject().put("context", context)
    }

    suspend fun fetchYouTubeMusicLyrics(
        videoId: String,
        auth: OnlineAuthState
    ): YouTubeLyricsResult = withContext(Dispatchers.IO) {
        val nextOutcome = postDetailed(
            "next", contextJson(auth).put("videoId", videoId), auth
        )
        val next = nextOutcome.json ?: return@withContext YouTubeLyricsResult(
            "", false, YouTubeLyricsProblem.TRANSPORT,
            nextOutcome.transportError
                ?: "YouTube Music did not answer. Check your connection."
        )
        val browseId = findLyricsBrowseId(next) ?: return@withContext YouTubeLyricsResult(
            "", false, YouTubeLyricsProblem.NO_LYRICS,
            "YouTube Music has no lyrics for this song."
        )
        // 1) Timed (synced) lyrics via the ANDROID_MUSIC client.
        val androidOutcome = postDetailed(
            "browse",
            androidMusicContextJson(auth).put("browseId", browseId),
            auth,
            userAgent = ANDROID_MUSIC_USER_AGENT
        )
        androidOutcome.json?.let { androidResponse ->
            val timed = findTimedLyrics(androidResponse)
            if (timed.isNotEmpty()) {
                val lrc = timed.joinToString("\n") { (startMs, text) ->
                    val minutes = startMs / 60_000L
                    val seconds = (startMs % 60_000L) / 1_000L
                    val centis = (startMs % 1_000L) / 10L
                    "[%02d:%02d.%02d]%s".format(minutes, seconds, centis, text)
                }
                return@withContext YouTubeLyricsResult(
                    lrc, true, YouTubeLyricsProblem.NONE, ""
                )
            }
        }
        // 2) Plain lyrics via the web client (description shelf).
        val webOutcome = postDetailed(
            "browse", contextJson(auth).put("browseId", browseId), auth
        )
        val plain = webOutcome.json?.let { findDescriptionRunsText(it) }
            ?.takeIf { it.isNotBlank() }
        if (plain != null) {
            return@withContext YouTubeLyricsResult(
                plain, false, YouTubeLyricsProblem.NONE, ""
            )
        }
        if (webOutcome.json == null && androidOutcome.json == null) {
            return@withContext YouTubeLyricsResult(
                "", false, YouTubeLyricsProblem.TRANSPORT,
                webOutcome.transportError ?: androidOutcome.transportError
                    ?: "YouTube Music did not answer. Check your connection."
            )
        }
        YouTubeLyricsResult(
            "", false, YouTubeLyricsProblem.NO_LYRICS,
            "YouTube Music has no lyrics for this song."
        )
    }

    /**
     * The Lyrics tab's browseId from a /next answer: the tab
     * whose browseId starts with "MPLYt" or whose title is
     * "Lyrics", under
     * contents.singleColumnMusicWatchNextResultsRenderer.
     * tabbedRenderer.watchNextTabbedResultsRenderer.tabs.
     * Falls back to a recursive search for any "MPLYt..." id,
     * so a changed tab layout does not lose the lyrics.
     */
    private fun findLyricsBrowseId(response: JSONObject): String? {
        val tabs = response.optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs")
        if (tabs != null) {
            for (i in 0 until tabs.length()) {
                val renderer = tabs.optJSONObject(i)
                    ?.optJSONObject("tabRenderer") ?: continue
                val browseId = renderer.optJSONObject("endpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId", "")
                    .orEmpty()
                val title = renderer.optJSONObject("title")
                    ?.optString("simpleText", "")
                    .orEmpty()
                if (browseId.startsWith("MPLYt") || title == "Lyrics") {
                    if (browseId.isNotBlank()) return browseId
                }
            }
        }
        return findBrowseIdRecursive(response)
    }

    private fun findBrowseIdRecursive(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val id = node.optString("browseId", "")
                if (id.startsWith("MPLYt")) return id
                val keys = node.keys()
                while (keys.hasNext()) {
                    findBrowseIdRecursive(node.opt(keys.next()))
                        ?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findBrowseIdRecursive(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    /**
     * Timed lyrics from a browse answer: every
     * timedLyricsData entry's lyricLine + cueRange
     * (startTimeMilliseconds), in order. (Metrolist reads the
     * same fields; a recursive search is used here because the
     * array can sit at different depths.)
     */
    private fun findTimedLyrics(node: Any?): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        collectTimedLyrics(node, out)
        return out
    }

    private fun collectTimedLyrics(node: Any?, out: MutableList<Pair<Long, String>>) {
        when (node) {
            is JSONObject -> {
                val timed = node.optJSONArray("timedLyricsData")
                if (timed != null) {
                    for (i in 0 until timed.length()) {
                        val entry = timed.optJSONObject(i) ?: continue
                        val text = entry.optString("lyricLine", "")
                        if (text.isBlank()) continue
                        val cue = entry.optJSONObject("cueRange")
                        val start = cue?.optString("startTimeMilliseconds", "0")
                            ?.toLongOrNull() ?: 0L
                        out.add(start to text)
                    }
                    // No early return: an empty array must not
                    // stop the search in the rest of the tree.
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectTimedLyrics(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectTimedLyrics(node.opt(i), out)
                }
            }
        }
    }

    /**
     * Plain lyrics text from a browse answer: the description
     * runs of any musicDescriptionShelfRenderer, joined in
     * order. (Same shelf Metrolist's extractLyricsText reads.)
     */
    private fun findDescriptionRunsText(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val shelf = node.optJSONObject("musicDescriptionShelfRenderer")
                if (shelf != null) {
                    val runs = shelf.optJSONObject("description")
                        ?.optJSONArray("runs")
                    if (runs != null) {
                        val text = StringBuilder()
                        for (i in 0 until runs.length()) {
                            text.append(
                                runs.optJSONObject(i)?.optString("text", "") ?: ""
                            )
                        }
                        val joined = text.toString()
                        if (joined.isNotBlank()) return joined
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findDescriptionRunsText(node.opt(keys.next()))
                        ?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findDescriptionRunsText(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    // ---- Like / subscribe (signed-in only) ----

    /** Like / dislike / clear a track's rating. False when signed-out or on failure. */
    suspend fun setLike(
        videoId: String,
        like: OnlineLike,
        auth: OnlineAuthState
    ): Boolean = withContext(Dispatchers.IO) {
        if (!auth.hasSapCookie) return@withContext false
        val endpoint = when (like) {
            OnlineLike.LIKED -> "like/like"
            OnlineLike.DISLIKED -> "like/dislike"
            OnlineLike.NONE -> "like/removelike"
        }
        val target = JSONObject().put("videoId", videoId)
        val body = contextJson(auth).put("target", target)
        checkInnertubeSuccess(post(endpoint, body, auth))
    }

    /** Subscribe (true) or unsubscribe (false) a channel. False when signed-out or on failure. */
    suspend fun subscribe(
        channelId: String,
        subscribe: Boolean,
        auth: OnlineAuthState
    ): Boolean = withContext(Dispatchers.IO) {
        if (!auth.hasSapCookie) return@withContext false
        val endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe"
        val body = contextJson(auth)
            .put("channelIds", JSONArray().put(channelId))
            // Standard subscribe/unsubscribe params (ytmusicapi).
            .put("params", if (subscribe) "EgIIAQ==" else "EgIIAg==")
        checkInnertubeSuccess(post(endpoint, body, auth))
    }

    // ---- Playlists (signed-in only) ----

    /**
     * Add a track to a YouTube Music playlist.
     * Endpoint is browse/edit_playlist with action ACTION_ADD_VIDEO
     * (ytmusicapi edit_playlist protocol; the earlier browse +
     * ACTION_ADD_VIDEO_TO_PLAYLIST shape was wrong and YouTube
     * rejects it). The playlistId is sent bare (VL stripped).
     * False when signed-out or on failure.
     */
    suspend fun addToPlaylist(
        playlistId: String,
        videoId: String,
        auth: OnlineAuthState
    ): Boolean = withContext(Dispatchers.IO) {
        if (!auth.hasSapCookie) return@withContext false
        val action = JSONObject()
            .put("action", "ACTION_ADD_VIDEO")
            .put("addedVideoId", videoId)
            .put("dedupeOption", "DEDUPE_OPTION_CHECK")
        val body = contextJson(auth)
            .put("playlistId", stripPlaylistPrefix(playlistId))
            .put("actions", JSONArray().put(action))
        checkInnertubeSuccess(post("browse/edit_playlist", body, auth))
    }

    /**
     * Remove a track from a YouTube Music playlist.
     * Endpoint is browse/edit_playlist with action ACTION_REMOVE_VIDEO
     * (ytmusicapi edit_playlist protocol; the earlier browse +
     * ACTION_REMOVE_VIDEO_FROM_PLAYLIST shape was wrong).
     * [setVideoId] is the playlist-item id (from
     * OnlineTrack.setVideoId); without it YouTube may refuse the
     * removal, so callers should pass it when they have it.
     */
    suspend fun removeFromPlaylist(
        playlistId: String,
        videoId: String,
        setVideoId: String?,
        auth: OnlineAuthState
    ): Boolean = withContext(Dispatchers.IO) {
        if (!auth.hasSapCookie) return@withContext false
        val action = JSONObject()
            .put("action", "ACTION_REMOVE_VIDEO")
            .put("removedVideoId", videoId)
        if (!setVideoId.isNullOrBlank()) {
            action.put("setVideoId", setVideoId)
        }
        val body = contextJson(auth)
            .put("playlistId", stripPlaylistPrefix(playlistId))
            .put("actions", JSONArray().put(action))
        checkInnertubeSuccess(post("browse/edit_playlist", body, auth))
    }

    /** Create a private YouTube Music playlist; returns its id, or null. */
    suspend fun createPlaylist(title: String, auth: OnlineAuthState): String? =
        withContext(Dispatchers.IO) {
            if (!auth.hasSapCookie) return@withContext null
            val body = contextJson(auth)
                .put("title", title)
                .put("privacyStatus", "PRIVATE")
            val response = post("playlist/create", body, auth) ?: return@withContext null
            if (!checkInnertubeSuccess(response)) return@withContext null
            response.optString("playlistId", "").takeIf { it.isNotBlank() }
        }

    /** Delete a YouTube Music playlist. False when signed-out or on failure. */
    suspend fun deletePlaylist(playlistId: String, auth: OnlineAuthState): Boolean =
        withContext(Dispatchers.IO) {
            if (!auth.hasSapCookie) return@withContext false
            val body = contextJson(auth).put("playlistId", stripPlaylistPrefix(playlistId))
            checkInnertubeSuccess(post("playlist/delete", body, auth))
        }
}
