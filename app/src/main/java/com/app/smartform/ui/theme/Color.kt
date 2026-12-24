package com.app.smartform.ui.theme

import androidx.compose.ui.graphics.Color
import com.app.smartform.reps.RepRating

// ---------------------------------------------------------------------------
// SmartForm — dark athletic / neon palette
// ---------------------------------------------------------------------------

// Surfaces (blue-charcoal, darkest -> lightest)
val Charcoal900 = Color(0xFF0B0F14) // app background / window
val Charcoal800 = Color(0xFF12171F) // base surface
val Charcoal700 = Color(0xFF1A212B) // elevated card
val Charcoal600 = Color(0xFF232C38) // higher elevation / chips
val OutlineDim = Color(0xFF2A333F)
val OutlineFaint = Color(0xFF1E2732)

// Ink
val InkHigh = Color(0xFFECF1F6)
val InkMuted = Color(0xFF93A0B0)

// Brand accents
val NeonLime = Color(0xFFC6FF3D)     // primary accent
val ElectricCyan = Color(0xFF35E0D8) // secondary accent
val SoftViolet = Color(0xFFB39DFF)   // tertiary accent

// Accent containers (dim, for banners/chips)
val LimeContainer = Color(0xFF2C3A12)
val OnLimeContainer = Color(0xFFDCFF8A)
val TealContainer = Color(0xFF0E2E2C)
val OnTealContainer = Color(0xFF7FF3EC)
val VioletContainer = Color(0xFF241E3A)
val OnVioletContainer = Color(0xFFD6C9FF)

// Status
val NeonRed = Color(0xFFFF5C7A)
val RedContainer = Color(0xFF3A1620)
val OnRedContainer = Color(0xFFFFB3C1)

/**
 * What a rep was like. Always shown with a word next to it, never as color alone. The three
 * stay apart for people with red-green color blindness.
 */
object QualityColors {
    val Good = NeonLime
    val Shallow = Color(0xFFFF9F2E) // also the color of "fix this" cues
    val TooFast = Color(0xFFFF5C7A)

    fun of(rating: RepRating): Color = when (rating) {
        RepRating.GOOD -> Good
        RepRating.SHALLOW -> Shallow
        RepRating.TOO_FAST -> TooFast
    }
}
