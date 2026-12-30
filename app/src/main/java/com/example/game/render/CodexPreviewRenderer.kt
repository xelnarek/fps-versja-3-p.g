package com.example.game.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.engine.BossArchetype
import com.example.game.engine.WeaponMode
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class CodexPreviewMode {
    BESTIARY,
    ARSENAL
}

/**
 * Dedicated interactive OpenGL ES 3.0 3D preview renderer for the Bestiary & Arsenal Tome.
 * Supports full 360-degree touch orbit, all 15 Bestiary entities (including multi-part assemblies
 * and 3 Boss Archetypes), undiscovered Shadow Silhouette mode, and Base vs Evolved weapons.
 */
class CodexPreviewRenderer : GLSurfaceView.Renderer {
    @Volatile var mode: CodexPreviewMode = CodexPreviewMode.BESTIARY
    @Volatile var bestiaryId: String = "SKULL1"
    @Volatile var discovered: Boolean = true
    @Volatile var bossArchetypeIndex: Int = 0
    @Volatile var weaponMode: WeaponMode = WeaponMode.DAGGERS
    @Volatile var evolved: Boolean = false
    @Volatile var accentR: Float = 1.0f
    @Volatile var accentG: Float = 0.48f
    @Volatile var accentB: Float = 0.20f

    @Volatile private var userYawOffset = 22f
    @Volatile private var userPitchOffset = -8f
    @Volatile private var autoOrbitPausedUntilMs = 0L
    @Volatile private var inspectPulseUntilMs = 0L

    private class Spark {
        var active = false
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vy = 0f; var vz = 0f
        var age = 0f
        var maxLife = 0.7f
    }

    private val sparks = Array(32) { Spark() }
    private var sparkCursor = 0
    private var sparkAccum = 0f
    private val rng = Random(707)

    private var assets: ProceduralAssets? = null
    private var program = 0
    private var uMvp = 0
    private var uModel = 0
    private var uBaseColor = 0
    private var uEmissive = 0
    private var uAccentTint = 0
    private var uTex = 0
    private var uSilhouette = 0
    private var uPulseFlash = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastTimeNs = 0L
    private var spinTime = 0f

    fun addDragDelta(dxPx: Float, dyPx: Float) {
        userYawOffset = (userYawOffset + dxPx * 0.48f) % 360f
        userPitchOffset = (userPitchOffset + dyPx * 0.30f).coerceIn(-46f, 46f)
        autoOrbitPausedUntilMs = System.currentTimeMillis() + 2400L
    }

    fun resetCamera() {
        userYawOffset = 22f
        userPitchOffset = -8f
        autoOrbitPausedUntilMs = 0L
    }

    fun triggerInspectPulse() {
        inspectPulseUntilMs = System.currentTimeMillis() + 680L
        for (i in 0 until 12) {
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            val ang = (i / 12f) * 2f * PI.toFloat() + rng.nextFloat() * 0.35f
            val spd = 1.6f + rng.nextFloat() * 1.4f
            s.active = true
            s.age = 0f
            s.maxLife = 0.55f + rng.nextFloat() * 0.3f
            s.x = cos(ang) * 0.25f
            s.y = 0.05f + (rng.nextFloat() - 0.5f) * 0.3f
            s.z = sin(ang) * 0.25f
            s.vx = cos(ang) * spd
            s.vy = 0.7f + rng.nextFloat() * 1.1f
            s.vz = sin(ang) * spd
        }
    }

