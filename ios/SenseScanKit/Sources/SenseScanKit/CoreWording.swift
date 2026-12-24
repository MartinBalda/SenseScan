import Foundation
import SenseScanCore

/// Spoken wording from the shared core (`:guidance-core`). Screen labels stay native in
/// Localizable.strings; what SenseScan says comes from the core's catalog, as on Android.
@_spi(SenseScanApp) public enum CoreWording {
    /// Mirrors `WordingLanguage.of` on Android, which reads the language the app's resources
    /// resolved to: here the localization iOS chose for SenseScan, from its per-app language or the
    /// preferred languages, so the voice always speaks the screens' language.
    public static var currentLanguage: WordingLanguage {
        language(forLocalization: ScreenText.bundle.preferredLocalizations.first)
    }

    /// Any Spanish localization reads Spanish; every other one, or none, falls back to English.
    public static func language(forLocalization localization: String?) -> WordingLanguage {
        let primary = (localization ?? "en")
            .split(whereSeparator: { $0 == "-" || $0 == "_" })
            .first
            .map { $0.lowercased() } ?? ""
        return primary == "es" ? .spanish : .english
    }

    /// The phrase for `key` in `language`, for phrases that take no arguments.
    public static func text(_ key: PhraseKey, language: WordingLanguage = CoreWording.currentLanguage) -> String {
        let noArgs = KotlinArray<AnyObject>(size: 0) { _ in nil }
        return SenseScanWording.shared.catalog.text(key: key, language: language, args: noArgs)
    }

    /// The phrase for `key` in `language` with one text argument, such as «Escaneado: %1$s».
    public static func text(_ key: PhraseKey, _ argument: String,
                     language: WordingLanguage = CoreWording.currentLanguage) -> String {
        let args = KotlinArray<AnyObject>(size: 1) { _ in argument as NSString }
        return SenseScanWording.shared.catalog.text(key: key, language: language, args: args)
    }

    /// The phrase for `key` in `language` with text arguments, such as
    /// «Encontrado en la hoja %1$s, celda %2$s».
    public static func text(_ key: PhraseKey, strings: [String],
                     language: WordingLanguage = CoreWording.currentLanguage) -> String {
        let args = KotlinArray<AnyObject>(size: Int32(strings.count)) { index in
            strings[Int(truncating: index)] as NSString
        }
        return SenseScanWording.shared.catalog.text(key: key, language: language, args: args)
    }

    /// The phrase for `key` in `language` with whole-number arguments, such as
    /// «Leyendo página %1$d de %2$d».
    public static func text(_ key: PhraseKey, numbers: [Int],
                     language: WordingLanguage = CoreWording.currentLanguage) -> String {
        let args = KotlinArray<AnyObject>(size: Int32(numbers.count)) { index in
            KotlinInt(int: Int32(numbers[Int(truncating: index)]))
        }
        return SenseScanWording.shared.catalog.text(key: key, language: language, args: args)
    }

    /// The plural phrase for `key` and `count`, with the count as its only argument, such as
    /// «Se encontraron 3 líneas de texto…».
    public static func quantity(_ key: PluralKey, count: Int,
                         language: WordingLanguage = CoreWording.currentLanguage) -> String {
        let args = KotlinArray<AnyObject>(size: 1) { _ in KotlinInt(int: Int32(count)) }
        return SenseScanWording.shared.catalog.quantityText(key: key, language: language, count: Int32(count), args: args)
    }
}
