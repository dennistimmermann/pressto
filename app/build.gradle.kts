import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

android {
    namespace = "com.tmrmn.pressto"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.tmrmn.pressto"
        minSdk = 34
        targetSdk = 36
        // Build number yyMMddHH (UTC) from the build time: always rising, nothing to bump by hand.
        versionCode = LocalDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyMMddHH")).toInt()
        versionName = "0.1.0"
    }
    buildFeatures { compose = true }
    // Debug builds install beside a release, with their own settings and name (Pressto Dev).
    buildTypes.getByName("debug") { applicationIdSuffix = ".debug" }
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        // The key comes from GitHub's secrets (.github/workflows/build.yml); without it release builds stay unsigned.
        System.getenv("KEYSTORE")?.let { path ->
            signingConfig = signingConfigs.create("upload") {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "upload"
                keyPassword = storePassword
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    // Wallpaper colours' swatches.
    implementation("com.google.android.material:material:1.14.0")
    testImplementation("junit:junit:4.13.2")
}
