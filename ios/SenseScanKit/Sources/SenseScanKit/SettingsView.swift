import SenseScanCore
@_spi(SenseScanApp) import SenseScanFeedback
import SwiftUI
import UIKit

/// The sections of «Configuración», in the order of Android's activity_channel_settings.xml. Each later slice enables its own section.
enum SettingsSection: CaseIterable {
    case guidance, lookup, result, torch, voice, language, theme

    /// The Localizable.strings key of the section heading, named after Android's string.
    var headingKey: String {
        switch self {
        case .guidance: return "guidance_section_heading"
        case .lookup: return "lookup_section_heading"
        case .result: return "result_section_heading"
        case .torch: return "torch_section_heading"
        case .voice: return "voice_section_heading"
        case .language: return "language_section_heading"
        case .theme: return "theme_section_heading"
        }
    }

    /// Every section; product lookup.
    var isEnabled: Bool { true }
}

/// One Guía switch, as Android's ChannelSettingsActivity: the core decides, and a change that
/// would leave no guidance is refused with the core's notice instead of being corrected.
enum GuidanceSwitch {
    static func change(_ channels: GuidanceChannels, _ channel: Channel, to enabled: Bool,
                       language: WordingLanguage) -> (channels: GuidanceChannels, refusal: String?) {
        guard let updated = channels.with(channel: channel, enabled: enabled) else {
            return (channels, CoreWording.text(NoticeKeys.shared.channelRefusal, language: language))
        }
        return (updated, nil)
    }
}

/// «Sonido de búsqueda», as Android's
/// bindSearchSoundRadioGroup: «Sonido agudo», «Sonido grave» or «Sin sonido». «Sin sonido» turns
/// the search ping channel off and keeps the sound chosen before; a sound turns it back on.
enum SearchSoundChoice {
    static let optionKeys = ["search_sound_high", "search_sound_low", "search_sound_off"]
    /// «Sin sonido» is the last option, after one per sound.
    private static var offIndex: Int { optionKeys.count - 1 }

    static func selected(_ channels: GuidanceChannels, _ sound: SearchSound) -> Int {
        guard channels.searchPing else { return offIndex }
        return SearchSoundSettingsStore.options.firstIndex(of: sound) ?? 0
    }

    /// The channels to keep, and the sound to save, or nil for «Sin sonido». The search ping is
    /// not guidance, so the core never refuses it.
    static func choose(_ index: Int, channels: GuidanceChannels) -> (channels: GuidanceChannels, sound: SearchSound?) {
        let updated = channels.with(channel: .searchPing, enabled: index != offIndex) ?? channels
        return (updated, sound(at: index))
    }

    /// The sound of an option, or nil for «Sin sonido».
    static func sound(at index: Int) -> SearchSound? {
        let options = SearchSoundSettingsStore.options
        return options.indices.contains(index) ? options[index] : nil
    }
}

/// Where VoiceOver focus lands as «Configuración» opens.
enum SettingsFocus: Hashable {
    case title
    case heading(SettingsSection)
}

/// «Configuración»: every Android section and control. Guía works; the other
/// sections are disabled, so VoiceOver reads them as dimmed, and show what iOS does today: no
/// lookup, no automatic details, the automatic torch, the app voice at its normal speed and
/// volume, and the system's language and theme.
@_spi(SenseScanApp) public struct SettingsView: View {
    /// A section to open at, with VoiceOver focus on its heading, as Android's lookup shortcut
    /// scrolls to «Búsqueda de productos».
    var startSection: SettingsSection?
    var atRoot = false
    @AccessibilityFocusState private var focus: SettingsFocus?
    /// The stored channels; each accepted switch saves them, and the next scan reads them.
    @State private var channels = ChannelSettingsStore().load()
    /// The refusal of the last switch, shown under the Guía switches until a switch is accepted
    /// or the screen closes, and spoken once when it appears, with or without VoiceOver.
    @State private var refusal: String?
    /// «Leer los detalles después del resultado», saved as soon as it changes.
    @State private var readsDetails = DetailsReadingStore().isEnabled
    /// «Sonido de búsqueda», saved as soon as an option is chosen.
    @State private var searchSound = SearchSoundSettingsStore().load()
    /// The torch mode, saved as soon as an option is chosen.
    @State private var torchMode = TorchSettingsStore().load()
    /// The app voice's speed and volume, saved and heard at each step.
    @State private var speech = SpeechSettingsStore().load()
    /// «Buscar productos en internet», off until the person turns it on.
    @State private var lookupOn = LookupSettingsStore().isEnabled
    @State private var confirmingClear = false
    /// «Datos guardados borrados.», shown under the button until it is pressed again or the screen
    /// closes, and spoken once.
    @State private var clearedNotice: String?
    @AccessibilityFocusState private var clearButtonFocused: Bool
    /// «Elegir voz» is open; focus returns to «Voz: …» once it closes.
    @State private var choosingVoice = false
    @AccessibilityFocusState private var voiceButtonFocused: Bool
    /// «Tema», shared with the app root, which applies it at once.
    @AppStorage(ThemeChoice.storageKey, store: ScanStorage.current.defaults) private var theme = ThemeChoice.system.rawValue
    @Environment(\.openURL) private var openURL
    @State private var haptics = HapticRenderer()
    /// Speaks the refusal through VoiceOver, or the app voice without it, as the camera does.
    @State private var speaker = GuidanceSpeaker()
    /// Plays the search sound asked for with «Escuchar sonido».
    @State private var soundPreview = SearchSoundPreview()
    @Environment(\.scenePhase) private var scenePhase

