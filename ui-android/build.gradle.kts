import java.util.Properties

plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "com.sensescan.ui"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        buildConfig = true
    }

    // GS1 Argentina: read from the git-ignored local.properties into a DEBUG build only -- the
    // proxy (gs1ar.proxyUrl, gs1ar.proxyKey), which wins when set, or the login (gs1ar.baseUrl,
    // gs1ar.user, gs1ar.password); a release build gets empty strings, which turns the GS1 source
    // off. Nothing here is ever committed or logged.
    val localProperties = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }
    fun buildConfigString(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    buildTypes {
        debug {
            for ((field, key) in mapOf(
                "GS1AR_BASE_URL" to "gs1ar.baseUrl",
                "GS1AR_USER" to "gs1ar.user",
                "GS1AR_PASSWORD" to "gs1ar.password",
                "GS1AR_PROXY_URL" to "gs1ar.proxyUrl",
                "GS1AR_PROXY_KEY" to "gs1ar.proxyKey",
            )) {
                buildConfigField("String", field, buildConfigString(localProperties.getProperty(key, "").trim()))
            }
        }
        release {
            for (field in listOf("GS1AR_BASE_URL", "GS1AR_USER", "GS1AR_PASSWORD", "GS1AR_PROXY_URL", "GS1AR_PROXY_KEY")) {
                buildConfigField("String", field, "\"\"")
            }
        }
        // The app's preview build goes to testers outside the team. Without its own build type
        // here it would fall back to debug and carry the GS1 login, so it gets release's empty
        // strings instead. Open Food Facts and the other open sources are unaffected.
        create("preview") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
            for (field in listOf("GS1AR_BASE_URL", "GS1AR_USER", "GS1AR_PASSWORD")) {
                buildConfigField("String", field, "\"\"")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Robolectric needs the module's own string resources (values, values-es) on
    // the unit-test classpath to exercise contentDescriptionFor/detailLinesFor in both
    // languages; without this the resources package is stripped out of the test jar.
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Hundreds of Robolectric activities in one forked JVM: the default heap ran out
        // (OutOfMemoryError in ShadowArscApkAssets) once the PDF flow tests were added.
        unitTests.all {
            it.maxHeapSize = "2g"
            // Robolectric reaches inside Java 21 to emulate API 36.
            it.jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // api, not implementation: SpeechSettingsStore's public load()/save() surface
    // returns and accepts com.sensescan.guidance.speech.SpeechSettings, so a consumer
    // reading that type needs guidance-core on its own compile classpath too.
    api(project(":guidance-core"))
    implementation(project(":feedback-android"))
    implementation(project(":scanner-android"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    // enableEdgeToEdge() in SystemBarInsets; appcompat only pulls an older activity at runtime.
    implementation(libs.androidx.activity)
    // Custom Tabs: http(s) links open inside the app (see WebLinks.kt).
    implementation(libs.androidx.browser)
    // ScanActivity's PreviewView field is private, so this stays implementation, not api.
    implementation(libs.androidx.camera.view)

    testImplementation(kotlin("test-junit"))
    // JVM tests for the Android glue (ContentActions, contract parsing, wording
    // and detail lines) that need a real android.content.Intent/Resources rather than
    // a hand-rolled fake.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // SystemBarInsetsTest starts ML Kit so ImageScanActivity can be created on the JVM.
    testImplementation(libs.mlkit.barcode.scanning)
}
