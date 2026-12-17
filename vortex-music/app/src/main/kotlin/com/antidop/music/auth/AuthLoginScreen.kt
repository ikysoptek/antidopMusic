/**
 * Antidop Musik Project (C) 2026
 *
 * Layar Login/Daftar: MASUK = lampu berdiri (Lamp Login V5), DAFTAR = colokan & stopkontak.
 */

package com.antidop.music.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val StageBg = Color(0xFF0B0E14)
private val Amber = Color(0xFFFACC15)

/**
 * @param onBack    null = tidak ada tombol kembali (login wajib di awal)
 * @param onSuccess dipanggil setelah animasi sukses selesai
 */
@Composable
fun AuthLoginScreen(
    onBack: (() -> Unit)?,
    onSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    var tab by remember { mutableIntStateOf(0) } // 0 = MASUK, 1 = DAFTAR
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageOk by remember { mutableStateOf(false) }

    var lampOn by remember { mutableStateOf(false) }
    val flicker = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }

    var plugTarget by remember { mutableFloatStateOf(0f) }
    var connected by remember { mutableStateOf(false) }
    var led by remember { mutableStateOf(OutletLed.IDLE) }
    var sparkTrigger by remember { mutableIntStateOf(0) }

    val voltage = run {
        var v = 0
        if (identifier.isNotEmpty()) v += minOf(45, identifier.length * 4)
        if (password.isNotEmpty()) v += minOf(55, Math.round(password.length / 10f * 55))
        minOf(100, v)
    }

    // Steker maju mengikuti ketikan (hanya saat tidak sedang proses/terhubung)
    LaunchedEffect(voltage, tab) {
        if (tab == 1 && !loading && !connected) plugTarget = voltage / 100f * 66f
    }

    fun clearStatus() {
        message = null
        if (led == OutletLed.ERROR) led = OutletLed.IDLE
    }

    suspend fun failFx(msg: String) {
        AntidopAuthSfx.fail()
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        message = msg
        messageOk = false
        if (tab == 1) {
            led = OutletLed.ERROR
            sparkTrigger++
            plugTarget = -16f
        } else {
            scope.launch {
                flicker.snapTo(1f)
                flicker.animateTo(0f, tween(450))
            }
        }
        repeat(3) {
            shake.animateTo(14f, tween(45))
            shake.animateTo(-14f, tween(45))
        }
        shake.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
        if (tab == 1) {
            delay(250)
            plugTarget = voltage / 100f * 66f
        }
    }

    fun submit() {
        if (loading) return
        scope.launch {
            loading = true
            message = null
            if (tab == 1) {
                plugTarget = 94f
                delay(650)
                AntidopAuthSfx.plugIn()
            } else {
                AntidopAuthSfx.tick()
            }
            val started = System.currentTimeMillis()
            val result = AntidopAuthManager.authenticate(context, identifier, password)
            val wait = 500L - (System.currentTimeMillis() - started)
            if (wait > 0) delay(wait)
            loading = false
            when (result) {
                is AuthResult.Success -> {
                    messageOk = true
                    message = if (result.registered) "Akun dibuat! Selamat datang, ${result.name}"
                    else "Selamat datang kembali, ${result.name}"
                    if (tab == 1) {
                        connected = true
                        led = OutletLed.OK
                    }
                    AntidopAuthSfx.success()
                    if (tab == 1) {
                        // DAFTAR: nyalakan tegangan 100% sebentar, lalu pindah ke tab MASUK (tidak langsung ke Beranda)
                        plugTarget = 66f
                        delay(1500)
                        message = "Pendaftaran berhasil! Sekarang masuk dengan menarik tali lampu."
                        tab = 0
                        connected = false
                        led = OutletLed.IDLE
                        plugTarget = 0f
                        password = ""
                        showPassword = false
                        lampOn = false
                        messageOk = true
                    } else {
                        delay(1300)
                        onSuccess()
                    }
                }
                is AuthResult.Failure -> failFx(result.message)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(StageBg).systemBarsPadding()) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            ) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White) }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 56.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AuthTabs(selected = tab, onSelect = {
                if (it != tab && !loading) {
                    tab = it
                    message = null
                    connected = false
                    led = OutletLed.IDLE
                    plugTarget = if (it == 1) voltage / 100f * 66f else 0f
                }
            })
            Spacer(Modifier.height(10.dp))

            if (tab == 0) {
                LampScene(
                    on = lampOn,
                    flicker = flicker.value,
                    onToggle = {
                        AntidopAuthSfx.switchClick()
                        if (lampOn && identifier.isNotBlank() && password.isNotEmpty() && !loading) {
                            submit() // tarik tali saat form terisi = proses masuk
                        } else {
                            lampOn = !lampOn
                        }
                    },
                )
                if (!lampOn) {
                    Text(
                        "Tarik tali lampu untuk menyalakan",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                PlugScene(plugOffset = plugTarget, connected = connected, led = led, sparkTrigger = sparkTrigger)
                VoltageMeter(
                    percent = voltage,
                    status = when {
                        connected -> "TERHUBUNG"
                        led == OutletLed.ERROR -> "KORSLETING!"
                        else -> "SIAP"
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            AnimatedVisibility(
                visible = tab == 1 || lampOn,
                enter = fadeIn(tween(450)) + expandVertically(tween(450)),
                exit = fadeOut(tween(200)) + shrinkVertically(tween(200)),
            ) {
                GlassCard(Modifier.offset { IntOffset(shake.value.toInt(), 0) }) {
                    Text(
                        if (tab == 0) "Selamat datang kembali" else "Colok dulu, baru masuk.",
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (tab == 0) "Masuk untuk menyimpan streak & level kamu."
                        else "Isi saja, otomatis terdaftar tanpa verifikasi rumit.",
                        color = Color.White.copy(alpha = 0.65f), fontSize = 12.5.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
                    )
                    AuthField(
                        value = identifier,
                        onValueChange = { identifier = it; clearStatus(); if (tab == 1) AntidopAuthSfx.tick() },
                        label = "Nama / Email",
                        keyboardType = KeyboardType.Email,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlashlightPasswordField(
                        value = password,
                        onValueChange = { password = it; clearStatus(); if (tab == 1) AntidopAuthSfx.tick() },
                        visible = showPassword,
                        onToggle = { showPassword = !showPassword; AntidopAuthSfx.switchClick() },
                    )
                    message?.let {
                        Text(
                            it,
                            color = if (messageOk) Color(0xFF34D399) else Color(0xFFF87171),
                            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { submit() },
                        enabled = !loading && identifier.isNotBlank() && password.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color(0xFF111315)),
                    ) {
                        Text(
                            when {
                                loading -> "Memeriksa…"
                                tab == 0 -> "Masuk"
                                else -> "Colokkan & Daftar"
                            },
                            fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthTabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.07f))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)), RoundedCornerShape(50))
            .padding(4.dp),
    ) {
        listOf("MASUK", "DAFTAR").forEachIndexed { i, label ->
            val active = selected == i
            val bg by animateFloatAsState(if (active) 1f else 0f, tween(220), label = "tab")
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Amber.copy(alpha = bg))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSelect(i) }
                    .padding(horizontal = 28.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = lerp(Color.White.copy(alpha = 0.7f), Color(0xFF111315), bg),
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp,
                )
            }
        }
    }
}

