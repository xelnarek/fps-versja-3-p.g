package com.example.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.ActiveRelicBadge
import com.example.game.data.DamageDirectionMarker
import com.example.game.data.LiveToast
import com.example.game.data.RadarBlip
import com.example.game.data.RunRank
import com.example.game.data.ThreatMarker
import com.example.game.data.romanLevel
import com.example.ui.theme.AbyssBlack
import com.example.ui.theme.AshBone
import com.example.ui.theme.BloodGem
import com.example.ui.theme.BoneIvory
import com.example.ui.theme.HomingViolet
import com.example.ui.theme.InfernalEmber
import com.example.ui.theme.InfernalGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Subtle crimson perimeter vignette + edge warning label when player approaches the 24m abyss rim.
 */
@Composable
fun VoidEdgeWarningOverlay(
    danger: Float,
    modifier: Modifier = Modifier
) {
    val d by animateFloatAsState(
        targetValue = danger.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120),
        label = "void_edge_danger"
    )
    if (d <= 0.02f) return
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val edgeColor = BloodGem.copy(alpha = d * 0.44f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, edgeColor),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.maxDimension * 0.62f
                )
            )
        }
        if (d > 0.45f) {
            val warnScale by animateFloatAsState(
                targetValue = if (d > 0.72f) 1.08f else 1.0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "void_edge_scale"
            )
            Text(
                text = stringResource(R.string.hud_edge),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = MonoFontFamily,
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = BloodGem.copy(alpha = (d * 1.15f).coerceIn(0.35f, 1f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 52.dp)
                    .graphicsLayer {
                        scaleX = warnScale
                        scaleY = warnScale
                    }
                    .background(AbyssBlack.copy(alpha = 0.62f), RoundedCornerShape(2.dp))
                    .border(1.dp, BloodGem.copy(alpha = 0.78f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .testTag("hud_void_edge_warning")
            )
        }
    }
}

/**
 * Responsive radial threat chevrons around center crosshair pointing toward off-screen enemies & bolts.
 */
@Composable
fun ThreatArcIndicator(
    threats: List<ThreatMarker>,
    modifier: Modifier = Modifier
) {
    if (threats.isEmpty()) return
    val projectileColor = MaterialTheme.colorScheme.secondary
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val diameter = (min(maxWidth, maxHeight) * 0.44f).coerceIn(128.dp, 186.dp)
        Canvas(
            modifier = Modifier
                .size(diameter)
                .testTag("hud_threat_arcs")
        ) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val radius = size.minDimension * 0.44f
            val path = Path()
            for (t in threats) {
                val screenAngle = t.relAngleRad - (PI.toFloat() * 0.5f)
                val ux = cos(screenAngle)
                val uy = sin(screenAngle)
                val px = -uy
                val py = ux

                val tipLen = (11f + t.urgency * 6f).dp.toPx() * 0.45f
                val baseHalf = (6f + t.urgency * 3f).dp.toPx() * 0.45f
                val tipX = cx + ux * (radius + tipLen)
                val tipY = cy + uy * (radius + tipLen)
                val baseX = cx + ux * (radius - tipLen * 0.35f)
                val baseY = cy + uy * (radius - tipLen * 0.35f)

                val color = when (t.kind) {
                    3 -> HomingViolet       // Abomination (Pradawne Oko)
                    2 -> InfernalGold       // Centipede / Gigapede
                    1 -> projectileColor    // Incoming projectile
                    else -> BloodGem        // Standard enemy flank
                }.copy(alpha = (0.35f + t.urgency * 0.65f).coerceIn(0.35f, 1f))

                path.reset()
                path.moveTo(tipX, tipY)
                path.lineTo(baseX + px * baseHalf, baseY + py * baseHalf)
                path.lineTo(baseX - px * baseHalf, baseY - py * baseHalf)
                path.close()
                drawPath(path, color = color, style = Fill)
            }
        }
    }
}

/**
 * Compact kill-streak combo badge with spring pop-on-kill and smoothly animated decay bar.
 */
