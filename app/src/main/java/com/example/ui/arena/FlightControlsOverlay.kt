package com.example.ui.arena

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.model.PilotUnit
import com.example.game.model.Vec2
import com.example.ui.theme.CompanionViolet
import com.example.ui.theme.DroneCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.VacuumEmerald
import kotlin.math.hypot

/**
 * Multi-touch Flight & Tactical Controls Overlay:
 * - Left half: Floating or Fixed precision analog flight stick with deadzone & sensitivity
 * - Right side: Ergonomic 56dp+ thumb-arc action buttons (Pulse/Vortex, Dash, Assist, Swap Pilot)
 */
@Composable
fun FlightControlsOverlay(
    pilotUnit: PilotUnit,
    floatingJoystick: Boolean,
    sensitivity: Float,
    deadzone: Float,
    hapticsEnabled: Boolean,
    primaryCooldownFraction: Float,
    dashCooldownFraction: Float,
    onMoveChange: (Vec2) -> Unit,
    onPrimaryAction: () -> Unit,
    onDash: () -> Unit,
    onSwapUnit: () -> Unit,
    onCallAssist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val unitColor = if (pilotUnit == PilotUnit.DRONE) DroneCyan else VacuumEmerald

    var stickActive by remember { mutableStateOf(false) }
    var stickOrigin by remember { mutableStateOf(Offset.Zero) }
    var stickKnob by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Left-side multi-touch analog flight stick zone
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(width = 190.dp, height = 190.dp)
                .testTag("flight_joystick_zone")
                .pointerInput(floatingJoystick, sensitivity, deadzone) {
                    val maxRadiusPx = 68.dp.toPx()
                    val fixedCenter = Offset(size.width * 0.45f, size.height * 0.55f)

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val origin = if (floatingJoystick) down.position else fixedCenter
                        stickOrigin = origin
                        stickKnob = down.position
                        stickActive = true

                        fun emitFromPos(pos: Offset) {
                            val dx = pos.x - origin.x
                            val dy = pos.y - origin.y
                            val dist = hypot(dx, dy)
                            val clampedDist = dist.coerceAtMost(maxRadiusPx)
                            val dir = if (dist > 0.001f) Offset(dx / dist, dy / dist) else Offset.Zero
                            stickKnob = origin + dir * clampedDist

                            val rawNorm = (clampedDist / maxRadiusPx).coerceIn(0f, 1f)
                            if (rawNorm <= deadzone) {
                                onMoveChange(Vec2.Zero)
                            } else {
                                val rescaled = ((rawNorm - deadzone) / (1f - deadzone) * sensitivity).coerceIn(0f, 1f)
                                onMoveChange(Vec2(dir.x * rescaled, dir.y * rescaled))
                            }
                        }

                        emitFromPos(down.position)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            change.consume()
                            emitFromPos(change.position)
                        }

                        stickActive = false
                        stickKnob = origin
                        onMoveChange(Vec2.Zero)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseCenter = if (stickActive) stickOrigin else Offset(size.width * 0.45f, size.height * 0.55f)
                val knobCenter = if (stickActive) stickKnob else baseCenter
                val outerR = 64.dp.toPx()

                drawCircle(
                    color = SlateSurface.copy(alpha = if (stickActive) 0.72f else 0.44f),
                    radius = outerR,
                    center = baseCenter
                )
                drawCircle(
                    color = unitColor.copy(alpha = if (stickActive) 0.75f else 0.35f),
                    radius = outerR,
                    center = baseCenter,
                    style = Stroke(width = 2.dp.toPx())
                )
                if (stickActive) {
                    drawLine(
                        color = unitColor.copy(alpha = 0.55f),
                        start = baseCenter,
                        end = knobCenter,
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(
                    color = unitColor.copy(alpha = if (stickActive) 0.95f else 0.68f),
                    radius = 24.dp.toPx(),
                    center = knobCenter
                )
            }
        }

        // Right-side ergonomic tactical action cluster
        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TacticalActionChip(
                    label = "ASSIST",
                    icon = Icons.Filled.AutoAwesome,
                    accent = CompanionViolet,
                    testTag = "assist_button",
                    onClick = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCallAssist()
                    }
                )
                TacticalActionChip(
                    label = "SWAP",
                    icon = Icons.Filled.SwapHoriz,
                    accent = if (pilotUnit == PilotUnit.DRONE) VacuumEmerald else DroneCyan,
                    testTag = "swap_unit_button",
                    onClick = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSwapUnit()
                    }
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadialActionButton(
                    label = "DASH",
                    icon = Icons.Filled.FastForward,
                    accent = Color(0xFFFFB300),
                    cooldownFraction = dashCooldownFraction,
                    sizeDp = 60,
                    testTag = "dash_button",
                    onClick = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDash()
                    }
                )
                RadialActionButton(
                    label = if (pilotUnit == PilotUnit.DRONE) "PULSE" else "VORTEX",
                    icon = Icons.Filled.Bolt,
                    accent = unitColor,
                    cooldownFraction = primaryCooldownFraction,
                    sizeDp = 72,
                    testTag = "primary_action_button",
                    onClick = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPrimaryAction()
                    }
                )
            }
        }
    }
}

@Composable
private fun TacticalActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
    }
}

@Composable
private fun RadialActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    cooldownFraction: Float,
    sizeDp: Int,
    testTag: String,
    onClick: () -> Unit
) {
    val ready = cooldownFraction <= 0.02f
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(SlateSurface.copy(alpha = 0.9f))
            .border(2.dp, if (ready) accent else accent.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!ready) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawArc(
                    color = accent.copy(alpha = 0.45f),
                    startAngle = -90f,
                    sweepAngle = (1f - cooldownFraction) * 360f,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (ready) accent else accent.copy(alpha = 0.5f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (ready) Color.White else Color.White.copy(alpha = 0.55f)
            )
        }
    }
}
