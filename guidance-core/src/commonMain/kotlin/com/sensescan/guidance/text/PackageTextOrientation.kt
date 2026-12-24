package com.sensescan.guidance.text

/**
 * How the printed text faces the camera, and so how the person should turn the product to read it.
 *
 * [rotationDegrees] is the extra clockwise rotation, applied to the picture before recognizing it,
 * that makes the text upright. Direction: seen from the front, the product and the picture turn the
 * same way, so turning the picture clockwise by [rotationDegrees] is the turn the product needs.
 * Text that reads after a 90 degree clockwise picture rotation has its letter tops pointing left, and
 * the person fixes it by turning the product a quarter turn clockwise (QUARTER_TURN_RIGHT); text that reads
 * after 270 degrees (letter tops pointing right) needs a quarter turn counterclockwise (QUARTER_TURN_LEFT). 180 is upside down.
 */
enum class TextOrientation(val rotationDegrees: Int) {
    UPRIGHT(0),
    QUARTER_TURN_RIGHT(90),
    UPSIDE_DOWN(180),
    QUARTER_TURN_LEFT(270),
    ;

    companion object {
        /** The orientation read by turning the picture [degrees] clockwise; null when it is not a quarter turn. */
        fun fromRotation(degrees: Int): TextOrientation? {
            val normalized = ((degrees % 360) + 360) % 360
            return entries.firstOrNull { it.rotationDegrees == normalized }
        }
    }
}

/** The lines chosen for the list and the [orientation] they were read in; empty lines mean no text. */
data class TextReading(val lines: List<RecognizedLine>, val orientation: TextOrientation = TextOrientation.UPRIGHT)

/** Lines the recognizer itself doubts (below this confidence, when it gives one) do not count. */
const val MIN_LINE_CONFIDENCE = 0.4f

/** A word needs at least this many letters to count: shorter fragments are what misread text looks like. */
const val MIN_WORD_LETTERS = 3

/** An upright reading with at least this score is good: no rotated attempt is made. */
const val GOOD_UPRIGHT_SCORE = 12

/** A rotated reading must score at least this much to win: below it a rotation is noise. */
const val MIN_ROTATED_SCORE = 8

private val VOWELS = "aeiouáéíóúàèìòùâêîôûäëïöüãõ".toSet()
private val WORD_SPLIT = Regex("""[^\p{L}]+""")

/**
 * How much real text [lines] hold: the letters in plausible words. A plausible word has at least
 * [MIN_WORD_LETTERS] letters and a vowel, which text read in the wrong orientation almost never
 * produces ("lI", "t-", "Il1"). Digits and symbols do not count; lines under [MIN_LINE_CONFIDENCE] are ignored.
 */
fun textScore(lines: List<RecognizedLine>): Int =
    lines.asSequence()
        .filter { (it.confidence ?: 1f) >= MIN_LINE_CONFIDENCE }
        .flatMap { it.text.split(WORD_SPLIT).asSequence() }
        .filter { word -> word.length >= MIN_WORD_LETTERS && word.any { it.lowercaseChar() in VOWELS } }
        .sumOf { it.length }

/** True when the upright reading is good enough that turning the picture would not help. */
fun uprightReadsWell(lines: List<RecognizedLine>): Boolean = textScore(lines) >= GOOD_UPRIGHT_SCORE

/**
 * Picks what to show from the [upright] reading and the readings of the picture turned to other
 * orientations ([rotated]; an [TextOrientation.UPRIGHT] entry is ignored). A rotation wins only when it
 * is clearly better: it scores at least [MIN_ROTATED_SCORE] and at least twice every other reading,
 * the upright one included. Otherwise (a tie, two rotations alike, noise, nothing) the upright reading
 * is kept as it is, which is no lines when it found none.
 */
