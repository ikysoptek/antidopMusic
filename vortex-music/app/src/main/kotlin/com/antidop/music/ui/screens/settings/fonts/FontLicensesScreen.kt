package com.antidop.music.ui.screens.settings.fonts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.font.CustomFontManager
import com.antidop.music.utils.AppLocaleManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontLicensesScreen(
    navController: NavController,
) {
    val uriHandler = LocalUriHandler.current
    val downloadedFonts by CustomFontManager.downloadedFontsFlow.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(AppLocaleManager.localized("Font Licenses", "Lisensi Font"))
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = AppLocaleManager.localized("Back", "Kembali"),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                ),
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    text = AppLocaleManager.localized(
                        "Fonts catalog sourced from Google Fonts, DaFont, and Fontshare. Please verify commercial usage terms for DaFont items; user-imported font files remain the responsibility of the user.",
                        "Katalog font bersumber dari Google Fonts, DaFont, dan Fontshare. Periksa ketentuan pemakaian komersial untuk font DaFont; file impor lokal menjadi tanggung jawab pengguna.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }

            if (downloadedFonts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = AppLocaleManager.localized(
                            "No downloaded or imported fonts installed.",
                            "Belum ada font terpasang untuk menampilkan lisensi.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(downloadedFonts, key = { it.id }) { meta ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = meta.family,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = AppLocaleManager.localized("License", "Lisensi") + ": " +
                                        meta.license.ifBlank { "Open Source / Unknown" },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                meta.author?.takeIf { it.isNotBlank() }?.let { authorOrFile ->
                                    Text(
                                        text = if (meta.isImported) {
                                            AppLocaleManager.localized("Source file: $authorOrFile", "File asal: $authorOrFile")
                                        } else {
                                            AppLocaleManager.localized("Author: $authorOrFile", "Penulis: $authorOrFile")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                meta.sourceUrl?.takeIf { it.startsWith("http") }?.let { url ->
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = url,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { runCatching { uriHandler.openUri(url) } },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
