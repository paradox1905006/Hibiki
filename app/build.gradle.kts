import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Optional release signing: create keystore.properties in the project root with
// storeFile / storePassword / keyAlias / keyPassword. Without it, release
// builds fall back to the debug key so the APK still installs for testing.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}
fun signingValue(property: String, environment: String): String? =
    System.getenv(environment)?.takeIf { it.isNotBlank() } ?: keystoreProperties.getProperty(property)

val storePath = signingValue("storeFile", "HIBIKI_KEYSTORE")
val keystoreFile = storePath?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it).takeIf { f -> f.exists() && f.length() > 0 } }
if (storePath.isNullOrBlank()) {
    println("WARNING: release signing not configured (no keystore.properties / env); release APK will use the DEBUG key. Do not publish it.")
}
val isSigningConfigured = keystoreFile != null &&
    !signingValue("storePassword", "KEYSTORE_PASSWORD").isNullOrBlank() &&
    !signingValue("keyAlias", "KEY_ALIAS").isNullOrBlank() &&
    !signingValue("keyPassword", "KEY_PASSWORD").isNullOrBlank()

android {
    namespace = "com.dparadox.hibiki"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dparadox.hibiki"
        minSdk = 26
        targetSdk = 35
        versionCode = 123
        versionName = "0.5.100"
    }

    signingConfigs {
        // MANDATORY (see AGENTS.md): V1 + V2 + V3 signing, all three,
        // always enabled in every config. Never remove or disable.
        // Debug builds also sign V1 + V2 + V3 for strict installers.
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
        create("release") {
            if (isSigningConfigured) {
                storeFile = keystoreFile
                storePassword = signingValue("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "KEY_PASSWORD")
            }
            // V1 + V2 + V3 all enabled so strict installers accept the APK.
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        release {
            // R8 always on for release (user rule): minify + shrink resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (isSigningConfigured) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    implementation("androidx.media3:media3-datasource:1.4.1")
    implementation("androidx.media3:media3-database:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.guava:guava:32.1.2-android")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
