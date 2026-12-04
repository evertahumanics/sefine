import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.tasks.PathSensitivity
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // Compose compiler ships with Kotlin 2.x as a Gradle plugin.
    id("org.jetbrains.kotlin.plugin.compose")
    // Generates serializers for the Supabase DTOs (@Serializable).
    id("org.jetbrains.kotlin.plugin.serialization")
}

/**
 * Deploy-time configuration lives in gitignored property files so it never has to
 * be edited in source. Both are optional — a fresh clone still builds on the
 * AdMob test IDs below.
 */
private fun loadProps(fileName: String): Properties = Properties().apply {
    val f = rootProject.file(fileName)
    if (f.exists()) f.inputStream().use { load(it) }
}

val secrets = loadProps("secrets.properties")
val keystoreProps = loadProps("keystore.properties")

fun secret(key: String, fallback: String): String = secrets.getProperty(key)?.takeIf { it.isNotBlank() } ?: fallback

val hasReleaseKeystore =
    keystoreProps.getProperty("storeFile") != null &&
        rootProject.file(keystoreProps.getProperty("storeFile")).exists()

android {
    namespace = "com.evertahumanics.sefine"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.evertahumanics.sefine"
        minSdk = 24
        // Play requires new apps and updates to target the previous year's API
        // level; 36 (Android 16) is the current floor.
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        // AdMob test IDs by default; override in secrets.properties.
        buildConfigField("String", "WEB_URL", "\"${secret("WEB_URL", "https://sefine.vercel.app")}\"")

        // Same Supabase project the web app uses. The publishable key is meant
        // to ship in clients — every table is guarded by RLS.
        buildConfigField("String", "SUPABASE_URL", "\"${secret("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${secret("SUPABASE_ANON_KEY", "")}\"")

        buildConfigField(
            "String",
            "BANNER_UNIT_ID",
            "\"${secret("ADMOB_BANNER_UNIT_ID", "ca-app-pub-3940256099942544/6300970111")}\"",
        )
        buildConfigField(
            "String",
            "INTERSTITIAL_UNIT_ID",
            "\"${secret("ADMOB_INTERSTITIAL_UNIT_ID", "ca-app-pub-3940256099942544/1033173712")}\"",
        )
        buildConfigField(
            "String",
            "NATIVE_UNIT_ID",
            "\"${secret("ADMOB_NATIVE_UNIT_ID", "ca-app-pub-3940256099942544/2247696110")}\"",
        )

        manifestPlaceholders["adMobAppId"] =
            secret("ADMOB_APP_ID", "ca-app-pub-3940256099942544~3347511713")
    }

    signingConfigs {
        // Created only when the developer has supplied their own keystore;
        // otherwise release builds stay unsigned but still compile.
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        // viewBinding stays for the native-ad layout, which is inflated as a
        // plain Android View inside Compose. It goes away with the WebView code.
        viewBinding = true
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

/**
 * `secrets.properties` is read during configuration, which Gradle does not treat
 * as a task input. Without this, editing an AdMob ID and rebuilding leaves
 * `generateReleaseBuildConfig` UP-TO-DATE, so the previously baked IDs (test
 * ones, if the file was still empty at the last build) ship silently.
 *
 * Declaring the file as an input to every BuildConfig task fixes that: touching
 * the file invalidates the task, and a changed ID cannot go unnoticed.
 */
tasks.withType<com.android.build.gradle.tasks.GenerateBuildConfig> {
    inputs.file(rootProject.file("secrets.properties"))
        .withPropertyName("secretsProperties")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    // ---- Jetpack Compose ----
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // ---- Supabase (talks straight to the same project the web app uses) ----
    implementation("io.github.jan-tennert.supabase:postgrest-kt:3.0.2")
    implementation("io.github.jan-tennert.supabase:auth-kt:3.0.2")
    // Edge Functions — the AI chat assistant runs server-side as `ai-chat`.
    implementation("io.github.jan-tennert.supabase:functions-kt:3.0.2")
    implementation("io.ktor:ktor-client-okhttp:3.0.3")

    // ---- JSON / dates / coroutines ----
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // ---- Images ----
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Google Mobile Ads SDK (AdMob)
    implementation("com.google.android.gms:play-services-ads:23.5.0")

    // User Messaging Platform — GDPR/EEA consent before requesting ads.
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    testImplementation("junit:junit:4.13.2")
}
