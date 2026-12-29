package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.MoodOption
import com.example.ui.theme.LocalLunaColors
import kotlinx.coroutines.delay

enum class DogActivity(val labelRu: String) {
    IDLE("Сидит"),
    STAND("Стоит"),
    WALK("Гуляет"),
    PLAY_BALL("Играет с мячом"),
    PLAY_BOW("Зовёт играть"),
    JUMP("Радуется"),
    REST("Отдыхает"),
    SLEEP("Спит"),
}

enum class PetAccessory(val code: String, val titleRu: String, @DrawableRes val iconRes: Int?) {
    NONE("NONE", "Без аксессуара", null),
    BOW("BOW", "Розовый бантик", R.drawable.pet_item_bow),
    COLLAR("COLLAR", "Ошейник", R.drawable.pet_item_collar);

    companion object {
        fun fromCode(code: String): PetAccessory =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

private val WALK_FRAMES = listOf(
    R.drawable.dog_walk_1,
    R.drawable.dog_walk_2,
    R.drawable.dog_walk_3,
    R.drawable.dog_walk_4,
    R.drawable.dog_walk_5,
    R.drawable.dog_walk_6,
)

@DrawableRes
fun dogEmotionFaceForMood(moods: List<MoodOption>, isPeriodActive: Boolean): Int {
    return when {
        MoodOption.JOY in moods || MoodOption.INSPIRED in moods -> R.drawable.dog_face_joy
        MoodOption.TENDER in moods -> R.drawable.dog_face_wink
        MoodOption.IRRITABLE in moods || MoodOption.ANXIOUS in moods -> R.drawable.dog_face_grumpy
        MoodOption.SAD in moods -> R.drawable.dog_face_shy
        MoodOption.TIRED in moods || isPeriodActive -> R.drawable.dog_face_tired
        MoodOption.CALM in moods -> R.drawable.dog_face_curious
        else -> R.drawable.dog_face_happy
    }
}

@Composable
fun AnimatedDogSprite(
    activity: DogActivity,
    accessory: PetAccessory,
    modifier: Modifier = Modifier,
) {
    var walkFrameIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(activity) {
        if (activity == DogActivity.WALK) {
            while (true) {
                delay(125L)
                walkFrameIndex = (walkFrameIndex + 1) % WALK_FRAMES.size
            }
        } else {
            walkFrameIndex = 0
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "dog_idle_motion")
    val breathingScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (activity == DogActivity.SLEEP) 1.025f else 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (activity == DogActivity.JUMP) 360 else 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dog_breathing",
    )
    val jumpOffsetY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (activity == DogActivity.JUMP) -14f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dog_jump",
    )

    val spriteRes = when (activity) {
        DogActivity.WALK -> WALK_FRAMES[walkFrameIndex]
        DogActivity.STAND -> R.drawable.dog_pose_stand
        DogActivity.PLAY_BALL -> R.drawable.dog_pose_play_ball
        DogActivity.PLAY_BOW -> R.drawable.dog_pose_play_bow
        DogActivity.JUMP -> R.drawable.dog_pose_jump
        DogActivity.REST -> R.drawable.dog_pose_rest
        DogActivity.SLEEP -> R.drawable.dog_pose_sleep
        DogActivity.IDLE -> R.drawable.dog_pose_sit_happy
    }

    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        Image(
            painter = painterResource(id = spriteRes),
            contentDescription = "Питомец Луны",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleY = breathingScale
                    translationY = jumpOffsetY
                },
        )
        accessory.iconRes?.let { accRes ->
            if (activity == DogActivity.IDLE || activity == DogActivity.STAND || activity == DogActivity.JUMP) {
                Image(
                    painter = painterResource(id = accRes),
                    contentDescription = accessory.titleRu,
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = (-4).dp, y = 4.dp),
                )
            }
        }
    }
}

/**
 * Компактный интерактивный компаньон на главном экране (как в референсном макете справа от кнопки).
 */
