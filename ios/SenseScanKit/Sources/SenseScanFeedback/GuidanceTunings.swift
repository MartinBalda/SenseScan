import SenseScanCore

/// How the guidance sounds and feels, in one place: «Practicar» and «Probar vibración» use the
/// scan's own, so what the person tries is what a scan does.
public enum GuidanceTunings {
    public static let audio = AudioTuning(minFrequencyHz: 220, maxFrequencyHz: 880, maxPulseHz: 8, glideDeadZone: 0.05)
    public static let haptic = HapticTuning(minOnMillis: 45, minPeriodMillis: 120, maxPeriodMillis: 700)
}
