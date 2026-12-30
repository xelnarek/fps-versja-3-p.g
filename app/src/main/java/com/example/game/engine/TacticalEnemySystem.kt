package com.example.game.engine

import com.example.game.math.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Callback interface decoupling the tactical & multi-phase boss combat module from GameSimulation internals
 * while staying 100% zero-GC during gameplay.
 */
internal interface TacticalCombatHost {
    val playerPos: Vec3
    val rng: Random
    val currentWave: Int
    val skulls1: Array<SkullEntity>
    val skulls2: Array<SkullEntity>

    fun spawnTelegraph(x: Float, z: Float, r: Float, g: Float, b: Float)
    fun spawnBurst(x: Float, y: Float, z: Float, count: Int, r: Float, g: Float, b: Float, speed: Float)
    fun spawnFinisher(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, heavy: Boolean)
    fun spawnEnemyBolt(x: Float, y: Float, z: Float, tx: Float, ty: Float, tz: Float, speed: Float)
    fun dropGems(x: Float, y: Float, z: Float, count: Int)
    fun maybeDropPowerUp(x: Float, y: Float, z: Float, chance: Float)
    fun spawnPowerUp(x: Float, y: Float, z: Float)
    fun grantHomingCharges(amount: Int)
    fun spawnSkullMinion(x: Float, y: Float, z: Float, isTier2: Boolean)
    fun registerHitFeedback(wx: Float, wy: Float, wz: Float, isWeak: Boolean)
    fun registerDeflectFeedback(wx: Float, wy: Float, wz: Float)
    fun registerKillFeedback(heavy: Boolean, hitstopSec: Float, d: DaggerEntity?)
    fun addCameraShake(amount: Float)
    fun showBanner(text: String, durationPulse: Float = 1.15f)
    fun triggerEnrageAudio()
    fun playEnemyDeathAudio(x: Float, y: Float, z: Float, heavy: Boolean)
    fun onBossDefeatedReward()
    fun onPlayerKilledBy(cause: DeathCause)
    fun onTacticalEnemyKilled(kind: EnemyKind)
}

/**
 * Handles updates, attacks, directional armor, ward auras, and cyclical multi-phase Boss battles
 * for the 4 tactical enemy types + Arena Bosses.
 */
internal class TacticalEnemySystem(private val host: TacticalCombatHost) {
    val kamikazes = Array(GameConstants.MAX_KAMIKAZE) { KamikazeEntity() }
    val knights = Array(GameConstants.MAX_KNIGHTS) { KnightEntity() }
    val leapers = Array(GameConstants.MAX_LEAPERS) { LeaperEntity() }
    val necros = Array(GameConstants.MAX_NECROS) { NecroEntity() }
    val bosses = Array(GameConstants.MAX_BOSSES) { ArenaBossEntity() }

    fun reset() {
        for (k in kamikazes) k.active = false
        for (kn in knights) kn.active = false
        for (lp in leapers) lp.active = false
        for (nc in necros) nc.active = false
        for (b in bosses) b.active = false
    }

    /**
     * Returns damage multiplier (< 1f) if any living Necro-Priest shields the unit at (x, z).
     */
    fun necromancerWardMultiplier(x: Float, z: Float, selfIsNecro: Boolean = false): Float {
        if (selfIsNecro) return 1f
        for (nc in necros) {
            if (!nc.active || !nc.isLethal) continue
            val dx = nc.pos.x - x
            val dz = nc.pos.z - z
            if (dx * dx + dz * dz <= nc.auraRadius * nc.auraRadius) {
                return 0.56f
            }
        }
        return 1f
    }

    fun spawnKamikaze(x: Float, z: Float) {
        val k = kamikazes.firstOrNull { !it.active } ?: return
        k.active = true
        k.pos.set(x, 1.05f, z)
        k.vel.set(0f, 0f, 0f)
        k.hp = 2.4f + host.currentWave * 0.25f
        k.maxHp = k.hp
        k.radius = 0.78f
        k.telegraphTimer = 0.65f
        k.hitFlash = 0f
        k.age = 0f
        k.bobPhase = host.rng.nextFloat() * 6.28f
        k.priming = false
        k.fuseTimer = k.fuseDuration
        host.spawnTelegraph(x, z, 1.0f, 0.32f, 0.08f)
    }

