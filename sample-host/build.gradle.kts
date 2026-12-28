// The smallest app that embeds SenseScan, for other apps to copy: see docs/INTEGRATION.md.
// CI builds it on :ui-android alone, so it stops compiling when something a host needs is no
// longer public. It is never published.
plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinCompose)
}

android {
    namespace = "io.github.martinbalda.samplehost"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.martinbalda.samplehost"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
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
    implementation(project(":ui-android"))
    // The host's own. SenseScan does not use Compose, and does not ask a host to.
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)

    testImplementation(kotlin("test-junit"))
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
}
