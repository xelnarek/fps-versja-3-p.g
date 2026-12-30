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
    fun spawnEnemyBolt(x: Float, y: Float, z: Float, tx: Float, ty: Float, tz: Float, speed: Float, isFrost: Boolean = false, isBossSpiral: Boolean = false)
    fun spawnShockwave(x: Float, z: Float, maxRadius: Float, speed: Float, r: Float, g: Float, b: Float, damage: Float = 40f, isPlayerOwned: Boolean = false)
    fun spawnLaserBeam(sx: Float, sy: Float, sz: Float, ex: Float, ey: Float, ez: Float, warnDuration: Float, r: Float, g: Float, b: Float)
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
    fun playGolemSlamAudio(x: Float, y: Float, z: Float)
    fun playLaserChargeAudio(x: Float, y: Float, z: Float)
    fun playFlankStingAudio(x: Float, y: Float, z: Float)
    fun playElementalDeathAudio(x: Float, y: Float, z: Float, affix: ElementalAffix)
    fun applyFrostToPlayer()
    fun onBossDefeatedReward()
    fun onPlayerKilledBy(cause: DeathCause)
    fun onPlayerHitFromPos(x: Float, z: Float, isExplosion: Boolean) {}
    fun onTacticalEnemyKilled(kind: EnemyKind, x: Float, y: Float, z: Float, affix: ElementalAffix)
    val enemyHpMult: Float get() = 1f
    val eliteAffixBonus: Float get() = 0f
}

/**
 * Handles updates, attacks, directional armor, ward auras, elemental affixes,
 * Runic Golems, Laser Archons, smarter flanking/dodging AI, and 3-phase Boss battles.
 */
internal class TacticalEnemySystem(private val host: TacticalCombatHost) {
    val kamikazes = Array(GameConstants.MAX_KAMIKAZE) { KamikazeEntity() }
    val knights = Array(GameConstants.MAX_KNIGHTS) { KnightEntity() }
    val leapers = Array(GameConstants.MAX_LEAPERS) { LeaperEntity() }
    val necros = Array(GameConstants.MAX_NECROS) { NecroEntity() }
    val golems = Array(GameConstants.MAX_GOLEMS) { GolemEntity() }
    val archons = Array(GameConstants.MAX_ARCHONS) { ArchonEntity() }
    val bosses = Array(GameConstants.MAX_BOSSES) { ArenaBossEntity() }

    private var lastAffix: ElementalAffix = ElementalAffix.NONE
    private var lastAffixStreak: Int = 0

    fun reset() {
        for (k in kamikazes) k.active = false
        for (kn in knights) kn.active = false
        for (lp in leapers) lp.active = false
        for (nc in necros) nc.active = false
        for (gl in golems) gl.active = false
        for (ar in archons) ar.active = false
        for (b in bosses) b.active = false
        lastAffix = ElementalAffix.NONE
        lastAffixStreak = 0
    }

    private fun rollAffix(): ElementalAffix {
        val wave = host.currentWave
        val baseChance = if (wave < 2) 0f else (0.18f + (wave - 2) * 0.08f).coerceAtMost(0.58f)
        val chance = (baseChance + host.eliteAffixBonus).coerceAtMost(0.92f)
        if (chance <= 0f || host.rng.nextFloat() > chance) return ElementalAffix.NONE
        var picked = when (host.rng.nextInt(3)) {
            0 -> ElementalAffix.FIRE
            1 -> ElementalAffix.FROST
            else -> ElementalAffix.PHANTOM
        }
        // Prevent monotonous elemental streaks (never 3 identical affixes back-to-back)
        if (picked == lastAffix && lastAffixStreak >= 2) {
            picked = when (picked) {
                ElementalAffix.FIRE -> if (host.rng.nextBoolean()) ElementalAffix.FROST else ElementalAffix.PHANTOM
                ElementalAffix.FROST -> if (host.rng.nextBoolean()) ElementalAffix.FIRE else ElementalAffix.PHANTOM
                else -> if (host.rng.nextBoolean()) ElementalAffix.FIRE else ElementalAffix.FROST
            }
            lastAffixStreak = 1
        } else if (picked == lastAffix) {
            lastAffixStreak++
        } else {
            lastAffixStreak = 1
        }
        lastAffix = picked
        return picked
    }

    private fun emitAffixSpawnSign(x: Float, y: Float, z: Float, affix: ElementalAffix) {
        if (affix == ElementalAffix.NONE) return
        host.spawnBurst(x, y, z, 8, affix.r, affix.g, affix.b, 5.2f)
    }

    private fun triggerAffixDeath(x: Float, y: Float, z: Float, affix: ElementalAffix) {
        if (affix == ElementalAffix.NONE) return
        host.playElementalDeathAudio(x, y, z, affix)
        when (affix) {
            ElementalAffix.FIRE -> {
                host.spawnBurst(x, y, z, 20, 1.0f, 0.36f, 0.08f, 11.5f)
                host.spawnShockwave(x, z, maxRadius = 5.4f, speed = 13.5f, r = 1.0f, g = 0.36f, b = 0.08f, damage = 26f, isPlayerOwned = false)
            }
            ElementalAffix.FROST -> {
                host.spawnBurst(x, y, z, 18, 0.24f, 0.88f, 1.0f, 9.5f)
                if (host.playerPos.distanceSqTo(Vec3(x, y, z)) <= 6.2f * 6.2f) {
                    host.applyFrostToPlayer()
                }
            }
            ElementalAffix.PHANTOM -> {
                host.spawnBurst(x, y, z, 16, 0.28f, 1.0f, 0.64f, 10.5f)
            }
            ElementalAffix.NONE -> Unit
        }
    }

