package dev.lilrajoo.routines.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Rule
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.engine.Trigger
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Entity(tableName = "rules")
@Serializable
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val enabled: Boolean,
    val kind: String,
    val category: String,
    val triggersJson: String,
    val conditionsJson: String,
    val actionsJson: String,
    val color: Int,
    val icon: String,
    val lastRunMillis: Long?,
    val lastRunOk: Boolean?,
)

@Entity(tableName = "modes")
@Serializable
data class ModeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
    val icon: String,
    val changesJson: String,
    val startTriggersJson: String,
    val endTriggersJson: String,
    val sortOrder: Int,
)

/** The single active mode (slot 0); [savedJson] maps change index (as string) to the value captured when it started. */
@Entity(tableName = "active_mode")
data class ActiveModeEntity(
    @PrimaryKey val slot: Int = 0,
    val modeId: Long,
    val startedMillis: Long,
    val savedJson: String,
)

@Entity(tableName = "places")
@Serializable
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "areas",
    foreignKeys = [
        ForeignKey(
            entity = PlaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["placeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("placeId")],
)
@Serializable
data class AreaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: Long,
    val lat: Double,
    val lng: Double,
    val radiusM: Float,
)

@Entity(tableName = "drinks")
data class DrinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val ml: Int,
)

@Entity(tableName = "log")
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val title: String,
    val ok: Boolean,
    val message: String,
)

@Serializable
private data class BlockJson(val id: String, val config: Map<String, String> = emptyMap())

private val json = Json { encodeDefaults = true }
private val blockListSerializer = ListSerializer(BlockJson.serializer())
private val configSerializer = MapSerializer(String.serializer(), String.serializer())

/** Throws [IllegalArgumentException] if the registry cannot create one of the rule's blocks. */
fun RuleEntity.toRule(registry: BlockRegistry): Rule {
    val triggers = json.decodeFromString(blockListSerializer, triggersJson)
        .map { registry.create(it.id, it.config) as Trigger }
    val conditions = json.decodeFromString(blockListSerializer, conditionsJson)
        .map { registry.create(it.id, it.config) as Condition }
    val actions = json.decodeFromString(blockListSerializer, actionsJson)
        .map { registry.create(it.id, it.config) as Action }
    val ruleKind = requireNotNull(RuleKind.entries.firstOrNull { it.name == kind }) { "Unknown rule kind: $kind" }
    return Rule(id, name, enabled, ruleKind, category, triggers, conditions, actions)
}

/** The package of the first "Open an app" action, or null when there is none or the actions can't be read. */
fun RuleEntity.openedApp(): String? = try {
    json.decodeFromString(blockListSerializer, actionsJson)
        .firstOrNull { it.id == "action.open_app" && !it.config["app"].isNullOrBlank() }
        ?.config?.get("app")
} catch (e: IllegalArgumentException) {
    null
}

/** Colour, icon and last-run fields take their defaults; callers that own them copy the result. */
fun ruleToEntity(rule: Rule): RuleEntity = RuleEntity(
    id = rule.id,
    name = rule.name,
    enabled = rule.enabled,
    kind = rule.kind.name,
    category = rule.category,
    triggersJson = json.encodeToString(
        blockListSerializer,
        rule.triggers.map { BlockJson(it.id, it.config) },
    ),
    conditionsJson = json.encodeToString(
        blockListSerializer,
        rule.conditions.map { BlockJson(it.id, it.config) },
    ),
    actionsJson = json.encodeToString(
        blockListSerializer,
        rule.actions.map { BlockJson(it.id, it.config) },
    ),
    color = 0,
    icon = "",
    lastRunMillis = null,
    lastRunOk = null,
)
