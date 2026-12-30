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
    val threatLabel: String,
    val lore: String,
    val oracleHint: String,
    val weakPoint: String,
    val elementalTip: String,
    val tacticTip: String,
    val accentHex: Long
)

object BestiaryCatalog {
    val ENTRIES: List<BestiaryEntry> = listOf(
        BestiaryEntry(
            id = "SKULL1",
            name = "Rój Czaszek I",
            category = "ROJOWY",
            threatLabel = "ZAGROŻENIE: I · RÓJ",
            lore = "Wyssane z zapomnianych katakumb pod bezgwiezdnym niebem, te kościane widma gonią ciepło żywej krwi niczym ćmy ku płomieniowi czarnej świecy.",
            oracleHint = "Szept otchłani mówi o roju klekoczących szczęk, które budzą się w pierwszych sekundach próby...",
            weakPoint = "Głowa / front",
            elementalTip = "Podatny na serię Sztyletów i łuk Kosy.",
            tacticTip = "Trzymaj się w ruchu i zmiataj łukiem Kosy lub krótkim skokiem.",
            accentHex = 0xFFFF7A33
        ),
        BestiaryEntry(
            id = "SKULL2",
            name = "Łowca Czaszek II",
            category = "SZYBKI",
            threatLabel = "ZAGROŻENIE: II · DRAPIEŻCA",
            lore = "Ukoronowane zakrzywionymi rogami z czarnego szpiku, wyczuwają rytm twego pulsu i ścinają drogę ucieczki szybciej, niż zdołasz westchnąć.",
            oracleHint = "W głębszych falach rogate czaszki o krwistym spojrzeniu przejmują łowy...",
            weakPoint = "Ogniste jądro oczodołów",
            elementalTip = "Lanca Otchłani przebija całe ich kolumny jednym strzałem.",
            tacticTip = "Wykonują uniki boczne — użyj Chrono-Dodge dla pewnej kontry.",
            accentHex = 0xFFFF422E
        ),
        BestiaryEntry(
            id = "SQUID",
            name = "Ośmiornica Otchłani",
            category = "KLEJNOTOWY",
            threatLabel = "ZAGROŻENIE: III · PRZYZYWACZ",
            lore = "Dryfujący nad bazaltem kielich z chityny i bezsennych macek. Jego boczny kryształ pulsuje światłem spoza gwiazd, tkając nowe czaszki z samej pustki.",
            oracleHint = "Poszukaj lewitującej skorupy noszącej u boku pulsujący, purpurowy kamień...",
            weakPoint = "Fioletowy kryształ boczny",
            elementalTip = "Trafienie w kryształ zadaje potrójne obrażenia krytyczne.",
            tacticTip = "Priorytetowo niszcz kryształ, aby przerwać przyzywanie czaszek.",
            accentHex = 0xFFD94BFF
        ),
        BestiaryEntry(
            id = "CENTIPEDE",
            name = "Stonoga Piekieł",
            category = "SEGMENTOWY",
            threatLabel = "ZAGROŻENIE: III · WIJ",
            lore = "Każdy z jej złączonych kościanych kręgów dźwiga kradziony klejnot duszy. Przetnij ją w pół, a obie części rzucą się w ślepym amoku.",
            oracleHint = "Ziemia drży pod ciężarem wieloczłonowego wija niosącego ogniste klejnoty na grzbiecie...",
            weakPoint = "Segmenty z klejnotem",
            elementalTip = "Granatnik i Lanca niszczą wiele segmentów jednocześnie.",
            tacticTip = "Uważaj na szał po utracie ogona i strzelaj wzdłuż korpusu.",
            accentHex = 0xFFFF9F2E
        ),
        BestiaryEntry(
            id = "GIGAPEDE",
            name = "Kolosalny Gigaped",
            category = "TYTAN",
            threatLabel = "ZAGROŻENIE: V · KOLOS",
            lore = "Starożytny żmij wykopany spod cyklopowych fundamentów areny. Gdy jego łeb wyłania się z eteru, nawet obsydianowe monolyty drżą od jego ryku.",
            oracleHint = "W późniejszych falach z otchłani wychynie prastary tytan złożony z płonących ogniw...",
            weakPoint = "Lśniące ogniwa grzbietowe",
            elementalTip = "Każdy zniszczony segment upuszcza cenne klejnoty krwi.",
            tacticTip = "Używaj filarów areny do zmiany kąta i celuj w czołowe ogniwa.",
            accentHex = 0xFFFFD84A
        ),
        BestiaryEntry(
            id = "SPIDER",
            name = "Pająk Złodziej",
            category = "ZWINNY",
            threatLabel = "ZAGROŻENIE: II · ZŁODZIEJ",
            lore = "Ośmiooczne pomioty chciwości. Zamiast żywego mięsa pożerają kryształy krwi rozrzucone po bazalcie i splatają z nich pulsujące jaja roju.",
            oracleHint = "Cień przemykający nisko nad płytami poluje na klejnoty zamiast na ciebie...",
            weakPoint = "Odwłok z łupem",
            elementalTip = "Wrażliwy na falę uderzeniową i wybuchy Granatnika.",
            tacticTip = "Zabij go szybko zanim ukradnie klejnoty i złoży jaja roju.",
            accentHex = 0xFF66FF88
        ),
        BestiaryEntry(
            id = "CULTIST",
            name = "Akolita Otchłani",
            category = "STRZELEC",
            threatLabel = "ZAGROŻENIE: III · ZAKLINACZ",
            lore = "Zakapturzeni wyznawcy Zewnętrznych Bóstw, których twarze zastąpiła maska z wypalonej kości. Z ich dłoni płyną kule zakazanej geometrii.",
            oracleHint = "Wystarczy jeden zakapturzony sługa na krawędzi wzroku, by posłać ku tobie mroczną kulę...",
            weakPoint = "Maska / górny korpus",
            elementalTip = "Ogień + Mróz wywołują na nich Szok Termiczny.",
            tacticTip = "Chowaj się za filarami przed mrocznymi pociskami z orbity.",
            accentHex = 0xFFA86EFF
        ),
        BestiaryEntry(
            id = "ABOMINATION",
            name = "Pradawne Oko",
            category = "ELITA",
            threatLabel = "ZAGROŻENIE: IV · ABERRACJA",
            lore = "Rozdęta masa kosmicznej tkanki utrzymywana przy życiu jednym, nie mrugającym spojrzeniem. Tam, gdzie spocznie jej wzrok, spod posadzki wykwitają macki pustki.",
            oracleHint = "Wielka, jedyna źrenica obserwuje arenę z wysokości, przyzywając kolce macek spod stóp...",
            weakPoint = "Centralna źrenica",
            elementalTip = "Przebijająca Lanca trafia najpewniej z bezpiecznego dystansu.",
            tacticTip = "Zwracaj uwagę na telefony macek wyskakujących spod ziemi.",
            accentHex = 0xFFFF3864
        ),
        BestiaryEntry(
            id = "KAMIKAZE",
            name = "Wybuchowy Kamikadze",
            category = "NIESTABILNY",
            threatLabel = "ZAGROŻENIE: III · DETONATOR",
            lore = "Nieszczęsne naczynie przepełnione wrzącą plazmą piekła. W chwili agonii rozrywa własną powłokę, obracając w popiół zarówno wroga, jak i ofiarę.",
            oracleHint = "Słyszysz narastający pisk przeciążonego rdzenia? Zbliża się żywa bomba...",
            weakPoint = "Pulsujące serce",
            elementalTip = "Strzał z daleka detonuje go pośród wrogów jako darmowy wybuch.",
            tacticTip = "Odskocz lub aktywuj Chrono-Dodge tuż przed wybuchem.",
            accentHex = 0xFFFF5511
        ),
        BestiaryEntry(
            id = "ABYSS_KNIGHT",
            name = "Rycerz Otchłani",
            category = "PANCERNY",
            threatLabel = "ZAGROŻENIE: IV · BASTION",
            lore = "Milczący strażnik przeklętej cytadeli, zakuty w zbroję z czarnego żelaza i dzierżący tarczę z lodu otchłani. Jedynie jego kręgosłup kryje czuły rdzeń życia.",
            oracleHint = "Pancerna sylwetka z ogromną tarczą nieugięcie maszeruje naprzód — jej sekret skrywa grzbiet...",
            weakPoint = "Kryształ na plecach (×2.6 obr.)",
            elementalTip = "Obejdź tarczę skokiem lub unikiem i uderz w kryształ na plecach.",
            tacticTip = "Przednia tarcza odbija część obrażeń — Granatnik pomaga obejściem.",
            accentHex = 0xFF56C9FF
        ),
        BestiaryEntry(
            id = "SHADOW_LEAPER",
            name = "Cień-Skoczek",
            category = "ŁOWCA",
            threatLabel = "ZAGROŻENIE: III · SKRYTOBÓJCA",
            lore = "Zwinny drapieżca wykuty z półmroku między filarami. Przywiera do bazaltu, napinając ścięgna z eteru, by w ułamku sekundy rzucić się wprost ku gardłu.",
            oracleHint = "Gdy zauważysz fioletowy krąg pod przyczajonym cieniem — natychmiast wykonaj unik w bok...",
            weakPoint = "Rdzeń podczas napięcia skoku",
            elementalTip = "Najłatwiej trafić go w momencie napinania skoku lub kontry.",
            tacticTip = "Gdy przycupnie przed susem, przesuń się prostopadle do linii ataku.",
            accentHex = 0xFFB86BFF
        ),
        BestiaryEntry(
            id = "NECRO_PRIEST",
            name = "Nekro-Kapłan",
            category = "WSPARCIE",
            threatLabel = "ZAGROŻENIE: IV · NEKROMANTA",
            lore = "Blady dyrygent nekromancji roztaczający szmaragdową aurę ochronną. Póki oddycha, jego pieśń zszywa kości poległych czaszek i wzmacnia okoliczne sługi.",
            oracleHint = "Szmaragdowa aura otaczająca wrogów zdradza obecność kapłana ukrytego za linią frontu...",
            weakPoint = "Korona runiczna",
            elementalTip = "Eliminuj go przed wzmacnianymi hordami.",
            tacticTip = "Wzmacnia pobliskich wrogów i wskrzesza sługów — priorytet nr 1.",
            accentHex = 0xFF59FFB0
        ),
        BestiaryEntry(
            id = "RUNIC_GOLEM",
            name = "Runiczny Golem",
            category = "ELITA",
            threatLabel = "ZAGROŻENIE: V · MONOLIT",
            lore = "Ożywiony blok zakazanej świątyni, strzeżony przez trzy lewitujące płyty runiczne. Gdy unosi ramiona, posadzka pęka pod ciężarem fal wstrząsowych.",
            oracleHint = "Trzy wirujące głazy osłaniają płonącą pierś kamiennego strażnika głębin...",
            weakPoint = "Odsłonięte jądro piersiowe",
            elementalTip = "Słaby na Granatnik oraz kontry po Chrono-Dodge.",
            tacticTip = "Gdy szykuje uderzenie w ziemię, wyskocz ponad falę uderzeniową.",
            accentHex = 0xFF5CF2E0
        ),
        BestiaryEntry(
            id = "LASER_ARCHON",
            name = "Archont Laserowy",
            category = "ELITA",
            threatLabel = "ZAGROŻENIE: V · SNIPER",
            lore = "Skrzydlaty byt z geometrii non-euklidesowej. Skupia czyste światło umierających gwiazd w pryzmacie piersi, wypalając linię przez całą arenę.",
            oracleHint = "Skrzydlata istota kreśli cienką linię celownika przed śmiertelnym promieniem...",
            weakPoint = "Pryzmatyczny rdzeń skrzydeł",
            elementalTip = "Przerwij ładowanie wiązki Lancą lub serią w rdzeń.",
            tacticTip = "Linia celownika ostrzega przed strzałem — zejdź z niej lub zrób unik.",
            accentHex = 0xFFFF46C6
        ),
        BestiaryEntry(
            id = "ARENA_BOSS",
            name = "Bossowie Areny",
            category = "BOSS",
            threatLabel = "ZAGROŻENIE: OMEGA · APOTEOZA",
            lore = "Trzej prastarzy Władcy Progu: Władca Żaru, Kolos Otchłani i Arcylisz Roju. Każdy z nich przechodzi przez trzy fazy apoteozy, zginając grawitację i czas areny.",
            oracleHint = "Co trzecią falę lub w próbie Boss Rush sam Władca Areny zstępuje ze świątyni...",
            weakPoint = "Jądro fazy / korona wróżb",
            elementalTip = "3 fazy ataków · w fazie III użyj Chrono-Dodge i ewoluowanej broni.",
            tacticTip = "Pokonanie Bossa zasypuje arenę fontanną klejnotów i daje Dar Otchłani.",
            accentHex = 0xFFFFCC33
        )
    )
}

