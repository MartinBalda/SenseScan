@_spi(SenseScanApp) import SenseScanFeedback

extension GuidanceSpeaker {
    /// Speaks with the voice, speed and volume chosen in «Configuración».
    @_spi(SenseScanApp) public convenience init() {
        self.init(settings: { SpeechSettingsStore().load() })
    }
}
