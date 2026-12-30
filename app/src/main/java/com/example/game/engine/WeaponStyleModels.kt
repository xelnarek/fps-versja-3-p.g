package com.example.game.engine

/**
 * Individual weapon and dagger-tier customization slots for retro color palettes
 * and particle trail effects.
 */
enum class WeaponStyleSlot(
    val shortLabel: String,
    val displayName: String,
    val previewWeapon: WeaponMode,
    val tierLevel: Int
) {
    DAGGER_T1("P1", "SZTYLETY POZ. 1", WeaponMode.DAGGERS, 1),
    DAGGER_T2("P2", "SZTYLETY POZ. 2", WeaponMode.DAGGERS, 2),
    DAGGER_T3("P3", "SZTYLETY POZ. 3", WeaponMode.DAGGERS, 3),
    DAGGER_T4("P4", "SZTYLETY POZ. 4", WeaponMode.DAGGERS, 4),
    VOID_LANCE("LANCA", "LANCA OTCHŁANI", WeaponMode.VOID_LANCE, 2),
    REAPER_SCYTHE("KOSA", "KOSA ŻNIWIARZA", WeaponMode.REAPER_SCYTHE, 3),
    GRENADE_LAUNCHER("GRAN.", "GRANATNIK OTCHŁANI", WeaponMode.GRENADE_LAUNCHER, 2),
    HOMING("SAM.", "SALWA SAMONAPR.", WeaponMode.DAGGERS, 4);

    companion object {
        fun forProjectile(weaponKind: WeaponMode, isHoming: Boolean, tier: Int): WeaponStyleSlot = when {
            isHoming -> HOMING
            weaponKind == WeaponMode.VOID_LANCE -> VOID_LANCE
            weaponKind == WeaponMode.REAPER_SCYTHE -> REAPER_SCYTHE
            weaponKind == WeaponMode.GRENADE_LAUNCHER -> GRENADE_LAUNCHER
            else -> forDaggerTier(tier)
        }

        fun forDaggerTier(tier: Int): WeaponStyleSlot = when {
            tier <= 1 -> DAGGER_T1
            tier == 2 -> DAGGER_T2
            tier == 3 -> DAGGER_T3
            else -> DAGGER_T4
        }
    }
}

enum class TrailStyle(val label: String) {
    NONE("WYŁ"),
    EMBERS("ISKRY"),
    RIBBON("WSTĘGA"),
    VORTEX("WIR"),
    SMOKE("DYM")
}

data class RetroPalettePreset(
    val id: String,
    val name: String,
    val r: Float,
    val g: Float,
    val b: Float
)

val RETRO_PALETTE_PRESETS: List<RetroPalettePreset> = listOf(
    RetroPalettePreset("EMBER", "ŻAR", 1.00f, 0.42f, 0.10f),
    RetroPalettePreset("CRT_AMBER", "BURSZT.", 1.00f, 0.72f, 0.14f),
    RetroPalettePreset("PHOSPHOR", "CRT ZIE.", 0.20f, 1.00f, 0.40f),
    RetroPalettePreset("CGA_MAG", "CGA MAG", 1.00f, 0.22f, 0.92f),
    RetroPalettePreset("SYNTH", "SYNTH", 0.64f, 0.24f, 1.00f),
    RetroPalettePreset("ICE_CYAN", "LÓD CYN", 0.18f, 0.92f, 1.00f),
    RetroPalettePreset("BLOOD", "KREW", 1.00f, 0.12f, 0.22f),
    RetroPalettePreset("SOLAR", "SOLAR", 1.00f, 0.92f, 0.42f)
)

data class WeaponSlotStyle(
    val useCustomColor: Boolean = false,
    val r: Float = 1.0f,
    val g: Float = 0.42f,
    val b: Float = 0.10f,
    val presetId: String = "DEFAULT",
    val trailStyle: TrailStyle = TrailStyle.EMBERS,
    val trailIntensity: Float = 0.65f
)

