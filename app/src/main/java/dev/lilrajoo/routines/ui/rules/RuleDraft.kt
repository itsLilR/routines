package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.data.ModeEntity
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
import dev.lilrajoo.routines.modes.MODE_TRIGGERS_PER_SIDE
import dev.lilrajoo.routines.modes.decodeModeBlocks
import dev.lilrajoo.routines.modes.encodeModeBlocks

/** One block being edited: its spec plus the param values typed so far. */
data class BlockDraft(val spec: BlockSpec, val config: Map<String, String> = emptyMap())

data class RuleDraft(
    val id: Long,
    val name: String,
    val enabled: Boolean,
    val triggers: List<BlockDraft>,
    val conditions: List<BlockDraft>,
    val actions: List<BlockDraft>,
    val kind: RuleKind = RuleKind.AUTOMATION,
    val category: String = "Other",
    val color: Int = 0,
    val icon: String = "",
) {
    companion object {
        fun empty(kind: RuleKind) = RuleDraft(0, "", true, emptyList(), emptyList(), emptyList(), kind = kind)
    }
}

data class ModeDraft(
    val id: Long,
    val name: String,
    val color: Int,
    val icon: String,
    val changes: List<BlockDraft>,
    val startTriggers: List<BlockDraft>,
    val endTriggers: List<BlockDraft>,
    val sortOrder: Int = 0,
)

/** Ids that references (place, macro, mode params) may point at. */
data class Refs(
    /** Null skips the "deleted" check (list not loaded yet); a missing id is still reported. */
    val places: Set<Long>? = emptySet(),
    val macros: Set<Long>? = emptySet(),
    val modes: Set<Long>? = emptySet(),
    /** Installed launchable packages; null skips the check (list not loaded yet). */
    val apps: Set<String>? = null,
)

/** Label shown for a reference param whose target no longer exists. */
const val DELETED = "(deleted)"

/** Problems in the params of [blocks]; empty when all are filled in and all references exist. */
fun validateBlocks(blocks: List<BlockDraft>, refs: Refs): List<String> {
    val problems = mutableListOf<String>()
    for (block in blocks) {
        for (param in block.spec.params) {
            param.onlyWhen?.let { (k, v) -> if (block.config[k] != v) continue }
            val value = block.config[param.key].orEmpty()
            if (param.optional && value.isBlank()) continue
            val isRef = param.type == ParamType.PLACE || param.type == ParamType.MACRO || param.type == ParamType.MODE
            if (isRef) {
                val known = when (param.type) {
                    ParamType.PLACE -> refs.places
                    ParamType.MACRO -> refs.macros
                    else -> refs.modes
                }
                val id = value.toLongOrNull()
                when {
                    id == null -> problems += "${block.spec.label}: Pick a ${param.label.lowercase()}"
                    known != null && id !in known -> problems += "${block.spec.label}: ${param.label} was deleted"
                }
                continue
            }
            if (param.type == ParamType.APP && value.isNotBlank() && refs.apps != null && value !in refs.apps) {
                problems += "${block.spec.label}: ${param.label} isn't installed"
                continue
            }
            val ok = when (param.type) {
                ParamType.TIME -> parseTimeOrNull(value) != null
                ParamType.CHOICE -> value in param.choices
                ParamType.NUMBER -> value.toIntOrNull()?.let {
                    (param.min == null || it >= param.min) && (param.max == null || it <= param.max)
                } == true
                else -> value.isNotBlank()
            }
            if (!ok) problems += "${block.spec.label}: ${param.label} is required"
        }
    }
    return problems
}

/** What is still missing before the rule can be saved; empty means it is valid. Macros ignore triggers and conditions. */
fun validateRule(draft: RuleDraft, refs: Refs): List<String> {
    val problems = mutableListOf<String>()
    val macro = draft.kind == RuleKind.MACRO
    if (draft.name.isBlank()) problems += if (macro) "Give the macro a name" else "Give the automation a name"
    if (!macro && draft.triggers.isEmpty()) problems += "Add at least one trigger"
    if (draft.actions.isEmpty()) problems += "Add at least one action"
    val checked = if (macro) draft.actions else draft.triggers + draft.conditions + draft.actions
    return problems + validateBlocks(checked, refs)
}

