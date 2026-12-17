package dev.lilrajoo.routines.engine

/** Human description of the conditions that failed, in order; [describe] may return null to fall back to the block id. */
fun explainUnmet(
    conditions: List<Condition>,
    results: List<Boolean>,
    describe: (Condition) -> String?,
): List<String> = conditions.zip(results).filter { !it.second }.map { (c, _) -> describe(c) ?: c.id }

/** "Only if "A" was not met" / "Only if "A" and "B" were not met". */
fun unmetText(unmet: List<String>): String {
    val quoted = unmet.map { "\"$it\"" }
    val joined = if (quoted.size <= 1) quoted.joinToString() else quoted.dropLast(1).joinToString(", ") + " and " + quoted.last()
    return "Only if $joined ${if (quoted.size > 1) "were" else "was"} not met"
}

/** Log message for an automation that matched its trigger but was held back by conditions. */
fun skipMessage(unmet: List<String>): String = "Skipped: " + unmetText(unmet)

/** "Battery level below 30": the block's label followed by its non-blank, human-readable values. */
fun describeBlock(spec: BlockSpec, config: Map<String, String>): String {
    val readable = setOf(ParamType.CHOICE, ParamType.NUMBER, ParamType.TEXT, ParamType.TIME)
    val values = spec.params.filter { it.type in readable }.mapNotNull { p -> config[p.key]?.takeIf { it.isNotBlank() } }
    return (listOf(spec.label) + values).joinToString(" ")
}

/** Remembers when a skip reason was last logged so the same one is not repeated within [windowMillis]. */
class SkipThrottle(private val windowMillis: Long = 10 * 60_000L) {
    private val last = HashMap<String, Long>()

    /** True when this (rule, reason) should be logged now; records it. */
    @Synchronized
    fun shouldLog(ruleId: Long, reason: String, now: Long): Boolean {
        val key = "$ruleId|$reason"
        val prev = last[key]
        if (prev != null && now - prev < windowMillis) return false
        last[key] = now
        return true
    }
}
