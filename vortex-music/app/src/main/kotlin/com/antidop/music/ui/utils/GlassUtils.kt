/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.utils

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antidop.music.constants.LiquidGlassCornerRadiusKey
import com.antidop.music.constants.LiquidGlassEffectKey
import com.antidop.music.ui.theme.LocalAppVisualStyle
import com.antidop.music.ui.theme.LocalSoftLightMode
import com.antidop.music.utils.rememberPreference
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import com.antidop.music.constants.LiquidGlassBlurRadiusKey
import com.antidop.music.constants.LiquidGlassOpacityKey
import com.antidop.music.ui.theme.LocalSoftTheme
import com.antidop.music.ui.theme.SoftNotebookBackground
import com.antidop.music.ui.theme.SoftPalette
import com.antidop.music.ui.theme.AntidopObsidianGlass
import com.antidop.music.ui.theme.softNeo

private inline fun Color.isDarkSurfaceFast(): Boolean =
    (red * 0.299f + green * 0.587f + blue * 0.114f) < 0.5f

private val EditorialCardShape = RoundedCornerShape(10.dp)
private val EditorialPillShape = RoundedCornerShape(8.dp)

/**
 * Ultra-lightweight Ambient Backdrop that adapts to Liquid Glass, Editorial,
 * and the active Theme seed color / AMOLED pure black mode.
 */
@Composable
fun GlassmorphicAmbientBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeStyledTheme = com.antidop.music.ui.theme.LocalActiveStyledTheme.current
    if (activeStyledTheme.id != com.antidop.music.ui.theme.styled.ThemeCatalog.LEGACY_THEME_ID) {
        com.antidop.music.ui.theme.styled.ThemeBackdropLayer(
            theme = activeStyledTheme,
            isDark = isDark,
            modifier = modifier,
        )
        return
    }

    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"
    val scheme = MaterialTheme.colorScheme
    if (isEditorial) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(scheme.background)
        )
        return
    }

    val topBg = scheme.surfaceContainerLow
    val bottomBg = scheme.background
    val baseBrush = remember(topBg, bottomBg) {
        Brush.verticalGradient(
            colors = listOf(
                topBg,
                bottomBg,
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush)
    )
}

/**
 * Lightweight, subtle ("Ringan") Liquid Glass Surface Modifier (or crisp Editorial frame in EDITORIAL mode).
 * Single-pass translucent fill + thin 0.8dp hairline border without heavy dome/meniscus overdraw.
 */
@Composable
fun Modifier.crystalLiquidGlassSurface(
    shape: Shape = RoundedCornerShape(22.dp),
    isHighlighted: Boolean = false,
    baseTint: Color? = null,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val extendedColors = com.antidop.music.ui.theme.LocalExtendedThemeColors.current
    val isDark = scheme.surface.isDarkSurfaceFast()
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"

    if (isEditorial) {
        val editorialShape = EditorialCardShape
        val editorialBg = baseTint ?: if (isHighlighted) scheme.surfaceContainerHigh else scheme.surfaceContainer
        val editorialBorder = if (isHighlighted) {
            scheme.primary.copy(alpha = 0.55f)
        } else {
            scheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.40f)
        }
        return this
            .clip(editorialShape)
            .background(editorialBg, editorialShape)
            .border(
                width = if (isHighlighted) 1.1.dp else 0.8.dp,
                color = editorialBorder,
                shape = editorialShape
            )
    }

    val resolvedBaseTint = baseTint ?: when {
        isDark -> extendedColors.glassTint.copy(alpha = if (isHighlighted) 0.72f else 0.58f)
        else -> extendedColors.glassTint.copy(alpha = if (isHighlighted) 0.82f else 0.70f)
    }

    val subtleBorderColor = if (isHighlighted) {
        extendedColors.glassAccent.copy(alpha = if (isDark) 0.45f else 0.38f)
    } else {
        extendedColors.glassBorder
    }

    return this
        .clip(shape)
        .background(resolvedBaseTint, shape)
        .border(
            width = if (isHighlighted) 1.dp else 0.75.dp,
            color = subtleBorderColor,
            shape = shape
        )
}

