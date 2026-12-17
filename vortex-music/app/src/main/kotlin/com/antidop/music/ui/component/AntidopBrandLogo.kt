/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.ui.theme.AppLogoTheme
import com.antidop.music.ui.theme.LocalAppLogoTheme
import com.antidop.music.constants.LogoStyleKey
import com.antidop.music.utils.LauncherIconStyle
import com.antidop.music.utils.rememberEnumPreference

/**
 * Emblem sayap modern simetris Antidop Musik (HD vector path, tanpa huruf V).
 */
@Composable
fun AntidopLogoMark(
    logoTheme: AppLogoTheme = LocalAppLogoTheme.current,
    modifier: Modifier = Modifier,
) {
    val animatedPrimary by animateColorAsState(
        targetValue = logoTheme.primaryColor,
        animationSpec = tween(320),
        label = "antidopLogoPrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = logoTheme.secondaryColor,
        animationSpec = tween(320),
        label = "antidopLogoSecondary"
    )

    androidx.compose.material3.Icon(
        painter = androidx.compose.ui.res.painterResource(com.antidop.music.R.drawable.app_logo),
        contentDescription = "Antidop Musik",
        tint = animatedPrimary,
        modifier = modifier,
    )
}

@Composable
fun AntidopGlassLogoBadge(
    logoTheme: AppLogoTheme = LocalAppLogoTheme.current,
    badgeSize: Dp = 36.dp,
    cornerRadius: Dp = 12.dp,
    isDarkSurface: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val animatedGlow by animateColorAsState(
        targetValue = logoTheme.glowColor,
        animationSpec = tween(320),
        label = "antidopBadgeGlow"
    )
    val animatedPrimary by animateColorAsState(
        targetValue = logoTheme.primaryColor,
        animationSpec = tween(320),
        label = "antidopBadgePrimary"
    )
    val shape = RoundedCornerShape(cornerRadius)
    // Theme Logo (gaya ikon) real-time: berubah seketika saat dipilih di layar Theme Logo.
    val (logoStyle, _) = rememberEnumPreference(LogoStyleKey, LauncherIconStyle.MONOCHROME)
    if (logoStyle != LauncherIconStyle.MONOCHROME) {
        AntidopStyledLogoBadge(
            style = logoStyle,
            badgeSize = badgeSize,
            cornerRadius = cornerRadius,
            modifier = modifier
        )
        return
    }

    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF14161C).copy(alpha = 0.92f),
                        Color(0xFF08080A).copy(alpha = 0.98f)
                    )
                )
            )
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedGlow.copy(alpha = 0.22f),
                        Color.Transparent
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        animatedPrimary.copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        AntidopLogoMark(
            logoTheme = logoTheme,
            modifier = Modifier.size(badgeSize * 0.72f)
        )
    }
}

@Composable
fun AntidopTopBarBrand(
    logoTheme: AppLogoTheme = LocalAppLogoTheme.current,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val titleColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0A0C10)
    val animatedSubColor by animateColorAsState(
        targetValue = if (isDark) {
            logoTheme.secondaryColor.copy(alpha = 0.88f)
        } else {
            if (logoTheme == AppLogoTheme.MONOCHROME_WHITE) Color(0xFF475569) else logoTheme.primaryColor
        },
        animationSpec = tween(320),
        label = "antidopBrandSubColor"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        AntidopGlassLogoBadge(
            logoTheme = logoTheme,
            badgeSize = if (compact) 32.dp else 36.dp,
            cornerRadius = 12.dp,
            isDarkSurface = isDark
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 1.dp)
        ) {
            Text(
                text = "ANTIDOP",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (compact) 14.sp else 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.6.sp,
                    lineHeight = 16.sp
                ),
                color = titleColor,
                maxLines = 1
            )
            Text(
                text = "Music",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.sp else 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.6.sp,
                    lineHeight = 12.sp
                ),
                color = animatedSubColor,
                maxLines = 1
            )
        }
    }
}