@Composable
fun ComboHudBadge(
    comboCount: Int,
    comboTimerRatio: Float,
    modifier: Modifier = Modifier
) {
    if (comboCount < 2) return
    val targetAccent = when {
        comboCount >= 10 -> HomingViolet
        comboCount >= 5 -> InfernalGold
        else -> InfernalEmber
    }
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 180),
        label = "combo_accent"
    )
    var popTarget by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(comboCount) {
        popTarget = 1.24f
        kotlinx.coroutines.delay(75)
        popTarget = 1.0f
    }
    val popScale by animateFloatAsState(
        targetValue = popTarget,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "combo_pop_scale"
    )
    val smoothRatio by animateFloatAsState(
        targetValue = comboTimerRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 70),
        label = "combo_timer_fill"
    )

    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
            .graphicsLayer {
                scaleX = popScale
                scaleY = popScale
            }
            .background(AbyssBlack.copy(alpha = 0.66f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("hud_combo_badge")
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = stringResource(R.string.hud_combo),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 8.sp,
                    letterSpacing = 1.sp
                ),
                color = AshBone
            )
            Text(
                text = "x$comboCount",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = if (comboCount >= 10) 18.sp else 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(60.dp)
                .height(3.dp)
                .background(ObsidianSurface, RoundedCornerShape(1.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(smoothRatio)
                    .height(3.dp)
                    .background(accent, RoundedCornerShape(1.dp))
            )
        }
    }
}

/**
 * Compact speedometer + animated Dagger Jump readiness indicator at bottom-center.
 */
