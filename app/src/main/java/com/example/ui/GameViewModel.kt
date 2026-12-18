package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ControlSettings
import com.example.data.SettingsRepository
import com.example.game.ai.SquadAiBrain
import com.example.game.engine.GameSimulation
import com.example.game.engine.SectorGenerator
import com.example.game.model.CompanionStance
import com.example.game.model.GamePhase
import com.example.game.model.GameWorldState
import com.example.game.model.PlayerInput
import com.example.game.model.SectorId
import com.example.game.model.Vec2
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    HANGAR,
    ARENA,
    CONTROLS_LAB
}

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val aiBrain = SquadAiBrain()
    private val simulation = GameSimulation(aiBrain)

    val settings: StateFlow<ControlSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ControlSettings())

    private val _currentScreen = MutableStateFlow(AppScreen.HANGAR)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedSector = MutableStateFlow(SectorId.ATRIUM_LAB)
    val selectedSector: StateFlow<SectorId> = _selectedSector.asStateFlow()

    private val _world = MutableStateFlow(
        SectorGenerator.createSector(SectorId.ATRIUM_LAB, CompanionStance.ADAPTIVE)
    )
    val world: StateFlow<GameWorldState> = _world.asStateFlow()

    private val _bestScores = MutableStateFlow<Map<SectorId, Int>>(emptyMap())
    val bestScores: StateFlow<Map<SectorId, Int>> = _bestScores.asStateFlow()

    // Queued one-shot control triggers consumed by the 60fps simulation tick
    private var moveVector = Vec2.Zero
    private var pendingPrimaryAction = false
    private var pendingDash = false
    private var pendingSwapUnit = false
    private var pendingAssist = false
    private var pendingPingPos: Vec2? = null

    fun selectSector(sector: SectorId) {
        _selectedSector.value = sector
    }

    fun launchSector(sector: SectorId = _selectedSector.value) {
        _selectedSector.value = sector
        aiBrain.resetTimers()
        clearPendingInputs()
        _world.value = SectorGenerator.createSector(
            sector = sector,
            defaultStance = settings.value.defaultStance,
            seed = (System.currentTimeMillis() % 100000).toInt()
        )
        _currentScreen.value = AppScreen.ARENA
    }

    fun openControlsLab() {
        _currentScreen.value = AppScreen.CONTROLS_LAB
    }

    fun returnToHangar() {
        clearPendingInputs()
        _currentScreen.value = AppScreen.HANGAR
    }

    fun togglePause() {
        _world.update { current ->
            when (current.phase) {
                GamePhase.PLAYING -> current.copy(phase = GamePhase.PAUSED)
                GamePhase.PAUSED -> current.copy(phase = GamePhase.PLAYING)
                else -> current
            }
        }
    }

    fun cycleCompanionStance() {
        val stances = CompanionStance.entries
        _world.update { current ->
            val nextIdx = (stances.indexOf(current.companion.stance) + 1) % stances.size
            current.copy(companion = current.companion.copy(stance = stances[nextIdx]))
        }
    }

    fun setCompanionStance(stance: CompanionStance) {
        _world.update { current ->
            current.copy(companion = current.companion.copy(stance = stance))
        }
    }

    fun setMoveVector(vec: Vec2) {
        moveVector = vec
    }

    fun triggerPrimaryAction() {
        pendingPrimaryAction = true
    }

    fun triggerDash() {
        pendingDash = true
    }

    fun triggerUnitSwap() {
        pendingSwapUnit = true
    }

    fun triggerCompanionAssist() {
        pendingAssist = true
    }

    fun triggerPing(worldPos: Vec2) {
        pendingPingPos = worldPos
    }

    fun tickSimulation(dt: Float) {
        val current = _world.value
        if (_currentScreen.value != AppScreen.ARENA || current.phase != GamePhase.PLAYING) return

        val cfg = settings.value
        val input = PlayerInput(
            moveVector = moveVector,
            primaryActionPressed = pendingPrimaryAction,
            dashPressed = pendingDash,
            swapUnitPressed = pendingSwapUnit,
            pingWorldPos = pendingPingPos,
            callAssistPressed = pendingAssist,
            autoHoverBrake = cfg.autoHoverBrake,
            steeringCurveExponent = cfg.steeringCurve
        )
        pendingPrimaryAction = false
        pendingDash = false
        pendingSwapUnit = false
        pendingAssist = false
        pendingPingPos = null

        val next = simulation.step(current, dt, input)
        _world.value = next

        if (next.phase == GamePhase.VICTORY || next.phase == GamePhase.DEFEAT) {
            _bestScores.update { map ->
                val prev = map[next.sector] ?: 0
                if (next.score > prev) map + (next.sector to next.score) else map
            }
        }
    }

    fun updateSettings(transform: (ControlSettings) -> ControlSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
        }
    }

    private fun clearPendingInputs() {
        moveVector = Vec2.Zero
        pendingPrimaryAction = false
        pendingDash = false
        pendingSwapUnit = false
        pendingAssist = false
        pendingPingPos = null
    }
}
