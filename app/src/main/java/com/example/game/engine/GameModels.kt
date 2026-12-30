package com.example.game.engine

import com.example.game.math.Vec3

object GameConstants {
    const val ARENA_RADIUS = 24.0f
    const val VOID_DEATH_Y = -6.5f
    const val PLAYER_EYE_HEIGHT = 2.0f
    const val PLAYER_HIT_RADIUS = 0.72f

    // Pre-allocated pool sizes (strictly exceeding prompt minimums: 220/160/120)
    const val MAX_DAGGERS = 260
    const val MAX_SPARKS = 480
    const val MAX_GEMS = 140
    const val MAX_SQUIDS = 8
    const val MAX_SKULL1 = 80
    const val MAX_SKULL2 = 40
    const val MAX_CENTIPEDES = 8
    const val CENTIPEDE_SEGMENTS = 20
    const val CENTIPEDE_HISTORY_LEN = 260
    const val MAX_SPIDERS = 26
    const val MAX_EGGS = 16
    const val MAX_TELEGRAPHS = 24
    const val MAX_ABYSS_EMBERS = 48
    const val MAX_CULTISTS = 12
    const val MAX_ABOMINATIONS = 4
    const val MAX_TENDRILS = 10
    const val MAX_ENEMY_BOLTS = 56
    const val MAX_POWERUPS = 10
    const val MAX_KAMIKAZE = 14
    const val MAX_KNIGHTS = 8
    const val MAX_LEAPERS = 12
    const val MAX_NECROS = 6
    const val MAX_BOSSES = 2
    const val MAX_GOLEMS = 6
    const val MAX_ARCHONS = 8
    const val MAX_GRENADES = 64
    const val MAX_SHOCKWAVES = 16
    const val MAX_LASER_BEAMS = 10

    // Exact 4-tier progression thresholds
    const val TIER2_GEMS = 10
    const val TIER3_GEMS = 70
    const val TIER4_HOMING_UNSPENT = 150

    // Symmetrical low obsidian cover pillars (blocks EnemyBolts & daggers, standable on top)
    val ARENA_PILLARS: Array<ArenaPillar> = arrayOf(
        ArenaPillar(x =  8.2f, z =  8.2f, radius = 1.25f, height = 1.65f),
        ArenaPillar(x = -8.2f, z =  8.2f, radius = 1.25f, height = 1.65f),
        ArenaPillar(x =  8.2f, z = -8.2f, radius = 1.25f, height = 1.65f),
        ArenaPillar(x = -8.2f, z = -8.2f, radius = 1.25f, height = 1.65f)
    )

    // Interactive jump pads launching player onto elevated sniper platforms
    val JUMP_PADS: Array<JumpPadDef> = arrayOf(
        JumpPadDef(x =  0.0f, z = -13.2f, radius = 1.45f, launchVy = 13.6f, pushX =  0.0f, pushZ = -4.2f),
        JumpPadDef(x =  0.0f, z =  13.2f, radius = 1.45f, launchVy = 13.6f, pushX =  0.0f, pushZ =  4.2f),
        JumpPadDef(x = -13.2f, z =  0.0f, radius = 1.45f, launchVy = 13.6f, pushX = -4.2f, pushZ =  0.0f),
        JumpPadDef(x =  13.2f, z =  0.0f, radius = 1.45f, launchVy = 13.6f, pushX =  4.2f, pushZ =  0.0f)
    )

    // Elevated standable stone platforms overlooking the arena
    val ELEVATED_PLATFORMS: Array<ElevatedPlatformDef> = arrayOf(
        ElevatedPlatformDef(x =   0.0f, z = -17.8f, halfW = 3.2f, halfD = 2.4f, topY = 3.1f),
        ElevatedPlatformDef(x =   0.0f, z =  17.8f, halfW = 3.2f, halfD = 2.4f, topY = 3.1f),
        ElevatedPlatformDef(x = -17.8f, z =   0.0f, halfW = 2.4f, halfD = 3.2f, topY = 3.1f),
        ElevatedPlatformDef(x =  17.8f, z =   0.0f, halfW = 2.4f, halfD = 3.2f, topY = 3.1f)
    )

    const val MAX_DESTRUCTIBLES = 10
}

data class JumpPadDef(
    val x: Float,
    val z: Float,
    val radius: Float,
    val launchVy: Float,
    val pushX: Float,
    val pushZ: Float
)

data class ElevatedPlatformDef(
    val x: Float,
    val z: Float,
    val halfW: Float,
    val halfD: Float,
    val topY: Float
)