    public init() { self.init(startSection: nil) }
    init(startSection: SettingsSection?, atRoot: Bool = false) { (self.startSection, self.atRoot) = (startSection, atRoot) }

    public var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(alignment: .leading, spacing: 28) {
                    // The title as the first heading of the content, as Android's settings screen.
                    ScreenTitle(Text(ScreenText.of("settings")))
                        .accessibilityFocused($focus, equals: .title)
                    ForEach(SettingsSection.allCases, id: \.self) { section in
                        VStack(alignment: .leading, spacing: 12) {
                            Text(ScreenText.of(section.headingKey))
                                .font(.title3.weight(.semibold))
                                .accessibilityAddTraits(.isHeader)
                                .accessibilityFocused($focus, equals: .heading(section))
                            // Only the controls are disabled: a heading has no state, so VoiceOver
                            // must not read it as «atenuado».
                            VStack(alignment: .leading, spacing: 12) {
                                controls(of: section)
                            }
                            .disabled(!section.isEnabled)
                        }
                        .id(section)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
            }
            .onAppear {
                if let startSection { proxy.scrollTo(startSection, anchor: .top) }
                let opening = SettingsView.openingFocus(startSection: startSection)
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { focus = opening }
            }
        }
        .alert(Text(ScreenText.of("lookup_clear")), isPresented: $confirmingClear) {
            Button(ScreenText.of("lookup_clear_confirm_delete"), role: .destructive) { clearSavedData() }
            Button(ScreenText.of("cancel"), role: .cancel) {}
        } message: {
            Text(ScreenText.of("lookup_clear_confirm_message"))
        }
        .sheet(isPresented: $choosingVoice, onDismiss: {
            // Focus moves once the sheet's closing animation is over, as after the alert above.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { voiceButtonFocused = true }
        }) {
            VoiceSheet(stored: speech.voiceName, speaker: speaker, select: { identifier in
                choosingVoice = false
                changeSpeech(speech.withVoice(name: identifier, engine: nil))
            }, cancel: { choosingVoice = false })
        }
        .onChange(of: confirmingClear) { showing in
            // CVS Alerts.md: native alerts do not return focus to the button that opened them.
            guard !showing else { return }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { clearButtonFocused = true }
        }
        .onDisappear { soundPreview.finish() }
        .onChange(of: scenePhase) { phase in
            if phase != .active { soundPreview.silence() }
        }
        .brandToolbar(atRoot: atRoot)
    }

    @ViewBuilder private func controls(of section: SettingsSection) -> some View {
        switch section {
        case .guidance:
            // Android's «Sonido de búsqueda»: its own heading, a line on what it is, three options.
            Text(ScreenText.of("search_sound_heading"))
                .font(.headline)
                .accessibilityAddTraits(.isHeader)
            Text(ScreenText.of("search_sound_description")).foregroundStyle(.secondary)
            RadioGroup(labelKey: "search_sound_heading", optionKeys: SearchSoundChoice.optionKeys,
                       selected: SearchSoundChoice.selected(channels, searchSound),
                       listenLabelKey: "search_sound_listen", onSelect: { index in
                           let result = SearchSoundChoice.choose(index, channels: channels)
                           refusal = nil
                           channels = result.channels
                           ChannelSettingsStore().save(result.channels)
                           if let sound = result.sound {
                               searchSound = sound
                               SearchSoundSettingsStore().save(sound)
                           }
                           // Marking plays nothing, as in «Elegir voz»; «Escuchar sonido» does.
                           soundPreview.silence()
                       }, onListen: { index in
                           guard let sound = SearchSoundChoice.sound(at: index) else { return }
                           speaker.stop()
                           soundPreview.listen(sound)
                       }, canListen: { SearchSoundChoice.sound(at: $0) != nil })
            Toggle(ScreenText.of("guidance_tones_switch"), isOn: binding(.guidanceTones, \.guidanceTones))
            Toggle(ScreenText.of("voice_guidance_switch"), isOn: binding(.voiceGuidance, \.voiceGuidance))
            Toggle(ScreenText.of("vibration_switch"), isOn: binding(.haptics, \.haptics))
            if let refusal {
                Text(verbatim: refusal)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            // Android's «Probar vibración»: the pattern of a code read.
            Button(ScreenText.of("test_vibration")) {
                haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1,
                                                      tuning: GuidanceTunings.haptic))
            }
            .buttonStyle(.bordered)
        case .lookup:
            Toggle(ScreenText.of("lookup_switch"), isOn: Binding(
                get: { lookupOn },
                set: { lookupOn = $0; LookupSettingsStore().isEnabled = $0 }
            ))
            Text(ScreenText.of("lookup_switch_description")).foregroundStyle(.secondary)
            // CVS Alerts.md: the native alert takes VoiceOver focus; focus is sent back here after.
            Button(ScreenText.of("lookup_clear")) {
                clearedNotice = nil
                confirmingClear = true
            }
            .buttonStyle(.bordered)
            .accessibilityFocused($clearButtonFocused)
            if let clearedNotice {
                Text(verbatim: clearedNotice)
            }
            Text(ScreenText.of("lookup_saved_description")).foregroundStyle(.secondary)
        case .result:
            Toggle(ScreenText.of("read_details_switch"), isOn: Binding(
                get: { readsDetails },
                set: { readsDetails = $0; DetailsReadingStore().isEnabled = $0 }
            ))
            Text(ScreenText.of("read_details_switch_description")).foregroundStyle(.secondary)
        case .torch:
            RadioGroup(labelKey: section.headingKey, optionKeys: [
                "torch_mode_automatic", "torch_mode_always_on", "torch_mode_off",
            ], selected: TorchSettingsStore.options.firstIndex(of: torchMode) ?? 0, onSelect: { index in
                torchMode = TorchSettingsStore.options[index]
                TorchSettingsStore().save(torchMode)
            })
        case .voice:
            // Android's voice button: «Voz: …» names the voice and opens «Elegir voz».
            Button {
                soundPreview.finish()
                choosingVoice = true
            } label: {
                Text(ScreenText.of("voice_button_label %@", SettingsView.voiceLabel(speech.voiceName)))
            }
            .buttonStyle(.bordered)
            .accessibilityFocused($voiceButtonFocused)
            Text(ScreenText.of("voice_section_description")).foregroundStyle(.secondary)
            Text(ScreenText.of("speech_rate_label %@", SettingsView.formattedRate(Double(speech.rate), locale: .current)))
            HStack {
                Button(ScreenText.of("speech_rate_slower")) { changeSpeech(speech.slower()) }.buttonStyle(.bordered)
                Button(ScreenText.of("speech_rate_faster")) { changeSpeech(speech.faster()) }.buttonStyle(.bordered)
            }
            Text(ScreenText.of("speech_volume_label %lld", Int(speech.volumeTenths) * 10))
            HStack {
                Button(ScreenText.of("speech_volume_quieter")) { changeSpeech(speech.quieter()) }.buttonStyle(.bordered)
                Button(ScreenText.of("speech_volume_louder")) { changeSpeech(speech.louder()) }.buttonStyle(.bordered)
            }
            Button(ScreenText.of("speech_test_voice")) {
                soundPreview.finish()
                speaker.speakSample(language: CoreWording.currentLanguage)
            }
            .buttonStyle(.bordered)
        case .language:
            // iOS's own per-app language: chosen in the iPhone's settings for
            // SenseScan, which iOS restarts with it; screens and voice both follow it.
            Text(ScreenText.of("language_current %@", ScreenText.of(SettingsView.languageNameKey(CoreWording.currentLanguage))))
            Text(ScreenText.of("language_description")).foregroundStyle(.secondary)
            if let url = HostApp.current.settingsURL {
                Button(ScreenText.of("language_open_settings")) { openURL(url) }
                    .buttonStyle(.bordered)
            }
        case .theme:
            RadioGroup(labelKey: section.headingKey, optionKeys: [
                "theme_system", "theme_dark", "theme_light",
            ], selected: ThemeChoice.allCases.firstIndex(of: ThemeChoice(stored: theme)) ?? 0, onSelect: { index in
                theme = ThemeChoice.allCases[index].rawValue
            })
        }
    }

    /// The current language named as Android's options name it: «English» or «Español».
    nonisolated static func languageNameKey(_ language: WordingLanguage) -> String {
        language == .spanish ? "language_spanish" : "language_english"
    }

    /// Android's confirmClearSavedData: forgets every kept product, then says so.
    private func clearSavedData() {
        ScanSettings().clearSavedProducts()
        let text = CoreWording.text(LookupKeys.shared.cleared, language: CoreWording.currentLanguage)
        clearedNotice = text
        soundPreview.finish()
        speaker.speakAfterControl(text, language: CoreWording.currentLanguage)
    }

    /// Android's changeRate and changeVolume: save the step and say the sample with it.
    private func changeSpeech(_ updated: SpeechSettings) {
        speech = updated
        SpeechSettingsStore().save(updated)
        soundPreview.finish()
        speaker.speakSample(language: CoreWording.currentLanguage)
    }

    /// A Guía switch: shows the stored channel and asks the core before saving a change.
    private func binding(_ channel: Channel, _ value: KeyPath<GuidanceChannels, Bool>) -> Binding<Bool> {
        Binding(
            get: { channels[keyPath: value] },
            set: { enabled in
                let result = GuidanceSwitch.change(channels, channel, to: enabled, language: CoreWording.currentLanguage)
                refusal = result.refusal
                guard let text = result.refusal else {
                    channels = result.channels
                    ChannelSettingsStore().save(result.channels)
                    return
                }
                soundPreview.finish()
                speaker.speakAfterControl(text, language: CoreWording.currentLanguage)
            }
        )
    }

    /// Android's updateRateText: only the decimals the step needs («1», «1,25», «1,5»), since a
    /// fixed one-decimal format would show 1.25 as a speed nobody chose.
    static func formattedRate(_ rate: Double, locale: Locale) -> String {
        let formatter = NumberFormatter()
        formatter.locale = locale
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = 2
        return formatter.string(from: NSNumber(value: rate)) ?? "\(rate)"
    }
}

