package com.antidop.music.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.constants.LogoStyleKey
import com.antidop.music.ui.component.AntidopStyledEmblem
import com.antidop.music.ui.component.drawLogoStyleBackground
import com.antidop.music.utils.LauncherIconManager
import com.antidop.music.utils.LauncherIconStyle
import com.antidop.music.utils.rememberEnumPreference

@Composable
fun LogoThemeScreen(navController: NavController) {
    val context = LocalContext.current
    // Disimpan di LogoStyleKey (terpisah dari warna aksen tema) -> logo header ikut berubah real-time.
    val (activeStyle, setActiveStyle) = rememberEnumPreference(LogoStyleKey, LauncherIconManager.getCurrentStyle(context))
    val groups = remember { LauncherIconStyle.entries.groupBy { it.group } }
    val accent = Color(0xFFE8EAF0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060608))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                    .clickable { navController.navigateUp() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.65f, size.height * 0.20f)
                        lineTo(size.width * 0.30f, size.height * 0.50f)
                        lineTo(size.width * 0.65f, size.height * 0.80f)
                    }
                    drawPath(
                        path = p,
                        color = Color.White,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(text = "Theme Logo", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${LauncherIconStyle.entries.size} tema \u2022 ikon & warna aksen aplikasi",
                    color = Color.White.copy(alpha = 0.60f),
                    fontSize = 12.sp
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            groups.forEach { (groupName, styles) ->
                item(key = "hdr_$groupName", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = groupName.uppercase(),
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                    )
                }
                items(styles.size, key = { styles[it].name }) { idx ->
                    val style = styles[idx]
                    val isSelected = style == activeStyle
                    val shape = RoundedCornerShape(16.dp)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(shape)
                            .background(if (isSelected) Color.White.copy(alpha = 0.08f) else Color(0xFF0B0C10))
                            .border(
                                width = if (isSelected) 1.2.dp else 0.7.dp,
                                color = if (isSelected) accent else Color.White.copy(alpha = 0.08f),
                                shape = shape
                            )
                            .clickable {
                                setActiveStyle(style)
                                LauncherIconManager.applyLauncherStyle(context, style)
                                // Accent dipisah: ganti logo tidak mengubah warna tema aplikasi
                                Toast.makeText(context, "Theme Logo: ${style.displayName}", Toast.LENGTH_SHORT).show()
                            }
                            .padding(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Brush.linearGradient(colors = listOf(style.bgStart, style.bgEnd)))
                                .border(0.7.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) { drawLogoStyleBackground(style) }
                            AntidopStyledEmblem(style, Modifier.fillMaxSize())
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = style.displayName,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
