package dev.lilrajoo.routines.engine

import kotlin.coroutines.cancellation.CancellationException

class RuleEngine(
    private val rules: suspend () -> List<Rule>,
    private val log: suspend (ruleName: String, result: ActionResult) -> Unit,
) {
    /** Runs matching rules; with [onlyRuleId] set, only that rule is considered (used by per-rule time alarms). */
    suspend fun dispatch(event: Event, ctx: BlockContext, onlyRuleId: Long? = null) {
        for (rule in rules()) {
            if (!rule.enabled) continue
            if (onlyRuleId != null && rule.id != onlyRuleId) continue
            val shouldRun = try {
                rule.trigger.matches(event) && rule.conditions.all { it.isMet(ctx) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(rule.name, ActionResult(false, e.message ?: "error"))
                continue
            }
            if (!shouldRun) continue
            for (action in rule.actions) {
                val result = try {
                    action.run(ctx)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ActionResult(false, e.message ?: "error")
                }
                log(rule.name, result)
            }
        }
    }
}