extension SettingsView {
    /// The title, or the heading of the section the screen was opened at.
    static func openingFocus(startSection: SettingsSection?) -> SettingsFocus {
        startSection.map { .heading($0) } ?? .title
    }

    /// The voice «Voz: …» names: the installed voice stored in the app's language, else the
    /// system default, which is also what the app voice falls back to.
    static func voiceLabel(_ stored: String?) -> String {
        let locale = Locale.current
        let appLanguage = VoiceChoice.code(CoreWording.currentLanguage)
        if let stored, let voice = VoiceChoice.installed().first(where: {
            $0.identifier == stored && VoiceChoice.speaks($0.language, appLanguage: appLanguage)
        }) {
            return VoiceChoice.label(voice, locale: locale)
        }
        return ScreenText.of("voice_system_default")
    }
}

/// Android's voice dialog: «Elegir voz», the system default, then the installed voices
/// in the app's language. A tap marks one, «Escuchar muestra» plays it; «Aceptar» keeps it, «Cancelar» leaves the voice as it was.
private struct VoiceSheet: View {
    let stored: String?
    let select: (String?) -> Void
    let cancel: () -> Void
    private let options = VoiceChoice.offered(VoiceChoice.installed(),
                                              appLanguage: VoiceChoice.code(CoreWording.currentLanguage),
                                              locale: .current)
    /// A tap marks a voice and «Escuchar muestra» plays it; «Aceptar» keeps the marked one.
    @State private var preview: VoicePreview
    @State private var marked: String?
    @AccessibilityFocusState private var titleFocused: Bool

