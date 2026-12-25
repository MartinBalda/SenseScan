import Foundation
import SenseScanCore

/// The guidance channels kept between scans, as Android's
/// ChannelSettingsStore: the core `GuidanceChannels` under Android's key names.
struct ChannelSettingsStore {
    private static let guidanceTonesKey = "guidance_tones"
    private static let searchPingKey = "search_ping"
    private static let hapticsKey = "haptics"
    private static let voiceGuidanceKey = "voice_guidance"
    /// The camera's «Sonidos», stored alone in older builds: still read when no tone choice is stored.
    private static let earlierSoundsKey = "sounds_on"
    /// What the camera's «Sonidos» silenced, under Android's keys.
    private static let silencedTonesKey = "silenced_guidance_tones"
    private static let silencedPingKey = "silenced_search_ping"

    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    /// Every channel on when nothing is stored. Stored values with no guidance at all fall back to
    /// all on: the core refuses to build them, and from Swift that refusal would end the app.
    func load() -> GuidanceChannels {
        let sounds = flag(ChannelSettingsStore.earlierSoundsKey) ?? true
        let tones = flag(ChannelSettingsStore.guidanceTonesKey) ?? sounds
        let ping = flag(ChannelSettingsStore.searchPingKey) ?? sounds
        let haptics = flag(ChannelSettingsStore.hapticsKey) ?? true
        let voice = flag(ChannelSettingsStore.voiceGuidanceKey) ?? true
        guard tones || haptics || voice else { return ChannelSettingsStore.allOn }
        return GuidanceChannels(guidanceTones: tones, searchPing: ping, haptics: haptics, voiceGuidance: voice)
    }

    func save(_ channels: GuidanceChannels) {
        defaults.set(channels.guidanceTones, forKey: ChannelSettingsStore.guidanceTonesKey)
        defaults.set(channels.searchPing, forKey: ChannelSettingsStore.searchPingKey)
        defaults.set(channels.haptics, forKey: ChannelSettingsStore.hapticsKey)
        defaults.set(channels.voiceGuidance, forKey: ChannelSettingsStore.voiceGuidanceKey)
        defaults.removeObject(forKey: ChannelSettingsStore.earlierSoundsKey)
        // A save with a sound on forgets what «Sonidos» silenced, so a stale memory is never restored.
        if channels.soundsOn {
            defaults.removeObject(forKey: ChannelSettingsStore.silencedTonesKey)
            defaults.removeObject(forKey: ChannelSettingsStore.silencedPingKey)
        }
    }

    /// The camera's «Sonidos» (`GuidanceChannels.withSounds`): off remembers which sounds were on,
    /// on restores them. Saves and returns the result; nil, with nothing saved, when the change
    /// would leave no guidance.
    func applySounds(_ current: GuidanceChannels, enabled: Bool) -> GuidanceChannels? {
        guard let updated = current.withSounds(enabled: enabled, restore: enabled ? silenced() : nil) else { return nil }
        // The memory first: if the app stops in between, the sounds are still on and the next
        // «Sonidos» off writes it again, so a silenced state is never left without it.
        if !enabled {
            defaults.set(current.guidanceTones, forKey: ChannelSettingsStore.silencedTonesKey)
            defaults.set(current.searchPing, forKey: ChannelSettingsStore.silencedPingKey)
        }
        save(updated)
        return updated
    }

    private func silenced() -> GuidanceSounds? {
        guard let tones = flag(ChannelSettingsStore.silencedTonesKey) else { return nil }
        return GuidanceSounds(guidanceTones: tones, searchPing: flag(ChannelSettingsStore.silencedPingKey) ?? false)
    }

    private static let allOn = GuidanceChannels(guidanceTones: true, searchPing: true, haptics: true, voiceGuidance: true)

    private func flag(_ key: String) -> Bool? { defaults.object(forKey: key) as? Bool }
}
