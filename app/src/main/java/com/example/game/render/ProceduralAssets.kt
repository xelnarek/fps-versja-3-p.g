package com.example.game.render

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Interleaved vertex layout: pos(3) + normal(3) + uv(2) = 8 floats / 32 bytes.
 */
class GlMesh(vertices: FloatArray) {
    val vertexCount: Int = vertices.size / 8
    var vboId: Int
        private set
    var vaoId: Int
        private set

    init {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(vertices)
        buffer.position(0)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES30.GL_STATIC_DRAW)

        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    fun release() {
        if (vboId != 0) {
            try { GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0) } catch (_: Throwable) {}
            vboId = 0
        }
        if (vaoId != 0) {
            try { GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0) } catch (_: Throwable) {}
            vaoId = 0
        }
    }
}

internal class MeshBuilder {
    private val data = ArrayList<Float>(2048)

    fun tri(
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float
    ) {
        val ax = x2 - x1; val ay = y2 - y1; val az = z2 - z1
        val bx = x3 - x1; val by = y3 - y1; val bz = z3 - z1
        var nx = ay * bz - az * by
        var ny = az * bx - ax * bz
        var nz = ax * by - ay * bx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 1e-6f) {
            nx /= len; ny /= len; nz /= len
        } else {
            ny = 1f
        }
        vert(x1, y1, z1, nx, ny, nz, u1, v1)
        vert(x2, y2, z2, nx, ny, nz, u2, v2)
        vert(x3, y3, z3, nx, ny, nz, u3, v3)
    }

    fun quad(
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        x4: Float, y4: Float, z4: Float, u4: Float, v4: Float
    ) {
        tri(x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, x3, y3, z3, u3, v3)
        tri(x1, y1, z1, u1, v1, x3, y3, z3, u3, v3, x4, y4, z4, u4, v4)
    }

    fun box(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        quad(x0, y0, z1, 0f, 0f, x1, y0, z1, 1f, 0f, x1, y1, z1, 1f, 1f, x0, y1, z1, 0f, 1f)
        quad(x1, y0, z0, 0f, 0f, x0, y0, z0, 1f, 0f, x0, y1, z0, 1f, 1f, x1, y1, z0, 0f, 1f)
        quad(x0, y0, z0, 0f, 0f, x0, y0, z1, 1f, 0f, x0, y1, z1, 1f, 1f, x0, y1, z0, 0f, 1f)
        quad(x1, y0, z1, 0f, 0f, x1, y0, z0, 1f, 0f, x1, y1, z0, 1f, 1f, x1, y1, z1, 0f, 1f)
        quad(x0, y1, z1, 0f, 0f, x1, y1, z1, 1f, 0f, x1, y1, z0, 1f, 1f, x0, y1, z0, 0f, 1f)
        quad(x0, y0, z0, 0f, 0f, x1, y0, z0, 1f, 0f, x1, y0, z1, 1f, 1f, x0, y0, z1, 0f, 1f)
    }

    /**
     * Sculpted tapered rectangular prism with beveled slanted normals.
     */
    fun taperedBox(
        cx: Float, cy: Float, cz: Float,
        botW: Float, botD: Float,
        topW: Float, topD: Float,
        height: Float,
        topShiftX: Float = 0f,
        topShiftZ: Float = 0f
    ) {
        val bhx = botW * 0.5f; val bhz = botD * 0.5f
        val thx = topW * 0.5f; val thz = topD * 0.5f
        val y0 = cy - height * 0.5f; val y1 = cy + height * 0.5f
        val bx0 = cx - bhx; val bx1 = cx + bhx; val bz0 = cz - bhz; val bz1 = cz + bhz
        val tx0 = cx + topShiftX - thx; val tx1 = cx + topShiftX + thx
        val tz0 = cz + topShiftZ - thz; val tz1 = cz + topShiftZ + thz
        // Front (+Z)
        quad(bx0, y0, bz1, 0f, 0f, bx1, y0, bz1, 1f, 0f, tx1, y1, tz1, 1f, 1f, tx0, y1, tz1, 0f, 1f)
        // Back (-Z)
        quad(bx1, y0, bz0, 0f, 0f, bx0, y0, bz0, 1f, 0f, tx0, y1, tz0, 1f, 1f, tx1, y1, tz0, 0f, 1f)
        // Left (-X)
        quad(bx0, y0, bz0, 0f, 0f, bx0, y0, bz1, 1f, 0f, tx0, y1, tz1, 1f, 1f, tx0, y1, tz0, 0f, 1f)
        // Right (+X)
        quad(bx1, y0, bz1, 0f, 0f, bx1, y0, bz0, 1f, 0f, tx1, y1, tz0, 1f, 1f, tx1, y1, tz1, 0f, 1f)
        // Top
        if (topW > 0.002f && topD > 0.002f) {
            quad(tx0, y1, tz1, 0f, 0f, tx1, y1, tz1, 1f, 0f, tx1, y1, tz0, 1f, 1f, tx0, y1, tz0, 0f, 1f)
        }
        // Bottom
        if (botW > 0.002f && botD > 0.002f) {
            quad(bx0, y0, bz0, 0f, 0f, bx1, y0, bz0, 1f, 0f, bx1, y0, bz1, 1f, 1f, bx0, y0, bz1, 0f, 1f)
        }
    }

    /**
     * Faceted vertical cylinder/frustum/cone with optional Eldritch twist.
     */
    fun frustum(
        cx: Float, cy: Float, cz: Float,
        botR: Float, topR: Float,
        height: Float, sides: Int,
        twistRad: Float = 0f,
        topShiftX: Float = 0f,
        topShiftZ: Float = 0f,
        capTop: Boolean = true,
        capBot: Boolean = true
    ) {
        val y0 = cy - height * 0.5f
        val y1 = cy + height * 0.5f
        val step = (2f * PI.toFloat()) / sides
        for (i in 0 until sides) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val bx0 = cx + cos(a0) * botR; val bz0 = cz + sin(a0) * botR
            val bx1 = cx + cos(a1) * botR; val bz1 = cz + sin(a1) * botR
            val ta0 = a0 + twistRad; val ta1 = a1 + twistRad
            val tx0 = cx + topShiftX + cos(ta0) * topR; val tz0 = cz + topShiftZ + sin(ta0) * topR
            val tx1 = cx + topShiftX + cos(ta1) * topR; val tz1 = cz + topShiftZ + sin(ta1) * topR
            val u0 = i.toFloat() / sides; val u1 = (i + 1).toFloat() / sides
            quad(bx0, y0, bz0, u0, 0f, bx1, y0, bz1, u1, 0f, tx1, y1, tz1, u1, 1f, tx0, y1, tz0, u0, 1f)
            if (capTop && topR > 0.004f) {
                tri(cx + topShiftX, y1, cz + topShiftZ, 0.5f, 0.5f, tx1, y1, tz1, 1f, 0f, tx0, y1, tz0, 0f, 1f)
            }
            if (capBot && botR > 0.004f) {
                tri(cx, y0, cz, 0.5f, 0.5f, bx0, y0, bz0, 0f, 1f, bx1, y0, bz1, 1f, 0f)
            }
        }
    }

    /**
     * Rotated box around local center (Euler Z -> X -> Y in degrees).
     */
    fun rotatedBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        rxDeg: Float = 0f, ryDeg: Float = 0f, rzDeg: Float = 0f
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val rx = Math.toRadians(rxDeg.toDouble()); val ry = Math.toRadians(ryDeg.toDouble()); val rz = Math.toRadians(rzDeg.toDouble())
        val cxr = cos(rx).toFloat(); val sxr = sin(rx).toFloat()
        val cyr = cos(ry).toFloat(); val syr = sin(ry).toFloat()
        val czr = cos(rz).toFloat(); val szr = sin(rz).toFloat()

        fun xf(lx: Float, ly: Float, lz: Float): FloatArray {
            // Z rotation
            val x1 = lx * czr - ly * szr
            val y1 = lx * szr + ly * czr
            val z1 = lz
            // X rotation
            val y2 = y1 * cxr - z1 * sxr
            val z2 = y1 * sxr + z1 * cxr
            // Y rotation
            val x3 = x1 * cyr + z2 * syr
            val z3 = -x1 * syr + z2 * cyr
            return floatArrayOf(cx + x3, cy + y2, cz + z3)
        }

        val c000 = xf(-hx, -hy, -hz)
        val c100 = xf(hx, -hy, -hz)
        val c110 = xf(hx, hy, -hz)
        val c010 = xf(-hx, hy, -hz)
        val c001 = xf(-hx, -hy, hz)
        val c101 = xf(hx, -hy, hz)
        val c111 = xf(hx, hy, hz)
        val c011 = xf(-hx, hy, hz)

        fun face(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray) {
            quad(
                a[0], a[1], a[2], 0f, 0f,
                b[0], b[1], b[2], 1f, 0f,
                c[0], c[1], c[2], 1f, 1f,
                d[0], d[1], d[2], 0f, 1f
            )
        }
        face(c001, c101, c111, c011) // +Z
        face(c100, c000, c010, c110) // -Z
        face(c000, c001, c011, c010) // -X
        face(c101, c100, c110, c111) // +X
        face(c011, c111, c110, c010) // +Y
        face(c000, c100, c101, c001) // -Y
    }

    private fun vert(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float
    ) {
        data.add(x); data.add(y); data.add(z)
        data.add(nx); data.add(ny); data.add(nz)
        data.add(u); data.add(v)
    }

    fun build(): GlMesh = GlMesh(data.toFloatArray())
}

