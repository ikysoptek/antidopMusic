package com.antidop.music.ui.screens.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.R
import com.antidop.music.ui.component.Material3SettingsItem

/** Gaya pengaturan: latar navy gelap, kartu grup membulat, ikon kotak abu. */

@Composable
internal fun settingsIsDark(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
internal fun settingsBackgroundColor(): Color =
    if (settingsIsDark()) Color(0xFF0C0F16) else Color(0xFFF4F6F9)

@Composable
internal fun settingsCardColor(): Color =
    if (settingsIsDark()) Color(0xFF171C26) else Color.White

@Composable
private fun settingsTileColor(): Color =
    if (settingsIsDark()) Color(0xFF4A5261) else Color(0xFFE3E8F0)

@Composable
private fun settingsTileTint(): Color =
    if (settingsIsDark()) Color.White else Color(0xFF334155)

private val SettingsCardShape = RoundedCornerShape(20.dp)
private val SettingsTileShape = RoundedCornerShape(10.dp)

@Composable
internal fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
internal fun SettingsGroup(
    title: String? = null,
    items: List<Material3SettingsItem>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        title?.let { SettingsSectionLabel(it) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SettingsCardShape)
                .background(settingsCardColor())
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    SettingsCardShape,
                ),
        ) {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 68.dp, end = 16.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    )
                }
                SettingsItemRow(item)
            }
        }
    }
}

@Composable
private fun SettingsItemRow(item: Material3SettingsItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (item.isHighlighted) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                } else {
                    Modifier
                },
            )
            .clickable(enabled = item.enabled && item.onClick != null) { item.onClick?.invoke() }
            .alpha(if (item.enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item.icon?.let { icon ->
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(SettingsTileShape)
                    .background(settingsTileColor()),
                contentAlignment = Alignment.Center,
            ) {
                if (item.showBadge) {
                    BadgedBox(badge = { Badge(containerColor = MaterialTheme.colorScheme.error) }) {
                        Icon(icon, null, tint = settingsTileTint(), modifier = Modifier.size(20.dp))
                    }
                } else {
                    Icon(icon, null, tint = settingsTileTint(), modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            ProvideTextStyle(
                MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            ) { item.title() }
            item.description?.let { desc ->
                Spacer(Modifier.height(1.dp))
                ProvideTextStyle(
                    MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) { desc() }
            }
        }
        item.trailingContent?.let { trailing ->
            Spacer(Modifier.width(10.dp))
            trailing()
        }
        if (item.trailingContent == null && item.onClick != null) {
            Text(
                "›",
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** Baris preferensi mandiri (di luar grup), tampilan sama dengan baris grup. */
@Composable
internal fun CleanPreferenceEntry(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    description: String? = null,
    content: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    isEnabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(SettingsCardShape)
            .background(settingsCardColor())
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), SettingsCardShape)
            .clickable(enabled = isEnabled && onClick != null) { onClick?.invoke() }
            .alpha(if (isEnabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(SettingsTileShape)
                    .background(settingsTileColor()),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides settingsTileTint()) { icon() }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            ProvideTextStyle(
                MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            ) { title() }
            if (description != null) {
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content?.invoke()
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(10.dp))
            trailingContent()
        } else if (onClick != null) {
            Text(
                "›",
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
internal fun CleanSwitchPreference(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    description: String? = null,
    icon: (@Composable () -> Unit)? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isEnabled: Boolean = true,
) {
    CleanPreferenceEntry(
        modifier = modifier,
        title = title,
        description = description,
        icon = icon,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = isEnabled,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Color(0xFF22C55E),
                    checkedThumbColor = Color.White,
                    checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                    uncheckedThumbColor = Color.White,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        },
        onClick = { onCheckedChange(!checked) },
        isEnabled = isEnabled,
    )
}

@Composable
internal fun CleanPreferenceGroupTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

/**
 * Header sub-halaman: tombol kembali lingkaran + judul sejajar satu baris,
 * selalu di bawah status bar. statusBarsPadding di sini adalah satu-satunya
 * inset atas header: pemanggil overlay mencadangkan ruang status bar +
 * AppBarHeight (64dp = 10 + 44 + 10) untuk kontennya, pemanggil alur kolom
 * (About/Storage) dan Scaffold topBar (FontLicenses) tidak menambah inset
 * atas lagi, jadi tidak ada padding dobel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsHeader(
    title: String,
    onBack: () -> Unit,
    onLongClickBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(settingsCardColor())
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), CircleShape)
                .combinedClickable(
                    onClick = onBack,
                    onLongClick = onLongClickBack,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.arrow_back),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Kartu grup navy solid, pola yang sama dengan grup di halaman Pengaturan. */
@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(16.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettingsCardShape)
            .background(settingsCardColor())
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), SettingsCardShape)
            .padding(contentPadding),
        content = content,
    )
}

/** Judul seksi di dalam kartu: judul tegas + keterangan kecil, tanpa dekorasi berlebih. */
@Composable
internal fun SettingsCardHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/** Pil pilihan tunggal (pengganti FilterChip bawaan agar konsisten dengan gaya pengaturan). */
@Composable
internal fun SettingsPillChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Warna switch seragam: aksen tema saat aktif, abu netral saat mati. */
@Composable
internal fun settingsSwitchColors() = SwitchDefaults.colors(
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedBorderColor = Color.Transparent,
    uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
    uncheckedThumbColor = Color.White,
    uncheckedBorderColor = Color.Transparent,
    disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
    disabledUncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
)

/** Garis pemisah halus antarbaris di dalam kartu. */
@Composable
internal fun SettingsDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    )
}
