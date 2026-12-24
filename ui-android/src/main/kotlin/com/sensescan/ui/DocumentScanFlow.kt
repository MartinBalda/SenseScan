package com.sensescan.ui

import android.content.Context
import android.net.Uri
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.sensescan.guidance.wording.DocumentKeys
import com.sensescan.scanner.BitmapCodeScanner
import com.sensescan.scanner.document.DocumentCodeScanner
import com.sensescan.scanner.document.DocumentProgress
import com.sensescan.scanner.document.DocumentReader
import com.sensescan.scanner.document.DocumentScanOutcome
import com.sensescan.scanner.document.DocumentScanRunner
import com.sensescan.scanner.document.DocumentSource
import java.io.File

/** What [DocumentScanFlow] runs on: the background runner and how a picked [Uri] becomes a source. Injectable for tests. */
internal class DocumentScanEngine(
    val runner: DocumentScanRunner,
    val sourceFor: (Uri) -> DocumentSource,
)

/** The shipped engine: the reader over the app cache, scanning each page with [scanner]. */
internal fun defaultDocumentScanEngine(context: Context, scanner: BitmapCodeScanner): DocumentScanEngine =
    DocumentScanEngine(
        runner = DocumentScanRunner(DocumentCodeScanner(DocumentReader(File(context.cacheDir, DOCUMENT_CACHE_FOLDER)), scanner)),
        sourceFor = { uri -> DocumentSource.fromUri(context, uri) },
    )

private const val DOCUMENT_CACHE_FOLDER = "documents"

/**
 * Reading a document from [ImageScanActivity]: a modal progress dialog (heading title, a
 * visible message that is also a polite live region, Cancel) mirroring [PdfLinkFlow], over
 * a [DocumentScanRunner] that works off the main thread.
 *
 * The dialog's message is the one status line: "Opening the document…", then
 * "Reading page 3 of 12" for each item. Cancel (or Back) stops the work and tells the
 * screen through [onCancelled]; a finished read is handed over through [onFinished]. A run
 * that was cancelled, replaced or [destroy]ed never reports anything, so a late answer
 * cannot reach a screen that moved on. Nothing is retained across a configuration change:
 * the screen starts the read again on its new instance.
 */
internal class DocumentScanFlow(
    private val activity: AppCompatActivity,
    private val engine: DocumentScanEngine,
    private val onFinished: (DocumentScanOutcome) -> Unit,
    private val onCancelled: () -> Unit,
) {

    private var dialog: AlertDialog? = null
    private var currentRun = 0
    private var destroyed = false

    /** How a picked [uri] becomes a [DocumentSource]; the screen asks it for the file's name and type. */
    fun sourceFor(uri: Uri): DocumentSource = engine.sourceFor(uri)

    /** Starts reading [source], replacing any read in flight. */
    fun start(source: DocumentSource) {
        if (destroyed) return
        val run = ++currentRun
        showProgress(run)
        engine.runner.start(
            source,
            onProgress = { progress -> if (isCurrent(run)) showProgressText(progress) },
            onOutcome = { outcome ->
                if (isCurrent(run)) {
                    closeDialog()
                    if (outcome is DocumentScanOutcome.Cancelled) onCancelled() else onFinished(outcome)
                }
            },
        )
    }

    /** The person's Cancel: stops the work, closes the dialog and tells the screen. */
    fun cancel() {
        if (destroyed || dialog == null) return
        currentRun++
        engine.runner.cancel()
        closeDialog()
        onCancelled()
    }

    /** For the screen's `onDestroy`: stops the work without telling anyone, closes the dialog, frees the worker. */
    fun destroy() {
        destroyed = true
        currentRun++
        closeDialog()
        engine.runner.close()
    }

    private fun isCurrent(run: Int) = !destroyed && run == currentRun && !activity.isFinishing && !activity.isDestroyed

    private fun showProgress(run: Int) {
        closeDialog()
        dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.sensescan_document_progress_title)
            .setMessage(activity.resources.wordingText(DocumentKeys.progressOpening))
            .setNegativeButton(R.string.sensescan_open_link_dialog_cancel) { _, _ -> if (run == currentRun) cancel() }
            .setOnCancelListener { if (run == currentRun) cancel() }
            .showWithHeadingTitle()
            .also { shown ->
                shown.setCanceledOnTouchOutside(false)
                // The message is the visible status; as a polite live region TalkBack also says each change.
                shown.findViewById<TextView>(android.R.id.message)?.accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
            }
    }

    private fun showProgressText(progress: DocumentProgress) {
        dialog?.setMessage(documentProgressText(activity.resources, progress))
    }

    private fun closeDialog() {
        dialog?.dismiss()
        dialog = null
    }
}
