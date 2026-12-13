package dev.lilrajoo.routines.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Rule
import dev.lilrajoo.routines.engine.Trigger
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val enabled: Boolean,
    val triggerId: String,
    val triggerConfigJson: String,
    val conditionsJson: String,
    val actionsJson: String,
)

@Entity(tableName = "places")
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
    val trigger = registry.create(
        triggerId,
        json.decodeFromString(configSerializer, triggerConfigJson),
    ) as Trigger
    val conditions = json.decodeFromString(blockListSerializer, conditionsJson)
        .map { registry.create(it.id, it.config) as Condition }
    val actions = json.decodeFromString(blockListSerializer, actionsJson)
        .map { registry.create(it.id, it.config) as Action }
    return Rule(id, name, enabled, trigger, conditions, actions)
}

fun ruleToEntity(rule: Rule): RuleEntity = RuleEntity(
    id = rule.id,
    name = rule.name,
    enabled = rule.enabled,
    triggerId = rule.trigger.id,
    triggerConfigJson = json.encodeToString(configSerializer, rule.trigger.config),
    conditionsJson = json.encodeToString(
        blockListSerializer,
        rule.conditions.map { BlockJson(it.id, it.config) },
    ),
    actionsJson = json.encodeToString(
        blockListSerializer,
        rule.actions.map { BlockJson(it.id, it.config) },
    ),
)
