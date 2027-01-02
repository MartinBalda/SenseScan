import SenseScanCore
import SwiftUI

/// The name buttons a result offers, as Android's
/// PersonalLabelController: «Guardar un nombre para este producto» when the lookup has no name to
/// say, lookup is off, or the code is never looked up; «Cambiar nombre» and «Borrar nombre» when
/// a name is saved. Only codes that can carry a name get them.
enum LabelState: Equatable {
    case none
    case offerSave
    case saved(String)

    static func of(_ outcome: ProductLookup.Outcome, key: String?) -> LabelState {
        guard key != nil else { return .none }
        switch outcome {
        case .lookupOff, .nothing:
            return .offerSave
        case .result(let result):
            if let label = result as? ProductLookupResultPersonalLabel { return .saved(label.name) }
            return ProductLookupWordingKt.lookupResultHasNoName(result: result) ? .offerSave : .none
        }
    }

    var buttons: [ResultButton] {
        switch self {
        case .none: return []
        // Android's PersonalLabelController: «Escanear el texto del producto» right after it.
        case .offerSave: return [.saveName, .readPackageText]
        case .saved: return [.changeName, .deleteName]
        }
    }

    /// Android's refusal messages, in the core's words; nil for a saved name.
    static func error(for result: PersonalLabelStore.PutResult, language: WordingLanguage) -> String? {
        switch result {
        case .saved: return nil
        case .empty: return CoreWording.text(LabelKeys.shared.errorEmpty, language: language)
        case .tooLong: return CoreWording.text(LabelKeys.shared.errorTooLong, language: language)
        case .failed: return CoreWording.text(LabelKeys.shared.errorSaveFailed, language: language)
        }
    }
}

/// What «Guardar» and «Borrar» do to the stored names, apart from the screen, so the scanner
/// only shows the outcome.
enum NameEdit {
    enum Saved: Equatable {
        case saved(name: String, confirmation: String)
        case refused(String)
    }

    enum Deleted: Equatable {
        case deleted(String)
        case failed(String)
    }

    /// Without a read or a key nothing can be stored, so the sheet stays open with the save
    /// refusal rather than closing as if the name were saved.
    static func save(_ name: String, content: ScannedContent?, store: PersonalLabelStore,
                     language: WordingLanguage) -> Saved {
        guard let content, let key = PersonalLabelStore.key(for: content) else {
            return .refused(CoreWording.text(LabelKeys.shared.errorSaveFailed, language: language))
        }
        let outcome = store.put(key, name: name)
        if let refusal = LabelState.error(for: outcome, language: language) { return .refused(refusal) }
        return .saved(name: PersonalLabelStore.normalized(name),
                      confirmation: CoreWording.text(LabelKeys.shared.saved, language: language))
    }

    /// Nil when there is no read to delete a name from.
    static func delete(content: ScannedContent?, store: PersonalLabelStore,
                       language: WordingLanguage) -> Deleted? {
        guard let content, let key = PersonalLabelStore.key(for: content) else { return nil }
        guard store.delete(key) else {
            return .failed(CoreWording.text(LabelKeys.shared.errorDeleteFailed, language: language))
        }
        return .deleted(CoreWording.text(LabelKeys.shared.deleted, language: language))
    }
}

/// Where VoiceOver focus goes when the name sheet or the delete alert closes (CVS Alerts.md:
/// back to the control that opened it, unless that control is gone).
enum NameFocus: Equatable {
    case result
    case button(ResultButton)

    /// A save sends focus to the result, which now says the name; a cancel returns it to the
    /// button that opened the sheet.
    static func afterSheet(opener: ResultButton, saved: Bool) -> NameFocus {
        saved ? .result : .button(opener)
    }

    /// A name still saved (cancelled or failed) returns focus to «Borrar nombre»; once deleted,
    /// that button is gone and focus goes to the result.
    static func afterDelete(state: LabelState) -> NameFocus {
        if case .saved = state { return .button(.deleteName) }
        return .result
    }
}

/// «Nombre de este producto»: the name entry, as Android's edit dialog. A sheet rather than a
/// native alert, because an alert's text field has no visible label (CVS TextFields.md); the
/// title is a heading, the field is labelled «Nombre», and a refusal shows under it, is set as
/// the field's hint and takes VoiceOver focus (CVS ErrorValidation.md).
struct NameSheet: View {
    @State var text: String
    /// Saves the name and returns the refusal to show, or nil when it was saved.
    let save: (String) -> String?
    let cancel: () -> Void

    @State private var error: String?
    @FocusState private var fieldFocused: Bool
    @AccessibilityFocusState private var errorFocused: Bool

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text(ScreenText.of("label_field_label"))
                    .font(.headline)
                TextField("", text: $text, axis: .vertical)
                    .lineLimit(1 ... 3)
                    .textFieldStyle(.roundedBorder)
                    .textInputAutocapitalization(.sentences)
                    .autocorrectionDisabled()
                    .submitLabel(.done)
                    .focused($fieldFocused)
                    .accessibilityLabel(Text(ScreenText.of("label_field_label")))
                    .accessibilityHint(Text(verbatim: error ?? ""))
                    .onSubmit(submit)
                    .onChange(of: text) { _ in error = nil }
                if let error {
                    Text(verbatim: error)
                        .foregroundStyle(.red)
                        .accessibilityFocused($errorFocused)
                }
                Spacer()
            }
            .padding()
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text(ScreenText.of("label_dialog_title"))
                        .font(.headline)
                        .accessibilityAddTraits(.isHeader)
                }
                ToolbarItem(placement: .cancellationAction) {
                    Button(ScreenText.of("cancel"), action: cancel)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(ScreenText.of("label_save"), action: submit)
                }
            }
            .navigationBarTitleDisplayMode(.inline)
        }
        .onAppear { fieldFocused = true }
    }

    /// How long the refusal waits before taking focus: long enough for it to be laid out under
    /// the field, shorter than the 0.5 s the result screen waits for a sheet to close.
    private static let errorFocusDelay = 0.3

    private func submit() {
        guard let refusal = save(text) else { return }
        error = refusal
        // Cleared first, so a second refusal in a row moves focus again.
        errorFocused = false
        DispatchQueue.main.asyncAfter(deadline: .now() + NameSheet.errorFocusDelay) { errorFocused = true }
    }
}