/**
 * Lightweight, subtle ("Ringan") Liquid Glass Pill Modifier (or Editorial badge in EDITORIAL mode).
 */
@Composable
fun Modifier.crystalLiquidGlassPill(
    isSelected: Boolean = false,
    shape: Shape = CircleShape,
    accentColor: Color? = null,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val extendedColors = com.antidop.music.ui.theme.LocalExtendedThemeColors.current
    val isDark = scheme.surface.isDarkSurfaceFast()
    val isSoftLight = LocalSoftLightMode.current
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"

    if (isEditorial) {
        val editorialShape = EditorialPillShape
        val bg = if (isSelected) {
            scheme.primary
        } else {
            scheme.surfaceContainer
        }
        val border = if (isSelected) {
            scheme.primary
        } else {
            scheme.outlineVariant.copy(alpha = 0.35f)
        }
        return this
            .clip(editorialShape)
            .background(bg, editorialShape)
            .border(width = 0.8.dp, color = border, shape = editorialShape)
    }

    val accent = accentColor ?: extendedColors.glassAccent

    val pillBgColor = when {
        isSelected && isDark -> accent.copy(alpha = 0.24f)
        isSelected && !isDark -> accent.copy(alpha = 0.18f)
        isDark -> extendedColors.glassTint.copy(alpha = 0.48f)
        isSoftLight -> extendedColors.glassTint.copy(alpha = 0.68f)
        else -> extendedColors.glassTint.copy(alpha = 0.75f)
    }

    val borderColor = when {
        isSelected && isDark -> accent.copy(alpha = 0.48f)
        isSelected && !isDark -> accent.copy(alpha = 0.40f)
        else -> extendedColors.glassBorder
    }

    return this
        .clip(shape)
        .background(pillBgColor, shape)
        .border(width = if (isSelected) 1.dp else 0.75.dp, color = borderColor, shape = shape)
}

/**
 * Lightweight Liquid Glass Card Surface for general app UI (Settings, Menus, Dialogs, Cards).
 * Single-pass translucent fill + thin subtle border for smooth scrolling & clean appearance.
 */
@Composable
fun Modifier.frostedGlassSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    isHighlighted: Boolean = false,
    baseTint: Color? = null,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val extendedColors = com.antidop.music.ui.theme.LocalExtendedThemeColors.current
    val isDark = scheme.surface.isDarkSurfaceFast()
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"

    if (isEditorial) {
        val editorialShape = EditorialCardShape
        val bg = baseTint ?: if (isHighlighted) scheme.surfaceContainerHigh else scheme.surfaceContainer
        val borderColor = if (isHighlighted) {
            scheme.primary.copy(alpha = 0.50f)
        } else {
            scheme.outlineVariant.copy(alpha = if (isDark) 0.32f else 0.38f)
        }
        return this
            .clip(editorialShape)
            .background(bg, editorialShape)
            .border(width = 0.8.dp, color = borderColor, shape = editorialShape)
    }

    val baseColor = baseTint ?: when {
        isDark -> extendedColors.glassTint.copy(alpha = if (isHighlighted) 0.74f else 0.60f)
        else -> extendedColors.glassTint.copy(alpha = if (isHighlighted) 0.84f else 0.72f)
    }

    val borderColor = if (isHighlighted) {
        extendedColors.glassAccent.copy(alpha = if (isDark) 0.42f else 0.36f)
    } else {
        extendedColors.glassBorder
    }

    return this
        .clip(shape)
        .background(baseColor, shape)
        .border(width = if (isSelectedOrHighlighted(isHighlighted)) 1.dp else 0.75.dp, color = borderColor, shape = shape)
}

