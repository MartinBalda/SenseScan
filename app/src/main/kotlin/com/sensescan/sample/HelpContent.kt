package com.sensescan.sample

import android.content.res.Resources
import androidx.annotation.StringRes
import com.sensescan.guidance.content.midSentence
import com.sensescan.guidance.wording.DetailKeys
import com.sensescan.guidance.wording.FormatKeys
import com.sensescan.guidance.wording.GuideKeys
import com.sensescan.guidance.wording.ImageOutcomeKeys
import com.sensescan.guidance.wording.LabelKeys
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.NoticeKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.ui.R as UiR
import com.sensescan.ui.wordingQuantityText
import com.sensescan.ui.wordingText

/** One value that fills a `%N$s` placeholder of a guide paragraph, read from the app's own resources. */
internal typealias GuideArg = (Resources) -> Any

/** One item of a guide section, after its heading. */
internal sealed interface GuideItem {
    /** One short paragraph: [text] with each placeholder filled by the matching [args] entry. */
    class Paragraph(@param:StringRes val text: Int, val args: List<GuideArg> = emptyList()) : GuideItem

    /** The button that opens the practice screen. */
    data object PracticeButton : GuideItem
}

/** The stable id of each guide topic, in the order the guide shows them. */
internal enum class GuideTopic {
    CAMERA,
    MULTIPLE_CODES,
    IMAGE_OR_FILE,
    RESULT,
    LINK_WARNINGS,
    PRODUCTS,
    CODE_TYPES_AND_PAYMENTS,
    ACTIONS,
    SETTINGS,
    ACCESSIBILITY_TIPS,
}

internal class GuideSection(val topic: GuideTopic, @param:StringRes val heading: Int, val items: List<GuideItem>)

// What fills a placeholder. Every on-screen label, spoken phrase and warning the guide
// quotes is read from the string the app itself shows or speaks, in the language the guide
// is shown in, so the guide cannot quote a label the app does not have.

/** The app's own string, as is. */
private fun text(@StringRes id: Int): GuideArg = { it.getString(id) }

/** A catalog phrase the app speaks, as is, in the language the guide is shown in. */
private fun text(key: PhraseKey): GuideArg = { it.wordingText(key) }

/**
 * A live guidance cue as the voice says it, in the language the guide is shown in:
 * `wordingText` resolves the language through the same resources as the guide's own
 * strings, so a Spanish guide quotes the Spanish cue.
 */
private fun cue(key: PhraseKey): GuideArg = { res -> res.wordingText(key) }

/** A switch's name: its string up to the first full stop ("Search ping. Soft sound while ..."). */
private fun name(@StringRes id: Int): GuideArg = { it.getString(id).substringBefore('.') }

/** The words a catalog clause adds to a sentence (", expires %1$s" gives "expires"). */
private fun clause(key: PhraseKey): GuideArg = { it.wordingText(key, "").trim().trimStart(',').trim() }

/** The label of a "Label: value" string ("Last result: %1$s" gives "Last result"). */
private fun label(@StringRes id: Int): GuideArg = { it.getString(id, "").substringBefore(':') }

/** The label of a "Label: value" catalog phrase, as [label] gives it for an app string. */
private fun label(key: PhraseKey): GuideArg = { it.wordingText(key, "").substringBefore(':') }

/** A format name as it reads at the end of a sentence ("QR code", "código QR"). */
private fun midFormat(res: Resources, key: PhraseKey): String = midSentence(res.wordingText(key))

/** "<sentence>, <format>", the way the scan result is announced. */
private fun announced(sentence: PhraseKey, vararg values: String): GuideArg = { res ->
    res.wordingText(
        ResultKeys.withFormat,
        res.wordingText(sentence, *values),
        midFormat(res, FormatKeys.qrCode),
    )
}

private fun midFormatName(key: PhraseKey): GuideArg = { midFormat(it, key) }

private val linkExample = announced(ResultKeys.linkSecure, "example.com")
private val wifiExample = announced(ResultKeys.wifiSecured, "Home")

private fun p(@StringRes text: Int, vararg args: GuideArg) = GuideItem.Paragraph(text, args.toList())

/** The seven sections of the guide, in order. */

