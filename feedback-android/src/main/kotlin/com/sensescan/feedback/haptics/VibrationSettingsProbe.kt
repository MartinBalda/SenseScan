package com.sensescan.feedback.haptics

import android.content.Context
import android.provider.Settings
import android.util.Log

/** Best-effort reading of the system's notification vibration setting. */
enum class SystemVibrationState {
    ON,
    OFF,
    UNKNOWN,
}

/**
 * Best-effort probe for whether the system has switched off notification vibration.
 *
 * Android 12 classifies this app's vibration
 * ([android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY], see
 * [HapticRenderer]) as `COMMUNICATION_REQUEST`, which follows the device's
 * notification vibration intensity rather than a dedicated accessibility setting.
 * There is no public, documented API to read that intensity. Samsung stores it under
 * the vendor-specific `Settings.System` key `SEM_VIBRATION_NOTIFICATION_INTENSITY`
 * (confirmed on the target Galaxy A21s); AOSP uses `notification_vibration_intensity`.
 * Neither key is part of the public `Settings.System` surface, and since Android 12
 * apps targeting SDK 31+ may be refused when reading a non-public settings key at all
 * — whether that happens for either key, on this device or another, is unknown ahead
 * of time.
 *
 * This class is therefore deliberately best-effort: it tries both keys in turn and
 * treats every failure to read — missing key, refused read, or anything else
 * unexpected from an undocumented vendor API — as [SystemVibrationState.UNKNOWN]
 * rather than as "off". A wrong "off" verdict would tell a blind user their vibration
 * guidance is broken when it is not; [SystemVibrationState.UNKNOWN] leaves that
 * decision to the "Test vibration" button instead, which checks by feel.
 */
class VibrationSettingsProbe(private val context: Context) {

    /**
     * Tries [SETTINGS_KEYS] in order and returns the first conclusive result, or
     * [SystemVibrationState.UNKNOWN] if none of them resolve. Logs one line per call
     * to [Log] with tag [TAG] naming every key tried and its outcome, with no personal
     * data.
     */
    fun notificationVibration(): SystemVibrationState {
        val resolver = context.contentResolver
        val outcomes = mutableListOf<String>()
        for (key in SETTINGS_KEYS) {
            try {
                val value = Settings.System.getInt(resolver, key)
                outcomes += "$key=readable($value)"
                logOutcomes(outcomes)
                return if (value > 0) SystemVibrationState.ON else SystemVibrationState.OFF
            } catch (e: Settings.SettingNotFoundException) {
                outcomes += "$key=not_found"
            } catch (e: SecurityException) {
                outcomes += "$key=security_exception"
            } catch (e: Exception) {
                // Anything else from an undocumented vendor API is treated the same
                // way as a refused read: inconclusive, not a crash.
                outcomes += "$key=error(${e.javaClass.simpleName})"
            }
        }
        logOutcomes(outcomes)
        return SystemVibrationState.UNKNOWN
    }

    private fun logOutcomes(outcomes: List<String>) {
        Log.i(TAG, "notificationVibration probe: ${outcomes.joinToString(separator = ", ")}")
    }

    private companion object {
        const val TAG = "SenseScanDiag"
        val SETTINGS_KEYS = listOf(
            "SEM_VIBRATION_NOTIFICATION_INTENSITY",
            "notification_vibration_intensity",
        )
    }
}
