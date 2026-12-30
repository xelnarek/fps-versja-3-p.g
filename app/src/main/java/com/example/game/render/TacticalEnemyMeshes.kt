package com.example.game.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun buildKamikazeMesh(): GlMesh {
    val mb = MeshBuilder()
    // Volatile jagged bomb-skull core
    mb.box(0f, 0f, 0f, 0.88f, 0.88f, 0.88f)
    mb.box(0f, 0f, 0f, 1.18f, 0.56f, 0.56f)
    mb.box(0f, 0f, 0f, 0.56f, 1.18f, 0.56f)
    mb.box(0f, 0f, 0f, 0.56f, 0.56f, 1.18f)
    // Detonator top horns & protruding spikes
    mb.box(0f, 0.72f, 0f, 0.24f, 0.42f, 0.24f)
    mb.box(-0.58f, 0.34f, 0f, 0.34f, 0.22f, 0.22f)
    mb.box(0.58f, 0.34f, 0f, 0.34f, 0.22f, 0.22f)
    return mb.build()
}

internal fun buildKnightBodyMesh(): GlMesh {
    val mb = MeshBuilder()
    // Heavy armored obsidian knight torso + greaves + horned helm
    mb.box(0f, 0.05f, 0f, 1.15f, 1.38f, 0.92f)
    mb.box(-0.34f, -0.82f, 0f, 0.38f, 0.58f, 0.44f)
    mb.box(0.34f, -0.82f, 0f, 0.38f, 0.58f, 0.44f)
    // Shoulder pauldrons
    mb.box(-0.76f, 0.46f, 0f, 0.44f, 0.54f, 0.68f)
    mb.box(0.76f, 0.46f, 0f, 0.44f, 0.54f, 0.68f)
    // Great helm + crest horns
    mb.box(0f, 0.94f, 0.04f, 0.64f, 0.62f, 0.66f)
    mb.box(-0.34f, 1.34f, 0f, 0.16f, 0.42f, 0.20f)
    mb.box(0.34f, 1.34f, 0f, 0.16f, 0.42f, 0.20f)
    // Back crystal cradle bracket (-Z)
    mb.box(0f, 0.34f, -0.58f, 0.48f, 0.48f, 0.24f)
    return mb.build()
}

internal fun buildKnightShieldMesh(): GlMesh {
    val mb = MeshBuilder()
    // Towering front shield slab (+Z) so frontal immunity is immediately legible
    mb.box(0f, 0.02f, 0.68f, 1.48f, 1.78f, 0.22f)
    // Horizontal & vertical steel ribs
    mb.box(0f, 0.10f, 0.80f, 1.56f, 0.22f, 0.12f)
    mb.box(0f, 0.02f, 0.80f, 0.24f, 1.84f, 0.12f)
    // Top crenellated shield horns
    mb.box(-0.56f, 0.98f, 0.68f, 0.28f, 0.26f, 0.22f)
    mb.box(0.56f, 0.98f, 0.68f, 0.28f, 0.26f, 0.22f)
    return mb.build()
}

internal fun buildLeaperMesh(): GlMesh {
    val mb = MeshBuilder()
    // Low crouched predator torso + snapped jaw forward (+Z)
    mb.box(0f, 0f, 0f, 0.86f, 0.52f, 1.12f)
    mb.box(0f, 0.16f, 0.64f, 0.58f, 0.42f, 0.52f)
    // Swept dorsal shadow blades
    mb.box(-0.36f, 0.34f, -0.34f, 0.16f, 0.48f, 0.52f)
    mb.box(0.36f, 0.34f, -0.34f, 0.16f, 0.48f, 0.52f)
    // Four splayed stalker limbs
    mb.box(-0.62f, -0.26f, 0.38f, 0.28f, 0.44f, 0.28f)
    mb.box(0.62f, -0.26f, 0.38f, 0.28f, 0.44f, 0.28f)
    mb.box(-0.64f, -0.26f, -0.38f, 0.28f, 0.44f, 0.30f)
    mb.box(0.64f, -0.26f, -0.38f, 0.28f, 0.44f, 0.30f)
    return mb.build()
}