fun validateMode(draft: ModeDraft, refs: Refs): List<String> {
    val problems = mutableListOf<String>()
    if (draft.name.isBlank()) problems += "Give the mode a name"
    if (draft.changes.isEmpty()) problems += "Add at least one change"
    val tooMany = listOf(draft.startTriggers, draft.endTriggers).any { side -> side.count { it.spec.id == "trigger.time" || it.spec.id == "trigger.sun" } > MODE_TRIGGERS_PER_SIDE }
    if (tooMany) problems += "At most $MODE_TRIGGERS_PER_SIDE time or sunrise/sunset triggers each for on and off"
    return problems + validateBlocks(draft.changes + draft.startTriggers + draft.endTriggers, refs)
}

/** One line such as "Arrive at place Home -> Switch Tailscale on". */
fun summarize(draft: RuleDraft, placeName: (String) -> String): String {
    fun block(b: BlockDraft): String {
        val values = b.spec.params.mapNotNull { p ->
            b.config[p.key]?.takeIf { it.isNotBlank() }?.let { if (p.type == ParamType.PLACE) placeName(it) else it }
        }
        return (listOf(b.spec.label) + values).joinToString(" ")
    }
    val actions = if (draft.actions.isEmpty()) "no actions" else draft.actions.joinToString(", ", transform = ::block)
    if (draft.kind == RuleKind.MACRO) return actions
    val trigger = if (draft.triggers.isEmpty()) "No trigger" else draft.triggers.joinToString(" or ", transform = ::block)
    val conditions = if (draft.conditions.isEmpty()) "" else " (if " + draft.conditions.joinToString(", ", transform = ::block) + ")"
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
        triggers = rule.triggers.map { draft(it.id, it.config) },
        conditions = rule.conditions.map { draft(it.id, it.config) },
        actions = rule.actions.map { draft(it.id, it.config) },
        kind = rule.kind,
        category = rule.category,
        color = color,
        icon = icon,
    )
} catch (e: IllegalArgumentException) {
    null
}

/**
 * Throws [IllegalArgumentException] if a block rejects its config. Fields the editor does not show
 * (last run) are taken from [base], the stored row being edited.
 */
fun RuleDraft.toEntity(registry: BlockRegistry, base: RuleEntity?): RuleEntity = ruleToEntity(
    Rule(
        id = id,
        name = name.trim(),
        enabled = enabled,
        kind = kind,
        category = category,
        triggers = triggers.map { registry.create(it.spec.id, it.config) as Trigger },
        conditions = conditions.map { registry.create(it.spec.id, it.config) as Condition },
        actions = actions.map { registry.create(it.spec.id, it.config) as Action },
    ),
).copy(color = color, icon = icon, lastRunMillis = base?.lastRunMillis, lastRunOk = base?.lastRunOk)

/** Null when the mode uses a block that is no longer registered or its JSON is unreadable. */
fun ModeEntity.toDraft(registry: BlockRegistry): ModeDraft? = try {
    fun list(raw: String) = decodeModeBlocks(raw).map { (id, config) -> BlockDraft(requireNotNull(registry.spec(id)), config) }
    ModeDraft(id, name, color, icon, list(changesJson), list(startTriggersJson), list(endTriggersJson), sortOrder)
} catch (e: IllegalArgumentException) {
    // SerializationException is an IllegalArgumentException too.
    null
}

/** Throws [IllegalArgumentException] if a block rejects its config. */
fun ModeDraft.toEntity(registry: BlockRegistry): ModeEntity {
    fun enc(blocks: List<BlockDraft>): String {
        blocks.forEach { registry.create(it.spec.id, it.config) }
        return encodeModeBlocks(blocks.map { it.spec.id to it.config })
    }
    return ModeEntity(id, name.trim(), color, icon, enc(changes), enc(startTriggers), enc(endTriggers), sortOrder)
}
