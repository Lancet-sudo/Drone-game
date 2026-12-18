package com.example.ui.arena

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ControlSettings
import com.example.game.model.GamePhase
import com.example.game.model.GameWorldState
import com.example.game.model.PilotUnit
import com.example.game.model.Vec2
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CompanionViolet
import com.example.ui.theme.DroneCyan
import com.example.ui.theme.HazardCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VacuumEmerald

@Composable
fun GameArenaScreen(
    world: GameWorldState,
    settings: ControlSettings,
    onTick: (Float) -> Unit,
    onMoveChange: (Vec2) -> Unit,
    onPrimaryAction: () -> Unit,
    onDash: () -> Unit,
    onSwapUnit: () -> Unit,
    onCallAssist: () -> Unit,
    onCycleStance: () -> Unit,
    onTapPing: (Vec2) -> Unit,
    onTogglePause: () -> Unit,
    onRetry: () -> Unit,
    onReturnHangar: () -> Unit
) {
    BackHandler {
        if (world.phase == GamePhase.PLAYING) {
            onTogglePause()
        } else {
            onReturnHangar()
        }
    }

    LaunchedEffect(world.sector, world.phase) {
        var lastNanos = 0L
        while (world.phase == GamePhase.PLAYING) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    onTick(dt)
                }
                lastNanos = frameNanos
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        ArenaCanvas(
            world = world,
            showAiVectors = settings.showAiVectors,
            onTapPing = onTapPing,
            modifier = Modifier.fillMaxSize()
        )

        // Top Telemetry HUD
        TopTacticalHud(
            world = world,
            onCycleStance = onCycleStance,
            onTogglePause = onTogglePause,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )

        // Multi-touch Flight & Tactical Action Controls
        if (world.phase == GamePhase.PLAYING) {
            val primaryCd = if (world.pilotUnit == PilotUnit.DRONE) {
                (world.drone.pulseCooldown / 0.65f).coerceIn(0f, 1f)
            } else {
                (world.vacuum.vortexCooldown / 1.35f).coerceIn(0f, 1f)
            }
            val dashCd = if (world.pilotUnit == PilotUnit.DRONE) {
                (world.drone.dashCooldown / 1.4f).coerceIn(0f, 1f)
            } else {
                (world.vacuum.dashCooldown / 1.6f).coerceIn(0f, 1f)
            }

            FlightControlsOverlay(
                pilotUnit = world.pilotUnit,
                floatingJoystick = settings.floatingJoystick,
                sensitivity = settings.sensitivity,
                deadzone = settings.deadzone,
                hapticsEnabled = settings.hapticsEnabled,
                primaryCooldownFraction = primaryCd,
                dashCooldownFraction = dashCd,
                onMoveChange = onMoveChange,
                onPrimaryAction = onPrimaryAction,
                onDash = onDash,
                onSwapUnit = onSwapUnit,
                onCallAssist = onCallAssist
            )
        }

        // Pause / Victory / Defeat Modal Overlay
        AnimatedVisibility(
            visible = world.phase != GamePhase.PLAYING,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            MissionOverlayCard(
                world = world,
                onResume = onTogglePause,
                onRetry = onRetry,
                onReturnHangar = onReturnHangar
            )
        }
    }
}

@Composable
private fun TopTacticalHud(
    world: GameWorldState,
    onCycleStance: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = SlateSurface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Cleanliness & SLAM Room Map Readout
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (world.sector.isEndless) "WAVE ${world.waveNumber}" else world.sector.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = DroneCyan
                        )
                        Text(
                            text = "${world.cleanlinessPercent}% CLEAN",
                            style = MaterialTheme.typography.labelMedium,
                            color = VacuumEmerald
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = "Room Mapped",
                            tint = CompanionViolet,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${world.roomMap.mappedPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = CompanionViolet
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { world.cleanlinessPercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = VacuumEmerald,
                        trackColor = SlateSurfaceElevated
                    )
                }

                // Score + Combo Badge
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Text(
                        text = "${world.score}",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (world.combo > 1) "COMBO x${world.combo}" else "SCORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (world.combo > 1) CautionAmber else TextSecondary
                    )
                }

                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier.testTag("pause_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "Pause Mission",
                        tint = TextPrimary
                    )
                }
            }
        }

        // Second HUD row: Unit Vitals, Crosswind Speed & ECHO-7 Live AI Stance Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Drone & Vacuum compact status pill
            Surface(
                color = SlateSurface.copy(alpha = 0.84f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Sweep-Vac Hull",
                            tint = if (world.vacuum.hull < 35f) HazardCrimson else VacuumEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "VAC ${world.vacuum.hull.toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (world.vacuum.hull < 35f) HazardCrimson else VacuumEmerald
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Air,
                            contentDescription = "Drone Airspeed",
                            tint = if (world.drone.inCrosswind) CautionAmber else DroneCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${world.drone.airspeed.toInt()} KT${if (world.drone.inCrosswind) " WIND" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (world.drone.inCrosswind) CautionAmber else DroneCyan
                        )
                    }
                }
            }

            // Interactive ECHO-7 AI Stance Cycle Chip (48dp touch height)
            Surface(
                onClick = onCycleStance,
                color = SlateSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CompanionViolet.copy(alpha = 0.7f)),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cycle_stance_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "ECHO-7 Stance",
                        tint = CompanionViolet,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "ECHO: ${world.companion.stance.shortTag}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CompanionViolet
                        )
                        Text(
                            text = world.companion.activeSubRole,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionOverlayCard(
    world: GameWorldState,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onReturnHangar: () -> Unit
) {
    val isVictory = world.phase == GamePhase.VICTORY
    val isDefeat = world.phase == GamePhase.DEFEAT
    val accent = when {
        isVictory -> VacuumEmerald
        isDefeat -> HazardCrimson
        else -> DroneCyan
    }
    val title = when {
        isVictory -> "SECTOR CLEANSED"
        isDefeat -> "SYSTEM OVERLOAD"
        else -> "MISSION PAUSED"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.72f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = SlateSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = world.sector.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )

                Surface(
                    color = SlateSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatRow("Total Score", "${world.score}", DroneCyan)
                        StatRow("Floor Cleansed", "${world.cleanlinessPercent}%", VacuumEmerald)
                        StatRow("SLAM Room Mapped", "${world.roomMap.mappedPercent}%", CompanionViolet)
                        StatRow("AI Companion Assists", "${world.aiAssists}", CompanionViolet)
                        StatRow("Hazards Neutralized", "${world.hazardsNeutralized}", CautionAmber)
                    }
                }

                if (world.phase == GamePhase.PAUSED) {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("resume_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = DroneCyan, contentColor = ObsidianBg)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("RESUME OPS", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("redeploy_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (world.phase == GamePhase.PAUSED) SlateSurfaceElevated else accent,
                        contentColor = if (world.phase == GamePhase.PAUSED) TextPrimary else ObsidianBg
                    )
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("REDEPLOY SQUAD", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onReturnHangar,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hangar_button"),
                    border = BorderStroke(1.dp, SlateBorder)
                ) {
                    Icon(Icons.Outlined.Home, contentDescription = null, tint = TextSecondary)
                    Spacer(Modifier.size(8.dp))
                    Text("COMMAND HANGAR", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = valueColor)
    }
}
