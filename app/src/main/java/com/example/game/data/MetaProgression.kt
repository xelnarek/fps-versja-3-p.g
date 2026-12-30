package com.example.game.data

/**
 * Permanent upgrades purchased with Blood Gems collected across runs.
 */
enum class MetaUpgrade(
    val title: String,
    val desc: String,
    val bonusPerLevelLabel: String,
    val maxLevel: Int,
    val costs: List<Int>
) {
    BLOOD_VITALITY(
        title = "WITALNOŚĆ KRWI",
        desc = "Trwale zwiększa maksymalne punkty zdrowia (PŻ) w każdym podejściu.",
        bonusPerLevelLabel = "+25 Maks. PŻ / poz.",
        maxLevel = 5,
        costs = listOf(20, 45, 80, 125, 185)
    ),
    DAGGER_FORGE(
        title = "KUŹNIA SZTYLETÓW",
        desc = "Trwale zwiększa obrażenia sztyletów, lancy, kosy i samonaprowadzania.",
        bonusPerLevelLabel = "+10% obrażeń / poz.",
        maxLevel = 5,
        costs = listOf(25, 50, 85, 130, 190)
    ),
    HASTE_RUNES(
        title = "RUNY SZYBKOŚCI",
        desc = "Trwale zwiększa szybkość ruchu po arenie oraz wysokość skoku.",
        bonusPerLevelLabel = "+7% szybkości / poz.",
        maxLevel = 5,
        costs = listOf(20, 45, 75, 115, 170)
    ),
    BLOOD_SIPHON(
        title = "SYFON KRWI",
        desc = "Wzmacnia zasięg i moc przyciągania klejnotów krwi.",
        bonusPerLevelLabel = "+15% magnesu / poz.",
        maxLevel = 5,
        costs = listOf(20, 40, 70, 105, 155)
    ),
    SOUL_WARD(
        title = "PANCERZ DUSZY",
        desc = "Rozpoczynasz każde podejście z dodatkową tarczą ochrony.",
        bonusPerLevelLabel = "+1 tarcza startowa / poz.",
        maxLevel = 3,
        costs = listOf(60, 140, 260)
    ),
    ARCANE_START(
        title = "DZIEDZICTWO ŻARU",
        desc = "Dodaje początkowe klejnoty na starcie gry, przyspieszając awans broni.",
        bonusPerLevelLabel = "+4 klejnoty startowe / poz.",
        maxLevel = 4,
        costs = listOf(30, 65, 110, 175)
    ),
    NECRO_BLAST(
        title = "NEKRO-WYBUCH",
        desc = "Pokonani wrogowie eksplodują falą energii raniącą pobliskie cele.",
        bonusPerLevelLabel = "+25% obrażeń i zasięgu fali / poz.",
        maxLevel = 4,
        costs = listOf(45, 95, 165, 250)
    ),
    BLOOD_TIDE(
        title = "KRWAWY PRZYPŁYW",
        desc = "Seria zabójstw lub Chrono-Dodge uruchamia przypływ szybkości i ognia.",
        bonusPerLevelLabel = "+12% tempa i +0.8s czasu / poz.",
        maxLevel = 4,
        costs = listOf(40, 85, 145, 225)
    ),
    EXECUTION_CATALYST(
        title = "KATALIZATOR ZGŁADZENIA",
        desc = "Wzmacnia trafienia w słabe punkty i kontry po uniku; bonusowe klejnoty z elit.",
        bonusPerLevelLabel = "+20% kryt. i +15% łupu / poz.",
        maxLevel = 4,
        costs = listOf(50, 105, 180, 270)
    );

    fun costForNextLevel(currentLevel: Int): Int? {
        if (currentLevel < 0 || currentLevel >= maxLevel) return null
        return costs.getOrNull(currentLevel)
    }

    fun formatTotalBonus(level: Int): String {
        val lvl = level.coerceIn(0, maxLevel)
        return when (this) {
            BLOOD_VITALITY -> "+${lvl * 25} PŻ"
            DAGGER_FORGE -> "+${lvl * 10}%"
            HASTE_RUNES -> "+${lvl * 7}%"
            BLOOD_SIPHON -> "+${lvl * 15}%"
            SOUL_WARD -> "+$lvl tar."
            ARCANE_START -> "+${lvl * 4} klej."
            NECRO_BLAST -> "+${lvl * 25}% wybuch"
            BLOOD_TIDE -> "+${lvl * 12}% tempo"
            EXECUTION_CATALYST -> "+${lvl * 20}% kryt."
        }
    }
}

fun encodeMetaUpgrades(levels: Map<MetaUpgrade, Int>): String {
    return MetaUpgrade.entries.joinToString(",") { upg ->
        val lvl = (levels[upg] ?: 0).coerceIn(0, upg.maxLevel)
        "${upg.name}:$lvl"
    }
}

fun decodeMetaUpgrades(raw: String?): Map<MetaUpgrade, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    val result = LinkedHashMap<MetaUpgrade, Int>()
    for (entry in raw.split(",")) {
        val parts = entry.split(":")
        if (parts.size < 2) continue
        val upg = MetaUpgrade.entries.firstOrNull { it.name == parts[0].trim() } ?: continue
        val lvl = (parts[1].trim().toIntOrNull() ?: 0).coerceIn(0, upg.maxLevel)
        if (lvl > 0) result[upg] = lvl
    }
    return result
}

data class ActivePerkEntry(
    val id: String,
    val title: String,
    val desc: String,
    val count: Int
)

enum class ArenaEventType(
    val title: String,
    val desc: String,
    val r: Float,
    val g: Float,
    val b: Float
) {
    BLOOD_SURGE(
        title = "KRWAWY PRZYPŁYW",
        desc = "+35% szybkostrzelności i szybkości na arenie",
        r = 1.00f, g = 0.22f, b = 0.14f
    ),
    GEM_STORM(
        title = "BURZA KLEJNOTÓW",
        desc = "Klejnoty krwi spadają z nieba na arenę",
        r = 1.00f, g = 0.44f, b = 0.12f
    ),
    FRENZY_SWARM(
        title = "SZAŁ ROJU",
        desc = "Szybsi wrogowie, lecz podwójne klejnoty po zabiciu",
        r = 0.96f, g = 0.72f, b = 0.16f
    ),
    ELDRITCH_OVERCHARGE(
        title = "PRZEŁADOWANIE",
        desc = "+4 samonaprowadzania i błyskawiczne odnowienie SKOKU",
        r = 0.72f, g = 0.28f, b = 1.00f
    ),
    LOW_GRAVITY_RIFT(
        title = "SZCZELINA GRAWITACJI",
        desc = "Obniżona grawitacja — wysokie skoki nad rojem",
        r = 0.20f, g = 0.92f, b = 1.00f
    )
}