    private fun initGl(forceRecreate: Boolean) {
        if (forceRecreate) {
            release()
        }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glClearColor(0.022f, 0.017f, 0.032f, 1.0f)

        if (program == 0) {
            program = createProgram(CODEX_VERT, CODEX_FRAG)
            uMvp = GLES30.glGetUniformLocation(program, "uMvp")
            uModel = GLES30.glGetUniformLocation(program, "uModel")
            uBaseColor = GLES30.glGetUniformLocation(program, "uBaseColor")
            uEmissive = GLES30.glGetUniformLocation(program, "uEmissive")
            uAccentTint = GLES30.glGetUniformLocation(program, "uAccentTint")
            uTex = GLES30.glGetUniformLocation(program, "uTex")
            uSilhouette = GLES30.glGetUniformLocation(program, "uSilhouette")
            uPulseFlash = GLES30.glGetUniformLocation(program, "uPulseFlash")
        }
        if (assets == null) {
            assets = ProceduralAssets()
        }
        if (lastTimeNs == 0L) {
            lastTimeNs = System.nanoTime()
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        initGl(forceRecreate = true)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, w, h)
        val aspect = w.toFloat() / h.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.1f, 35f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (assets == null || program == 0) {
            initGl(forceRecreate = false)
        }
        val a = assets ?: return
        val nowNs = System.nanoTime()
        val dt = if (lastTimeNs == 0L) 0.016f else ((nowNs - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastTimeNs = nowNs
        spinTime += dt

        val nowMs = System.currentTimeMillis()
        if (nowMs > autoOrbitPausedUntilMs) {
            userYawOffset = (userYawOffset + dt * 36f) % 360f
        }
        val inspectFlash = if (nowMs < inspectPulseUntilMs) {
            ((inspectPulseUntilMs - nowMs) / 680f).coerceIn(0f, 1f)
        } else 0f

        val currentMode = mode
        val currentId = bestiaryId
        val isDiscovered = discovered || currentMode == CodexPreviewMode.ARSENAL
        val arch = BossArchetype.entries[bossArchetypeIndex.coerceIn(0, BossArchetype.entries.lastIndex)]
        val r = if (currentMode == CodexPreviewMode.BESTIARY && currentId == "ARENA_BOSS" && isDiscovered) arch.r else accentR
        val g = if (currentMode == CodexPreviewMode.BESTIARY && currentId == "ARENA_BOSS" && isDiscovered) arch.g else accentG
        val b = if (currentMode == CodexPreviewMode.BESTIARY && currentId == "ARENA_BOSS" && isDiscovered) arch.b else accentB
        val pulse = 0.80f + 0.20f * sin(spinTime * 3.1f)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(program)

        val camDist = when {
            currentMode == CodexPreviewMode.BESTIARY && (currentId == "CENTIPEDE" || currentId == "GIGAPEDE") -> 4.35f
            currentMode == CodexPreviewMode.BESTIARY && (currentId == "ARENA_BOSS" || currentId == "RUNIC_GOLEM") -> 4.25f
            else -> 3.65f
        }
        Matrix.setLookAtM(
            viewMatrix, 0,
            0f, 0.68f, camDist,
            0f, -0.02f, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(uTex, 0)
        GLES30.glUniform3f(uAccentTint, r, g, b)
        GLES30.glUniform1f(uPulseFlash, inspectFlash)

        // 1. Pedestal & Glowing Occult Sigil (always visible cleanly)
        GLES30.glUniform1f(uSilhouette, 0.0f)
        drawPedestal(a, r, g, b, pulse)

        // 2. Subject (Full lit render vs Shadow Silhouette)
        GLES30.glUniform1f(uSilhouette, if (isDiscovered) 0.0f else 1.0f)
        val yaw = userYawOffset
        val pitch = userPitchOffset
        val bobY = sin(spinTime * 2.1f) * 0.07f + inspectFlash * 0.08f

        if (currentMode == CodexPreviewMode.BESTIARY) {
            drawBestiarySubject(a, currentId, arch, yaw, pitch, bobY, pulse, inspectFlash, r, g, b)
        } else {
            drawArsenalSubject(a, weaponMode, evolved, yaw, pitch, bobY, pulse, inspectFlash, r, g, b)
        }

        // 3. Ambient cosmic embers & inspect burst sparks
        GLES30.glUniform1f(uSilhouette, 0.0f)
        updateAndDrawSparks(a, dt, r, g, b, if (isDiscovered) 1.0f else 0.45f)
    }

    private fun drawPedestal(a: ProceduralAssets, r: Float, g: Float, b: Float, pulse: Float) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -1.24f, 0f)
        Matrix.rotateM(modelMatrix, 0, spinTime * 12f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.72f, 0.16f, 0.72f)
        drawMesh(a.pillarBodyMesh, 0.45f, 0.42f, 0.50f, r * 0.14f, g * 0.14f, b * 0.14f)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.sigilTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -1.04f, 0f)
        Matrix.rotateM(modelMatrix, 0, -spinTime * 22f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 1.55f, 1f, 1.55f)
        drawMesh(a.sigilQuadMesh, 0.1f, 0.1f, 0.1f, r * 0.85f * pulse, g * 0.85f * pulse, b * 0.85f * pulse)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -1.02f, 0f)
        Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, spinTime * 34f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 2.75f, 2.75f, 1f)
        drawMesh(a.haloRingMesh, 0.1f, 0.1f, 0.1f, r * 0.85f * pulse, g * 0.85f * pulse, b * 0.85f * pulse)

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun applyOrbitTransform(tx: Float, ty: Float, tz: Float, yaw: Float, pitch: Float, scale: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        Matrix.rotateM(modelMatrix, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
    }

    private fun drawBestiarySubject(
        a: ProceduralAssets,
        id: String,
        arch: BossArchetype,
        yaw: Float,
        pitch: Float,
        bobY: Float,
        pulse: Float,
        f: Float,
        r: Float, g: Float, b: Float
    ) {
        when (id) {
            "SKULL1" -> {
                val chatter = sin(spinTime * 9.5f) * 5.5f
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
                applyOrbitTransform(0f, 0.05f + bobY, 0f, yaw, pitch, 1.38f)
                Matrix.rotateM(modelMatrix, 0, chatter, 0f, 0f, 1f)
                drawMesh(a.skull1Mesh, 0.95f, 0.88f, 0.78f, 0.38f + f, 0.28f + f, 0.18f + f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                drawMesh(a.skullEyesMesh, 0.2f, 0.08f, 0.05f, 1.65f + f, 0.58f + f, 0.14f)
            }
            "SKULL2" -> {
                val chatter = sin(spinTime * 12f) * 7f
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
                applyOrbitTransform(0f, 0.05f + bobY, 0f, yaw, pitch, 1.25f)
                Matrix.rotateM(modelMatrix, 0, chatter, 0f, 0f, 1f)
                drawMesh(a.skull2Mesh, 1.0f, 0.78f, 0.65f, 0.72f + f, 0.24f + f, 0.08f + f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                drawMesh(a.skullEyesMesh, 0.2f, 0.04f, 0.04f, 1.95f + f, 0.18f + f, 0.10f)
            }
            "SQUID" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, 0.02f + bobY, 0f, yaw, pitch, 1.05f)
                Matrix.rotateM(modelMatrix, 0, sin(spinTime * 1.8f) * 5f, 0f, 0f, 1f)
                drawMesh(a.squidBodyMesh, 0.55f, 0.56f, 0.64f, 0.14f + f, 0.08f + f, 0.22f + f)

                val orbitRad = Math.toRadians((yaw + spinTime * 45f).toDouble()).toFloat()
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cos(orbitRad) * 0.92f, 0.08f + bobY, sin(orbitRad) * 0.92f)
                Matrix.rotateM(modelMatrix, 0, spinTime * 180f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 1.15f, 1.15f, 1.15f)
                drawMesh(a.squidCrystalMesh, 0.2f, 0.05f, 0.12f, 1.55f + f, 0.22f + f, 1.75f + f)
            }
            "CENTIPEDE", "GIGAPEDE" -> {
                val isGiga = id == "GIGAPEDE"
                val baseS = if (isGiga) 0.72f else 0.65f
                val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
                val cosY = cos(yawRad)
                val sinY = sin(yawRad)
                for (i in 0 until 5) {
                    val t = i - 2f
                    val lx = sin(spinTime * 3.4f + i * 0.85f) * 0.24f
                    val ly = 0.06f + bobY + cos(spinTime * 2.8f + i * 0.7f) * 0.08f
                    val lz = -t * 0.66f
                    val wx = lx * cosY + lz * sinY
                    val wz = -lx * sinY + lz * cosY

                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wx, ly, wz)
                    Matrix.rotateM(modelMatrix, 0, pitch, 1f, 0f, 0f)
                    Matrix.rotateM(modelMatrix, 0, yaw + cos(spinTime * 3.4f + i * 0.85f) * 14f, 0f, 1f, 0f)
                    val segScale = baseS * (if (i == 0) 1.08f else 0.94f)
                    Matrix.scaleM(modelMatrix, 0, segScale, segScale, segScale)
                    if (i == 0) {
                        drawMesh(
                            a.centipedeHeadMesh,
                            if (isGiga) 0.96f else 0.92f,
                            if (isGiga) 0.76f else 0.80f,
                            if (isGiga) 0.52f else 0.68f,
                            0.32f + f, if (isGiga) 0.18f + f else 0.12f + f, 0.07f + f
                        )
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                        drawMesh(
                            a.centipedeEyesMesh,
                            0.2f, 0.08f, 0.02f,
                            2.1f + f, if (isGiga) 1.35f + f else 0.34f + f, 0.12f
                        )
                    } else {
                        drawMesh(
                            a.centipedeSegMesh,
                            if (isGiga) 0.92f else 0.88f,
                            if (isGiga) 0.74f else 0.78f,
                            if (isGiga) 0.54f else 0.68f,
                            0.22f + f, 0.12f + f, 0.07f + f
                        )
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                        Matrix.translateM(modelMatrix, 0, 0f, 0.66f, 0f)
                        Matrix.rotateM(modelMatrix, 0, spinTime * 150f + i * 40f, 0f, 1f, 0f)
                        Matrix.scaleM(modelMatrix, 0, 0.68f, 0.84f, 0.68f)
                        drawMesh(
                            a.octahedronMesh,
                            0.22f, 0.08f, 0.02f,
                            if (isGiga) 1.95f + f else 1.75f + f,
                            if (isGiga) 0.88f + f else 0.22f + f,
                            0.14f + f
                        )
                    }
                }
            }
            "SPIDER" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                applyOrbitTransform(0f, -0.04f + bobY * 0.5f, 0f, yaw, pitch, 1.08f)
                Matrix.rotateM(modelMatrix, 0, sin(spinTime * 12f) * 4.5f, 0f, 0f, 1f)
                drawMesh(a.spiderBodyMesh, 0.26f, 0.10f, 0.30f, 0.62f + f, 0.14f + f, 0.78f + f)

                // Companion pulsing spider egg on pedestal edge
                val eggPulse = 0.62f + 0.10f * sin(spinTime * 4.5f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0.82f, -0.45f, 0.15f)
                Matrix.scaleM(modelMatrix, 0, eggPulse, eggPulse, eggPulse)
                drawMesh(a.eggMesh, 0.22f, 0.08f, 0.26f, 0.92f + f, 0.26f + f, 0.85f + f)
            }
            "CULTIST" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, -0.04f + bobY, 0f, yaw, pitch, 0.86f)
                Matrix.rotateM(modelMatrix, 0, sin(spinTime * 2.4f) * 5f, 0f, 0f, 1f)
                drawMesh(a.cultistMesh, 0.18f, 0.32f, 0.28f, 0.16f + f, 0.72f + f, 0.50f + f)

                // Orbiting ritual spell orb
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                val oa = spinTime * 2.8f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cos(oa) * 0.72f, 0.22f + bobY, sin(oa) * 0.72f)
                Matrix.scaleM(modelMatrix, 0, 0.32f, 0.32f, 0.32f)
                drawMesh(a.octahedronMesh, 0.2f, 0.08f, 0.3f, 1.45f + f, 0.42f + f, 1.95f + f)
            }
            "ABOMINATION" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, 0.08f + bobY, 0f, yaw, pitch, 0.74f)
                drawMesh(a.abominationMesh, 0.30f, 0.12f, 0.36f, 0.48f + f, 0.10f + f, 0.72f + f)

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                applyOrbitTransform(0f, 0.08f + bobY, 0f, yaw, pitch, 0.52f + 0.08f * sin(spinTime * 4f))
                drawMesh(a.octahedronMesh, 0.15f, 0.04f, 0.1f, 1.85f + f, 0.18f + f, 0.55f + f)

                for (i in 0 until 3) {
                    val ta = yaw * (PI.toFloat() / 180f) + i * 2.094f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, cos(ta) * 0.92f, -0.95f, sin(ta) * 0.92f)
                    Matrix.scaleM(modelMatrix, 0, 0.42f, 0.34f + 0.08f * sin(spinTime * 3.5f + i), 0.42f)
                    drawMesh(a.tendrilMesh, 0.16f, 0.06f, 0.22f, 0.55f + f, 0.12f + f, 0.98f + f)
                }
            }
            "KAMIKAZE" -> {
                val p = 1.04f + 0.14f * sin(spinTime * 8.5f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                applyOrbitTransform(0f, 0.06f + bobY, 0f, yaw, pitch, p)
                Matrix.rotateM(modelMatrix, 0, spinTime * 95f, 0f, 0f, 1f)
                drawMesh(a.kamikazeMesh, 0.35f, 0.10f, 0.04f, 1.55f + f, 0.42f + f, 0.10f + f)
            }
            "ABYSS_KNIGHT" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, -0.02f + bobY * 0.6f, 0f, yaw, pitch, 0.78f)
                drawMesh(a.knightBodyMesh, 0.48f, 0.50f, 0.58f, 0.12f + f, 0.14f + f, 0.22f + f)

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                drawMesh(a.knightShieldMesh, 0.28f, 0.44f, 0.68f, 0.16f + f, 0.42f + f, 0.85f + f)

                // Back weakpoint crystal rotating behind shield
                applyOrbitTransform(0f, -0.02f + bobY * 0.6f, 0f, yaw, pitch, 0.78f)
                Matrix.translateM(modelMatrix, 0, 0f, 0.28f, -0.82f)
                Matrix.rotateM(modelMatrix, 0, spinTime * 165f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.78f, 0.78f, 0.78f)
                drawMesh(a.squidCrystalMesh, 0.10f, 0.28f, 0.32f, 0.28f + f, 1.55f + f, 1.95f + f)
            }
            "SHADOW_LEAPER" -> {
                val crouch = 0.85f + 0.12f * sin(spinTime * 4.2f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0f, -0.02f + bobY * 0.5f, 0f)
                Matrix.rotateM(modelMatrix, 0, pitch, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.96f, crouch * 0.96f, 1.05f)
                drawMesh(a.leaperMesh, 0.22f, 0.08f, 0.34f, 0.95f + f, 0.18f + f, 1.38f + f)
            }
            "NECRO_PRIEST" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, -0.05f + bobY, 0f, yaw, pitch, 0.84f)
                drawMesh(a.necroMesh, 0.24f, 0.42f, 0.38f, 0.14f + f, 0.92f + f, 0.65f + f)
            }
            "RUNIC_GOLEM" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, -0.04f + bobY * 0.4f, 0f, yaw, pitch, 0.62f)
                drawMesh(a.golemBodyMesh, 0.48f, 0.45f, 0.50f, 0.22f + f, 0.12f + f, 0.08f + f)

                for (i in 0 until 3) {
                    val ang = Math.toRadians(yaw.toDouble()).toFloat() + spinTime * 1.45f + i * (2f * PI.toFloat() / 3f)
                    val sx = cos(ang) * 1.18f
                    val sz = sin(ang) * 1.18f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sx, -0.04f + sin(spinTime * 2.6f + i) * 0.10f, sz)
                    Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(ang.toDouble()).toFloat() + 90f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, 0.58f, 0.58f, 0.58f)
                    drawMesh(a.golemSlabMesh, 0.54f, 0.48f, 0.44f, 0.28f + f, 0.14f + f, 0.06f + f)
                }

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                applyOrbitTransform(0f, -0.04f + bobY * 0.4f, 0f, yaw, pitch, 0.62f)
                Matrix.translateM(modelMatrix, 0, 0f, 0.20f, 0.85f)
                Matrix.rotateM(modelMatrix, 0, spinTime * 165f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.86f, 0.86f, 0.86f)
                drawMesh(a.squidCrystalMesh, 0.25f, 0.12f, 0.04f, 2.0f + f, 0.95f + f, 0.18f + f)
            }
            "LASER_ARCHON" -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, 0.06f + bobY, 0f, yaw, pitch, 0.82f)
                Matrix.rotateM(modelMatrix, 0, sin(spinTime * 3.2f) * 6f, 0f, 0f, 1f)
                drawMesh(a.archonMesh, 0.42f, 0.28f, 0.48f, 0.52f + f, 0.14f + f, 0.78f + f)

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                Matrix.translateM(modelMatrix, 0, 0f, 0.22f, 0.72f)
                val cs = 0.58f + 0.14f * sin(spinTime * 6f)
                Matrix.scaleM(modelMatrix, 0, cs, cs, cs)
                drawMesh(a.octahedronMesh, 0.25f, 0.08f, 0.2f, 1.95f + f, 0.35f + f, 1.55f + f)
            }
            "ARENA_BOSS" -> {
                val br = arch.r
                val bg = arch.g
                val bb = arch.b
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                applyOrbitTransform(0f, 0.02f + bobY * 0.6f, 0f, yaw, pitch, 0.64f)
                drawMesh(
                    a.bossBodyMesh,
                    0.35f + br * 0.38f, 0.22f + bg * 0.32f, 0.24f + bb * 0.32f,
                    br * 0.75f + f, bg * 0.55f + f, bb * 0.60f + f
                )

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                applyOrbitTransform(0f, 0.18f + bobY * 0.6f, 0f, yaw + spinTime * 55f, pitch, 0.62f)
                drawMesh(a.bossCrownMesh, br * 0.2f, bg * 0.2f, bb * 0.2f, br * 1.55f + f, bg * 1.45f + f, bb * 1.45f + f)

                applyOrbitTransform(0f, 0.10f + bobY * 0.6f, 0f, -spinTime * 140f, pitch, 0.58f)
                drawMesh(a.octahedronMesh, 0.2f, 0.1f, 0.1f, br * 2.1f + f, bg * 2.0f + f, bb * 2.0f + f)
            }
            else -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.boneTextureId)
                applyOrbitTransform(0f, bobY, 0f, yaw, pitch, 1.0f)
                drawMesh(a.skull1Mesh, 0.9f, 0.85f, 0.75f, r * 0.6f, g * 0.6f, b * 0.6f)
            }
        }
    }

    private fun drawArsenalSubject(
        a: ProceduralAssets,
        weapon: WeaponMode,
        isEvolved: Boolean,
        yaw: Float,
        pitch: Float,
        bobY: Float,
        pulse: Float,
        f: Float,
        r: Float, g: Float, b: Float
    ) {
        val evoBoost = if (isEvolved) 1.38f else 1.0f
        when (weapon) {
            WeaponMode.DAGGERS -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                drawWeaponPiece(a.daggerMesh, 0f, 0.10f + bobY, 0f, yaw + 90f, pitch - 22f, 0f, 1.65f, r, g, b, pulse * evoBoost + f)
                drawWeaponPiece(a.daggerMesh, -0.56f, -0.06f - bobY * 0.5f, -0.15f, yaw + 90f, pitch - 14f, 18f, 1.05f, r, g, b, pulse * evoBoost)
                drawWeaponPiece(a.daggerMesh, 0.56f, -0.06f + bobY * 0.5f, 0.15f, yaw + 90f, pitch - 14f, -18f, 1.05f, r, g, b, pulse * evoBoost)
                if (isEvolved) {
                    // Seraphim Evolved Wings: 2 outer celestial blades + dual spinning astral rings
                    drawWeaponPiece(a.daggerMesh, -1.02f, -0.22f + bobY * 0.4f, -0.28f, yaw + 90f, pitch - 8f, 34f, 0.92f, r, g, b, pulse * 1.65f)
                    drawWeaponPiece(a.daggerMesh, 1.02f, -0.22f - bobY * 0.4f, 0.28f, yaw + 90f, pitch - 8f, -34f, 0.92f, r, g, b, pulse * 1.65f)
                    drawHoloRing(a, 0.08f + bobY, -0.25f, 2.9f, spinTime * 95f, r, g, b, pulse * 1.5f)
                }
            }
            WeaponMode.VOID_LANCE -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                drawWeaponPiece(a.lanceMesh, 0f, 0.06f + bobY, 0f, yaw + 90f, pitch - 16f, 0f, if (isEvolved) 1.48f else 1.32f, r, g, b, pulse * evoBoost + f)
                if (isEvolved) {
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                    drawHoloRing(a, 0.06f + bobY, 0f, 2.55f, spinTime * 120f, r, g, b, pulse * 1.65f)
                    drawHoloRing(a, 0.06f + bobY, -0.2f, 1.95f, -spinTime * 150f, r, g, b, pulse * 1.55f)
                    applyOrbitTransform(0f, 0.06f + bobY, 0f, spinTime * 200f, 0f, 0.36f + 0.06f * sin(spinTime * 7f))
                    drawMesh(a.octahedronMesh, 0.3f, 0.2f, 0.4f, r * 2.1f, g * 2.1f, b * 2.1f)
                }
            }
            WeaponMode.REAPER_SCYTHE -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                drawWeaponPiece(a.scytheMesh, 0f, 0.06f + bobY, 0f, yaw, pitch + 14f, 12f, 1.28f, r, g, b, pulse * evoBoost + f)
                if (isEvolved) {
                    // Apocalypse Twin Scythes
                    drawWeaponPiece(a.scytheMesh, 0f, 0.06f - bobY * 0.5f, 0f, yaw + 180f, pitch + 14f, -12f, 1.22f, r, g, b, pulse * 1.45f + f)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                    drawHoloRing(a, 0.06f + bobY, -0.25f, 3.1f, spinTime * 110f, r, g, b, pulse * 1.45f)
                }
            }
            WeaponMode.GRENADE_LAUNCHER -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                drawWeaponPiece(a.grenadeLauncherMesh, 0f, 0.08f + bobY, 0.08f, yaw + 90f, pitch - 10f, 0f, 2.0f, r, g, b, pulse * evoBoost + f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                val count = if (isEvolved) 3 else 1
                for (i in 0 until count) {
                    val aRad = spinTime * 1.65f + i * (2f * PI.toFloat() / count)
                    val gx = cos(aRad) * (if (isEvolved) 0.98f else 0.86f)
                    val gz = sin(aRad) * (if (isEvolved) 0.72f else 0.25f)
                    drawWeaponPiece(
                        a.grenadeMesh,
                        gx, -0.10f + sin(spinTime * 3.2f + i) * 0.12f, gz,
                        yaw + spinTime * 90f + i * 60f, pitch + spinTime * 45f, 0f,
                        if (isEvolved) 0.78f else 0.84f,
                        r, g, b, pulse * (if (isEvolved) 1.55f else 1.2f)
                    )
                }
                if (isEvolved) {
                    drawHoloRing(a, 0.08f + bobY, -0.25f, 2.85f, spinTime * 90f, r, g, b, pulse * 1.5f)
                }
            }
        }
    }

    private fun drawHoloRing(a: ProceduralAssets, y: Float, z: Float, scale: Float, rotDeg: Float, r: Float, g: Float, b: Float, glow: Float) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, y, z)
        Matrix.rotateM(modelMatrix, 0, rotDeg, 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, sin(spinTime * 1.7f) * 18f, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, scale, scale, 1f)
        drawMesh(a.haloRingMesh, 0.15f, 0.1f, 0.15f, r * glow * 0.85f, g * glow * 0.85f, b * glow * 0.85f)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawWeaponPiece(
        mesh: GlMesh,
        tx: Float, ty: Float, tz: Float,
        yaw: Float, pitch: Float, roll: Float,
        scale: Float,
        r: Float, g: Float, b: Float,
        glow: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, roll, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
        drawMesh(mesh, 0.72f, 0.68f, 0.76f, r * 1.12f * glow, g * 1.12f * glow, b * 1.12f * glow)
    }

    private fun updateAndDrawSparks(a: ProceduralAssets, dt: Float, r: Float, g: Float, b: Float, brightness: Float) {
        sparkAccum += dt
        if (sparkAccum >= 0.085f) {
            sparkAccum = 0f
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            val ang = rng.nextFloat() * 2f * PI.toFloat()
            val rad = 0.35f + rng.nextFloat() * 0.95f
            s.active = true
            s.age = 0f
            s.maxLife = 0.85f + rng.nextFloat() * 0.45f
            s.x = cos(ang) * rad
            s.y = -0.92f
            s.z = sin(ang) * rad
            s.vx = (rng.nextFloat() - 0.5f) * 0.25f
            s.vy = 0.85f + rng.nextFloat() * 0.65f
            s.vz = (rng.nextFloat() - 0.5f) * 0.25f
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        for (s in sparks) {
            if (!s.active) continue
            s.age += dt
            if (s.age >= s.maxLife) {
                s.active = false
                continue
            }
            val life = (1f - s.age / s.maxLife).coerceIn(0f, 1f)
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.z += s.vz * dt
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, s.x, s.y, s.z)
            val sc = 0.045f * (0.4f + life * 0.8f)
            Matrix.scaleM(modelMatrix, 0, sc, sc, sc)
            drawMesh(a.sparkMesh, 0f, 0f, 0f, r * life * 1.6f * brightness, g * life * 1.6f * brightness, b * life * 1.6f * brightness)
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

    fun release() {
        try { assets?.release() } catch (_: Throwable) {}
        assets = null
        if (program != 0) {
            try { GLES30.glDeleteProgram(program) } catch (_: Throwable) {}
            program = 0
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

private const val CODEX_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec2 vUv;

void main() {
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

private const val CODEX_FRAG = """#version 300 es
precision mediump float;

in vec3 vNormal;
in vec2 vUv;

uniform vec3 uBaseColor;
uniform vec3 uEmissive;
uniform vec3 uAccentTint;
uniform float uSilhouette;
uniform float uPulseFlash;
uniform sampler2D uTex;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 L1 = normalize(vec3(0.58, 0.76, 0.75));
    vec3 L2 = normalize(vec3(-0.75, -0.25, -0.45));
    float diff1 = max(dot(N, L1), 0.14);
    float diff2 = max(dot(N, L2), 0.0) * 0.50;
    float fresnel = pow(1.0 - max(dot(N, vec3(0.0, 0.0, 1.0)), 0.0), 2.4);
    vec3 rim = uAccentTint * fresnel * 0.88;

    vec3 texel = texture(uTex, vUv).rgb * uBaseColor;
    vec3 lit = texel * (vec3(0.95) * diff1 + uAccentTint * diff2) + uEmissive * 0.65 + rim + uAccentTint * (uPulseFlash * 0.45);

    // Undiscovered enemy Shadow Silhouette: abyss-black core with cosmic Fresnel rim
    vec3 shadow = vec3(0.015, 0.012, 0.025) + uAccentTint * (fresnel * 1.15 + 0.08 + uPulseFlash * 0.35);
    vec3 color = mix(lit, shadow, uSilhouette);

    // Crisp tonal curve matching the arena
    color = color / (color + vec3(0.58)) * 1.38;
    fragColor = vec4(color, 1.0);
}
"""