fun defaultStyleForSlot(slot: WeaponStyleSlot): WeaponSlotStyle = when (slot) {
    WeaponStyleSlot.DAGGER_T1 -> WeaponSlotStyle(
        useCustomColor = false, r = 0.95f, g = 0.62f, b = 0.22f,
        presetId = "DEFAULT", trailStyle = TrailStyle.EMBERS, trailIntensity = 0.55f
    )
    WeaponStyleSlot.DAGGER_T2 -> WeaponSlotStyle(
        useCustomColor = false, r = 1.00f, g = 0.34f, b = 0.06f,
        presetId = "DEFAULT", trailStyle = TrailStyle.EMBERS, trailIntensity = 0.68f
    )
    WeaponStyleSlot.DAGGER_T3 -> WeaponSlotStyle(
        useCustomColor = false, r = 1.00f, g = 0.14f, b = 0.16f,
        presetId = "DEFAULT", trailStyle = TrailStyle.RIBBON, trailIntensity = 0.75f
    )
    WeaponStyleSlot.DAGGER_T4 -> WeaponSlotStyle(
        useCustomColor = false, r = 1.00f, g = 0.84f, b = 0.96f,
        presetId = "DEFAULT", trailStyle = TrailStyle.VORTEX, trailIntensity = 0.85f
    )
    WeaponStyleSlot.VOID_LANCE -> WeaponSlotStyle(
        useCustomColor = false, r = 0.22f, g = 0.92f, b = 1.00f,
        presetId = "DEFAULT", trailStyle = TrailStyle.RIBBON, trailIntensity = 0.80f
    )
    WeaponStyleSlot.REAPER_SCYTHE -> WeaponSlotStyle(
        useCustomColor = false, r = 0.22f, g = 1.00f, b = 0.62f,
        presetId = "DEFAULT", trailStyle = TrailStyle.SMOKE, trailIntensity = 0.78f
    )
    WeaponStyleSlot.GRENADE_LAUNCHER -> WeaponSlotStyle(
        useCustomColor = false, r = 1.00f, g = 0.46f, b = 0.08f,
        presetId = "DEFAULT", trailStyle = TrailStyle.SMOKE, trailIntensity = 0.85f
    )
    WeaponStyleSlot.HOMING -> WeaponSlotStyle(
        useCustomColor = false, r = 0.82f, g = 0.32f, b = 1.00f,
        presetId = "DEFAULT", trailStyle = TrailStyle.VORTEX, trailIntensity = 0.88f
    )
}

fun defaultWeaponStyles(): Map<WeaponStyleSlot, WeaponSlotStyle> =
    WeaponStyleSlot.entries.associateWith { defaultStyleForSlot(it) }

/**
 * Resolves the effective RGB color for a slot into [outRgb] (zero allocations).
 * Custom slot colors override the equipped challenge skin; otherwise it falls back
 * gracefully to the skin/default weapon tier color.
 */
