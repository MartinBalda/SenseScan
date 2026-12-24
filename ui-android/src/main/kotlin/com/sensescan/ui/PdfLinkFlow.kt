package com.sensescan.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.sensescan.guidance.wording.PdfStatusKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.ui.links.HttpUrlConnectionLinkTransport
import com.sensescan.ui.links.LinkTarget
import com.sensescan.ui.links.LinkTargetProbe
import com.sensescan.ui.links.MAX_PDF_BYTES
import com.sensescan.ui.links.PdfDownloadResult
import com.sensescan.ui.links.PdfSource
import com.sensescan.ui.links.canSaveToDownloads
import com.sensescan.ui.links.downloadPdf
import com.sensescan.ui.links.pdfContentUri
import com.sensescan.ui.lookup.productLookupUserAgent
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What "Open" does in the open-link dialog, for [ScanActivity] and [ImageScanActivity]:
 * asks the server what the link finally leads to and, when it is a PDF, downloads it inside
 * the app and hands it to the installed PDF reader. Anything else (a page, an unknown or
 * failed answer) goes to [openInBrowser], exactly as before this flow existed.
 *
 * The person is never left without feedback. A modal dialog with a heading title carries one
 * status line at a time ("Checking the link…", "The link leads to a PDF document.
 * Downloading…", "PDF downloaded. Opening…"); that line is the visible text and, as a polite
 * live region, what TalkBack announces; Cancel stops the work. Failures and the missing
 * reader end in a dialog whose message says what happened and whose buttons offer the way
 * out: "Open in browser" (a link, so announced as one) and, from API 29, "Save to Downloads".
 *
 * The network work runs on [backgroundExecutor]; every screen change goes through
 * [mainThreadPoster] and is dropped when the flow has since been cancelled, replaced by a
 * newer [open], or [destroy]ed, so a late answer never touches a dead screen. Both are
 * injectable so a JVM test needs neither a socket nor a real looper.
 */
internal class PdfLinkFlow(
    private val activity: AppCompatActivity,
    private val openInBrowser: (String) -> Unit,
    private val transport: HttpUrlConnectionLinkTransport =
        HttpUrlConnectionLinkTransport(productLookupUserAgent(activity.applicationContext)),
    private val probe: (String) -> LinkTarget = LinkTargetProbe(transport, onFailure = ::logProbeFailure)::probe,
    private val source: PdfSource = transport,
    private val contentUriFor: (File) -> Uri = { file -> pdfContentUri(activity, file) },
    private val saveToDownloads: (File) -> Boolean = { file ->
        canSaveToDownloads() && com.sensescan.ui.links.saveToDownloads(activity.applicationContext, file)
    },
    private val backgroundExecutor: Executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pdf-link").apply { isDaemon = true }
    },
    private val mainThreadPoster: (Runnable) -> Unit = { runnable -> Handler(Looper.getMainLooper()).post(runnable) },
) {

    private val cacheDirectory = File(activity.cacheDir, PDF_CACHE_FOLDER)
    private var dialog: AlertDialog? = null
    private var currentRun = 0
    private var cancelFlag = AtomicBoolean(false)
    private var destroyed = false

    /** Starts the flow for [url] (the address the person confirmed), replacing any earlier one. */
    fun open(url: String) {
        val run = startRun()
        showProgress(R.string.sensescan_pdf_title_checking, PdfStatusKeys.checking)
        val cancelled = cancelFlag
        runInBackground {
            when (val target = probe(url)) {
                is LinkTarget.Pdf -> {
                    // Cancelled or replaced while the link was being checked: no download at all.
                    if (cancelled.get()) return@runInBackground
                    post(run) { updateProgress(R.string.sensescan_pdf_title, PdfStatusKeys.downloading) }
                    val result = downloadPdf(source, target.finalUrl, cacheDirectory, isCancelled = { cancelled.get() })
                    post(run) { onDownloaded(run, url, result) }
                }
                LinkTarget.Other, LinkTarget.Unknown -> post(run) {
                    closeDialog()
                    openInBrowser(url)
                }
            }
        }
    }

    /** Stops the work in flight and closes the dialog; late answers are dropped. */
    fun cancel() {
        currentRun++
        cancelFlag.set(true)
        closeDialog()
    }

    /** For the screen's `onDestroy`: [cancel], and release the worker thread. */
    fun destroy() {
        destroyed = true
        cancel()
        (backgroundExecutor as? ExecutorService)?.shutdownNow()
    }

    private fun startRun(): Int {
        cancelFlag.set(true)
        cancelFlag = AtomicBoolean(false)
        return ++currentRun
    }

    private fun runInBackground(work: () -> Unit) {
        try {
            backgroundExecutor.execute(work)
        } catch (rejected: RejectedExecutionException) {
            // destroy() already happened: nothing is on screen to answer to.
        }
    }

    /** Runs [action] on the main thread unless [run] is no longer the current one. */
    private fun post(run: Int, action: () -> Unit) {
        mainThreadPoster(
            Runnable {
                if (!destroyed && run == currentRun && !activity.isFinishing && !activity.isDestroyed) action()
            },
        )
    }

    private fun onDownloaded(run: Int, url: String, result: PdfDownloadResult) {
        when (result) {
            is PdfDownloadResult.Done -> {
                // The line is shown (and announced) before the reader takes over the screen.
                updateProgress(R.string.sensescan_pdf_title, PdfStatusKeys.opening)
                post(run) { openInReader(url, result.file) }
            }
            PdfDownloadResult.TooLarge -> showResult(
                activity.resources.wordingText(PdfStatusKeys.tooLarge, MAX_PDF_BYTES / BYTES_PER_MEGABYTE),
                url,
                null,
            )
            PdfDownloadResult.Failed -> showResult(activity.resources.wordingText(PdfStatusKeys.downloadFailed), url, null)
            PdfDownloadResult.Cancelled -> closeDialog()
        }
    }

    private fun openInReader(url: String, file: File) {
        val intent = try {
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(contentUriFor(file), PDF_MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (error: IllegalArgumentException) {
            showResult(activity.resources.wordingText(PdfStatusKeys.downloadFailed), url, null)
            return
        }
        try {
            activity.startActivity(intent)
            closeDialog()
        } catch (error: ActivityNotFoundException) {
            showResult(activity.resources.wordingText(PdfStatusKeys.noReader), url, file)
        }
    }

    // -- Dialogs -----------------------------------------------------------------------

    private fun showProgress(titleRes: Int, message: PhraseKey) {
        closeDialog()
        val run = currentRun
        dialog = AlertDialog.Builder(activity)
            .setTitle(titleRes)
            .setMessage(activity.resources.wordingText(message))
            .setNegativeButton(R.string.sensescan_open_link_dialog_cancel) { _, _ -> cancelIfCurrent(run) }
            .setOnCancelListener { cancelIfCurrent(run) }
            .showWithHeadingTitle()
            .also { announceMessageChanges(it) }
    }

    private fun updateProgress(titleRes: Int, message: PhraseKey) {
        dialog?.apply {
            setTitle(titleRes)
            setMessage(activity.resources.wordingText(message))
        }
    }

    /**
     * The ending dialog: [message] says what happened; "Open in browser" retries the
     * original address the usual way, "Save to Downloads" (API 29+, only with a [file] to
     * save) keeps the PDF, and "Close" leaves.
     */
    private fun showResult(message: String, url: String, file: File?) {
        closeDialog()
        val run = currentRun
        val builder = AlertDialog.Builder(activity)
            .setTitle(R.string.sensescan_pdf_title)
            .setMessage(message)
            .setNeutralButton(R.string.sensescan_pdf_open_browser) { _, _ -> openInBrowser(url) }
            .setNegativeButton(R.string.sensescan_pdf_close, null)
        if (file != null && canSaveToDownloads()) {
            builder.setPositiveButton(R.string.sensescan_pdf_save_downloads) { _, _ -> save(run, url, file) }
        }
        dialog = builder.showWithHeadingTitle().also { shown ->
            announceMessageChanges(shown)
            shown.getButton(AlertDialog.BUTTON_NEUTRAL)?.let { asLink(it) }
        }
    }

    private fun save(run: Int, url: String, file: File) {
        runInBackground {
            val saved = saveToDownloads(file)
            post(run) {
                if (saved) showSaved() else showResult(activity.resources.wordingText(PdfStatusKeys.saveFailed), url, null)
            }
        }
    }

    private fun showSaved() {
        closeDialog()
        dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.sensescan_pdf_title)
            .setMessage(activity.resources.wordingText(PdfStatusKeys.saved))
            .setNegativeButton(R.string.sensescan_pdf_close, null)
            .showWithHeadingTitle()
            .also { announceMessageChanges(it) }
    }

    private fun cancelIfCurrent(run: Int) {
        if (run == currentRun) cancel()
    }

    private fun closeDialog() {
        dialog?.dismiss()
        dialog = null
    }

    /** The message is the visible status; as a polite live region TalkBack also says each change. */
    private fun announceMessageChanges(shown: AlertDialog) {
        shown.findViewById<TextView>(android.R.id.message)?.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    /** Reads as a link (underlined, announced "Link"/"Enlace"): it opens a web page. Still a focusable control. */
    private fun asLink(button: Button) {
        button.paintFlags = button.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        ViewCompat.setAccessibilityDelegate(
            button,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.roleDescription = activity.getString(R.string.sensescan_pdf_link_role)
                }
            },
        )
    }

    private companion object {
        const val LOG_TAG = "PdfLinkFlow"
        const val BYTES_PER_MEGABYTE = 1024L * 1024
        const val PDF_CACHE_FOLDER = "pdf"
        const val PDF_MIME_TYPE = "application/pdf"
    }
}

/** Logs a failed link check with the host and the kind of failure only, never the path, query or message. */
private fun logProbeFailure(host: String?, error: Exception) {
    Log.w("PdfLinkFlow", "link check failed: host=${host ?: "?"} error=${error.javaClass.simpleName}")
}
