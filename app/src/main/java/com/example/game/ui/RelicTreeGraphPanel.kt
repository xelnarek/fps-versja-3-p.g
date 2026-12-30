package com.example.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.data.GameSettings
import com.example.game.data.HeroClass
import com.example.game.data.RelicBranch
import com.example.game.data.RelicNode
import com.example.game.data.romanLevel
import com.example.ui.theme.AbyssBlack
import com.example.ui.theme.AshBone
import com.example.ui.theme.BoneIvory
import com.example.ui.theme.InfernalEmber
import com.example.ui.theme.InfernalGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import kotlin.math.roundToInt

@Composable
fun RelicTreeGraphPanel(
    settings: GameSettings,
    selectedNode: RelicNode,
    onSelectNode: (RelicNode) -> Unit,
    onUnlockOrUpgrade: (RelicNode) -> Unit,
    onToggleEquip: (RelicNode) -> Unit,
    onRequestReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val refundTotal = RelicNode.totalRefundGems(settings.relicLevels)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 560.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RelicGraphCanvasArea(
                    settings = settings,
                    selectedNode = selectedNode,
                    onSelectNode = onSelectNode,
                    modifier = Modifier
                        .weight(0.60f)
                        .fillMaxHeight()
                )
                RelicNodeDetailPanel(
                    settings = settings,
                    node = selectedNode,
                    refundTotal = refundTotal,
                    onUnlockOrUpgrade = { onUnlockOrUpgrade(selectedNode) },
                    onToggleEquip = { onToggleEquip(selectedNode) },
                    onRequestReset = onRequestReset,
                    modifier = Modifier
                        .weight(0.40f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RelicGraphCanvasArea(
                    settings = settings,
                    selectedNode = selectedNode,
                    onSelectNode = onSelectNode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.56f)
                )
                RelicNodeDetailPanel(
                    settings = settings,
                    node = selectedNode,
                    refundTotal = refundTotal,
                    onUnlockOrUpgrade = { onUnlockOrUpgrade(selectedNode) },
                    onToggleEquip = { onToggleEquip(selectedNode) },
                    onRequestReset = onRequestReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.44f)
                )
            }
        }
    }
}