fun resolveWeaponSlotRgb(
    slot: WeaponStyleSlot,
    style: WeaponSlotStyle?,
    activeSkin: WeaponSkin,
    outRgb: FloatArray
) {
    if (style != null && style.useCustomColor) {
        outRgb[0] = style.r.coerceIn(0.05f, 1f)
        outRgb[1] = style.g.coerceIn(0.05f, 1f)
        outRgb[2] = style.b.coerceIn(0.05f, 1f)
        return
    }
    when (slot) {
        WeaponStyleSlot.VOID_LANCE -> {
            if (activeSkin == WeaponSkin.EMBER) {
                outRgb[0] = 0.22f; outRgb[1] = 0.92f; outRgb[2] = 1.00f
            } else {
                outRgb[0] = (activeSkin.r * 0.55f + 0.14f).coerceAtMost(1f)
                outRgb[1] = (activeSkin.g * 0.55f + 0.45f).coerceAtMost(1f)
                outRgb[2] = (activeSkin.b * 0.55f + 0.52f).coerceAtMost(1f)
            }
        }
        WeaponStyleSlot.REAPER_SCYTHE -> {
            if (activeSkin == WeaponSkin.EMBER) {
                outRgb[0] = 0.22f; outRgb[1] = 1.00f; outRgb[2] = 0.62f
            } else {
                outRgb[0] = (activeSkin.r * 0.55f + 0.12f).coerceAtMost(1f)
                outRgb[1] = (activeSkin.g * 0.55f + 0.52f).coerceAtMost(1f)
                outRgb[2] = (activeSkin.b * 0.55f + 0.28f).coerceAtMost(1f)
            }
        }
        WeaponStyleSlot.GRENADE_LAUNCHER -> {
            if (activeSkin == WeaponSkin.EMBER) {
                outRgb[0] = 1.00f; outRgb[1] = 0.46f; outRgb[2] = 0.08f
            } else {
                outRgb[0] = (activeSkin.r * 0.75f + 0.25f).coerceAtMost(1f)
                outRgb[1] = (activeSkin.g * 0.70f + 0.14f).coerceAtMost(1f)
                outRgb[2] = (activeSkin.b * 0.55f + 0.08f).coerceAtMost(1f)
            }
        }
        WeaponStyleSlot.HOMING -> {
            if (activeSkin == WeaponSkin.EMBER) {
                outRgb[0] = 0.85f; outRgb[1] = 0.28f; outRgb[2] = 1.00f
            } else {
                outRgb[0] = (activeSkin.r * 0.6f + 0.35f).coerceAtMost(1f)
                outRgb[1] = (activeSkin.g * 0.45f + 0.15f).coerceAtMost(1f)
                outRgb[2] = (activeSkin.b * 0.6f + 0.45f).coerceAtMost(1f)
            }
        }
        else -> {
            val tier = slot.tierLevel
            if (activeSkin == WeaponSkin.EMBER) {
                when (tier) {
                    1 -> { outRgb[0] = 0.95f; outRgb[1] = 0.62f; outRgb[2] = 0.22f }
                    2 -> { outRgb[0] = 1.00f; outRgb[1] = 0.34f; outRgb[2] = 0.06f }
                    3 -> { outRgb[0] = 1.00f; outRgb[1] = 0.14f; outRgb[2] = 0.16f }
                    else -> { outRgb[0] = 1.00f; outRgb[1] = 0.84f; outRgb[2] = 0.96f }
                }
            } else {
                val boost = ((tier - 1) * 0.08f).coerceAtMost(0.24f)
                outRgb[0] = (activeSkin.r + boost).coerceAtMost(1f)
                outRgb[1] = (activeSkin.g + boost).coerceAtMost(1f)
                outRgb[2] = (activeSkin.b + boost).coerceAtMost(1f)
            }
        }
    }
}

fun encodeWeaponStyles(styles: Map<WeaponStyleSlot, WeaponSlotStyle>): String {
    return WeaponStyleSlot.entries.joinToString(";") { slot ->
        val s = styles[slot] ?: defaultStyleForSlot(slot)
        val flag = if (s.useCustomColor) 1 else 0
        "${slot.name}|$flag|${s.r}|${s.g}|${s.b}|${s.presetId}|${s.trailStyle.name}|${s.trailIntensity}"
    }
}

fun decodeWeaponStyles(raw: String?): Map<WeaponStyleSlot, WeaponSlotStyle> {
    val result = defaultWeaponStyles().toMutableMap()
    if (raw.isNullOrBlank()) return result
    for (entry in raw.split(";")) {
        val p = entry.split("|")
        if (p.size < 8) continue
        val slot = WeaponStyleSlot.entries.firstOrNull { it.name == p[0] } ?: continue
        val useCustom = p[1] == "1"
        val r = (p[2].toFloatOrNull() ?: result[slot]!!.r).coerceIn(0.05f, 1f)
        val g = (p[3].toFloatOrNull() ?: result[slot]!!.g).coerceIn(0.05f, 1f)
        val b = (p[4].toFloatOrNull() ?: result[slot]!!.b).coerceIn(0.05f, 1f)
        val presetId = p[5].ifBlank { "DEFAULT" }
        val trail = TrailStyle.entries.firstOrNull { it.name == p[6] } ?: result[slot]!!.trailStyle
        val intensity = (p[7].toFloatOrNull() ?: result[slot]!!.trailIntensity).coerceIn(0.3f, 1f)
        result[slot] = WeaponSlotStyle(useCustom, r, g, b, presetId, trail, intensity)
    }
    return result
}
