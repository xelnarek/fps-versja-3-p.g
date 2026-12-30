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
    private val data = ArrayList<Float>(1024)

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
        // Front (+Z)
        quad(x0, y0, z1, 0f, 0f, x1, y0, z1, 1f, 0f, x1, y1, z1, 1f, 1f, x0, y1, z1, 0f, 1f)
        // Back (-Z)
        quad(x1, y0, z0, 0f, 0f, x0, y0, z0, 1f, 0f, x0, y1, z0, 1f, 1f, x1, y1, z0, 0f, 1f)
        // Left (-X)
        quad(x0, y0, z0, 0f, 0f, x0, y0, z1, 1f, 0f, x0, y1, z1, 1f, 1f, x0, y1, z0, 0f, 1f)
        // Right (+X)
        quad(x1, y0, z1, 0f, 0f, x1, y0, z0, 1f, 0f, x1, y1, z0, 1f, 1f, x1, y1, z1, 0f, 1f)
        // Top (+Y)
        quad(x0, y1, z1, 0f, 0f, x1, y1, z1, 1f, 0f, x1, y1, z0, 1f, 1f, x0, y1, z0, 0f, 1f)
        // Bottom (-Y)
        quad(x0, y0, z0, 0f, 0f, x1, y0, z0, 1f, 0f, x1, y0, z1, 1f, 1f, x0, y0, z1, 0f, 1f)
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
 * Generates all retro low-poly 3D meshes and pixel-art textures procedurally in code.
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

    val stoneTextureId: Int
    val boneTextureId: Int
    val whiteTextureId: Int

    init {
        arenaTopMesh = buildArenaTop(24f, 48)
        arenaRimMesh = buildArenaRim(24f, 48)
        arenaEdgeRuneMesh = buildEdgeRunes(23.5f, 24)
        pillarBodyMesh = buildCoverPillarBody(1.25f, 1.65f, 8)
        pillarRuneMesh = buildCoverPillarRune(1.28f, 1.65f, 8)
        daggerMesh = buildDagger()
        octahedronMesh = buildOctahedron(0.42f, 0.62f)
        skull1Mesh = buildSkull(horned = false)
        skull2Mesh = buildSkull(horned = true)
        skullEyesMesh = buildSkullEyes()
        squidBodyMesh = buildSquidBody()
        squidCrystalMesh = buildOctahedron(0.58f, 0.92f)
        centipedeSegMesh = buildCentipedeSegment()
        centipedeHeadMesh = buildCentipedeHead()
        centipedeEyesMesh = buildCentipedeEyes()
        spiderBodyMesh = buildSpider()
        eggMesh = buildOctahedron(0.55f, 0.68f)
        telegraphMesh = buildTelegraphCylinder()
        handMesh = buildRightHand()
        haloRingMesh = buildHaloRing(0.28f, 0.032f, 18)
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

        stoneTextureId = createStoneTexture()
        boneTextureId = createBoneTexture()
        whiteTextureId = createWhiteTexture()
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
        try {
            GLES30.glDeleteTextures(3, intArrayOf(stoneTextureId, boneTextureId, whiteTextureId), 0)
        } catch (_: Throwable) {}
    }

    private fun buildArenaTop(radius: Float, segs: Int): GlMesh {
        val mb = MeshBuilder()
        val uvScale = 0.28f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
            mb.tri(
                0f, 0f, 0f, 0f, 0f,
                x1, 0f, z1, x1 * uvScale, z1 * uvScale,
                x0, 0f, z0, x0 * uvScale, z0 * uvScale
            )
        }
        return mb.build()
    }

    private fun buildArenaRim(radius: Float, segs: Int): GlMesh {
        val mb = MeshBuilder()
        val drop = -4.2f
        val innerR = radius * 0.90f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
            val ix0 = cos(a0) * innerR; val iz0 = sin(a0) * innerR
            val ix1 = cos(a1) * innerR; val iz1 = sin(a1) * innerR
            // Outer cliff slab tapering slightly inward into abyss
            mb.quad(
                x0, 0f, z0, i * 0.5f, 0f,
                x1, 0f, z1, (i + 1) * 0.5f, 0f,
                ix1, drop, iz1, (i + 1) * 0.5f, 2f,
                ix0, drop, iz0, i * 0.5f, 2f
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
            val h = if (i % 4 == 0) 0.34f else 0.14f
            mb.box(cx, h * 0.5f + 0.01f, cz, 0.24f, h, 0.24f)
        }
        return mb.build()
    }

    private fun buildCoverPillarBody(radius: Float, height: Float, sides: Int): GlMesh {
        val mb = MeshBuilder()
        val topR = radius * 0.88f
        val baseR = radius * 1.04f
        for (i in 0 until sides) {
            val a0 = (i.toFloat() / sides) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / sides) * (2f * PI.toFloat())
            val bx0 = cos(a0) * baseR; val bz0 = sin(a0) * baseR
            val bx1 = cos(a1) * baseR; val bz1 = sin(a1) * baseR
            val tx0 = cos(a0) * topR;  val tz0 = sin(a0) * topR
            val tx1 = cos(a1) * topR;  val tz1 = sin(a1) * topR
            // Outer beveled side face
            mb.quad(
                bx0, 0f, bz0, i.toFloat(), 0f,
                bx1, 0f, bz1, (i + 1).toFloat(), 0f,
                tx1, height, tz1, (i + 1).toFloat(), 1.2f,
                tx0, height, tz0, i.toFloat(), 1.2f
            )
            // Flat standable obsidian top cap
            mb.tri(
                0f, height, 0f, 0.5f, 0.5f,
                tx1, height, tz1, cos(a1) * 0.5f + 0.5f, sin(a1) * 0.5f + 0.5f,
                tx0, height, tz0, cos(a0) * 0.5f + 0.5f, sin(a0) * 0.5f + 0.5f
            )
        }
        return mb.build()
    }

    private fun buildCoverPillarRune(radius: Float, height: Float, sides: Int): GlMesh {
        val mb = MeshBuilder()
        val bandY = height - 0.14f
        val r = radius * 0.94f
        for (i in 0 until sides) {
            val a = (i.toFloat() / sides) * (2f * PI.toFloat()) + (PI.toFloat() / sides)
            val cx = cos(a) * r
            val cz = sin(a) * r
            mb.box(cx, bandY, cz, 0.22f, 0.12f, 0.22f)
        }
        // Subtle glowing corner cap ring marker on top
        mb.box(0f, height + 0.025f, 0f, 0.55f, 0.05f, 0.55f)
        return mb.build()
    }

    private fun buildDagger(): GlMesh {
        val mb = MeshBuilder()
        // Elongated crystal blade pointing along -Z
        val tipZ = -0.78f
        val baseZ = 0.36f
        val w = 0.12f
        val h = 0.06f
        // Front pyramid
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, w, 0f, 0f, 1f, 0f, 0f, h, 0f, 0f, 0f)
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, 0f, h, 0f, 0f, 0f, -w, 0f, 0f, 1f, 0f)
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, -w, 0f, 0f, 1f, 0f, 0f, -h, 0f, 0f, 0f)
        mb.tri(0f, 0f, tipZ, 0.5f, 1f, 0f, -h, 0f, 0f, 0f, w, 0f, 0f, 1f, 0f)
        // Rear tail
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, 0f, h, 0f, 0f, 0f, w, 0f, 0f, 1f, 0f)
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, -w, 0f, 0f, 1f, 0f, 0f, h, 0f, 0f, 0f)
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, 0f, -h, 0f, 0f, 0f, -w, 0f, 0f, 1f, 0f)
        mb.tri(0f, 0f, baseZ, 0.5f, 1f, w, 0f, 0f, 1f, 0f, 0f, -h, 0f, 0f, 0f)
        return mb.build()
    }

    private fun buildOctahedron(r: Float, h: Float): GlMesh {
        val mb = MeshBuilder()
        mb.tri(0f, h, 0f, 0.5f, 1f, r, 0f, 0f, 1f, 0f, 0f, 0f, r, 0f, 0f)
        mb.tri(0f, h, 0f, 0.5f, 1f, 0f, 0f, r, 1f, 0f, -r, 0f, 0f, 0f, 0f)
        mb.tri(0f, h, 0f, 0.5f, 1f, -r, 0f, 0f, 1f, 0f, 0f, 0f, -r, 0f, 0f)
        mb.tri(0f, h, 0f, 0.5f, 1f, 0f, 0f, -r, 1f, 0f, r, 0f, 0f, 0f, 0f)

        mb.tri(0f, -h, 0f, 0.5f, 1f, 0f, 0f, r, 1f, 0f, r, 0f, 0f, 0f, 0f)
        mb.tri(0f, -h, 0f, 0.5f, 1f, -r, 0f, 0f, 1f, 0f, 0f, 0f, r, 0f, 0f)
        mb.tri(0f, -h, 0f, 0.5f, 1f, 0f, 0f, -r, 1f, 0f, -r, 0f, 0f, 0f, 0f)
        mb.tri(0f, -h, 0f, 0.5f, 1f, r, 0f, 0f, 1f, 0f, 0f, 0f, -r, 0f, 0f)
        return mb.build()
    }

    private fun buildSkull(horned: Boolean): GlMesh {
        val mb = MeshBuilder()
        // Cranium
        mb.box(0f, 0.14f, 0f, 0.92f, 0.86f, 0.98f)
        // Jaw
        mb.box(0f, -0.36f, 0.16f, 0.60f, 0.34f, 0.62f)
        // Brow ridge
        mb.box(0f, 0.28f, 0.48f, 0.86f, 0.16f, 0.16f)
        // Cheekbones
        mb.box(-0.36f, -0.06f, 0.42f, 0.22f, 0.24f, 0.22f)
        mb.box(0.36f, -0.06f, 0.42f, 0.22f, 0.24f, 0.22f)
        if (horned) {
            // Sharp infernal horns for Skull II
            mb.box(-0.48f, 0.62f, -0.04f, 0.20f, 0.52f, 0.22f)
            mb.box(0.48f, 0.62f, -0.04f, 0.20f, 0.52f, 0.22f)
            mb.box(-0.60f, 0.94f, -0.18f, 0.16f, 0.38f, 0.16f)
            mb.box(0.60f, 0.94f, -0.18f, 0.16f, 0.38f, 0.16f)
            // Back spine crest
            mb.box(0f, 0.64f, -0.32f, 0.18f, 0.32f, 0.48f)
        }
        return mb.build()
    }

    private fun buildSquidBody(): GlMesh {
        val mb = MeshBuilder()
        // Tall armored obelisk/carapace dome
        mb.box(0f, 0.5f, 0f, 1.55f, 2.2f, 1.55f)
        mb.box(0f, 1.8f, 0f, 1.15f, 0.9f, 1.15f)
        mb.box(0f, 2.4f, 0f, 0.6f, 0.8f, 0.6f)
        // Four sweeping armor skirts/tentacles
        for (i in 0 until 4) {
            val a = i * (PI.toFloat() * 0.5f) + 0.78f
            val tx = cos(a) * 0.95f
            val tz = sin(a) * 0.95f
            mb.box(tx, -0.8f, tz, 0.40f, 1.8f, 0.40f)
            mb.box(tx * 1.25f, -1.85f, tz * 1.25f, 0.28f, 1.1f, 0.28f)
        }
        return mb.build()
    }

    private fun buildCentipedeSegment(): GlMesh {
        val mb = MeshBuilder()
        mb.box(0f, 0f, 0f, 1.12f, 0.96f, 1.05f)
        // Ribbed legs on sides
        mb.box(-0.74f, -0.12f, 0f, 0.38f, 0.24f, 0.20f)
        mb.box(0.74f, -0.12f, 0f, 0.38f, 0.24f, 0.20f)
        mb.box(-0.92f, -0.34f, 0f, 0.16f, 0.32f, 0.16f)
        mb.box(0.92f, -0.34f, 0f, 0.16f, 0.32f, 0.16f)
        // Armored dorsal spine crest
        mb.box(0f, 0.56f, 0f, 0.32f, 0.28f, 0.56f)
        return mb.build()
    }

    private fun buildCentipedeHead(): GlMesh {
        val mb = MeshBuilder()
        // Broader armored skull
        mb.box(0f, 0.06f, 0f, 1.42f, 1.08f, 1.28f)
        // Heavy brow plate
        mb.box(0f, 0.42f, 0.54f, 1.24f, 0.24f, 0.28f)
        // Menacing curved mandibles extending forward (+Z)
        mb.box(-0.56f, -0.18f, 0.88f, 0.24f, 0.26f, 0.68f)
        mb.box(0.56f, -0.18f, 0.88f, 0.24f, 0.26f, 0.68f)
        mb.box(-0.42f, -0.18f, 1.28f, 0.20f, 0.22f, 0.26f)
        mb.box(0.42f, -0.18f, 1.28f, 0.20f, 0.22f, 0.26f)
        // Swept crown horns
        mb.box(-0.62f, 0.72f, -0.32f, 0.20f, 0.48f, 0.24f)
        mb.box(0.62f, 0.72f, -0.32f, 0.20f, 0.48f, 0.24f)
        return mb.build()
    }

    private fun buildCentipedeEyes(): GlMesh {
        val mb = MeshBuilder()
        mb.box(-0.38f, 0.20f, 0.66f, 0.26f, 0.16f, 0.12f)
        mb.box(0.38f, 0.20f, 0.66f, 0.26f, 0.16f, 0.12f)
        return mb.build()
    }

    private fun buildSpider(): GlMesh {
        val mb = MeshBuilder()
        // Low menacing abdomen + thorax
        mb.box(0f, 0.14f, -0.22f, 0.92f, 0.54f, 0.96f)
        mb.box(0f, 0.08f, 0.34f, 0.58f, 0.38f, 0.50f)
        // 6 angular legs
        for (side in -1..1 step 2) {
            val sx = side.toFloat()
            mb.box(sx * 0.68f, 0.02f, -0.35f, 0.55f, 0.14f, 0.14f)
            mb.box(sx * 0.74f, 0.02f, 0.02f, 0.60f, 0.14f, 0.14f)
            mb.box(sx * 0.66f, 0.02f, 0.36f, 0.52f, 0.14f, 0.14f)
            // Knee spikes dropping toward ground
            mb.box(sx * 0.92f, -0.22f, -0.35f, 0.14f, 0.46f, 0.14f)
            mb.box(sx * 0.98f, -0.22f, 0.02f, 0.14f, 0.46f, 0.14f)
            mb.box(sx * 0.88f, -0.22f, 0.36f, 0.14f, 0.46f, 0.14f)
        }
        return mb.build()
    }

    private fun buildTelegraphCylinder(): GlMesh {
        val mb = MeshBuilder()
        val r = 0.78f
        val h = 11.0f
        val segs = 10
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
            val x0 = cos(a0) * r; val z0 = sin(a0) * r
            val x1 = cos(a1) * r; val z1 = sin(a1) * r
            mb.quad(x0, 0f, z0, 0f, 0f, x1, 0f, z1, 1f, 0f, x1, h, z1, 1f, 1f, x0, h, z0, 0f, 1f)
            // Backface so it renders cleanly from inside or out
            mb.quad(x1, 0f, z1, 0f, 0f, x0, 0f, z0, 1f, 0f, x0, h, z0, 1f, 1f, x1, h, z1, 0f, 1f)
        }
        return mb.build()
    }

    private fun buildRightHand(): GlMesh {
        val mb = MeshBuilder()
        // Sculpted forearm + palm oriented away from camera (-Z)
        mb.box(0f, -0.14f, 0.30f, 0.18f, 0.15f, 0.44f)
        // Palm block
        mb.box(0f, -0.02f, 0.04f, 0.22f, 0.18f, 0.18f)
        // 4 outstretched angular fingers pointing forward
        mb.box(-0.085f, 0.06f, -0.11f, 0.042f, 0.042f, 0.18f)
        mb.box(-0.028f, 0.08f, -0.14f, 0.042f, 0.042f, 0.22f)
        mb.box(0.030f, 0.07f, -0.13f, 0.042f, 0.042f, 0.20f)
        mb.box(0.084f, 0.04f, -0.10f, 0.038f, 0.038f, 0.16f)
        // Thumb flaring inward
        mb.box(-0.14f, 0.02f, -0.02f, 0.046f, 0.046f, 0.14f)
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

    private fun buildSkullEyes(): GlMesh {
        val mb = MeshBuilder()
        // Menacing glowing forward-facing twin eye sockets
        mb.box(-0.22f, 0.12f, 0.49f, 0.22f, 0.14f, 0.08f)
        mb.box(0.22f, 0.12f, 0.49f, 0.22f, 0.14f, 0.08f)
        return mb.build()
    }

    private fun buildMuzzleFlash(): GlMesh {
        val mb = MeshBuilder()
        // Sharp crossed retro star flare oriented on XY plane facing camera
        mb.box(0f, 0f, 0f, 0.44f, 0.06f, 0.04f)
        mb.box(0f, 0f, 0f, 0.06f, 0.44f, 0.04f)
        mb.box(0f, 0f, 0f, 0.16f, 0.16f, 0.05f)
        return mb.build()
    }

    private fun buildUnitCube(): GlMesh {
        val mb = MeshBuilder()
        mb.box(0f, 0f, 0f, 1f, 1f, 1f)
        return mb.build()
    }

    private fun buildCultist(): GlMesh {
        val mb = MeshBuilder()
        // Hooded dark robe torso + floating pointed cowl + outstretched hands
        mb.box(0f, -0.35f, 0f, 0.92f, 1.45f, 0.78f)
        mb.box(0f, 0.52f, 0f, 0.72f, 0.68f, 0.74f)
        mb.box(0f, 1.02f, -0.06f, 0.42f, 0.44f, 0.52f)
        mb.box(-0.62f, 0.12f, 0.25f, 0.30f, 0.24f, 0.56f)
        mb.box(0.62f, 0.12f, 0.25f, 0.30f, 0.24f, 0.56f)
        return mb.build()
    }

    private fun buildAbomination(): GlMesh {
        val mb = MeshBuilder()
        // Lovecraftian Elder Eye mass with 8 radiating jagged tentacle horns
        mb.box(0f, 0f, 0f, 2.35f, 2.25f, 2.15f)
        mb.box(0f, 0f, 0f, 2.85f, 1.45f, 1.45f)
        mb.box(0f, 0f, 0f, 1.45f, 2.85f, 1.45f)
        for (i in 0 until 8) {
            val a = i * (2f * PI.toFloat() / 8f)
            val tx = cos(a) * 1.85f
            val ty = sin(a) * 1.85f
            mb.box(tx, ty, -0.25f, 0.42f, 0.42f, 1.35f)
            mb.box(tx * 1.32f, ty * 1.32f, -0.75f, 0.28f, 0.28f, 1.1f)
        }
        return mb.build()
    }

    private fun buildTendril(): GlMesh {
        val mb = MeshBuilder()
        // Segmented jagged spire emerging vertically from stone slab
        mb.box(0f, 0.55f, 0f, 0.92f, 1.1f, 0.92f)
        mb.box(0.08f, 1.55f, -0.05f, 0.68f, 1.2f, 0.68f)
        mb.box(-0.08f, 2.55f, 0.06f, 0.48f, 1.1f, 0.48f)
        mb.box(0.04f, 3.38f, -0.02f, 0.28f, 0.9f, 0.28f)
        return mb.build()
    }

    private fun buildVoidLance(): GlMesh {
        val mb = MeshBuilder()
        // Razor-long piercing eldritch spear pointing -Z
        mb.box(0f, 0f, -0.65f, 0.08f, 0.08f, 2.45f)
        mb.box(0f, 0f, -1.65f, 0.24f, 0.06f, 0.42f)
        mb.box(0f, 0f, -1.65f, 0.06f, 0.24f, 0.42f)
        return mb.build()
    }

    private fun buildReaperScythe(): GlMesh {
        val mb = MeshBuilder()
        // Wide spectral sweeping crescent blade arc
        mb.box(0f, 0f, -0.35f, 1.55f, 0.08f, 0.28f)
        mb.box(-1.05f, 0f, -0.05f, 0.78f, 0.08f, 0.24f)
        mb.box(1.05f, 0f, -0.05f, 0.78f, 0.08f, 0.24f)
        mb.box(-1.58f, 0f, 0.34f, 0.46f, 0.06f, 0.22f)
        mb.box(1.58f, 0f, 0.34f, 0.46f, 0.06f, 0.22f)
        return mb.build()
    }

    private fun buildAbyssMonolithMesh(): GlMesh {
        val mb = MeshBuilder()
        // Tall tapered obsidian spire rising out of the abyss with stepped buttresses
        mb.box(0f, 0f, 0f, 4.4f, 22f, 3.2f)
        mb.box(0f, 12.2f, 0f, 2.8f, 11f, 2.1f)
        mb.box(0f, 19.6f, 0f, 1.35f, 7.5f, 1.25f)
        // Side buttress ribs
        mb.box(-2.4f, -3.5f, 0f, 1.4f, 14f, 2.1f)
        mb.box(2.4f, -3.5f, 0f, 1.4f, 14f, 2.1f)
        // Crown crossbars
        mb.box(0f, 9.5f, 0f, 5.4f, 0.7f, 3.6f)
        return mb.build()
    }

    private fun buildBrazierMesh(): GlMesh {
        val mb = MeshBuilder()
        // Pedestal base, shaft & flared ember bowl
        mb.box(0f, 0.25f, 0f, 1.15f, 0.50f, 1.15f)
        mb.box(0f, 1.05f, 0f, 0.52f, 1.10f, 0.52f)
        mb.box(0f, 1.72f, 0f, 1.25f, 0.36f, 1.25f)
        // Corner prongs cradling the fire core
        mb.box(-0.56f, 2.02f, -0.56f, 0.16f, 0.52f, 0.16f)
        mb.box(0.56f, 2.02f, -0.56f, 0.16f, 0.52f, 0.16f)
        mb.box(-0.56f, 2.02f, 0.56f, 0.16f, 0.52f, 0.16f)
        mb.box(0.56f, 2.02f, 0.56f, 0.16f, 0.52f, 0.16f)
        return mb.build()
    }

    private fun buildJumpPadMesh(): GlMesh {
        val mb = MeshBuilder()
        // Low beveled launch plinth + 4 corner braces
        mb.box(0f, 0.08f, 0f, 2.45f, 0.16f, 2.45f)
        mb.box(0f, 0.18f, 0f, 1.85f, 0.08f, 1.85f)
        mb.box(-1.05f, 0.22f, -1.05f, 0.34f, 0.22f, 0.34f)
        mb.box(1.05f, 0.22f, -1.05f, 0.34f, 0.22f, 0.34f)
        mb.box(-1.05f, 0.22f, 1.05f, 0.34f, 0.22f, 0.34f)
        mb.box(1.05f, 0.22f, 1.05f, 0.34f, 0.22f, 0.34f)
        return mb.build()
    }

    private fun buildElevatedPlatformMesh(): GlMesh {
        val mb = MeshBuilder()
        // Unit slab (scaled per platform): top surface at y = 1.0
        mb.box(0f, 0.86f, 0f, 2.0f, 0.28f, 2.0f)
        mb.box(0f, 0.62f, 0f, 1.72f, 0.24f, 1.72f)
        // Four sturdy support pillars anchoring down into the stone floor
        mb.box(-0.76f, 0.30f, -0.76f, 0.28f, 0.62f, 0.28f)
        mb.box(0.76f, 0.30f, -0.76f, 0.28f, 0.62f, 0.28f)
        mb.box(-0.76f, 0.30f, 0.76f, 0.28f, 0.62f, 0.28f)
        mb.box(0.76f, 0.30f, 0.76f, 0.28f, 0.62f, 0.28f)
        return mb.build()
    }

    private fun buildBarrelMesh(): GlMesh {
        val mb = MeshBuilder()
        // Bulged magma barrel with thick lower/upper stone-iron hoops
        mb.box(0f, 0.78f, 0f, 1.05f, 1.56f, 1.05f)
        mb.box(0f, 0.78f, 0f, 1.24f, 1.02f, 0.86f)
        mb.box(0f, 0.78f, 0f, 0.86f, 1.02f, 1.24f)
        // Hoops and lid rim
        mb.box(0f, 0.24f, 0f, 1.22f, 0.16f, 1.22f)
        mb.box(0f, 1.32f, 0f, 1.22f, 0.16f, 1.22f)
        mb.box(0f, 1.62f, 0f, 0.62f, 0.14f, 0.62f)
        return mb.build()
    }

    private fun buildTempleArchMesh(): GlMesh {
        val mb = MeshBuilder()
        // Monumental gothic/infernal boss temple gateway & side colonnade pillars
        // Inner grand arch piers
        mb.box(-8.5f, 10.5f, 0f, 3.8f, 21f, 3.8f)
        mb.box(8.5f, 10.5f, 0f, 3.8f, 21f, 3.8f)
        // Stepped pier bases & capitals
        mb.box(-8.5f, 1.4f, 0f, 5.2f, 2.8f, 5.2f)
        mb.box(8.5f, 1.4f, 0f, 5.2f, 2.8f, 5.2f)
        mb.box(-8.5f, 20.6f, 0f, 5.0f, 1.6f, 5.0f)
        mb.box(8.5f, 20.6f, 0f, 5.0f, 1.6f, 5.0f)
        // Heavy stepped lintel & pointed gothic crown spanning the portal
        mb.box(0f, 22.8f, 0f, 23.0f, 2.8f, 4.2f)
        mb.box(-5.2f, 25.6f, 0f, 7.6f, 2.6f, 3.6f)
        mb.box(5.2f, 25.6f, 0f, 7.6f, 2.6f, 3.6f)
        mb.box(0f, 28.4f, 0f, 10.4f, 3.2f, 3.2f)
        mb.box(0f, 32.2f, 0f, 3.2f, 5.6f, 2.8f)
        // Flanking colonnade spires extending left and right
        mb.box(-17.0f, 7.5f, 2.2f, 2.6f, 15f, 2.6f)
        mb.box(17.0f, 7.5f, 2.2f, 2.6f, 15f, 2.6f)
        mb.box(-24.2f, 5.6f, 4.8f, 2.2f, 11.2f, 2.2f)
        mb.box(24.2f, 5.6f, 4.8f, 2.2f, 11.2f, 2.2f)
        // Connecting colonnade beams
        mb.box(-12.8f, 14.5f, 1.1f, 8.6f, 1.6f, 2.4f)
        mb.box(12.8f, 14.5f, 1.1f, 8.6f, 1.6f, 2.4f)
        return mb.build()
    }

    private fun createStoneTexture(): Int {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(1337)
        for (y in 0 until size) {
            val ty = y % 32
            val offsetRow = (y / 32) * 16
            val rowBase = y * size
            for (x in 0 until size) {
                val tx = x % 32
                val mortar = ty == 0 || ty == 31 || ((x + offsetRow) % 32 == 0)
                val crack = (x * 7 + y * 13) % 97 == 0
                val n = rng.nextInt(-10, 11)
                val base = when {
                    mortar -> 18 + n / 2
                    crack -> 26
                    else -> 58 + n + if ((tx + ty) % 16 < 2) -8 else 0
                }
                val r = (base + if (mortar) 4 else 8).coerceIn(8, 120)
                val g = (base + 1).coerceIn(6, 110)
                val b = (base + 7).coerceIn(10, 128)
                pixels[rowBase + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return uploadPixelTexture(bmp, repeat = true)
    }

    private fun createBoneTexture(): Int {
        val size = 32
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(420)
        for (y in 0 until size) {
            val band = if (y % 8 == 0) -24 else 0
            val rowBase = y * size
            for (x in 0 until size) {
                val n = rng.nextInt(-14, 15)
                val v = (204 + band + n).coerceIn(90, 240)
                pixels[rowBase + x] = Color.rgb(v, (v * 0.90f).toInt(), (v * 0.78f).toInt())
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return uploadPixelTexture(bmp, repeat = true)
    }

    private fun createWhiteTexture(): Int {
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        return uploadPixelTexture(bmp, repeat = false)
    }

    private fun uploadPixelTexture(bmp: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return id
    }
}
