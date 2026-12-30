package com.example.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.RETRO_PALETTE_PRESETS
import com.example.game.engine.RetroPalettePreset
import com.example.game.engine.TrailStyle
import com.example.game.engine.WeaponSlotStyle
import com.example.game.engine.WeaponStyleSlot
import com.example.ui.theme.AbyssBlack
import com.example.ui.theme.AshBone
import com.example.ui.theme.BoneIvory
import com.example.ui.theme.InfernalEmber
import com.example.ui.theme.InfernalGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import kotlin.math.roundToInt

/**
 * Customization panel inside the 3D Weapon Gallery Overlay for editing
 * retro color palettes (curated presets + custom RGB sliders) and particle trails
 * per primary dagger tier (P1–P4) and secondary weapon slot.
 */
@Composable
fun WeaponPaletteStudioControls(
    slot: WeaponStyleSlot,
    style: WeaponSlotStyle,
    effectiveColor: Color,
    onSelectPreset: (RetroPalettePreset) -> Unit,
    onRgbChange: (Float, Float, Float) -> Unit,
    onTrailStyleChange: (TrailStyle) -> Unit,
    onTrailIntensityChange: (Float) -> Unit,
    onApplyDaggers: () -> Unit,
    onApplyAll: () -> Unit,
    onResetSlot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderAccent by animateColorAsState(
        targetValue = effectiveColor.copy(alpha = 0.52f),
        animationSpec = tween(160),
        label = "studio_panel_border"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(ObsidianElevated.copy(alpha = 0.94f))
            .border(1.dp, borderAccent, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Active slot header + color status pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(effectiveColor)
                        .border(1.dp, BoneIvory.copy(alpha = 0.8f), CircleShape)
                )
                Text(
                    text = slot.displayName,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = effectiveColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("studio_slot_header")
                )
            }
            Text(
                text = when {
                    !style.useCustomColor -> stringResource(R.string.studio_inherited)
                    style.presetId == "CUSTOM" -> stringResource(R.string.studio_custom)
                    else -> RETRO_PALETTE_PRESETS.firstOrNull { it.id == style.presetId }?.name
                        ?: style.presetId.replace("_", " ")
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp
                ),
                color = if (style.useCustomColor) InfernalGold else AshBone,
                maxLines = 1
            )
        }

        // Curated retro palette swatches (2 clean rows of 4)
        Text(
            text = stringResource(R.string.studio_presets),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 1.2.sp),
            color = AshBone
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RETRO_PALETTE_PRESETS.chunked(4).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val pColor = Color(preset.r, preset.g, preset.b, 1f)
                        val selected = style.useCustomColor && style.presetId == preset.id
                        val bgColor by animateColorAsState(
                            targetValue = if (selected) pColor.copy(alpha = 0.25f) else ObsidianSurface,
                            animationSpec = tween(140),
                            label = "preset_bg"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (selected) pColor else ObsidianBorder.copy(alpha = 0.72f),
                            animationSpec = tween(140),
                            label = "preset_border"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(bgColor)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = chipBorder,
                                    shape = RoundedCornerShape(2.dp)
                                )
                                .clickable { onSelectPreset(preset) }
                                .padding(horizontal = 4.dp)
                                .testTag("studio_preset_${preset.id.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(pColor)
                            )
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 7.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) BoneIvory else AshBone,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Custom RGB sliders (comfortable touch height)
        Text(
            text = stringResource(R.string.studio_rgb),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 1.2.sp),
            color = AshBone
        )
        RgbChannelSlider(
            channel = "R",
            value = effectiveColor.red,
            tint = Color(0.95f, 0.28f, 0.28f),
            onValueChange = { onRgbChange(it, effectiveColor.green, effectiveColor.blue) },
            testTag = "studio_rgb_r"
        )
        RgbChannelSlider(
            channel = "G",
            value = effectiveColor.green,
            tint = Color(0.28f, 0.92f, 0.45f),
            onValueChange = { onRgbChange(effectiveColor.red, it, effectiveColor.blue) },
            testTag = "studio_rgb_g"
        )
        RgbChannelSlider(
            channel = "B",
            value = effectiveColor.blue,
            tint = Color(0.32f, 0.65f, 1.0f),
            onValueChange = { onRgbChange(effectiveColor.red, effectiveColor.green, it) },
            testTag = "studio_rgb_b"
        )

        // Particle trail style selector
        Text(
            text = stringResource(R.string.studio_trail_style),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 1.2.sp),
            color = AshBone
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TrailStyle.entries.forEach { tStyle ->
                val active = style.trailStyle == tStyle
                val tBg by animateColorAsState(
                    targetValue = if (active) effectiveColor.copy(alpha = 0.25f) else ObsidianSurface,
                    animationSpec = tween(140),
                    label = "trail_bg"
                )
                val tBorder by animateColorAsState(
                    targetValue = if (active) effectiveColor else ObsidianBorder,
                    animationSpec = tween(140),
                    label = "trail_border"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(tBg)
                        .border(width = 1.dp, color = tBorder, shape = RoundedCornerShape(2.dp))
                        .clickable { onTrailStyleChange(tStyle) }
                        .padding(horizontal = 2.dp)
                        .testTag("studio_trail_${tStyle.name.lowercase()}")
                ) {
                    Text(
                        text = tStyle.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 7.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (active) BoneIvory else AshBone,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Trail density slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.studio_trail_intensity),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = AshBone,
                maxLines = 1
            )
            Slider(
                value = style.trailIntensity,
                onValueChange = onTrailIntensityChange,
                valueRange = 0.3f..1.0f,
                enabled = style.trailStyle != TrailStyle.NONE,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .testTag("studio_trail_intensity_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = effectiveColor,
                    activeTrackColor = effectiveColor,
                    inactiveTrackColor = ObsidianBorder
                )
            )
            Text(
                text = "${(style.trailIntensity * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp
                ),
                color = BoneIvory,
                maxLines = 1
            )
        }

        // Copy / Reset actions (full comfortable touch height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudioActionButton(
                label = stringResource(R.string.studio_apply_daggers),
                accent = InfernalEmber,
                onClick = onApplyDaggers,
                modifier = Modifier
                    .weight(1f)
                    .testTag("studio_apply_daggers_button")
            )
            StudioActionButton(
                label = stringResource(R.string.studio_apply_all),
                accent = InfernalGold,
                onClick = onApplyAll,
                modifier = Modifier
                    .weight(1f)
                    .testTag("studio_apply_all_button")
            )
            StudioActionButton(
                label = stringResource(R.string.studio_reset_slot),
                accent = AshBone,
                onClick = onResetSlot,
                modifier = Modifier
                    .weight(0.85f)
                    .testTag("studio_reset_slot_button")
            )
        }
    }
}