@Composable
fun SpeedDaggerJumpGauge(
    speed: Float,
    djCharge: Float,
    djAimReady: Boolean,
    djFlash: Float,
    modifier: Modifier = Modifier
) {
    val targetBarColor = when {
        djFlash > 0.1f -> InfernalGold
        djAimReady -> InfernalGold
        djCharge >= 0.99f -> BoneIvory.copy(alpha = 0.88f)
        else -> InfernalEmber.copy(alpha = 0.65f)
    }
    val barColor by animateColorAsState(
        targetValue = targetBarColor,
        animationSpec = tween(durationMillis = 120),
        label = "dj_bar_color"
    )
    val smoothCharge by animateFloatAsState(
        targetValue = djCharge.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "dj_charge_fill"
    )
    val gaugeScale by animateFloatAsState(
        targetValue = if (djFlash > 0.1f) 1.09f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "dj_flash_scale"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .graphicsLayer {
                scaleX = gaugeScale
                scaleY = gaugeScale
            }
            .background(AbyssBlack.copy(alpha = 0.58f), RoundedCornerShape(2.dp))
            .border(1.dp, (if (djAimReady) InfernalGold else ObsidianBorder).copy(alpha = 0.78f), RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("hud_speed_dj_gauge")
    ) {
        Text(
            text = "${stringResource(R.string.hud_speed)} ${String.format(Locale.US, "%.1f", speed)}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.sp
            ),
            color = if (speed > 13.5f) InfernalGold else BoneIvory
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.hud_dj),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp
                ),
                color = if (djAimReady) InfernalGold else AshBone
            )
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(5.dp)
                    .background(ObsidianSurface, RoundedCornerShape(1.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(smoothCharge)
                        .height(5.dp)
                        .background(barColor, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}

/**
 * High-contrast pulsing telegraph alert for incoming boss or intense wave.
 */
@Composable
fun IncomingAlertBanner(
    text: String,
    pulse: Float,
    modifier: Modifier = Modifier
) {
    if (text.isEmpty() || pulse <= 0.05f) return
    val isEye = text.contains("OKO", ignoreCase = true)
    val isBoss = isEye || text.contains("BOSS", ignoreCase = true) || text.contains("GIGAPED", ignoreCase = true) || text.contains("STONOGA", ignoreCase = true)
    val accent = when {
        text.contains("BOSS", ignoreCase = true) -> BloodGem
        isEye -> HomingViolet
        isBoss -> InfernalGold
        else -> InfernalEmber
    }
    val entryScale by animateFloatAsState(
        targetValue = 0.92f + 0.08f * pulse.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "incoming_alert_scale"
    )
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontWeight = FontWeight.Bold
        ),
        color = accent.copy(alpha = pulse.coerceIn(0.28f, 1f)),
        modifier = modifier
            .graphicsLayer {
                scaleX = entryScale
                scaleY = entryScale
            }
            .background(AbyssBlack.copy(alpha = (0.72f * pulse).coerceIn(0f, 0.78f)), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = (0.9f * pulse).coerceIn(0f, 0.9f)), RoundedCornerShape(2.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .testTag("hud_incoming_alert")
    )
}

@Composable
fun rankColor(rank: RunRank): Color = when (rank) {
    RunRank.D -> AshBone
    RunRank.C -> InfernalEmber
    RunRank.B -> MaterialTheme.colorScheme.secondary
    RunRank.A -> BoneIvory
    RunRank.S -> InfernalGold
    RunRank.S_PLUS -> HomingViolet
}

@Composable
fun LiveRankHudBadge(
    rank: RunRank,
    score: Int,
    modifier: Modifier = Modifier
) {
    val accent = rankColor(rank)
    var popTarget by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(rank) {
        popTarget = 1.24f
        kotlinx.coroutines.delay(95)
        popTarget = 1.0f
    }
    val popScale by animateFloatAsState(
        targetValue = popTarget,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "live_rank_pop"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .graphicsLayer {
                scaleX = popScale
                scaleY = popScale
            }
            .background(ObsidianSurface.copy(alpha = 0.76f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
            .testTag("hud_live_rank_badge")
    ) {
        Text(
            text = "${stringResource(R.string.hud_rank)} ${rank.code}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accent
        )
        Text(
            text = "$score ${stringResource(R.string.hud_pts)}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.sp
            ),
            color = BoneIvory.copy(alpha = 0.88f)
        )
    }
}

@Composable
fun BossHealthHudBar(
    name: String,
    subtitle: String,
    phase: Int,
    hpRatio: Float,
    accentR: Float,
    accentG: Float,
    accentB: Float,
    slamWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val baseAccent = Color(
        red = accentR.coerceIn(0f, 1f),
        green = accentG.coerceIn(0f, 1f),
        blue = accentB.coerceIn(0f, 1f),
        alpha = 1f
    )
    val phaseBorder by animateColorAsState(
        targetValue = when {
            phase >= 3 -> HomingViolet
            phase >= 2 -> BloodGem
            else -> baseAccent
        },
        animationSpec = tween(durationMillis = 180),
        label = "boss_border_color"
    )
    val animatedHp by animateFloatAsState(
        targetValue = hpRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 100),
        label = "boss_hp_fill"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = 212.dp, max = 300.dp)
            .background(AbyssBlack.copy(alpha = 0.82f), RoundedCornerShape(3.dp))
            .border(if (phase >= 2) 2.dp else 1.dp, phaseBorder.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("hud_boss_hp_bar")
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = baseAccent
            )
            Text(
                text = stringResource(
                    when {
                        phase >= 3 -> R.string.boss_phase_3
                        phase >= 2 -> R.string.boss_phase_2
                        else -> R.string.boss_phase_1
                    }
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = when {
                    phase >= 3 -> HomingViolet
                    phase >= 2 -> BloodGem
                    else -> BoneIvory.copy(alpha = 0.85f)
                }
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 8.sp
            ),
            color = AshBone,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .background(ObsidianSurface.copy(alpha = 0.95f), RoundedCornerShape(1.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedHp)
                    .height(7.dp)
                    .background(if (phase >= 2) BloodGem else baseAccent, RoundedCornerShape(1.dp))
            )
        }
        if (slamWarning) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.boss_slam_warn),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = BloodGem,
                modifier = Modifier.testTag("hud_boss_slam_warning")
            )
        }
    }
}