internal fun buildNecroMesh(): GlMesh {
    val mb = MeshBuilder()
    // Floating tattered acolyte shroud + tall mitered hood + ritual staff (+X)
    mb.box(0f, -0.42f, 0f, 0.84f, 1.56f, 0.84f)
    mb.box(0f, 0.52f, 0f, 0.68f, 0.62f, 0.68f)
    // Tall pointed necromancer crown hood
    mb.box(0f, 1.06f, -0.04f, 0.42f, 0.58f, 0.46f)
    mb.box(-0.28f, 1.24f, 0f, 0.14f, 0.42f, 0.14f)
    mb.box(0.28f, 1.24f, 0f, 0.14f, 0.42f, 0.14f)
    // Outstretched arms & ritual ward staff
    mb.box(-0.58f, 0.14f, 0.24f, 0.24f, 0.22f, 0.52f)
    mb.box(0.64f, 0.12f, 0.26f, 0.14f, 1.75f, 0.14f)
    mb.box(0.64f, 1.08f, 0.26f, 0.34f, 0.34f, 0.34f)
    return mb.build()
}

internal fun buildBossBodyMesh(): GlMesh {
    val mb = MeshBuilder()
    // Towering boss monolith torso + horned mask + dual wing-spires
    mb.box(0f, 0.15f, 0f, 2.05f, 2.35f, 1.75f)
    mb.box(0f, 1.58f, 0.12f, 1.12f, 0.92f, 1.12f)
    // Crown horns
    mb.box(-0.62f, 2.28f, 0.08f, 0.28f, 0.84f, 0.28f)
    mb.box(0.62f, 2.28f, 0.08f, 0.28f, 0.84f, 0.28f)
    mb.box(0f, 2.38f, -0.10f, 0.30f, 0.94f, 0.32f)
    // Armored wing-pauldrons
    mb.box(-1.55f, 0.72f, -0.22f, 0.95f, 1.55f, 0.65f)
    mb.box(1.55f, 0.72f, -0.22f, 0.95f, 1.55f, 0.65f)
    // Lower floating tail-tusk cluster
    mb.box(0f, -1.32f, 0f, 1.18f, 0.82f, 1.05f)
    mb.box(0f, -1.96f, 0f, 0.56f, 0.68f, 0.56f)
    return mb.build()
}

internal fun buildBossCrownMesh(): GlMesh {
    val mb = MeshBuilder()
    val segs = 8
    val radius = 1.95f
    for (i in 0 until segs) {
        val a = (i.toFloat() / segs) * (2f * PI.toFloat())
        val sx = cos(a) * radius
        val sz = sin(a) * radius
        mb.box(sx, 0f, sz, 0.34f, 0.78f, 0.34f)
    }
    return mb.build()
}

internal fun buildGolemBodyMesh(): GlMesh {
    val mb = MeshBuilder()
    // Massive runic monolith torso with shoulder pylons and heavy pillar legs
    mb.box(0f, 0.25f, 0f, 1.85f, 1.95f, 1.42f)
    mb.box(-0.56f, -1.05f, 0f, 0.58f, 0.92f, 0.64f)
    mb.box(0.56f, -1.05f, 0f, 0.58f, 0.92f, 0.64f)
    // Heavy runic shoulder bastions
    mb.box(-1.26f, 0.85f, 0f, 0.76f, 0.95f, 0.96f)
    mb.box(1.26f, 0.85f, 0f, 0.76f, 0.95f, 0.96f)
    // Massive stone gauntlet fists
    mb.box(-1.38f, -0.22f, 0.38f, 0.62f, 1.05f, 0.68f)
    mb.box(1.38f, -0.22f, 0.38f, 0.62f, 1.05f, 0.68f)
    // Sunken rune head slab
    mb.box(0f, 1.48f, 0.14f, 0.82f, 0.62f, 0.78f)
    mb.box(-0.42f, 1.82f, 0.08f, 0.22f, 0.36f, 0.22f)
    mb.box(0.42f, 1.82f, 0.08f, 0.22f, 0.36f, 0.22f)
    return mb.build()
}

