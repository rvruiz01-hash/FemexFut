plugins {
    kotlin("jvm") version "2.0.21" apply false
    kotlin("multiplatform") version "2.0.21" apply false
    kotlin("plugin.serialization") version "2.0.21" apply false
    // Kotlin 2.0+ ships the Compose compiler as a first-party plugin;
    // the old `kotlinCompilerExtensionVersion` knob was removed.
    kotlin("plugin.compose") version "2.0.21" apply false
    id("com.android.application") version "8.5.2" apply false
    id("com.android.library") version "8.5.2" apply false
    id("app.cash.sqldelight") version "2.0.2" apply false
}

allprojects {
    group = "com.femexfut"
    version = "0.1.0"
}
