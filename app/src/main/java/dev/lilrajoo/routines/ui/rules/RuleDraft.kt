package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.data.ruleToEntity
import dev.lilrajoo.routines.data.toRule
import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.Rule
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.engine.Trigger
import dev.lilrajoo.routines.engine.blocks.parseTimeOrNull

/** One block being edited: its spec plus the param values typed so far. */
data class BlockDraft(val spec: BlockSpec, val config: Map<String, String> = emptyMap())

data class RuleDraft(
    val id: Long,
    val name: String,
    val enabled: Boolean,
    val trigger: BlockDraft?,
    val conditions: List<BlockDraft>,
    val actions: List<BlockDraft>,
) {
    companion object {
        fun empty() = RuleDraft(0, "", true, null, emptyList(), emptyList())
    }
}

/** What is still missing before the rule can be saved; empty means it is valid. */
fun validateRule(draft: RuleDraft, existingPlaceIds: Set<Long>): List<String> {
    val problems = mutableListOf<String>()
    if (draft.name.isBlank()) problems += "Give the rule a name"
    if (draft.trigger == null) problems += "Pick a trigger"
    if (draft.actions.isEmpty()) problems += "Add at least one action"
    for (block in listOfNotNull(draft.trigger) + draft.conditions + draft.actions) {
        for (param in block.spec.params) {
            param.onlyWhen?.let { (k, v) -> if (block.config[k] != v) continue }
            val value = block.config[param.key].orEmpty()
            if (param.type == ParamType.PLACE) {
                if (value.toLongOrNull() !in existingPlaceIds) problems += "${block.spec.label}: Pick a place"
                continue
            }
            val ok = when (param.type) {
                ParamType.PLACE -> true
                ParamType.TIME -> parseTimeOrNull(value) != null
                ParamType.CHOICE -> value in param.choices
                ParamType.TEXT, ParamType.APP, ParamType.MACRO, ParamType.MODE -> value.isNotBlank()
                ParamType.NUMBER -> value.toIntOrNull()?.let {
                    (param.min == null || it >= param.min) && (param.max == null || it <= param.max)
                } == true
            }
            if (!ok) problems += "${block.spec.label}: ${param.label} is required"
        }
    }
    return problems
}

/** One line such as "Arrive at place Home -> Switch Tailscale on". */
fun summarize(draft: RuleDraft, placeName: (String) -> String): String {
    fun block(b: BlockDraft): String {
        val values = b.spec.params.mapNotNull { p ->
            b.config[p.key]?.takeIf { it.isNotBlank() }?.let { if (p.type == ParamType.PLACE) placeName(it) else it }
        }
        return (listOf(b.spec.label) + values).joinToString(" ")
    }
    val trigger = draft.trigger?.let(::block) ?: "No trigger"
    val conditions = if (draft.conditions.isEmpty()) "" else " (if " + draft.conditions.joinToString(", ", transform = ::block) + ")"
    val actions = if (draft.actions.isEmpty()) "no actions" else draft.actions.joinToString(", ", transform = ::block)
    return "$trigger$conditions \u2192 $actions"
}

/** Null when the rule uses a block that is no longer registered. */
fun RuleEntity.toDraft(registry: BlockRegistry): RuleDraft? = try {
    val rule = toRule(registry)
    fun draft(id: String, config: Map<String, String>) = BlockDraft(requireNotNull(registry.spec(id)), config)
    RuleDraft(
        id = rule.id,
        name = rule.name,
        enabled = rule.enabled,
        // Task 6 replaces this editor; until then it edits only the first trigger.
        trigger = rule.triggers.firstOrNull()?.let { draft(it.id, it.config) },
        conditions = rule.conditions.map { draft(it.id, it.config) },
        actions = rule.actions.map { draft(it.id, it.config) },
    )
} catch (e: IllegalArgumentException) {
    null
}

/** Throws [IllegalArgumentException] if the draft has no trigger or a block rejects its config. */
fun RuleDraft.toEntity(registry: BlockRegistry): RuleEntity {
    val t = requireNotNull(trigger) { "No trigger" }
    return ruleToEntity(
        Rule(
            id = id,
            name = name.trim(),
            enabled = enabled,
            kind = RuleKind.AUTOMATION,
            category = "Other",
            triggers = listOf(registry.create(t.spec.id, t.config) as Trigger),
            conditions = conditions.map { registry.create(it.spec.id, it.config) as Condition },
            actions = actions.map { registry.create(it.spec.id, it.config) as Action },
        ),
    )
}
