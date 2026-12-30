package com.example.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.GameSettings
import com.example.game.data.GraphicsQuality
import com.example.game.data.HudSnapshot
import com.example.game.data.TouchLayoutPreset
import com.example.game.data.TouchVisibilityMode
import com.example.game.engine.WeaponSkin
import com.example.ui.theme.AbyssBlack
import com.example.ui.theme.AshBone
import com.example.ui.theme.BloodGem
import com.example.ui.theme.BoneIvory
import com.example.ui.theme.HomingViolet
import com.example.ui.theme.InfernalEmber
import com.example.ui.theme.InfernalGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PauseSettingsOverlay(
    settings: GameSettings,
    hud: HudSnapshot,
    gemBank: Int,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onFovChange: (Float) -> Unit,
    onInvertYChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onAutoFireChange: (Boolean) -> Unit,
    onCrtFilterChange: (Boolean) -> Unit,
    onNativeResolutionChange: (Boolean) -> Unit,
    onReverbAmountChange: (Float) -> Unit,
    onSkinSelect: (WeaponSkin) -> Unit,
    onOpenSkinGallery: () -> Unit,
    onOpenGemShop: () -> Unit,
    onPresetChange: (TouchLayoutPreset) -> Unit,
    onScaleChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onVisibilityChange: (TouchVisibilityMode) -> Unit,
    onGraphicsQualityChange: (GraphicsQuality) -> Unit,
    onShowFpsChange: (Boolean) -> Unit,
    onAimAssistChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val muteText = stringResource(R.string.state_mute)
    var selectedTab by remember { mutableIntStateOf(0) }
    val totalPerkStacks = hud.activePerks.sumOf { it.count }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.80f))
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
        ) {
            val isNarrow = maxWidth < 540.dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(ObsidianSurface.copy(alpha = 0.96f))
                    .border(1.dp, InfernalEmber.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header + Action Buttons (wraps cleanly on narrow screens)
                if (isNarrow) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = BoneIvory
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRestart,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pause_restart_button"),
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(1.dp, InfernalGold.copy(alpha = 0.7f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.action_restart),
                                    tint = InfernalGold
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_restart), color = InfernalGold, maxLines = 1)
                            }
                            Button(
                                onClick = onResume,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pause_resume_button"),
                                shape = RoundedCornerShape(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = InfernalEmber)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.action_resume),
                                    tint = AbyssBlack
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_resume), color = AbyssBlack, maxLines = 1)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = BoneIvory
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onRestart,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pause_restart_button"),
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(1.dp, InfernalGold.copy(alpha = 0.7f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.action_restart),
                                    tint = InfernalGold
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_restart), color = InfernalGold)
                            }
                            Button(
                                onClick = onResume,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pause_resume_button"),
                                shape = RoundedCornerShape(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = InfernalEmber)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.action_resume),
                                    tint = AbyssBlack
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_resume), color = AbyssBlack)
                            }
                        }
                    }
                }

                // Tab Switcher + Quick Shop shortcut
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceChipBox(
                        label = stringResource(R.string.pause_tab_settings),
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pause_tab_settings")
                    )
                    ChoiceChipBox(
                        label = "${stringResource(R.string.pause_tab_perks)} ($totalPerkStacks)",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pause_tab_perks")
                    )
                    OutlinedButton(
                        onClick = onOpenGemShop,
                        shape = RoundedCornerShape(2.dp),
                        border = BorderStroke(1.dp, BloodGem.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pause_shop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Diamond,
                            contentDescription = stringResource(R.string.shop_open),
                            tint = BloodGem,
                            modifier = Modifier.width(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "$gemBank",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = InfernalGold,
                            maxLines = 1
                        )
                    }
                }

                if (selectedTab == 1) {
                    PausePerksAndStatsTab(hud = hud, gemBank = gemBank)
                } else {
                // Responsive Camera/Audio + Touch layout sections
                val cameraAudioContent: @Composable (Modifier) -> Unit = { mod ->
                    Column(
                        modifier = mod,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SliderRow(
                            label = stringResource(R.string.settings_sensitivity),
                            valueText = "${(settings.lookSensitivity * 100).roundToInt()}%",
                            value = settings.lookSensitivity,
                            range = 0.35f..2.5f,
                            onValueChange = onSensitivityChange,
                            testTag = "sensitivity_slider"
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SliderRow(
                                    label = stringResource(R.string.settings_sfx),
                                    valueText = if (settings.isMuted) muteText else "${(settings.sfxVolume * 100).roundToInt()}%",
                                    value = if (settings.isMuted) 0f else settings.sfxVolume,
                                    range = 0f..1f,
                                    onValueChange = onSfxVolumeChange,
                                    testTag = "sfx_volume_slider"
                                )
                            }
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier.testTag("mute_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (settings.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_mute_audio),
                                    tint = if (settings.isMuted) AshBone else InfernalEmber
                                )
                            }
                        }

                        SliderRow(
                            label = stringResource(R.string.settings_ambient),
                            valueText = if (settings.isMuted) muteText else "${(settings.ambientVolume * 100).roundToInt()}%",
                            value = if (settings.isMuted) 0f else settings.ambientVolume,
                            range = 0f..1f,
                            onValueChange = onAmbientVolumeChange,
                            testTag = "ambient_volume_slider"
                        )

                        SliderRow(
                            label = stringResource(R.string.settings_reverb),
                            valueText = if (settings.isMuted) muteText else "${(settings.reverbAmount * 100).roundToInt()}%",
                            value = if (settings.isMuted) 0f else settings.reverbAmount,
                            range = 0f..1f,
                            onValueChange = onReverbAmountChange,
                            testTag = "reverb_slider"
                        )

                        SliderRow(
                            label = stringResource(R.string.settings_fov),
                            valueText = "${settings.fovDegrees.roundToInt()}°",
                            value = settings.fovDegrees,
                            range = 70f..115f,
                            onValueChange = onFovChange,
                            testTag = "fov_slider"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChoiceChipBox(
                                label = "${stringResource(R.string.settings_invert_y)}: ${stringResource(if (settings.invertY) R.string.state_on else R.string.state_off)}",
                                selected = settings.invertY,
                                onClick = { onInvertYChange(!settings.invertY) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invert_y_toggle")
                            )
                            ChoiceChipBox(
                                label = "${stringResource(R.string.settings_haptics)}: ${stringResource(if (settings.hapticsEnabled) R.string.state_on else R.string.state_off)}",
                                selected = settings.hapticsEnabled,
                                onClick = { onHapticsChange(!settings.hapticsEnabled) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("haptics_toggle")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChoiceChipBox(
                                label = "${stringResource(R.string.settings_autofire)}: ${stringResource(if (settings.autoFireTouch) R.string.state_on else R.string.state_off)}",
                                selected = settings.autoFireTouch,
                                onClick = { onAutoFireChange(!settings.autoFireTouch) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("autofire_touch_toggle")
                            )
                            ChoiceChipBox(
                                label = "${stringResource(R.string.settings_crt)}: ${stringResource(if (settings.crtFilterEnabled) R.string.state_on else R.string.state_off)}",
                                selected = settings.crtFilterEnabled,
                                onClick = { onCrtFilterChange(!settings.crtFilterEnabled) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("crt_filter_toggle")
                            )
                        }

                        ChoiceChipBox(
                            label = "${stringResource(R.string.settings_resolution)}: ${stringResource(if (settings.nativeResolution) R.string.settings_res_native else R.string.settings_res_retro)}",
                            selected = settings.nativeResolution,
                            onClick = { onNativeResolutionChange(!settings.nativeResolution) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("resolution_mode_toggle")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChoiceChipBox(
                                label = "${stringResource(R.string.settings_fps)}: ${stringResource(if (settings.showFps) R.string.state_on else R.string.state_off)}",
                                selected = settings.showFps,
                                onClick = { onShowFpsChange(!settings.showFps) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("show_fps_toggle")
                            )
                            ChoiceChipBox(
                                label = "${stringResource(R.string.settings_aim_assist)}: ${stringResource(if (settings.aimAssistEnabled) R.string.state_on else R.string.state_off)}",
                                selected = settings.aimAssistEnabled,
                                onClick = { onAimAssistChange(!settings.aimAssistEnabled) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("aim_assist_toggle")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_quality),
                                style = MaterialTheme.typography.labelSmall,
                                color = AshBone,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            GraphicsQuality.entries.forEach { q ->
                                ChoiceChipBox(
                                    label = q.shortLabel,
                                    selected = settings.graphicsQuality == q,
                                    onClick = { onGraphicsQualityChange(q) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quality_${q.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                val touchLayoutContent: @Composable (Modifier) -> Unit = { mod ->
                    Column(
                        modifier = mod,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_touch_layout),
                            style = MaterialTheme.typography.labelSmall,
                            color = AshBone
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TouchLayoutPreset.entries.forEach { preset ->
                                ChoiceChipBox(
                                    label = preset.label,
                                    selected = settings.touchPreset == preset,
                                    onClick = { onPresetChange(preset) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("preset_${preset.name.lowercase()}")
                                )
                            }
                        }

                        SliderRow(
                            label = stringResource(R.string.settings_touch_scale),
                            valueText = "${(settings.touchScale * 100).roundToInt()}%",
                            value = settings.touchScale,
                            range = 0.75f..1.35f,
                            onValueChange = onScaleChange,
                            testTag = "touch_scale_slider"
                        )

                        SliderRow(
                            label = stringResource(R.string.settings_touch_opacity),
                            valueText = "${(settings.touchOpacity * 100).roundToInt()}%",
                            value = settings.touchOpacity,
                            range = 0.25f..1.0f,
                            onValueChange = onOpacityChange,
                            testTag = "touch_opacity_slider"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_touch_mode),
                                style = MaterialTheme.typography.labelSmall,
                                color = AshBone,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            TouchVisibilityMode.entries.forEach { mode ->
                                ChoiceChipBox(
                                    label = mode.label,
                                    selected = settings.touchVisibility == mode,
                                    onClick = { onVisibilityChange(mode) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("touch_mode_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (isNarrow) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        cameraAudioContent(Modifier.fillMaxWidth())
                        touchLayoutContent(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        cameraAudioContent(Modifier.weight(1f))
                        touchLayoutContent(Modifier.weight(1f))
                    }
                }

                // Unlockable Weapon Skin Cosmetics (horizontally scrollable on narrow screens)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.settings_skins)}  (${settings.unlockedSkins.size}/${WeaponSkin.entries.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = AshBone
                        )
                        ChoiceChipBox(
                            label = stringResource(R.string.gallery_open),
                            selected = true,
                            onClick = onOpenSkinGallery,
                            modifier = Modifier
                                .width(126.dp)
                                .testTag("open_skin_gallery_button")
                        )
                    }
                    val skinRowMod = if (isNarrow) {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Row(
                        modifier = skinRowMod,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WeaponSkin.entries.forEach { skin ->
                            val unlocked = skin == WeaponSkin.EMBER || skin.name in settings.unlockedSkins
                            val selected = settings.selectedSkinName == skin.name && unlocked
                            val accentColor = Color(skin.r, skin.g, skin.b, 1f)
                            val borderColor by animateColorAsState(
                                targetValue = when {
                                    selected -> accentColor
                                    unlocked -> accentColor.copy(alpha = 0.5f)
                                    else -> ObsidianBorder.copy(alpha = 0.5f)
                                },
                                animationSpec = tween(160),
                                label = "pause_skin_border"
                            )
                            val chipMod = if (isNarrow) {
                                Modifier.width(92.dp)
                            } else {
                                Modifier.weight(1f)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = chipMod
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        when {
                                            selected -> accentColor.copy(alpha = 0.24f)
                                            unlocked -> ObsidianElevated
                                            else -> AbyssBlack.copy(alpha = 0.65f)
                                        }
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(2.dp)
                                    )
                                    .clickable(enabled = unlocked) { onSkinSelect(skin) }
                                    .padding(horizontal = 4.dp)
                                    .testTag("skin_chip_${skin.name.lowercase()}")
                            ) {
                                Text(
                                    text = skin.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = if (unlocked) BoneIvory else AshBone.copy(alpha = 0.45f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (unlocked) {
                                        stringResource(if (selected) R.string.gallery_equipped else R.string.state_ready)
                                    } else {
                                        skin.requirementLabel
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                    color = if (selected) InfernalGold else AshBone.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Compact Controls Reference Strip
                Text(
                    text = stringResource(R.string.controls_hint_v2),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.4.sp),
                    color = AshBone.copy(alpha = 0.85f)
                )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PausePerksAndStatsTab(
    hud: HudSnapshot,
    gemBank: Int
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pause_perks_stats_tab")
    ) {
        // Live Run Metrics Card
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianElevated.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(3.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("pause_stats_card")
        ) {
            Text(
                text = stringResource(R.string.pause_stats_header),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = InfernalGold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PauseStatItem(stringResource(R.string.hud_hp), "${hud.playerHp}/${hud.playerMaxHp}", BloodGem)
                PauseStatItem(stringResource(R.string.hud_time), String.format(Locale.US, "%.2fs", hud.elapsedSeconds), BoneIvory)
                PauseStatItem(stringResource(R.string.hud_wave), "${hud.waveNumber}", BoneIvory)
                PauseStatItem(stringResource(R.string.hud_kills), "${hud.totalKills}", InfernalEmber)
                PauseStatItem(stringResource(R.string.hud_rank), "${hud.runRank.code} (${hud.runScore})", rankColor(hud.runRank))
                PauseStatItem(stringResource(R.string.hud_tier), "${hud.powerTier}", InfernalGold)
                PauseStatItem(stringResource(R.string.hud_gems), "${hud.totalGems}", BloodGem)
                PauseStatItem(stringResource(R.string.shop_bank), "$gemBank", BloodGem)
                PauseStatItem(stringResource(R.string.hud_ward), "${hud.wardCharges}", MaterialTheme.colorScheme.secondary)
                PauseStatItem(stringResource(R.string.death_max_combo), "x${hud.bestCombo}", HomingViolet)
            }
        }

        // Combined Run + Permanent Shop Bonuses
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianElevated.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(3.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("pause_bonuses_card")
        ) {
            Text(
                text = stringResource(R.string.pause_bonuses_header),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = InfernalEmber
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PauseBonusChip(stringResource(R.string.pause_hp), "+${hud.maxHpBonus} PŻ", BloodGem)
                PauseBonusChip(stringResource(R.string.pause_dmg), "+${hud.damageBonusPct}%", InfernalEmber)
                PauseBonusChip(stringResource(R.string.pause_speed), "+${hud.speedBonusPct}%", InfernalGold)
                PauseBonusChip(stringResource(R.string.pause_firerate), "+${hud.fireRateBonusPct}%", InfernalEmber)
                PauseBonusChip(stringResource(R.string.pause_magnet), "+${hud.magnetBonusPct}%", HomingViolet)
            }
        }

        // Active Arena Event if running
        if (hud.arenaEventRemaining > 0.05f && hud.arenaEventTitle.isNotEmpty()) {
            val eventAccent = Color(
                hud.arenaEventR.coerceIn(0f, 1f),
                hud.arenaEventG.coerceIn(0f, 1f),
                hud.arenaEventB.coerceIn(0f, 1f),
                1f
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(eventAccent.copy(alpha = 0.12f), RoundedCornerShape(3.dp))
                    .border(1.dp, eventAccent.copy(alpha = 0.8f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("pause_active_event_card"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stringResource(R.string.hud_event_prefix)}: ${hud.arenaEventTitle}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = eventAccent
                    )
                    Text(
                        text = hud.arenaEventDesc,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = BoneIvory
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.1fs", hud.arenaEventRemaining),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = eventAccent
                )
            }
        }

        // Active Stacked Perks List
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.pause_perks_header),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = BoneIvory
            )
            if (hud.activePerks.isEmpty()) {
                Text(
                    text = stringResource(R.string.pause_no_perks),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = AshBone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AbyssBlack.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                        .border(1.dp, ObsidianBorder.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("pause_no_perks_text")
                )
            } else {
                hud.activePerks.forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianElevated.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
                            .border(1.dp, InfernalGold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("pause_perk_card_${entry.id.lowercase()}")
                    ) {
                        Text(
                            text = "x${entry.count}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = AbyssBlack,
                            modifier = Modifier
                                .background(InfernalGold, RoundedCornerShape(2.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = InfernalGold
                            )
                            Text(
                                text = entry.desc,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = BoneIvory.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PauseStatItem(label: String, value: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = AshBone
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}

@Composable
private fun PauseBonusChip(label: String, value: String, accent: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(accent.copy(alpha = 0.14f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = BoneIvory
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accent
        )
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = AshBone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = BoneIvory,
                maxLines = 1
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = InfernalEmber,
                activeTrackColor = InfernalEmber,
                inactiveTrackColor = ObsidianBorder
            )
        )
    }
}

@Composable
private fun ChoiceChipBox(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) InfernalEmber.copy(alpha = 0.24f) else ObsidianElevated,
        animationSpec = tween(150),
        label = "choice_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) InfernalEmber else ObsidianBorder,
        animationSpec = tween(150),
        label = "choice_chip_border"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(bgColor)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = if (selected) InfernalGold else BoneIvory,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