private inline fun isSelectedOrHighlighted(flag: Boolean): Boolean = flag

/**
 * Lightweight Liquid Glass Pill Modifier for chips, buttons, and action badges across the app.
 */
@Composable
fun Modifier.liquidGlassPill(
    isSelected: Boolean = false,
    shape: Shape = CircleShape,
    accentColor: Color? = null,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val extendedColors = com.antidop.music.ui.theme.LocalExtendedThemeColors.current
    val isDark = scheme.surface.isDarkSurfaceFast()
    val isSoftLight = LocalSoftLightMode.current
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"
    val effectiveShape = if (isEditorial) EditorialPillShape else shape

    if (isEditorial) {
        val bg = if (isSelected) {
            scheme.primary
        } else {
            scheme.surfaceContainer
        }
        val border = if (isSelected) {
            Color.Transparent
        } else {
            scheme.outlineVariant.copy(alpha = 0.35f)
        }
        return this
            .clip(effectiveShape)
            .background(bg, effectiveShape)
            .border(width = 0.8.dp, color = border, shape = effectiveShape)
    }

    val accent = accentColor ?: extendedColors.glassAccent

    val fillColor = when {
        isSelected && isDark -> accent.copy(alpha = 0.24f)
        isSelected && !isDark -> accent.copy(alpha = 0.18f)
        isDark -> extendedColors.glassTint.copy(alpha = 0.48f)
        isSoftLight -> extendedColors.glassTint.copy(alpha = 0.68f)
        else -> extendedColors.glassTint.copy(alpha = 0.74f)
    }

    val borderColor = when {
        isSelected && isDark -> accent.copy(alpha = 0.45f)
        isSelected && !isDark -> accent.copy(alpha = 0.38f)
        else -> extendedColors.glassBorder
    }

    return this
        .clip(effectiveShape)
        .background(fillColor, effectiveShape)
        .border(width = if (isSelected) 1.dp else 0.75.dp, color = borderColor, shape = effectiveShape)
}

/**
 * Lightweight list item surface (zero overhead on unselected rows; Liquid Glass V2 highlight on active row).
 */
@Composable
fun ModifierFrostedGlassBridge(
    shape: Shape = RoundedCornerShape(16.dp),
    isHighlighted: Boolean = false,
): Modifier {
    if (!isHighlighted) return Modifier

    val isDark = MaterialTheme.colorScheme.surface.isDarkSurfaceFast()
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"
    val effectiveShape = if (isEditorial) EditorialPillShape else shape

    if (isEditorial) {
        val bg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
        return Modifier
            .clip(effectiveShape)
            .background(bg, effectiveShape)
    }

    val accent = com.antidop.music.ui.theme.LocalExtendedThemeColors.current.glassAccent
    val fillBrush = remember(isDark, accent) {
        Brush.horizontalGradient(
            colors = if (isDark) {
                listOf(
                    accent.copy(alpha = 0.18f),
                    Color.White.copy(alpha = 0.08f),
                    accent.copy(alpha = 0.12f)
                )
            } else {
                listOf(
                    accent.copy(alpha = 0.14f),
                    Color.White.copy(alpha = 0.70f),
                    accent.copy(alpha = 0.10f)
                )
            }
        )
    }
    val rimBrush = remember(isDark, accent) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.32f),
                    accent.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.16f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    accent.copy(alpha = 0.28f),
                    Color.Black.copy(alpha = 0.08f)
                )
            }
        )
    }
    return Modifier
        .clip(effectiveShape)
        .background(fillBrush, effectiveShape)
        .border(width = 1.dp, brush = rimBrush, shape = effectiveShape)
}

@Composable
fun ModifierLiquidGlassPillBridge(
    isSelected: Boolean = false,
    shape: Shape = CircleShape,
): Modifier = Modifier.liquidGlassPill(isSelected = isSelected, shape = shape)

