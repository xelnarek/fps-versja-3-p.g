package com.example.game.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun buildKamikazeMesh(): GlMesh {
    val mb = MeshBuilder()
    // Volatile jagged iron-bone mine skull core with radial detonator spikes
    mb.frustum(0f, 0f, 0f, 0.56f, 0.44f, 0.72f, 8)
    mb.frustum(0f, -0.45f, 0f, 0.16f, 0.56f, 0.24f, 8)
    mb.frustum(0f, 0.45f, 0f, 0.44f, 0.14f, 0.24f, 8)
    // Radial detonator horns
    for (i in 0 until 6) {
        val a = i * (2f * PI.toFloat() / 6f)
        val dx = cos(a) * 0.58f
        val dz = sin(a) * 0.58f
        mb.rotatedBox(dx, 0.08f, dz, 0.36f, 0.14f, 0.14f, 0f, -Math.toDegrees(a.toDouble()).toFloat(), 16f)
    }
    mb.taperedBox(0f, 0.74f, 0f, 0.22f, 0.22f, 0.05f, 0.05f, 0.42f)
    return mb.build()
}

internal fun buildKnightBodyMesh(): GlMesh {
    val mb = MeshBuilder()
    // Towering cathedral-plate obsidian knight torso + gorget + greaves + horned great helm
    mb.taperedBox(0f, 0.12f, 0f, 0.98f, 0.82f, 1.28f, 1.00f, 1.44f)
    mb.taperedBox(0f, 0.68f, 0.08f, 1.06f, 0.88f, 0.88f, 0.78f, 0.28f)
    mb.taperedBox(-0.34f, -0.82f, 0f, 0.42f, 0.48f, 0.32f, 0.38f, 0.62f)
    mb.taperedBox(0.34f, -0.82f, 0f, 0.42f, 0.48f, 0.32f, 0.38f, 0.62f)
    // Layered angled shoulder pauldrons & spikes
    mb.rotatedBox(-0.82f, 0.52f, 0f, 0.54f, 0.60f, 0.74f, 0f, 0f, 18f)
    mb.rotatedBox(0.82f, 0.52f, 0f, 0.54f, 0.60f, 0.74f, 0f, 0f, -18f)
    mb.taperedBox(-0.92f, 0.92f, 0f, 0.22f, 0.22f, 0.04f, 0.04f, 0.38f)
    mb.taperedBox(0.92f, 0.92f, 0f, 0.22f, 0.22f, 0.04f, 0.04f, 0.38f)
    // Tapered horned great-helm & visor ridge
    mb.taperedBox(0f, 1.02f, 0.04f, 0.68f, 0.70f, 0.50f, 0.54f, 0.70f)
    mb.rotatedBox(0f, 1.06f, 0.36f, 0.58f, 0.14f, 0.12f, -10f, 0f, 0f)
    mb.rotatedBox(-0.36f, 1.48f, -0.04f, 0.16f, 0.62f, 0.18f, -18f, 0f, 24f)
    mb.rotatedBox(0.36f, 1.48f, -0.04f, 0.16f, 0.62f, 0.18f, -18f, 0f, -24f)
    // Back weak-point crystal cradle (-Z)
    mb.taperedBox(0f, 0.34f, -0.58f, 0.56f, 0.26f, 0.40f, 0.18f, 0.52f)
    return mb.build()
}

internal fun buildKnightShieldMesh(): GlMesh {
    val mb = MeshBuilder()
    // Beveled gothic tower kite shield (+Z) with boss emblem & horned crown
    mb.taperedBox(0f, 0.06f, 0.68f, 1.12f, 0.22f, 1.56f, 0.24f, 1.80f)
    mb.rotatedBox(0f, 0.12f, 0.80f, 1.56f, 0.18f, 0.12f, 0f, 0f, 0f)
    mb.rotatedBox(0f, 0.02f, 0.80f, 0.22f, 1.84f, 0.12f, 0f, 0f, 0f)
    mb.rotatedBox(0f, 0.12f, 0.86f, 0.36f, 0.36f, 0.14f, 0f, 0f, 45f)
    mb.taperedBox(-0.58f, 1.08f, 0.68f, 0.30f, 0.22f, 0.08f, 0.10f, 0.36f)
    mb.taperedBox(0.58f, 1.08f, 0.68f, 0.30f, 0.22f, 0.08f, 0.10f, 0.36f)
    return mb.build()
}

