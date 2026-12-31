package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalLunaColors
import com.example.ui.theme.PlayfairDisplayFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Мягкий экран приветствия при запуске приложения с надписью «Для самой красивой девочки».
 */
@Composable
fun StartupGreetingOverlay(
    visible: Boolean,
    isLoaded: Boolean,
    isHolidaySeason: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val contentAlpha = remember { Animatable(0f) }
    val contentScale = remember { Animatable(0.94f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        launch {
            contentAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            )
        }
        launch {
            contentScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            )
        }
    }

    LaunchedEffect(visible, isLoaded) {
        if (visible && isLoaded) {
            delay(1_850L)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            lunaColors.topGradientStart,
                            lunaColors.topGradientMid,
                            lunaColors.topGradientEnd,
                        ),
                    ),
                )
                .testTag("startup_greeting_overlay"),
            contentAlignment = Alignment.Center,
        ) {
            if (isHolidaySeason) {
                FallingSnowOverlay(modifier = Modifier.fillMaxSize())
            }

            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 32.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = contentAlpha.value
                        scaleX = contentScale.value
                        scaleY = contentScale.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val iconRes = if (isHolidaySeason) {
                    R.drawable.luna_icon_holiday
                } else {
                    R.drawable.luna_icon_regular
                }
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = lunaColors.heroGlowRose,
                            spotColor = lunaColors.brightPeriodPink.copy(alpha = 0.45f),
                        )
                        .clip(RoundedCornerShape(28.dp)),
                ) {
                    Image(
                        painter = painterResource(id = iconRes),
                        contentDescription = stringResource(R.string.cd_startup_logo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = stringResource(R.string.startup_greeting),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = PlayfairDisplayFontFamily,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 27.sp,
                        lineHeight = 35.sp,
                        letterSpacing = 0.2.sp,
                    ),
                    color = lunaColors.cycleHeadingColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("startup_greeting_text"),
                )
            }
        }
    }
}