    private fun tryPhantomBlink(e: EnemyBase, radiusLimit: Float = 18.5f) {
        if (e.affix != ElementalAffix.PHANTOM || e.aiDodgeCooldown > 0f) return
        e.aiDodgeCooldown = 3.2f
        val side = if (host.rng.nextBoolean()) 1f else -1f
        val dx = host.playerPos.x - e.pos.x
        val dz = host.playerPos.z - e.pos.z
        val dist = hypot(dx, dz).coerceAtLeast(0.1f)
        val px = (-dz / dist) * side
        val pz = (dx / dist) * side
        host.spawnBurst(e.pos.x, e.pos.y, e.pos.z, 10, 0.28f, 1.0f, 0.64f, 7f)
        e.pos.x = (e.pos.x + px * 4.2f).coerceIn(-radiusLimit, radiusLimit)
        e.pos.z = (e.pos.z + pz * 4.2f).coerceIn(-radiusLimit, radiusLimit)
        host.playElementalDeathAudio(e.pos.x, e.pos.y, e.pos.z, ElementalAffix.PHANTOM)
        host.spawnBurst(e.pos.x, e.pos.y, e.pos.z, 8, 0.28f, 1.0f, 0.64f, 6f)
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
        k.hp = (2.4f + host.currentWave * 0.25f) * host.enemyHpMult
        k.maxHp = k.hp
        k.radius = 0.78f
        k.telegraphTimer = 0.65f
        k.hitFlash = 0f
        k.age = 0f
        k.bobPhase = host.rng.nextFloat() * 6.28f
        k.priming = false
        k.fuseTimer = k.fuseDuration
        k.affix = rollAffix()
        k.strafeDir = if (host.rng.nextBoolean()) 1f else -1f
        k.aiDodgeCooldown = 0f
        host.spawnTelegraph(x, z, 1.0f, 0.32f, 0.08f)
        emitAffixSpawnSign(x, 1.2f, z, k.affix)
    }

    fun spawnKnight(x: Float, z: Float) {
        val kn = knights.firstOrNull { !it.active } ?: return
        kn.active = true
        kn.pos.set(x, 1.35f, z)
        kn.vel.set(0f, 0f, 0f)
        kn.hp = (16.5f + host.currentWave * 2.2f) * host.enemyHpMult
        kn.maxHp = kn.hp
        kn.radius = 1.12f
        kn.telegraphTimer = 0.75f
        kn.hitFlash = 0f
        kn.shieldFlash = 0f
        kn.age = 0f
        kn.stepPhase = host.rng.nextFloat() * 6.28f
        kn.chargeCooldown = 2.8f
        kn.yaw = atan2(host.playerPos.x - x, host.playerPos.z - z)
        kn.affix = rollAffix()
        kn.strafeDir = if (host.rng.nextBoolean()) 1f else -1f
        kn.aiDodgeCooldown = 0f
        updateKnightCrystal(kn)
        host.spawnTelegraph(x, z, 0.32f, 0.85f, 1.0f)
        emitAffixSpawnSign(x, 1.6f, z, kn.affix)
    }

    fun spawnLeaper(x: Float, z: Float) {
        val lp = leapers.firstOrNull { !it.active } ?: return
        lp.active = true
        lp.pos.set(x, 0.95f, z)
        lp.vel.set(0f, 0f, 0f)
        lp.hp = (4.5f + host.currentWave * 0.55f) * host.enemyHpMult
        lp.maxHp = lp.hp
        lp.radius = 0.82f
        lp.telegraphTimer = 0.65f
        lp.hitFlash = 0f
        lp.age = 0f
        lp.coilTimer = 0f
        lp.pouncing = false
        lp.pounceCooldown = 0.9f + host.rng.nextFloat() * 0.8f
        lp.yaw = atan2(host.playerPos.x - x, host.playerPos.z - z)
        lp.affix = rollAffix()
        lp.strafeDir = if (host.rng.nextBoolean()) 1f else -1f
        lp.aiDodgeCooldown = 0.6f
        host.spawnTelegraph(x, z, 0.72f, 0.22f, 1.0f)
        emitAffixSpawnSign(x, 1.1f, z, lp.affix)
    }

    fun spawnNecro(x: Float, z: Float, angle: Float) {
        val nc = necros.firstOrNull { !it.active } ?: return
        nc.active = true
        nc.pos.set(x, 2.65f, z)
        nc.orbitAngle = angle
        nc.orbitRadius = hypot(x, z).coerceIn(11.5f, 18.0f)
        nc.hp = (11.5f + host.currentWave * 1.1f) * host.enemyHpMult
        nc.maxHp = nc.hp
        nc.radius = 0.95f
        nc.telegraphTimer = 0.75f
        nc.hitFlash = 0f
        nc.age = 0f
        nc.summonTimer = 2.6f + host.rng.nextFloat() * 1.2f
        nc.boltTimer = 2.2f + host.rng.nextFloat() * 0.8f
        nc.wardPulse = 0f
        nc.bobPhase = host.rng.nextFloat() * 6.28f
        nc.affix = rollAffix()
        nc.aiDodgeCooldown = 0f
        host.spawnTelegraph(x, z, 0.55f, 0.16f, 0.98f)
        emitAffixSpawnSign(x, 2.7f, z, nc.affix)
    }

