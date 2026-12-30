package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.ArenaCurse
import com.example.game.data.Difficulty
import com.example.game.data.GameMode
import com.example.game.data.GameSettings
import com.example.game.data.computeTotalGemMultiplier
import com.example.game.data.dailyCursesForToday
import com.example.game.data.dailyLabelForToday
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

@Composable
fun ModeSelectOverlay(
    settings: GameSettings,
    onSelectMode: (GameMode) -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onToggleCurse: (ArenaCurse) -> Unit,
    onPlayNow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val effectiveCurses = if (settings.selectedMode == GameMode.DAILY) {
        dailyCursesForToday()
    } else {
        settings.activeCurses
    }
    val totalMult = computeTotalGemMultiplier(
        settings.selectedMode,
        settings.selectedDifficulty,
        effectiveCurses
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.88f))
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("mode_select_overlay")
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianSurface.copy(alpha = 0.97f))
                .border(1.dp, InfernalEmber.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("modes_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = BoneIvory
                        )
                    }
                    Text(
                        text = stringResource(R.string.modes_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = InfernalGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(BloodGem.copy(alpha = 0.16f), RoundedCornerShape(2.dp))
                        .border(1.dp, BloodGem.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Diamond,
                        contentDescription = null,
                        tint = BloodGem,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "x${String.format(Locale.US, "%.2f", totalMult)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = InfernalGold
                    )
                }
            }

            // Mode Selection
            Text(
                text = stringResource(R.string.modes_section_mode),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = AshBone
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GameMode.entries.forEach { mode ->
                    val selected = settings.selectedMode == mode
                    val label = if (mode == GameMode.DAILY) "${mode.label} (${dailyLabelForToday()})" else mode.label
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (selected) InfernalEmber.copy(alpha = 0.22f) else ObsidianElevated)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) InfernalEmber else ObsidianBorder,
                                shape = RoundedCornerShape(3.dp)
                            )
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("mode_option_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) InfernalGold else BoneIvory
                            )
                            Text(
                                text = mode.desc,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = AshBone
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "x${String.format(Locale.US, "%.2f", mode.gemMultiplier)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = BloodGem
                        )
                    }
                }
            }

            // Difficulty Selection
            Text(
                text = stringResource(R.string.modes_section_diff),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = AshBone
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Difficulty.entries.forEach { diff ->
                    val selected = settings.selectedDifficulty == diff
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (selected) InfernalGold.copy(alpha = 0.22f) else ObsidianElevated)
                            .border(
                                1.dp,
                                if (selected) InfernalGold else ObsidianBorder,
                                RoundedCornerShape(3.dp)
                            )
                            .clickable { onSelectDifficulty(diff) }
                            .padding(horizontal = 4.dp)
                            .testTag("diff_option_${diff.name.lowercase()}")
                    ) {
                        Text(
                            text = diff.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) InfernalGold else BoneIvory,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "x${String.format(Locale.US, "%.2f", diff.gemMult)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp
                            ),
                            color = BloodGem
                        )
                    }
                }
            }
            Text(
                text = settings.selectedDifficulty.desc,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = AshBone
            )

            // Arena Curses
            Text(
                text = stringResource(R.string.modes_section_curses),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = HomingViolet
            )
            if (settings.selectedMode == GameMode.DAILY) {
                Text(
                    text = stringResource(R.string.modes_daily_hint),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = InfernalGold
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ArenaCurse.entries.forEach { curse ->
                    val active = curse in effectiveCurses
                    val lockedDaily = settings.selectedMode == GameMode.DAILY
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) HomingViolet.copy(alpha = 0.20f) else ObsidianElevated)
                            .border(
                                1.dp,
                                if (active) HomingViolet else ObsidianBorder,
                                RoundedCornerShape(3.dp)
                            )
                            .clickable(enabled = !lockedDaily) { onToggleCurse(curse) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("curse_toggle_${curse.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = curse.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (active) HomingViolet else BoneIvory
                            )
                            Text(
                                text = curse.desc,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                color = AshBone
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "+${(curse.gemBonus * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (active) InfernalGold else AshBone
                        )
                    }
                }
            }

            // Launch Button
            Button(
                onClick = onPlayNow,
                shape = RoundedCornerShape(2.dp),
                colors = ButtonDefaults.buttonColors(containerColor = InfernalEmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("modes_play_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.action_play),
                    tint = AbyssBlack
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${stringResource(R.string.action_play)} · ${stringResource(R.string.modes_total_mult)} x${String.format(Locale.US, "%.2f", totalMult)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = AbyssBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
