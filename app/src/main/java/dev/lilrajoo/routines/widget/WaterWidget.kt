package dev.lilrajoo.routines.widget

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.unit.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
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
import dev.lilrajoo.routines.ui.water.displayMaxMl
import dev.lilrajoo.routines.ui.water.fillFraction
import dev.lilrajoo.routines.ui.water.formatLitres
import dev.lilrajoo.routines.ui.water.streakFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Everything the layouts show, read once per provideGlance call. */
private data class WidgetData(
    val totalMl: Int,
    val goalMl: Int,
    val quickAmounts: List<Int>,
    val lastDrinkMillis: Long?,
    val streakDays: Int = 0,
    val failed: Boolean = false,
)

class WaterWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = try {
            val container = (context.applicationContext as RoutinesApp).container
            val drinks = container.waterRepository.todayDrinks().first()
            WidgetData(
                totalMl = drinks.sumOf { it.ml },
                goalMl = container.settings.goalMl.first(),
                quickAmounts = container.settings.quickAmountsMl.first(),
                lastDrinkMillis = drinks.maxOfOrNull { it.timestampMillis },
                streakDays = streakFlow(container).first().days,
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
                streakFlow(container),
            ) { drinks, goal, quick, streak ->
                WidgetData(
                    totalMl = drinks.sumOf { it.ml },
                    goalMl = goal,
                    quickAmounts = quick,
                    lastDrinkMillis = drinks.maxOfOrNull { it.timestampMillis },
                    streakDays = streak.days,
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
        val layout = widgetLayout(
            LocalSize.current,
            data.quickAmounts,
            LocalContext.current.resources.configuration.fontScale,
        )
        val maxMl = displayMaxMl(data.totalMl, data.goalMl)
        val fraction = fillFraction(data.totalMl, maxMl)
        val total = if (data.failed) "\u2014" else formatLitres(data.totalMl)
        val streak = if (data.failed) null else streakCaption(data.streakDays)
        val goal = if (data.failed) "" else captionLine("of ${formatLitres(maxMl)}", streak)
        val progress = if (data.failed) "\u2014" else "${formatLitres(data.totalMl)} / ${formatLitres(maxMl)}"
        val open = layout.tapAmount?.let { actionRunCallback<LogDrinkAction>(LogDrinkAction.paramsFor(it)) }
            ?: actionStartActivity(
                Intent(LocalContext.current, MainActivity::class.java).putExtra("tab", "water"),
            )
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(24.dp)
                .padding(layout.padding)
                .clickable(open),
            contentAlignment = Alignment.Center,
        ) {
            when (layout.bucket) {
                Bucket.TINY -> Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Bottle(fraction, GlanceModifier.fillMaxWidth().defaultWeight())
                    Spacer(GlanceModifier.height(2.dp))
                    ProgressText(total, 13.sp)
                }
                Bucket.SMALL -> Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Bottle(fraction, GlanceModifier.width(layout.bottleWidth).fillMaxHeight())
                    Spacer(GlanceModifier.width(8.dp))
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProgressText(total, 15.sp)
                        if (goal.isNotEmpty() && layout.showGoal) Caption(goal, 11.sp)
                    }
                    if (layout.buttons.isNotEmpty()) Spacer(GlanceModifier.width(8.dp))
                    ButtonRow(layout.buttons, layout.buttonHeight, layout.compact)
                }
                Bucket.MEDIUM -> Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Bottle(fraction, GlanceModifier.width(layout.bottleWidth).fillMaxHeight())
                    Spacer(GlanceModifier.width(8.dp))
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProgressText(total, 18.sp)
                        if (goal.isNotEmpty() && layout.showGoal) Caption(goal, 12.sp)
                        if (layout.buttons.isNotEmpty()) Spacer(GlanceModifier.height(8.dp))
                        layout.buttons.forEachIndexed { i, ml ->
                            if (i > 0) Spacer(GlanceModifier.height(BUTTON_GAP))
                            AmountButton(ml, layout.buttonHeight, layout.compact, GlanceModifier.fillMaxWidth())
                        }
                    }
                }
                Bucket.LARGE -> Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Bottle(fraction, GlanceModifier.width(layout.bottleWidth).fillMaxHeight())
                    Spacer(GlanceModifier.width(12.dp))
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProgressText(progress, 18.sp)
                        Spacer(GlanceModifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = fraction,
                            modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                            color = GlanceTheme.colors.primary,
                            backgroundColor = GlanceTheme.colors.surfaceVariant,
                        )
                        Spacer(GlanceModifier.height(8.dp))
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) { ButtonRow(layout.buttons, layout.buttonHeight, layout.compact) }
                        if (layout.showLast) {
                            Spacer(GlanceModifier.height(6.dp))
                            Caption(captionLine(lastDrinkLabel(data.lastDrinkMillis), streak), 12.sp)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ProgressText(text: String, size: androidx.compose.ui.unit.TextUnit) {
        Text(
            text,
            maxLines = 1,
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = size,
                fontWeight = FontWeight.Bold,
            ),
        )
    }

    @Composable
    private fun Caption(text: String, size: androidx.compose.ui.unit.TextUnit) {
        Text(
            text,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = size),
        )
    }

    @Composable
    private fun Bottle(fraction: Float, modifier: GlanceModifier) {
        Image(
            provider = ImageProvider(BOTTLES[bottleLevel(fraction)]),
            contentDescription = "Water bottle ${(fraction * 100).toInt()}% full",
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }

    @Composable
    private fun ButtonRow(amounts: List<Int>, height: Dp, compact: Boolean) {
        amounts.forEachIndexed { i, ml ->
            if (i > 0) Spacer(GlanceModifier.width(BUTTON_GAP))
            AmountButton(ml, height, compact, GlanceModifier)
        }
    }

    /** One quick-add button; every button carries its own ml in its own callback. */
    @Composable
    private fun AmountButton(ml: Int, height: Dp, compact: Boolean, modifier: GlanceModifier) {
        Box(
            modifier = modifier
                .height(height)
                .background(ImageProvider(R.drawable.widget_button_bg))
                .padding(horizontal = if (compact) 7.dp else 9.dp)
                .clickable(actionRunCallback<LogDrinkAction>(LogDrinkAction.paramsFor(ml))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                buttonLabel(ml),
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = if (compact) 11.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }

    private companion object {
        const val TAG = "WaterWidget"
        val BOTTLES = intArrayOf(
            R.drawable.widget_bottle_0, R.drawable.widget_bottle_1, R.drawable.widget_bottle_2,
            R.drawable.widget_bottle_3, R.drawable.widget_bottle_4, R.drawable.widget_bottle_5,
            R.drawable.widget_bottle_6, R.drawable.widget_bottle_7, R.drawable.widget_bottle_8,
            R.drawable.widget_bottle_9, R.drawable.widget_bottle_10,
        )
    }
}

// App accent: blue #2F5BEA to purple #9B4DFF (buttons use the gradient drawable, the progress bar uses primary, so no secondary colours are needed).
private val WidgetColors = ColorProviders(
    light = lightColorScheme(
        primary = Color(0xFF2F5BEA),
        onPrimary = Color.White,
        surfaceVariant = Color(0xFFE3E6F5),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF7C9BFF),
        onPrimary = Color.White,
        surfaceVariant = Color(0xFF3A3F55),
    ),
)