@Composable
fun TodayPetCompanionWidget(
    petName: String,
    accessory: PetAccessory,
    moods: List<MoodOption>,
    isPeriodActive: Boolean,
    onOpenPetCare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultActivity = remember(moods, isPeriodActive) {
        when {
            MoodOption.TIRED in moods || isPeriodActive -> DogActivity.SLEEP
            MoodOption.JOY in moods -> DogActivity.PLAY_BOW
            else -> DogActivity.IDLE
        }
    }

    var currentActivity by remember(defaultActivity) { mutableStateOf(defaultActivity) }
    var showHeartBurst by remember { mutableStateOf(false) }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(1400L)
            showHeartBurst = false
            currentActivity = defaultActivity
        }
    }

    Box(
        modifier = modifier.size(width = 112.dp, height = 118.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Мисочка рядом с собачкой (как в референсном скриншоте)
        Image(
            painter = painterResource(id = R.drawable.pet_item_bowl),
            contentDescription = "Мисочка питомца $petName",
            modifier = Modifier
                .size(34.dp)
                .align(Alignment.BottomStart)
                .offset(x = 2.dp, y = (-2).dp),
        )

        // Кликабельная собачка с анимацией реакции
        Box(
            modifier = Modifier
                .size(width = 92.dp, height = 104.dp)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(18.dp))
                .clickable {
                    currentActivity = if (currentActivity == DogActivity.WALK) {
                        DogActivity.JUMP
                    } else {
                        DogActivity.WALK
                    }
                    showHeartBurst = true
                }
                .testTag("today_pet_companion"),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedDogSprite(
                activity = currentActivity,
                accessory = accessory,
                modifier = Modifier.size(width = 88.dp, height = 98.dp),
            )
        }

        // Сердечко-реакция при поглаживании
        AnimatedVisibility(
            visible = showHeartBurst,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-4).dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.pet_item_heart),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
        }

        // Кнопка ухода и выбора аксессуаров (48dp touch target, иконка 28dp как на скриншоте)
        Box(
            modifier = Modifier
                .size(48.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 8.dp, y = 8.dp)
                .clickable(onClick = onOpenPetCare)
                .testTag("today_pet_care_button"),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 3.dp,
                modifier = Modifier.size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Checkroom,
                        contentDescription = "Уход за питомцем $petName",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PetCareBottomSheet(
    petName: String,
    accessory: PetAccessory,
    moods: List<MoodOption>,
    isPeriodActive: Boolean,
    onDismiss: () -> Unit,
    onSavePetPrefs: (name: String, accessory: PetAccessory) -> Unit,
) {
    val lunaColors = LocalLunaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var nameDraft by remember(petName) { mutableStateOf(petName) }
    var selectedAccessory by remember(accessory) { mutableStateOf(accessory) }
    var activity by remember { mutableStateOf(DogActivity.IDLE) }
    var reactionMessage by remember { mutableStateOf("Нажмите на действие или предмет, чтобы поиграть с питомцем!") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = nameDraft.ifBlank { "Тайга" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Состояние: ${activity.labelRu}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                // Эмоция питомца в тон настроению дня
                Surface(
                    shape = CircleShape,
                    color = lunaColors.cycleCardBg,
                    modifier = Modifier.size(60.dp),
                ) {
                    Image(
                        painter = painterResource(id = dogEmotionFaceForMood(moods, isPeriodActive)),
                        contentDescription = "Настроение питомца",
                        modifier = Modifier.padding(6.dp),
                    )
                }
            }

            // Сцена с ровной анимацией персонажа
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = lunaColors.periodCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedDogSprite(
                        activity = activity,
                        accessory = selectedAccessory,
                        modifier = Modifier
                            .size(width = 160.dp, height = 148.dp)
                            .testTag("pet_sheet_stage_sprite"),
                    )
                }
            }

            Text(
                text = reactionMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            // Выбор позы / зацикленной анимации
            Text("Анимация", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DogActivity.entries.forEach { mode ->
                    FilterChip(
                        selected = activity == mode,
                        onClick = {
                            activity = mode
                            reactionMessage = when (mode) {
                                DogActivity.WALK -> "Запущена ровная зацикленная прогулка (6 кадров)!"
                                DogActivity.STAND -> "Бодро стоит на лапках и ждёт ваших дел."
                                DogActivity.REST -> "Устроилась поудобнее, чтобы набраться сил."
                                DogActivity.SLEEP -> "Собачка уютно свернулась и отдыхает."
                                DogActivity.PLAY_BALL -> "Играет со своим любимым розовым мячиком!"
                                DogActivity.PLAY_BOW -> "Хвостик виляет — зовёт размяться и поиграть!"
                                DogActivity.JUMP -> "Счастлива видеть вас в хорошем настроении!"
                                DogActivity.IDLE -> "Спокойно сидит рядом и поддерживает вас."
                            }
                        },
                        label = { Text(mode.labelRu) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = lunaColors.activePillBg,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.testTag("pet_activity_${mode.name.lowercase()}"),
                    )
                }
            }

            // Предметы для взаимодействия
            Text("Предметы для ухода", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PetItemButton(
                    iconRes = R.drawable.pet_item_bowl,
                    label = "Миска",
                    onClick = {
                        activity = DogActivity.JUMP
                        reactionMessage = "Вкусный ужин в миске — питомец доволен!"
                    },
                    modifier = Modifier.weight(1f).testTag("pet_action_feed"),
                )
                PetItemButton(
                    iconRes = R.drawable.pet_item_ball,
                    label = "Мячик",
                    onClick = {
                        activity = DogActivity.PLAY_BALL
                        reactionMessage = "Поймала мячик! Настроение поднимается."
                    },
                    modifier = Modifier.weight(1f).testTag("pet_action_ball"),
                )
                PetItemButton(
                    iconRes = R.drawable.pet_item_rope,
                    label = "Канат",
                    onClick = {
                        activity = DogActivity.PLAY_BOW
                        reactionMessage = "Весело перетягивает розовый канат!"
                    },
                    modifier = Modifier.weight(1f).testTag("pet_action_rope"),
                )
                PetItemButton(
                    iconRes = R.drawable.pet_item_bone,
                    label = "Косточка",
                    onClick = {
                        activity = DogActivity.STAND
                        reactionMessage = "Хрустит любимой косточкой!"
                    },
                    modifier = Modifier.weight(1f).testTag("pet_action_bone"),
                )
                PetItemButton(
                    iconRes = R.drawable.pet_item_bed,
                    label = "Лежанка",
                    onClick = {
                        activity = DogActivity.REST
                        reactionMessage = "Тёплая лежанка для спокойного отдыха."
                    },
                    modifier = Modifier.weight(1f).testTag("pet_action_bed"),
                )
            }

            // Аксессуары
            Text("Аксессуары", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PetAccessory.entries.forEach { acc ->
                    FilterChip(
                        selected = selectedAccessory == acc,
                        onClick = {
                            selectedAccessory = acc
                            onSavePetPrefs(nameDraft, acc)
                        },
                        label = { Text(acc.titleRu) },
                        modifier = Modifier.testTag("pet_accessory_${acc.code.lowercase()}"),
                    )
                }
            }

            OutlinedTextField(
                value = nameDraft,
                onValueChange = {
                    val clean = it.take(20)
                    nameDraft = clean
                    onSavePetPrefs(clean, selectedAccessory)
                },
                label = { Text("Кличка питомца") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pet_name_input"),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun PetItemButton(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(54.dp),
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.padding(8.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}
