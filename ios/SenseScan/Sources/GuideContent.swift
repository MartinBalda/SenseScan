import SenseScanCore
@_spi(SenseScanApp) import SenseScanKit

/// One item of a guide topic: a paragraph with its placeholders filled, or the practice button.
enum GuideItem {
    case paragraph(key: String, args: (WordingLanguage) -> [String])
    case practiceButton

    /// The paragraph's text in `language`; nil for the practice button.
    func text(_ language: WordingLanguage) -> String? {
        guard case let .paragraph(key, args) = self else { return nil }
        return GuideText.paragraph(key, language, args(language))
    }
}

/// What fills a guide placeholder, as Android's HelpContent.kt: every on-screen label is the app's
/// own string and every spoken phrase the core's, in the language the guide is shown in.
private enum Fill {
    static func label(_ key: String) -> (WordingLanguage) -> String { { GuideText.label(key, $0) } }
    static func phrase(_ key: PhraseKey) -> (WordingLanguage) -> String { { CoreWording.text(key, language: $0) } }
    /// A switch's name: its label up to the first full stop («Tonos de guía. …»).
    static func name(_ key: String) -> (WordingLanguage) -> String {
        { language in String(GuideText.label(key, language).prefix { $0 != "." }) }
    }
    /// The words a catalog clause adds («, vence %1$s» gives «vence»).
    static func clause(_ key: PhraseKey) -> (WordingLanguage) -> String {
        { language in
            CoreWording.text(key, "", language: language)
                .trimmingCharacters(in: .whitespaces)
                .trimmingCharacters(in: CharacterSet(charactersIn: ","))
                .trimmingCharacters(in: .whitespaces)
        }
    }
    /// The label before the colon of a «Label: value» phrase.
    static func phraseLabel(_ key: PhraseKey) -> (WordingLanguage) -> String {
        { language in String(CoreWording.text(key, "", language: language).prefix { $0 != ":" }) }
    }
    static func formatName(_ key: PhraseKey) -> (WordingLanguage) -> String {
        { FormatWordingKt.midSentence(name: CoreWording.text(key, language: $0)) }
    }
}

private func p(_ key: String, _ fills: ((WordingLanguage) -> String)...) -> GuideItem {
    .paragraph(key: key) { language in fills.map { $0(language) } }
}

extension GuideText {
    static func wifiExample(_ language: WordingLanguage) -> String {
        announced(CoreWording.text(ResultKeys.shared.wifiSecured, "Home", language: language), language)
    }
}

