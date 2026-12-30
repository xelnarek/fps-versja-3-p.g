package com.example.game.data

import com.example.game.engine.WeaponMode
import java.util.Calendar

enum class GameMode(
    val label: String,
    val shortLabel: String,
    val desc: String,
    val gemMultiplier: Float
) {
    SURVIVAL(
        label = "PRZETRWANIE",
        shortLabel = "FALE",
        desc = "Klasyczne fale otchłani z rosnącym zagrożeniem, elitami i bossami co 3 fale.",
        gemMultiplier = 1.0f
    ),
    BOSS_RUSH(
        label = "BOSS RUSH",
        shortLabel = "BOSSY",
        desc = "Wyłącznie wielofazowi Bossowie Areny z nagrodą klejnotów i Darem po każdym starciu.",
        gemMultiplier = 1.45f
    ),
    DAILY(
        label = "WYZWANIE DNIA",
        shortLabel = "DZIEŃ",
        desc = "Codzienny deterministyczny seed z zestawem klątw areny i premią za rekord dnia.",
        gemMultiplier = 1.35f
    )
}

enum class Difficulty(
    val label: String,
    val shortLabel: String,
    val desc: String,
    val enemyHpMult: Float,
    val enemySpeedMult: Float,
    val enemyDmgMult: Float,
    val gemMult: Float
) {
    NORMAL(
        label = "NORMALNY",
        shortLabel = "NORM.",
        desc = "Zbalansowane tempo walki i standardowe nagrody klejnotów.",
        enemyHpMult = 1.0f,
        enemySpeedMult = 1.0f,
        enemyDmgMult = 1.0f,
        gemMult = 1.0f
    ),
    HARD(
        label = "PIEKIELNY",
        shortLabel = "PIEKŁO",
        desc = "+30% HP wrogów, +14% szybkości, +25% obrażeń · ×1.30 klejnotów.",
        enemyHpMult = 1.30f,
        enemySpeedMult = 1.14f,
        enemyDmgMult = 1.25f,
        gemMult = 1.30f
    ),
    NIGHTMARE(
        label = "KOSZMAR",
        shortLabel = "KOSZM.",
        desc = "+65% HP wrogów, +24% szybkości, +55% obrażeń · ×1.65 klejnotów.",
        enemyHpMult = 1.65f,
        enemySpeedMult = 1.24f,
        enemyDmgMult = 1.55f,
        gemMult = 1.65f
    )
}

enum class ArenaCurse(
    val label: String,
    val shortLabel: String,
    val desc: String,
    val gemBonus: Float
) {
    SWARM_CURSE(
        label = "KLĄTWA ROJU",
        shortLabel = "RÓJ",
        desc = "Gęstsze i szybsze fale przeciwników na arenie.",
        gemBonus = 0.25f
    ),
    BLOOD_GLASS(
        label = "KRWAWE SZKŁO",
        shortLabel = "SZKŁO",
        desc = "Otrzymujesz +45% obrażeń, lecz każdy wróg oddaje więcej mocy.",
        gemBonus = 0.35f
    ),
    ELITE_STORM(
        label = "BURZA ELIT",
        shortLabel = "ELITY",
        desc = "Znacznie częstsze żywiołowe modyfikatory (Ogień, Mróz, Widmo).",
        gemBonus = 0.30f
    ),
    SWIFT_FOES(
        label = "PRĘDKOŚĆ CIENIA",
        shortLabel = "PRĘDK.",
        desc = "Przeciwnicy poruszają się o 20% szybciej i agresywniej manewrują.",
        gemBonus = 0.25f
    )
}

enum class GraphicsQuality(
    val label: String,
    val shortLabel: String,
    val maxDynamicLights: Int,
    val backdropMonoliths: Int,
    val showOverheadRings: Boolean
) {
    LOW("NISKA", "NISKA", maxDynamicLights = 12, backdropMonoliths = 6, showOverheadRings = false),
    MEDIUM("ŚREDNIA", "ŚRED.", maxDynamicLights = 20, backdropMonoliths = 10, showOverheadRings = true),
    HIGH("WYSOKA", "WYS.", maxDynamicLights = 28, backdropMonoliths = 12, showOverheadRings = true)
}

