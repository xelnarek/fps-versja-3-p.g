package com.example.game.data

import com.example.game.engine.WeaponMode

enum class RelicBranch(
    val label: String,
    val accentHex: Long
) {
    FURIA("FURIA", 0xFFFF6D24),
    BASTION("BASTION", 0xFFE61C24),
    OTCHLAN("OTCHŁAŃ", 0xFF33E2FF),
    APEX("SZCZYT", 0xFFF5B731)
}

enum class HeroClass(
    val label: String,
    val shortLabel: String,
    val desc: String,
    val startingWeapon: WeaponMode,
    val hpBonus: Int,
    val speedBonus: Float,
    val aoeDmgBonus: Float,
    val critDmgBonus: Float,
    val startingWards: Int,
    val killDashBonus: Float,
    val lifestealOnMelee: Int,
    val accentHex: Long,
    val unlockCostGems: Int = 0,
    val unlockAchievementId: String? = null,
    val unlockAchievementLabel: String? = null,
    val resonanceRelicId: String,
    val resonanceTitle: String,
    val resonanceDesc: String
) {
    SHADOW_HUNTER(
        label = "ŁOWCA CIENI",
        shortLabel = "ŁOWCA",
        desc = "Start: Sztylety · +12% prędkości ruchu i silniejszy Kill-Dash po zabójstwie.",
        startingWeapon = WeaponMode.DAGGERS,
        hpBonus = 0,
        speedBonus = 0.12f,
        aoeDmgBonus = 0f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0.35f,
        lifestealOnMelee = 0,
        accentHex = 0xFF33E2FF,
        unlockCostGems = 0,
        unlockAchievementId = null,
        unlockAchievementLabel = null,
        resonanceRelicId = "MOMENTUM_RUNE",
        resonanceTitle = "Błysk Cienia",
        resonanceDesc = "Kill-Dash odnawia 25% cooldownu Chrono-Dodge."
    ),
    PYROMANCER(
        label = "PIROMANTA",
        shortLabel = "PIRO",
        desc = "Start: Granatnik · +22% obrażeń wybuchów granatów i beczek magmy.",
        startingWeapon = WeaponMode.GRENADE_LAUNCHER,
        hpBonus = 10,
        speedBonus = 0f,
        aoeDmgBonus = 0.22f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0f,
        lifestealOnMelee = 0,
        accentHex = 0xFFFF6D24,
        unlockCostGems = 45,
        unlockAchievementId = "FIRST_BLOOD",
        unlockAchievementLabel = "Pierwszy Zryw",
        resonanceRelicId = "ASH_WRATH",
        resonanceTitle = "Piec Otchłani",
        resonanceDesc = "Wybuchy beczek magmy zostawiają falę ognia."
    ),
    VOID_INQUISITOR(
        label = "INKWIZYTOR",
        shortLabel = "INKW.",
        desc = "Start: Lanca Otchłani · +20% obrażeń krytycznych i +1 startowa Tarcza.",
        startingWeapon = WeaponMode.VOID_LANCE,
        hpBonus = 0,
        speedBonus = 0.04f,
        aoeDmgBonus = 0f,
        critDmgBonus = 0.20f,
        startingWards = 1,
        killDashBonus = 0f,
        lifestealOnMelee = 0,
        accentHex = 0xFFB86BFF,
        unlockCostGems = 65,
        unlockAchievementId = "BOSS_SLAYER",
        unlockAchievementLabel = "Łamacz Koron",
        resonanceRelicId = "CRIT_BLADE",
        resonanceTitle = "Wyrok Światła",
        resonanceDesc = "Trafienia Lancą przebijają dodatkowy cel."
    ),
    REAPER_KNIGHT(
        label = "ŻNIWIARZ",
        shortLabel = "ŻNIW.",
        desc = "Start: Kosa · +35 PŻ oraz leczenie (+2 PŻ) przy fali 2× skoku i cięciu.",
        startingWeapon = WeaponMode.REAPER_SCYTHE,
        hpBonus = 35,
        speedBonus = 0f,
        aoeDmgBonus = 0.08f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0f,
        lifestealOnMelee = 2,
        accentHex = 0xFFFF3655,
        unlockCostGems = 80,
        unlockAchievementId = "SLAYER_200",
        unlockAchievementLabel = "Żniwiarz Otchłani",
        resonanceRelicId = "BLOOD_CHALICE",
        resonanceTitle = "Krwawe Żniwo",
        resonanceDesc = "Podwójny skok zwiększa promień fali i leczy +3 PŻ."
    ),
    NECROMANCER(
        label = "NEKROMANTA",
        shortLabel = "NEKRO",
        desc = "Start: Lanca · Co 5. zabójstwo wyzwala falę dusz niszczącą pociski (+1 Tarcza co 25 zabójstw).",
        startingWeapon = WeaponMode.VOID_LANCE,
        hpBonus = 15,
        speedBonus = 0.02f,
        aoeDmgBonus = 0.10f,
        critDmgBonus = 0.08f,
        startingWards = 1,
        killDashBonus = 0f,
        lifestealOnMelee = 0,
        accentHex = 0xFF9C4DFF,
        unlockCostGems = 110,
        unlockAchievementId = "EVO_MASTER",
        unlockAchievementLabel = "Mistrz Arsenału",
        resonanceRelicId = "EVO_BRAND",
        resonanceTitle = "Pakt Zjawy",
        resonanceDesc = "Fala dusz ładuje ewolucję broni przy każdym wyzwoleniu."
    ),
    ALCHEMIST(
        label = "ALCHEMIK",
        shortLabel = "ALCH.",
        desc = "Start: Granatnik · Wybuchy spowalniają wrogów mrozem, kryształy dają +1 klejnot, szybsze beczki.",
        startingWeapon = WeaponMode.GRENADE_LAUNCHER,
        hpBonus = 20,
        speedBonus = 0.06f,
        aoeDmgBonus = 0.15f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0.12f,
        lifestealOnMelee = 0,
        accentHex = 0xFF4BFF8C,
        unlockCostGems = 110,
        unlockAchievementId = "SYNERGY_SPARK",
        unlockAchievementLabel = "Iskra Synergii",
        resonanceRelicId = "ABYSS_CROWN",
        resonanceTitle = "Eliksir Chaosu",
        resonanceDesc = "Kryształ mocy daje naraz przyspieszenie i mroźne spowolnienie wrogów."
    );

    val isUnlockedByDefault: Boolean
        get() = unlockCostGems <= 0 && unlockAchievementId == null

    fun canUnlockViaAchievement(unlockedAchievements: Set<String>): Boolean =
        unlockAchievementId != null && unlockAchievementId in unlockedAchievements
}

