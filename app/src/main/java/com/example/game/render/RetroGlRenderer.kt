package com.example.game.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.data.GamePhase
import com.example.game.engine.GameSimulation
import com.example.game.engine.PowerUpType
import com.example.game.engine.WeaponMode
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Retro OpenGL ES 3.0 renderer locked to an internal 480x270 nearest-neighbor FBO.
 * Zero ambient/hemisphere light: pure black FogExp2(0.052), emissive materials,
 * and a prioritized dynamic point-light budget of 20 lights.
 */
class RetroGlRenderer(
    private val simulation: GameSimulation
) : GLSurfaceView.Renderer {

    companion object {
        private const val RETRO_W = 480
        private const val RETRO_H = 270
        private const val MAX_LIGHTS = 20
        private const val FOG_DENSITY = 0.052f
    }

    private var surfaceWidth = RETRO_W
    private var surfaceHeight = RETRO_H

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

    // Reusable matrices & light arrays (zero GC)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val handProj = FloatArray(16)
    private val lightPosRange = FloatArray(MAX_LIGHTS * 4)
    private val lightColorInt = FloatArray(MAX_LIGHTS * 4)
    private var lightCount = 0
    private var lastTimeNs = 0L
    private val shakeRng = Random(77)
    private val slotRgb = FloatArray(3)
    private val eventRgb = FloatArray(3)

    private fun initGl(forceRecreate: Boolean = false) {
        if (forceRecreate) {
            release()
        }
        GLES30.glClearColor(0f, 0f, 0f, 1f)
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
        }

        if (assets == null) {
            assets = ProceduralAssets()
        }
        if (fboId == 0) {
            createRetroFbo()
        }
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

        simulation.step(rawDt)

        if (assets == null || worldProgram == 0 || fboId == 0 || blitProgram == 0 || blitVao == 0) {
            initGl(forceRecreate = false)
        }

        val a = assets ?: return

        // 1. Render scene into crisp internal 480x270 FBO
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, RETRO_W, RETRO_H)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        val fov = (simulation.fovDegrees + simulation.critPulse * 3.6f).coerceIn(70f, 118f)
        val aspect = RETRO_W.toFloat() / RETRO_H.toFloat()
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.15f, 80f)

        val camX: Float
        val camY: Float
        val camZ: Float
        val lookX: Float
        val lookY: Float
        val lookZ: Float

        if (simulation.phase == GamePhase.TITLE) {
            val ang = simulation.titleOrbitAngle
            camX = cos(ang) * 17.5f
            camY = 6.2f
            camZ = sin(ang) * 17.5f
            lookX = 0f; lookY = 1.6f; lookZ = 0f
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

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        gatherPrioritizedLights(camX, camY, camZ)

        GLES30.glUseProgram(worldProgram)
        GLES30.glUniform3f(uCamPos, camX, camY, camZ)
        GLES30.glUniform1f(uFogDensity, FOG_DENSITY)
        GLES30.glUniform1i(uLightCount, lightCount)
        GLES30.glUniform4fv(uLightPosRange, MAX_LIGHTS, lightPosRange, 0)
        GLES30.glUniform4fv(uLightColorInt, MAX_LIGHTS, lightColorInt, 0)
        GLES30.glUniform1f(uAlpha, 1.0f)
        GLES30.glUniform1i(uTex, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        drawArena(a)
        drawAbyssEmbers(a)
        drawTelegraphs(a)
        drawEnemies(a)
        drawEnemyBolts(a)
        drawPowerUps(a)
        drawGems(a)
        drawDaggers(a)
        drawSparks(a)

        // Diegetic 3D right hand rendered in view-space (only when not on title death blackout)
        if (simulation.phase != GamePhase.DEAD) {
            drawDiegeticHand(a)
        }

        // 2. Upscale 480x270 FBO crisply to fullscreen with GL_NEAREST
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
        val pulseAberration = maxOf(
            simulation.deathFlash * 0.95f,
            simulation.damageFlash * 0.72f,
            simulation.getNovaFlash() * 0.75f,
            simulation.levelUpFlash * 0.55f,
            simulation.critPulse * 0.42f,
            if (simulation.getTimeRiftRemaining() > 0.01f) 0.35f else 0f
        )
        GLES30.glUniform1f(uCrtEnabled, crtOn)
        GLES30.glUniform1f(uTime, timeSec)
        GLES30.glUniform1f(uAberration, pulseAberration)

        if (simulation.deathFlash > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.92f, 0.08f, 0.08f)
            GLES30.glUniform1f(uFlashAmount, simulation.deathFlash * 0.55f)
        } else if (simulation.damageFlash > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.92f, 0.08f, 0.12f)
            GLES30.glUniform1f(uFlashAmount, simulation.damageFlash * 0.38f)
        } else if (simulation.getNovaFlash() > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 0.72f, 0.18f, 1.0f)
            GLES30.glUniform1f(uFlashAmount, simulation.getNovaFlash() * 0.45f)
        } else if (simulation.levelUpFlash > 0.01f) {
            GLES30.glUniform3f(uFlashColor, 1.0f, 0.78f, 0.25f)
            GLES30.glUniform1f(uFlashAmount, simulation.levelUpFlash * 0.42f)
        } else if (simulation.critPulse > 0.14f) {
            GLES30.glUniform3f(uFlashColor, 1.0f, 0.36f, 0.12f)
            GLES30.glUniform1f(uFlashAmount, simulation.critPulse * 0.08f)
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
    }

    private fun powerUpColor(type: PowerUpType): Triple<Float, Float, Float> = when (type) {
        PowerUpType.OVERDRIVE -> Triple(1.0f, 0.84f, 0.14f)
        PowerUpType.TIME_RIFT -> Triple(0.18f, 0.92f, 1.0f)
        PowerUpType.VOID_NOVA -> Triple(0.86f, 0.22f, 1.0f)
        PowerUpType.WARD_ORB -> Triple(0.18f, 1.0f, 0.56f)
    }

    private fun addLight(x: Float, y: Float, z: Float, range: Float, r: Float, g: Float, b: Float, intensity: Float) {
        if (lightCount >= MAX_LIGHTS) return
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
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        drawMesh(a.arenaTopMesh, 0.85f, 0.80f, 0.82f, 0.02f, 0.01f, 0.015f)
        drawMesh(a.arenaRimMesh, 0.55f, 0.50f, 0.54f, 0.01f, 0.005f, 0.01f)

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
        // Squids: armored carapace + bright rotating crystal weak point
        for (sq in simulation.squids) {
            if (!sq.active) continue
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sq.pos.x, sq.pos.y, sq.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sq.spinAngle.toDouble()).toFloat(), 0f, 1f, 0f)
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

        // Skull I + glowing bone-amber eyes
        for (sk in simulation.skulls1) {
            if (!sk.active) continue
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sk.pos.x, sk.pos.y, sk.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sk.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            val f = sk.hitFlash
            drawMesh(a.skull1Mesh, 0.95f, 0.88f, 0.78f, 0.38f + f, 0.30f + f, 0.22f + f * 0.8f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            drawMesh(a.skullEyesMesh, 0.2f, 0.08f, 0.05f, 1.55f, 0.55f, 0.12f)
        }

        // Skull II (horned crimson-ember skull + blazing red eyes)
        for (sk in simulation.skulls2) {
            if (!sk.active) continue
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sk.pos.x, sk.pos.y, sk.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sk.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.15f, 1.15f, 1.15f)
            val f = sk.hitFlash
            drawMesh(a.skull2Mesh, 1.0f, 0.78f, 0.65f, 0.85f + f, 0.28f + f, 0.08f + f * 0.8f)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            drawMesh(a.skullEyesMesh, 0.2f, 0.04f, 0.04f, 1.85f, 0.16f, 0.10f)
        }

        // Centipedes & Gigapedes (Devil Daggers style armored head, mandibles, eyes & glowing weak-point gems)
        val globalTime = simulation.elapsedSeconds.toFloat()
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

        // Spiders
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (sp in simulation.spiders) {
            if (!sp.active) continue
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sp.pos.x, sp.pos.y, sp.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(sp.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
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

        // Eldritch Acolytes (Cultists)
        for (cu in simulation.cultists) {
            if (!cu.active) continue
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cu.pos.x, cu.pos.y, cu.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(cu.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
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

        // Wybuchowy Kamikadze
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (k in simulation.kamikazes) {
            if (!k.active) continue
            val pulse = if (k.priming) (1.0f + 0.24f * sin(k.bobPhase * 2.2f)) else 1.0f
            val f = k.hitFlash
            val primeGlow = if (k.priming) (0.55f + 0.45f * sin(k.bobPhase * 2.4f)) else 0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, k.pos.x, k.pos.y, k.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(k.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, globalTime * 95f, 0f, 0f, 1f)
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
            val f = kn.hitFlash
            val sf = kn.shieldFlash

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, kn.pos.x, kn.pos.y, kn.pos.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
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

        // Nekro-Kapłan (Floating summoner projecting ward aura)
        for (nc in simulation.necros) {
            if (!nc.active) continue
            val f = nc.hitFlash
            val ward = 0.5f + 0.5f * sin(nc.wardPulse)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, nc.pos.x, nc.pos.y, nc.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(nc.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            drawMesh(
                a.necroMesh,
                0.24f, 0.42f, 0.38f,
                0.14f + f,
                0.88f + ward * 0.35f + f,
                0.62f + ward * 0.35f + f
            )
        }

        // Cykliczne Bossy Areny (Multi-phase towering overlords)
        for (b in simulation.bosses) {
            if (!b.active) continue
            val f = b.hitFlash
            val p2 = b.phase >= 2
            val pulse = 1.0f + sin(b.eyePulse) * (if (p2) 0.10f else 0.05f)
            val enrageFlicker = if (p2) (0.5f + 0.5f * sin(b.eyePulse * 2.1f)) else 0f
            val br = b.archetype.r
            val bg = b.archetype.g
            val bb = b.archetype.b

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y, b.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.38f * pulse, 1.38f * pulse, 1.38f * pulse)
            drawMesh(
                a.bossBodyMesh,
                0.35f + br * 0.38f,
                0.22f + bg * 0.32f,
                0.24f + bb * 0.32f,
                br * (0.65f + enrageFlicker * 0.75f) + f,
                bg * (0.48f + enrageFlicker * 0.45f) + f,
                bb * (0.52f + enrageFlicker * 0.45f) + f
            )

            // Orbiting jagged boss crown spikes
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y + 0.35f, b.pos.z)
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(b.spinAngle.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.25f * pulse, 1.25f, 1.25f * pulse)
            drawMesh(
                a.bossCrownMesh,
                br * 0.2f, bg * 0.2f, bb * 0.2f,
                br * (1.45f + enrageFlicker) + f,
                bg * (1.35f + enrageFlicker * 0.6f) + f,
                bb * (1.35f + enrageFlicker * 0.6f) + f
            )

            // Blazing inner core + spinning energy ring
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, b.pos.x, b.pos.y + 0.2f, b.pos.z)
            Matrix.rotateM(modelMatrix, 0, -globalTime * 140f, 0f, 1f, 0f)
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
            if (!b.active || !b.slamPriming) continue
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
            Matrix.scaleM(modelMatrix, 0, 0.65f, 0.65f, 0.65f)
            drawMesh(a.octahedronMesh, 0.05f, 0.2f, 0.1f, 0.22f, 1.75f, 0.95f)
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

    private fun drawDiegeticHand(a: ProceduralAssets) {
        // Clear depth so the 3D right hand never clips inside nearby skulls/walls
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        val aspect = RETRO_W.toFloat() / RETRO_H.toFloat()
        Matrix.perspectiveM(handProj, 0, 62f, aspect, 0.05f, 10f)
        Matrix.setIdentityM(viewMatrix, 0)
        Matrix.multiplyMM(vpMatrix, 0, handProj, 0, viewMatrix, 0)

        val bobT = simulation.elapsedSeconds.toFloat()
        val bobX = sin(bobT * 3.1f) * 0.015f
        val bobY = cos(bobT * 6.2f) * 0.012f
        val kick = simulation.recoilKick * 0.14f
        val crit = simulation.critPulse
        val slashSign = simulation.critSlashDir
        val (tr0, tg0, tb0, _) = tierColor(simulation.powerTier)
        val tr = (tr0 + crit * (1.0f - tr0)).coerceIn(0f, 1f)
        val tg = (tg0 + crit * (0.76f - tg0)).coerceIn(0f, 1f)
        val tb = (tb0 + crit * (0.24f - tb0)).coerceIn(0f, 1f)
        val glow = 0.72f + simulation.handGlowPulse * 0.85f + crit * 1.10f

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(
            modelMatrix,
            0,
            0.42f + bobX - crit * 0.075f * slashSign,
            -0.34f + bobY - kick * 0.35f + crit * 0.045f,
            -0.78f + kick - crit * 0.11f
        )
        Matrix.rotateM(modelMatrix, 0, -14f + kick * 65f - crit * 22f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, -12f + crit * 26f * slashSign, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, crit * 34f * slashSign, 0f, 0f, 1f)
        drawMesh(a.handMesh, 0.6f, 0.55f, 0.58f, tr * glow * 0.7f, tg * glow * 0.7f, tb * glow * 0.7f)

        // Spinning diegetic halo ring showing Tier power & Homing presence!
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        Matrix.translateM(modelMatrix, 0, 0f, 0.02f, -0.18f)
        Matrix.rotateM(modelMatrix, 0, bobT * (70f + simulation.powerTier * 45f) + crit * 120f * slashSign, 0f, 0f, 1f)
        val ringScale = 0.62f + (simulation.powerTier - 1) * 0.22f + (if (simulation.homingCharges > 0) 0.12f else 0f) + crit * 0.28f
        Matrix.scaleM(modelMatrix, 0, ringScale, ringScale, 1f)
        drawMesh(a.haloRingMesh, 0.2f, 0.1f, 0.1f, tr * glow * 1.4f, tg * glow * 1.4f, tb * glow * 1.4f)

        // Crisp retro muzzle flash burst when firing Shotgun / Spray / Homing
        val mf = simulation.muzzleFlashPulse
        if (mf > 0.04f) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.36f + bobX, -0.26f + bobY, -1.04f + kick * 0.5f)
            Matrix.rotateM(modelMatrix, 0, bobT * 290f, 0f, 0f, 1f)
            val fScale = 0.35f + mf * 0.82f
            Matrix.scaleM(modelMatrix, 0, fScale, fScale, 1f)
            drawMesh(a.muzzleFlashMesh, 0.2f, 0.1f, 0.05f, tr * mf * 1.85f, tg * mf * 1.85f, tb * mf * 1.85f)
        }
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

    private fun createRetroFbo() {
        val fbos = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        fboId = fbos[0]

        val texs = IntArray(1)
        GLES30.glGenTextures(1, texs, 0)
        fboColorTex = texs[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboColorTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, RETRO_W, RETRO_H, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        // Strict nearest-neighbor retro pixel upscaling!
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val rbos = IntArray(1)
        GLES30.glGenRenderbuffers(1, rbos, 0)
        fboDepthRbo = rbos[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, fboDepthRbo)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, RETRO_W, RETRO_H)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboColorTex, 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, fboDepthRbo)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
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
precision mediump float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;

uniform vec3 uBaseColor;
uniform vec3 uEmissive;
uniform vec3 uCamPos;
uniform float uFogDensity;
uniform float uAlpha;
uniform sampler2D uTex;
uniform int uLightCount;
uniform vec4 uLightPosRange[20];
uniform vec4 uLightColorInt[20];

out vec4 fragColor;

void main() {
    vec3 texel = texture(uTex, vUv).rgb * uBaseColor;
    vec3 N = normalize(vNormal);
    vec3 lighting = vec3(0.0);

    for (int i = 0; i < 20; i++) {
        if (i >= uLightCount) break;
        vec3 toLight = uLightPosRange[i].xyz - vWorldPos;
        float dist = length(toLight);
        float range = uLightPosRange[i].w;
        if (dist < range) {
            float atten = 1.0 - (dist / range);
            atten = atten * atten;
            vec3 L = toLight / max(dist, 0.001);
            float ndl = max(dot(N, L), 0.14);
            lighting += uLightColorInt[i].rgb * (uLightColorInt[i].a * atten * ndl);
        }
    }

    vec3 color = texel * lighting + uEmissive;
    float camDist = length(vWorldPos - uCamPos);
    float fogFactor = exp(-pow(camDist * uFogDensity, 2.0));
    color = mix(vec3(0.0), color, clamp(fogFactor, 0.0, 1.0));
    // Subtle retro tonal compression
    color = color / (color + vec3(0.65)) * 1.45;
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
precision mediump float;
in vec2 vUv;
uniform sampler2D uBlitTex;
uniform vec3 uFlashColor;
uniform float uFlashAmount;
uniform float uCrtEnabled;
uniform float uTime;
uniform float uAberration;
out vec4 fragColor;
void main() {
    vec2 centered = vUv - 0.5;
    float edgeDist = length(centered);
    float chromaOffset = (uCrtEnabled * 0.0022 * edgeDist) + uAberration * 0.0075 * (0.4 + edgeDist);
    vec3 col;
    if (chromaOffset > 0.00015) {
        vec2 dir = centered / max(edgeDist, 0.001) * chromaOffset;
        col.r = texture(uBlitTex, clamp(vUv + dir, 0.0, 1.0)).r;
        col.g = texture(uBlitTex, vUv).g;
        col.b = texture(uBlitTex, clamp(vUv - dir, 0.0, 1.0)).b;
    } else {
        col = texture(uBlitTex, vUv).rgb;
    }
    if (uCrtEnabled > 0.5) {
        // Subtle 270p-aligned horizontal scanlines
        float scan = 0.88 + 0.12 * sin(vUv.y * 270.0 * 6.2831853);
        col *= scan;
        // Faint phosphor shadow-mask tint & ordered micro-dither
        float dither = fract(sin(dot(floor(vUv * vec2(480.0, 270.0)) + floor(uTime * 12.0), vec2(12.9898, 78.233))) * 43758.5453);
        col += (dither - 0.5) * 0.018;
    }
    float vig = 1.0 - dot(centered, centered) * (0.62 + uCrtEnabled * 0.24);
    col *= clamp(vig, 0.36, 1.0);
    col = mix(col, uFlashColor, clamp(uFlashAmount, 0.0, 0.78));
    fragColor = vec4(col, 1.0);
}
"""