/**
 * Generates sculpted Lovecraftian low-poly 3D meshes and high-detail procedural textures in code.
 * Zero external assets required.
 */
class ProceduralAssets {
    val arenaTopMesh: GlMesh
    val arenaRimMesh: GlMesh
    val arenaEdgeRuneMesh: GlMesh
    val pillarBodyMesh: GlMesh
    val pillarRuneMesh: GlMesh
    val daggerMesh: GlMesh
    val octahedronMesh: GlMesh
    val skull1Mesh: GlMesh
    val skull2Mesh: GlMesh
    val skullEyesMesh: GlMesh
    val squidBodyMesh: GlMesh
    val squidCrystalMesh: GlMesh
    val centipedeSegMesh: GlMesh
    val centipedeHeadMesh: GlMesh
    val centipedeEyesMesh: GlMesh
    val spiderBodyMesh: GlMesh
    val eggMesh: GlMesh
    val telegraphMesh: GlMesh
    val handMesh: GlMesh
    val haloRingMesh: GlMesh
    val muzzleFlashMesh: GlMesh
    val sparkMesh: GlMesh
    val cultistMesh: GlMesh
    val abominationMesh: GlMesh
    val tendrilMesh: GlMesh
    val lanceMesh: GlMesh
    val scytheMesh: GlMesh
    val kamikazeMesh: GlMesh
    val knightBodyMesh: GlMesh
    val knightShieldMesh: GlMesh
    val leaperMesh: GlMesh
    val necroMesh: GlMesh
    val bossBodyMesh: GlMesh
    val bossCrownMesh: GlMesh
    val golemBodyMesh: GlMesh
    val golemSlabMesh: GlMesh
    val archonMesh: GlMesh
    val grenadeLauncherMesh: GlMesh
    val grenadeMesh: GlMesh
    val abyssMonolithMesh: GlMesh
    val brazierMesh: GlMesh
    val jumpPadMesh: GlMesh
    val elevatedPlatformMesh: GlMesh
    val barrelMesh: GlMesh
    val templeArchMesh: GlMesh

    // New Lovecraftian cosmic-horror & high-detail first-person meshes
    val sigilQuadMesh: GlMesh
    val outerTendrilMesh: GlMesh
    val eclipseMesh: GlMesh
    val fpVoidLanceMesh: GlMesh
    val fpReaperScytheMesh: GlMesh

    val stoneTextureId: Int
    val boneTextureId: Int
    val whiteTextureId: Int
    val shadowTextureId: Int
    val sigilTextureId: Int

    init {
        arenaTopMesh = buildArenaTop(24f, 64)
        arenaRimMesh = buildArenaRim(24f, 64)
        arenaEdgeRuneMesh = buildEdgeRunes(23.5f, 24)
        pillarBodyMesh = buildCoverPillarBody(1.25f, 1.65f, 8)
        pillarRuneMesh = buildCoverPillarRune(1.28f, 1.65f, 8)
        daggerMesh = buildDagger()
        octahedronMesh = buildOctahedron(0.42f, 0.62f)
        skull1Mesh = buildSkull(horned = false)
        skull2Mesh = buildSkull(horned = true)
        skullEyesMesh = buildSkullEyes()
        squidBodyMesh = buildSquidBody()
        squidCrystalMesh = buildOctahedron(0.58f, 0.96f)
        centipedeSegMesh = buildCentipedeSegment()
        centipedeHeadMesh = buildCentipedeHead()
        centipedeEyesMesh = buildCentipedeEyes()
        spiderBodyMesh = buildSpider()
        eggMesh = buildOctahedron(0.55f, 0.72f)
        telegraphMesh = buildTelegraphCylinder()
        handMesh = buildRightHand()
        haloRingMesh = buildHaloRing(0.28f, 0.032f, 24)
        muzzleFlashMesh = buildMuzzleFlash()
        sparkMesh = buildUnitCube()
        cultistMesh = buildCultist()
        abominationMesh = buildAbomination()
        tendrilMesh = buildTendril()
        lanceMesh = buildVoidLance()
        scytheMesh = buildReaperScythe()
        kamikazeMesh = buildKamikazeMesh()
        knightBodyMesh = buildKnightBodyMesh()
        knightShieldMesh = buildKnightShieldMesh()
        leaperMesh = buildLeaperMesh()
        necroMesh = buildNecroMesh()
        bossBodyMesh = buildBossBodyMesh()
        bossCrownMesh = buildBossCrownMesh()
        golemBodyMesh = buildGolemBodyMesh()
        golemSlabMesh = buildGolemSlabMesh()
        archonMesh = buildArchonMesh()
        grenadeLauncherMesh = buildGrenadeLauncherMesh()
        grenadeMesh = buildGrenadeMesh()
        abyssMonolithMesh = buildAbyssMonolithMesh()
        brazierMesh = buildBrazierMesh()
        jumpPadMesh = buildJumpPadMesh()
        elevatedPlatformMesh = buildElevatedPlatformMesh()
        barrelMesh = buildBarrelMesh()
        templeArchMesh = buildTempleArchMesh()

        sigilQuadMesh = buildFlatQuad(1.0f)
        outerTendrilMesh = buildOuterCosmicTendril()
        eclipseMesh = buildEclipseDisc(9.2f, 32)
        fpVoidLanceMesh = buildFpVoidLance()
        fpReaperScytheMesh = buildFpReaperScythe()

        stoneTextureId = createStoneTexture()
        boneTextureId = createBoneTexture()
        whiteTextureId = createWhiteTexture()
        shadowTextureId = createShadowTexture()
        sigilTextureId = createSigilTexture()
    }

