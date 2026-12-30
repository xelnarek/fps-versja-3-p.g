package com.example.game.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.engine.WeaponSlotStyle
import com.example.game.engine.WeaponStyleSlot
import com.example.game.engine.decodeWeaponStyles
import com.example.game.engine.defaultWeaponStyles
import com.example.game.engine.encodeWeaponStyles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.infernalDataStore by preferencesDataStore(name = "infernal_wave_prefs")

enum class TouchLayoutPreset(val label: String) {
    STANDARD("STD"),
    LEFT_HANDED("LEWA"),
    COMPACT("MAŁY"),
    WIDE("SZER.")
}

enum class TouchVisibilityMode(val label: String) {
    AUTO("AUTO"),
    ALWAYS("WŁ."),
    HIDDEN("WYŁ.")
}

enum class GamePhase {
    TITLE,
    PLAYING,
    PAUSED,
    DEAD
}

enum class DeathReason(val label: String) {
    NONE(""),
    ENEMY("POLEGŁEŚ"),
    VOID("OTCHŁAŃ")
}

data class ThreatMarker(
    val relAngleRad: Float,
    val urgency: Float,
    val kind: Int // 0 = normal/skull, 1 = projectile, 2 = centipede/gigapede, 3 = abomination
)

data class DamageDirectionMarker(
    val relAngleRad: Float,
    val intensity: Float,
    val isExplosion: Boolean
)

data class DeathBreakdown(
    val causeLabel: String = "",
    val totalKills: Int = 0,
    val squidKills: Int = 0,
    val skull1Kills: Int = 0,
    val skull2Kills: Int = 0,
    val centipedeKills: Int = 0,
    val gigapedeKills: Int = 0,
    val spiderKills: Int = 0,
    val eggKills: Int = 0,
    val cultistKills: Int = 0,
    val abominationKills: Int = 0,
    val tendrilKills: Int = 0,
    val kamikazeKills: Int = 0,
    val knightKills: Int = 0,
    val leaperKills: Int = 0,
    val necroKills: Int = 0,
    val bossKills: Int = 0,
    val golemKills: Int = 0,
    val archonKills: Int = 0,
    val gemsCollected: Int = 0,
    val gemsBankEarned: Int = 0,
    val waveReached: Int = 1,
    val peakTier: Int = 1,
    val perksTaken: Int = 0,
    val bestCombo: Int = 0,
    val runScore: Int = 0,
    val runRank: RunRank = RunRank.D
)

enum class RunRank(val code: String, val title: String, val minScore: Int) {
    D("D", "Nowicjusz Otchłani", 0),
    C("C", "Adept Żaru", 450),
    B("B", "Łowca Czaszek", 1100),
    A("A", "Pogromca Fali", 2200),
    S("S", "Kat Piekieł", 3800),
    S_PLUS("S+", "Nieśmiertelna Legenda", 6200);

    companion object {
        fun fromScore(score: Int): RunRank = when {
            score >= S_PLUS.minScore -> S_PLUS
            score >= S.minScore -> S
            score >= A.minScore -> A
            score >= B.minScore -> B
            score >= C.minScore -> C
            else -> D
        }

        fun nextTargetFor(score: Int): RunRank? = when {
            score < C.minScore -> C
            score < B.minScore -> B
            score < A.minScore -> A
            score < S.minScore -> S
            score < S_PLUS.minScore -> S_PLUS
            else -> null
        }
    }
}

fun computeRunScore(
    elapsedSeconds: Double,
    wave: Int,
    kills: Int,
    bestCombo: Int,
    bossesDefeated: Int,
    peakTier: Int
): Int {
    val timePts = (elapsedSeconds * 18.0).toInt()
    val killPts = kills * 14
    val wavePts = (wave - 1).coerceAtLeast(0) * 140
    val comboPts = bestCombo * 25
    val bossPts = bossesDefeated * 500
    val tierPts = (peakTier - 1).coerceAtLeast(0) * 150
    return (timePts + killPts + wavePts + comboPts + bossPts + tierPts).coerceAtLeast(0)
}

enum class MedalTier(val label: String, val thresholdSeconds: Double) {
    NONE("BRAK", 0.0),
    BRONZE("BRĄZ", 30.0),
    SILVER("SREBRO", 60.0),
    GOLD("ZŁOTO", 120.0),
    INFERNAL("PIEKIELNY", 180.0);

