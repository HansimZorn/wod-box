buildscript {
    dependencies {
        // AGP 9.5 bringt Kotlin 2.2.10 mit; diese Zeile legt die Version fest.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
    id("androidx.room3") version "3.0.3" apply false
}
