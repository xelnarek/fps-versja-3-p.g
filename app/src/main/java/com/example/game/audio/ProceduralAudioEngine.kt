package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure Kotlin real-time stereo PCM synthesizer with 3D spatial panning and
 * inverse-distance attenuation. Zero external MP3/WAV files.
 */
class ProceduralAudioEngine {
    companion object {
        private const val SAMPLE_RATE = 44100
        private const val CHUNK_FRAMES = 512
        private const val MAX_VOICES = 36
        private const val TWO_PI = (2.0 * PI).toFloat()
        private const val REVERB_LEN_L = 7411  // ~168ms at 44.1kHz (prime-ish to avoid ringing)
        private const val REVERB_LEN_R = 10007 // ~227ms at 44.1kHz
    }

    private enum class VoiceKind {
        NONE,
        SPRAY_SHOT,
        SHOTGUN_SHOT,
        HOMING_SHOT,
        GEM_CHIME,
        SPAWN_BASS,
        ENEMY_HIT,
        ENEMY_DEFLECT,
        ENEMY_DEATH,
        HIT_TICK,
        LEVEL_UP_CHORD,
        PLAYER_DEATH,
        SPIDER_HOP,
        ARMOR_CRUNCH,
        GEM_SHATTER,
        CENTIPEDE_SPLIT,
        ENRAGE_STING,
        CRIT_HIT,
        GRENADE_LAUNCH,
        GRENADE_BOUNCE,
        GRENADE_BLAST,
        CLUSTER_POP,
        CHRONO_WHOOSH,
        DASH_BURST,
        LASER_CHARGE,
        LASER_FIRE,
        GOLEM_SLAM,
        ELEMENTAL_BURST,
        FLANK_STING
    }

    private class Voice {
        @Volatile var active = false
        var kind = VoiceKind.NONE
        var age = 0f
        var duration = 0.1f
        var phase = 0f
        var phase2 = 0f
        var phase3 = 0f
        var baseFreq = 440f
        var gain = 1f
        var pan = 0f
        var lpState = 0f
        var affectByTimeScale = true
        var extraTag = 0 // elemental type or variant
    }

    private val voices = Array(MAX_VOICES) { Voice() }
    private var voiceCursor = 0
    private val rng = Random(991)

    // Zero-GC stereo cathedral ping-pong delay/reverb buffers
    private val revBufL = FloatArray(REVERB_LEN_L)
    private val revBufR = FloatArray(REVERB_LEN_R)
    private var revIdxL = 0
    private var revIdxR = 0
    private var revLpL = 0f
    private var revLpR = 0f
    private var masterLpL = 0f
    private var masterLpR = 0f

    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile var sfxVolume = 0.85f
    @Volatile var ambientVolume = 0.65f
    @Volatile var reverbAmount = 0.58f
    @Volatile var isMuted = false

    // Spatialized continuous threat loops
    @Volatile private var skullLoopGain = 0f
    @Volatile private var skullLoopPan = 0f
    @Volatile private var skullLoopPitch = 1f
    @Volatile private var squidLoopGain = 0f
    @Volatile private var squidLoopPan = 0f
    @Volatile private var centipedeLoopGain = 0f
    @Volatile private var centipedeLoopPan = 0f
    @Volatile private var rushLoopGain = 0f
    @Volatile private var rushLoopPan = 0f

    // Adaptive procedural soundtrack state
    @Volatile private var musicIntensity = 0.25f
    @Volatile private var musicWave = 1
    @Volatile private var musicCombo = 0
    @Volatile private var musicBossPhase = 0
    private var musicStepTimer = 0f
    private var musicStepIdx = 0
    private var kickEnv = 0f
    private var kickPhase = 0f
    private var arpPhase = 0f
    private var arpEnv = 0f
    private var arpLp = 0f
    private var brassPhaseA = 0f
    private var brassPhaseB = 0f
    private val dMinorArpHz = floatArrayOf(146.83f, 174.61f, 220.00f, 174.61f, 130.81f, 164.81f, 196.00f, 146.83f)

    fun updateMusicState(intensity: Float, wave: Int, combo: Int, bossPhase: Int) {
        musicIntensity = intensity.coerceIn(0f, 1f)
        musicWave = wave.coerceAtLeast(1)
        musicCombo = combo.coerceAtLeast(0)
        musicBossPhase = bossPhase.coerceIn(0, 3)
    }
    @Volatile private var rushLoopDoppler = 1f

    // Dynamic ambient drone, boss choir, critical HP & Chrono-Dodge time-dilation
    @Volatile private var ambientIntensity = 0.25f
    @Volatile private var bossChoirIntensity = 0f
    @Volatile private var heartbeatIntensity = 0f
    @Volatile private var criticalHpIntensity = 0f
    @Volatile private var timeScaleAudio = 1f

    private var skullPhase = 0f
    private var squidPhase = 0f
    private var centipedePhase = 0f
    private var centipedeMod = 0f
    private var rushPhase = 0f
    private var dronePhaseA = 0f
    private var dronePhaseB = 0f
    private var choirPhaseA = 0f
    private var choirPhaseB = 0f
    private var windLp = 0f
    private var droneLfoPhase = 0f
    private var heartbeatPhase = 0f
    private var heartbeatSubPhase = 0f
    private var tinnitusPhase = 0f
    private var tinnitusLfo = 0f
    private var droneLpState = 0f
    private var smoothMuffle = 1f

