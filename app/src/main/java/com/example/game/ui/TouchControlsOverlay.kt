package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.GameSettings
import com.example.game.data.TouchLayoutPreset
import com.example.game.engine.InputController
import com.example.ui.theme.AbyssBlack
import com.example.ui.theme.BoneIvory
import com.example.ui.theme.HomingViolet
import com.example.ui.theme.InfernalEmber
import com.example.ui.theme.InfernalGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianSurface
import kotlin.math.hypot

/**
 * Multi-touch responsive controls with strict pointerId isolation, spring press feedback,
 * smooth joystick fade-out, separated Cycle & Quick-Swap buttons, and active AUTO-FIRE badge.
 */
@Composable
fun TouchControlsOverlay(
    settings: GameSettings,
    powerTier: Int,
    homingCharges: Int,
    activeWeaponIndex: Int,
    secondaryWeaponIndex: Int,
    dodgeCooldownRatio: Float,
    chronoActive: Boolean,
    input: InputController,
    modifier: Modifier = Modifier
) {
    val isLefty = settings.touchPreset == TouchLayoutPreset.LEFT_HANDED
    val opacity = settings.touchOpacity
    val presetPad = when (settings.touchPreset) {
        TouchLayoutPreset.COMPACT -> 10.dp
        TouchLayoutPreset.WIDE -> 26.dp
        else -> 16.dp
    }

    var joyOrigin by remember { mutableStateOf<Offset?>(null) }
    var lastJoyOrigin by remember { mutableStateOf<Offset?>(null) }
    var joyKnob by remember { mutableStateOf(Offset.Zero) }
    var firePressed by remember { mutableStateOf(false) }
    var homingPressed by remember { mutableStateOf(false) }
    var jumpPressed by remember { mutableStateOf(false) }

    val joyAlpha by animateFloatAsState(
        targetValue = if (joyOrigin != null) opacity else 0f,
        animationSpec = tween(durationMillis = if (joyOrigin != null) 70 else 200),
        label = "joystick_alpha"
    )

    DisposableEffect(input) {
        onDispose {
            input.setTouchMove(0f, 0f)
            input.setTouchFire(false)
            input.setTouchHoming(false)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        val compactScreen = min(maxWidth, maxHeight) < 390.dp || maxWidth < 520.dp
        val effectiveScale = if (compactScreen) settings.touchScale.coerceAtMost(1.12f) else settings.touchScale
        val fireSize = (82f * effectiveScale).dp.coerceIn(60.dp, 108.dp)
        val subSize = (56f * effectiveScale).dp.coerceIn(48.dp, 74.dp)
        val chipSize = 48.dp
        val gap = if (compactScreen) 10.dp else 14.dp
        val joyMaxRadiusPx = with(LocalDensity.current) { 46.dp.toPx() * effectiveScale }

        // Movement Drag Zone (left half normally, right half for Left-Handed preset)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.46f)
                .align(if (isLefty) Alignment.CenterEnd else Alignment.CenterStart)
                .pointerInput(isLefty, joyMaxRadiusPx) {
                    var activeId: PointerId? = null
                    val maxRadius = joyMaxRadiusPx.coerceAtLeast(36f)
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                if (activeId == null && change.changedToDown()) {
                                    activeId = change.id
                                    joyOrigin = change.position
                                    lastJoyOrigin = change.position
                                    joyKnob = Offset.Zero
                                    change.consume()
                                } else if (change.id == activeId) {
                                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                        activeId = null
                                        joyOrigin = null
                                        joyKnob = Offset.Zero
                                        input.setTouchMove(0f, 0f)
                                    } else {
                                        val origin = joyOrigin ?: change.position
                                        val dx = change.position.x - origin.x
                                        val dy = change.position.y - origin.y
                                        val len = hypot(dx, dy)
                                        val clamped = if (len > maxRadius) maxRadius / len else 1f
                                        val kx = dx * clamped
                                        val ky = dy * clamped
                                        joyKnob = Offset(kx, ky)
                                        input.setTouchMove(kx / maxRadius, ky / maxRadius)
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            val drawOrigin = joyOrigin ?: lastJoyOrigin
            if (drawOrigin != null && joyAlpha > 0.01f) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(joyAlpha)
                ) {
                    drawCircle(
                        color = InfernalEmber.copy(alpha = 0.36f),
                        radius = 52.dp.toPx() * effectiveScale,
                        center = drawOrigin,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = BoneIvory.copy(alpha = 0.62f),
                        radius = 19.dp.toPx() * effectiveScale,
                        center = Offset(drawOrigin.x + joyKnob.x, drawOrigin.y + joyKnob.y)
                    )
                }
            }
        }

        // Camera Look Drag Zone (opposite half)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.54f)
                .align(if (isLefty) Alignment.CenterStart else Alignment.CenterEnd)
                .pointerInput(isLefty) {
                    var activeId: PointerId? = null
                    var lastPos = Offset.Zero
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                if (activeId == null && change.changedToDown()) {
                                    activeId = change.id
                                    lastPos = change.position
                                    change.consume()
                                } else if (change.id == activeId) {
                                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                        activeId = null
                                    } else {
                                        val dx = change.position.x - lastPos.x
                                        val dy = change.position.y - lastPos.y
                                        lastPos = change.position
                                        input.addTouchLookDelta(dx, dy)
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        )

        // Action Buttons cluster with clamped non-overlapping spacing
        val clusterAlign = if (isLefty) Alignment.BottomStart else Alignment.BottomEnd
        val sign = if (isLefty) 1 else -1

        Box(
            modifier = Modifier
                .align(clusterAlign)
                .padding(horizontal = presetPad, vertical = if (compactScreen) 12.dp else 18.dp)
                .alpha(opacity)
        ) {
            // Primary FIRE button (tap = Shotgun burst, hold = Spray)
            TouchHoldButton(
                label = stringResource(R.string.btn_fire),
                size = fireSize,
                accent = InfernalEmber,
                pressed = firePressed,
                onStateChange = { down ->
                    firePressed = down
                    input.setTouchFire(down)
                },
                modifier = Modifier
                    .align(clusterAlign)
                    .testTag("touch_fire_button")
            )

            // Active AUTO-FIRE badge anchored cleanly at the top-inner rim of FIRE button
            AnimatedVisibility(
                visible = settings.autoFireTouch,
                enter = fadeIn(tween(150)) + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                exit = fadeOut(tween(120)) + scaleOut(),
                modifier = Modifier
                    .align(clusterAlign)
                    .offset {
                        IntOffset(
                            x = (sign * (fireSize * 0.62f).roundToPx()),
                            y = (-(fireSize - 10.dp).roundToPx())
                        )
                    }
            ) {
                Text(
                    text = stringResource(R.string.btn_auto),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = AbyssBlack,
                    modifier = Modifier
                        .background(InfernalGold, RoundedCornerShape(3.dp))
                        .border(1.dp, AbyssBlack.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("touch_autofire_badge")
                )
            }

            // JUMP button
            TouchHoldButton(
                label = stringResource(R.string.btn_jump),
                size = subSize,
                accent = BoneIvory,
                pressed = jumpPressed,
                onStateChange = { down ->
                    jumpPressed = down
                    if (down) input.triggerJump(fromTouch = true)
                },
                modifier = Modifier
                    .align(clusterAlign)
                    .offset {
                        IntOffset(
                            x = (sign * (fireSize + gap).roundToPx()),
                            y = (-4.dp).roundToPx()
                        )
                    }
                    .testTag("touch_jump_button")
            )

            // HOMING button (highlighted when Tier 3+ and charges available)
            val homingReady = powerTier >= 3 && homingCharges > 0
            TouchHoldButton(
                label = if (powerTier >= 3) homingCharges.toString() else stringResource(R.string.btn_homing),
                size = subSize,
                accent = if (homingReady) HomingViolet else BoneIvory.copy(alpha = 0.45f),
                pressed = homingPressed,
                onStateChange = { down ->
                    homingPressed = down
                    input.setTouchHoming(down)
                },
                modifier = Modifier
                    .align(clusterAlign)
                    .offset {
                        IntOffset(
                            x = (sign * 6.dp.roundToPx()),
                            y = (-(fireSize + gap).roundToPx())
                        )
                    }
                    .testTag("touch_homing_button")
            )

            // Chrono-Dodge dash button with animated cooldown arc
            TouchDodgeButton(
                label = stringResource(R.string.btn_dodge),
                size = subSize,
                cooldownRatio = dodgeCooldownRatio,
                chronoActive = chronoActive,
                onTap = { input.triggerDodge(fromTouch = true) },
                modifier = Modifier
                    .align(clusterAlign)
                    .offset {
                        IntOffset(
                            x = (sign * (fireSize + subSize + gap * 2).roundToPx()),
                            y = (-4.dp).roundToPx()
                        )
                    }
                    .testTag("touch_dodge_button")
            )

            // Weapon Cycle chip (cycles SZTYLETY / LANCA / KOSA / GRANATNIK)
            val cycleLabel = when (activeWeaponIndex) {
                1 -> "LNC"
                2 -> "KOS"
                3 -> "GRN"
                else -> "SZT"
            }
            TouchTapChip(
                label = cycleLabel,
                accent = InfernalGold,
                onTap = { input.triggerCycleWeapon() },
                modifier = Modifier
                    .align(clusterAlign)
                    .offset {
                        IntOffset(
                            x = (sign * (fireSize + gap + 2.dp).roundToPx()),
                            y = (-(subSize + gap + 4.dp).roundToPx())
                        )
                    }
                    .testTag("touch_weapon_button")
            )

            // Instant Quick-Swap button (clearly separated above/beside Cycle chip)
            val isOnPrimary = activeWeaponIndex == 0
            val swapTargetShort = if (isOnPrimary) {
                when (secondaryWeaponIndex) {
                    2 -> "KOS"
                    3 -> "GRN"
                    else -> "LNC"
                }
            } else {
                "SZT"
            }
            val swapAccent = if (isOnPrimary) HomingViolet else InfernalEmber
            TouchQuickSwapChip(
                targetLabel = swapTargetShort,
                accent = swapAccent,
                onTap = { input.triggerQuickSwapWeapon() },
                modifier = Modifier
                    .align(clusterAlign)
                    .offset {
                        IntOffset(
                            x = (sign * (fireSize + gap + 2.dp).roundToPx()),
                            y = (-(subSize + chipSize + gap * 2).roundToPx())
                        )
                    }
                    .testTag("touch_quick_swap_button")
            )
        }

        // Instant Restart micro button (top-left opposite Pause, guaranteed 48.dp target)
        TouchTapChip(
            label = stringResource(R.string.btn_r),
            accent = InfernalGold,
            onTap = { input.triggerRestart() },
            modifier = Modifier
                .align(if (isLefty) Alignment.TopEnd else Alignment.TopStart)
                .padding(top = 6.dp, start = 10.dp, end = 10.dp)
                .alpha(opacity * 0.92f)
                .testTag("touch_restart_button")
        )
    }
}

@Composable
private fun TouchHoldButton(
    label: String,
    size: Dp,
    accent: Color,
    pressed: Boolean,
    onStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "touch_hold_scale"
    )
    DisposableEffect(Unit) {
        onDispose { onStateChange(false) }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (pressed) accent.copy(alpha = 0.42f)
                else ObsidianSurface.copy(alpha = 0.58f)
            )
            .border(
                width = if (pressed) 2.dp else 1.dp,
                color = accent.copy(alpha = if (pressed) 0.98f else 0.72f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                var activeId: PointerId? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (activeId == null && change.changedToDown()) {
                                activeId = change.id
                                onStateChange(true)
                                change.consume()
                            } else if (change.id == activeId &&
                                (change.changedToUpIgnoreConsumed() || !change.pressed)
                            ) {
                                activeId = null
                                onStateChange(false)
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
            color = BoneIvory,
            maxLines = 1
        )
    }
}

@Composable
private fun TouchTapChip(
    label: String,
    accent: Color,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "touch_chip_scale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(4.dp))
            .background(if (pressed) accent.copy(alpha = 0.25f) else ObsidianSurface.copy(alpha = 0.58f))
            .border(1.dp, accent.copy(alpha = if (pressed) 0.95f else 0.68f), RoundedCornerShape(4.dp))
            .pointerInput(Unit) {
                var activeId: PointerId? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (activeId == null && change.changedToDown()) {
                                activeId = change.id
                                pressed = true
                                onTap()
                                change.consume()
                            } else if (change.id == activeId &&
                                (change.changedToUpIgnoreConsumed() || !change.pressed)
                            ) {
                                activeId = null
                                pressed = false
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun TouchQuickSwapChip(
    targetLabel: String,
    accent: Color,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "touch_swap_scale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(4.dp))
            .background(if (pressed) accent.copy(alpha = 0.28f) else ObsidianSurface.copy(alpha = 0.68f))
            .border(1.dp, accent.copy(alpha = if (pressed) 1f else 0.85f), RoundedCornerShape(4.dp))
            .pointerInput(Unit) {
                var activeId: PointerId? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (activeId == null && change.changedToDown()) {
                                activeId = change.id
                                pressed = true
                                onTap()
                                change.consume()
                            } else if (change.id == activeId &&
                                (change.changedToUpIgnoreConsumed() || !change.pressed)
                            ) {
                                activeId = null
                                pressed = false
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = stringResource(R.string.action_quick_swap),
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = targetLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                color = BoneIvory,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TouchDodgeButton(
    label: String,
    size: Dp,
    cooldownRatio: Float,
    chronoActive: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "touch_dodge_scale"
    )
    val ready = cooldownRatio <= 0.02f
    val accent = when {
        chronoActive -> Color(0xFF33E2FF)
        ready -> Color(0xFF28D6E8)
        else -> BoneIvory.copy(alpha = 0.35f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (pressed || chronoActive) accent.copy(alpha = 0.34f)
                else ObsidianSurface.copy(alpha = 0.62f)
            )
            .border(
                width = if (ready || chronoActive) 1.5.dp else 1.dp,
                color = accent.copy(alpha = if (ready || chronoActive) 0.92f else 0.45f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                var activeId: PointerId? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (activeId == null && change.changedToDown()) {
                                activeId = change.id
                                pressed = true
                                onTap()
                                change.consume()
                            } else if (change.id == activeId &&
                                (change.changedToUpIgnoreConsumed() || !change.pressed)
                            ) {
                                activeId = null
                                pressed = false
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        if (cooldownRatio > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sweep = (1f - cooldownRatio.coerceIn(0f, 1f)) * 360f
                drawArc(
                    color = Color(0xFF28D6E8).copy(alpha = 0.72f),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (ready || chronoActive) BoneIvory else BoneIvory.copy(alpha = 0.55f),
            maxLines = 1
        )
    }
}
