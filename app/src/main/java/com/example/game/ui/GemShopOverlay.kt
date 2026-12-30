package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.MetaUpgrade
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GemShopOverlay(
    gemBank: Int,
    metaUpgrades: Map<MetaUpgrade, Int>,
    onPurchaseUpgrade: (MetaUpgrade) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val hpLvl = metaUpgrades[MetaUpgrade.BLOOD_VITALITY] ?: 0
    val dmgLvl = metaUpgrades[MetaUpgrade.DAGGER_FORGE] ?: 0
    val spdLvl = metaUpgrades[MetaUpgrade.HASTE_RUNES] ?: 0

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.90f))
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianSurface.copy(alpha = 0.97f))
                .border(1.dp, BloodGem.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("shop_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = BoneIvory,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.shop_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = MonoFontFamily,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = BoneIvory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .background(BloodGem.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
                        .border(1.dp, BloodGem.copy(alpha = 0.8f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("shop_bank_balance")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Diamond,
                        contentDescription = stringResource(R.string.shop_bank),
                        tint = BloodGem,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "$gemBank",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = InfernalGold
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Active permanent bonuses summary strip
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AbyssBlack.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                    .border(1.dp, ObsidianBorder.copy(alpha = 0.85f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("shop_summary_strip")
            ) {
                Text(
                    text = stringResource(R.string.shop_summary_header),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 9.5.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = AshBone
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ShopSummaryBadge(
                        icon = Icons.Filled.Favorite,
                        label = stringResource(R.string.shop_stat_hp),
                        value = "${100 + hpLvl * 25} PŻ (+${hpLvl * 25})",
                        accent = BloodGem
                    )
                    ShopSummaryBadge(
                        icon = Icons.Filled.Bolt,
                        label = stringResource(R.string.shop_stat_dmg),
                        value = "+${dmgLvl * 10}%",
                        accent = InfernalEmber
                    )
                    ShopSummaryBadge(
                        icon = Icons.Filled.DirectionsRun,
                        label = stringResource(R.string.shop_stat_spd),
                        value = "+${spdLvl * 7}%",
                        accent = InfernalGold
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                MetaUpgrade.entries.forEach { upgrade ->
                    val currentLvl = (metaUpgrades[upgrade] ?: 0).coerceIn(0, upgrade.maxLevel)
                    val nextCost = upgrade.costForNextLevel(currentLvl)
                    val isMaxed = nextCost == null
                    val canAfford = nextCost != null && gemBank >= nextCost
                    val (icon, accent) = upgradeVisuals(upgrade)
                    val currentBonusStr = upgrade.formatTotalBonus(currentLvl)
                    val nextBonusStr = if (isMaxed) null else upgrade.formatTotalBonus(currentLvl + 1)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianElevated.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                            .border(
                                width = 1.dp,
                                color = when {
                                    isMaxed -> InfernalGold.copy(alpha = 0.7f)
                                    canAfford -> accent.copy(alpha = 0.8f)
                                    else -> ObsidianBorder
                                },
                                shape = RoundedCornerShape(3.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("shop_card_${upgrade.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .background(accent.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
                                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = upgrade.title,
                                tint = if (isMaxed) InfernalGold else accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = upgrade.title,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isMaxed) InfernalGold else BoneIvory,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${stringResource(R.string.shop_level)} $currentLvl/${upgrade.maxLevel}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accent
                                )
                            }
                            Text(
                                text = if (nextBonusStr != null) {
                                    "${upgrade.bonusPerLevelLabel}  ·  $currentBonusStr → $nextBonusStr"
                                } else {
                                    "${upgrade.bonusPerLevelLabel}  ·  $currentBonusStr"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = InfernalGold.copy(alpha = 0.94f)
                            )
                            Text(
                                text = upgrade.desc,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = AshBone
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                for (i in 0 until upgrade.maxLevel) {
                                    val filled = i < currentLvl
                                    Box(
                                        modifier = Modifier
                                            .width(16.dp)
                                            .height(5.dp)
                                            .background(
                                                color = if (filled) accent else ObsidianBorder,
                                                shape = RoundedCornerShape(1.dp)
                                            )
                                    )
                                }
                            }
                        }

                        if (isMaxed) {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(2.dp),
                                border = BorderStroke(1.dp, InfernalGold.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .widthIn(min = 100.dp)
                                    .testTag("shop_buy_${upgrade.name.lowercase()}")
                            ) {
                                Text(
                                    text = stringResource(R.string.shop_max),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = InfernalGold
                                )
                            }
                        } else {
                            Button(
                                onClick = { onPurchaseUpgrade(upgrade) },
                                enabled = canAfford,
                                shape = RoundedCornerShape(2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    disabledContainerColor = ObsidianBorder.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .widthIn(min = 100.dp)
                                    .testTag("shop_buy_${upgrade.name.lowercase()}")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = stringResource(if (canAfford) R.string.shop_buy else R.string.shop_need_gems),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (canAfford) AbyssBlack else AshBone
                                    )
                                    Text(
                                        text = "$nextCost",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (canAfford) AbyssBlack else BloodGem.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.shop_earn_hint),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = AshBone.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun ShopSummaryBadge(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .background(accent.copy(alpha = 0.12f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = BoneIvory
        )
    }
}

private fun upgradeVisuals(upgrade: MetaUpgrade): Pair<ImageVector, Color> = when (upgrade) {
    MetaUpgrade.BLOOD_VITALITY -> Icons.Filled.Favorite to BloodGem
    MetaUpgrade.DAGGER_FORGE -> Icons.Filled.Bolt to InfernalEmber
    MetaUpgrade.HASTE_RUNES -> Icons.Filled.DirectionsRun to InfernalGold
    MetaUpgrade.BLOOD_SIPHON -> Icons.Filled.AutoAwesome to HomingViolet
    MetaUpgrade.SOUL_WARD -> Icons.Filled.Shield to Color(0xFF42D6B8)
    MetaUpgrade.ARCANE_START -> Icons.Filled.Whatshot to InfernalGold
    MetaUpgrade.NECRO_BLAST -> Icons.Filled.LocalFireDepartment to Color(0xFFFF6A2B)
    MetaUpgrade.BLOOD_TIDE -> Icons.Filled.WaterDrop to Color(0xFF33E2FF)
    MetaUpgrade.EXECUTION_CATALYST -> Icons.Filled.Star to Color(0xFFFFD64A)
}
