import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Signierschlüssel kommt in GitHub Actions aus einem Secret, damit jede neue APK
// als Update über die alte installiert werden kann.
val keystorePath: String? = System.getenv("FRUEHFUNKE_KEYSTORE")
val hasReleaseKey = keystorePath != null && file(keystorePath).exists()
// versionCode = Laufnummer des Workflows "Bauen & veröffentlichen" – steigt immer, wie Google Play es verlangt
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
val baseVersion = (project.findProperty("fruehfunke.version") as String?) ?: "1.0"
// Variante für alte Geräte (Android 8.0): nur lokal bauen mit -Pfruehfunke.legacy=true,
// die APK wird nicht auf GitHub/Google Play veröffentlicht.
val legacy = (project.findProperty("fruehfunke.legacy") as String?) == "true"

android {
    namespace = "de.fruehfunke.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.fruehfunke.app"
        minSdk = if (legacy) 26 else 33
        targetSdk = 36
        versionCode = buildNumber
        versionName = "$baseVersion.$buildNumber" + if (legacy) "-alt" else ""
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKey) {
                storeFile = file(keystorePath!!)
                storePassword = System.getenv("FRUEHFUNKE_KEYSTORE_PASSWORD")
                keyAlias = "fruehfunke"
                keyPassword = System.getenv("FRUEHFUNKE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.6.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
}
