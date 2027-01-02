package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.RawRes
import com.sensescan.guidance.audio.SearchSound

/**
 * Persists the «Sonido de búsqueda» pitch, in the same shape as [AudioChannelSettingsStore].
 * Whether the search sounds at all stays in [ChannelSettingsStore] (the search ping channel),
 * so «Sin sonido» keeps the pitch chosen before.
 *
 * Defaults to [SearchSound.DEFAULT]; a stored value that no longer names a sound falls back to it.
 */
internal class SearchSoundSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): SearchSound {
        val stored = preferences.getString(KEY_SOUND, null) ?: return SearchSound.DEFAULT
        return runCatching { SearchSound.valueOf(stored) }.getOrDefault(SearchSound.DEFAULT)
    }

    fun save(sound: SearchSound) {
        preferences.edit().putString(KEY_SOUND, sound.name).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "search_sound_settings"
        const val KEY_SOUND = "search_sound"
    }
}

/** The recorded sample for [SearchSound.LOW]; [SearchSound.HIGH] is synthesized and has none. */
@RawRes
internal fun SearchSound.sampleRes(): Int? = when (this) {
    SearchSound.HIGH -> null
    SearchSound.LOW -> R.raw.search_sound_low
}

/**
 * Reads the bundled WAV of a search sound, or null if it is not what [decodeSearchSample] expects,
 * in which case the screen keeps the synthesized ping.
 */
internal fun loadSearchSample(context: Context, @RawRes rawRes: Int): ShortArray? =
    decodeSearchSample(context.resources.openRawResource(rawRes).use { it.readBytes() })

/**
 * Decodes a canonical 16-bit mono 44.1 kHz PCM WAV (RIFF, a 16-byte `fmt ` chunk, then `data`
 * at byte 36), or returns null for anything else, so no header byte is ever played as sound.
 * The wood block repeats every 0.7 s in the file itself, the searching vibration's period.
 *
 * [SAMPLE_LEVEL] keeps the loudness chosen in user tests: the
 * candidate sounds were loudness-matched to a recording of the ping, and 0.86 brings that
 * recording's peak (0.148) to the synthesized ping's (0.15 × 0.85 ≈ 0.1275). The wood block's own
 * peak, 0.50 of full scale in the file, plays at about 0.43: a low sound needs more level to be
 * heard as loud.
 */
internal fun decodeSearchSample(bytes: ByteArray): ShortArray? {
    if (bytes.size <= WAV_HEADER_BYTES) return null

    fun text(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)

    fun u16(at: Int) = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)

    fun u32(at: Int) = u16(at) or (u16(at + 2) shl 16)
    val canonical = text(0) == "RIFF" && text(8) == "WAVE" && text(12) == "fmt " && u32(16) == 16 &&
        u16(20) == PCM && u16(22) == 1 && u32(24) == SAMPLE_RATE_HZ && u16(34) == 16 && text(36) == "data"
    if (!canonical) return null
    val count = minOf(u32(40), bytes.size - WAV_HEADER_BYTES) / 2
    if (count <= 0) return null
    return ShortArray(count) { i ->
        val lo = bytes[WAV_HEADER_BYTES + 2 * i].toInt() and 0xFF
        val hi = bytes[WAV_HEADER_BYTES + 2 * i + 1].toInt()
        (((hi shl 8) or lo) * SAMPLE_LEVEL).toInt().toShort()
    }
}

private const val WAV_HEADER_BYTES = 44
private const val PCM = 1
private const val SAMPLE_RATE_HZ = 44_100
private const val SAMPLE_LEVEL = 0.86f
