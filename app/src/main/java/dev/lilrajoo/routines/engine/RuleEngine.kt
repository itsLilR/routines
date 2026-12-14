package dev.lilrajoo.routines.engine

import dev.lilrajoo.routines.engine.blocks.withMacroChain
import kotlin.coroutines.cancellation.CancellationException

class RuleEngine(
    /** Every rule, enabled or not; [dispatch] skips disabled ones, [run] does not. */
    private val rules: suspend () -> List<Rule>,
    private val log: suspend (ruleName: String, result: ActionResult) -> Unit,
    private val setLastRun: suspend (ruleId: Long, millis: Long, ok: Boolean) -> Unit = { _, _, _ -> },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Ids of every stored rule, loadable or not; lets [run] tell "deleted" from "could not be loaded". */
    private val storedIds: (suspend () -> Set<Long>)? = null,
) {
    /**
     * Runs enabled AUTOMATION rules where any trigger matches and all conditions hold; MACRO rules never fire here.
     * With [onlyRuleId] set, only that rule is considered (used by per-rule time alarms).
     */
    suspend fun dispatch(event: Event, ctx: BlockContext, onlyRuleId: Long? = null) {
        for (rule in rules()) {
            if (!rule.enabled || rule.kind != RuleKind.AUTOMATION) continue
            if (onlyRuleId != null && rule.id != onlyRuleId) continue
            val shouldRun = try {
                rule.triggers.any { it.matches(event) } && rule.conditions.all { it.isMet(ctx) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(rule.name, ActionResult(false, e.message ?: "error"))
                continue
            }
            if (!shouldRun) continue
            runActions(rule, ctx)
        }
    }

    /** Runs one rule's actions unconditionally (macros, "run another macro"); true when every action succeeded. */
    suspend fun run(ruleId: Long, ctx: BlockContext): Boolean {
        val rule = rules().firstOrNull { it.id == ruleId }
        if (rule == null) {
            val stored = try {
                storedIds?.invoke()?.contains(ruleId) == true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            val why = if (stored) "Rule could not be loaded" else "Rule no longer exists"
            log("Rule #$ruleId", ActionResult(false, why))
            return false
        }
        return withMacroChain(rule.id) { runActions(rule, ctx) }
    }

    private suspend fun runActions(rule: Rule, ctx: BlockContext): Boolean {
        var allOk = true
        for (action in rule.actions) {
            val result = try {
                action.run(ctx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ActionResult(false, e.message ?: "error")
            }
            if (!result.ok) allOk = false
            log(rule.name, result)
        }
        try {
            setLastRun(rule.id, clock(), allOk)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log(rule.name, ActionResult(false, "Could not record last run: ${e.message ?: "error"}"))
        }
        return allOk
    }
}
