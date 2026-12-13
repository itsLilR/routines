package dev.lilrajoo.routines.ui.water

/** Fraction of the goal reached, clamped to 0..1; 0 when there is no goal. */
fun fillFraction(totalMl: Int, goalMl: Int): Float {
    if (goalMl <= 0) return 0f
    return (totalMl.toFloat() / goalMl).coerceIn(0f, 1f)
}

/**
 * The scale the bottle fills to: the goal until it is reached, then the next whole litre above
 * the total (2.6 L drunk on a 2.5 L goal -> 3 L; exactly 3 L -> 4 L).
 */
fun displayMaxMl(totalMl: Int, goalMl: Int): Int =
    if (totalMl < goalMl) goalMl else (totalMl / 1000 + 1) * 1000

/** Millilitres as litres with trailing zeros dropped: 1250 -> "1.25 L", 0 -> "0 L". */
fun formatLitres(ml: Int): String {
    val litres = java.math.BigDecimal(ml).movePointLeft(3).stripTrailingZeros()
    return (if (litres.signum() == 0) "0" else litres.toPlainString()) + " L"
}

const val GOAL_MIN_ML = 500
const val GOAL_MAX_ML = 6000
const val QUICK_MIN_ML = 50
const val QUICK_MAX_ML = 2000
const val QUICK_MAX_COUNT = 6

/** The goal in whole ml, or null if [text] is not a number in 500..6000. */
fun parseGoal(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in GOAL_MIN_ML..GOAL_MAX_ML }

/** The sorted list with [text] added, or null if it is invalid, a duplicate, or the list is full. */
fun addQuickAmount(existing: List<Int>, text: String): List<Int>? {
    val ml = text.trim().toIntOrNull() ?: return null
    if (ml !in QUICK_MIN_ML..QUICK_MAX_ML || ml in existing || existing.size >= QUICK_MAX_COUNT) return null
    return (existing + ml).sorted()
}

/** The reminder window needs a whole-hour start strictly before its end. */
fun isValidWindow(startHour: Int, endHour: Int): Boolean =
    startHour in 0..23 && endHour in 0..23 && endHour > startHour
