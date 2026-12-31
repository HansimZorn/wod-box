plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

// Die GitHub Action setzt die Version aus dem Tag: v1.2.0 wird 1.2.0 und versionCode 10200.
val appVersion = providers.gradleProperty("appVersion").getOrElse("0.5.0")
val (major, minor, patch) = appVersion.split('.').map { it.toInt() }
require(minor < 100 && patch < 100) { "Version $appVersion passt nicht in den versionCode" }

android {
    namespace = "com.hansimzorn.wodbox"
    // Android 17; Compose 1.13 verlangt mindestens die Zwischenversion 37.1.
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.hansimzorn.wodbox"
        minSdk = 31
        targetSdk = 37
        versionCode = major * 10_000 + minor * 100 + patch
        versionName = appVersion
    }
    // Schlüssel nur in der GitHub Action; ohne ihn entsteht eine unsignierte APK.
    val keystore = providers.environmentVariable("KEYSTORE_FILE").orNull
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
            keyAlias = "wodbox"
            keyPassword = storePassword
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
        debug {
            // Testversion liegt als eigene App neben der echten.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-test"
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.maxParallelForks = 2 }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("androidx.room3:room3-runtime:3.0.3")
    implementation("androidx.sqlite:sqlite-framework:2.7.1")
    ksp("androidx.room3:room3-compiler:3.0.3")

    testImplementation(composeBom)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
