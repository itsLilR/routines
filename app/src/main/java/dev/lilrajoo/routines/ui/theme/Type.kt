package dev.lilrajoo.routines.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.lilrajoo.routines.R

@OptIn(ExperimentalTextApi::class)
private fun flex(weight: FontWeight) = Font(
    R.font.google_sans_flex,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** Google Sans Flex (variable, SIL OFL 1.1), bundled in res/font. */
val GoogleSansFlex = FontFamily(
    flex(FontWeight.Normal),
    flex(FontWeight.Medium),
    flex(FontWeight.SemiBold),
    flex(FontWeight.Bold),
)

private fun TextStyle.with(weight: FontWeight) = copy(fontFamily = GoogleSansFlex, fontWeight = weight)

/** Headlines and titles SemiBold, body Regular, labels Medium. */
fun routinesTypography(base: Typography = Typography()): Typography = Typography(
    displayLarge = base.displayLarge.with(FontWeight.SemiBold),
    displayMedium = base.displayMedium.with(FontWeight.SemiBold),
    displaySmall = base.displaySmall.with(FontWeight.SemiBold),
    headlineLarge = base.headlineLarge.with(FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.with(FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.with(FontWeight.SemiBold),
    titleLarge = base.titleLarge.with(FontWeight.SemiBold),
    titleMedium = base.titleMedium.with(FontWeight.SemiBold),
    titleSmall = base.titleSmall.with(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.with(FontWeight.Normal),
    bodyMedium = base.bodyMedium.with(FontWeight.Normal),
    bodySmall = base.bodySmall.with(FontWeight.Normal),
    labelLarge = base.labelLarge.with(FontWeight.Medium),
    labelMedium = base.labelMedium.with(FontWeight.Medium),
    labelSmall = base.labelSmall.with(FontWeight.Medium),
)
