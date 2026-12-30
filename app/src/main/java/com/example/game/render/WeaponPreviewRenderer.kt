package com.example.game.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.engine.TrailStyle
import com.example.game.engine.WeaponMode
import com.example.game.engine.WeaponSkin
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Dedicated lightweight OpenGL ES 3.0 renderer for the Weapon Skin Challenge Gallery.
 * Reuses the exact procedural low-poly weapon meshes from [ProceduralAssets] with
 * obsidian pedestal, spinning skin-tinted halo ring, dual rim lighting, and free-orbit drag.
 */
class WeaponPreviewRenderer : GLSurfaceView.Renderer {
    @Volatile var skin: WeaponSkin = WeaponSkin.EMBER
    @Volatile var weaponMode: WeaponMode = WeaponMode.DAGGERS
    @Volatile var isUnlocked: Boolean = true
    @Volatile var useCustomColor: Boolean = false
    @Volatile var customR: Float = 1.0f
    @Volatile var customG: Float = 0.42f
    @Volatile var customB: Float = 0.10f
    @Volatile var previewTier: Int = 1
    @Volatile var trailStyle: TrailStyle = TrailStyle.EMBERS
    @Volatile var trailIntensity: Float = 0.65f

    private class PreviewParticle {
        var active = false
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vy = 0f; var vz = 0f
        var age = 0f
        var maxLife = 0.8f
        var spin = 0f
        var style = TrailStyle.EMBERS
    }

    private val previewParticles = Array(40) { PreviewParticle() }
    private var particleCursor = 0
    private var emitAccum = 0f
    private val rng = Random(303)

    @Volatile private var userYawOffset = 0f
    @Volatile private var userPitchOffset = 0f
    @Volatile private var autoOrbitPausedUntilMs = 0L

    private var assets: ProceduralAssets? = null
    private var program = 0
    private var uMvp = 0
    private var uModel = 0
    private var uBaseColor = 0
    private var uEmissive = 0
    private var uSkinTint = 0
    private var uTex = 0
    private var uLockDim = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastTimeNs = 0L
    private var spinTime = 0f

    fun addDragDelta(dxPx: Float, dyPx: Float) {
        userYawOffset += dxPx * 0.45f
        userPitchOffset = (userPitchOffset + dyPx * 0.28f).coerceIn(-38f, 38f)
        autoOrbitPausedUntilMs = System.currentTimeMillis() + 2200L
    }

    fun resetCamera() {
        userYawOffset = 0f
        userPitchOffset = 0f
        autoOrbitPausedUntilMs = 0L
    }

