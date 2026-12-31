package dev.daryl.folio.audio

data class EqPreset(
    val name: String,
    val bandsDb: List<Float>,
    val preampDb: Float = 0f,
    val builtIn: Boolean = false,
)

object EqPresets {
    val BUILT_IN: List<EqPreset> = listOf(
        EqPreset(
            name = "Flat",
            bandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            preampDb = 0f,
            builtIn = true,
        ),
        EqPreset(
            name = "Bass Boost",
            bandsDb = listOf(6f, 5.5f, 4f, 2f, 0f, 0f, 0f, 0f, 0.5f, 1f, 1f, 0.5f),
            preampDb = -2f,
            builtIn = true,
        ),
        EqPreset(
            name = "Rock",
            bandsDb = listOf(4f, 3.5f, 2f, -1f, -2f, -1f, 1.5f, 3f, 3.5f, 4f, 3.5f, 2.5f),
            preampDb = -1.5f,
            builtIn = true,
        ),
        EqPreset(
            name = "Pop",
            bandsDb = listOf(-1f, 1.5f, 3f, 3.5f, 2f, 0f, -0.5f, 1f, 2f, 2.5f, 2f, 1f),
            preampDb = -1f,
            builtIn = true,
        ),
        EqPreset(
            name = "Jazz",
            bandsDb = listOf(2.5f, 2f, 1f, 1.5f, -1f, -1f, 1f, 2f, 2.5f, 3f, 2.5f, 2f),
            preampDb = -1f,
            builtIn = true,
        ),
        EqPreset(
            name = "Classical",
            bandsDb = listOf(3f, 2.5f, 1.5f, 0f, 0f, 0f, 0f, 1f, 2f, 2.5f, 3.5f, 3f),
            preampDb = -1f,
            builtIn = true,
        ),
        EqPreset(
            name = "Vocal / Podcast",
            bandsDb = listOf(-3f, -2f, -1f, 1f, 3f, 4.5f, 4f, 2.5f, 1f, 0f, -1f, -2f),
            preampDb = -1f,
            builtIn = true,
        ),
        EqPreset(
            name = "Acoustic",
            bandsDb = listOf(2.5f, 2f, 1f, 1f, 1.5f, 1f, 1.5f, 2.5f, 3f, 2.5f, 2f, 1.5f),
            preampDb = -1f,
            builtIn = true,
        ),
        EqPreset(
            name = "Electronic",
            bandsDb = listOf(5f, 4.5f, 2.5f, 0f, -1.5f, -0.5f, 1f, 2.5f, 3.5f, 4f, 4.5f, 3.5f),
            preampDb = -2f,
            builtIn = true,
        ),
        EqPreset(
            name = "Treble Boost",
            bandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0.5f, 1.5f, 3f, 4f, 5f, 5.5f, 6f),
            preampDb = -1.5f,
            builtIn = true,
        ),
    )

    fun serializeCustomPresets(presets: List<EqPreset>): String =
        presets.filter { !it.builtIn }.joinToString("\n") { p ->
            val safeName = p.name.replace("|", " ").replace("\n", " ").trim()
            val bands = p.bandsDb.take(ThekaDspAudioProcessor.BAND_COUNT).joinToString(",") { "%.1f".format(java.util.Locale.US, it) }
            "$safeName|${"%.1f".format(java.util.Locale.US, p.preampDb)}|$bands"
        }

    fun deserializeCustomPresets(raw: String?): List<EqPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 3) return@mapNotNull null
            val name = parts[0].trim().ifEmpty { return@mapNotNull null }
            val preamp = parts[1].toFloatOrNull()?.coerceIn(-12f, 12f) ?: 0f
            val bands = parts[2].split(",").mapNotNull { it.toFloatOrNull()?.coerceIn(-12f, 12f) }
            if (bands.size != ThekaDspAudioProcessor.BAND_COUNT) return@mapNotNull null
            EqPreset(name = name, bandsDb = bands, preampDb = preamp, builtIn = false)
        }.toList()
    }
}
