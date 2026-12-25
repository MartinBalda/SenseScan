import AVFoundation
import Foundation

/// The camera format the scanner asks for, and the zoom the camera's focus distance suggests.
///
/// The `.high` preset is a 16:9 video format: it crops the 4:3 sensor, so in portrait the
/// iPhone saw about a quarter less width than Android, whose analysis keeps CameraX's 4:3
/// default at about 1440x1080 (`AnalysisResolution`). The scanner picks a 4:3 format instead.
enum CaptureFormat {
    /// One format's landscape dimensions and its fastest frame rate.
    struct Candidate: Equatable {
        let width: Int32
        let height: Int32
        let maxFrameRate: Double
    }

    /// Android's analysis width class (1440x1080 on the two phones measured).
    static let minimumWidth: Int32 = 1440
    static let minimumFrameRate: Double = 30

    /// The index of the smallest 4:3 format at least [minimumWidth] wide that runs at 30 fps,
    /// the first one on a tie, or nil to keep the preset.
    static func pick(_ candidates: [Candidate]) -> Int? {
        var best: Int?
        for (index, candidate) in candidates.enumerated() {
            guard Int64(candidate.width) * 3 == Int64(candidate.height) * 4,
                  candidate.width >= minimumWidth,
                  candidate.maxFrameRate >= minimumFrameRate
            else { continue }
            if let current = best, candidates[current].width <= candidate.width { continue }
            best = index
        }
        return best
    }

    /// The device's formats as candidates, in the device's order.
    static func candidates(of device: AVCaptureDevice) -> [Candidate] {
        device.formats.map { format in
            let dimensions = CMVideoFormatDescriptionGetDimensions(format.formatDescription)
            let fastest = format.videoSupportedFrameRateRanges.map(\.maxFrameRate).max() ?? 0
            return Candidate(width: dimensions.width, height: dimensions.height, maxFrameRate: fastest)
        }
    }

    /// The field of view across the short side, from the long side's (what
    /// `videoFieldOfView` reports). In portrait the short side is the screen's width.
    static func shortSideFieldOfView(longSideDegrees: Float, width: Int32, height: Int32) -> Float {
        let half = longSideDegrees / 2 * .pi / 180
        let short = atan(tan(half) * Float(height) / Float(width))
        return 2 * short * 180 / .pi
    }

    /// Apple's advice for code scanning: when the camera cannot focus as close as a code of
    /// `codeWidthMm` must be held to fill `fill` of a `fieldOfViewDegrees` view, zoom in by the
    /// ratio of the two distances, so the code fills that share from where it is sharp. 1 when
    /// the camera focuses close enough or reports no distance (-1).
    static func focusZoom(minimumFocusDistanceMm: Int, fieldOfViewDegrees: Float,
                          codeWidthMm: Float, fill: Float) -> Float {
        guard minimumFocusDistanceMm > 0, fieldOfViewDegrees > 0, fill > 0 else { return 1 }
        let half = fieldOfViewDegrees / 2 * .pi / 180
        let fillDistance = codeWidthMm / fill / (2 * tan(half))
        return max(1, Float(minimumFocusDistanceMm) / fillDistance)
    }
}
