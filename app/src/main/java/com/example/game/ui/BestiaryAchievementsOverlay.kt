package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.game.data.AchievementCatalog
import com.example.game.data.BestiaryCatalog
import com.example.game.data.GameSettings
import com.example.ui.theme.AbyssBlack
import com.example.ui.theme.AshBone
import com.example.ui.theme.BloodGem
import com.example.ui.theme.BoneIvory
import com.example.ui.theme.InfernalEmber
import com.example.ui.theme.InfernalGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface

@Composable
fun BestiaryAchievementsOverlay(
    settings: GameSettings,
    onEquipTitle: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    var tab by remember { mutableIntStateOf(0) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.88f))
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("codex_overlay")
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianSurface.copy(alpha = 0.97f))
                .border(1.dp, InfernalEmber.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("codex_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = BoneIvory
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (tab == 0) stringResource(R.string.codex_tab_bestiary) else stringResource(R.string.codex_tab_achievements),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = InfernalGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${settings.unlockedAchievements.size}/${AchievementCatalog.ALL.size}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = BloodGem
                )
            }

            // Tab Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CodexTabButton(
                    label = stringResource(R.string.codex_tab_bestiary),
                    icon = Icons.Filled.MenuBook,
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("codex_tab_bestiary")
                )
                CodexTabButton(
                    label = stringResource(R.string.codex_tab_achievements),
                    icon = Icons.Filled.EmojiEvents,
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("codex_tab_achievements")
                )
            }

            if (tab == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(BestiaryCatalog.ENTRIES, key = { it.id }) { entry ->
                        val kills = settings.bestiaryKills[entry.id] ?: 0
                        val accent = Color(entry.accentHex)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(3.dp))
                                .background(ObsidianElevated.copy(alpha = 0.92f))
                                .border(1.dp, accent.copy(alpha = if (kills > 0) 0.65f else 0.25f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("bestiary_card_${entry.id.lowercase()}"),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = entry.category,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AbyssBlack,
                                        modifier = Modifier
                                            .background(accent, RoundedCornerShape(2.dp))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = BoneIvory,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${stringResource(R.string.codex_kills)} $kills",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (kills > 0) InfernalGold else AshBone
                                )
                            }
                            Text(
                                text = "${stringResource(R.string.codex_weak_point)} ${entry.weakPoint}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = accent
                            )
                            Text(
                                text = "${stringResource(R.string.codex_element)} ${entry.elementalTip}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = BoneIvory.copy(alpha = 0.9f)
                            )
                            Text(
                                text = entry.tacticTip,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                color = AshBone
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (settings.equippedTitle.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(InfernalGold.copy(alpha = 0.12f), RoundedCornerShape(3.dp))
                                .border(1.dp, InfernalGold.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "TYTUŁ: «${settings.equippedTitle}»",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = InfernalGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onEquipTitle("") },
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(1.dp, AshBone.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("clear_title_button")
                            ) {
                                Text(stringResource(R.string.codex_clear_title), color = AshBone, fontSize = 10.sp)
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(AchievementCatalog.ALL, key = { it.id }) { ach ->
                            val unlocked = ach.id in settings.unlockedAchievements
                            val isEquipped = settings.equippedTitle == ach.titleReward
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (unlocked) ObsidianElevated else AbyssBlack.copy(alpha = 0.65f)
                                    )
                                    .border(
                                        1.dp,
                                        if (unlocked) InfernalGold.copy(alpha = 0.72f) else ObsidianBorder.copy(alpha = 0.55f),
                                        RoundedCornerShape(3.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .testTag("achievement_card_${ach.id.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (unlocked) Icons.Filled.CheckCircle else Icons.Filled.EmojiEvents,
                                    contentDescription = ach.title,
                                    tint = if (unlocked) InfernalGold else AshBone.copy(alpha = 0.45f),
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = ach.title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (unlocked) BoneIvory else AshBone
                                    )
                                    Text(
                                        text = ach.desc,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = AshBone.copy(alpha = if (unlocked) 0.9f else 0.65f)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.Diamond,
                                                contentDescription = null,
                                                tint = BloodGem,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = "+${ach.gemReward}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = BloodGem
                                            )
                                        }
                                        Text(
                                            text = "«${ach.titleReward}»",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                            color = InfernalGold.copy(alpha = if (unlocked) 1f else 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (unlocked) {
                                    Button(
                                        onClick = { onEquipTitle(ach.titleReward) },
                                        enabled = !isEquipped,
                                        shape = RoundedCornerShape(2.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isEquipped) ObsidianBorder else InfernalGold,
                                            disabledContainerColor = ObsidianBorder.copy(alpha = 0.6f)
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("equip_title_${ach.id.lowercase()}")
                                    ) {
                                        Text(
                                            text = stringResource(if (isEquipped) R.string.codex_equipped_title else R.string.codex_equip_title),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                            color = if (isEquipped) InfernalGold else AbyssBlack,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (selected) InfernalEmber.copy(alpha = 0.24f) else ObsidianElevated)
            .border(1.dp, if (selected) InfernalEmber else ObsidianBorder, RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) InfernalGold else AshBone,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (selected) InfernalGold else BoneIvory,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