/** The ten topics of the guide, in order. */
internal fun guideSections(): List<GuideSection> = listOf(
    GuideSection(
        GuideTopic.CAMERA,
        R.string.help_s1_heading,
        listOf(
            p(R.string.help_s1_p1, text(R.string.live_guidance_button)),
            p(R.string.help_s1_p2),
            p(R.string.help_s1_p3),
            p(R.string.help_s1_p4),
            p(R.string.help_s1_p5),
            p(R.string.help_s1_p6, text(UiR.string.sensescan_channel_settings_button)),
            p(
                R.string.help_s1_p7,
                cue(GuideKeys.codeFound),
                cue(GuideKeys.holdStill),
                cue(GuideKeys.scanned),
                cue(GuideKeys.codeLost),
                cue(GuideKeys.torchOn),
            ),
            p(
                R.string.help_s1_p8,
                cue(GuideKeys.directionLeft),
                cue(GuideKeys.directionRight),
                cue(GuideKeys.directionUp),
                cue(GuideKeys.directionDown),
                cue(GuideKeys.directionCloser),
            ),
            p(R.string.help_s1_p8_phone),
            p(R.string.help_s1_p9, cue(GuideKeys.holdStill)),
            p(R.string.help_s1_p10, cue(GuideKeys.tooClose)),
            p(R.string.help_s1_p11, cue(GuideKeys.codeUnreadable)),
            p(R.string.help_s1_p12, text(NoticeKeys.firstTime)),
            p(
                R.string.help_s1_p13,
                text(UiR.string.sensescan_torch_switch),
                text(UiR.string.sensescan_sounds_switch),
                text(UiR.string.sensescan_channel_settings_button),
            ),
            p(R.string.help_s1_p14, text(NoticeKeys.zoomIn)),
            p(
                R.string.help_s1_p15,
                text(NoticeKeys.volumeZero),
                text(NoticeKeys.volumeLow),
                text(UiR.string.sensescan_audio_channel_media),
                text(UiR.string.sensescan_audio_channel_section_heading),
            ),
            p(R.string.help_practice_hint),
            GuideItem.PracticeButton,
        ),
    ),
    GuideSection(
        GuideTopic.MULTIPLE_CODES,
        R.string.help_s2_heading,
        listOf(
            p(R.string.help_s2_p1),
            p(R.string.help_s2_p2),
            p(R.string.help_s2_p3, text(UiR.string.sensescan_scan_again_button)),
            p(R.string.help_s2_p4),
            p(
                R.string.help_s2_p5,
                { it.wordingQuantityText(OutcomeKeys.multipleFound, SEVERAL_EXAMPLE, SEVERAL_EXAMPLE) },
                linkExample,
            ),
            p(
                R.string.help_s2_p6,
                text(UiR.string.sensescan_use_this_code_button),
                text(UiR.string.sensescan_image_scan_choose_another_button),
            ),
        ),
    ),
    GuideSection(
        GuideTopic.IMAGE_OR_FILE,
        R.string.help_s3_heading,
        listOf(
            p(R.string.help_s3_p1),
            p(
                R.string.help_s3_p2,
                text(UiR.string.sensescan_read_from_image_button),
                text(UiR.string.sensescan_image_scan_choose_gallery_button),
                text(UiR.string.sensescan_image_scan_choose_file_button),
            ),
            p(R.string.help_s3_p7),
            p(R.string.help_s3_p3, text(R.string.share_image_activity_label)),
            p(
                R.string.help_s3_p4,
                text(UiR.string.sensescan_image_scan_copy_button),
                text(UiR.string.sensescan_use_this_code_button),
            ),
            p(
                R.string.help_s3_p5,
                text(UiR.string.sensescan_read_from_clipboard_button),
                text(UiR.string.sensescan_image_scan_paste_button),
                text(ImageOutcomeKeys.noClipboardImage),
            ),
            p(
                R.string.help_s3_p6,
                text(ImageOutcomeKeys.noCode),
                text(UiR.string.sensescan_image_scan_choose_another_button),
                text(ImageOutcomeKeys.openFailed),
            ),
        ),
    ),
    GuideSection(
        GuideTopic.RESULT,
        R.string.help_s4_heading,
        listOf(
            p(R.string.help_s4_p1, linkExample, wifiExample),
            p(
                R.string.help_s4_p2,
                midFormatName(FormatKeys.qrCode),
                midFormatName(FormatKeys.ean13),
            ),
            p(R.string.help_s4_p3),
            p(
                R.string.help_s4_p6,
                text(UiR.string.sensescan_content_details_heading),
                text(DetailKeys.domain),
                text(DetailKeys.warning),
                text(DetailKeys.address),
            ),
            p(
                R.string.help_s4_p25,
                text(UiR.string.sensescan_read_details_button),
                text(UiR.string.sensescan_read_details_switch),
            ),
            p(
                R.string.help_s4_p9,
                text(UiR.string.sensescan_use_this_code_button),
                label(R.string.last_result_description),
                label(R.string.last_result_warning),
                text(UiR.string.sensescan_scan_again_button),
            ),
        ),
    ),
    GuideSection(
        GuideTopic.LINK_WARNINGS,
        R.string.help_s4_link_warnings_heading,
        listOf(
            p(
                R.string.help_s4_p4,
                { it.wordingText(ResultKeys.withWarnings, "", "").substringAfter(". ").trim() },
                text(DetailKeys.warning),
            ),
            p(R.string.help_s4_w1, text(LinkWarningKeys.notHttps)),
            p(R.string.help_s4_w2, text(LinkWarningKeys.ipAddress)),
            p(R.string.help_s4_w3, text(LinkWarningKeys.punycode)),
            p(R.string.help_s4_w4, text(LinkWarningKeys.userInfo)),
            p(R.string.help_s4_w5, text(LinkWarningKeys.unusualPort)),
            p(
                R.string.help_s4_w6,
                { it.wordingText(LinkWarningKeys.embeddedDomain, EMBEDDED_DOMAIN_EXAMPLE) },
            ),
            p(
                R.string.help_s4_w7,
                { it.wordingText(LinkWarningKeys.lookalikeBrand, LOOKALIKE_BRAND_EXAMPLE) },
            ),
            p(R.string.help_s4_p5),
        ),
    ),
    GuideSection(
        GuideTopic.PRODUCTS,
        R.string.help_s4_products_heading,
        listOf(
            p(
                R.string.help_s4_p8,
                text(LookupKeys.sourceFood),
                text(LookupKeys.notFound),
                text(LookupKeys.noConnection),
            ),
            p(R.string.help_s4_p17, text(LookupKeys.serviceUnavailable)),
            p(
                R.string.help_s4_p18,
                text(UiR.string.sensescan_lookup_leaflet_link),
                text(LookupKeys.medicineNotFound),
            ),
            p(R.string.help_s4_p10, text(UiR.string.sensescan_lookup_clear_button)),
            p(
                R.string.help_s4_p19,
                text(UiR.string.sensescan_label_save_button),
                label(LabelKeys.spoken),
                text(UiR.string.sensescan_label_change_button),
                text(UiR.string.sensescan_label_delete_button),
                text(UiR.string.sensescan_lookup_clear_button),
            ),
            p(
                R.string.help_s4_p20,
                text(UiR.string.sensescan_label_read_text_button),
                text(UiR.string.sensescan_package_text_use_button),
            ),
            p(R.string.help_s4_p21),
            p(R.string.help_s4_p24),
        ),
    ),
    GuideSection(
        GuideTopic.CODE_TYPES_AND_PAYMENTS,
        R.string.help_s4_code_types_heading,
        listOf(
            p(
                R.string.help_s4_p7,
                text(ResultKeys.gs1Product),
                clause(ResultKeys.gs1Expires),
                clause(ResultKeys.gs1Expired),
                clause(ResultKeys.gs1BestBefore),
                clause(ResultKeys.gs1Batch),
            ),
            p(R.string.help_s4_p7b),
            p(R.string.help_s4_p11, text(ResultKeys.dniType)),
            p(R.string.help_s4_p12, text(ResultKeys.noteTextBarcode)),
            p(R.string.help_s4_p12b, text(ResultKeys.noteItfPayment)),
            p(R.string.help_s4_p13),
            p(R.string.help_s4_p14, text(ResultKeys.driverLicenseType)),
            p(R.string.help_s4_p14b, text(ResultKeys.healthCardType)),
            p(R.string.help_s4_p14c, text(ResultKeys.italianTaxCode)),
            p(R.string.help_s4_p14d, text(ResultKeys.transportTicketType)),
            p(R.string.help_s4_p14e, text(ResultKeys.twoFactorPlain), text(UiR.string.sensescan_action_show_two_factor_secret)),
            p(R.string.help_s4_p14f),
            p(R.string.help_s4_p15),
            p(R.string.help_s4_p22, text(OutcomeKeys.paymentNotice)),
            p(R.string.help_s4_p23),
            p(R.string.help_s4_p23b),
            p(R.string.help_s4_p23c),
            p(R.string.help_s4_p23d),
            p(R.string.help_s4_p16, text(UiR.string.sensescan_action_open_link)),
        ),
    ),
    GuideSection(
        GuideTopic.ACTIONS,
        R.string.help_s5_heading,
        listOf(
            p(R.string.help_s5_p1),
            p(
                R.string.help_s5_p2,
                text(UiR.string.sensescan_action_open_link),
                { it.getString(UiR.string.sensescan_open_link_message, "example.com") },
                text(UiR.string.sensescan_open_link_dialog_open),
                text(UiR.string.sensescan_open_link_dialog_cancel),
            ),
            p(R.string.help_s5_p10, { it.getString(UiR.string.sensescan_action_open_link_in_app, "WhatsApp") }),
            p(
                R.string.help_s5_p3,
                text(UiR.string.sensescan_action_connect_wifi),
                text(UiR.string.sensescan_action_show_wifi_password),
                text(UiR.string.sensescan_wifi_password_copy),
            ),
            p(R.string.help_s5_p4, text(UiR.string.sensescan_action_add_contact)),
            p(R.string.help_s5_p5, text(UiR.string.sensescan_action_message_whatsapp)),
            p(R.string.help_s5_p6, text(UiR.string.sensescan_action_add_calendar)),
            p(R.string.help_s5_p7, text(UiR.string.sensescan_action_call)),
            p(R.string.help_s5_p11, text(UiR.string.sensescan_action_sign_in_with_passkey)),
            p(R.string.help_s5_p8, text(OutcomeKeys.noApp)),
            p(R.string.help_s5_p9),
        ),
    ),
    GuideSection(
        GuideTopic.SETTINGS,
        R.string.help_s6_heading,
        listOf(
            p(R.string.help_s6_p1, text(UiR.string.sensescan_channel_settings_button)),
            p(
                R.string.help_s6_p2,
                text(UiR.string.sensescan_search_sound_heading),
                text(UiR.string.sensescan_search_sound_high),
                text(UiR.string.sensescan_search_sound_low),
                text(UiR.string.sensescan_search_sound_off),
                text(UiR.string.sensescan_guidance_section_heading),
                name(UiR.string.sensescan_channel_guidance_tones_switch),
                name(UiR.string.sensescan_channel_voice_guidance_switch),
                name(UiR.string.sensescan_channel_vibration_switch),
                text(NoticeKeys.channelRefusal),
            ),
            p(R.string.help_s6_p3, text(UiR.string.sensescan_test_vibration_button)),
            p(
                R.string.help_s6_p4,
                text(UiR.string.sensescan_torch_section_heading),
                text(UiR.string.sensescan_torch_mode_automatic),
                text(UiR.string.sensescan_torch_mode_always_on),
                text(UiR.string.sensescan_torch_mode_off),
            ),
            p(
                R.string.help_s6_p5,
                text(UiR.string.sensescan_voice_section_heading),
                text(UiR.string.sensescan_voice_dialog_title),
                text(UiR.string.sensescan_speech_rate_slower),
                text(UiR.string.sensescan_speech_rate_faster),
                text(UiR.string.sensescan_speech_volume_quieter),
                text(UiR.string.sensescan_speech_volume_louder),
                text(UiR.string.sensescan_speech_test_voice),
                { it.getString(UiR.string.sensescan_voice_requires_internet_suffix).trim() },
                // The voice dialog's buttons are the system's own OK and Cancel.
                { it.getString(android.R.string.ok) },
                { it.getString(android.R.string.cancel) },
            ),
            p(
                R.string.help_s6_p5b,
                text(UiR.string.sensescan_audio_channel_section_heading),
                text(UiR.string.sensescan_audio_channel_accessibility),
                text(UiR.string.sensescan_audio_channel_media),
            ),
            p(
                R.string.help_s6_p6,
                text(UiR.string.sensescan_language_section_heading),
                text(UiR.string.sensescan_language_system),
                text(UiR.string.sensescan_language_english),
                text(UiR.string.sensescan_language_spanish),
                text(UiR.string.sensescan_theme_section_heading),
                text(UiR.string.sensescan_theme_system),
                text(UiR.string.sensescan_theme_dark),
                text(UiR.string.sensescan_theme_light),
            ),
            p(
                R.string.help_s6_p7,
                text(UiR.string.sensescan_lookup_section_heading),
                text(UiR.string.sensescan_lookup_switch),
                text(UiR.string.sensescan_lookup_switch_description),
            ),
            p(R.string.help_s6_p7b),
            p(R.string.help_s6_p8),
        ),
    ),
    GuideSection(
        GuideTopic.ACCESSIBILITY_TIPS,
        R.string.help_s7_heading,
        listOf(
            p(R.string.help_s7_p1, text(R.string.help_title), text(R.string.help_next_word)),
            p(R.string.help_s7_p2),
            p(R.string.help_s7_p3, text(UiR.string.sensescan_test_vibration_button)),
            p(R.string.help_s7_p4),
            p(
                R.string.help_s7_p5,
                text(UiR.string.sensescan_torch_mode_automatic),
                cue(GuideKeys.torchOn),
            ),
            p(R.string.help_s7_p6, text(R.string.about_feedback_button), text(R.string.about_title)),
        ),
    ),
)

