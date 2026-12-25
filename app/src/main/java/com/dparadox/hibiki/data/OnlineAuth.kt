// Hibiki — GPL-3.0. Online (YouTube Music) auth state.
//
// Sign-in follows the same flow Metrolist uses (GPL-3.0,
// https://github.com/MetrolistGroup/Metrolist): the user signs in
// to music.youtube.com inside a WebView and Hibiki keeps only the
// session cookies + visitor data — there is NO Gmail/OAuth login
// here, and no Google account picker. Signed-out browsing works
// too (anonymous visitorData-only session).
//
// SECURITY: cookies are stored in app-private SharedPreferences
// (never logged, never put in a URL). The SAPISID cookie is used
// only to build the SAPISIDHASH Authorization header for
// authenticated Innertube calls. The hash input is
// "<unix-seconds> <SAPISID> https://music.youtube.com" (the
// public SAPISIDHASH spec, as InterTune's InnerTube.kt and
// ytmusicapi build it) — the origin MUST be included, or
// YouTube treats every authenticated call as unauthenticated
// and answers logged_in=0. Supported cookies: SAPISID,
// __Secure-3PAPISID, __Secure-1PAPISID.
package com.dparadox.hibiki.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/**
 * Snapshot of a YouTube Music web session, as captured from the
 * WebView login (see ui/OnlineLoginScreen).
 */
data class OnlineAuthState(
    val signedIn: Boolean = false,
    /** Raw "name=value; name=value" cookie string for music.youtube.com. */
    val cookie: String = "",
    /** VISITOR_DATA from window.yt.config_. */
    val visitorData: String = "",
    /** DATASYNC_ID from window.yt.config_. */
    val dataSyncId: String = "",
    /** SESSION_INDEX from window.yt.config_. */
    val sessionIndex: Int = 0,
    /**
     * ONE source of truth for "is this sign-in real", set only
     * by a YouTube answer — never by the login screen alone.
     * The 0.5.29 bug: the login screen toasted "Signed in"
     * from cookies alone, while home() then reported the
     * session rejected (logged_in=0) — so the hero said
     * "signed in" and the screen said "guest home" at the
     * same time. Now: signedIn = cookies were captured;
     * sessionVerified = a browse/player answer came back
     * logged_in=1 with those cookies; sessionRejected = a
     * browse/player answer came back logged_in=0. The hero
     * shows "signed in" only when verified, and shows the
     * rejection when rejected — the two can never disagree
     * again, because they read the same fields.
     */
    val sessionVerified: Boolean = false,
    val sessionRejected: Boolean = false,
    /**
     * Account identity from YouTube's account menu (Metrolist's
     * getAccountInfo): the display name / email of the signed-in
     * account, "" when unknown. Stored so the hero can say WHO
     * is signed in, not just that a session exists.
     */
    val accountName: String = "",
    val accountEmail: String = ""
) {
    /** True when a cookie YouTube accepts for authenticated calls is present. */
    val hasSapCookie: Boolean
        get() = cookie.contains("SAPISID") ||
            cookie.contains("__Secure-3PAPISID") ||
            cookie.contains("__Secure-1PAPISID")

    /**
     * The plain SAPISID value, or null. The SAPISIDHASH input
     * must be built from the plain SAPISID cookie only — a
     * __Secure-3PAPISID / __Secure-1PAPISID value is NOT a
     * SAPISID, and hashing it as one is exactly what makes
     * YouTube reject a real sign-in. (InterTune's InnerTube:
     * no Authorization header at all unless "SAPISID" is in
     * the cookie map.)
     */
    val plainSapisid: String?
        get() {
            val parts = cookie.split(";").map { it.trim() }
            return parts.firstOrNull { it.startsWith("SAPISID=") }
                ?.substringAfter("=", "")
                ?.takeIf { it.isNotBlank() }
        }

    /**
     * The SAPISID value for the has-auth check, or null.
     * Preference order (Metrolist's AuthManager
     * supportedAuthCookieNames): SAPISID first, then
     * __Secure-3PAPISID, then __Secure-1PAPISID. This is
     * ONLY the presence check — the hash itself uses
     * [plainSapisid] when it exists (see [sapisidHash]).
     */
    val sapisid: String?
        get() {
            val parts = cookie.split(";").map { it.trim() }
            for (name in listOf(
                "SAPISID=",
                "__Secure-3PAPISID=",
                "__Secure-1PAPISID="
            )) {
                parts.firstOrNull { it.startsWith(name) }
                    ?.substringAfter("=", "")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return it }
            }
            return null
        }
}

/**
 * App-private store for the Online session. Mirrors the shape of
 * Metrolist's AuthManager (save/validate/restore) without any of
 * its KMP dependencies.
 */
object OnlineAuthStore {
    private const val PREFS = "hibiki_online_auth"
    private const val KEY_COOKIE = "cookie"
    private const val KEY_VISITOR = "visitor_data"
    private const val KEY_DATASYNC = "datasync_id"
    private const val KEY_SESSION_INDEX = "session_index"
    private const val KEY_SIGNED_IN = "signed_in"
    private const val KEY_VERIFIED = "session_verified"
    private const val KEY_REJECTED = "session_rejected"
    private const val KEY_ACCOUNT_NAME = "account_name"
    private const val KEY_ACCOUNT_EMAIL = "account_email"

    private val _state = MutableStateFlow(OnlineAuthState())
    val state: StateFlow<OnlineAuthState> = _state.asStateFlow()