    fun spawnKnight(x: Float, z: Float) {
        val kn = knights.firstOrNull { !it.active } ?: return
        kn.active = true
        kn.pos.set(x, 1.35f, z)
        kn.vel.set(0f, 0f, 0f)
        kn.hp = 16.5f + host.currentWave * 2.2f
        kn.maxHp = kn.hp
        kn.radius = 1.12f
        kn.telegraphTimer = 0.75f
        kn.hitFlash = 0f
        kn.shieldFlash = 0f
        kn.age = 0f
        kn.stepPhase = host.rng.nextFloat() * 6.28f
        kn.chargeCooldown = 2.8f
        kn.yaw = atan2(host.playerPos.x - x, host.playerPos.z - z)
        updateKnightCrystal(kn)
        host.spawnTelegraph(x, z, 0.32f, 0.85f, 1.0f)
    }

    fun spawnLeaper(x: Float, z: Float) {
        val lp = leapers.firstOrNull { !it.active } ?: return
        lp.active = true
        lp.pos.set(x, 0.95f, z)
        lp.vel.set(0f, 0f, 0f)
        lp.hp = 4.5f + host.currentWave * 0.55f
        lp.maxHp = lp.hp
        lp.radius = 0.82f
        lp.telegraphTimer = 0.65f
        lp.hitFlash = 0f
        lp.age = 0f
        lp.coilTimer = 0f
        lp.pouncing = false
        lp.pounceCooldown = 0.9f + host.rng.nextFloat() * 0.8f
        lp.yaw = atan2(host.playerPos.x - x, host.playerPos.z - z)
        host.spawnTelegraph(x, z, 0.72f, 0.22f, 1.0f)
    }

    fun spawnNecro(x: Float, z: Float, angle: Float) {
        val nc = necros.firstOrNull { !it.active } ?: return
        nc.active = true
        nc.pos.set(x, 2.65f, z)
        nc.orbitAngle = angle
        nc.orbitRadius = hypot(x, z).coerceIn(11.5f, 18.0f)
        nc.hp = 11.5f + host.currentWave * 1.1f
        nc.maxHp = nc.hp
        nc.radius = 0.95f
        nc.telegraphTimer = 0.75f
        nc.hitFlash = 0f
        nc.age = 0f
        nc.summonTimer = 2.6f + host.rng.nextFloat() * 1.2f
        nc.boltTimer = 2.2f + host.rng.nextFloat() * 0.8f
        nc.wardPulse = 0f
        nc.bobPhase = host.rng.nextFloat() * 6.28f
        host.spawnTelegraph(x, z, 0.55f, 0.16f, 0.98f)
    }

    fun spawnBoss(x: Float, z: Float, angle: Float, archetype: BossArchetype) {
        val b = bosses.firstOrNull { !it.active } ?: return
        b.active = true
        b.archetype = archetype
        b.phase = 1
        b.pos.set(x, 3.3f, z)
        b.vel.set(0f, 0f, 0f)
        b.orbitAngle = angle
        b.spinAngle = 0f
        b.eyePulse = 0f
        b.hp = 72f + host.currentWave * 16f
        b.maxHp = b.hp
        b.radius = 2.1f
        b.telegraphTimer = 1.0f
        b.hitFlash = 0f
        b.age = 0f
        b.attackTimer = 1.9f
        b.specialTimer = 4.6f
        b.slamPriming = false
        b.slamTimer = 0f
        host.spawnTelegraph(x, z, archetype.r, archetype.g, archetype.b)
        host.showBanner("BOSS: ${archetype.displayName}!", 1.35f)
        host.triggerEnrageAudio()
    }

    fun updateAll(dt: Float) {
        updateKamikazes(dt)
        updateKnights(dt)
        updateLeapers(dt)
        updateNecros(dt)
        updateBosses(dt)
    }

    private fun updateKnightCrystal(kn: KnightEntity) {
        // Back weak-point crystal sits behind the knight opposite its facing yaw
        val sinY = sin(kn.yaw)
        val cosY = cos(kn.yaw)
        kn.backCrystalWorld.set(
            kn.pos.x - sinY * 0.92f,
            kn.pos.y + 0.35f,
            kn.pos.z - cosY * 0.92f
        )
    }

