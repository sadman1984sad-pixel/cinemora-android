plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// This key is only for repeatable CI test APKs; production releases must use a private release key.
val ciDebugKeystore = rootProject.file("app/ci-debug.keystore")

android {
    namespace = "com.cinemora.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    signingConfigs {
        if (ciDebugKeystore.exists()) {
            create("ciDebug") {
                storeFile = ciDebugKeystore
                storePassword = "cinemora-ci-test-only"
                keyAlias = "cinemora-ci"
                keyPassword = "cinemora-ci-test-only"
                storeType = "JKS"
            }
        }
    }
    defaultConfig {
        applicationId = "com.cinemora.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 42
        versionName = "0.9.12"
    }
    buildTypes {
        getByName("debug") {
            if (ciDebugKeystore.exists()) signingConfig = signingConfigs.getByName("ciDebug")
            // Use a fresh standalone package identity so 0.9.0 installs alongside older previews without replacing them.
            applicationIdSuffix = ".standalone090"
        }
    }
    dynamicFeatures += setOf(":speechpack")
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-datasource:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // Only the small ML Kit common provider stays in the base APK; heavy models remain on-demand.
    implementation("com.google.mlkit:common:18.11.0")
    implementation("com.google.android.play:feature-delivery:2.1.0")
    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
