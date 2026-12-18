package com.example.ui.hangar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlSettings
import com.example.game.model.SectorId
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CompanionViolet
import com.example.ui.theme.DroneCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VacuumEmerald

@Composable
fun CommandHangarScreen(
    selectedSector: SectorId,
    bestScores: Map<SectorId, Int>,
    settings: ControlSettings,
    onSelectSector: (SectorId) -> Unit,
    onDeploySector: (SectorId) -> Unit,
    onOpenControlsLab: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeroHangarCard(
                    settings = settings,
                    onDeployClick = { onDeploySector(selectedSector) },
                    onOpenLabClick = onOpenControlsLab,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }

            item {
                SquadBriefingCard(
                    settings = settings,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OPERATIONAL SECTORS",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Text(
                        text = "TAP TO DEPLOY",
                        style = MaterialTheme.typography.labelSmall,
                        color = DroneCyan
                    )
                }
            }

            items(SectorId.entries) { sector ->
                SectorCard(
                    sector = sector,
                    selected = sector == selectedSector,
                    bestScore = bestScores[sector],
                    onSelect = { onSelectSector(sector) },
                    onDeploy = { onDeploySector(sector) },
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HeroHangarCard(
    settings: ControlSettings,
    onDeployClick: () -> Unit,
    onOpenLabClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(205.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hangar_hero_1797584801709),
                    contentDescription = "AeroSweep Command Hangar Squad",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ObsidianBg.copy(alpha = 0.65f),
                                    SlateSurface
                                )
                            )
                        )
                )

                // Top controls lab icon button (48dp target)
                IconButton(
                    onClick = onOpenLabClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .testTag("open_lab_icon_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ObsidianBg.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, DroneCyan.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Controls and AI Lab",
                            tint = DroneCyan,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "TRI-UNIT TACTICAL OPS",
                        style = MaterialTheme.typography.labelMedium,
                        color = DroneCyan
                    )
                    Text(
                        text = "AEROSWEEP",
                        style = MaterialTheme.typography.displaySmall,
                        color = TextPrimary
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Pilot the aerodynamic Aero-Drone or ground Sweep-Vac while ECHO-7 maps rooms via SLAM and coordinates dynamic hazard defense.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDeployClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("deploy_squad_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DroneCyan,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("DEPLOY SQUAD", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onOpenLabClick,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("controls_lab_button"),
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = CompanionViolet)
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (settings.floatingJoystick) "LAB" else "LAB",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SquadBriefingCard(
    settings: ControlSettings,
    modifier: Modifier = Modifier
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_companion_echo_1797584802161),
                    contentDescription = "ECHO-7 AI Companion",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ECHO-7 COMPANION AI",
                        style = MaterialTheme.typography.labelMedium,
                        color = CompanionViolet
                    )
                    Text(
                        text = "Stance: ${settings.defaultStance.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = settings.defaultStance.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnitChip(
                    title = "AERO-DRONE",
                    detail = "Momentum + Wind Drag",
                    icon = Icons.Filled.Air,
                    accent = DroneCyan,
                    modifier = Modifier.weight(1f)
                )
                UnitChip(
                    title = "SWEEP-VAC",
                    detail = "A* + SLAM Mapping",
                    icon = Icons.Filled.CleaningServices,
                    accent = VacuumEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun UnitChip(
    title: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurfaceElevated,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(text = title, style = MaterialTheme.typography.labelSmall, color = accent)
                Text(text = detail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun SectorCard(
    sector: SectorId,
    selected: Boolean,
    bestScore: Int?,
    onSelect: () -> Unit,
    onDeploy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when (sector) {
        SectorId.ATRIUM_LAB -> DroneCyan
        SectorId.SERVER_CORRIDOR -> VacuumEmerald
        SectorId.BIO_REACTOR -> CautionAmber
        SectorId.APEX_SURGE -> CompanionViolet
    }

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) SlateSurfaceElevated else SlateSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else SlateBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sector_card_${sector.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sector.code,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    Text(
                        text = sector.difficultyLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    if (bestScore != null) {
                        Text(
                            text = "BEST $bestScore",
                            style = MaterialTheme.typography.labelSmall,
                            color = CautionAmber
                        )
                    }
                }
                Text(
                    text = sector.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = sector.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Button(
                onClick = onDeploy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("launch_${sector.name.lowercase()}")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = "Launch ${sector.title}", modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("GO", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