enum class RelicNode(
    val branch: RelicBranch,
    val tier: Int,
    val col: Int,
    val shortCode: String,
    val title: String,
    val baseDesc: String,
    val levelCosts: IntArray,
    val parentIds: List<String> = emptyList(),
    val requiresAnyParentMaxed: Boolean = false
) {
    // --- Gałąź FURIA (col = 0) ---
    HUNTER_EYE(
        branch = RelicBranch.FURIA,
        tier = 0,
        col = 0,
        shortCode = "OKO",
        title = "Oko Łowcy",
        baseDesc = "+%d%% obrażeń każdej broni.",
        levelCosts = intArrayOf(15, 30, 55),
        parentIds = emptyList()
    ),
    CRIT_BLADE(
        branch = RelicBranch.FURIA,
        tier = 1,
        col = 0,
        shortCode = "KRY",
        title = "Ostrze Krytyka",
        baseDesc = "+%d%% obrażeń krytycznych i Lancy Otchłani.",
        levelCosts = intArrayOf(25, 45, 75),
        parentIds = listOf("HUNTER_EYE")
    ),
    ASH_WRATH(
        branch = RelicBranch.FURIA,
        tier = 2,
        col = 0,
        shortCode = "GNI",
        title = "Gniew Popiołów",
        baseDesc = "+%d%% obrażeń wybuchów granatów i fali 2× skoku.",
        levelCosts = intArrayOf(35, 60, 95),
        parentIds = listOf("CRIT_BLADE")
    ),
    BARREL_FURY(
        branch = RelicBranch.FURIA,
        tier = 3,
        col = 0,
        shortCode = "BEC",
        title = "Furia Beczki",
        baseDesc = "+%d%% promienia wybuchów beczek i szybszy respawn.",
        levelCosts = intArrayOf(40, 70, 110),
        parentIds = listOf("ASH_WRATH")
    ),

    // --- Gałąź BASTION (col = 1) ---
    EMBER_HEART(
        branch = RelicBranch.BASTION,
        tier = 0,
        col = 1,
        shortCode = "SER",
        title = "Serce Żaru",
        baseDesc = "+%d maks. PŻ na start biegu.",
        levelCosts = intArrayOf(15, 30, 55),
        parentIds = emptyList()
    ),
    BLOOD_CHALICE(
        branch = RelicBranch.BASTION,
        tier = 1,
        col = 1,
        shortCode = "KIE",
        title = "Kielich Krwi",
        baseDesc = "Podwójny skok leczy +%d PŻ i powiększa falę energii.",
        levelCosts = intArrayOf(25, 45, 75),
        parentIds = listOf("EMBER_HEART")
    ),
    SOUL_AEGIS(
        branch = RelicBranch.BASTION,
        tier = 2,
        col = 1,
        shortCode = "EGI",
        title = "Egida Dusz",
        baseDesc = "+%d startowa Tarcza i redukcja obrażeń od lawy.",
        levelCosts = intArrayOf(35, 60, 95),
        parentIds = listOf("BLOOD_CHALICE")
    ),

    // --- Gałąź OTCHŁAŃ (col = 2) ---
    MOMENTUM_RUNE(
        branch = RelicBranch.OTCHLAN,
        tier = 0,
        col = 2,
        shortCode = "PĘD",
        title = "Runa Pędu",
        baseDesc = "+%d%% szybkości ruchu i mocniejszy Kill-Dash.",
        levelCosts = intArrayOf(15, 30, 55),
        parentIds = emptyList()
    ),
    VOID_CLOCK(
        branch = RelicBranch.OTCHLAN,
        tier = 1,
        col = 2,
        shortCode = "ZEG",
        title = "Zegar Próżni",
        baseDesc = "Chrono-Dodge trwa dłużej i ma krótszy cooldown (-%d%%).",
        levelCosts = intArrayOf(25, 45, 75),
        parentIds = listOf("MOMENTUM_RUNE")
    ),
    ABYSS_CROWN(
        branch = RelicBranch.OTCHLAN,
        tier = 2,
        col = 2,
        shortCode = "KOR",
        title = "Korona Otchłani",
        baseDesc = "+%d%% klejnotów na koniec biegu i większy magnes.",
        levelCosts = intArrayOf(35, 60, 95),
        parentIds = listOf("VOID_CLOCK")
    ),
    EVO_BRAND(
        branch = RelicBranch.OTCHLAN,
        tier = 3,
        col = 2,
        shortCode = "EWO",
        title = "Piętno Ewolucji",
        baseDesc = "Ewolucja broni wymaga -%d zabójstw mniej.",
        levelCosts = intArrayOf(40, 70, 110),
        parentIds = listOf("ABYSS_CROWN")
    ),

    // --- Węzeł Szczytowy APEX (tier = 4, col = 1) ---
    DOOM_SIGIL(
        branch = RelicBranch.APEX,
        tier = 4,
        col = 1,
        shortCode = "ZAG",
        title = "Pieczęć Zagłady",
        baseDesc = "+%d%% obrażeń wyewoluowanej broni i szybsza ewolucja.",
        levelCosts = intArrayOf(60, 100, 150),
        parentIds = listOf("BARREL_FURY", "SOUL_AEGIS", "EVO_BRAND"),
        requiresAnyParentMaxed = true
    );

    val maxLevel: Int get() = levelCosts.size
    val accentHex: Long get() = branch.accentHex

    fun costForNextLevel(currentLevel: Int): Int? =
        if (currentLevel in 0 until maxLevel) levelCosts[currentLevel] else null

    fun totalSpentForLevel(level: Int): Int {
        var sum = 0
        for (i in 0 until level.coerceIn(0, maxLevel)) {
            sum += levelCosts[i]
        }
        return sum
    }

    fun statValueForLevel(level: Int): Int {
        val lv = level.coerceIn(0, maxLevel)
        if (lv == 0) return 0
        return when (this) {
            HUNTER_EYE -> lv * 10
            CRIT_BLADE -> lv * 12
            ASH_WRATH -> lv * 20
            BARREL_FURY -> lv * 20
            EMBER_HEART -> lv * 20
            BLOOD_CHALICE -> lv * 2
            SOUL_AEGIS -> if (lv >= 3) 2 else 1
            MOMENTUM_RUNE -> lv * 8
            VOID_CLOCK -> lv * 12
            ABYSS_CROWN -> lv * 15
            EVO_BRAND -> lv
            DOOM_SIGIL -> lv * 12
        }
    }

    fun descForLevel(level: Int): String {
        val targetLv = level.coerceIn(1, maxLevel)
        return String.format(baseDesc, statValueForLevel(targetLv))
    }

    fun isReadyToUnlock(relicLevels: Map<String, Int>): Boolean {
        if (parentIds.isEmpty()) return true
        return if (requiresAnyParentMaxed) {
            parentIds.any { (relicLevels[it] ?: 0) >= 3 }
        } else {
            parentIds.all { (relicLevels[it] ?: 0) >= 1 }
        }
    }

    companion object {
        fun byId(id: String): RelicNode? = entries.firstOrNull { it.name == id }

        fun totalRefundGems(relicLevels: Map<String, Int>): Int {
            var total = 0
            for (node in entries) {
                total += node.totalSpentForLevel(relicLevels[node.name] ?: 0)
            }
            return total
        }
    }
}