class DestructibleProp(
    val isBarrel: Boolean,
    val homeX: Float,
    val homeZ: Float
) {
    var active = true
    var hp = if (isBarrel) 2.5f else 2.0f
    var maxHp = hp
    var respawnTimer = 0f
    var hitFlash = 0f
    var spinPhase = 0f
    val radius = if (isBarrel) 0.92f else 0.78f
}

data class ArenaPillar(
    val x: Float,
    val z: Float,
    val radius: Float,
    val height: Float
)

enum class WeaponSkin(
    val displayName: String,
    val requirementLabel: String,
    val r: Float,
    val g: Float,
    val b: Float
) {
    EMBER("ŻAR", "DOMYŚLNA", 1.00f, 0.42f, 0.10f),
    BLOODMOON("KARMAZYN", "60s BIEG", 1.00f, 0.12f, 0.22f),
    AMETHYST("AMETYST", "COMBO x10", 0.78f, 0.24f, 1.00f),
    VERDANT("OTCHŁAŃ", "PRAD. OKO", 0.18f, 1.00f, 0.56f),
    SOLARIS("SOLARIS", "GIGAPED", 1.00f, 0.90f, 0.42f)
}

enum class WeaponMode(val label: String) {
    DAGGERS("SZTYLETY"),
    VOID_LANCE("LANCA"),
    REAPER_SCYTHE("KOSA"),
    GRENADE_LAUNCHER("GRANATNIK")
}

enum class PerkType(val title: String, val desc: String) {
    BLOOD_MAGNET("MAGNES KRWI", "+55% zasięgu przyciągania klejnotów"),
    STRAFE_PHANTOM("WIDMO RUCHU", "+22% szybkości i wyższe skoki"),
    PIERCING_SIGIL("PIECZĘĆ PRZEBICIA", "+35% obrażeń i ostrzejsze ciosy"),
    ELDRITCH_CAPACITOR("KONDENSATOR", "Zabójstwa samonaprow. zwracają ładunki"),
    QUICKFIRE_SIGIL("SZYBKOSTRZAŁ", "+30% szybkostrzelności każdej broni"),
    ABYSSAL_WARD("TARCZA OTCHŁANI", "+1 ładunek widmowej ochrony")
}

enum class PowerUpType(val label: String) {
    OVERDRIVE("SZARŻA"),
    TIME_RIFT("SZCZELINA"),
    VOID_NOVA("NOWA OTCHŁANI"),
    WARD_ORB("TARCZA +1")
}

enum class DeathCause(val displayName: String) {
    NONE(""),
    VOID("UPADEK W OTCHŁAŃ"),
    SQUID("OŚMIORNICA"),
    SKULL1("RÓJ CZASZEK I"),
    SKULL2("ŁOWCA CZASZEK II"),
    CENTIPEDE("STONOGA"),
    GIGAPEDE("GIGAPED"),
    SPIDER("PAJĄK ZŁODZIEJ"),
    SPIDER_MINI("MAŁY PAJĄK"),
    CULTIST("AKOLITA OTCHŁANI"),
    ABOMINATION("PRADAWNE OKO"),
    TENDRIL("MACKA OTCHŁANI"),
    ELDRITCH_BOLT("MROCZNY POCISK"),
    KAMIKAZE("WYBUCHOWY KAMIKADZE"),
    ABYSS_KNIGHT("RYCERZ OTCHŁANI"),
    SHADOW_LEAPER("CIEŃ-SKOCZEK"),
    NECRO_PRIEST("NEKRO-KAPŁAN"),
    ARENA_BOSS("BOSS ARENY"),
    RUNIC_GOLEM("RUNICZNY GOLEM"),
    LASER_ARCHON("ARCHONT LASEROWY"),
    SHOCKWAVE("FALA UDERZENIOWA"),
    LASER_BEAM("WIĄZKA OTCHŁANI"),
    LAVA_FISSURE("SZCZELINA LAWY")
}

enum class ElementalAffix(
    val label: String,
    val r: Float,
    val g: Float,
    val b: Float
) {
    NONE("", 1f, 1f, 1f),
    FIRE("OGNISTY", 1.00f, 0.36f, 0.08f),
    FROST("LODOWY", 0.24f, 0.88f, 1.00f),
    PHANTOM("WIDMOWY", 0.28f, 1.00f, 0.64f)
}

class AmbientEmberEntity {
    var x = 0f
    var y = 0f
    var z = 0f
    var riseSpeed = 1.5f
    var driftPhase = 0f
    var scale = 0.12f
    var r = 1f
    var g = 0.35f
    var b = 0.08f
}

