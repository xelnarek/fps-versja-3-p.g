package com.example.game.engine

import com.example.game.audio.GameHaptics
import com.example.game.audio.ProceduralAudioEngine
import com.example.game.data.ActivePerkEntry
import com.example.game.data.ActiveRelicBadge
import com.example.game.data.ArenaCurse
import com.example.game.data.ArenaEventType
import com.example.game.data.DamageDirectionMarker
import com.example.game.data.DeathBreakdown
import com.example.game.data.DeathReason
import com.example.game.data.Difficulty
import com.example.game.data.GameMode
import com.example.game.data.GamePhase
import com.example.game.data.GraphicsQuality
import com.example.game.data.HeroClass
import com.example.game.data.HudSnapshot
import com.example.game.data.MedalTier
import com.example.game.data.MetaUpgrade
import com.example.game.data.RadarBlip
import com.example.game.data.RelicNode
import com.example.game.data.RunRecord
import com.example.game.data.WeaponEvolutions
import com.example.game.data.computeTotalGemMultiplier
import com.example.game.data.dailyCursesForToday
import com.example.game.data.dailySeedForToday
import com.example.game.math.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Complete zero-GC simulation core for Kapi-Kluska Infernal Wave.
 * Drives player physics (Quake-style + Dagger Jump), weapon tiers, gem magnet rules,
 * enemy behaviors, swept projectile hits, SpawnDirector, and 3D spatial audio updates.
 */
