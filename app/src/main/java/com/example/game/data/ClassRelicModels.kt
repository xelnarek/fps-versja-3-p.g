package com.example.game.data

import com.example.game.engine.WeaponMode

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
    val accentHex: Long
) {
    SHADOW_HUNTER(
        label = "ŁOWCA CIENI",
        shortLabel = "ŁOWCA",
        desc = "Start: Sztylety · +12% prędkości ruchu i wzmocniony Kill-Dash po zabójstwie.",
        startingWeapon = WeaponMode.DAGGERS,
        hpBonus = 0,
        speedBonus = 0.12f,
        aoeDmgBonus = 0f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0.35f,
        lifestealOnMelee = 0,
        accentHex = 0xFF33E2FF
    ),
    PYROMANCER(
        label = "PIROMANTA",
        shortLabel = "PIRO",
        desc = "Start: Granatnik · +22% obrażeń wybuchowych beczek i granatów kasetowych.",
        startingWeapon = WeaponMode.GRENADE_LAUNCHER,
        hpBonus = 10,
        speedBonus = 0f,
        aoeDmgBonus = 0.22f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0f,
        lifestealOnMelee = 0,
        accentHex = 0xFFFF6D24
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
        accentHex = 0xFFB86BFF
    ),
    REAPER_KNIGHT(
        label = "ŻNIWIARZ",
        shortLabel = "ŻNIW.",
        desc = "Start: Kosa · +35 PŻ oraz leczenie (+2 PŻ) przy fali podwójnego skoku i cięciu.",
        startingWeapon = WeaponMode.REAPER_SCYTHE,
        hpBonus = 35,
        speedBonus = 0f,
        aoeDmgBonus = 0.08f,
        critDmgBonus = 0f,
        startingWards = 0,
        killDashBonus = 0f,
        lifestealOnMelee = 2,
        accentHex = 0xFFFF3655
    )
}

enum class RelicNode(
    val tier: Int,
    val title: String,
    val desc: String,
    val costGems: Int,
    val parentId: String? = null,
    val accentHex: Long
) {
    HUNTER_EYE(
        tier = 1,
        title = "Oko Łowcy",
        desc = "+15% obrażeń i silniejszy zasięg wykrywania słabych punktów.",
        costGems = 20,
        parentId = null,
        accentHex = 0xFFFFCC33
    ),
    EMBER_HEART(
        tier = 1,
        title = "Serce Żaru",
        desc = "+20 maks. PŻ i +25% obrażeń wybuchów beczek.",
        costGems = 20,
        parentId = null,
        accentHex = 0xFFFF6622
    ),
    MOMENTUM_RUNE(
        tier = 2,
        title = "Runa Pędu",
        desc = "+10% szybkości i dłuższy Kill-Dash po każdym zabójstwie.",
        costGems = 40,
        parentId = "HUNTER_EYE",
        accentHex = 0xFF33E2FF
    ),
    BLOOD_CHALICE(
        tier = 2,
        title = "Kielich Krwi",
        desc = "Podwójny skok z falą energii leczy +2 PŻ i ma szerszy promień.",
        costGems = 40,
        parentId = "EMBER_HEART",
        accentHex = 0xFFFF3366
    ),
    DOOM_SIGIL(
        tier = 3,
        title = "Pieczęć Zagłady",
        desc = "Ewolucja broni wymaga 2 zabójstwa mniej i zadaje +15% obrażeń.",
        costGems = 70,
        parentId = "MOMENTUM_RUNE",
        accentHex = 0xFFB86BFF
    ),
    ABYSS_CROWN(
        tier = 3,
        title = "Korona Otchłani",
        desc = "+1 startowa Tarcza oraz +20% więcej klejnotów na koniec biegu.",
        costGems = 70,
        parentId = "BLOOD_CHALICE",
        accentHex = 0xFFFFD84A
    );

    fun isUnlockedOrReady(unlockedSet: Set<String>): Boolean {
        val p = parentId ?: return true
        return p in unlockedSet
    }
}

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

fun decodeRelicSet(raw: String?): Set<String> =
    decodeStringSet(raw).filter { token -> RelicNode.entries.any { it.name == token } }.toSet()
