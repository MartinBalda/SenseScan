package com.sensescan.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.PrimaryResultAction
import com.sensescan.guidance.result.primaryActionFor

/**
 * The buttons under a result of the camera screen: which one is the primary action and the order of
 * all of them, which is what the eye, TalkBack and the focus follow. While scanning there are none:
 * "Scan again" is hidden in its own place, after the details, and the others wait in a hidden stash.
 */
internal class ScanResultActions(
    private val activity: Activity,
    private val onScanAgain: () -> Unit,
    private val onCopy: () -> Unit,
    onUseCode: () -> Unit,
) {
    val container: LinearLayout = activity.findViewById(R.id.resultActionsContainer)
    val readDetails: Button = activity.findViewById(R.id.readDetailsButton)
    val nameButtons: LinearLayout = activity.findViewById(R.id.personalLabelButtons)
    val nameStatus: TextView = activity.findViewById(R.id.personalLabelStatus)
    private val stash: LinearLayout = activity.findViewById(R.id.resultActionsStash)

    /** "Accept and go back". */
    private val useCode: Button = activity.findViewById(R.id.useThisCodeButton)
    private var scanAgain: Button = activity.findViewById(R.id.scanAgainButton)

    /** The level [scanAgain] was built at; it is rebuilt only when the primary rule changes it. */
    private var scanAgainLevel = ActionLevel.SECONDARY

    init {
        useCode.setOnClickListener { onUseCode() }
        useCode.setActionIcon(R.drawable.sensescan_ic_check_22)
        scanAgain.setOnClickListener { onScanAgain() }
    }

    /** Only with something to leave behind: a result, a list of codes, or a camera that failed. */
    fun offerScanAgain(offered: Boolean) {
        scanAgain.visibility = if (offered) View.VISIBLE else View.GONE
    }

    fun offerUseCode(offered: Boolean) {
        useCode.visibility = if (offered) View.VISIBLE else View.GONE
    }

    /**
     * Shows the actions of a single result: [specs], one per tester-approved action for the kind of
     * [content] (see [ContentActions] for what each kind gets and why payment and the other
     * untyped kinds get none), with the ones every result has.
     */
    fun showFor(content: ScannedContent, specs: List<ResultActionSpec>) {
        // The primary action is the first content action, or scanning again when there is none.
        val scanAgainIsPrimary = specs.isEmpty() || primaryActionFor(content) == PrimaryResultAction.SCAN_AGAIN
        val contentButtons = activity.buildContentButtons(specs, firstIsPrimary = !scanAgainIsPrimary)
        clear(if (scanAgainIsPrimary) ActionLevel.PRIMARY else ActionLevel.SECONDARY)
        // M1: "Copy" after "Accept and go back".
        val copy = activity.newActionButton(
            activity.getString(R.string.sensescan_image_scan_copy_button),
            icon = R.drawable.sensescan_ic_copy_22,
            onClick = onCopy,
        )
        // The primary action, Read details, the other content actions (the leaflet link joins them when
        // it arrives), the name buttons and their confirmation, Accept and go back, Copy and, unless it
        // is the primary action, Scan again.
        container.placeInOrder(
            buildList {
                if (scanAgainIsPrimary) add(scanAgain) else add(contentButtons.first())
                add(readDetails)
                addAll(if (scanAgainIsPrimary) contentButtons else contentButtons.drop(1))
                add(nameButtons)
                add(nameStatus)
                add(useCode)
                add(copy)
                if (!scanAgainIsPrimary) add(scanAgain)
            },
        )
    }

    /** Several codes: one button per label, and nothing else of a result. */
    fun showChoices(labels: List<String>, onPick: (Int) -> Unit) {
        offerUseCode(false)
        clear()
        labels.forEachIndexed { index, label -> container.addActionButton(label) { onPick(index) } }
    }

    /** A medicine's leaflet: after the other content actions, before the name buttons. */
    fun addLeafletLink(onOpen: () -> Unit) {
        val link = activity.newLinkButton(activity.getString(R.string.sensescan_lookup_leaflet_link), onOpen)
        val at = container.indexOfChild(nameButtons)
        if (at >= 0) container.addView(link, at) else container.addView(link)
    }

    /**
     * Empties the ordered actions and sends the views that take part in them back to their places:
     * the stash, and for Scan again, rebuilt at [level] when that is not its current one, where it
     * sits without a single result, after the details.
     */
    fun clear(level: ActionLevel = ActionLevel.SECONDARY) {
        container.removeAllViews()
        listOf(readDetails, useCode, nameButtons, nameStatus).forEach { view ->
            if (view.parent !== stash) {
                (view.parent as? ViewGroup)?.removeView(view)
                stash.addView(view)
            }
        }
        setScanAgainLevel(level)
        val detailsCard = activity.findViewById<View>(R.id.resultDetailsCard)
        val column = detailsCard.parent as ViewGroup
        if (scanAgain.parent !== column) {
            (scanAgain.parent as? ViewGroup)?.removeView(scanAgain)
            column.addView(scanAgain, column.indexOfChild(detailsCard) + 1)
        }
    }

    /** The Primary and Secondary look come from the theme's style, which cannot change on a built view, so a change of level builds a new button. */
    private fun setScanAgainLevel(level: ActionLevel) {
        if (level == scanAgainLevel) return
        val icon = if (level == ActionLevel.PRIMARY) R.drawable.sensescan_ic_camera_28 else R.drawable.sensescan_ic_camera_22
        val fresh = activity.newActionButton(activity.getString(R.string.sensescan_scan_again_button), level, icon, onScanAgain)
        fresh.id = R.id.scanAgainButton
        fresh.visibility = scanAgain.visibility
        (scanAgain.parent as? ViewGroup)?.let { parent ->
            val index = parent.indexOfChild(scanAgain)
            parent.removeView(scanAgain)
            parent.addView(fresh, index)
        }
        scanAgain = fresh
        scanAgainLevel = level
    }
}