    private fun updateKamikazes(dt: Float) {
        val p = host.playerPos
        for (k in kamikazes) {
            if (!k.active) continue
            k.age += dt
            k.bobPhase += dt * (if (k.priming) 18f else 8f)
            k.hitFlash = (k.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (k.telegraphTimer > 0f) {
                k.telegraphTimer -= dt
                continue
            }

            val dx = p.x - k.pos.x
            val dz = p.z - k.pos.z
            val dist = hypot(dx, dz).coerceAtLeast(0.01f)
            k.yaw = atan2(dx, dz)

            if (!k.priming) {
                val spd = 8.4f + (host.currentWave * 0.28f).coerceAtMost(2.8f)
                k.pos.x += (dx / dist) * spd * dt
                k.pos.z += (dz / dist) * spd * dt
                k.pos.y = 1.05f + sin(k.bobPhase) * 0.22f
                if (dist <= 3.7f) {
                    k.priming = true
                    k.fuseTimer = k.fuseDuration
                }
            } else {
                k.fuseTimer -= dt
                k.pos.y = 1.15f + sin(k.bobPhase) * 0.3f
                if (host.rng.nextFloat() < 0.35f) {
                    host.spawnBurst(k.pos.x, k.pos.y + 0.25f, k.pos.z, 1, 1.0f, 0.38f, 0.08f, 3.4f)
                }
                if (k.fuseTimer <= 0f) {
                    detonateKamikaze(k, killedByPlayer = false)
                }
            }
        }
    }

    private fun detonateKamikaze(k: KamikazeEntity, killedByPlayer: Boolean) {
        k.active = false
        host.addCameraShake(0.45f)
        host.playEnemyDeathAudio(k.pos.x, k.pos.y, k.pos.z, heavy = true)
        host.spawnBurst(k.pos.x, k.pos.y, k.pos.z, 26, 1.0f, 0.36f, 0.08f, 13.5f)
        host.spawnFinisher(k.pos.x, k.pos.y, k.pos.z, 1.0f, 0.36f, 0.08f, heavy = true)
        val rSq = k.blastRadius * k.blastRadius

        // Damages nearby skulls so sniping a Kamikaze creates satisfying chain blasts!
        for (sk in host.skulls1) {
            if (sk.active && sk.pos.distanceSqTo(k.pos) <= rSq) {
                sk.hp -= 3.5f
                sk.hitFlash = 1f
            }
        }
        for (sk in host.skulls2) {
            if (sk.active && sk.pos.distanceSqTo(k.pos) <= rSq) {
                sk.hp -= 3.0f
                sk.hitFlash = 1f
            }
        }

        if (!killedByPlayer && k.pos.distanceSqTo(host.playerPos) <= rSq) {
            host.onPlayerKilledBy(DeathCause.KAMIKAZE)
        }
    }

    private fun updateKnights(dt: Float) {
        val p = host.playerPos
        for (kn in knights) {
            if (!kn.active) continue
            kn.age += dt
            kn.stepPhase += dt * 4.5f
            kn.hitFlash = (kn.hitFlash - dt * 5f).coerceAtLeast(0f)
            kn.shieldFlash = (kn.shieldFlash - dt * 5f).coerceAtLeast(0f)
            if (kn.telegraphTimer > 0f) {
                kn.telegraphTimer -= dt
                updateKnightCrystal(kn)
                continue
            }

            val dx = p.x - kn.pos.x
            val dz = p.z - kn.pos.z
            val dist = hypot(dx, dz).coerceAtLeast(0.01f)
            // Turns deliberately slower than fast skulls so player can flank its back crystal!
            val desiredYaw = atan2(dx, dz)
            var diff = desiredYaw - kn.yaw
            while (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
            while (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
            kn.yaw += diff.coerceIn(-1.55f * dt, 1.55f * dt)

            val spd = 3.9f + (host.currentWave * 0.12f).coerceAtMost(1.4f)
            kn.pos.x += sin(kn.yaw) * spd * dt
            kn.pos.z += cos(kn.yaw) * spd * dt
            kn.pos.y = 1.35f + kotlin.math.abs(sin(kn.stepPhase)) * 0.12f
            updateKnightCrystal(kn)

            val hitR = kn.radius + GameConstants.PLAYER_HIT_RADIUS
            if (kn.isLethal && dist < hitR && kotlin.math.abs(p.y - kn.pos.y) < 1.8f) {
                host.onPlayerKilledBy(DeathCause.ABYSS_KNIGHT)
                return
            }
        }
    }

    private fun updateLeapers(dt: Float) {
        val p = host.playerPos
        for (lp in leapers) {
            if (!lp.active) continue
            lp.age += dt
            lp.hitFlash = (lp.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (lp.telegraphTimer > 0f) {
                lp.telegraphTimer -= dt
                continue
            }

            val dx = p.x - lp.pos.x
            val dz = p.z - lp.pos.z
            val dist = hypot(dx, dz).coerceAtLeast(0.01f)

            if (lp.pouncing) {
                lp.vel.y -= 21f * dt
                lp.pos.addScaled(lp.vel, dt)
                if (host.rng.nextFloat() < 0.55f) {
                    host.spawnBurst(lp.pos.x, lp.pos.y, lp.pos.z, 1, 0.72f, 0.22f, 1.0f, 2.2f)
                }
                if (lp.pos.y <= 0.95f) {
                    lp.pos.y = 0.95f
                    lp.vel.set(0f, 0f, 0f)
                    lp.pouncing = false
                    lp.pounceCooldown = 1.35f
                    host.spawnBurst(lp.pos.x, 0.2f, lp.pos.z, 7, 0.72f, 0.22f, 1.0f, 5.5f)
                }
            } else if (lp.coilTimer > 0f) {
                lp.coilTimer -= dt
                lp.yaw = atan2(dx, dz)
                lp.pos.y = 0.62f
                if (lp.coilTimer <= 0f) {
                    lp.pouncing = true
                    val pounceSpd = 17.8f
                    lp.vel.set((dx / dist) * pounceSpd, 6.8f, (dz / dist) * pounceSpd)
                    host.spawnBurst(lp.pos.x, lp.pos.y, lp.pos.z, 8, 0.85f, 0.25f, 1.0f, 7f)
                }
            } else {
                lp.yaw = atan2(dx, dz)
                lp.pounceCooldown -= dt
                // Strafe/stalk quickly around player
                val strafe = if ((lp.age * 1.4f).toInt() % 2 == 0) 1f else -1f
                val spd = 5.4f
                lp.pos.x += ((dx / dist) * 0.72f - (dz / dist) * 0.52f * strafe) * spd * dt
                lp.pos.z += ((dz / dist) * 0.72f + (dx / dist) * 0.52f * strafe) * spd * dt
                lp.pos.y = 0.95f + sin(lp.age * 7f) * 0.14f

                if (lp.pounceCooldown <= 0f && dist in 4.2f..15.5f) {
                    lp.coilTimer = 0.48f
                    lp.targetX = p.x
                    lp.targetZ = p.z
                }
            }

            val hitR = lp.radius + GameConstants.PLAYER_HIT_RADIUS
            if (lp.isLethal && lp.pos.distanceSqTo(p) < hitR * hitR) {
                host.onPlayerKilledBy(DeathCause.SHADOW_LEAPER)
                return
            }
        }
    }

    private fun updateNecros(dt: Float) {
        val p = host.playerPos
        for (nc in necros) {
            if (!nc.active) continue
            nc.age += dt
            nc.bobPhase += dt * 3.1f
            nc.wardPulse += dt * 2.8f
            nc.hitFlash = (nc.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (nc.telegraphTimer > 0f) {
                nc.telegraphTimer -= dt
                continue
            }

            nc.orbitAngle += 0.28f * dt
            nc.pos.x = cos(nc.orbitAngle) * nc.orbitRadius
            nc.pos.z = sin(nc.orbitAngle) * nc.orbitRadius
            nc.pos.y = 2.65f + sin(nc.bobPhase) * 0.35f
            nc.yaw = atan2(p.x - nc.pos.x, p.z - nc.pos.z)

            nc.summonTimer -= dt
            if (nc.summonTimer <= 0f) {
                nc.summonTimer = 5.4f + host.rng.nextFloat() * 1.4f
                for (i in 0 until 2) {
                    val ang = nc.yaw + (i - 0.5f) * 1.1f
                    host.spawnSkullMinion(
                        nc.pos.x + cos(ang) * 1.5f,
                        nc.pos.y,
                        nc.pos.z + sin(ang) * 1.5f,
                        isTier2 = false
                    )
                }
                host.spawnBurst(nc.pos.x, nc.pos.y, nc.pos.z, 10, 0.45f, 0.98f, 0.72f, 6.5f)
            }

            nc.boltTimer -= dt
            if (nc.boltTimer <= 0f) {
                nc.boltTimer = 3.2f
                host.spawnEnemyBolt(nc.pos.x, nc.pos.y, nc.pos.z, p.x, p.y - 0.1f, p.z, 13.8f)
            }

            val hitR = nc.radius + GameConstants.PLAYER_HIT_RADIUS
            if (nc.isLethal && nc.pos.distanceSqTo(p) < hitR * hitR) {
                host.onPlayerKilledBy(DeathCause.NECRO_PRIEST)
                return
            }
        }
    }

    private fun updateBosses(dt: Float) {
        val p = host.playerPos
        for (b in bosses) {
            if (!b.active) continue
            b.age += dt
            b.hitFlash = (b.hitFlash - dt * 5f).coerceAtLeast(0f)

            // Phase II transition at <= 50% HP
            if (b.phase == 1 && b.maxHp > 0f && (b.hp / b.maxHp) <= 0.5f) {
                b.phase = 2
                host.showBanner("${b.archetype.displayName} — FAZA II: SZAŁ!", 1.35f)
                host.addCameraShake(0.68f)
                host.triggerEnrageAudio()
                host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 34, b.archetype.r, b.archetype.g, b.archetype.b, 15f)
                host.spawnFinisher(b.pos.x, b.pos.y, b.pos.z, b.archetype.r, b.archetype.g, b.archetype.b, heavy = true)
                b.attackTimer = 0.8f
                b.specialTimer = 2.4f
            }

            val p2Mult = if (b.phase >= 2) 1.42f else 1.0f
            b.eyePulse += dt * 4.2f * p2Mult
            b.spinAngle += 0.95f * p2Mult * dt
            if (b.telegraphTimer > 0f) {
                b.telegraphTimer -= dt
                continue
            }

            // Orbit and vertical hover
            b.orbitAngle += 0.24f * p2Mult * dt
            val orbitR = when (b.archetype) {
                BossArchetype.ABYSS_COLOSSUS -> 10.5f + sin(b.age * 0.7f) * 2.5f
                else -> 13.8f + sin(b.age * 0.55f) * 2.8f
            }
            b.pos.x = cos(b.orbitAngle) * orbitR
            b.pos.z = sin(b.orbitAngle) * orbitR
            b.pos.y = 3.2f + sin(b.age * 1.6f * p2Mult) * 0.65f
            b.yaw = atan2(p.x - b.pos.x, p.z - b.pos.z)
            if (host.rng.nextFloat() < (if (b.phase >= 2) 0.45f else 0.20f)) {
                host.spawnBurst(
                    b.pos.x + (host.rng.nextFloat() - 0.5f) * 2.2f,
                    b.pos.y + (host.rng.nextFloat() - 0.5f) * 1.6f,
                    b.pos.z + (host.rng.nextFloat() - 0.5f) * 2.2f,
                    1, b.archetype.r, b.archetype.g, b.archetype.b, 2.5f
                )
            }

            // Primary volley attack
            b.attackTimer -= dt
            if (b.attackTimer <= 0f) {
                b.attackTimer = (2.35f / p2Mult)
                val halfFan = if (b.phase >= 2) 2 else 1
                val step = if (b.archetype == BossArchetype.EMBER_OVERLORD) 0.24f else 0.20f
                val baseAng = atan2(p.z - b.pos.z, p.x - b.pos.x)
                for (i in -halfFan..halfFan) {
                    val ang = baseAng + i * step
                    val tx = b.pos.x + cos(ang) * 18f
                    val tz = b.pos.z + sin(ang) * 18f
                    host.spawnEnemyBolt(
                        b.pos.x, b.pos.y, b.pos.z,
                        tx, p.y - 0.1f, tz,
                        if (b.phase >= 2) 16.5f else 14.5f
                    )
                }
                host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 12, b.archetype.r, b.archetype.g, b.archetype.b, 8f)
            }

            // Signature special attack (Radial Slam / Ring Barrage / Minion Summon)
            b.specialTimer -= dt
            if (b.specialTimer <= 0f && !b.slamPriming) {
                b.specialTimer = if (b.phase >= 2) 4.4f else 6.2f
                when (b.archetype) {
                    BossArchetype.EMBER_OVERLORD -> {
                        // 8-way radial flame ring of bolts
                        val bolts = if (b.phase >= 2) 12 else 8
                        for (i in 0 until bolts) {
                            val a = b.spinAngle + (i.toFloat() / bolts) * (2f * PI.toFloat())
                            host.spawnEnemyBolt(
                                b.pos.x, b.pos.y - 0.4f, b.pos.z,
                                b.pos.x + cos(a) * 18f, p.y - 0.15f, b.pos.z + sin(a) * 18f,
                                13.5f
                            )
                        }
                    }
                    BossArchetype.ABYSS_COLOSSUS -> {
                        // Telegraphed high-impact shockwave slam centered near player
                        b.slamPriming = true
                        b.slamTimer = 1.05f
                        b.slamX = p.x.coerceIn(-18f, 18f)
                        b.slamZ = p.z.coerceIn(-18f, 18f)
                        host.spawnTelegraph(b.slamX, b.slamZ, 1.0f, 0.2f, 0.2f)
                    }
                    BossArchetype.SWARM_ARCHLICH -> {
                        // Summon Hunter Skulls + 1 Kamikaze escort
                        val skCount = if (b.phase >= 2) 3 else 2
                        for (i in 0 until skCount) {
                            val a = b.yaw + (i - 1) * 0.9f
                            host.spawnSkullMinion(
                                b.pos.x + cos(a) * 2.1f,
                                2.6f,
                                b.pos.z + sin(a) * 2.1f,
                                isTier2 = b.phase >= 2
                            )
                        }
                        spawnKamikaze(b.pos.x * 0.85f, b.pos.z * 0.85f)
                    }
                }
            }

            if (b.slamPriming) {
                b.slamTimer -= dt
                if (b.slamTimer <= 0f) {
                    b.slamPriming = false
                    host.addCameraShake(0.7f)
                    host.spawnBurst(b.slamX, 0.4f, b.slamZ, 30, 1.0f, 0.18f, 0.22f, 14f)
                    val dx = p.x - b.slamX
                    val dz = p.z - b.slamZ
                    if (dx * dx + dz * dz <= b.slamRadius * b.slamRadius && p.y <= 3.6f) {
                        host.onPlayerKilledBy(DeathCause.ARENA_BOSS)
                        return
                    }
                }
            }

            val hitR = b.radius + GameConstants.PLAYER_HIT_RADIUS
            if (b.isLethal && b.pos.distanceSqTo(p) < hitR * hitR) {
                host.onPlayerKilledBy(DeathCause.ARENA_BOSS)
                return
            }
        }
    }

    /**
     * Swept collision checks for all 4 tactical enemy classes and Arena Bosses.
     * Returns true if the projectile [d] should despawn on impact (not piercing).
     */
    fun checkProjectileCollisions(
        d: DaggerEntity,
        consumeOrPierce: (DaggerEntity) -> Boolean
    ): Boolean {
        val ax = d.prevPos.x; val ay = d.prevPos.y; val az = d.prevPos.z
        val bx = d.pos.x; val by = d.pos.y; val bz = d.pos.z
        val extraR = d.hitRadius - 0.35f

        // 1. Wybuchowy Kamikadze
        for (k in kamikazes) {
            if (!k.active) continue
            val r = k.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, k.pos.x, k.pos.y, k.pos.z) <= r * r) {
                val wardMult = necromancerWardMultiplier(k.pos.x, k.pos.z)
                k.hp -= d.damage * wardMult
                k.hitFlash = 1.0f
                host.registerHitFeedback(k.pos.x, k.pos.y, k.pos.z, isWeak = k.priming)
                if (k.hp <= 0f) {
                    host.onTacticalEnemyKilled(EnemyKind.KAMIKAZE)
                    host.registerKillFeedback(heavy = false, hitstopSec = 0.014f, d = d)
                    detonateKamikaze(k, killedByPlayer = true)
                    host.dropGems(k.pos.x, k.pos.y, k.pos.z, 2)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        // 2. Opancerzony Rycerz Otchłani (Armored front shield vs Weak Back Crystal!)
        for (kn in knights) {
            if (!kn.active) continue
            val wardMult = necromancerWardMultiplier(kn.pos.x, kn.pos.z)
            val cRad = kn.backCrystalRadius + extraR
            val hitBackCrystal = Vec3.segmentToPointDistSq(
                ax, ay, az, bx, by, bz,
                kn.backCrystalWorld.x, kn.backCrystalWorld.y, kn.backCrystalWorld.z
            ) <= cRad * cRad

            if (hitBackCrystal) {
                kn.hp -= d.damage * 2.6f * wardMult
                kn.hitFlash = 1.0f
                host.registerHitFeedback(kn.backCrystalWorld.x, kn.backCrystalWorld.y, kn.backCrystalWorld.z, isWeak = true)
                if (kn.hp <= 0f) {
                    killKnight(kn, d)
                }
                if (consumeOrPierce(d)) return true
                continue
            }

            val r = kn.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, kn.pos.x, kn.pos.y, kn.pos.z) <= r * r) {
                // Check hit direction relative to knight's front shield facing
                val invVel = 1f / sqrt(d.vel.x * d.vel.x + d.vel.z * d.vel.z).coerceAtLeast(0.01f)
                val hitFromX = -d.vel.x * invVel
                val hitFromZ = -d.vel.z * invVel
                val knightFwdX = sin(kn.yaw)
                val knightFwdZ = cos(kn.yaw)
                val frontDot = hitFromX * knightFwdX + hitFromZ * knightFwdZ

                val dmgMult = when {
                    d.weaponKind != WeaponMode.DAGGERS -> 1.15f
                    frontDot > 0.25f -> 0.28f // Frontal armored shield deflection!
                    frontDot < -0.15f -> 2.1f // Rear strike
                    else -> 0.9f
                }
                kn.hp -= d.damage * dmgMult * wardMult
                if (dmgMult < 0.5f) {
                    kn.shieldFlash = 1.0f
                    host.registerDeflectFeedback(bx, by, bz)
                } else {
                    kn.hitFlash = 1.0f
                    host.registerHitFeedback(kn.pos.x, kn.pos.y, kn.pos.z, isWeak = dmgMult > 1.5f)
                }
                if (kn.hp <= 0f) {
                    killKnight(kn, d)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        // 3. Cień-Skoczek
        for (lp in leapers) {
            if (!lp.active) continue
            val r = lp.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, lp.pos.x, lp.pos.y, lp.pos.z) <= r * r) {
                val wardMult = necromancerWardMultiplier(lp.pos.x, lp.pos.z)
                val airborneCrit = if (lp.pouncing || lp.coilTimer > 0f) 1.55f else 1.0f
                val closeCrit = d.weaponKind == WeaponMode.DAGGERS && (d.isHoming || host.playerPos.distanceSqTo(lp.pos) <= 5.2f * 5.2f)
                lp.hp -= d.damage * airborneCrit * wardMult * (if (closeCrit && airborneCrit <= 1.05f) 1.2f else 1f)
                lp.hitFlash = 1.0f
                host.registerHitFeedback(lp.pos.x, lp.pos.y, lp.pos.z, isWeak = airborneCrit > 1.2f || closeCrit)
                if (lp.hp <= 0f) {
                    lp.active = false
                    host.onTacticalEnemyKilled(EnemyKind.SHADOW_LEAPER)
                    host.registerKillFeedback(heavy = false, hitstopSec = 0.012f, d = d)
                    host.playEnemyDeathAudio(lp.pos.x, lp.pos.y, lp.pos.z, heavy = false)
                    host.spawnBurst(lp.pos.x, lp.pos.y, lp.pos.z, 16, 0.72f, 0.22f, 1.0f, 9f)
                    host.spawnFinisher(lp.pos.x, lp.pos.y, lp.pos.z, 0.72f, 0.22f, 1.0f, heavy = false)
                    host.dropGems(lp.pos.x, lp.pos.y, lp.pos.z, 2)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        // 4. Nekro-Kapłan
        for (nc in necros) {
            if (!nc.active) continue
            val r = nc.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, nc.pos.x, nc.pos.y, nc.pos.z) <= r * r) {
                nc.hp -= d.damage
                nc.hitFlash = 1.0f
                host.registerHitFeedback(nc.pos.x, nc.pos.y, nc.pos.z, isWeak = false)
                if (nc.hp <= 0f) {
                    nc.active = false
                    host.onTacticalEnemyKilled(EnemyKind.NECRO_PRIEST)
                    host.registerKillFeedback(heavy = true, hitstopSec = 0.024f, d = d)
                    host.playEnemyDeathAudio(nc.pos.x, nc.pos.y, nc.pos.z, heavy = true)
                    host.spawnBurst(nc.pos.x, nc.pos.y, nc.pos.z, 22, 0.35f, 0.98f, 0.75f, 10.5f)
                    host.spawnFinisher(nc.pos.x, nc.pos.y, nc.pos.z, 0.35f, 0.98f, 0.75f, heavy = true)
                    host.dropGems(nc.pos.x, nc.pos.y, nc.pos.z, 3)
                    host.maybeDropPowerUp(nc.pos.x, nc.pos.y, nc.pos.z, 0.24f)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        // 5. Cykliczny Boss Areny
        for (b in bosses) {
            if (!b.active) continue
            val r = b.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, b.pos.x, b.pos.y, b.pos.z) <= r * r) {
                val wardMult = necromancerWardMultiplier(b.pos.x, b.pos.z)
                val coreCrit = b.phase >= 2 || by >= b.pos.y - 0.15f
                b.hp -= d.damage * wardMult * (if (coreCrit && b.phase == 1) 1.2f else 1f)
                b.hitFlash = 1.0f
                host.registerHitFeedback(bx, by, bz, isWeak = coreCrit)
                if (b.hp <= 0f) {
                    defeatBoss(b, d)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        return false
    }

    private fun killKnight(kn: KnightEntity, d: DaggerEntity?) {
        kn.active = false
        host.onTacticalEnemyKilled(EnemyKind.ABYSS_KNIGHT)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.028f, d = d)
        host.addCameraShake(0.45f)
        host.playEnemyDeathAudio(kn.pos.x, kn.pos.y, kn.pos.z, heavy = true)
        host.spawnBurst(kn.pos.x, kn.pos.y, kn.pos.z, 24, 0.32f, 0.85f, 1.0f, 11.5f)
        host.spawnFinisher(kn.pos.x, kn.pos.y, kn.pos.z, 0.32f, 0.85f, 1.0f, heavy = true)
        host.dropGems(kn.pos.x, kn.pos.y, kn.pos.z, 4)
        host.maybeDropPowerUp(kn.pos.x, kn.pos.y, kn.pos.z, 0.22f)
    }

    private fun defeatBoss(b: ArenaBossEntity, d: DaggerEntity?) {
        b.active = false
        b.slamPriming = false
        host.onTacticalEnemyKilled(EnemyKind.ARENA_BOSS)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.065f, d = d)
        host.addCameraShake(0.85f)
        host.playEnemyDeathAudio(b.pos.x, b.pos.y, b.pos.z, heavy = true)
        host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 44, b.archetype.r, b.archetype.g, b.archetype.b, 16f)
        host.spawnFinisher(b.pos.x, b.pos.y, b.pos.z, b.archetype.r, b.archetype.g, b.archetype.b, heavy = true)
        // Boss Defeat Reward: Gem Fountain + Homing Charges + Rank Score Bonus + Perk Draft!
        host.dropGems(b.pos.x, b.pos.y + 0.5f, b.pos.z, 14)
        host.grantHomingCharges(18)
        host.spawnPowerUp(b.pos.x, b.pos.y, b.pos.z)
        host.onBossDefeatedReward()
    }

    fun applyVoidNova(playerPos: Vec3, radiusSq: Float) {
        for (k in kamikazes) {
            if (k.active && k.pos.distanceSqTo(playerPos) < radiusSq) {
                host.onTacticalEnemyKilled(EnemyKind.KAMIKAZE)
                host.registerKillFeedback(false, 0f, null)
                detonateKamikaze(k, killedByPlayer = true)
                host.dropGems(k.pos.x, k.pos.y, k.pos.z, 2)
            }
        }
        for (kn in knights) {
            if (kn.active && kn.pos.distanceSqTo(playerPos) < radiusSq) {
                kn.hp -= 14f; kn.hitFlash = 1f
                if (kn.hp <= 0f) killKnight(kn, null)
            }
        }
        for (lp in leapers) {
            if (lp.active && lp.pos.distanceSqTo(playerPos) < radiusSq) {
                lp.active = false
                host.onTacticalEnemyKilled(EnemyKind.SHADOW_LEAPER)
                host.registerKillFeedback(false, 0f, null)
                host.spawnFinisher(lp.pos.x, lp.pos.y, lp.pos.z, 0.72f, 0.22f, 1.0f, heavy = false)
                host.dropGems(lp.pos.x, lp.pos.y, lp.pos.z, 2)
            }
        }
        for (nc in necros) {
            if (nc.active && nc.pos.distanceSqTo(playerPos) < radiusSq) {
                nc.hp -= 14f; nc.hitFlash = 1f
                if (nc.hp <= 0f) {
                    nc.active = false
                    host.onTacticalEnemyKilled(EnemyKind.NECRO_PRIEST)
                    host.registerKillFeedback(true, 0f, null)
                    host.spawnFinisher(nc.pos.x, nc.pos.y, nc.pos.z, 0.35f, 0.98f, 0.75f, heavy = true)
                    host.dropGems(nc.pos.x, nc.pos.y, nc.pos.z, 3)
                }
            }
        }
        for (b in bosses) {
            if (b.active && b.pos.distanceSqTo(playerPos) < radiusSq) {
                b.hp -= 18f; b.hitFlash = 1f
                if (b.hp <= 0f) defeatBoss(b, null)
            }
        }
    }
}