    private fun initGl(forceRecreate: Boolean = false) {
        if (forceRecreate) {
            release()
        }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glClearColor(0.03f, 0.024f, 0.035f, 1.0f)

        if (program == 0) {
            program = createProgram(PREVIEW_VERT, PREVIEW_FRAG)
            uMvp = GLES30.glGetUniformLocation(program, "uMvp")
            uModel = GLES30.glGetUniformLocation(program, "uModel")
            uBaseColor = GLES30.glGetUniformLocation(program, "uBaseColor")
            uEmissive = GLES30.glGetUniformLocation(program, "uEmissive")
            uSkinTint = GLES30.glGetUniformLocation(program, "uSkinTint")
            uTex = GLES30.glGetUniformLocation(program, "uTex")
            uLockDim = GLES30.glGetUniformLocation(program, "uLockDim")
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
        Matrix.perspectiveM(projMatrix, 0, 46f, aspect, 0.1f, 30f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (assets == null || program == 0) {
            initGl(forceRecreate = false)
        }
        val a = assets ?: return
        val now = System.nanoTime()
        val dt = if (lastTimeNs == 0L) 0.016f else ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        spinTime += dt

        val autoSpin = System.currentTimeMillis() > autoOrbitPausedUntilMs
        if (autoSpin) {
            userYawOffset = (userYawOffset + dt * 42f) % 360f
        }

        val currentSkin = skin
        val currentWeapon = weaponMode
        val unlocked = isUnlocked
        val activeR = if (useCustomColor) customR.coerceIn(0.05f, 1f) else currentSkin.r
        val activeG = if (useCustomColor) customG.coerceIn(0.05f, 1f) else currentSkin.g
        val activeB = if (useCustomColor) customB.coerceIn(0.05f, 1f) else currentSkin.b
        val pulse = 0.78f + 0.22f * sin(spinTime * 3.4f)
        val lockDim = if (unlocked) 0.0f else 0.58f

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(program)

        Matrix.setLookAtM(
            viewMatrix, 0,
            0f, 0.55f, 3.15f,
            0f, 0.0f, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUniform3f(uSkinTint, activeR, activeG, activeB)
        GLES30.glUniform1f(uLockDim, lockDim)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(uTex, 0)

        // 1. Obsidian low-poly pedestal base underneath the floating weapon
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -1.02f, 0f)
        Matrix.rotateM(modelMatrix, 0, spinTime * 14f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.62f, 0.24f, 0.62f)
        drawMesh(
            a.pillarBodyMesh,
            0.55f, 0.50f, 0.56f,
            activeR * 0.14f, activeG * 0.14f, activeB * 0.14f
        )

        // 2. Pedestal rune ring cap
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.64f, 0f)
        Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, -spinTime * 32f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 2.55f, 2.55f, 1.0f)
        drawMesh(
            a.haloRingMesh,
            0.15f, 0.12f, 0.15f,
            activeR * 0.95f * pulse, activeG * 0.95f * pulse, activeB * 0.95f * pulse
        )

        // 3. Outer spinning energy halo + counter-rotating inner rune ring (scales with tier!)
        val tierScale = 2.65f + (previewTier - 1).coerceIn(0, 3) * 0.30f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0.08f, -0.25f)
        Matrix.rotateM(modelMatrix, 0, spinTime * (40f + previewTier * 18f), 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, sin(spinTime * 1.4f) * 16f, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, tierScale, tierScale, 1.0f)
        drawMesh(
            a.haloRingMesh,
            0.15f, 0.1f, 0.15f,
            activeR * 0.72f * pulse, activeG * 0.72f * pulse, activeB * 0.72f * pulse
        )

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0.08f, -0.34f)
        Matrix.rotateM(modelMatrix, 0, -spinTime * (52f + previewTier * 12f), 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, cos(spinTime * 1.1f) * 20f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, tierScale * 0.68f, tierScale * 0.68f, 1.0f)
        drawMesh(
            a.haloRingMesh,
            0.10f, 0.08f, 0.10f,
            (activeR * 0.6f + 0.35f) * 0.45f * pulse,
            (activeG * 0.6f + 0.35f) * 0.45f * pulse,
            (activeB * 0.6f + 0.35f) * 0.45f * pulse
        )

        // 4. Floating Weapon Model (auto-rotating + interactive drag)
        val bobY = sin(spinTime * 2.2f) * 0.09f
        val yaw = userYawOffset
        val pitch = userPitchOffset + cos(spinTime * 1.8f) * 4f

        when (currentWeapon) {
            WeaponMode.DAGGERS -> {
                // Hero central crystal dagger flanked by two smaller angled blades
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                drawTransformedWeapon(
                    mesh = a.daggerMesh,
                    tx = 0f, ty = 0.08f + bobY, tz = 0f,
                    yaw = yaw, pitch = pitch, roll = 0f,
                    sx = 1.65f, sy = 1.65f, sz = 1.65f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse,
                    extraYaw = 90f, extraPitch = -24f
                )
                drawTransformedWeapon(
                    mesh = a.daggerMesh,
                    tx = -0.58f, ty = -0.10f - bobY * 0.6f, tz = -0.18f,
                    yaw = yaw, pitch = pitch, roll = 18f,
                    sx = 1.05f, sy = 1.05f, sz = 1.05f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse * 0.9f,
                    extraYaw = 90f, extraPitch = -16f
                )
                drawTransformedWeapon(
                    mesh = a.daggerMesh,
                    tx = 0.58f, ty = -0.10f + bobY * 0.6f, tz = 0.18f,
                    yaw = yaw, pitch = pitch, roll = -18f,
                    sx = 1.05f, sy = 1.05f, sz = 1.05f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse * 0.9f,
                    extraYaw = 90f, extraPitch = -16f
                )
            }
            WeaponMode.VOID_LANCE -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                drawTransformedWeapon(
                    mesh = a.lanceMesh,
                    tx = 0f, ty = 0.08f + bobY, tz = 0f,
                    yaw = yaw, pitch = pitch, roll = 0f,
                    sx = 1.32f, sy = 1.32f, sz = 1.48f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse,
                    extraYaw = 90f, extraPitch = -18f
                )
            }
            WeaponMode.REAPER_SCYTHE -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                drawTransformedWeapon(
                    mesh = a.scytheMesh,
                    tx = 0f, ty = 0.08f + bobY, tz = 0f,
                    yaw = yaw, pitch = pitch, roll = 12f,
                    sx = 1.28f, sy = 1.28f, sz = 1.28f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse,
                    extraYaw = 0f, extraPitch = 14f
                )
            }
            WeaponMode.GRENADE_LAUNCHER -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.stoneTextureId)
                drawTransformedWeapon(
                    mesh = a.grenadeLauncherMesh,
                    tx = 0f, ty = 0.08f + bobY, tz = 0.1f,
                    yaw = yaw, pitch = pitch, roll = 0f,
                    sx = 2.05f, sy = 2.05f, sz = 2.05f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse,
                    extraYaw = 90f, extraPitch = -10f
                )
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
                drawTransformedWeapon(
                    mesh = a.grenadeMesh,
                    tx = 0.85f, ty = -0.14f - bobY * 0.7f, tz = 0.2f,
                    yaw = yaw + spinTime * 80f, pitch = pitch + spinTime * 45f, roll = 0f,
                    sx = 0.85f, sy = 0.85f, sz = 0.85f,
                    r = activeR, g = activeG, b = activeB, pulse = pulse * 1.15f,
                    extraYaw = 0f, extraPitch = 0f
                )
            }
        }

        // 5. Animated live particle trail preview streaming from weapon core
        updateAndDrawPreviewTrails(a, dt, bobY, activeR, activeG, activeB)
    }

    private fun updateAndDrawPreviewTrails(
        a: ProceduralAssets,
        dt: Float,
        bobY: Float,
        r: Float, g: Float, b: Float
    ) {
        val style = trailStyle
        val intensity = trailIntensity.coerceIn(0.3f, 1f)
        if (style != TrailStyle.NONE) {
            val interval = when (style) {
                TrailStyle.EMBERS -> 0.055f / intensity
                TrailStyle.RIBBON -> 0.065f / intensity
                TrailStyle.VORTEX -> 0.22f / intensity
                TrailStyle.SMOKE -> 0.11f / intensity
                TrailStyle.NONE -> 10f
            }
            emitAccum += dt
            while (emitAccum >= interval) {
                emitAccum -= interval
                val p = previewParticles[particleCursor]
                particleCursor = (particleCursor + 1) % previewParticles.size
                p.active = true
                p.age = 0f
                p.style = style
                p.spin = rng.nextFloat() * 360f
                val ang = spinTime * 2.4f
                p.x = cos(ang) * 0.24f
                p.y = 0.06f + bobY + sin(ang * 1.5f) * 0.12f
                p.z = sin(ang) * 0.20f
                when (style) {
                    TrailStyle.EMBERS -> {
                        p.vx = (rng.nextFloat() - 0.5f) * 1.15f - 0.95f
                        p.vy = (rng.nextFloat() - 0.3f) * 0.9f
                        p.vz = (rng.nextFloat() - 0.5f) * 0.8f
                        p.maxLife = 0.65f
                    }
                    TrailStyle.RIBBON -> {
                        p.vx = -1.65f
                        p.vy = sin(spinTime * 3.5f) * 0.18f
                        p.vz = 0f
                        p.maxLife = 0.55f
                    }
                    TrailStyle.VORTEX -> {
                        p.x = 0f; p.y = 0.08f + bobY; p.z = 0f
                        p.vx = -0.85f; p.vy = 0f; p.vz = 0f
                        p.maxLife = 0.85f
                    }
                    TrailStyle.SMOKE -> {
                        p.vx = -0.65f + (rng.nextFloat() - 0.5f) * 0.35f
                        p.vy = 0.65f + rng.nextFloat() * 0.45f
                        p.vz = (rng.nextFloat() - 0.5f) * 0.4f
                        p.maxLife = 1.05f
                    }
                    TrailStyle.NONE -> p.active = false
                }
            }
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.whiteTextureId)
        val scBoost = 0.72f + intensity * 0.55f
        for (p in previewParticles) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxLife) {
                p.active = false
                continue
            }
            val ratio = (1f - (p.age / p.maxLife)).coerceIn(0f, 1f)
            if (p.style == TrailStyle.EMBERS) p.vy -= 1.2f * dt
            if (p.style == TrailStyle.VORTEX) p.spin += 320f * dt
            if (p.style == TrailStyle.SMOKE) p.spin += 80f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            when (p.style) {
                TrailStyle.EMBERS -> {
                    val s = 0.075f * scBoost * (0.4f + ratio * 0.8f)
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    drawMesh(a.sparkMesh, 0f, 0f, 0f, r * ratio * 1.7f, g * ratio * 1.7f, b * ratio * 1.7f)
                }
                TrailStyle.RIBBON -> {
                    val thick = 0.065f * scBoost * (0.35f + ratio * 0.65f)
                    val len = 0.36f * scBoost
                    Matrix.scaleM(modelMatrix, 0, len, thick, thick)
                    drawMesh(a.sparkMesh, 0f, 0f, 0f, r * ratio * 1.8f, g * ratio * 1.8f, b * ratio * 1.8f)
                }
                TrailStyle.VORTEX -> {
                    val s = (0.8f + (1f - ratio) * 2.1f) * scBoost
                    Matrix.rotateM(modelMatrix, 0, 75f, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, p.spin, 0f, 0f, 1f)
                    Matrix.scaleM(modelMatrix, 0, s, s, 1f)
                    drawMesh(a.haloRingMesh, 0f, 0f, 0f, r * ratio * 1.55f, g * ratio * 1.55f, b * ratio * 1.55f)
                }
                TrailStyle.SMOKE -> {
                    val s = (0.11f + (1f - ratio) * 0.19f) * scBoost
                    Matrix.rotateM(modelMatrix, 0, p.spin, 0.3f, 1f, 0.2f)
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    val dim = 0.28f + ratio * 0.55f
                    drawMesh(a.sparkMesh, 0.16f, 0.14f, 0.18f, r * ratio * dim, g * ratio * dim, b * ratio * dim)
                }
                TrailStyle.NONE -> Unit
            }
        }
    }

    private fun drawTransformedWeapon(
        mesh: GlMesh,
        tx: Float, ty: Float, tz: Float,
        yaw: Float, pitch: Float, roll: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        pulse: Float,
        extraYaw: Float,
        extraPitch: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        Matrix.rotateM(modelMatrix, 0, yaw + extraYaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitch + extraPitch, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, roll, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(
            mesh,
            0.78f, 0.72f, 0.76f,
            r * 1.15f * pulse, g * 1.15f * pulse, b * 1.15f * pulse
        )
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
        try {
            assets?.release()
        } catch (_: Throwable) {}
        assets = null
        if (program != 0) {
            try {
                GLES30.glDeleteProgram(program)
            } catch (_: Throwable) {}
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

private const val PREVIEW_VERT = """#version 300 es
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

private const val PREVIEW_FRAG = """#version 300 es
precision mediump float;

in vec3 vNormal;
in vec2 vUv;

uniform vec3 uBaseColor;
uniform vec3 uEmissive;
uniform vec3 uSkinTint;
uniform float uLockDim;
uniform sampler2D uTex;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 L1 = normalize(vec3(0.55, 0.72, 0.80));
    vec3 L2 = normalize(vec3(-0.75, -0.25, -0.45));
    float diff1 = max(dot(N, L1), 0.12);
    float diff2 = max(dot(N, L2), 0.0) * 0.55;
    vec3 rim = uSkinTint * pow(1.0 - max(dot(N, vec3(0.0, 0.0, 1.0)), 0.0), 2.5) * 0.85;

    vec3 texel = texture(uTex, vUv).rgb * uBaseColor;
    vec3 color = texel * (vec3(0.95) * diff1 + uSkinTint * diff2) + uEmissive * 0.62 + rim;

    // Subtle grayscale dimming for locked skins so players still inspect silhouette & glow
    float lum = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(lum * 0.65) + uSkinTint * 0.14, uLockDim);

    // Subtle tonal lift matching retro arena renderer
    color = color / (color + vec3(0.60)) * 1.38;
    fragColor = vec4(color, 1.0);
}
"""
