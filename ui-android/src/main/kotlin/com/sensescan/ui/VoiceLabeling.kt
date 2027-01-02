package com.sensescan.ui

import com.sensescan.feedback.speech.EngineVoice
import com.sensescan.feedback.speech.speaksLanguageOf
import java.util.Locale

/**
 * Turns [EngineVoice]s into a stable, TalkBack-readable order and label for the
 * voice-choice dialog in [ChannelSettingsActivity].
 *
 * Two installed voices can report the exact same locale display name (same language and
 * country, different backing engine data), so a plain locale name is not always unique
 * on its own; each is disambiguated with a 1-based index counting only voices of the
 * same engine that share its exact locale, computed within [sorted]'s order.
 *
 * When the list holds voices of more than one engine, each label ends with the engine's
 * name, after the language, so the language is heard first. With one engine the labels carry no engine name.
 *
 * A voice whose engine gives it a person's name (Phonon: `…:es:Gradium_Alba_<hash>`) is
 * listed by that name first, then its language.
 */
internal object VoiceLabeling {

    /**
     * The voice's locale with two-letter codes. Samsung's engine reports ISO 639-2 and
     * ISO 3166 alpha-3 codes (`spa`, `MEX`), which neither match SenseScan's language nor
     * get a display name, so they are mapped to the equivalent two-letter locale
     * (`es`, `MX`) when the platform knows one.
     */
    private fun localeOf(item: EngineVoice): Locale? {
        val locale = item.voice.locale ?: return null
        if (locale.language.length != 3) return locale
        val language = twoLetterLanguages[locale.language] ?: return locale
        val country = if (locale.country.length == 3) twoLetterCountries[locale.country] ?: locale.country else locale.country
        return Locale(language, country)
    }

    /**
     * The person's name in the voice's [android.speech.tts.Voice.getName], if it has one:
     * its last word written as a name, a capital followed by lowercase letters (`Alba` in
     * `phonon-40m-multilingual:es:Gradium_Alba_edd1…`). Codes such as `es-US-language`,
     * `es-us-x-esc-local` or `es-US-SMTf00` have no such word, so their voices keep the
     * language-and-number label.
     */
    internal fun personName(item: EngineVoice): String? =
        item.voice.name.orEmpty().split(Regex("[^\\p{L}\\p{N}]+")).lastOrNull { word ->
            word.length >= 2 && word.first().isUpperCase() && word.drop(1).all { it.isLetter() && it.isLowerCase() }
        }

    private val twoLetterLanguages: Map<String, String> by lazy {
        Locale.getISOLanguages().mapNotNull { code ->
            runCatching { Locale(code).isO3Language }.getOrNull()?.let { it to code }
        }.toMap()
    }

    private val twoLetterCountries: Map<String, String> by lazy {
        Locale.getISOCountries().mapNotNull { code ->
            runCatching { Locale("", code).isO3Country }.getOrNull()?.let { it to code }
        }.toMap()
    }

    /**
     * The voices the list offers: those that speak
     * [uiLocale]'s language, whatever their country, since SenseScan speaks in its own
     * language and another language's voice would mispronounce it; and only installed
     * ones, since a voice that needs internet delays live guidance and may not speak at
     * all without a connection.
     */
    fun offered(voices: List<EngineVoice>, uiLocale: Locale): List<EngineVoice> = voices.filter {
        // The same rule the renderer uses, so a voice offered here is never one it skips.
        it.voice.speaksLanguageOf(uiLocale) && !it.voice.isNetworkConnectionRequired
    }

    /**
     * Sorts [voices] with the UI language first (matching [uiLocale]'s language), then
     * alphabetically by locale display name in [uiLocale], then by engine name, so the
     * dialog's own order puts the tester's language at the top before any label is even
     * attached.
     */
    fun sorted(voices: List<EngineVoice>, uiLocale: Locale): List<EngineVoice> = voices.sortedWith(
        compareByDescending<EngineVoice> { localeOf(it)?.language == uiLocale.language }
            .thenBy { localeOf(it)?.getDisplayName(uiLocale).orEmpty() }
            .thenBy { it.engineLabel }
            .thenBy { personName(it).orEmpty() },
    )

    /**
     * Readable labels for [voices] (expected already [sorted]), in the same order:
     * the voice's [personName] when it has one, then its locale name, a disambiguating
     * index when another voice of the same engine shares its exact locale (and name), [networkSuffix] for a voice that needs a network
     * connection to speak ([android.speech.tts.Voice.isNetworkConnectionRequired]), and
     * the engine's name when more than one engine is listed: its entry in [engineNames]
     * (SenseScan's own short name, in the app's language, for engines it knows), or else
     * the name Android gives it, which is in the system language.
     */
    fun labels(
        voices: List<EngineVoice>,
        uiLocale: Locale,
        networkSuffix: String,
        engineNames: Map<String, String> = emptyMap(),
    ): List<String> {
        val severalEngines = voices.map { it.engine }.distinct().size > 1

        fun key(item: EngineVoice) =
            item.engine + "|" + localeOf(item)?.toString().orEmpty() + "|" + personName(item).orEmpty()
        val totalPerKey = voices.groupingBy(::key).eachCount()
        val seenPerKey = mutableMapOf<String, Int>()
        return voices.map { item ->
            val voice = item.voice
            val key = key(item)
            val index = (seenPerKey[key] ?: 0) + 1
            seenPerKey[key] = index
            val localeName = localeOf(item)?.getDisplayName(uiLocale).orEmpty()
            val name = personName(item)
            val numbered = if ((totalPerKey[key] ?: 0) > 1) " $index" else ""
            val base = if (name != null) "$name$numbered, $localeName" else "$localeName$numbered"
            val withNetwork = if (voice.isNetworkConnectionRequired) base + networkSuffix else base
            if (severalEngines) "$withNetwork, ${engineNames[item.engine] ?: item.engineLabel}" else withNetwork
        }
    }
}