internal fun buildLeaperMesh(): GlMesh {
    val mb = MeshBuilder()
    // Predatory hunched void hound-stalker with swept dorsal blades & snapped jaws (+Z)
    mb.taperedBox(0f, 0.04f, -0.02f, 0.88f, 1.18f, 0.66f, 0.96f, 0.54f)
    mb.taperedBox(0f, 0.18f, 0.68f, 0.54f, 0.54f, 0.34f, 0.38f, 0.42f)
    // Lower jaw fangs
    mb.rotatedBox(0f, -0.04f, 0.78f, 0.38f, 0.14f, 0.42f, 14f, 0f, 0f)
    // Swept dorsal shadow scythe-blades
    mb.rotatedBox(-0.34f, 0.42f, -0.26f, 0.14f, 0.62f, 0.48f, -24f, 12f, 14f)
    mb.rotatedBox(0.34f, 0.42f, -0.26f, 0.14f, 0.62f, 0.48f, -24f, -12f, -14f)
    // Four angled crouching stalker legs
    mb.rotatedBox(-0.62f, -0.24f, 0.38f, 0.24f, 0.52f, 0.24f, 18f, 0f, 16f)
    mb.rotatedBox(0.62f, -0.24f, 0.38f, 0.24f, 0.52f, 0.24f, 18f, 0f, -16f)
    mb.rotatedBox(-0.64f, -0.26f, -0.40f, 0.26f, 0.56f, 0.26f, -22f, 0f, 18f)
    mb.rotatedBox(0.64f, -0.26f, -0.40f, 0.26f, 0.56f, 0.26f, -22f, 0f, -18f)
    return mb.build()
}

internal fun buildNecroMesh(): GlMesh {
    val mb = MeshBuilder()
    // Sweeping tattered acolyte shroud + tall crowned miter hood + crooked ritual ward staff
    mb.frustum(0f, -0.48f, 0f, 0.76f, 0.42f, 1.65f, 7)
    mb.taperedBox(0f, 0.52f, 0f, 0.78f, 0.72f, 0.56f, 0.56f, 0.64f)
    // Shoulder mantle spikes
    mb.rotatedBox(-0.52f, 0.68f, 0f, 0.36f, 0.24f, 0.48f, 0f, 0f, 24f)
    mb.rotatedBox(0.52f, 0.68f, 0f, 0.36f, 0.24f, 0.48f, 0f, 0f, -24f)
    // Tall pointed necromancer crown hood
    mb.taperedBox(0f, 1.12f, -0.05f, 0.48f, 0.50f, 0.10f, 0.14f, 0.72f, topShiftZ = -0.14f)
    mb.rotatedBox(-0.30f, 1.28f, 0f, 0.12f, 0.50f, 0.12f, -12f, 0f, 22f)
    mb.rotatedBox(0.30f, 1.28f, 0f, 0.12f, 0.50f, 0.12f, -12f, 0f, -22f)
    // Outstretched ritual arm & crooked ward staff
    mb.rotatedBox(-0.58f, 0.16f, 0.26f, 0.22f, 0.20f, 0.56f, -14f, 18f, 0f)
    mb.frustum(0.66f, 0.16f, 0.28f, 0.06f, 0.075f, 1.95f, 5)
    mb.rotatedBox(0.66f, 1.20f, 0.32f, 0.38f, 0.34f, 0.38f, 18f, 45f, 12f)
    return mb.build()
}