@Composable
fun ArenaEventHudBanner(
    title: String,
    desc: String,
    remaining: Float,
    r: Float,
    g: Float,
    b: Float,
    modifier: Modifier = Modifier
) {
    if (title.isEmpty() || remaining <= 0.05f) return
    val accent = Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = (remaining / 14f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120),
        label = "arena_event_progress"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = 200.dp, max = 290.dp)
            .background(AbyssBlack.copy(alpha = 0.78f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .testTag("hud_arena_event_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${stringResource(R.string.hud_event_prefix)}: $title",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
            Text(
                text = String.format(Locale.US, "%.1fs", remaining),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = BoneIvory
            )
        }
        Text(
            text = desc,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
            color = AshBone,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(ObsidianSurface, RoundedCornerShape(1.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(smoothProgress)
                    .height(3.dp)
                    .background(accent, RoundedCornerShape(1.dp))
            )
        }
    }
}

@Composable
fun PlayerHealthHudBar(
    hp: Int,
    maxHp: Int,
    damageFlash: Float,
    modifier: Modifier = Modifier
) {
    val safeMax = maxHp.coerceAtLeast(1)
    val safeHp = hp.coerceIn(0, safeMax)
    val ratio = (safeHp.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    val isLow = ratio <= 0.35f
    val smoothRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(durationMillis = 140),
        label = "player_hp_fill"
    )
    val barColor by animateColorAsState(
        targetValue = when {
            damageFlash > 0.25f -> BoneIvory
            isLow -> BloodGem
            ratio > 0.65f -> InfernalEmber
            else -> InfernalGold
        },
        animationSpec = tween(durationMillis = 140),
        label = "player_hp_color"
    )
    val pulseScale by animateFloatAsState(
        targetValue = if (damageFlash > 0.2f) 1.07f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "player_hp_scale"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .widthIn(min = 164.dp, max = 236.dp)
            .background(AbyssBlack.copy(alpha = 0.62f), RoundedCornerShape(2.dp))
            .border(
                width = 1.dp,
                color = if (isLow || damageFlash > 0.2f) BloodGem.copy(alpha = 0.9f) else ObsidianBorder.copy(alpha = 0.8f),
                shape = RoundedCornerShape(2.dp)
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("hud_player_hp_bar")
    ) {
        Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = stringResource(R.string.hud_hp),
            tint = if (isLow) BloodGem else InfernalEmber,
            modifier = Modifier.size(12.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .background(ObsidianSurface.copy(alpha = 0.95f), RoundedCornerShape(1.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(smoothRatio)
                    .height(6.dp)
                    .background(barColor, RoundedCornerShape(1.dp))
            )
        }
        Text(
            text = "$safeHp/$safeMax",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (isLow) BloodGem else BoneIvory,
            modifier = Modifier.testTag("hud_player_hp_text")
        )
    }
}

@Composable
fun DamageVignetteOverlay(
    hpRatio: Float,
    damageFlash: Float,
    modifier: Modifier = Modifier
) {
    val lowDanger = ((0.38f - hpRatio) / 0.38f).coerceIn(0f, 1f) * 0.28f
    val alpha = maxOf(damageFlash.coerceIn(0f, 1f) * 0.45f, lowDanger)
    if (alpha <= 0.02f) return
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, BloodGem.copy(alpha = alpha)),
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = size.maxDimension * 0.58f
            )
        )
    }
}