    /** Current snapshot (convenience for non-Compose callers). */
    fun current(): OnlineAuthState = _state.value

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cookie = prefs.getString(KEY_COOKIE, "") ?: ""
        _state.value = OnlineAuthState(
            signedIn = prefs.getBoolean(KEY_SIGNED_IN, false) && cookie.isNotBlank(),
            cookie = cookie,
            visitorData = prefs.getString(KEY_VISITOR, "") ?: "",
            dataSyncId = prefs.getString(KEY_DATASYNC, "") ?: "",
            sessionIndex = prefs.getInt(KEY_SESSION_INDEX, 0),
            sessionVerified = prefs.getBoolean(KEY_VERIFIED, false),
            sessionRejected = prefs.getBoolean(KEY_REJECTED, false),
            accountName = prefs.getString(KEY_ACCOUNT_NAME, "") ?: "",
            accountEmail = prefs.getString(KEY_ACCOUNT_EMAIL, "") ?: ""
        )
    }

    fun save(
        context: Context,
        cookie: String,
        visitorData: String,
        dataSyncId: String,
        sessionIndex: Int
    ) {
        // 0.5.40: sanitize the raw CookieManager string first
        // (Metrolist sanitizes at save): drop empty parts and
        // keep only the LAST value per cookie name, so a stale
        // duplicate can never win the SAPISID lookup.
        val cleanCookie = cookie.split(";")
            .map { it.trim() }
            .filter { it.contains("=") }
            .groupBy { it.substringBefore("=", "") }
            .values.joinToString("; ") { it.last() }
        val signedIn = cleanCookie.contains("SAPISID") ||
            cleanCookie.contains("__Secure-3PAPISID") ||
            cleanCookie.contains("__Secure-1PAPISID")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_COOKIE, cleanCookie)
            .putString(KEY_VISITOR, visitorData)
            .putString(KEY_DATASYNC, dataSyncId)
            .putInt(KEY_SESSION_INDEX, sessionIndex)
            .putBoolean(KEY_SIGNED_IN, signedIn)
            // A fresh capture is unverified until YouTube
            // answers logged_in=1 with it (see markVerified /
            // markSessionRejected) — saving cookies alone must
            // never again make the hero claim "signed in".
            .putBoolean(KEY_VERIFIED, false)
            .putBoolean(KEY_REJECTED, false)
            .putString(KEY_ACCOUNT_NAME, "")
            .putString(KEY_ACCOUNT_EMAIL, "")
            .apply()
        _state.value = OnlineAuthState(signedIn, cleanCookie, visitorData, dataSyncId, sessionIndex)
    }

    /** Save the account identity YouTube's account menu returned for this session. */
    fun saveAccountInfo(context: Context, name: String, email: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACCOUNT_NAME, name)
            .putString(KEY_ACCOUNT_EMAIL, email)
            .apply()
        _state.value = _state.value.copy(accountName = name, accountEmail = email)
    }

    /** YouTube answered logged_in=1 with this session: it is real. Clears any rejection. */
    fun markVerified(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_VERIFIED, true)
            .putBoolean(KEY_REJECTED, false)
            .apply()
        _state.value = _state.value.copy(sessionVerified = true, sessionRejected = false)
    }

    /**
     * YouTube answered logged_in=0 with this session: the
     * cookies were captured but the session was rejected or
     * expired. Cookies are kept (the user may sign in again
     * in the same WebView), but the hero must stop claiming
     * "signed in" — that was the 0.5.29 contradiction.
     */
    fun markSessionRejected(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_VERIFIED, false)
            .putBoolean(KEY_REJECTED, true)
            .apply()
        _state.value = _state.value.copy(sessionVerified = false, sessionRejected = true)
    }

    /** Refresh visitor data after a session restore (fresh visitorData). */
    fun updateVisitorData(context: Context, visitorData: String) {
        if (visitorData.isBlank()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_VISITOR, visitorData).apply()
        _state.value = _state.value.copy(visitorData = visitorData)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        _state.value = OnlineAuthState()
    }

    /**
     * SAPISIDHASH for authenticated Innertube calls.
     *
     * 0.5.40 — THE fix for "sign-in rejected": the hash input
     * MUST include the origin:
     * SHA-1("<unix-seconds> <SAPISID> https://music.youtube.com")
     * hex, sent as "SAPISIDHASH <seconds>_<hex>". The old code
     * hashed "<seconds> <SAPISID>" with NO origin, so the hash
     * could never match what YouTube computes — every
     * authenticated call (account menu, browse, player) was
     * treated as unauthenticated and answered logged_in=0,
     * while signed-out calls worked fine. That is exactly the
     * reported symptom.
     *
     * The hash is built from the PLAIN SAPISID cookie only.
     * When it is absent (some sessions only carry the
     * __Secure-3PAPISID value), that value is used as the
     * fallback input — YouTube also accepts a 3P-derived hash
     * for youtube.com calls — but the plain SAPISID is always
     * preferred. Returns null when there is no SAP cookie at
     * all (signed-out).
     */
    fun sapisidHash(auth: OnlineAuthState): String? {
        val sapisid = auth.plainSapisid ?: auth.sapisid ?: return null
        val seconds = System.currentTimeMillis() / 1000L
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(
                "$seconds $sapisid https://music.youtube.com"
                    .toByteArray(Charsets.UTF_8)
            )
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "${seconds}_$hex"
    }

    /**
     * The full Authorization header value for authenticated
     * Innertube calls (InterTune's InnerTube lineage): the
     * same hash is sent under all three schemes —
     * "SAPISIDHASH <h> SAPISID1PHASH <h> SAPISID3PHASH <h>".
     * The old code sent only SAPISIDHASH. Null when signed out.
     */
    fun sapisidHashHeader(auth: OnlineAuthState): String? {
        val hash = sapisidHash(auth) ?: return null
        return "SAPISIDHASH $hash SAPISID1PHASH $hash SAPISID3PHASH $hash"
    }
}
