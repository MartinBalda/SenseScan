package com.sensescan.sample

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.sensescan.ui.SenseScanLanguage
import com.sensescan.ui.SenseScanTheme

/**
 * What the guide index ([HelpActivity]) and each topic screen ([GuideTopicActivity]) share:
 * they opt in to SenseScan's language and theme choice exactly like [MainActivity] and
 * [PracticeActivity], recreate themselves on resume when either changed meanwhile, and the
 * up arrow goes back.
 */
abstract class GuideScreenActivity : AppCompatActivity() {

    private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    override fun attachBaseContext(newBase: Context) {
        val applied = SenseScanLanguage.wrapAndRemember(newBase)
        appliedLanguage = applied.choice
        super.attachBaseContext(applied.context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedTheme = SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (SenseScanLanguage.isStale(appliedLanguage, this) || SenseScanTheme.isStale(appliedTheme, this)) {
            recreate()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
