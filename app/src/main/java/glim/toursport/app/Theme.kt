package glim.toursport.app

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*

@OptIn(ExperimentalTextApi::class)
private val fredoka = FontFamily(listOf(400, 500, 600, 700).map {
    Font(R.font.fredoka, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

private fun TextStyle.f(w: Int) = copy(fontFamily = fredoka, fontWeight = FontWeight(w))

fun glimTypography(): Typography = Typography().let { t -> Typography(
    displayLarge = t.displayLarge.f(600), displayMedium = t.displayMedium.f(600), displaySmall = t.displaySmall.f(600),
    headlineLarge = t.headlineLarge.f(600), headlineMedium = t.headlineMedium.f(600), headlineSmall = t.headlineSmall.f(600),
    titleLarge = t.titleLarge.f(500), titleMedium = t.titleMedium.f(500), titleSmall = t.titleSmall.f(500),
    bodyLarge = t.bodyLarge.f(400), bodyMedium = t.bodyMedium.f(400), bodySmall = t.bodySmall.f(400),
    labelLarge = t.labelLarge.f(600), labelMedium = t.labelMedium.f(500), labelSmall = t.labelSmall.f(500),
    displayLargeEmphasized = t.displayLargeEmphasized.f(700), displayMediumEmphasized = t.displayMediumEmphasized.f(700),
    displaySmallEmphasized = t.displaySmallEmphasized.f(700), headlineLargeEmphasized = t.headlineLargeEmphasized.f(700),
    headlineMediumEmphasized = t.headlineMediumEmphasized.f(700), headlineSmallEmphasized = t.headlineSmallEmphasized.f(700),
    titleLargeEmphasized = t.titleLargeEmphasized.f(700), titleMediumEmphasized = t.titleMediumEmphasized.f(600),
    titleSmallEmphasized = t.titleSmallEmphasized.f(600), bodyLargeEmphasized = t.bodyLargeEmphasized.f(500),
    bodyMediumEmphasized = t.bodyMediumEmphasized.f(500), bodySmallEmphasized = t.bodySmallEmphasized.f(500),
    labelLargeEmphasized = t.labelLargeEmphasized.f(700), labelMediumEmphasized = t.labelMediumEmphasized.f(600),
    labelSmallEmphasized = t.labelSmallEmphasized.f(600),
) }
