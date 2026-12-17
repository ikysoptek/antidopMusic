package com.antidop.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.constants.MusicProvider
import com.antidop.music.spotify.LocalProviderVisualState

val SpotifyBrandGreen = Color(0xFF1DB954)
val YtMusicBrandRed = Color(0xFFFF1744)

/**
 * Applies a subtle green gradient for Spotify items or a subtle red gradient for YouTube Music
 * items ONLY when the user is signed into BOTH providers simultaneously.
 * When signed into only one provider (or neither), returns [this] untouched.
 */
@Composable
fun Modifier.providerOriginGradient(
    provider: MusicProvider?,
    shape: Shape = RoundedCornerShape(20.dp),
): Modifier {
    val visualState = LocalProviderVisualState.current
    if (!visualState.isDualProviderLoggedIn || provider == null) {
        return this
    }

    val (gradientBrush, borderBrush) = remember(provider) {
        when (provider) {
            MusicProvider.SPOTIFY -> {
                Brush.horizontalGradient(
                    colors = listOf(
                        SpotifyBrandGreen.copy(alpha = 0.20f),
                        SpotifyBrandGreen.copy(alpha = 0.08f),
                        Color.Transparent,
                    )
                ) to Brush.horizontalGradient(
                    colors = listOf(
                        SpotifyBrandGreen.copy(alpha = 0.42f),
                        SpotifyBrandGreen.copy(alpha = 0.14f),
                    )
                )
            }
            MusicProvider.YOUTUBE_MUSIC -> {
                Brush.horizontalGradient(
                    colors = listOf(
                        YtMusicBrandRed.copy(alpha = 0.20f),
                        YtMusicBrandRed.copy(alpha = 0.08f),
                        Color.Transparent,
                    )
                ) to Brush.horizontalGradient(
                    colors = listOf(
                        YtMusicBrandRed.copy(alpha = 0.42f),
                        YtMusicBrandRed.copy(alpha = 0.14f),
                    )
                )
            }
            MusicProvider.BOTH -> {
                Brush.horizontalGradient(
                    colors = listOf(
                        SpotifyBrandGreen.copy(alpha = 0.16f),
                        Color.Transparent,
                        YtMusicBrandRed.copy(alpha = 0.16f),
                    )
                ) to Brush.horizontalGradient(
                    colors = listOf(
                        SpotifyBrandGreen.copy(alpha = 0.34f),
                        YtMusicBrandRed.copy(alpha = 0.34f),
                    )
                )
            }
        }
    }

    return this
        .background(brush = gradientBrush, shape = shape)
        .border(width = 0.85.dp, brush = borderBrush, shape = shape)
}

/**
 * Compact provider dot/pill badge shown inside item metadata ONLY when both YouTube Music
 * and Spotify accounts are logged in simultaneously.
 */
@Composable
fun ProviderMiniBadge(
    provider: MusicProvider?,
    modifier: Modifier = Modifier,
) {
    val visualState = LocalProviderVisualState.current
    if (!visualState.isDualProviderLoggedIn || provider == null) return

    val (dotColor, label) = when (provider) {
        MusicProvider.SPOTIFY -> SpotifyBrandGreen to "Spotify"
        MusicProvider.YOUTUBE_MUSIC -> YtMusicBrandRed to "YT Music"
        MusicProvider.BOTH -> SpotifyBrandGreen to "YT + SP"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(end = 5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(dotColor.copy(alpha = 0.16f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = dotColor,
            maxLines = 1,
        )
    }
}
