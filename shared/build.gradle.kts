plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("com.android.library")
    id("app.cash.sqldelight")
}

kotlin {
    androidTarget {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
            }
        }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        val commonMain by getting {
            dependencies {
                // Ktor Client
                implementation("io.ktor:ktor-client-core:${property("ktor.version")}")
                implementation("io.ktor:ktor-client-content-negotiation:${property("ktor.version")}")
                implementation("io.ktor:ktor-client-auth:${property("ktor.version")}")
                implementation("io.ktor:ktor-serialization-kotlinx-json:${property("ktor.version")}")

                // Kotlinx
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:${property("kotlinx.serialization.version")}")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:${property("kotlinx.coroutines.version")}")
                implementation("org.jetbrains.kotlinx:kotlinx-datetime:${property("kotlinx.datetime.version")}")

                // SQLDelight Coroutines Extensions
                implementation("app.cash.sqldelight:coroutines-extensions:${property("sqldelight.version")}")

                // Koin
                implementation("io.insert-koin:koin-core:${property("koin.version")}")
            }
        }
        val androidMain by getting {
            dependencies {
                implementation("io.ktor:ktor-client-okhttp:${property("ktor.version")}")
                implementation("app.cash.sqldelight:android-driver:${property("sqldelight.version")}")
            }
        }
        val iosMain by creating {
            dependsOn(commonMain)
            dependencies {
                implementation("io.ktor:ktor-client-darwin:${property("ktor.version")}")
                implementation("app.cash.sqldelight:native-driver:${property("sqldelight.version")}")
            }
        }
        val iosArm64Main by getting { dependsOn(iosMain) }
        val iosSimulatorArm64Main by getting { dependsOn(iosMain) }
    }
}

android {
    namespace = "com.femexfut.shared"
    compileSdk = property("android.compileSdk").toString().toInt()
    defaultConfig {
        minSdk = property("android.minSdk").toString().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

sqldelight {
    databases {
        create("FemexFutDatabase") {
            packageName.set("com.femexfut.db")
        }
    }
}