    fun release() {
        arenaTopMesh.release()
        arenaRimMesh.release()
        arenaEdgeRuneMesh.release()
        pillarBodyMesh.release()
        pillarRuneMesh.release()
        daggerMesh.release()
        octahedronMesh.release()
        skull1Mesh.release()
        skull2Mesh.release()
        skullEyesMesh.release()
        squidBodyMesh.release()
        squidCrystalMesh.release()
        centipedeSegMesh.release()
        centipedeHeadMesh.release()
        centipedeEyesMesh.release()
        spiderBodyMesh.release()
        eggMesh.release()
        telegraphMesh.release()
        handMesh.release()
        haloRingMesh.release()
        muzzleFlashMesh.release()
        sparkMesh.release()
        cultistMesh.release()
        abominationMesh.release()
        tendrilMesh.release()
        lanceMesh.release()
        scytheMesh.release()
        kamikazeMesh.release()
        knightBodyMesh.release()
        knightShieldMesh.release()
        leaperMesh.release()
        necroMesh.release()
        bossBodyMesh.release()
        bossCrownMesh.release()
        golemBodyMesh.release()
        golemSlabMesh.release()
        archonMesh.release()
        grenadeLauncherMesh.release()
        grenadeMesh.release()
        abyssMonolithMesh.release()
        brazierMesh.release()
        jumpPadMesh.release()
        elevatedPlatformMesh.release()
        barrelMesh.release()
        templeArchMesh.release()
        sigilQuadMesh.release()
        outerTendrilMesh.release()
        eclipseMesh.release()
        fpVoidLanceMesh.release()
        fpReaperScytheMesh.release()
        try {
            GLES30.glDeleteTextures(
                5,
                intArrayOf(stoneTextureId, boneTextureId, whiteTextureId, shadowTextureId, sigilTextureId),
                0
            )
        } catch (_: Throwable) {}
    }

    private fun buildFlatQuad(halfSize: Float): GlMesh {
        val mb = MeshBuilder()
        mb.quad(
            -halfSize, 0f, halfSize, 0f, 1f,
            halfSize, 0f, halfSize, 1f, 1f,
            halfSize, 0f, -halfSize, 1f, 0f,
            -halfSize, 0f, -halfSize, 0f, 0f
        )
        return mb.build()
    }

