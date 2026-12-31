package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.ui.theme.LocalLunaColors
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HolidayAtmosphereOverlay(
    showGarland: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        FallingSnowOverlay(modifier = Modifier.fillMaxSize())
        if (showGarland) {
            TopHolidayGarland(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
fun FallingSnowOverlay(
    modifier: Modifier = Modifier,
) {
    val isDark = LocalLunaColors.current.isDark
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.holiday_snow))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        speed = 0.30f,
    )

    LottieAnimation(
        composition = composition,
        progress = { progress },
        contentScale = ContentScale.Crop,
        enableMergePaths = true,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (isDark) 0.38f else 0.48f }
            .testTag("holiday_snow_overlay"),
    )
}

@Composable
fun TopHolidayGarland(
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val isDark = lunaColors.isDark

    val transition = rememberInfiniteTransition(label = "holiday_garland_transition")
    val shimmerPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "holiday_garland_shimmer",
    )

    val bulbColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFFFFD875), // Тёплое золото
                Color(0xFFFF7AA6), // Нежно-розовый акцент Луны
                Color(0xFF8CD6FF), // Ледяной голубой
                Color(0xFF8CE0BA), // Зимняя мята
            )
        } else {
            listOf(
                Color(0xFFF6B93B), // Мягкое золото
                Color(0xFFEC5C8E), // Розовый акцент Луны
                Color(0xFF5FB4F2), // Небесно-ледяной
                Color(0xFF59BA92), // Еловая мята
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .testTag("holiday_garland_overlay"),
    ) {
        val w = size.width
        if (w <= 0f) return@Canvas

        val swagCount = (w / 115.dp.toPx()).roundToInt().coerceIn(3, 7)
        val swagWidth = w / swagCount
        val topAnchorY = 2.dp.toPx()
        val sagDropPx = 12.dp.toPx()

        val wirePath = Path().apply {
            moveTo(0f, topAnchorY)
            for (i in 0 until swagCount) {
                val startX = i * swagWidth
                val midX = startX + swagWidth * 0.5f
                val endX = startX + swagWidth
                quadraticTo(midX, topAnchorY + sagDropPx * 2f, endX, topAnchorY)
            }
        }

        val wireColor = if (isDark) {
            Color(0xFFB5A7B4).copy(alpha = 0.55f)
        } else {
            Color(0xFF7D6B7D).copy(alpha = 0.36f)
        }
        drawPath(
            path = wirePath,
            color = wireColor,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
        )

        // Огоньки располагаются равномерно вдоль провисающих дуг (по 3 лампочки на дугу)
        val bulbsPerSwag = 3
        val totalBulbs = swagCount * bulbsPerSwag
        val bulbRadius = 3.2.dp.toPx()
        val glowRadius = 10.5.dp.toPx()

        for (b in 0 until totalBulbs) {
            val swagIndex = b / bulbsPerSwag
            val localIndex = b % bulbsPerSwag
            // t от 0.2 до 0.8 внутри каждой дуги, чтобы огоньки не наезжали на углы иконок по краям
            val t = 0.20f + localIndex * 0.30f
            val x = (swagIndex + t) * swagWidth
            // Квадратичная кривая Безье y(t) = (1-t)^2 * y0 + 2(1-t)t * cy + t^2 * y2
            val oneMinusT = 1f - t
            val cy = topAnchorY + sagDropPx * 2f
            val y = oneMinusT * oneMinusT * topAnchorY +
                2f * oneMinusT * t * cy +
                t * t * topAnchorY

            val pulse = 0.5f + 0.5f * sin(shimmerPhase + b * 1.15f)
            val baseColor = bulbColors[b % bulbColors.size]
            val glowAlpha = (if (isDark) 0.22f else 0.16f) + pulse * (if (isDark) 0.30f else 0.22f)
            val bulbAlpha = 0.68f + pulse * 0.32f

            // Мягкое свечение лампочки
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        baseColor.copy(alpha = glowAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(x, y + 3.dp.toPx()),
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = Offset(x, y + 3.dp.toPx()),
            )

            // Миниатюрный цоколь
            drawLine(
                color = wireColor,
                start = Offset(x, y),
                end = Offset(x, y + 2.dp.toPx()),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Сама лампочка
            drawCircle(
                color = baseColor.copy(alpha = bulbAlpha),
                radius = bulbRadius,
                center = Offset(x, y + 3.8.dp.toPx()),
            )
            // Маленький тёплый блик в центре лампочки
            drawCircle(
                color = Color.White.copy(alpha = bulbAlpha * 0.65f),
                radius = bulbRadius * 0.38f,
                center = Offset(x - bulbRadius * 0.2f, y + 3.1.dp.toPx()),
            )
        }
    }
}
