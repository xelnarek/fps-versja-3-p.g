package com.example.game.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.data.GamePhase
import com.example.game.engine.ElementalAffix
import com.example.game.engine.GameSimulation
import com.example.game.engine.PowerUpType
import com.example.game.engine.WeaponMode
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Adaptive OpenGL ES 3.0 renderer supporting full native sharpness (GL_LINEAR FBO)
 * or classic 480x270 nearest-neighbor retro pixel mode with optional CRT scanlines.
 * Pure black FogExp2(0.052), emissive materials, and a 28-light dynamic budget.
 */
class RetroGlRenderer(
    private val simulation: GameSimulation
) : GLSurfaceView.Renderer {

    companion object {
        private const val RETRO_W = 480
        private const val RETRO_H = 270
        private const val MAX_LIGHTS = 28
        private const val FOG_DENSITY = 0.041f
    }

    private var surfaceWidth = RETRO_W
    private var surfaceHeight = RETRO_H
    private var activeFboW = 0
    private var activeFboH = 0
    private var activeFboNative = true

    private var fboId = 0
    private var fboColorTex = 0
    private var fboDepthRbo = 0

    private var worldProgram = 0
    private var blitProgram = 0
    private var blitVao = 0
    private var blitVbo = 0

    private var assets: ProceduralAssets? = null

    // World shader uniform locations
    private var uMvp = 0
    private var uModel = 0
    private var uBaseColor = 0
    private var uEmissive = 0
    private var uCamPos = 0
    private var uFogDensity = 0
    private var uFogColor = 0
    private var uRimColor = 0
    private var uSpecStrength = 0
    private var uWorldTime = 0
    private var uTex = 0
    private var uLightCount = 0
    private var uLightPosRange = 0
    private var uLightColorInt = 0
    private var uAlpha = 0

    // Blit shader uniforms
    private var uBlitTex = 0
    private var uFlashColor = 0
    private var uFlashAmount = 0
    private var uCrtEnabled = 0
    private var uTime = 0
    private var uAberration = 0
    private var uResolution = 0

    // Reusable matrices & light arrays (zero GC)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val handProj = FloatArray(16)
    private val lightPosRange = FloatArray(MAX_LIGHTS * 4)
    private val lightColorInt = FloatArray(MAX_LIGHTS * 4)
    @Volatile var measuredFps: Int = 60
        private set
    private var fpsFrameCounter = 0
    private var fpsAccumSec = 0f
    private var lightCount = 0
    private var lastTimeNs = 0L
    private val shakeRng = Random(77)
    private val slotRgb = FloatArray(3)
    private val eventRgb = FloatArray(3)

    // Smooth viewmodel sway state
    private var prevCamYaw = 0f
    private var swayX = 0f
    private var swayY = 0f
    private var moodFogR = 0.022f
    private var moodFogG = 0.018f
    private var moodFogB = 0.044f
    private var moodRimR = 0.24f
    private var moodRimG = 0.36f
    private var moodRimB = 0.56f

    private fun initGl(forceRecreate: Boolean = false) {
        if (forceRecreate) {
            release()
        }
        GLES30.glClearColor(0.022f, 0.018f, 0.044f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        if (worldProgram == 0) {
            worldProgram = createProgram(WORLD_VERT, WORLD_FRAG)
            uMvp = GLES30.glGetUniformLocation(worldProgram, "uMvp")
            uModel = GLES30.glGetUniformLocation(worldProgram, "uModel")
            uBaseColor = GLES30.glGetUniformLocation(worldProgram, "uBaseColor")
            uEmissive = GLES30.glGetUniformLocation(worldProgram, "uEmissive")
            uCamPos = GLES30.glGetUniformLocation(worldProgram, "uCamPos")
            uFogDensity = GLES30.glGetUniformLocation(worldProgram, "uFogDensity")
            uFogColor = GLES30.glGetUniformLocation(worldProgram, "uFogColor")
            uRimColor = GLES30.glGetUniformLocation(worldProgram, "uRimColor")
            uSpecStrength = GLES30.glGetUniformLocation(worldProgram, "uSpecStrength")
            uWorldTime = GLES30.glGetUniformLocation(worldProgram, "uWorldTime")
            uTex = GLES30.glGetUniformLocation(worldProgram, "uTex")
            uLightCount = GLES30.glGetUniformLocation(worldProgram, "uLightCount")
            uLightPosRange = GLES30.glGetUniformLocation(worldProgram, "uLightPosRange")
            uLightColorInt = GLES30.glGetUniformLocation(worldProgram, "uLightColorInt")
            uAlpha = GLES30.glGetUniformLocation(worldProgram, "uAlpha")
        }

        if (blitProgram == 0) {
            blitProgram = createProgram(BLIT_VERT, BLIT_FRAG)
            uBlitTex = GLES30.glGetUniformLocation(blitProgram, "uBlitTex")
            uFlashColor = GLES30.glGetUniformLocation(blitProgram, "uFlashColor")
            uFlashAmount = GLES30.glGetUniformLocation(blitProgram, "uFlashAmount")
            uCrtEnabled = GLES30.glGetUniformLocation(blitProgram, "uCrtEnabled")
            uTime = GLES30.glGetUniformLocation(blitProgram, "uTime")
            uAberration = GLES30.glGetUniformLocation(blitProgram, "uAberration")
            uResolution = GLES30.glGetUniformLocation(blitProgram, "uResolution")
        }

        if (assets == null) {
            assets = ProceduralAssets()
        }
        ensureSceneFbo()
        if (blitVao == 0) {
            createBlitQuad()
        }
        lastTimeNs = System.nanoTime()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        initGl(forceRecreate = true)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = if (lastTimeNs == 0L) 0.016f else (now - lastTimeNs) * 1e-9f
        lastTimeNs = now
        fpsFrameCounter++
        fpsAccumSec += rawDt.coerceIn(0f, 0.5f)
        if (fpsAccumSec >= 0.5f) {
            measuredFps = (fpsFrameCounter / fpsAccumSec).toInt().coerceIn(1, 240)
            fpsFrameCounter = 0
            fpsAccumSec = 0f
        }

        simulation.step(rawDt)

        if (assets == null || worldProgram == 0 || fboId == 0 || blitProgram == 0 || blitVao == 0) {
            initGl(forceRecreate = false)
        }

        val a = assets ?: return
        ensureSceneFbo()

        // Update dynamic Lovecraftian atmosphere mood (bruised indigo -> blood crimson -> astral cyan)
        val dtMood = rawDt.coerceIn(0f, 0.08f)
        val lerpRate = (dtMood * 2.5f).coerceIn(0f, 1f)
        var anyBossEnragedMood = false
        for (b in simulation.bosses) {
            if (b.active && b.phase >= 2) { anyBossEnragedMood = true; break }
        }
        if (!anyBossEnragedMood) {
            for (ab in simulation.abominations) {
                if (ab.active && ab.enraged) { anyBossEnragedMood = true; break }
            }
        }
        val chronoMood = simulation.chronoActiveRemaining > 0.05f
        val targetFogR: Float
        val targetFogG: Float
        val targetFogB: Float
        val targetRimR: Float
        val targetRimG: Float
        val targetRimB: Float
        when {
            chronoMood -> {
                targetFogR = 0.014f; targetFogG = 0.040f; targetFogB = 0.072f
                targetRimR = 0.22f; targetRimG = 0.88f; targetRimB = 1.0f
            }
            anyBossEnragedMood -> {
                targetFogR = 0.068f; targetFogG = 0.012f; targetFogB = 0.024f
                targetRimR = 0.95f; targetRimG = 0.24f; targetRimB = 0.22f
            }
            simulation.currentWave >= 4 -> {
                targetFogR = 0.028f; targetFogG = 0.014f; targetFogB = 0.052f
                targetRimR = 0.56f; targetRimG = 0.28f; targetRimB = 0.78f
            }
            else -> {
                targetFogR = 0.020f; targetFogG = 0.022f; targetFogB = 0.046f
                targetRimR = 0.26f; targetRimG = 0.44f; targetRimB = 0.64f
            }
        }
        moodFogR += (targetFogR - moodFogR) * lerpRate
        moodFogG += (targetFogG - moodFogG) * lerpRate
        moodFogB += (targetFogB - moodFogB) * lerpRate
        moodRimR += (targetRimR - moodRimR) * lerpRate
        moodRimG += (targetRimG - moodRimG) * lerpRate
        moodRimB += (targetRimB - moodRimB) * lerpRate

        // 1. Render scene into either full native FBO or retro 480x270 FBO
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, activeFboW, activeFboH)
        GLES30.glClearColor(moodFogR, moodFogG, moodFogB, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        val fov = (simulation.fovDegrees + simulation.critPulse * 3.6f + simulation.chronoFlash * 4.5f).coerceIn(70f, 120f)
        val aspect = activeFboW.toFloat() / activeFboH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.15f, 138f)

        val camX: Float
        val camY: Float
        val camZ: Float
        val lookX: Float
        val lookY: Float
        val lookZ: Float

        if (simulation.phase == GamePhase.TITLE) {
            val ang = simulation.titleOrbitAngle
            camX = cos(ang) * 18.2f
            camY = 6.6f + sin(ang * 0.6f) * 0.45f
            camZ = sin(ang) * 18.2f
            lookX = 0f; lookY = 2.0f; lookZ = -2.5f
        } else {
            val sh = simulation.cameraShake * 0.24f
            val sx = if (sh > 0.005f) (shakeRng.nextFloat() - 0.5f) * sh else 0f
            val sy = if (sh > 0.005f) (shakeRng.nextFloat() - 0.5f) * sh else 0f
            val sz = if (sh > 0.005f) (shakeRng.nextFloat() - 0.5f) * sh else 0f
            camX = simulation.playerPos.x + sx
            camY = simulation.playerPos.y + sy
            camZ = simulation.playerPos.z + sz
            val cosP = cos(simulation.pitch)
            lookX = camX - sin(simulation.yaw) * cosP
            lookY = camY + sin(simulation.pitch)
            lookZ = camZ - cos(simulation.yaw) * cosP
        }

        // Smooth viewmodel sway from turn rate & vertical velocity
        var yawDelta = simulation.yaw - prevCamYaw
        while (yawDelta > Math.PI.toFloat()) yawDelta -= (2.0 * Math.PI).toFloat()
        while (yawDelta < -Math.PI.toFloat()) yawDelta += (2.0 * Math.PI).toFloat()
        prevCamYaw = simulation.yaw
        val swayLerp = (dtMood * 10f).coerceIn(0f, 1f)
        swayX += ((yawDelta * 0.52f).coerceIn(-0.085f, 0.085f) - swayX) * swayLerp
        swayY += (((-simulation.playerVel.y * 0.008f)).coerceIn(-0.06f, 0.06f) - swayY) * swayLerp

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        gatherPrioritizedLights(camX, camY, camZ)

        val worldTime = ((now % 1_000_000_000_000L) * 1e-9).toFloat()
        GLES30.glUseProgram(worldProgram)
        GLES30.glUniform3f(uCamPos, camX, camY, camZ)
        GLES30.glUniform1f(uFogDensity, FOG_DENSITY)
        GLES30.glUniform3f(uFogColor, moodFogR, moodFogG, moodFogB)
        GLES30.glUniform3f(uRimColor, moodRimR, moodRimG, moodRimB)
        GLES30.glUniform1f(uSpecStrength, 0.42f)
        GLES30.glUniform1f(uWorldTime, worldTime)
        GLES30.glUniform1i(uLightCount, lightCount)
        GLES30.glUniform4fv(uLightPosRange, MAX_LIGHTS, lightPosRange, 0)
        GLES30.glUniform4fv(uLightColorInt, MAX_LIGHTS, lightColorInt, 0)
        GLES30.glUniform1f(uAlpha, 1.0f)
        GLES30.glUniform1i(uTex, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        drawArena(a)
        drawContactShadows(a)
        drawAbyssEmbers(a)
        drawTelegraphs(a)
        drawEnemies(a)
        drawEnemyBolts(a)
        drawPowerUps(a)
        drawGems(a)
        drawDaggers(a)
        drawGrenades(a)
        drawLaserBeams(a)
        drawShockwaves(a)
        drawSparks(a)

        // Diegetic 3D right hand / weapon rendered in view-space
        if (simulation.phase != GamePhase.DEAD) {
            drawDiegeticHand(a, worldTime)
        }

        // 2. Blit scene FBO to fullscreen with optional CRT & Chrono-Dodge aberration
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(blitProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboColorTex)
        GLES30.glUniform1i(uBlitTex, 0)
        val crtOn = if (simulation.crtFilterEnabled) 1f else 0f
        val timeSec = ((now % 1_000_000_000_000L) * 1e-9).toFloat()
        val chronoActive = simulation.chronoActiveRemaining > 0.01f
        val pulseAberration = maxOf(
            simulation.deathFlash * 0.95f,
            simulation.damageFlash * 0.72f,
            simulation.getNovaFlash() * 0.75f,
            simulation.levelUpFlash * 0.55f,
            simulation.critPulse * 0.42f,
            simulation.chronoFlash * 0.92f,
            if (chronoActive) 0.52f else 0f,
            if (simulation.getTimeRiftRemaining() > 0.01f) 0.35f else 0f
        )
        GLES30.glUniform1f(uCrtEnabled, crtOn)
        GLES30.glUniform1f(uTime, timeSec)
        GLES30.glUniform1f(uAberration, pulseAberration)
        GLES30.glUniform2f(uResolution, activeFboW.toFloat(), activeFboH.toFloat())

        if (simulation.deathFlash > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.92f, 0.08f, 0.08f)
            GLES30.glUniform1f(uFlashAmount, simulation.deathFlash * 0.55f)
        } else if (simulation.damageFlash > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.92f, 0.08f, 0.12f)
            GLES30.glUniform1f(uFlashAmount, simulation.damageFlash * 0.38f)
        } else if (simulation.chronoFlash > 0.05f) {
            GLES30.glUniform3f(uFlashColor, 0.12f, 0.92f, 1.0f)
            GLES30.glUniform1f(uFlashAmount, simulation.chronoFlash * 0.24f)
        } else if (simulation.getNovaFlash() > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.72f, 0.18f, 1.0f)
            GLES30.glUniform1f(uFlashAmount, simulation.getNovaFlash() * 0.45f)
        } else if (simulation.levelUpFlash > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 1.0f, 0.78f, 0.25f)
            GLES30.glUniform1f(uFlashAmount, simulation.levelUpFlash * 0.42f)
        } else if (simulation.critPulse > 0.14f) {
            GLES30.glUniform3f(uFlashColor, 1.0f, 0.36f, 0.12f)
            GLES30.glUniform1f(uFlashAmount, simulation.critPulse * 0.08f)
        } else if (chronoActive) {
            GLES30.glUniform3f(uFlashColor, 0.08f, 0.78f, 1.0f)
            GLES30.glUniform1f(uFlashAmount, 0.11f)
        } else if (simulation.getTimeRiftRemaining() > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.12f, 0.85f, 1.0f)
            GLES30.glUniform1f(uFlashAmount, 0.10f)
        } else if (simulation.getOverdriveRemaining() > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 1.0f, 0.72f, 0.12f)
            GLES30.glUniform1f(uFlashAmount, 0.06f)
        } else if (simulation.getArenaEventColor(eventRgb)) {
            GLES30.glUniform3f(uFlashColor, eventRgb[0], eventRgb[1], eventRgb[2])
            GLES30.glUniform1f(uFlashAmount, 0.045f)
        } else {
            GLES30.glUniform3f(uFlashColor, 0f, 0f, 0f)
            GLES30.glUniform1f(uFlashAmount, 0f)
        }

        GLES30.glBindVertexArray(blitVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
    }

    private fun gatherPrioritizedLights(camX: Float, camY: Float, camZ: Float) {
        lightCount = 0
        // Priority 1: Player diegetic hand light (shifts dramatically by weapon tier!)
        val (hr, hg, hb, hi) = tierColor(simulation.powerTier)
        val pulse = 1f + simulation.handGlowPulse * 0.9f + simulation.muzzleFlashPulse * 0.65f
        addLight(
            camX, camY - 0.1f, camZ,
            range = 15.5f + simulation.muzzleFlashPulse * 3.0f,
            r = hr, g = hg, b = hb,
            intensity = hi * 1.45f * pulse
        )

        // Subtle warm center braziers/beacon on title screen so arena reads immediately
        if (simulation.phase == GamePhase.TITLE) {
            addLight(0f, 3.2f, 0f, 24f, 1.0f, 0.28f, 0.06f, 2.2f)
            addLight(14f, 2.5f, 10f, 18f, 0.9f, 0.15f, 0.15f, 1.3f)
            addLight(-14f, 2.5f, -10f, 18f, 0.95f, 0.4f, 0.08f, 1.3f)
            return
        }

        // Priority 2: Squid glowing weak-point crystals, Elder Eye Abominations & Centipede/Gigapede weak-points
        for (sq in simulation.squids) {
            if (!sq.active || lightCount >= MAX_LIGHTS) continue
            addLight(sq.crystalWorld.x, sq.crystalWorld.y, sq.crystalWorld.z, 13.5f, 1.0f, 0.18f, 0.12f, 2.3f)
        }
        for (b in simulation.bosses) {
            if (!b.active || lightCount >= MAX_LIGHTS) continue
            val p = 1.0f + sin(b.eyePulse) * (if (b.phase >= 2) 0.45f else 0.25f)
            val mult = if (b.phase >= 2) 3.8f else 2.7f
            addLight(b.pos.x, b.pos.y, b.pos.z, 22f, b.archetype.r, b.archetype.g, b.archetype.b, mult * p)
            if (b.slamPriming && lightCount < MAX_LIGHTS) {
                addLight(b.slamX, 0.9f, b.slamZ, 12.5f, 1.0f, 0.16f, 0.16f, 2.8f)
            }
        }
        for (ab in simulation.abominations) {
            if (!ab.active || lightCount >= MAX_LIGHTS) continue
            val p = 1.0f + sin(ab.eyePulse) * (if (ab.enraged) 0.42f else 0.25f)
            if (ab.enraged) {
                addLight(ab.pos.x, ab.pos.y, ab.pos.z, 21f, 1.0f, 0.14f, 0.72f, 3.6f * p)
            } else {
                addLight(ab.pos.x, ab.pos.y, ab.pos.z, 17f, 0.88f, 0.14f, 1.0f, 2.5f * p)
            }
        }
        for (kn in simulation.knights) {
            if (!kn.active || lightCount >= MAX_LIGHTS) continue
            addLight(
                kn.backCrystalWorld.x, kn.backCrystalWorld.y, kn.backCrystalWorld.z,
                11.0f, 0.22f, 0.92f, 1.0f, 2.15f
            )
        }
        for (k in simulation.kamikazes) {
            if (!k.active || lightCount >= MAX_LIGHTS) continue
            val boost = if (k.priming) 2.5f else 1.35f
            val range = if (k.priming) 12.5f else 8.0f
            addLight(k.pos.x, k.pos.y, k.pos.z, range, 1.0f, 0.34f, 0.08f, boost)
        }
        for (nc in simulation.necros) {
            if (!nc.active || lightCount >= MAX_LIGHTS) continue
            addLight(nc.pos.x, nc.pos.y, nc.pos.z, 13.0f, 0.36f, 1.0f, 0.72f, 2.1f)
        }
        for (gl in simulation.golems) {
            if (!gl.active || lightCount >= MAX_LIGHTS) continue
            val boost = if (gl.slamPriming) 3.1f else 2.0f
            addLight(gl.coreWorld.x, gl.coreWorld.y, gl.coreWorld.z, 13.5f, 1.0f, 0.48f, 0.10f, boost)
        }
        for (ar in simulation.archons) {
            if (!ar.active || lightCount >= MAX_LIGHTS) continue
            val boost = if (ar.chargingBeam) 3.0f else 1.75f
            addLight(ar.pos.x, ar.pos.y, ar.pos.z, 12.0f, 1.0f, 0.24f, 0.78f, boost)
        }
        for (gr in simulation.grenades) {
            if (!gr.active || lightCount >= MAX_LIGHTS) continue
            val pulseG = 1.15f + 0.5f * sin(gr.spin * 6f)
            addLight(gr.pos.x, gr.pos.y, gr.pos.z, if (gr.isCluster) 6.5f else 9.5f, gr.r, gr.g, gr.b, pulseG)
        }
        for (lb in simulation.laserBeams) {
            if (!lb.active || !lb.firing || lightCount >= MAX_LIGHTS) continue
            addLight((lb.startX + lb.endX) * 0.5f, (lb.startY + lb.endY) * 0.5f, (lb.startZ + lb.endZ) * 0.5f, 14f, lb.r, lb.g, lb.b, 2.9f)
        }
        for (c in simulation.centipedes) {
            if (!c.active || lightCount >= MAX_LIGHTS) continue
            var gemLightsAdded = 0
            var headLit = false
            for (seg in c.segments) {
                if (!seg.active) continue
                if (!headLit && lightCount < MAX_LIGHTS) {
                    if (c.isGigapede) {
                        if (c.enraged) {
                            addLight(seg.pos.x, seg.pos.y + 0.55f, seg.pos.z, 18.5f, 1.0f, 0.26f, 0.06f, 3.35f)
                        } else {
                            addLight(seg.pos.x, seg.pos.y + 0.55f, seg.pos.z, 14.5f, 1.0f, 0.62f, 0.12f, 2.35f)
                        }
                    } else {
                        addLight(seg.pos.x, seg.pos.y + 0.45f, seg.pos.z, 10.5f, 1.0f, 0.24f, 0.08f, 1.65f)
                    }
                    headLit = true
                    continue
                }
                if (seg.hasGem && gemLightsAdded < (if (c.isGigapede) 3 else 2) && lightCount < MAX_LIGHTS - 2) {
                    if (c.isGigapede) {
                        addLight(seg.pos.x, seg.pos.y + 0.8f, seg.pos.z, 10.0f, 1.0f, 0.36f, 0.08f, 1.75f)
                    } else {
                        addLight(seg.pos.x, seg.pos.y + 0.65f, seg.pos.z, 8.2f, 1.0f, 0.14f, 0.14f, 1.35f)
                    }
                    gemLightsAdded++
                }
            }
        }

        // Priority 3: Active telegraphs & world Power-Ups
        for (pu in simulation.powerUps) {
            if (!pu.active || lightCount >= MAX_LIGHTS) continue
            val (pr, pg, pb) = powerUpColor(pu.type)
            addLight(pu.pos.x, pu.pos.y + 0.5f, pu.pos.z, 10f, pr, pg, pb, 2.1f)
        }
        for (t in simulation.telegraphs) {
            if (!t.active || lightCount >= MAX_LIGHTS) continue
            val p = (t.timer / t.duration).coerceIn(0f, 1f)
            addLight(t.x, 2.2f, t.z, 10.5f, t.r, t.g, t.b, 2.0f * p)
        }

        // Priority 4: Homing daggers, Lances/Scythes, & Enemy Bolts
        for (d in simulation.daggers) {
            if (!d.active || lightCount >= MAX_LIGHTS) continue
            if (d.isHoming) {
                addLight(d.pos.x, d.pos.y, d.pos.z, 7.5f, 0.92f, 0.35f, 1.0f, 1.6f)
            } else if (d.weaponKind == WeaponMode.VOID_LANCE) {
                addLight(d.pos.x, d.pos.y, d.pos.z, 8.2f, 0.18f, 0.92f, 1.0f, 1.8f)
            } else if (d.weaponKind == WeaponMode.REAPER_SCYTHE) {
                addLight(d.pos.x, d.pos.y, d.pos.z, 8.5f, 0.20f, 1.0f, 0.72f, 1.65f)
            }
        }
        for (eb in simulation.enemyBolts) {
            if (!eb.active || lightCount >= MAX_LIGHTS - 3) continue
            addLight(eb.pos.x, eb.pos.y, eb.pos.z, 6.2f, 0.18f, 1.0f, 0.65f, 1.3f)
        }

        // Priority 5: Red gems
        for (g in simulation.gems) {
            if (!g.active || lightCount >= MAX_LIGHTS - 3) continue
            addLight(g.pos.x, g.pos.y + 0.35f, g.pos.z, 7.2f, 0.95f, 0.08f, 0.12f, 1.45f)
        }

        // Priority 6: ~20% budgeted normal spray/shotgun daggers
        for (d in simulation.daggers) {
            if (!d.active || d.isHoming || d.weaponKind != WeaponMode.DAGGERS || !d.emitLight || lightCount >= MAX_LIGHTS) continue
            addLight(d.pos.x, d.pos.y, d.pos.z, 5.8f, hr, hg, hb, 0.95f)
        }
        // Subtle living rim brazier beacon lights if budget remains
        val brTime = simulation.elapsedSeconds.toFloat()
        val brPulse = 0.85f + 0.15f * sin(brTime * 4.2f)
        val brazierCount = 6
        for (i in 0 until brazierCount) {
            if (lightCount >= simulation.graphicsQuality.maxDynamicLights) break
            val a = (i.toFloat() / brazierCount) * 6.28318f + 0.25f
            val bx = cos(a) * 21.8f
            val bz = sin(a) * 21.8f
            addLight(bx, 2.65f, bz, 11.5f, 1.0f, 0.34f, 0.10f, 1.05f * brPulse)
        }
    }

    private fun powerUpColor(type: PowerUpType): Triple<Float, Float, Float> = when (type) {
        PowerUpType.OVERDRIVE -> Triple(1.0f, 0.84f, 0.14f)
        PowerUpType.TIME_RIFT -> Triple(0.18f, 0.92f, 1.0f)
        PowerUpType.VOID_NOVA -> Triple(0.86f, 0.22f, 1.0f)
        PowerUpType.WARD_ORB -> Triple(0.18f, 1.0f, 0.56f)
    }

    private fun addLight(x: Float, y: Float, z: Float, range: Float, r: Float, g: Float, b: Float, intensity: Float) {
        val cap = simulation.graphicsQuality.maxDynamicLights.coerceAtMost(MAX_LIGHTS)
        if (lightCount >= cap) return
        val o = lightCount * 4
        lightPosRange[o] = x
        lightPosRange[o + 1] = y
        lightPosRange[o + 2] = z
        lightPosRange[o + 3] = range
        lightColorInt[o] = r
        lightColorInt[o + 1] = g
        lightColorInt[o + 2] = b
        lightColorInt[o + 3] = intensity
        lightCount++
    }

    private fun drawArena(a: ProceduralAssets) {
        Matrix.setIdentityM(modelMatrix, 0)
        GLES30.glUniform1f(uSpecStrength, 0.52f)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        drawMesh(a.arenaTopMesh, 0.88f, 0.86f, 0.96f, 0.025f, 0.022f, 0.042f)
        GLES30.glUniform1f(uSpecStrength, 0.25f)
        drawMesh(a.arenaRimMesh, 0.58f, 0.54f, 0.66f, 0.015f, 0.010f, 0.024f)

        // Glowing obsidian edge markers (intensify slightly when any boss enrages)
        var anyBossEnraged = false
        for (c in simulation.centipedes) {
            if (c.active && c.enraged) { anyBossEnraged = true; break }
        }
        if (!anyBossEnraged) {
            for (ab in simulation.abominations) {
                if (ab.active && ab.enraged) { anyBossEnraged = true; break }
            }
        }
        if (!anyBossEnraged) {
            for (b in simulation.bosses) {
                if (b.active && b.phase >= 2) { anyBossEnraged = true; break }
            }
        }
        val tSec = simulation.elapsedSeconds.toFloat()
        val edgePulse = 0.85f + 0.15f * sin(tSec * 3.4f)
        var edgeR = if (anyBossEnraged) 1.25f * edgePulse else 0.94f * edgePulse
        var edgeG = if (anyBossEnraged) 0.14f else 0.18f * edgePulse
        var edgeB = if (anyBossEnraged) 0.10f else 0.07f
        if (!anyBossEnraged && simulation.getArenaEventColor(eventRgb)) {
            edgeR = edgeR * 0.35f + eventRgb[0] * 0.95f * edgePulse
            edgeG = edgeG * 0.35f + eventRgb[1] * 0.95f * edgePulse
            edgeB = edgeB * 0.35f + eventRgb[2] * 0.95f * edgePulse
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        drawMesh(a.arenaEdgeRuneMesh, 0.25f, 0.08f, 0.06f, edgeR, edgeG, edgeB)

        // Low obsidian cover pillars with pulsing body rune & floating crown halo
        val pulse = 0.74f + 0.26f * sin(tSec * 2.6f)
        for (idx in com.example.game.engine.GameConstants.ARENA_PILLARS.indices) {
            val p = com.example.game.engine.GameConstants.ARENA_PILLARS[idx]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, 0f, p.z)
            drawMesh(a.pillarBodyMesh, 0.68f, 0.64f, 0.70f, 0.06f, 0.04f, 0.05f)

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            drawMesh(a.pillarRuneMesh, 0.25f, 0.06f, 0.04f, 1.18f * pulse, 0.36f * pulse, 0.11f)

            // Rotating emissive rune ring crowning each cover pillar
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.height + 0.08f, p.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, tSec * (28f + idx * 5f), 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, 2.35f, 2.35f, 1.0f)
            drawMesh(
                a.haloRingMesh,
                0f, 0f, 0f,
                (if (anyBossEnraged) 1.3f else 1.0f) * 0.62f * pulse,
                (if (anyBossEnraged) 0.18f else 0.28f) * pulse,
                0.08f * pulse
            )
        }

        // Additive floor shockwave ring on Tier-Up or Void Nova / Ward Shatter
        val nova = simulation.getNovaFlash()
        val lvl = simulation.levelUpFlash
        if (nova > 0.02f || lvl > 0.02f) {
            val strength = maxOf(nova, lvl)
            val isNova = nova >= lvl
            val ringRadius = (1f - strength) * 19f + 2.2f
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDepthMask(false)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, simulation.playerPos.x, 0.09f, simulation.playerPos.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, ringRadius, ringRadius, 1f)
            val rr = if (isNova) 0.78f * strength * 1.8f else 1.0f * strength * 1.9f
            val rg = if (isNova) 0.24f * strength * 1.8f else 0.78f * strength * 1.9f
            val rb = if (isNova) 1.0f * strength * 1.8f else 0.22f * strength * 1.9f
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, rr, rg, rb)
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        // Inlaid non-Euclidean summoning sigil pulsing gently beneath the central dais
        val sigilPulse = (if (anyBossEnraged) 0.58f else 0.28f) + 0.14f * sin(tSec * (if (anyBossEnraged) 3.8f else 1.6f))
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.sigilTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0.032f, 0f)
        Matrix.rotateM(modelMatrix, 0, tSec * (if (anyBossEnraged) 14f else 4.2f), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 7.2f, 1f, 7.2f)
        drawMesh(a.sigilQuadMesh, 0f, 0f, 0f, edgeR * sigilPulse, edgeG * sigilPulse * 0.9f, edgeB * sigilPulse + 0.10f)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        drawInteractiveArenaProps(a, tSec, anyBossEnraged)
        drawAbyssBackdrop(a, tSec, anyBossEnraged, edgeR, edgeG, edgeB)
    }

    /**
     * Smooth ground contact shadows beneath every creature, boss, barrel, and floating crystal
     * so entities feel firmly anchored in 3D space with instant height readability.
     */
    private fun drawContactShadows(a: ProceduralAssets) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.shadowTextureId)
        GLES30.glUniform1f(uSpecStrength, 0f)

        fun blob(x: Float, z: Float, height: Float, baseRadius: Float, baseAlpha: Float = 0.72f) {
            if (x * x + z * z > 24.5f * 24.5f) return
            val hAtten = (1f - (height / 10.5f)).coerceIn(0.18f, 1.0f)
            val rad = baseRadius * (0.95f + (height * 0.08f).coerceAtMost(0.8f))
            GLES30.glUniform1f(uAlpha, baseAlpha * hAtten)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, x, 0.025f, z)
            Matrix.scaleM(modelMatrix, 0, rad, 1f, rad)
            drawMesh(a.sigilQuadMesh, 0f, 0f, 0f, 0f, 0f, 0f)
        }

        for (sq in simulation.squids) if (sq.active) blob(sq.pos.x, sq.pos.z, sq.pos.y, 2.1f, 0.65f)
        for (sk in simulation.skulls1) if (sk.active) blob(sk.pos.x, sk.pos.z, sk.pos.y, 0.85f, 0.56f)
        for (sk in simulation.skulls2) if (sk.active) blob(sk.pos.x, sk.pos.z, sk.pos.y, 1.0f, 0.62f)
        for (sp in simulation.spiders) if (sp.active) blob(sp.pos.x, sp.pos.z, sp.pos.y, if (sp.isMini) 0.65f else 1.05f, 0.68f)
        for (cu in simulation.cultists) if (cu.active) blob(cu.pos.x, cu.pos.z, cu.pos.y, 1.1f, 0.70f)
        for (ab in simulation.abominations) if (ab.active) blob(ab.pos.x, ab.pos.z, ab.pos.y, 2.4f, 0.72f)
        for (k in simulation.kamikazes) if (k.active) blob(k.pos.x, k.pos.z, k.pos.y, 0.92f, 0.64f)
        for (kn in simulation.knights) if (kn.active) blob(kn.pos.x, kn.pos.z, kn.pos.y, 1.55f, 0.76f)
        for (lp in simulation.leapers) if (lp.active) blob(lp.pos.x, lp.pos.z, lp.pos.y, 1.05f, 0.68f)
        for (nc in simulation.necros) if (nc.active) blob(nc.pos.x, nc.pos.z, nc.pos.y, 1.25f, 0.66f)
        for (gl in simulation.golems) if (gl.active) blob(gl.pos.x, gl.pos.z, gl.pos.y, 2.25f, 0.82f)
        for (ar in simulation.archons) if (ar.active) blob(ar.pos.x, ar.pos.z, ar.pos.y, 1.45f, 0.60f)
        for (b in simulation.bosses) if (b.active) blob(b.pos.x, b.pos.z, b.pos.y, 3.4f, 0.84f)
        for (c in simulation.centipedes) {
            if (!c.active) continue
            val r = if (c.isGigapede) 1.55f else 1.15f
            for (seg in c.segments) if (seg.active) blob(seg.pos.x, seg.pos.z, seg.pos.y, r, 0.64f)
        }
        for (d in simulation.destructibles) {
            if (!d.active) continue
            blob(d.homeX, d.homeZ, if (d.isBarrel) 0.3f else 1.4f, if (d.isBarrel) 1.15f else 1.0f, 0.72f)
        }

        GLES30.glUniform1f(uAlpha, 1.0f)
        GLES30.glUniform1f(uSpecStrength, 0.42f)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawInteractiveArenaProps(
        a: ProceduralAssets,
        tSec: Float,
        anyBossEnraged: Boolean
    ) {
        // 1. Elevated standable sniper platforms
        for (idx in com.example.game.engine.GameConstants.ELEVATED_PLATFORMS.indices) {
            val pl = com.example.game.engine.GameConstants.ELEVATED_PLATFORMS[idx]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pl.x, 0f, pl.z)
            Matrix.scaleM(modelMatrix, 0, pl.halfW, pl.topY, pl.halfD)
            drawMesh(a.elevatedPlatformMesh, 0.72f, 0.68f, 0.74f, 0.05f, 0.03f, 0.045f)

            // Glowing ledge strip so edges are instantly legible in combat
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            val rimPulse = 0.78f + 0.22f * sin(tSec * 3.1f + idx)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pl.x, pl.topY - 0.10f, pl.z)
            Matrix.scaleM(modelMatrix, 0, pl.halfW * 2.02f, 0.12f, pl.halfD * 2.02f)
            drawMesh(
                a.sparkMesh, 0.15f, 0.1f, 0.12f,
                (if (anyBossEnraged) 1.25f else 0.92f) * rimPulse,
                (if (anyBossEnraged) 0.22f else 0.56f) * rimPulse,
                (if (anyBossEnraged) 0.14f else 0.20f) * rimPulse
            )
        }

        // 2. Jump pads with rising kinetic rings
        val padPulse = 0.75f + 0.25f * sin(tSec * 5.4f)
        for (idx in com.example.game.engine.GameConstants.JUMP_PADS.indices) {
            val jp = com.example.game.engine.GameConstants.JUMP_PADS[idx]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, jp.x, 0f, jp.z)
            drawMesh(a.jumpPadMesh, 0.55f, 0.58f, 0.66f, 0.06f, 0.12f, 0.18f)

            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDepthMask(false)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            // Base glowing disc ring
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, jp.x, 0.26f, jp.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 3.8f, 3.8f, 1.0f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 0.22f * padPulse, 0.98f * padPulse, 1.15f * padPulse)

            // Two rising energy rings signaling upward boost
            for (r in 0 until 2) {
                val lift = ((tSec * 1.45f + r * 0.5f + idx * 0.17f) % 1f)
                val alpha = (1f - lift) * 0.95f
                val sc = 2.6f - lift * 0.9f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, jp.x, 0.28f + lift * 1.65f, jp.z)
                Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, sc, sc, 1.0f)
                drawMesh(a.haloRingMesh, 0f, 0f, 0f, 0.30f * alpha, 1.05f * alpha, 1.0f * alpha)
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        // 3. Destructible magma barrels & amethyst power crystals
        for (i in simulation.destructibles.indices) {
            val d = simulation.destructibles[i]
            if (!d.active) continue
            val flash = d.hitFlash
            if (d.isBarrel) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, d.homeX, 0f, d.homeZ)
                drawMesh(
                    a.barrelMesh,
                    0.58f + flash * 0.42f, 0.24f + flash * 0.4f, 0.18f + flash * 0.3f,
                    0.35f + flash * 1.1f, 0.08f + flash * 0.6f, 0.04f
                )
                // Glowing magma core cap
                val mp = 0.72f + 0.28f * sin(tSec * 6.0f + i)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, d.homeX, 1.78f + sin(tSec * 3.5f + i) * 0.08f, d.homeZ)
                Matrix.rotateM(modelMatrix, 0, tSec * 90f + i * 25f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.42f * mp, 0.42f * mp, 0.42f * mp)
                drawMesh(a.octahedronMesh, 0.2f, 0.1f, 0.05f, 1.45f * mp, 0.48f * mp, 0.10f)
            } else {
                // Floating amethyst power crystal
                val bob = sin(tSec * 2.8f + d.spinPhase) * 0.26f
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, d.homeX, 1.45f + bob, d.homeZ)
                Matrix.rotateM(modelMatrix, 0, tSec * 68f + d.spinPhase * 57f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 1.15f, 1.75f, 1.15f)
                drawMesh(
                    a.octahedronMesh,
                    0.78f + flash * 0.22f, 0.28f + flash * 0.6f, 1.0f,
                    0.62f + flash * 0.9f, 0.20f + flash * 0.7f, 1.25f
                )
                // Grounded halo ring beneath crystal
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                GLES30.glDepthMask(false)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, d.homeX, 0.12f, d.homeZ)
                Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, 2.3f, 2.3f, 1f)
                drawMesh(a.haloRingMesh, 0f, 0f, 0f, 0.68f, 0.24f, 1.1f)
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            }
        }

        // 4. Shifting lava fissure hazard strips (telegraph warning -> active bubbling lava)
        val hzPhase = simulation.lavaHazardPhase
        if (hzPhase > 0) {
            val active = hzPhase == 2
            val pulse = if (active) {
                0.82f + 0.18f * sin(tSec * 12.0f)
            } else {
                0.45f + 0.55f * (0.5f + 0.5f * sin(tSec * 9.5f))
            }
            val angDeg = -simulation.lavaHazardAngle * 57.2958f
            val width = if (active) 4.4f else 4.2f
            val er = if (active) 1.55f * pulse else 1.05f * pulse
            val eg = if (active) 0.34f * pulse else 0.42f * pulse
            val eb = if (active) 0.05f else 0.08f

            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDepthMask(false)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            // Primary fissure strip across arena
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, angDeg, 0f, 1f, 0f)
            Matrix.translateM(modelMatrix, 0, 0f, if (active) 0.08f else 0.05f, 0f)
            Matrix.scaleM(modelMatrix, 0, width, 0.06f, 45.0f)
            drawMesh(a.sparkMesh, 0f, 0f, 0f, er, eg, eb)
            // Secondary perpendicular strip during high-intensity waves
            if (simulation.lavaHazardCross) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.rotateM(modelMatrix, 0, angDeg + 90f, 0f, 1f, 0f)
                Matrix.translateM(modelMatrix, 0, 0f, if (active) 0.08f else 0.05f, 0f)
                Matrix.scaleM(modelMatrix, 0, width, 0.06f, 45.0f)
                drawMesh(a.sparkMesh, 0f, 0f, 0f, er, eg, eb)
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawAbyssBackdrop(
        a: ProceduralAssets,
        tSec: Float,
        anyBossEnraged: Boolean,
        accentR: Float,
        accentG: Float,
        accentB: Float
    ) {
        val quality = simulation.graphicsQuality
        val chrono = simulation.chronoActiveRemaining > 0.01f
        val runeR = if (chrono) 0.24f else if (anyBossEnraged) 1.35f else accentR * 1.15f
        val runeG = if (chrono) 0.92f else if (anyBossEnraged) 0.16f else accentG * 1.15f
        val runeB = if (chrono) 1.05f else if (anyBossEnraged) 0.24f else accentB * 1.25f

        var bossActive = false
        for (b in simulation.bosses) {
            if (b.active) { bossActive = true; break }
        }

        // 0. Monumental Boss Temple archway & colonnade behind the north arena edge
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -2.2f, -31.5f)
        drawMesh(
            a.templeArchMesh,
            0.34f, 0.29f, 0.36f,
            runeR * (if (bossActive) 0.20f else 0.06f),
            runeG * (if (bossActive) 0.08f else 0.04f),
            runeB * (if (bossActive) 0.10f else 0.05f)
        )
        // Glowing portal core & keystone rune inside the temple arch
        val gatePulse = (if (bossActive) 0.95f else 0.42f) + 0.18f * sin(tSec * (if (bossActive) 4.4f else 1.8f))
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 9.8f, -32.2f)
        Matrix.rotateM(modelMatrix, 0, tSec * (if (bossActive) 22f else 6f), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 14.5f, 14.5f, 1.5f)
        drawMesh(a.haloRingMesh, 0f, 0f, 0f, runeR * gatePulse, runeG * gatePulse * 0.72f, runeB * gatePulse * 0.78f)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        // 0b. Colossal Lovecraftian Abyssal Eclipse looming high behind the Boss Temple
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 22.5f, -54.0f)
        drawMesh(a.eclipseMesh, 0.01f, 0.01f, 0.02f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 22.5f, -53.2f)
        Matrix.rotateM(modelMatrix, 0, tSec * (if (anyBossEnraged) 14f else 4f), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 34f, 34f, 1f)
        drawMesh(a.haloRingMesh, 0f, 0f, 0f, runeR * 1.15f, runeG * 0.78f, runeB * 1.05f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 22.5f, -52.8f)
        Matrix.rotateM(modelMatrix, 0, -tSec * (if (anyBossEnraged) 20f else 6f), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 42f, 42f, 1f)
        drawMesh(a.haloRingMesh, 0f, 0f, 0f, runeR * 0.48f, runeG * 0.42f, runeB * 0.76f)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        // 0c. Writhing colossal outer cosmic tentacles emerging out of the abyssal mist
        val tendrilCount = if (quality.showOverheadRings) 6 else 3
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        for (ti in 0 until tendrilCount) {
            val ang = (ti.toFloat() / tendrilCount) * 6.28318f + 0.52f
            val dist = 31.5f + (ti % 2) * 5.0f
            val tx = cos(ang) * dist
            val tz = sin(ang) * dist
            val sway = sin(tSec * 0.65f + ti * 1.4f) * 9.5f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, tx, -9.5f, tz)
            Matrix.rotateM(modelMatrix, 0, -ang * 57.2958f + 90f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sway, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, 8f + cos(tSec * 0.45f + ti) * 6f, 1f, 0f, 0f)
            drawMesh(a.outerTendrilMesh, 0.22f, 0.18f, 0.28f, runeR * 0.06f, runeG * 0.05f, runeB * 0.09f)
        }

        // 1. Living pulsing rim braziers around the arena perimeter
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        val brazierCount = 6
        val flamePulse = 0.85f + 0.15f * sin(tSec * 5.2f)
        for (i in 0 until brazierCount) {
            val ang = (i.toFloat() / brazierCount) * 6.28318f + 0.25f
            val bx = cos(ang) * 21.8f
            val bz = sin(ang) * 21.8f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, bx, 0f, bz)
            Matrix.rotateM(modelMatrix, 0, (-ang * 57.2958f), 0f, 1f, 0f)
            drawMesh(a.brazierMesh, 0.45f, 0.40f, 0.46f, 0.06f, 0.03f, 0.04f)

            // Emissive flame crystal hovering in the brazier bowl
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, bx, 2.28f + sin(tSec * 3.8f + i) * 0.10f, bz)
            Matrix.rotateM(modelMatrix, 0, tSec * 72f + i * 33f, 0f, 1f, 0f)
            val s = 0.56f * flamePulse
            Matrix.scaleM(modelMatrix, 0, s, s * 1.35f, s)
            drawMesh(a.octahedronMesh, 0.2f, 0.1f, 0.1f, runeR * 1.4f, runeG * 1.2f, runeB * 1.1f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        }

        // 2. Monolithic abyssal spires towering outside the arena edge
        val monolithCount = quality.backdropMonoliths
        for (i in 0 until monolithCount) {
            val ang = (i.toFloat() / monolithCount) * 6.28318f + (if (i % 2 == 0) 0f else 0.12f)
            val dist = 36f + (i % 3) * 8.5f
            val mx = cos(ang) * dist
            val mz = sin(ang) * dist
            val yBob = sin(tSec * 0.55f + i * 1.3f) * 0.85f
            val heightScale = 0.85f + (i % 3) * 0.28f
            val tilt = if (i % 2 == 0) 6f else -5f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, mx, -4.5f + yBob, mz)
            Matrix.rotateM(modelMatrix, 0, -ang * 57.2958f + 90f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, tilt, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.1f + (i % 2) * 0.3f, heightScale, 1.0f)
            drawMesh(a.abyssMonolithMesh, 0.24f, 0.20f, 0.28f, runeR * 0.08f, runeG * 0.05f, runeB * 0.09f)

            // Glowing rune strip floating along monolith flank
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cos(ang) * (dist - 2.2f), 5.5f + yBob + (i % 3) * 2.5f, sin(ang) * (dist - 2.2f))
            Matrix.rotateM(modelMatrix, 0, -ang * 57.2958f + 90f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.36f, 6.2f * heightScale, 0.22f)
            drawMesh(a.sparkMesh, 0f, 0f, 0f, runeR * 0.82f, runeG * 0.65f, runeB * 0.72f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        }

        // 3. Giant slowly rotating overhead abyssal rune rings
        if (quality.showOverheadRings) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDepthMask(false)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            for (rIdx in 0 until 3) {
                val rScale = 44f + rIdx * 24f
                val rY = 20f + rIdx * 9f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0f, rY, 0f)
                Matrix.rotateM(modelMatrix, 0, 90f + sin(tSec * 0.2f + rIdx) * 14f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, tSec * (5f + rIdx * 3.5f) * (if (rIdx % 2 == 0) 1f else -1f), 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, rScale, rScale, 1.8f)
                val alphaBoost = 0.26f + (if (anyBossEnraged) 0.16f else 0f)
                drawMesh(a.haloRingMesh, 0f, 0f, 0f, runeR * alphaBoost, runeG * alphaBoost, runeB * alphaBoost)
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawTelegraphs(a: ProceduralAssets) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (t in simulation.telegraphs) {
            if (!t.active) continue
            val p = (t.timer / t.duration).coerceIn(0f, 1f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, 0f, t.z)
            Matrix.scaleM(modelMatrix, 0, 0.4f + p * 0.9f, 1f, 0.4f + p * 0.9f)
            drawMesh(a.telegraphMesh, 0f, 0f, 0f, t.r * p * 1.4f, t.g * p * 1.4f, t.b * p * 1.4f)
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawEnemies(a: ProceduralAssets) {
        val globalTime = simulation.elapsedSeconds.toFloat()
        // Squids: armored carapace + bright rotating crystal weak point + organic abyssal tilt
        for (sq in simulation.squids) {
            if (!sq.active) continue
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sq.pos.x, sq.pos.y, sq.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sq.spinAngle.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sin(sq.age * 1.8f) * 6.5f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, cos(sq.age * 1.3f) * 4.5f, 1f, 0f, 0f)
            val flash = sq.hitFlash
            drawMesh(
                a.squidBodyMesh,
                0.55f, 0.56f, 0.62f,
                0.08f + flash * 0.8f, 0.06f + flash * 0.7f, 0.12f + flash * 0.7f
            )

            // Weak-point glowing crystal on the side
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sq.crystalWorld.x, sq.crystalWorld.y, sq.crystalWorld.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sq.spinAngle * 2.5).toFloat(), 0f, 1f, 0f)
            drawMesh(a.squidCrystalMesh, 0.2f, 0.05f, 0.05f, 1.35f + flash, 0.18f + flash * 0.9f, 0.12f + flash * 0.8f)
        }

        // Skull I + glowing bone-amber eyes + chattering wobble
        for (sk in simulation.skulls1) {
            if (!sk.active) continue
            val chatter = sin(globalTime * 11f + sk.bobPhase) * 7f
            val pitchBob = cos(globalTime * 7.5f + sk.bobPhase) * 4.5f
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sk.pos.x, sk.pos.y, sk.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sk.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, pitchBob, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, chatter, 0f, 0f, 1f)
            val f = sk.hitFlash
            drawMesh(a.skull1Mesh, 0.95f, 0.88f, 0.78f, 0.38f + f, 0.30f + f, 0.22f + f * 0.8f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            drawMesh(a.skullEyesMesh, 0.2f, 0.08f, 0.05f, 1.55f, 0.55f, 0.12f)
        }

        // Skull II (horned crimson-ember skull + blazing red eyes + aggressive chatter)
        for (sk in simulation.skulls2) {
            if (!sk.active) continue
            val chatter = sin(globalTime * 14f + sk.bobPhase) * 9.5f
            val pitchBob = cos(globalTime * 9.5f + sk.bobPhase) * 6f
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sk.pos.x, sk.pos.y, sk.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sk.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, pitchBob, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, chatter, 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, 1.15f, 1.15f, 1.15f)
            val f = sk.hitFlash
            drawMesh(a.skull2Mesh, 1.0f, 0.78f, 0.65f, 0.85f + f, 0.28f + f, 0.08f + f * 0.8f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            drawMesh(a.skullEyesMesh, 0.2f, 0.04f, 0.04f, 1.85f, 0.16f, 0.10f)
        }

        // Centipedes & Gigapedes (Devil Daggers style armored head, mandibles, eyes & glowing weak-point gems)
        for (c in simulation.centipedes) {
            if (!c.active) continue
            val baseScale = if (c.isGigapede) 1.38f else 1.0f
            var isHead = true
            var segOrdinal = 0
            for (seg in c.segments) {
                if (!seg.active) continue
                val f = seg.hitFlash
                val dmgRatio = if (seg.maxHp > 0f) (1f - (seg.hp / seg.maxHp)).coerceIn(0f, 1f) else 0f
                val headBoost = if (isHead) 1.08f else 1.0f
                val s = baseScale * headBoost
                val pitchDeg = Math.toDegrees(seg.pitch.toDouble()).toFloat() * 0.65f
                val yawDeg = Math.toDegrees(seg.yaw.toDouble()).toFloat()

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, seg.pos.x, seg.pos.y, seg.pos.z)
                Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, s, s, s)

                if (isHead) {
                    if (c.isGigapede) {
                        val enragePulse = if (c.enraged) (0.5f + 0.5f * sin(globalTime * 16f)) else 0f
                        drawMesh(
                            a.centipedeHeadMesh,
                            if (c.enraged) 1.0f else 0.95f,
                            if (c.enraged) 0.52f else 0.78f,
                            if (c.enraged) 0.36f else 0.56f,
                            0.36f + f + dmgRatio * 0.25f + enragePulse * 0.58f,
                            0.18f + f + dmgRatio * 0.10f + enragePulse * 0.08f,
                            0.06f + f * 0.7f
                        )
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                        drawMesh(
                            a.centipedeEyesMesh,
                            0.2f, 0.1f, 0.02f,
                            2.25f + f + enragePulse * 0.9f,
                            if (c.enraged) 0.42f + enragePulse * 0.4f + f * 0.5f else 1.35f + f * 0.5f,
                            0.12f + enragePulse * 0.25f
                        )
                    } else {
                        drawMesh(
                            a.centipedeHeadMesh,
                            0.92f, 0.80f, 0.68f,
                            0.24f + f + dmgRatio * 0.22f, 0.12f + f * 0.85f, 0.08f + f * 0.7f
                        )
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                        drawMesh(a.centipedeEyesMesh, 0.2f, 0.04f, 0.02f, 1.95f + f, 0.34f + f * 0.6f, 0.08f)
                    }
                    isHead = false
                } else if (seg.hasGem) {
                    if (c.isGigapede) {
                        drawMesh(
                            a.centipedeSegMesh,
                            0.90f, 0.74f, 0.55f,
                            0.24f + f + dmgRatio * 0.28f, 0.14f + f * 0.8f + dmgRatio * 0.08f, 0.07f + f * 0.7f
                        )
                    } else {
                        drawMesh(
                            a.centipedeSegMesh,
                            0.88f, 0.78f, 0.68f,
                            0.18f + f + dmgRatio * 0.25f, 0.11f + f * 0.8f, 0.09f + f * 0.7f
                        )
                    }
                } else {
                    // Empty hollow shell after gem shatter — visually darker for instant target reading
                    drawMesh(
                        a.centipedeSegMesh,
                        0.40f, 0.35f, 0.34f,
                        0.03f + f * 0.7f, 0.025f + f * 0.6f, 0.03f + f * 0.6f
                    )
                }

                if (seg.hasGem) {
                    val pulseWave = 0.5f + 0.5f * sin(globalTime * (if (c.isGigapede) 8.5f else 6.8f) + segOrdinal * 0.9f)
                    val gemScale = (if (c.isGigapede) 0.76f else 0.68f) + pulseWave * 0.14f + f * 0.22f
                    val spinDeg = ((globalTime * 150f) + segOrdinal * 42f) % 360f
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                    Matrix.translateM(modelMatrix, 0, 0f, 0.64f + pulseWave * 0.06f, 0f)
                    Matrix.rotateM(modelMatrix, 0, spinDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, gemScale, gemScale * 1.18f, gemScale)
                    if (c.isGigapede) {
                        drawMesh(
                            a.octahedronMesh,
                            0.25f, 0.08f, 0.02f,
                            1.95f + pulseWave * 0.65f + f,
                            0.78f + pulseWave * 0.45f + f * 0.7f,
                            0.14f + f * 0.7f
                        )
                    } else {
                        drawMesh(
                            a.octahedronMesh,
                            0.18f, 0.02f, 0.02f,
                            1.75f + pulseWave * 0.55f + f,
                            0.18f + pulseWave * 0.16f + f * 0.8f,
                            0.14f + f * 0.8f
                        )
                    }
                }
                segOrdinal++
            }
        }

        // Spiders with rhythmic crawl pitch/roll bob
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (sp in simulation.spiders) {
            if (!sp.active) continue
            val crawlFreq = if (sp.isMini) 20f else 14f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sp.pos.x, sp.pos.y, sp.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sp.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sin(sp.age * crawlFreq) * 6.5f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, cos(sp.age * crawlFreq * 0.7f) * 4.5f, 1f, 0f, 0f)
            val s = if (sp.isMini) 0.62f else 1.0f
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            val f = sp.hitFlash
            drawMesh(a.spiderBodyMesh, 0.25f, 0.08f, 0.28f, 0.65f + f, 0.10f + f, 0.78f + f)
        }

        // Pulsing Spider Eggs
        for (e in simulation.eggs) {
            if (!e.active) continue
            val pulse = 1.0f + sin(e.pulsePhase) * 0.16f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, e.pos.x, e.pos.y, e.pos.z)
            Matrix.scaleM(modelMatrix, 0, pulse, pulse, pulse)
            val f = e.hitFlash
            drawMesh(a.eggMesh, 0.2f, 0.05f, 0.22f, 0.95f + f, 0.22f + f, 0.85f + f)
        }

        // Eldritch Acolytes (Cultists) with gentle ritual levitation sway
        for (cu in simulation.cultists) {
            if (!cu.active) continue
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cu.pos.x, cu.pos.y, cu.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(cu.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sin(cu.bobPhase * 0.9f) * 6.5f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, cos(cu.bobPhase * 0.65f) * 4.0f, 1f, 0f, 0f)
            val f = cu.hitFlash
            drawMesh(a.cultistMesh, 0.16f, 0.28f, 0.24f, 0.12f + f, 0.65f + f, 0.45f + f)
        }

        // Lovecraftian Elder Eye Abominations
        for (ab in simulation.abominations) {
            if (!ab.active) continue
            val enrageGlow = if (ab.enraged) (0.5f + 0.5f * sin(ab.eyePulse * 2.2f)) else 0f
            val pulse = 1.0f + sin(ab.eyePulse) * (if (ab.enraged) 0.14f else 0.08f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ab.pos.x, ab.pos.y, ab.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(ab.spinAngle.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, pulse, pulse, pulse)
            val f = ab.hitFlash
            drawMesh(
                a.abominationMesh,
                if (ab.enraged) 0.44f else 0.28f,
                0.12f,
                0.34f,
                0.45f + f + enrageGlow * 0.65f,
                0.08f + f * 0.7f + enrageGlow * 0.08f,
                0.68f + f + enrageGlow * 0.25f
            )

            // Pulsing blazing central elder eye core
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ab.pos.x, ab.pos.y, ab.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(ab.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            val eyeS = (if (ab.enraged) 0.80f else 0.68f) + sin(ab.eyePulse * 1.4f) * 0.14f
            Matrix.scaleM(modelMatrix, 0, eyeS, eyeS, eyeS)
            drawMesh(
                a.octahedronMesh,
                0.15f, 0.04f, 0.1f,
                1.85f + f + enrageGlow * 0.85f,
                0.16f + f + enrageGlow * 0.35f,
                0.55f + f + enrageGlow * 0.4f
            )
        }

        // Erupting Void Tendrils
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (td in simulation.tendrils) {
            if (!td.active || td.height <= 0.08f) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, td.x, 0f, td.z)
            Matrix.rotateM(modelMatrix, 0, (td.age * 90f), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.9f, td.height / 3.2f, 0.9f)
            val f = td.hitFlash
            drawMesh(a.tendrilMesh, 0.16f, 0.06f, 0.22f, 0.55f + f, 0.12f + f, 0.98f + f)
        }

        // Wybuchowy Kamikadze (intensifying violent jitter when priming)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (k in simulation.kamikazes) {
            if (!k.active) continue
            val fuseUrgency = if (k.priming) (1f - (k.fuseTimer / k.fuseDuration)).coerceIn(0f, 1f) else 0f
            val pulse = if (k.priming) (1.0f + (0.20f + fuseUrgency * 0.16f) * sin(k.bobPhase * 2.4f)) else 1.0f
            val f = k.hitFlash
            val primeGlow = if (k.priming) (0.55f + 0.45f * sin(k.bobPhase * 2.8f)) else 0f
            val jitter = if (k.priming) sin(globalTime * (38f + fuseUrgency * 28f) + k.bobPhase) * (0.06f + fuseUrgency * 0.12f) else 0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, k.pos.x + jitter, k.pos.y, k.pos.z - jitter * 0.8f)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(k.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, globalTime * (95f + fuseUrgency * 260f), 0f, 0f, 1f)
            if (k.priming) {
                Matrix.rotateM(modelMatrix, 0, sin(globalTime * 42f) * (10f + fuseUrgency * 14f), 1f, 0f, 0f)
            }
            Matrix.scaleM(modelMatrix, 0, pulse, pulse, pulse)
            drawMesh(
                a.kamikazeMesh,
                0.35f, 0.10f, 0.04f,
                1.35f + primeGlow * 0.9f + f,
                0.34f + primeGlow * 0.35f + f * 0.7f,
                0.08f + f * 0.5f
            )
        }

        // Opancerzony Rycerz Otchłani (Armored front tower shield vs glowing rear weak crystal)
        for (kn in simulation.knights) {
            if (!kn.active) continue
            val yawDeg = Math.toDegrees(kn.yaw.toDouble()).toFloat()
            val strideRoll = sin(kn.stepPhase) * 4.5f
            val f = kn.hitFlash
            val sf = kn.shieldFlash

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, kn.pos.x, kn.pos.y, kn.pos.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, strideRoll, 0f, 0f, 1f)
            drawMesh(a.knightBodyMesh, 0.48f, 0.50f, 0.58f, 0.10f + f, 0.10f + f, 0.16f + f)

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            drawMesh(
                a.knightShieldMesh,
                0.28f, 0.44f, 0.68f,
                0.14f + sf * 1.1f + f * 0.3f,
                0.36f + sf * 1.2f + f * 0.3f,
                0.72f + sf * 1.3f + f * 0.3f
            )

            // Back weak-point crystal (2.6x crit target)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, kn.backCrystalWorld.x, kn.backCrystalWorld.y, kn.backCrystalWorld.z)
            Matrix.rotateM(modelMatrix, 0, globalTime * 190f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.85f, 0.85f, 0.85f)
            drawMesh(a.squidCrystalMesh, 0.10f, 0.28f, 0.32f, 0.28f + f, 1.48f + f, 1.85f + f)
        }

        // Cień-Skoczek (Stalking / coiled shadow pouncer)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (lp in simulation.leapers) {
            if (!lp.active) continue
            val yawDeg = Math.toDegrees(lp.yaw.toDouble()).toFloat()
            val f = lp.hitFlash
            val coil = lp.coilTimer > 0f
            val sxz = if (coil) 1.24f else 1.0f
            val sy = if (coil) 0.62f else if (lp.pouncing) 1.18f else 1.0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, lp.pos.x, lp.pos.y, lp.pos.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sxz, sy, if (lp.pouncing) 1.28f else sxz)
            drawMesh(
                a.leaperMesh,
                0.22f, 0.08f, 0.34f,
                (if (coil) 1.35f else 0.72f) + f,
                0.14f + f,
                (if (coil || lp.pouncing) 1.55f else 0.98f) + f
            )
        }

        // Nekro-Kapłan (Floating summoner projecting ward aura + ritual sway)
        for (nc in simulation.necros) {
            if (!nc.active) continue
            val f = nc.hitFlash
            val ward = 0.5f + 0.5f * sin(nc.wardPulse)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, nc.pos.x, nc.pos.y, nc.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(nc.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sin(nc.bobPhase * 0.85f) * 6.5f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, cos(nc.bobPhase * 0.6f) * 3.8f, 1f, 0f, 0f)
            drawMesh(
                a.necroMesh,
                0.24f, 0.42f, 0.38f,
                0.14f + f,
                0.88f + ward * 0.35f + f,
                0.62f + ward * 0.35f + f
            )
        }

        // Runiczny Golem (Heavy armored monolith + 3 orbiting stone slabs + glowing chest core + stomp sway)
        for (gl in simulation.golems) {
            if (!gl.active) continue
            val f = gl.hitFlash
            val yawDeg = Math.toDegrees(gl.yaw.toDouble()).toFloat()
            val slamPulse = if (gl.slamPriming) (0.5f + 0.5f * sin(globalTime * 20f)) else 0f
            val stompRoll = if (gl.slamPriming) sin(globalTime * 28f) * 3.5f else sin(gl.stepPhase) * 4.2f

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gl.pos.x, gl.pos.y, gl.pos.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, stompRoll, 0f, 0f, 1f)
            drawMesh(
                a.golemBodyMesh,
                0.46f, 0.44f, 0.48f,
                0.16f + slamPulse * 0.85f + f,
                0.08f + slamPulse * 0.25f + f,
                0.06f + f * 0.7f
            )

            // 3 orbiting carved shield slabs
            for (i in 0 until 3) {
                val ang = gl.slabAngle + i * (2f * kotlin.math.PI.toFloat() / 3f)
                val sx = gl.pos.x + cos(ang) * 1.95f
                val sz = gl.pos.z + sin(ang) * 1.95f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, sx, gl.pos.y + sin(globalTime * 2.5f + i) * 0.14f, sz)
                Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(ang.toDouble()).toFloat() + 90f, 0f, 1f, 0f)
                drawMesh(
                    a.golemSlabMesh,
                    0.54f, 0.48f, 0.44f,
                    0.22f + slamPulse * 0.55f + f * 0.5f,
                    0.12f + f * 0.4f,
                    0.05f + f * 0.4f
                )
            }

            // Glowing chest core weakpoint
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gl.coreWorld.x, gl.coreWorld.y, gl.coreWorld.z)
            Matrix.rotateM(modelMatrix, 0, globalTime * 165f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.92f + slamPulse * 0.22f, 0.92f + slamPulse * 0.22f, 0.92f + slamPulse * 0.22f)
            drawMesh(a.squidCrystalMesh, 0.25f, 0.12f, 0.04f, 2.0f + f, 0.95f + f, 0.18f + f)
        }

        // Archont Laserowy (Winged hovering sniper with charging prism core)
        for (ar in simulation.archons) {
            if (!ar.active) continue
            val f = ar.hitFlash
            val chargeGlow = if (ar.chargingBeam) (0.6f + 0.4f * sin(globalTime * 24f)) else 0f
            val bob = sin(ar.bobPhase) * 0.22f
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ar.pos.x, ar.pos.y + bob, ar.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(ar.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, sin(ar.wingAngle) * 7f, 0f, 0f, 1f)
            drawMesh(
                a.archonMesh,
                0.42f, 0.28f, 0.48f,
                0.46f + chargeGlow * 0.95f + f,
                0.10f + chargeGlow * 0.18f + f,
                0.68f + chargeGlow * 0.85f + f
            )

            // Forward emitter core
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.translateM(modelMatrix, 0, 0f, 0.22f, 0.72f)
            val cs = 0.56f + chargeGlow * 0.34f
            Matrix.scaleM(modelMatrix, 0, cs, cs, cs)
            drawMesh(a.octahedronMesh, 0.25f, 0.08f, 0.2f, 1.95f + f, 0.28f + chargeGlow * 0.55f + f, 1.45f + f)
        }

        // Cykliczne Bossy Areny (3-phase towering overlords)
        for (b in simulation.bosses) {
            if (!b.active) continue
            val f = b.hitFlash
            val p2 = b.phase >= 2
            val p3 = b.phase >= 3
            val pulse = 1.0f + sin(b.eyePulse) * (if (p3) 0.13f else if (p2) 0.10f else 0.05f)
            val enrageFlicker = if (p2) (0.5f + 0.5f * sin(b.eyePulse * (if (p3) 3.1f else 2.1f))) else 0f
            val br = if (p3) (b.archetype.r * 0.75f + 0.25f) else b.archetype.r
            val bg = if (p3) b.archetype.g * 0.65f else b.archetype.g
            val bb = if (p3) (b.archetype.b * 0.65f + 0.35f) else b.archetype.b

            val bankTilt = sin(globalTime * (if (p3) 2.6f else 1.4f) + b.orbitAngle) * (if (p3) 9f else 5.5f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y, b.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, bankTilt, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, cos(b.eyePulse * 0.6f) * 3.5f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.38f * pulse, 1.38f * pulse, 1.38f * pulse)
            drawMesh(
                a.bossBodyMesh,
                0.35f + br * 0.38f,
                0.22f + bg * 0.32f,
                0.24f + bb * 0.32f,
                br * (0.65f + enrageFlicker * (if (p3) 1.05f else 0.75f)) + f,
                bg * (0.48f + enrageFlicker * 0.45f) + f,
                bb * (0.52f + enrageFlicker * (if (p3) 0.85f else 0.45f)) + f
            )

            // Orbiting jagged boss crown spikes with tilting wrath angle in Phase II/III
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y + 0.35f, b.pos.z)
            Matrix.rotateM(modelMatrix, 0, if (p3) 14f else if (p2) 8f else 0f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.spinAngle.toDouble()).toFloat() * (if (p3) 1.8f else 1f), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.25f * pulse, 1.25f, 1.25f * pulse)
            drawMesh(
                a.bossCrownMesh,
                br * 0.2f, bg * 0.2f, bb * 0.2f,
                br * (1.45f + enrageFlicker * 1.2f) + f,
                bg * (1.35f + enrageFlicker * 0.6f) + f,
                bb * (1.35f + enrageFlicker * 0.8f) + f
            )

            // Blazing inner core + spinning energy ring
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y + 0.2f, b.pos.z)
            Matrix.rotateM(modelMatrix, 0, -globalTime * (if (p3) 220f else 140f), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.25f, 1.35f, 1.25f)
            drawMesh(a.octahedronMesh, 0.2f, 0.1f, 0.1f, br * 2.1f + f, bg * 2.0f + f, bb * 2.0f + f)
        }

        // Additive floor telegraph rings for Kamikaze blast, Leaper coil, Necro ward aura & Boss Slam
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)

        for (k in simulation.kamikazes) {
            if (!k.active || !k.priming) continue
            val progress = (1f - (k.fuseTimer / k.fuseDuration)).coerceIn(0f, 1f)
            val outerScale = k.blastRadius / 0.296f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, k.pos.x, 0.08f, k.pos.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, outerScale, outerScale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 1.75f, 0.28f, 0.08f)

            val fillScale = outerScale * (0.25f + 0.75f * progress)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, k.pos.x, 0.09f, k.pos.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, fillScale, fillScale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 1.95f, 0.72f, 0.14f)
        }

        for (lp in simulation.leapers) {
            if (!lp.active || lp.coilTimer <= 0f) continue
            val ringScale = (1.35f / 0.296f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, lp.pos.x, 0.08f, lp.pos.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, ringScale, ringScale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 1.25f, 0.28f, 1.75f)
        }

        for (nc in simulation.necros) {
            if (!nc.active || !nc.isLethal) continue
            val auraScale = nc.auraRadius / 0.296f
            val wardGlow = 0.55f + 0.35f * sin(nc.wardPulse)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, nc.pos.x, 0.09f, nc.pos.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, auraScale, auraScale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 0.28f * wardGlow, 1.35f * wardGlow, 0.92f * wardGlow)
        }

        for (b in simulation.bosses) {
            if (!b.active) continue
            if (b.phase >= 3) {
                val auraR = 4.6f / 0.296f
                val pulseP3 = 0.72f + 0.28f * sin(globalTime * 9f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y + 0.2f, b.pos.z)
                Matrix.rotateM(modelMatrix, 0, globalTime * 95f, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, 72f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, auraR * 0.68f, auraR * 0.68f, 1f)
                drawMesh(a.haloRingMesh, 0f, 0f, 0f, 1.9f * pulseP3, 0.22f * pulseP3, 1.45f * pulseP3)
            }
            if (!b.slamPriming) continue
            val slamScale = b.slamRadius / 0.296f
            val p = (1f - (b.slamTimer / 1.05f)).coerceIn(0f, 1f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.slamX, 0.10f, b.slamZ)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, slamScale, slamScale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 2.0f, 0.18f, 0.22f)

            val innerScale = slamScale * (0.2f + 0.8f * p)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.slamX, 0.11f, b.slamZ)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, innerScale, innerScale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 2.0f, 0.65f, 0.18f)
        }

        // Golem slam warning rings
        for (gl in simulation.golems) {
            if (!gl.active || !gl.slamPriming) continue
            val p = (1f - (gl.slamTimer / 0.85f)).coerceIn(0f, 1f)
            val s = (2.8f + p * 4.2f) / 0.296f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gl.pos.x, 0.09f, gl.pos.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, s, s, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, 1.95f, 0.62f, 0.12f)
        }

        // Elemental Affix glow rings for elite enemies
        for (sk in simulation.skulls1) {
            if (sk.active && sk.affix != ElementalAffix.NONE) drawAffixAura(a, sk.pos.x, sk.pos.y, sk.pos.z, sk.affix, 3.6f, globalTime)
        }
        for (sk in simulation.skulls2) {
            if (sk.active && sk.affix != ElementalAffix.NONE) drawAffixAura(a, sk.pos.x, sk.pos.y, sk.pos.z, sk.affix, 4.2f, globalTime)
        }
        for (kn in simulation.knights) {
            if (kn.active && kn.affix != ElementalAffix.NONE) drawAffixAura(a, kn.pos.x, 0.12f, kn.pos.z, kn.affix, 6.2f, globalTime)
        }
        for (lp in simulation.leapers) {
            if (lp.active && lp.affix != ElementalAffix.NONE) drawAffixAura(a, lp.pos.x, 0.12f, lp.pos.z, lp.affix, 4.5f, globalTime)
        }
        for (gl in simulation.golems) {
            if (gl.active && gl.affix != ElementalAffix.NONE) drawAffixAura(a, gl.pos.x, 0.14f, gl.pos.z, gl.affix, 7.6f, globalTime)
        }
        for (ar in simulation.archons) {
            if (ar.active && ar.affix != ElementalAffix.NONE) drawAffixAura(a, ar.pos.x, ar.pos.y, ar.pos.z, ar.affix, 5.8f, globalTime)
        }
        for (k in simulation.kamikazes) {
            if (k.active && k.affix != ElementalAffix.NONE) drawAffixAura(a, k.pos.x, k.pos.y, k.pos.z, k.affix, 4.1f, globalTime)
        }
        for (nc in simulation.necros) {
            if (nc.active && nc.affix != ElementalAffix.NONE) drawAffixAura(a, nc.pos.x, 0.12f, nc.pos.z, nc.affix, 5.2f, globalTime)
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawAffixAura(
        a: ProceduralAssets,
        x: Float, y: Float, z: Float,
        affix: ElementalAffix,
        ringScale: Float,
        tSec: Float
    ) {
        val pulse = 0.68f + 0.32f * sin(tSec * 6.5f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, tSec * 70f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, ringScale, ringScale, 1f)
        drawMesh(a.haloRingMesh, 0f, 0f, 0f, affix.r * 1.45f * pulse, affix.g * 1.45f * pulse, affix.b * 1.45f * pulse)
    }

    private fun drawGrenades(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (gr in simulation.grenades) {
            if (!gr.active) continue
            val fuseRatio = (1f - (gr.fuseTimer / gr.maxFuse).coerceIn(0f, 1f))
            val strobe = 0.8f + 0.65f * sin(gr.spin * (5f + fuseRatio * 14f))
            val baseScale = if (gr.isCluster) 0.56f else 0.92f
            val r = if (gr.counterEmpowered) 0.22f else gr.r
            val g = if (gr.counterEmpowered) 0.96f else gr.g
            val b = if (gr.counterEmpowered) 1.0f else gr.b
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gr.pos.x, gr.pos.y, gr.pos.z)
            Matrix.rotateM(modelMatrix, 0, gr.spin * 110f, 1f, 0.7f, 0.3f)
            Matrix.scaleM(modelMatrix, 0, baseScale, baseScale, baseScale)
            drawMesh(a.grenadeMesh, r * 0.35f, g * 0.35f, b * 0.35f, r * 1.6f * strobe, g * 1.6f * strobe, b * 1.6f * strobe)
        }
    }

    private fun drawShockwaves(a: ProceduralAssets) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (sw in simulation.shockwaves) {
            if (!sw.active) continue
            val scale = sw.radius / 0.296f
            val alpha = sw.alpha.coerceIn(0.05f, 1f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sw.x, sw.y, sw.z)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, scale, scale, 1f)
            drawMesh(a.haloRingMesh, 0f, 0f, 0f, sw.r * 1.85f * alpha, sw.g * 1.85f * alpha, sw.b * 1.85f * alpha)
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawLaserBeams(a: ProceduralAssets) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        val tSec = simulation.elapsedSeconds.toFloat()
        for (lb in simulation.laserBeams) {
            if (!lb.active) continue
            val dx = lb.endX - lb.startX
            val dy = lb.endY - lb.startY
            val dz = lb.endZ - lb.startZ
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
            val mx = (lb.startX + lb.endX) * 0.5f
            val my = (lb.startY + lb.endY) * 0.5f
            val mz = (lb.startZ + lb.endZ) * 0.5f
            val yawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
            val horiz = hypot(dx.toDouble(), dz.toDouble())
            val pitchDeg = -Math.toDegrees(atan2(dy.toDouble(), horiz)).toFloat()

            val thick: Float
            val glow: Float
            if (lb.firing) {
                thick = 0.28f + 0.08f * sin(tSec * 45f)
                glow = 2.6f
            } else {
                val warnP = (1f - (lb.warnTimer / lb.warnDuration).coerceIn(0f, 1f))
                thick = 0.045f + warnP * 0.045f
                glow = 0.75f + warnP * 1.15f
            }

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, mx, my, mz)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, thick, thick, len)
            drawMesh(a.sparkMesh, 0f, 0f, 0f, lb.r * glow, lb.g * glow, lb.b * glow)

            if (lb.firing) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, mx, my, mz)
                Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, thick * 0.42f, thick * 0.42f, len)
                drawMesh(a.sparkMesh, 0f, 0f, 0f, 2.4f, 2.4f, 2.4f)
            }
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawEnemyBolts(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (eb in simulation.enemyBolts) {
            if (!eb.active) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, eb.pos.x, eb.pos.y, eb.pos.z)
            Matrix.rotateM(modelMatrix, 0, eb.life * 260f, 0f, 1f, 0f)
            val s = if (eb.isBossSpiral) 0.80f else 0.65f
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            when {
                eb.isFrost -> drawMesh(a.octahedronMesh, 0.08f, 0.25f, 0.35f, 0.24f, 1.48f, 2.05f)
                eb.isBossSpiral -> drawMesh(a.octahedronMesh, 0.35f, 0.06f, 0.14f, 2.05f, 0.32f, 1.15f)
                else -> drawMesh(a.octahedronMesh, 0.05f, 0.2f, 0.1f, 0.22f, 1.75f, 0.95f)
            }
        }
    }

    private fun drawPowerUps(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (pu in simulation.powerUps) {
            if (!pu.active) continue
            val (r, g, b) = powerUpColor(pu.type)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pu.pos.x, pu.pos.y + sin(pu.spin) * 0.22f, pu.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(pu.spin.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.25f, 1.25f, 1.25f)
            drawMesh(a.octahedronMesh, r * 0.3f, g * 0.3f, b * 0.3f, r * 1.65f, g * 1.65f, b * 1.65f)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.9f, 1.9f, 1.9f)
            drawMesh(a.haloRingMesh, 0.1f, 0.1f, 0.1f, r * 1.4f, g * 1.4f, b * 1.4f)
        }
    }

    private fun drawGems(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (g in simulation.gems) {
            if (!g.active) continue
            val magBoost = if (g.isMagnetizing) 1.0f else 0.0f
            val sc = 1.0f + magBoost * 0.26f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, g.pos.x, g.pos.y + sin(g.spin) * 0.10f, g.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees((g.spin * (1f + magBoost * 1.4f)).toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sc, sc, sc)
            drawMesh(
                a.octahedronMesh,
                0.2f, 0.02f, 0.02f,
                1.35f + magBoost * 0.65f,
                0.12f + magBoost * 0.36f,
                0.14f + magBoost * 0.22f
            )
        }
    }

    private fun drawDaggers(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (d in simulation.daggers) {
            if (!d.active) continue
            com.example.game.engine.resolveWeaponSlotRgb(
                d.styleSlot,
                simulation.weaponStyles[d.styleSlot],
                simulation.activeSkin,
                slotRgb
            )
            val dr = slotRgb[0]
            val dg = slotRgb[1]
            val db = slotRgb[2]
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, d.pos.x, d.pos.y, d.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(d.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(d.pitch.toDouble()).toFloat(), 1f, 0f, 0f)
            when {
                d.isHoming -> {
                    Matrix.scaleM(modelMatrix, 0, 1.35f, 1.35f, 1.35f)
                    drawMesh(a.daggerMesh, dr * 0.25f, dg * 0.25f, db * 0.25f, dr * 1.55f, dg * 1.55f, db * 1.55f)
                }
                d.weaponKind == WeaponMode.VOID_LANCE -> {
                    Matrix.scaleM(modelMatrix, 0, 1.2f, 1.2f, 1.45f)
                    drawMesh(a.lanceMesh, dr * 0.25f, dg * 0.25f, db * 0.25f, dr * 1.65f, dg * 1.65f, db * 1.65f)
                }
                d.weaponKind == WeaponMode.REAPER_SCYTHE -> {
                    Matrix.scaleM(modelMatrix, 0, 1.4f, 1.1f, 1.4f)
                    drawMesh(a.scytheMesh, dr * 0.25f, dg * 0.25f, db * 0.25f, dr * 1.72f, dg * 1.72f, db * 1.72f)
                }
                else -> {
                    drawMesh(a.daggerMesh, 0.1f, 0.05f, 0.02f, dr * 1.42f, dg * 1.42f, db * 1.42f)
                }
            }
        }
    }

    private fun drawSparks(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        GLES30.glUniform1f(uAlpha, 1.0f)

        // Pass 1: Opaque weapon trails, ember bursts (fxKind == 0) & ballistic blood droplets (fxKind == 3)
        for (s in simulation.sparks) {
            if (!s.active) continue
            if (s.fxKind == 3) {
                val ratio = (s.life / s.maxLife).coerceIn(0f, 1f)
                val yawDeg = Math.toDegrees(kotlin.math.atan2(-s.dirX, -s.dirZ).toDouble()).toFloat()
                val pitchDeg = Math.toDegrees(
                    kotlin.math.atan2(
                        s.dirY.toDouble(),
                        kotlin.math.hypot(s.dirX.toDouble(), s.dirZ.toDouble())
                    )
                ).toFloat()
                val thick = s.scale * (0.45f + ratio * 0.45f)
                val stretch = s.scale * (1.85f + ratio * 1.15f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, thick, thick, stretch)
                drawMesh(
                    a.sparkMesh,
                    0.85f, 0.04f, 0.06f,
                    s.r * 0.58f * ratio, s.g * 0.14f * ratio, s.b * 0.14f * ratio
                )
                continue
            }
            if (s.fxKind != 0) continue
            val ratio = (s.life / s.maxLife).coerceIn(0f, 1f)
            val hot = ((ratio - 0.65f) / 0.35f).coerceIn(0f, 1f) * 0.42f
            val er = (s.r + (1f - s.r) * hot)
            val eg = (s.g + (1f - s.g) * hot)
            val eb = (s.b + (1f - s.b) * hot)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
            when (s.style) {
                com.example.game.engine.TrailStyle.RIBBON -> {
                    val yawDeg = Math.toDegrees(kotlin.math.atan2(-s.dirX, -s.dirZ).toDouble()).toFloat()
                    val pitchDeg = Math.toDegrees(
                        kotlin.math.atan2(
                            s.dirY.toDouble(),
                            kotlin.math.hypot(s.dirX.toDouble(), s.dirZ.toDouble())
                        )
                    ).toFloat()
                    val thick = s.scale * (0.42f + ratio * 0.58f)
                    val length = s.scale * (4.3f + (1f - ratio) * 2.4f)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                    Matrix.scaleM(modelMatrix, 0, thick, thick, length)
                    drawMesh(a.sparkMesh, 0f, 0f, 0f, er * ratio * 1.85f, eg * ratio * 1.85f, eb * ratio * 1.85f)
                }
                com.example.game.engine.TrailStyle.VORTEX -> {
                    val yawDeg = Math.toDegrees(kotlin.math.atan2(-s.dirX, -s.dirZ).toDouble()).toFloat()
                    val pitchDeg = Math.toDegrees(
                        kotlin.math.atan2(
                            s.dirY.toDouble(),
                            kotlin.math.hypot(s.dirX.toDouble(), s.dirZ.toDouble())
                        )
                    ).toFloat()
                    val ringScale = s.scale * (1.2f + (1f - ratio) * 2.8f)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                    Matrix.rotateM(modelMatrix, 0, s.spinPhase, 0f, 0f, 1f)
                    Matrix.scaleM(modelMatrix, 0, ringScale, ringScale, 1f)
                    drawMesh(a.haloRingMesh, 0f, 0f, 0f, er * ratio * 1.65f, eg * ratio * 1.65f, eb * ratio * 1.65f)
                }
                com.example.game.engine.TrailStyle.SMOKE -> {
                    val puffScale = s.scale * (0.85f + (1f - ratio) * 1.55f)
                    Matrix.rotateM(modelMatrix, 0, s.spinPhase, 0.4f, 1f, 0.25f)
                    Matrix.scaleM(modelMatrix, 0, puffScale, puffScale, puffScale)
                    val dim = 0.26f + ratio * 0.48f
                    drawMesh(
                        a.sparkMesh,
                        0.18f, 0.16f, 0.18f,
                        s.r * ratio * dim, s.g * ratio * dim, s.b * ratio * dim
                    )
                }
                else -> {
                    val sc = s.scale * (0.4f + ratio * 0.85f)
                    Matrix.scaleM(modelMatrix, 0, sc, sc, sc)
                    drawMesh(a.sparkMesh, 0f, 0f, 0f, er * ratio * 1.7f, eg * ratio * 1.7f, eb * ratio * 1.7f)
                }
            }
        }

        // Pass 2: Alpha-blended floor blood splatters (fxKind == 4) & volumetric smoke plumes (fxKind == 5)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        for (s in simulation.sparks) {
            if (!s.active) continue
            if (s.fxKind == 4) {
                val ratio = (s.life / s.maxLife).coerceIn(0f, 1f)
                val alpha = (ratio / 0.35f).coerceIn(0f, 1f) * 0.84f
                GLES30.glUniform1f(uAlpha, alpha)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                Matrix.rotateM(modelMatrix, 0, s.spinPhase, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, s.scale * 1.45f, 0.020f, s.scale * 1.15f)
                drawMesh(
                    a.sparkMesh,
                    s.r * 0.55f, s.g * 0.45f, s.b * 0.45f,
                    s.r * 0.16f, s.g * 0.04f, s.b * 0.05f
                )
            } else if (s.fxKind == 5) {
                val ratio = (s.life / s.maxLife).coerceIn(0f, 1f)
                val fadeIn = ((1f - ratio) * 6.0f).coerceIn(0f, 1f)
                val alpha = fadeIn * ratio * 0.66f
                GLES30.glUniform1f(uAlpha, alpha)
                val puffScale = s.scale * (0.72f + (1f - ratio) * 2.35f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                Matrix.rotateM(modelMatrix, 0, s.spinPhase, 0.45f, 1f, 0.30f)
                Matrix.scaleM(modelMatrix, 0, puffScale, puffScale * 0.92f, puffScale)
                val ember = ratio * ratio * 0.78f
                drawMesh(
                    a.sparkMesh,
                    0.24f, 0.22f, 0.24f,
                    s.r * ember + 0.03f, s.g * ember + 0.025f, s.b * ember + 0.03f
                )
            }
        }

        // Pass 3: Additive shockwave rings (fxKind == 1), directional streaks (fxKind == 2), & 3D crit X-slashes (fxKind == 6)
        GLES30.glUniform1f(uAlpha, 1.0f)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        for (s in simulation.sparks) {
            if (!s.active) continue
            if (s.fxKind != 1 && s.fxKind != 2 && s.fxKind != 6) continue
            val ratio = (s.life / s.maxLife).coerceIn(0f, 1f)
            val hot = ((ratio - 0.55f) / 0.45f).coerceIn(0f, 1f) * 0.55f
            val er = (s.r + (1f - s.r) * hot)
            val eg = (s.g + (1f - s.g) * hot)
            val eb = (s.b + (1f - s.b) * hot)
            if (s.fxKind == 1) {
                val ringScale = (s.scale / 0.296f) * (0.45f + (1f - ratio) * 2.4f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, ringScale, ringScale, 1f)
                drawMesh(a.haloRingMesh, 0f, 0f, 0f, er * ratio * 1.9f, eg * ratio * 1.9f, eb * ratio * 1.9f)

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                Matrix.rotateM(modelMatrix, 0, s.spinPhase, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, 36f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, ringScale * 0.85f, ringScale * 0.85f, 1f)
                drawMesh(a.haloRingMesh, 0f, 0f, 0f, er * ratio * 1.45f, eg * ratio * 1.45f, eb * ratio * 1.45f)
            } else if (s.fxKind == 2) {
                val yawDeg = Math.toDegrees(kotlin.math.atan2(-s.dirX, -s.dirZ).toDouble()).toFloat()
                val pitchDeg = Math.toDegrees(
                    kotlin.math.atan2(
                        s.dirY.toDouble(),
                        kotlin.math.hypot(s.dirX.toDouble(), s.dirZ.toDouble())
                    )
                ).toFloat()
                val thick = s.scale * (0.36f + ratio * 0.56f)
                val length = s.scale * (5.2f + ratio * 4.5f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, thick, thick, length)
                drawMesh(a.sparkMesh, 0f, 0f, 0f, er * ratio * 2.0f, eg * ratio * 2.0f, eb * ratio * 2.0f)
            } else if (s.fxKind == 6) {
                val yawDeg = Math.toDegrees(kotlin.math.atan2(-s.dirX, -s.dirZ).toDouble()).toFloat()
                val slashLen = s.scale * (1.2f + (1f - ratio) * 4.2f)
                val thick = s.scale * (0.045f + ratio * 0.085f)
                val glow = ratio * 2.35f
                for (b in 0..1) {
                    val tilt = if (b == 0) 42f else -42f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, s.pos.x, s.pos.y, s.pos.z)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, tilt + s.spinPhase * 0.12f, 0f, 0f, 1f)
                    Matrix.scaleM(modelMatrix, 0, slashLen, thick, thick * 1.4f)
                    drawMesh(a.sparkMesh, 0f, 0f, 0f, er * glow, eg * glow, eb * glow)
                }
            }
        }
        GLES30.glUniform1f(uAlpha, 1.0f)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawAbyssEmbers(a: ProceduralAssets) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (e in simulation.abyssEmbers) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, e.x, e.y, e.z)
            Matrix.scaleM(modelMatrix, 0, e.scale, e.scale * 1.8f, e.scale)
            drawMesh(a.sparkMesh, 0f, 0f, 0f, e.r * 1.3f, e.g * 1.3f, e.b * 1.3f)
        }
    }

    private fun drawDiegeticHand(a: ProceduralAssets, worldTime: Float) {
        // Clear depth so the 3D right hand/weapon never clips inside nearby skulls/walls
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        val aspect = activeFboW.toFloat() / activeFboH.toFloat()
        Matrix.perspectiveM(handProj, 0, 62f, aspect, 0.05f, 10f)
        Matrix.setIdentityM(viewMatrix, 0)
        Matrix.multiplyMM(vpMatrix, 0, handProj, 0, viewMatrix, 0)

        val bobT = simulation.elapsedSeconds.toFloat()
        val speedFactor = (hypot(simulation.playerVel.x, simulation.playerVel.z) / 10f).coerceIn(0f, 1.4f)
        val bobX = sin(bobT * (3.1f + speedFactor * 4.5f)) * (0.012f + speedFactor * 0.012f)
        val bobY = cos(bobT * (6.2f + speedFactor * 9.0f)) * (0.010f + speedFactor * 0.010f)
        val kick = simulation.recoilKick * 0.14f
        val crit = simulation.critPulse
        val slashSign = simulation.critSlashDir
        val (tr0, tg0, tb0, _) = tierColor(simulation.powerTier)
        val tr = (tr0 + crit * (1.0f - tr0)).coerceIn(0f, 1f)
        val tg = (tg0 + crit * (0.76f - tg0)).coerceIn(0f, 1f)
        val tb = (tb0 + crit * (0.24f - tb0)).coerceIn(0f, 1f)
        val evolved = simulation.isWeaponEvolved(simulation.activeWeapon)
        val glow = (0.78f + simulation.handGlowPulse * 0.90f + crit * 1.15f) * (if (evolved) 1.24f else 1.0f)
        val baseTintR = (0.44f + tr * 0.36f).coerceIn(0f, 1f)
        val baseTintG = (0.40f + tg * 0.36f).coerceIn(0f, 1f)
        val baseTintB = (0.46f + tb * 0.36f).coerceIn(0f, 1f)

        GLES30.glUniform1f(uSpecStrength, if (evolved) 1.05f else 0.84f)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        Matrix.setIdentityM(modelMatrix, 0)

        when (simulation.activeWeapon) {
            WeaponMode.GRENADE_LAUNCHER -> {
                Matrix.translateM(
                    modelMatrix, 0,
                    0.40f + bobX + swayX,
                    -0.29f + bobY + swayY - kick * 0.30f,
                    -0.74f + kick * 1.25f
                )
                Matrix.rotateM(modelMatrix, 0, -10f + kick * 92f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, -10f + swayX * 140f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 1.12f, 1.12f, 1.12f)
                drawMesh(a.grenadeLauncherMesh, baseTintR, baseTintG, baseTintB, tr * glow * 0.78f, tg * glow * 0.78f, tb * glow * 0.78f)
            }
            WeaponMode.VOID_LANCE -> {
                Matrix.translateM(
                    modelMatrix, 0,
                    0.40f + bobX + swayX,
                    -0.30f + bobY + swayY - kick * 0.14f,
                    -0.70f + kick * 0.90f - crit * 0.22f
                )
                Matrix.rotateM(modelMatrix, 0, -6f + kick * 28f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, -10f + swayX * 130f, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, sin(worldTime * 2.2f) * 3f, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, 1.05f, 1.05f, 1.05f)
                drawMesh(a.fpVoidLanceMesh, baseTintR, baseTintG, baseTintB, tr * glow * 0.88f, tg * glow * 0.88f, tb * glow * 0.88f)
            }
            WeaponMode.REAPER_SCYTHE -> {
                Matrix.translateM(
                    modelMatrix, 0,
                    0.46f + bobX + swayX - (kick + crit * 0.6f) * 0.20f,
                    -0.32f + bobY + swayY + kick * 0.08f,
                    -0.72f + kick * 0.35f - crit * 0.16f
                )
                Matrix.rotateM(modelMatrix, 0, -12f + kick * 45f - crit * 30f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, -14f + (kick * 140f + crit * 52f) * slashSign, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, (kick * 65f + crit * 45f) * slashSign, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, 1.05f, 1.05f, 1.05f)
                drawMesh(a.fpReaperScytheMesh, baseTintR, baseTintG, baseTintB, tr * glow * 0.86f, tg * glow * 0.86f, tb * glow * 0.86f)
            }
            WeaponMode.DAGGERS -> {
                Matrix.translateM(
                    modelMatrix, 0,
                    0.42f + bobX + swayX - crit * 0.075f * slashSign,
                    -0.34f + bobY + swayY - kick * 0.35f + crit * 0.045f,
                    -0.78f + kick - crit * 0.11f
                )
                Matrix.rotateM(modelMatrix, 0, -14f + kick * 65f - crit * 22f, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, -12f + swayX * 120f + crit * 26f * slashSign, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, crit * 34f * slashSign, 0f, 0f, 1f)
                drawMesh(a.handMesh, baseTintR * 1.08f, baseTintG * 1.04f, baseTintB * 1.08f, tr * glow * 0.78f, tg * glow * 0.78f, tb * glow * 0.78f)
            }
        }

        // Spinning diegetic halo ring showing Tier power & Homing presence (plus second Astral ring when Evolved!)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        Matrix.translateM(modelMatrix, 0, 0f, 0.02f, -0.22f)
        Matrix.rotateM(modelMatrix, 0, bobT * (78f + simulation.powerTier * 48f) + crit * 120f * slashSign, 0f, 0f, 1f)
        val ringScale = 0.64f + (simulation.powerTier - 1) * 0.22f + (if (simulation.homingCharges > 0) 0.12f else 0f) + crit * 0.28f + (if (evolved) 0.18f else 0f)
        Matrix.scaleM(modelMatrix, 0, ringScale, ringScale, 1f)
        drawMesh(a.haloRingMesh, 0.2f, 0.1f, 0.1f, tr * glow * 1.45f, tg * glow * 1.45f, tb * glow * 1.45f)

        if (evolved) {
            Matrix.rotateM(modelMatrix, 0, -bobT * 195f, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, 22f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.32f, 1.32f, 1f)
            drawMesh(
                a.haloRingMesh,
                0.2f, 0.2f, 0.2f,
                (tr * 0.6f + 0.4f) * glow * 1.6f,
                (tg * 0.6f + 0.35f) * glow * 1.6f,
                (tb * 0.6f + 0.45f) * glow * 1.6f
            )
        }

        // Crisp multi-axis muzzle flash burst when firing Shotgun / Spray / Homing / Grenade
        val mf = simulation.muzzleFlashPulse
        if (mf > 0.04f) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.36f + bobX + swayX * 0.7f, -0.26f + bobY + swayY * 0.7f, -1.04f + kick * 0.5f)
            Matrix.rotateM(modelMatrix, 0, bobT * 290f, 0f, 0f, 1f)
            val fScale = 0.38f + mf * 0.85f
            Matrix.scaleM(modelMatrix, 0, fScale, fScale, 1f)
            drawMesh(a.muzzleFlashMesh, 0.2f, 0.1f, 0.05f, tr * mf * 1.95f, tg * mf * 1.95f, tb * mf * 1.95f)
        }
        GLES30.glUniform1f(uSpecStrength, 0.42f)
    }

    private fun drawMesh(
        mesh: GlMesh,
        br: Float, bg: Float, bb: Float,
        er: Float, eg: Float, eb: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uBaseColor, br, bg, bb)
        GLES30.glUniform3f(uEmissive, er, eg, eb)
        mesh.draw()
    }

    private fun tierColor(tier: Int): Quad {
        val activeSlot = when (simulation.activeWeapon) {
            WeaponMode.VOID_LANCE -> com.example.game.engine.WeaponStyleSlot.VOID_LANCE
            WeaponMode.REAPER_SCYTHE -> com.example.game.engine.WeaponStyleSlot.REAPER_SCYTHE
            WeaponMode.GRENADE_LAUNCHER -> com.example.game.engine.WeaponStyleSlot.GRENADE_LAUNCHER
            WeaponMode.DAGGERS -> com.example.game.engine.WeaponStyleSlot.forDaggerTier(tier)
        }
        val intensity = when (tier) {
            1 -> 1.0f
            2 -> 1.25f
            3 -> 1.48f
            else -> 1.85f
        }
        com.example.game.engine.resolveWeaponSlotRgb(
            activeSlot,
            simulation.weaponStyles[activeSlot],
            simulation.activeSkin,
            slotRgb
        )
        return Quad(slotRgb[0], slotRgb[1], slotRgb[2], intensity)
    }

    private data class Quad(val r: Float, val g: Float, val b: Float, val i: Float)

    private fun ensureSceneFbo() {
        val wantNative = simulation.nativeResolution
        val targetW = if (wantNative) surfaceWidth.coerceAtLeast(1) else RETRO_W
        val targetH = if (wantNative) surfaceHeight.coerceAtLeast(1) else RETRO_H
        if (fboId != 0 && targetW == activeFboW && targetH == activeFboH && wantNative == activeFboNative) {
            return
        }
        if (fboId != 0) {
            try { GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0) } catch (_: Throwable) {}
            fboId = 0
        }
        if (fboColorTex != 0) {
            try { GLES30.glDeleteTextures(1, intArrayOf(fboColorTex), 0) } catch (_: Throwable) {}
            fboColorTex = 0
        }
        if (fboDepthRbo != 0) {
            try { GLES30.glDeleteRenderbuffers(1, intArrayOf(fboDepthRbo), 0) } catch (_: Throwable) {}
            fboDepthRbo = 0
        }

        val fbos = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        fboId = fbos[0]

        val filter = if (wantNative) GLES30.GL_LINEAR else GLES30.GL_NEAREST
        val texs = IntArray(1)
        GLES30.glGenTextures(1, texs, 0)
        fboColorTex = texs[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboColorTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, targetW, targetH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, filter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, filter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val rbos = IntArray(1)
        GLES30.glGenRenderbuffers(1, rbos, 0)
        fboDepthRbo = rbos[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, fboDepthRbo)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, targetW, targetH)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboColorTex, 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, fboDepthRbo)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        activeFboW = targetW
        activeFboH = targetH
        activeFboNative = wantNative
    }

    private fun createBlitQuad() {
        val quad = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
             1f,  1f, 1f, 1f,
            -1f, -1f, 0f, 0f,
             1f,  1f, 1f, 1f,
            -1f,  1f, 0f, 1f
        )
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        blitVao = vaos[0]
        blitVbo = vbos[0]
        val buf = java.nio.ByteBuffer.allocateDirect(quad.size * 4)
            .order(java.nio.ByteOrder.nativeOrder())
            .asFloatBuffer().put(quad)
        buf.position(0)
        GLES30.glBindVertexArray(blitVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, blitVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        try {
            assets?.release()
        } catch (_: Throwable) {}
        assets = null
        if (fboId != 0) {
            try { GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0) } catch (_: Throwable) {}
            fboId = 0
        }
        if (fboColorTex != 0) {
            try { GLES30.glDeleteTextures(1, intArrayOf(fboColorTex), 0) } catch (_: Throwable) {}
            fboColorTex = 0
        }
        if (fboDepthRbo != 0) {
            try { GLES30.glDeleteRenderbuffers(1, intArrayOf(fboDepthRbo), 0) } catch (_: Throwable) {}
            fboDepthRbo = 0
        }
        if (worldProgram != 0) {
            try { GLES30.glDeleteProgram(worldProgram) } catch (_: Throwable) {}
            worldProgram = 0
        }
        if (blitProgram != 0) {
            try { GLES30.glDeleteProgram(blitProgram) } catch (_: Throwable) {}
            blitProgram = 0
        }
        if (blitVbo != 0) {
            try { GLES30.glDeleteBuffers(1, intArrayOf(blitVbo), 0) } catch (_: Throwable) {}
            blitVbo = 0
        }
        if (blitVao != 0) {
            try { GLES30.glDeleteVertexArrays(1, intArrayOf(blitVao), 0) } catch (_: Throwable) {}
            blitVao = 0
        }
    }

    private fun createProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }
}

