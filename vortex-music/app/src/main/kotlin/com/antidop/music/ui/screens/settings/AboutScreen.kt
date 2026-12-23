/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.BuildConfig
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.ui.utils.backToMain
import com.antidop.music.utils.DeveloperProfile
import com.antidop.music.utils.DeveloperProfileRepository

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val uriHandler = LocalUriHandler.current
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val devProfile by DeveloperProfileRepository.state.collectAsState()
    LaunchedEffect(Unit) { DeveloperProfileRepository.pollWhileActive() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(settingsBackgroundColor())
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
    ) {
        // Header bersama: back + judul sejajar, di bawah status bar
        // (inset atas ditangani SettingsHeader, bukan kolom ini).
        SettingsHeader(
            title = stringResource(R.string.about),
            onBack = { navController.navigateUp() },
            onLongClickBack = { navController.backToMain() },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isTablet) 48.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(2.dp))

            AppIdentityCard(
                onCheckUpdates = { navController.navigate("settings/updater") },
            )

            DeveloperCard(profile = devProfile)

            // Tautan sosial: satu kartu, dua baris
            SettingsCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                SocialLinkRow(
                    label = "TikTok",
                    subtitle = "@ikysoptek_",
                    iconRes = R.drawable.tiktok,
                    onClick = { uriHandler.openUri("https://www.tiktok.com/@ikysoptek_") },
                )
                SettingsDivider(modifier = Modifier.padding(horizontal = 10.dp))
                SocialLinkRow(
                    label = "WhatsApp",
                    subtitle = "Chat langsung",
                    iconRes = R.drawable.whatsapp,
                    onClick = { uriHandler.openUri("https://wa.me/6285835356933") },
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Antidop Musik • V${BuildConfig.VERSION_NAME} • ${BuildConfig.ARCHITECTURE}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Kartu identitas aplikasi: logo, nama, versi asli, dan tombol periksa pembaruan. */
@Composable
private fun AppIdentityCard(onCheckUpdates: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SettingsCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val logoShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(logoShape)
                    .background(Color.Black)
                    .border(1.dp, scheme.onSurface.copy(alpha = 0.12f), logoShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.antidop_icon),
                    contentDescription = "Antidop Musik",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Antidop Musik",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "V${BuildConfig.VERSION_NAME}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = BuildConfig.ARCHITECTURE,
                        fontSize = 12.5.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SettingsDivider()
        Spacer(Modifier.height(6.dp))

        // Periksa pembaruan
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onCheckUpdates)
                .padding(horizontal = 2.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.update),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.check_for_updates),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = "Antidop Musik V${BuildConfig.VERSION_NAME}",
                    fontSize = 12.5.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                text = "›",
                fontSize = 24.sp,
                color = scheme.onSurface.copy(alpha = 0.4f),
            )
        }
    }
}

/** Kartu developer ringkas: avatar, nama, label peran premium kecil. */
@Composable
private fun DeveloperCard(profile: DeveloperProfile) {
    val scheme = MaterialTheme.colorScheme
    val developerName = developerDisplayName(profile.name)
    val roleLabel = when {
        profile.role.isBlank() || profile.role.equals("Developer", ignoreCase = true) ->
            "FOUNDER • DEVELOPER"
        else -> profile.role.uppercase()
    }

    SettingsCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .border(1.5.dp, scheme.primary.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = developerName,
                    contentScale = ContentScale.Crop,
                    placeholder = painterResource(R.drawable.account),
                    error = painterResource(R.drawable.account),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            }
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = developerName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2563EB)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = roleLabel,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = scheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SocialLinkRow(
    label: String,
    subtitle: String,
    iconRes: Int,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(scheme.onSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = scheme.surface,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "›",
            fontSize = 24.sp,
            color = scheme.onSurface.copy(alpha = 0.4f),
        )
    }
}

/** Nama tampil developer: huruf kecil dekoratif dinormalkan menjadi "IKY VORTEX". */
private fun developerDisplayName(rawName: String): String {
    val suffix = rawName.substringAfter('|', "").trim()
    return when {
        rawName.contains("ᴠᴏʀᴛᴇx", ignoreCase = true) || rawName.contains("vortex", ignoreCase = true) ->
            if (suffix.isEmpty()) "IKY VORTEX" else "IKY VORTEX | $suffix"
        else -> rawName
    }
}
