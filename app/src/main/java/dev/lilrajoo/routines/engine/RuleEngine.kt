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
    /** Plain-words name of a block (id, config), e.g. "Battery level below 30"; null falls back to the id / no cause. */
    private val describe: (id: String, config: Map<String, String>) -> String? = { _, _ -> null },
) {
    private val throttle = SkipThrottle()

    /**
     * Runs enabled AUTOMATION rules where any trigger matches and all conditions hold; MACRO rules never fire here.
     * With [onlyRuleId] set, only that rule is considered (used by per-rule time alarms).
     */
    suspend fun dispatch(event: Event, ctx: BlockContext, onlyRuleId: Long? = null) {
        for (rule in rules()) {
            if (rule.kind != RuleKind.AUTOMATION) continue
            if (onlyRuleId != null && rule.id != onlyRuleId) continue
            if (!rule.enabled) {
                if (runCatching { rule.triggers.any { it.matches(event) } }.getOrDefault(false)) {
                    logSkip(rule, "Skipped: this automation is turned off")
                }
                continue
            }
            var matched: Trigger? = null
            try {
                matched = rule.triggers.firstOrNull { it.matches(event) }
                if (matched == null) continue
                val results = rule.conditions.map { it.isMet(ctx) }
                if (!results.all { it }) {
                    val unmet = explainUnmet(rule.conditions, results) { describe(it.id, it.config) }
                    logSkip(rule, skipMessage(unmet))
                    continue
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(rule.name, ActionResult(false, e.message ?: "error"))
                continue
            }
            val cause = matched ?: continue
            runActions(rule, ctx, describe(cause.id, cause.config))
        }
    }

    /** Why [ruleId] would not run on its own right now, in plain words; empty when its Only-if conditions all hold. */
    suspend fun unmetConditions(ruleId: Long, ctx: BlockContext): List<String> {
        val rule = rules().firstOrNull { it.id == ruleId } ?: return emptyList()
        val results = rule.conditions.map { it.isMet(ctx) }
        return explainUnmet(rule.conditions, results) { describe(it.id, it.config) }
    }

    private suspend fun logSkip(rule: Rule, message: String) {
        if (throttle.shouldLog(rule.id, message, clock())) log(rule.name, ActionResult(true, message))
    }

    /** Runs one rule's actions unconditionally (macros, "run another macro"); true when every action succeeded. */
    suspend fun run(ruleId: Long, ctx: BlockContext, cause: String? = null): Boolean {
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
        return withMacroChain(rule.id) { runActions(rule, ctx, cause) }
    }

    private suspend fun runActions(rule: Rule, ctx: BlockContext, cause: String? = null): Boolean {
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
            log(rule.name, if (cause == null) result else result.copy(message = "${result.message} (triggered by: $cause)"))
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
