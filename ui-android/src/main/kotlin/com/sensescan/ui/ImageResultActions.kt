package com.sensescan.ui

import android.app.Activity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.PrimaryResultAction
import com.sensescan.guidance.result.primaryActionFor

/** D6: which picker the person used for the code on screen. */
internal enum class PickedSource { GALLERY, FILE }

/** What the buttons of the image screen do. */
internal class ImageActionHandlers(
    val pickFromGallery: () -> Unit,
    val pickFile: () -> Unit,
    val showChoices: () -> Unit,
    val paste: () -> Unit,
    val copy: () -> Unit,
    val useCode: () -> Unit,
)

/**
 * The buttons of [ImageScanActivity] for each outcome, and their order, which is what the eye,
 * TalkBack and the focus follow. [source] is where the code on screen came from, so "Choose
 * another..." reopens that same picker; null goes back to the two choices.
 */
internal class ImageResultActions(
    private val activity: Activity,
    private val source: () -> PickedSource?,
    private val handlers: ImageActionHandlers,
) {
    val container: LinearLayout = activity.findViewById(R.id.imageScanActionsContainer)
    val readDetails: Button = activity.findViewById(R.id.readDetailsButton)
    val nameButtons: LinearLayout = activity.findViewById(R.id.personalLabelButtons)
    val nameStatus: TextView = activity.findViewById(R.id.personalLabelStatus)

    /** Where the views that take part in a single result wait, hidden, while there is none. */
    private val stash: LinearLayout = activity.findViewById(R.id.imageScanActionsStash)

    /** D2: the two ways to pick. D7: a direct entry offers [only] its own picker. */
    fun showPickers(only: PickedSource?) {
        clear()
        if (only != PickedSource.FILE) container.addActionButton(text(R.string.sensescan_image_scan_choose_gallery_button), onClick = handlers.pickFromGallery)
        if (only != PickedSource.GALLERY) container.addActionButton(text(R.string.sensescan_image_scan_choose_file_button), onClick = handlers.pickFile)
    }

    /** Several codes: one button per label, then choosing another. */
    fun showCodes(labels: List<String>, onPick: (Int) -> Unit) {
        clear()
        labels.forEachIndexed { index, label -> container.addActionButton(label) { onPick(index) } }
        addChooseAnother(ActionLevel.SECONDARY)
    }

    /** No code to act on: only choosing another image or file, and pasting one. */
    fun showChooseAnother(level: ActionLevel) {
        clear()
        addChooseAnother(level)
    }

    /**
     * A single result's actions in reading order: the primary action (the first of [specs], or Choose
     * another when [content] has none), Read details, the other content actions, the leaflet link, the
     * name button and its confirmation, Accept and go back ([offersUseCode]), Copy, Choose another
     * unless it is the primary action, and Paste from clipboard.
     */
    fun showFor(content: ScannedContent?, specs: List<ResultActionSpec>, offersUseCode: Boolean, onOpenLeaflet: (() -> Unit)?) {
        clear()
        val chooseAnotherIsPrimary = specs.isEmpty() || content?.let(::primaryActionFor) == PrimaryResultAction.SCAN_AGAIN
        val contentButtons = activity.buildContentButtons(specs, firstIsPrimary = !chooseAnotherIsPrimary)
        val chooseAnother = newChooseAnother(if (chooseAnotherIsPrimary) ActionLevel.PRIMARY else ActionLevel.SECONDARY)
        container.placeInOrder(
            buildList {
                if (chooseAnotherIsPrimary) add(chooseAnother) else add(contentButtons.first())
                add(readDetails)
                addAll(if (chooseAnotherIsPrimary) contentButtons else contentButtons.drop(1))
                onOpenLeaflet?.let { add(activity.newLinkButton(text(R.string.sensescan_lookup_leaflet_link), it)) }
                add(nameButtons)
                add(nameStatus)
                if (offersUseCode) add(newButton(R.string.sensescan_use_this_code_button, R.drawable.sensescan_ic_check_22, handlers.useCode))
                add(newButton(R.string.sensescan_image_scan_copy_button, R.drawable.sensescan_ic_copy_22, handlers.copy))
                if (!chooseAnotherIsPrimary) add(chooseAnother)
                add(newPaste())
            },
        )
    }

    /** Empties the actions and sends the views that take part in the ordered ones back to the hidden stash. */
    fun clear() {
        container.removeAllViews()
        listOf(readDetails, nameButtons, nameStatus).forEach { view ->
            if (view.parent !== stash) {
                (view.parent as? ViewGroup)?.removeView(view)
                stash.addView(view)
            }
        }
    }

    private fun addChooseAnother(level: ActionLevel) {
        container.addView(newChooseAnother(level))
        container.addView(newPaste())
    }

    /**
     * One button, not a gallery/file pair: every result screen is walked through by swiping, so
     * each extra button there costs a step on every read, while changing the file costs one
     * extra tap only when the person actually wants another.
     */
    private fun newChooseAnother(level: ActionLevel): Button {
        val icon = if (level == ActionLevel.PRIMARY) R.drawable.sensescan_ic_image_28 else R.drawable.sensescan_ic_image_22
        return when (source()) {
            PickedSource.GALLERY -> newButton(R.string.sensescan_image_scan_choose_another_image_button, icon, handlers.pickFromGallery, level)
            PickedSource.FILE -> newButton(R.string.sensescan_image_scan_choose_another_file_button, icon, handlers.pickFile, level)
            null -> newButton(R.string.sensescan_image_scan_choose_another_button, icon, handlers.showChoices, level)
        }
    }

    private fun newPaste() = newButton(R.string.sensescan_image_scan_paste_button, R.drawable.sensescan_ic_clipboard_22, handlers.paste)

    private fun newButton(label: Int, icon: Int, onClick: () -> Unit, level: ActionLevel = ActionLevel.SECONDARY) =
        activity.newActionButton(text(label), level, icon, onClick)

    private fun text(id: Int) = activity.getString(id)
}