extension GuideTopic {
    /// The topic's paragraphs, in Android's order, for the iPhone.
    var items: [GuideItem] {
        let guide = GuideKeys.shared
        switch self {
        case .camera:
            return [
                p("help_s1_p1", Fill.label("scan_with_camera")),
                p("help_s1_p2"), p("help_s1_p3"), p("help_s1_p4"), p("help_s1_p5"),
                p("help_s1_p6", Fill.label("settings")),
                p("help_s1_p7", Fill.phrase(guide.codeFound), Fill.phrase(guide.holdStill), Fill.phrase(guide.scanned),
                  Fill.phrase(guide.codeLost), Fill.phrase(guide.torchOn)),
                p("help_s1_p8", Fill.phrase(guide.directionLeft), Fill.phrase(guide.directionRight),
                  Fill.phrase(guide.directionUp), Fill.phrase(guide.directionDown), Fill.phrase(guide.directionCloser)),
                p("help_s1_p8_phone"),
                p("help_s1_p9", Fill.phrase(guide.holdStill)),
                p("help_s1_p10", Fill.phrase(guide.tooClose)),
                p("help_s1_p11", Fill.phrase(guide.codeUnreadable)),
                p("help_s1_p12", Fill.phrase(NoticeKeys.shared.firstTime)),
                p("help_s1_p13", Fill.label("torch_switch"), Fill.label("sounds_switch"), Fill.label("settings")),
                p("help_s1_p14", Fill.phrase(NoticeKeys.shared.zoomIn)),
                p("help_s1_p15", Fill.phrase(NoticeKeys.shared.volumeZero), Fill.phrase(NoticeKeys.shared.volumeLow)),
                p("help_practice_hint"),
                .practiceButton,
            ]
        case .multipleCodes:
            return [
                p("help_s2_p1"), p("help_s2_p2"),
                p("help_s2_p3", Fill.label("scan_again")),
                p("help_s2_p4"),
                p("help_s2_p5", { CoreWording.quantity(OutcomeKeys.shared.multipleFound, count: 3, language: $0) },
                  GuideText.linkExample),
                p("help_s2_p6", Fill.label("use_this_code"), Fill.label("choose_another_image_or_file")),
            ]
        case .imageOrFile:
            return [
                p("help_s3_p1"),
                p("help_s3_p2", Fill.label("read_from_image"), Fill.label("choose_from_gallery"), Fill.label("choose_a_file")),
                p("help_s3_p7"),
                p("help_s3_p3", Fill.label("app_name")),
                p("help_s3_p4", Fill.label("copy"), Fill.label("use_this_code")),
                p("help_s3_p5", Fill.label("read_from_clipboard"), Fill.label("paste_from_clipboard"),
                  Fill.phrase(ImageOutcomeKeys.shared.noClipboardImage)),
                p("help_s3_p6", Fill.phrase(ImageOutcomeKeys.shared.noCode), Fill.label("choose_another_image_or_file"),
                  Fill.phrase(ImageOutcomeKeys.shared.openFailed)),
            ]
        case .result:
            return [
                p("help_s4_p1", GuideText.linkExample, GuideText.wifiExample),
                p("help_s4_p2", Fill.formatName(FormatKeys.shared.qrCode), Fill.formatName(FormatKeys.shared.ean13)),
                p("help_s4_p3"),
                p("help_s4_p6", Fill.label("details_heading"), Fill.phrase(DetailKeys.shared.domain),
                  Fill.phrase(DetailKeys.shared.warning), Fill.phrase(DetailKeys.shared.address)),
                p("help_s4_p25", Fill.label("read_details"), Fill.label("read_details_switch")),
                p("help_s4_p9", Fill.label("use_this_code"),
                  { language in String(GuideText.label("last_result_description %@", language).prefix { $0 != ":" }) },
                  { language in String(GuideText.label("last_result_warning %@", language).prefix { $0 != ":" }) },
                  Fill.label("scan_again")),
            ]
        case .linkWarnings:
            let warnings = LinkWarningKeys.shared
            return [
                p("help_s4_p4", { language in
                    let joined = CoreWording.text(ResultKeys.shared.withWarnings, strings: ["", ""], language: language)
                    let after = joined.range(of: ". ").map { String(joined[$0.upperBound...]) } ?? joined
                    return after.trimmingCharacters(in: .whitespaces)
                }, Fill.phrase(DetailKeys.shared.warning)),
                p("help_s4_w1", Fill.phrase(warnings.notHttps)),
                p("help_s4_w2", Fill.phrase(warnings.ipAddress)),
                p("help_s4_w3", Fill.phrase(warnings.punycode)),
                p("help_s4_w4", Fill.phrase(warnings.userInfo)),
                p("help_s4_w5", Fill.phrase(warnings.unusualPort)),
                p("help_s4_w6", { CoreWording.text(warnings.embeddedDomain, "paypal.com", language: $0) }),
                p("help_s4_w7", { CoreWording.text(warnings.lookalikeBrand, "PayPal", language: $0) }),
                p("help_s4_p5"),
            ]
        case .products:
            let lookup = LookupKeys.shared
            return [
                p("help_s4_p8", Fill.phrase(lookup.sourceFood), Fill.phrase(lookup.notFound), Fill.phrase(lookup.noConnection)),
                p("help_s4_p17", Fill.phrase(lookup.serviceUnavailable)),
                p("help_s4_p18", Fill.label("leaflet_link"), Fill.phrase(lookup.medicineNotFound)),
                p("help_s4_p10", Fill.label("lookup_clear")),
                p("help_s4_p19", Fill.label("label_save_button"), Fill.phraseLabel(LabelKeys.shared.spoken),
                  Fill.label("label_change_button"), Fill.label("label_delete_button"), Fill.label("lookup_clear")),
                p("help_s4_p20", Fill.label("package_text_button"), Fill.label("package_text_use")),
                p("help_s4_p21"),
                p("help_s4_p24"),
            ]
        case .codeTypesAndPayments:
            let result = ResultKeys.shared
            return [
                p("help_s4_p7", Fill.phrase(result.gs1Product), Fill.clause(result.gs1Expires), Fill.clause(result.gs1Expired),
                  Fill.clause(result.gs1BestBefore), Fill.clause(result.gs1Batch)),
                p("help_s4_p7b"),
                p("help_s4_p11", Fill.phrase(result.dniType)),
                p("help_s4_p12", Fill.phrase(result.noteTextBarcode)),
                p("help_s4_p12b", Fill.phrase(result.noteItfPayment)),
                p("help_s4_p13"),
                p("help_s4_p14", Fill.phrase(result.driverLicenseType)),
                p("help_s4_p14b", Fill.phrase(result.healthCardType)),
                p("help_s4_p14c", Fill.phrase(result.italianTaxCode)),
                p("help_s4_p14d", Fill.phrase(result.transportTicketType)),
                p("help_s4_p14e", Fill.phrase(result.twoFactorPlain), Fill.label("show_two_factor_secret")),
                p("help_s4_p14f"), p("help_s4_p15"),
                p("help_s4_p22", Fill.phrase(OutcomeKeys.shared.paymentNotice)),
                p("help_s4_p23"), p("help_s4_p23b"), p("help_s4_p23c"), p("help_s4_p23d"),
                p("help_s4_p16", Fill.label("open_link")),
            ]
        case .actions:
            return [
                p("help_s5_p1"),
                p("help_s5_p2", Fill.label("open_link"),
                  { String(format: GuideText.label("open_link_message %@", $0), "example.com") },
                  Fill.label("open_link_dialog_open"), Fill.label("cancel")),
                p("help_s5_p3", Fill.label("connect_wifi"), Fill.label("show_wifi_password"), Fill.label("wifi_password_copy")),
                p("help_s5_p4", Fill.label("add_contact")),
                p("help_s5_p5", Fill.label("message_whatsapp")),
                p("help_s5_p6", Fill.label("add_calendar")),
                p("help_s5_p7", Fill.label("call")),
                p("help_s5_p11", Fill.label("sign_in_with_passkey")),
                p("help_s5_p9"),
            ]
        case .settings:
            return [
                p("help_s6_p1", Fill.label("settings")),
                p("help_s6_p2", Fill.label("guidance_section_heading"), Fill.label("search_sound_heading"),
                  Fill.label("search_sound_high"), Fill.label("search_sound_low"), Fill.label("search_sound_off"),
                  Fill.name("guidance_tones_switch"), Fill.name("voice_guidance_switch"), Fill.name("vibration_switch"),
                  Fill.phrase(NoticeKeys.shared.channelRefusal)),
                p("help_s6_p3", Fill.label("test_vibration")),
                p("help_s6_p4", Fill.label("torch_section_heading"), Fill.label("torch_mode_automatic"),
                  Fill.label("torch_mode_always_on"), Fill.label("torch_mode_off")),
                p("help_s6_p5", Fill.label("voice_section_heading"), Fill.label("voice_dialog_title"),
                  Fill.label("speech_rate_slower"), Fill.label("speech_rate_faster"), Fill.label("speech_volume_quieter"),
                  Fill.label("speech_volume_louder"), Fill.label("speech_test_voice")),
                p("help_s6_p5b", Fill.label("voice_dialog_title"), Fill.label("voice_listen_sample"),
                  Fill.label("voice_dialog_accept"), Fill.label("cancel")),
                p("help_s6_p5c", Fill.label("voice_system_default")),
                p("help_s6_p6", Fill.label("language_section_heading"), Fill.label("language_open_settings"),
                  Fill.label("theme_section_heading"), Fill.label("theme_system"), Fill.label("theme_dark"),
                  Fill.label("theme_light")),
                p("help_s6_p7", Fill.label("lookup_section_heading"), Fill.label("lookup_switch"),
                  Fill.label("lookup_switch_description")),
                p("help_s6_p7b"), p("help_s6_p8"),
            ]
        case .accessibilityTips:
            return [
                p("help_s7_p1", Fill.label("help_title"), Fill.label("help_next_word")),
                p("help_s7_p2", Fill.label("voice_system_default")),
                p("help_s7_p3", Fill.label("test_vibration")),
                p("help_s7_p4"),
                p("help_s7_p5", Fill.label("torch_mode_automatic"), Fill.phrase(guide.torchOn)),
                p("help_s7_p6", Fill.label("about_feedback_button"), Fill.label("about")),
            ]
        }
    }
}

