package com.antidop.music.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.auth.AntidopAuthManager
import com.antidop.music.auth.AuthResult
import com.antidop.music.auth.AntidopAuthSfx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random


private data class ElectricSpark(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val color: Color,
    val radius: Float,
    var alpha: Float
)

@Composable
fun AntidopPlugLoginScreen(onSuccess: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDark by remember { mutableStateOf(true) }
    var sfxEnabled by remember { mutableStateOf(AntidopAuthSfx.enabled) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }

    var isPlugging by remember { mutableStateOf(false) }
    var isConnected by remember { mutableStateOf(false) }
    var isShortCircuit by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingName by remember { mutableStateOf<String?>(null) }
    var pendingResult by remember { mutableStateOf<AuthResult.Success?>(null) }

    val shakeOffset = remember { Animatable(0f) }
    val sparks = remember { mutableStateListOf<ElectricSpark>() }

    val bgColor = if (isDark) Color(0xFF111315) else Color(0xFFF5F3FF)
    val cardColor = if (isDark) Color(0xFF1A1D21) else Color(0xFFFFFFFF)
    val inputBg = if (isDark) Color(0xFF15181C) else Color(0xFFF8FAFC)
    val textPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF1E1B4B)
    val textSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E8F0)
    val accentYellow = Color(0xFFFACC15)
    val accentText = Color(0xFF111315)

    val voltagePercent = remember(email, password) {
        var p = 0
        if (email.trim().isNotEmpty()) p += (email.trim().length * 4).coerceAtMost(45)
        if (password.isNotEmpty()) p += ((password.length / 10f) * 55f).roundToInt().coerceAtMost(55)
        p.coerceIn(0, 100)
    }

    val plugProgressTarget = when {
        isConnected -> 1f
        isPlugging -> 0.96f
        isShortCircuit -> -0.14f
        else -> (voltagePercent / 100f) * 0.68f
    }
    val animPlugProgress by animateFloatAsState(
        targetValue = plugProgressTarget,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "plugProgress"
    )
    val animLampGlow by animateFloatAsState(
        targetValue = if (isConnected) 1f else 0f,
        animationSpec = tween(350),
        label = "lampGlow"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "currentFlow")
    val currentDashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -44f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase"
    )

    var sparkFrame by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(sparks.isNotEmpty()) {
        var last = 0L
        while (sparks.isNotEmpty()) {
            val now = androidx.compose.runtime.withFrameNanos { n -> n }
            val step = if (last == 0L) 1f else ((now - last) / 16_666_667f).coerceIn(0f, 3f)
            last = now
            sparkFrame = now
            val it = sparks.listIterator()
            while (it.hasNext()) {
                val s = it.next()
                s.x += s.vx * step
                s.vy += 0.18f * step
                s.y += s.vy * step
                s.alpha -= 0.028f * step
                if (s.alpha <= 0f) it.remove()
            }
        }
    }

    fun triggerShortCircuit(msg: String) {
        isShortCircuit = true
        isConnected = false
        errorMessage = msg
        password = ""
        AntidopAuthSfx.fail()
        sparks.clear()
        repeat(26) {
            val angle = Random.nextFloat() * 6.283f
            val speed = 2.5f + Random.nextFloat() * 5.5f
            sparks.add(
                ElectricSpark(
                    x = 0.68f,
                    y = 0.63f,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    color = if (Random.nextBoolean()) Color(0xFFFACC15) else Color(0xFF38BDF8),
                    radius = 2.2f + Random.nextFloat() * 2.5f,
                    alpha = 1f
                )
            )
        }
        scope.launch {
            for (dx in listOf(-12f, 12f, -8f, 8f, -4f, 4f, 0f)) {
                shakeOffset.animateTo(dx, tween(45))
            }
        }
    }

    fun handlePlugAndLogin() {
        if (isPlugging || isConnected) return
        errorMessage = null
        isShortCircuit = false

        val trimmedEmail = email.trim()
        if (trimmedEmail.length < 3) {
            triggerShortCircuit("Nama/email minimal 3 karakter.")
            return
        }
        if (password.length < 4) {
            triggerShortCircuit("Password minimal 4 karakter ya.")
            return
        }

        isPlugging = true
        AntidopAuthSfx.plugIn()
        scope.launch {
            delay(680L)
            when (val res = AntidopAuthManager.authenticate(context.applicationContext, trimmedEmail, password, persist = false)) {
                is AuthResult.Success -> {
                    isPlugging = false
                    isConnected = true
                    pendingName = res.name
                    pendingResult = res
                    AntidopAuthSfx.success()
                    // Sesi belum disimpan: pengguna harus menahan ikon sidik jari sampai selesai
                }
                is AuthResult.Failure -> {
                    isPlugging = false
                    triggerShortCircuit(res.message)
                }
            }
        }
    }

    val statusRightText = when {
        isConnected -> "TERHUBUNG"
        isShortCircuit -> "KORSLETING!"
        isPlugging -> "MENCOLOK..."
        else -> "SIAP"
    }
    val statusRightColor = when {
        isConnected -> Color(0xFF10B981)
        isShortCircuit -> Color(0xFFEF4444)
        else -> textSecondary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // Logo Antidop baru (bukan lagi petir)
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(com.antidop.music.R.drawable.app_logo),
                        contentDescription = "Antidop Musik",
                        tint = textPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Antidop Musik",
                        color = textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cardColor,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                sfxEnabled = !sfxEnabled
                                AntidopAuthSfx.enabled = sfxEnabled
                                if (sfxEnabled) AntidopAuthSfx.switchClick()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (sfxEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = "SFX",
                                tint = textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (sfxEnabled) "SFX" else "MUTE",
                                color = textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(cardColor)
                            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                            .clickable {
                                isDark = !isDark
                                AntidopAuthSfx.switchClick()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Tema",
                            tint = accentYellow,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    val lampX = w * 0.24f
                    val bulbY = h * 0.24f
                    if (animLampGlow > 0.01f) {
                        val conePath = Path().apply {
                            moveTo(lampX, bulbY + 6.dp.toPx())
                            lineTo(w * 0.03f, h * 0.94f)
                            lineTo(w * 0.45f, h * 0.94f)
                            close()
                        }
                        drawPath(
                            path = conePath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFFACC15).copy(alpha = 0.56f * animLampGlow),
                                    Color(0xFFFACC15).copy(alpha = 0.0f)
                                ),
                                startY = bulbY,
                                endY = h * 0.94f
                            )
                        )
                    }
                    drawLine(
                        color = Color(0xFF475569),
                        start = Offset(lampX, 0f),
                        end = Offset(lampX, bulbY - 16.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx()
                    )
                    val shadePath = Path().apply {
                        moveTo(lampX - 20.dp.toPx(), bulbY - 6.dp.toPx())
                        quadraticTo(lampX, bulbY - 24.dp.toPx(), lampX + 20.dp.toPx(), bulbY - 6.dp.toPx())
                        close()
                    }
                    drawPath(shadePath, Color(0xFF2C323B))
                    drawCircle(
                        color = if (isConnected) Color(0xFFFACC15) else Color(0xFF475569),
                        radius = 9.5.dp.toPx(),
                        center = Offset(lampX, bulbY)
                    )

                    val socketLeft = w * 0.68f
                    val socketW = 74.dp.toPx()
                    val socketH = 104.dp.toPx()
                    val socketTop = h * 0.36f
                    val socketCenterY = socketTop + socketH * 0.50f

                    val plugBaseX = w * 0.24f
                    val plugTravel = (socketLeft - 22.dp.toPx()) - plugBaseX
                    val plugX = plugBaseX + plugTravel * animPlugProgress
                    val plugW = 52.dp.toPx()
                    val plugH = 36.dp.toPx()
                    val plugTop = socketCenterY - plugH / 2f

                    val cablePath = Path().apply {
                        moveTo(-8.dp.toPx(), socketCenterY + 18.dp.toPx())
                        quadraticTo(
                            plugX * 0.52f,
                            socketCenterY + 18.dp.toPx(),
                            plugX + 4.dp.toPx(),
                            socketCenterY
                        )
                    }
                    drawPath(
                        path = cablePath,
                        color = Color(0xFF2D333D),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    )
                    if (isConnected) {
                        drawPath(
                            path = cablePath,
                            color = Color(0xFFFACC15),
                            style = Stroke(
                                width = 3.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), currentDashPhase)
                            )
                        )
                    }

                    drawRoundRect(
                        color = Color(0xFFFACC15),
                        topLeft = Offset(plugX + plugW - 2.dp.toPx(), socketCenterY - 10.dp.toPx()),
                        size = Size(22.dp.toPx(), 5.5.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFFFACC15),
                        topLeft = Offset(plugX + plugW - 2.dp.toPx(), socketCenterY + 4.5.dp.toPx()),
                        size = Size(22.dp.toPx(), 5.5.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )

                    drawRoundRect(
                        color = Color(0xFFF8FAFC),
                        topLeft = Offset(plugX, plugTop),
                        size = Size(plugW, plugH),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFFCBD5E1),
                        topLeft = Offset(plugX, plugTop),
                        size = Size(plugW, plugH),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFFE2E8F0),
                        topLeft = Offset(plugX + 9.dp.toPx(), plugTop + 7.dp.toPx()),
                        size = Size(10.dp.toPx(), plugH - 14.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )

                    drawRoundRect(
                        color = Color(0xFFF8FAFC),
                        topLeft = Offset(socketLeft, socketTop),
                        size = Size(socketW, socketH),
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFFCBD5E1),
                        topLeft = Offset(socketLeft, socketTop),
                        size = Size(socketW, socketH),
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    val socketCx = socketLeft + socketW / 2f
                    drawCircle(
                        color = Color(0xFFE2E8F0),
                        radius = 23.dp.toPx(),
                        center = Offset(socketCx, socketCenterY)
                    )
                    drawCircle(Color(0xFF1E293B), radius = 4.dp.toPx(), center = Offset(socketCx - 9.dp.toPx(), socketCenterY))
                    drawCircle(Color(0xFF1E293B), radius = 4.dp.toPx(), center = Offset(socketCx + 9.dp.toPx(), socketCenterY))

                    val ledColor = when {
                        isConnected -> Color(0xFF10B981)
                        isShortCircuit -> Color(0xFFEF4444)
                        else -> Color(0xFF64748B)
                    }
                    drawCircle(
                        color = ledColor,
                        radius = 4.5.dp.toPx(),
                        center = Offset(socketCx, socketTop + socketH - 14.dp.toPx())
                    )

                    sparkFrame.let { } // gambar ulang tiap frame
                    sparks.forEach { s ->
                        drawCircle(
                            color = s.color.copy(alpha = s.alpha.coerceIn(0f, 1f)),
                            radius = s.radius.dp.toPx(),
                            center = Offset(s.x * w, s.y * h)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "TEGANGAN $voltagePercent%",
                        color = textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = statusRightText,
                        color = statusRightColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                        .fillMaxWidth()
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = textPrimary)) { append("Colok dulu,\n") }
                            withStyle(SpanStyle(color = accentYellow)) { append("baru masuk.") }
                        },
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 29.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Isi email & password, lalu colokkan stekernya.",
                        color = textSecondary,
                        fontSize = 12.5.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "TEGANGAN",
                            color = textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "$voltagePercent%",
                            color = textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    val litBars = ((voltagePercent / 100f) * 12f).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(12) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (idx < litBars) accentYellow else borderColor)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Email",
                        color = textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                            isShortCircuit = false
                            AntidopAuthSfx.tick()
                        },
                        placeholder = { Text("nama@antidop.id", color = textSecondary.copy(alpha = 0.6f)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = textSecondary, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(13.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = inputBg,
                            unfocusedContainerColor = inputBg,
                            focusedBorderColor = accentYellow,
                            unfocusedBorderColor = borderColor,
                            focusedTextColor = textPrimary,
                            unfocusedTextColor = textPrimary,
                            cursorColor = accentYellow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Password",
                        color = textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                            isShortCircuit = false
                            AntidopAuthSfx.tick()
                        },
                        placeholder = { Text("Minimal 4 karakter", color = textSecondary.copy(alpha = 0.6f)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = textSecondary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                passwordVisible = !passwordVisible
                                AntidopAuthSfx.switchClick()
                            }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Lihat password",
                                    tint = if (passwordVisible) accentYellow else textSecondary
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(13.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = inputBg,
                            unfocusedContainerColor = inputBg,
                            focusedBorderColor = accentYellow,
                            unfocusedBorderColor = borderColor,
                            focusedTextColor = textPrimary,
                            unfocusedTextColor = textPrimary,
                            cursorColor = accentYellow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = Color(0xFFF87171),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 5.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { rememberMe = !rememberMe }
                        ) {
                            Checkbox(
                                checked = rememberMe,
                                onCheckedChange = { rememberMe = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = accentYellow,
                                    checkmarkColor = accentText
                                )
                            )
                            Text("Ingat saya", color = textSecondary, fontSize = 12.sp)
                        }

                        Text(
                            text = "Lupa password?",
                            color = accentYellow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                AntidopAuthSfx.switchClick()
                                Toast.makeText(context, "Akun baru dibuat otomatis saat pertama masuk. Password minimal 4 karakter.", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    Button(
                        onClick = { handlePlugAndLogin() },
                        enabled = !isPlugging && !isConnected,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentYellow,
                            contentColor = accentText,
                            disabledContainerColor = accentYellow.copy(alpha = 0.85f),
                            disabledContentColor = accentText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = when {
                                isConnected -> "Terhubung ✓"
                                isPlugging -> "Mencolokkan..."
                                else -> "Colokkan & Masuk"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                PlugSuccessCard(
                    visible = isConnected,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    val userName = pendingName ?: email.substringBefore("@").ifBlank { "User" }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardColor,
                        border = BorderStroke(1.dp, borderColor),
                        shadowElevation = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF10B981).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "● TERHUBUNG",
                                    color = Color(0xFF10B981),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Selamat datang, $userName!",
                                color = textPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Arus mengalir lancar. Kamu sudah masuk.",
                                color = textSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "220V" to "Tegangan",
                                    "2.0s" to "Waktu colok",
                                    "100%" to "Daya"
                                ).forEach { (valStr, lblStr) ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(inputBg)
                                            .border(1.dp, borderColor, RoundedCornerShape(11.dp))
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = valStr,
                                            color = accentYellow,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = lblStr,
                                            color = textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(13.dp))

                            HoldFingerprintVerify(
                                accent = accentYellow,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                onVerified = {
                                    val res = pendingResult
                                    if (res != null) {
                                        scope.launch {
                                            AntidopAuthManager.commitSession(context.applicationContext, email, res)
                                            onSuccess()
                                        }
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.height(7.dp))

                            OutlinedButton(
                                onClick = {
                                    AntidopAuthSfx.switchClick()
                                    isConnected = false
                                    isPlugging = false
                                    isShortCircuit = false
                                    pendingName = null
                                    pendingResult = null
                                },
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                            ) {
                                Text(
                                    text = "Cabut & ulangi",
                                    color = textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun PlugSuccessCard(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(280)) + slideInVertically { it / 3 } + scaleIn(initialScale = 0.95f),
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        content()
    }
}


/** Verifikasi tahan sidik jari: tahan ikon sampai cincin penuh, baru benar-benar masuk ke aplikasi. */
@Composable
private fun HoldFingerprintVerify(
    accent: Color,
    textPrimary: Color,
    textSecondary: Color,
    onVerified: () -> Unit,
) {
    var pressing by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    val holdPercent by remember {
        androidx.compose.runtime.derivedStateOf { (progress.value * 20).toInt() * 5 }
    }
    LaunchedEffect(pressing, done) {
        if (done) return@LaunchedEffect
        if (pressing) {
            val remainingMs = ((1f - progress.value) * 1800f).toInt().coerceAtLeast(1)
            progress.animateTo(1f, androidx.compose.animation.core.tween(remainingMs, easing = androidx.compose.animation.core.LinearEasing))
            if (progress.value >= 1f) {
                done = true
            }
        } else {
            progress.animateTo(0f, androidx.compose.animation.core.tween(450))
        }
    }
    // Penyelesaian dipisah supaya tidak ikut dibatalkan saat `done` berubah
    val latestOnVerified by androidx.compose.runtime.rememberUpdatedState(onVerified)
    LaunchedEffect(done) {
        if (done) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            AntidopAuthSfx.success()
            delay(750L)
            latestOnVerified()
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Verifikasi identitas",
            color = textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .size(112.dp)
                .pointerInput(done) {
                    if (!done) {
                        detectTapGestures(
                            onPress = {
                                pressing = true
                                try { awaitRelease() } finally { pressing = false }
                            }
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = textSecondary.copy(alpha = 0.25f), startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)
                )
                drawArc(
                    color = if (done) Color(0xFF10B981) else accent, startAngle = -90f, sweepAngle = 360f * progress.value, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
            }
            Box(
                modifier = Modifier
                    .size(82.dp)
                    .clip(CircleShape)
                    .background((if (done) Color(0xFF10B981) else accent).copy(alpha = if (pressing || done) 0.28f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = if (done) Icons.Rounded.Check else Icons.Rounded.Fingerprint,
                    contentDescription = "Sidik jari",
                    tint = if (done) Color(0xFF10B981) else accent,
                    modifier = Modifier.size(46.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                done -> "Terverifikasi ✓"
                pressing -> "Terus tahan… $holdPercent%"
                else -> "Tahan ikon sidik jari sampai selesai"
            },
            color = if (done) Color(0xFF10B981) else textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