private const val WORLD_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

private const val WORLD_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;

uniform vec3 uBaseColor;
uniform vec3 uEmissive;
uniform vec3 uCamPos;
uniform float uFogDensity;
uniform vec3 uFogColor;
uniform vec3 uRimColor;
uniform float uSpecStrength;
uniform float uWorldTime;
uniform float uAlpha;
uniform sampler2D uTex;
uniform int uLightCount;
uniform vec4 uLightPosRange[28];
uniform vec4 uLightColorInt[28];

out vec4 fragColor;

vec3 acesTone(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec3 texel = texture(uTex, vUv).rgb * uBaseColor;
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);

    // Subtle cosmic moonlight hemisphere + directional key so obsidian silhouettes stay readable
    vec3 moonDir = normalize(vec3(-0.38, 0.84, -0.39));
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(vec3(0.055, 0.032, 0.068), vec3(0.115, 0.135, 0.215), hemi);
    float moonNdl = max(dot(N, moonDir), 0.0);
    vec3 lighting = ambient + vec3(0.18, 0.22, 0.36) * moonNdl;
    vec3 specAccum = vec3(0.0);

    // Subtle wet-stone glint from moonlight
    vec3 moonH = normalize(moonDir + V);
    specAccum += vec3(0.16, 0.20, 0.34) * pow(max(dot(N, moonH), 0.0), 22.0) * 0.55;

    for (int i = 0; i < 28; i++) {
        if (i >= uLightCount) break;
        vec3 toLight = uLightPosRange[i].xyz - vWorldPos;
        float dist = length(toLight);
        float range = uLightPosRange[i].w;
        if (dist < range) {
            float atten = 1.0 - (dist / range);
            atten = atten * atten;
            vec3 L = toLight / max(dist, 0.001);
            float ndl = max(dot(N, L), 0.08);
            vec3 lCol = uLightColorInt[i].rgb * (uLightColorInt[i].a * atten);
            lighting += lCol * ndl;
            if (uSpecStrength > 0.01) {
                vec3 H = normalize(L + V);
                float sp = pow(max(dot(N, H), 0.0), 26.0);
                specAccum += lCol * (sp * 0.55);
            }
        }
    }

    // Eldritch Fresnel rim lighting sculpting every horror silhouette against the abyss
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.1);
    vec3 rim = uRimColor * fresnel * 0.62;

    // Subtle abyssal contact darkening at the very edge of the floating stone rim
    float radial = length(vWorldPos.xz);
    float edgeAo = 1.0 - smoothstep(21.2, 24.5, radial) * 0.22;

    vec3 color = texel * lighting * edgeAo + specAccum * uSpecStrength + uEmissive + rim;

    // Animated layered Lovecraftian abyss fog + low drifting mist around rim
    float camDist = length(vWorldPos - uCamPos);
    float fogFactor = exp(-pow(camDist * uFogDensity, 1.85));
    float mistWave = 0.5 + 0.5 * sin(vWorldPos.x * 0.14 + uWorldTime * 0.45) * cos(vWorldPos.z * 0.13 - uWorldTime * 0.38);
    float lowMist = (1.0 - smoothstep(-2.0, 4.2, vWorldPos.y)) * smoothstep(14.0, 29.0, radial) * (0.28 + 0.22 * mistWave);
    vec3 mistTint = uFogColor * 2.2 + vec3(0.028, 0.024, 0.056);
    color = mix(color, mistTint, clamp(lowMist, 0.0, 0.62));
    color = mix(uFogColor, color, clamp(fogFactor, 0.0, 1.0));

    // Filmic ACES tone mapping with rich cosmic contrast
    color = acesTone(color * 1.18);
    fragColor = vec4(color, uAlpha);
}
"""

private const val BLIT_VERT = """#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

