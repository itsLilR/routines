package dev.lilrajoo.routines.modes

/**
 * What one tap on the Quick Settings tile does: off -> first mode -> next mode ... -> off.
 * Returns the id to start, or null to switch the active mode off (also when there are no modes).
 */
fun nextModeId(orderedIds: List<Long>, activeId: Long?): Long? {
    if (orderedIds.isEmpty()) return null
    val index = if (activeId == null) -1 else orderedIds.indexOf(activeId)
    return when {
        index < 0 -> orderedIds.first()
        index == orderedIds.lastIndex -> null
        else -> orderedIds[index + 1]
    }
}