@Composable
fun StatusEffectsHudRow(
    chronoRemaining: Float,
    counterRemaining: Float,
    bloodTideRemaining: Float,
    frostRemaining: Float,
    modifier: Modifier = Modifier
) {
    if (chronoRemaining <= 0.05f && counterRemaining <= 0.05f && bloodTideRemaining <= 0.05f && frostRemaining <= 0.05f) {
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        if (chronoRemaining > 0.05f) {
            StatusPill(
                text = "${stringResource(R.string.hud_chrono)} ${String.format(Locale.US, "%.1fs", chronoRemaining)}",
                accent = Color(0xFF33E2FF),
                tag = "hud_chrono_pill"
            )
        }
        if (counterRemaining > 0.05f) {
            StatusPill(
                text = "${stringResource(R.string.hud_counter)} ${String.format(Locale.US, "%.1fs", counterRemaining)}",
                accent = InfernalGold,
                tag = "hud_counter_pill"
            )
        }
        if (bloodTideRemaining > 0.05f) {
            StatusPill(
                text = "${stringResource(R.string.hud_tide)} ${String.format(Locale.US, "%.1fs", bloodTideRemaining)}",
                accent = BloodGem,
                tag = "hud_tide_pill"
            )
        }
        if (frostRemaining > 0.05f) {
            StatusPill(
                text = "${stringResource(R.string.hud_frost)} ${String.format(Locale.US, "%.1fs", frostRemaining)}",
                accent = Color(0xFF66D8FF),
                tag = "hud_frost_pill"
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, accent: Color, tag: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        ),
        color = accent,
        modifier = Modifier
            .background(AbyssBlack.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag(tag)
    )
}

@Composable
fun DamageDirectionIndicator(
    markers: List<DamageDirectionMarker>,
    modifier: Modifier = Modifier
) {
    if (markers.isEmpty()) return
    androidx.compose.foundation.Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("hud_damage_direction_indicator")
    ) {
        val diameter = kotlin.math.min(size.width, size.height) * 0.44f
        val topLeft = Offset((size.width - diameter) * 0.5f, (size.height - diameter) * 0.5f)
        val arcSize = Size(diameter, diameter)
        val baseStroke = 6.dp.toPx()
        for (m in markers) {
            if (m.intensity <= 0.02f) continue
            // Compose drawArc uses 0 deg = 3 o'clock, -90 deg = top (straight ahead)
            val centerDeg = Math.toDegrees(m.relAngleRad.toDouble()).toFloat() - 90f
            val sweep = if (m.isExplosion) 46f else 30f
            val color = if (m.isExplosion) {
                Color(1.0f, 0.56f, 0.14f, m.intensity.coerceIn(0f, 1f) * 0.92f)
            } else {
                Color(1.0f, 0.16f, 0.18f, m.intensity.coerceIn(0f, 1f) * 0.92f)
            }
            drawArc(
                color = color,
                startAngle = centerDeg - sweep * 0.5f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = baseStroke * (0.65f + m.intensity * 0.55f), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun FpsBadge(
    fps: Int,
    modifier: Modifier = Modifier
) {
    val accent = when {
        fps >= 55 -> Color(0xFF4BFF8C)
        fps >= 38 -> InfernalGold
        else -> BloodGem
    }
    Text(
        text = "$fps ${stringResource(R.string.hud_fps_label)}",
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        ),
        color = accent,
        modifier = modifier
            .background(AbyssBlack.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag("hud_fps_badge")
    )
}

@Composable
fun WeaponEvolutionBadge(
    evolvedName: String,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val isEvolved = evolvedName.isNotEmpty()
    val accent = if (isEvolved) InfernalGold else InfernalEmber
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(AbyssBlack.copy(alpha = 0.68f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = if (isEvolved) 0.92f else 0.45f), RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .testTag("hud_weapon_evo_badge")
    ) {
        Text(
            text = if (isEvolved) "★ $evolvedName" else "${stringResource(R.string.hud_evo_badge)} ${(progress * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accent
        )
        if (!isEvolved) {
            Box(
                modifier = Modifier
                    .widthIn(min = 68.dp, max = 92.dp)
                    .height(3.dp)
                    .background(ObsidianSurface, RoundedCornerShape(1.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(InfernalEmber, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}

@Composable
fun CompactMiniradar(
    blips: List<RadarBlip>,
    lavaWarning: Boolean,
    lavaActive: Boolean,
    modifier: Modifier = Modifier
) {
    val rimColor = when {
        lavaActive -> Color(0xFFFF4D1A)
        lavaWarning -> InfernalGold
        else -> InfernalEmber.copy(alpha = 0.65f)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.testTag("hud_miniradar")
    ) {
        Box(
            modifier = Modifier
                .size(90.dp)
                .background(AbyssBlack.copy(alpha = 0.68f), RoundedCornerShape(45.dp))
                .border(1.5.dp, rimColor, RoundedCornerShape(45.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val rad = size.width * 0.44f
                // Inner range ring + crosshair guides
                drawCircle(
                    color = BoneIvory.copy(alpha = 0.14f),
                    radius = rad * 0.52f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawLine(
                    color = BoneIvory.copy(alpha = 0.12f),
                    start = Offset(cx - rad, cy),
                    end = Offset(cx + rad, cy),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = BoneIvory.copy(alpha = 0.12f),
                    start = Offset(cx, cy - rad),
                    end = Offset(cx, cy + rad),
                    strokeWidth = 1.dp.toPx()
                )

                // Radar blips: 0=enemy, 1=boss, 2=gem, 3=barrel, 4=crystal, 5=jumpPad
                for (b in blips) {
                    val bx = cx + b.normX * rad
                    val by = cy + b.normZ * rad
                    val (c, rDp) = when (b.kind) {
                        1 -> Color(0xFFFF2442) to 4.4f
                        2 -> BloodGem.copy(alpha = 0.9f) to 2.2f
                        3 -> Color(0xFFFF8824) to 2.8f
                        4 -> HomingViolet to 2.9f
                        5 -> Color(0xFF33E2FF) to 2.7f
                        else -> Color(0xFFFF4D3B) to 2.6f
                    }
                    drawCircle(color = c, radius = rDp.dp.toPx(), center = Offset(bx, by))
                }

                // Player center forward triangle
                val arrow = Path().apply {
                    moveTo(cx, cy - 5.dp.toPx())
                    lineTo(cx - 3.6.dp.toPx(), cy + 3.6.dp.toPx())
                    lineTo(cx + 3.6.dp.toPx(), cy + 3.6.dp.toPx())
                    close()
                }
                drawPath(path = arrow, color = BoneIvory, style = Fill)
            }
        }
    }
}

@Composable
fun LiveToastBanner(
    toast: LiveToast?,
    modifier: Modifier = Modifier
) {
    if (toast == null) return
    val accent = Color(toast.accentHex)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(AbyssBlack.copy(alpha = 0.90f), RoundedCornerShape(3.dp))
            .border(1.5.dp, accent, RoundedCornerShape(3.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag("hud_live_toast")
    ) {
        Text(
            text = toast.title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            color = accent
        )
        Text(
            text = toast.subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
            color = BoneIvory
        )
    }
}

@Composable
fun LavaHazardWarningBadge(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isActive) Color(0xFFFF3D1A) else InfernalGold
    Text(
        text = if (isActive) stringResource(R.string.hud_lava_active) else stringResource(R.string.hud_lava_warn),
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        ),
        color = accent,
        modifier = modifier
            .background(AbyssBlack.copy(alpha = 0.80f), RoundedCornerShape(2.dp))
            .border(1.dp, accent, RoundedCornerShape(2.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
            .testTag("hud_lava_warning")
    )
}

@Composable
fun ActiveLoadoutHudBar(
    heroLabel: String,
    heroAccentHex: Long,
    badges: List<ActiveRelicBadge>,
    resonanceTitle: String,
    resonancePulse: Float,
    modifier: Modifier = Modifier
) {
    val heroColor = Color(heroAccentHex)
    val resActive = resonancePulse > 0.05f && resonanceTitle.isNotEmpty()
    val resAlpha = resonancePulse.coerceIn(0f, 1f)
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        horizontalAlignment = Alignment.Start,
        modifier = modifier.testTag("hud_active_loadout_bar")
    ) {
        // Active Hero Class pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .background(AbyssBlack.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
                .border(
                    width = if (resActive) 1.5.dp else 1.dp,
                    color = if (resActive) InfernalGold else heroColor.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(3.dp)
                )
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("hud_active_class_badge")
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(if (resActive) InfernalGold else heroColor, RoundedCornerShape(2.5.dp))
            )
            Text(
                text = heroLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = if (resActive) InfernalGold else heroColor
            )
        }

        // Equipped relic chips (short code + Roman level)
        if (badges.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                badges.forEach { badge ->
                    val bColor = Color(badge.branchHex)
                    val resonantNow = badge.isResonant && resActive
                    val borderColor = when {
                        resonantNow -> InfernalGold
                        badge.isResonant -> InfernalGold.copy(alpha = 0.85f)
                        else -> bColor.copy(alpha = 0.78f)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .background(
                                color = if (resonantNow) InfernalGold.copy(alpha = 0.16f + resAlpha * 0.18f)
                                else AbyssBlack.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(2.dp)
                            )
                            .border(
                                width = if (badge.isResonant) 1.5.dp else 1.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(2.dp)
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .testTag("hud_relic_badge_${badge.id}")
                    ) {
                        Text(
                            text = badge.shortCode,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (badge.isResonant) InfernalGold else bColor
                        )
                        Text(
                            text = romanLevel(badge.level),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = BoneIvory
                        )
                    }
                }
            }
        }

        // Resonance trigger callout pulse
        if (resActive) {
            Text(
                text = "✦ $resonanceTitle",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = InfernalGold.copy(alpha = (0.45f + resAlpha * 0.55f).coerceIn(0f, 1f)),
                modifier = Modifier
                    .background(AbyssBlack.copy(alpha = 0.80f), RoundedCornerShape(2.dp))
                    .border(1.dp, InfernalGold.copy(alpha = resAlpha * 0.9f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("hud_resonance_banner")
            )
        }
    }
}