@Composable
private fun RelicGraphCanvasArea(
    settings: GameSettings,
    selectedNode: RelicNode,
    onSelectNode: (RelicNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Column(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    listOf(AbyssBlack.copy(alpha = 0.86f), ObsidianElevated.copy(alpha = 0.55f))
                ),
                RoundedCornerShape(4.dp)
            )
            .border(1.dp, ObsidianBorder, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        // Branch column headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf(RelicBranch.FURIA, RelicBranch.BASTION, RelicBranch.OTCHLAN).forEach { br ->
                Text(
                    text = br.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = Color(br.accentHex),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("relic_graph_canvas")
        ) {
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            val nodeSizeDp = if (maxHeight < 250.dp) 48.dp else 52.dp
            val nodeSizePx = with(density) { nodeSizeDp.toPx() }
            val padX = nodeSizePx * 0.62f
            val padY = nodeSizePx * 0.56f

            fun nodeCenter(n: RelicNode): Offset {
                val xFrac = when (n.col) {
                    0 -> 0.0f
                    1 -> 0.5f
                    else -> 1.0f
                }
                val yFrac = n.tier / 4f
                val cx = padX + xFrac * (wPx - padX * 2f).coerceAtLeast(1f)
                val cy = padY + yFrac * (hPx - padY * 2f).coerceAtLeast(1f)
                return Offset(cx, cy)
            }

            // Connecting dependency edges
            Canvas(modifier = Modifier.fillMaxSize()) {
                for (n in RelicNode.entries) {
                    val childLv = settings.relicLevels[n.name] ?: 0
                    val childEquipped = n.name in settings.equippedRelics
                    val childCenter = nodeCenter(n)
                    for (parentId in n.parentIds) {
                        val parent = RelicNode.byId(parentId) ?: continue
                        val parentLv = settings.relicLevels[parentId] ?: 0
                        val pCenter = nodeCenter(parent)
                        val isResEdge = (childEquipped && n.name == settings.selectedHeroClass.resonanceRelicId) ||
                            (parent.name in settings.equippedRelics && parent.name == settings.selectedHeroClass.resonanceRelicId)
                        val edgeColor = when {
                            isResEdge -> InfernalGold
                            childLv > 0 -> Color(n.branch.accentHex).copy(alpha = 0.90f)
                            parentLv > 0 && n.isReadyToUnlock(settings.relicLevels) -> Color(n.branch.accentHex).copy(alpha = 0.45f)
                            else -> ObsidianBorder.copy(alpha = 0.85f)
                        }
                        val strokeW = with(density) { (if (isResEdge || childLv > 0) 3.dp else 1.8.dp).toPx() }
                        drawLine(
                            color = edgeColor,
                            start = pCenter,
                            end = childCenter,
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Interactive 48dp+ node buttons
            for (n in RelicNode.entries) {
                val c = nodeCenter(n)
                val lv = settings.relicLevels[n.name] ?: 0
                val isUnlocked = lv > 0
                val isEquipped = n.name in settings.equippedRelics
                val isReady = n.isReadyToUnlock(settings.relicLevels)
                val isSelected = n == selectedNode
                val isResonant = n.name == settings.selectedHeroClass.resonanceRelicId
                val branchColor = Color(n.branch.accentHex)

                val borderColor by animateColorAsState(
                    targetValue = when {
                        isSelected -> BoneIvory
                        isResonant && isEquipped -> InfernalGold
                        isEquipped -> branchColor
                        isUnlocked -> branchColor.copy(alpha = 0.65f)
                        isReady -> branchColor.copy(alpha = 0.35f)
                        else -> ObsidianBorder
                    },
                    animationSpec = tween(180),
                    label = "node_border_${n.name}"
                )

                val fillColor = when {
                    isEquipped -> branchColor.copy(alpha = 0.24f)
                    isUnlocked -> branchColor.copy(alpha = 0.12f)
                    isSelected -> ObsidianElevated
                    else -> AbyssBlack.copy(alpha = 0.88f)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (c.x - nodeSizePx * 0.5f).roundToInt(),
                                (c.y - nodeSizePx * 0.5f).roundToInt()
                            )
                        }
                        .size(nodeSizeDp)
                        .background(fillColor, RoundedCornerShape(if (n.branch == RelicBranch.APEX) 10.dp else 6.dp))
                        .border(
                            width = if (isSelected || (isResonant && isEquipped)) 2.dp else 1.2.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(if (n.branch == RelicBranch.APEX) 10.dp else 6.dp)
                        )
                        .clickable { onSelectNode(n) }
                        .testTag("relic_node_${n.name.lowercase()}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!isUnlocked && !isReady) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = n.title,
                                    tint = AshBone.copy(alpha = 0.55f),
                                    modifier = Modifier.size(11.dp)
                                )
                            } else if (isResonant) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Rezonans",
                                    tint = InfernalGold,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            Text(
                                text = n.shortCode,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isUnlocked || isReady) BoneIvory else AshBone.copy(alpha = 0.55f),
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        // 3 compact level pips
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (pip in 1..n.maxLevel) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .background(
                                            when {
                                                pip <= lv && isEquipped -> InfernalGold
                                                pip <= lv -> branchColor
                                                else -> ObsidianBorder.copy(alpha = 0.7f)
                                            },
                                            CircleShape
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelicNodeDetailPanel(
    settings: GameSettings,
    node: RelicNode,
    refundTotal: Int,
    onUnlockOrUpgrade: () -> Unit,
    onToggleEquip: () -> Unit,
    onRequestReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val curLv = settings.relicLevels[node.name] ?: 0
    val isUnlocked = curLv > 0
    val isEquipped = node.name in settings.equippedRelics
    val isReady = node.isReadyToUnlock(settings.relicLevels)
    val nextCost = node.costForNextLevel(curLv)
    val canAfford = nextCost != null && settings.gemBank >= nextCost
    val branchColor = Color(node.branch.accentHex)
    val matchingClass = HeroClass.entries.firstOrNull { it.resonanceRelicId == node.name }
    val isResonantWithActive = matchingClass == settings.selectedHeroClass

    Column(
        modifier = modifier
            .background(ObsidianElevated.copy(alpha = 0.88f), RoundedCornerShape(4.dp))
            .border(1.dp, if (isResonantWithActive && isEquipped) InfernalGold else ObsidianBorder, RoundedCornerShape(4.dp))
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Node Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${node.branch.label} · POZ. $curLv/${node.maxLevel}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = branchColor
                )
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = BoneIvory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isEquipped) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Aktywny relikt",
                    tint = if (isResonantWithActive) InfernalGold else branchColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Current & next level description
        Text(
            text = if (curLv == 0) {
                "Poz. I: ${node.descForLevel(1)}"
            } else {
                "Aktywnie (${romanLevel(curLv)}): ${node.descForLevel(curLv)}"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = BoneIvory
        )
        if (curLv in 1 until node.maxLevel) {
            Text(
                text = "Następny (${romanLevel(curLv + 1)}): ${node.descForLevel(curLv + 1)}",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = InfernalGold.copy(alpha = 0.92f)
            )
        }

        // Parent unlock requirement hint
        if (!isUnlocked && !isReady) {
            val reqText = if (node.requiresAnyParentMaxed) {
                "Wymaga dowolnego węzła Poz. III (Furia / Bastion / Otchłań)."
            } else {
                val names = node.parentIds.mapNotNull { RelicNode.byId(it)?.title }.joinToString(", ")
                "Odblokuj najpierw: $names"
            }
            Text(
                text = reqText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = AshBone
            )
        }

        // Class × Relic Resonance synergy card
        if (matchingClass != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isResonantWithActive) InfernalGold.copy(alpha = 0.14f) else AbyssBlack.copy(alpha = 0.5f),
                        RoundedCornerShape(3.dp)
                    )
                    .border(
                        1.dp,
                        if (isResonantWithActive) InfernalGold else ObsidianBorder,
                        RoundedCornerShape(3.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Rezonans",
                    tint = InfernalGold,
                    modifier = Modifier.size(14.dp)
                )
                Column {
                    Text(
                        text = "REZONANS · ${matchingClass.shortLabel}: ${matchingClass.resonanceTitle}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 8.8.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = InfernalGold
                    )
                    Text(
                        text = matchingClass.resonanceDesc,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.8.sp),
                        color = if (isResonantWithActive) BoneIvory else AshBone
                    )
                }
            }
        }

        // Action buttons (all >= 48dp height)
        if (nextCost != null) {
            Button(
                onClick = onUnlockOrUpgrade,
                enabled = (isUnlocked || isReady) && canAfford,
                shape = RoundedCornerShape(2.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = InfernalEmber,
                    disabledContainerColor = ObsidianBorder.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("relic_upgrade_button")
            ) {
                Text(
                    text = when {
                        !isUnlocked && !isReady -> "ZABLOKOWANY"
                        !isUnlocked -> "ODBLOKUJ · $nextCost ◆"
                        else -> "ULEPSZ (${romanLevel(curLv)}→${romanLevel(curLv + 1)}) · $nextCost ◆"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if ((isUnlocked || isReady) && canAfford) BoneIvory else AshBone
                )
            }
        }

        if (isUnlocked) {
            val fullSlots = !isEquipped && settings.equippedRelics.size >= 3
            OutlinedButton(
                onClick = onToggleEquip,
                enabled = isEquipped || settings.equippedRelics.size < 3,
                shape = RoundedCornerShape(2.dp),
                border = BorderStroke(1.dp, if (isEquipped) branchColor else InfernalGold.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("relic_equip_toggle_button")
            ) {
                Text(
                    text = when {
                        isEquipped -> "ZDEJMIJ (${settings.equippedRelics.size}/3)"
                        fullSlots -> "LIMITY SLOTÓW (3/3)"
                        else -> "AKTYWUJ (${settings.equippedRelics.size}/3)"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isEquipped) branchColor else BoneIvory
                )
            }
        }

        if (refundTotal > 0) {
            OutlinedButton(
                onClick = onRequestReset,
                shape = RoundedCornerShape(2.dp),
                border = BorderStroke(1.dp, AshBone.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("relic_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Resetuj drzewko",
                    tint = InfernalGold,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "RESETUJ (+$refundTotal ◆)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = InfernalGold
                )
            }
        }
    }
}
