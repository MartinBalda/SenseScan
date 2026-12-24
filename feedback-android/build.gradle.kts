plugins {
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinAndroid)
}

android {
    namespace = "com.sensescan.feedback"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // SenseScan language setting: Robolectric needs this module's own string
    // resources (values, values-es) on the unit-test classpath to exercise
    // SpeechRenderer's locale-following getString calls in both languages -- same
    // reasoning as :ui-android's own testOptions block.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":guidance-core"))
    implementation(libs.androidx.core.ktx)

    testImplementation(kotlin("test"))
    // SenseScan language setting: JVM tests for SpeechRenderer's locale-following
    // phrases and TTS language, using ShadowTextToSpeech rather than a real engine.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
