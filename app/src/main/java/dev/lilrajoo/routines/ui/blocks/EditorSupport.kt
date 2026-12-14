package dev.lilrajoo.routines.ui.blocks

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.platform.LocalContext
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.ui.rules.BlockDraft
import dev.lilrajoo.routines.ui.rules.ModeDraft
import dev.lilrajoo.routines.ui.rules.Refs
import dev.lilrajoo.routines.ui.rules.RuleDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Launchable apps as (package, label), sorted by label. */
fun launchableApps(context: Context): List<Pair<String, String>> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }
}

/** Places, macros, modes and apps for reference params, kept up to date. */
@Composable
fun rememberParamOptions(container: AppContainer): ParamOptions {
    val context = LocalContext.current.applicationContext
    // Null until loaded, so references aren't flagged as deleted while the lists are still on their way.
    val places by remember { container.placeDao.observePlaces() }.collectAsState(initial = null)
    val macros by remember { container.ruleDao.observeByKind(RuleKind.MACRO.name) }.collectAsState(initial = null)
    val modes by remember { container.modeDao.observeModes() }.collectAsState(initial = null)
    val apps by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { launchableApps(context) }.getOrDefault(emptyList()) }
    }
    return remember(places, macros, modes, apps) {
        ParamOptions(
            places = places.orEmpty().map { it.id.toString() to it.name },
            macros = macros.orEmpty().map { it.id.toString() to it.name },
            modes = modes.orEmpty().map { it.id.toString() to it.name },
            apps = apps.orEmpty(),
            appsLoaded = apps != null,
            refsLoaded = places != null && macros != null && modes != null,
        )
    }
}

fun ParamOptions.refs() = Refs(
    places = if (refsLoaded) places.mapNotNull { it.first.toLongOrNull() }.toSet() else null,
    macros = if (refsLoaded) macros.mapNotNull { it.first.toLongOrNull() }.toSet() else null,
    modes = if (refsLoaded) modes.mapNotNull { it.first.toLongOrNull() }.toSet() else null,
    apps = if (appsLoaded) apps.map { it.first }.toSet() else null,
)

@Serializable
private data class BlockDto(val id: String, val config: Map<String, String>)

@Serializable
private data class RuleDto(
    val id: Long, val name: String, val enabled: Boolean, val kind: String, val category: String,
    val color: Int, val icon: String,
    val triggers: List<BlockDto>, val conditions: List<BlockDto>, val actions: List<BlockDto>,
)

@Serializable
private data class ModeDto(
    val id: Long, val name: String, val color: Int, val icon: String, val sortOrder: Int,
    val changes: List<BlockDto>, val start: List<BlockDto>, val end: List<BlockDto>,
)

private fun List<BlockDraft>.dto() = map { BlockDto(it.spec.id, it.config) }
private fun List<BlockDto>.blocks(registry: BlockRegistry) = mapNotNull { d -> registry.spec(d.id)?.let { BlockDraft(it, d.config) } }

/** Keeps a rule draft across rotation and process death. "" stands for "not loaded yet". */
fun ruleDraftSaver(registry: BlockRegistry): Saver<RuleDraft?, String> = Saver(
    save = { d ->
        if (d == null) "" else Json.encodeToString(
            RuleDto.serializer(),
            RuleDto(d.id, d.name, d.enabled, d.kind.name, d.category, d.color, d.icon, d.triggers.dto(), d.conditions.dto(), d.actions.dto()),
        )
    },
    restore = { text ->
        if (text.isEmpty()) null else Json.decodeFromString(RuleDto.serializer(), text).let { d ->
            RuleDraft(
                d.id, d.name, d.enabled, d.triggers.blocks(registry), d.conditions.blocks(registry), d.actions.blocks(registry),
                RuleKind.valueOf(d.kind), d.category, d.color, d.icon,
            )
        }
    },
)

fun modeDraftSaver(registry: BlockRegistry): Saver<ModeDraft?, String> = Saver(
    save = { d ->
        if (d == null) "" else Json.encodeToString(
            ModeDto.serializer(),
            ModeDto(d.id, d.name, d.color, d.icon, d.sortOrder, d.changes.dto(), d.startTriggers.dto(), d.endTriggers.dto()),
        )
    },
    restore = { text ->
        if (text.isEmpty()) null else Json.decodeFromString(ModeDto.serializer(), text).let { d ->
            ModeDraft(d.id, d.name, d.color, d.icon, d.changes.blocks(registry), d.start.blocks(registry), d.end.blocks(registry), d.sortOrder)
        }
    },
)
