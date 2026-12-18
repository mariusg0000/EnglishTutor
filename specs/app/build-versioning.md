# Build and versioning

WHAT: Single-module Gradle Android build basics and the single-source
semantic version from which the version code is derived.
HOW: The root build declares plugin versions without applying them, the
`:app` module applies the Android application and Kotlin Compose compiler
plugins, and `app/build.gradle.kts` reads `app/version.properties` at
configuration time to set version name and code.

## Scope

In scope: Gradle project structure, plugin and wrapper versions, SDK levels,
toolchain, repository mode, the app module's dependency surface, JVM arguments
and the version derivation.

Out of scope: publishing, signing configuration (none is declared), and
minification (release builds explicitly do not minify, stated below as delivered
behavior rather than a plan).

## Requirements

### [X] Single-app-module Gradle project with centrally declared plugin versions

The settings script names the root project EnglishTutor, includes exactly one
module `:app`, forbids project repositories, and uses google() and
mavenCentral() for dependencies. The root build declares Android Gradle Plugin
9.5.0 and the Kotlin Compose compiler plugin 2.4.21 with `apply false`; the
app module applies both plugins.

Sources: settings.gradle.kts, build.gradle.kts, app/build.gradle.kts

### [X] SDK levels, toolchain and Compose build feature

The app module uses namespace and applicationId `com.flux.englishtutor`,
compileSdk 37, targetSdk 37 and minSdk 29, enables the Compose build feature,
and sets a JVM toolchain of 17. The Gradle wrapper distribution is 9.8.2.
Gradle runs with `-Xmx2g` and UTF-8 file encoding.

Sources: app/build.gradle.kts, gradle/wrapper/gradle-wrapper.properties, gradle.properties

### [X] Version parsed from version.properties, code derived from semantic parts

`app/version.properties` holds the single version source, currently
`version=0.10.0`. At configuration time the dot-separated string is parsed into
exactly three integer parts; versionName is the string unchanged and
versionCode is MAJOR×10000 + MINOR×100 + PATCH.

Sources: app/version.properties, app/build.gradle.kts (appVersion, appVersionCode)

### [X] Dependency surface and unminified release builds

Dependencies are pinned to the Compose BOM 2026.09.00 platform with Compose UI,
Material 3, extended Material icons and tooling preview; activity-compose
1.13.0, core-ktx 1.19.1, lifecycle viewmodel/runtime Compose 2.11.0,
datastore-preferences 1.3.0, coroutines-android 1.11.0, OkHttp 5.5.1 and
kotlinx-serialization-json 1.12.0; JUnit 4.13.2 for unit tests. No navigation
library dependency is present. Release builds have minification disabled.

Sources: app/build.gradle.kts (dependencies, buildTypes)
