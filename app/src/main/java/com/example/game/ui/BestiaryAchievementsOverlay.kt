package com.example.game.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.game.data.AchievementCatalog
import com.example.game.data.ArsenalCatalog
import com.example.game.data.ArsenalEntry
import com.example.game.data.BestiaryCatalog
import com.example.game.data.BestiaryEntry
import com.example.game.data.GameSettings
import com.example.game.engine.BossArchetype
import com.example.game.engine.WeaponMode
import com.example.game.render.CodexPreviewMode
import com.example.game.render.CodexPreviewRenderer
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
    onPreviewBestiaryAudio: (String) -> Unit,
    onPreviewWeaponAudio: (WeaponMode, Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    var tab by remember { mutableIntStateOf(0) } // 0 = Bestiary 3D, 1 = Arsenal 3D, 2 = Achievements
    var selectedBestiaryId by remember { mutableStateOf(BestiaryCatalog.ENTRIES.first().id) }
    var bossArchIndex by remember { mutableIntStateOf(0) }
    var selectedWeapon by remember { mutableStateOf(WeaponMode.DAGGERS) }
    var arsenalEvolved by remember { mutableStateOf(false) }

    val selectedBestiary = remember(selectedBestiaryId) {
        BestiaryCatalog.ENTRIES.firstOrNull { it.id == selectedBestiaryId } ?: BestiaryCatalog.ENTRIES.first()
    }
    val bestiaryKills = settings.bestiaryKills[selectedBestiary.id] ?: 0
    val bestiaryDiscovered = bestiaryKills > 0
    val discoveredCount = remember(settings.bestiaryKills) {
        BestiaryCatalog.ENTRIES.count { (settings.bestiaryKills[it.id] ?: 0) > 0 }
    }
    val selectedArsenal = remember(selectedWeapon) { ArsenalCatalog.forWeapon(selectedWeapon) }

    val targetAccent = when (tab) {
        0 -> if (selectedBestiary.id == "ARENA_BOSS" && bestiaryDiscovered) {
            val arch = BossArchetype.entries[bossArchIndex.coerceIn(0, BossArchetype.entries.lastIndex)]
            Color(arch.r, arch.g, arch.b)
        } else {
            Color(selectedBestiary.accentHex)
        }
        1 -> Color(if (arsenalEvolved) selectedArsenal.evoAccentHex else selectedArsenal.accentHex)
        else -> InfernalGold
    }
    val accent by animateColorAsState(targetAccent, tween(180), label = "codex_accent")

    val renderer = remember { CodexPreviewRenderer() }
    LaunchedEffect(tab, selectedBestiary, bestiaryDiscovered, bossArchIndex, selectedArsenal, arsenalEvolved, accent) {
        renderer.mode = if (tab == 1) CodexPreviewMode.ARSENAL else CodexPreviewMode.BESTIARY
        renderer.bestiaryId = selectedBestiary.id
        renderer.discovered = bestiaryDiscovered
        renderer.bossArchetypeIndex = bossArchIndex
        renderer.weaponMode = selectedArsenal.weapon
        renderer.evolved = arsenalEvolved
        renderer.accentR = targetAccent.red
        renderer.accentG = targetAccent.green
        renderer.accentB = targetAccent.blue
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(AbyssBlack.copy(alpha = 0.90f))
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("codex_overlay")
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianSurface.copy(alpha = 0.97f))
                .border(1.dp, accent.copy(alpha = 0.62f), RoundedCornerShape(4.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        text = stringResource(
                            when (tab) {
                                0 -> R.string.codex_tab_bestiary
                                1 -> R.string.codex_tab_arsenal
                                else -> R.string.codex_tab_achievements
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = InfernalGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = when (tab) {
                        0 -> "ODKRYTO: $discoveredCount/${BestiaryCatalog.ENTRIES.size}"
                        1 -> "ARSENAŁ: ${ArsenalCatalog.ENTRIES.size}"
                        else -> "${settings.unlockedAchievements.size}/${AchievementCatalog.ALL.size}"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accent
                )
            }

            // 3-Tab Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CodexTabButton(
                    label = stringResource(R.string.codex_tab_bestiary),
                    icon = Icons.Filled.MenuBook,
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    modifier = Modifier.weight(1f).testTag("codex_tab_bestiary")
                )
                CodexTabButton(
                    label = stringResource(R.string.codex_tab_arsenal),
                    icon = Icons.Filled.AutoFixHigh,
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    modifier = Modifier.weight(1f).testTag("codex_tab_arsenal")
                )
                CodexTabButton(
                    label = stringResource(R.string.codex_tab_achievements),
                    icon = Icons.Filled.EmojiEvents,
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    modifier = Modifier.weight(1f).testTag("codex_tab_achievements")
                )
            }

            if (tab == 2) {
                AchievementsTabBody(
                    settings = settings,
                    onEquipTitle = onEquipTitle,
                    modifier = Modifier.weight(1f)
                )
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isWide = maxWidth >= 620.dp
                    val onListenClick: () -> Unit = {
                        renderer.triggerInspectPulse()
                        if (tab == 0) {
                            onPreviewBestiaryAudio(selectedBestiary.id)
                        } else {
                            onPreviewWeaponAudio(selectedArsenal.weapon, arsenalEvolved)
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1.05f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Codex3DViewport(
                                    renderer = renderer,
                                    accent = accent,
                                    badge = if (tab == 0) {
                                        if (bestiaryDiscovered) selectedBestiary.threatLabel else stringResource(R.string.codex_undiscovered_badge)
                                    } else {
                                        selectedArsenal.roleLabel
                                    },
                                    rightBadge = if (tab == 0) {
                                        "${stringResource(R.string.codex_kills)} $bestiaryKills"
                                    } else {
                                        if (arsenalEvolved) stringResource(R.string.codex_evolved_form) else stringResource(R.string.codex_base_form)
                                    },
                                    showBossArchetypes = tab == 0 && selectedBestiary.id == "ARENA_BOSS" && bestiaryDiscovered,
                                    bossArchIndex = bossArchIndex,
                                    onSelectBossArch = { bossArchIndex = it },
                                    onListen = onListenClick,
                                    onResetCamera = { renderer.resetCamera() },
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                                CodexEntrySelectorStrip(
                                    isArsenal = tab == 1,
                                    settings = settings,
                                    selectedBestiaryId = selectedBestiary.id,
                                    selectedWeapon = selectedWeapon,
                                    evolved = arsenalEvolved,
                                    onSelectBestiary = { selectedBestiaryId = it },
                                    onSelectWeapon = { selectedWeapon = it }
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.95f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (tab == 0) {
                                    BestiaryDetailCard(selectedBestiary, bestiaryKills, accent)
                                } else {
                                    ArsenalDetailCard(selectedArsenal, arsenalEvolved, accent) { arsenalEvolved = it }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Codex3DViewport(
                                renderer = renderer,
                                accent = accent,
                                badge = if (tab == 0) {
                                    if (bestiaryDiscovered) selectedBestiary.threatLabel else stringResource(R.string.codex_undiscovered_badge)
                                } else {
                                    selectedArsenal.roleLabel
                                },
                                rightBadge = if (tab == 0) {
                                    "${stringResource(R.string.codex_kills)} $bestiaryKills"
                                } else {
                                    if (arsenalEvolved) stringResource(R.string.codex_evolved_form) else stringResource(R.string.codex_base_form)
                                },
                                showBossArchetypes = tab == 0 && selectedBestiary.id == "ARENA_BOSS" && bestiaryDiscovered,
                                bossArchIndex = bossArchIndex,
                                onSelectBossArch = { bossArchIndex = it },
                                onListen = onListenClick,
                                onResetCamera = { renderer.resetCamera() },
                                modifier = Modifier.fillMaxWidth().height(206.dp)
                            )
                            CodexEntrySelectorStrip(
                                isArsenal = tab == 1,
                                settings = settings,
                                selectedBestiaryId = selectedBestiary.id,
                                selectedWeapon = selectedWeapon,
                                evolved = arsenalEvolved,
                                onSelectBestiary = { selectedBestiaryId = it },
                                onSelectWeapon = { selectedWeapon = it }
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (tab == 0) {
                                    BestiaryDetailCard(selectedBestiary, bestiaryKills, accent)
                                } else {
                                    ArsenalDetailCard(selectedArsenal, arsenalEvolved, accent) { arsenalEvolved = it }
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
private fun Codex3DViewport(
    renderer: CodexPreviewRenderer,
    accent: Color,
    badge: String,
    rightBadge: String,
    showBossArchetypes: Boolean,
    bossArchIndex: Int,
    onSelectBossArch: (Int) -> Unit,
    onListen: () -> Unit,
    onResetCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var surfaceRef by remember { mutableStateOf<CodexPreviewGlSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, surfaceRef) {
        val glView = surfaceRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            glView?.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView?.queueEvent { renderer.release() }
            glView?.onPause()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(AbyssBlack)
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .testTag("codex_3d_viewport")
    ) {
        AndroidView(
            factory = { ctx ->
                CodexPreviewGlSurfaceView(ctx, renderer).also { surfaceRef = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = AbyssBlack,
                modifier = Modifier
                    .background(accent.copy(alpha = 0.92f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = rightBadge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = InfernalGold,
                modifier = Modifier
                    .background(AbyssBlack.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Boss archetype selector when inspecting Arena Bosses
        if (showBossArchetypes) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BossArchetype.entries.forEachIndexed { idx, arch ->
                    val sel = idx == bossArchIndex
                    val archColor = Color(arch.r, arch.g, arch.b)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (sel) archColor.copy(alpha = 0.30f) else AbyssBlack.copy(alpha = 0.75f))
                            .border(1.dp, if (sel) archColor else ObsidianBorder, RoundedCornerShape(3.dp))
                            .clickable { onSelectBossArch(idx) }
                            .padding(horizontal = 8.dp)
                            .testTag("boss_arch_${idx}")
                    ) {
                        Text(
                            text = arch.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                            color = if (sel) BoneIvory else AshBone
                        )
                    }
                }
            }
        }

        // Bottom Audio Preview, Reset Camera & Orbit Hint
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onListen,
                    shape = RoundedCornerShape(3.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.88f)),
                    modifier = Modifier.height(48.dp).testTag("codex_listen_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.codex_listen),
                        tint = AbyssBlack,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.codex_listen),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = AbyssBlack
                    )
                }
                IconButton(
                    onClick = onResetCamera,
                    modifier = Modifier
                        .background(AbyssBlack.copy(alpha = 0.7f), CircleShape)
                        .testTag("codex_reset_view_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.gallery_reset_view),
                        tint = BoneIvory,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.codex_drag_3d),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 8.5.sp),
                color = AshBone.copy(alpha = 0.85f),
                modifier = Modifier
                    .background(AbyssBlack.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun CodexEntrySelectorStrip(
    isArsenal: Boolean,
    settings: GameSettings,
    selectedBestiaryId: String,
    selectedWeapon: WeaponMode,
    evolved: Boolean,
    onSelectBestiary: (String) -> Unit,
    onSelectWeapon: (WeaponMode) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!isArsenal) {
            items(BestiaryCatalog.ENTRIES, key = { it.id }) { entry ->
                val kills = settings.bestiaryKills[entry.id] ?: 0
                val discovered = kills > 0
                val selected = entry.id == selectedBestiaryId
                val entryAccent = Color(entry.accentHex)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            when {
                                selected -> entryAccent.copy(alpha = 0.24f)
                                discovered -> ObsidianElevated
                                else -> AbyssBlack.copy(alpha = 0.85f)
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                selected -> entryAccent
                                discovered -> entryAccent.copy(alpha = 0.45f)
                                else -> ObsidianBorder
                            },
                            RoundedCornerShape(3.dp)
                        )
                        .clickable { onSelectBestiary(entry.id) }
                        .padding(horizontal = 10.dp)
                        .testTag("bestiary_chip_${entry.id.lowercase()}")
                ) {
                    if (!discovered) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(R.string.codex_undiscovered_badge),
                            tint = AshBone.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(entryAccent)
                        )
                    }
                    Text(
                        text = if (discovered) entry.name else "??? · ${entry.category}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 10.5.sp
                        ),
                        color = if (discovered) BoneIvory else AshBone,
                        maxLines = 1
                    )
                }
            }
        } else {
            items(ArsenalCatalog.ENTRIES, key = { it.weapon.name }) { w ->
                val selected = w.weapon == selectedWeapon
                val wAccent = Color(if (evolved) w.evoAccentHex else w.accentHex)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (selected) wAccent.copy(alpha = 0.24f) else ObsidianElevated)
                        .border(1.dp, if (selected) wAccent else ObsidianBorder, RoundedCornerShape(3.dp))
                        .clickable { onSelectWeapon(w.weapon) }
                        .padding(horizontal = 11.dp)
                        .testTag("arsenal_chip_${w.weapon.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(wAccent)
                    )
                    Text(
                        text = if (evolved) w.evolvedName else w.baseName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        ),
                        color = if (selected) BoneIvory else AshBone,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BestiaryDetailCard(entry: BestiaryEntry, kills: Int, accent: Color) {
    val discovered = kills > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(ObsidianElevated.copy(alpha = 0.94f))
            .border(1.dp, accent.copy(alpha = if (discovered) 0.55f else 0.25f), RoundedCornerShape(4.dp))
            .padding(12.dp)
            .testTag("bestiary_detail_${entry.id.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            text = if (discovered) entry.name else stringResource(R.string.codex_undiscovered_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (discovered) BoneIvory else AshBone
        )

        // Chronicle / Oracle Quote
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AbyssBlack.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(3.dp))
                .padding(9.dp)
        ) {
            Text(
                text = "«${if (discovered) entry.lore else entry.oracleHint}»",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = FontStyle.Italic,
                    lineHeight = 16.sp
                ),
                color = BoneIvory.copy(alpha = if (discovered) 0.92f else 0.72f)
            )
        }

        if (discovered) {
            CodexInfoRow(stringResource(R.string.codex_weak_point), entry.weakPoint, accent)
            CodexInfoRow(stringResource(R.string.codex_element), entry.elementalTip, InfernalGold)
            CodexInfoRow(stringResource(R.string.codex_tactic), entry.tacticTip, BoneIvory.copy(alpha = 0.9f))
        } else {
            Text(
                text = stringResource(R.string.codex_undiscovered_unlock),
                style = MaterialTheme.typography.bodySmall,
                color = AshBone
            )
        }
    }
}

@Composable
private fun ArsenalDetailCard(
    entry: ArsenalEntry,
    evolved: Boolean,
    accent: Color,
    onToggleEvolved: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(ObsidianElevated.copy(alpha = 0.94f))
            .border(1.dp, accent.copy(alpha = 0.58f), RoundedCornerShape(4.dp))
            .padding(12.dp)
            .testTag("arsenal_detail_${entry.weapon.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Base <-> Evolution Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ArsenalFormButton(
                label = stringResource(R.string.codex_base_form),
                selected = !evolved,
                accent = Color(entry.accentHex),
                onClick = { onToggleEvolved(false) },
                modifier = Modifier.weight(1f).testTag("codex_toggle_base")
            )
            ArsenalFormButton(
                label = stringResource(R.string.codex_evolved_form),
                selected = evolved,
                accent = Color(entry.evoAccentHex),
                onClick = { onToggleEvolved(true) },
                modifier = Modifier.weight(1f).testTag("codex_toggle_evolved")
            )
        }

        Text(
            text = if (evolved) entry.evolvedName else entry.baseName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = accent
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AbyssBlack.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(3.dp))
                .padding(9.dp)
        ) {
            Text(
                text = "«${entry.lore}»",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = FontStyle.Italic,
                    lineHeight = 16.sp
                ),
                color = BoneIvory.copy(alpha = 0.92f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatBadgeBox(
                title = stringResource(R.string.codex_stat_damage),
                value = if (evolved) entry.evoDamage else entry.baseDamage,
                accent = accent,
                modifier = Modifier.weight(1f)
            )
            StatBadgeBox(
                title = stringResource(R.string.codex_stat_rate),
                value = if (evolved) entry.evoRate else entry.baseRate,
                accent = accent,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatBadgeBox(
                title = stringResource(R.string.codex_stat_special),
                value = if (evolved) entry.evoSpecial else entry.baseSpecial,
                accent = accent,
                modifier = Modifier.weight(1.45f)
            )
            StatBadgeBox(
                title = stringResource(R.string.codex_stat_threshold),
                value = "${entry.killThreshold} ZABÓJSTW",
                accent = InfernalGold,
                modifier = Modifier.weight(0.85f)
            )
        }

        Text(
            text = entry.synergyBonus,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = InfernalGold.copy(alpha = 0.92f)
        )
    }
}

@Composable
private fun StatBadgeBox(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(AbyssBlack.copy(alpha = 0.52f), RoundedCornerShape(3.dp))
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(3.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 8.5.sp),
            color = AshBone
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
            color = BoneIvory
        )
    }
}

@Composable
private fun ArsenalFormButton(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) accent.copy(alpha = 0.25f) else AbyssBlack.copy(alpha = 0.65f))
            .border(1.dp, if (selected) accent else ObsidianBorder, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
            color = if (selected) BoneIvory else AshBone,
            maxLines = 1
        )
    }
}

@Composable
private fun CodexInfoRow(label: String, value: String, valueColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
            color = AshBone
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = valueColor
        )
    }
}

@Composable
private fun AchievementsTabBody(
    settings: GameSettings,
    onEquipTitle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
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
                        .background(if (unlocked) ObsidianElevated else AbyssBlack.copy(alpha = 0.65f))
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

@Composable
private fun CodexTabButton(
    label: String,
    icon: ImageVector,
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
            .padding(horizontal = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) InfernalGold else AshBone,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
            color = if (selected) InfernalGold else BoneIvory,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@SuppressLint("ViewConstructor")
private class CodexPreviewGlSurfaceView(
    context: Context,
    private val previewRenderer: CodexPreviewRenderer
) : GLSurfaceView(context) {
    private var lastX = 0f
    private var lastY = 0f

    init {
        setEGLContextClientVersion(3)
        holder.setFormat(PixelFormat.OPAQUE)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setZOrderMediaOverlay(true)
        preserveEGLContextOnPause = true
        setRenderer(previewRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x
                lastY = event.y
                previewRenderer.addDragDelta(dx, dy)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
}
