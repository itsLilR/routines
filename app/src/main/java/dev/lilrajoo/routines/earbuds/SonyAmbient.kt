package dev.lilrajoo.routines.earbuds

/** The three listening modes the widget offers. */
enum class EarbudMode(val label: String) {
    NOISE_CANCELLING("Noise cancelling"),
    AMBIENT("Transparency"),
    OFF("Off");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.name.equals(key, ignoreCase = true) }
    }
}

/** Payload bytes for the "ambient sound control" command (get 0x66, reply 0x67, set 0x68). */
object SonyAmbient {
    const val GET: Byte = 0x66
    const val RET: Byte = 0x67
    const val SET: Byte = 0x68
    const val NOTIFY: Byte = 0x69

    /** Which flavour of the command a pair of headphones uses; the get reply tells us. */
    val VARIANTS: List<Byte> = listOf(0x15, 0x17)

    /** [ambientLevel] is 0..20 and only matters in transparency mode; [focusOnVoice] is Sony's "voice" option. */
    fun set(mode: EarbudMode, variant: Byte, ambientLevel: Int = 20, focusOnVoice: Boolean = false): ByteArray = byteArrayOf(
        SET,
        variant,
        0x01,
        if (mode == EarbudMode.OFF) 0x00 else 0x01,
        if (mode == EarbudMode.AMBIENT) 0x01 else 0x00,
        if (focusOnVoice) 0x01 else 0x00,
        ambientLevel.coerceIn(0, 20).toByte(),
    )

    fun get(variant: Byte): ByteArray = byteArrayOf(GET, variant)

    /** The mode a reply or notification reports, or null if the payload is not an ambient-sound one. */
    fun modeOf(payload: ByteArray): EarbudMode? {
        if (payload.size < 6 || (payload[0] != RET && payload[0] != NOTIFY)) return null
        val enabled = payload[3].toInt() != 0
        val ambient = payload[4].toInt() != 0
        return when {
            !enabled -> EarbudMode.OFF
            ambient -> EarbudMode.AMBIENT
            else -> EarbudMode.NOISE_CANCELLING
        }
    }
}