    fun spawnGolem(x: Float, z: Float) {
        val gl = golems.firstOrNull { !it.active } ?: return
        gl.active = true
        gl.pos.set(x, 1.65f, z)
        gl.vel.set(0f, 0f, 0f)
        gl.hp = (26f + host.currentWave * 3.4f) * host.enemyHpMult
        gl.maxHp = gl.hp
        gl.radius = 1.45f
        gl.telegraphTimer = 0.95f
        gl.hitFlash = 0f
        gl.age = 0f
        gl.stepPhase = host.rng.nextFloat() * 6.28f
        gl.slabAngle = 0f
        gl.slamCooldown = 3.2f
        gl.slamPriming = false
        gl.slamTimer = 0f
        gl.affix = rollAffix()
        gl.aiDodgeCooldown = 0f
        gl.coreWorld.set(x, 1.95f, z)
        host.spawnTelegraph(x, z, 1.0f, 0.62f, 0.16f)
        emitAffixSpawnSign(x, 2.1f, z, gl.affix)
    }

    fun spawnArchon(x: Float, z: Float, angle: Float) {
        val ar = archons.firstOrNull { !it.active } ?: return
        ar.active = true
        ar.pos.set(x, 3.1f, z)
        ar.orbitAngle = angle
        ar.orbitRadius = hypot(x, z).coerceIn(13.0f, 19.2f)
        ar.hp = (10.5f + host.currentWave * 1.4f) * host.enemyHpMult
        ar.maxHp = ar.hp
        ar.radius = 0.98f
        ar.telegraphTimer = 0.78f
        ar.hitFlash = 0f
        ar.age = 0f
        ar.bobPhase = host.rng.nextFloat() * 6.28f
        ar.aimCooldown = 2.1f + host.rng.nextFloat() * 0.9f
        ar.chargingBeam = false
        ar.chargeTimer = 0f
        ar.wingAngle = 0f
        ar.affix = rollAffix()
        ar.strafeDir = if (host.rng.nextBoolean()) 1f else -1f
        ar.aiDodgeCooldown = 0.8f
        host.spawnTelegraph(x, z, 1.0f, 0.22f, 0.76f)
        emitAffixSpawnSign(x, 3.1f, z, ar.affix)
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
        b.hp = (88f + host.currentWave * 18f) * host.enemyHpMult
        b.maxHp = b.hp
        b.radius = 2.1f
        b.telegraphTimer = 1.0f
        b.hitFlash = 0f
        b.age = 0f
        b.attackTimer = 1.9f
        b.specialTimer = 4.6f
        b.spiralTimer = 3.8f
        b.beamTimer = 6.2f
        b.shieldPulse = 0f
        b.slamPriming = false
        b.slamTimer = 0f
        b.affix = ElementalAffix.NONE
        host.spawnTelegraph(x, z, archetype.r, archetype.g, archetype.b)
        host.showBanner("BOSS: ${archetype.displayName}!", 1.35f)
        host.triggerEnrageAudio()
    }