data class BuildPreset(
    val slotIndex: Int,
    val label: String,
    val suggestedMode: GameMode,
    val heroClassName: String = HeroClass.SHADOW_HUNTER.name,
    val equippedRelicIds: Set<String> = emptySet()
)

fun defaultBuildPresets(): List<BuildPreset> = listOf(
    BuildPreset(0, "PRZETRWANIE", GameMode.SURVIVAL, HeroClass.SHADOW_HUNTER.name, emptySet()),
    BuildPreset(1, "BOSS RUSH", GameMode.BOSS_RUSH, HeroClass.SHADOW_HUNTER.name, emptySet()),
    BuildPreset(2, "WYZWANIE DNIA", GameMode.DAILY, HeroClass.SHADOW_HUNTER.name, emptySet())
)

data class ActiveRelicBadge(
    val id: String,
    val shortCode: String,
    val level: Int,
    val branchHex: Long,
    val isResonant: Boolean
)

data class RadarBlip(
    val normX: Float, // -1..1 relative to player right vector
    val normZ: Float, // -1..1 relative to player forward vector (negative = ahead)
    val kind: Int     // 0=enemy, 1=boss, 2=gem, 3=barrel, 4=crystal, 5=jumpPad
)

data class LiveToast(
    val id: Long,
    val title: String,
    val subtitle: String,
    val accentHex: Long,
    val isAchievement: Boolean = false
)