@Composable
fun Modifier.liquidGlass(
    enabled: Boolean,
    cornerRadius: Dp = 20.dp,
    alpha: Float = 0.85f,
    blurRadius: Dp = 35.dp
): Modifier {
    if (!enabled) return this
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    return this.then(Modifier.frostedGlassSurface(shape = shape))
}

@Composable
fun LiquidGlassContainer(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    blurRadius: Dp = 35.dp,
    content: @Composable BoxScope.() -> Unit
) {
    if (enabled) {
        val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
        Box(
            modifier = modifier
                .frostedGlassSurface(shape = shape, isHighlighted = false)
        ) {
            content()
        }
    } else {
        Box(modifier = modifier) {
            content()
        }
    }
}

@Composable
fun FrostedGlassCard(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit
) {
    LiquidGlassContainer(
        enabled = enabled,
        modifier = modifier,
        cornerRadius = cornerRadius,
        blurRadius = 35.dp,
        content = content
    )
}

@Composable
fun Modifier.liquidGlassFromPrefs(): Modifier {
    val enabled by rememberPreference(LiquidGlassEffectKey, defaultValue = true)
    if (!enabled) return this
    val cornerRadius by rememberPreference(LiquidGlassCornerRadiusKey, defaultValue = 20f)
    return this.liquidGlass(
        enabled = true,
        cornerRadius = cornerRadius.dp
    )
}

@Composable
fun LiquidGlassContainerFromPrefs(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val enabled by rememberPreference(LiquidGlassEffectKey, defaultValue = true)
    LiquidGlassContainer(
        enabled = enabled,
        modifier = modifier,
        cornerRadius = cornerRadius,
        content = content
    )
}

/**
 * Returns the appropriate high-contrast foreground (icon/text) color for elements placed
 * inside [crystalLiquidGlassPill] or [liquidGlassPill].
 *
 * In EDITORIAL mode, selected pills use a solid inverted fill (`#F5F2EB` in dark mode,
 * `#111111` in light mode), so the content inside must also invert (`#08080A` in dark mode,
 * `#FBF9F5` in light mode) to remain clearly visible.
 */
@Composable
fun editorialPillContentColor(
    isSelected: Boolean,
    defaultColor: Color,
    isDark: Boolean = MaterialTheme.colorScheme.surface.isDarkSurfaceFast(),
): Color {
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"
    val scheme = MaterialTheme.colorScheme
    if (!isEditorial) return defaultColor
    return if (isSelected) {
        scheme.onPrimary
    } else {
        scheme.onSurface
    }
}

/**
 * React Bits GlassSurface (https://reactbits.dev/components/glass-surface).
 *
 * Faithfully replicates the React Bits GlassSurface visual specification:
 * - Layered ambient drop shadows for floating glass depth
 * - Translucent frosted glass tint
 * - 135° diagonal specular surface sheen (SHEEN)
 * - 150° multi-stop beveled perimeter light ring (RIM)
 * - Inset refraction highlight (GLOW) & razor-sharp outer edge (LINE)
 */