    init(stored: String?, speaker: GuidanceSpeaker, select: @escaping (String?) -> Void, cancel: @escaping () -> Void) {
        self.stored = stored
        self.select = select
        self.cancel = cancel
        _marked = State(initialValue: stored)
        _preview = State(initialValue: VoicePreview(
            stored: stored,
            play: { speaker.speakSample(language: CoreWording.currentLanguage, voice: $0) },
            stop: { speaker.stop() }))
    }

    /// Row 0 is «Predeterminada del sistema» (no voice), then the voices in their order.
    private func identifier(at index: Int) -> String? {
        index == 0 ? nil : options[index - 1].identifier
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    ScreenTitle(Text(ScreenText.of("voice_dialog_title")))
                        .accessibilityFocused($titleFocused)
                    Text(ScreenText.of("voice_dialog_braille")).foregroundStyle(.secondary)
                    // The voices' words are already in the screen's language: shown as they are.
                    RadioGroup(labelKey: "voice_dialog_title",
                               optionKeys: [ScreenText.of("voice_system_default")]
                                   + VoiceChoice.labels(options, locale: .current),
                               selected: VoiceChoice.selectedIndex(stored: marked, options: options),
                               verbatim: true, onSelect: { index in
                                   preview.tap(identifier(at: index))
                                   marked = preview.marked
                               }, onListen: { index in
                                   preview.listen(identifier(at: index))
                               })
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(ScreenText.of("cancel")) {
                        preview.finish()
                        cancel()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(ScreenText.of("voice_dialog_accept")) {
                        preview.finish()
                        select(preview.marked)
                    }
                }
            }
        }
        .onAppear {
            // As Android's voice dialog; without it VoiceOver starts on «Cancelar».
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { titleFocused = true }
        }
        // Swiping the sheet away is a «Cancelar»: a sample still waiting does not play.
        .onDisappear { preview.finish() }
    }
}