data class ArsenalEntry(
    val weapon: WeaponMode,
    val baseName: String,
    val evolvedName: String,
    val roleLabel: String,
    val lore: String,
    val baseDamage: String,
    val evoDamage: String,
    val baseRate: String,
    val evoRate: String,
    val baseSpecial: String,
    val evoSpecial: String,
    val killThreshold: Int,
    val synergyBonus: String,
    val accentHex: Long,
    val evoAccentHex: Long
)

object ArsenalCatalog {
    val ENTRIES: List<ArsenalEntry> = listOf(
        ArsenalEntry(
            weapon = WeaponMode.DAGGERS,
            baseName = "Sztylety Otchłani",
            evolvedName = "Sztylety Serafina",
            roleLabel = "OGIEŃ CIĄGŁY · ROJOWY",
            lore = "Wykute z odłamków meteorytu spadłego na bezimienne wybrzeże. Śpiewają w locie niczym rój rozżarzonych szerszeni, a po nasyceniu krwią rozszczepiają się w serafickie wachlarze.",
            baseDamage = "1.0–1.85 / sztylet",
            evoDamage = "1.4–2.65 + wachlarz",
            baseRate = "4.8 strz./s (Szpik: 12/s)",
            evoRate = "6.2 strz./s · podwójny strumień",
            baseSpecial = "Kaskada TIER 1–4 · strzał samonaprowadzający [SAM.]",
            evoSpecial = "Dodatkowe wachlarzowe ostrze przebijające każdego wroga",
            killThreshold = 14,
            synergyBonus = "Przy 14 zabójstwach bronią w jednym biegu budzi się Seraficki Wachlarz.",
            accentHex = 0xFFFF6E2E,
            evoAccentHex = 0xFFFFD84A
        ),
        ArsenalEntry(
            weapon = WeaponMode.VOID_LANCE,
            baseName = "Lanca Otchłani",
            evolvedName = "Lanca Osobliwości",
            roleLabel = "PRZEBICIE · SNIPER · SKOK",
            lore = "Igła z czarnego kwarcu, wewnątrz której drży uwięziona osobliwość. Przeszywa całe szeregi sług jedną wiązką, a strzał w posadzkę wyrzuca łowcę wysoko w powietrze.",
            baseDamage = "7.2–11.4 × przebicie",
            evoDamage = "9.8–14.0 + wyładowania",
            baseRate = "3.1 strz./s (Szpik: 7.1/s)",
            evoRate = "3.8 strz./s · promień 104 m/s",
            baseSpecial = "Przebicie 5 celów · Strzał w dół = Dagger Jump",
            evoSpecial = "+3 przebicia, szersza wiązka plazmy i łańcuchowe iskry przy trafieniu",
            killThreshold = 12,
            synergyBonus = "Po 12 zabójstwach tworzy pole osobliwości rażące sąsiednie cele.",
            accentHex = 0xFF42E6FF,
            evoAccentHex = 0xFFB86BFF
        ),
        ArsenalEntry(
            weapon = WeaponMode.REAPER_SCYTHE,
            baseName = "Kosa Żniwiarza",
            evolvedName = "Kosa Apokalipsy",
            roleLabel = "ŁUK · KONTROLA TŁUMU · LECZENIE",
            lore = "Sierp zdjęty z posągu beztwarzowego Żniwiarza. Jej wirujące półksiężyce rozcinają fale czaszek na szerokim łuku, zwracając łowcy utraconą witalność z każdej ściętej duszy.",
            baseDamage = "4.2–6.6 (szeroki łuk)",
            evoDamage = "5.7–8.1 × podwójny sierp",
            baseRate = "1.4 cięcia/s · bumerang",
            evoRate = "2–3 sierpy jednocześnie",
            baseSpecial = "Przebicie 8 celów · promień trafienia 1.9 m",
            evoSpecial = "Podwójne sierpy apokalipsy (2.45 m) + leczenie +4 PŻ za zabójstwo",
            killThreshold = 10,
            synergyBonus = "Po 10 zabójstwach zamienia każdy zamach w krwawy podwójny cyklon.",
            accentHex = 0xFF66FF99,
            evoAccentHex = 0xFFFF3864
        ),
        ArsenalEntry(
            weapon = WeaponMode.GRENADE_LAUNCHER,
            baseName = "Granatnik Piekieł",
            evolvedName = "Moździerz Otchłani",
            roleLabel = "OBSZAROWY · ODBICIA · KASET.",
            lore = "Alchemiczny bęben wypełniony płynnym ogniem z podziemi R'lyeh. Pociski odbijają się od bazaltu i rozsadzają pancerze Golemów oraz Rycerzy jednym wstrząsem.",
            baseDamage = "8.5–12.0 + fala AoE",
            evoDamage = "12.5 + 3 sub-granaty",
            baseRate = "1.18 strz./s · odbicie x1",
            evoRate = "1.45 strz./s · kasetowy deszcz",
            baseSpecial = "Eksplozja obszarowa krusząca tarcze i pancerze",
            evoSpecial = "Rozpad na ogniste sub-granaty kasetowe i potężna fala uderzeniowa",
            killThreshold = 8,
            synergyBonus = "Już 8 zabójstw budzi Moździerz rozrzucający wtórne ładunki po arenie.",
            accentHex = 0xFFFF9F2E,
            evoAccentHex = 0xFFFF46C6
        )
    )

    fun forWeapon(mode: WeaponMode): ArsenalEntry =
        ENTRIES.first { it.weapon == mode }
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
