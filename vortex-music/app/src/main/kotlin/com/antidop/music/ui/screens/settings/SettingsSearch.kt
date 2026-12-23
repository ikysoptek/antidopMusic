package com.antidop.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

private val destinations = listOf(
    "Pemutaran audio antrean" to "settings/player",
    "Lirik gaya" to "settings/lyrics_style",
    "Tampilan antarmuka" to "settings/appearance",
    "Tema warna" to "settings/appearance/theme",
    "Logo dan tema ikon" to "settings/logo_theme",
    "Dynamic Island" to "settings/island",
    "Performa" to "settings/performance",
    "Konten bahasa" to "settings/content",
    "Data" to "settings/data",
    "Penyimpanan cache" to "settings/storage",
    "Privasi riwayat" to "settings/privacy",
    "Cadangkan dan pulihkan" to "settings/backup_restore",
    "Integrasi Discord Last.fm" to "settings/integrations",
    "Alarm" to "settings/alarm",
    "Pembaruan" to "settings/updater",
    "Tentang developer" to "settings/about",
)

@Composable
internal fun SettingsSearch(navController: NavController) {
    var query by remember { mutableStateOf("") }
    OutlinedTextField(
        value = query, onValueChange = { query = it }, singleLine = true,
        placeholder = { Text("Cari di pengaturan") },
        shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()
    )
    if (query.isNotBlank()) {
        val hits = destinations.filter { it.first.contains(query.trim(), ignoreCase = true) }
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
        ) {
            if (hits.isEmpty()) Text("Tidak ditemukan", Modifier.padding(16.dp), color = Color.Gray)
            hits.forEach { (name, route) ->
                Text(
                    "$name  ›",
                    Modifier.fillMaxWidth().clickable { navController.navigate(route) }.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}