class DaggerEntity {
    var active = false
    var isHoming = false
    var emitLight = false
    var weaponKind = WeaponMode.DAGGERS
    var pierceLeft = 0
    var pos = Vec3()
    var prevPos = Vec3()
    var vel = Vec3()
    var damage = 1f
    var hitRadius = 0.35f
    var life = 0f
    var yaw = 0f
    var pitch = 0f
    var styleSlot = WeaponStyleSlot.DAGGER_T1
    var trailAccum = 0f
}

class EnemyBoltEntity {
    var active = false
    var pos = Vec3()
    var vel = Vec3()
    var life = 0f
    var radius = 0.42f
    var isFrost = false
    var isBossSpiral = false
}

class GrenadeEntity {
    var active = false
    var isCluster = false
    var pos = Vec3()
    var vel = Vec3()
    var fuseTimer = 1.4f
    var maxFuse = 1.4f
    var bouncesLeft = 2
    var damage = 7.5f
    var blastRadius = 5.2f
    var spin = 0f
    var r = 1.0f
    var g = 0.42f
    var b = 0.12f
    var trailAccum = 0f
    var counterEmpowered = false
}

class ShockwaveEntity {
    var active = false
    var x = 0f
    var y = 0.16f
    var z = 0f
    var radius = 0.5f
    var maxRadius = 10f
    var speed = 10f
    var r = 1f
    var g = 0.36f
    var b = 0.1f
    var hitPlayer = false
    var isPlayerOwned = false
    var damage = 0f
    var alpha = 1f
}

class LaserBeamEntity {
    var active = false
    var startX = 0f
    var startY = 2.4f
    var startZ = 0f
    var endX = 0f
    var endY = 1.4f
    var endZ = 0f
    var warnTimer = 0.85f
    var warnDuration = 0.85f
    var fireTimer = 0.38f
    var firing = false
    var r = 1.0f
    var g = 0.22f
    var b = 0.76f
    var damageApplied = false
}

class CultistEntity : EnemyBase() {
    var orbitAngle = 0f
    var orbitRadius = 14.5f
    var castTimer = 2.6f
    var bobPhase = 0f
}

class AbominationEntity : EnemyBase() {
    var orbitAngle = 0f
    var spinAngle = 0f
    var eyePulse = 0f
    var volleyTimer = 3.8f
    var enraged = false
}

class TendrilEntity {
    var active = false
    var x = 0f
    var z = 0f
    var age = 0f
    var duration = 2.6f
    var height = 0f
    var hp = 4f
    var hitFlash = 0f
}

class PowerUpEntity {
    var active = false
    var type = PowerUpType.OVERDRIVE
    var pos = Vec3()
    var spin = 0f
    var life = 16f
}

class SparkEntity {
    var active = false
    var pos = Vec3()
    var vel = Vec3()
    var r = 1f
    var g = 0.5f
    var b = 0.1f
    var scale = 0.14f
    var life = 0f
    var maxLife = 0.4f
    var style = TrailStyle.EMBERS
    var dirX = 0f
    var dirY = 0f
    var dirZ = 1f
    var spinPhase = 0f
    var fxKind = 0 // 0 = TrailStyle, 1 = RING_BURST, 2 = STREAK, 3 = BLOOD_DROP, 4 = BLOOD_SPLAT, 5 = SMOKE_PLUME, 6 = CRIT_SLASH
}

class GemEntity {
    var active = false
    var pos = Vec3()
    var vel = Vec3()
    var spin = 0f
    var grounded = false
    var isMagnetizing = false
    var age = 0f
    var claimedBySpiderIndex = -1
}

class TelegraphEntity {
    var active = false
    var x = 0f
    var z = 0f
    var r = 1f
    var g = 0.2f
    var b = 0.1f
    var timer = 0f
    var duration = 0.7f
}

enum class EnemyKind {
    SQUID,
    SKULL1,
    SKULL2,
    CENTIPEDE,
    GIGAPEDE,
    SPIDER,
    SPIDER_EGG,
    CULTIST,
    ABOMINATION,
    TENDRIL,
    KAMIKAZE,
    ABYSS_KNIGHT,
    SHADOW_LEAPER,
    NECRO_PRIEST,
    ARENA_BOSS,
    RUNIC_GOLEM,
    LASER_ARCHON
}

enum class BossArchetype(
    val displayName: String,
    val subtitle: String,
    val r: Float,
    val g: Float,
    val b: Float
) {
    EMBER_OVERLORD("WŁADCA ŻARU", "Płomienna Furia", 1.00f, 0.36f, 0.08f),
    ABYSS_COLOSSUS("KOLOS OTCHŁANI", "Pancerny Tytan", 0.92f, 0.14f, 0.28f),
    SWARM_ARCHLICH("ARCYLISZ ROJU", "Wskrzesiciel Ciemności", 0.66f, 0.26f, 1.00f)
}

