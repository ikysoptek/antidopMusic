/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified Design Tokens for Antidop UI/UX layout consistency across all non-player screens.
 * Supports both Editorial and Liquid Glass visual modes while enforcing a clean spacing grid,
 * 3-level typography hierarchy per screen, tonal surface separation, and reduce-motion support.
 */
object AntidopDesignTokens {
    // 1. Spacing Scale (4 / 8 / 12 / 16 / 24 / 32 dp)
    val SpaceXS: Dp = 4.dp
    val SpaceS: Dp = 8.dp
    val SpaceM: Dp = 12.dp
    val SpaceL: Dp = 16.dp
    val SpaceXL: Dp = 24.dp
    val SpaceXXL: Dp = 32.dp

    // 2. Corner Radius Scale
    val RadiusS: Dp = 10.dp
    val RadiusM: Dp = 14.dp
    val RadiusL: Dp = 18.dp
    val RadiusXL: Dp = 22.dp
    val RadiusDialog: Dp = 24.dp

    val ShapeS: Shape = RoundedCornerShape(RadiusS)
    val ShapeM: Shape = RoundedCornerShape(RadiusM)
    val ShapeL: Shape = RoundedCornerShape(RadiusL)
    val ShapeXL: Shape = RoundedCornerShape(RadiusXL)
    val ShapeDialog: Shape = RoundedCornerShape(RadiusDialog)

    // 3. Accessibility & Touch Target
    val MinTouchTarget: Dp = 48.dp

    // 4. Motion Durations (150 - 300 ms)
    const val DurationFastMs: Int = 150
    const val DurationMediumMs: Int = 220
    const val DurationSlowMs: Int = 300
}

/**
 * Checks whether the user has enabled "Remove animations" / "Reduce motion" in Android system settings.
 */
@Composable
fun rememberReduceMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

/**
 * Shared minimalist section header (Level 1 Typography + optional Level 3 caption + max 1 trailing action).
 */
@Composable
fun MinimalSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = AntidopDesignTokens.SpaceL,
                vertical = AntidopDesignTokens.SpaceS
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AntidopDesignTokens.SpaceXS)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            trailingContent != null -> trailingContent()
            !actionLabel.isNullOrBlank() && onActionClick != null -> {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .sizeIn(minHeight = 36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onActionClick)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            horizontal = AntidopDesignTokens.SpaceM,
                            vertical = AntidopDesignTokens.SpaceS
                        )
                    )
                }
            }
        }
    }
}

/**
 * Friendly, minimalist empty or error state:
 * Simple icon + 1 concise sentence + 1 optional primary action button.
 */
@Composable
fun MinimalEmptyState(
    iconRes: Int,
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = AntidopDesignTokens.SpaceXL,
                vertical = AntidopDesignTokens.SpaceXXL
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AntidopDesignTokens.SpaceM)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
        }

        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Spacer(modifier = Modifier.height(AntidopDesignTokens.SpaceXS))
            Button(
                onClick = onActionClick,
                shape = CircleShape,
                contentPadding = PaddingValues(
                    horizontal = AntidopDesignTokens.SpaceXL,
                    vertical = AntidopDesignTokens.SpaceM
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.sizeIn(minHeight = AntidopDesignTokens.MinTouchTarget)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

/**
 * Subtle tonal skeleton placeholder that respects the system "Reduce animations" setting.
 */
@Composable
fun MinimalSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = AntidopDesignTokens.ShapeM,
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val reduceMotion = rememberReduceMotionEnabled()
    val alpha = if (reduceMotion) {
        0.65f
    } else {
        val transition = rememberInfiniteTransition(label = "minimalSkeletonPulse")
        val animatedAlpha by transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.82f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skeletonAlpha"
        )
        animatedAlpha
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(baseColor.copy(alpha = alpha))
    )
}