fun computeTotalGemMultiplier(
    mode: GameMode,
    difficulty: Difficulty,
    curses: Set<ArenaCurse>
): Float {
    val curseBonus = curses.sumOf { it.gemBonus.toDouble() }.toFloat()
    return (mode.gemMultiplier * difficulty.gemMult * (1f + curseBonus)).coerceAtMost(4.5f)
}

fun dailySeedForToday(): Int {
    val cal = Calendar.getInstance()
    val y = cal.get(Calendar.YEAR)
    val m = cal.get(Calendar.MONTH) + 1
    val d = cal.get(Calendar.DAY_OF_MONTH)
    return y * 10000 + m * 100 + d
}

fun dailyCursesForToday(): Set<ArenaCurse> {
    val seed = dailySeedForToday()
    val all = ArenaCurse.entries
    val a = all[Math.floorMod(seed, all.size)]
    val b = all[Math.floorMod(seed / 7 + 1, all.size)]
    return setOf(a, b)
}

fun dailyLabelForToday(): String {
    val cal = Calendar.getInstance()
    val d = cal.get(Calendar.DAY_OF_MONTH)
    val m = cal.get(Calendar.MONTH) + 1
    return "%02d.%02d".format(d, m)
}

data class WeaponEvolutionDef(
    val weapon: WeaponMode,
    val evolvedName: String,
    val shortBadge: String,
    val killThreshold: Int,
    val synergyBonus: String
)

object WeaponEvolutions {
    val ALL: List<WeaponEvolutionDef> = listOf(
        WeaponEvolutionDef(
            weapon = WeaponMode.DAGGERS,
            evolvedName = "SZTYLETY SERAFINA",
            shortBadge = "SERAFIN",
            killThreshold = 14,
            synergyBonus = "Dodatkowe wachlarzowe ostrze przebijające i przyspieszony ogień."
        ),
        WeaponEvolutionDef(
            weapon = WeaponMode.VOID_LANCE,
            evolvedName = "LANCA OSOBLIWOŚCI",
            shortBadge = "OSOBLIW.",
            killThreshold = 12,
            synergyBonus = "Szersza wiązka, +3 przebicia i łańcuchowe iskry przy trafieniu."
        ),
        WeaponEvolutionDef(
            weapon = WeaponMode.REAPER_SCYTHE,
            evolvedName = "KOSA APOKALIPSY",
            shortBadge = "APOKAL.",
            killThreshold = 10,
            synergyBonus = "Podwójne sierpy śmierci, większy łuk i impuls leczenia (+4 PŻ)."
        ),
        WeaponEvolutionDef(
            weapon = WeaponMode.GRENADE_LAUNCHER,
            evolvedName = "MOŹDZIERZ OTCHŁANI",
            shortBadge = "MOŹDZ.",
            killThreshold = 8,
            synergyBonus = "Dodatkowe sub-granaty kasetowe i ognista fala uderzeniowa."
        )
    )

    fun forWeapon(mode: WeaponMode): WeaponEvolutionDef =
        ALL.first { it.weapon == mode }
}

data class BestiaryEntry(
    val id: String,
    val name: String,
    val category: String,
    val weakPoint: String,
    val elementalTip: String,
    val tacticTip: String,
    val accentHex: Long
)