fun decodeHeroClass(raw: String?): HeroClass =
    HeroClass.entries.firstOrNull { it.name == raw } ?: HeroClass.SHADOW_HUNTER

fun decodeHeroClassSet(raw: String?): Set<String> {
    val parsed = decodeStringSet(raw)
        .filter { token -> HeroClass.entries.any { it.name == token } }
        .toMutableSet()
    parsed.add(HeroClass.SHADOW_HUNTER.name)
    return parsed
}

fun decodeRelicSet(raw: String?): Set<String> =
    decodeStringSet(raw).filter { token -> RelicNode.entries.any { it.name == token } }.toSet()

fun decodeRelicLevels(raw: String?, legacyUnlocked: Set<String>): Map<String, Int> {
    val map = LinkedHashMap<String, Int>()
    if (!raw.isNullOrBlank()) {
        for (entry in raw.split(",")) {
            val parts = entry.split(":")
            if (parts.size == 2) {
                val id = parts[0].trim()
                val lv = parts[1].trim().toIntOrNull() ?: 0
                val node = RelicNode.byId(id)
                if (node != null && lv > 0) {
                    map[id] = lv.coerceIn(1, node.maxLevel)
                }
            }
        }
    }
    // Backwards compatibility: migrate old unlocked-only relics as level 1
    for (legacyId in legacyUnlocked) {
        if (legacyId !in map && RelicNode.byId(legacyId) != null) {
            map[legacyId] = 1
        }
    }
    return map
}

fun encodeRelicLevels(levels: Map<String, Int>): String =
    levels.entries
        .filter { it.value > 0 && RelicNode.byId(it.key) != null }
        .joinToString(",") { "${it.key}:${it.value}" }

fun decodeBuildPresets(raw: String?): List<BuildPreset> {
    val defaults = defaultBuildPresets().toMutableList()
    if (raw.isNullOrBlank()) return defaults
    for (entry in raw.split(";")) {
        val parts = entry.split("|")
        if (parts.size >= 3) {
            val idx = parts[0].toIntOrNull() ?: continue
            if (idx !in 0..2) continue
            val hc = decodeHeroClass(parts[1])
            val relics = decodeRelicSet(parts[2]).take(3).toSet()
            defaults[idx] = defaults[idx].copy(heroClassName = hc.name, equippedRelicIds = relics)
        }
    }
    return defaults
}

fun encodeBuildPresets(presets: List<BuildPreset>): String =
    presets.joinToString(";") { p ->
        "${p.slotIndex}|${p.heroClassName}|${encodeStringSet(p.equippedRelicIds)}"
    }

fun romanLevel(level: Int): String = when (level) {
    1 -> "I"
    2 -> "II"
    3 -> "III"
    else -> "$level"
}
