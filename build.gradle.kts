plugins {
    id("com.android.application") version "8.11.1" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
}

// Optional: keep build output out of synced folders (OneDrive, Dropbox), which lock files.
// Usage: ./gradlew assembleRelease -PexternalBuildDir=C:/builds/tutar
providers.gradleProperty("externalBuildDir").orNull?.let { root ->
    allprojects { layout.buildDirectory.set(File(root, name)) }
}
