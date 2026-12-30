package com.example.game.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.GameSettings
import com.example.game.data.HeroClass
import com.example.game.data.RelicNode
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
fun LoadoutRelicsOverlay(
    settings: GameSettings,
    onSelectClass: (HeroClass) -> Unit,
    onUnlockClassByGems: (HeroClass) -> Unit,
    onUnlockOrUpgradeRelic: (RelicNode) -> Unit,
    onToggleEquipRelic: (RelicNode) -> Unit,
    onResetRelicTree: () -> Unit,
    onApplyPreset: (Int) -> Unit,
    onSavePreset: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = GRAF RELIKTÓW, 1 = KLASY (6)
    var selectedNode by remember { mutableStateOf(RelicNode.HUNTER_EYE) }
    var showResetDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.90f))
            .safeDrawingPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .background(ObsidianSurface.copy(alpha = 0.97f), RoundedCornerShape(4.dp))
                .border(1.5.dp, InfernalGold.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .padding(12.dp)
                .testTag("loadout_overlay")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = stringResource(R.string.loadout_title),
                        tint = InfernalGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.loadout_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        ),
                        color = BoneIvory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(AbyssBlack.copy(alpha = 0.78f), RoundedCornerShape(2.dp))
                            .border(1.dp, BloodGem.copy(alpha = 0.75f), RoundedCornerShape(2.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Diamond,
                            contentDescription = "Klejnoty krwi",
                            tint = BloodGem,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${settings.gemBank}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = InfernalGold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("loadout_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.loadout_close),
                            tint = BoneIvory
                        )
                    }
                }
            }

            // Build Presets Strip (3 saved slots per mode)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                settings.buildPresets.forEach { preset ->
                    val isActive = preset.slotIndex == settings.activePresetIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .background(
                                if (isActive) InfernalGold.copy(alpha = 0.14f) else AbyssBlack.copy(alpha = 0.62f),
                                RoundedCornerShape(3.dp)
                            )
                            .border(
                                if (isActive) 1.5.dp else 1.dp,
                                if (isActive) InfernalGold else ObsidianBorder,
                                RoundedCornerShape(3.dp)
                            )
                            .clickable { onApplyPreset(preset.slotIndex) }
                            .padding(horizontal = 6.dp)
                            .testTag("build_preset_${preset.slotIndex}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = preset.label,
                            tint = if (isActive) InfernalGold else AshBone,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isActive) InfernalGold else BoneIvory,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${HeroClass.entries.firstOrNull { it.name == preset.heroClassName }?.shortLabel ?: "ŁOWCA"} · ${preset.equippedRelicIds.size}/3",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 8.sp
                                ),
                                color = AshBone,
                                maxLines = 1
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onSavePreset(settings.activePresetIndex) },
                    modifier = Modifier
                        .background(InfernalEmber.copy(alpha = 0.22f), RoundedCornerShape(3.dp))
                        .border(1.dp, InfernalEmber, RoundedCornerShape(3.dp))
                        .testTag("build_preset_save")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Save,
                        contentDescription = "Zapisz zestaw",
                        tint = InfernalGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LoadoutTabButton(
                    label = "${stringResource(R.string.loadout_tab_relics)} (${settings.equippedRelics.size}/3)",
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    tag = "loadout_tab_relics",
                    modifier = Modifier.weight(1f)
                )
                LoadoutTabButton(
                    label = "${stringResource(R.string.loadout_tab_classes)} (${settings.unlockedHeroClasses.size}/${HeroClass.entries.size})",
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    tag = "loadout_tab_classes",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            if (activeTab == 0) {
                RelicTreeGraphPanel(
                    settings = settings,
                    selectedNode = selectedNode,
                    onSelectNode = { selectedNode = it },
                    onUnlockOrUpgrade = onUnlockOrUpgradeRelic,
                    onToggleEquip = onToggleEquipRelic,
                    onRequestReset = { showResetDialog = true },
                    modifier = Modifier.weight(1f)
                )
            } else {
                HeroClassesGallery(
                    settings = settings,
                    onSelectClass = onSelectClass,
                    onUnlockClassByGems = onUnlockClassByGems,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showResetDialog) {
        val refund = RelicNode.totalRefundGems(settings.relicLevels)
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = ObsidianElevated,
            title = {
                Text(
                    text = "Resetować drzewko reliktów?",
                    color = BoneIvory,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "Wszystkie relikty wrócą do poziomu 0, a do banku trafi $refund klejnotów krwi (100% zwrotu). Odblokowane klasy pozostaną bez zmian.",
                    color = AshBone,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetRelicTree()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BloodGem),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("relic_reset_confirm")
                ) {
                    Text("RESETUJ (+$refund ◆)", color = BoneIvory, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("ANULUJ", color = AshBone)
                }
            }
        )
    }
}

@Composable
private fun HeroClassesGallery(
    settings: GameSettings,
    onSelectClass: (HeroClass) -> Unit,
    onUnlockClassByGems: (HeroClass) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HeroClass.entries.forEach { hc ->
            val unlocked = hc.isUnlockedByDefault ||
                hc.name in settings.unlockedHeroClasses ||
                hc.canUnlockViaAchievement(settings.unlockedAchievements)
            val selected = settings.selectedHeroClass == hc
            val accent = Color(hc.accentHex)
            val resNode = RelicNode.byId(hc.resonanceRelicId)
            val canAfford = settings.gemBank >= hc.unlockCostGems

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (selected) accent.copy(alpha = 0.14f) else AbyssBlack.copy(alpha = 0.68f),
                        RoundedCornerShape(3.dp)
                    )
                    .border(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) accent else if (unlocked) ObsidianBorder else ObsidianBorder.copy(alpha = 0.65f),
                        RoundedCornerShape(3.dp)
                    )
                    .clickable(enabled = unlocked) { onSelectClass(hc) }
                    .padding(10.dp)
                    .testTag("hero_class_card_${hc.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(50.dp)
                            .background(if (unlocked) accent else AshBone.copy(alpha = 0.4f), RoundedCornerShape(1.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = hc.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) accent else if (unlocked) BoneIvory else AshBone
                            )
                            Text(
                                text = hc.startingWeapon.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 8.8.sp
                                ),
                                color = InfernalGold,
                                modifier = Modifier
                                    .background(AbyssBlack.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                                    .border(1.dp, InfernalGold.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = hc.desc,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (unlocked) AshBone else AshBone.copy(alpha = 0.72f)
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Rezonans",
                                tint = InfernalGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Rezonans (${resNode?.title ?: ""}): ${hc.resonanceTitle} — ${hc.resonanceDesc}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = InfernalGold.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Aktywna klasa",
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    } else if (!unlocked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Klasa zablokowana",
                            tint = AshBone,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (!unlocked) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hc.unlockAchievementLabel != null) {
                            Text(
                                text = "lub osiągnij: ${hc.unlockAchievementLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = AshBone,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = { onUnlockClassByGems(hc) },
                            enabled = canAfford,
                            shape = RoundedCornerShape(2.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = InfernalEmber,
                                disabledContainerColor = ObsidianBorder.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_unlock_${hc.name.lowercase()}")
                        ) {
                            Text(
                                text = "ODBLOKUJ · ${hc.unlockCostGems} ◆",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (canAfford) BoneIvory else AshBone
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadoutTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) InfernalGold else ObsidianBorder
        ),
        modifier = modifier
            .height(48.dp)
            .background(
                if (selected) InfernalGold.copy(alpha = 0.16f) else AbyssBlack.copy(alpha = 0.55f),
                RoundedCornerShape(2.dp)
            )
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = if (selected) InfernalGold else BoneIvory,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
