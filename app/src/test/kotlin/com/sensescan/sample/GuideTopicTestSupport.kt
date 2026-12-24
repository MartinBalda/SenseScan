package com.sensescan.sample

import android.app.Activity
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController

/**
 * Builds a screen the way the app opens it. A topic screen needs the topic it shows, so it is
 * given [topic] (the first one by default); every other screen opens without extras.
 */
internal fun <T : Activity> buildScreen(type: Class<T>, topic: GuideTopic = GuideTopic.CAMERA): ActivityController<T> {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    return if (type == GuideTopicActivity::class.java) {
        Robolectric.buildActivity(type, GuideTopicActivity.intent(context, topic))
    } else {
        Robolectric.buildActivity(type)
    }
}

/** Opens the first steps screen in the given mode: on first launch, or from the index. */
internal fun firstSteps(firstLaunch: Boolean): FirstStepsActivity {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    return Robolectric.buildActivity(FirstStepsActivity::class.java, FirstStepsActivity.intent(context, firstLaunch)).setup().get()
}

/** Marks the first steps guide as already shown, as on any install after its first launch. */
internal fun markFirstStepsShown() {
    FirstStepsStore(ApplicationProvider.getApplicationContext<android.app.Application>()).markShown()
}

/** Opens the screen that shows [topic] and runs it to the resumed state. */
internal fun topicScreen(topic: GuideTopic): GuideTopicActivity =
    buildScreen(GuideTopicActivity::class.java, topic).setup().get()

/** The views under the title of a topic screen, in reading order. */
internal fun topicViews(activity: GuideTopicActivity): List<android.view.View> {
    val container = activity.findViewById<android.view.ViewGroup>(R.id.guideTopicContent)
    return (0 until container.childCount).map { container.getChildAt(it) }
}

/** The paragraphs of a topic screen: every text view under the title that is not a button. */
internal fun topicParagraphs(activity: GuideTopicActivity): List<String> =
    topicViews(activity).filter { it is android.widget.TextView && it !is android.widget.Button }
        .map { (it as android.widget.TextView).text.toString() }

/** The text of a topic's paragraphs on its own screen, one per line. */
internal fun topicText(topic: GuideTopic): String = topicParagraphs(topicScreen(topic)).joinToString("\n")
