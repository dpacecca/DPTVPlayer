package tv.own.owntv.ui.theme

import androidx.compose.ui.graphics.Color
import tv.own.owntv.core.theme.AccentColor
import tv.own.owntv.core.theme.DPTVPalette

/**
 * Material 3 tonal palette for DPTVPlayer (green-seeded). NEUTRAL + secondary/tertiary roles are
 * theme-only; the `primary` roles are DPTVPlayer's fixed signature green.
 *
 * Dark uses a near-black pitch green (#060b07) so the panel colours (Phase 6) pop against
 * the deep dark surface while keeping a subtle green undertone.
 *
 * **The values themselves live in core**, in [DPTVPalette], because the mobile app renders the
 * same product and a second copy of the hex codes would drift. This file only wraps them in
 * Compose's [Color], which core cannot do — it carries the Compose runtime, not `compose-ui`.
 */

// Brand mark color (the DPTVPlayer play logo) — constant.
val AccentCyan = Color(DPTVPalette.AccentCyan)

// ---------------- DARK (M3 dark over near-black #040e0b) ----------------
val DarkBackground = Color(DPTVPalette.DarkBackground) // Option A — nav + inter-panel gap surface
val DarkSurface = Color(DPTVPalette.DarkSurface)
val DarkSurfaceContainerLowest = Color(DPTVPalette.DarkSurfaceContainerLowest)
val DarkSurfaceContainerLow = Color(DPTVPalette.DarkSurfaceContainerLow)
val DarkSurfaceContainer = Color(DPTVPalette.DarkSurfaceContainer)
val DarkSurfaceContainerHigh = Color(DPTVPalette.DarkSurfaceContainerHigh)
val DarkSurfaceContainerHighest = Color(DPTVPalette.DarkSurfaceContainerHighest)
val DarkOnSurface = Color(DPTVPalette.DarkOnSurface)
val DarkOnSurfaceVariant = Color(DPTVPalette.DarkOnSurfaceVariant)
val DarkOutline = Color(DPTVPalette.DarkOutline)
val DarkOutlineVariant = Color(DPTVPalette.DarkOutlineVariant)
val DarkSecondary = Color(DPTVPalette.DarkSecondary)
val DarkOnSecondary = Color(DPTVPalette.DarkOnSecondary)
val DarkSecondaryContainer = Color(DPTVPalette.DarkSecondaryContainer)
val DarkOnSecondaryContainer = Color(DPTVPalette.DarkOnSecondaryContainer)
val DarkTertiary = Color(DPTVPalette.DarkTertiary)
val DarkOnTertiary = Color(DPTVPalette.DarkOnTertiary)
val DarkTertiaryContainer = Color(DPTVPalette.DarkTertiaryContainer)
val DarkOnTertiaryContainer = Color(DPTVPalette.DarkOnTertiaryContainer)
val DarkError = Color(DPTVPalette.DarkError)

// ---------------- LIGHT (M3 light) ----------------
val LightBackground = Color(DPTVPalette.LightBackground)
val LightSurface = Color(DPTVPalette.LightSurface)
val LightSurfaceContainerLowest = Color(DPTVPalette.LightSurfaceContainerLowest)
val LightSurfaceContainerLow = Color(DPTVPalette.LightSurfaceContainerLow)
val LightSurfaceContainer = Color(DPTVPalette.LightSurfaceContainer)
val LightSurfaceContainerHigh = Color(DPTVPalette.LightSurfaceContainerHigh)
val LightSurfaceContainerHighest = Color(DPTVPalette.LightSurfaceContainerHighest)
val LightOnSurface = Color(DPTVPalette.LightOnSurface)
val LightOnSurfaceVariant = Color(DPTVPalette.LightOnSurfaceVariant)
val LightOutline = Color(DPTVPalette.LightOutline)
val LightOutlineVariant = Color(DPTVPalette.LightOutlineVariant)
val LightSecondary = Color(DPTVPalette.LightSecondary)
val LightOnSecondary = Color(DPTVPalette.LightOnSecondary)
val LightSecondaryContainer = Color(DPTVPalette.LightSecondaryContainer)
val LightOnSecondaryContainer = Color(DPTVPalette.LightOnSecondaryContainer)
val LightTertiary = Color(DPTVPalette.LightTertiary)
val LightOnTertiary = Color(DPTVPalette.LightOnTertiary)
val LightTertiaryContainer = Color(DPTVPalette.LightTertiaryContainer)
val LightOnTertiaryContainer = Color(DPTVPalette.LightOnTertiaryContainer)
val LightError = Color(DPTVPalette.LightError)
