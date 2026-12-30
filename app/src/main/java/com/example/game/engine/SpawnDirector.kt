package com.example.game.engine

import kotlin.random.Random

/**
 * Smart escalating timeline introducing all tactical enemy archetypes
 * and cyclical multi-phase Arena Bosses every 3 waves (Wave 3, 6, 9, 12...).
 * Supports deterministic seeding in DAILY mode and fresh flanking variance in standard runs.
 */
class SpawnDirector {
    data class SpawnEvent(
        val timeSec: Float,
        val kind: EnemyKind,
        val angleRad: Float,
        val distance: Float,
        val count: Int = 1
    )

    private val timeline: Array<SpawnEvent> = arrayOf(
        // Wave 1 (0..3): Opening Squid, Skull I & first Kamikaze
        SpawnEvent(1.2f, EnemyKind.SQUID, 0.0f, 18.5f, 1),
        SpawnEvent(4.2f, EnemyKind.SKULL1, 1.5f, 17.5f, 3),
        SpawnEvent(8.5f, EnemyKind.KAMIKAZE, -1.2f, 18.0f, 2),
        SpawnEvent(12.8f, EnemyKind.CULTIST, -1.8f, 14.5f, 1),

        // Wave 2 (4..7): Shadow Leapers, Abyss Knight, Laser Archon & Squid escalation
        SpawnEvent(17.5f, EnemyKind.SHADOW_LEAPER, 0.9f, 17.5f, 2),
        SpawnEvent(21.5f, EnemyKind.SPIDER, -2.4f, 16.5f, 1),
        SpawnEvent(25.5f, EnemyKind.ABYSS_KNIGHT, 0.2f, 16.5f, 1),
        SpawnEvent(30.0f, EnemyKind.LASER_ARCHON, 2.1f, 18.0f, 1),

        // Wave 3 (8..11): Necro-Priest + BOSS #1 (Władca Żaru) + Tendrils
        SpawnEvent(35.0f, EnemyKind.ARENA_BOSS, 0.0f, 15.5f, 1),
        SpawnEvent(39.0f, EnemyKind.NECRO_PRIEST, -1.5f, 15.0f, 1),
        SpawnEvent(44.0f, EnemyKind.RUNIC_GOLEM, 0.5f, 15.8f, 1),
        SpawnEvent(49.5f, EnemyKind.KAMIKAZE, 2.4f, 18.0f, 3),

        // Wave 4 (12..15): Centipede, Knights, Archons & Elder Eye
        SpawnEvent(55.0f, EnemyKind.CENTIPEDE, 0.6f, 17.0f, 1),
        SpawnEvent(60.5f, EnemyKind.ABYSS_KNIGHT, -2.0f, 16.0f, 2),
        SpawnEvent(65.5f, EnemyKind.LASER_ARCHON, 1.8f, 17.5f, 2),
        SpawnEvent(71.0f, EnemyKind.ABOMINATION, 0.0f, 16.5f, 1),

        // Wave 5 (16..19): Twin Necro-Priests, Runic Golem, Skull II & Gigapede
        SpawnEvent(77.0f, EnemyKind.RUNIC_GOLEM, 1.1f, 15.5f, 2),
        SpawnEvent(82.0f, EnemyKind.SKULL2, -0.7f, 19.0f, 4),
        SpawnEvent(88.0f, EnemyKind.KAMIKAZE, -2.6f, 18.5f, 4),
        SpawnEvent(94.0f, EnemyKind.GIGAPEDE, -1.8f, 16.5f, 1),

        // Wave 6 (20..23): BOSS #2 (Kolos Otchłani) + Elite support
        SpawnEvent(102.0f, EnemyKind.ARENA_BOSS, 3.14f, 15.5f, 1),
        SpawnEvent(107.0f, EnemyKind.LASER_ARCHON, -1.1f, 17.5f, 2),
        SpawnEvent(113.0f, EnemyKind.RUNIC_GOLEM, 2.2f, 16.0f, 1),
        SpawnEvent(119.0f, EnemyKind.ABOMINATION, 0.8f, 16.5f, 1)
    )

    private var nextEventIndex = 0
    private var endlessCycle = 0
    private var nextEndlessTime = 126.0f
    private var bossOrdinal = 0
    private var lastEndlessPattern = -1
    private var pendingEndlessPattern = 0
    private var runRng: Random = Random(2026)
    var currentWave: Int = 1
        private set

    fun reset(seedRng: Random = Random(2026)) {
        nextEventIndex = 0
        endlessCycle = 0
        nextEndlessTime = 126.0f
        bossOrdinal = 0
        lastEndlessPattern = -1
        pendingEndlessPattern = 0
        runRng = seedRng
        currentWave = 1
    }

    private fun pickNextEndlessPattern(): Int {
        var next = runRng.nextInt(5)
        if (next == lastEndlessPattern) {
            next = (next + 1 + runRng.nextInt(4)) % 5
        }
        return next
    }

    fun nextBossArchetype(): BossArchetype {
        val entries = BossArchetype.entries
        return entries[bossOrdinal % entries.size]
    }

    fun consumeNextBossArchetype(): BossArchetype {
        val entries = BossArchetype.entries
        val arch = entries[bossOrdinal % entries.size]
        bossOrdinal++
        return arch
    }