@Composable
private fun RgbChannelSlider(
    channel: String,
    value: Float,
    tint: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = channel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = tint
        )
        Slider(
            value = value.coerceIn(0.05f, 1f),
            onValueChange = onValueChange,
            valueRange = 0.05f..1f,
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = ObsidianBorder
            )
        )
        Text(
            text = "${(value.coerceIn(0f, 1f) * 255).roundToInt()}".padStart(3, ' '),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.sp
            ),
            color = BoneIvory
        )
    }
}

@Composable
private fun StudioActionButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(AbyssBlack.copy(alpha = 0.65f))
            .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun WeaponSlotSelectorRail(
    selectedSlot: WeaponStyleSlot,
    slotColors: Map<WeaponStyleSlot, Color>,
    customizedSlots: Set<WeaponStyleSlot>,
    onSelectSlot: (WeaponStyleSlot) -> Unit,
    modifier: Modifier = Modifier
) {
    val customShort = stringResource(R.string.studio_custom_short)
    val skinShort = stringResource(R.string.studio_skin_short)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val narrow = maxWidth < 500.dp
        val rowMod = if (narrow) {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxWidth()
        }
        Row(
            modifier = rowMod,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WeaponStyleSlot.entries.forEach { s ->
                val selected = s == selectedSlot
                val dotColor = slotColors[s] ?: InfernalEmber
                val isCustom = s in customizedSlots
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 1.0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "slot_scale"
                )
                val borderCol by animateColorAsState(
                    targetValue = when {
                        selected -> dotColor
                        isCustom -> dotColor.copy(alpha = 0.65f)
                        else -> ObsidianBorder
                    },
                    animationSpec = tween(150),
                    label = "slot_border"
                )
                val slotMod = if (narrow) Modifier.width(72.dp) else Modifier.weight(1f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = slotMod
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (selected) dotColor.copy(alpha = 0.24f) else ObsidianElevated)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = borderCol,
                            shape = RoundedCornerShape(3.dp)
                        )
                        .clickable { onSelectSlot(s) }
                        .padding(horizontal = 3.dp)
                        .testTag("studio_slot_${s.name.lowercase()}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = s.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 8.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (selected) BoneIvory else AshBone,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (isCustom) customShort else skinShort,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                        color = if (isCustom) InfernalGold else AshBone.copy(alpha = 0.6f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
