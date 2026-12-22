# Hibiki R8 rules — release minify + shrinkResources always on.
# Debug builds stay unminified for testing.

# ---- App entry points (also kept via manifest, belt and braces) ----
-keep class com.dparadox.hibiki.MainActivity { *; }
-keep class com.dparadox.hibiki.LockScreenActivity { *; }
-keep class com.dparadox.hibiki.player.PlaybackService { *; }
-keep class com.dparadox.hibiki.player.HibikiTileService { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.app.Activity { *; }

# ---- Enums (names persisted in SharedPreferences) ----
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep enum com.dparadox.hibiki.** { *; }

# ---- Kotlin ----
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers class kotlin.Metadata { *; }
-dontwarn kotlin.**
-dontwarn kotlinx.**

# ---- Jetpack Compose ----
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# ---- Media3 / ExoPlayer ----
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ---- AndroidX / lifecycle / coroutines ----
-keep class androidx.lifecycle.** { *; }
-keep class androidx.activity.** { *; }
-keep class androidx.documentfile.** { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn androidx.**
-dontwarn com.google.guava.**
-dontwarn com.google.common.**

# ---- Parcelable / Serializable (none used today, safe if added) ----
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Keep line numbers for readable crash reports.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
