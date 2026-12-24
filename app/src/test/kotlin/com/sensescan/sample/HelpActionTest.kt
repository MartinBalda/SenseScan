package com.sensescan.sample

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.sensescan.ui.SenseScanHelp
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The sample app answers the library's help action with its own guide, inside its own package. */
@RunWith(RobolectricTestRunner::class)
class HelpActionTest {

    @Test
    fun `the help action resolves to HelpActivity inside this app`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val intent = Intent(SenseScanHelp.ACTION_HELP).setPackage(context.packageName)

        val info = assertNotNull(context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY))

        assertEquals(HelpActivity::class.java.name, info.activityInfo.name)
    }
}
