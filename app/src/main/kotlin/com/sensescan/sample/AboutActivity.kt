package com.sensescan.sample

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.Toolbar
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.sensescan.feedback.capability.DeviceCapabilitiesReporter
import com.sensescan.feedback.haptics.VibrationSettingsProbe
import com.sensescan.ui.R as UiR
import com.sensescan.ui.SenseScanLanguage
import com.sensescan.ui.SenseScanTheme
import com.sensescan.ui.applySystemBarInsets
import com.sensescan.ui.focusHeadingOnFirstEntry
import com.sensescan.ui.openWebLink
import kotlin.math.roundToInt

/**
 * "About": the app name and version, a one-line description, the copyright and licence, the
 * third-party components, a privacy summary and a way to send feedback.
 *
 * Nothing here starts by itself. "Send feedback" opens a draft in the person's mail app
 * through the system chooser, with only the recipient and the subject filled in: nothing is
 * sent. The licence and privacy policy buttons open their page in a Custom Tab (or the browser), on tap.
 *
 * Opts in to SenseScan's language and theme choice like the other sample screens.
 */
class AboutActivity : AppCompatActivity() {

    private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    private lateinit var statusText: TextView
    private var deviceReport: List<String> = emptyList()

    override fun attachBaseContext(newBase: Context) {
        val applied = SenseScanLanguage.wrapAndRemember(newBase)
        appliedLanguage = applied.choice
        super.attachBaseContext(applied.context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedTheme = SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        applySystemBarInsets()
        // The window title is what TalkBack announces when this screen opens. Set in code,
        // not left to the manifest label, so it follows SenseScan's language, not the phone's.
        title = getString(R.string.about_title)

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        supportActionBar?.setDisplayShowTitleEnabled(false)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        labelUpArrow()

        listOf(
            R.id.aboutTitleHeading,
            R.id.aboutLicenseHeading,
            R.id.aboutThirdPartyHeading,
            R.id.aboutPrivacyHeading,
            R.id.aboutContactHeading,
        ).forEach { ViewCompat.setAccessibilityHeading(findViewById<TextView>(it), true) }
        focusHeadingOnFirstEntry(findViewById<TextView>(R.id.aboutTitleHeading), savedInstanceState)

        statusText = findViewById(R.id.aboutStatusText)
        findViewById<TextView>(R.id.versionText).text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        findViewById<TextView>(R.id.contactText).text = getString(R.string.about_contact_text, CONTACT_EMAIL)
        findViewById<Button>(R.id.licenseButton).setOnClickListener { openLicense() }
        findViewById<Button>(R.id.privacyPolicyButton).setOnClickListener { openPrivacyPolicy() }
        findViewById<Button>(R.id.feedbackButton).setOnClickListener { sendFeedback() }
        listOf(R.id.licenseButton, R.id.privacyPolicyButton).forEach { asLink(findViewById<Button>(it)) }
        CollapsibleSection(findViewById(R.id.deviceInfoHeading), findViewById(R.id.deviceInfoRegion)).bind()
        findViewById<Button>(R.id.deviceInfoCopyButton).apply {
            setLabelColouredIcon(UiR.drawable.sensescan_ic_copy_22)
            setOnClickListener { copyDeviceReport() }
        }
    }

    override fun onResume() {
        super.onResume()
        showDeviceReport()
        if (SenseScanLanguage.isStale(appliedLanguage, this) || SenseScanTheme.isStale(appliedTheme, this)) {
            recreate()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /**
     * Makes [button] read as a link: underlined, and announced by TalkBack as "Link" rather
     * than "Button". It stays a real, focusable control with its large touch target.
     */
    private fun asLink(button: Button) {
        button.paintFlags = button.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        ViewCompat.setAccessibilityDelegate(
            button,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.roleDescription = getString(R.string.about_link_role)
                }
            }
        )
    }

    /** Opens the licence text in a Custom Tab; only ever called from the button's tap. */
    private fun openLicense() {
        try {
            openWebLink(this, Uri.parse(LICENSE_URL))
        } catch (notFound: ActivityNotFoundException) {
            say(getString(R.string.about_link_failed))
        }
    }

    /**
     * Opens the published privacy policy in a Custom Tab, in the app's language (the URL is a
     * per-locale string resource); only ever called from the button's tap.
     */
    private fun openPrivacyPolicy() {
        try {
            openWebLink(this, Uri.parse(getString(R.string.about_privacy_policy_url)))
        } catch (notFound: ActivityNotFoundException) {
            say(getString(R.string.about_link_failed))
        }
    }

    /**
     * Opens a mail draft addressed to [CONTACT_EMAIL] with the subject "SenseScan", through
     * the system chooser. Only ever called from the button's tap, and it sends nothing: the
     * person reads the draft and sends it, or not.
     */
    private fun sendFeedback() {
        // Gmail ignores EXTRA_SUBJECT on a SENDTO draft, so the subject also goes in the mailto
        // address itself, which every mail app and webmail reads; the extra stays for the others.
        val subject = getString(R.string.app_name)
        val draft = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$CONTACT_EMAIL?subject=" + Uri.encode(subject)))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
        // The chooser never throws when nothing can handle the draft (it shows the system's
        // empty "no apps" sheet), so ask the package manager first. The manifest's <queries>
        // entry makes this visible on API 30+.
        if (packageManager.queryIntentActivities(draft, 0).isEmpty()) {
            say(getString(R.string.about_no_mail_app, CONTACT_EMAIL))
            return
        }
        try {
            startActivity(Intent.createChooser(draft, getString(R.string.about_feedback_button)))
        } catch (notFound: ActivityNotFoundException) {
            say(getString(R.string.about_no_mail_app, CONTACT_EMAIL))
        }
    }

    /** Rebuilt whenever the screen opens, so plugging in headphones shows up after coming back. */
    private fun showDeviceReport() {
        deviceReport = deviceReportLines(this, DeviceCapabilitiesReporter(applicationContext).gather(), VibrationSettingsProbe(applicationContext).notificationVibration())
        val container = findViewById<LinearLayout>(R.id.deviceInfoLines)
        container.removeAllViews()
        val spacing = (REPORT_LINE_SPACING_DP * resources.displayMetrics.density).roundToInt()
        deviceReport.forEach { line ->
            container.addView(
                TextView(this).apply { text = line },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = spacing },
            )
        }
    }

