package com.app.smartform.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.app.smartform.R

/** Lexend, drawn to be easy to read. Licence: assets/licenses/lexend-OFL.txt */
@OptIn(ExperimentalTextApi::class)
val Lexend = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.lexend, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    }
)

val Typography = Typography().run {
    fun TextStyle.lexend() = copy(fontFamily = Lexend)
    copy(
        displayLarge = displayLarge.lexend(),
        displayMedium = displayMedium.lexend(),
        displaySmall = displaySmall.lexend(),
        headlineLarge = headlineLarge.lexend(),
        headlineMedium = headlineMedium.lexend(),
        headlineSmall = headlineSmall.lexend(),
        titleLarge = titleLarge.lexend(),
        titleMedium = titleMedium.lexend(),
        titleSmall = titleSmall.lexend(),
        bodyLarge = bodyLarge.lexend(),
        bodyMedium = bodyMedium.lexend(),
        bodySmall = bodySmall.lexend(),
        labelLarge = labelLarge.lexend(),
        labelMedium = labelMedium.lexend(),
        labelSmall = labelSmall.lexend()
    )
}