class GameSimulation(
    val input: InputController,
    val audio: ProceduralAudioEngine,
    private val haptics: GameHaptics? = null,
    private val onBestTimeCandidate: (Double) -> Unit,
    private val onPhaseChanged: (GamePhase) -> Unit,
    private val onSkinUnlocked: (WeaponSkin) -> Unit = {},
    private val onBestComboCandidate: (Int) -> Unit = {},
    private val onRunFinished: (RunRecord) -> Unit = {},
    private val onAbandonRunGems: (Int) -> Unit = {}
) {
    // Public read-only pools consumed by RetroGlRenderer on the GL thread
    val daggers = Array(GameConstants.MAX_DAGGERS) { DaggerEntity() }
    val sparks = Array(GameConstants.MAX_SPARKS) { SparkEntity() }
    val gems = Array(GameConstants.MAX_GEMS) { GemEntity() }
    val squids = Array(GameConstants.MAX_SQUIDS) { SquidEntity() }
    val skulls1 = Array(GameConstants.MAX_SKULL1) { SkullEntity() }
    val skulls2 = Array(GameConstants.MAX_SKULL2) { SkullEntity().apply { isTier2 = true } }
    val centipedes = Array(GameConstants.MAX_CENTIPEDES) { CentipedeEntity() }
    val spiders = Array(GameConstants.MAX_SPIDERS) { SpiderEntity() }
    val eggs = Array(GameConstants.MAX_EGGS) { SpiderEggEntity() }
    val telegraphs = Array(GameConstants.MAX_TELEGRAPHS) { TelegraphEntity() }
    val abyssEmbers = Array(GameConstants.MAX_ABYSS_EMBERS) { AmbientEmberEntity() }
    val cultists = Array(GameConstants.MAX_CULTISTS) { CultistEntity() }
    val abominations = Array(GameConstants.MAX_ABOMINATIONS) { AbominationEntity() }
    val tendrils = Array(GameConstants.MAX_TENDRILS) { TendrilEntity() }
    val enemyBolts = Array(GameConstants.MAX_ENEMY_BOLTS) { EnemyBoltEntity() }
    val powerUps = Array(GameConstants.MAX_POWERUPS) { PowerUpEntity() }
    val grenades = Array(GameConstants.MAX_GRENADES) { GrenadeEntity() }
    val shockwaves = Array(GameConstants.MAX_SHOCKWAVES) { ShockwaveEntity() }
    val laserBeams = Array(GameConstants.MAX_LASER_BEAMS) { LaserBeamEntity() }

    private val spawnDirector = SpawnDirector()
    private val frameInput = InputController.FrameInput()
    private var rng = Random(2026)

    private val tacticalHost = object : TacticalCombatHost {
        override val playerPos: Vec3 get() = this@GameSimulation.playerPos
        override val rng: Random get() = this@GameSimulation.rng
        override val currentWave: Int get() = spawnDirector.currentWave
        override val skulls1: Array<SkullEntity> get() = this@GameSimulation.skulls1
        override val skulls2: Array<SkullEntity> get() = this@GameSimulation.skulls2

        override fun spawnTelegraph(x: Float, z: Float, r: Float, g: Float, b: Float) =
            this@GameSimulation.spawnTelegraph(x, z, r, g, b)

        override fun spawnBurst(x: Float, y: Float, z: Float, count: Int, r: Float, g: Float, b: Float, speed: Float) =
            this@GameSimulation.spawnBurst(x, y, z, count, r, g, b, speed)

        override fun spawnFinisher(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, heavy: Boolean) =
            this@GameSimulation.spawnFinisherExplosion(x, y, z, r, g, b, heavy)

        override fun spawnEnemyBolt(
            x: Float, y: Float, z: Float, tx: Float, ty: Float, tz: Float,
            speed: Float, isFrost: Boolean, isBossSpiral: Boolean
        ) = this@GameSimulation.spawnEnemyBolt(x, y, z, tx, ty, tz, speed, isFrost, isBossSpiral)

        override fun spawnShockwave(
            x: Float, z: Float, maxRadius: Float, speed: Float,
            r: Float, g: Float, b: Float, damage: Float, isPlayerOwned: Boolean
        ) = this@GameSimulation.spawnShockwave(x, z, maxRadius, speed, r, g, b, damage, isPlayerOwned)

        override fun spawnLaserBeam(
            sx: Float, sy: Float, sz: Float, ex: Float, ey: Float, ez: Float,
            warnDuration: Float, r: Float, g: Float, b: Float
        ) = this@GameSimulation.spawnLaserBeam(sx, sy, sz, ex, ey, ez, warnDuration, r, g, b)

        override fun dropGems(x: Float, y: Float, z: Float, count: Int) =
            this@GameSimulation.dropGems(x, y, z, count)

        override fun maybeDropPowerUp(x: Float, y: Float, z: Float, chance: Float) =
            this@GameSimulation.maybeDropPowerUp(x, y, z, chance)

        override fun spawnPowerUp(x: Float, y: Float, z: Float) =
            this@GameSimulation.spawnPowerUp(x, y, z)

        override fun grantHomingCharges(amount: Int) {
            if (powerTier >= 3) {
                homingCharges += amount
            } else {
                totalGemsCollected += amount / 2
            }
        }

        override fun spawnSkullMinion(x: Float, y: Float, z: Float, isTier2: Boolean) =
            spawnSkull(x, y, z, isTier2)

        override fun registerHitFeedback(wx: Float, wy: Float, wz: Float, isWeak: Boolean) {
            if (isWeak) weakPointPulse = 1.0f
            registerHit(wx, wy, wz, isWeak)
        }

        override fun registerDeflectFeedback(wx: Float, wy: Float, wz: Float) {
            audio.playEnemyDeflect(wx, wy, wz)
            spawnBurst(wx, wy, wz, 5, 0.55f, 0.85f, 1.0f, 7.2f)
        }

        override fun registerKillFeedback(heavy: Boolean, hitstopSec: Float, d: DaggerEntity?) {
            registerKill(heavy, hitstopSec)
            if (d != null) onHomingKillRefund(d)
        }

        override fun addCameraShake(amount: Float) {
            cameraShake = (cameraShake + amount).coerceAtMost(1.0f)
        }

        override fun showBanner(text: String, durationPulse: Float) {
            powerUpBanner = text
            powerUpBannerPulse = durationPulse
        }

        override fun triggerEnrageAudio() {
            audio.playEnrageSting()
            haptics?.centipedeSplit()
        }

        override fun playEnemyDeathAudio(x: Float, y: Float, z: Float, heavy: Boolean) {
            audio.playEnemyDeath(x, y, z, heavy)
            haptics?.enemyKill(heavy)
        }

        override fun playGolemSlamAudio(x: Float, y: Float, z: Float) {
            audio.playGolemSlam(x, y, z)
        }

        override fun playLaserChargeAudio(x: Float, y: Float, z: Float) {
            audio.playLaserCharge(x, y, z)
        }

        override fun playFlankStingAudio(x: Float, y: Float, z: Float) {
            audio.playFlankSting(x, y, z)
        }

        override fun playElementalDeathAudio(x: Float, y: Float, z: Float, affix: ElementalAffix) {
            val tag = when (affix) {
                ElementalAffix.FIRE -> 1
                ElementalAffix.FROST -> 2
                else -> 3
            }
            audio.playElementalBurst(x, y, z, tag)
        }

        override fun applyFrostToPlayer() {
            frostSlowRemaining = 2.4f
            powerUpBanner = "SPOWOLNIENIE MRÓZ!"
            powerUpBannerPulse = 0.72f
        }

        override fun onBossDefeatedReward() {
            healPlayer(40)
            if (activeMode == GameMode.BOSS_RUSH) {
                bossRushBreatherTimer = 3.2f
                bossRushCleared++
                powerUpBanner = "BOSS RUSH #${bossRushCleared} POKONANY! +40 PŻ · DAR"
            } else {
                powerUpBanner = "BOSS POKONANY! +500 PKT · +40 PŻ · DAR"
            }
            powerUpBannerPulse = 1.45f
            levelUpFlash = 1.0f
            audio.playLevelUpChord(powerTier)
            haptics?.levelUp()
            if (pendingPerkChoices.isEmpty()) {
                pendingPerkChoices = PerkType.entries.shuffled(rng).take(3)
                input.clearHeldStates()
            }
            emitHud()
        }

        override fun onPlayerKilledBy(cause: DeathCause) {
            triggerDeath(DeathReason.ENEMY, cause)
        }

        override fun onPlayerHitFromPos(x: Float, z: Float, isExplosion: Boolean) {
            pushDamageMarkerFromPos(x, z, isExplosion)
        }

        override val enemyHpMult: Float
            get() = activeDifficulty.enemyHpMult * (if (activeMode == GameMode.BOSS_RUSH) 1.0f + bossRushCleared * 0.16f else 1.0f)

        override val eliteAffixBonus: Float
            get() = if (ArenaCurse.ELITE_STORM in activeCurses) 0.34f else 0f

        override fun onTacticalEnemyKilled(kind: EnemyKind, x: Float, y: Float, z: Float, affix: ElementalAffix) {
            totalKills++
            when (kind) {
                EnemyKind.KAMIKAZE -> kamikazeKills++
                EnemyKind.ABYSS_KNIGHT -> knightKills++
                EnemyKind.SHADOW_LEAPER -> leaperKills++
                EnemyKind.NECRO_PRIEST -> necroKills++
                EnemyKind.RUNIC_GOLEM -> golemKills++
                EnemyKind.LASER_ARCHON -> archonKills++
                EnemyKind.ARENA_BOSS -> bossKills++
                else -> Unit
            }
            onEnemyKilledCommon(kind.name, x, y, z)
            triggerNecroBlastIfUnlocked(x, y, z)
            val catLvl = metaLevel(MetaUpgrade.EXECUTION_CATALYST)
            if (catLvl > 0 && rng.nextFloat() < catLvl * 0.15f) {
                dropGemsRaw(x, y, z, 1)
            }
        }
    }

    private val tacticalSystem = TacticalEnemySystem(tacticalHost)
    val kamikazes: Array<KamikazeEntity> get() = tacticalSystem.kamikazes
    val knights: Array<KnightEntity> get() = tacticalSystem.knights
    val leapers: Array<LeaperEntity> get() = tacticalSystem.leapers
    val necros: Array<NecroEntity> get() = tacticalSystem.necros
    val golems: Array<GolemEntity> get() = tacticalSystem.golems
    val archons: Array<ArchonEntity> get() = tacticalSystem.archons
    val bosses: Array<ArenaBossEntity> get() = tacticalSystem.bosses

    init {
        seedAbyssEmbers()
    }

    // Pre-allocated scratch vectors (zero GC)
    private val lookDir = Vec3(0f, 0f, -1f)
    private val forwardFlat = Vec3(0f, 0f, -1f)
    private val rightFlat = Vec3(1f, 0f, 0f)
    private val wishDir = Vec3()
    private val tmpVec = Vec3()
    private val tmpTarget = Vec3()
    private val muzzlePos = Vec3()

    // Player state
    val playerPos = Vec3(0f, GameConstants.PLAYER_EYE_HEIGHT, 6f)
    val playerVel = Vec3()
    var yaw = 0f
    var pitch = 0f
    private var grounded = true
    private var jumpBufferTimer = 0f
    private var coyoteTimer = 0f

    // Game loop state
    @Volatile var phase: GamePhase = GamePhase.TITLE
        private set
    var elapsedSeconds: Double = 0.0
        private set
    @Volatile var bestTimeSeconds: Double = 0.0
    private var novaFlash = 0f
    var isNewBest = false
        private set
    var deathReason = DeathReason.NONE
        private set
    var deathCause = DeathCause.NONE
        private set

    // Per-run kill breakdown
    private var totalKills = 0
    private var squidKills = 0
    private var skull1Kills = 0
    private var skull2Kills = 0
    private var centipedeKills = 0
    private var gigapedeKills = 0
    private var spiderKills = 0
    private var eggKills = 0
    private var cultistKills = 0
    private var abominationKills = 0
    private var tendrilKills = 0
    private var kamikazeKills = 0
    private var knightKills = 0
    private var leaperKills = 0
    private var necroKills = 0
    private var bossKills = 0
    private var lastAnnouncedRank = com.example.game.data.RunRank.D
    private var peakTier = 1
    private var magnetActive = false

    // Weapons, Perks & Power-Ups
    var activeWeapon = WeaponMode.DAGGERS
        private set
    private var lastSecondaryWeapon = WeaponMode.VOID_LANCE
    private val activePerks = ArrayList<PerkType>(8)
    private var pendingPerkChoices: List<PerkType> = emptyList()
    private var lastPerkWave = 1
    private var perksTaken = 0
    private var wardCharges = 0
    private var wardInvulnTimer = 0f
    private var overdriveRemaining = 0f
    private var timeRiftRemaining = 0f
    var powerUpBanner = ""
        private set
    var powerUpBannerPulse = 0f
        private set
    @Volatile var nativeResolution: Boolean = true
    @Volatile var crtFilterEnabled: Boolean = false
    @Volatile var graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH
    @Volatile var aimAssistEnabled: Boolean = true
    @Volatile var selectedMode: GameMode = GameMode.SURVIVAL
    @Volatile var selectedDifficulty: Difficulty = Difficulty.NORMAL
    @Volatile var selectedCurses: Set<ArenaCurse> = emptySet()
    @Volatile var selectedHeroClass: HeroClass = HeroClass.SHADOW_HUNTER
    @Volatile var equippedRelics: Set<String> = emptySet()
    @Volatile var relicLevels: Map<String, Int> = emptyMap()

    // Active class/relic snapshot & mobility/hazard states (zero-GC hot path)
    private var activeHeroClass: HeroClass = HeroClass.SHADOW_HUNTER
    private var activeRelics: Set<String> = emptySet()
    private val activeRelicLevelArr = IntArray(RelicNode.entries.size)
    private var resonanceActive = false
    private var resonanceTitle = ""
    private var resonancePulse = 0f
    private var necroKillCounter = 0
    private var cachedActiveRelicBadges: List<ActiveRelicBadge> = emptyList()
    private var doubleJumpAvailable = true
    private var killDashCooldown = 0f
    private var killDashPulse = 0f
    private var jumpPadCooldown = 0f
    private var lastWishMag = 0f
    private var propExplosionDepth = 0

    // Interactive arena destructibles (6 magma barrels + 4 amethyst power crystals)
    val destructibles: Array<DestructibleProp> = arrayOf(
        DestructibleProp(isBarrel = true,  homeX =  6.2f, homeZ = -11.4f),
        DestructibleProp(isBarrel = true,  homeX = -6.2f, homeZ = -11.4f),
        DestructibleProp(isBarrel = true,  homeX =  6.2f, homeZ =  11.4f),
        DestructibleProp(isBarrel = true,  homeX = -6.2f, homeZ =  11.4f),
        DestructibleProp(isBarrel = true,  homeX = -11.8f, homeZ = -5.6f),
        DestructibleProp(isBarrel = true,  homeX =  11.8f, homeZ =  5.6f),
        DestructibleProp(isBarrel = false, homeX =  0.0f, homeZ = -6.8f),
        DestructibleProp(isBarrel = false, homeX =  0.0f, homeZ =  6.8f),
        DestructibleProp(isBarrel = false, homeX = -6.8f, homeZ =  0.0f),
        DestructibleProp(isBarrel = false, homeX =  6.8f, homeZ =  0.0f)
    )

    // Shifting lava fissure hazard cycle (0=idle, 1=telegraph warning, 2=active lava)
    var lavaHazardPhase = 0
        private set
    var lavaHazardAngle = 0.785f
        private set
    var lavaHazardCross = false
        private set
    private var lavaHazardTimer = 11.0f
    private var lavaDamageTick = 0f
    private val radarScratch = ArrayList<RadarBlip>(32)

    private fun relicLv(node: RelicNode): Int =
        if (node.name in activeRelics) activeRelicLevelArr[node.ordinal] else 0

    private fun hasRelic(node: RelicNode): Boolean = relicLv(node) > 0

    // Active run mode/difficulty/curse snapshot
    private var activeMode: GameMode = GameMode.SURVIVAL
    private var activeDifficulty: Difficulty = Difficulty.NORMAL
    private var activeCurses: Set<ArenaCurse> = emptySet()
    private var bossRushBreatherTimer = 0f
    private var bossRushCleared = 0
    private var swarmCurseAccum = 0f

    // Weapon evolution & synergy telemetry
    private val weaponKillCounts = IntArray(WeaponMode.entries.size)
    private var evolvedWeaponMask = 0
    private var activeSynergyText = ""
    private var activeSynergyPulse = 0f
    private var runChronoDodges = 0
    private var runSynergyTriggers = 0
    private val runBestiaryDelta = LinkedHashMap<String, Int>()
    private var runFinishedToken = 0

    // Pre-allocated directional damage indicator arcs (zero-GC)
    private val dmgRelAngles = FloatArray(8)
    private val dmgIntensities = FloatArray(8)
    private val dmgIsExplosion = BooleanArray(8)
    private var dmgMarkerCursor = 0
    private var lastHitFromX = 0f
    private var lastHitFromZ = 0f
    private var hasLastHitPos = false

    private var golemKills = 0
    private var archonKills = 0
    private var grenadeCooldown = 0f
    private var grenadeCursor = 0
    private var shockwaveCursor = 0
    private var laserBeamCursor = 0
    private var dodgeCooldown = 0f
    private var dodgeInvulnTimer = 0f
    var chronoActiveRemaining = 0f
        private set
    private var chronoCounterRemaining = 0f
    private var bloodTideRemaining = 0f
    private var frostSlowRemaining = 0f
    var chronoFlash = 0f
        private set
    private var enemyBoltCursor = 0
    private var powerUpCursor = 0
    private var powerUpPityAccum = 0f
    val currentWave: Int get() = spawnDirector.currentWave

    // Meta-progression & Arena Events
    @Volatile private var metaLevels: Map<MetaUpgrade, Int> = emptyMap()
    private var playerMaxHp = 100
    private var playerHp = 100
    var damageFlash = 0f
        private set
    private var gemsBankedForCurrentRun = false
    private var startingBonusGems = 0
    private var lastGemsBankEarned = 0
    private var activeArenaEvent: ArenaEventType? = null
    private var arenaEventRemaining = 0f
    private var nextArenaEventTimer = 24.0f
    private var gemStormAccum = 0f

    fun setMetaUpgrades(levels: Map<MetaUpgrade, Int>) {
        metaLevels = levels
        val nextMaxHp = 100 + metaLevel(MetaUpgrade.BLOOD_VITALITY) * 25
        if (nextMaxHp != playerMaxHp) {
            if (phase == GamePhase.TITLE) {
                playerMaxHp = nextMaxHp
                playerHp = nextMaxHp
            } else if (phase == GamePhase.PLAYING || phase == GamePhase.PAUSED) {
                val delta = (nextMaxHp - playerMaxHp).coerceAtLeast(0)
                playerMaxHp = nextMaxHp
                playerHp = (playerHp + delta).coerceAtMost(playerMaxHp)
            }
            emitHud()
        }
    }

    private fun healPlayer(amount: Int) {
        if (amount <= 0 || phase != GamePhase.PLAYING) return
        playerHp = (playerHp + amount).coerceAtMost(playerMaxHp)
    }

    private fun metaLevel(upgrade: MetaUpgrade): Int =
        (metaLevels[upgrade] ?: 0).coerceIn(0, upgrade.maxLevel)

    private fun perkCount(type: PerkType): Int {
        var n = 0
        for (p in activePerks) if (p == type) n++
        return n
    }

    fun hasActivePerkChoice(): Boolean = pendingPerkChoices.isNotEmpty()

    fun getNovaFlash(): Float = novaFlash
    fun getWardCharges(): Int = wardCharges
    fun getTimeRiftRemaining(): Float = timeRiftRemaining
    fun getOverdriveRemaining(): Float = overdriveRemaining
    fun getArenaEventRemaining(): Float = arenaEventRemaining
    fun getArenaEventColor(outRgb: FloatArray): Boolean {
        val ev = activeArenaEvent ?: return false
        if (arenaEventRemaining <= 0.01f) return false
        outRgb[0] = ev.r
        outRgb[1] = ev.g
        outRgb[2] = ev.b
        return true
    }

    fun cycleWeapon() {
        val next = (activeWeapon.ordinal + 1) % WeaponMode.entries.size
        activeWeapon = WeaponMode.entries[next]
        if (activeWeapon != WeaponMode.DAGGERS) {
            lastSecondaryWeapon = activeWeapon
        }
        powerUpBanner = activeWeapon.label
        powerUpBannerPulse = 0.6f
        emitHud()
    }

    fun quickSwapWeapon() {
        activeWeapon = if (activeWeapon == WeaponMode.DAGGERS) {
            lastSecondaryWeapon
        } else {
            lastSecondaryWeapon = activeWeapon
            WeaponMode.DAGGERS
        }
        powerUpBanner = activeWeapon.label
        powerUpBannerPulse = 0.55f
        haptics?.armorHit()
        emitHud()
    }

    fun selectWeapon(index: Int) {
        if (index in WeaponMode.entries.indices) {
            val target = WeaponMode.entries[index]
            if (activeWeapon != target) {
                activeWeapon = target
                if (activeWeapon != WeaponMode.DAGGERS) {
                    lastSecondaryWeapon = activeWeapon
                }
                powerUpBanner = activeWeapon.label
                powerUpBannerPulse = 0.6f
                emitHud()
            }
        }
    }

    fun selectPerk(id: String) {
        if (pendingPerkChoices.isEmpty()) return
        val chosen = pendingPerkChoices.firstOrNull { it.name == id } ?: pendingPerkChoices.first()
        activePerks.add(chosen)
        perksTaken++
        if (chosen == PerkType.ABYSSAL_WARD) {
            wardCharges++
            healPlayer(25)
        } else {
            healPlayer(10)
        }
        pendingPerkChoices = emptyList()
        powerUpBanner = "DAR: ${chosen.title}"
        powerUpBannerPulse = 1.0f
        levelUpFlash = 0.65f
        haptics?.levelUp()
        audio.playLevelUpChord(powerTier)
        emitHud()
    }

    // Tuning pushed live from Settings
    @Volatile var lookSensitivity = 1.0f
    @Volatile var fovDegrees = 92f
    @Volatile var invertY = false
    @Volatile var autoFireTouch = false
    @Volatile var activeSkin: WeaponSkin = WeaponSkin.EMBER
    @Volatile var unlockedSkinNames: Set<String> = setOf("EMBER")
    @Volatile var weaponStyles: Map<WeaponStyleSlot, WeaponSlotStyle> = defaultWeaponStyles()
    private val slotRgbScratch = FloatArray(3)

    // Combo, alerts & threat tracking
    private var comboCount = 0
    private var comboTimer = 0f
    private var bestComboThisRun = 0
    private var incomingAlert = ""
    private var incomingAlertPulse = 0f
    private val threatScratch = ArrayList<com.example.game.data.ThreatMarker>(16)

    // Weapon & Power Progression
    var powerTier = 1
        private set
    var totalGemsCollected = 0
        private set
    var homingCharges = 0
        private set
    var unspentHomingEarnedAtTier3 = 0
        private set

    private var fireHoldTime = 0f
    private var sprayAccumulator = 0f
    private var shotgunCooldown = 0f
    private var homingCooldown = 0f
    private var gemMagnetLockout = 0f
    private var spraySpawnCounter = 0
    private var hitStreak = 0
    private var hitStreakResetTimer = 0f
    private var gemChimeCombo = 0
    private var gemChimeTimer = 0f

    // Juice / Camera / Diegetic hand timers
    var hitstopRealTimer = 0f
        private set
    var cameraShake = 0f
        private set
    var recoilKick = 0f
        private set
    var handGlowPulse = 0f
        private set
    var muzzleFlashPulse = 0f
        private set
    var levelUpFlash = 0f
        private set
    var deathFlash = 0f
        private set
    var titleOrbitAngle = 0f
        private set
    private var hitMarkerPulse = 0f
    private var weakPointPulse = 0f
    private var daggerJumpFlash = 0f
    private var isHomingTargetLocked = false
    private var shotPulse = 0f
    var critPulse = 0f
        private set
    var critSlashDir = 1f
        private set
    private var critFeedbackCooldown = 0f
    private var critVisualCooldown = 0f

    private var daggerCursor = 0
    private var sparkCursor = 0
    private var gemCursor = 0
    private var telegraphCursor = 0

    // Snapshot for UI thread (immutable values written periodically)
    @Volatile var latestHud = HudSnapshot()
        private set
    private var hudEmitTimer = 0f
    private var lastTitleEmittedBest = -1.0
    private var lastTitleEmittedSkin: WeaponSkin? = null
    private var lastTitleEmittedPhase: GamePhase? = null

    fun startNewRun() {
        if ((phase == GamePhase.PLAYING || phase == GamePhase.PAUSED) && !gemsBankedForCurrentRun) {
            val earned = (totalGemsCollected - startingBonusGems).coerceAtLeast(0) + bossKills * 5
            if (earned > 0) {
                gemsBankedForCurrentRun = true
                onAbandonRunGems(earned)
            }
        }
        resetWorld()
        phase = GamePhase.PLAYING
        audio.setPaused(false)
        onPhaseChanged(phase)
        emitHud()
    }

    fun setPaused(paused: Boolean) {
        if (paused && phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
            audio.setPaused(true)
            input.clearHeldStates()
            onPhaseChanged(phase)
            emitHud()
        } else if (!paused && phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
            audio.setPaused(false)
            input.clearHeldStates()
            onPhaseChanged(phase)
            emitHud()
        }
    }

    fun resetWorld() {
        for (d in daggers) d.active = false
        for (s in sparks) s.active = false
        for (g in gems) { g.active = false; g.claimedBySpiderIndex = -1 }
        for (sq in squids) sq.active = false
        for (sk in skulls1) sk.active = false
        for (sk in skulls2) sk.active = false
        for (c in centipedes) {
            c.active = false
            for (seg in c.segments) seg.active = false
        }
        for (sp in spiders) { sp.active = false; sp.carriedGems = 0; sp.targetGemIndex = -1 }
        for (e in eggs) e.active = false
        for (t in telegraphs) t.active = false
        for (cu in cultists) cu.active = false
        for (ab in abominations) ab.active = false
        for (td in tendrils) td.active = false
        for (eb in enemyBolts) eb.active = false
        for (pu in powerUps) pu.active = false
        for (gr in grenades) gr.active = false
        for (sw in shockwaves) sw.active = false
        for (lb in laserBeams) lb.active = false
        tacticalSystem.reset()

        powerUpPityAccum = 0f
        input.clearHeldStates()

        playerPos.set(0f, GameConstants.PLAYER_EYE_HEIGHT, 6f)
        playerVel.set(0f, 0f, 0f)
        yaw = 0f
        pitch = -0.05f
        grounded = true
        jumpBufferTimer = 0f
        coyoteTimer = 0f

        elapsedSeconds = 0.0
        isNewBest = false
        deathReason = DeathReason.NONE
        deathCause = DeathCause.NONE
        totalKills = 0
        squidKills = 0
        skull1Kills = 0
        skull2Kills = 0
        centipedeKills = 0
        gigapedeKills = 0
        spiderKills = 0
        eggKills = 0
        cultistKills = 0
        abominationKills = 0
        tendrilKills = 0
        kamikazeKills = 0
        knightKills = 0
        leaperKills = 0
        necroKills = 0
        bossKills = 0
        golemKills = 0
        archonKills = 0
        lastAnnouncedRank = com.example.game.data.RunRank.D
        peakTier = 1
        magnetActive = false

        activeHeroClass = selectedHeroClass
        activeRelics = equippedRelics
        val lvMap = relicLevels
        for (n in RelicNode.entries) {
            activeRelicLevelArr[n.ordinal] = (lvMap[n.name] ?: if (n.name in activeRelics) 1 else 0).coerceIn(0, n.maxLevel)
        }
        val resNode = RelicNode.byId(activeHeroClass.resonanceRelicId)
        resonanceActive = resNode != null && relicLv(resNode) > 0
        resonanceTitle = if (resonanceActive) activeHeroClass.resonanceTitle else ""
        resonancePulse = if (resonanceActive) 1.0f else 0f
        necroKillCounter = 0
        cachedActiveRelicBadges = buildList {
            for (n in RelicNode.entries) {
                val lv = relicLv(n)
                if (lv > 0) {
                    add(
                        ActiveRelicBadge(
                            id = n.name,
                            shortCode = n.shortCode,
                            level = lv,
                            branchHex = n.branch.accentHex,
                            isResonant = resonanceActive && n.name == activeHeroClass.resonanceRelicId
                        )
                    )
                }
            }
        }
        activeWeapon = activeHeroClass.startingWeapon
        lastSecondaryWeapon = if (activeWeapon == WeaponMode.VOID_LANCE) WeaponMode.REAPER_SCYTHE else WeaponMode.VOID_LANCE
        activePerks.clear()
        pendingPerkChoices = emptyList()
        lastPerkWave = 1
        perksTaken = 0
        val aegisLv = relicLv(RelicNode.SOUL_AEGIS)
        wardCharges = metaLevel(MetaUpgrade.SOUL_WARD) + activeHeroClass.startingWards +
            (if (aegisLv >= 3) 2 else if (aegisLv >= 1) 1 else 0)
        wardInvulnTimer = 0f
        playerMaxHp = 100 + metaLevel(MetaUpgrade.BLOOD_VITALITY) * 25 + activeHeroClass.hpBonus +
            relicLv(RelicNode.EMBER_HEART) * 20
        playerHp = playerMaxHp
        damageFlash = 0f
        doubleJumpAvailable = true
        killDashCooldown = 0f
        killDashPulse = 0f
        jumpPadCooldown = 0f
        lastWishMag = 0f
        propExplosionDepth = 0
        lavaHazardPhase = 0
        lavaHazardTimer = 11.0f
        lavaHazardCross = false
        lavaHazardAngle = 0.785f
        lavaDamageTick = 0f
        for (i in destructibles.indices) {
            val d = destructibles[i]
            d.active = true
            d.hp = d.maxHp
            d.respawnTimer = 0f
            d.hitFlash = 0f
            d.spinPhase = i * 0.9f
        }
        gemsBankedForCurrentRun = false
        overdriveRemaining = 0f
        timeRiftRemaining = 0f
        powerUpBanner = ""
        powerUpBannerPulse = 0f
        novaFlash = 0f
        grenadeCooldown = 0f
        dodgeCooldown = 0f
        dodgeInvulnTimer = 0f
        chronoActiveRemaining = 0f
        chronoCounterRemaining = 0f
        bloodTideRemaining = 0f
        frostSlowRemaining = 0f
        chronoFlash = 0f

        activeArenaEvent = null
        arenaEventRemaining = 0f
        nextArenaEventTimer = 24.0f
        gemStormAccum = 0f
        lastGemsBankEarned = 0

        // Snapshot selected mode, difficulty, curses & deterministic Daily seed
        activeMode = selectedMode
        activeDifficulty = selectedDifficulty
        activeCurses = if (activeMode == GameMode.DAILY) dailyCursesForToday() else selectedCurses
        rng = if (activeMode == GameMode.DAILY) Random(dailySeedForToday()) else Random(System.nanoTime().toInt() xor 2026)
        spawnDirector.reset(rng)
        bossRushBreatherTimer = if (activeMode == GameMode.BOSS_RUSH) 1.0f else 0f
        bossRushCleared = 0
        swarmCurseAccum = 0f

        for (i in weaponKillCounts.indices) weaponKillCounts[i] = 0
        evolvedWeaponMask = 0
        activeSynergyText = ""
        activeSynergyPulse = 0f
        runChronoDodges = 0
        runSynergyTriggers = 0
        runBestiaryDelta.clear()
        for (i in dmgIntensities.indices) dmgIntensities[i] = 0f
        hasLastHitPos = false

        startingBonusGems = metaLevel(MetaUpgrade.ARCANE_START) * 4
        totalGemsCollected = startingBonusGems
        if (totalGemsCollected >= GameConstants.TIER2_GEMS) {
            powerTier = 2
            peakTier = 2
        } else {
            powerTier = 1
        }
        homingCharges = 0
        unspentHomingEarnedAtTier3 = 0

        fireHoldTime = 0f
        sprayAccumulator = 0f
        shotgunCooldown = 0f
        homingCooldown = 0f
        gemMagnetLockout = 0f
        spraySpawnCounter = 0
        hitStreak = 0
        hitStreakResetTimer = 0f
        gemChimeCombo = 0
        gemChimeTimer = 0f

        hitstopRealTimer = 0f
        cameraShake = 0f
        recoilKick = 0f
        handGlowPulse = 0f
        muzzleFlashPulse = 0f
        levelUpFlash = 0f
        deathFlash = 0f
        hitMarkerPulse = 0f
        weakPointPulse = 0f
        daggerJumpFlash = 0f
        shotPulse = 0f
        critPulse = 0f
        critSlashDir = 1f
        critFeedbackCooldown = 0f
        critVisualCooldown = 0f
        isHomingTargetLocked = false
        comboCount = 0
        comboTimer = 0f
        bestComboThisRun = 0
        incomingAlert = ""
        incomingAlertPulse = 0f
    }

    fun step(rawDt: Float) {
        // Strict frame delta clamp so backgrounding or mobile spikes never tunnel player/bullets
        val realDt = rawDt.coerceIn(0.0005f, 0.05f)
        input.consume(frameInput)

        if (frameInput.pauseRequested) {
            if (phase == GamePhase.PLAYING) {
                setPaused(true)
                return
            } else if (phase == GamePhase.PAUSED) {
                setPaused(false)
                return
            }
        }

        if (frameInput.restartRequested) {
            if (phase == GamePhase.DEAD || phase == GamePhase.PAUSED || phase == GamePhase.PLAYING) {
                startNewRun()
                return
            }
        }

        when (phase) {
            GamePhase.TITLE -> {
                titleOrbitAngle += realDt * 0.22f
                cameraShake = 0f
                deathFlash = 0f
                updateAbyssEmbers(realDt)
                audio.updateThreatLoops(0f, 0f, 0f, 0f, 0f, 0f)
                audio.updateAmbient(0.18f, 0f)
                if (frameInput.fireJustPressed || frameInput.jumpRequested) {
                    startNewRun()
                }
                if (lastTitleEmittedPhase != GamePhase.TITLE ||
                    lastTitleEmittedBest != bestTimeSeconds ||
                    lastTitleEmittedSkin != activeSkin
                ) {
                    lastTitleEmittedPhase = GamePhase.TITLE
                    lastTitleEmittedBest = bestTimeSeconds
                    lastTitleEmittedSkin = activeSkin
                    emitHud()
                }
                return
            }
            GamePhase.PAUSED -> {
                audio.updateThreatLoops(0f, 0f, 0f, 0f, 0f, 0f)
                audio.updateAmbient(0f, 0f)
                return
            }
            GamePhase.DEAD -> {
                deathFlash = (deathFlash - realDt * 1.4f).coerceAtLeast(0f)
                cameraShake = (cameraShake - realDt * 2.5f).coerceAtLeast(0f)
                updateSparks(realDt * 0.45f)
                updateAbyssEmbers(realDt * 0.6f)
                audio.updateThreatLoops(0f, 0f, 0f, 0f, 0f, 0f)
                audio.updateAmbient(0f, 0f)
                if (frameInput.restartRequested) {
                    startNewRun()
                }
                emitHudThrottled(realDt)
                return
            }
            GamePhase.PLAYING -> Unit
        }

        // Freeze combat while the player picks a wave Perk card
        if (pendingPerkChoices.isNotEmpty()) {
            updateAbyssEmbers(realDt * 0.35f)
            audio.updateThreatLoops(0f, 0f, 0f, 0f, 0f, 0f)
            audio.updateAmbient(0.22f, 0f)
            emitHudThrottled(realDt)
            return
        }

        // Weapon switching
        if (frameInput.quickSwapWeaponRequested) {
            quickSwapWeapon()
        } else if (frameInput.cycleWeaponRequested) {
            cycleWeapon()
        } else if (frameInput.selectWeaponIndex >= 0) {
            selectWeapon(frameInput.selectWeaponIndex)
        }

        // Real-time slow-mo hitstop on Tier Level-Up (~0.24s)
        val simScale = if (hitstopRealTimer > 0f) {
            hitstopRealTimer = (hitstopRealTimer - realDt).coerceAtLeast(0f)
            0.22f
        } else {
            1.0f
        }
        val dt = realDt * simScale
        val chronoScale = if (chronoActiveRemaining > 0f) 0.34f else 1.0f
        val curseSpeedMult = if (ArenaCurse.SWIFT_FOES in activeCurses) 1.20f else 1.0f
        var enemyDt = dt * chronoScale * (if (timeRiftRemaining > 0f) 0.42f else 1.0f) *
            activeDifficulty.enemySpeedMult * curseSpeedMult
        if (activeArenaEvent == ArenaEventType.FRENZY_SWARM) {
            enemyDt *= 1.24f
        }

        elapsedSeconds += dt.toDouble()
        for (i in dmgIntensities.indices) {
            if (dmgIntensities[i] > 0f) {
                dmgIntensities[i] = (dmgIntensities[i] - realDt * 1.15f).coerceAtLeast(0f)
            }
        }
        if (activeSynergyPulse > 0f) {
            activeSynergyPulse = (activeSynergyPulse - realDt * 0.95f).coerceAtLeast(0f)
        }

        // Decay power-up, Chrono-Dodge, Blood Tide & frost timers
        if (overdriveRemaining > 0f) overdriveRemaining = (overdriveRemaining - realDt).coerceAtLeast(0f)
        if (timeRiftRemaining > 0f) timeRiftRemaining = (timeRiftRemaining - realDt).coerceAtLeast(0f)
        if (wardInvulnTimer > 0f) wardInvulnTimer = (wardInvulnTimer - realDt).coerceAtLeast(0f)
        if (dodgeCooldown > 0f) dodgeCooldown = (dodgeCooldown - realDt).coerceAtLeast(0f)
        if (dodgeInvulnTimer > 0f) dodgeInvulnTimer = (dodgeInvulnTimer - realDt).coerceAtLeast(0f)
        if (chronoActiveRemaining > 0f) chronoActiveRemaining = (chronoActiveRemaining - realDt).coerceAtLeast(0f)
        if (chronoCounterRemaining > 0f) chronoCounterRemaining = (chronoCounterRemaining - realDt).coerceAtLeast(0f)
        if (bloodTideRemaining > 0f) bloodTideRemaining = (bloodTideRemaining - realDt).coerceAtLeast(0f)
        if (frostSlowRemaining > 0f) frostSlowRemaining = (frostSlowRemaining - realDt).coerceAtLeast(0f)
        if (grenadeCooldown > 0f) grenadeCooldown = (grenadeCooldown - realDt).coerceAtLeast(0f)
        if (killDashCooldown > 0f) killDashCooldown = (killDashCooldown - realDt).coerceAtLeast(0f)
        if (jumpPadCooldown > 0f) jumpPadCooldown = (jumpPadCooldown - realDt).coerceAtLeast(0f)
        killDashPulse = (killDashPulse - realDt * 2.8f).coerceAtLeast(0f)
        resonancePulse = (resonancePulse - realDt * 1.45f).coerceAtLeast(0f)
        chronoFlash = (chronoFlash - realDt * 2.2f).coerceAtLeast(0f)
        damageFlash = (damageFlash - realDt * 2.8f).coerceAtLeast(0f)
        powerUpBannerPulse = (powerUpBannerPulse - realDt * 0.72f).coerceAtLeast(0f)
        novaFlash = (novaFlash - realDt * 2.4f).coerceAtLeast(0f)

        // Decay juice timers
        cameraShake = (cameraShake - realDt * 3.8f).coerceAtLeast(0f)
        recoilKick = (recoilKick - realDt * 8.5f).coerceAtLeast(0f)
        handGlowPulse = (handGlowPulse - realDt * 2.6f).coerceAtLeast(0f)
        muzzleFlashPulse = (muzzleFlashPulse - realDt * 14.0f).coerceAtLeast(0f)
        levelUpFlash = (levelUpFlash - realDt * 2.2f).coerceAtLeast(0f)
        hitMarkerPulse = (hitMarkerPulse - realDt * 5.2f).coerceAtLeast(0f)
        weakPointPulse = (weakPointPulse - realDt * 4.2f).coerceAtLeast(0f)
        daggerJumpFlash = (daggerJumpFlash - realDt * 3.0f).coerceAtLeast(0f)
        shotPulse = (shotPulse - realDt * 8.0f).coerceAtLeast(0f)
        critPulse = (critPulse - realDt * 5.4f).coerceAtLeast(0f)
        if (critFeedbackCooldown > 0f) critFeedbackCooldown = (critFeedbackCooldown - realDt).coerceAtLeast(0f)
        if (critVisualCooldown > 0f) critVisualCooldown = (critVisualCooldown - realDt).coerceAtLeast(0f)

        if (hitStreakResetTimer > 0f) {
            hitStreakResetTimer -= realDt
            if (hitStreakResetTimer <= 0f) hitStreak = 0
        }
        if (comboTimer > 0f) {
            comboTimer -= realDt
            if (comboTimer <= 0f) {
                comboCount = 0
                comboTimer = 0f
            }
        }
        if (gemChimeTimer > 0f) {
            gemChimeTimer -= realDt
            if (gemChimeTimer <= 0f) gemChimeCombo = 0
        }

        if (elapsedSeconds >= 60.0) {
            tryUnlockSkin(WeaponSkin.BLOODMOON)
        }

        updateCameraLook(realDt)
        updatePlayerPhysics(dt)

        if (playerPos.y < 0.25f) {
            playerPos.y = GameConstants.PLAYER_EYE_HEIGHT
            if (playerVel.y < 0f) playerVel.y = 0f
            grounded = true
            doubleJumpAvailable = true
        }

        updateWeapon(realDt, dt)
        updateArenaEvents(realDt, dt)
        if (activeMode == GameMode.BOSS_RUSH) {
            updateBossRushDirector(dt)
        } else {
            spawnDirector.update(elapsedSeconds.toFloat()) { kind, angle, dist, count ->
                spawnWaveEvent(kind, angle, dist, count)
            }
            if (ArenaCurse.SWARM_CURSE in activeCurses) {
                swarmCurseAccum += dt
                if (swarmCurseAccum >= 11.5f) {
                    swarmCurseAccum = 0f
                    val ang = rng.nextFloat() * 6.28318f
                    spawnWaveEvent(EnemyKind.SKULL1, ang, 17.5f, 3)
                }
            }
            val upcoming = spawnDirector.peekUpcoming(elapsedSeconds.toFloat(), 2.8f)
            if (upcoming.isNotEmpty()) {
                incomingAlert = upcoming
                incomingAlertPulse = (incomingAlertPulse + realDt * 4.5f).coerceAtMost(1f)
            } else {
                incomingAlertPulse = (incomingAlertPulse - realDt * 2.5f).coerceAtLeast(0f)
                if (incomingAlertPulse <= 0.01f) incomingAlert = ""
            }
            maybeOfferWavePerk()
        }

        updateTelegraphs(enemyDt)
        updateDaggers(dt)
        updateGrenades(dt)
        updateSquids(enemyDt)
        updateSkulls(skulls1, enemyDt)
        updateSkulls(skulls2, enemyDt)
        updateCentipedes(enemyDt)
        updateSpiders(enemyDt)
        updateEggs(enemyDt)
        updateCultists(enemyDt)
        updateAbominations(enemyDt)
        updateTendrils(enemyDt)
        tacticalSystem.updateAll(enemyDt)
        updateEnemyBolts(enemyDt)
        updateShockwaves(enemyDt)
        updateLaserBeams(enemyDt)
        updatePowerUps(dt)
        updateDestructiblesAndLava(dt)
        updateGems(dt)
        updateSparks(dt)
        updateAbyssEmbers(realDt)
        updateAudioSpatial()

        val liveRank = com.example.game.data.RunRank.fromScore(currentRunScore())
        if (liveRank.ordinal > lastAnnouncedRank.ordinal) {
            lastAnnouncedRank = liveRank
            if (powerUpBannerPulse < 0.25f) {
                powerUpBanner = "RANGA ${liveRank.code}: ${liveRank.title.uppercase()}"
                powerUpBannerPulse = 1.05f
            }
        }

        emitHudThrottled(realDt)
    }

    private fun updateArenaEvents(realDt: Float, dt: Float) {
        val current = activeArenaEvent
        if (current != null) {
            arenaEventRemaining = (arenaEventRemaining - realDt).coerceAtLeast(0f)
            if (current == ArenaEventType.GEM_STORM) {
                gemStormAccum += dt
                while (gemStormAccum >= 1.05f) {
                    gemStormAccum -= 1.05f
                    val ang = rng.nextFloat() * (2f * PI.toFloat())
                    val rad = 3.5f + rng.nextFloat() * 14.5f
                    val gx = cos(ang) * rad
                    val gz = sin(ang) * rad
                    dropGemsRaw(gx, 8.6f, gz, 2)
                    spawnBurst(gx, 8.6f, gz, 4, 1.0f, 0.45f, 0.14f, 4.5f)
                }
            }
            if (arenaEventRemaining <= 0f) {
                activeArenaEvent = null
                arenaEventRemaining = 0f
                nextArenaEventTimer = 26.0f + rng.nextFloat() * 8.0f
            }
        } else {
            nextArenaEventTimer -= dt
            if (nextArenaEventTimer <= 0f) {
                val chosen = ArenaEventType.entries[rng.nextInt(ArenaEventType.entries.size)]
                activeArenaEvent = chosen
                arenaEventRemaining = 14.0f
                gemStormAccum = 0f
                powerUpBanner = "WYDARZENIE: ${chosen.title}"
                powerUpBannerPulse = 1.25f
                levelUpFlash = 0.45f
                audio.playLevelUpChord(powerTier)
                haptics?.levelUp()
                if (chosen == ArenaEventType.ELDRITCH_OVERCHARGE) {
                    repeat(4) { onGemCollected() }
                    spawnImpactRing(playerPos.x, playerPos.y - 0.5f, playerPos.z, chosen.r, chosen.g, chosen.b, 0.9f, 0.34f)
                }
            }
        }
    }

    private fun maybeOfferWavePerk() {
        val wave = spawnDirector.currentWave
        if (wave > lastPerkWave && wave % 2 == 0) {
            lastPerkWave = wave
            pendingPerkChoices = PerkType.entries.shuffled(rng).take(3)
            input.clearHeldStates()
            audio.playLevelUpChord(powerTier)
            emitHud()
        }
    }

    private fun updateCameraLook(realDt: Float) {
        val sens = lookSensitivity
        val padTurnRate = 2.6f * sens
        val ySign = if (invertY) -1f else 1f
        yaw -= frameInput.lookDX * 0.011f * sens
        pitch -= frameInput.lookDY * 0.011f * sens * ySign
        yaw -= frameInput.padLookX * padTurnRate * realDt
        pitch -= frameInput.padLookY * padTurnRate * realDt * ySign
        pitch = pitch.coerceIn(-1.46f, 1.46f)

        // Subtle touch-only soft aim assist toward nearest enemy inside a tight ~10° cone
        if (aimAssistEnabled && input.lastInputWasTouch &&
            (frameInput.fireHeld || autoFireTouch || kotlin.math.abs(frameInput.lookDX) > 0.25f)
        ) {
            applySoftAimAssist(realDt)
        }

        val cosPitch = cos(pitch)
        lookDir.set(-sin(yaw) * cosPitch, sin(pitch), -cos(yaw) * cosPitch).normalize()
        forwardFlat.set(-sin(yaw), 0f, -cos(yaw)).normalize()
        rightFlat.set(cos(yaw), 0f, -sin(yaw)).normalize()

        // Muzzle slightly forward-right of camera matching the diegetic 3D right hand
        muzzlePos.set(playerPos)
            .addScaled(lookDir, 0.95f)
            .addScaled(rightFlat, 0.34f)
        muzzlePos.y -= 0.16f
    }

    private fun updatePlayerPhysics(dt: Float) {
        if (frameInput.jumpRequested) {
            jumpBufferTimer = 0.12f
        } else if (jumpBufferTimer > 0f) {
            jumpBufferTimer -= dt
        }

        if (grounded) {
            coyoteTimer = 0.085f
        } else if (coyoteTimer > 0f) {
            coyoteTimer -= dt
        }

        // Wish direction on XZ plane
        wishDir.set(
            rightFlat.x * frameInput.moveX + forwardFlat.x * frameInput.moveZ,
            0f,
            rightFlat.z * frameInput.moveX + forwardFlat.z * frameInput.moveZ
        )
        val wishMag = wishDir.length()
        if (wishMag > 1e-4f) {
            wishDir.x /= wishMag
            wishDir.z /= wishMag
        }
        val hasteBonus = metaLevel(MetaUpgrade.HASTE_RUNES) * 0.07f
        val surgeSpeed = if (activeArenaEvent == ArenaEventType.BLOOD_SURGE) 0.22f else 0f
        val tideSpeed = if (bloodTideRemaining > 0f) metaLevel(MetaUpgrade.BLOOD_TIDE) * 0.08f + 0.12f else 0f
        val relicSpeed = relicLv(RelicNode.MOMENTUM_RUNE) * 0.08f
        val frostMult = if (frostSlowRemaining > 0f) 0.62f else 1.0f
        val speedMult = (1f + perkCount(PerkType.STRAFE_PHANTOM) * 0.22f + hasteBonus + surgeSpeed + tideSpeed + activeHeroClass.speedBonus + relicSpeed) * frostMult
        val wishSpeed = wishMag.coerceAtMost(1f) * 11.4f * speedMult
        val wasGrounded = grounded
        lastWishMag = wishMag

        if (frameInput.dodgeRequested && dodgeCooldown <= 0f) {
            triggerChronoDodgeAttempt(wishMag)
        }

        if (grounded) {
            // Quake ground friction
            val speed = hypot(playerVel.x, playerVel.z)
            if (speed > 0.01f) {
                val drop = speed.coerceAtLeast(3.8f) * 7.8f * dt
                val nextSpeed = (speed - drop).coerceAtLeast(0f) / speed
                playerVel.x *= nextSpeed
                playerVel.z *= nextSpeed
            }
            // Quake ground accelerate
            accelerate(wishDir.x, wishDir.z, wishSpeed, 11.5f, dt)
        } else {
            // Authentic Quake AirAccelerate (allows air-strafing & strafe-jumping!)
            accelerate(wishDir.x, wishDir.z, wishSpeed.coerceAtMost(2.8f), 14.2f, dt)
            val gravMult = if (activeArenaEvent == ArenaEventType.LOW_GRAVITY_RIFT) 0.58f else 1.0f
            playerVel.y -= 24.0f * gravMult * dt
        }

        // Jump buffer + coyote time + Double Jump with Energy Shockwave
        if (jumpBufferTimer > 0f && coyoteTimer > 0f) {
            val jumpMult = (1f + metaLevel(MetaUpgrade.HASTE_RUNES) * 0.03f) *
                (if (activeArenaEvent == ArenaEventType.LOW_GRAVITY_RIFT) 1.12f else 1.0f)
            playerVel.y = 9.4f * jumpMult
            grounded = false
            jumpBufferTimer = 0f
            coyoteTimer = 0f
        } else if (frameInput.jumpRequested && !grounded && coyoteTimer <= 0f && doubleJumpAvailable) {
            doubleJumpAvailable = false
            jumpBufferTimer = 0f
            playerVel.y = 10.4f
            if (wishMag > 0.1f) {
                playerVel.x += wishDir.x * 2.8f
                playerVel.z += wishDir.z * 2.8f
            }
            val chaliceLv = relicLv(RelicNode.BLOOD_CHALICE)
            val reaperRes = resonanceActive && activeHeroClass == HeroClass.REAPER_KNIGHT
            val waveR = 6.2f + chaliceLv * 1.25f + (if (reaperRes) 2.2f else 0f)
            val waveDmg = 3.2f * (1f + relicLv(RelicNode.ASH_WRATH) * 0.20f)
            spawnShockwave(playerPos.x, playerPos.z, maxRadius = waveR, speed = 18.5f, r = 0.22f, g = 0.96f, b = 1.0f, damage = waveDmg, isPlayerOwned = true)
            spawnBurst(playerPos.x, playerPos.y - 1.35f, playerPos.z, 12, 0.24f, 0.96f, 1.0f, 8.2f)
            for (eb in enemyBolts) {
                if (eb.active) {
                    val dx = eb.pos.x - playerPos.x
                    val dz = eb.pos.z - playerPos.z
                    if (dx * dx + dz * dz <= waveR * waveR) eb.active = false
                }
            }
            val jumpHeal = chaliceLv * 2 + (if (activeHeroClass == HeroClass.REAPER_KNIGHT) 2 else 0) + (if (reaperRes) 3 else 0)
            if (jumpHeal > 0) {
                healPlayer(jumpHeal)
                if (reaperRes) resonancePulse = 1.0f
            }
            audio.playLevelUpChord(1)
            haptics?.dash()
        }

        playerPos.x += playerVel.x * dt
        playerPos.y += playerVel.y * dt
        playerPos.z += playerVel.z * dt

        // Arena edge containment barrier (prevents falling off the map during strafes, dashes, or jumps)
        val maxRimR = GameConstants.ARENA_RADIUS - 0.68f
        var distXZSq = playerPos.x * playerPos.x + playerPos.z * playerPos.z
        if (distXZSq > maxRimR * maxRimR) {
            val distXZ = sqrt(distXZSq).coerceAtLeast(1e-4f)
            val nx = playerPos.x / distXZ
            val nz = playerPos.z / distXZ
            playerPos.x = nx * maxRimR
            playerPos.z = nz * maxRimR
            val outwardVn = playerVel.x * nx + playerVel.z * nz
            if (outwardVn > 0f) {
                if (outwardVn > 10.5f) {
                    spawnBurst(playerPos.x, playerPos.y - 0.5f, playerPos.z, 4, 0.45f, 0.72f, 1.0f, 4.5f)
                }
                playerVel.x -= outwardVn * nx
                playerVel.z -= outwardVn * nz
            }
            distXZSq = maxRimR * maxRimR
        }

        // Arena disk floor collision
        if (playerPos.y <= GameConstants.PLAYER_EYE_HEIGHT && playerVel.y <= 0f &&
            playerPos.y >= GameConstants.PLAYER_EYE_HEIGHT - 1.55f
        ) {
            if (!wasGrounded && playerVel.y <= -5.5f) {
                spawnBurst(playerPos.x, 0.12f, playerPos.z, 5, 0.9f, 0.45f, 0.15f, 3.8f)
                spawnSmokePlume(playerPos.x, 0.16f, playerPos.z, 3, 0.35f, 0.25f, 0.22f, scale = 0.26f, speed = 2.6f)
            }
            playerPos.y = GameConstants.PLAYER_EYE_HEIGHT
            playerVel.y = 0f
            grounded = true
            doubleJumpAvailable = true
        } else if (playerPos.y > GameConstants.PLAYER_EYE_HEIGHT + 0.05f) {
            grounded = false
        }

        // Low cover pillar collisions (horizontal slide + standable top surface)
        val feetY = playerPos.y - GameConstants.PLAYER_EYE_HEIGHT
        for (p in GameConstants.ARENA_PILLARS) {
            val dx = playerPos.x - p.x
            val dz = playerPos.z - p.z
            val dSq = dx * dx + dz * dz
            val standR = p.radius + 0.35f
            if (dSq <= standR * standR && playerVel.y <= 0f &&
                feetY >= p.height - 0.55f && feetY <= p.height + 0.16f
            ) {
                playerPos.y = p.height + GameConstants.PLAYER_EYE_HEIGHT
                playerVel.y = 0f
                grounded = true
                doubleJumpAvailable = true
                continue
            }
            val blockR = p.radius + 0.54f
            if (feetY < p.height - 0.16f && dSq < blockR * blockR) {
                val dist = sqrt(dSq).coerceAtLeast(1e-4f)
                val nx = dx / dist
                val nz = dz / dist
                playerPos.x = p.x + nx * blockR
                playerPos.z = p.z + nz * blockR
                val vn = playerVel.x * nx + playerVel.z * nz
                if (vn < 0f) {
                    playerVel.x -= vn * nx
                    playerVel.z -= vn * nz
                }
            }
        }

        // Elevated sniper platforms (standable top surface at y = 3.1f)
        for (pl in GameConstants.ELEVATED_PLATFORMS) {
            val dx = kotlin.math.abs(playerPos.x - pl.x)
            val dz = kotlin.math.abs(playerPos.z - pl.z)
            if (dx <= pl.halfW + 0.25f && dz <= pl.halfD + 0.25f && playerVel.y <= 0f &&
                feetY >= pl.topY - 0.65f && feetY <= pl.topY + 0.24f
            ) {
                playerPos.y = pl.topY + GameConstants.PLAYER_EYE_HEIGHT
                playerVel.y = 0f
                grounded = true
                doubleJumpAvailable = true
                break
            }
        }

        // Jump pads launching player smoothly toward elevated platforms
        if (jumpPadCooldown <= 0f && feetY <= 0.65f) {
            for (jp in GameConstants.JUMP_PADS) {
                val dx = playerPos.x - jp.x
                val dz = playerPos.z - jp.z
                if (dx * dx + dz * dz <= jp.radius * jp.radius) {
                    playerVel.y = jp.launchVy
                    playerVel.x = playerVel.x * 0.45f + jp.pushX
                    playerVel.z = playerVel.z * 0.45f + jp.pushZ
                    grounded = false
                    doubleJumpAvailable = true
                    jumpPadCooldown = 0.55f
                    cameraShake = maxOf(cameraShake, 0.16f)
                    spawnBurst(jp.x, 0.45f, jp.z, 14, 0.22f, 0.96f, 1.0f, 8.8f)
                    audio.playLevelUpChord(2)
                    haptics?.dash()
                    break
                }
            }
        }
    }

    private fun accelerate(wx: Float, wz: Float, wishSpeed: Float, accel: Float, dt: Float) {
        val currentSpeed = playerVel.x * wx + playerVel.z * wz
        val addSpeed = wishSpeed - currentSpeed
        if (addSpeed <= 0f) return
        var accelSpeed = accel * wishSpeed * dt
        if (accelSpeed > addSpeed) accelSpeed = addSpeed
        playerVel.x += wx * accelSpeed
        playerVel.z += wz * accelSpeed
    }

    private fun updateWeapon(realDt: Float, dt: Float) {
        val surgeRate = if (activeArenaEvent == ArenaEventType.BLOOD_SURGE) 0.35f else 0f
        val tideRate = if (bloodTideRemaining > 0f) metaLevel(MetaUpgrade.BLOOD_TIDE) * 0.12f + 0.15f else 0f
        val quickMult = 1f + perkCount(PerkType.QUICKFIRE_SIGIL) * 0.30f + surgeRate + tideRate
        val overdriveMult = if (overdriveRemaining > 0f) 2.0f else 1.0f
        val overchargeCd = if (activeArenaEvent == ArenaEventType.ELDRITCH_OVERCHARGE) 1.6f else 1.0f
        val rateMult = quickMult * overdriveMult

        shotgunCooldown = (shotgunCooldown - realDt * rateMult * overchargeCd).coerceAtLeast(0f)
        homingCooldown = (homingCooldown - realDt * rateMult * overchargeCd).coerceAtLeast(0f)
        gemMagnetLockout = (gemMagnetLockout - realDt).coerceAtLeast(0f)

        // Check Homing lock status for subtle crosshair feedback
        isHomingTargetLocked = powerTier >= 3 && homingCharges > 0 && findHomingTarget(tmpTarget)

        val autoFireActive = autoFireTouch && input.lastInputWasTouch && pendingPerkChoices.isEmpty()
        val effectiveFireHeld = frameInput.fireHeld || autoFireActive
        val effectiveFireJustPressed = frameInput.fireJustPressed

        // Any manual LPM / FIRE usage immediately cancels gem magnetization!
        if (effectiveFireJustPressed || frameInput.fireHeld) {
            val lockoutBase = if (perkCount(PerkType.BLOOD_MAGNET) > 0) 0.14f else 0.22f
            gemMagnetLockout = lockoutBase
        }

        val catMult = 1f + metaLevel(MetaUpgrade.EXECUTION_CATALYST) * 0.20f
        val counterMult = if (chronoCounterRemaining > 0f) 1.50f * catMult else 1.0f
        val relicDmg = relicLv(RelicNode.HUNTER_EYE) * 0.10f +
            (if (isWeaponEvolved(activeWeapon)) relicLv(RelicNode.DOOM_SIGIL) * 0.12f else 0f)
        val classWeaponBonus = when (activeWeapon) {
            WeaponMode.GRENADE_LAUNCHER -> activeHeroClass.aoeDmgBonus + relicLv(RelicNode.ASH_WRATH) * 0.20f
            WeaponMode.VOID_LANCE -> activeHeroClass.critDmgBonus + relicLv(RelicNode.CRIT_BLADE) * 0.12f
            else -> 0f
        }
        val dmgMult = (1f + perkCount(PerkType.PIERCING_SIGIL) * 0.35f + metaLevel(MetaUpgrade.DAGGER_FORGE) * 0.10f + relicDmg + classWeaponBonus) * counterMult

        when (activeWeapon) {
            WeaponMode.DAGGERS -> {
                if (effectiveFireJustPressed) {
                    fireHoldTime = 0f
                    sprayAccumulator = 0f
                    if (shotgunCooldown <= 0f) {
                        fireShotgun(dmgMult)
                        shotgunCooldown = if (overdriveRemaining > 0f) 0.08f else 0.21f
                    }
                }
                if (effectiveFireHeld) {
                    fireHoldTime += realDt
                    if (fireHoldTime > 0.11f || autoFireActive) {
                        val sprayRate = when (powerTier) {
                            1, 2 -> 20f
                            3 -> 40f
                            else -> 100f
                        } * rateMult
                        sprayAccumulator += dt * sprayRate
                        var spawnedThisFrame = 0
                        val maxPerFrame = 8
                        while (sprayAccumulator >= 1f && spawnedThisFrame < maxPerFrame) {
                            sprayAccumulator -= 1f
                            fireSprayDagger(dmgMult)
                            spawnedThisFrame++
                        }
                        if (sprayAccumulator > 3f) sprayAccumulator = 0f
                    }
                } else {
                    fireHoldTime = 0f
                    sprayAccumulator = 0f
                }
            }
            WeaponMode.VOID_LANCE -> {
                if ((effectiveFireJustPressed || effectiveFireHeld) && shotgunCooldown <= 0f) {
                    fireVoidLance(dmgMult)
                    shotgunCooldown = if (overdriveRemaining > 0f) 0.14f else 0.32f
                }
            }
            WeaponMode.REAPER_SCYTHE -> {
                if ((effectiveFireJustPressed || effectiveFireHeld) && shotgunCooldown <= 0f) {
                    fireReaperScythe(dmgMult)
                    shotgunCooldown = if (overdriveRemaining > 0f) 0.16f else 0.36f
                }
            }
            WeaponMode.GRENADE_LAUNCHER -> {
                if ((effectiveFireJustPressed || effectiveFireHeld) && grenadeCooldown <= 0f) {
                    fireGrenadeLauncher(dmgMult)
                    grenadeCooldown = if (overdriveRemaining > 0f) 0.42f else 0.85f
                }
            }
        }

        // Homing shot (Tier 3+)
        if (powerTier >= 3 && homingCharges > 0 &&
            (frameInput.homingJustPressed || (frameInput.homingHeld && homingCooldown <= 0f))
        ) {
            if (homingCooldown <= 0f) {
                fireHomingDagger(dmgMult)
                homingCooldown = 0.085f
            }
        }
    }

    private fun fireVoidLance(dmgMult: Float) {
        val evolved = isWeaponEvolved(WeaponMode.VOID_LANCE)
        val inqRes = if (resonanceActive && activeHeroClass == HeroClass.VOID_INQUISITOR) 3 else 0
        val pierce = 5 + perkCount(PerkType.PIERCING_SIGIL) * 2 + (if (evolved) 3 else 0) + inqRes
        if (inqRes > 0) resonancePulse = maxOf(resonancePulse, 0.55f)
        spawnDagger(
            lookDir.x, lookDir.y, lookDir.z,
            speed = if (evolved) 104f else 88f,
            damage = (5.8f + powerTier * 1.4f + if (evolved) 2.6f else 0f) * dmgMult,
            isHoming = false,
            forceLight = true,
            weaponKind = WeaponMode.VOID_LANCE,
            pierceLeft = pierce,
            hitRadius = if (evolved) 0.98f else 0.65f
        )
        audio.playShotgunShot(powerTier.coerceAtLeast(2))
        haptics?.shotgunKick()
        recoilKick = 0.72f
        cameraShake = (cameraShake + 0.22f).coerceAtMost(0.85f)
        handGlowPulse = 0.9f
        muzzleFlashPulse = 0.95f
        shotPulse = 1.0f

        // Downward lance thrust jump
        val dotDown = -lookDir.y
        if (dotDown > 0.42f) {
            val jumpMult = 1f + perkCount(PerkType.STRAFE_PHANTOM) * 0.18f
            val upwardBoost = (13.2f + dotDown * 4.8f) * jumpMult
            playerVel.y = playerVel.y.coerceAtLeast(0f) + upwardBoost
            playerVel.x -= lookDir.x * 12.5f
            playerVel.z -= lookDir.z * 12.5f
            grounded = false
            coyoteTimer = 0f
            daggerJumpFlash = 1.0f
            haptics?.daggerJump()
            spawnBurst(playerPos.x, playerPos.y - 1.6f, playerPos.z, 10, 0.25f, 0.9f, 1.0f, 7f)
            spawnSmokePlume(playerPos.x, playerPos.y - 1.4f, playerPos.z, 4, 0.25f, 0.72f, 0.92f, scale = 0.32f, speed = 3.2f)
        }
    }

    private fun fireReaperScythe(dmgMult: Float) {
        val evolved = isWeaponEvolved(WeaponMode.REAPER_SCYTHE)
        val pierce = 8 + perkCount(PerkType.PIERCING_SIGIL) * 2 + (if (evolved) 4 else 0)
        val blades = if (evolved) (if (powerTier >= 3) 3 else 2) else (if (powerTier >= 3) 2 else 1)
        for (i in 0 until blades) {
            val spread = if (blades > 1) (i - (blades - 1) * 0.5f) * 0.22f else 0f
            spawnDagger(
                lookDir.x + rightFlat.x * spread,
                lookDir.y,
                lookDir.z + rightFlat.z * spread,
                speed = if (evolved) 43f else 38f,
                damage = (3.4f + powerTier * 0.8f + if (evolved) 1.5f else 0f) * dmgMult,
                isHoming = false,
                forceLight = true,
                weaponKind = WeaponMode.REAPER_SCYTHE,
                pierceLeft = pierce,
                hitRadius = if (evolved) 2.45f else 1.9f
            )
        }
        audio.playHomingShot()
        haptics?.shotgunKick()
        recoilKick = 0.58f
        cameraShake = (cameraShake + 0.18f).coerceAtMost(0.85f)
        handGlowPulse = 0.85f
        muzzleFlashPulse = 0.8f
        shotPulse = 0.9f
    }

    private fun fireShotgun(dmgMult: Float) {
        val pelletCount = when (powerTier) {
            1 -> 10
            2 -> 20
            3 -> 40
            else -> 60
        }
        val spread = 0.16f + (powerTier - 1) * 0.015f
        for (i in 0 until pelletCount) {
            val sx = (rng.nextFloat() * 2f - 1f) * spread
            val sy = (rng.nextFloat() * 2f - 1f) * spread * 0.85f
            val dirX = lookDir.x + rightFlat.x * sx
            val dirY = lookDir.y + sy
            val dirZ = lookDir.z + rightFlat.z * sx
            spawnDagger(
                dirX, dirY, dirZ,
                speed = 58f,
                damage = 1.65f * dmgMult,
                isHoming = false,
                forceLight = (i == 0 || i % 10 == 0)
            )
        }

        audio.playShotgunShot(powerTier)
        haptics?.shotgunKick()
        recoilKick = 0.9f
        cameraShake = (cameraShake + 0.34f).coerceAtMost(0.85f)
        handGlowPulse = 0.8f
        muzzleFlashPulse = 1.0f
        shotPulse = 1.0f
        spawnSmokePlume(muzzlePos.x, muzzlePos.y, muzzlePos.z, 2, 0.65f, 0.32f, 0.15f, scale = 0.20f, speed = 2.1f)

        // Dagger Jump: firing Shotgun downward (dot(lookDir, down) > 0.42)
        val dotDown = -lookDir.y
        if (dotDown > 0.42f) {
            val jumpMult = 1f + perkCount(PerkType.STRAFE_PHANTOM) * 0.18f
            val upwardBoost = (11.8f + dotDown * 4.5f) * jumpMult
            playerVel.y = playerVel.y.coerceAtLeast(0f) + upwardBoost
            playerVel.x -= lookDir.x * 11.5f
            playerVel.z -= lookDir.z * 11.5f
            grounded = false
            coyoteTimer = 0f
            daggerJumpFlash = 1.0f
            cameraShake = (cameraShake + 0.25f).coerceAtMost(1.0f)
            haptics?.daggerJump()
            spawnBurst(playerPos.x, playerPos.y - 1.6f, playerPos.z, 12, 1f, 0.55f, 0.1f, 7f)
            spawnSmokePlume(playerPos.x, playerPos.y - 1.4f, playerPos.z, 4, 0.72f, 0.38f, 0.14f, scale = 0.34f, speed = 3.2f)
        }

        // Physical radial push on nearby lying gems in front cone
        for (gem in gems) {
            if (!gem.active) continue
            val dx = gem.pos.x - playerPos.x
            val dy = gem.pos.y - playerPos.y
            val dz = gem.pos.z - playerPos.z
            val distSq = dx * dx + dy * dy + dz * dz
            if (distSq < 11f * 11f && distSq > 0.01f) {
                val dist = sqrt(distSq)
                val nx = dx / dist; val ny = dy / dist; val nz = dz / dist
                val dotFwd = nx * lookDir.x + ny * lookDir.y + nz * lookDir.z
                if (dotFwd > 0.25f || dist < 3.6f) {
                    val push = (1f - dist / 11f) * 14.5f
                    gem.vel.x += nx * push
                    gem.vel.y += 3.2f + (1f - dist / 11f) * 3.0f
                    gem.vel.z += nz * push
                    gem.grounded = false
                }
            }
        }
    }

    private fun fireSprayDagger(dmgMult: Float) {
        val spread = when (powerTier) {
            1 -> 0.022f
            2 -> 0.024f
            3 -> 0.032f
            else -> 0.045f
        }
        val sx = (rng.nextFloat() * 2f - 1f) * spread
        val sy = (rng.nextFloat() * 2f - 1f) * spread
        // Budget dynamic point lights: ~20% of normal spray daggers emit light
        spraySpawnCounter++
        val emitLight = (spraySpawnCounter % 5 == 0)
        spawnDagger(
            lookDir.x + rightFlat.x * sx,
            lookDir.y + sy,
            lookDir.z + rightFlat.z * sx,
            speed = if (isWeaponEvolved(WeaponMode.DAGGERS)) 74f else 64f,
            damage = (if (isWeaponEvolved(WeaponMode.DAGGERS)) 1.35f else 1.0f) * dmgMult,
            isHoming = false,
            forceLight = emitLight,
            pierceLeft = if (isWeaponEvolved(WeaponMode.DAGGERS)) 1 else 0
        )
        if (isWeaponEvolved(WeaponMode.DAGGERS) && spraySpawnCounter % 3 == 0) {
            spawnDagger(
                lookDir.x + rightFlat.x * (sx + 0.08f),
                lookDir.y + sy,
                lookDir.z + rightFlat.z * (sx + 0.08f),
                speed = 70f,
                damage = 1.05f * dmgMult,
                isHoming = false,
                forceLight = false,
                pierceLeft = 1
            )
        }
        if (powerTier < 4 || spraySpawnCounter % 2 == 0) {
            audio.playSprayShot(powerTier)
        }
        recoilKick = (recoilKick + 0.16f).coerceAtMost(0.45f)
        muzzleFlashPulse = (muzzleFlashPulse + 0.48f).coerceAtMost(0.75f)
        shotPulse = 0.55f
    }

    private fun fireHomingDagger(dmgMult: Float) {
        homingCharges--
        val emitLight = true
        spawnDagger(
            lookDir.x + (rng.nextFloat() - 0.5f) * 0.25f,
            lookDir.y + 0.16f,
            lookDir.z + (rng.nextFloat() - 0.5f) * 0.25f,
            speed = 46f,
            damage = 3.2f * dmgMult,
            isHoming = true,
            forceLight = emitLight
        )
        audio.playHomingShot()
        haptics?.homingShot()
        recoilKick = 0.4f
        handGlowPulse = 0.7f
        muzzleFlashPulse = 0.85f
        shotPulse = 0.8f
    }

    private fun spawnDagger(
        dx: Float, dy: Float, dz: Float,
        speed: Float, damage: Float,
        isHoming: Boolean, forceLight: Boolean,
        weaponKind: WeaponMode = WeaponMode.DAGGERS,
        pierceLeft: Int = 0,
        hitRadius: Float = 0.35f
    ) {
        val d = daggers[daggerCursor]
        daggerCursor = (daggerCursor + 1) % daggers.size
        d.active = true
        d.isHoming = isHoming
        d.emitLight = forceLight
        d.weaponKind = weaponKind
        d.pierceLeft = pierceLeft
        d.hitRadius = hitRadius
        d.damage = damage
        d.life = when {
            isHoming -> 3.2f
            weaponKind == WeaponMode.REAPER_SCYTHE -> 1.15f
            weaponKind == WeaponMode.VOID_LANCE -> 1.65f
            else -> 1.55f
        }
        d.pos.set(muzzlePos)
        d.prevPos.set(muzzlePos)
        val inv = 1f / sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        d.vel.set(dx * inv * speed, dy * inv * speed, dz * inv * speed)
        d.yaw = atan2(-d.vel.x, -d.vel.z)
        d.pitch = atan2(d.vel.y, hypot(d.vel.x, d.vel.z))
        d.styleSlot = WeaponStyleSlot.forProjectile(weaponKind, isHoming, powerTier)
        d.trailAccum = 0f
    }

    private fun findHomingTarget(out: Vec3): Boolean {
        var found = false
        var bestDistSq = Float.MAX_VALUE

        for (sq in squids) {
            if (!sq.active) continue
            val dSq = playerPos.distanceSqTo(sq.crystalWorld)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(sq.crystalWorld)
                found = true
            }
        }
        for (sk in skulls2) {
            if (!sk.active) continue
            val dSq = playerPos.distanceSqTo(sk.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(sk.pos)
                found = true
            }
        }
        for (sk in skulls1) {
            if (!sk.active) continue
            val dSq = playerPos.distanceSqTo(sk.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(sk.pos)
                found = true
            }
        }
        // Homing prioritizes gem-bearing centipede/gigapede segments (Devil Daggers v3.2 feel)
        var foundGemSeg = false
        for (c in centipedes) {
            if (!c.active) continue
            for (seg in c.segments) {
                if (!seg.active || !seg.hasGem) continue
                val dSq = playerPos.distanceSqTo(seg.pos)
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    out.set(seg.pos)
                    found = true
                    foundGemSeg = true
                }
            }
        }
        if (!foundGemSeg) {
            for (c in centipedes) {
                if (!c.active) continue
                for (seg in c.segments) {
                    if (!seg.active) continue
                    val dSq = playerPos.distanceSqTo(seg.pos)
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq
                        out.set(seg.pos)
                        found = true
                    }
                }
            }
        }
        for (sp in spiders) {
            if (!sp.active) continue
            val dSq = playerPos.distanceSqTo(sp.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(sp.pos)
                found = true
            }
        }
        for (e in eggs) {
            if (!e.active) continue
            val dSq = playerPos.distanceSqTo(e.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(e.pos)
                found = true
            }
        }
        for (ab in abominations) {
            if (!ab.active) continue
            val dSq = playerPos.distanceSqTo(ab.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(ab.pos)
                found = true
            }
        }
        for (cu in cultists) {
            if (!cu.active) continue
            val dSq = playerPos.distanceSqTo(cu.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(cu.pos)
                found = true
            }
        }
        for (b in tacticalSystem.bosses) {
            if (!b.active) continue
            val dSq = playerPos.distanceSqTo(b.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(b.pos)
                found = true
            }
        }
        for (kn in tacticalSystem.knights) {
            if (!kn.active) continue
            val dSq = playerPos.distanceSqTo(kn.backCrystalWorld)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(kn.backCrystalWorld)
                found = true
            }
        }
        for (k in tacticalSystem.kamikazes) {
            if (!k.active) continue
            val dSq = playerPos.distanceSqTo(k.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(k.pos)
                found = true
            }
        }
        for (lp in tacticalSystem.leapers) {
            if (!lp.active) continue
            val dSq = playerPos.distanceSqTo(lp.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(lp.pos)
                found = true
            }
        }
        for (nc in tacticalSystem.necros) {
            if (!nc.active) continue
            val dSq = playerPos.distanceSqTo(nc.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                out.set(nc.pos)
                found = true
            }
        }
        return found
    }

    private fun updateDaggers(dt: Float) {
        for (d in daggers) {
            if (!d.active) continue
            d.life -= dt
            if (d.life <= 0f) {
                d.active = false
                continue
            }

            if (d.isHoming && findHomingTarget(tmpTarget)) {
                val tx = tmpTarget.x - d.pos.x
                val ty = tmpTarget.y - d.pos.y
                val tz = tmpTarget.z - d.pos.z
                val dist = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.01f)
                val steer = 11.5f * dt
                val desiredX = (tx / dist) * 48f
                val desiredY = (ty / dist) * 48f
                val desiredZ = (tz / dist) * 48f
                d.vel.x += (desiredX - d.vel.x) * steer.coerceAtMost(1f)
                d.vel.y += (desiredY - d.vel.y) * steer.coerceAtMost(1f)
                d.vel.z += (desiredZ - d.vel.z) * steer.coerceAtMost(1f)
                d.yaw = atan2(-d.vel.x, -d.vel.z)
                d.pitch = atan2(d.vel.y, hypot(d.vel.x, d.vel.z))
            }

            d.prevPos.set(d.pos)
            d.pos.addScaled(d.vel, dt)

            // Styled zero-GC particle trail emission for primary firearm tiers & secondary weapons
            val styleCfg = weaponStyles[d.styleSlot]
            if (styleCfg != null && styleCfg.trailStyle != TrailStyle.NONE) {
                val interval = when (styleCfg.trailStyle) {
                    TrailStyle.EMBERS -> 0.055f / styleCfg.trailIntensity.coerceIn(0.3f, 1f)
                    TrailStyle.RIBBON -> 0.036f / styleCfg.trailIntensity.coerceIn(0.3f, 1f)
                    TrailStyle.VORTEX -> 0.072f / styleCfg.trailIntensity.coerceIn(0.3f, 1f)
                    TrailStyle.SMOKE -> 0.064f / styleCfg.trailIntensity.coerceIn(0.3f, 1f)
                    TrailStyle.NONE -> 10f
                }
                d.trailAccum += dt
                if (d.trailAccum >= interval) {
                    d.trailAccum = 0f
                    resolveWeaponSlotRgb(d.styleSlot, styleCfg, activeSkin, slotRgbScratch)
                    spawnTrailParticle(
                        x = d.prevPos.x,
                        y = d.prevPos.y,
                        z = d.prevPos.z,
                        vx = d.vel.x,
                        vy = d.vel.y,
                        vz = d.vel.z,
                        r = slotRgbScratch[0],
                        g = slotRgbScratch[1],
                        b = slotRgbScratch[2],
                        style = styleCfg.trailStyle,
                        intensity = styleCfg.trailIntensity
                    )
                }
            }

            // Floor impact spark
            if (d.pos.y < 0.02f &&
                d.pos.x * d.pos.x + d.pos.z * d.pos.z <= GameConstants.ARENA_RADIUS * GameConstants.ARENA_RADIUS
            ) {
                resolveWeaponSlotRgb(d.styleSlot, weaponStyles[d.styleSlot], activeSkin, slotRgbScratch)
                spawnBurst(d.pos.x, 0.08f, d.pos.z, 2, slotRgbScratch[0], slotRgbScratch[1], slotRgbScratch[2], 3.5f)
                d.active = false
                continue
            }

            // Low cover pillar impact spark
            var hitPillar = false
            for (p in GameConstants.ARENA_PILLARS) {
                if (d.pos.y <= p.height && d.pos.y >= 0f) {
                    val pdx = d.pos.x - p.x
                    val pdz = d.pos.z - p.z
                    val pr = p.radius + 0.15f
                    if (pdx * pdx + pdz * pdz <= pr * pr) {
                        resolveWeaponSlotRgb(d.styleSlot, weaponStyles[d.styleSlot], activeSkin, slotRgbScratch)
                        spawnBurst(d.pos.x, d.pos.y, d.pos.z, 3, slotRgbScratch[0], slotRgbScratch[1], slotRgbScratch[2], 5.2f)
                        d.active = false
                        hitPillar = true
                        break
                    }
                }
            }
            if (hitPillar) continue

            // Destructible magma barrels & amethyst power crystals
            var hitProp = false
            for (i in destructibles.indices) {
                val prop = destructibles[i]
                if (!prop.active) continue
                if (d.pos.y >= 0f && d.pos.y <= 2.65f) {
                    val pdx = d.pos.x - prop.homeX
                    val pdz = d.pos.z - prop.homeZ
                    val pr = prop.radius + d.hitRadius * 0.6f
                    if (pdx * pdx + pdz * pdz <= pr * pr) {
                        damageDestructibleProp(prop, d.damage)
                        hitProp = true
                        if (consumeHitOrPierce(d)) {
                            d.active = false
                        }
                        break
                    }
                }
            }
            if (hitProp && !d.active) continue

            if (checkDaggerCollisions(d)) {
                d.active = false
            }
        }
    }

    private fun consumeHitOrPierce(d: DaggerEntity): Boolean {
        if (d.pierceLeft > 0) {
            d.pierceLeft--
            return false
        }
        return true
    }

    private fun onHomingKillRefund(d: DaggerEntity) {
        if (d.isHoming && perkCount(PerkType.ELDRITCH_CAPACITOR) > 0 && powerTier >= 3) {
            homingCharges++
        }
    }

    private fun checkDaggerCollisions(d: DaggerEntity): Boolean {
        val ax = d.prevPos.x; val ay = d.prevPos.y; val az = d.prevPos.z
        val bx = d.pos.x; val by = d.pos.y; val bz = d.pos.z
        val extraR = d.hitRadius - 0.35f

        // 0. Reaper Scythe slices incoming enemy eldritch bolts out of the air!
        if (d.weaponKind == WeaponMode.REAPER_SCYTHE) {
            for (eb in enemyBolts) {
                if (!eb.active) continue
                val bDistSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, eb.pos.x, eb.pos.y, eb.pos.z)
                val r = eb.radius + d.hitRadius
                if (bDistSq <= r * r) {
                    eb.active = false
                    spawnBurst(eb.pos.x, eb.pos.y, eb.pos.z, 5, 0.25f, 0.95f, 0.85f, 6f)
                }
            }
        }

        // 1. Squids: weak-point crystal vs armored body deflection!
        for (sq in squids) {
            if (!sq.active) continue
            val cRad = sq.crystalRadius + extraR
            val cDistSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, sq.crystalWorld.x, sq.crystalWorld.y, sq.crystalWorld.z)
            if (cDistSq <= cRad * cRad) {
                sq.hp -= d.damage
                sq.hitFlash = 1.0f
                weakPointPulse = 1.0f
                registerHit(sq.crystalWorld.x, sq.crystalWorld.y, sq.crystalWorld.z, isWeak = true)
                if (sq.hp <= 0f) {
                    sq.active = false
                    totalKills++
                    squidKills++
                    registerKill(heavy = true, hitstopSec = 0.030f)
                    onHomingKillRefund(d)
                    cameraShake = (cameraShake + 0.55f).coerceAtMost(1.0f)
                    haptics?.enemyKill(heavy = true)
                    audio.playEnemyDeath(sq.pos.x, sq.pos.y, sq.pos.z, heavy = true)
                    spawnBurst(sq.pos.x, sq.pos.y + 0.8f, sq.pos.z, 24, 1f, 0.25f, 0.1f, 12f)
                    spawnFinisherExplosion(sq.pos.x, sq.pos.y + 0.8f, sq.pos.z, 1f, 0.28f, 0.12f, heavy = true)
                    dropGems(sq.pos.x, sq.pos.y + 0.8f, sq.pos.z, 3)
                    maybeDropPowerUp(sq.pos.x, sq.pos.y + 0.8f, sq.pos.z, chance = 0.28f)
                }
                if (consumeHitOrPierce(d)) return true
            }
            val bDistSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, sq.pos.x, sq.pos.y + 0.5f, sq.pos.z)
            if (bDistSq <= sq.bodyRadius * sq.bodyRadius && d.weaponKind == WeaponMode.DAGGERS) {
                audio.playEnemyDeflect(bx, by, bz)
                spawnBurst(bx, by, bz, 4, 0.72f, 0.82f, 0.94f, 6.5f)
                return true
            }
        }

        // 1b. Lovecraftian Elder Eye Abominations (high HP, drops guaranteed Power-Up + 5 gems!)
        for (ab in abominations) {
            if (!ab.active) continue
            val r = ab.radius + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, ab.pos.x, ab.pos.y, ab.pos.z)
            if (dSq <= r * r) {
                ab.hp -= d.damage
                ab.hitFlash = 1.0f
                weakPointPulse = 0.8f
                registerHit(ab.pos.x, ab.pos.y, ab.pos.z, isWeak = true)
                if (ab.hp <= 0f) {
                    ab.active = false
                    totalKills++
                    abominationKills++
                    registerKill(heavy = true, hitstopSec = 0.044f)
                    tryUnlockSkin(WeaponSkin.VERDANT)
                    onHomingKillRefund(d)
                    cameraShake = (cameraShake + 0.72f).coerceAtMost(1.0f)
                    haptics?.enemyKill(heavy = true)
                    audio.playEnemyDeath(ab.pos.x, ab.pos.y, ab.pos.z, heavy = true)
                    spawnBurst(ab.pos.x, ab.pos.y, ab.pos.z, 32, 0.85f, 0.12f, 0.95f, 14f)
                    spawnFinisherExplosion(ab.pos.x, ab.pos.y, ab.pos.z, 0.85f, 0.16f, 0.98f, heavy = true)
                    dropGems(ab.pos.x, ab.pos.y, ab.pos.z, 5)
                    spawnPowerUp(ab.pos.x, ab.pos.y, ab.pos.z)
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        // 1c. Eldritch Acolytes (Cultists)
        for (cu in cultists) {
            if (!cu.active) continue
            val r = cu.radius + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, cu.pos.x, cu.pos.y, cu.pos.z)
            if (dSq <= r * r) {
                val closeCrit = d.weaponKind == WeaponMode.DAGGERS &&
                    (d.isHoming || playerPos.distanceSqTo(cu.pos) <= 5.2f * 5.2f)
                val dmgApplied = if (closeCrit) d.damage * 1.25f else d.damage
                cu.hp -= dmgApplied
                cu.hitFlash = 1.0f
                registerHit(cu.pos.x, cu.pos.y, cu.pos.z, isWeak = closeCrit)
                if (cu.hp <= 0f) {
                    cu.active = false
                    totalKills++
                    cultistKills++
                    registerKill(heavy = false, hitstopSec = 0.010f)
                    onHomingKillRefund(d)
                    haptics?.enemyKill(heavy = false)
                    audio.playEnemyDeath(cu.pos.x, cu.pos.y, cu.pos.z, heavy = false)
                    spawnBurst(cu.pos.x, cu.pos.y, cu.pos.z, 14, 0.18f, 0.95f, 0.65f, 8.5f)
                    spawnFinisherExplosion(cu.pos.x, cu.pos.y, cu.pos.z, 0.18f, 0.95f, 0.65f, heavy = false)
                    dropGems(cu.pos.x, cu.pos.y, cu.pos.z, 2)
                    maybeDropPowerUp(cu.pos.x, cu.pos.y, cu.pos.z, chance = 0.12f)
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        // 1d. Void Tendrils erupting from floor
        for (td in tendrils) {
            if (!td.active || td.height < 0.6f) continue
            val r = 0.72f + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, td.x, td.height * 0.5f, td.z)
            if (dSq <= r * r) {
                td.hp -= d.damage
                td.hitFlash = 1.0f
                registerHit(td.x, td.height * 0.6f, td.z, isWeak = false)
                if (td.hp <= 0f) {
                    td.active = false
                    totalKills++
                    tendrilKills++
                    registerKill(heavy = false)
                    onHomingKillRefund(d)
                    audio.playEnemyDeath(td.x, 1.0f, td.z, heavy = false)
                    spawnBurst(td.x, 1.0f, td.z, 10, 0.55f, 0.1f, 0.95f, 7f)
                    dropGems(td.x, 1.0f, td.z, 1)
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        // 2. Skull II
        for (sk in skulls2) {
            if (!sk.active) continue
            val r = sk.radius + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, sk.pos.x, sk.pos.y, sk.pos.z)
            if (dSq <= r * r) {
                val closeCrit = d.weaponKind == WeaponMode.DAGGERS &&
                    (d.isHoming || playerPos.distanceSqTo(sk.pos) <= 4.8f * 4.8f)
                sk.hp -= if (closeCrit) d.damage * 1.3f else d.damage
                sk.hitFlash = 1f
                registerHit(sk.pos.x, sk.pos.y, sk.pos.z, isWeak = closeCrit)
                if (sk.hp <= 0f) {
                    sk.active = false
                    totalKills++
                    skull2Kills++
                    registerKill(heavy = false, hitstopSec = 0.008f)
                    onHomingKillRefund(d)
                    haptics?.enemyKill(heavy = false)
                    audio.playEnemyDeath(sk.pos.x, sk.pos.y, sk.pos.z, heavy = false)
                    spawnBurst(sk.pos.x, sk.pos.y, sk.pos.z, 12, 1f, 0.35f, 0.1f, 8f)
                    spawnSmokePlume(sk.pos.x, sk.pos.y, sk.pos.z, 2, 0.55f, 0.25f, 0.12f, scale = 0.28f)
                    spawnFinisherExplosion(sk.pos.x, sk.pos.y, sk.pos.z, 1f, 0.42f, 0.12f, heavy = false)
                    dropGems(sk.pos.x, sk.pos.y, sk.pos.z, 1)
                    maybeDropPowerUp(sk.pos.x, sk.pos.y, sk.pos.z, chance = 0.04f)
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        // 3. Skull I
        for (sk in skulls1) {
            if (!sk.active) continue
            val r = sk.radius + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, sk.pos.x, sk.pos.y, sk.pos.z)
            if (dSq <= r * r) {
                sk.hp -= d.damage
                sk.hitFlash = 1f
                registerHit(sk.pos.x, sk.pos.y, sk.pos.z, isWeak = false)
                if (sk.hp <= 0f) {
                    sk.active = false
                    totalKills++
                    skull1Kills++
                    registerKill(heavy = false)
                    onHomingKillRefund(d)
                    audio.playEnemyDeath(sk.pos.x, sk.pos.y, sk.pos.z, heavy = false)
                    spawnBurst(sk.pos.x, sk.pos.y, sk.pos.z, 8, 0.95f, 0.85f, 0.65f, 6.5f)
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        // 4. Centipede / Gigapede independent segments (knockback, crunch, shatter & mid-body split!)
        for (c in centipedes) {
            if (!c.active) continue
            val segRadius = (if (c.isGigapede) 1.18f else 0.90f) + extraR
            for (i in c.segments.indices) {
                val seg = c.segments[i]
                if (!seg.active) continue
                val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, seg.pos.x, seg.pos.y, seg.pos.z)
                if (dSq <= segRadius * segRadius) {
                    seg.hp -= d.damage
                    seg.hitFlash = 1f
                    registerHit(seg.pos.x, seg.pos.y, seg.pos.z, isWeak = seg.hasGem)

                    // Physical knockback along incoming projectile direction
                    val vLen = hypot(d.vel.x, d.vel.z).coerceAtLeast(1e-3f)
                    val pushScale = when (d.weaponKind) {
                        WeaponMode.VOID_LANCE -> 6.8f
                        WeaponMode.REAPER_SCYTHE -> 5.6f
                        WeaponMode.GRENADE_LAUNCHER -> 8.2f
                        WeaponMode.DAGGERS -> if (d.damage > 1.4f) 3.4f else 1.25f
                    } * (if (c.isGigapede) 0.72f else 1.0f)
                    c.knockX = (c.knockX + (d.vel.x / vLen) * pushScale).coerceIn(-11f, 11f)
                    c.knockZ = (c.knockZ + (d.vel.z / vLen) * pushScale).coerceIn(-11f, 11f)

                    audio.playArmorCrunch(seg.pos.x, seg.pos.y, seg.pos.z, heavy = c.isGigapede)
                    haptics?.armorHit()

                    if (seg.hp <= 0f) {
                        seg.active = false
                        val hadGem = seg.hasGem
                        seg.hasGem = false
                        c.livingSegments--
                        if (hadGem) {
                            audio.playGemShatter(seg.pos.x, seg.pos.y, seg.pos.z)
                            haptics?.gemCrack()
                            spawnBurst(seg.pos.x, seg.pos.y, seg.pos.z, 14, if (c.isGigapede) 1f else 1f, if (c.isGigapede) 0.75f else 0.18f, 0.14f, 9.5f)
                            spawnFinisherExplosion(seg.pos.x, seg.pos.y, seg.pos.z, 1.0f, if (c.isGigapede) 0.72f else 0.24f, 0.14f, heavy = c.isGigapede)
                            dropGems(seg.pos.x, seg.pos.y, seg.pos.z, if (c.isGigapede) 2 else 1)
                        } else {
                            audio.playEnemyDeath(seg.pos.x, seg.pos.y, seg.pos.z, heavy = false)
                            spawnBurst(seg.pos.x, seg.pos.y, seg.pos.z, 10, 0.75f, 0.65f, 0.55f, 7.5f)
                        }

                        // Try splitting the living worm cleanly into two independent fragments!
                        trySplitCentipede(c, i)

                        if (c.livingSegments <= 0) {
                            c.active = false
                            totalKills++
                            if (c.isGigapede) {
                                gigapedeKills++
                                registerKill(heavy = true, hitstopSec = 0.052f)
                                tryUnlockSkin(WeaponSkin.SOLARIS)
                                onHomingKillRefund(d)
                                cameraShake = (cameraShake + 0.65f).coerceAtMost(1.0f)
                                haptics?.enemyKill(heavy = true)
                                spawnFinisherExplosion(seg.pos.x, seg.pos.y, seg.pos.z, 1.0f, 0.76f, 0.18f, heavy = true)
                                spawnPowerUp(seg.pos.x, seg.pos.y, seg.pos.z)
                            } else {
                                centipedeKills++
                                registerKill(heavy = true, hitstopSec = 0.032f)
                                onHomingKillRefund(d)
                                spawnFinisherExplosion(seg.pos.x, seg.pos.y, seg.pos.z, 1.0f, 0.26f, 0.14f, heavy = true)
                                maybeDropPowerUp(seg.pos.x, seg.pos.y, seg.pos.z, chance = 0.45f)
                            }
                        }
                    }
                    if (consumeHitOrPierce(d)) return true
                }
            }
        }

        // 5. Spiders (refund stolen gems on death!)
        for (sp in spiders) {
            if (!sp.active) continue
            val r = sp.radius + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, sp.pos.x, sp.pos.y, sp.pos.z)
            if (dSq <= r * r) {
                sp.hp -= d.damage
                sp.hitFlash = 1f
                registerHit(sp.pos.x, sp.pos.y, sp.pos.z, isWeak = false)
                if (sp.hp <= 0f) {
                    sp.active = false
                    totalKills++
                    spiderKills++
                    registerKill(heavy = false)
                    onHomingKillRefund(d)
                    haptics?.enemyKill(heavy = false)
                    releaseSpiderClaim(sp)
                    audio.playEnemyDeath(sp.pos.x, sp.pos.y, sp.pos.z, heavy = false)
                    spawnBurst(sp.pos.x, sp.pos.y, sp.pos.z, 10, 0.85f, 0.1f, 0.9f, 7f)
                    if (sp.carriedGems > 0) {
                        dropGems(sp.pos.x, sp.pos.y + 0.5f, sp.pos.z, sp.carriedGems)
                        sp.carriedGems = 0
                    }
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        // 6. Spider Eggs
        for (e in eggs) {
            if (!e.active) continue
            val r = 0.78f + extraR
            val dSq = Vec3.segmentToPointDistSq(ax, ay, az, bx, by, bz, e.pos.x, e.pos.y, e.pos.z)
            if (dSq <= r * r) {
                e.hp -= d.damage
                e.hitFlash = 1f
                registerHit(e.pos.x, e.pos.y, e.pos.z, isWeak = false)
                if (e.hp <= 0f) {
                    e.active = false
                    totalKills++
                    eggKills++
                    registerKill(heavy = false)
                    onHomingKillRefund(d)
                    audio.playEnemyDeath(e.pos.x, e.pos.y, e.pos.z, heavy = false)
                    spawnBurst(e.pos.x, e.pos.y, e.pos.z, 12, 0.9f, 0.25f, 0.65f, 7f)
                    dropGems(e.pos.x, e.pos.y + 0.4f, e.pos.z, e.storedGems)
                }
                if (consumeHitOrPierce(d)) return true
            }
        }

        return tacticalSystem.checkProjectileCollisions(d, ::consumeHitOrPierce)
    }

    private fun registerHit(wx: Float, wy: Float, wz: Float, isWeak: Boolean) {
        hitMarkerPulse = 1.0f
        hitStreak++
        hitStreakResetTimer = 0.55f
        audio.playEnemyHit(wx, wy, wz)
        audio.playHitTick(hitStreak)
        if (isWeak) {
            weakPointPulse = 1.0f
            critPulse = 1.0f
            spawnBurst(wx, wy, wz, 6, 1f, 0.18f, 0.14f, 7.2f)
            spawnBloodSpray(wx, wy, wz, count = 6, speed = 8.6f, scaleBoost = 1.15f)
            if (critVisualCooldown <= 0f) {
                critVisualCooldown = 0.042f
                critSlashDir = -critSlashDir
                spawnCritSlash(wx, wy, wz, 1.0f, 0.78f, 0.24f, scale = 1.05f)
                spawnImpactRing(wx, wy, wz, 1.0f, 0.25f, 0.14f, scale = 0.72f, life = 0.24f)
                spawnDirectionalStreaks(wx, wy, wz, 7, 1.0f, 0.62f, 0.18f, 16.5f)
                spawnSmokePlume(wx, wy, wz, 2, 0.48f, 0.14f, 0.10f, scale = 0.28f, speed = 2.4f)
            }
            if (critFeedbackCooldown <= 0f) {
                critFeedbackCooldown = 0.075f
                hitstopRealTimer = maxOf(hitstopRealTimer, 0.022f)
                cameraShake = (cameraShake + 0.24f).coerceAtMost(1.0f)
                recoilKick = (recoilKick + 0.20f).coerceAtMost(0.85f)
                audio.playCritHit(wx, wy, wz, hitStreak)
                haptics?.critHit()
            }
        } else {
            spawnBurst(wx, wy, wz, 3, 1f, 0.72f, 0.32f, 4.5f)
            spawnBloodSpray(wx, wy, wz, count = 2, speed = 5.8f, scaleBoost = 0.85f)
            spawnDirectionalStreaks(wx, wy, wz, 2, 1f, 0.76f, 0.32f, 10.5f)
            if (rng.nextFloat() < 0.45f) {
                spawnSmokePlume(wx, wy, wz, 1, 0.35f, 0.24f, 0.22f, scale = 0.18f, speed = 1.6f)
            }
        }
    }

    private fun spawnWaveEvent(kind: EnemyKind, angleRad: Float, distance: Float, count: Int) {
        val clampedDist = distance.coerceAtMost(GameConstants.ARENA_RADIUS - 2.2f)
        val baseX = cos(angleRad) * clampedDist
        val baseZ = sin(angleRad) * clampedDist
        when (kind) {
            EnemyKind.SQUID -> spawnSquid(baseX, baseZ, angleRad)
            EnemyKind.SKULL1 -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.14f
                    spawnSkull(cos(a) * clampedDist, 2.2f + (i % 3) * 0.65f, sin(a) * clampedDist, isTier2 = false)
                }
            }
            EnemyKind.SKULL2 -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.22f
                    spawnSkull(cos(a) * clampedDist, 2.5f + (i % 2) * 0.7f, sin(a) * clampedDist, isTier2 = true)
                }
            }
            EnemyKind.CENTIPEDE -> spawnCentipede(baseX, baseZ, isGigapede = false)
            EnemyKind.GIGAPEDE -> spawnCentipede(baseX, baseZ, isGigapede = true)
            EnemyKind.SPIDER -> {
                for (i in 0 until count) {
                    val a = angleRad + i * 0.45f
                    spawnSpider(cos(a) * (clampedDist - 2f), sin(a) * (clampedDist - 2f), isMini = false)
                }
            }
            EnemyKind.SPIDER_EGG -> Unit
            EnemyKind.CULTIST -> {
                for (i in 0 until count) {
                    val a = angleRad + i * 0.8f
                    spawnCultist(cos(a) * clampedDist, sin(a) * clampedDist, a)
                }
            }
            EnemyKind.ABOMINATION -> spawnAbomination(baseX, baseZ, angleRad)
            EnemyKind.TENDRIL -> {
                for (i in 0 until count) {
                    val a = angleRad + i * 1.1f
                    val r = (4f + rng.nextFloat() * 14f).coerceAtMost(GameConstants.ARENA_RADIUS - 3f)
                    spawnTendril(cos(a) * r, sin(a) * r)
                }
            }
            EnemyKind.KAMIKAZE -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.28f
                    tacticalSystem.spawnKamikaze(cos(a) * clampedDist, sin(a) * clampedDist)
                }
            }
            EnemyKind.ABYSS_KNIGHT -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.55f
                    tacticalSystem.spawnKnight(cos(a) * clampedDist, sin(a) * clampedDist)
                }
            }
            EnemyKind.SHADOW_LEAPER -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.42f
                    tacticalSystem.spawnLeaper(cos(a) * clampedDist, sin(a) * clampedDist)
                }
            }
            EnemyKind.NECRO_PRIEST -> {
                for (i in 0 until count) {
                    val a = angleRad + i * 1.3f
                    tacticalSystem.spawnNecro(cos(a) * clampedDist, sin(a) * clampedDist, a)
                }
            }
            EnemyKind.ARENA_BOSS -> {
                val arch = spawnDirector.consumeNextBossArchetype()
                tacticalSystem.spawnBoss(baseX, baseZ, angleRad, arch)
            }
            EnemyKind.RUNIC_GOLEM -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.55f
                    tacticalSystem.spawnGolem(cos(a) * clampedDist, sin(a) * clampedDist)
                }
            }
            EnemyKind.LASER_ARCHON -> {
                for (i in 0 until count) {
                    val a = angleRad + (i - count * 0.5f) * 0.65f
                    tacticalSystem.spawnArchon(cos(a) * clampedDist, sin(a) * clampedDist, a)
                }
            }
        }
    }

    private fun spawnTelegraph(x: Float, z: Float, r: Float, g: Float, b: Float) {
        val t = telegraphs[telegraphCursor]
        telegraphCursor = (telegraphCursor + 1) % telegraphs.size
        t.active = true
        t.x = x; t.z = z
        t.r = r; t.g = g; t.b = b
        t.duration = 0.7f
        t.timer = 0.7f
        audio.playSpawnBass(x, 1.5f, z)
    }

    private fun spawnSquid(x: Float, z: Float, angle: Float) {
        val sq = squids.firstOrNull { !it.active } ?: return
        sq.active = true
        sq.pos.set(x, 4.4f, z)
        sq.orbitAngle = angle
        sq.orbitDir = if (rng.nextBoolean()) 1f else -1f
        sq.spinAngle = 0f
        sq.hp = 18f
        sq.maxHp = 18f
        sq.radius = 1.45f
        sq.telegraphTimer = 0.7f
        sq.hitFlash = 0f
        sq.age = 0f
        sq.spawnTimer = 11.0f + rng.nextFloat() * 3.5f
        updateSquidCrystal(sq)
        spawnTelegraph(x, z, 1f, 0.25f, 0.08f)
    }

    private fun updateSquidCrystal(sq: SquidEntity) {
        val a = sq.spinAngle
        sq.crystalWorld.set(
            sq.pos.x + cos(a) * 1.45f,
            sq.pos.y + 0.65f,
            sq.pos.z + sin(a) * 1.45f
        )
    }

    private fun spawnSkull(x: Float, y: Float, z: Float, isTier2: Boolean) {
        val pool = if (isTier2) skulls2 else skulls1
        val sk = pool.firstOrNull { !it.active } ?: return
        sk.active = true
        sk.isTier2 = isTier2
        sk.pos.set(x, y, z)
        sk.vel.set(0f, 0f, 0f)
        sk.hp = if (isTier2) 4.2f else 1.0f
        sk.maxHp = sk.hp
        sk.radius = if (isTier2) 0.76f else 0.62f
        sk.telegraphTimer = 0.7f
        sk.hitFlash = 0f
        sk.age = 0f
        sk.bobPhase = rng.nextFloat() * 6.28f
        sk.dodgeCooldown = 0f
        sk.dodgeDirX = 0f; sk.dodgeDirZ = 0f
        if (isTier2) {
            spawnTelegraph(x, z, 1f, 0.6f, 0.1f)
        } else {
            spawnTelegraph(x, z, 0.85f, 0.75f, 0.6f)
        }
    }

    private fun spawnCentipede(x: Float, z: Float, isGigapede: Boolean) {
        val c = centipedes.firstOrNull { !it.active } ?: return
        val count = if (isGigapede) GameConstants.CENTIPEDE_SEGMENTS else 14
        val segHp = if (isGigapede) 4.4f else 2.8f
        c.active = true
        c.isGigapede = isGigapede
        c.isFragment = false
        c.enraged = false
        c.segmentCount = count
        c.initialTotalHp = count * segHp
        c.pos.set(x, 1.3f, z)
        c.knockX = 0f
        c.knockZ = 0f
        c.telegraphTimer = if (isGigapede) 0.9f else 0.7f
        c.slitherPhase = 0f
        c.diveTimer = 0f
        c.age = 0f
        c.livingSegments = count
        val ang = atan2(-z, -x)
        c.dirX = cos(ang); c.dirZ = sin(ang)
        c.historyHead = 0
        for (i in 0 until GameConstants.CENTIPEDE_HISTORY_LEN) {
            c.historyX[i] = x
            c.historyY[i] = -1.2f
            c.historyZ[i] = z
        }
        for (i in c.segments.indices) {
            val seg = c.segments[i]
            if (i < count) {
                seg.active = true
                seg.hasGem = true
                seg.hp = segHp
                seg.maxHp = segHp
                seg.hitFlash = 0f
                seg.pitch = 0f
                seg.pos.set(x, -0.8f - i * 0.4f, z)
            } else {
                seg.active = false
                seg.hasGem = false
                seg.hp = 0f
            }
        }
        if (isGigapede) {
            spawnTelegraph(x, z, 1.0f, 0.72f, 0.14f)
            powerUpBanner = "GIGAPED"
            powerUpBannerPulse = 0.85f
        } else {
            spawnTelegraph(x, z, 0.9f, 0.18f, 0.18f)
        }
    }

    private fun trySplitCentipede(parent: CentipedeEntity, shatteredIdx: Int) {
        // Count active segments strictly before and strictly after the shattered index
        var frontCount = 0
        var backCount = 0
        var firstBackIdx = -1
        for (i in parent.segments.indices) {
            val s = parent.segments[i]
            if (!s.active) continue
            if (i < shatteredIdx) {
                frontCount++
            } else if (i > shatteredIdx) {
                if (firstBackIdx < 0) firstBackIdx = i
                backCount++
            }
        }
        if (frontCount < 2 || backCount < 2 || firstBackIdx < 0) return
        val tail = centipedes.firstOrNull { !it.active } ?: return

        val splitX = parent.segments[shatteredIdx].pos.x
        val splitY = parent.segments[shatteredIdx].pos.y
        val splitZ = parent.segments[shatteredIdx].pos.z
        val perpX = -parent.dirZ
        val perpZ = parent.dirX

        // Initialize trailing fragment directly from the parent's history slice (zero teleport!)
        tail.active = true
        tail.isGigapede = parent.isGigapede
        tail.isFragment = true
        tail.enraged = parent.enraged
        tail.segmentCount = backCount
        tail.livingSegments = backCount
        tail.telegraphTimer = 0f
        tail.age = parent.age
        tail.slitherPhase = parent.slitherPhase + 1.57f
        tail.diveTimer = 0f
        tail.dirX = (parent.dirX - perpX * 0.55f).let { dx ->
            val dz = parent.dirZ - perpZ * 0.55f
            val l = hypot(dx, dz).coerceAtLeast(1e-4f)
            tail.dirZ = dz / l
            dx / l
        }
        // Push both halves apart violently for crisp physical separation
        tail.knockX = -perpX * 8.5f
        tail.knockZ = -perpZ * 8.5f
        parent.knockX = (parent.knockX + perpX * 7.2f).coerceIn(-11f, 11f)
        parent.knockZ = (parent.knockZ + perpZ * 7.2f).coerceIn(-11f, 11f)

        val headSegPos = parent.segments[firstBackIdx].pos
        tail.pos.set(headSegPos.x, headSegPos.y, headSegPos.z)
        tail.historyHead = 0
        val spacing = if (parent.isGigapede) 9 else 8
        for (k in 0 until GameConstants.CENTIPEDE_HISTORY_LEN) {
            val pIdx = (parent.historyHead - firstBackIdx * spacing - k + GameConstants.CENTIPEDE_HISTORY_LEN * 4) %
                GameConstants.CENTIPEDE_HISTORY_LEN
            val dst = (GameConstants.CENTIPEDE_HISTORY_LEN - k) % GameConstants.CENTIPEDE_HISTORY_LEN
            tail.historyX[dst] = parent.historyX[pIdx]
            tail.historyY[dst] = parent.historyY[pIdx]
            tail.historyZ[dst] = parent.historyZ[pIdx]
        }

        // Transfer active trailing segments into slots 0..backCount-1 of the new fragment
        var dstIdx = 0
        var totalTailHp = 0f
        for (i in firstBackIdx until parent.segments.size) {
            val src = parent.segments[i]
            if (!src.active) continue
            val dst = tail.segments[dstIdx++]
            dst.active = true
            dst.hasGem = src.hasGem
            dst.hp = src.hp
            dst.maxHp = src.maxHp
            dst.hitFlash = 1.0f
            dst.pos.set(src.pos)
            dst.yaw = src.yaw
            dst.pitch = src.pitch
            totalTailHp += src.maxHp

            src.active = false
            src.hasGem = false
            src.hp = 0f
        }
        while (dstIdx < tail.segments.size) {
            tail.segments[dstIdx].active = false
            tail.segments[dstIdx].hasGem = false
            dstIdx++
        }
        tail.initialTotalHp = totalTailHp.coerceAtLeast(1f)
        parent.livingSegments = frontCount

        cameraShake = (cameraShake + 0.42f).coerceAtMost(1.0f)
        audio.playCentipedeSplit(splitX, splitY, splitZ)
        haptics?.centipedeSplit()
        spawnBurst(splitX, splitY, splitZ, 22, 1.0f, 0.38f, 0.14f, 11.5f)
        powerUpBanner = "ROZPAD!"
        powerUpBannerPulse = 0.72f
    }

    private fun spawnSpider(x: Float, z: Float, isMini: Boolean) {
        val sp = spiders.firstOrNull { !it.active } ?: return
        sp.active = true
        sp.isMini = isMini
        sp.pos.set(x, 0.52f, z)
        sp.vel.set(0f, 0f, 0f)
        sp.hp = if (isMini) 1.5f else 5.5f
        sp.maxHp = sp.hp
        sp.radius = if (isMini) 0.52f else 0.78f
        sp.telegraphTimer = if (isMini) 0.35f else 0.7f
        sp.hitFlash = 0f
        sp.carriedGems = 0
        sp.targetGemIndex = -1
        sp.hopTimer = 0.45f
        sp.eggLayTimer = 3.0f
        if (!isMini) spawnTelegraph(x, z, 0.78f, 0.16f, 0.92f)
    }

    private fun spawnSpiderEgg(x: Float, z: Float, storedGems: Int) {
        val e = eggs.firstOrNull { !it.active } ?: return
        e.active = true
        e.pos.set(x, 0.62f, z)
        e.hp = 3.2f
        e.hitFlash = 0f
        e.hatchTimer = 5.4f
        e.pulsePhase = 0f
        e.storedGems = storedGems.coerceAtLeast(1)
    }

    private fun spawnCultist(x: Float, z: Float, angle: Float) {
        val cu = cultists.firstOrNull { !it.active } ?: return
        cu.active = true
        cu.pos.set(x, 2.3f, z)
        cu.orbitAngle = angle
        cu.orbitRadius = hypot(x, z).coerceIn(10f, 18.5f)
        cu.hp = 9.5f
        cu.maxHp = 9.5f
        cu.radius = 0.92f
        cu.telegraphTimer = 0.7f
        cu.hitFlash = 0f
        cu.age = 0f
        cu.castTimer = 1.9f + rng.nextFloat() * 1.1f
        cu.bobPhase = rng.nextFloat() * 6.28f
        spawnTelegraph(x, z, 0.14f, 0.95f, 0.62f)
    }

    private fun spawnAbomination(x: Float, z: Float, angle: Float) {
        val ab = abominations.firstOrNull { !it.active } ?: return
        ab.active = true
        ab.pos.set(x, 4.6f, z)
        ab.orbitAngle = angle
        ab.spinAngle = 0f
        ab.eyePulse = 0f
        ab.hp = 34f + spawnDirector.currentWave * 6f
        ab.maxHp = ab.hp
        ab.enraged = false
        ab.radius = 1.75f
        ab.telegraphTimer = 0.85f
        ab.hitFlash = 0f
        ab.age = 0f
        ab.volleyTimer = 3.2f
        spawnTelegraph(x, z, 0.82f, 0.12f, 0.95f)
    }

    private fun spawnTendril(x: Float, z: Float) {
        val td = tendrils.firstOrNull { !it.active } ?: return
        td.active = true
        td.x = x
        td.z = z
        td.age = 0f
        td.duration = 2.9f
        td.height = 0f
        td.hp = 4.5f
        td.hitFlash = 0f
        spawnTelegraph(x, z, 0.52f, 0.12f, 0.92f)
    }

    private fun spawnEnemyBolt(
        x: Float, y: Float, z: Float, tx: Float, ty: Float, tz: Float,
        speed: Float, isFrost: Boolean = false, isBossSpiral: Boolean = false
    ) {
        val eb = enemyBolts[enemyBoltCursor]
        enemyBoltCursor = (enemyBoltCursor + 1) % enemyBolts.size
        eb.active = true
        eb.pos.set(x, y, z)
        val dx = tx - x
        val dy = ty - y
        val dz = tz - z
        val inv = 1f / sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        eb.vel.set(dx * inv * speed, dy * inv * speed, dz * inv * speed)
        eb.life = 4.8f
        eb.radius = 0.42f
        eb.isFrost = isFrost
        eb.isBossSpiral = isBossSpiral
    }

    private fun spawnShockwave(
        x: Float, z: Float, maxRadius: Float, speed: Float,
        r: Float, g: Float, b: Float, damage: Float, isPlayerOwned: Boolean
    ) {
        val sw = shockwaves[shockwaveCursor]
        shockwaveCursor = (shockwaveCursor + 1) % shockwaves.size
        sw.active = true
        sw.x = x
        sw.y = 0.22f
        sw.z = z
        sw.radius = 0.6f
        sw.maxRadius = maxRadius
        sw.speed = speed
        sw.r = r; sw.g = g; sw.b = b
        sw.damage = damage
        sw.isPlayerOwned = isPlayerOwned
        sw.hitPlayer = false
        sw.alpha = 1f
    }

    private fun spawnLaserBeam(
        sx: Float, sy: Float, sz: Float, ex: Float, ey: Float, ez: Float,
        warnDuration: Float, r: Float, g: Float, b: Float
    ) {
        val lb = laserBeams[laserBeamCursor]
        laserBeamCursor = (laserBeamCursor + 1) % laserBeams.size
        lb.active = true
        lb.startX = sx; lb.startY = sy; lb.startZ = sz
        lb.endX = ex; lb.endY = ey; lb.endZ = ez
        lb.warnTimer = warnDuration
        lb.warnDuration = warnDuration.coerceAtLeast(0.1f)
        lb.fireTimer = 0.36f
        lb.firing = false
        lb.damageApplied = false
        lb.r = r; lb.g = g; lb.b = b
    }

    private fun triggerChronoDodgeAttempt(wishMag: Float) {
        val clockLv = relicLv(RelicNode.VOID_CLOCK)
        dodgeCooldown = (1.65f * (1f - clockLv * 0.12f)).coerceAtLeast(0.85f)
        dodgeInvulnTimer = 0.34f + clockLv * 0.06f
        val dirX: Float
        val dirZ: Float
        if (wishMag > 0.1f) {
            dirX = wishDir.x
            dirZ = wishDir.z
        } else {
            dirX = -forwardFlat.x
            dirZ = -forwardFlat.z
        }
        playerVel.x = dirX * 22.5f
        playerVel.z = dirZ * 22.5f
        if (grounded) playerVel.y = 3.2f

        // Detect near-miss against enemy bolts, rushing Kamikaze, pouncing Leapers, shockwaves, or charging lasers!
        var nearMiss = false
        val p = playerPos
        for (eb in enemyBolts) {
            if (eb.active && eb.pos.distanceSqTo(p) < 5.6f * 5.6f) { nearMiss = true; break }
        }
        if (!nearMiss) {
            for (k in tacticalSystem.kamikazes) {
                if (k.active && k.pos.distanceSqTo(p) < 6.4f * 6.4f) { nearMiss = true; break }
            }
        }
        if (!nearMiss) {
            for (lp in tacticalSystem.leapers) {
                if (lp.active && (lp.pouncing || lp.coilTimer > 0f) && lp.pos.distanceSqTo(p) < 7.5f * 7.5f) {
                    nearMiss = true; break
                }
            }
        }
        if (!nearMiss) {
            for (sw in shockwaves) {
                if (sw.active && !sw.isPlayerOwned) {
                    val d = hypot(p.x - sw.x, p.z - sw.z)
                    if (kotlin.math.abs(d - sw.radius) < 3.0f) { nearMiss = true; break }
                }
            }
        }
        if (!nearMiss) {
            for (lb in laserBeams) {
                if (lb.active && Vec3.segmentToPointDistSq(lb.startX, lb.startY, lb.startZ, lb.endX, lb.endY, lb.endZ, p.x, p.y, p.z) < 3.2f * 3.2f) {
                    nearMiss = true; break
                }
            }
        }

        if (nearMiss) {
            val clockLv = relicLv(RelicNode.VOID_CLOCK)
            chronoActiveRemaining = 2.15f + clockLv * 0.40f
            chronoCounterRemaining = 3.4f + clockLv * 0.45f
            chronoFlash = 1.0f
            runChronoDodges++
            val tideLvl = metaLevel(MetaUpgrade.BLOOD_TIDE)
            if (tideLvl > 0) bloodTideRemaining = 2.6f + tideLvl * 0.8f
            powerUpBanner = "CHRONO-UNIK! KONTRA +50%"
            powerUpBannerPulse = 1.15f
            audio.playChronoDodge()
            haptics?.chronoDodge()
            spawnImpactRing(p.x, p.y - 0.5f, p.z, 0.22f, 0.94f, 1.0f, 1.35f, 0.42f)
            spawnBurst(p.x, p.y - 0.4f, p.z, 16, 0.22f, 0.94f, 1.0f, 11f)
        } else {
            audio.playDashBurst()
            haptics?.dash()
            spawnBurst(p.x, p.y - 0.6f, p.z, 7, 0.55f, 0.85f, 1.0f, 6.5f)
        }
    }

    private fun fireGrenadeLauncher(dmgMult: Float) {
        val gr = grenades[grenadeCursor]
        grenadeCursor = (grenadeCursor + 1) % grenades.size
        resolveWeaponSlotRgb(
            WeaponStyleSlot.GRENADE_LAUNCHER,
            weaponStyles[WeaponStyleSlot.GRENADE_LAUNCHER],
            activeSkin,
            slotRgbScratch
        )
        gr.active = true
        gr.isCluster = false
        gr.pos.set(muzzlePos)
        val launchSpd = 24.5f
        gr.vel.set(lookDir.x * launchSpd, lookDir.y * launchSpd + 4.8f, lookDir.z * launchSpd)
        gr.fuseTimer = 1.35f
        gr.maxFuse = 1.35f
        gr.bouncesLeft = 2
        gr.damage = (8.2f + powerTier * 1.8f) * dmgMult
        gr.blastRadius = 5.6f
        gr.spin = 0f
        gr.trailAccum = 0f
        gr.r = slotRgbScratch[0]
        gr.g = slotRgbScratch[1]
        gr.b = slotRgbScratch[2]
        gr.counterEmpowered = chronoCounterRemaining > 0f
        audio.playGrenadeLaunch()
        haptics?.grenadeLaunch()
        recoilKick = 0.85f
        cameraShake = (cameraShake + 0.26f).coerceAtMost(0.88f)
        handGlowPulse = 1.0f
        muzzleFlashPulse = 1.0f
        shotPulse = 1.0f
    }

    private fun updateGrenades(dt: Float) {
        for (gr in grenades) {
            if (!gr.active) continue
            gr.fuseTimer -= dt
            gr.spin += dt * (if (gr.isCluster) 11f else 7.5f)
            gr.vel.y -= 21.5f * dt
            gr.pos.addScaled(gr.vel, dt)

            gr.trailAccum += dt
            if (gr.trailAccum >= 0.04f) {
                gr.trailAccum = 0f
                spawnSmokePlume(gr.pos.x, gr.pos.y, gr.pos.z, 1, gr.r, gr.g, gr.b, scale = if (gr.isCluster) 0.14f else 0.24f, speed = 1.4f)
            }

            // Ground bounce
            if (gr.pos.y <= 0.26f && gr.vel.y < 0f) {
                gr.pos.y = 0.26f
                gr.vel.y = -gr.vel.y * 0.56f
                gr.vel.x *= 0.78f
                gr.vel.z *= 0.78f
                gr.bouncesLeft--
                audio.playGrenadeBounce(gr.pos.x, gr.pos.y, gr.pos.z)
                spawnBurst(gr.pos.x, 0.22f, gr.pos.z, 3, gr.r, gr.g, gr.b, 4f)
            }
            // Pillar bounce
            for (p in GameConstants.ARENA_PILLARS) {
                if (gr.pos.y <= p.height + 0.25f) {
                    val dx = gr.pos.x - p.x
                    val dz = gr.pos.z - p.z
                    val minR = p.radius + 0.26f
                    val dSq = dx * dx + dz * dz
                    if (dSq < minR * minR) {
                        val d = sqrt(dSq).coerceAtLeast(1e-3f)
                        val nx = dx / d; val nz = dz / d
                        gr.pos.x = p.x + nx * minR
                        gr.pos.z = p.z + nz * minR
                        val vn = gr.vel.x * nx + gr.vel.z * nz
                        if (vn < 0f) {
                            gr.vel.x -= 1.65f * vn * nx
                            gr.vel.z -= 1.65f * vn * nz
                            audio.playGrenadeBounce(gr.pos.x, gr.pos.y, gr.pos.z)
                        }
                    }
                }
            }
            // Direct proximity detonate on enemy
            var directHit = false
            for (b in tacticalSystem.bosses) if (b.active && b.pos.distanceSqTo(gr.pos) < (b.radius + 0.7f) * (b.radius + 0.7f)) directHit = true
            if (!directHit) for (gl in tacticalSystem.golems) if (gl.active && gl.pos.distanceSqTo(gr.pos) < 1.9f * 1.9f) directHit = true
            if (!directHit) for (kn in tacticalSystem.knights) if (kn.active && kn.pos.distanceSqTo(gr.pos) < 1.5f * 1.5f) directHit = true

            if (gr.fuseTimer <= 0f || directHit || gr.pos.y < -5f) {
                detonateGrenade(gr)
            }
        }
    }

    private fun detonateGrenade(gr: GrenadeEntity) {
        gr.active = false
        val gx = gr.pos.x; val gy = gr.pos.y.coerceAtLeast(0.3f); val gz = gr.pos.z
        audio.playGrenadeBlast(gx, gy, gz, isCluster = gr.isCluster)
        haptics?.grenadeBlast(isCluster = gr.isCluster)
        cameraShake = (cameraShake + if (gr.isCluster) 0.16f else 0.44f).coerceAtMost(0.95f)
        spawnBurst(gx, gy, gz, if (gr.isCluster) 12 else 26, gr.r, gr.g, gr.b, if (gr.isCluster) 9.5f else 14f)
        spawnImpactRing(gx, gy.coerceAtLeast(0.22f), gz, gr.r, gr.g, gr.b, if (gr.isCluster) 0.85f else 1.45f, 0.36f)
        spawnSmokePlume(gx, gy, gz, if (gr.isCluster) 3 else 7, 0.28f, 0.20f, 0.18f, scale = if (gr.isCluster) 0.28f else 0.52f, speed = 4.2f)
        applyPlayerAoEDamage(gx, gy, gz, gr.blastRadius, gr.damage)

        // Spawn cluster sub-munitions on primary grenade detonation (extra +3 when evolved!)
        if (!gr.isCluster) {
            val evolved = isWeaponEvolved(WeaponMode.GRENADE_LAUNCHER)
            if (evolved) {
                spawnShockwave(gx, gz, maxRadius = 8.4f, speed = 18.5f, r = 1.0f, g = 0.52f, b = 0.14f, damage = gr.damage * 0.65f, isPlayerOwned = true)
            }
            if (activeHeroClass == HeroClass.ALCHEMIST) {
                timeRiftRemaining = maxOf(timeRiftRemaining, 1.35f)
            }
            if (frostSlowRemaining > 0f || gr.counterEmpowered || activeHeroClass == HeroClass.ALCHEMIST) {
                spawnShockwave(gx, gz, maxRadius = 7.4f, speed = 17.0f, r = 0.26f, g = 0.92f, b = 1.0f, damage = gr.damage * 0.45f, isPlayerOwned = true)
                if (frostSlowRemaining > 0f || gr.counterEmpowered) {
                    triggerSynergyBanner("SZOK TERMICZNY!")
                }
            }
            val count = if (evolved) 8 else 5
            for (i in 0 until count) {
                val sub = grenades[grenadeCursor]
                grenadeCursor = (grenadeCursor + 1) % grenades.size
                val a = (i.toFloat() / count) * (2f * PI.toFloat()) + rng.nextFloat() * 0.4f
                sub.active = true
                sub.isCluster = true
                sub.pos.set(gx, gy + 0.35f, gz)
                sub.vel.set(cos(a) * 8.2f, 6.2f + rng.nextFloat() * 2.2f, sin(a) * 8.2f)
                sub.fuseTimer = 0.52f + rng.nextFloat() * 0.16f
                sub.maxFuse = 0.68f
                sub.bouncesLeft = 1
                sub.damage = gr.damage * 0.52f
                sub.blastRadius = if (evolved) 4.2f else 3.6f
                sub.r = gr.r; sub.g = (gr.g + 0.18f).coerceAtMost(1f); sub.b = gr.b
                sub.trailAccum = 0f
                sub.counterEmpowered = gr.counterEmpowered
            }
        }
    }

    private fun applyPlayerAoEDamage(cx: Float, cy: Float, cz: Float, radius: Float, damage: Float) {
        val rSq = radius * radius
        val center = tmpVec.set(cx, cy, cz)
        if (propExplosionDepth < 2) {
            propExplosionDepth++
            for (i in destructibles.indices) {
                val prop = destructibles[i]
                if (!prop.active) continue
                val pdx = prop.homeX - cx
                val pdz = prop.homeZ - cz
                if (pdx * pdx + pdz * pdz <= rSq) {
                    damageDestructibleProp(prop, damage)
                }
            }
            propExplosionDepth--
        }
        tacticalSystem.applyExplosionDamage(cx, cy, cz, radius, damage)
        for (sk in skulls1) {
            if (sk.active && sk.pos.distanceSqTo(center) <= rSq) {
                sk.hp -= damage; sk.hitFlash = 1f
                if (sk.hp <= 0f) {
                    sk.active = false; totalKills++; skull1Kills++
                    registerKill(false, 0.01f); dropGems(sk.pos.x, sk.pos.y, sk.pos.z, 1)
                    triggerNecroBlastIfUnlocked(sk.pos.x, sk.pos.y, sk.pos.z)
                }
            }
        }
        for (sk in skulls2) {
            if (sk.active && sk.pos.distanceSqTo(center) <= rSq) {
                sk.hp -= damage; sk.hitFlash = 1f
                if (sk.hp <= 0f) {
                    sk.active = false; totalKills++; skull2Kills++
                    registerKill(false, 0.012f); dropGems(sk.pos.x, sk.pos.y, sk.pos.z, 2)
                    triggerNecroBlastIfUnlocked(sk.pos.x, sk.pos.y, sk.pos.z)
                }
            }
        }
        for (cu in cultists) {
            if (cu.active && cu.pos.distanceSqTo(center) <= rSq) {
                cu.hp -= damage; cu.hitFlash = 1f
                if (cu.hp <= 0f) {
                    cu.active = false; totalKills++; cultistKills++
                    registerKill(true, 0.018f); dropGems(cu.pos.x, cu.pos.y, cu.pos.z, 3)
                    triggerNecroBlastIfUnlocked(cu.pos.x, cu.pos.y, cu.pos.z)
                }
            }
        }
    }

    private fun triggerNecroBlastIfUnlocked(x: Float, y: Float, z: Float) {
        val lvl = metaLevel(MetaUpgrade.NECRO_BLAST)
        if (lvl <= 0) return
        val rad = 3.2f + lvl * 0.75f
        val dmg = 2.0f + lvl * 1.4f
        spawnShockwave(x, z, maxRadius = rad, speed = 16f, r = 0.78f, g = 0.24f, b = 1.0f, damage = dmg, isPlayerOwned = true)
    }

    private fun updateShockwaves(dt: Float) {
        val p = playerPos
        for (sw in shockwaves) {
            if (!sw.active) continue
            sw.radius += sw.speed * dt
            sw.alpha = (1f - sw.radius / sw.maxRadius).coerceIn(0f, 1f)
            if (sw.isPlayerOwned) {
                if (sw.radius >= sw.maxRadius) {
                    applyPlayerAoEDamage(sw.x, 1.2f, sw.z, sw.maxRadius, sw.damage)
                    sw.active = false
                }
                continue
            }
            if (!sw.hitPlayer && p.y < GameConstants.PLAYER_EYE_HEIGHT + 1.15f) {
                val dist = hypot(p.x - sw.x, p.z - sw.z)
                if (kotlin.math.abs(dist - sw.radius) < 0.75f) {
                    sw.hitPlayer = true
                    if (dodgeInvulnTimer <= 0f) {
                        triggerDeath(DeathReason.ENEMY, DeathCause.SHOCKWAVE)
                    }
                }
            }
            if (sw.radius >= sw.maxRadius) sw.active = false
        }
    }

    private fun updateLaserBeams(dt: Float) {
        val p = playerPos
        for (lb in laserBeams) {
            if (!lb.active) continue
            if (!lb.firing) {
                lb.warnTimer -= dt
                if (lb.warnTimer <= 0f) {
                    lb.firing = true
                    audio.playLaserFire(lb.startX, lb.startY, lb.startZ)
                }
            } else {
                lb.fireTimer -= dt
                if (!lb.damageApplied) {
                    val dSq = Vec3.segmentToPointDistSq(lb.startX, lb.startY, lb.startZ, lb.endX, lb.endY, lb.endZ, p.x, p.y - 0.15f, p.z)
                    if (dSq < 1.15f * 1.15f && dodgeInvulnTimer <= 0f) {
                        // Pillars block enemy laser beams if player takes cover!
                        var occluded = false
                        for (pl in GameConstants.ARENA_PILLARS) {
                            val pDistSq = Vec3.segmentToPointDistSq(lb.startX, lb.startY, lb.startZ, p.x, p.y - 0.15f, p.z, pl.x, pl.height * 0.6f, pl.z)
                            if (pDistSq < (pl.radius + 0.15f) * (pl.radius + 0.15f)) {
                                occluded = true; break
                            }
                        }
                        if (!occluded) {
                            lb.damageApplied = true
                            triggerDeath(DeathReason.ENEMY, DeathCause.LASER_BEAM)
                        }
                    }
                }
                if (lb.fireTimer <= 0f) lb.active = false
            }
        }
    }

    private fun maybeDropPowerUp(x: Float, y: Float, z: Float, chance: Float) {
        val comboBonus = if (comboCount >= 8) 0.08f else 0f
        val effectiveChance = (chance + comboBonus + powerUpPityAccum).coerceAtMost(0.95f)
        if (rng.nextFloat() < effectiveChance) {
            powerUpPityAccum = 0f
            spawnPowerUp(x, y, z)
        } else {
            // Escalate pity smoothly on every missed drop so droughts never feel unfair
            powerUpPityAccum = (powerUpPityAccum + chance * 0.45f).coerceAtMost(0.75f)
        }
    }

    private fun spawnPowerUp(x: Float, y: Float, z: Float) {
        val pu = powerUps[powerUpCursor]
        powerUpCursor = (powerUpCursor + 1) % powerUps.size
        pu.active = true
        pu.type = PowerUpType.entries[rng.nextInt(PowerUpType.entries.size)]
        pu.pos.set(x, y.coerceAtLeast(1.1f), z)
        pu.spin = rng.nextFloat() * 6.28f
        pu.life = 18f
    }

    private fun updateTelegraphs(dt: Float) {
        for (t in telegraphs) {
            if (!t.active) continue
            t.timer -= dt
            if (t.timer <= 0f) t.active = false
        }
    }

    private fun updateSquids(dt: Float) {
        for (sq in squids) {
            if (!sq.active) continue
            sq.age += dt
            sq.hitFlash = (sq.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (sq.telegraphTimer > 0f) {
                sq.telegraphTimer -= dt
                continue
            }

            sq.orbitAngle += sq.orbitDir * 0.14f * dt
            sq.spinAngle += 0.95f * dt
            val r = 18.8f
            sq.pos.x = cos(sq.orbitAngle) * r
            sq.pos.z = sin(sq.orbitAngle) * r
            sq.pos.y = 4.4f + sin(sq.age * 1.1f) * 0.55f
            updateSquidCrystal(sq)

            sq.spawnTimer -= dt
            if (sq.spawnTimer <= 0f) {
                sq.spawnTimer = 11.0f + rng.nextFloat() * 3.5f
                val waveCount = 3 + (elapsedSeconds.toInt() / 45).coerceAtMost(4)
                for (i in 0 until waveCount) {
                    val spread = (i - waveCount * 0.5f) * 0.55f
                    spawnSkull(
                        sq.pos.x + cos(sq.spinAngle + spread) * 2.1f,
                        sq.pos.y - 0.6f,
                        sq.pos.z + sin(sq.spinAngle + spread) * 2.1f,
                        isTier2 = false
                    )
                }
            }

            if (sq.isLethal && playerPos.distanceSqTo(sq.pos) < (sq.bodyRadius + GameConstants.PLAYER_HIT_RADIUS).let { it * it }) {
                triggerDeath(DeathReason.ENEMY, DeathCause.SQUID)
                return
            }
        }
    }

    private fun updateSkulls(pool: Array<SkullEntity>, dt: Float) {
        for (sk in pool) {
            if (!sk.active) continue
            sk.age += dt
            sk.bobPhase += dt * (if (sk.isTier2) 5.5f else 3.8f)
            sk.hitFlash = (sk.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (sk.telegraphTimer > 0f) {
                sk.telegraphTimer -= dt
                continue
            }

            val tx = playerPos.x - sk.pos.x
            val ty = (playerPos.y - 0.25f) - sk.pos.y
            val tz = playerPos.z - sk.pos.z
            val dist = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.01f)
            val speed = if (sk.isTier2) 7.6f else 5.2f

            sk.dodgeCooldown = (sk.dodgeCooldown - dt).coerceAtLeast(0f)
            if (sk.isTier2 && sk.dodgeCooldown <= 0f) {
                // Skull II evades sideways relative to incoming player daggers
                for (i in 0 until 40) {
                    val d = daggers[(daggerCursor - 1 - i + daggers.size) % daggers.size]
                    if (!d.active) continue
                    val ddSq = sk.pos.distanceSqTo(d.pos)
                    if (ddSq < 25f) {
                        val side = if (rng.nextBoolean()) 1f else -1f
                        sk.dodgeDirX = (-tz / dist) * side * 9.0f
                        sk.dodgeDirZ = (tx / dist) * side * 9.0f
                        sk.dodgeCooldown = 0.55f
                        break
                    }
                }
            }

            sk.dodgeDirX *= (1f - 3.5f * dt).coerceAtLeast(0f)
            sk.dodgeDirZ *= (1f - 3.5f * dt).coerceAtLeast(0f)

            sk.pos.x += ((tx / dist) * speed + sk.dodgeDirX) * dt
            sk.pos.y += ((ty / dist) * speed * 0.72f + sin(sk.bobPhase) * 0.8f) * dt
            sk.pos.z += ((tz / dist) * speed + sk.dodgeDirZ) * dt
            sk.yaw = atan2(tx, tz)

            val hitR = sk.radius + GameConstants.PLAYER_HIT_RADIUS * 0.72f
            if (sk.isLethal && sk.pos.distanceSqTo(playerPos) < hitR * hitR) {
                triggerDeath(DeathReason.ENEMY, if (sk.isTier2) DeathCause.SKULL2 else DeathCause.SKULL1)
                return
            }
        }
    }

    private fun updateCentipedes(dt: Float) {
        for (c in centipedes) {
            if (!c.active) continue
            c.age += dt

            // Gigapede enrage phase below 35% HP
            if (c.isGigapede && !c.enraged && c.livingSegments > 0 && c.initialTotalHp > 0f) {
                var remHp = 0f
                for (seg in c.segments) {
                    if (seg.active) remHp += seg.hp.coerceAtLeast(0f)
                }
                if (remHp / c.initialTotalHp < 0.35f) {
                    c.enraged = true
                    powerUpBanner = "SZAŁ GIGAPEDA!"
                    powerUpBannerPulse = 1.15f
                    cameraShake = maxOf(cameraShake, 0.58f)
                    audio.playEnrageSting()
                    haptics?.centipedeSplit()
                    spawnBurst(c.pos.x, c.pos.y, c.pos.z, 26, 1.0f, 0.25f, 0.12f, 13f)
                }
            }

            val enrageMult = if (c.enraged) 1.32f else 1.0f
            val speedScale = (if (c.isFragment) 1.24f else 1.0f) * enrageMult
            c.slitherPhase += dt * (if (c.isGigapede) 3.7f else 4.2f) * speedScale * (if (c.enraged) 1.12f else 1.0f)
            if (c.telegraphTimer > 0f) {
                c.telegraphTimer -= dt
                continue
            }

            // Emergence sparks while bursting out of the stone floor (Devil Daggers feel)
            if (c.age < 1.1f && !c.isFragment && rng.nextFloat() < 0.42f) {
                spawnBurst(c.pos.x, 0.18f, c.pos.z, 2, if (c.isGigapede) 1f else 0.9f, if (c.isGigapede) 0.7f else 0.25f, 0.12f, 5.2f)
            }

            // Head curves aggressively toward player with serpentine oscillation + knockback decay
            val toPX = playerPos.x - c.pos.x
            val toPZ = playerPos.z - c.pos.z
            val pDist = hypot(toPX, toPZ).coerceAtLeast(0.1f)
            val turn = (if (c.isGigapede) 2.1f else 2.5f) * enrageMult * dt
            c.dirX += ((toPX / pDist) - c.dirX) * turn
            c.dirZ += ((toPZ / pDist) - c.dirZ) * turn
            val dLen = hypot(c.dirX, c.dirZ).coerceAtLeast(1e-4f)
            c.dirX /= dLen; c.dirZ /= dLen

            val perpX = -c.dirZ
            val perpZ = c.dirX
            val wave = sin(c.slitherPhase) * (if (c.isGigapede) 4.4f else 3.8f)
            val speed = (if (c.isGigapede) 6.3f else 6.8f) * speedScale

            c.pos.x += (c.dirX * speed + perpX * wave + c.knockX) * dt
            c.pos.z += (c.dirZ * speed + perpZ * wave + c.knockZ) * dt
            val baseHeight = if (c.isGigapede) 1.55f else 1.25f
            c.pos.y = baseHeight + sin(c.slitherPhase * 0.7f).coerceAtLeast(-0.3f) * (if (c.isGigapede) 1.9f else 1.6f)

            // Smooth exponential damping on physical knockback
            val damp = (1f - 6.8f * dt).coerceAtLeast(0f)
            c.knockX *= damp
            c.knockZ *= damp

            // Ring-buffer history (zero GC!)
            c.historyHead = (c.historyHead + 1) % GameConstants.CENTIPEDE_HISTORY_LEN
            c.historyX[c.historyHead] = c.pos.x
            c.historyY[c.historyHead] = c.pos.y
            c.historyZ[c.historyHead] = c.pos.z

            val spacing = if (c.isGigapede) 9 else 8
            val killRad = if (c.isGigapede) 1.45f else 1.15f
            for (i in c.segments.indices) {
                val seg = c.segments[i]
                if (!seg.active) continue
                seg.hitFlash = (seg.hitFlash - dt * 5f).coerceAtLeast(0f)
                val idx = (c.historyHead - i * spacing + GameConstants.CENTIPEDE_HISTORY_LEN * 2) % GameConstants.CENTIPEDE_HISTORY_LEN
                val prevIdx = (idx + 2) % GameConstants.CENTIPEDE_HISTORY_LEN
                seg.pos.set(c.historyX[idx], c.historyY[idx], c.historyZ[idx])
                val dx = c.historyX[prevIdx] - c.historyX[idx]
                val dz = c.historyZ[prevIdx] - c.historyZ[idx]
                if (dx * dx + dz * dz > 1e-4f) {
                    seg.yaw = atan2(dx, dz)
                } else {
                    seg.yaw = atan2(c.dirX, c.dirZ)
                }
                if (seg.pos.distanceSqTo(playerPos) < killRad * killRad) {
                    triggerDeath(DeathReason.ENEMY, if (c.isGigapede) DeathCause.GIGAPEDE else DeathCause.CENTIPEDE)
                    return
                }
            }
        }
    }

    private fun updateSpiders(dt: Float) {
        for (spIdx in spiders.indices) {
            val sp = spiders[spIdx]
            if (!sp.active) continue
            sp.age += dt
            sp.hitFlash = (sp.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (sp.telegraphTimer > 0f) {
                sp.telegraphTimer -= dt
                continue
            }

            var targetX = playerPos.x
            var targetZ = playerPos.z

            // Adult spiders hunt lying gems to steal & lay eggs
            if (!sp.isMini) {
                val gIdx = findNearestGemForSpider(spIdx, sp.pos)
                if (gIdx >= 0) {
                    val g = gems[gIdx]
                    targetX = g.pos.x
                    targetZ = g.pos.z
                    if (sp.pos.distanceSqTo(g.pos) < 1.4f * 1.4f) {
                        g.active = false
                        g.claimedBySpiderIndex = -1
                        sp.carriedGems++
                        sp.targetGemIndex = -1
                    }
                }
                if (sp.carriedGems > 0) {
                    sp.eggLayTimer -= dt
                    if (sp.eggLayTimer <= 0f) {
                        spawnSpiderEgg(sp.pos.x, sp.pos.z, sp.carriedGems)
                        sp.carriedGems = 0
                        sp.eggLayTimer = 3.8f
                    }
                }
            }

            sp.hopTimer -= dt
            if (sp.hopTimer <= 0f && sp.pos.y <= 0.56f) {
                val dx = targetX - sp.pos.x
                val dz = targetZ - sp.pos.z
                val d = hypot(dx, dz).coerceAtLeast(0.1f)
                val hopSpeed = if (sp.isMini) 10.2f else 8.2f
                sp.vel.set((dx / d) * hopSpeed, if (sp.isMini) 6.5f else 7.8f, (dz / d) * hopSpeed)
                sp.yaw = atan2(dx, dz)
                sp.hopTimer = if (sp.isMini) 0.45f else 0.72f
                audio.playSpiderHop(sp.pos.x, sp.pos.y, sp.pos.z)
            }

            sp.vel.y -= 20.0f * dt
            sp.pos.addScaled(sp.vel, dt)
            if (sp.pos.y < 0.52f) {
                sp.pos.y = 0.52f
                sp.vel.y = 0f
                sp.vel.x *= (1f - 7.5f * dt).coerceAtLeast(0f)
                sp.vel.z *= (1f - 7.5f * dt).coerceAtLeast(0f)
            }

            // Keep inside disk unless knocked off
            val r = hypot(sp.pos.x, sp.pos.z)
            if (r > GameConstants.ARENA_RADIUS - 0.8f) {
                sp.pos.x = (sp.pos.x / r) * (GameConstants.ARENA_RADIUS - 0.8f)
                sp.pos.z = (sp.pos.z / r) * (GameConstants.ARENA_RADIUS - 0.8f)
            }

            val hitR = sp.radius + GameConstants.PLAYER_HIT_RADIUS * 0.65f
            if (sp.isLethal && sp.pos.distanceSqTo(playerPos) < hitR * hitR) {
                triggerDeath(DeathReason.ENEMY, if (sp.isMini) DeathCause.SPIDER_MINI else DeathCause.SPIDER)
                return
            }
        }
    }

    private fun findNearestGemForSpider(spiderIdx: Int, pos: Vec3): Int {
        var best = -1
        var bestDistSq = Float.MAX_VALUE
        for (i in gems.indices) {
            val g = gems[i]
            if (!g.active) continue
            if (g.claimedBySpiderIndex != -1 && g.claimedBySpiderIndex != spiderIdx) continue
            val dSq = pos.distanceSqTo(g.pos)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                best = i
            }
        }
        if (best >= 0) gems[best].claimedBySpiderIndex = spiderIdx
        return best
    }

    private fun releaseSpiderClaim(sp: SpiderEntity) {
        val idx = sp.targetGemIndex
        if (idx in gems.indices) {
            gems[idx].claimedBySpiderIndex = -1
        }
        sp.targetGemIndex = -1
    }

    private fun updateEggs(dt: Float) {
        for (e in eggs) {
            if (!e.active) continue
            e.hitFlash = (e.hitFlash - dt * 5f).coerceAtLeast(0f)
            e.pulsePhase += dt * 6.5f
            e.hatchTimer -= dt
            if (e.hatchTimer <= 0f) {
                e.active = false
                val spawnCount = (1 + e.storedGems).coerceAtMost(3)
                for (i in 0 until spawnCount) {
                    spawnSpider(e.pos.x + (i - 0.5f) * 0.7f, e.pos.z, isMini = true)
                }
                spawnBurst(e.pos.x, e.pos.y, e.pos.z, 10, 0.9f, 0.2f, 0.9f, 6f)
            }
        }
    }

    private fun updateCultists(dt: Float) {
        for (cu in cultists) {
            if (!cu.active) continue
            cu.age += dt
            cu.bobPhase += dt * 2.8f
            cu.hitFlash = (cu.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (cu.telegraphTimer > 0f) {
                cu.telegraphTimer -= dt
                continue
            }

            cu.orbitAngle += 0.34f * dt
            cu.pos.x = cos(cu.orbitAngle) * cu.orbitRadius
            cu.pos.z = sin(cu.orbitAngle) * cu.orbitRadius
            cu.pos.y = 2.4f + sin(cu.bobPhase) * 0.45f
            cu.yaw = atan2(playerPos.x - cu.pos.x, playerPos.z - cu.pos.z)

            cu.castTimer -= dt
            if (cu.castTimer <= 0f) {
                cu.castTimer = 2.7f + rng.nextFloat() * 0.9f
                spawnEnemyBolt(cu.pos.x, cu.pos.y + 0.3f, cu.pos.z, playerPos.x, playerPos.y - 0.1f, playerPos.z, 13.5f)
                spawnBurst(cu.pos.x, cu.pos.y + 0.3f, cu.pos.z, 6, 0.16f, 0.95f, 0.65f, 5f)
            }

            val hitR = cu.radius + GameConstants.PLAYER_HIT_RADIUS
            if (cu.isLethal && cu.pos.distanceSqTo(playerPos) < hitR * hitR) {
                triggerDeath(DeathReason.ENEMY, DeathCause.CULTIST)
                return
            }
        }
    }

    private fun updateAbominations(dt: Float) {
        for (ab in abominations) {
            if (!ab.active) continue
            ab.age += dt

            // Elder Eye Abomination enrage phase below 35% HP
            if (!ab.enraged && ab.maxHp > 0f && (ab.hp / ab.maxHp) < 0.35f) {
                ab.enraged = true
                powerUpBanner = "SZAŁ PRADAWNEGO OKA!"
                powerUpBannerPulse = 1.15f
                cameraShake = maxOf(cameraShake, 0.58f)
                audio.playEnrageSting()
                haptics?.centipedeSplit()
                spawnBurst(ab.pos.x, ab.pos.y, ab.pos.z, 26, 0.98f, 0.16f, 0.95f, 13f)
            }

            val enrageMult = if (ab.enraged) 1.45f else 1.0f
            ab.eyePulse += dt * 4.5f * enrageMult
            ab.spinAngle += 0.72f * enrageMult * dt
            ab.hitFlash = (ab.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (ab.telegraphTimer > 0f) {
                ab.telegraphTimer -= dt
                continue
            }

            ab.orbitAngle += 0.16f * enrageMult * dt
            val targetR = 13.5f + sin(ab.age * 0.6f) * 3.5f
            ab.pos.x = cos(ab.orbitAngle) * targetR
            ab.pos.z = sin(ab.orbitAngle) * targetR
            ab.pos.y = 4.3f + sin(ab.age * 1.4f * enrageMult) * 0.85f
            ab.yaw = atan2(playerPos.x - ab.pos.x, playerPos.z - ab.pos.z)

            ab.volleyTimer -= dt
            if (ab.volleyTimer <= 0f) {
                ab.volleyTimer = (3.6f + rng.nextFloat() * 0.8f) * (if (ab.enraged) 0.62f else 1.0f)
                // Fires a 3-bolt fan normally, or a 5-bolt fan when enraged
                val halfFan = if (ab.enraged) 2 else 1
                val spreadStep = if (ab.enraged) 0.21f else 0.24f
                for (i in -halfFan..halfFan) {
                    val spread = i * spreadStep
                    val dx = playerPos.x - ab.pos.x
                    val dz = playerPos.z - ab.pos.z
                    val baseAng = atan2(dz, dx) + spread
                    val tx = ab.pos.x + cos(baseAng) * 16f
                    val tz = ab.pos.z + sin(baseAng) * 16f
                    spawnEnemyBolt(
                        ab.pos.x, ab.pos.y - 0.15f, ab.pos.z,
                        tx, playerPos.y - 0.1f, tz,
                        if (ab.enraged) 16.4f else 14.8f
                    )
                }
                spawnBurst(ab.pos.x, ab.pos.y, ab.pos.z, if (ab.enraged) 16 else 12, 0.92f, 0.12f, 0.98f, 7.5f)
            }

            val hitR = ab.radius + GameConstants.PLAYER_HIT_RADIUS
            if (ab.isLethal && ab.pos.distanceSqTo(playerPos) < hitR * hitR) {
                triggerDeath(DeathReason.ENEMY, DeathCause.ABOMINATION)
                return
            }
        }
    }

    private fun updateTendrils(dt: Float) {
        for (td in tendrils) {
            if (!td.active) continue
            td.age += dt
            td.hitFlash = (td.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (td.age >= td.duration) {
                td.active = false
                continue
            }
            // Telegraph 0.65s -> erupt to 3.8m -> retract
            td.height = when {
                td.age < 0.65f -> 0.05f
                td.age < 1.15f -> ((td.age - 0.65f) / 0.5f) * 3.8f
                td.age < 2.15f -> 3.8f
                else -> ((td.duration - td.age) / 0.75f).coerceIn(0f, 1f) * 3.8f
            }
            if (td.height > 1.2f) {
                val dx = playerPos.x - td.x
                val dz = playerPos.z - td.z
                if (dx * dx + dz * dz < 1.15f * 1.15f && playerPos.y < td.height + 0.6f) {
                    triggerDeath(DeathReason.ENEMY, DeathCause.TENDRIL)
                    return
                }
            }
        }
    }

    private fun updateEnemyBolts(dt: Float) {
        for (eb in enemyBolts) {
            if (!eb.active) continue
            eb.life -= dt
            if (eb.life <= 0f) {
                eb.active = false
                continue
            }
            eb.pos.addScaled(eb.vel, dt)
            if (eb.pos.y < 0.05f) {
                eb.active = false
                spawnBurst(eb.pos.x, 0.1f, eb.pos.z, 4, 0.18f, 0.95f, 0.65f, 4f)
                continue
            }
            // Low cover pillars reliably intercept EnemyBolts!
            var blockedByPillar = false
            for (p in GameConstants.ARENA_PILLARS) {
                if (eb.pos.y <= p.height + 0.12f) {
                    val pdx = eb.pos.x - p.x
                    val pdz = eb.pos.z - p.z
                    val pr = p.radius + eb.radius * 0.45f
                    if (pdx * pdx + pdz * pdz <= pr * pr) {
                        eb.active = false
                        spawnBurst(eb.pos.x, eb.pos.y, eb.pos.z, 7, 0.22f, 0.98f, 0.72f, 6.5f)
                        blockedByPillar = true
                        break
                    }
                }
            }
            if (blockedByPillar) continue
            val hitR = eb.radius + GameConstants.PLAYER_HIT_RADIUS * 0.58f
            if (eb.pos.distanceSqTo(playerPos) < hitR * hitR) {
                eb.active = false
                if (eb.isFrost) {
                    frostSlowRemaining = 2.2f
                }
                if (dodgeInvulnTimer <= 0f) {
                    triggerDeath(DeathReason.ENEMY, DeathCause.ELDRITCH_BOLT)
                }
                return
            }
        }
    }

    private fun updatePowerUps(dt: Float) {
        for (pu in powerUps) {
            if (!pu.active) continue
            pu.life -= dt
            pu.spin += dt * 2.8f
            if (pu.life <= 0f) {
                pu.active = false
                continue
            }
            // Gently settle near floor height
            if (pu.pos.y > 1.15f) {
                pu.pos.y = (pu.pos.y - 2.6f * dt).coerceAtLeast(1.15f)
            }
            if (pu.pos.distanceSqTo(playerPos) < 2.2f * 2.2f) {
                pu.active = false
                activatePowerUp(pu.type, pu.pos.x, pu.pos.y, pu.pos.z)
            }
        }
    }

    private fun activatePowerUp(type: PowerUpType, x: Float, y: Float, z: Float) {
        healPlayer(if (type == PowerUpType.WARD_ORB) 30 else 15)
        powerUpBanner = type.label
        powerUpBannerPulse = 1.0f
        haptics?.levelUp()
        audio.playLevelUpChord(powerTier)
        when (type) {
            PowerUpType.OVERDRIVE -> {
                overdriveRemaining = 8.0f
                spawnBurst(x, y, z, 18, 1f, 0.85f, 0.18f, 9f)
            }
            PowerUpType.TIME_RIFT -> {
                timeRiftRemaining = 7.0f
                spawnBurst(x, y, z, 18, 0.25f, 0.92f, 1f, 9f)
            }
            PowerUpType.VOID_NOVA -> {
                novaFlash = 1.0f
                cameraShake = (cameraShake + 0.65f).coerceAtMost(1f)
                spawnBurst(playerPos.x, playerPos.y - 0.5f, playerPos.z, 36, 0.85f, 0.2f, 1f, 16f)
                spawnFinisherExplosion(playerPos.x, playerPos.y - 0.6f, playerPos.z, 0.85f, 0.22f, 1.0f, heavy = true)
                val rSq = 18f * 18f
                for (eb in enemyBolts) {
                    if (eb.active && eb.pos.distanceSqTo(playerPos) < rSq) eb.active = false
                }
                for (sk in skulls1) {
                    if (sk.active && sk.pos.distanceSqTo(playerPos) < rSq) {
                        sk.active = false; totalKills++; skull1Kills++; registerKill(false)
                        spawnBurst(sk.pos.x, sk.pos.y, sk.pos.z, 6, 0.95f, 0.8f, 0.6f, 7f)
                    }
                }
                for (sk in skulls2) {
                    if (sk.active && sk.pos.distanceSqTo(playerPos) < rSq) {
                        sk.active = false; totalKills++; skull2Kills++; registerKill(false)
                        dropGems(sk.pos.x, sk.pos.y, sk.pos.z, 1)
                    }
                }
                for (cu in cultists) {
                    if (cu.active && cu.pos.distanceSqTo(playerPos) < rSq) {
                        cu.hp -= 12f
                        if (cu.hp <= 0f) {
                            cu.active = false; totalKills++; cultistKills++; registerKill(false)
                            dropGems(cu.pos.x, cu.pos.y, cu.pos.z, 2)
                        }
                    }
                }
                for (ab in abominations) {
                    if (ab.active && ab.pos.distanceSqTo(playerPos) < rSq) {
                        ab.hp -= 16f
                        ab.hitFlash = 1f
                        if (ab.hp <= 0f) {
                            ab.active = false; totalKills++; abominationKills++
                            registerKill(true, hitstopSec = 0.044f)
                            tryUnlockSkin(WeaponSkin.VERDANT)
                            dropGems(ab.pos.x, ab.pos.y, ab.pos.z, 5)
                        }
                    }
                }
                tacticalSystem.applyVoidNova(playerPos, rSq)
            }
            PowerUpType.WARD_ORB -> {
                wardCharges++
                spawnBurst(x, y, z, 18, 0.2f, 1f, 0.55f, 9f)
            }
        }
    }

    private fun dropGems(x: Float, y: Float, z: Float, count: Int) {
        val actual = if (activeArenaEvent == ArenaEventType.FRENZY_SWARM) count * 2 else count
        dropGemsRaw(x, y, z, actual)
    }

    private fun dropGemsRaw(x: Float, y: Float, z: Float, count: Int) {
        for (i in 0 until count) {
            val g = gems[gemCursor]
            gemCursor = (gemCursor + 1) % gems.size
            g.active = true
            g.pos.set(x, y, z)
            val a = rng.nextFloat() * (2f * PI.toFloat())
            val spd = 2.6f + rng.nextFloat() * 3.8f
            g.vel.set(cos(a) * spd, 4.2f + rng.nextFloat() * 3.2f, sin(a) * spd)
            g.spin = rng.nextFloat() * 6.28f
            g.grounded = false
            g.age = 0f
            g.claimedBySpiderIndex = -1
        }
    }

    private fun updateGems(dt: Float) {
        // Critical Devil Daggers mechanic: gems magnetize ONLY while NOT firing!
        val canMagnetize = gemMagnetLockout <= 0f && !frameInput.fireHeld
        var anyPulling = false

        for (g in gems) {
            if (!g.active) continue
            g.age += dt
            g.spin += dt * 3.4f

            val dx = playerPos.x - g.pos.x
            val dy = (playerPos.y - 0.45f) - g.pos.y
            val dz = playerPos.z - g.pos.z
            val distSq = dx * dx + dy * dy + dz * dz

            val magCount = perkCount(PerkType.BLOOD_MAGNET)
            val siphonBonus = metaLevel(MetaUpgrade.BLOOD_SIPHON) * 0.15f + relicLv(RelicNode.ABYSS_CROWN) * 0.15f
            val magRadius = 22f * (1f + magCount * 0.55f + siphonBonus)
            val magPull = 28f * (1f + magCount * 0.45f + siphonBonus * 0.85f)
            if (canMagnetize && distSq < magRadius * magRadius) {
                val dist = sqrt(distSq).coerceAtLeast(0.05f)
                val pull = magPull * (1.25f - (dist / magRadius).coerceIn(0f, 1f))
                g.vel.x += (dx / dist) * pull * dt
                g.vel.y += (dy / dist) * pull * dt
                g.vel.z += (dz / dist) * pull * dt
                g.grounded = false
                g.isMagnetizing = true
                anyPulling = true
            } else {
                g.vel.y -= 18.0f * dt
                g.isMagnetizing = false
            }

            g.pos.addScaled(g.vel, dt)

            val onDisk = g.pos.x * g.pos.x + g.pos.z * g.pos.z <= GameConstants.ARENA_RADIUS * GameConstants.ARENA_RADIUS
            if (onDisk && g.pos.y <= 0.55f) {
                g.pos.y = 0.55f
                if (g.vel.y < -2.2f) {
                    g.vel.y = -g.vel.y * 0.42f
                } else {
                    g.vel.y = 0f
                    g.grounded = true
                }
                g.vel.x *= (1f - 5.2f * dt).coerceAtLeast(0f)
                g.vel.z *= (1f - 5.2f * dt).coerceAtLeast(0f)
            }

            if (g.pos.y < GameConstants.VOID_DEATH_Y - 4f) {
                g.active = false
                g.claimedBySpiderIndex = -1
                continue
            }

            // Collect gem when close to player (even while firing if physically stepped on)
            if (distSq < 1.55f * 1.55f) {
                g.active = false
                g.claimedBySpiderIndex = -1
                onGemCollected()
            }
        }
        magnetActive = anyPulling
    }

    private fun onGemCollected() {
        totalGemsCollected++
        gemChimeCombo++
        gemChimeTimer = 0.9f
        audio.playGemChime(gemChimeCombo)
        handGlowPulse = (handGlowPulse + 0.35f).coerceAtMost(1.0f)

        when (powerTier) {
            1 -> if (totalGemsCollected >= GameConstants.TIER2_GEMS) {
                advanceTier(2)
            }
            2 -> if (totalGemsCollected >= GameConstants.TIER3_GEMS) {
                advanceTier(3)
            }
            3 -> {
                homingCharges++
                unspentHomingEarnedAtTier3 = homingCharges
                if (homingCharges >= GameConstants.TIER4_HOMING_UNSPENT) {
                    advanceTier(4)
                }
            }
            else -> {
                homingCharges++
            }
        }
    }

    private fun advanceTier(newTier: Int) {
        powerTier = newTier
        if (newTier > peakTier) peakTier = newTier
        healPlayer(25)
        // Exact rule: Tier 3 starts Homing at 0; Tier 4 resets Homing charges to 0
        if (newTier == 3 || newTier == 4) {
            homingCharges = 0
            unspentHomingEarnedAtTier3 = 0
        }
        hitstopRealTimer = 0.24f
        levelUpFlash = 1.0f
        handGlowPulse = 1.0f
        cameraShake = 0.5f
        haptics?.levelUp()
        audio.playLevelUpChord(newTier)
        val (r, g, b) = when (newTier) {
            2 -> Triple(1.0f, 0.5f, 0.1f)
            3 -> Triple(1.0f, 0.18f, 0.18f)
            else -> Triple(0.95f, 0.85f, 1.0f)
        }
        spawnBurst(muzzlePos.x, muzzlePos.y, muzzlePos.z, 26, r, g, b, 10.5f)
    }

    private fun spawnBurst(x: Float, y: Float, z: Float, count: Int, r: Float, g: Float, b: Float, speed: Float) {
        for (i in 0 until count) {
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            s.active = true
            s.fxKind = 0
            s.pos.set(x, y, z)
            s.vel.set(
                (rng.nextFloat() * 2f - 1f) * speed,
                (rng.nextFloat() * 2f - 0.6f) * speed,
                (rng.nextFloat() * 2f - 1f) * speed
            )
            s.r = r; s.g = g; s.b = b
            s.scale = 0.08f + rng.nextFloat() * 0.10f
            s.maxLife = 0.22f + rng.nextFloat() * 0.28f
            s.life = s.maxLife
            s.style = TrailStyle.EMBERS
            s.dirX = 0f; s.dirY = 0f; s.dirZ = 1f
            s.spinPhase = rng.nextFloat() * 360f
        }
    }

    private fun spawnImpactRing(
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float,
        scale: Float = 0.55f,
        life: Float = 0.24f
    ) {
        val s = sparks[sparkCursor]
        sparkCursor = (sparkCursor + 1) % sparks.size
        s.active = true
        s.fxKind = 1
        s.pos.set(x, y, z)
        s.vel.set(0f, 0.4f, 0f)
        s.r = r; s.g = g; s.b = b
        s.scale = scale
        s.maxLife = life
        s.life = life
        s.style = TrailStyle.VORTEX
        s.dirX = 0f; s.dirY = 1f; s.dirZ = 0f
        s.spinPhase = rng.nextFloat() * 360f
    }

    private fun spawnDirectionalStreaks(
        x: Float, y: Float, z: Float,
        count: Int,
        r: Float, g: Float, b: Float,
        speed: Float
    ) {
        for (i in 0 until count) {
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            val dx = rng.nextFloat() * 2f - 1f
            val dy = rng.nextFloat() * 1.4f - 0.35f
            val dz = rng.nextFloat() * 2f - 1f
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
            val nx = dx / len; val ny = dy / len; val nz = dz / len
            s.active = true
            s.fxKind = 2
            s.pos.set(x, y, z)
            s.vel.set(nx * speed, ny * speed, nz * speed)
            s.r = r; s.g = g; s.b = b
            s.scale = 0.08f + rng.nextFloat() * 0.07f
            s.maxLife = 0.16f + rng.nextFloat() * 0.16f
            s.life = s.maxLife
            s.style = TrailStyle.RIBBON
            s.dirX = nx; s.dirY = ny; s.dirZ = nz
            s.spinPhase = 0f
        }
    }

    private fun spawnBloodSpray(
        x: Float, y: Float, z: Float,
        count: Int,
        speed: Float,
        scaleBoost: Float = 1f
    ) {
        for (i in 0 until count) {
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            val ang = rng.nextFloat() * (2f * PI.toFloat())
            val hSpd = speed * (0.35f + rng.nextFloat() * 0.75f)
            val vx = cos(ang) * hSpd
            val vy = speed * (0.18f + rng.nextFloat() * 0.62f)
            val vz = sin(ang) * hSpd
            val len = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(0.01f)
            s.active = true
            s.fxKind = 3
            s.pos.set(x, y, z)
            s.vel.set(vx, vy, vz)
            s.r = 0.78f + rng.nextFloat() * 0.22f
            s.g = 0.03f + rng.nextFloat() * 0.05f
            s.b = 0.04f + rng.nextFloat() * 0.06f
            s.scale = (0.09f + rng.nextFloat() * 0.07f) * scaleBoost
            s.maxLife = 0.55f + rng.nextFloat() * 0.45f
            s.life = s.maxLife
            s.style = TrailStyle.RIBBON
            s.dirX = vx / len
            s.dirY = vy / len
            s.dirZ = vz / len
            s.spinPhase = rng.nextFloat() * 360f
        }
    }

    private fun spawnBloodSplat(x: Float, z: Float, scale: Float) {
        val s = sparks[sparkCursor]
        sparkCursor = (sparkCursor + 1) % sparks.size
        s.active = true
        s.fxKind = 4
        s.pos.set(x, 0.038f + rng.nextFloat() * 0.012f, z)
        s.vel.set(0f, 0f, 0f)
        s.r = 0.64f + rng.nextFloat() * 0.22f
        s.g = 0.02f + rng.nextFloat() * 0.03f
        s.b = 0.03f + rng.nextFloat() * 0.04f
        s.scale = scale.coerceIn(0.18f, 0.72f)
        s.maxLife = 1.65f + rng.nextFloat() * 0.95f
        s.life = s.maxLife
        s.style = TrailStyle.NONE
        s.dirX = 0f; s.dirY = 1f; s.dirZ = 0f
        s.spinPhase = rng.nextFloat() * 360f
    }

    private fun spawnSmokePlume(
        x: Float, y: Float, z: Float,
        count: Int,
        r: Float, g: Float, b: Float,
        scale: Float = 0.34f,
        speed: Float = 2.6f
    ) {
        for (i in 0 until count) {
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            s.active = true
            s.fxKind = 5
            s.pos.set(
                x + (rng.nextFloat() - 0.5f) * 0.48f,
                y + (rng.nextFloat() - 0.3f) * 0.28f,
                z + (rng.nextFloat() - 0.5f) * 0.48f
            )
            s.vel.set(
                (rng.nextFloat() - 0.5f) * speed,
                1.05f + rng.nextFloat() * speed * 0.65f,
                (rng.nextFloat() - 0.5f) * speed
            )
            s.r = r; s.g = g; s.b = b
            s.scale = scale * (0.78f + rng.nextFloat() * 0.48f)
            s.maxLife = 0.52f + rng.nextFloat() * 0.38f
            s.life = s.maxLife
            s.style = TrailStyle.SMOKE
            s.dirX = 0f; s.dirY = 1f; s.dirZ = 0f
            s.spinPhase = rng.nextFloat() * 360f
        }
    }

    private fun spawnCritSlash(
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float,
        scale: Float = 1.0f
    ) {
        val s = sparks[sparkCursor]
        sparkCursor = (sparkCursor + 1) % sparks.size
        s.active = true
        s.fxKind = 6
        s.pos.set(x, y, z)
        s.vel.set(0f, 0.35f, 0f)
        s.r = r; s.g = g; s.b = b
        s.scale = scale
        s.maxLife = 0.22f
        s.life = s.maxLife
        s.style = TrailStyle.RIBBON
        // Tilt slightly toward camera direction for crisp 3D slash silhouette
        s.dirX = lookDir.x; s.dirY = lookDir.y; s.dirZ = lookDir.z
        s.spinPhase = rng.nextFloat() * 360f
    }

    private fun spawnFinisherExplosion(
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float,
        heavy: Boolean
    ) {
        spawnImpactRing(x, y, z, r, g, b, scale = if (heavy) 1.35f else 0.78f, life = if (heavy) 0.42f else 0.28f)
        if (heavy) {
            spawnImpactRing(x, y + 0.15f, z, 1.0f, 0.85f, 0.42f, scale = 0.90f, life = 0.30f)
            spawnCritSlash(x, y, z, 1.0f, 0.82f, 0.34f, scale = 1.55f)
        }
        spawnDirectionalStreaks(
            x, y, z,
            count = if (heavy) 14 else 7,
            r = r, g = g, b = b,
            speed = if (heavy) 21f else 14f
        )
        // Dynamic blood spray + floor splatter decals
        if (y <= 4.5f) {
            spawnBloodSplat(x, z, if (heavy) 0.64f else 0.38f)
        }
        spawnBloodSpray(x, y, z, count = if (heavy) 14 else 7, speed = if (heavy) 11.5f else 8.2f, scaleBoost = if (heavy) 1.25f else 1.0f)
        // Volumetric billowing smoke plumes
        spawnSmokePlume(
            x, y, z,
            count = if (heavy) 7 else 4,
            r = r * 0.52f, g = g * 0.44f, b = b * 0.44f,
            scale = if (heavy) 0.52f else 0.32f,
            speed = if (heavy) 4.0f else 2.6f
        )
    }

    private fun spawnTrailParticle(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        r: Float, g: Float, b: Float,
        style: TrailStyle,
        intensity: Float
    ) {
        val s = sparks[sparkCursor]
        sparkCursor = (sparkCursor + 1) % sparks.size
        val len = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(0.01f)
        val nx = vx / len
        val ny = vy / len
        val nz = vz / len
        s.active = true
        s.fxKind = 0
        s.pos.set(x, y, z)
        s.r = r; s.g = g; s.b = b
        s.style = style
        s.dirX = nx; s.dirY = ny; s.dirZ = nz
        s.spinPhase = rng.nextFloat() * 360f
        val scBoost = 0.72f + intensity * 0.55f
        when (style) {
            TrailStyle.EMBERS -> {
                s.vel.set(
                    (rng.nextFloat() - 0.5f) * 2.2f - nx * 1.4f,
                    (rng.nextFloat() - 0.35f) * 2.0f,
                    (rng.nextFloat() - 0.5f) * 2.2f - nz * 1.4f
                )
                s.scale = 0.085f * scBoost
                s.maxLife = 0.20f + intensity * 0.16f
            }
            TrailStyle.RIBBON -> {
                s.vel.set(-nx * 0.9f, -ny * 0.9f, -nz * 0.9f)
                s.scale = 0.11f * scBoost
                s.maxLife = 0.16f + intensity * 0.10f
            }
            TrailStyle.VORTEX -> {
                s.vel.set(-nx * 0.4f, -ny * 0.4f, -nz * 0.4f)
                s.scale = 0.34f * scBoost
                s.maxLife = 0.24f + intensity * 0.14f
            }
            TrailStyle.SMOKE -> {
                s.vel.set(
                    (rng.nextFloat() - 0.5f) * 1.1f,
                    1.15f + rng.nextFloat() * 1.1f,
                    (rng.nextFloat() - 0.5f) * 1.1f
                )
                s.scale = 0.20f * scBoost
                s.maxLife = 0.34f + intensity * 0.20f
            }
            TrailStyle.NONE -> s.active = false
        }
        s.life = s.maxLife
    }

    private fun updateSparks(dt: Float) {
        val arenaRSq = (GameConstants.ARENA_RADIUS - 0.4f) * (GameConstants.ARENA_RADIUS - 0.4f)
        for (s in sparks) {
            if (!s.active) continue
            s.life -= dt
            if (s.life <= 0f) {
                s.active = false
                continue
            }
            when (s.fxKind) {
                1 -> s.spinPhase += 220f * dt
                2 -> {
                    s.vel.x *= (1f - 3.6f * dt).coerceAtLeast(0f)
                    s.vel.y *= (1f - 3.6f * dt).coerceAtLeast(0f)
                    s.vel.z *= (1f - 3.6f * dt).coerceAtLeast(0f)
                }
                3 -> {
                    // Ballistic blood droplet: gravity + drag + velocity alignment + floor splat conversion
                    s.vel.y -= 24.0f * dt
                    s.vel.x *= (1f - 1.5f * dt).coerceAtLeast(0f)
                    s.vel.z *= (1f - 1.5f * dt).coerceAtLeast(0f)
                    s.pos.addScaled(s.vel, dt)
                    val len = sqrt(s.vel.x * s.vel.x + s.vel.y * s.vel.y + s.vel.z * s.vel.z).coerceAtLeast(0.01f)
                    s.dirX = s.vel.x / len
                    s.dirY = s.vel.y / len
                    s.dirZ = s.vel.z / len
                    if (s.pos.y <= 0.045f && s.vel.y < 0f && (s.pos.x * s.pos.x + s.pos.z * s.pos.z) <= arenaRSq) {
                        s.fxKind = 4
                        s.pos.y = 0.036f + rng.nextFloat() * 0.014f
                        s.vel.set(0f, 0f, 0f)
                        s.scale = (s.scale * 2.55f).coerceIn(0.20f, 0.62f)
                        s.maxLife = 1.55f + rng.nextFloat() * 0.90f
                        s.life = s.maxLife
                        s.spinPhase = rng.nextFloat() * 360f
                    }
                    continue
                }
                4 -> {
                    // Static floor blood puddle
                    continue
                }
                5 -> {
                    // Volumetric dynamic smoke plume with thermal rise & curl turbulence
                    s.vel.y += 2.3f * dt
                    s.vel.x += cos(s.spinPhase * 0.04f) * 1.5f * dt
                    s.vel.z += sin(s.spinPhase * 0.04f) * 1.5f * dt
                    s.vel.x *= (1f - 2.3f * dt).coerceAtLeast(0f)
                    s.vel.z *= (1f - 2.3f * dt).coerceAtLeast(0f)
                    s.spinPhase += 125f * dt
                }
                6 -> {
                    // 3D Critical Slash X-arc
                    s.spinPhase += 180f * dt
                }
                else -> when (s.style) {
                    TrailStyle.EMBERS -> s.vel.y -= 10f * dt
                    TrailStyle.SMOKE -> {
                        s.vel.y += 1.4f * dt
                        s.vel.x *= (1f - 2.2f * dt).coerceAtLeast(0f)
                        s.vel.z *= (1f - 2.2f * dt).coerceAtLeast(0f)
                        s.spinPhase += 110f * dt
                    }
                    TrailStyle.VORTEX -> s.spinPhase += 420f * dt
                    TrailStyle.RIBBON -> Unit
                    TrailStyle.NONE -> Unit
                }
            }
            s.pos.addScaled(s.vel, dt)
        }
    }

    private fun seedAbyssEmbers() {
        for (e in abyssEmbers) {
            respawnEmber(e, randomHeight = true)
        }
    }

    private fun respawnEmber(e: AmbientEmberEntity, randomHeight: Boolean) {
        val a = rng.nextFloat() * (2f * PI.toFloat())
        val r = GameConstants.ARENA_RADIUS - 3.5f + rng.nextFloat() * 8.5f
        e.x = cos(a) * r
        e.z = sin(a) * r
        e.y = if (randomHeight) -6f + rng.nextFloat() * 19f else -7.5f - rng.nextFloat() * 3f
        e.riseSpeed = 0.75f + rng.nextFloat() * 2.15f
        e.driftPhase = rng.nextFloat() * 6.28f
        e.scale = 0.08f + rng.nextFloat() * 0.10f
        val roll = rng.nextFloat()
        when {
            // Eldritch abyssal teal-cyan wisp
            roll < 0.18f -> {
                e.r = 0.18f; e.g = 0.86f; e.b = 0.92f
                e.riseSpeed *= 0.78f
            }
            // Cosmic bruised-violet miasma spark
            roll < 0.34f -> {
                e.r = 0.68f; e.g = 0.28f; e.b = 0.96f
                e.riseSpeed *= 0.82f
            }
            // Deep crimson-magma cinder
            roll < 0.60f -> {
                e.r = 1.0f; e.g = 0.22f; e.b = 0.14f
            }
            // Infernal amber ember
            else -> {
                e.r = 1.0f; e.g = 0.48f; e.b = 0.12f
            }
        }
    }

    private fun updateAbyssEmbers(dt: Float) {
        for (e in abyssEmbers) {
            e.driftPhase += dt * 1.4f
            e.y += e.riseSpeed * dt
            e.x += sin(e.driftPhase) * 0.45f * dt
            e.z += cos(e.driftPhase * 0.8f) * 0.45f * dt
            if (e.y > 14f) {
                respawnEmber(e, randomHeight = false)
            }
        }
    }

    private val panOut = FloatArray(2)
    private fun updateAudioSpatial() {
        audio.updateListener(playerPos.x, playerPos.y, playerPos.z, rightFlat.x, rightFlat.z)

        var skG = 0f; var skP = 0f
        for (sk in skulls1) {
            if (!sk.active) continue
            audio.computePanAndAtten(sk.pos.x, sk.pos.y, sk.pos.z, panOut)
            if (panOut[1] > skG) { skG = panOut[1]; skP = panOut[0] }
        }
        for (sk in skulls2) {
            if (!sk.active) continue
            audio.computePanAndAtten(sk.pos.x, sk.pos.y, sk.pos.z, panOut)
            if (panOut[1] > skG) { skG = panOut[1]; skP = panOut[0] }
        }

        var sqG = 0f; var sqP = 0f
        for (sq in squids) {
            if (!sq.active) continue
            audio.computePanAndAtten(sq.pos.x, sq.pos.y, sq.pos.z, panOut)
            if (panOut[1] > sqG) { sqG = panOut[1]; sqP = panOut[0] }
        }

        var ceG = 0f; var ceP = 0f
        var rushG = 0f; var rushP = 0f; var rushD = 1f
        var bossPresence = 0f
        var bossChoir = 0f
        var enrageActive = false
        for (c in centipedes) {
            if (!c.active) continue
            audio.computePanAndAtten(c.pos.x, c.pos.y, c.pos.z, panOut)
            if (panOut[1] > ceG) { ceG = panOut[1]; ceP = panOut[0] }
            if (c.isGigapede) {
                bossPresence = maxOf(bossPresence, 0.5f + panOut[1] * 0.5f)
                if (c.enraged) enrageActive = true
            }
        }
        for (k in tacticalSystem.kamikazes) {
            if (!k.active) continue
            audio.computePanAndAtten(k.pos.x, k.pos.y, k.pos.z, panOut)
            if (panOut[1] > rushG) {
                rushG = panOut[1] * (if (k.priming) 1.35f else 0.9f)
                rushP = panOut[0]
                rushD = audio.computeDopplerRatio(k.pos.x, k.pos.y, k.pos.z, k.vel.x, k.vel.y, k.vel.z)
            }
        }
        for (lp in tacticalSystem.leapers) {
            if (!lp.active || !lp.pouncing) continue
            audio.computePanAndAtten(lp.pos.x, lp.pos.y, lp.pos.z, panOut)
            if (panOut[1] > rushG) {
                rushG = panOut[1] * 1.1f
                rushP = panOut[0]
                rushD = audio.computeDopplerRatio(lp.pos.x, lp.pos.y, lp.pos.z, lp.vel.x, lp.vel.y, lp.vel.z)
            }
        }
        for (ab in abominations) {
            if (!ab.active) continue
            audio.computePanAndAtten(ab.pos.x, ab.pos.y, ab.pos.z, panOut)
            bossPresence = maxOf(bossPresence, 0.45f + panOut[1] * 0.55f)
            if (ab.enraged) enrageActive = true
        }
        for (b in tacticalSystem.bosses) {
            if (!b.active) continue
            audio.computePanAndAtten(b.pos.x, b.pos.y, b.pos.z, panOut)
            bossPresence = maxOf(bossPresence, 0.65f + panOut[1] * 0.35f)
            if (b.phase >= 2) { enrageActive = true; bossChoir = maxOf(bossChoir, 0.65f) }
            if (b.phase >= 3) bossChoir = 1.0f
        }

        val distFromCenter = hypot(playerPos.x, playerPos.z)
        val edgeDanger = ((distFromCenter - 18.2f) / (GameConstants.ARENA_RADIUS - 18.2f)).coerceIn(0f, 1f)
        val waveIntensity = (spawnDirector.currentWave / 10f).coerceIn(0.18f, 0.65f)
        val ambInt = (waveIntensity + bossPresence * 0.35f + if (enrageActive) 0.22f else 0f).coerceIn(0.18f, 1f)
        val proximityThreat = maxOf(skG, sqG, ceG * 1.15f, rushG)
        val hpRatio = if (playerMaxHp > 0) playerHp.toFloat() / playerMaxHp.toFloat() else 1f
        val critHp = ((0.38f - hpRatio) / 0.38f).coerceIn(0f, 1f)
        val hbInt = maxOf(
            edgeDanger * 0.92f,
            (proximityThreat - 0.35f).coerceAtLeast(0f) * 1.1f,
            critHp,
            if (enrageActive) 0.72f else bossPresence * 0.45f
        ).coerceIn(0f, 1f)
        val audioTScale = if (chronoActiveRemaining > 0f) 0.42f else if (timeRiftRemaining > 0f) 0.68f else 1.0f

        var maxBossPhase = 0
        for (b in tacticalSystem.bosses) {
            if (b.active && b.phase > maxBossPhase) maxBossPhase = b.phase
        }
        audio.updateThreatLoops(skG, skP, sqG, sqP, ceG, ceP, rushG, rushP, rushD)
        audio.updateAmbient(ambInt, hbInt, criticalHp = critHp, bossChoir = bossChoir, timeScale = audioTScale)
        audio.updateMusicState(ambInt, spawnDirector.currentWave, comboCount, maxBossPhase)
    }

    private fun currentRunScore(): Int = com.example.game.data.computeRunScore(
        elapsedSeconds = elapsedSeconds,
        wave = spawnDirector.currentWave,
        kills = totalKills,
        bestCombo = bestComboThisRun,
        bossesDefeated = bossKills,
        peakTier = peakTier
    )

    private fun triggerDeath(reason: DeathReason, cause: DeathCause) {
        if (phase != GamePhase.PLAYING) return
        // Ward Shield and Player HP absorb enemy/bolt hits (Void fall is always lethal)
        if (reason != DeathReason.VOID) {
            if (wardInvulnTimer > 0f) return
            if (wardCharges > 0) {
                wardCharges--
                wardInvulnTimer = 1.45f
                novaFlash = 0.85f
                cameraShake = 0.7f
                powerUpBanner = "TARCZA ROZBITA"
                powerUpBannerPulse = 1.0f
                haptics?.levelUp()
                audio.playLevelUpChord(1)
                spawnBurst(playerPos.x, playerPos.y - 0.4f, playerPos.z, 24, 0.25f, 1.0f, 0.65f, 13f)
                for (eb in enemyBolts) {
                    if (eb.active && eb.pos.distanceSqTo(playerPos) < 10f * 10f) eb.active = false
                }
                for (sk in skulls1) {
                    if (sk.active && sk.pos.distanceSqTo(playerPos) < 7.5f * 7.5f) {
                        sk.active = false; totalKills++; skull1Kills++
                    }
                }
                return
            }

            val rawHitDamage = when (cause) {
                DeathCause.CENTIPEDE,
                DeathCause.GIGAPEDE,
                DeathCause.ABOMINATION,
                DeathCause.ABYSS_KNIGHT,
                DeathCause.KAMIKAZE,
                DeathCause.ARENA_BOSS -> 55
                DeathCause.SKULL2,
                DeathCause.SHADOW_LEAPER,
                DeathCause.NECRO_PRIEST,
                DeathCause.TENDRIL,
                DeathCause.SQUID -> 45
                else -> 34
            }
            val curseDmgMult = if (ArenaCurse.BLOOD_GLASS in activeCurses) 1.45f else 1.0f
            val aegisLv = relicLv(RelicNode.SOUL_AEGIS)
            val lavaResist = if (cause == DeathCause.LAVA_FISSURE && aegisLv > 0) {
                (1f - (0.10f + aegisLv * 0.20f)).coerceAtLeast(0.25f)
            } else 1.0f
            val hitDamage = (rawHitDamage * activeDifficulty.enemyDmgMult * curseDmgMult * lavaResist).toInt().coerceAtLeast(8)
            playerHp = (playerHp - hitDamage).coerceAtLeast(0)
            if (hasLastHitPos) {
                pushDamageMarkerFromPos(lastHitFromX, lastHitFromZ, isExplosion = cause == DeathCause.KAMIKAZE || cause == DeathCause.SHOCKWAVE)
                hasLastHitPos = false
            }
            if (playerHp > 0) {
                wardInvulnTimer = 1.05f
                damageFlash = 1.0f
                cameraShake = maxOf(cameraShake, 0.58f)
                powerUpBanner = "OBRAŻENIA -$hitDamage PŻ ($playerHp/$playerMaxHp)"
                powerUpBannerPulse = 0.85f
                haptics?.armorHit()
                audio.playCritHit(playerPos.x, playerPos.y, playerPos.z, 1)
                spawnBloodSpray(playerPos.x, playerPos.y - 0.35f, playerPos.z, count = 8, speed = 7.5f, scaleBoost = 1.15f)
                for (eb in enemyBolts) {
                    if (eb.active && eb.pos.distanceSqTo(playerPos) < 3.6f * 3.6f) eb.active = false
                }
                emitHud()
                return
            }
        }
        playerHp = 0
        gemsBankedForCurrentRun = true
        phase = GamePhase.DEAD
        deathReason = reason
        deathCause = cause
        deathFlash = 1.0f
        cameraShake = 0.75f
        haptics?.playerDeath()
        audio.playPlayerDeath(reason == DeathReason.VOID)
        audio.updateThreatLoops(0f, 0f, 0f, 0f, 0f, 0f)
        audio.updateAmbient(0f, 0f)
        input.clearHeldStates()

        if (elapsedSeconds > bestTimeSeconds) {
            isNewBest = true
            bestTimeSeconds = elapsedSeconds
            onBestTimeCandidate(elapsedSeconds)
        } else {
            isNewBest = false
        }
        if (bestComboThisRun > 0) {
            onBestComboCandidate(bestComboThisRun)
        }
        syncLegacyBestiaryCounts()
        val finalScore = currentRunScore()
        val baseGems = (totalGemsCollected - startingBonusGems).coerceAtLeast(0) + bossKills * 5
        val crownBonus = 1f + relicLv(RelicNode.ABYSS_CROWN) * 0.15f
        val mult = computeTotalGemMultiplier(activeMode, activeDifficulty, activeCurses) * crownBonus
        val gemsEarnedThisRun = (baseGems * mult).toInt().coerceAtLeast(baseGems)
        lastGemsBankEarned = gemsEarnedThisRun
        runFinishedToken++
        onRunFinished(
            RunRecord(
                timeSeconds = elapsedSeconds,
                kills = totalKills,
                bestCombo = bestComboThisRun,
                wave = spawnDirector.currentWave,
                score = finalScore,
                bossesDefeated = bossKills,
                gemsCollected = gemsEarnedThisRun
            )
        )
        onPhaseChanged(phase)
        emitHud()
    }

    private fun registerKill(heavy: Boolean, hitstopSec: Float = 0f) {
        comboCount++
        comboTimer = 3.2f
        if (comboCount > bestComboThisRun) {
            bestComboThisRun = comboCount
        }
        // Advance weapon evolution progress for currently wielded weapon
        val idx = activeWeapon.ordinal
        weaponKillCounts[idx]++
        val evoDef = WeaponEvolutions.forWeapon(activeWeapon)
        val evoReduction = relicLv(RelicNode.EVO_BRAND) + relicLv(RelicNode.DOOM_SIGIL)
        val evoThreshold = (evoDef.killThreshold - evoReduction).coerceAtLeast(3)
        if (!isWeaponEvolved(activeWeapon) && weaponKillCounts[idx] >= evoThreshold) {
            evolvedWeaponMask = evolvedWeaponMask or (1 shl idx)
            levelUpFlash = 1.0f
            powerUpBanner = "EWOLUCJA: ${evoDef.evolvedName}!"
            powerUpBannerPulse = 1.65f
            audio.playLevelUpChord(4)
            haptics?.levelUp()
            spawnImpactRing(playerPos.x, playerPos.y - 0.5f, playerPos.z, 1.0f, 0.85f, 0.25f, 1.55f, 0.45f)
            if (activeWeapon == WeaponMode.REAPER_SCYTHE) {
                healPlayer(12)
            }
        }
        // Necromancer passive: Widmowy Orszak (every 5th kill unleashes soul wave; every 25th restores +1 Ward)
        if (activeHeroClass == HeroClass.NECROMANCER) {
            necroKillCounter++
            if (necroKillCounter % 5 == 0) {
                spawnShockwave(playerPos.x, playerPos.z, maxRadius = 8.8f, speed = 20f, r = 0.68f, g = 0.30f, b = 1.0f, damage = 4.6f, isPlayerOwned = true)
                for (eb in enemyBolts) {
                    if (eb.active && eb.pos.distanceSqTo(playerPos) <= 9.0f * 9.0f) eb.active = false
                }
                if (resonanceActive) {
                    weaponKillCounts[idx]++
                    resonancePulse = 1.0f
                }
            }
            if (necroKillCounter % 25 == 0 && wardCharges < 4) {
                wardCharges++
                powerUpBanner = "PAKTOWA TARCZA +1"
                powerUpBannerPulse = 1.0f
            }
        }
        // Auto Kill-Dash in movement direction on kill
        if (lastWishMag > 0.1f && killDashCooldown <= 0f) {
            val dashBoost = 10.6f * (1f + activeHeroClass.killDashBonus + relicLv(RelicNode.MOMENTUM_RUNE) * 0.12f)
            playerVel.x += wishDir.x * dashBoost
            playerVel.z += wishDir.z * dashBoost
            killDashCooldown = 1.15f
            killDashPulse = 1.0f
            if (resonanceActive && activeHeroClass == HeroClass.SHADOW_HUNTER) {
                dodgeCooldown = (dodgeCooldown * 0.75f).coerceAtLeast(0f)
                resonancePulse = 1.0f
            }
            spawnBurst(playerPos.x, playerPos.y - 0.65f, playerPos.z, 8, 0.22f, 0.94f, 1.0f, 7.0f)
        }
        if (chronoCounterRemaining > 0f && !isSynergyOnCooldown()) {
            spawnShockwave(playerPos.x, playerPos.z, maxRadius = 6.2f, speed = 17f, r = 0.22f, g = 0.94f, b = 1.0f, damage = 4.2f, isPlayerOwned = true)
            triggerSynergyBanner("WYBUCH KONTRY!")
        }
        if (metaLevel(MetaUpgrade.BLOOD_TIDE) > 0 && comboCount % 4 == 0) {
            bloodTideRemaining = 2.2f + metaLevel(MetaUpgrade.BLOOD_TIDE) * 0.8f
        }
        if (hitstopSec > hitstopRealTimer) {
            hitstopRealTimer = hitstopSec
        }
        if (comboCount >= 10) {
            tryUnlockSkin(WeaponSkin.AMETHYST)
        }
    }

    private fun damageDestructibleProp(prop: DestructibleProp, amount: Float) {
        if (!prop.active) return
        prop.hp -= amount
        prop.hitFlash = 1.0f
        if (prop.hp > 0f) return
        prop.active = false
        val barrelFuryLv = relicLv(RelicNode.BARREL_FURY)
        val alchemistCd = if (activeHeroClass == HeroClass.ALCHEMIST) 3.5f else 0f
        prop.respawnTimer = if (prop.isBarrel) {
            (18.0f - barrelFuryLv * 2.5f - alchemistCd).coerceAtLeast(6.0f)
        } else {
            (22.0f - alchemistCd).coerceAtLeast(10.0f)
        }
        if (prop.isBarrel) {
            val blastBonus = 1f + activeHeroClass.aoeDmgBonus + relicLv(RelicNode.ASH_WRATH) * 0.20f
            val blastDmg = 14.5f * blastBonus
            val blastRadius = 6.8f * (1f + barrelFuryLv * 0.20f)
            audio.playGrenadeBlast(prop.homeX, 1.0f, prop.homeZ, isCluster = false)
            haptics?.grenadeBlast(isCluster = false)
            cameraShake = (cameraShake + 0.36f).coerceAtMost(0.9f)
            spawnBurst(prop.homeX, 1.0f, prop.homeZ, 26, 1.0f, 0.38f, 0.08f, 13.5f)
            spawnImpactRing(prop.homeX, 0.35f, prop.homeZ, 1.0f, 0.45f, 0.12f, 1.8f, 0.42f)
            spawnShockwave(prop.homeX, prop.homeZ, maxRadius = blastRadius + 0.8f, speed = 18.0f, r = 1.0f, g = 0.42f, b = 0.08f, damage = 0f, isPlayerOwned = true)
            applyPlayerAoEDamage(prop.homeX, 1.0f, prop.homeZ, blastRadius, blastDmg)
            if (resonanceActive && activeHeroClass == HeroClass.PYROMANCER) {
                spawnShockwave(prop.homeX, prop.homeZ, maxRadius = blastRadius + 3.2f, speed = 14.5f, r = 1.0f, g = 0.25f, b = 0.05f, damage = blastDmg * 0.45f, isPlayerOwned = true)
                resonancePulse = 1.0f
            }
        } else {
            // Amethyst power crystal drops 3 (+1 Alchemist) blood gems + overdrive pulse
            audio.playLevelUpChord(3)
            spawnBurst(prop.homeX, 1.35f, prop.homeZ, 18, 0.80f, 0.30f, 1.0f, 9.5f)
            val gemCount = 3 + (if (activeHeroClass == HeroClass.ALCHEMIST) 1 else 0)
            dropGems(prop.homeX, 1.35f, prop.homeZ, gemCount)
            overdriveRemaining = maxOf(overdriveRemaining, 3.6f)
            if (resonanceActive && activeHeroClass == HeroClass.ALCHEMIST) {
                timeRiftRemaining = maxOf(timeRiftRemaining, 3.4f)
                resonancePulse = 1.0f
                powerUpBanner = "ELIKSIR CHAOSU!"
            } else {
                powerUpBanner = "KRYSZTAŁ MOCY!"
            }
            powerUpBannerPulse = 1.05f
        }
    }

    private fun updateDestructiblesAndLava(dt: Float) {
        for (i in destructibles.indices) {
            val d = destructibles[i]
            if (d.hitFlash > 0f) d.hitFlash = (d.hitFlash - dt * 5.0f).coerceAtLeast(0f)
            if (!d.active) {
                d.respawnTimer -= dt
                if (d.respawnTimer <= 0f) {
                    d.active = true
                    d.hp = d.maxHp
                    d.hitFlash = 0.8f
                    spawnBurst(d.homeX, 1.0f, d.homeZ, 8, if (d.isBarrel) 1f else 0.78f, if (d.isBarrel) 0.4f else 0.28f, if (d.isBarrel) 0.1f else 1f, 4.8f)
                }
            }
        }

        // Cyclical lava fissure hazard: idle -> 3.8s orange telegraph -> 6.0s active lava
        if (lavaDamageTick > 0f) lavaDamageTick = (lavaDamageTick - dt).coerceAtLeast(0f)
        lavaHazardTimer -= dt
        when (lavaHazardPhase) {
            0 -> if (lavaHazardTimer <= 0f) {
                lavaHazardPhase = 1
                lavaHazardTimer = 3.8f
                lavaHazardAngle = rng.nextFloat() * PI.toFloat()
                lavaHazardCross = spawnDirector.currentWave >= 3
            }
            1 -> if (lavaHazardTimer <= 0f) {
                lavaHazardPhase = 2
                lavaHazardTimer = 6.0f
                audio.playGrenadeBlast(0f, 0.4f, 0f, isCluster = true)
            }
            else -> {
                val feetY = playerPos.y - GameConstants.PLAYER_EYE_HEIGHT
                if (feetY <= 0.45f && lavaDamageTick <= 0f) {
                    val ca = cos(lavaHazardAngle)
                    val sa = sin(lavaHazardAngle)
                    val perpDist1 = kotlin.math.abs(playerPos.x * ca - playerPos.z * sa)
                    val perpDist2 = if (lavaHazardCross) kotlin.math.abs(playerPos.x * sa + playerPos.z * ca) else 999f
                    if (perpDist1 <= 2.15f || perpDist2 <= 2.15f) {
                        lavaDamageTick = 0.85f
                        hasLastHitPos = false
                        triggerDeath(DeathReason.ENEMY, DeathCause.LAVA_FISSURE)
                    }
                }
                if (lavaHazardTimer <= 0f) {
                    lavaHazardPhase = 0
                    lavaHazardTimer = (14.5f - spawnDirector.currentWave * 0.45f).coerceAtLeast(8.5f)
                }
            }
        }
    }

    fun isWeaponEvolved(mode: WeaponMode): Boolean =
        (evolvedWeaponMask and (1 shl mode.ordinal)) != 0

    private fun isSynergyOnCooldown(): Boolean = activeSynergyPulse > 0.35f

    private fun triggerSynergyBanner(label: String) {
        activeSynergyText = label
        activeSynergyPulse = 1.0f
        runSynergyTriggers++
    }

    private fun onEnemyKilledCommon(kindName: String, x: Float, y: Float, z: Float) {
        runBestiaryDelta[kindName] = (runBestiaryDelta[kindName] ?: 0) + 1
        if (activeWeapon == WeaponMode.REAPER_SCYTHE) {
            val heal = (if (isWeaponEvolved(WeaponMode.REAPER_SCYTHE)) 4 else 0) + activeHeroClass.lifestealOnMelee
            if (heal > 0) healPlayer(heal)
        }
    }

    private fun syncLegacyBestiaryCounts() {
        fun put(key: String, value: Int) {
            if (value > 0) runBestiaryDelta[key] = value
        }
        put("SKULL1", skull1Kills)
        put("SKULL2", skull2Kills)
        put("SQUID", squidKills)
        put("CENTIPEDE", centipedeKills)
        put("GIGAPEDE", gigapedeKills)
        put("SPIDER", spiderKills)
        put("CULTIST", cultistKills)
        put("ABOMINATION", abominationKills)
        put("KAMIKAZE", kamikazeKills)
        put("ABYSS_KNIGHT", knightKills)
        put("SHADOW_LEAPER", leaperKills)
        put("NECRO_PRIEST", necroKills)
        put("RUNIC_GOLEM", golemKills)
        put("LASER_ARCHON", archonKills)
        put("ARENA_BOSS", bossKills)
    }

    private fun pushDamageMarkerFromPos(x: Float, z: Float, isExplosion: Boolean) {
        lastHitFromX = x
        lastHitFromZ = z
        hasLastHitPos = true
        val dx = x - playerPos.x
        val dz = z - playerPos.z
        if (dx * dx + dz * dz < 0.04f) return
        val fwd = dx * forwardFlat.x + dz * forwardFlat.z
        val rgt = dx * rightFlat.x + dz * rightFlat.z
        val relAngle = atan2(rgt, fwd)
        dmgRelAngles[dmgMarkerCursor] = relAngle
        dmgIntensities[dmgMarkerCursor] = 1.0f
        dmgIsExplosion[dmgMarkerCursor] = isExplosion
        dmgMarkerCursor = (dmgMarkerCursor + 1) % dmgIntensities.size
    }

    private fun updateBossRushDirector(dt: Float) {
        var aliveBoss = false
        for (b in tacticalSystem.bosses) {
            if (b.active) { aliveBoss = true; break }
        }
        if (aliveBoss) {
            incomingAlert = ""
            incomingAlertPulse = 0f
            return
        }
        bossRushBreatherTimer -= dt
        incomingAlert = "KOLEJNY BOSS ZA ${bossRushBreatherTimer.coerceAtLeast(0f).toInt() + 1}s"
        incomingAlertPulse = 0.85f
        if (bossRushBreatherTimer <= 0f) {
            val arch = spawnDirector.consumeNextBossArchetype()
            val angle = rng.nextFloat() * 6.28318f
            tacticalSystem.spawnBoss(cos(angle) * 15.5f, sin(angle) * 15.5f, angle, arch)
            // Small escort to keep tension high
            tacticalSystem.spawnKamikaze(cos(angle + 0.9f) * 17f, sin(angle + 0.9f) * 17f)
            bossRushBreatherTimer = 3.2f
        }
    }

    private fun applySoftAimAssist(realDt: Float) {
        var bestDot = 0.982f // ~10.8° half-cone
        var bestX = 0f
        var bestY = 0f
        var bestZ = 0f
        var found = false

        fun consider(x: Float, y: Float, z: Float) {
            val dx = x - playerPos.x
            val dy = y - playerPos.y
            val dz = z - playerPos.z
            val dSq = dx * dx + dy * dy + dz * dz
            if (dSq < 4.0f || dSq > 36f * 36f) return
            val invD = 1f / sqrt(dSq)
            val cosP = cos(pitch)
            val lx = -sin(yaw) * cosP
            val ly = sin(pitch)
            val lz = -cos(yaw) * cosP
            val dot = (dx * lx + dy * ly + dz * lz) * invD
            if (dot > bestDot) {
                bestDot = dot
                bestX = dx * invD
                bestY = dy * invD
                bestZ = dz * invD
                found = true
            }
        }

        for (b in tacticalSystem.bosses) if (b.active) consider(b.pos.x, b.pos.y, b.pos.z)
        for (gl in tacticalSystem.golems) if (gl.active) consider(gl.coreWorld.x, gl.coreWorld.y, gl.coreWorld.z)
        for (ar in tacticalSystem.archons) if (ar.active) consider(ar.pos.x, ar.pos.y, ar.pos.z)
        for (kn in tacticalSystem.knights) if (kn.active) consider(kn.pos.x, kn.pos.y, kn.pos.z)
        for (sq in squids) if (sq.active) consider(sq.crystalWorld.x, sq.crystalWorld.y, sq.crystalWorld.z)
        for (sk in skulls2) if (sk.active) consider(sk.pos.x, sk.pos.y, sk.pos.z)
        for (sk in skulls1) if (sk.active) consider(sk.pos.x, sk.pos.y, sk.pos.z)
        for (cu in cultists) if (cu.active) consider(cu.pos.x, cu.pos.y, cu.pos.z)
        for (lp in tacticalSystem.leapers) if (lp.active) consider(lp.pos.x, lp.pos.y, lp.pos.z)
        for (nc in tacticalSystem.necros) if (nc.active) consider(nc.pos.x, nc.pos.y, nc.pos.z)
        if (!found) return

        val targetYaw = atan2(-bestX, -bestZ)
        val targetPitch = kotlin.math.asin(bestY.coerceIn(-0.98f, 0.98f))
        var dyaw = targetYaw - yaw
        while (dyaw > PI.toFloat()) dyaw -= (2f * PI.toFloat())
        while (dyaw < -PI.toFloat()) dyaw += (2f * PI.toFloat())
        val pull = (realDt * 5.2f).coerceAtMost(0.22f)
        yaw += dyaw * pull
        pitch += (targetPitch - pitch) * (pull * 0.7f)
    }

    private fun tryUnlockSkin(skin: WeaponSkin) {
        if (skin.name in unlockedSkinNames) return
        unlockedSkinNames = unlockedSkinNames + skin.name
        onSkinUnlocked(skin)
        powerUpBanner = "SKÓRKA: ${skin.displayName}"
        powerUpBannerPulse = 1.15f
        audio.playLevelUpChord(powerTier)
        haptics?.levelUp()
    }

    private fun pushThreat(x: Float, z: Float, maxRange: Float, kind: Int, alwaysShow: Boolean = false) {
        val dx = x - playerPos.x
        val dz = z - playerPos.z
        val distSq = dx * dx + dz * dz
        if (distSq > maxRange * maxRange || distSq < 0.04f) return
        val dist = sqrt(distSq)
        val fwd = dx * forwardFlat.x + dz * forwardFlat.z
        val rgt = dx * rightFlat.x + dz * rightFlat.z
        val relAngle = atan2(rgt, fwd)
        // Skip targets comfortably inside forward center cone unless very close projectile
        if (!alwaysShow && kotlin.math.abs(relAngle) < 0.72f) return
        val urgency = (1f - (dist / maxRange)).coerceIn(0.15f, 1f)
        threatScratch.add(com.example.game.data.ThreatMarker(relAngle, urgency, kind))
    }

    private fun emitHudThrottled(realDt: Float) {
        hudEmitTimer += realDt
        if (hudEmitTimer >= 0.032f) {
            hudEmitTimer = 0f
            emitHud()
        }
    }

    private fun nextTierTarget(): Int = when (powerTier) {
        1 -> GameConstants.TIER2_GEMS
        2 -> GameConstants.TIER3_GEMS
        3 -> GameConstants.TIER4_HOMING_UNSPENT
        else -> 0
    }

    private fun emitHud() {
        lastTitleEmittedPhase = phase
        // Track highest-priority active worm (Gigapede > largest Centipede) for compact HUD HP bar
        var trackedWorm: CentipedeEntity? = null
        var bestScore = -1
        for (c in centipedes) {
            if (!c.active || c.livingSegments <= 0) continue
            val score = (if (c.isGigapede) 100 else 0) + c.livingSegments
            if (score > bestScore) {
                bestScore = score
                trackedWorm = c
            }
        }
        var wormHpRatio = 0f
        if (trackedWorm != null) {
            var remainingHp = 0f
            for (seg in trackedWorm.segments) {
                if (seg.active) remainingHp += seg.hp.coerceAtLeast(0f)
            }
            wormHpRatio = (remainingHp / trackedWorm.initialTotalHp.coerceAtLeast(1f)).coerceIn(0f, 1f)
        }

        // Compute off-screen / behind threat indicator arcs (up to 6 most urgent)
        threatScratch.clear()
        if (phase == GamePhase.PLAYING) {
            for (b in tacticalSystem.bosses) {
                if (b.active) pushThreat(b.pos.x, b.pos.z, 30f, kind = 3)
            }
            for (eb in enemyBolts) {
                if (eb.active) pushThreat(eb.pos.x, eb.pos.z, 13.5f, kind = 1, alwaysShow = false)
            }
            for (ab in abominations) {
                if (ab.active) pushThreat(ab.pos.x, ab.pos.z, 28f, kind = 3)
            }
            for (k in tacticalSystem.kamikazes) {
                if (k.active) pushThreat(k.pos.x, k.pos.z, 16f, kind = 1, alwaysShow = k.priming)
            }
            for (lp in tacticalSystem.leapers) {
                if (lp.active) pushThreat(lp.pos.x, lp.pos.z, 18f, kind = 0)
            }
            for (kn in tacticalSystem.knights) {
                if (kn.active) pushThreat(kn.pos.x, kn.pos.z, 20f, kind = 2)
            }
            for (nc in tacticalSystem.necros) {
                if (nc.active) pushThreat(nc.pos.x, nc.pos.z, 22f, kind = 3)
            }
            for (c in centipedes) {
                if (!c.active) continue
                for (seg in c.segments) {
                    if (seg.active) {
                        pushThreat(seg.pos.x, seg.pos.z, 24f, kind = 2)
                        break
                    }
                }
            }
            for (sk in skulls2) {
                if (sk.active) pushThreat(sk.pos.x, sk.pos.z, 17f, kind = 0)
            }
            for (sk in skulls1) {
                if (sk.active) pushThreat(sk.pos.x, sk.pos.z, 14f, kind = 0)
            }
            for (cu in cultists) {
                if (cu.active) pushThreat(cu.pos.x, cu.pos.z, 18f, kind = 0)
            }
            if (threatScratch.size > 6) {
                threatScratch.sortByDescending { it.urgency + (if (it.kind >= 2) 0.25f else if (it.kind == 1) 0.35f else 0f) }
            }
        }
        val activeThreats = if (threatScratch.isEmpty()) emptyList() else threatScratch.take(6)

        val activeBoss = tacticalSystem.bosses.firstOrNull { it.active }
        val scoreNow = currentRunScore()
        val rankNow = com.example.game.data.RunRank.fromScore(scoreNow)

        // Rim containment barrier keeps the player on the obsidian disk cleanly without void fall-off
        val voidEdgeDanger = 0f
        val speedXZ = hypot(playerVel.x, playerVel.z)
        val baseMaxCd = when (activeWeapon) {
            WeaponMode.DAGGERS -> if (overdriveRemaining > 0f) 0.08f else 0.21f
            WeaponMode.VOID_LANCE -> if (overdriveRemaining > 0f) 0.14f else 0.32f
            WeaponMode.GRENADE_LAUNCHER -> if (overdriveRemaining > 0f) 0.42f else 0.85f
            WeaponMode.REAPER_SCYTHE -> 1f
        }
        val djCharge = if (activeWeapon == WeaponMode.REAPER_SCYTHE) {
            0f
        } else if (activeWeapon == WeaponMode.GRENADE_LAUNCHER) {
            (1f - (grenadeCooldown / baseMaxCd)).coerceIn(0f, 1f)
        } else {
            (1f - (shotgunCooldown / baseMaxCd)).coerceIn(0f, 1f)
        }
        val djAimReady = activeWeapon != WeaponMode.REAPER_SCYTHE && activeWeapon != WeaponMode.GRENADE_LAUNCHER && (-lookDir.y > 0.42f) && shotgunCooldown <= 0f

        val activePerksSummary = buildList {
            if (activePerks.isNotEmpty()) {
                val counts = LinkedHashMap<PerkType, Int>()
                for (p in activePerks) {
                    counts[p] = (counts[p] ?: 0) + 1
                }
                for ((p, cnt) in counts) {
                    add(ActivePerkEntry(id = p.name, title = p.title, desc = p.desc, count = cnt))
                }
            }
        }
        val maxHpBonus = metaLevel(MetaUpgrade.BLOOD_VITALITY) * 25
        val dmgBonusPct = perkCount(PerkType.PIERCING_SIGIL) * 35 + metaLevel(MetaUpgrade.DAGGER_FORGE) * 10
        val spdBonusPct = perkCount(PerkType.STRAFE_PHANTOM) * 22 + metaLevel(MetaUpgrade.HASTE_RUNES) * 7 +
            (if (activeArenaEvent == ArenaEventType.BLOOD_SURGE) 22 else 0)
        val rateBonusPct = perkCount(PerkType.QUICKFIRE_SIGIL) * 30 +
            (if (activeArenaEvent == ArenaEventType.BLOOD_SURGE) 35 else 0)
        val magBonusPct = perkCount(PerkType.BLOOD_MAGNET) * 55 + metaLevel(MetaUpgrade.BLOOD_SIPHON) * 15
        val curEvent = activeArenaEvent

        latestHud = HudSnapshot(
            phase = phase,
            elapsedSeconds = elapsedSeconds,
            bestTimeSeconds = bestTimeSeconds,
            isNewBest = isNewBest,
            deathReason = deathReason,
            deathBreakdown = DeathBreakdown(
                causeLabel = deathCause.displayName,
                totalKills = totalKills,
                squidKills = squidKills,
                skull1Kills = skull1Kills,
                skull2Kills = skull2Kills,
                centipedeKills = centipedeKills,
                gigapedeKills = gigapedeKills,
                spiderKills = spiderKills,
                eggKills = eggKills,
                cultistKills = cultistKills,
                abominationKills = abominationKills,
                tendrilKills = tendrilKills,
                kamikazeKills = kamikazeKills,
                knightKills = knightKills,
                leaperKills = leaperKills,
                necroKills = necroKills,
                bossKills = bossKills,
                golemKills = golemKills,
                archonKills = archonKills,
                gemsCollected = totalGemsCollected,
                gemsBankEarned = lastGemsBankEarned,
                waveReached = spawnDirector.currentWave,
                peakTier = peakTier,
                perksTaken = perksTaken,
                bestCombo = bestComboThisRun,
                runScore = scoreNow,
                runRank = rankNow
            ),
            powerTier = powerTier,
            totalGems = totalGemsCollected,
            nextTierGemsTarget = nextTierTarget(),
            homingCharges = homingCharges,
            waveNumber = spawnDirector.currentWave,
            totalKills = totalKills,
            activeWeaponName = activeWeapon.label,
            activeWeaponIndex = activeWeapon.ordinal,
            secondaryWeaponName = lastSecondaryWeapon.label,
            secondaryWeaponIndex = lastSecondaryWeapon.ordinal,
            wardCharges = wardCharges,
            overdriveRemaining = overdriveRemaining,
            timeRiftRemaining = timeRiftRemaining,
            powerUpBanner = powerUpBanner,
            powerUpBannerPulse = powerUpBannerPulse,
            perkChoices = pendingPerkChoices.map { it.title },
            perkChoiceIds = pendingPerkChoices.map { it.name },
            perkChoiceDescs = pendingPerkChoices.map { it.desc },
            activePerks = activePerksSummary,
            playerHp = playerHp,
            playerMaxHp = playerMaxHp,
            maxHpBonus = maxHpBonus,
            damageFlash = damageFlash,
            damageBonusPct = dmgBonusPct,
            speedBonusPct = spdBonusPct,
            fireRateBonusPct = rateBonusPct,
            magnetBonusPct = magBonusPct,
            arenaEventTitle = curEvent?.title.orEmpty(),
            arenaEventDesc = curEvent?.desc.orEmpty(),
            arenaEventRemaining = arenaEventRemaining,
            arenaEventR = curEvent?.r ?: 1f,
            arenaEventG = curEvent?.g ?: 0.42f,
            arenaEventB = curEvent?.b ?: 0.1f,
            hitMarkerPulse = hitMarkerPulse,
            weakPointPulse = weakPointPulse,
            levelUpPulse = levelUpFlash,
            shotPulse = shotPulse,
            activeInputIsTouch = input.lastInputWasTouch,
            isHomingTargetLocked = isHomingTargetLocked,
            daggerJumpFlash = daggerJumpFlash,
            magnetActive = magnetActive,
            wormActive = trackedWorm != null,
            wormLabel = if (trackedWorm?.isGigapede == true) "GIGAPED" else "STONOGA",
            wormHpRatio = wormHpRatio,
            wormSegmentsLeft = trackedWorm?.livingSegments ?: 0,
            wormIsGigapede = trackedWorm?.isGigapede == true,
            wormEnraged = trackedWorm?.enraged == true,
            bossActive = activeBoss != null,
            bossName = activeBoss?.archetype?.displayName.orEmpty(),
            bossSubtitle = activeBoss?.archetype?.subtitle.orEmpty(),
            bossPhase = activeBoss?.phase ?: 1,
            bossHpRatio = if (activeBoss != null && activeBoss.maxHp > 0f) (activeBoss.hp / activeBoss.maxHp).coerceIn(0f, 1f) else 0f,
            bossAccentR = activeBoss?.archetype?.r ?: 1f,
            bossAccentG = activeBoss?.archetype?.g ?: 0.36f,
            bossAccentB = activeBoss?.archetype?.b ?: 0.08f,
            bossSlamWarning = activeBoss?.slamPriming == true,
            runScore = scoreNow,
            runRank = rankNow,
            comboCount = comboCount,
            comboTimerRatio = (comboTimer / 3.2f).coerceIn(0f, 1f),
            bestCombo = bestComboThisRun,
            playerSpeed = speedXZ,
            daggerJumpCharge = djCharge,
            daggerJumpAimReady = djAimReady,
            voidEdgeDanger = voidEdgeDanger,
            threatMarkers = activeThreats,
            incomingAlert = incomingAlert,
            incomingAlertPulse = incomingAlertPulse,
            activeSkinName = activeSkin.displayName,
            runMedal = MedalTier.fromSeconds(elapsedSeconds),
            dodgeCooldownRatio = (1f - dodgeCooldown / 1.65f).coerceIn(0f, 1f),
            chronoActiveRemaining = chronoActiveRemaining,
            chronoCounterRemaining = chronoCounterRemaining,
            bloodTideRemaining = bloodTideRemaining,
            frostSlowRemaining = frostSlowRemaining,
            grenadeCooldownRatio = (1f - grenadeCooldown / (if (overdriveRemaining > 0f) 0.42f else 0.85f)).coerceIn(0f, 1f),
            evolvedWeaponMask = evolvedWeaponMask,
            activeWeaponEvoProgress = (weaponKillCounts[activeWeapon.ordinal].toFloat() / WeaponEvolutions.forWeapon(activeWeapon).killThreshold.coerceAtLeast(1)).coerceIn(0f, 1f),
            activeWeaponEvolvedName = if (isWeaponEvolved(activeWeapon)) WeaponEvolutions.forWeapon(activeWeapon).evolvedName else "",
            activeModeLabel = activeMode.label,
            activeDifficultyLabel = activeDifficulty.label,
            curseGemMultiplier = computeTotalGemMultiplier(activeMode, activeDifficulty, activeCurses),
            activeCurseCount = activeCurses.size,
            damageMarkers = buildList {
                for (i in dmgIntensities.indices) {
                    if (dmgIntensities[i] > 0.02f) {
                        add(DamageDirectionMarker(dmgRelAngles[i], dmgIntensities[i], dmgIsExplosion[i]))
                    }
                }
            },
            activeSynergyText = activeSynergyText,
            activeSynergyPulse = activeSynergyPulse,
            runBestiaryDelta = if (phase == GamePhase.DEAD) HashMap(runBestiaryDelta) else emptyMap(),
            runEvolvedCount = Integer.bitCount(evolvedWeaponMask),
            runChronoDodges = runChronoDodges,
            runSynergyTriggers = runSynergyTriggers,
            runBossesDefeated = bossKills,
            runFinishedToken = runFinishedToken,
            radarBlips = buildRadarBlips(),
            doubleJumpReady = doubleJumpAvailable,
            lavaHazardActive = lavaHazardPhase == 2,
            lavaHazardWarning = lavaHazardPhase == 1,
            activeHeroLabel = activeHeroClass.shortLabel,
            activeHeroAccentHex = activeHeroClass.accentHex,
            activeRelicBadges = cachedActiveRelicBadges,
            resonanceTitle = resonanceTitle,
            resonancePulse = resonancePulse,
            killDashPulse = killDashPulse,
            playerYawRad = yaw
        )
    }

    private fun buildRadarBlips(): List<RadarBlip> {
        if (phase != GamePhase.PLAYING) return emptyList()
        radarScratch.clear()
        val maxRange = 26f
        val invR = 1f / maxRange
        fun pushBlip(wx: Float, wz: Float, kind: Int) {
            if (radarScratch.size >= 28) return
            val dx = wx - playerPos.x
            val dz = wz - playerPos.z
            val fwd = dx * forwardFlat.x + dz * forwardFlat.z
            val rgt = dx * rightFlat.x + dz * rightFlat.z
            var nx = rgt * invR
            var nz = -fwd * invR
            val dSq = nx * nx + nz * nz
            if (dSq > 1f) {
                val invD = 1f / sqrt(dSq)
                nx *= invD
                nz *= invD
            }
            radarScratch.add(RadarBlip(nx, nz, kind))
        }
        // Priority order: Boss -> Enemies -> Jump Pads -> Barrels/Crystals -> Gems
        for (b in tacticalSystem.bosses) if (b.active) pushBlip(b.pos.x, b.pos.z, 1)
        for (ab in abominations) if (ab.active) pushBlip(ab.pos.x, ab.pos.z, 1)
        for (kn in tacticalSystem.knights) if (kn.active) pushBlip(kn.pos.x, kn.pos.z, 0)
        for (gl in tacticalSystem.golems) if (gl.active) pushBlip(gl.pos.x, gl.pos.z, 0)
        for (ar in tacticalSystem.archons) if (ar.active) pushBlip(ar.pos.x, ar.pos.z, 0)
        for (sq in squids) if (sq.active) pushBlip(sq.pos.x, sq.pos.z, 0)
        for (sk in skulls2) if (sk.active) pushBlip(sk.pos.x, sk.pos.z, 0)
        for (sk in skulls1) if (sk.active) pushBlip(sk.pos.x, sk.pos.z, 0)
        for (cu in cultists) if (cu.active) pushBlip(cu.pos.x, cu.pos.z, 0)
        for (k in tacticalSystem.kamikazes) if (k.active) pushBlip(k.pos.x, k.pos.z, 0)
        for (lp in tacticalSystem.leapers) if (lp.active) pushBlip(lp.pos.x, lp.pos.z, 0)
        for (nc in tacticalSystem.necros) if (nc.active) pushBlip(nc.pos.x, nc.pos.z, 0)
        for (jp in GameConstants.JUMP_PADS) pushBlip(jp.x, jp.z, 5)
        for (d in destructibles) if (d.active) pushBlip(d.homeX, d.homeZ, if (d.isBarrel) 3 else 4)
        for (g in gems) if (g.active) pushBlip(g.pos.x, g.pos.z, 2)
        return ArrayList(radarScratch)
    }
}
