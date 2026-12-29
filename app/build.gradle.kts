import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Signing details live in keystore.properties, which is never committed.
val signing = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "com.tutar.viewer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tutar.viewer"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (!signing.isEmpty) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // x86_64 is only for the emulator.
            ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
        }
        // The release build plus x86_64, so the shrunk code can be checked on an emulator.
        create("emulatorRelease") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            ndk { abiFilters += "x86_64" }
        }
    }

    // The bundled models are the only .glb files; package them straight from /models.
    sourceSets["main"].assets.srcDir(rootProject.file("models"))

    // Stored uncompressed so they can be memory-mapped instead of copied to the heap.
    androidResources { noCompress += listOf("glb", "ktx") }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11) } }
}

dependencies {
    val filament = "1.72.1"
    implementation("com.google.android.filament:filament-android:$filament")
    implementation("com.google.android.filament:gltfio-android:$filament")
    implementation("com.google.android.filament:filament-utils-android:$filament")

    testImplementation("junit:junit:4.13.2")
}
