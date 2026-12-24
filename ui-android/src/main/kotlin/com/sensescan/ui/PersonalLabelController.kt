package com.sensescan.ui

import com.sensescan.guidance.result.lookup.personalLabelKeyFor
import com.sensescan.guidance.result.lookup.PersonalLabelSave
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.LabelKeys
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.lookupResultHasNoName

/**
 * The personal label UI both result screens share ([ScanActivity] and [ImageScanActivity]):
 * "Save a name for this product" when a product or medicine code ends with no name to say,
 * "Change name" and "Delete name" when the user already named it, the dialogs behind them, and
 * the confirmation after a save or delete.
 *
 * The screen tells this class what the lookup said ([onLookupResult], [offerSave]) and rebuilds
 * its own result text when [onNameChanged] is called with the new name (or null after a delete,
 * which means the lookup should run again). [buttons] is a container of its own, placed on screen
 * right after the product lookup and before the rest of the details; the buttons in it are
 * replaced by [refreshButtons].
 *
 * Accessibility:
 * - Every dialog is shown through `showWithHeadingTitle`, so its title is a heading.
 * - The field has a visible label tied to it with `labelFor` (not only a hint), takes focus and
 *   shows the keyboard when the dialog opens, and the keyboard's Done action saves.
 * - Save is never disabled. An empty or too long name shows a visible error under the field,
 *   announces it, marks the field invalid for TalkBack and keeps the dialog open.
 * - After a save or delete the confirmation is visible text in [status] until the next code is
 *   read. The button that was pressed disappears, so with TalkBack on, accessibility focus moves
 *   to the top result text ([focusTarget], which now holds the new name) and the confirmation is
 *   announced a moment later without taking focus; with TalkBack off, [speak] says it.
 * - A rotation keeps an open dialog: [dialogState] and [restore] bring it back with the typed text
 *   and any error.
 */
