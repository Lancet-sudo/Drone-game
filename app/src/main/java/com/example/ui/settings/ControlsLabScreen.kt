package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlSettings
import com.example.game.model.CompanionStance
import com.example.ui.theme.CompanionViolet
import com.example.ui.theme.DroneCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VacuumEmerald

@Composable
fun ControlsLabScreen(
    settings: ControlSettings,
    onUpdateSettings: ((ControlSettings) -> ControlSettings) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("lab_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Command Hangar",
                    tint = TextPrimary
                )
            }
            Column {
                Text(
                    text = "CONTROLS & AI LAB",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Flight physics, stick curves & ECHO-7 calibration",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(
                    title = "FLIGHT PHYSICS & CONTROLS",
                    accent = DroneCyan,
                    modifier = Modifier.widthIn(max = 640.dp)
                ) {
                    ToggleRow(
                        title = "Floating Analog Stick",
                        subtitle = "Anchors flight stick wherever your left thumb lands.",
                        checked = settings.floatingJoystick,
                        testTag = "toggle_floating_stick",
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(floatingJoystick = checked) }
                        }
                    )

                    ToggleRow(
                        title = "Auto-Hover Stabilization",
                        subtitle = "Engages aerodynamic counter-braking when stick is centered. Turn off for pure drift.",
                        checked = settings.autoHoverBrake,
                        testTag = "toggle_hover_brake",
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(autoHoverBrake = checked) }
                        }
                    )

                    ToggleRow(
                        title = "Tactile Haptics",
                        subtitle = "Pulse feedback on sonic blasts, dashes, and unit swaps.",
                        checked = settings.hapticsEnabled,
                        testTag = "toggle_haptics",
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(hapticsEnabled = checked) }
                        }
                    )

                    SliderSetting(
                        label = "Thrust Sensitivity",
                        valueText = "${"%.2f".format(settings.sensitivity)}x",
                        value = settings.sensitivity,
                        range = 0.7f..1.6f,
                        onValueChange = { v -> onUpdateSettings { it.copy(sensitivity = v) } }
                    )

                    SliderSetting(
                        label = "Steering Response Curve",
                        valueText = "${"%.2f".format(settings.steeringCurve)} exp",
                        value = settings.steeringCurve,
                        range = 1.0f..2.2f,
                        onValueChange = { v -> onUpdateSettings { it.copy(steeringCurve = v) } }
                    )

                    SliderSetting(
                        label = "Center Deadzone",
                        valueText = "${(settings.deadzone * 100).toInt()}%",
                        value = settings.deadzone,
                        range = 0.02f..0.22f,
                        onValueChange = { v -> onUpdateSettings { it.copy(deadzone = v) } }
                    )
                }
            }

            item {
                SectionCard(
                    title = "SLAM & AI COMPANION BRAIN",
                    accent = CompanionViolet,
                    modifier = Modifier.widthIn(max = 640.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_companion_echo_1797584802161),
                            contentDescription = "ECHO-7 Calibration Portrait",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Select ECHO-7's default tactical posture and live neural overlay visibility.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }

                    ToggleRow(
                        title = "Live A* & Neural Path Overlay",
                        subtitle = "Renders Sweep-Vac A* paths, ECHO-7 partition vectors, and target reticles.",
                        checked = settings.showAiVectors,
                        testTag = "toggle_ai_vectors",
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(showAiVectors = checked) }
                        }
                    )

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "DEFAULT AI STANCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = CompanionViolet
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompanionStance.entries.forEach { stance ->
                            val selected = settings.defaultStance == stance
                            Surface(
                                onClick = { onUpdateSettings { it.copy(defaultStance = stance) } },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) SlateSurfaceElevated else ObsidianBg.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) CompanionViolet else SlateBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stance_option_${stance.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stance.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (selected) CompanionViolet else TextPrimary
                                        )
                                        Text(
                                            text = stance.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = stance.shortTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) VacuumEmerald else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = accent)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = DroneCyan
            )
        )
    }
}

@Composable
private fun SliderSetting(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = DroneCyan)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = DroneCyan,
                activeTrackColor = DroneCyan
            )
        )
    }
}
