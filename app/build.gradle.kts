import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
}

// The upload key lives outside the repository. keystore.properties (git-ignored, written
// by the developer) points to it: storeFile, storePassword, keyAlias, keyPassword. Without
// that file, release builds are simply unsigned and debug builds are unaffected.
val releaseSigning: Properties? = rootProject.file("keystore.properties")
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

android {
    namespace = "com.sensescan.sample"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.martinbalda.sensescan"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "1.6.6"
    }

    signingConfigs {
        val signingKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        val missingKeys = signingKeys.filter { releaseSigning?.getProperty(it).isNullOrBlank() }
        if (releaseSigning != null && missingKeys.isNotEmpty()) {
            // An incomplete file must not break every build: release stays unsigned instead.
            logger.warn("keystore.properties lacks $missingKeys; release builds will be unsigned.")
        }
        if (releaseSigning != null && missingKeys.isEmpty()) {
            create("release") {
                // A relative storeFile is resolved from the project root, next to keystore.properties.
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 removes the code and resources nobody uses. ML Kit and AndroidX bring their own
            // keep rules, and ours are in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // A test build for designers and testers who also have the Play version: its own
        // application id lets it install next to that one, and its launcher label tells the two
        // apart (src/preview). Signed with the debug key like debug builds; never uploaded. It is
        // shrunk like the release, so what testers try is what the store will get.
        create("preview") {
            initWith(getByName("debug"))
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            matchingFallbacks += listOf("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        // About shows BuildConfig.VERSION_NAME.
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric reaches inside Java 21 to emulate API 36.
        unitTests.all { it.jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED") }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // MainActivity, the tuning screen, drives tone, haptics, speech and the
    // capability probe directly, so guidance-core and feedback-android stay direct
    // dependencies here too (also reachable transitively via :ui-android's api).
    // scanner-android and camera-view are no longer used directly by :app:
    // CodeScanner and PreviewView moved into :ui-android with ScanActivity.
    implementation(project(":guidance-core"))
    implementation(project(":feedback-android"))
    implementation(project(":ui-android"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.browser)

    testImplementation(kotlin("test-junit"))
    // H1: JVM tests of the activities (same Robolectric and androidx.test versions as
    // :ui-android), which need the module's own resources on the test classpath.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