@Composable
private fun VoltageMeter(percent: Int, status: String) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("TEGANGAN $percent%", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(
                status,
                color = when (status) { "TERHUBUNG" -> Color(0xFF34D399); "KORSLETING!" -> Color(0xFFF87171); else -> Color.White.copy(alpha = 0.6f) },
                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val lit = Math.round(percent / 100f * 12)
            repeat(12) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (i < lit) Amber else Color.White.copy(alpha = 0.1f))
                )
            }
        }
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.05f))
                )
            )
            .border(
                BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.06f)))),
                RoundedCornerShape(26.dp),
            )
            .padding(20.dp),
    ) { content() }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors(Color.White),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun fieldColors(text: Color, border: Color = Color.White.copy(alpha = 0.22f)) =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = text,
        unfocusedTextColor = text,
        focusedBorderColor = Amber,
        unfocusedBorderColor = border,
        focusedLabelColor = Amber,
        unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
        cursorColor = Amber,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
    )

/**
 * Kolom password dengan efek senter: saat ikon mata ditekan, kerucut cahaya kuning menyorot
 * dari ikon mata ke seluruh lebar kotak, dan teks berubah gelap agar kontras.
 */
@Composable
private fun FlashlightPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggle: () -> Unit,
) {
    val lit by animateFloatAsState(if (visible) 1f else 0f, tween(300), label = "flashlight")
    val textColor = lerp(Color.White, Color(0xFF0F172A), lit)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                if (lit > 0.01f) {
                    val eyeX = size.width - 30.dp.toPx()
                    val cy = size.height / 2f
                    val beam = Path().apply {
                        moveTo(eyeX, cy - 7.dp.toPx())
                        lineTo(0f, 0f)
                        lineTo(0f, size.height)
                        lineTo(eyeX, cy + 7.dp.toPx())
                        close()
                    }
                    drawPath(
                        beam,
                        Brush.horizontalGradient(
                            listOf(Color(0xFFFEF08A).copy(alpha = lit), Color(0xFFFACC15).copy(alpha = lit)),
                            startX = 0f, endX = eyeX,
                        ),
                    )
                    // halo kecil di ikon mata
                    drawCircle(Color(0xFFFEF08A).copy(alpha = 0.65f * lit), 17.dp.toPx(), Offset(eyeX, cy))
                }
            },
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text("Password", color = lerp(Color.White.copy(alpha = 0.6f), Color(0xFF334155), lit)) },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors(textColor, border = lerp(Color.White.copy(alpha = 0.22f), Amber, lit)),
            trailingIcon = {
                IconButton(onClick = onToggle) {
                    Icon(
                        if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "Lihat password",
                        tint = lerp(Color.White.copy(alpha = 0.8f), Color(0xFF0F172A), lit),
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