private const val BLIT_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uBlitTex;
uniform vec3 uFlashColor;
uniform float uFlashAmount;
uniform float uCrtEnabled;
uniform float uTime;
uniform float uAberration;
uniform vec2 uResolution;
out vec4 fragColor;
void main() {
    vec2 centered = vUv - 0.5;
    float edgeDist = length(centered);
    float chromaOffset = (uCrtEnabled * 0.0020 * edgeDist) + uAberration * 0.0082 * (0.4 + edgeDist);
    vec3 col;
    if (chromaOffset > 0.00015) {
        vec2 dir = centered / max(edgeDist, 0.001) * chromaOffset;
        col.r = texture(uBlitTex, clamp(vUv + dir, 0.0, 1.0)).r;
        col.g = texture(uBlitTex, vUv).g;
        col.b = texture(uBlitTex, clamp(vUv - dir, 0.0, 1.0)).b;
    } else {
        col = texture(uBlitTex, vUv).rgb;
    }

    // Lightweight 4-tap emissive bloom halo so eldritch runes, eyes & spells glow richly
    vec2 texel = 2.6 / max(uResolution, vec2(1.0));
    vec3 glow =
        texture(uBlitTex, clamp(vUv + vec2( texel.x,  texel.y), 0.0, 1.0)).rgb +
        texture(uBlitTex, clamp(vUv + vec2(-texel.x,  texel.y), 0.0, 1.0)).rgb +
        texture(uBlitTex, clamp(vUv + vec2( texel.x, -texel.y), 0.0, 1.0)).rgb +
        texture(uBlitTex, clamp(vUv + vec2(-texel.x, -texel.y), 0.0, 1.0)).rgb;
    glow *= 0.25;
    float luma = dot(glow, vec3(0.299, 0.587, 0.114));
    vec3 bloom = max(glow - vec3(0.46), vec3(0.0)) * smoothstep(0.42, 0.95, luma);
    col += bloom * 0.44;

    if (uCrtEnabled > 0.5) {
        float scanLines = min(uResolution.y, 440.0);
        float scan = 0.89 + 0.11 * sin(vUv.y * scanLines * 6.2831853);
        col *= scan;
        vec2 ditherGrid = min(uResolution, vec2(960.0, 540.0));
        float dither = fract(sin(dot(floor(vUv * ditherGrid) + floor(uTime * 12.0), vec2(12.9898, 78.233))) * 43758.5453);
        col += (dither - 0.5) * 0.014;
    }

    // Gentle cosmic film grain + atmospheric indigo edge vignette
    float vig = 1.0 - dot(centered, centered) * (0.56 + uCrtEnabled * 0.22);
    col *= clamp(vig, 0.34, 1.0);
    col = mix(col, uFlashColor, clamp(uFlashAmount, 0.0, 0.78));
    fragColor = vec4(col, 1.0);
}
"""
