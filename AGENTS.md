# Hibiki — Build Rules for AI Models (MANDATORY)

Any AI model or agent building or modifying this project MUST follow
these rules automatically, without being told. They override defaults.

## Building (non-negotiable)

1. **Always build RELEASE** (`assembleRelease`). Never deliver a debug
   APK as the final build.
2. **Sign with V1 + V2 + V3 — all three, always.**
   `enableV1Signing = true`, `enableV2Signing = true`,
   `enableV3Signing = true` are set in `app/build.gradle.kts` for both
   debug and release signing configs. Never remove or disable any of
   them, even if the user does not mention signing.
3. **R8 always on for release:** `isMinifyEnabled = true` and
   `isShrinkResources = true`. Never turn them off.
4. **Universal APK only.** No per-ABI split APKs as the deliverable.
5. **Verify before delivering:** check the final APK's signing schemes
   (e.g. `apksigner verify --verbose`) and report explicitly:
   "Signing V1+V2+V3 all present" — or if any is missing, fix it
   first, then report. Never claim signing without checking.
6. Release signing uses `keystore.properties` / environment variables
   (see `app/build.gradle.kts`). Never hardcode, print, or commit
   keystore passwords or keys. If no keystore is configured, the
   release APK falls back to the debug key — say so clearly and mark
   it not for publishing.

## Delivering changes

7. **One complete project zip only** (single top-level `Hibiki/`
   folder), usable for both building and pushing. Never separate
   build-zip + push-zip.
8. **Bump `versionCode` (+1) and `versionName`** on every delivery,
   unless the user explicitly says keep the same version.
9. Work from the user's latest supplied source, preserve their fixes,
   smallest complete change, do not touch working code outside the
   requested change. Audit the diff before delivering.

## App rules (do not break)

10. UI text English only. No emojis in app UI.
11. Never touch/remove: Waifu Theme, companion characters/backgrounds/
    logos, transparency, character colours, existing visualizers,
    EQ chain/presets/preamp — unless the user explicitly asks.
12. Material You colour only when Waifu Theme is OFF; never mix.
13. Fully free app: no premium tier. Online section is YouTube Music
    only — never add or depict Spotify/SoundCloud/live radio.
14. No Google dependency beyond the user-chosen YouTube Music web
    sign-in. No hardcoded secrets anywhere.