@Composable
fun Modifier.reactBitsGlassSurface(
    cornerRadiusDp: Dp = 26.dp,
    borderWidth: Dp = 1.1.dp,
    backgroundOpacity: Float = 0f,
    isHighlighted: Boolean = false,
    baseTint: Color? = null,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val extendedColors = com.antidop.music.ui.theme.LocalExtendedThemeColors.current
    val isDark = scheme.surface.isDarkSurfaceFast()
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"

    if (isEditorial) {
        val editorialShape = RoundedCornerShape(cornerRadiusDp)
        val editorialBg = baseTint ?: if (isHighlighted) scheme.surfaceContainerHigh else scheme.surfaceContainer
        val editorialBorder = if (isHighlighted) {
            scheme.primary.copy(alpha = 0.55f)
        } else {
            scheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.40f)
        }
        return this
            .clip(editorialShape)
            .background(editorialBg, editorialShape)
            .border(width = if (isHighlighted) 1.2.dp else borderWidth, color = editorialBorder, shape = editorialShape)
    }

    val shape = RoundedCornerShape(cornerRadiusDp)
    val frostColor = baseTint ?: when {
        isDark -> extendedColors.glassTint.copy(alpha = 0.68f + backgroundOpacity * 0.25f)
        else -> extendedColors.glassTint.copy(alpha = 0.80f + backgroundOpacity * 0.14f)
    }

    return this
        .drawBehind {
            val w = size.width
            val h = size.height
            val cr = CornerRadius(cornerRadiusDp.toPx(), cornerRadiusDp.toPx())

            // 1. Multi-layer ambient drop shadows (floating elevated dock)
            val shadowColor1 = Color.Black.copy(alpha = if (isDark) 0.32f else 0.08f)
            val shadowColor2 = Color.Black.copy(alpha = if (isDark) 0.20f else 0.05f)
            val shadowColor3 = Color.Black.copy(alpha = if (isDark) 0.12f else 0.03f)

            drawRoundRect(
                color = shadowColor1,
                topLeft = Offset(0f, 3.dp.toPx()),
                size = Size(w, h),
                cornerRadius = cr
            )
            drawRoundRect(
                color = shadowColor2,
                topLeft = Offset(0f, 8.dp.toPx()),
                size = Size(w, h),
                cornerRadius = cr
            )
            drawRoundRect(
                color = shadowColor3,
                topLeft = Offset(0f, 16.dp.toPx()),
                size = Size(w, h),
                cornerRadius = cr
            )

            // 2. Base Frosted Glass Fill
            drawRoundRect(
                color = frostColor,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = cr
            )

            // 3. 135° Diagonal Specular Surface Sheen (SHEEN from React Bits)
            val sheenBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = if (isDark) 0.15f else 0.42f),
                    0.42f to Color.Transparent,
                    0.64f to Color.Transparent,
                    1.00f to Color.White.copy(alpha = if (isDark) 0.06f else 0.18f)
                ),
                start = Offset.Zero,
                end = Offset(w, h)
            )
            drawRoundRect(
                brush = sheenBrush,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = cr
            )

            // 4. Inset Refraction Ring (GLOW from React Bits)
            val innerGlowInset = 1.8.dp.toPx()
            val innerGlowBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.12f else 0.35f),
                    Color.Transparent,
                    Color.White.copy(alpha = if (isDark) 0.05f else 0.15f)
                )
            )
            drawRoundRect(
                brush = innerGlowBrush,
                topLeft = Offset(innerGlowInset, innerGlowInset),
                size = Size((w - innerGlowInset * 2f).coerceAtLeast(1f), (h - innerGlowInset * 2f).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(
                    (cornerRadiusDp.toPx() - innerGlowInset).coerceAtLeast(1f),
                    (cornerRadiusDp.toPx() - innerGlowInset).coerceAtLeast(1f)
                ),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // 5. 150° Beveled Perimeter Light Ring (RIM from React Bits)
            val rimBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to (if (isDark) Color.White.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.85f)),
                    0.45f to (if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.20f)),
                    0.60f to (if (isDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.14f)),
                    1.00f to (if (isDark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.55f))
                ),
                start = Offset.Zero,
                end = Offset(w * 0.85f, h)
            )
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = cr,
                style = Stroke(width = borderWidth.toPx())
            )
        }
        .clip(shape)
}

@Composable
fun ReactBitsGlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    borderWidth: Dp = 1.1.dp,
    backgroundOpacity: Float = 0f,
    isHighlighted: Boolean = false,
    baseTint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.reactBitsGlassSurface(
            cornerRadiusDp = cornerRadius,
            borderWidth = borderWidth,
            backgroundOpacity = backgroundOpacity,
            isHighlighted = isHighlighted,
            baseTint = baseTint
        )
    ) {
        content()
    }
}


