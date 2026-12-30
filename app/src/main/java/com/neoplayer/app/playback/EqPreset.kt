package com.neoplayer.app.playback

import kotlin.math.abs

/**
 * A named 10-band curve. Gains are in millibels, index 0 = 31 Hz … index 9 = 16 kHz.
 */
data class EqPreset(
    val name: String,
    val bandOffsetsMb: List<Int>
) {
    /** True when a stored curve is (close enough to) this preset, so the chip can stay selected. */
    fun matches(levelsMb: List<Int>, toleranceMb: Int = 60): Boolean {
        val a = EqBands.normalise(bandOffsetsMb)
        val b = EqBands.normalise(levelsMb)
        return a.indices.all { abs(a[it] - b[it]) <= toleranceMb }
    }
}

/**
 * The presets every other music player ships, expressed on the ten-band grid.
 *
 * The curves are deliberately gentle (peaks around +6 dB rather than +12) because they are applied
 * on top of the device's own DSP, where a full-scale boost mostly buys distortion.
 */
object EqPresets {
    val Flat = EqPreset("Flat", List(EqBands.COUNT) { 0 })

    val Acoustic = EqPreset(
        "Acoustic",
        listOf(420, 320, 250, 120, 60, 120, 220, 300, 240, 140)
    )

    val BassBoost = EqPreset(
        "Bass Boost",
        listOf(650, 560, 420, 230, 60, -40, -110, -120, 40, 120)
    )

    val BassReducer = EqPreset(
        "Bass Reducer",
        listOf(-500, -420, -300, -160, -40, 40, 120, 180, 140, 60)
    )

    val Classical = EqPreset(
        "Classical",
        listOf(300, 240, 160, 60, -40, -30, 60, 200, 320, 380)
    )

    val Dance = EqPreset(
        "Dance",
        listOf(480, 400, 260, 60, 20, 160, 300, 380, 320, 200)
    )

    val Deep = EqPreset(
        "Deep",
        listOf(380, 300, 200, 60, -60, -120, -40, 140, 260, 300)
    )

    val Electronic = EqPreset(
        "Electronic",
        listOf(420, 340, 220, 40, -60, 140, 240, 260, 340, 400)
    )

    val HipHop = EqPreset(
        "Hip-Hop",
        listOf(560, 460, 300, 100, -40, -60, 100, 240, 260, 180)
    )

    val Jazz = EqPreset(
        "Jazz",
        listOf(320, 240, 160, 100, -40, -30, 100, 220, 280, 260)
    )

    val Latin = EqPreset(
        "Latin",
        listOf(360, 300, 180, 40, -40, 60, 180, 280, 300, 220)
    )

    val Loudness = EqPreset(
        "Loudness",
        listOf(600, 480, 300, 120, -60, -40, 120, 300, 420, 480)
    )

    val Lounge = EqPreset(
        "Lounge",
        listOf(280, 220, 140, 40, -60, -20, 80, 160, 220, 200)
    )

    val Piano = EqPreset(
        "Piano",
        listOf(240, 260, 240, 140, 60, 40, 160, 260, 300, 240)
    )

    val Pop = EqPreset(
        "Pop",
        listOf(-120, -60, 80, 280, 400, 320, 160, -40, -100, -160)
    )

    val Rock = EqPreset(
        "Rock",
        listOf(500, 400, 260, 60, -80, -40, 160, 320, 380, 320)
    )

    val SmallSpeakers = EqPreset(
        "Small Speakers",
        listOf(520, 440, 320, 180, 60, 20, 120, 260, 340, 280)
    )

    val SpokenWord = EqPreset(
        "Spoken Word",
        listOf(-300, -200, -80, 160, 380, 420, 260, 60, -120, -260)
    )

    val TrebleBoost = EqPreset(
        "Treble Boost",
        listOf(-120, -80, -40, 20, 80, 160, 280, 420, 560, 640)
    )

    val VocalBoost = EqPreset(
        "Vocal Boost",
        listOf(-200, -120, 40, 240, 420, 380, 200, 40, -60, -120)
    )

    /** Shown when the user has dragged a band themselves. Never applied from the chip list. */
    val Custom = EqPreset("Custom", EqBands.flat())

    /** Ordered for the chip strip: Flat first, then the everyday curves, then the specialist ones. */
    val all: List<EqPreset> = listOf(
        Flat,
        Acoustic,
        BassBoost,
        BassReducer,
        Classical,
        Dance,
        Deep,
        Electronic,
        HipHop,
        Jazz,
        Latin,
        Loudness,
        Lounge,
        Piano,
        Pop,
        Rock,
        SmallSpeakers,
        SpokenWord,
        TrebleBoost,
        VocalBoost
    )

    fun byName(name: String): EqPreset =
        all.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Flat

    /** The preset whose curve equals this one, or null when it is a hand-made "Custom" curve. */
    fun matchingPreset(levelsMb: List<Int>): EqPreset? =
        all.firstOrNull { it.matches(levelsMb) }
}
