package com.sensescan.ui.lookup

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The preview build is handed to testers outside the team, so it must never carry the GS1
 * Argentina login that debug builds read from local.properties. Runs only in the preview
 * variant: `./gradlew :ui-android:testPreviewUnitTest`.
 */
class PreviewGs1CredentialsTest {

    @Test
    fun previewBuildCarriesNoGs1Login() {
        val credentials = Gs1Credentials.fromBuildConfig()

        assertTrue("base URL must be empty", credentials.baseUrl.isEmpty())
        assertTrue("user must be empty", credentials.user.isEmpty())
        assertTrue("password must be empty", credentials.password.isEmpty())
    }
}