/**
 * Reusable Antidop Obsidian Glass v2 surface modifier:
 * - Translucent dark obsidian glass fill (#0D1117 at 0.72 alpha)
 * - Subtle top-down glass reflection
 * - Crisp 0.8dp silver-cyan specular gradient border accented along the top rim
 */
@Composable
fun Modifier.obsidianGlassSurface(
    shape: Shape = RoundedCornerShape(18.dp),
    isHighlighted: Boolean = false,
    baseTint: Color? = null,
    accentCyan: Boolean = false,
): Modifier {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val isEditorial = LocalAppVisualStyle.current == "EDITORIAL"
    if (LocalSoftTheme.current || isEditorial) {
        return this.frostedGlassSurface(shape = shape, isHighlighted = isHighlighted, baseTint = baseTint)
    }

    val fill = baseTint ?: if (isDark) {
        AntidopObsidianGlass.ObsidianSurface.copy(
            alpha = if (isHighlighted) 0.82f else AntidopObsidianGlass.ObsidianSurfaceAlpha
        )
    } else {
        Color.White.copy(alpha = if (isHighlighted) 0.88f else 0.78f)
    }

    val topSheen = Brush.verticalGradient(
        colorStops = if (isDark) {
            arrayOf(
                0.00f to if (accentCyan) AntidopObsidianGlass.CyanNeon.copy(alpha = 0.12f) else AntidopObsidianGlass.SilverSpecular.copy(alpha = 0.07f),
                0.30f to Color.White.copy(alpha = 0.02f),
                1.00f to Color.Transparent
            )
        } else {
            arrayOf(
                0.00f to Color.White.copy(alpha = 0.65f),
                0.45f to Color.White.copy(alpha = 0.18f),
                1.00f to Color.Transparent
            )
        }
    )

    val specularBorderBrush = Brush.verticalGradient(
        colorStops = if (isDark) {
            arrayOf(
                0.00f to if (accentCyan || isHighlighted) {
                    AntidopObsidianGlass.CyanNeon.copy(alpha = 0.56f)
                } else {
                    AntidopObsidianGlass.SilverSpecular.copy(alpha = 0.34f)
                },
                0.24f to AntidopObsidianGlass.CyanNeon.copy(alpha = if (accentCyan || isHighlighted) 0.34f else 0.22f),
                0.62f to Color.White.copy(alpha = 0.07f),
                1.00f to Color.White.copy(alpha = 0.04f)
            )
        } else {
            arrayOf(
                0.00f to if (accentCyan || isHighlighted) {
                    AntidopObsidianGlass.CyanNeonDeep.copy(alpha = 0.42f)
                } else {
                    Color.Black.copy(alpha = 0.14f)
                },
                0.35f to AntidopObsidianGlass.CyanNeon.copy(alpha = 0.18f),
                1.00f to Color.Black.copy(alpha = 0.06f)
            )
        }
    )

    return this
        .clip(shape)
        .background(fill, shape)
        .background(topSheen, shape)
        .drawWithContent {
            drawContent()
            if (isDark && size.width > 24.dp.toPx()) {
                val inset = (size.width * 0.12f).coerceAtMost(24.dp.toPx())
                drawLine(
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.25f to AntidopObsidianGlass.SilverSpecular.copy(alpha = if (isHighlighted) 0.44f else 0.28f),
                            0.55f to AntidopObsidianGlass.CyanNeon.copy(alpha = if (accentCyan || isHighlighted) 0.52f else 0.34f),
                            0.82f to AntidopObsidianGlass.SilverSpecular.copy(alpha = 0.24f),
                            1.00f to Color.Transparent
                        ),
                        startX = inset,
                        endX = size.width - inset
                    ),
                    start = Offset(inset, 0.6.dp.toPx()),
                    end = Offset(size.width - inset, 0.6.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        .border(width = 0.8.dp, brush = specularBorderBrush, shape = shape)
}