fun chooseOrientation(upright: List<RecognizedLine>, rotated: Map<TextOrientation, List<RecognizedLine>>): TextReading {
    val candidates = rotated.filterKeys { it != TextOrientation.UPRIGHT }
    val scored = candidates.mapValues { textScore(it.value) }
    val best = scored.maxByOrNull { it.value }
    if (best != null && best.value >= MIN_ROTATED_SCORE) {
        val others = scored.filterKeys { it != best.key }.values + textScore(upright)
        if (best.value >= 2 * (others.maxOrNull() ?: 0)) {
            return TextReading(candidates.getValue(best.key), best.key)
        }
    }
    return TextReading(upright, TextOrientation.UPRIGHT)
}

/** A line shorter than this (in pixels) is too small to say which way the text runs. */
const val MIN_ANGLE_LINE_HEIGHT = 10

/** An angle within this many degrees of a quarter turn counts as that quarter turn. */
const val ANGLE_TOLERANCE_DEGREES = 30f

/** The agreeing lines must carry at least this share of the weight of all the lines that have an angle. */
const val MIN_ANGLE_AGREEMENT = 0.7f

/** Fewer letters than this in the lines that count is too little to decide anything. */
const val MIN_ANGLE_LETTERS = 8

/**
 * The orientation of the text read from the lines' own [RecognizedLine.angle] (ML Kit's per-line rotation).
 *
 * Convention relied on, unverified until checked on a phone: the angle is in degrees, clockwise positive,
 * of the direction the line reads, measured on the upright picture (the scanner module moves ML Kit's
 * sensor-frame angles onto it, FB15). Text that reads left to right has 0. Text running upward (letter tops
 * point left) is rotated counter-clockwise, so it has -90 (or 270), and the picture needs +90 clockwise to
 * read: [TextOrientation.QUARTER_TURN_RIGHT]. Text running downward (letter tops point right) has +90 and
 * needs 270: [TextOrientation.QUARTER_TURN_LEFT]. About 180 or -180 is [TextOrientation.UPSIDE_DOWN].
 * So the rotation that makes the text read is the negative of its angle, snapped to a quarter turn.
 *
 * Only lines with an angle, a confidence of at least [MIN_LINE_CONFIDENCE], a height of at least
 * [MIN_ANGLE_LINE_HEIGHT] and at least [MIN_WORD_LETTERS] letters take part, each weighted by its height times
 * its letters, so the big main lines outweigh small print. An orientation is returned only when lines within
 * [ANGLE_TOLERANCE_DEGREES] of one quarter turn carry at least [MIN_ANGLE_AGREEMENT] of the weight (a line in
 * between counts against) and there are at least [MIN_ANGLE_LETTERS] letters; mixed panels, missing angles and
 * too little text give [TextOrientation.UPRIGHT], which means no hint.
 */
fun orientationFromAngles(lines: List<RecognizedLine>): TextOrientation {
    val weights = HashMap<TextOrientation, Double>()
    var total = 0.0
    var letters = 0
    for (line in lines) {
        val angle = line.angle ?: continue
        if ((line.confidence ?: 1f) < MIN_LINE_CONFIDENCE || line.height < MIN_ANGLE_LINE_HEIGHT) continue
        val count = line.text.count { it.isLetter() }
        if (count < MIN_WORD_LETTERS) continue
        letters += count
        val weight = line.height.toDouble() * count
        total += weight
        val clockwise = ((angle % 360f) + 360f) % 360f
        val nearest = kotlin.math.round(clockwise / 90f).toInt()
        val quarter = nearest % 4
        if (kotlin.math.abs(clockwise - nearest * 90f) <= ANGLE_TOLERANCE_DEGREES) {
            // The picture must turn the opposite way to the text: rotation = -angle.
            val orientation = TextOrientation.fromRotation(-quarter * 90) ?: continue
            weights[orientation] = (weights[orientation] ?: 0.0) + weight
        }
    }
    if (letters < MIN_ANGLE_LETTERS || total <= 0.0) return TextOrientation.UPRIGHT
    val best = weights.maxByOrNull { it.value } ?: return TextOrientation.UPRIGHT
    return if (best.value >= MIN_ANGLE_AGREEMENT * total) best.key else TextOrientation.UPRIGHT
}
