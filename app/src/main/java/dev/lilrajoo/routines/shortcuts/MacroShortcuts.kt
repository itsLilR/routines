package dev.lilrajoo.routines.shortcuts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.IconCompat
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.R
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.data.openedApp
import dev.lilrajoo.routines.engine.AndroidBlockContext
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.ui.blocks.gradientFor
import dev.lilrajoo.routines.widget.MacrosWidget
import androidx.glance.appwidget.updateAll
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** App-icon shortcuts and widget chips show at most this many macros; the rest stay in the app. */
const val MACRO_SURFACE_MAX = 4

/** The macros that get a surface outside the app: the first [MACRO_SURFACE_MAX], in list order. Pure so tests can cover it. */
fun surfaceMacros(macros: List<Triple<Long, String, Int>>): List<Triple<Long, String, Int>> = macros.take(MACRO_SURFACE_MAX)

/** Dynamic shortcut ids are the macro id; the same id is used for pinned shortcuts so Android can disable them. */
fun shortcutId(macroId: Long) = "macro-$macroId"

private fun runIntent(context: Context, macroId: Long) =
    Intent(context, RunMacroActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(RunMacroActivity.EXTRA_ID, macroId)

private fun iconFor(context: Context, color: Int): IconCompat {
    val size = 192
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = gradientFor(color).first.toArgb() })
    val bolt = ContextCompat.getDrawable(context, R.drawable.ic_macro_bolt)
    if (bolt != null) {
        val pad = size / 4
        bolt.setBounds(pad, pad, size - pad, size - pad)
        bolt.draw(canvas)
    }
    return IconCompat.createWithBitmap(bmp)
}

/** The icon of the app [pkg], or null when it isn't installed or can't be drawn. */
private fun appIcon(context: Context, pkg: String): IconCompat? = try {
    val size = 192
    val icon = context.packageManager.getApplicationIcon(pkg)
    if (icon is AdaptiveIconDrawable) {
        // Draw both full layers so the launcher applies its own shape, the same as for the app's own icon.
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        listOfNotNull(icon.background, icon.foreground).forEach {
            it.setBounds(0, 0, size, size)
            it.draw(canvas)
        }
        IconCompat.createWithAdaptiveBitmap(bmp)
    } else {
        IconCompat.createWithBitmap(icon.toBitmap(size, size))
    }
} catch (e: Exception) {
    Log.w("MacroShortcuts", "No icon for $pkg", e)
    null
}

/** A macro that opens an app wears that app's icon; any other gets the bolt in its colour. */
private fun shortcutFor(context: Context, macro: RuleEntity) =
    ShortcutInfoCompat.Builder(context, shortcutId(macro.id))
        .setShortLabel(macro.name.take(24))
        .setLongLabel(macro.name)
        .setIcon(macro.openedApp()?.let { appIcon(context, it) } ?: iconFor(context, macro.color))
        .setIntent(runIntent(context, macro.id))
        .build()

/** Asks the launcher to pin a shortcut that runs this macro. Returns false when pinning is not supported. */
fun requestPinMacro(context: Context, macro: RuleEntity): Boolean {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
    return ShortcutManagerCompat.requestPinShortcut(context, shortcutFor(context, macro), null)
}

/** Runs a macro by id and returns the message to show; used by the shortcut activity. */
suspend fun runMacroForShortcut(context: Context, container: AppContainer, id: Long): String {
    val rule = container.ruleDao.byId(id)
    if (rule == null || rule.kind != RuleKind.MACRO.name) return "That macro was deleted"
    val ok = try {
        container.engine.run(id, AndroidBlockContext(context.applicationContext, container.settings))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("MacroShortcuts", "Running macro from a shortcut failed", e)
        false
    }
    return if (ok) "Ran ${rule.name}" else "${rule.name} had problems — see Log"
}

/** Keeps the app-icon shortcuts, pinned shortcuts and the Macros widget in step with the macro list. */
fun startMacroSurfaceRefresh(context: Context, container: AppContainer) {
    val app = context.applicationContext
    container.appScope.launch {
        try {
            container.ruleDao.observeByKind(RuleKind.MACRO.name).collect { all ->
                val macros = all.map { Triple(it.id, it.name, it.color) }
                try {
                    val shown = surfaceMacros(macros).map { it.first }.toSet()
                    ShortcutManagerCompat.setDynamicShortcuts(app, all.filter { it.id in shown }.map { shortcutFor(app, it) })
                    val pinned = ShortcutManagerCompat.getShortcuts(app, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }.toSet()
                    val alive = all.map { shortcutId(it.id) }.toSet()
                    val dead = pinned.filter { it.startsWith("macro-") && it !in alive }
                    if (dead.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(app, dead, "That macro was deleted")
                    // Keep pinned copies in step with renames and colour changes.
                    ShortcutManagerCompat.updateShortcuts(app, all.filter { shortcutId(it.id) in pinned }.map { shortcutFor(app, it) })
                    MacrosWidget().updateAll(app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("MacroShortcuts", "Updating macro shortcuts failed", e)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MacroShortcuts", "Watching macros failed", e)
        }
    }
}