object BestiaryCatalog {
    val ENTRIES: List<BestiaryEntry> = listOf(
        BestiaryEntry(
            "SKULL1", "Rój Czaszek I", "ROJOWY",
            "Głowa / front", "Podatny na serię Sztyletów i Kosę.",
            "Trzymaj się w ruchu i zmiataj łukiem Kosy lub krótkim skokiem.",
            0xFFFF7A33
        ),
        BestiaryEntry(
            "SKULL2", "Łowca Czaszek II", "SZYBKI",
            "Ogniste jądro", "Lanca przebija ich kolumny jednym strzałem.",
            "Wykonują uniki boczne — użyj Chrono-Dodge dla pewnej kontry.",
            0xFFFF422E
        ),
        BestiaryEntry(
            "SQUID", "Ośmiornica Otchłani", "KLEJNOTOWY",
            "Fioletowy kryształ", "Trafienie w kryształ zadaje potrójne obrażenia.",
            "Priorytetowo niszcz kryształ, aby przerwać przyzywanie czaszek.",
            0xFFD94BFF
        ),
        BestiaryEntry(
            "CENTIPEDE", "Stonoga Piekieł", "SEGMENTOWY",
            "Segmenty z klejnotem", "Granatnik i Lanca niszczą wiele segmentów naraz.",
            "Uważaj na szał po utracie ogona i strzelaj wzdłuż korpusu.",
            0xFFFF9F2E
        ),
        BestiaryEntry(
            "GIGAPEDE", "Kolosalny Gigaped", "TYTAN",
            "Lśniące ogniwa", "Każdy zniszczony segment upuszcza cenne klejnoty.",
            "Używaj filarów areny do zmiany kąta i celuj w czołowe ogniwa.",
            0xFFFFD84A
        ),
        BestiaryEntry(
            "SPIDER", "Pająk Złodziej", "ZWINNY",
            "Odwłok z łupem", "Wrażliwy na falę uderzeniową i wybuchy.",
            "Zabij go szybko zanim ukradnie klejnoty i złoży jaja roju.",
            0xFF66FF88
        ),
        BestiaryEntry(
            "CULTIST", "Akolita Otchłani", "STRZELEC",
            "Maska / korpus", "Ogień + Mróz wywołują Szok Termiczny.",
            "Chowaj się za filarami przed mrocznymi pociskami z orbity.",
            0xFFA86EFF
        ),
        BestiaryEntry(
            "ABOMINATION", "Pradawne Oko", "ELITA",
            "Centralna źrenica", "Przebijająca Lanca trafia najpewniej z dystansu.",
            "Zwracaj uwagę na telefony macek wyskakujących spod ziemi.",
            0xFFFF3864
        ),
        BestiaryEntry(
            "KAMIKAZE", "Wybuchowy Kamikadze", "NIESTABILNY",
            "Pulsujące serce", "Strzał z daleka detonuje go pośród wrogów.",
            "Odskocz lub aktywuj Chrono-Dodge tuż przed wybuchem.",
            0xFFFF5511
        ),
        BestiaryEntry(
            "ABYSS_KNIGHT", "Rycerz Otchłani", "PANCERNY",
            "Kryształ na plecach", "Obejdź tarczę skokiem lub unikem i uderz w plecy.",
            "Przednia tarcza odbija część obrażeń — Granatnik pomaga obejściem.",
            0xFF56C9FF
        ),
        BestiaryEntry(
            "SHADOW_LEAPER", "Cień-Skoczek", "ŁOWCA",
            "Rdzeń podczas skoku", "Najłatwiej trafić go w momencie napinania skoku.",
            "Gdy przycupnie przed susem, przesuń się prostopadle do linii ataku.",
            0xFFB86BFF
        ),
        BestiaryEntry(
            "NECRO_PRIEST", "Nekro-Kapłan", "WSPARCIE",
            "Korona runiczna", "Eliminuj go przed wzmacnianymi hordami.",
            "Wzmacnia pobliskich wrogów i wskrzesza sługów — priorytet nr 1.",
            0xFF59FFB0
        ),
        BestiaryEntry(
            "RUNIC_GOLEM", "Runiczny Golem", "ELITA",
            "Odsłonięte jądro", "Słaby na Granatnik oraz kontry po Chrono-Dodge.",
            "Gdy szykuje uderzenie w ziemię, wyskocz ponad falę uderzeniową.",
            0xFF5CF2E0
        ),
        BestiaryEntry(
            "LASER_ARCHON", "Archont Laserowy", "ELITA",
            "Złoty rdzeń skrzydeł", "Przerwij ładowanie wiązki Lancą lub serią w rdzeń.",
            "Linia celownika ostrzega przed strzałem — zejdź z niej lub zrób unik.",
            0xFFFF46C6
        ),
        BestiaryEntry(
            "ARENA_BOSS", "Bossowie Areny", "BOSS",
            "Jądro fazy / korona", "3 fazy ataków · w fazie III użyj Chrono-Dodge.",
            "Pokonanie Bossa zasypuje arenę fontanną klejnotów i daje Dar Otchłani.",
            0xFFFFCC33
        )
    )
}