    companion object {
        fun fromSeconds(seconds: Double): MedalTier = when {
            seconds >= INFERNAL.thresholdSeconds -> INFERNAL
            seconds >= GOLD.thresholdSeconds -> GOLD
            seconds >= SILVER.thresholdSeconds -> SILVER
            seconds >= BRONZE.thresholdSeconds -> BRONZE
            else -> NONE
        }

        fun nextTargetFor(seconds: Double): MedalTier? = when {
            seconds < BRONZE.thresholdSeconds -> BRONZE
            seconds < SILVER.thresholdSeconds -> SILVER
            seconds < GOLD.thresholdSeconds -> GOLD
            seconds < INFERNAL.thresholdSeconds -> INFERNAL
            else -> null
        }
    }
}

data class RunRecord(
    val timeSeconds: Double,
    val kills: Int,
    val bestCombo: Int,
    val wave: Int,
    val score: Int = computeRunScore(timeSeconds, wave, kills, bestCombo, bossesDefeated = 0, peakTier = 1),
    val bossesDefeated: Int = 0,
    val gemsCollected: Int = 0
) {
    val medal: MedalTier
        get() = MedalTier.fromSeconds(timeSeconds)
    val rank: RunRank
        get() = RunRank.fromScore(score)
}

data class GameSettings(
    val bestTimeSeconds: Double = 0.0,
    val lookSensitivity: Float = 1.0f,
    val sfxVolume: Float = 0.85f,
    val ambientVolume: Float = 0.65f,
    val reverbAmount: Float = 0.58f,
    val isMuted: Boolean = false,
    val fovDegrees: Float = 92f,
    val invertY: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val autoFireTouch: Boolean = false,
    val nativeResolution: Boolean = true,
    val crtFilterEnabled: Boolean = false,
    val selectedSkinName: String = "EMBER",
    val unlockedSkins: Set<String> = setOf("EMBER"),
    val weaponStyles: Map<WeaponStyleSlot, WeaponSlotStyle> = defaultWeaponStyles(),
    val bestComboRecord: Int = 0,
    val bestScoreRecord: Int = 0,
    val gemBank: Int = 0,
    val metaUpgrades: Map<MetaUpgrade, Int> = emptyMap(),
    val topRuns: List<RunRecord> = emptyList(),
    val touchPreset: TouchLayoutPreset = TouchLayoutPreset.STANDARD,
    val touchScale: Float = 1.0f,
    val touchOpacity: Float = 0.68f,
    val touchVisibility: TouchVisibilityMode = TouchVisibilityMode.AUTO,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val showFps: Boolean = false,
    val aimAssistEnabled: Boolean = true,
    val selectedMode: GameMode = GameMode.SURVIVAL,
    val selectedDifficulty: Difficulty = Difficulty.NORMAL,
    val activeCurses: Set<ArenaCurse> = emptySet(),
    val bestiaryKills: Map<String, Int> = emptyMap(),
    val unlockedAchievements: Set<String> = emptySet(),
    val equippedTitle: String = "",
    val totalLifetimeKills: Int = 0,
    val selectedHeroClass: HeroClass = HeroClass.SHADOW_HUNTER,
    val unlockedHeroClasses: Set<String> = setOf(HeroClass.SHADOW_HUNTER.name),
    val unlockedRelics: Set<String> = emptySet(),
    val relicLevels: Map<String, Int> = emptyMap(),
    val equippedRelics: Set<String> = emptySet(),
    val buildPresets: List<BuildPreset> = defaultBuildPresets(),
    val activePresetIndex: Int = 0
)

