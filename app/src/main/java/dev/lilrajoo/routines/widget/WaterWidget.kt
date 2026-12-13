package dev.lilrajoo.routines.widget

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import android.content.Intent
import androidx.glance.LocalContext
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import dev.lilrajoo.routines.MainActivity
import dev.lilrajoo.routines.R
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.ui.water.fillFraction
import dev.lilrajoo.routines.ui.water.formatLitres
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Everything the layouts show, read once per provideGlance call. */
private data class WidgetData(
    val totalMl: Int,
    val goalMl: Int,
    val quickAmounts: List<Int>,
    val lastDrinkMillis: Long?,
    val failed: Boolean = false,
)

class WaterWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL_SIZE, MEDIUM_SIZE, LARGE_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = try {
            val container = (context.applicationContext as RoutinesApp).container
            val drinks = container.waterRepository.todayDrinks().first()
            WidgetData(
                totalMl = drinks.sumOf { it.ml },
                goalMl = container.settings.goalMl.first(),
                quickAmounts = container.settings.quickAmountsMl.first(),
                lastDrinkMillis = drinks.maxOfOrNull { it.timestampMillis },
            )
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Reading widget state failed", e)
            WidgetData(0, 0, emptyList(), null, failed = true)
        }
        provideContent {
            // Collected inside the session so updateAll() recomposes with fresh data, not the first snapshot.
            val live = liveData(context, data)
            GlanceTheme(colors = WidgetColors) {
                Content(live)
            }
        }
    }

    @Composable
    private fun liveData(context: Context, initial: WidgetData): WidgetData {
        if (initial.failed) return initial
        val flow = remember(context) {
            val container = (context.applicationContext as RoutinesApp).container
            combine(
                container.waterRepository.todayDrinks(),
                container.settings.goalMl,
                container.settings.quickAmountsMl,
            ) { drinks, goal, quick ->
                WidgetData(
                    totalMl = drinks.sumOf { it.ml },
                    goalMl = goal,
                    quickAmounts = quick,
                    lastDrinkMillis = drinks.maxOfOrNull { it.timestampMillis },
                )
            }.catch { e ->
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                Log.e(TAG, "Observing widget state failed", e)
            }
        }
        return flow.collectAsState(initial).value
    }

    @Composable
    private fun Content(data: WidgetData) {
        val bucket = sizeBucket(LocalSize.current)
        val fraction = fillFraction(data.totalMl, data.goalMl)
        val progress = if (data.failed) "\u2014" else "${formatLitres(data.totalMl)} / ${formatLitres(data.goalMl)}"
        val total = if (data.failed) "\u2014" else formatLitres(data.totalMl)
        val goal = if (data.failed) "" else "of ${formatLitres(data.goalMl)}"
        val open = actionStartActivity(
            Intent(LocalContext.current, MainActivity::class.java).putExtra("tab", "water"),
        )
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(if (bucket == Bucket.SMALL) 4.dp else 8.dp)
                .clickable(open),
        ) {
            when (bucket) {
                Bucket.SMALL -> Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProgressText(total, 12.sp)
                    Spacer(GlanceModifier.height(2.dp))
                    AmountButton(data.quickAmounts.firstOrNull() ?: DEFAULT_AMOUNT, compact = true)
                }
                Bucket.MEDIUM -> Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Bottle(fraction, GlanceModifier.fillMaxHeight().width(28.dp))
                    Spacer(GlanceModifier.width(8.dp))
                    Column(verticalAlignment = Alignment.CenterVertically) {
                        ProgressText(total, 14.sp)
                        if (goal.isNotEmpty()) {
                            Text(
                                goal,
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        data.quickAmounts.take(2).ifEmpty { listOf(DEFAULT_AMOUNT) }.forEach {
                            AmountButton(it)
                            Spacer(GlanceModifier.height(4.dp))
                        }
                    }
                }
                Bucket.LARGE -> Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Bottle(fraction, GlanceModifier.fillMaxHeight().width(56.dp))
                    Spacer(GlanceModifier.width(12.dp))
                    Column(verticalAlignment = Alignment.CenterVertically) {
                        ProgressText(progress)
                        Text(
                            lastDrinkLabel(data.lastDrinkMillis),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                        )
                        Spacer(GlanceModifier.height(6.dp))
                        Row {
                            data.quickAmounts.sorted().take(4).ifEmpty { listOf(DEFAULT_AMOUNT) }.forEach {
                                AmountButton(it)
                                Spacer(GlanceModifier.width(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ProgressText(text: String, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
        Text(
            text,
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = size,
                fontWeight = FontWeight.Bold,
            ),
        )
    }

    @Composable
    private fun Bottle(fraction: Float, modifier: GlanceModifier) {
        Image(
            provider = ImageProvider(BOTTLES[bottleLevel(fraction)]),
            contentDescription = "Water bottle ${(fraction * 100).toInt()}% full",
            modifier = modifier,
        )
    }

    @Composable
    private fun AmountButton(ml: Int, compact: Boolean = false) {
        Box(
            modifier = GlanceModifier
                .background(GlanceTheme.colors.primary)
                .cornerRadius(16.dp)
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 3.dp else 6.dp)
                .clickable(actionRunCallback<LogDrinkAction>(actionParametersOf(LogDrinkAction.ML_KEY to ml))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "+$ml",
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimary,
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }

    private companion object {
        const val TAG = "WaterWidget"
        const val DEFAULT_AMOUNT = 250
        val BOTTLES = intArrayOf(
            R.drawable.widget_bottle_0, R.drawable.widget_bottle_1, R.drawable.widget_bottle_2,
            R.drawable.widget_bottle_3, R.drawable.widget_bottle_4, R.drawable.widget_bottle_5,
            R.drawable.widget_bottle_6, R.drawable.widget_bottle_7, R.drawable.widget_bottle_8,
            R.drawable.widget_bottle_9, R.drawable.widget_bottle_10,
        )
    }
}

private val WidgetColors = ColorProviders(
    light = lightColorScheme(),
    dark = darkColorScheme(),
)