internal fun buildGolemSlabMesh(): GlMesh {
    val mb = MeshBuilder()
    // Orbiting carved stone shield slabs with central glowing rune strip
    mb.box(0f, 0f, 0f, 0.88f, 1.42f, 0.26f)
    mb.box(0f, 0.82f, 0f, 0.48f, 0.26f, 0.22f)
    mb.box(0f, -0.82f, 0f, 0.48f, 0.26f, 0.22f)
    return mb.build()
}

internal fun buildArchonMesh(): GlMesh {
    val mb = MeshBuilder()
    // Sleek hovering crystalline seraph-archon torso & swept prism wings
    mb.box(0f, 0.05f, 0f, 0.74f, 1.45f, 0.68f)
    mb.box(0f, 1.02f, 0.04f, 0.56f, 0.58f, 0.58f)
    // Tall angled focus crest
    mb.box(0f, 1.56f, -0.06f, 0.22f, 0.64f, 0.32f)
    // Swept angular twin wings (left & right)
    mb.box(-1.05f, 0.48f, -0.22f, 1.15f, 0.28f, 0.18f)
    mb.box(-1.72f, 0.82f, -0.34f, 0.78f, 0.22f, 0.16f)
    mb.box(-0.96f, 0.08f, -0.24f, 0.88f, 0.20f, 0.16f)
    mb.box(1.05f, 0.48f, -0.22f, 1.15f, 0.28f, 0.18f)
    mb.box(1.72f, 0.82f, -0.34f, 0.78f, 0.22f, 0.16f)
    mb.box(0.96f, 0.08f, -0.24f, 0.88f, 0.20f, 0.16f)
    // Forward twin emitter prongs framing the eye core (+Z)
    mb.box(-0.32f, 0.22f, 0.64f, 0.14f, 0.14f, 0.76f)
    mb.box(0.32f, 0.22f, 0.64f, 0.14f, 0.14f, 0.76f)
    return mb.build()
}

internal fun buildGrenadeLauncherMesh(): GlMesh {
    val mb = MeshBuilder()
    // Chunky infernal rotary drum cannon pointing along -Z
    mb.box(0f, 0f, 0.20f, 0.22f, 0.24f, 0.48f) // receiver
    mb.box(0f, 0.02f, -0.06f, 0.34f, 0.34f, 0.28f) // rotary drum chamber
    mb.box(0f, 0.04f, -0.44f, 0.18f, 0.18f, 0.54f) // heavy barrel
    mb.box(0f, 0.04f, -0.72f, 0.24f, 0.24f, 0.10f) // flared muzzle ring
    // Top iron sight rail & side glowing heat fins
    mb.box(0f, 0.20f, -0.18f, 0.06f, 0.08f, 0.58f)
    mb.box(-0.18f, 0.02f, -0.38f, 0.06f, 0.10f, 0.36f)
    mb.box(0.18f, 0.02f, -0.38f, 0.06f, 0.10f, 0.36f)
    return mb.build()
}

internal fun buildGrenadeMesh(): GlMesh {
    val mb = MeshBuilder()
    // Faceted infernal cluster orb with protruding detonation ribs
    mb.box(0f, 0f, 0f, 0.44f, 0.44f, 0.44f)
    mb.box(0f, 0f, 0f, 0.58f, 0.22f, 0.22f)
    mb.box(0f, 0f, 0f, 0.22f, 0.58f, 0.22f)
    mb.box(0f, 0f, 0f, 0.22f, 0.22f, 0.58f)
    return mb.build()
}