    // Listener snapshot updated once per simulation frame (zero allocations)
    @Volatile private var listenerX = 0f
    @Volatile private var listenerY = 2f
    @Volatile private var listenerZ = 0f
    @Volatile private var listenerRightX = 1f
    @Volatile private var listenerRightZ = 0f

    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (running) return
        running = true
        audioThread = Thread({ mixLoop() }, "InfernalAudioThread").apply {
            priority = (Thread.NORM_PRIORITY + 1).coerceAtMost(Thread.MAX_PRIORITY)
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try {
            audioThread?.join(300)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        audioThread = null
        releaseTrack()
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun updateListener(x: Float, y: Float, z: Float, rightX: Float, rightZ: Float) {
        listenerX = x
        listenerY = y
        listenerZ = z
        listenerRightX = rightX
        listenerRightZ = rightZ
    }

    fun updateThreatLoops(
        skullGain: Float, skullPan: Float,
        squidGain: Float, squidPan: Float,
        centipedeGain: Float, centipedePan: Float,
        rushGain: Float = 0f, rushPan: Float = 0f, rushDoppler: Float = 1f
    ) {
        skullLoopGain = skullGain.coerceIn(0f, 1f)
        skullLoopPan = skullPan.coerceIn(-1f, 1f)
        squidLoopGain = squidGain.coerceIn(0f, 1f)
        squidLoopPan = squidPan.coerceIn(-1f, 1f)
        centipedeLoopGain = centipedeGain.coerceIn(0f, 1f)
        centipedeLoopPan = centipedePan.coerceIn(-1f, 1f)
        rushLoopGain = rushGain.coerceIn(0f, 1f)
        rushLoopPan = rushPan.coerceIn(-1f, 1f)
        rushLoopDoppler = rushDoppler.coerceIn(0.65f, 1.55f)
    }

    fun updateAmbient(
        intensity: Float,
        heartbeat: Float,
        criticalHp: Float = 0f,
        bossChoir: Float = 0f,
        timeScale: Float = 1f
    ) {
        ambientIntensity = intensity.coerceIn(0f, 1f)
        heartbeatIntensity = heartbeat.coerceIn(0f, 1f)
        criticalHpIntensity = criticalHp.coerceIn(0f, 1f)
        bossChoirIntensity = bossChoir.coerceIn(0f, 1f)
        timeScaleAudio = timeScale.coerceIn(0.32f, 1.0f)
    }

    fun computeDopplerRatio(wx: Float, wy: Float, wz: Float, vx: Float, vy: Float, vz: Float): Float {
        val dx = listenerX - wx
        val dy = listenerY - wy
        val dz = listenerZ - wz
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.5f)
        val approachSpeed = (vx * dx + vy * dy + vz * dz) / dist
        return (1f + approachSpeed * 0.022f).coerceIn(0.72f, 1.48f)
    }

    fun computePanAndAtten(wx: Float, wy: Float, wz: Float, outPanAtten: FloatArray) {
        val dx = wx - listenerX
        val dy = wy - listenerY
        val dz = wz - listenerZ
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.8f)
        // Inverse-distance falloff tuned for 24m radius arena
        val atten = (3.4f / (3.4f + dist * 0.62f)).coerceIn(0.03f, 1f)
        val dotRight = (dx * listenerRightX + dz * listenerRightZ) / dist
        outPanAtten[0] = dotRight.coerceIn(-0.92f, 0.92f)
        outPanAtten[1] = atten
    }

    fun playSprayShot(tier: Int) {
        spawnVoice(
            kind = VoiceKind.SPRAY_SHOT,
            duration = 0.055f,
            freq = 660f + tier * 110f + rng.nextFloat() * 140f,
            gain = 0.22f,
            pan = 0.14f
        )
    }

    fun playShotgunShot(tier: Int) {
        spawnVoice(
            kind = VoiceKind.SHOTGUN_SHOT,
            duration = 0.22f,
            freq = 165f + tier * 18f,
            gain = 0.56f,
            pan = 0.08f
        )
    }

    fun playHomingShot() {
        spawnVoice(
            kind = VoiceKind.HOMING_SHOT,
            duration = 0.18f,
            freq = 920f + rng.nextFloat() * 120f,
            gain = 0.34f,
            pan = 0.12f
        )
    }

    fun playGemChime(combo: Int) {
        val semitone = (combo.coerceAtMost(12))
        val pitch = 587.33f * (1f + semitone * 0.055f)
        spawnVoice(
            kind = VoiceKind.GEM_CHIME,
            duration = 0.26f,
            freq = pitch,
            gain = 0.32f,
            pan = 0f
        )
    }

    fun playSpawnBass(wx: Float, wy: Float, wz: Float) {
        val p = panOf(wx, wz)
        val g = attenOf(wx, wy, wz) * 0.65f
        spawnVoice(VoiceKind.SPAWN_BASS, 0.58f, 62f, g, p)
    }

