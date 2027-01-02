package com.sensescan.sample

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import com.sensescan.ui.R as UiR
import com.sensescan.ui.applySystemBarInsets
import com.sensescan.ui.focusHeadingOnFirstEntry
import kotlin.math.roundToInt

/**
 * "First steps": six numbered steps (see [firstStepsContent]), each an accessibility heading and
 * one short paragraph, with the button to the practice screen right after step 2.
 *
 * It has two modes, told apart by [EXTRA_FIRST_LAUNCH]; the default is the index mode.
 *  - First launch ([MainActivity] opens it once on a fresh install): "Skip" in the toolbar, no up
 *    arrow, and a "Get started" button at the end. "Skip", "Get started" and Back all finish the
 *    screen, which returns to home.
 *  - From the guide index: the usual up arrow, no "Skip" and no "Get started". Back and up return
 *    to the index.
 *
 * Built like the other guide screens: the title is the window title TalkBack announces, and
 * the heading takes accessibility focus on first entry. Language and theme handling is in
 * [GuideScreenActivity].
 */
class FirstStepsActivity : GuideScreenActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val firstLaunch = intent?.getBooleanExtra(EXTRA_FIRST_LAUNCH, false) == true
        setContentView(R.layout.activity_first_steps)
        applySystemBarInsets()
        // The window title is what TalkBack announces when this screen opens.
        title = getString(R.string.first_steps_screen_title)

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        supportActionBar?.setDisplayShowTitleEnabled(false)
        // The onboarding is not part of a back stack the person navigates: no up arrow, "Skip" instead.
        supportActionBar?.setDisplayHomeAsUpEnabled(!firstLaunch)
        if (!firstLaunch) labelUpArrow()

        val titleHeading: TextView = findViewById(R.id.firstStepsTitleHeading)
        ViewCompat.setAccessibilityHeading(titleHeading, true)
        focusHeadingOnFirstEntry(titleHeading, savedInstanceState)

        val skip: Button = findViewById(R.id.firstStepsSkipButton)
        val start: Button = findViewById(R.id.firstStepsStartButton)
        if (firstLaunch) {
            skip.visibility = View.VISIBLE
            skip.setOnClickListener { finish() }
            start.visibility = View.VISIBLE
            start.setOnClickListener { finish() }
        }
        buildSteps(findViewById(R.id.firstStepsContent))
    }

    /** Puts each step before the container's last child, the "Get started" button, so it stays last. */
    private fun buildSteps(container: LinearLayout) {
        var position = 0

        fun add(view: View) = container.addView(view, position++)
        firstStepsContent().forEachIndexed { index, step ->
            add(stepHeading(index + 1, step))
            add(paragraph(getString(step.text, *step.args.map { it(resources) }.toTypedArray())))
            if (step.practiceButton) add(practiceButton())
        }
    }

    private fun stepHeading(number: Int, step: FirstStep): TextView = TextView(this).apply {
        text = getString(R.string.first_steps_step_heading, number, getString(step.heading))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, STEP_HEADING_SP)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ViewCompat.setAccessibilityHeading(this, true)
        layoutParams = params(topMarginDp = STEP_MARGIN_DP)
    }

    private fun paragraph(text: String): TextView = TextView(this).apply {
        this.text = text
        layoutParams = params(topMarginDp = PARAGRAPH_MARGIN_DP)
    }

    private fun practiceButton(): Button = Button(this, null, 0, UiR.style.Widget_SenseScan_Button_Secondary).apply {
        id = R.id.firstStepsPracticeButton
        text = getString(R.string.practice_button)
        minHeight = dp(MIN_TOUCH_TARGET_DP)
        layoutParams = params(topMarginDp = PARAGRAPH_MARGIN_DP)
        setOnClickListener { startActivity(Intent(this@FirstStepsActivity, PracticeActivity::class.java)) }
    }

    private fun params(topMarginDp: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(topMarginDp) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        /** The extra that puts the screen in first launch mode (a boolean); absent or false is the index mode. */
        const val EXTRA_FIRST_LAUNCH = "com.sensescan.sample.FIRST_STEPS_FIRST_LAUNCH"

        private const val STEP_HEADING_SP = 18f
        private const val STEP_MARGIN_DP = 24
        private const val PARAGRAPH_MARGIN_DP = 8
        private const val MIN_TOUCH_TARGET_DP = 48

        /** The intent that opens the screen: [firstLaunch] true for the onboarding, false for the guide index. */
        internal fun intent(context: Context, firstLaunch: Boolean): Intent =
            Intent(context, FirstStepsActivity::class.java).putExtra(EXTRA_FIRST_LAUNCH, firstLaunch)
    }
}
