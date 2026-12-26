import CoreMedia
import Foundation
import SenseScanCore
import Vision

/// How Vision reads a package's text and its lines become the core's, as Android's
/// `PackageTextRecognizer`.
enum PackageTextVision {
    /// One Vision line as the core's: Vision's normalized corners start at the bottom left; the
    /// core wants pixels from the top left, the height of the left edge, and the angle of the top
    /// edge, clockwise positive, as Android's recognizer gives them.
    static func line(text: String, topLeft: CGPoint, topRight: CGPoint, bottomLeft: CGPoint,
                     confidence: Float?, imageSize: CGSize) -> RecognizedLine {
        func pixels(_ point: CGPoint) -> CGPoint {
            CGPoint(x: point.x * imageSize.width, y: (1 - point.y) * imageSize.height)
        }
        let left = pixels(topLeft), right = pixels(topRight), bottom = pixels(bottomLeft)
        let height = hypot(bottom.x - left.x, bottom.y - left.y)
        let angle = atan2(right.y - left.y, right.x - left.x) * 180 / .pi
        return RecognizedLine(
            text: text,
            height: Int32(height.rounded()),
            top: Int32(min(left.y, right.y).rounded()),
            left: Int32(min(left.x, bottom.x).rounded()),
            confidence: confidence.map { KotlinFloat(float: $0) },
            angle: KotlinFloat(float: Float(angle))
        )
    }

    /// Android's `PackageTextRecognizer.readOriented`: a good [upright] reading is kept, its
    /// turn told by the lines' own angles; a poor one is also read turned to each orientation
    /// [turnsToTry] names (asked only then), and the core's `chooseOrientation` keeps a turn only
    /// when it clearly reads better.
    static func reading(upright: [RecognizedLine], turnsToTry: () -> [TextOrientation],
                        read: (TextOrientation) -> [RecognizedLine]) -> TextReading {
        let turns = PackageTextOrientationKt.uprightReadsWell(lines: upright)
            ? [] : turnsToTry().filter { $0 != .upright }
        guard !turns.isEmpty else {
            return TextReading(lines: upright, orientation: PackageTextOrientationKt.orientationFromAngles(lines: upright))
        }
        var rotated: [TextOrientation: [RecognizedLine]] = [:]
        for turn in turns { rotated[turn] = read(turn) }
        return PackageTextOrientationKt.chooseOrientation(upright: upright, rotated: rotated)
    }

    /// The orientation Vision reads the frame in, turned [turn] further clockwise. The phone is
    /// held upright, so the sensor's landscape frame needs a quarter turn clockwise (`.right`);
    /// a chosen image, already upright, needs none ([sensorDegrees] 0).
    static func visionOrientation(_ turn: TextOrientation, sensorDegrees: Int = 90) -> CGImagePropertyOrientation {
        switch (sensorDegrees + Int(turn.rotationDegrees)) % 360 {
        case 90: return .right
        case 180: return .down
        case 270: return .left
        default: return .up
        }
    }

    /// The size of the picture Vision reads: a quarter turn swaps the buffer's sides.
    static func imageSize(buffer: CGSize, orientation: CGImagePropertyOrientation) -> CGSize {
        switch orientation {
        case .right, .left, .rightMirrored, .leftMirrored: return CGSize(width: buffer.height, height: buffer.width)
        default: return buffer
        }
    }

    /// One Vision reading of the frame turned [turn], its lines ordered largest first by the core.
    static func readLines(_ pixels: CVPixelBuffer, turn: TextOrientation) throws -> [RecognizedLine] {
        let orientation = visionOrientation(turn)
        return try readLines(VNImageRequestHandler(cvPixelBuffer: pixels, orientation: orientation),
                             buffer: CGSize(width: CVPixelBufferGetWidth(pixels), height: CVPixelBufferGetHeight(pixels)),
                             orientation: orientation)
    }

    /// One Vision reading of a picture of [buffer] size, read in [orientation].
    static func readLines(_ handler: VNImageRequestHandler, buffer: CGSize,
                          orientation: CGImagePropertyOrientation) throws -> [RecognizedLine] {
        let size = imageSize(buffer: buffer, orientation: orientation)
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.recognitionLanguages = ["es-ES", "en-US", "pt-BR"]
        request.usesLanguageCorrection = true
        try handler.perform([request])
        let read: [RecognizedLine] = (request.results ?? []).compactMap { observation in
            guard let best = observation.topCandidates(1).first else { return nil }
            return line(text: best.string, topLeft: observation.topLeft, topRight: observation.topRight,
                        bottomLeft: observation.bottomLeft, confidence: best.confidence, imageSize: size)
        }
        return PackageTextOrderingKt.orderPackageLines(lines: read, maxLines: PackageTextOrderingKt.MAX_PACKAGE_LINES)
    }
}

/// Android's `RotationAttemptPolicy` (jvmMain, so not in the core): when the camera may spend
/// extra readings on turned pictures, so three more are never run on every frame. A full cycle is
/// allowed once per [interval]; after a turn won, only that one is tried on the frames in between.
/// Report each reading's orientation with [record]. Not thread-safe: `PackageTextFrames` owns it, on the frame queue.
struct RotationAttempts {
    static let turns: [TextOrientation] = [.quarterTurnRight, .upsideDown, .quarterTurnLeft]

    let interval: TimeInterval
    private var lastCycleAt: TimeInterval?
    private var remembered: TextOrientation = .upright

    init(interval: TimeInterval = 1.5) {
        self.interval = interval
    }

    /// The turns to try on a frame whose upright reading was poor, at [now] in seconds; may be empty.
    mutating func rotationsToTry(now: TimeInterval) -> [TextOrientation] {
        if lastCycleAt == nil || now - lastCycleAt! >= interval {
            lastCycleAt = now
            return Self.turns
        }
        return remembered == .upright ? [] : [remembered]
    }

    /// Remembers the latest reading's orientation (`.upright` when no turn won).
    mutating func record(_ orientation: TextOrientation) {
        remembered = orientation
    }

    mutating func reset() {
        lastCycleAt = nil
        remembered = .upright
    }
}
