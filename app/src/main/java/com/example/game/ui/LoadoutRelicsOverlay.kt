package com.example.game.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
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
import com.example.ui.theme.ObsidianSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoadoutRelicsOverlay(
    settings: GameSettings,
    onSelectClass: (HeroClass) -> Unit,
    onUnlockRelic: (RelicNode) -> Unit,
    onToggleEquipRelic: (RelicNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = KLASY, 1 = DRZEWKO RELIKTÓW

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.88f))
            .padding(horizontal = 14.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .background(ObsidianSurface.copy(alpha = 0.96f), RoundedCornerShape(4.dp))
                .border(1.5.dp, InfernalGold.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .padding(14.dp)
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
                            letterSpacing = 1.sp
                        ),
                        color = BoneIvory
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(AbyssBlack.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                            .border(1.dp, BloodGem.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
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

            Spacer(Modifier.height(8.dp))

            // Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LoadoutTabButton(
                    label = stringResource(R.string.loadout_tab_classes),
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    tag = "loadout_tab_classes",
                    modifier = Modifier.weight(1f)
                )
                LoadoutTabButton(
                    label = "${stringResource(R.string.loadout_tab_relics)} (${settings.equippedRelics.size}/3)",
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    tag = "loadout_tab_relics",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Scrollable body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeTab == 0) {
                    HeroClass.entries.forEach { hc ->
                        val selected = settings.selectedHeroClass == hc
                        val accent = Color(hc.accentHex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (selected) accent.copy(alpha = 0.14f) else AbyssBlack.copy(alpha = 0.65f),
                                    RoundedCornerShape(3.dp)
                                )
                                .border(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) accent else ObsidianBorder,
                                    RoundedCornerShape(3.dp)
                                )
                                .clickable { onSelectClass(hc) }
                                .padding(10.dp)
                                .testTag("hero_class_card_${hc.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(48.dp)
                                    .background(accent, RoundedCornerShape(1.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = hc.label,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (selected) accent else BoneIvory
                                    )
                                    Text(
                                        text = hc.startingWeapon.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 9.sp
                                        ),
                                        color = InfernalGold,
                                        modifier = Modifier
                                            .background(AbyssBlack.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                                            .border(1.dp, InfernalGold.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = hc.desc,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = AshBone,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = stringResource(R.string.loadout_active),
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.loadout_equipped_count, settings.equippedRelics.size),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = InfernalGold
                    )

                    val tiers = listOf(1, 2, 3)
                    tiers.forEach { tier ->
                        Text(
                            text = when (tier) {
                                1 -> "POZIOM I · PODSTAWA"
                                2 -> "POZIOM II · REZONANS"
                                else -> "POZIOM III · OTCHŁAŃ"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = AshBone.copy(alpha = 0.8f)
                        )
                        val nodes = RelicNode.entries.filter { it.tier == tier }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            maxItemsInEachRow = 2
                        ) {
                            nodes.forEach { node ->
                                val isUnlocked = node.name in settings.unlockedRelics
                                val isEquipped = node.name in settings.equippedRelics
                                val parentReady = node.isUnlockedOrReady(settings.unlockedRelics)
                                val canAfford = settings.gemBank >= node.costGems
                                val accent = Color(node.accentHex)

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .widthIn(min = 180.dp)
                                        .background(
                                            if (isEquipped) accent.copy(alpha = 0.14f) else AbyssBlack.copy(alpha = 0.7f),
                                            RoundedCornerShape(3.dp)
                                        )
                                        .border(
                                            if (isEquipped) 1.5.dp else 1.dp,
                                            if (isEquipped) accent else if (isUnlocked) InfernalGold.copy(alpha = 0.45f) else ObsidianBorder,
                                            RoundedCornerShape(3.dp)
                                        )
                                        .padding(9.dp)
                                        .testTag("relic_node_${node.name.lowercase()}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isEquipped -> Icons.Filled.CheckCircle
                                                isUnlocked -> Icons.Filled.AutoAwesome
                                                else -> Icons.Filled.Lock
                                            },
                                            contentDescription = node.title,
                                            tint = if (isEquipped || isUnlocked) accent else AshBone.copy(alpha = 0.6f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = node.title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (parentReady || isUnlocked) BoneIvory else AshBone.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = node.desc,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                        color = AshBone.copy(alpha = if (parentReady || isUnlocked) 0.92f else 0.5f),
                                        maxLines = 3
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    if (isUnlocked) {
                                        OutlinedButton(
                                            onClick = { onToggleEquipRelic(node) },
                                            shape = RoundedCornerShape(2.dp),
                                            border = BorderStroke(1.dp, if (isEquipped) accent else InfernalGold.copy(alpha = 0.6f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("relic_toggle_${node.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = if (isEquipped) stringResource(R.string.loadout_unequip) else stringResource(R.string.loadout_equip),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isEquipped) accent else BoneIvory
                                            )
                                        }
                                    } else {
                                        Button(
                                            onClick = { onUnlockRelic(node) },
                                            enabled = parentReady && canAfford,
                                            shape = RoundedCornerShape(2.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = InfernalEmber,
                                                disabledContainerColor = ObsidianBorder.copy(alpha = 0.5f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("relic_unlock_${node.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = if (!parentReady) stringResource(R.string.loadout_locked) else "${node.costGems} ◆",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (parentReady && canAfford) BoneIvory else AshBone
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (tier < 3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Text("↓", color = InfernalGold.copy(alpha = 0.55f), fontFamily = MonoFontFamily)
                                Text("↓", color = InfernalGold.copy(alpha = 0.55f), fontFamily = MonoFontFamily)
                            }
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