internal fun buildBossBodyMesh(): GlMesh {
    val mb = MeshBuilder()
    // Towering Lovecraftian Cathedral-Titan torso + ribcage core cradle + horned mask + massive swept wings
    mb.taperedBox(0f, 0.22f, 0f, 1.68f, 1.42f, 2.40f, 1.96f, 2.48f)
    mb.taperedBox(0f, 1.68f, 0.14f, 1.22f, 1.18f, 0.88f, 0.90f, 1.06f)
    // Cathedral shoulder spires
    mb.taperedBox(-1.18f, 1.64f, 0.04f, 0.44f, 0.44f, 0.08f, 0.08f, 0.96f)
    mb.taperedBox(1.18f, 1.64f, 0.04f, 0.44f, 0.44f, 0.08f, 0.08f, 0.96f)
    // Swept cathedral crown horns
    mb.rotatedBox(-0.68f, 2.44f, 0.04f, 0.30f, 1.12f, 0.30f, -18f, 0f, 26f)
    mb.rotatedBox(0.68f, 2.44f, 0.04f, 0.30f, 1.12f, 0.30f, -18f, 0f, -26f)
    mb.taperedBox(0f, 2.54f, -0.14f, 0.36f, 0.38f, 0.08f, 0.10f, 1.24f)
    // Layered armored swept wings (left & right)
    mb.rotatedBox(-1.68f, 0.88f, -0.26f, 1.28f, 1.92f, 0.56f, -14f, 16f, 24f)
    mb.rotatedBox(1.68f, 0.88f, -0.26f, 1.28f, 1.92f, 0.56f, -14f, -16f, -24f)
    mb.rotatedBox(-2.65f, 1.40f, -0.52f, 0.96f, 1.42f, 0.32f, -18f, 26f, 36f)
    mb.rotatedBox(2.65f, 1.40f, -0.52f, 0.96f, 1.42f, 0.32f, -18f, -26f, -36f)
    // Floating tapering lower tail-obelisk cluster
    mb.frustum(0f, -1.35f, 0f, 0.54f, 0.98f, 1.08f, 6)
    mb.frustum(0f, -2.28f, 0f, 0.08f, 0.46f, 1.08f, 6)
    return mb.build()
}

internal fun buildBossCrownMesh(): GlMesh {
    val mb = MeshBuilder()
    val segs = 10
    val radius = 2.15f
    for (i in 0 until segs) {
        val a = (i.toFloat() / segs) * (2f * PI.toFloat())
        val sx = cos(a) * radius
        val sz = sin(a) * radius
        val deg = -Math.toDegrees(a.toDouble()).toFloat()
        mb.rotatedBox(sx, 0.08f * (i % 2), sz, 0.30f, if (i % 2 == 0) 1.05f else 0.72f, 0.30f, 0f, deg, 14f)
    }
    return mb.build()
}

internal fun buildGolemBodyMesh(): GlMesh {
    val mb = MeshBuilder()
    // Massive trapezoidal runic basalt monolith + pillar legs + heavy gauntlets
    mb.taperedBox(0f, 0.30f, 0f, 1.56f, 1.24f, 2.08f, 1.56f, 2.05f)
    mb.frustum(-0.58f, -1.05f, 0f, 0.42f, 0.34f, 0.98f, 6)
    mb.frustum(0.58f, -1.05f, 0f, 0.42f, 0.34f, 0.98f, 6)
    // Angled carved shoulder bastions
    mb.rotatedBox(-1.32f, 0.92f, 0f, 0.84f, 1.05f, 1.02f, 0f, 0f, 14f)
    mb.rotatedBox(1.32f, 0.92f, 0f, 0.84f, 1.05f, 1.02f, 0f, 0f, -14f)
    // Massive tapered stone gauntlets
    mb.taperedBox(-1.42f, -0.22f, 0.40f, 0.72f, 0.78f, 0.50f, 0.56f, 1.12f)
    mb.taperedBox(1.42f, -0.22f, 0.40f, 0.72f, 0.78f, 0.50f, 0.56f, 1.12f)
    // Sunken rune head slab + stone horns
    mb.taperedBox(0f, 1.54f, 0.14f, 0.86f, 0.82f, 0.64f, 0.62f, 0.66f)
    mb.rotatedBox(-0.44f, 1.92f, 0.08f, 0.22f, 0.46f, 0.22f, -14f, 0f, 16f)
    mb.rotatedBox(0.44f, 1.92f, 0.08f, 0.22f, 0.46f, 0.22f, -14f, 0f, -16f)
    return mb.build()
}

internal fun buildGolemSlabMesh(): GlMesh {
    val mb = MeshBuilder()
    // Tapered carved obsidian shield slab with pointed monolith ends
    mb.taperedBox(0f, 0f, 0f, 0.72f, 0.24f, 0.94f, 0.28f, 1.48f)
    mb.taperedBox(0f, 0.92f, 0f, 0.56f, 0.22f, 0.12f, 0.10f, 0.36f)
    mb.taperedBox(0f, -0.92f, 0f, 0.12f, 0.10f, 0.56f, 0.22f, 0.36f)
    return mb.build()
}