    private fun buildArenaTop(radius: Float, segs: Int): GlMesh {
        val mb = MeshBuilder()
        val uvScale = 0.20f
        val innerR = 7.4f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
            val ix0 = cos(a0) * innerR; val iz0 = sin(a0) * innerR
            val ix1 = cos(a1) * innerR; val iz1 = sin(a1) * innerR
            // Inner altar disc
            mb.tri(
                0f, 0f, 0f, 0f, 0f,
                ix1, 0f, iz1, ix1 * uvScale, iz1 * uvScale,
                ix0, 0f, iz0, ix0 * uvScale, iz0 * uvScale
            )
            // Outer basalt ring slab
            mb.quad(
                ix0, 0f, iz0, ix0 * uvScale, iz0 * uvScale,
                ix1, 0f, iz1, ix1 * uvScale, iz1 * uvScale,
                x1, 0f, z1, x1 * uvScale, z1 * uvScale,
                x0, 0f, z0, x0 * uvScale, z0 * uvScale
            )
        }
        return mb.build()
    }

    private fun buildArenaRim(radius: Float, segs: Int): GlMesh {
        val mb = MeshBuilder()
        val drop = -6.5f
        val innerR = radius * 0.86f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
            val bx0 = cos(a0) * (radius + 0.35f); val bz0 = sin(a0) * (radius + 0.35f)
            val bx1 = cos(a1) * (radius + 0.35f); val bz1 = sin(a1) * (radius + 0.35f)
            val ix0 = cos(a0) * innerR; val iz0 = sin(a0) * innerR
            val ix1 = cos(a1) * innerR; val iz1 = sin(a1) * innerR
            // Chiseled upper rim bevel
            mb.quad(
                x0, 0f, z0, i * 0.4f, 0f,
                x1, 0f, z1, (i + 1) * 0.4f, 0f,
                bx1, -0.55f, bz1, (i + 1) * 0.4f, 0.35f,
                bx0, -0.55f, bz0, i * 0.4f, 0.35f
            )
            // Deep cliff slab tapering into the abyss
            mb.quad(
                bx0, -0.55f, bz0, i * 0.4f, 0.35f,
                bx1, -0.55f, bz1, (i + 1) * 0.4f, 0.35f,
                ix1, drop, iz1, (i + 1) * 0.4f, 3.0f,
                ix0, drop, iz0, i * 0.4f, 3.0f
            )
        }
        return mb.build()
    }

    private fun buildEdgeRunes(radius: Float, count: Int): GlMesh {
        val mb = MeshBuilder()
        for (i in 0 until count) {
            val a = (i.toFloat() / count) * (2f * PI.toFloat())
            val cx = cos(a) * radius
            val cz = sin(a) * radius
            val isMajor = i % 4 == 0
            val h = if (isMajor) 0.56f else 0.18f
            val w = if (isMajor) 0.30f else 0.22f
            mb.taperedBox(cx, h * 0.5f + 0.01f, cz, w, w, w * 0.38f, w * 0.38f, h)
        }
        return mb.build()
    }

    private fun buildCoverPillarBody(radius: Float, height: Float, sides: Int): GlMesh {
        val mb = MeshBuilder()
        // Plinth base
        mb.frustum(0f, 0.14f, 0f, radius * 1.18f, radius * 1.06f, 0.28f, sides)
        // Fluted carved shaft
        mb.frustum(0f, height * 0.5f, 0f, radius * 1.02f, radius * 0.86f, height - 0.18f, sides)
        // Beveled obsidian cap
        mb.frustum(0f, height - 0.08f, 0f, radius * 0.98f, radius * 0.90f, 0.16f, sides)
        return mb.build()
    }

    private fun buildCoverPillarRune(radius: Float, height: Float, sides: Int): GlMesh {
        val mb = MeshBuilder()
        val bandY = height - 0.16f
        val r = radius * 0.98f
        for (i in 0 until sides) {
            val a = (i.toFloat() / sides) * (2f * PI.toFloat()) + (PI.toFloat() / sides)
            val cx = cos(a) * r
            val cz = sin(a) * r
            mb.taperedBox(cx, bandY, cz, 0.20f, 0.20f, 0.12f, 0.12f, 0.18f)
            mb.box(cos(a) * (radius * 1.01f), height * 0.45f, sin(a) * (radius * 1.01f), 0.08f, height * 0.45f, 0.08f)
        }
        mb.frustum(0f, height + 0.03f, 0f, 0.42f, 0.24f, 0.06f, 6)
        return mb.build()
    }

    private fun buildDagger(): GlMesh {
        val mb = MeshBuilder()
        // Faceted ritual obsidian shard pointing along -Z with fuller ridge, crystal pommel, and swept crossguard
        val tipZ = -0.98f
        val midZ = -0.04f
        val baseZ = 0.42f
        val w = 0.15f
        val h = 0.072f
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, w, 0f, midZ, 1f, 0f, 0f, h, midZ, 0f, 0f)
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, 0f, h, midZ, 0f, 0f, -w, 0f, midZ, 1f, 0f)
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, -w, 0f, midZ, 1f, 0f, 0f, -h, midZ, 0f, 0f)
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, 0f, -h, midZ, 0f, 0f, w, 0f, midZ, 1f, 0f)

        mb.tri(0f, 0f, baseZ, 0.5f, 1f, 0f, h, midZ, 0f, 0f, w, 0f, midZ, 1f, 0f)
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, -w, 0f, midZ, 1f, 0f, 0f, h, midZ, 0f, 0f)
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, 0f, -h, midZ, 0f, 0f, -w, 0f, midZ, 1f, 0f)
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, w, 0f, midZ, 1f, 0f, 0f, -h, midZ, 0f, 0f)
        // Dorsal fuller spine & curved demonic crossguard quillions
        mb.rotatedBox(0f, 0f, -0.34f, 0.045f, 0.095f, 0.72f, 0f, 0f, 45f)
        mb.rotatedBox(-0.18f, 0f, 0.05f, 0.26f, 0.045f, 0.065f, 0f, 26f, 0f)
        mb.rotatedBox(0.18f, 0f, 0.05f, 0.26f, 0.045f, 0.065f, 0f, -26f, 0f)
        mb.rotatedBox(0f, 0f, 0.44f, 0.10f, 0.10f, 0.12f, 45f, 0f, 45f)
        return mb.build()
    }

    private fun buildOctahedron(r: Float, h: Float): GlMesh {
        val mb = MeshBuilder()
        mb.frustum(0f, h * 0.5f, 0f, r, 0f, h, 6, capTop = false, capBot = false)
        mb.frustum(0f, -h * 0.5f, 0f, 0f, r, h, 6, capTop = false, capBot = false)
        return mb.build()
    }

    private fun buildSkull(horned: Boolean): GlMesh {
        val mb = MeshBuilder()
        // Sculpted domed cranium with temporal plates & tapered occipital ridge
        mb.taperedBox(0f, 0.16f, -0.02f, 0.90f, 0.96f, 0.74f, 0.80f, 0.82f)
        mb.taperedBox(0f, 0.58f, -0.08f, 0.72f, 0.76f, 0.40f, 0.46f, 0.24f)
        mb.rotatedBox(-0.44f, 0.22f, -0.08f, 0.14f, 0.52f, 0.58f, 0f, 0f, 10f)
        mb.rotatedBox(0.44f, 0.22f, -0.08f, 0.14f, 0.52f, 0.58f, 0f, 0f, -10f)
        // Aggressive overhanging brow ridge & nasal bridge
        mb.rotatedBox(0f, 0.29f, 0.48f, 0.90f, 0.16f, 0.19f, -14f, 0f, 0f)
        mb.taperedBox(0f, 0.06f, 0.48f, 0.14f, 0.14f, 0.10f, 0.10f, 0.24f)
        // Flared cheekbones & fangs
        mb.rotatedBox(-0.38f, -0.04f, 0.40f, 0.25f, 0.24f, 0.25f, 0f, 20f, -12f)
        mb.rotatedBox(0.38f, -0.04f, 0.40f, 0.25f, 0.24f, 0.25f, 0f, -20f, 12f)
        // Articulated jaw + teeth spires
        mb.taperedBox(0f, -0.36f, 0.15f, 0.48f, 0.50f, 0.62f, 0.64f, 0.34f)
        mb.taperedBox(-0.20f, -0.18f, 0.43f, 0.08f, 0.08f, 0.02f, 0.02f, 0.20f)
        mb.taperedBox(0.20f, -0.18f, 0.43f, 0.08f, 0.08f, 0.02f, 0.02f, 0.20f)
        mb.taperedBox(-0.08f, -0.17f, 0.45f, 0.07f, 0.07f, 0.02f, 0.02f, 0.15f)
        mb.taperedBox(0.08f, -0.17f, 0.45f, 0.07f, 0.07f, 0.02f, 0.02f, 0.15f)
        if (horned) {
            // Sweeping multi-segment curved demon horns + dorsal crown crest for Hunter Skull II
            mb.rotatedBox(-0.46f, 0.58f, -0.02f, 0.21f, 0.58f, 0.22f, -18f, 0f, 24f)
            mb.rotatedBox(-0.70f, 0.98f, -0.24f, 0.14f, 0.56f, 0.14f, -34f, 0f, 34f)
            mb.rotatedBox(-0.76f, 1.32f, -0.06f, 0.09f, 0.36f, 0.09f, 20f, 0f, 14f)
            mb.rotatedBox(0.46f, 0.58f, -0.02f, 0.21f, 0.58f, 0.22f, -18f, 0f, -24f)
            mb.rotatedBox(0.70f, 0.98f, -0.24f, 0.14f, 0.56f, 0.14f, -34f, 0f, -34f)
            mb.rotatedBox(0.76f, 1.32f, -0.06f, 0.09f, 0.36f, 0.09f, 20f, 0f, -14f)
            mb.taperedBox(0f, 0.74f, -0.28f, 0.22f, 0.58f, 0.04f, 0.26f, 0.46f)
        }
        return mb.build()
    }

    private fun buildSquidBody(): GlMesh {
        val mb = MeshBuilder()
        // Sculpted Lovecraftian Star-Spawn carapace dome with vertical flutes & collar ribs
        mb.frustum(0f, 0.55f, 0f, 1.08f, 0.92f, 2.0f, 8)
        mb.frustum(0f, 1.90f, 0f, 0.94f, 0.54f, 1.15f, 8)
        mb.frustum(0f, 2.85f, 0f, 0.52f, 0.08f, 0.92f, 6)
        mb.frustum(0f, -0.22f, 0f, 1.24f, 1.08f, 0.44f, 8)
        // Crown fins & chitin crest blades
        for (i in 0 until 4) {
            val a = i * (PI.toFloat() * 0.5f)
            mb.rotatedBox(
                cos(a) * 0.88f, 1.28f, sin(a) * 0.88f,
                0.20f, 1.78f, 0.62f,
                0f, -Math.toDegrees(a.toDouble()).toFloat(), 0f
            )
            mb.rotatedBox(
                cos(a + 0.39f) * 1.06f, 0.35f, sin(a + 0.39f) * 1.06f,
                0.14f, 0.92f, 0.42f,
                14f, -Math.toDegrees((a + 0.39f).toDouble()).toFloat(), 0f
            )
        }
        // 6 sweeping curved abyssal tentacles beneath the mantle
        for (i in 0 until 6) {
            val a = i * (2f * PI.toFloat() / 6f) + 0.25f
            val tx = cos(a) * 0.88f
            val tz = sin(a) * 0.88f
            mb.frustum(tx, -0.95f, tz, 0.25f, 0.32f, 1.75f, 5, topShiftX = -tx * 0.22f, topShiftZ = -tz * 0.22f)
            mb.frustum(
                tx * 1.32f, -2.05f, tz * 1.32f,
                0.08f, 0.23f, 1.35f, 5,
                topShiftX = -tx * 0.40f, topShiftZ = -tz * 0.40f
            )
        }
        return mb.build()
    }

    private fun buildCentipedeSegment(): GlMesh {
        val mb = MeshBuilder()
        // Sculpted curved chitin carapace ring + dorsal keel + angled legs
        mb.taperedBox(0f, 0.04f, 0f, 1.18f, 1.06f, 0.94f, 0.88f, 0.88f)
        mb.taperedBox(0f, 0.58f, -0.02f, 0.36f, 0.64f, 0.08f, 0.32f, 0.42f)
        for (side in -1..1 step 2) {
            val s = side.toFloat()
            mb.rotatedBox(s * 0.74f, -0.08f, 0f, 0.50f, 0.16f, 0.18f, 0f, 0f, -s * 18f)
            mb.rotatedBox(s * 1.00f, -0.36f, 0f, 0.15f, 0.48f, 0.15f, 0f, 0f, s * 22f)
        }
        return mb.build()
    }

    private fun buildCentipedeHead(): GlMesh {
        val mb = MeshBuilder()
        mb.taperedBox(0f, 0.08f, -0.02f, 1.50f, 1.32f, 1.18f, 1.04f, 1.08f)
        mb.rotatedBox(0f, 0.44f, 0.56f, 1.32f, 0.22f, 0.34f, -15f, 0f, 0f)
        // Curved scythe mandibles sweeping inward forward (+Z)
        mb.rotatedBox(-0.62f, -0.18f, 0.84f, 0.22f, 0.24f, 0.78f, 0f, 22f, 0f)
        mb.rotatedBox(0.62f, -0.18f, 0.84f, 0.22f, 0.24f, 0.78f, 0f, -22f, 0f)
        mb.rotatedBox(-0.34f, -0.18f, 1.36f, 0.16f, 0.18f, 0.46f, 0f, 48f, 0f)
        mb.rotatedBox(0.34f, -0.18f, 1.36f, 0.16f, 0.18f, 0.46f, 0f, -48f, 0f)
        // Swept crown antennae horns
        mb.rotatedBox(-0.64f, 0.80f, -0.28f, 0.18f, 0.68f, 0.18f, -24f, 0f, 22f)
        mb.rotatedBox(0.64f, 0.80f, -0.28f, 0.18f, 0.68f, 0.18f, -24f, 0f, -22f)
        return mb.build()
    }

    private fun buildCentipedeEyes(): GlMesh {
        val mb = MeshBuilder()
        mb.rotatedBox(-0.38f, 0.22f, 0.66f, 0.28f, 0.16f, 0.10f, 0f, 12f, -12f)
        mb.rotatedBox(0.38f, 0.22f, 0.66f, 0.28f, 0.16f, 0.10f, 0f, -12f, 12f)
        return mb.build()
    }

    private fun buildSpider(): GlMesh {
        val mb = MeshBuilder()
        // Sculpted bulbous abdomen + ribbed dorsal spine + angular thorax + fangs
        mb.frustum(0f, 0.20f, -0.28f, 0.52f, 0.34f, 0.74f, 6)
        mb.taperedBox(0f, 0.54f, -0.28f, 0.22f, 0.48f, 0.06f, 0.24f, 0.22f)
        mb.taperedBox(0f, 0.10f, 0.34f, 0.62f, 0.54f, 0.44f, 0.40f, 0.38f)
        mb.taperedBox(-0.18f, -0.02f, 0.70f, 0.10f, 0.28f, 0.03f, 0.04f, 0.20f)
        mb.taperedBox(0.18f, -0.02f, 0.70f, 0.10f, 0.28f, 0.03f, 0.04f, 0.20f)
        // 4 spider ocelli brow cluster
        mb.box(-0.12f, 0.24f, 0.56f, 0.08f, 0.08f, 0.08f)
        mb.box(0.12f, 0.24f, 0.56f, 0.08f, 0.08f, 0.08f)
        // 8 jagged arachnid legs
        val zOffsets = floatArrayOf(-0.42f, -0.14f, 0.14f, 0.40f)
        for (side in -1..1 step 2) {
            val sx = side.toFloat()
            for (i in zOffsets.indices) {
                val z = zOffsets[i]
                mb.rotatedBox(sx * 0.68f, 0.18f, z, 0.64f, 0.11f, 0.11f, 0f, 0f, sx * 26f)
                mb.rotatedBox(sx * 1.04f, -0.18f, z, 0.11f, 0.64f, 0.11f, 0f, 0f, sx * 16f)
            }
        }
        return mb.build()
    }

    private fun buildTelegraphCylinder(): GlMesh {
        val mb = MeshBuilder()
        val r = 0.78f
        val h = 13.0f
        val segs = 14
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * r; val z0 = sin(a0) * r
            val x1 = cos(a1) * r; val z1 = sin(a1) * r
            val tx0 = cos(a0) * r * 0.55f; val tz0 = sin(a0) * r * 0.55f
            val tx1 = cos(a1) * r * 0.55f; val tz1 = sin(a1) * r * 0.55f
            mb.quad(x0, 0f, z0, 0f, 0f, x1, 0f, z1, 1f, 0f, tx1, h, tz1, 1f, 1f, tx0, h, tz0, 0f, 1f)
            mb.quad(x1, 0f, z1, 0f, 0f, x0, 0f, z0, 1f, 0f, tx0, h, tz0, 1f, 1f, tx1, h, tz1, 0f, 1f)
        }
        return mb.build()
    }

    private fun buildRightHand(): GlMesh {
        val mb = MeshBuilder()
        // Sculpted clawed gauntleted forearm with layered armor cuffs & knuckle plates
        mb.taperedBox(0f, -0.15f, 0.32f, 0.20f, 0.48f, 0.17f, 0.42f, 0.17f)
        mb.box(0f, -0.09f, 0.19f, 0.22f, 0.19f, 0.09f) // wrist rune cuff
        mb.rotatedBox(0f, -0.01f, 0.10f, 0.24f, 0.05f, 0.08f, -8f, 0f, 0f) // dorsal knuckle ridge
        // Angular palm plate
        mb.taperedBox(0f, -0.01f, 0.03f, 0.24f, 0.21f, 0.21f, 0.17f, 0.18f)
        // 4 curved clawed gauntleted fingers pointing toward -Z
        mb.rotatedBox(-0.088f, 0.06f, -0.11f, 0.044f, 0.042f, 0.21f, -12f, 6f, 0f)
        mb.rotatedBox(-0.029f, 0.088f, -0.148f, 0.046f, 0.044f, 0.25f, -10f, 2f, 0f)
        mb.rotatedBox(0.031f, 0.078f, -0.138f, 0.044f, 0.042f, 0.23f, -12f, -3f, 0f)
        mb.rotatedBox(0.088f, 0.048f, -0.108f, 0.040f, 0.040f, 0.18f, -16f, -8f, 0f)
        // Flared opposable thumb
        mb.rotatedBox(-0.148f, 0.02f, -0.02f, 0.048f, 0.046f, 0.16f, 8f, 28f, 0f)
        return mb.build()
    }

    private fun buildFpVoidLance(): GlMesh {
        val mb = MeshBuilder()
        // Dramatic first-person astral spear barrel + accelerator rings + crystal chamber + twin emitter forks (-Z)
        mb.frustum(0f, -0.03f, 0.22f, 0.088f, 0.078f, 0.58f, 6)
        mb.rotatedBox(0f, 0.02f, -0.10f, 0.17f, 0.15f, 0.74f, 90f, 0f, 0f)
        mb.rotatedBox(0f, 0.04f, -0.34f, 0.24f, 0.24f, 0.06f, 0f, 0f, 45f)
        mb.rotatedBox(0f, 0.04f, -0.60f, 0.20f, 0.20f, 0.06f, 0f, 0f, 45f)
        // Twin swept astral emitter prongs framing the tip
        mb.rotatedBox(-0.14f, 0.04f, -0.60f, 0.050f, 0.058f, 0.76f, -4f, -6f, 0f)
        mb.rotatedBox(0.14f, 0.04f, -0.60f, 0.050f, 0.058f, 0.76f, -4f, 6f, 0f)
        // Central spear spike
        mb.rotatedBox(0f, 0.04f, -0.82f, 0.055f, 0.055f, 0.96f, 0f, 0f, 45f)
        // Rear stabilizer fins
        mb.rotatedBox(-0.15f, 0.0f, 0.14f, 0.18f, 0.036f, 0.30f, 0f, 24f, 0f)
        mb.rotatedBox(0.15f, 0.0f, 0.14f, 0.18f, 0.036f, 0.30f, 0f, -24f, 0f)
        return mb.build()
    }

    private fun buildFpReaperScythe(): GlMesh {
        val mb = MeshBuilder()
        // Curved ossuary haft + skull socket + massive sweeping notched crescent blade
        mb.rotatedBox(0.06f, -0.06f, 0.14f, 0.068f, 0.068f, 1.08f, 12f, -8f, 0f)
        mb.rotatedBox(0.06f, -0.14f, 0.62f, 0.09f, 0.09f, 0.16f, 12f, -8f, 45f) // spiked pommel
        // Collar socket with horned skull clamp
        mb.rotatedBox(-0.02f, 0.10f, -0.34f, 0.20f, 0.17f, 0.19f, 0f, 0f, 14f)
        // Sweeping multi-segment curved scythe crescent arcing left across the screen
        mb.rotatedBox(-0.22f, 0.16f, -0.36f, 0.44f, 0.050f, 0.20f, 0f, -12f, 18f)
        mb.rotatedBox(-0.56f, 0.22f, -0.26f, 0.42f, 0.044f, 0.17f, 0f, -32f, 28f)
        mb.rotatedBox(-0.84f, 0.18f, -0.06f, 0.36f, 0.036f, 0.14f, 0f, -54f, 36f)
        // Inner glowing blood-edge bevel & trailing spine barb
        mb.rotatedBox(-0.44f, 0.14f, -0.34f, 0.32f, 0.026f, 0.07f, 0f, -22f, 22f)
        mb.rotatedBox(0.16f, 0.18f, -0.32f, 0.28f, 0.042f, 0.085f, 0f, 18f, -26f)
        return mb.build()
    }

    private fun buildHaloRing(radius: Float, thick: Float, segs: Int): GlMesh {
        val mb = MeshBuilder()
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * radius; val y0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val y1 = sin(a1) * radius
            val ox0 = cos(a0) * (radius + thick); val oy0 = sin(a0) * (radius + thick)
            val ox1 = cos(a1) * (radius + thick); val oy1 = sin(a1) * (radius + thick)
            mb.quad(x0, y0, 0f, 0f, 0f, x1, y1, 0f, 1f, 0f, ox1, oy1, 0f, 1f, 1f, ox0, oy0, 0f, 0f, 1f)
            mb.quad(x1, y1, 0f, 0f, 0f, x0, y0, 0f, 1f, 0f, ox0, oy0, 0f, 1f, 1f, ox1, oy1, 0f, 0f, 1f)
        }
        return mb.build()
    }

    private fun buildEclipseDisc(radius: Float, segs: Int): GlMesh {
        val mb = MeshBuilder()
        // Solid obsidian dark heart facing +Z toward the arena
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            mb.tri(
                0f, 0f, 0f, 0.5f, 0.5f,
                cos(a0) * radius, sin(a0) * radius, 0f, 1f, 0f,
                cos(a1) * radius, sin(a1) * radius, 0f, 0f, 1f
            )
        }
        return mb.build()
    }

    private fun buildOuterCosmicTendril(): GlMesh {
        val mb = MeshBuilder()
        // Colossal writhing Lovecraftian spire erupting out of the abyssal mist
        mb.frustum(0f, 4.0f, 0f, 2.2f, 1.55f, 10.0f, 7, twistRad = 0.45f, topShiftX = 1.1f)
        mb.frustum(1.1f, 12.8f, 0.4f, 1.52f, 0.85f, 9.2f, 7, twistRad = 0.55f, topShiftX = -1.6f, topShiftZ = 0.9f)
        mb.frustum(-0.5f, 20.6f, 1.3f, 0.82f, 0.16f, 8.2f, 6, twistRad = 0.70f, topShiftX = 1.4f, topShiftZ = -0.6f)
        return mb.build()
    }

    private fun buildSkullEyes(): GlMesh {
        val mb = MeshBuilder()
        mb.rotatedBox(-0.22f, 0.13f, 0.49f, 0.24f, 0.13f, 0.08f, 0f, 8f, -12f)
        mb.rotatedBox(0.22f, 0.13f, 0.49f, 0.24f, 0.13f, 0.08f, 0f, -8f, 12f)
        return mb.build()
    }

    private fun buildMuzzleFlash(): GlMesh {
        val mb = MeshBuilder()
        mb.rotatedBox(0f, 0f, 0f, 0.52f, 0.05f, 0.04f, 0f, 0f, 0f)
        mb.rotatedBox(0f, 0f, 0f, 0.05f, 0.52f, 0.04f, 0f, 0f, 0f)
        mb.rotatedBox(0f, 0f, 0f, 0.36f, 0.04f, 0.04f, 0f, 0f, 45f)
        mb.rotatedBox(0f, 0f, 0f, 0.36f, 0.04f, 0.04f, 0f, 0f, -45f)
        mb.box(0f, 0f, 0f, 0.14f, 0.14f, 0.05f)
        return mb.build()
    }

    private fun buildUnitCube(): GlMesh {
        val mb = MeshBuilder()
        mb.box(0f, 0f, 0f, 1f, 1f, 1f)
        return mb.build()
    }

    private fun buildCultist(): GlMesh {
        val mb = MeshBuilder()
        // Sweeping flared dark robe + hunched mantle + sharp hooded cowl + crooked staff
        mb.frustum(0f, -0.45f, 0f, 0.72f, 0.38f, 1.55f, 7)
        mb.taperedBox(0f, 0.44f, 0f, 0.86f, 0.78f, 0.58f, 0.60f, 0.58f)
        mb.taperedBox(0f, 1.00f, -0.05f, 0.48f, 0.56f, 0.10f, 0.14f, 0.64f, topShiftZ = -0.18f)
        // Outstretched arms holding ritual staff
        mb.rotatedBox(-0.56f, 0.18f, 0.22f, 0.22f, 0.20f, 0.56f, -10f, 18f, 0f)
        mb.rotatedBox(0.56f, 0.18f, 0.22f, 0.22f, 0.20f, 0.56f, -10f, -18f, 0f)
        mb.frustum(0.68f, 0.18f, 0.42f, 0.05f, 0.06f, 1.85f, 5)
        mb.rotatedBox(0.68f, 1.18f, 0.46f, 0.28f, 0.18f, 0.28f, 12f, 35f, 15f)
        return mb.build()
    }

    private fun buildAbomination(): GlMesh {
        val mb = MeshBuilder()
        // Multi-faceted Eldritch Elder Eye mass with 10 curving barbed tentacle horns
        mb.frustum(0f, 0f, 0f, 1.38f, 1.05f, 1.65f, 10)
        mb.frustum(0f, -1.10f, 0f, 0.65f, 1.38f, 0.65f, 10)
        mb.frustum(0f, 1.10f, 0f, 1.05f, 0.55f, 0.65f, 10)
        for (i in 0 until 10) {
            val a = i * (2f * PI.toFloat() / 10f)
            val tx = cos(a) * 1.82f
            val ty = sin(a) * 1.82f
            val deg = Math.toDegrees(a.toDouble()).toFloat()
            mb.rotatedBox(tx, ty, -0.18f, 0.42f, 0.34f, 1.38f, 18f, 0f, deg)
            mb.rotatedBox(tx * 1.36f, ty * 1.36f, -0.78f, 0.24f, 0.20f, 1.25f, 32f, 0f, deg)
        }
        return mb.build()
    }

    private fun buildTendril(): GlMesh {
        val mb = MeshBuilder()
        mb.frustum(0f, 0.6f, 0f, 0.62f, 0.44f, 1.2f, 6, twistRad = 0.35f, topShiftX = 0.09f)
        mb.frustum(0.09f, 1.7f, -0.04f, 0.43f, 0.28f, 1.2f, 6, twistRad = 0.45f, topShiftX = -0.18f, topShiftZ = 0.09f)
        mb.frustum(-0.09f, 2.75f, 0.05f, 0.27f, 0.08f, 1.2f, 5, twistRad = 0.55f, topShiftX = 0.14f)
        return mb.build()
    }

    private fun buildVoidLance(): GlMesh {
        val mb = MeshBuilder()
        mb.rotatedBox(0f, 0f, -0.70f, 0.08f, 0.08f, 2.75f, 0f, 0f, 45f)
        mb.rotatedBox(-0.16f, 0f, -1.55f, 0.36f, 0.05f, 0.44f, 0f, 26f, 0f)
        mb.rotatedBox(0.16f, 0f, -1.55f, 0.36f, 0.05f, 0.44f, 0f, -26f, 0f)
        mb.rotatedBox(0f, 0.16f, -1.55f, 0.05f, 0.36f, 0.44f, -26f, 0f, 0f)
        mb.rotatedBox(0f, -0.16f, -1.55f, 0.05f, 0.36f, 0.44f, 26f, 0f, 0f)
        return mb.build()
    }

    private fun buildReaperScythe(): GlMesh {
        val mb = MeshBuilder()
        mb.box(0f, 0f, -0.40f, 1.68f, 0.07f, 0.26f)
        mb.rotatedBox(-1.12f, 0f, -0.10f, 0.86f, 0.065f, 0.24f, 0f, 24f, 0f)
        mb.rotatedBox(1.12f, 0f, -0.10f, 0.86f, 0.065f, 0.24f, 0f, -24f, 0f)
        mb.rotatedBox(-1.72f, 0f, 0.36f, 0.54f, 0.05f, 0.20f, 0f, 48f, 0f)
        mb.rotatedBox(1.72f, 0f, 0.36f, 0.54f, 0.05f, 0.20f, 0f, -48f, 0f)
        return mb.build()
    }

    private fun buildAbyssMonolithMesh(): GlMesh {
        val mb = MeshBuilder()
        // Twisted non-Euclidean basalt obelisk rising out of the void with floating shards
        mb.frustum(0f, 2f, 0f, 3.0f, 2.15f, 22f, 6, twistRad = 0.22f)
        mb.frustum(0f, 15.8f, 0f, 2.0f, 0.95f, 11f, 6, twistRad = 0.32f, topShiftX = 0.6f)
        mb.frustum(0.6f, 24.4f, 0f, 0.90f, 0.08f, 7.6f, 5, topShiftX = -0.35f)
        // Side buttresses & floating cross-monolith
        mb.taperedBox(-2.6f, -1.5f, 0f, 1.8f, 2.2f, 0.8f, 1.4f, 15f)
        mb.taperedBox(2.6f, -1.5f, 0f, 1.8f, 2.2f, 0.8f, 1.4f, 15f)
        mb.rotatedBox(0f, 10.6f, 0f, 5.6f, 0.72f, 3.4f, 0f, 15f, 0f)
        return mb.build()
    }

    private fun buildBrazierMesh(): GlMesh {
        val mb = MeshBuilder()
        mb.frustum(0f, 0.25f, 0f, 0.74f, 0.58f, 0.50f, 6)
        mb.frustum(0f, 1.05f, 0f, 0.34f, 0.26f, 1.15f, 6)
        mb.frustum(0f, 1.72f, 0f, 0.50f, 0.78f, 0.42f, 6)
        for (i in 0 until 4) {
            val a = i * (PI.toFloat() * 0.5f) + 0.785f
            mb.rotatedBox(
                cos(a) * 0.66f, 2.08f, sin(a) * 0.66f,
                0.15f, 0.62f, 0.15f,
                0f, -Math.toDegrees(a.toDouble()).toFloat(), 18f
            )
        }
        return mb.build()
    }

    private fun buildJumpPadMesh(): GlMesh {
        val mb = MeshBuilder()
        mb.frustum(0f, 0.08f, 0f, 1.65f, 1.45f, 0.18f, 8)
        mb.frustum(0f, 0.19f, 0f, 1.18f, 1.05f, 0.08f, 8)
        for (i in 0 until 4) {
            val a = i * (PI.toFloat() * 0.5f) + 0.785f
            mb.rotatedBox(cos(a) * 1.32f, 0.22f, sin(a) * 1.32f, 0.34f, 0.26f, 0.34f, 0f, 45f, 0f)
        }
        return mb.build()
    }

    private fun buildElevatedPlatformMesh(): GlMesh {
        val mb = MeshBuilder()
        mb.taperedBox(0f, 0.86f, 0f, 1.92f, 1.92f, 2.06f, 2.06f, 0.28f)
        mb.taperedBox(0f, 0.62f, 0f, 1.48f, 1.48f, 1.76f, 1.76f, 0.24f)
        mb.frustum(-0.74f, 0.30f, -0.74f, 0.22f, 0.18f, 0.62f, 6)
        mb.frustum(0.74f, 0.30f, -0.74f, 0.22f, 0.18f, 0.62f, 6)
        mb.frustum(-0.74f, 0.30f, 0.74f, 0.22f, 0.18f, 0.62f, 6)
        mb.frustum(0.74f, 0.30f, 0.74f, 0.22f, 0.18f, 0.62f, 6)
        return mb.build()
    }

    private fun buildBarrelMesh(): GlMesh {
        val mb = MeshBuilder()
        mb.frustum(0f, 0.42f, 0f, 0.56f, 0.72f, 0.82f, 8)
        mb.frustum(0f, 1.18f, 0f, 0.72f, 0.56f, 0.76f, 8)
        mb.frustum(0f, 0.24f, 0f, 0.68f, 0.68f, 0.14f, 8)
        mb.frustum(0f, 1.32f, 0f, 0.68f, 0.68f, 0.14f, 8)
        mb.frustum(0f, 1.62f, 0f, 0.38f, 0.32f, 0.14f, 8)
        return mb.build()
    }

    private fun buildTempleArchMesh(): GlMesh {
        val mb = MeshBuilder()
        // Monumental Cyclopean Gothic-Lovecraftian gateway + ribbed spires + flanking colonnade
        mb.taperedBox(-8.5f, 10.5f, 0f, 4.4f, 4.4f, 3.2f, 3.2f, 21f)
        mb.taperedBox(8.5f, 10.5f, 0f, 4.4f, 4.4f, 3.2f, 3.2f, 21f)
        mb.taperedBox(-8.5f, 1.5f, 0f, 5.8f, 5.8f, 4.8f, 4.8f, 3.0f)
        mb.taperedBox(8.5f, 1.5f, 0f, 5.8f, 5.8f, 4.8f, 4.8f, 3.0f)
        mb.taperedBox(-8.5f, 21.0f, 0f, 4.0f, 4.0f, 5.4f, 5.4f, 1.8f)
        mb.taperedBox(8.5f, 21.0f, 0f, 4.0f, 4.0f, 5.4f, 5.4f, 1.8f)
        // Stepped pointed arch crown & central spire
        mb.taperedBox(0f, 23.0f, 0f, 23.5f, 4.4f, 19.5f, 3.8f, 2.8f)
        mb.rotatedBox(-5.6f, 26.2f, 0f, 8.2f, 2.6f, 3.6f, 0f, 0f, 24f)
        mb.rotatedBox(5.6f, 26.2f, 0f, 8.2f, 2.6f, 3.6f, 0f, 0f, -24f)
        mb.taperedBox(0f, 29.0f, 0f, 9.6f, 3.4f, 4.4f, 2.6f, 4.2f)
        mb.frustum(0f, 34.4f, 0f, 2.1f, 0.14f, 7.6f, 6)
        // Flanking tilted colonnade obelisks
        mb.frustum(-17.0f, 7.5f, 2.2f, 1.8f, 0.85f, 16f, 6, topShiftX = 0.8f)
        mb.frustum(17.0f, 7.5f, 2.2f, 1.8f, 0.85f, 16f, 6, topShiftX = -0.8f)
        mb.frustum(-24.2f, 5.6f, 4.8f, 1.45f, 0.55f, 12.2f, 6, topShiftX = 1.2f)
        mb.frustum(24.2f, 5.6f, 4.8f, 1.45f, 0.55f, 12.2f, 6, topShiftX = -1.2f)
        mb.rotatedBox(-12.8f, 14.5f, 1.1f, 8.8f, 1.5f, 2.2f, 0f, 0f, -8f)
        mb.rotatedBox(12.8f, 14.5f, 1.1f, 8.8f, 1.5f, 2.2f, 0f, 0f, 8f)
        return mb.build()
    }

    private fun valueNoise2d(x: Float, y: Float, seed: Int): Float {
        val xi = kotlin.math.floor(x.toDouble()).toInt()
        val yi = kotlin.math.floor(y.toDouble()).toInt()
        val fx = x - xi
        val fy = y - yi
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)
        fun h(ix: Int, iy: Int): Float {
            var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
        }
        val v00 = h(xi, yi); val v10 = h(xi + 1, yi)
        val v01 = h(xi, yi + 1); val v11 = h(xi + 1, yi + 1)
        val nx0 = v00 + (v10 - v00) * ux
        val nx1 = v01 + (v11 - v01) * ux
        return nx0 + (nx1 - nx0) * uy
    }

    private fun fbmNoise(x: Float, y: Float, seed: Int): Float {
        var total = 0f
        var amp = 0.55f
        var freq = 1f
        for (o in 0 until 3) {
            total += valueNoise2d(x * freq, y * freq, seed + o * 97) * amp
            freq *= 2.07f
            amp *= 0.48f
        }
        return total
    }

    /**
     * 512x512 carved Cyclopean Lovecraftian basalt flagstones with multi-octave FBM grain,
     * chiseled beveled seams, damp verdigris moss, hairline fractures, and etched rune borders.
     */
    private fun createStoneTexture(): Int {
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(1337)
        for (y in 0 until size) {
            val rowIdx = y / 128
            val ty = y % 128
            val offsetX = (rowIdx and 1) * 64
            val rowBase = y * size
            for (x in 0 until size) {
                val tx = (x + offsetX) % 128
                val mortar = ty < 3 || ty > 124 || tx < 3 || tx > 124
                val bevel = !mortar && (ty < 8 || tx < 8)
                val shadeBevel = !mortar && (ty > 119 || tx > 119)
                val runeBorder = !mortar && (
                    ((ty in 18..20 || ty in 107..109) && tx in 18..109 && (tx % 12 < 8)) ||
                        ((tx in 18..20 || tx in 107..109) && ty in 18..109 && (ty % 12 < 8))
                    )
                val noiseMacro = fbmNoise(x * 0.032f, y * 0.032f, 101)
                val noiseFine = fbmNoise(x * 0.14f, y * 0.14f, 409)
                val crackField = kotlin.math.abs(noiseMacro - 0.50f) < 0.011f && noiseFine > 0.42f && !mortar
                val grain = ((noiseFine - 0.5f) * 28f).toInt() + rng.nextInt(-3, 4)
                val mottle = ((noiseMacro - 0.5f) * 34f).toInt()
                val moss = noiseMacro > 0.64f && noiseFine > 0.46f && !mortar

                var base = when {
                    mortar -> 14 + grain / 2
                    crackField -> 18 + grain / 3
                    bevel -> 90 + grain + mottle / 2
                    shadeBevel -> 38 + grain + mottle / 2
                    runeBorder -> 84 + grain
                    else -> 64 + grain + mottle
                }
                base = base.coerceIn(8, 158)
                // Deep bruised indigo-slate Lovecraftian stone palette with damp abyssal verdigris & violet veins
                val r = (base + if (mortar) 2 else if (moss) -10 else 5).coerceIn(6, 162)
                val g = (base + if (moss) 15 else 0).coerceIn(8, 165)
                val b = (base + if (mortar) 12 else if (moss) 11 else 22).coerceIn(12, 182)
                pixels[rowBase + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return uploadTexture(bmp, repeat = true, mipmap = true)
    }

    /**
     * 256x256 aged ossuary chitin/bone with multi-octave striations, porous pitting, and ivory patina.
     */
    private fun createBoneTexture(): Int {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(420)
        for (y in 0 until size) {
            val band = if (y % 48 in 0..2) -38 else if (y % 48 in 3..5) 16 else 0
            val rowBase = y * size
            for (x in 0 until size) {
                val flute = (sin(x * 0.24) * 12.0 + sin(x * 0.62) * 4.0).toInt()
                val fbm = fbmNoise(x * 0.08f, y * 0.06f, 777)
                val pore = if (fbm < 0.22f) -22 else 0
                val n = ((fbm - 0.5f) * 26f).toInt() + rng.nextInt(-5, 6)
                val v = (208 + band + flute + pore + n).coerceIn(78, 248)
                pixels[rowBase + x] = Color.rgb(v, (v * 0.89f).toInt(), (v * 0.76f).toInt())
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return uploadTexture(bmp, repeat = true, mipmap = true)
    }

    /**
     * 64x64 smooth radial ground contact shadow texture (black alpha falloff).
     */
    private fun createShadowTexture(): Int {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val c = (size - 1) * 0.5f
        for (y in 0 until size) {
            val dy = (y - c) / c
            val rowBase = y * size
            for (x in 0 until size) {
                val dx = (x - c) / c
                val d = sqrt(dx * dx + dy * dy).coerceIn(0f, 1f)
                val a = ((1f - d * d) * (1f - d * d) * 225f).toInt().coerceIn(0, 225)
                pixels[rowBase + x] = Color.argb(a, 5, 3, 10)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return uploadTexture(bmp, repeat = false, mipmap = false)
    }

    /**
     * 512x512 razor-sharp Non-Euclidean Lovecraftian summoning sigil for the arena stone floor.
     */
    private fun createSigilTexture(): Int {
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val c = (size - 1) * 0.5f
        for (y in 0 until size) {
            val ny = (y - c) / c
            val rowBase = y * size
            for (x in 0 until size) {
                val nx = (x - c) / c
                val r = sqrt(nx * nx + ny * ny)
                val ang = kotlin.math.atan2(ny.toDouble(), nx.toDouble()).toFloat()
                if (r > 0.99f) {
                    pixels[rowBase + x] = Color.TRANSPARENT
                    continue
                }
                var intensity = 0f
                // Concentric carved rings with smooth anti-aliased falloff
                fun ring(targetR: Float, halfW: Float, boost: Float) {
                    val d = kotlin.math.abs(r - targetR)
                    if (d < halfW) {
                        val s = 1f - (d / halfW)
                        intensity = maxOf(intensity, boost * (s * s * (3f - 2f * s)))
                    }
                }
                ring(0.93f, 0.018f, 0.95f)
                ring(0.73f, 0.013f, 0.85f)
                ring(0.43f, 0.012f, 0.88f)
                ring(0.17f, 0.012f, 0.80f)
                // Elder glyph ticks between outer and mid rings
                if (r in 0.77f..0.89f) {
                    val spoke = kotlin.math.abs(sin(ang * 14f))
                    if (spoke > 0.93f) intensity = maxOf(intensity, 0.78f)
                    if (kotlin.math.abs(r - 0.83f) < 0.008f && sin(ang * 7f) > 0.35f) {
                        intensity = maxOf(intensity, 0.65f)
                    }
                }
                // 7-pointed non-Euclidean star chords
                for (k in 0 until 7) {
                    val a1 = k * (2f * PI.toFloat() / 7f)
                    val a2 = ((k + 3) % 7) * (2f * PI.toFloat() / 7f)
                    val x1 = cos(a1) * 0.72f; val y1 = sin(a1) * 0.72f
                    val x2 = cos(a2) * 0.72f; val y2 = sin(a2) * 0.72f
                    val vx = x2 - x1; val vy = y2 - y1
                    val lenSq = vx * vx + vy * vy
                    val t = (((nx - x1) * vx + (ny - y1) * vy) / lenSq).coerceIn(0f, 1f)
                    val px = x1 + vx * t; val py = y1 + vy * t
                    val d = sqrt((nx - px) * (nx - px) + (ny - py) * (ny - py))
                    if (d < 0.011f) {
                        val s = 1f - (d / 0.011f)
                        intensity = maxOf(intensity, 0.90f * (s * s * (3f - 2f * s)))
                    }
                }
                val fade = (1f - r).coerceIn(0f, 1f) * 0.14f
                val lum = (intensity + fade).coerceIn(0f, 1f)
                val alpha = (lum * 255f).toInt().coerceIn(0, 255)
                pixels[rowBase + x] = Color.argb(alpha, 255, 255, 255)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return uploadTexture(bmp, repeat = false, mipmap = true)
    }

    private fun createWhiteTexture(): Int {
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        return uploadTexture(bmp, repeat = false, mipmap = false)
    }

    private fun uploadTexture(bmp: Bitmap, repeat: Boolean, mipmap: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        if (mipmap) {
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            // Apply anisotropic filtering when supported to keep floor stone & sigil crisp at shallow angles
            val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""
            if (exts.contains("GL_EXT_texture_filter_anisotropic")) {
                val maxAniso = FloatArray(1)
                GLES30.glGetFloatv(0x84FF /* GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT */, maxAniso, 0)
                val level = maxAniso[0].coerceIn(1f, 8f)
                GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D, 0x84FE /* GL_TEXTURE_MAX_ANISOTROPY_EXT */, level)
            }
        } else {
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        }
        bmp.recycle()
        return id
    }
}