/// Android's RadioGroup: one choice of several, built with CVS Health's RadioButtons technique
/// (SwiftUI has no radio control): each option drops the button role, is marked selected when
/// chosen, and says «Botón de opción, marcado» or «no marcado» as its value, TalkBack's words. The group is named by its section heading, as Android's contentDescription.
/// Pass the closures by name: Swift matches an unlabeled trailing one to `canListen`, the last.
struct RadioGroup: View {
    let labelKey: String
    let optionKeys: [String]
    let selected: Int
    /// True when the options are words to show as they are, not Localizable.strings keys.
    var verbatim = false
    /// The name of the `onListen` action.
    var listenLabelKey = "voice_listen_sample"
    /// Chooses the option at an index; without it the group only shows the current choice.
    var onSelect: ((Int) -> Void)? = nil
    /// «Escuchar muestra» or «Escuchar sonido» for the option at an index: a custom action on each
    /// option, as the iPhone's own Settings, and a button beside it for those who tap.
    var onListen: ((Int) -> Void)? = nil
    /// Whether the option at an index has something to hear: «Sin sonido» does not.
    var canListen: (Int) -> Bool = { _ in true }

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            ForEach(Array(optionKeys.enumerated()), id: \.offset) { index, key in
                HStack(spacing: 8) {
                    option(index, key)
                    if let onListen, canListen(index) {
                        // VoiceOver reaches it as the option's action, so the button is hidden from it.
                        Button { onListen(index) } label: {
                            Image(systemName: "speaker.wave.2")
                                .padding(8)
                        }
                        .accessibilityHidden(true)
                    }
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(Text(ScreenText.of(labelKey)))
    }

    @ViewBuilder private func option(_ index: Int, _ key: String) -> some View {
        Button { onSelect?(index) } label: {
            HStack(spacing: 12) {
                Image(systemName: index == selected ? "largecircle.fill.circle" : "circle")
                    .accessibilityHidden(true)
                Text(verbatim: verbatim ? key : ScreenText.of(key))
                    .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            .padding(.vertical, 8)
            .contentShape(Rectangle())
        }
        .accessibilityRemoveTraits(.isButton)
        .accessibilityAddTraits(index == selected ? .isSelected : [])
        .accessibilityValue(Text(ScreenText.of(RadioGroup.valueKey(checked: index == selected))))
        .accessibilityActions {
            if let onListen, canListen(index) {
                Button(ScreenText.of(listenLabelKey)) { onListen(index) }
            }
        }
    }

    /// The option's role and state, read as its value.
    nonisolated static func valueKey(checked: Bool) -> String {
        checked ? "radio_checked" : "radio_unchecked"
    }
}
