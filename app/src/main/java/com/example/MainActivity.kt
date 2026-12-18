package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.GameViewModel
import com.example.ui.arena.GameArenaScreen
import com.example.ui.hangar.CommandHangarScreen
import com.example.ui.settings.ControlsLabScreen
import com.example.ui.theme.AeroSweepTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AeroSweepTheme {
                val vm: GameViewModel = viewModel()
                val screen by vm.currentScreen.collectAsStateWithLifecycle()
                val world by vm.world.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val selectedSector by vm.selectedSector.collectAsStateWithLifecycle()
                val bestScores by vm.bestScores.collectAsStateWithLifecycle()

                when (screen) {
                    AppScreen.HANGAR -> CommandHangarScreen(
                        selectedSector = selectedSector,
                        bestScores = bestScores,
                        settings = settings,
                        onSelectSector = vm::selectSector,
                        onDeploySector = vm::launchSector,
                        onOpenControlsLab = vm::openControlsLab
                    )

                    AppScreen.ARENA -> GameArenaScreen(
                        world = world,
                        settings = settings,
                        onTick = vm::tickSimulation,
                        onMoveChange = vm::setMoveVector,
                        onPrimaryAction = vm::triggerPrimaryAction,
                        onDash = vm::triggerDash,
                        onSwapUnit = vm::triggerUnitSwap,
                        onCallAssist = vm::triggerCompanionAssist,
                        onCycleStance = vm::cycleCompanionStance,
                        onTapPing = vm::triggerPing,
                        onTogglePause = vm::togglePause,
                        onRetry = { vm.launchSector(world.sector) },
                        onReturnHangar = vm::returnToHangar
                    )

                    AppScreen.CONTROLS_LAB -> ControlsLabScreen(
                        settings = settings,
                        onUpdateSettings = vm::updateSettings,
                        onBack = vm::returnToHangar
                    )
                }
            }
        }
    }
}
