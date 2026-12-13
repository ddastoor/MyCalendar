package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Universal Fallback Material You Palette — "Cobalt Sky & Cool Mist"
val CobaltPrimaryLight = Color(0xFF1A56DB)
val CobaltOnPrimaryLight = Color(0xFFFFFFFF)
val CobaltPrimaryContainerLight = Color(0xFFD8E5FF)
val CobaltOnPrimaryContainerLight = Color(0xFF001A4B)

val TealSecondaryLight = Color(0xFF0E7490)
val TealOnSecondaryLight = Color(0xFFFFFFFF)
val TealSecondaryContainerLight = Color(0xFFCCF0F8)
val TealOnSecondaryContainerLight = Color(0xFF001F29)

val SageTertiaryLight = Color(0xFF2E7D5B)
val SageOnTertiaryLight = Color(0xFFFFFFFF)
val SageTertiaryContainerLight = Color(0xFFD1F5E3)
val SageOnTertiaryContainerLight = Color(0xFF002114)

val BackgroundLight = Color(0xFFF8FAFD)
val OnBackgroundLight = Color(0xFF141B24)
val SurfaceLight = Color(0xFFF8FAFD)
val OnSurfaceLight = Color(0xFF141B24)
val SurfaceVariantLight = Color(0xFFE7EEF8)
val OnSurfaceVariantLight = Color(0xFF434E5E)
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF1F5FB)
val SurfaceContainerLight = Color(0xFFEBF1F9)
val SurfaceContainerHighLight = Color(0xFFE4ECF6)
val SurfaceContainerHighestLight = Color(0xFFDDE6F2)
val OutlineLight = Color(0xFF727E90)
val OutlineVariantLight = Color(0xFFC5D0E0)

val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

// Deep Slate Dark Palette
val CobaltPrimaryDark = Color(0xFFADC8FF)
val CobaltOnPrimaryDark = Color(0xFF002E7A)
val CobaltPrimaryContainerDark = Color(0xFF0D40AC)
val CobaltOnPrimaryContainerDark = Color(0xFFD8E5FF)

val TealSecondaryDark = Color(0xFF7DD8EE)
val TealOnSecondaryDark = Color(0xFF003644)
val TealSecondaryContainerDark = Color(0xFF004F63)
val TealOnSecondaryContainerDark = Color(0xFFCCF0F8)

val SageTertiaryDark = Color(0xFF8BD8B5)
val SageOnTertiaryDark = Color(0xFF003824)
val SageTertiaryContainerDark = Color(0xFF0F5239)
val SageOnTertiaryContainerDark = Color(0xFFD1F5E3)

val BackgroundDark = Color(0xFF0E141B)
val OnBackgroundDark = Color(0xFFE2E8F0)
val SurfaceDark = Color(0xFF0E141B)
val OnSurfaceDark = Color(0xFFE2E8F0)
val SurfaceVariantDark = Color(0xFF1E2937)
val OnSurfaceVariantDark = Color(0xFFB8C4D6)
val SurfaceContainerLowestDark = Color(0xFF090E14)
val SurfaceContainerLowDark = Color(0xFF141C26)
val SurfaceContainerDark = Color(0xFF19222E)
val SurfaceContainerHighDark = Color(0xFF212C3A)
val SurfaceContainerHighestDark = Color(0xFF2A3646)
val OutlineDark = Color(0xFF8693A6)
val OutlineVariantDark = Color(0xFF394658)

val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

// Google Calendar 11-Color Event Palette
data class EventColorSwatch(
    val id: String,
    val name: String,
    val color: Color,
    val containerLight: Color,
    val onContainerLight: Color,
    val containerDark: Color,
    val onContainerDark: Color
)

object EventColorPalette {
    val swatches = listOf(
        EventColorSwatch("1", "Lavender", Color(0xFF7986CB), Color(0xFFE8EAF6), Color(0xFF283593), Color(0xFF2E3561), Color(0xFFD5DAFA)),
        EventColorSwatch("2", "Sage", Color(0xFF33B679), Color(0xFFD8F3E5), Color(0xFF0F5132), Color(0xFF164330), Color(0xFFB7EBD1)),
        EventColorSwatch("3", "Grape", Color(0xFF8E24AA), Color(0xFFF3E5F5), Color(0xFF4A148C), Color(0xFF481A56), Color(0xFFEBC9F5)),
        EventColorSwatch("4", "Flamingo", Color(0xFFE67C73), Color(0xFFFDECEB), Color(0xFF8C1D18), Color(0xFF5A2521), Color(0xFFFFD5D1)),
        EventColorSwatch("5", "Banana", Color(0xFFF6BF26), Color(0xFFFEF7DC), Color(0xFF6D4C00), Color(0xFF53400B), Color(0xFFFFEBB0)),
        EventColorSwatch("6", "Tangerine", Color(0xFFF4511E), Color(0xFFFEECE6), Color(0xFF8D2200), Color(0xFF592110), Color(0xFFFFD2C2)),
        EventColorSwatch("7", "Peacock", Color(0xFF039BE5), Color(0xFFE0F4FD), Color(0xFF004C73), Color(0xFF0C3E59), Color(0xFFBAE6FD)),
        EventColorSwatch("8", "Graphite", Color(0xFF616161), Color(0xFFEEEEEE), Color(0xFF212121), Color(0xFF333942), Color(0xFFE0E0E0)),
        EventColorSwatch("9", "Blueberry", Color(0xFF3F51B5), Color(0xFFE3E7F9), Color(0xFF1A237E), Color(0xFF232C63), Color(0xFFC9D2FA)),
        EventColorSwatch("10", "Basil", Color(0xFF0B8043), Color(0xFFD7F0E2), Color(0xFF054724), Color(0xFF0E3E24), Color(0xFFB4E7CC)),
        EventColorSwatch("11", "Tomato", Color(0xFFD50000), Color(0xFFFCE4E4), Color(0xFF7F0000), Color(0xFF5C1414), Color(0xFFFFCDD2))
    )

    fun byId(id: String?): EventColorSwatch =
        swatches.firstOrNull { it.id == id } ?: swatches[6] // Default Peacock
}

// Energy Tag Colors
val EnergyPeakColor = Color(0xFFD97706)
val EnergySteadyColor = Color(0xFF0D9488)
val EnergyLowColor = Color(0xFF6366F1)
val NowIndicatorRed = Color(0xFFE53935)