    /**
     * The same decorative copy icon as the result's «Copiar», painted in the label's enabled colour with a colour
     * filter: a style's drawableTint does not stick to an icon set this way on every phone (see
     * `enabledLabelColouredIcon` in `:ui-android`, which is internal there).
     */
    private fun Button.setLabelColouredIcon(@DrawableRes icon: Int) {
        val colour = textColors.getColorForState(intArrayOf(android.R.attr.state_enabled), textColors.defaultColor)
        val drawable = checkNotNull(AppCompatResources.getDrawable(context, icon)).mutate()
        drawable.colorFilter = PorterDuffColorFilter(colour, PorterDuff.Mode.SRC_IN)
        drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
        setCompoundDrawablesRelative(drawable, null, null, null)
        compoundDrawablePadding = (ICON_LABEL_GAP_DP * resources.displayMetrics.density).roundToInt()
    }

    /** «Copiar informe»: the version, the language and every line, for a bug report. Never logged. */
    private fun copyDeviceReport() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.capability_report_heading), deviceReportText(this, deviceReport)))
        say(getString(R.string.device_info_copied))
    }

    /** Shows [message] under the buttons and announces it, since nothing else on screen changed. */
    private fun say(message: String) {
        statusText.text = message
        statusText.visibility = android.view.View.VISIBLE
        statusText.announceForAccessibility(message)
    }

    private companion object {
        /** The only place the contact address is written; About shows it and the mailto uses it. */
        const val CONTACT_EMAIL = "sensescan.app@gmail.com"
        const val LICENSE_URL = "https://www.apache.org/licenses/LICENSE-2.0"
        const val REPORT_LINE_SPACING_DP = 8

        /** The gap between an icon and its label on a Secondary button (Widget.SenseScan.Button.Secondary). */
        const val ICON_LABEL_GAP_DP = 12
    }
}
