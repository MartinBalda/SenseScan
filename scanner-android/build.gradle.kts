plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "com.sensescan.scanner"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        // For every app that uses this module, SenseScan and those that embed it.
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":guidance-core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.zxing.core)

    testImplementation(kotlin("test-junit"))
    // AnalysisResolutionTest builds a CameraX selector, which needs android.util.Size.
    testImplementation(libs.robolectric)
}