data class AchievementDef(
    val id: String,
    val title: String,
    val desc: String,
    val gemReward: Int,
    val titleReward: String
)

object AchievementCatalog {
    val ALL: List<AchievementDef> = listOf(
        AchievementDef(
            "FIRST_BLOOD", "Pierwszy Zryw",
            "Pokonaj 25 przeciwników łącznie.",
            15, "Pogromca Iskier"
        ),
        AchievementDef(
            "SLAYER_200", "Żniwiarz Otchłani",
            "Pokonaj 200 przeciwników łącznie.",
            40, "Żniwiarz Otchłani"
        ),
        AchievementDef(
            "FIRST_EVO", "Przebudzenie Oręża",
            "Wyewoluuj dowolną broń do formy szczytowej w trakcie biegu.",
            25, "Kowal Run"
        ),
        AchievementDef(
            "EVO_MASTER", "Mistrz Arsenału",
            "Wyewoluuj 2 różne bronie w jednym podejściu.",
            50, "Władca Arsenału"
        ),
        AchievementDef(
            "BOSS_SLAYER", "Łamacz Koron",
            "Pokonaj pierwszego Bossa Areny.",
            35, "Łamacz Koron"
        ),
        AchievementDef(
            "BOSS_RUSH_RUN", "Próba Tytanów",
            "Pokonaj Bossa w trybie Boss Rush.",
            45, "Pogromca Tytanów"
        ),
        AchievementDef(
            "CHRONO_ADEPT", "Pan Czasu",
            "Wykonaj 3 idealne uniki Chrono-Dodge w jednym biegu.",
            30, "Wędrowiec Czasu"
        ),
        AchievementDef(
            "COMBO_15", "Płomienna Seria",
            "Osiągnij serię combo x15.",
            35, "Płomienna Furia"
        ),
        AchievementDef(
            "CURSED_VICTORY", "Naznaczony Klątwą",
            "Przetrwaj 45s mając aktywne co najmniej 2 klątwy areny.",
            45, "Wybraniec Klątw"
        ),
        AchievementDef(
            "NIGHTMARE_WALKER", "Koszmarny Spacer",
            "Przetrwaj 45s na poziomie trudności KOSZMAR.",
            60, "Cień Koszmaru"
        ),
        AchievementDef(
            "DAILY_CHALLENGER", "Rytuał Dnia",
            "Ukończ jedno podejście w trybie Wyzwanie Dnia.",
            25, "Strażnik Dnia"
        ),
        AchievementDef(
            "SYNERGY_SPARK", "Alchemik Zniszczenia",
            "Wywołaj reakcję żywiołów lub kontrę synergii.",
            25, "Alchemik Otchłani"
        )
    )

    fun byId(id: String): AchievementDef? = ALL.firstOrNull { it.id == id }
}

fun encodeBestiaryKills(map: Map<String, Int>): String =
    map.entries
        .filter { it.value > 0 }
        .joinToString(";") { "${it.key}=${it.value}" }

fun decodeBestiaryKills(raw: String?): Map<String, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<String, Int>()
    for (entry in raw.split(";")) {
        val parts = entry.split("=")
        if (parts.size == 2) {
            val k = parts[0].trim()
            val v = parts[1].toIntOrNull() ?: 0
            if (k.isNotEmpty() && v > 0) out[k] = v
        }
    }
    return out
}

fun encodeCurses(curses: Set<ArenaCurse>): String =
    curses.joinToString(",") { it.name }

fun decodeCurses(raw: String?): Set<ArenaCurse> {
    if (raw.isNullOrBlank()) return emptySet()
    return raw.split(",")
        .mapNotNull { token -> ArenaCurse.entries.firstOrNull { it.name == token.trim() } }
        .toSet()
}

fun encodeStringSet(items: Set<String>): String =
    items.filter { it.isNotBlank() }.joinToString(",")

fun decodeStringSet(raw: String?): Set<String> {
    if (raw.isNullOrBlank()) return emptySet()
    return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}