    fun updateAll(dt: Float) {
        updateKamikazes(dt)
        updateKnights(dt)
        updateLeapers(dt)
        updateNecros(dt)
        updateGolems(dt)
        updateArchons(dt)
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
            host.onPlayerHitFromPos(k.pos.x, k.pos.z, isExplosion = true)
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
                host.onPlayerHitFromPos(kn.pos.x, kn.pos.z, isExplosion = false)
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
                    host.playFlankStingAudio(lp.pos.x, lp.pos.y, lp.pos.z)
                }
            }

            // Apply quick sidestep dodge & decrement cooldown
            if (lp.aiDodgeCooldown > 0f) lp.aiDodgeCooldown = (lp.aiDodgeCooldown - dt).coerceAtLeast(0f)
            lp.pos.x += lp.aiDodgeVelX * dt
            lp.pos.z += lp.aiDodgeVelZ * dt
            lp.aiDodgeVelX *= (1f - dt * 6f).coerceAtLeast(0f)
            lp.aiDodgeVelZ *= (1f - dt * 6f).coerceAtLeast(0f)

            val hitR = lp.radius + GameConstants.PLAYER_HIT_RADIUS
            if (lp.isLethal && lp.pos.distanceSqTo(p) < hitR * hitR) {
                if (lp.affix == ElementalAffix.FROST) host.applyFrostToPlayer()
                host.onPlayerHitFromPos(lp.pos.x, lp.pos.z, isExplosion = false)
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
                host.spawnEnemyBolt(nc.pos.x, nc.pos.y, nc.pos.z, p.x, p.y - 0.1f, p.z, 13.8f, isFrost = nc.affix == ElementalAffix.FROST)
            }

            val hitR = nc.radius + GameConstants.PLAYER_HIT_RADIUS
            if (nc.isLethal && nc.pos.distanceSqTo(p) < hitR * hitR) {
                host.onPlayerHitFromPos(nc.pos.x, nc.pos.z, isExplosion = false)
                host.onPlayerKilledBy(DeathCause.NECRO_PRIEST)
                return
            }
        }
    }

    private fun updateGolems(dt: Float) {
        val p = host.playerPos
        for (gl in golems) {
            if (!gl.active) continue
            gl.age += dt
            gl.slabAngle += dt * (if (gl.slamPriming) 4.2f else 1.55f)
            gl.hitFlash = (gl.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (gl.aiDodgeCooldown > 0f) gl.aiDodgeCooldown -= dt
            if (gl.telegraphTimer > 0f) {
                gl.telegraphTimer -= dt
                continue
            }

            val dx = p.x - gl.pos.x
            val dz = p.z - gl.pos.z
            val dist = hypot(dx, dz).coerceAtLeast(0.01f)
            gl.yaw = atan2(dx, dz)

            if (gl.slamPriming) {
                gl.slamTimer -= dt
                gl.pos.y = 1.65f + sin((0.8f - gl.slamTimer).coerceAtLeast(0f) * 3.8f) * 0.5f
                if (gl.slamTimer <= 0f) {
                    gl.slamPriming = false
                    gl.pos.y = 1.65f
                    gl.slamCooldown = 3.9f
                    host.playGolemSlamAudio(gl.pos.x, gl.pos.y, gl.pos.z)
                    host.addCameraShake(0.48f)
                    host.spawnBurst(gl.pos.x, 0.35f, gl.pos.z, 22, 1.0f, 0.62f, 0.16f, 11f)
                    host.spawnShockwave(
                        gl.pos.x, gl.pos.z,
                        maxRadius = 11.5f, speed = 10.5f,
                        r = 1.0f, g = 0.62f, b = 0.16f,
                        damage = 36f, isPlayerOwned = false
                    )
                }
            } else {
                val speed = 2.65f + (host.currentWave * 0.08f).coerceAtMost(0.9f)
                gl.stepPhase += dt * 4.5f
                gl.pos.x += (dx / dist) * speed * dt
                gl.pos.z += (dz / dist) * speed * dt
                gl.pos.y = 1.65f + kotlin.math.abs(sin(gl.stepPhase)) * 0.18f
                gl.slamCooldown -= dt
                if (gl.slamCooldown <= 0f && dist <= 13.5f) {
                    gl.slamPriming = true
                    gl.slamTimer = 0.85f
                    host.spawnTelegraph(gl.pos.x, gl.pos.z, 1.0f, 0.62f, 0.16f)
                }
            }
            // Weak glowing core hovers at chest height
            gl.coreWorld.set(gl.pos.x + sin(gl.yaw) * 0.65f, gl.pos.y + 0.25f, gl.pos.z + cos(gl.yaw) * 0.65f)

            val hitR = gl.radius + GameConstants.PLAYER_HIT_RADIUS
            if (gl.isLethal && dist < hitR && kotlin.math.abs(p.y - gl.pos.y) < 2.2f) {
                host.onPlayerHitFromPos(gl.pos.x, gl.pos.z, isExplosion = true)
                host.onPlayerKilledBy(DeathCause.RUNIC_GOLEM)
                return
            }
        }
    }

    private fun updateArchons(dt: Float) {
        val p = host.playerPos
        for (ar in archons) {
            if (!ar.active) continue
            ar.age += dt
            ar.bobPhase += dt * 2.8f
            ar.wingAngle += dt * (if (ar.chargingBeam) 6.5f else 2.2f)
            ar.hitFlash = (ar.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (ar.aiDodgeCooldown > 0f) ar.aiDodgeCooldown -= dt
            if (ar.telegraphTimer > 0f) {
                ar.telegraphTimer -= dt
                continue
            }

            // Smart kiting & sidestep strafe
            ar.orbitAngle += (if (ar.chargingBeam) 0.08f else 0.34f) * ar.strafeDir * dt
            ar.pos.x = cos(ar.orbitAngle) * ar.orbitRadius + ar.aiDodgeVelX * dt
            ar.pos.z = sin(ar.orbitAngle) * ar.orbitRadius + ar.aiDodgeVelZ * dt
            ar.aiDodgeVelX *= (1f - dt * 5f).coerceAtLeast(0f)
            ar.aiDodgeVelZ *= (1f - dt * 5f).coerceAtLeast(0f)
            ar.pos.y = 3.1f + sin(ar.bobPhase) * 0.45f
            ar.yaw = atan2(p.x - ar.pos.x, p.z - ar.pos.z)

            if (ar.chargingBeam) {
                ar.chargeTimer -= dt
                if (ar.chargeTimer <= 0f) {
                    ar.chargingBeam = false
                    ar.aimCooldown = 3.4f + host.rng.nextFloat() * 0.8f
                }
            } else {
                ar.aimCooldown -= dt
                if (ar.aimCooldown <= 0f) {
                    ar.chargingBeam = true
                    ar.chargeTimer = 1.25f
                    ar.targetX = p.x
                    ar.targetY = p.y - 0.15f
                    ar.targetZ = p.z
                    host.playLaserChargeAudio(ar.pos.x, ar.pos.y, ar.pos.z)
                    host.playFlankStingAudio(ar.pos.x, ar.pos.y, ar.pos.z)
                    host.spawnLaserBeam(
                        ar.pos.x, ar.pos.y, ar.pos.z,
                        ar.targetX, ar.targetY, ar.targetZ,
                        warnDuration = 0.88f,
                        r = 1.0f, g = 0.22f, b = 0.76f
                    )
                }
            }

            val hitR = ar.radius + GameConstants.PLAYER_HIT_RADIUS
            if (ar.isLethal && ar.pos.distanceSqTo(p) < hitR * hitR) {
                host.onPlayerHitFromPos(ar.pos.x, ar.pos.z, isExplosion = false)
                host.onPlayerKilledBy(DeathCause.LASER_ARCHON)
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
            b.shieldPulse += dt * 3.0f

            val hpRatio = if (b.maxHp > 0f) b.hp / b.maxHp else 0f
            // 3-Phase Boss Progression: Phase II (<66% HP), Phase III Apoteoza (<33% HP)
            if (b.phase == 1 && hpRatio <= 0.66f) {
                b.phase = 2
                host.showBanner("${b.archetype.displayName} — FAZA II: SZAŁ!", 1.35f)
                host.addCameraShake(0.68f)
                host.triggerEnrageAudio()
                host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 34, b.archetype.r, b.archetype.g, b.archetype.b, 15f)
                host.spawnShockwave(b.pos.x, b.pos.z, 19f, 12.5f, b.archetype.r, b.archetype.g, b.archetype.b, 38f, isPlayerOwned = false)
                b.attackTimer = 0.8f
                b.specialTimer = 2.0f
            } else if (b.phase == 2 && hpRatio <= 0.33f) {
                b.phase = 3
                host.showBanner("${b.archetype.displayName} — FAZA III: APOTEOZA!", 1.45f)
                host.addCameraShake(0.85f)
                host.triggerEnrageAudio()
                host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 42, 1.0f, 0.22f, 0.76f, 17f)
                host.spawnShockwave(b.pos.x, b.pos.z, 22f, 14f, 1.0f, 0.22f, 0.76f, 44f, isPlayerOwned = false)
                b.beamTimer = 1.6f
                b.spiralTimer = 0.9f
            }

            val phaseMult = when (b.phase) {
                3 -> 1.68f
                2 -> 1.36f
                else -> 1.0f
            }
            b.eyePulse += dt * 4.2f * phaseMult
            b.spinAngle += 0.95f * phaseMult * dt
            if (b.telegraphTimer > 0f) {
                b.telegraphTimer -= dt
                continue
            }

            // Orbit and vertical hover
            b.orbitAngle += 0.24f * phaseMult * dt
            val orbitR = when (b.archetype) {
                BossArchetype.ABYSS_COLOSSUS -> 10.5f + sin(b.age * 0.7f) * 2.5f
                else -> 13.8f + sin(b.age * 0.55f) * 2.8f
            }
            b.pos.x = cos(b.orbitAngle) * orbitR
            b.pos.z = sin(b.orbitAngle) * orbitR
            b.pos.y = 3.2f + sin(b.age * 1.6f * phaseMult) * 0.65f
            b.yaw = atan2(p.x - b.pos.x, p.z - b.pos.z)
            if (host.rng.nextFloat() < (if (b.phase >= 2) 0.48f else 0.20f)) {
                host.spawnBurst(
                    b.pos.x + (host.rng.nextFloat() - 0.5f) * 2.4f,
                    b.pos.y + (host.rng.nextFloat() - 0.5f) * 1.8f,
                    b.pos.z + (host.rng.nextFloat() - 0.5f) * 2.4f,
                    1, b.archetype.r, b.archetype.g, b.archetype.b, 2.5f
                )
            }

            // Primary volley attack
            b.attackTimer -= dt
            if (b.attackTimer <= 0f) {
                b.attackTimer = (2.35f / phaseMult)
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
                        if (b.phase >= 3) 18.0f else if (b.phase >= 2) 16.2f else 14.5f,
                        isBossSpiral = b.phase >= 3
                    )
                }
                host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 12, b.archetype.r, b.archetype.g, b.archetype.b, 8f)
            }

            // Phase II+ expanding radial shockwave + spiral barrage
            if (b.phase >= 2) {
                b.spiralTimer -= dt
                if (b.spiralTimer <= 0f) {
                    b.spiralTimer = if (b.phase >= 3) 2.2f else 3.4f
                    val bolts = if (b.phase >= 3) 14 else 10
                    for (i in 0 until bolts) {
                        val a = b.spinAngle * 1.4f + (i.toFloat() / bolts) * (2f * PI.toFloat())
                        host.spawnEnemyBolt(
                            b.pos.x, b.pos.y - 0.35f, b.pos.z,
                            b.pos.x + cos(a) * 20f, p.y - 0.12f, b.pos.z + sin(a) * 20f,
                            13.0f,
                            isBossSpiral = true
                        )
                    }
                }
            }

            // Phase III piercing laser beam attack
            if (b.phase >= 3) {
                b.beamTimer -= dt
                if (b.beamTimer <= 0f) {
                    b.beamTimer = 4.6f
                    host.playLaserChargeAudio(b.pos.x, b.pos.y, b.pos.z)
                    host.spawnLaserBeam(
                        b.pos.x, b.pos.y + 0.4f, b.pos.z,
                        p.x, p.y - 0.1f, p.z,
                        warnDuration = 0.92f,
                        r = b.archetype.r, g = b.archetype.g, b = b.archetype.b
                    )
                }
            }

            // Signature special attack (Radial Shockwave / Slam / Minion Summon)
            b.specialTimer -= dt
            if (b.specialTimer <= 0f && !b.slamPriming) {
                b.specialTimer = if (b.phase >= 3) 3.8f else if (b.phase >= 2) 4.6f else 6.2f
                when (b.archetype) {
                    BossArchetype.EMBER_OVERLORD -> {
                        val bolts = if (b.phase >= 2) 12 else 8
                        for (i in 0 until bolts) {
                            val a = b.spinAngle + (i.toFloat() / bolts) * (2f * PI.toFloat())
                            host.spawnEnemyBolt(
                                b.pos.x, b.pos.y - 0.4f, b.pos.z,
                                b.pos.x + cos(a) * 18f, p.y - 0.15f, b.pos.z + sin(a) * 18f,
                                13.5f
                            )
                        }
                        if (b.phase >= 2) {
                            host.spawnShockwave(b.pos.x, b.pos.z, 18f, 11.8f, 1.0f, 0.36f, 0.08f, 34f, false)
                        }
                    }
                    BossArchetype.ABYSS_COLOSSUS -> {
                        b.slamPriming = true
                        b.slamTimer = 1.05f
                        b.slamX = p.x.coerceIn(-18f, 18f)
                        b.slamZ = p.z.coerceIn(-18f, 18f)
                        host.spawnTelegraph(b.slamX, b.slamZ, 1.0f, 0.2f, 0.2f)
                    }
                    BossArchetype.SWARM_ARCHLICH -> {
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
                    host.playGolemSlamAudio(b.slamX, 0.4f, b.slamZ)
                    host.spawnBurst(b.slamX, 0.4f, b.slamZ, 30, 1.0f, 0.18f, 0.22f, 14f)
                    host.spawnShockwave(b.slamX, b.slamZ, 14f, 12.5f, 1.0f, 0.2f, 0.22f, 40f, false)
                    val dx = p.x - b.slamX
                    val dz = p.z - b.slamZ
                    if (dx * dx + dz * dz <= b.slamRadius * b.slamRadius && p.y <= 3.6f) {
                        host.onPlayerHitFromPos(b.slamX, b.slamZ, isExplosion = true)
                        host.onPlayerKilledBy(DeathCause.ARENA_BOSS)
                        return
                    }
                }
            }

            val hitR = b.radius + GameConstants.PLAYER_HIT_RADIUS
            if (b.isLethal && b.pos.distanceSqTo(p) < hitR * hitR) {
                host.onPlayerHitFromPos(b.pos.x, b.pos.z, isExplosion = false)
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
                    host.onTacticalEnemyKilled(EnemyKind.KAMIKAZE, k.pos.x, k.pos.y, k.pos.z, k.affix)
                    triggerAffixDeath(k.pos.x, k.pos.y, k.pos.z, k.affix)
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
                val invVel = 1f / sqrt(d.vel.x * d.vel.x + d.vel.z * d.vel.z).coerceAtLeast(0.01f)
                val hitFromX = -d.vel.x * invVel
                val hitFromZ = -d.vel.z * invVel
                val knightFwdX = sin(kn.yaw)
                val knightFwdZ = cos(kn.yaw)
                val frontDot = hitFromX * knightFwdX + hitFromZ * knightFwdZ

                val dmgMult = when {
                    d.weaponKind != WeaponMode.DAGGERS -> 1.15f
                    frontDot > 0.25f -> 0.28f
                    frontDot < -0.15f -> 2.1f
                    else -> 0.9f
                }
                kn.hp -= d.damage * dmgMult * wardMult
                if (dmgMult < 0.5f) {
                    kn.shieldFlash = 1.0f
                    host.registerDeflectFeedback(bx, by, bz)
                } else {
                    kn.hitFlash = 1.0f
                    tryPhantomBlink(kn)
                    host.registerHitFeedback(kn.pos.x, kn.pos.y, kn.pos.z, isWeak = dmgMult > 1.5f)
                }
                if (kn.hp <= 0f) {
                    killKnight(kn, d)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        // 3. Cień-Skoczek (with smart sidestep dodge)
        for (lp in leapers) {
            if (!lp.active) continue
            val r = lp.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, lp.pos.x, lp.pos.y, lp.pos.z) <= r * r) {
                val wardMult = necromancerWardMultiplier(lp.pos.x, lp.pos.z)
                val airborneCrit = if (lp.pouncing || lp.coilTimer > 0f) 1.55f else 1.0f
                val closeCrit = d.weaponKind == WeaponMode.DAGGERS && (d.isHoming || host.playerPos.distanceSqTo(lp.pos) <= 5.2f * 5.2f)
                lp.hp -= d.damage * airborneCrit * wardMult * (if (closeCrit && airborneCrit <= 1.05f) 1.2f else 1f)
                lp.hitFlash = 1.0f
                tryPhantomBlink(lp)
                if (lp.aiDodgeCooldown <= 0f && !lp.pouncing) {
                    lp.aiDodgeCooldown = 1.8f
                    lp.strafeDir = -lp.strafeDir
                    lp.aiDodgeVelX = (-d.vel.z) * 0.16f * lp.strafeDir
                    lp.aiDodgeVelZ = (d.vel.x) * 0.16f * lp.strafeDir
                }
                host.registerHitFeedback(lp.pos.x, lp.pos.y, lp.pos.z, isWeak = airborneCrit > 1.2f || closeCrit)
                if (lp.hp <= 0f) {
                    killLeaper(lp, d)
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
                tryPhantomBlink(nc)
                host.registerHitFeedback(nc.pos.x, nc.pos.y, nc.pos.z, isWeak = false)
                if (nc.hp <= 0f) {
                    killNecro(nc, d)
                }
                if (consumeOrPierce(d)) return true
            }
        }

        // 5. Runiczny Golem (Armor body vs glowing core weakpoint!)
        for (gl in golems) {
            if (!gl.active) continue
            val wardMult = necromancerWardMultiplier(gl.pos.x, gl.pos.z)
            val cRad = gl.coreRadius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, gl.coreWorld.x, gl.coreWorld.y, gl.coreWorld.z) <= cRad * cRad) {
                gl.hp -= d.damage * 2.2f * wardMult
                gl.hitFlash = 1.0f
                host.registerHitFeedback(gl.coreWorld.x, gl.coreWorld.y, gl.coreWorld.z, isWeak = true)
                if (gl.hp <= 0f) killGolem(gl, d)
                if (consumeOrPierce(d)) return true
                continue
            }
            val r = gl.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, gl.pos.x, gl.pos.y, gl.pos.z) <= r * r) {
                val armorMult = if (d.weaponKind == WeaponMode.DAGGERS && !d.isHoming) 0.55f else 1.0f
                gl.hp -= d.damage * armorMult * wardMult
                if (armorMult < 0.8f) host.registerDeflectFeedback(bx, by, bz)
                else {
                    gl.hitFlash = 1.0f
                    host.registerHitFeedback(gl.pos.x, gl.pos.y, gl.pos.z, isWeak = false)
                }
                if (gl.hp <= 0f) killGolem(gl, d)
                if (consumeOrPierce(d)) return true
            }
        }

        // 6. Archont Laserowy
        for (ar in archons) {
            if (!ar.active) continue
            val r = ar.radius + extraR
            if (Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, ar.pos.x, ar.pos.y, ar.pos.z) <= r * r) {
                val wardMult = necromancerWardMultiplier(ar.pos.x, ar.pos.z)
                val chargeCrit = if (ar.chargingBeam) 1.6f else 1.0f
                ar.hp -= d.damage * chargeCrit * wardMult
                ar.hitFlash = 1.0f
                tryPhantomBlink(ar)
                if (ar.aiDodgeCooldown <= 0f && !ar.chargingBeam) {
                    ar.aiDodgeCooldown = 2.0f
                    ar.strafeDir = -ar.strafeDir
                }
                host.registerHitFeedback(ar.pos.x, ar.pos.y, ar.pos.z, isWeak = ar.chargingBeam)
                if (ar.hp <= 0f) killArchon(ar, d)
                if (consumeOrPierce(d)) return true
            }
        }

        // 7. Cykliczny Boss Areny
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

    /**
     * Applies AoE explosive damage from Grenade Launcher, cluster bombs, or Necro-Blast.
     */
    fun applyExplosionDamage(cx: Float, cy: Float, cz: Float, radius: Float, damage: Float) {
        val rSq = radius * radius
        for (k in kamikazes) {
            if (k.active && k.pos.distanceSqTo(Vec3(cx, cy, cz)) <= rSq) {
                k.hp -= damage; k.hitFlash = 1f
                if (k.hp <= 0f) {
                    host.onTacticalEnemyKilled(EnemyKind.KAMIKAZE, k.pos.x, k.pos.y, k.pos.z, k.affix)
                    triggerAffixDeath(k.pos.x, k.pos.y, k.pos.z, k.affix)
                    host.registerKillFeedback(false, 0.012f, null)
                    detonateKamikaze(k, killedByPlayer = true)
                    host.dropGems(k.pos.x, k.pos.y, k.pos.z, 2)
                }
            }
        }
        for (kn in knights) {
            if (kn.active && kn.pos.distanceSqTo(Vec3(cx, cy, cz)) <= rSq) {
                kn.hp -= damage * 1.15f; kn.hitFlash = 1f
                if (kn.hp <= 0f) killKnight(kn, null)
            }
        }
        for (lp in leapers) {
            if (lp.active && lp.pos.distanceSqTo(Vec3(cx, cy, cz)) <= rSq) {
                lp.hp -= damage; lp.hitFlash = 1f
                if (lp.hp <= 0f) killLeaper(lp, null)
            }
        }
        for (nc in necros) {
            if (nc.active && nc.pos.distanceSqTo(Vec3(cx, cy, cz)) <= rSq) {
                nc.hp -= damage; nc.hitFlash = 1f
                if (nc.hp <= 0f) killNecro(nc, null)
            }
        }
        for (gl in golems) {
            if (gl.active && gl.pos.distanceSqTo(Vec3(cx, cy, cz)) <= rSq) {
                gl.hp -= damage * 1.2f; gl.hitFlash = 1f
                if (gl.hp <= 0f) killGolem(gl, null)
            }
        }
        for (ar in archons) {
            if (ar.active && ar.pos.distanceSqTo(Vec3(cx, cy, cz)) <= rSq) {
                ar.hp -= damage; ar.hitFlash = 1f
                if (ar.hp <= 0f) killArchon(ar, null)
            }
        }
        for (b in bosses) {
            if (b.active && b.pos.distanceSqTo(Vec3(cx, cy, cz)) <= (radius + b.radius) * (radius + b.radius)) {
                b.hp -= damage * 0.92f; b.hitFlash = 1f
                if (b.hp <= 0f) defeatBoss(b, null)
            }
        }
    }

    private fun killLeaper(lp: LeaperEntity, d: DaggerEntity?) {
        lp.active = false
        host.onTacticalEnemyKilled(EnemyKind.SHADOW_LEAPER, lp.pos.x, lp.pos.y, lp.pos.z, lp.affix)
        triggerAffixDeath(lp.pos.x, lp.pos.y, lp.pos.z, lp.affix)
        host.registerKillFeedback(heavy = false, hitstopSec = 0.012f, d = d)
        host.playEnemyDeathAudio(lp.pos.x, lp.pos.y, lp.pos.z, heavy = false)
        host.spawnBurst(lp.pos.x, lp.pos.y, lp.pos.z, 16, 0.72f, 0.22f, 1.0f, 9f)
        host.spawnFinisher(lp.pos.x, lp.pos.y, lp.pos.z, 0.72f, 0.22f, 1.0f, heavy = false)
        host.dropGems(lp.pos.x, lp.pos.y, lp.pos.z, 2)
    }

    private fun killNecro(nc: NecroEntity, d: DaggerEntity?) {
        nc.active = false
        host.onTacticalEnemyKilled(EnemyKind.NECRO_PRIEST, nc.pos.x, nc.pos.y, nc.pos.z, nc.affix)
        triggerAffixDeath(nc.pos.x, nc.pos.y, nc.pos.z, nc.affix)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.024f, d = d)
        host.playEnemyDeathAudio(nc.pos.x, nc.pos.y, nc.pos.z, heavy = true)
        host.spawnBurst(nc.pos.x, nc.pos.y, nc.pos.z, 22, 0.35f, 0.98f, 0.75f, 10.5f)
        host.spawnFinisher(nc.pos.x, nc.pos.y, nc.pos.z, 0.35f, 0.98f, 0.75f, heavy = true)
        host.dropGems(nc.pos.x, nc.pos.y, nc.pos.z, 3)
        host.maybeDropPowerUp(nc.pos.x, nc.pos.y, nc.pos.z, 0.24f)
    }

    private fun killKnight(kn: KnightEntity, d: DaggerEntity?) {
        kn.active = false
        host.onTacticalEnemyKilled(EnemyKind.ABYSS_KNIGHT, kn.pos.x, kn.pos.y, kn.pos.z, kn.affix)
        triggerAffixDeath(kn.pos.x, kn.pos.y, kn.pos.z, kn.affix)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.028f, d = d)
        host.addCameraShake(0.45f)
        host.playEnemyDeathAudio(kn.pos.x, kn.pos.y, kn.pos.z, heavy = true)
        host.spawnBurst(kn.pos.x, kn.pos.y, kn.pos.z, 24, 0.32f, 0.85f, 1.0f, 11.5f)
        host.spawnFinisher(kn.pos.x, kn.pos.y, kn.pos.z, 0.32f, 0.85f, 1.0f, heavy = true)
        host.dropGems(kn.pos.x, kn.pos.y, kn.pos.z, 4)
        host.maybeDropPowerUp(kn.pos.x, kn.pos.y, kn.pos.z, 0.22f)
    }

    private fun killGolem(gl: GolemEntity, d: DaggerEntity?) {
        gl.active = false
        host.onTacticalEnemyKilled(EnemyKind.RUNIC_GOLEM, gl.pos.x, gl.pos.y, gl.pos.z, gl.affix)
        triggerAffixDeath(gl.pos.x, gl.pos.y, gl.pos.z, gl.affix)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.036f, d = d)
        host.addCameraShake(0.62f)
        host.playGolemSlamAudio(gl.pos.x, gl.pos.y, gl.pos.z)
        host.spawnBurst(gl.pos.x, gl.pos.y, gl.pos.z, 30, 1.0f, 0.62f, 0.16f, 13.5f)
        host.spawnFinisher(gl.pos.x, gl.pos.y, gl.pos.z, 1.0f, 0.62f, 0.16f, heavy = true)
        host.dropGems(gl.pos.x, gl.pos.y, gl.pos.z, 5)
        host.maybeDropPowerUp(gl.pos.x, gl.pos.y, gl.pos.z, 0.30f)
    }

    private fun killArchon(ar: ArchonEntity, d: DaggerEntity?) {
        ar.active = false
        host.onTacticalEnemyKilled(EnemyKind.LASER_ARCHON, ar.pos.x, ar.pos.y, ar.pos.z, ar.affix)
        triggerAffixDeath(ar.pos.x, ar.pos.y, ar.pos.z, ar.affix)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.022f, d = d)
        host.playEnemyDeathAudio(ar.pos.x, ar.pos.y, ar.pos.z, heavy = true)
        host.spawnBurst(ar.pos.x, ar.pos.y, ar.pos.z, 22, 1.0f, 0.22f, 0.76f, 11f)
        host.spawnFinisher(ar.pos.x, ar.pos.y, ar.pos.z, 1.0f, 0.22f, 0.76f, heavy = true)
        host.dropGems(ar.pos.x, ar.pos.y, ar.pos.z, 3)
        host.maybeDropPowerUp(ar.pos.x, ar.pos.y, ar.pos.z, 0.22f)
    }

    private fun defeatBoss(b: ArenaBossEntity, d: DaggerEntity?) {
        b.active = false
        b.slamPriming = false
        host.onTacticalEnemyKilled(EnemyKind.ARENA_BOSS, b.pos.x, b.pos.y, b.pos.z, b.affix)
        host.registerKillFeedback(heavy = true, hitstopSec = 0.065f, d = d)
        host.addCameraShake(0.85f)
        host.playEnemyDeathAudio(b.pos.x, b.pos.y, b.pos.z, heavy = true)
        host.spawnBurst(b.pos.x, b.pos.y, b.pos.z, 44, b.archetype.r, b.archetype.g, b.archetype.b, 16f)
        host.spawnFinisher(b.pos.x, b.pos.y, b.pos.z, b.archetype.r, b.archetype.g, b.archetype.b, heavy = true)
        host.dropGems(b.pos.x, b.pos.y + 0.5f, b.pos.z, 14)
        host.grantHomingCharges(18)
        host.spawnPowerUp(b.pos.x, b.pos.y, b.pos.z)
        host.onBossDefeatedReward()
    }

    fun applyVoidNova(playerPos: Vec3, radiusSq: Float) {
        for (k in kamikazes) {
            if (k.active && k.pos.distanceSqTo(playerPos) < radiusSq) {
                host.onTacticalEnemyKilled(EnemyKind.KAMIKAZE, k.pos.x, k.pos.y, k.pos.z, k.affix)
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
                killLeaper(lp, null)
            }
        }
        for (nc in necros) {
            if (nc.active && nc.pos.distanceSqTo(playerPos) < radiusSq) {
                nc.hp -= 14f; nc.hitFlash = 1f
                if (nc.hp <= 0f) killNecro(nc, null)
            }
        }
        for (gl in golems) {
            if (gl.active && gl.pos.distanceSqTo(playerPos) < radiusSq) {
                gl.hp -= 16f; gl.hitFlash = 1f
                if (gl.hp <= 0f) killGolem(gl, null)
            }
        }
        for (ar in archons) {
            if (ar.active && ar.pos.distanceSqTo(playerPos) < radiusSq) {
                ar.hp -= 14f; ar.hitFlash = 1f
                if (ar.hp <= 0f) killArchon(ar, null)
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