data class HudSnapshot(
    val phase: GamePhase = GamePhase.TITLE,
    val elapsedSeconds: Double = 0.0,
    val bestTimeSeconds: Double = 0.0,
    val isNewBest: Boolean = false,
    val deathReason: DeathReason = DeathReason.NONE,
    val deathBreakdown: DeathBreakdown = DeathBreakdown(),
    val powerTier: Int = 1,
    val totalGems: Int = 0,
    val nextTierGemsTarget: Int = 10,
    val homingCharges: Int = 0,
    val waveNumber: Int = 1,
    val totalKills: Int = 0,
    val activeWeaponName: String = "SZTYLETY",
    val activeWeaponIndex: Int = 0,
    val secondaryWeaponName: String = "LANCA",
    val secondaryWeaponIndex: Int = 1,
    val wardCharges: Int = 0,
    val overdriveRemaining: Float = 0f,
    val timeRiftRemaining: Float = 0f,
    val powerUpBanner: String = "",
    val powerUpBannerPulse: Float = 0f,
    val perkChoices: List<String> = emptyList(),
    val perkChoiceIds: List<String> = emptyList(),
    val perkChoiceDescs: List<String> = emptyList(),
    val activePerks: List<ActivePerkEntry> = emptyList(),
    val playerHp: Int = 100,
    val playerMaxHp: Int = 100,
    val maxHpBonus: Int = 0,
    val damageFlash: Float = 0f,
    val damageBonusPct: Int = 0,
    val speedBonusPct: Int = 0,
    val fireRateBonusPct: Int = 0,
    val magnetBonusPct: Int = 0,
    val arenaEventTitle: String = "",
    val arenaEventDesc: String = "",
    val arenaEventRemaining: Float = 0f,
    val arenaEventR: Float = 1f,
    val arenaEventG: Float = 0.42f,
    val arenaEventB: Float = 0.1f,
    val hitMarkerPulse: Float = 0f,
    val weakPointPulse: Float = 0f,
    val levelUpPulse: Float = 0f,
    val shotPulse: Float = 0f,
    val activeInputIsTouch: Boolean = true,
    val isHomingTargetLocked: Boolean = false,
    val daggerJumpFlash: Float = 0f,
    val magnetActive: Boolean = false,
    val wormActive: Boolean = false,
    val wormLabel: String = "",
    val wormHpRatio: Float = 0f,
    val wormSegmentsLeft: Int = 0,
    val wormIsGigapede: Boolean = false,
    val wormEnraged: Boolean = false,
    val bossActive: Boolean = false,
    val bossName: String = "",
    val bossSubtitle: String = "",
    val bossPhase: Int = 1,
    val bossHpRatio: Float = 0f,
    val bossAccentR: Float = 1f,
    val bossAccentG: Float = 0.36f,
    val bossAccentB: Float = 0.08f,
    val bossSlamWarning: Boolean = false,
    val runScore: Int = 0,
    val runRank: RunRank = RunRank.D,
    val comboCount: Int = 0,
    val comboTimerRatio: Float = 0f,
    val bestCombo: Int = 0,
    val playerSpeed: Float = 0f,
    val daggerJumpCharge: Float = 1f,
    val daggerJumpAimReady: Boolean = false,
    val voidEdgeDanger: Float = 0f,
    val threatMarkers: List<ThreatMarker> = emptyList(),
    val incomingAlert: String = "",
    val incomingAlertPulse: Float = 0f,
    val activeSkinName: String = "EMBER",
    val runMedal: MedalTier = MedalTier.NONE,
    val dodgeCooldownRatio: Float = 1f,
    val chronoActiveRemaining: Float = 0f,
    val chronoCounterRemaining: Float = 0f,
    val bloodTideRemaining: Float = 0f,
    val frostSlowRemaining: Float = 0f,
    val grenadeCooldownRatio: Float = 1f,
    val fps: Int = 60,
    val evolvedWeaponMask: Int = 0,
    val activeWeaponEvoProgress: Float = 0f,
    val activeWeaponEvolvedName: String = "",
    val activeModeLabel: String = "PRZETRWANIE",
    val activeDifficultyLabel: String = "NORMALNY",
    val curseGemMultiplier: Float = 1f,
    val activeCurseCount: Int = 0,
    val damageMarkers: List<DamageDirectionMarker> = emptyList(),
    val activeSynergyText: String = "",
    val activeSynergyPulse: Float = 0f,
    val runBestiaryDelta: Map<String, Int> = emptyMap(),
    val runEvolvedCount: Int = 0,
    val runChronoDodges: Int = 0,
    val runSynergyTriggers: Int = 0,
    val runBossesDefeated: Int = 0,
    val runFinishedToken: Int = 0,
    val radarBlips: List<RadarBlip> = emptyList(),
    val doubleJumpReady: Boolean = true,
    val lavaHazardActive: Boolean = false,
    val lavaHazardWarning: Boolean = false,
    val activeHeroLabel: String = "ŁOWCA CIENI",
    val activeHeroAccentHex: Long = 0xFF33E2FF,
    val activeRelicBadges: List<ActiveRelicBadge> = emptyList(),
    val resonanceTitle: String = "",
    val resonancePulse: Float = 0f,
    val killDashPulse: Float = 0f,
    val playerYawRad: Float = 0f
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val BEST_TIME = doublePreferencesKey("best_time_seconds")
        val SENSITIVITY = floatPreferencesKey("look_sensitivity")
        val VOLUME = floatPreferencesKey("master_volume")
        val SFX_VOLUME = floatPreferencesKey("sfx_volume")
        val AMBIENT_VOLUME = floatPreferencesKey("ambient_volume")
        val REVERB_AMOUNT = floatPreferencesKey("reverb_amount")
        val MUTED = booleanPreferencesKey("audio_muted")
        val FOV = floatPreferencesKey("fov_degrees")
        val INVERT_Y = booleanPreferencesKey("invert_y")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val AUTO_FIRE_TOUCH = booleanPreferencesKey("auto_fire_touch")
        val NATIVE_RES = booleanPreferencesKey("native_resolution_enabled")
        val CRT_FILTER = booleanPreferencesKey("crt_filter_enabled")
        val SELECTED_SKIN = stringPreferencesKey("selected_weapon_skin")
        val UNLOCKED_SKINS = stringPreferencesKey("unlocked_weapon_skins")
        val WEAPON_STYLES = stringPreferencesKey("weapon_styles_v1")
        val BEST_COMBO = intPreferencesKey("best_combo_record")
        val BEST_SCORE = intPreferencesKey("best_score_record")
        val GEM_BANK = intPreferencesKey("gem_bank")
        val META_UPGRADES = stringPreferencesKey("meta_upgrades_v1")
        val TOP_RUNS = stringPreferencesKey("top_runs_v1")
        val TOUCH_PRESET = stringPreferencesKey("touch_layout_preset")
        val TOUCH_SCALE = floatPreferencesKey("touch_scale")
        val TOUCH_OPACITY = floatPreferencesKey("touch_opacity")
        val TOUCH_VISIBILITY = stringPreferencesKey("touch_visibility_mode")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val AIM_ASSIST = booleanPreferencesKey("aim_assist_enabled")
        val SELECTED_MODE = stringPreferencesKey("selected_game_mode")
        val SELECTED_DIFFICULTY = stringPreferencesKey("selected_difficulty")
        val ACTIVE_CURSES = stringPreferencesKey("active_arena_curses")
        val BESTIARY_KILLS = stringPreferencesKey("bestiary_kills_v1")
        val UNLOCKED_ACHIEVEMENTS = stringPreferencesKey("unlocked_achievements_v1")
        val EQUIPPED_TITLE = stringPreferencesKey("equipped_title")
        val TOTAL_LIFETIME_KILLS = intPreferencesKey("total_lifetime_kills")
        val SELECTED_HERO_CLASS = stringPreferencesKey("selected_hero_class")
        val UNLOCKED_HERO_CLASSES = stringPreferencesKey("unlocked_hero_classes_v1")
        val UNLOCKED_RELICS = stringPreferencesKey("unlocked_relics_v1")
        val RELIC_LEVELS = stringPreferencesKey("relic_levels_v2")
        val EQUIPPED_RELICS = stringPreferencesKey("equipped_relics_v1")
        val BUILD_PRESETS = stringPreferencesKey("build_presets_v1")
        val ACTIVE_PRESET_INDEX = intPreferencesKey("active_preset_index")
    }

    val settingsFlow: Flow<GameSettings> = context.infernalDataStore.data
        .catch { e ->
            if (e is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw e
            }
        }
        .map { prefs -> prefs.toSettings() }

    private fun Preferences.toSettings(): GameSettings {
        val presetName = this[Keys.TOUCH_PRESET]
        val preset = TouchLayoutPreset.entries.firstOrNull { it.name == presetName }
            ?: TouchLayoutPreset.STANDARD
        val visName = this[Keys.TOUCH_VISIBILITY]
        val vis = TouchVisibilityMode.entries.firstOrNull { it.name == visName }
            ?: TouchVisibilityMode.AUTO
        val unlockedRaw = this[Keys.UNLOCKED_SKINS] ?: "EMBER"
        val unlockedSet = unlockedRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet().apply {
            add("EMBER")
        }
        val selected = this[Keys.SELECTED_SKIN] ?: "EMBER"
        val legacyVol = (this[Keys.VOLUME] ?: 0.85f).coerceIn(0f, 1f)
        val sfxVol = (this[Keys.SFX_VOLUME] ?: legacyVol).coerceIn(0f, 1f)
        val ambVol = (this[Keys.AMBIENT_VOLUME] ?: 0.65f).coerceIn(0f, 1f)
        return GameSettings(
            bestTimeSeconds = this[Keys.BEST_TIME] ?: 0.0,
            lookSensitivity = (this[Keys.SENSITIVITY] ?: 1.0f).coerceIn(0.35f, 2.5f),
            sfxVolume = sfxVol,
            ambientVolume = ambVol,
            reverbAmount = (this[Keys.REVERB_AMOUNT] ?: 0.58f).coerceIn(0f, 1f),
            isMuted = this[Keys.MUTED] ?: false,
            fovDegrees = (this[Keys.FOV] ?: 92f).coerceIn(70f, 115f),
            invertY = this[Keys.INVERT_Y] ?: false,
            hapticsEnabled = this[Keys.HAPTICS] ?: true,
            autoFireTouch = this[Keys.AUTO_FIRE_TOUCH] ?: false,
            nativeResolution = this[Keys.NATIVE_RES] ?: true,
            crtFilterEnabled = this[Keys.CRT_FILTER] ?: false,
            selectedSkinName = if (selected in unlockedSet) selected else "EMBER",
            unlockedSkins = unlockedSet,
            weaponStyles = decodeWeaponStyles(this[Keys.WEAPON_STYLES]),
            bestComboRecord = this[Keys.BEST_COMBO] ?: 0,
            bestScoreRecord = this[Keys.BEST_SCORE] ?: 0,
            gemBank = (this[Keys.GEM_BANK] ?: 0).coerceAtLeast(0),
            metaUpgrades = decodeMetaUpgrades(this[Keys.META_UPGRADES]),
            topRuns = decodeTopRuns(this[Keys.TOP_RUNS]),
            touchPreset = preset,
            touchScale = (this[Keys.TOUCH_SCALE] ?: 1.0f).coerceIn(0.75f, 1.35f),
            touchOpacity = (this[Keys.TOUCH_OPACITY] ?: 0.68f).coerceIn(0.25f, 1.0f),
            touchVisibility = vis,
            graphicsQuality = GraphicsQuality.entries.firstOrNull { it.name == this[Keys.GRAPHICS_QUALITY] }
                ?: GraphicsQuality.HIGH,
            showFps = this[Keys.SHOW_FPS] ?: false,
            aimAssistEnabled = this[Keys.AIM_ASSIST] ?: true,
            selectedMode = GameMode.entries.firstOrNull { it.name == this[Keys.SELECTED_MODE] }
                ?: GameMode.SURVIVAL,
            selectedDifficulty = Difficulty.entries.firstOrNull { it.name == this[Keys.SELECTED_DIFFICULTY] }
                ?: Difficulty.NORMAL,
            activeCurses = decodeCurses(this[Keys.ACTIVE_CURSES]),
            bestiaryKills = decodeBestiaryKills(this[Keys.BESTIARY_KILLS]),
            unlockedAchievements = decodeStringSet(this[Keys.UNLOCKED_ACHIEVEMENTS]),
            equippedTitle = this[Keys.EQUIPPED_TITLE] ?: "",
            totalLifetimeKills = (this[Keys.TOTAL_LIFETIME_KILLS] ?: 0).coerceAtLeast(0),
            selectedHeroClass = decodeHeroClass(this[Keys.SELECTED_HERO_CLASS]),
            unlockedHeroClasses = decodeHeroClassSet(this[Keys.UNLOCKED_HERO_CLASSES]),
            unlockedRelics = decodeRelicSet(this[Keys.UNLOCKED_RELICS]),
            relicLevels = decodeRelicLevels(this[Keys.RELIC_LEVELS], decodeRelicSet(this[Keys.UNLOCKED_RELICS])),
            equippedRelics = decodeRelicSet(this[Keys.EQUIPPED_RELICS]),
            buildPresets = decodeBuildPresets(this[Keys.BUILD_PRESETS]),
            activePresetIndex = (this[Keys.ACTIVE_PRESET_INDEX] ?: 0).coerceIn(0, 2)
        )
    }

    private fun decodeTopRuns(raw: String?): List<RunRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size < 4) return@mapNotNull null
            val time = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val kills = parts[1].toIntOrNull() ?: 0
            val combo = parts[2].toIntOrNull() ?: 0
            val wave = parts[3].toIntOrNull() ?: 1
            val bosses = parts.getOrNull(5)?.toIntOrNull() ?: 0
            val score = parts.getOrNull(4)?.toIntOrNull()
                ?: computeRunScore(time, wave, kills, combo, bosses, peakTier = 1)
            RunRecord(time, kills, combo, wave, score, bosses)
        }.sortedByDescending { it.score }.take(5)
    }

    private fun encodeTopRuns(runs: List<RunRecord>): String {
        return runs.take(5).joinToString(";") {
            "${it.timeSeconds}|${it.kills}|${it.bestCombo}|${it.wave}|${it.score}|${it.bossesDefeated}"
        }
    }

    suspend fun saveRunRecord(record: RunRecord): Pair<List<RunRecord>, Int> {
        var updated: List<RunRecord> = emptyList()
        var newGemBank = 0
        context.infernalDataStore.edit { prefs ->
            val current = decodeTopRuns(prefs[Keys.TOP_RUNS])
            updated = (current + record).sortedByDescending { it.score }.take(5)
            prefs[Keys.TOP_RUNS] = encodeTopRuns(updated)
            val bestTime = prefs[Keys.BEST_TIME] ?: 0.0
            if (record.timeSeconds > bestTime) {
                prefs[Keys.BEST_TIME] = record.timeSeconds
            }
            val bestScore = prefs[Keys.BEST_SCORE] ?: 0
            if (record.score > bestScore) {
                prefs[Keys.BEST_SCORE] = record.score
            }
            val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
            newGemBank = curBank + record.gemsCollected.coerceAtLeast(0)
            prefs[Keys.GEM_BANK] = newGemBank
        }
        return updated to newGemBank
    }

    suspend fun purchaseUpgrade(upgrade: MetaUpgrade): Pair<Int, Map<MetaUpgrade, Int>>? {
        var result: Pair<Int, Map<MetaUpgrade, Int>>? = null
        context.infernalDataStore.edit { prefs ->
            val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
            val curMap = decodeMetaUpgrades(prefs[Keys.META_UPGRADES]).toMutableMap()
            val curLvl = curMap[upgrade] ?: 0
            val cost = upgrade.costForNextLevel(curLvl) ?: return@edit
            if (curBank < cost) return@edit
            val nextBank = curBank - cost
            curMap[upgrade] = curLvl + 1
            prefs[Keys.GEM_BANK] = nextBank
            prefs[Keys.META_UPGRADES] = encodeMetaUpgrades(curMap)
            result = nextBank to curMap
        }
        return result
    }

    suspend fun addGemsToBank(gems: Int): Int {
        val add = gems.coerceAtLeast(0)
        var nextBank = 0
        context.infernalDataStore.edit { prefs ->
            val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
            nextBank = curBank + add
            if (add > 0) {
                prefs[Keys.GEM_BANK] = nextBank
            }
        }
        return nextBank
    }

    suspend fun saveBestTimeIfGreater(timeSeconds: Double): Boolean {
        var updated = false
        context.infernalDataStore.edit { prefs ->
            val current = prefs[Keys.BEST_TIME] ?: 0.0
            if (timeSeconds > current) {
                prefs[Keys.BEST_TIME] = timeSeconds
                updated = true
            }
        }
        return updated
    }

    suspend fun unlockSkin(skinName: String) {
        context.infernalDataStore.edit { prefs ->
            val current = (prefs[Keys.UNLOCKED_SKINS] ?: "EMBER")
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            current.add("EMBER")
            current.add(skinName)
            prefs[Keys.UNLOCKED_SKINS] = current.joinToString(",")
        }
    }

    suspend fun unlockOrUpgradeRelic(node: RelicNode): QuadRelicResult? {
        var result: QuadRelicResult? = null
        context.infernalDataStore.edit { prefs ->
            val legacy = decodeRelicSet(prefs[Keys.UNLOCKED_RELICS])
            val levels = decodeRelicLevels(prefs[Keys.RELIC_LEVELS], legacy).toMutableMap()
            val curLv = levels[node.name] ?: 0
            if (curLv == 0 && !node.isReadyToUnlock(levels)) return@edit
            val cost = node.costForNextLevel(curLv) ?: return@edit
            val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
            if (curBank < cost) return@edit
            val nextBank = curBank - cost
            val nextLv = curLv + 1
            levels[node.name] = nextLv
            val unlocked = levels.keys.toSet()
            val equipped = decodeRelicSet(prefs[Keys.EQUIPPED_RELICS]).toMutableSet()
            if (curLv == 0 && equipped.size < 3) {
                equipped.add(node.name)
            }
            prefs[Keys.GEM_BANK] = nextBank
            prefs[Keys.RELIC_LEVELS] = encodeRelicLevels(levels)
            prefs[Keys.UNLOCKED_RELICS] = encodeStringSet(unlocked)
            prefs[Keys.EQUIPPED_RELICS] = encodeStringSet(equipped)
            result = QuadRelicResult(nextBank, unlocked, levels, equipped)
        }
        return result
    }

    suspend fun resetRelicTree(): Int {
        var refunded = 0
        context.infernalDataStore.edit { prefs ->
            val legacy = decodeRelicSet(prefs[Keys.UNLOCKED_RELICS])
            val levels = decodeRelicLevels(prefs[Keys.RELIC_LEVELS], legacy)
            refunded = RelicNode.totalRefundGems(levels)
            if (refunded <= 0 && levels.isEmpty()) return@edit
            val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
            prefs[Keys.GEM_BANK] = curBank + refunded
            prefs[Keys.RELIC_LEVELS] = ""
            prefs[Keys.UNLOCKED_RELICS] = ""
            prefs[Keys.EQUIPPED_RELICS] = ""
            // Clear relics inside presets while preserving chosen classes
            val cleanedPresets = decodeBuildPresets(prefs[Keys.BUILD_PRESETS]).map {
                it.copy(equippedRelicIds = emptySet())
            }
            prefs[Keys.BUILD_PRESETS] = encodeBuildPresets(cleanedPresets)
        }
        return refunded
    }

    suspend fun unlockHeroClassByGems(heroClass: HeroClass): Pair<Int, Set<String>>? {
        var result: Pair<Int, Set<String>>? = null
        context.infernalDataStore.edit { prefs ->
            val unlocked = decodeHeroClassSet(prefs[Keys.UNLOCKED_HERO_CLASSES]).toMutableSet()
            if (heroClass.name in unlocked) return@edit
            val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
            if (curBank < heroClass.unlockCostGems) return@edit
            val nextBank = curBank - heroClass.unlockCostGems
            unlocked.add(heroClass.name)
            prefs[Keys.GEM_BANK] = nextBank
            prefs[Keys.UNLOCKED_HERO_CLASSES] = encodeStringSet(unlocked)
            prefs[Keys.SELECTED_HERO_CLASS] = heroClass.name
            result = nextBank to unlocked
        }
        return result
    }

    suspend fun unlockHeroClassFree(heroClass: HeroClass): Set<String> {
        var unlockedOut: Set<String> = emptySet()
        context.infernalDataStore.edit { prefs ->
            val unlocked = decodeHeroClassSet(prefs[Keys.UNLOCKED_HERO_CLASSES]).toMutableSet()
            unlocked.add(heroClass.name)
            prefs[Keys.UNLOCKED_HERO_CLASSES] = encodeStringSet(unlocked)
            unlockedOut = unlocked
        }
        return unlockedOut
    }

    data class QuadRelicResult(
        val gemBank: Int,
        val unlockedRelics: Set<String>,
        val relicLevels: Map<String, Int>,
        val equippedRelics: Set<String>
    )

    suspend fun saveBestComboIfGreater(combo: Int) {
        context.infernalDataStore.edit { prefs ->
            val current = prefs[Keys.BEST_COMBO] ?: 0
            if (combo > current) prefs[Keys.BEST_COMBO] = combo
        }
    }

    suspend fun recordProgressionDelta(
        killDelta: Map<String, Int>,
        newAchievements: Set<String>
    ): Int {
        var bonusGems = 0
        context.infernalDataStore.edit { prefs ->
            if (killDelta.isNotEmpty()) {
                val curBestiary = decodeBestiaryKills(prefs[Keys.BESTIARY_KILLS]).toMutableMap()
                var addedTotal = 0
                for ((k, v) in killDelta) {
                    if (v > 0) {
                        curBestiary[k] = (curBestiary[k] ?: 0) + v
                        addedTotal += v
                    }
                }
                prefs[Keys.BESTIARY_KILLS] = encodeBestiaryKills(curBestiary)
                val prevTotal = (prefs[Keys.TOTAL_LIFETIME_KILLS] ?: 0).coerceAtLeast(0)
                prefs[Keys.TOTAL_LIFETIME_KILLS] = prevTotal + addedTotal
            }
            if (newAchievements.isNotEmpty()) {
                val curAch = decodeStringSet(prefs[Keys.UNLOCKED_ACHIEVEMENTS]).toMutableSet()
                for (id in newAchievements) {
                    if (curAch.add(id)) {
                        val def = AchievementCatalog.byId(id)
                        if (def != null) bonusGems += def.gemReward
                    }
                }
                prefs[Keys.UNLOCKED_ACHIEVEMENTS] = encodeStringSet(curAch)
                if (bonusGems > 0) {
                    val curBank = (prefs[Keys.GEM_BANK] ?: 0).coerceAtLeast(0)
                    prefs[Keys.GEM_BANK] = curBank + bonusGems
                }
            }
        }
        return bonusGems
    }

    suspend fun updateSettings(transform: (GameSettings) -> GameSettings) {
        context.infernalDataStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[Keys.SENSITIVITY] = next.lookSensitivity.coerceIn(0.35f, 2.5f)
            prefs[Keys.SFX_VOLUME] = next.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.AMBIENT_VOLUME] = next.ambientVolume.coerceIn(0f, 1f)
            prefs[Keys.REVERB_AMOUNT] = next.reverbAmount.coerceIn(0f, 1f)
            prefs[Keys.VOLUME] = next.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.MUTED] = next.isMuted
            prefs[Keys.FOV] = next.fovDegrees.coerceIn(70f, 115f)
            prefs[Keys.INVERT_Y] = next.invertY
            prefs[Keys.HAPTICS] = next.hapticsEnabled
            prefs[Keys.AUTO_FIRE_TOUCH] = next.autoFireTouch
            prefs[Keys.NATIVE_RES] = next.nativeResolution
            prefs[Keys.CRT_FILTER] = next.crtFilterEnabled
            prefs[Keys.SELECTED_SKIN] = next.selectedSkinName
            prefs[Keys.UNLOCKED_SKINS] = next.unlockedSkins.ifEmpty { setOf("EMBER") }.joinToString(",")
            prefs[Keys.WEAPON_STYLES] = encodeWeaponStyles(next.weaponStyles)
            prefs[Keys.BEST_COMBO] = next.bestComboRecord
            prefs[Keys.BEST_SCORE] = next.bestScoreRecord
            prefs[Keys.GEM_BANK] = next.gemBank.coerceAtLeast(0)
            prefs[Keys.META_UPGRADES] = encodeMetaUpgrades(next.metaUpgrades)
            prefs[Keys.TOP_RUNS] = encodeTopRuns(next.topRuns)
            prefs[Keys.TOUCH_PRESET] = next.touchPreset.name
            prefs[Keys.TOUCH_SCALE] = next.touchScale.coerceIn(0.75f, 1.35f)
            prefs[Keys.TOUCH_OPACITY] = next.touchOpacity.coerceIn(0.25f, 1.0f)
            prefs[Keys.TOUCH_VISIBILITY] = next.touchVisibility.name
            prefs[Keys.GRAPHICS_QUALITY] = next.graphicsQuality.name
            prefs[Keys.SHOW_FPS] = next.showFps
            prefs[Keys.AIM_ASSIST] = next.aimAssistEnabled
            prefs[Keys.SELECTED_MODE] = next.selectedMode.name
            prefs[Keys.SELECTED_DIFFICULTY] = next.selectedDifficulty.name
            prefs[Keys.ACTIVE_CURSES] = encodeCurses(next.activeCurses)
            prefs[Keys.BESTIARY_KILLS] = encodeBestiaryKills(next.bestiaryKills)
            prefs[Keys.UNLOCKED_ACHIEVEMENTS] = encodeStringSet(next.unlockedAchievements)
            prefs[Keys.EQUIPPED_TITLE] = next.equippedTitle
            prefs[Keys.TOTAL_LIFETIME_KILLS] = next.totalLifetimeKills.coerceAtLeast(0)
            prefs[Keys.SELECTED_HERO_CLASS] = next.selectedHeroClass.name
            prefs[Keys.UNLOCKED_HERO_CLASSES] = encodeStringSet(next.unlockedHeroClasses)
            prefs[Keys.UNLOCKED_RELICS] = encodeStringSet(next.unlockedRelics)
            prefs[Keys.RELIC_LEVELS] = encodeRelicLevels(next.relicLevels)
            prefs[Keys.EQUIPPED_RELICS] = encodeStringSet(next.equippedRelics)
            prefs[Keys.BUILD_PRESETS] = encodeBuildPresets(next.buildPresets)
            prefs[Keys.ACTIVE_PRESET_INDEX] = next.activePresetIndex.coerceIn(0, 2)
        }
    }
}