    fun update(elapsedSec: Float, onSpawn: (EnemyKind, Float, Float, Int) -> Unit) {
        while (nextEventIndex < timeline.size && elapsedSec >= timeline[nextEventIndex].timeSec) {
            val ev = timeline[nextEventIndex]
            nextEventIndex++
            currentWave = 1 + ((nextEventIndex - 1) / 4)
            // Keep opening squid centered for clean orientation; flank later spawns subtly
            val isOpening = nextEventIndex == 1 || ev.kind == EnemyKind.ARENA_BOSS
            val angleOffset = if (isOpening) 0f else (runRng.nextFloat() - 0.5f) * 0.84f
            val distOffset = if (isOpening) 0f else (runRng.nextFloat() - 0.5f) * 1.4f
            onSpawn(ev.kind, ev.angleRad + angleOffset, (ev.distance + distOffset).coerceIn(13.5f, 19.6f), ev.count)
        }

        // Repeating endless wave escalation after ~2 minutes (with Cyclical Boss every 3 waves)
        if (nextEventIndex >= timeline.size && elapsedSec >= nextEndlessTime) {
            val cycle = endlessCycle++
            currentWave = 7 + cycle
            val baseAngle = ((cycle * 1.618f) + (runRng.nextFloat() - 0.5f) * 1.2f) % 6.28318f

            if (currentWave % 3 == 0) {
                onSpawn(EnemyKind.ARENA_BOSS, baseAngle, 15.5f, 1)
            }

            val pattern = pendingEndlessPattern
            lastEndlessPattern = pattern
            pendingEndlessPattern = pickNextEndlessPattern()

            when (pattern) {
                0 -> {
                    onSpawn(EnemyKind.NECRO_PRIEST, baseAngle, 15.0f, 2)
                    onSpawn(EnemyKind.RUNIC_GOLEM, baseAngle + 1.4f, 16.5f, 1)
                }
                1 -> {
                    onSpawn(EnemyKind.ABYSS_KNIGHT, baseAngle, 16.0f, 2)
                    onSpawn(EnemyKind.LASER_ARCHON, baseAngle + 2.1f, 17.5f, 2)
                }
                2 -> {
                    onSpawn(EnemyKind.ABOMINATION, baseAngle, 16.5f, 1)
                    onSpawn(EnemyKind.TENDRIL, baseAngle - 1.2f, 8.0f, 3)
                }
                3 -> {
                    onSpawn(if (cycle >= 4) EnemyKind.GIGAPEDE else EnemyKind.CENTIPEDE, baseAngle, 16.5f, 1)
                    onSpawn(EnemyKind.SHADOW_LEAPER, baseAngle + 2.5f, 16.0f, 3)
                }
                else -> {
                    onSpawn(EnemyKind.SQUID, baseAngle, 18.5f, 1)
                    onSpawn(EnemyKind.LASER_ARCHON, baseAngle + 1.1f, 17.5f, 1)
                    onSpawn(EnemyKind.KAMIKAZE, baseAngle - 1.5f, 18.0f, 3)
                }
            }
            val jitter = (runRng.nextFloat() - 0.5f) * 0.9f
            val spacing = (9.2f - cycle * 0.22f + jitter).coerceAtLeast(4.5f)
            nextEndlessTime = elapsedSec + spacing
        }
    }

    /**
     * Returns a short telegraph label if a Boss or intense wave arrives within [lookaheadSec].
     */
    fun peekUpcoming(elapsedSec: Float, lookaheadSec: Float = 2.8f): String {
        if (nextEventIndex < timeline.size) {
            val ev = timeline[nextEventIndex]
            val delta = ev.timeSec - elapsedSec
            if (delta in 0f..lookaheadSec) {
                return when (ev.kind) {
                    EnemyKind.ARENA_BOSS -> "NADCHODZI BOSS: ${nextBossArchetype().displayName}"
                    EnemyKind.GIGAPEDE -> "NADCHODZI: GIGAPED"
                    EnemyKind.CENTIPEDE -> "NADCHODZI: STONOGA"
                    EnemyKind.ABOMINATION -> "NADCHODZI: PRADAWNE OKO"
                    EnemyKind.ABYSS_KNIGHT -> "NADCHODZI: RYCERZ OTCHŁANI"
                    EnemyKind.NECRO_PRIEST -> "NADCHODZI: NEKRO-KAPŁAN"
                    EnemyKind.RUNIC_GOLEM -> "NADCHODZI: RUNICZNY GOLEM"
                    EnemyKind.LASER_ARCHON -> "NADCHODZI: ARCHONT LASEROWY"
                    EnemyKind.SKULL2 -> if (ev.count >= 4) "NADCHODZI: RÓJ ŁOWCÓW" else ""
                    else -> ""
                }
            }
        } else {
            val delta = nextEndlessTime - elapsedSec
            if (delta in 0f..lookaheadSec) {
                val upcomingWave = 7 + endlessCycle
                if (upcomingWave % 3 == 0) {
                    return "NADCHODZI BOSS: ${nextBossArchetype().displayName}"
                }
                return when (pendingEndlessPattern) {
                    0 -> "NADCHODZI: RYTUAŁ NEKROMANTÓW"
                    1 -> "NADCHODZI: OBLĘŻENIE RYCERZY"
                    2 -> "NADCHODZI: PRADAWNE OKO"
                    3 -> if (endlessCycle >= 4) "NADCHODZI: GIGAPED" else "NADCHODZI: STONOGA"
                    else -> "NADCHODZI: GNIEW ARCHONTÓW"
                }
            }
        }
        return ""
    }
}
