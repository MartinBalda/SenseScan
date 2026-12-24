package com.sensescan.sample

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import com.sensescan.ui.applySystemBarInsets
import com.sensescan.ui.focusHeadingOnFirstEntry
import com.sensescan.ui.R as UiR
import kotlin.math.roundToInt

/**
 * One topic of the guide: its heading as the screen title, then only that topic's paragraphs
 * (see [guideTopic]). The camera topic also has the button to the practice screen, and every
 * topic but the last ends with a "Next: ..." button.
 *
 * Opened with [intent], which carries the topic under [EXTRA_TOPIC]. A missing or unknown
 * topic finishes the screen. The next button replaces this screen with the next topic, so
 * Back always returns to the index. Language and theme handling is in [GuideScreenActivity].
 */
class GuideTopicActivity : GuideScreenActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val topic = GuideTopic.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_TOPIC) }
        if (topic == null) {
            finish()
            return
        }
        setContentView(R.layout.activity_guide_topic)
        applySystemBarInsets()
        val section = guideTopic(topic)
        val heading = getString(section.heading)
        // The window title is what TalkBack announces when this screen opens.
        title = heading

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        supportActionBar?.setDisplayShowTitleEnabled(false)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        labelUpArrow()

        val titleHeading: TextView = findViewById(R.id.guideTopicTitleHeading)
        titleHeading.text = heading
        ViewCompat.setAccessibilityHeading(titleHeading, true)
        focusHeadingOnFirstEntry(titleHeading, savedInstanceState)
        buildTopic(findViewById(R.id.guideTopicContent), section, topic)
    }

    private fun buildTopic(container: LinearLayout, section: GuideSection, topic: GuideTopic) {
        section.items.forEach { item ->
            container.addView(
                when (item) {
                    is GuideItem.Paragraph -> paragraph(
                        getString(item.text, *item.args.map { it(resources) }.toTypedArray()),
                    )

                    GuideItem.PracticeButton -> practiceButton()
                },
            )
        }
        GuideTopic.entries.getOrNull(topic.ordinal + 1)?.let { next -> container.addView(nextButton(next)) }
    }

    private fun paragraph(text: String): TextView = TextView(this).apply {
        this.text = text
        layoutParams = params(topMarginDp = PARAGRAPH_MARGIN_DP)
    }

    private fun practiceButton(): Button = Button(this).apply {
        id = R.id.helpPracticeButton
        text = getString(R.string.practice_button)
        minWidth = dp(MIN_TOUCH_TARGET_DP)
        minHeight = dp(MIN_TOUCH_TARGET_DP)
        layoutParams = params(topMarginDp = PARAGRAPH_MARGIN_DP)
        setOnClickListener { startActivity(Intent(this@GuideTopicActivity, PracticeActivity::class.java)) }
    }

    /** "Next: <heading>": replaces this screen, so Back goes to the index and not through every topic. */
    private fun nextButton(next: GuideTopic): Button =
        Button(this, null, 0, UiR.style.Widget_SenseScan_Button_Secondary).apply {
            id = R.id.guideTopicNextButton
            text = getString(R.string.help_next_topic, getString(guideTopic(next).heading))
            minHeight = dp(MIN_TOUCH_TARGET_DP)
            layoutParams = params(topMarginDp = NEXT_MARGIN_DP)
            setOnClickListener {
                startActivity(intent(this@GuideTopicActivity, next))
                finish()
            }
        }

    private fun params(topMarginDp: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(topMarginDp) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        /** The extra that names the [GuideTopic] to show (its enum name). */
        const val EXTRA_TOPIC = "com.sensescan.sample.GUIDE_TOPIC"

        private const val PARAGRAPH_MARGIN_DP = 8
        private const val NEXT_MARGIN_DP = 24
        private const val MIN_TOUCH_TARGET_DP = 48

        internal fun intent(context: Context, topic: GuideTopic): Intent =
            Intent(context, GuideTopicActivity::class.java).putExtra(EXTRA_TOPIC, topic.name)
    }
}