/** One topic of the guide on its own, so a screen can show just that topic. */
internal fun guideTopic(topic: GuideTopic): GuideSection = guideSections().first { it.topic == topic }

/** The count the guide's example of the several-codes message uses ("3 codes found. Choose one."). */
private const val SEVERAL_EXAMPLE = 3

/** Example domain and brand for the two warnings that name something. PayPal is one of the brands the app knows. */
private const val EMBEDDED_DOMAIN_EXAMPLE = "paypal.com"
private const val LOOKALIKE_BRAND_EXAMPLE = "PayPal"

/**
 * One step of the first steps guide: a heading and one paragraph, filled in like a guide
 * paragraph, and, for step 2, the button to the practice screen right after the paragraph.
 */
internal class FirstStep(
    @param:StringRes val heading: Int,
    @param:StringRes val text: Int,
    val args: List<GuideArg> = emptyList(),
    val practiceButton: Boolean = false,
)

/**
 * The six steps of the first steps guide, in order. Every label a step quotes is read from the
 * string the app itself shows or speaks, so the guide cannot quote a label the app does not have.
 */
internal fun firstStepsContent(): List<FirstStep> = listOf(
    FirstStep(
        R.string.first_steps_s1_heading,
        R.string.first_steps_s1_p1,
        listOf(text(R.string.live_guidance_button), cue(GuideKeys.holdStill)),
    ),
    FirstStep(R.string.first_steps_s2_heading, R.string.first_steps_s2_p1, practiceButton = true),
    FirstStep(
        R.string.first_steps_s3_heading,
        R.string.first_steps_s3_p1,
        listOf(text(UiR.string.sensescan_read_from_image_button), text(R.string.share_image_activity_label)),
    ),
    FirstStep(R.string.first_steps_s4_heading, R.string.first_steps_s4_p1, listOf(linkExample)),
    FirstStep(
        R.string.first_steps_s5_heading,
        R.string.first_steps_s5_p1,
        listOf(text(UiR.string.sensescan_action_open_link), text(UiR.string.sensescan_action_add_contact)),
    ),
    FirstStep(
        R.string.first_steps_s6_heading,
        R.string.first_steps_s6_p1,
        listOf(text(UiR.string.sensescan_channel_settings_button), text(R.string.help_title)),
    ),
)
