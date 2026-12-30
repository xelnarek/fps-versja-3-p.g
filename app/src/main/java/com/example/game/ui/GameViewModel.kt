package com.example.game.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.audio.GameHaptics
import com.example.game.audio.ProceduralAudioEngine
import com.example.game.data.AchievementCatalog
import com.example.game.data.ArenaCurse
import com.example.game.data.Difficulty
import com.example.game.data.GameMode
import com.example.game.data.GamePhase
import com.example.game.data.GameSettings
import com.example.game.data.GraphicsQuality
import com.example.game.data.HeroClass
import com.example.game.data.HudSnapshot
import com.example.game.data.LiveToast
import com.example.game.data.MetaUpgrade
import com.example.game.data.RelicNode
import com.example.game.data.SettingsRepository
import com.example.game.data.TouchLayoutPreset
import com.example.game.data.TouchVisibilityMode
import com.example.game.data.dailyCursesForToday
import com.example.game.engine.GameSimulation
import com.example.game.engine.InputController
import com.example.game.engine.RetroPalettePreset
import com.example.game.engine.TrailStyle
import com.example.game.engine.WeaponSkin
import com.example.game.engine.WeaponSlotStyle
import com.example.game.engine.WeaponStyleSlot
import com.example.game.engine.defaultStyleForSlot
import com.example.game.engine.defaultWeaponStyles
import com.example.game.render.RetroGlRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application.applicationContext)

    val input = InputController()
    val audio = ProceduralAudioEngine()
    val haptics = GameHaptics(application.applicationContext)

    private val _settings = MutableStateFlow(GameSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _hud = MutableStateFlow(HudSnapshot())
    val hud: StateFlow<HudSnapshot> = _hud.asStateFlow()
    private val _liveToast = MutableStateFlow<LiveToast?>(null)
    val liveToast: StateFlow<LiveToast?> = _liveToast.asStateFlow()
    private var toastSeq = 0L
    private var lastProcessedRunToken = 0
    private var lastEvolvedMaskSeen = 0
    private var announcedBestTimeThisRun = false
    private val midRunAwardedAch = HashSet<String>()
    private val toastQueue = ArrayDeque<LiveToast>()
    private var toastTimerJobActive = false

    val simulation = GameSimulation(
        input = input,
        audio = audio,
        haptics = haptics,
        onBestTimeCandidate = { time ->
            viewModelScope.launch {
                val saved = repository.saveBestTimeIfGreater(time)
                if (saved) {
                    _settings.value = _settings.value.copy(bestTimeSeconds = time)
                }
            }
        },
        onPhaseChanged = { phase ->
            onPhaseUpdate?.invoke(phase)
        },
        onSkinUnlocked = { skin ->
            viewModelScope.launch {
                repository.unlockSkin(skin.name)
                val updated = _settings.value.unlockedSkins + skin.name
                _settings.value = _settings.value.copy(unlockedSkins = updated)
            }
        },
        onBestComboCandidate = { combo ->
            viewModelScope.launch {
                repository.saveBestComboIfGreater(combo)
                if (combo > _settings.value.bestComboRecord) {
                    _settings.value = _settings.value.copy(bestComboRecord = combo)
                }
            }
        },
        onRunFinished = { record ->
            viewModelScope.launch {
                val (updatedRuns, updatedGemBank) = repository.saveRunRecord(record)
                val updatedBest = maxOf(_settings.value.bestTimeSeconds, record.timeSeconds)
                val updatedBestScore = maxOf(_settings.value.bestScoreRecord, record.score)
                _settings.value = _settings.value.copy(
                    bestTimeSeconds = updatedBest,
                    bestScoreRecord = updatedBestScore,
                    gemBank = updatedGemBank,
                    topRuns = updatedRuns
                )
            }
        },
        onAbandonRunGems = { earned ->
            viewModelScope.launch {
                val updatedGemBank = repository.addGemsToBank(earned)
                _settings.value = _settings.value.copy(gemBank = updatedGemBank)
            }
        }
    )

    val renderer = RetroGlRenderer(simulation)

    var onPhaseUpdate: ((GamePhase) -> Unit)? = null

    init {
        viewModelScope.launch {
            repository.settingsFlow.collect { s ->
                _settings.value = s
                applySettingsToEngine(s)
            }
        }
        // Poll simulation snapshot at ~30-60 Hz for crisp tabular timer display
        viewModelScope.launch {
            while (isActive) {
                val snap = simulation.latestHud.copy(fps = renderer.measuredFps)
                _hud.value = snap
                if (snap.phase == GamePhase.PLAYING) {
                    checkMidRunToasts(snap)
                } else if (snap.phase == GamePhase.TITLE) {
                    lastEvolvedMaskSeen = 0
                    announcedBestTimeThisRun = false
                    midRunAwardedAch.clear()
                }
                if (snap.runFinishedToken > lastProcessedRunToken && snap.phase == GamePhase.DEAD) {
                    lastProcessedRunToken = snap.runFinishedToken
                    evaluateAndPersistRunProgression(snap)
                }
                delay(16L)
            }
        }
        audio.start()
    }

    private fun evaluateAndPersistRunProgression(snap: HudSnapshot) {
        val current = _settings.value
        val delta = snap.runBestiaryDelta
        val nextKillsTotal = current.totalLifetimeKills + delta.values.sum()
        val newUnlocks = LinkedHashSet<String>()

        fun maybeUnlock(id: String, cond: Boolean) {
            if (cond && id !in current.unlockedAchievements) newUnlocks.add(id)
        }

        val cursesActive = if (current.selectedMode == GameMode.DAILY) dailyCursesForToday() else current.activeCurses
        maybeUnlock("FIRST_BLOOD", nextKillsTotal >= 25)
        maybeUnlock("SLAYER_200", nextKillsTotal >= 200)
        maybeUnlock("FIRST_EVO", snap.runEvolvedCount >= 1)
        maybeUnlock("EVO_MASTER", snap.runEvolvedCount >= 2)
        maybeUnlock("BOSS_SLAYER", snap.runBossesDefeated >= 1)
        maybeUnlock("BOSS_RUSH_RUN", current.selectedMode == GameMode.BOSS_RUSH && snap.runBossesDefeated >= 1)
        maybeUnlock("CHRONO_ADEPT", snap.runChronoDodges >= 3)
        maybeUnlock("COMBO_15", snap.bestCombo >= 15)
        maybeUnlock("CURSED_VICTORY", cursesActive.size >= 2 && snap.elapsedSeconds >= 45.0)
        maybeUnlock("NIGHTMARE_WALKER", current.selectedDifficulty == Difficulty.NIGHTMARE && snap.elapsedSeconds >= 45.0)
        maybeUnlock("DAILY_CHALLENGER", current.selectedMode == GameMode.DAILY)
        maybeUnlock("SYNERGY_SPARK", snap.runSynergyTriggers >= 1)

        if (delta.isEmpty() && newUnlocks.isEmpty()) return
        viewModelScope.launch {
            val bonusGems = repository.recordProgressionDelta(delta, newUnlocks)
            val mergedKills = current.bestiaryKills.toMutableMap()
            for ((k, v) in delta) {
                if (v > 0) mergedKills[k] = (mergedKills[k] ?: 0) + v
            }
            var updatedClasses = _settings.value.unlockedHeroClasses
            if (newUnlocks.isNotEmpty()) {
                for (hc in HeroClass.entries) {
                    val achId = hc.unlockAchievementId
                    if (achId != null && achId in newUnlocks && hc.name !in updatedClasses) {
                        updatedClasses = repository.unlockHeroClassFree(hc)
                        pushLiveToast("NOWA KLASA!", hc.label, hc.accentHex, isAchievement = true)
                    }
                }
            }
            _settings.value = _settings.value.copy(
                bestiaryKills = mergedKills,
                totalLifetimeKills = nextKillsTotal,
                unlockedAchievements = _settings.value.unlockedAchievements + newUnlocks,
                unlockedHeroClasses = updatedClasses,
                gemBank = _settings.value.gemBank + bonusGems
            )
            if (newUnlocks.isNotEmpty()) {
                audio.playLevelUpChord(3)
                haptics.levelUp()
            }
        }
    }

    private fun applySettingsToEngine(s: GameSettings) {
        simulation.bestTimeSeconds = maxOf(simulation.bestTimeSeconds, s.bestTimeSeconds)
        simulation.lookSensitivity = s.lookSensitivity
        simulation.fovDegrees = s.fovDegrees
        simulation.invertY = s.invertY
        simulation.autoFireTouch = s.autoFireTouch
        simulation.crtFilterEnabled = s.crtFilterEnabled
        simulation.nativeResolution = s.nativeResolution
        simulation.graphicsQuality = s.graphicsQuality
        simulation.aimAssistEnabled = s.aimAssistEnabled
        simulation.selectedMode = s.selectedMode
        simulation.selectedDifficulty = s.selectedDifficulty
        simulation.selectedCurses = s.activeCurses
        simulation.selectedHeroClass = if (s.selectedHeroClass.name in s.unlockedHeroClasses) {
            s.selectedHeroClass
        } else {
            HeroClass.SHADOW_HUNTER
        }
        simulation.equippedRelics = s.equippedRelics
        simulation.relicLevels = s.relicLevels
        simulation.unlockedSkinNames = s.unlockedSkins + "EMBER"
        val resolvedSkin = WeaponSkin.entries.firstOrNull { it.name == s.selectedSkinName } ?: WeaponSkin.EMBER
        simulation.activeSkin = if (resolvedSkin.name in simulation.unlockedSkinNames) resolvedSkin else WeaponSkin.EMBER
        simulation.weaponStyles = s.weaponStyles
        simulation.setMetaUpgrades(s.metaUpgrades)
        haptics.enabled = s.hapticsEnabled
        audio.sfxVolume = s.sfxVolume
        audio.ambientVolume = s.ambientVolume
        audio.reverbAmount = s.reverbAmount
        audio.isMuted = s.isMuted
    }

    fun startPlay() {
        lastEvolvedMaskSeen = 0
        announcedBestTimeThisRun = false
        midRunAwardedAch.clear()
        simulation.startNewRun()
    }

    private fun pushLiveToast(title: String, subtitle: String, accentHex: Long, isAchievement: Boolean = false) {
        val toast = LiveToast(id = ++toastSeq, title = title, subtitle = subtitle, accentHex = accentHex, isAchievement = isAchievement)
        toastQueue.addLast(toast)
        if (!toastTimerJobActive) {
            toastTimerJobActive = true
            viewModelScope.launch {
                while (toastQueue.isNotEmpty()) {
                    _liveToast.value = toastQueue.removeFirst()
                    delay(3200L)
                }
                _liveToast.value = null
                toastTimerJobActive = false
            }
        }
    }

    private fun checkMidRunToasts(snap: HudSnapshot) {
        val s = _settings.value
        if (!announcedBestTimeThisRun && s.bestTimeSeconds > 8.0 && snap.elapsedSeconds > s.bestTimeSeconds) {
            announcedBestTimeThisRun = true
            pushLiveToast("NOWY REKORD!", "Przebito najlepszy czas biegu!", 0xFFFFD84AL)
            audio.playLevelUpChord(4)
        }
        if (snap.evolvedWeaponMask != lastEvolvedMaskSeen && snap.activeWeaponEvolvedName.isNotEmpty()) {
            lastEvolvedMaskSeen = snap.evolvedWeaponMask
            pushLiveToast("EWOLUCJA BRONI!", snap.activeWeaponEvolvedName, 0xFFFF9F2EL)
        }
        fun checkAch(id: String, cond: Boolean) {
            if (!cond || id in s.unlockedAchievements || id in midRunAwardedAch) return
            midRunAwardedAch.add(id)
            val def = AchievementCatalog.ALL.firstOrNull { it.id == id }
            if (def != null) {
                pushLiveToast("OSIĄGNIĘCIE: ${def.title}", "+${def.gemReward} klejnotów krwi", 0xFFFFD84AL, isAchievement = true)
            }
            viewModelScope.launch {
                val bonus = repository.recordProgressionDelta(emptyMap(), setOf(id))
                var updatedClasses = _settings.value.unlockedHeroClasses
                for (hc in HeroClass.entries) {
                    if (hc.unlockAchievementId == id && hc.name !in updatedClasses) {
                        updatedClasses = repository.unlockHeroClassFree(hc)
                        pushLiveToast("NOWA KLASA!", hc.label, hc.accentHex, isAchievement = true)
                    }
                }
                _settings.value = _settings.value.copy(
                    unlockedAchievements = _settings.value.unlockedAchievements + id,
                    unlockedHeroClasses = updatedClasses,
                    gemBank = _settings.value.gemBank + bonus
                )
            }
            audio.playLevelUpChord(3)
            haptics.levelUp()
        }
        checkAch("FIRST_BLOOD", s.totalLifetimeKills + snap.totalKills >= 25)
        checkAch("FIRST_EVO", snap.runEvolvedCount >= 1)
        checkAch("EVO_MASTER", snap.runEvolvedCount >= 2)
        checkAch("BOSS_SLAYER", snap.runBossesDefeated >= 1)
        checkAch("CHRONO_ADEPT", snap.runChronoDodges >= 3)
        checkAch("COMBO_15", snap.bestCombo >= 15)
        checkAch("SYNERGY_SPARK", snap.runSynergyTriggers >= 1)
    }

    fun selectHeroClass(heroClass: HeroClass) {
        val current = _settings.value
        val isUnlocked = heroClass == HeroClass.SHADOW_HUNTER || heroClass.name in current.unlockedHeroClasses
        if (!isUnlocked) {
            val achId = heroClass.unlockAchievementId
            if (achId != null && achId in current.unlockedAchievements) {
                viewModelScope.launch {
                    val unlockedSet = repository.unlockHeroClassFree(heroClass)
                    _settings.value = _settings.value.copy(
                        unlockedHeroClasses = unlockedSet,
                        selectedHeroClass = heroClass
                    )
                    simulation.selectedHeroClass = heroClass
                    repository.updateSettings { it.copy(selectedHeroClass = heroClass) }
                    audio.playLevelUpChord(3)
                    haptics.levelUp()
                }
            }
            return
        }
        _settings.value = current.copy(selectedHeroClass = heroClass)
        simulation.selectedHeroClass = heroClass
        viewModelScope.launch { repository.updateSettings { it.copy(selectedHeroClass = heroClass) } }
    }

    fun unlockHeroClassByGems(heroClass: HeroClass) {
        viewModelScope.launch {
            val res = repository.unlockHeroClassByGems(heroClass) ?: return@launch
            val (newBank, newUnlocked) = res
            _settings.value = _settings.value.copy(
                gemBank = newBank,
                unlockedHeroClasses = newUnlocked,
                selectedHeroClass = heroClass
            )
            simulation.selectedHeroClass = heroClass
            audio.playLevelUpChord(3)
            haptics.levelUp()
            pushLiveToast("ODBLOKOWANO KLASĘ!", heroClass.label, heroClass.accentHex, isAchievement = true)
        }
    }

    fun unlockOrUpgradeRelic(node: RelicNode) {
        viewModelScope.launch {
            val res = repository.unlockOrUpgradeRelic(node) ?: return@launch
            val prevLv = _settings.value.relicLevels[node.name] ?: 0
            val newLv = res.relicLevels[node.name] ?: 1
            _settings.value = _settings.value.copy(
                gemBank = res.gemBank,
                unlockedRelics = res.unlockedRelics,
                relicLevels = res.relicLevels,
                equippedRelics = res.equippedRelics
            )
            simulation.relicLevels = res.relicLevels
            simulation.equippedRelics = res.equippedRelics
            audio.playLevelUpChord(if (newLv >= node.maxLevel) 4 else 2)
            haptics.levelUp()
            val title = if (prevLv == 0) "RELIKT ODBLOKOWANY" else "RELIKT ULEPSZONY"
            pushLiveToast(title, "${node.title} (Poz. $newLv/${node.maxLevel})", node.branch.accentHex)
        }
    }

    fun resetRelicTree() {
        viewModelScope.launch {
            val refund = repository.resetRelicTree()
            if (refund <= 0) return@launch
            val current = _settings.value
            val cleanedPresets = current.buildPresets.map { it.copy(equippedRelicIds = emptySet()) }
            _settings.value = current.copy(
                gemBank = current.gemBank + refund,
                unlockedRelics = emptySet(),
                relicLevels = emptyMap(),
                equippedRelics = emptySet(),
                buildPresets = cleanedPresets
            )
            simulation.relicLevels = emptyMap()
            simulation.equippedRelics = emptySet()
            audio.playLevelUpChord(2)
            haptics.levelUp()
            pushLiveToast("ZWROT KLEJNOTÓW", "+$refund klejnotów krwi", 0xFFFFD84AL)
        }
    }

    fun toggleEquipRelic(node: RelicNode) {
        val current = _settings.value
        if (node.name !in current.unlockedRelics) return
        val next = if (node.name in current.equippedRelics) {
            current.equippedRelics - node.name
        } else if (current.equippedRelics.size < 3) {
            current.equippedRelics + node.name
        } else {
            return
        }
        _settings.value = current.copy(equippedRelics = next)
        simulation.equippedRelics = next
        viewModelScope.launch { repository.updateSettings { it.copy(equippedRelics = next) } }
    }

    fun applyBuildPreset(slotIndex: Int) {
        val current = _settings.value
        val preset = current.buildPresets.firstOrNull { it.slotIndex == slotIndex } ?: return
        val targetHero = HeroClass.entries.firstOrNull { it.name == preset.heroClassName } ?: HeroClass.SHADOW_HUNTER
        val resolvedHero = if (targetHero == HeroClass.SHADOW_HUNTER || targetHero.name in current.unlockedHeroClasses) {
            targetHero
        } else {
            current.selectedHeroClass
        }
        val validRelics = preset.equippedRelicIds
            .filter { it in current.unlockedRelics }
            .take(3)
            .toSet()
        _settings.value = current.copy(
            activePresetIndex = slotIndex.coerceIn(0, 2),
            selectedHeroClass = resolvedHero,
            equippedRelics = validRelics
        )
        simulation.selectedHeroClass = resolvedHero
        simulation.equippedRelics = validRelics
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    activePresetIndex = slotIndex.coerceIn(0, 2),
                    selectedHeroClass = resolvedHero,
                    equippedRelics = validRelics
                )
            }
        }
    }

    fun saveBuildPreset(slotIndex: Int) {
        val current = _settings.value
        val idx = slotIndex.coerceIn(0, 2)
        val updatedPresets = current.buildPresets.map { p ->
            if (p.slotIndex == idx) {
                p.copy(
                    heroClassName = current.selectedHeroClass.name,
                    equippedRelicIds = current.equippedRelics.take(3).toSet()
                )
            } else p
        }
        _settings.value = current.copy(
            buildPresets = updatedPresets,
            activePresetIndex = idx
        )
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(buildPresets = updatedPresets, activePresetIndex = idx)
            }
        }
        val presetLabel = updatedPresets.firstOrNull { it.slotIndex == idx }?.label ?: "ZESTAW ${idx + 1}"
        pushLiveToast("ZAPISANO ZESTAW", "$presetLabel · ${current.selectedHeroClass.shortLabel}", 0xFF33E2FF)
    }

    fun pauseGame() {
        simulation.setPaused(true)
    }

    fun resumeGame() {
        simulation.setPaused(false)
    }

    fun restartGame() {
        simulation.startNewRun()
    }

    fun setSensitivity(value: Float) {
        val clamped = value.coerceIn(0.35f, 2.5f)
        _settings.value = _settings.value.copy(lookSensitivity = clamped)
        simulation.lookSensitivity = clamped
        viewModelScope.launch { repository.updateSettings { it.copy(lookSensitivity = clamped) } }
    }

    fun setSfxVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        val mute = clamped <= 0.001f && _settings.value.ambientVolume <= 0.001f
        _settings.value = _settings.value.copy(sfxVolume = clamped, isMuted = mute)
        audio.sfxVolume = clamped
        audio.isMuted = mute
        viewModelScope.launch { repository.updateSettings { it.copy(sfxVolume = clamped, isMuted = mute) } }
    }

    fun setAmbientVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        val mute = clamped <= 0.001f && _settings.value.sfxVolume <= 0.001f
        _settings.value = _settings.value.copy(ambientVolume = clamped, isMuted = mute)
        audio.ambientVolume = clamped
        audio.isMuted = mute
        viewModelScope.launch { repository.updateSettings { it.copy(ambientVolume = clamped, isMuted = mute) } }
    }

    fun setCrtFilter(enabled: Boolean) {
        _settings.value = _settings.value.copy(crtFilterEnabled = enabled)
        simulation.crtFilterEnabled = enabled
        viewModelScope.launch { repository.updateSettings { it.copy(crtFilterEnabled = enabled) } }
    }

    fun setNativeResolution(enabled: Boolean) {
        _settings.value = _settings.value.copy(nativeResolution = enabled)
        simulation.nativeResolution = enabled
        viewModelScope.launch { repository.updateSettings { it.copy(nativeResolution = enabled) } }
    }

    fun setReverbAmount(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _settings.value = _settings.value.copy(reverbAmount = clamped)
        audio.reverbAmount = clamped
        viewModelScope.launch { repository.updateSettings { it.copy(reverbAmount = clamped) } }
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        _settings.value = _settings.value.copy(graphicsQuality = quality)
        simulation.graphicsQuality = quality
        viewModelScope.launch { repository.updateSettings { it.copy(graphicsQuality = quality) } }
    }

    fun setShowFps(enabled: Boolean) {
        _settings.value = _settings.value.copy(showFps = enabled)
        viewModelScope.launch { repository.updateSettings { it.copy(showFps = enabled) } }
    }

    fun setAimAssistEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(aimAssistEnabled = enabled)
        simulation.aimAssistEnabled = enabled
        viewModelScope.launch { repository.updateSettings { it.copy(aimAssistEnabled = enabled) } }
    }

    fun setSelectedMode(mode: GameMode) {
        _settings.value = _settings.value.copy(selectedMode = mode)
        simulation.selectedMode = mode
        viewModelScope.launch { repository.updateSettings { it.copy(selectedMode = mode) } }
    }

    fun setSelectedDifficulty(difficulty: Difficulty) {
        _settings.value = _settings.value.copy(selectedDifficulty = difficulty)
        simulation.selectedDifficulty = difficulty
        viewModelScope.launch { repository.updateSettings { it.copy(selectedDifficulty = difficulty) } }
    }

    fun toggleCurse(curse: ArenaCurse) {
        val current = _settings.value.activeCurses
        val next = if (curse in current) current - curse else current + curse
        _settings.value = _settings.value.copy(activeCurses = next)
        simulation.selectedCurses = next
        viewModelScope.launch { repository.updateSettings { it.copy(activeCurses = next) } }
    }

    fun equipTitle(title: String) {
        _settings.value = _settings.value.copy(equippedTitle = title)
        viewModelScope.launch { repository.updateSettings { it.copy(equippedTitle = title) } }
    }

    fun previewBestiaryAudio(entryId: String) {
        audio.playBestiaryPreview(entryId)
        haptics.armorHit()
    }

    fun previewWeaponAudio(mode: com.example.game.engine.WeaponMode, evolved: Boolean) {
        audio.playWeaponPreview(mode, evolved)
        if (evolved) haptics.critHit() else haptics.homingShot()
    }

    fun toggleMute() {
        val next = !_settings.value.isMuted
        _settings.value = _settings.value.copy(isMuted = next)
        audio.isMuted = next
        viewModelScope.launch { repository.updateSettings { it.copy(isMuted = next) } }
    }

    fun setFov(value: Float) {
        val clamped = value.coerceIn(70f, 115f)
        _settings.value = _settings.value.copy(fovDegrees = clamped)
        simulation.fovDegrees = clamped
        viewModelScope.launch { repository.updateSettings { it.copy(fovDegrees = clamped) } }
    }

    fun setInvertY(enabled: Boolean) {
        _settings.value = _settings.value.copy(invertY = enabled)
        simulation.invertY = enabled
        viewModelScope.launch { repository.updateSettings { it.copy(invertY = enabled) } }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(hapticsEnabled = enabled)
        haptics.enabled = enabled
        viewModelScope.launch { repository.updateSettings { it.copy(hapticsEnabled = enabled) } }
    }

    fun setAutoFireTouch(enabled: Boolean) {
        _settings.value = _settings.value.copy(autoFireTouch = enabled)
        simulation.autoFireTouch = enabled
        viewModelScope.launch { repository.updateSettings { it.copy(autoFireTouch = enabled) } }
    }

    fun selectWeaponSkin(skin: WeaponSkin) {
        if (skin.name !in _settings.value.unlockedSkins && skin != WeaponSkin.EMBER) return
        _settings.value = _settings.value.copy(selectedSkinName = skin.name)
        simulation.activeSkin = skin
        viewModelScope.launch { repository.updateSettings { it.copy(selectedSkinName = skin.name) } }
    }

    private fun commitWeaponStyles(updated: Map<WeaponStyleSlot, WeaponSlotStyle>) {
        _settings.value = _settings.value.copy(weaponStyles = updated)
        simulation.weaponStyles = updated
        viewModelScope.launch { repository.updateSettings { it.copy(weaponStyles = updated) } }
    }

    fun selectSlotPreset(slot: WeaponStyleSlot, preset: RetroPalettePreset) {
        val current = _settings.value.weaponStyles[slot] ?: defaultStyleForSlot(slot)
        val updated = _settings.value.weaponStyles.toMutableMap()
        updated[slot] = current.copy(
            useCustomColor = true,
            r = preset.r,
            g = preset.g,
            b = preset.b,
            presetId = preset.id
        )
        commitWeaponStyles(updated)
    }

    fun updateSlotRgb(slot: WeaponStyleSlot, r: Float, g: Float, b: Float) {
        val current = _settings.value.weaponStyles[slot] ?: defaultStyleForSlot(slot)
        val updated = _settings.value.weaponStyles.toMutableMap()
        updated[slot] = current.copy(
            useCustomColor = true,
            r = r.coerceIn(0.05f, 1f),
            g = g.coerceIn(0.05f, 1f),
            b = b.coerceIn(0.05f, 1f),
            presetId = "CUSTOM"
        )
        commitWeaponStyles(updated)
    }

    fun updateSlotTrail(slot: WeaponStyleSlot, style: TrailStyle, intensity: Float) {
        val current = _settings.value.weaponStyles[slot] ?: defaultStyleForSlot(slot)
        val updated = _settings.value.weaponStyles.toMutableMap()
        updated[slot] = current.copy(
            trailStyle = style,
            trailIntensity = intensity.coerceIn(0.3f, 1f)
        )
        commitWeaponStyles(updated)
    }

    fun applyStyleToDaggerTiers(sourceSlot: WeaponStyleSlot) {
        val src = _settings.value.weaponStyles[sourceSlot] ?: defaultStyleForSlot(sourceSlot)
        val updated = _settings.value.weaponStyles.toMutableMap()
        listOf(
            WeaponStyleSlot.DAGGER_T1,
            WeaponStyleSlot.DAGGER_T2,
            WeaponStyleSlot.DAGGER_T3,
            WeaponStyleSlot.DAGGER_T4
        ).forEach { target ->
            updated[target] = src
        }
        commitWeaponStyles(updated)
    }

    fun applyStyleToAllSlots(sourceSlot: WeaponStyleSlot) {
        val src = _settings.value.weaponStyles[sourceSlot] ?: defaultStyleForSlot(sourceSlot)
        val updated = WeaponStyleSlot.entries.associateWith { src }
        commitWeaponStyles(updated)
    }

    fun resetSlotStyle(slot: WeaponStyleSlot) {
        val updated = _settings.value.weaponStyles.toMutableMap()
        updated[slot] = defaultStyleForSlot(slot)
        commitWeaponStyles(updated)
    }

    fun resetAllWeaponStyles() {
        commitWeaponStyles(defaultWeaponStyles())
    }

    fun selectPerk(id: String) {
        simulation.selectPerk(id)
    }

    fun purchaseMetaUpgrade(upgrade: MetaUpgrade) {
        viewModelScope.launch {
            val res = repository.purchaseUpgrade(upgrade)
            if (res != null) {
                val (newBank, newUpgrades) = res
                _settings.value = _settings.value.copy(
                    gemBank = newBank,
                    metaUpgrades = newUpgrades
                )
                simulation.setMetaUpgrades(newUpgrades)
                audio.playLevelUpChord(2)
                haptics.levelUp()
            }
        }
    }

    fun cycleWeapon() {
        input.triggerCycleWeapon()
    }

    fun quickSwapWeapon() {
        input.triggerQuickSwapWeapon()
    }

    fun selectWeapon(index: Int) {
        input.triggerSelectWeapon(index)
    }

    fun setTouchPreset(preset: TouchLayoutPreset) {
        _settings.value = _settings.value.copy(touchPreset = preset)
        viewModelScope.launch { repository.updateSettings { it.copy(touchPreset = preset) } }
    }

    fun setTouchScale(scale: Float) {
        val clamped = scale.coerceIn(0.75f, 1.35f)
        _settings.value = _settings.value.copy(touchScale = clamped)
        viewModelScope.launch { repository.updateSettings { it.copy(touchScale = clamped) } }
    }

    fun setTouchOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.25f, 1.0f)
        _settings.value = _settings.value.copy(touchOpacity = clamped)
        viewModelScope.launch { repository.updateSettings { it.copy(touchOpacity = clamped) } }
    }

    fun setTouchVisibility(mode: TouchVisibilityMode) {
        _settings.value = _settings.value.copy(touchVisibility = mode)
        viewModelScope.launch { repository.updateSettings { it.copy(touchVisibility = mode) } }
    }

    fun onHostPause() {
        audio.setPaused(true)
        if (simulation.phase == GamePhase.PLAYING) {
            simulation.setPaused(true)
        }
    }

    fun onHostResume() {
        if (simulation.phase != GamePhase.PAUSED) {
            audio.setPaused(false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        audio.stop()
    }
}