open class EnemyBase {
    var active = false
    var pos = Vec3()
    var vel = Vec3()
    var yaw = 0f
    var hp = 1f
    var maxHp = 1f
    var radius = 0.7f
    var telegraphTimer = 0f
    var hitFlash = 0f
    var age = 0f
    var affix = ElementalAffix.NONE
    var affixTimer = 0f
    var strafeDir = 1f
    var aiDodgeCooldown = 0f
    var aiDodgeVelX = 0f
    var aiDodgeVelZ = 0f

    val isLethal: Boolean
        get() = active && telegraphTimer <= 0f
}

class SquidEntity : EnemyBase() {
    var orbitAngle = 0f
    var orbitDir = 1f
    var spinAngle = 0f
    var spawnTimer = 11.5f
    var crystalWorld = Vec3()
    var crystalRadius = 0.85f
    var bodyRadius = 1.42f
}

class SkullEntity : EnemyBase() {
    var isTier2 = false
    var bobPhase = 0f
    var dodgeCooldown = 0f
    var dodgeDirX = 0f
    var dodgeDirZ = 0f
}

class CentipedeSegment {
    var active = false
    var hasGem = true
    var hp = 2f
    var maxHp = 2f
    var hitFlash = 0f
    var pos = Vec3()
    var yaw = 0f
    var pitch = 0f
}

class CentipedeEntity : EnemyBase() {
    val segments = Array(GameConstants.CENTIPEDE_SEGMENTS) { CentipedeSegment() }
    val historyX = FloatArray(GameConstants.CENTIPEDE_HISTORY_LEN)
    val historyY = FloatArray(GameConstants.CENTIPEDE_HISTORY_LEN)
    val historyZ = FloatArray(GameConstants.CENTIPEDE_HISTORY_LEN)
    var historyHead = 0
    var slitherPhase = 0f
    var diveTimer = 0f
    var livingSegments = 0
    var segmentCount = 14
    var initialTotalHp = 36f
    var isGigapede = false
    var isFragment = false
    var enraged = false
    var knockX = 0f
    var knockZ = 0f
    var dirX = 0f
    var dirZ = 1f
}

class SpiderEntity : EnemyBase() {
    var isMini = false
    var carriedGems = 0
    var hopTimer = 0.5f
    var targetGemIndex = -1
    var eggLayTimer = 2.8f
}

class SpiderEggEntity : EnemyBase() {
    var hatchTimer = 5.2f
    var pulsePhase = 0f
    var storedGems = 1
}

class KamikazeEntity : EnemyBase() {
    var bobPhase = 0f
    var priming = false
    var fuseTimer = 0f
    var fuseDuration = 0.72f
    var blastRadius = 4.6f
}

class KnightEntity : EnemyBase() {
    var backCrystalWorld = Vec3()
    var backCrystalRadius = 0.74f
    var stepPhase = 0f
    var shieldFlash = 0f
    var chargeCooldown = 3.2f
}

class LeaperEntity : EnemyBase() {
    var coilTimer = 0f
    var pouncing = false
    var pounceCooldown = 1.6f
    var targetX = 0f
    var targetZ = 0f
}

class NecroEntity : EnemyBase() {
    var orbitAngle = 0f
    var orbitRadius = 15.2f
    var summonTimer = 3.6f
    var boltTimer = 2.8f
    var wardPulse = 0f
    var auraRadius = 6.8f
    var bobPhase = 0f
}

class ArenaBossEntity : EnemyBase() {
    var archetype = BossArchetype.EMBER_OVERLORD
    var phase = 1
    var attackTimer = 2.2f
    var specialTimer = 5.4f
    var slamPriming = false
    var slamTimer = 0f
    var slamX = 0f
    var slamZ = 0f
    var slamRadius = 6.2f
    var spinAngle = 0f
    var orbitAngle = 0f
    var eyePulse = 0f
    var spiralTimer = 3.2f
    var beamTimer = 6.0f
    var shieldPulse = 0f
}

class GolemEntity : EnemyBase() {
    var stepPhase = 0f
    var slabAngle = 0f
    var slamCooldown = 3.4f
    var slamPriming = false
    var slamTimer = 0f
    var coreWorld = Vec3()
    var coreRadius = 0.85f
}

class ArchonEntity : EnemyBase() {
    var orbitAngle = 0f
    var orbitRadius = 16.5f
    var bobPhase = 0f
    var aimCooldown = 2.6f
    var chargingBeam = false
    var chargeTimer = 0f
    var targetX = 0f
    var targetY = 1.6f
    var targetZ = 0f
    var wingAngle = 0f
}