internal class PersonalLabelController(
    private val activity: AppCompatActivity,
    private val store: PersonalLabelStore,
    private val buttons: LinearLayout,
    private val status: TextView,
    private val speak: (String) -> Unit,
    private val onNameChanged: (name: String?) -> Unit,
    /** The screen's top result text: after a save or delete TalkBack's focus goes here, as it now holds the new name. */
    private val focusTarget: () -> View = { status },
    /**
     * Opens the package-text screen for the label key; null when the screen offers no such button.
     * The button follows "Save a name" and shows only while [canReadPackageText] says so.
     */
    private val onReadPackageText: ((key: String) -> Unit)? = null,
    private val canReadPackageText: () -> Boolean = { true },
) {

    private var key: String? = null
    private var name: String? = null
    private var offered = false
    private var dialog: AlertDialog? = null
    private var readTextButton: View? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Reads the open edit dialog's text and error, so a rotation can bring it back; null when none is open. */
    private var editDialogState: (() -> Bundle)? = null

    /** Whether "Save a name" is on offer, to survive a rotation. */
    val saveOffered: Boolean get() = offered && name == null

    /** The confirmation on screen, or null; to survive a rotation. */
    val statusText: String? get() = status.text.toString().takeIf { status.visibility == View.VISIBLE && it.isNotEmpty() }

    /** A new code was read (or none): forget the old one and hide the old confirmation. */
    fun startCode(content: ScannedContent?) {
        key = content?.let(::personalLabelKeyFor)
        name = null
        offered = false
        hideStatus()
        refreshButtons()
    }

    /**
     * Binds the controller to a label [key] given directly (the package-text screen knows the key,
     * not the content). No buttons are shown; the screen opens the dialog with [showSaveDialog].
     */
    fun startKey(key: String?) {
        this.key = key
        name = null
        offered = false
        hideStatus()
    }

    /**
     * Opens the same save-name dialog "Save a name" opens, with [prefill] already in the field,
     * editable. Nothing is saved until the user confirms; the store checks the name as always
     * (empty or over 80 characters keeps the dialog open with the error under the field).
     */
    fun showSaveDialog(prefill: String) {
        val digits = key ?: return
        showEditDialog(digits, prefill)
    }

    /** Brings back, after a rotation, the dialog that was open for [key] (see [dialogState]). */
    fun restoreKey(key: String?, dialogState: Bundle?) {
        this.key = key
        name = null
        offered = false
        reopenDialog(dialogState)
    }

    /** Rebuilds the state a rotation lost for [content]: the label comes from the store again. */
    fun restore(content: ScannedContent?, saveOffered: Boolean, statusText: String?, dialogState: Bundle? = null) {
        key = content?.let(::personalLabelKeyFor)
        name = key?.let(store::get)
        offered = saveOffered
        if (statusText != null) showStatusText(statusText, announce = false)
        refreshButtons()
        reopenDialog(dialogState)
    }

    /**
     * What a rotation needs to bring back the dialog that is open: which one, the typed text and the
     * error under the field. Null when no dialog is open. Pass it to [restore].
     */
    fun dialogState(): Bundle? {
        dialog?.takeIf { it.isShowing } ?: return null
        return editDialogState?.invoke() ?: Bundle().apply { putString(DIALOG_KIND, DIALOG_DELETE) }
    }

    private fun reopenDialog(state: Bundle?) {
        val digits = key ?: return
        when (state?.getString(DIALOG_KIND)) {
            DIALOG_EDIT -> showEditDialog(digits, state.getString(DIALOG_TEXT).orEmpty(), state.getString(DIALOG_ERROR))
            DIALOG_DELETE -> if (name != null) showDeleteDialog(digits)
        }
    }

    /** The lookup (or a saved label) answered: offer a name when [result] leaves none to say. */
    fun onLookupResult(result: ProductLookupResult) {
        name = (result as? ProductLookupResult.PersonalLabel)?.name
        offered = lookupResultHasNoName(result)
        refreshButtons()
    }

    /** Nothing was looked up (lookup off with nothing saved, or a medicine that is never looked up). */
    fun offerSave() {
        offered = true
        refreshButtons()
    }

    /** Puts the buttons that fit the current state in [buttons], replacing earlier ones. */
    fun refreshButtons() {
        buttons.removeAllViews()
        readTextButton = null
        val digits = key ?: return
        val saved = name
        if (saved != null) {
            buttons.addActionButton(activity.getString(R.string.sensescan_label_change_button), icon = R.drawable.sensescan_ic_tag_22) { showEditDialog(digits, saved) }
            buttons.addActionButton(activity.getString(R.string.sensescan_label_delete_button), icon = R.drawable.sensescan_ic_trash_22) { showDeleteDialog(digits) }
        } else if (offered) {
            buttons.addActionButton(activity.getString(R.string.sensescan_label_save_button), icon = R.drawable.sensescan_ic_tag_22) { showEditDialog(digits, "") }
            val open = onReadPackageText
            if (open != null && canReadPackageText()) {
                buttons.addActionButton(activity.getString(R.string.sensescan_label_read_text_button), icon = R.drawable.sensescan_ic_scan_text_22) { open(digits) }
                readTextButton = buttons.getChildAt(buttons.childCount - 1)
            }
        }
    }

    /** The package-text screen closed with a saved name: show and say "Name saved" and refresh, as after the dialog's save. */
    fun onPackageTextSaved(savedName: String?) {
        val digits = key ?: return
        val saved = store.get(digits) ?: savedName?.takeIf { it.isNotBlank() } ?: return
        name = saved
        offered = false
        showStatusText(activity.resources.wordingText(LabelKeys.saved), announce = true)
        onNameChanged(saved)
    }

    /** The package-text screen closed without saving: nothing changes and TalkBack's focus goes back to its button. */
    fun onPackageTextCancelled() {
        val target = readTextButton ?: return
        handler.post {
            target.requestFocus()
            target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    /** Closes a dialog still open, so it never outlives its screen. */
    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }

    private fun showEditDialog(digits: String, current: String, restoredError: String? = null) {
        val body = LayoutInflater.from(activity).inflate(R.layout.sensescan_dialog_personal_label, null)
        val field = body.findViewById<EditText>(R.id.personalLabelField)
        val error = body.findViewById<TextView>(R.id.personalLabelFieldError)
        field.setText(current)
        field.setSelection(field.text.length)
        var shownError: String? = restoredError
        if (restoredError != null) {
            error.text = restoredError
            error.visibility = View.VISIBLE
        }
        editDialogState = {
            Bundle().apply {
                putString(DIALOG_KIND, DIALOG_EDIT)
                putString(DIALOG_TEXT, field.text.toString())
                putString(DIALOG_ERROR, shownError)
            }
        }
        ViewCompat.setAccessibilityDelegate(
            field,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    shownError?.let {
                        info.isContentInvalid = true
                        info.error = it
                    }
                }
            },
        )
        field.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (shownError != null) {
                        shownError = null
                        error.visibility = View.GONE
                    }
                }
            },
        )

        val shown = AlertDialog.Builder(activity)
            .setTitle(R.string.sensescan_label_dialog_title)
            .setView(body)
            .setPositiveButton(R.string.sensescan_label_save, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener {
                dialog = null
                editDialogState = null
            }
            .showWithHeadingTitle()
        dialog = shown

        // Save must not close the dialog when the name is refused, so its click is taken over
        // here; Done on the keyboard does the same thing.
        val trySave = {
            when (val outcome = store.put(digits, field.text.toString())) {
                PersonalLabelSave.SAVED -> {
                    shown.dismiss()
                    name = store.get(digits)
                    offered = false
                    showStatusText(activity.resources.wordingText(LabelKeys.saved), announce = true)
                    onNameChanged(name)
                }
                PersonalLabelSave.EMPTY, PersonalLabelSave.TOO_LONG, PersonalLabelSave.FAILED -> {
                    // A failed write is shown like a refused name: nothing was saved, so the dialog
                    // stays open to try again and "Name saved" is never said.
                    val message = activity.resources.wordingText(
                        when (outcome) {
                            PersonalLabelSave.EMPTY -> LabelKeys.errorEmpty
                            PersonalLabelSave.TOO_LONG -> LabelKeys.errorTooLong
                            else -> LabelKeys.errorSaveFailed
                        },
                    )
                    shownError = message
                    error.text = message
                    error.visibility = View.VISIBLE
                    // The dialog keeps TalkBack's focus on Save, so the error is announced; the
                    // field also reports it as invalid when it is explored.
                    error.announceForAccessibility(message)
                    field.requestFocus()
                }
            }
        }
        shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { trySave() }
        field.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                trySave()
                true
            } else {
                false
            }
        }
        showKeyboardFor(shown, field)
    }

    /** Focus on the field and the keyboard up, which a dialog with a custom view does not do by itself. */
    private fun showKeyboardFor(shown: AlertDialog, field: EditText) {
        shown.window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        field.requestFocus()
        field.post {
            val manager = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            manager.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun showDeleteDialog(digits: String) {
        dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.sensescan_label_delete_title)
            .setMessage(R.string.sensescan_label_delete_message)
            .setPositiveButton(R.string.sensescan_lookup_clear_confirm_delete) { _, _ ->
                if (store.delete(digits)) {
                    name = null
                    offered = false
                    showStatusText(activity.resources.wordingText(LabelKeys.deleted), announce = true)
                    onNameChanged(null)
                } else {
                    // Still saved: say so, visibly and aloud, and leave the result as it was.
                    showStatusText(activity.resources.wordingText(LabelKeys.errorDeleteFailed), announce = true, moveFocus = false)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener {
                dialog = null
                editDialogState = null
            }
            .showWithHeadingTitle()
    }

    private fun hideStatus() {
        status.text = ""
        status.visibility = View.GONE
    }

    private fun showStatusText(text: String, announce: Boolean, moveFocus: Boolean = true) {
        status.text = text
        status.visibility = View.VISIBLE
        if (!announce) return
        if (touchExplorationOn()) {
            // The pressed button is gone, so TalkBack's focus would be lost: put it on the top
            // result text, which now holds the new name. The confirmation is announced a moment
            // later (so it follows that reading) and never takes focus itself.
            if (moveFocus) {
                val target = focusTarget()
                handler.post { target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
            }
            handler.postDelayed({ announce(text) }, ANNOUNCE_DELAY_MILLIS)
        } else {
            speak(text)
        }
    }

    private companion object {
        const val ANNOUNCE_DELAY_MILLIS = 600L
        const val DIALOG_KIND = "kind"
        const val DIALOG_EDIT = "edit"
        const val DIALOG_DELETE = "delete"
        const val DIALOG_TEXT = "text"
        const val DIALOG_ERROR = "error"
    }

    /** Sends [text] as an accessibility announcement straight to the manager, so no view has to own it or have focus. */
    private fun announce(text: String) {
        val manager = activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        if (!manager.isEnabled) return
        @Suppress("DEPRECATION")
        val event = android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_ANNOUNCEMENT)
        event.text.add(text)
        event.className = javaClass.name
        event.packageName = activity.packageName
        manager.sendAccessibilityEvent(event)
    }

    private fun touchExplorationOn(): Boolean {
        val manager = activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.isEnabled && manager.isTouchExplorationEnabled
    }
}
