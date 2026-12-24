package com.sensescan.sample

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.sensescan.ui.applySystemBarInsets
import com.sensescan.ui.focusHeadingOnFirstEntry
import com.sensescan.ui.R as UiR

/**
 * "How to use SenseScan": the index of the guide. A "First steps" button with its one-line
 * description comes first ([FirstStepsActivity], in its index mode), then one row per
 * [GuideTopic], in order, each opening that topic on its own screen ([GuideTopicActivity]).
 *
 * Built for TalkBack first: the title and the "Topics" heading are accessibility headings,
 * and every row is a button whose label is the topic's heading; the icons are decorative.
 * Everything is bundled text, so it works offline. Language and theme handling is in
 * [GuideScreenActivity].
 */
class HelpActivity : GuideScreenActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help)
        applySystemBarInsets()
        // The window title is what TalkBack announces when this screen opens. Set in code,
        // not left to the manifest label, so it follows SenseScan's language, not the phone's.
        title = getString(R.string.help_title)

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        supportActionBar?.setDisplayShowTitleEnabled(false)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        labelUpArrow()

        val helpTitleHeading: TextView = findViewById(R.id.helpTitleHeading)
        ViewCompat.setAccessibilityHeading(helpTitleHeading, true)
        ViewCompat.setAccessibilityHeading(findViewById<TextView>(R.id.helpTopicsHeading), true)
        focusHeadingOnFirstEntry(helpTitleHeading, savedInstanceState)
        findViewById<Button>(R.id.helpFirstStepsButton).setOnClickListener {
            startActivity(FirstStepsActivity.intent(this, firstLaunch = false))
        }
        buildTopicRows(findViewById(R.id.helpTopics))
    }

    private fun buildTopicRows(container: LinearLayout) {
        guideSections().forEach { section -> container.addView(topicRow(section)) }
    }

    private fun topicRow(section: GuideSection): Button =
        Button(this, null, 0, UiR.style.Widget_SenseScan_Button_Row).apply {
            text = getString(section.heading)
            // Decorative: the label says what the row is. Tinted like the home rows.
            setCompoundDrawablesRelativeWithIntrinsicBounds(
                tinted(topicIcon(section.topic)),
                null,
                tinted(UiR.drawable.sensescan_ic_chevron_20),
                null,
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            setOnClickListener { startActivity(GuideTopicActivity.intent(this@HelpActivity, section.topic)) }
        }

    private fun tinted(drawableRes: Int): Drawable? = ContextCompat.getDrawable(this, drawableRes)?.mutate()?.apply {
        setTintList(ColorStateList.valueOf(ContextCompat.getColor(this@HelpActivity, UiR.color.sensescan_text_primary)))
    }

    private fun topicIcon(topic: GuideTopic): Int = when (topic) {
        GuideTopic.CAMERA -> UiR.drawable.sensescan_ic_camera
        GuideTopic.MULTIPLE_CODES -> UiR.drawable.sensescan_ic_codes
        GuideTopic.IMAGE_OR_FILE -> UiR.drawable.sensescan_ic_image
        GuideTopic.RESULT -> UiR.drawable.sensescan_ic_message
        GuideTopic.LINK_WARNINGS -> UiR.drawable.sensescan_ic_warning
        GuideTopic.PRODUCTS -> UiR.drawable.sensescan_ic_tag
        GuideTopic.CODE_TYPES_AND_PAYMENTS -> UiR.drawable.sensescan_ic_barcode
        GuideTopic.ACTIONS -> UiR.drawable.sensescan_ic_open_in
        GuideTopic.SETTINGS -> UiR.drawable.sensescan_ic_settings
        GuideTopic.ACCESSIBILITY_TIPS -> UiR.drawable.sensescan_ic_accessibility
    }
}
