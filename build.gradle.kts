plugins {
    kotlin("jvm") version property("kotlin.version").toString() apply false
    kotlin("multiplatform") version property("kotlin.version").toString() apply false
    kotlin("plugin.serialization") version property("kotlin.version").toString() apply false
    id("com.android.application") version property("agp.version").toString() apply false
    id("com.android.library") version property("agp.version").toString() apply false
    id("app.cash.sqldelight") version property("sqldelight.version").toString() apply false
}

allprojects {
    group = "com.femexfut"
    version = "0.1.0"
}