internal fun buildArchonMesh(): GlMesh {
    val mb = MeshBuilder()
    // Sleek hovering eldritch seraph-archon torso & sweeping layered prism wings
    mb.taperedBox(0f, 0.05f, 0f, 0.52f, 0.48f, 0.86f, 0.76f, 1.52f)
    mb.taperedBox(0f, 1.06f, 0.04f, 0.60f, 0.60f, 0.42f, 0.46f, 0.62f)
    mb.taperedBox(0f, 1.66f, -0.06f, 0.28f, 0.34f, 0.06f, 0.12f, 0.72f)
    // Swept multi-blade seraph wings
    mb.rotatedBox(-1.12f, 0.52f, -0.22f, 1.28f, 0.26f, 0.16f, -10f, 16f, 20f)
    mb.rotatedBox(-1.86f, 0.94f, -0.38f, 0.92f, 0.20f, 0.14f, -14f, 22f, 34f)
    mb.rotatedBox(-1.02f, 0.06f, -0.26f, 0.98f, 0.18f, 0.14f, -8f, 16f, 8f)
    mb.rotatedBox(1.12f, 0.52f, -0.22f, 1.28f, 0.26f, 0.16f, -10f, -16f, -20f)
    mb.rotatedBox(1.86f, 0.94f, -0.38f, 0.92f, 0.20f, 0.14f, -14f, -22f, -34f)
    mb.rotatedBox(1.02f, 0.06f, -0.26f, 0.98f, 0.18f, 0.14f, -8f, -16f, -8f)
    // Forward twin emitter prongs framing the eye core (+Z)
    mb.rotatedBox(-0.32f, 0.22f, 0.66f, 0.12f, 0.12f, 0.86f, 0f, -8f, 0f)
    mb.rotatedBox(0.32f, 0.22f, 0.66f, 0.12f, 0.12f, 0.86f, 0f, 8f, 0f)
    return mb.build()
}

internal fun buildGrenadeLauncherMesh(): GlMesh {
    val mb = MeshBuilder()
    // Chunky beveled Abyssal Mortar rotary drum cannon pointing along -Z
    mb.taperedBox(0f, -0.01f, 0.22f, 0.24f, 0.54f, 0.20f, 0.50f, 0.26f) // receiver
    mb.rotatedBox(0f, 0.02f, -0.06f, 0.36f, 0.36f, 0.29f, 90f, 0f, 0f) // rotary drum chamber
    mb.rotatedBox(0f, 0.02f, -0.06f, 0.38f, 0.38f, 0.16f, 90f, 0f, 22.5f) // drum rib cage
    mb.rotatedBox(0f, 0.04f, -0.44f, 0.20f, 0.20f, 0.60f, 0f, 0f, 45f) // octagonal heavy barrel
    mb.rotatedBox(0f, 0.04f, -0.75f, 0.28f, 0.28f, 0.12f, 0f, 0f, 45f) // flared muzzle brake
    // Top iron sight rail & side heat cooling fins
    mb.box(0f, 0.23f, -0.18f, 0.06f, 0.09f, 0.64f)
    mb.rotatedBox(-0.20f, 0.03f, -0.36f, 0.065f, 0.12f, 0.42f, 0f, 0f, 15f)
    mb.rotatedBox(0.20f, 0.03f, -0.36f, 0.065f, 0.12f, 0.42f, 0f, 0f, -15f)
    return mb.build()
}

internal fun buildGrenadeMesh(): GlMesh {
    val mb = MeshBuilder()
    // Faceted infernal cluster orb with protruding diagonal detonation fins
    mb.frustum(0f, 0f, 0f, 0.28f, 0.20f, 0.36f, 8)
    mb.rotatedBox(0f, 0f, 0f, 0.62f, 0.16f, 0.16f, 0f, 0f, 45f)
    mb.rotatedBox(0f, 0f, 0f, 0.16f, 0.62f, 0.16f, 0f, 45f, 0f)
    mb.rotatedBox(0f, 0f, 0f, 0.16f, 0.16f, 0.62f, 45f, 0f, 0f)
    return mb.build()
}