/// The guide's wording, filled in the language it is shown in: every label it quotes is read
/// from the app's own strings and every phrase from the core's catalog, so it never quotes a label
/// the app does not have.
enum GuideText {
    /// A label as it is, from the app's own texts or from those the scan screens carry.
    static func label(_ key: String, _ language: WordingLanguage) -> String {
        let code = language == .spanish ? "es" : "en"
        return [AppText.bundle, ScreenText.bundle].lazy
            .compactMap { $0.path(forResource: code, ofType: "lproj").flatMap(Bundle.init(path:)) }
            .compactMap { AppText.find(key, in: $0) }
            .first ?? key
    }

    /// An app string quoted, as the guide quotes a button: «Configuración», "Settings".
    static func quoted(_ text: String, _ language: WordingLanguage) -> String {
        language == .spanish ? "«\(text)»" : "\"\(text)\""
    }

    static func quotedLabel(_ key: String, _ language: WordingLanguage) -> String {
        quoted(label(key, language), language)
    }

    static func quotedPhrase(_ key: PhraseKey, _ language: WordingLanguage) -> String {
        quoted(CoreWording.text(key, language: language), language)
    }

    /// A guide paragraph with its `%n$@` placeholders filled.
    static func paragraph(_ key: String, _ language: WordingLanguage, _ args: [String] = []) -> String {
        let format = label(key, language)
        return args.isEmpty ? format : String(format: format, arguments: args.map { $0 as CVarArg })
    }

    /// The result as it is announced, «Enlace a example.com, código QR».
    static func announced(_ sentence: String, _ language: WordingLanguage) -> String {
        let format = FormatWordingKt.midSentence(name: CoreWording.text(FormatKeys.shared.qrCode, language: language))
        return CoreWording.text(ResultKeys.shared.withFormat, strings: [sentence, format], language: language)
    }

    static func linkExample(_ language: WordingLanguage) -> String {
        announced(CoreWording.text(ResultKeys.shared.linkSecure, "example.com", language: language), language)
    }
}
