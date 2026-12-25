// The smallest app that embeds SenseScan, for other apps to copy: see docs/INTEGRATION.md.
// CI builds it on :ui-android alone, so it stops compiling when something a host needs is no
// longer public. It is never published.
plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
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
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":ui-android"))
    // The host's own: ComponentActivity and registerForActivityResult.
    implementation(libs.androidx.activity)
}