    fun playEnemyHit(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.ENEMY_HIT,
            duration = 0.07f,
            freq = 260f + rng.nextFloat() * 90f,
            gain = attenOf(wx, wy, wz) * 0.28f,
            pan = panOf(wx, wz)
        )
    }

    fun playHitTick(streak: Int) {
        val f = 980f + streak.coerceAtMost(18) * 65f
        spawnVoice(VoiceKind.HIT_TICK, 0.042f, f, 0.22f, 0f)
    }

    fun playCritHit(wx: Float, wy: Float, wz: Float, streak: Int) {
        val pitchBoost = 1f + streak.coerceAtMost(14) * 0.03f
        spawnVoice(
            kind = VoiceKind.CRIT_HIT,
            duration = 0.16f,
            freq = 1280f * pitchBoost,
            gain = (0.34f + attenOf(wx, wy, wz) * 0.22f).coerceAtMost(0.54f),
            pan = panOf(wx, wz) * 0.65f
        )
    }

    fun playEnemyDeflect(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.ENEMY_DEFLECT,
            duration = 0.14f,
            freq = 1480f + rng.nextFloat() * 240f,
            gain = attenOf(wx, wy, wz) * 0.40f,
            pan = panOf(wx, wz)
        )
    }

    fun playEnemyDeath(wx: Float, wy: Float, wz: Float, heavy: Boolean) {
        spawnVoice(
            kind = VoiceKind.ENEMY_DEATH,
            duration = if (heavy) 0.55f else 0.24f,
            freq = if (heavy) 95f else 185f,
            gain = attenOf(wx, wy, wz) * (if (heavy) 0.72f else 0.44f),
            pan = panOf(wx, wz)
        )
    }

    fun playSpiderHop(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.SPIDER_HOP,
            duration = 0.09f,
            freq = 150f + rng.nextFloat() * 40f,
            gain = attenOf(wx, wy, wz) * 0.30f,
            pan = panOf(wx, wz)
        )
    }

    fun playArmorCrunch(wx: Float, wy: Float, wz: Float, heavy: Boolean) {
        spawnVoice(
            kind = VoiceKind.ARMOR_CRUNCH,
            duration = if (heavy) 0.14f else 0.09f,
            freq = (if (heavy) 115f else 175f) + rng.nextFloat() * 45f,
            gain = attenOf(wx, wy, wz) * (if (heavy) 0.52f else 0.36f),
            pan = panOf(wx, wz)
        )
    }

    fun playGemShatter(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.GEM_SHATTER,
            duration = 0.24f,
            freq = 1320f + rng.nextFloat() * 420f,
            gain = attenOf(wx, wy, wz) * 0.48f,
            pan = panOf(wx, wz)
        )
    }

    fun playCentipedeSplit(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.CENTIPEDE_SPLIT,
            duration = 0.46f,
            freq = 84f,
            gain = attenOf(wx, wy, wz) * 0.78f,
            pan = panOf(wx, wz)
        )
    }

    fun playEnrageSting() {
        spawnVoice(
            kind = VoiceKind.ENRAGE_STING,
            duration = 0.92f,
            freq = 92f,
            gain = 0.72f,
            pan = 0f
        )
    }

    fun playLevelUpChord(tier: Int) {
        val root = when (tier) {
            2 -> 220f
            3 -> 293.66f
            else -> 392f
        }
        spawnVoice(VoiceKind.LEVEL_UP_CHORD, 0.85f, root, 0.58f, 0f)
    }

    fun playPlayerDeath(isVoid: Boolean) {
        spawnVoice(
            kind = VoiceKind.PLAYER_DEATH,
            duration = 1.05f,
            freq = if (isVoid) 78f else 110f,
            gain = 0.78f,
            pan = 0f,
            affectedByTime = false
        )
    }

    fun playGrenadeLaunch() {
        spawnVoice(VoiceKind.GRENADE_LAUNCH, 0.28f, 118f, 0.64f, 0.12f)
    }

    fun playGrenadeBounce(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.GRENADE_BOUNCE,
            duration = 0.08f,
            freq = 640f + rng.nextFloat() * 190f,
            gain = attenOf(wx, wy, wz) * 0.44f,
            pan = panOf(wx, wz)
        )
    }

    fun playGrenadeBlast(wx: Float, wy: Float, wz: Float, isCluster: Boolean) {
        spawnVoice(
            kind = if (isCluster) VoiceKind.CLUSTER_POP else VoiceKind.GRENADE_BLAST,
            duration = if (isCluster) 0.28f else 0.56f,
            freq = if (isCluster) 180f + rng.nextFloat() * 60f else 82f,
            gain = attenOf(wx, wy, wz) * (if (isCluster) 0.56f else 0.84f),
            pan = panOf(wx, wz)
        )
    }

    fun playChronoDodge() {
        spawnVoice(
            kind = VoiceKind.CHRONO_WHOOSH,
            duration = 0.78f,
            freq = 420f,
            gain = 0.68f,
            pan = 0f,
            affectedByTime = false
        )
    }

    fun playDashBurst() {
        spawnVoice(
            kind = VoiceKind.DASH_BURST,
            duration = 0.18f,
            freq = 320f,
            gain = 0.42f,
            pan = 0f,
            affectedByTime = false
        )
    }

    fun playLaserCharge(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.LASER_CHARGE,
            duration = 0.78f,
            freq = 280f,
            gain = attenOf(wx, wy, wz) * 0.52f,
            pan = panOf(wx, wz)
        )
    }

    fun playLaserFire(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.LASER_FIRE,
            duration = 0.42f,
            freq = 540f,
            gain = attenOf(wx, wy, wz) * 0.68f,
            pan = panOf(wx, wz)
        )
    }

    fun playGolemSlam(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.GOLEM_SLAM,
            duration = 0.62f,
            freq = 64f,
            gain = attenOf(wx, wy, wz) * 0.82f,
            pan = panOf(wx, wz)
        )
    }

    fun playElementalBurst(wx: Float, wy: Float, wz: Float, elementTag: Int) {
        val baseF = when (elementTag) {
            1 -> 150f  // fire
            2 -> 1180f // frost
            else -> 440f // phantom
        }
        spawnVoice(
            kind = VoiceKind.ELEMENTAL_BURST,
            duration = 0.34f,
            freq = baseF,
            gain = attenOf(wx, wy, wz) * 0.52f,
            pan = panOf(wx, wz),
            tag = elementTag
        )
    }

    fun playFlankSting(wx: Float, wy: Float, wz: Float) {
        spawnVoice(
            kind = VoiceKind.FLANK_STING,
            duration = 0.22f,
            freq = 690f + rng.nextFloat() * 110f,
            gain = attenOf(wx, wy, wz) * 0.36f,
            pan = panOf(wx, wz)
        )
    }

    /**
     * Plays a crisp centered audio preview in the 3D Bestiary Tome.
     */
    fun playBestiaryPreview(entryId: String) {
        when (entryId) {
            "SKULL1" -> {
                spawnVoice(VoiceKind.ENEMY_HIT, 0.08f, 340f, 0.48f, -0.18f, affectedByTime = false)
                spawnVoice(VoiceKind.HIT_TICK, 0.055f, 1180f, 0.36f, 0.18f, affectedByTime = false)
            }
            "SKULL2" -> {
                spawnVoice(VoiceKind.ENRAGE_STING, 0.38f, 195f, 0.56f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.CRIT_HIT, 0.14f, 1460f, 0.38f, 0.12f, affectedByTime = false)
            }
            "SQUID" -> {
                spawnVoice(VoiceKind.GEM_SHATTER, 0.30f, 1380f, 0.55f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.SPAWN_BASS, 0.45f, 84f, 0.48f, 0f, affectedByTime = false)
            }
            "CENTIPEDE" -> {
                spawnVoice(VoiceKind.ARMOR_CRUNCH, 0.16f, 175f, 0.52f, -0.12f, affectedByTime = false)
                spawnVoice(VoiceKind.CENTIPEDE_SPLIT, 0.36f, 96f, 0.58f, 0.12f, affectedByTime = false)
            }
            "GIGAPEDE" -> {
                spawnVoice(VoiceKind.CENTIPEDE_SPLIT, 0.54f, 70f, 0.78f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.ENRAGE_STING, 0.65f, 88f, 0.58f, 0f, affectedByTime = false)
            }
            "SPIDER" -> {
                spawnVoice(VoiceKind.SPIDER_HOP, 0.11f, 165f, 0.54f, -0.14f, affectedByTime = false)
                spawnVoice(VoiceKind.GEM_CHIME, 0.22f, 780f, 0.38f, 0.14f, affectedByTime = false)
            }
            "CULTIST" -> {
                spawnVoice(VoiceKind.ELEMENTAL_BURST, 0.38f, 440f, 0.56f, 0f, affectedByTime = false, tag = 0)
            }
            "ABOMINATION" -> {
                spawnVoice(VoiceKind.SPAWN_BASS, 0.62f, 54f, 0.72f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.LASER_CHARGE, 0.50f, 220f, 0.45f, 0f, affectedByTime = false)
            }
            "KAMIKAZE" -> {
                spawnVoice(VoiceKind.CLUSTER_POP, 0.22f, 240f, 0.55f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.GRENADE_BLAST, 0.48f, 88f, 0.74f, 0f, affectedByTime = false)
            }
            "ABYSS_KNIGHT" -> {
                spawnVoice(VoiceKind.ENEMY_DEFLECT, 0.18f, 1480f, 0.56f, -0.12f, affectedByTime = false)
                spawnVoice(VoiceKind.ARMOR_CRUNCH, 0.18f, 118f, 0.58f, 0.12f, affectedByTime = false)
            }
            "SHADOW_LEAPER" -> {
                spawnVoice(VoiceKind.FLANK_STING, 0.26f, 720f, 0.52f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.DASH_BURST, 0.20f, 340f, 0.44f, 0f, affectedByTime = false)
            }
            "NECRO_PRIEST" -> {
                spawnVoice(VoiceKind.LEVEL_UP_CHORD, 0.55f, 246f, 0.46f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.ELEMENTAL_BURST, 0.36f, 1140f, 0.42f, 0f, affectedByTime = false, tag = 2)
            }
            "RUNIC_GOLEM" -> {
                spawnVoice(VoiceKind.GOLEM_SLAM, 0.62f, 64f, 0.80f, 0f, affectedByTime = false)
            }
            "LASER_ARCHON" -> {
                spawnVoice(VoiceKind.LASER_CHARGE, 0.45f, 290f, 0.54f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.LASER_FIRE, 0.38f, 560f, 0.60f, 0f, affectedByTime = false)
            }
            "ARENA_BOSS" -> {
                spawnVoice(VoiceKind.ENRAGE_STING, 0.78f, 82f, 0.72f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.GOLEM_SLAM, 0.55f, 58f, 0.68f, 0f, affectedByTime = false)
            }
            else -> {
                spawnVoice(VoiceKind.SPAWN_BASS, 0.45f, 70f, 0.55f, 0f, affectedByTime = false)
            }
        }
    }

    /**
     * Plays a crisp centered weapon audio preview in the 3D Arsenal Tome.
     */
    fun playWeaponPreview(mode: com.example.game.engine.WeaponMode, evolved: Boolean) {
        when (mode) {
            com.example.game.engine.WeaponMode.DAGGERS -> {
                spawnVoice(VoiceKind.SPRAY_SHOT, 0.08f, if (evolved) 980f else 760f, 0.42f, -0.15f, affectedByTime = false)
                spawnVoice(VoiceKind.SPRAY_SHOT, 0.08f, if (evolved) 1140f else 880f, 0.42f, 0.15f, affectedByTime = false)
                if (evolved) {
                    spawnVoice(VoiceKind.LEVEL_UP_CHORD, 0.42f, 440f, 0.42f, 0f, affectedByTime = false)
                }
            }
            com.example.game.engine.WeaponMode.VOID_LANCE -> {
                spawnVoice(VoiceKind.SHOTGUN_SHOT, 0.24f, if (evolved) 210f else 180f, 0.64f, 0f, affectedByTime = false)
                if (evolved) {
                    spawnVoice(VoiceKind.LASER_FIRE, 0.28f, 640f, 0.48f, 0f, affectedByTime = false)
                }
            }
            com.example.game.engine.WeaponMode.REAPER_SCYTHE -> {
                spawnVoice(VoiceKind.HOMING_SHOT, 0.22f, if (evolved) 1080f else 900f, 0.46f, 0f, affectedByTime = false)
                spawnVoice(VoiceKind.CHRONO_WHOOSH, 0.36f, 360f, 0.45f, 0f, affectedByTime = false)
                if (evolved) {
                    spawnVoice(VoiceKind.CRIT_HIT, 0.18f, 1340f, 0.45f, 0f, affectedByTime = false)
                }
            }
            com.example.game.engine.WeaponMode.GRENADE_LAUNCHER -> {
                spawnVoice(VoiceKind.GRENADE_LAUNCH, 0.26f, 118f, 0.64f, 0f, affectedByTime = false)
                if (evolved) {
                    spawnVoice(VoiceKind.GRENADE_BLAST, 0.48f, 84f, 0.68f, 0f, affectedByTime = false)
                }
            }
        }
    }

    private fun panOf(wx: Float, wz: Float): Float {
        val dx = wx - listenerX
        val dz = wz - listenerZ
        val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.8f)
        return ((dx * listenerRightX + dz * listenerRightZ) / dist).coerceIn(-0.92f, 0.92f)
    }

    private fun attenOf(wx: Float, wy: Float, wz: Float): Float {
        val dx = wx - listenerX
        val dy = wy - listenerY
        val dz = wz - listenerZ
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.8f)
        return (4.2f / (4.2f + dist * 0.48f)).coerceIn(0.08f, 1f)
    }

    private fun spawnVoice(
        kind: VoiceKind,
        duration: Float,
        freq: Float,
        gain: Float,
        pan: Float,
        affectedByTime: Boolean = true,
        tag: Int = 0
    ) {
        if (gain < 0.02f) return
        val idx = voiceCursor
        voiceCursor = (voiceCursor + 1) % MAX_VOICES
        val v = voices[idx]
        v.active = false
        v.kind = kind
        v.age = 0f
        v.duration = duration
        v.phase = 0f
        v.phase2 = 0f
        v.phase3 = 0f
        v.baseFreq = freq
        v.gain = gain
        v.pan = pan
        v.lpState = 0f
        v.affectByTimeScale = affectedByTime
        v.extraTag = tag
        v.active = true
    }

    private fun mixLoop() {
        // Yield briefly so Activity + GLSurfaceView complete initial SurfaceSyncGroup before AudioTrack IPC
        try {
            Thread.sleep(160L)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            running = false
            return
        }
        if (!running) return

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_FRAMES * 4)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormatBuilderCompat.build(SAMPLE_RATE)
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            running = false
            return
        }

        audioTrack = track
        try {
            track.play()
        } catch (_: Exception) {
            releaseTrack()
            running = false
            return
        }

        val pcm = ShortArray(CHUNK_FRAMES * 2)
        val dt = 1f / SAMPLE_RATE

        while (running) {
            val sfxGain = if (isMuted || paused) 0f else sfxVolume
            val ambGain = if (isMuted || paused) 0f else ambientVolume
            if (sfxGain <= 0.001f && ambGain <= 0.001f) {
                java.util.Arrays.fill(pcm, 0.toShort())
                try {
                    track.write(pcm, 0, pcm.size)
                } catch (_: Exception) {
                    break
                }
                continue
            }
            val localSkullG = skullLoopGain * 0.14f
            val localSquidG = squidLoopGain * 0.18f
            val localCentG = centipedeLoopGain * 0.20f
            val localRushG = rushLoopGain * 0.22f
            val localRushDoppler = rushLoopDoppler
            val ambLevel = ambientIntensity
            val choirLevel = bossChoirIntensity
            val critHp = criticalHpIntensity
            val hbLevel = maxOf(heartbeatIntensity, critHp)
            val hbRateHz = 1.05f + hbLevel * 1.55f // ~63 BPM up to ~156 BPM under danger/low HP
            val tScale = timeScaleAudio
            val revMix = reverbAmount.coerceIn(0f, 1f) * 0.34f
            val targetMuffle = (1f - critHp * 0.72f - (1f - tScale) * 0.55f).coerceIn(0.14f, 1f)

            for (i in 0 until CHUNK_FRAMES) {
                var sfxL = 0f
                var sfxR = 0f
                var ambL = 0f
                var ambR = 0f
                val scaledDt = dt * tScale
                smoothMuffle += (targetMuffle - smoothMuffle) * 0.0022f

                if (sfxGain > 0.001f) {
                    // Spatial continuous threat loops (scale with Chrono-Dodge time dilation!)
                    if (localSkullG > 0.005f) {
                        skullPhase += TWO_PI * 76f * scaledDt
                        if (skullPhase > TWO_PI) skullPhase -= TWO_PI
                        val s = (sin(skullPhase) * 0.65f + if (skullPhase < PI.toFloat()) 0.35f else -0.35f) * localSkullG
                        val lPan = cos((skullLoopPan + 1f) * 0.785398f)
                        val rPan = sin((skullLoopPan + 1f) * 0.785398f)
                        sfxL += s * lPan
                        sfxR += s * rPan
                    }
                    if (localSquidG > 0.005f) {
                        squidPhase += TWO_PI * 46f * scaledDt
                        if (squidPhase > TWO_PI) squidPhase -= TWO_PI
                        val wobble = 0.7f + 0.3f * sin(squidPhase * 0.5f)
                        val s = sin(squidPhase + sin(squidPhase * 2f) * 0.8f) * localSquidG * wobble
                        val lPan = cos((squidLoopPan + 1f) * 0.785398f)
                        val rPan = sin((squidLoopPan + 1f) * 0.785398f)
                        sfxL += s * lPan
                        sfxR += s * rPan
                    }
                    if (localCentG > 0.005f) {
                        centipedeMod += TWO_PI * 9.5f * scaledDt
                        if (centipedeMod > TWO_PI) centipedeMod -= TWO_PI
                        centipedePhase += TWO_PI * (120f + 35f * sin(centipedeMod)) * scaledDt
                        if (centipedePhase > TWO_PI) centipedePhase -= TWO_PI
                        val s = (if (centipedePhase < PI.toFloat()) 0.5f else -0.5f) *
                            (0.6f + 0.4f * sin(centipedeMod)) * localCentG
                        val lPan = cos((centipedeLoopPan + 1f) * 0.785398f)
                        val rPan = sin((centipedeLoopPan + 1f) * 0.785398f)
                        sfxL += s * lPan
                        sfxR += s * rPan
                    }
                    // Doppler-shifted rushing Kamikaze / Shadow Leaper proximity hum
                    if (localRushG > 0.005f) {
                        rushPhase += TWO_PI * (175f * localRushDoppler) * scaledDt
                        if (rushPhase > TWO_PI) rushPhase -= TWO_PI
                        val pulse = 0.65f + 0.35f * sin(rushPhase * 0.12f)
                        val s = (sin(rushPhase) * 0.6f + sin(rushPhase * 1.98f) * 0.4f) * pulse * localRushG
                        val lPan = cos((rushLoopPan + 1f) * 0.785398f)
                        val rPan = sin((rushLoopPan + 1f) * 0.785398f)
                        sfxL += s * lPan
                        sfxR += s * rPan
                    }

                    // Active one-shot voices
                    for (vi in 0 until MAX_VOICES) {
                        val v = voices[vi]
                        if (!v.active) continue
                        val vDt = if (v.affectByTimeScale) scaledDt else dt
                        val sample = renderVoiceSample(v, vDt)
                        val p = (v.pan + 1f) * 0.785398f
                        sfxL += sample * cos(p)
                        sfxR += sample * sin(p)
                        v.age += vDt
                        if (v.age >= v.duration) {
                            v.active = false
                        }
                    }

                    // Adaptive low-pass filter on combat SFX (muffled during critical HP or Chrono-Dodge)
                    masterLpL += (sfxL - masterLpL) * smoothMuffle
                    masterLpR += (sfxR - masterLpR) * smoothMuffle
                    sfxL = masterLpL
                    sfxR = masterLpR

                    // Zero-GC stereo cathedral ping-pong reverb/delay
                    if (revMix > 0.005f) {
                        val delayedL = revBufL[revIdxL]
                        val delayedR = revBufR[revIdxR]
                        revLpL += (delayedL - revLpL) * 0.28f
                        revLpR += (delayedR - revLpR) * 0.25f
                        val fb = 0.36f + (1f - tScale) * 0.16f
                        revBufL[revIdxL] = sfxL * 0.65f + revLpR * fb
                        revBufR[revIdxR] = sfxR * 0.65f + revLpL * fb
                        revIdxL++
                        if (revIdxL >= REVERB_LEN_L) revIdxL = 0
                        revIdxR++
                        if (revIdxR >= REVERB_LEN_R) revIdxR = 0
                        sfxL += revLpL * revMix
                        sfxR += revLpR * revMix
                    }
                }

                if (ambGain > 0.001f) {
                    // Dark evolving sub/fifth ambient drone scaled by wave & boss intensity
                    droneLfoPhase += TWO_PI * (0.09f + ambLevel * 0.16f) * dt
                    if (droneLfoPhase > TWO_PI) droneLfoPhase -= TWO_PI
                    val lfo = sin(droneLfoPhase)
                    val rootHz = (41.2f + ambLevel * 5.2f + lfo * 1.4f) * (0.86f + 0.14f * tScale)
                    val fifthHz = rootHz * (1.498f + lfo * 0.015f)
                    dronePhaseA += TWO_PI * rootHz * dt
                    if (dronePhaseA > TWO_PI) dronePhaseA -= TWO_PI
                    dronePhaseB += TWO_PI * fifthHz * dt
                    if (dronePhaseB > TWO_PI) dronePhaseB -= TWO_PI
                    val sawA = (dronePhaseA / PI.toFloat()) - 1f
                    val droneRaw = sin(dronePhaseA) * 0.55f + sawA * 0.18f + sin(dronePhaseB) * (0.20f + ambLevel * 0.16f)
                    droneLpState += (droneRaw - droneLpState) * (0.028f + ambLevel * 0.045f)
                    val droneScale = 0.085f + ambLevel * 0.14f
                    ambL += droneLpState * droneScale * (0.94f + lfo * 0.06f)
                    ambR += droneLpState * droneScale * (0.94f - lfo * 0.06f)

                    // Faint abyssal wind noise floor for deep atmospheric space
                    val rawWind = rng.nextFloat() * 2f - 1f
                    windLp += (rawWind - windLp) * (0.012f + ambLevel * 0.018f)
                    val windAmt = 0.026f + ambLevel * 0.028f
                    ambL += windLp * windAmt * (0.92f + lfo * 0.08f)
                    ambR += windLp * windAmt * (0.92f - lfo * 0.08f)

                    // Eerie dissonant choir pad during Boss phases
                    if (choirLevel > 0.02f) {
                        val cFreqA = 130.8f * (0.92f + 0.08f * tScale) + lfo * 1.6f
                        val cFreqB = cFreqA * 1.414f // ominous tritone
                        choirPhaseA += TWO_PI * cFreqA * dt
                        if (choirPhaseA > TWO_PI) choirPhaseA -= TWO_PI
                        choirPhaseB += TWO_PI * cFreqB * dt
                        if (choirPhaseB > TWO_PI) choirPhaseB -= TWO_PI
                        val choir = (sin(choirPhaseA) * 0.5f + sin(choirPhaseA * 2f) * 0.2f + sin(choirPhaseB) * 0.35f)
                        val choirGain = choirLevel * 0.095f * (0.78f + 0.22f * lfo)
                        ambL += choir * choirGain
                        ambR += choir * choirGain * 0.94f
                    }

                    // Double-thump "lub-dub" threat, void-edge & critical HP heartbeat
                    if (hbLevel > 0.03f) {
                        heartbeatPhase += hbRateHz * dt
                        if (heartbeatPhase >= 1f) heartbeatPhase -= 1f
                        val lubEnv = if (heartbeatPhase < 0.14f) {
                            sin((heartbeatPhase / 0.14f) * PI.toFloat()) * exp(-heartbeatPhase * 9f)
                        } else 0f
                        val dubEnv = if (heartbeatPhase in 0.21f..0.34f) {
                            val u = heartbeatPhase - 0.21f
                            sin((u / 0.13f) * PI.toFloat()) * exp(-u * 10f) * 0.72f
                        } else 0f
                        val env = lubEnv + dubEnv
                        heartbeatSubPhase += TWO_PI * (46f + env * 28f) * dt
                        if (heartbeatSubPhase > TWO_PI) heartbeatSubPhase -= TWO_PI
                        val beat = sin(heartbeatSubPhase) * env * hbLevel * (0.36f + critHp * 0.24f)
                        ambL += beat
                        ambR += beat
                    }

                    // Dynamic multi-layer procedural soundtrack (sub-kick, minor arpeggio, boss war-brass)
                    val mBoss = musicBossPhase
                    val mWave = musicWave
                    val mCombo = musicCombo
                    val mInt = musicIntensity
                    val bpm = (104f + (mWave.coerceAtMost(10) - 1) * 2.6f + (if (mBoss >= 2) 16f else if (mBoss == 1) 8f else 0f)).coerceAtMost(148f)
                    val stepSec = 60f / (bpm * 2f) // eighth-note grid
                    musicStepTimer += dt
                    if (musicStepTimer >= stepSec) {
                        musicStepTimer -= stepSec
                        val s = musicStepIdx
                        musicStepIdx = (musicStepIdx + 1) and 7
                        val hitKick = if (mBoss >= 2) (s % 2 == 0 || s == 7) else (s == 0 || s == 4 || (mBoss == 1 && s == 6))
                        if (hitKick) {
                            kickEnv = 1.0f
                        }
                        if (mWave >= 2 || mCombo >= 5 || mBoss >= 1) {
                            arpEnv = 1.0f
                        }
                    }

                    // Layer 1: Driving low rhythmic sub-kick pulse
                    if (kickEnv > 0.005f) {
                        kickEnv *= 0.9988f
                        val kFreq = 42f + kickEnv * 88f
                        kickPhase += TWO_PI * kFreq * dt
                        if (kickPhase > TWO_PI) kickPhase -= TWO_PI
                        val kickSample = sin(kickPhase) * kickEnv * (0.075f + mInt * 0.065f + if (mBoss >= 1) 0.045f else 0f)
                        ambL += kickSample
                        ambR += kickSample
                    }

                    // Layer 2: Dark minor synth arpeggio (Wave 2+, combo >= 5, or Boss)
                    if (arpEnv > 0.004f) {
                        arpEnv *= 0.9991f
                        val baseNote = dMinorArpHz[musicStepIdx] * (0.94f + 0.06f * tScale) * (if (mBoss >= 2) 1.0f else 0.5f)
                        arpPhase += TWO_PI * baseNote * dt
                        if (arpPhase > TWO_PI) arpPhase -= TWO_PI
                        val sawArp = (arpPhase / PI.toFloat()) - 1f
                        val arpRaw = sin(arpPhase) * 0.45f + sawArp * 0.55f
                        arpLp += (arpRaw - arpLp) * (0.065f + (mCombo.coerceAtMost(15) / 15f) * 0.085f + if (mBoss >= 2) 0.05f else 0f)
                        val arpGain = arpEnv * (0.036f + mInt * 0.028f + if (mCombo >= 8) 0.018f else 0f)
                        val panSwing = if ((musicStepIdx and 1) == 0) 0.72f else 1.0f
                        ambL += arpLp * arpGain * panSwing
                        ambR += arpLp * arpGain * (1.72f - panSwing)
                    }

                    // Layer 3: Heavy ominous war-brass fifth chord during Boss fights
                    if (mBoss >= 1) {
                        val bRoot = if (mBoss >= 3) 65.41f else 73.42f // C2 / D2 war brass
                        brassPhaseA += TWO_PI * bRoot * dt
                        if (brassPhaseA > TWO_PI) brassPhaseA -= TWO_PI
                        brassPhaseB += TWO_PI * (bRoot * 1.498f) * dt
                        if (brassPhaseB > TWO_PI) brassPhaseB -= TWO_PI
                        val grit = if (mBoss >= 2) 0.42f else 0.22f
                        val brass = (sin(brassPhaseA) * 0.55f + ((brassPhaseA / PI.toFloat()) - 1f) * grit + sin(brassPhaseB) * 0.4f)
                        val brassGain = (0.042f + mBoss * 0.016f) * (0.78f + 0.22f * lfo)
                        ambL += brass * brassGain
                        ambR += brass * brassGain * 0.92f
                    }

                    // Delicate high-frequency tinnitus ringing when HP is critical (<35%)
                    if (critHp > 0.05f) {
                        tinnitusLfo += TWO_PI * 0.45f * dt
                        if (tinnitusLfo > TWO_PI) tinnitusLfo -= TWO_PI
                        tinnitusPhase += TWO_PI * (3580f + sin(tinnitusLfo) * 42f) * dt
                        if (tinnitusPhase > TWO_PI) tinnitusPhase -= TWO_PI
                        val ring = sin(tinnitusPhase) * critHp * critHp * 0.032f
                        ambL += ring
                        ambR += ring * 0.9f
                    }
                }

                // Soft saturation clipper for gritty warmth
                val left = if (sfxGain > 0.001f || ambGain > 0.001f) {
                    softClip(sfxL * sfxGain + ambL * ambGain)
                } else 0f
                val right = if (sfxGain > 0.001f || ambGain > 0.001f) {
                    softClip(sfxR * sfxGain + ambR * ambGain)
                } else 0f

                val base = i * 2
                pcm[base] = (left * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                pcm[base + 1] = (right * 32000f).toInt().coerceIn(-32767, 32767).toShort()
            }

            try {
                track.write(pcm, 0, pcm.size)
            } catch (_: Exception) {
                break
            }
        }
        releaseTrack()
    }

    private fun renderVoiceSample(v: Voice, dt: Float): Float {
        val t = (v.age / v.duration).coerceIn(0f, 1f)
        val env = exp(-t * 4.8f)
        return when (v.kind) {
            VoiceKind.SPRAY_SHOT -> {
                val freq = v.baseFreq * (1f - t * 0.62f)
                v.phase += TWO_PI * freq * dt
                val noise = (rng.nextFloat() * 2f - 1f) * 0.38f
                (sin(v.phase) * 0.62f + noise) * env * v.gain
            }
            VoiceKind.SHOTGUN_SHOT -> {
                val freq = v.baseFreq * exp(-t * 3.8f)
                v.phase += TWO_PI * freq * dt
                val rawNoise = rng.nextFloat() * 2f - 1f
                v.lpState += (rawNoise - v.lpState) * (0.45f - t * 0.30f)
                val punch = sin(v.phase) * 0.72f + v.lpState * 0.85f
                punch * exp(-t * 4.2f) * v.gain
            }
            VoiceKind.HOMING_SHOT -> {
                val freq = v.baseFreq * (1f + t * 0.35f)
                v.phase += TWO_PI * freq * dt
                v.phase2 += TWO_PI * (freq * 1.49f) * dt
                (sin(v.phase) * 0.5f + sin(v.phase2) * 0.5f) * env * v.gain
            }
            VoiceKind.GEM_CHIME -> {
                v.phase += TWO_PI * v.baseFreq * dt
                v.phase2 += TWO_PI * (v.baseFreq * 2.0f) * dt
                (sin(v.phase) * 0.7f + sin(v.phase2) * 0.3f) * exp(-t * 5.2f) * v.gain
            }
            VoiceKind.SPAWN_BASS -> {
                val freq = v.baseFreq * (0.72f + 0.55f * (1f - t))
                v.phase += TWO_PI * freq * dt
                val sub = sin(v.phase)
                val growl = if (v.phase % TWO_PI < PI.toFloat()) 0.35f else -0.35f
                (sub * 0.7f + growl * 0.3f) * sin(t * PI.toFloat()) * v.gain
            }
            VoiceKind.ENEMY_HIT -> {
                val freq = v.baseFreq * (1f - t * 0.35f)
                v.phase += TWO_PI * freq * dt
                val grit = (rng.nextFloat() * 2f - 1f) * 0.28f
                (sin(v.phase) * 0.72f + grit) * env * v.gain
            }
            VoiceKind.ENEMY_DEFLECT -> {
                v.phase += TWO_PI * v.baseFreq * dt
                v.phase2 += TWO_PI * (v.baseFreq * 1.71f) * dt
                (sin(v.phase) * 0.55f + sin(v.phase2) * 0.45f) * exp(-t * 6.5f) * v.gain
            }
            VoiceKind.ENEMY_DEATH -> {
                val freq = v.baseFreq * exp(-t * 2.5f)
                v.phase += TWO_PI * freq * dt
                val noise = rng.nextFloat() * 2f - 1f
                v.lpState += (noise - v.lpState) * 0.28f
                (sin(v.phase) * 0.65f + v.lpState * 0.75f) * exp(-t * 3.2f) * v.gain
            }
            VoiceKind.HIT_TICK -> {
                v.phase += TWO_PI * v.baseFreq * dt
                (if ((v.phase % TWO_PI) < PI.toFloat()) 0.55f else -0.55f) * exp(-t * 9f) * v.gain
            }
            VoiceKind.LEVEL_UP_CHORD -> {
                v.phase += TWO_PI * v.baseFreq * dt
                v.phase2 += TWO_PI * (v.baseFreq * 1.25f) * dt
                v.phase3 += TWO_PI * (v.baseFreq * 1.5f) * dt
                val chord = (sin(v.phase) + sin(v.phase2) * 0.85f + sin(v.phase3) * 0.8f) * 0.45f
                chord * exp(-t * 2.4f) * v.gain
            }
            VoiceKind.PLAYER_DEATH -> {
                val freq = v.baseFreq * exp(-t * 2.2f)
                v.phase += TWO_PI * freq * dt
                v.phase2 += TWO_PI * (freq * 1.414f) * dt
                val noise = (rng.nextFloat() * 2f - 1f) * 0.45f
                (sin(v.phase) * 0.55f + sin(v.phase2) * 0.4f + noise) * exp(-t * 2.0f) * v.gain
            }
            VoiceKind.SPIDER_HOP -> {
                val freq = v.baseFreq * (1f + t * 0.9f)
                v.phase += TWO_PI * freq * dt
                sin(v.phase) * exp(-t * 6.5f) * v.gain
            }
            VoiceKind.ARMOR_CRUNCH -> {
                // Deep chitin crack: pitch-dropping sub thud + filtered gritty burst
                val freq = v.baseFreq * exp(-t * 4.5f)
                v.phase += TWO_PI * freq * dt
                val noise = rng.nextFloat() * 2f - 1f
                v.lpState += (noise - v.lpState) * (0.58f - t * 0.35f)
                val crack = if (t < 0.16f) noise * 0.65f else 0f
                (sin(v.phase) * 0.58f + v.lpState * 0.72f + crack) * exp(-t * 5.2f) * v.gain
            }
            VoiceKind.GEM_SHATTER -> {
                // Crystalline glass/gem snap with shimmering inharmonic overtones
                v.phase += TWO_PI * (v.baseFreq * (1f - t * 0.18f)) * dt
                v.phase2 += TWO_PI * (v.baseFreq * 1.618f * (1f + t * 0.12f)) * dt
                v.phase3 += TWO_PI * (v.baseFreq * 2.41f) * dt
                val sparkle = (rng.nextFloat() * 2f - 1f) * (if (t < 0.12f) 0.55f else 0.12f)
                val bell = sin(v.phase) * 0.45f + sin(v.phase2) * 0.32f + sin(v.phase3) * 0.28f
                (bell + sparkle) * exp(-t * 5.8f) * v.gain
            }
            VoiceKind.CENTIPEDE_SPLIT -> {
                // Heavy tearing rip + deep resonance when segment snaps in two
                val freq = v.baseFreq * exp(-t * 2.1f)
                v.phase += TWO_PI * freq * dt
                v.phase2 += TWO_PI * (freq * 2.8f + sin(t * 28f) * 18f) * dt
                val noise = rng.nextFloat() * 2f - 1f
                v.lpState += (noise - v.lpState) * 0.36f
                (sin(v.phase) * 0.68f + sin(v.phase2) * 0.28f + v.lpState * 0.85f) * exp(-t * 2.8f) * v.gain
            }
            VoiceKind.ENRAGE_STING -> {
                // Infernal brassy dissonant horn sting when a boss enters <35% HP enrage
                val freq = v.baseFreq * (1f + sin(t * 9f) * 0.04f - t * 0.22f)
                v.phase += TWO_PI * freq * dt
                v.phase2 += TWO_PI * (freq * 1.414f) * dt
                v.phase3 += TWO_PI * (freq * 2.01f) * dt
                val grit = (rng.nextFloat() * 2f - 1f) * 0.24f * (1f - t)
                val horn = sin(v.phase) * 0.52f + sin(v.phase2) * 0.34f + sin(v.phase3) * 0.28f
                val envEnrage = (sin(t * PI.toFloat()).coerceAtLeast(0f)) * (1f - t * 0.25f)
                (horn + grit) * envEnrage * v.gain
            }
            VoiceKind.CRIT_HIT -> {
                // Sharp metallic blade slash + visceral low-mid punch
                val f1 = v.baseFreq * (1f + 0.18f * (1f - t))
                v.phase += TWO_PI * f1 * dt
                v.phase2 += TWO_PI * (f1 * 1.498f) * dt
                v.phase3 += TWO_PI * (155f * exp(-t * 4.5f)) * dt
                val slash = (rng.nextFloat() * 2f - 1f) * (if (t < 0.22f) 0.45f else 0.08f)
                val ring = sin(v.phase) * 0.42f + sin(v.phase2) * 0.36f
                val thump = sin(v.phase3) * 0.45f * exp(-t * 7f)
                (ring * exp(-t * 6.5f) + slash * exp(-t * 9f) + thump) * v.gain
            }
            VoiceKind.GRENADE_LAUNCH -> {
                // Hollow pneumatic mortar thump + breech clack
                val f = v.baseFreq * exp(-t * 3.1f)
                v.phase += TWO_PI * f * dt
                v.phase2 += TWO_PI * (420f * (1f - t * 0.5f)) * dt
                val raw = rng.nextFloat() * 2f - 1f
                v.lpState += (raw - v.lpState) * 0.24f
                val clack = if (t < 0.14f) sin(v.phase2) * 0.38f else 0f
                (sin(v.phase) * 0.85f + v.lpState * 0.58f + clack) * exp(-t * 4.0f) * v.gain
            }
            VoiceKind.GRENADE_BOUNCE -> {
                v.phase += TWO_PI * v.baseFreq * dt
                v.phase2 += TWO_PI * (v.baseFreq * 2.13f) * dt
                (sin(v.phase) * 0.6f + sin(v.phase2) * 0.38f) * exp(-t * 11f) * v.gain
            }
            VoiceKind.GRENADE_BLAST -> {
                val f = v.baseFreq * exp(-t * 2.6f)
                v.phase += TWO_PI * f * dt
                val raw = rng.nextFloat() * 2f - 1f
                v.lpState += (raw - v.lpState) * (0.42f - t * 0.28f)
                val boom = sin(v.phase) * 0.88f + v.lpState * 0.96f
                boom * exp(-t * 2.7f) * v.gain
            }
            VoiceKind.CLUSTER_POP -> {
                val f = v.baseFreq * exp(-t * 4.2f)
                v.phase += TWO_PI * f * dt
                val raw = rng.nextFloat() * 2f - 1f
                v.lpState += (raw - v.lpState) * 0.48f
                (sin(v.phase) * 0.66f + v.lpState * 0.72f) * exp(-t * 4.8f) * v.gain
            }
            VoiceKind.CHRONO_WHOOSH -> {
                // Iconic time-warp sub drop + shimmering harmonic tail
                val f = v.baseFreq * exp(-t * 3.0f) + 38f
                v.phase += TWO_PI * f * dt
                v.phase2 += TWO_PI * (880f * (1f - t * 0.45f)) * dt
                val raw = rng.nextFloat() * 2f - 1f
                v.lpState += (raw - v.lpState) * (0.35f * (1f - t) + 0.04f)
                val sweepEnv = sin(t.coerceAtMost(0.99f) * PI.toFloat())
                (sin(v.phase) * 0.78f + sin(v.phase2) * 0.22f * exp(-t * 3.2f) + v.lpState * 0.42f) * sweepEnv * v.gain
            }
            VoiceKind.DASH_BURST -> {
                val raw = rng.nextFloat() * 2f - 1f
                v.lpState += (raw - v.lpState) * (0.55f - t * 0.35f)
                v.phase += TWO_PI * (v.baseFreq * (1f - t * 0.5f)) * dt
                (v.lpState * 0.75f + sin(v.phase) * 0.25f) * exp(-t * 6.0f) * v.gain
            }
            VoiceKind.LASER_CHARGE -> {
                val f = v.baseFreq * (1f + t * t * 2.8f)
                v.phase += TWO_PI * f * dt
                v.phase2 += TWO_PI * (f * 1.505f) * dt
                val envUp = (t * t).coerceIn(0f, 1f) * (1f - (t - 0.92f).coerceAtLeast(0f) * 12f)
                (sin(v.phase) * 0.55f + sin(v.phase2) * 0.40f) * envUp.coerceAtLeast(0f) * v.gain
            }
            VoiceKind.LASER_FIRE -> {
                val f = v.baseFreq * exp(-t * 1.6f)
                v.phase += TWO_PI * f * dt
                v.phase2 += TWO_PI * (96f * exp(-t * 3f)) * dt
                val raw = rng.nextFloat() * 2f - 1f
                (sin(v.phase) * 0.5f + sin(v.phase2) * 0.5f + raw * 0.35f) * exp(-t * 3.8f) * v.gain
            }
            VoiceKind.GOLEM_SLAM -> {
                val f = v.baseFreq * exp(-t * 2.2f)
                v.phase += TWO_PI * f * dt
                val raw = rng.nextFloat() * 2f - 1f
                v.lpState += (raw - v.lpState) * 0.22f
                (sin(v.phase) * 0.92f + v.lpState * 0.80f) * exp(-t * 2.5f) * v.gain
            }
            VoiceKind.ELEMENTAL_BURST -> {
                val raw = rng.nextFloat() * 2f - 1f
                when (v.extraTag) {
                    1 -> { // Fire whoosh
                        v.phase += TWO_PI * (v.baseFreq * exp(-t * 2f)) * dt
                        v.lpState += (raw - v.lpState) * 0.32f
                        (sin(v.phase) * 0.5f + v.lpState * 0.85f) * exp(-t * 3.6f) * v.gain
                    }
                    2 -> { // Frost shatter
                        v.phase += TWO_PI * v.baseFreq * dt
                        v.phase2 += TWO_PI * (v.baseFreq * 1.732f) * dt
                        (sin(v.phase) * 0.45f + sin(v.phase2) * 0.4f + raw * 0.32f) * exp(-t * 5.2f) * v.gain
                    }
                    else -> { // Phantom chime-warp
                        v.phase += TWO_PI * (v.baseFreq * (1f + t * 0.6f)) * dt
                        v.phase2 += TWO_PI * (v.baseFreq * 1.498f) * dt
                        (sin(v.phase) * 0.52f + sin(v.phase2) * 0.38f) * sin(t * PI.toFloat()) * v.gain
                    }
                }
            }
            VoiceKind.FLANK_STING -> {
                v.phase += TWO_PI * v.baseFreq * dt
                v.phase2 += TWO_PI * (v.baseFreq * 1.334f) * dt
                (sin(v.phase) * 0.55f + sin(v.phase2) * 0.45f) * exp(-t * 7.5f) * v.gain
            }
            VoiceKind.NONE -> 0f
        }
    }

    private fun softClip(x: Float): Float {
        return when {
            x > 1f -> 1f - 1f / (1f + (x - 1f) * 2f) * 0.2f
            x < -1f -> -1f + 1f / (1f + (-x - 1f) * 2f) * 0.2f
            else -> x - (x * x * x) * 0.16f
        }
    }

    private fun releaseTrack() {
        val t = audioTrack
        audioTrack = null
        if (t != null) {
            try {
                t.pause()
                t.flush()
                t.release()
            } catch (_: Exception) {
            }
        }
    }

    private object AudioFormatBuilderCompat {
        fun build(sampleRate: Int): AudioFormat {
            return AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
        }
    }
}
