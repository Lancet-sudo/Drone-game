package com.example.ui.arena

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.example.game.model.DebrisType
import com.example.game.model.GameWorldState
import com.example.game.model.HazardType
import com.example.game.model.PilotUnit
import com.example.game.model.Vec2
import com.example.game.model.WORLD_HEIGHT
import com.example.game.model.WORLD_WIDTH
import com.example.ui.theme.ArenaFloor
import com.example.ui.theme.ArenaGridLine
import com.example.ui.theme.ArenaObstacle
import com.example.ui.theme.ArenaObstacleHighlight
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CompanionViolet
import com.example.ui.theme.DroneCyan
import com.example.ui.theme.DustGold
import com.example.ui.theme.EnergyCellLime
import com.example.ui.theme.GrimeToxic
import com.example.ui.theme.HazardCrimson
import com.example.ui.theme.VacuumEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun ArenaCanvas(
    world: GameWorldState,
    showAiVectors: Boolean,
    onTapPing: (Vec2) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = "Tactical Arena Canvas" }
            .pointerInput(Unit) {
                detectTapGestures { tapOffset ->
                    val metrics = computeArenaMetrics(size.width.toFloat(), size.height.toFloat())
                    val wx = ((tapOffset.x - metrics.offsetX) / metrics.scale).coerceIn(30f, WORLD_WIDTH - 30f)
                    val wy = ((tapOffset.y - metrics.offsetY) / metrics.scale).coerceIn(30f, WORLD_HEIGHT - 30f)
                    onTapPing(Vec2(wx, wy))
                }
            }
    ) {
        val m = computeArenaMetrics(size.width, size.height)
        val shakeX = if (world.screenShake > 0.2f) sin(world.elapsedSeconds * 55f) * world.screenShake * 0.6f else 0f
        val shakeY = if (world.screenShake > 0.2f) cos(world.elapsedSeconds * 63f) * world.screenShake * 0.6f else 0f

        fun toScreen(v: Vec2): Offset = Offset(
            m.offsetX + v.x * m.scale + shakeX,
            m.offsetY + v.y * m.scale + shakeY
        )

        // 1. Arena Floor Backdrop
        drawRect(color = ArenaFloor)
        val arenaTopLeft = Offset(m.offsetX + shakeX, m.offsetY + shakeY)
        val arenaSize = Size(WORLD_WIDTH * m.scale, WORLD_HEIGHT * m.scale)

        // 2. SLAM Automatic Room Map Tile Overlay
        val map = world.roomMap
        val cellW = (WORLD_WIDTH / map.cols) * m.scale
        val cellH = (WORLD_HEIGHT / map.rows) * m.scale
        for (r in 0 until map.rows) {
            for (c in 0 until map.cols) {
                val tile = map.tiles[r * map.cols + c]
                if (tile == 0) continue
                val tl = Offset(arenaTopLeft.x + c * cellW, arenaTopLeft.y + r * cellH)
                val color = when (tile) {
                    1 -> DroneCyan.copy(alpha = 0.045f)
                    2 -> HazardCrimson.copy(alpha = 0.09f)
                    3 -> VacuumEmerald.copy(alpha = 0.09f)
                    else -> Color.Transparent
                }
                drawRect(color = color, topLeft = tl, size = Size(cellW, cellH))
            }
        }

        // 3. Blueprint Grid & Arena Perimeter
        val gridStep = 100f
        var gx = 0f
        while (gx <= WORLD_WIDTH) {
            drawLine(
                color = ArenaGridLine,
                start = toScreen(Vec2(gx, 0f)),
                end = toScreen(Vec2(gx, WORLD_HEIGHT)),
                strokeWidth = 1f
            )
            gx += gridStep
        }
        var gy = 0f
        while (gy <= WORLD_HEIGHT) {
            drawLine(
                color = ArenaGridLine,
                start = toScreen(Vec2(0f, gy)),
                end = toScreen(Vec2(WORLD_WIDTH, gy)),
                strokeWidth = 1f
            )
            gy += gridStep
        }
        drawRect(
            color = DroneCyan.copy(alpha = 0.35f),
            topLeft = arenaTopLeft,
            size = arenaSize,
            style = Stroke(width = 2.5f)
        )

        // 4. Wind Zones / Ventilation Currents (animated airflow chevrons)
        for (wz in world.windZones) {
            val tl = toScreen(Vec2(wz.left, wz.top))
            val wzSize = Size((wz.right - wz.left) * m.scale, (wz.bottom - wz.top) * m.scale)
            drawRoundRect(
                color = DroneCyan.copy(alpha = 0.07f),
                topLeft = tl,
                size = wzSize,
                cornerRadius = CornerRadius(14f * m.scale)
            )
            val windDir = wz.windVelocity.normalized()
            val phase = (world.elapsedSeconds * 1.4f) % 1f
            val count = 4
            for (i in 0 until count) {
                val frac = ((i.toFloat() / count) + phase) % 1f
                val cx = wz.left + (wz.right - wz.left) * (if (windDir.x != 0f) frac else 0.5f)
                val cy = wz.top + (wz.bottom - wz.top) * (if (windDir.y != 0f) frac else (i + 0.5f) / count)
                val p = toScreen(Vec2(cx, cy))
                drawLine(
                    color = DroneCyan.copy(alpha = 0.28f),
                    start = p - Offset(windDir.x * 16f * m.scale, windDir.y * 16f * m.scale),
                    end = p + Offset(windDir.x * 16f * m.scale, windDir.y * 16f * m.scale),
                    strokeWidth = 2f * m.scale,
                    cap = StrokeCap.Round
                )
            }
        }

        // 5. Charging Dock
        val dockScreen = toScreen(world.dockPos)
        drawCircle(
            color = VacuumEmerald.copy(alpha = 0.14f),
            radius = 56f * m.scale,
            center = dockScreen
        )
        drawCircle(
            color = VacuumEmerald.copy(alpha = 0.65f),
            radius = 44f * m.scale,
            center = dockScreen,
            style = Stroke(width = 2.5f * m.scale, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
        )

        // 6. Obstacles (lowProfile translucent platforms vs solid armored blocks)
        for (obs in world.obstacles) {
            val tl = toScreen(Vec2(obs.left, obs.top))
            val sz = Size((obs.right - obs.left) * m.scale, (obs.bottom - obs.top) * m.scale)
            if (obs.lowProfile) {
                drawRoundRect(
                    color = ArenaObstacle.copy(alpha = 0.55f),
                    topLeft = tl,
                    size = sz,
                    cornerRadius = CornerRadius(12f * m.scale)
                )
                drawRoundRect(
                    color = CautionAmber.copy(alpha = 0.45f),
                    topLeft = tl,
                    size = sz,
                    cornerRadius = CornerRadius(12f * m.scale),
                    style = Stroke(width = 2f * m.scale, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                )
            } else {
                drawRoundRect(
                    color = ArenaObstacle,
                    topLeft = tl,
                    size = sz,
                    cornerRadius = CornerRadius(14f * m.scale)
                )
                drawRoundRect(
                    color = ArenaObstacleHighlight,
                    topLeft = tl,
                    size = sz,
                    cornerRadius = CornerRadius(14f * m.scale),
                    style = Stroke(width = 2.5f * m.scale)
                )
            }
        }

        // 7. Tactical Waypoint Ping
        world.waypointPing?.let { ping ->
            val pScreen = toScreen(ping.pos)
            val pulse = 1f + sin(world.elapsedSeconds * 8f) * 0.16f
            drawCircle(
                color = CompanionViolet.copy(alpha = 0.25f),
                radius = 42f * m.scale * pulse,
                center = pScreen
            )
            drawCircle(
                color = CompanionViolet,
                radius = 28f * m.scale * pulse,
                center = pScreen,
                style = Stroke(width = 2.5f * m.scale)
            )
        }

        // 8. AI Neural Path Vectors (A* routes & Companion target lines)
        if (showAiVectors) {
            drawAiPath(world.vacuum.pos, world.vacuum.aiPath, VacuumEmerald.copy(alpha = 0.5f), ::toScreen, m.scale)
            drawAiPath(world.companion.pos, world.companion.path, CompanionViolet.copy(alpha = 0.5f), ::toScreen, m.scale)
            world.drone.aiTarget?.let { target ->
                drawLine(
                    color = DroneCyan.copy(alpha = 0.35f),
                    start = toScreen(world.drone.pos),
                    end = toScreen(target),
                    strokeWidth = 2f * m.scale,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            }
        }

        // 9. Debris & Energy Cells
        for (d in world.debris) {
            val dp = toScreen(d.pos)
            when (d.type) {
                DebrisType.DUST -> {
                    drawCircle(
                        color = DustGold.copy(alpha = if (d.pulledByDrone) 0.95f else 0.78f),
                        radius = d.radius * m.scale,
                        center = dp
                    )
                }
                DebrisType.SPILL -> {
                    drawCircle(
                        color = GrimeToxic.copy(alpha = 0.45f),
                        radius = d.radius * 1.25f * m.scale,
                        center = dp
                    )
                    drawCircle(
                        color = GrimeToxic.copy(alpha = 0.85f),
                        radius = d.radius * 0.82f * m.scale,
                        center = dp
                    )
                }
                DebrisType.GOLD_CORE -> {
                    drawCircle(color = CautionAmber.copy(alpha = 0.3f), radius = d.radius * 1.5f * m.scale, center = dp)
                    drawCircle(color = CautionAmber, radius = d.radius * m.scale, center = dp)
                }
                DebrisType.ENERGY_ORB -> {
                    drawCircle(color = EnergyCellLime.copy(alpha = 0.25f), radius = d.radius * 1.6f * m.scale, center = dp)
                    drawCircle(color = EnergyCellLime, radius = d.radius * 0.9f * m.scale, center = dp)
                }
            }
        }

        // 10. Energy Beams & Tractor Streams
        for (b in world.beams) {
            val c = when (b.colorType) {
                0 -> DroneCyan
                1 -> VacuumEmerald
                else -> CompanionViolet
            }
            drawLine(
                color = c.copy(alpha = (b.ttl / 0.25f).coerceIn(0.2f, 0.95f)),
                start = toScreen(b.from),
                end = toScreen(b.to),
                strokeWidth = 3.5f * m.scale,
                cap = StrokeCap.Round
            )
        }

        // 11. Hazards (Mites, Spreaders, Laser Turrets)
        for (h in world.hazards) {
            val hp = toScreen(h.pos)
            val isStunned = h.stunTimer > 0f
            when (h.type) {
                HazardType.LASER_TURRET -> {
                    val beamEnd = toScreen(h.pos + Vec2(cos(h.laserAngle), sin(h.laserAngle)) * 720f)
                    if (h.telegraphing) {
                        drawLine(
                            color = CautionAmber.copy(alpha = 0.65f),
                            start = hp,
                            end = beamEnd,
                            strokeWidth = 3f * m.scale,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                        )
                    } else if (h.laserActive) {
                        drawLine(
                            color = HazardCrimson.copy(alpha = 0.35f),
                            start = hp,
                            end = beamEnd,
                            strokeWidth = 14f * m.scale
                        )
                        drawLine(
                            color = Color.White,
                            start = hp,
                            end = beamEnd,
                            strokeWidth = 4f * m.scale
                        )
                    }
                    drawCircle(color = ArenaObstacleHighlight, radius = h.radius * m.scale, center = hp)
                    drawCircle(
                        color = if (h.laserActive) HazardCrimson else CautionAmber,
                        radius = h.radius * 0.55f * m.scale,
                        center = hp
                    )
                }
                HazardType.STATIC_MITE, HazardType.SPILL_SPREADER -> {
                    val bodyColor = when {
                        isStunned -> DroneCyan.copy(alpha = 0.65f)
                        h.type == HazardType.SPILL_SPREADER -> GrimeToxic
                        else -> HazardCrimson
                    }
                    drawCircle(color = bodyColor.copy(alpha = 0.22f), radius = h.radius * 1.4f * m.scale, center = hp)
                    drawCircle(color = bodyColor, radius = h.radius * m.scale, center = hp)
                    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = h.radius * 0.32f * m.scale, center = hp)
                }
            }
        }

        // 12. Shockwaves
        for (sw in world.shockwaves) {
            val c = when (sw.colorType) {
                0 -> DroneCyan
                1 -> VacuumEmerald
                2 -> CompanionViolet
                else -> HazardCrimson
            }
            drawCircle(
                color = c.copy(alpha = sw.alpha * 0.8f),
                radius = sw.radius * m.scale,
                center = toScreen(sw.pos),
                style = Stroke(width = 4f * m.scale)
            )
        }

        // 13. Sweep-Vac Ground Unit
        drawVacuumUnit(world, toScreen(world.vacuum.pos), m.scale)

        // 14. ECHO-7 Companion Orb
        drawCompanionUnit(world, toScreen(world.companion.pos), m.scale)

        // 15. Aero-Drone Air Unit (with realistic banking, pitch & thrust plume)
        drawDroneUnit(world, toScreen(world.drone.pos), m.scale)

        // 16. Particles
        for (p in world.particles) {
            val c = when (p.colorType) {
                0 -> DroneCyan
                1 -> VacuumEmerald
                2 -> CompanionViolet
                else -> HazardCrimson
            }
            drawCircle(
                color = c.copy(alpha = (p.ttl / p.maxTtl).coerceIn(0f, 1f)),
                radius = p.size * m.scale,
                center = toScreen(p.pos)
            )
        }

        // 17. Floating Tactical Popups
        for (ft in world.floatingTexts) {
            val c = when (ft.colorType) {
                0 -> DroneCyan
                1 -> VacuumEmerald
                2 -> CompanionViolet
                else -> HazardCrimson
            }
            val alpha = (ft.ttl / ft.maxTtl).coerceIn(0f, 1f)
            val measured = textMeasurer.measure(
                text = ft.text,
                style = TextStyle(
                    color = c.copy(alpha = alpha),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            val sp = toScreen(ft.pos)
            val tx = (sp.x - measured.size.width * 0.5f).coerceIn(8f, size.width - measured.size.width - 8f)
            val ty = (sp.y - measured.size.height * 0.5f).coerceIn(8f, size.height - measured.size.height - 8f)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(tx, ty)
            )
        }
    }
}

private fun DrawScope.drawAiPath(
    start: Vec2,
    path: List<Vec2>,
    color: Color,
    toScreen: (Vec2) -> Offset,
    scale: Float
) {
    if (path.isEmpty()) return
    val p = Path()
    val s0 = toScreen(start)
    p.moveTo(s0.x, s0.y)
    for (pt in path) {
        val sp = toScreen(pt)
        p.lineTo(sp.x, sp.y)
    }
    drawPath(
        path = p,
        color = color,
        style = Stroke(
            width = 2.2f * scale,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
        )
    )
}

private fun DrawScope.drawVacuumUnit(world: GameWorldState, center: Offset, scale: Float) {
    val vac = world.vacuum
    val r = vac.radius * scale
    val isPiloted = world.pilotUnit == PilotUnit.VACUUM

    if (vac.vortexTimer > 0f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(VacuumEmerald.copy(alpha = 0.38f), Color.Transparent),
                center = center,
                radius = 140f * scale
            ),
            radius = 140f * scale,
            center = center
        )
    }

    if (world.companion.shieldActiveTimer > 0f) {
        drawCircle(
            color = CompanionViolet.copy(alpha = 0.2f),
            radius = r * 1.85f,
            center = center
        )
        drawCircle(
            color = CompanionViolet,
            radius = r * 1.85f,
            center = center,
            style = Stroke(width = 3f * scale)
        )
    }

    if (isPiloted) {
        drawCircle(
            color = VacuumEmerald.copy(alpha = 0.25f),
            radius = r * 1.55f,
            center = center,
            style = Stroke(width = 2.5f * scale)
        )
    }

    // Chassis
    drawCircle(color = Color(0xFF1A293A), radius = r, center = center)
    drawCircle(color = VacuumEmerald, radius = r, center = center, style = Stroke(width = 3f * scale))

    // Hull & charge rings
    drawArc(
        color = if (vac.hull < 35f) HazardCrimson else VacuumEmerald,
        startAngle = -90f,
        sweepAngle = (vac.hull / vac.maxHull) * 360f,
        useCenter = false,
        topLeft = Offset(center.x - r * 0.68f, center.y - r * 0.68f),
        size = Size(r * 1.36f, r * 1.36f),
        style = Stroke(width = 3.5f * scale, cap = StrokeCap.Round)
    )

    // Heading indicator
    val hx = center.x + cos(vac.headingRad) * r * 0.78f
    val hy = center.y + sin(vac.headingRad) * r * 0.78f
    drawCircle(color = Color.White, radius = 4.5f * scale, center = Offset(hx, hy))
}

private fun DrawScope.drawCompanionUnit(world: GameWorldState, center: Offset, scale: Float) {
    val comp = world.companion
    val r = comp.radius * scale

    drawCircle(
        color = CompanionViolet.copy(alpha = 0.22f),
        radius = r * 1.65f,
        center = center
    )
    rotate(degrees = comp.orbitPhase * (180f / PI.toFloat()), pivot = center) {
        drawArc(
            color = CompanionViolet,
            startAngle = 0f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(center.x - r * 1.25f, center.y - r * 1.25f),
            size = Size(r * 2.5f, r * 2.5f),
            style = Stroke(width = 2.5f * scale, cap = StrokeCap.Round)
        )
        drawArc(
            color = DroneCyan,
            startAngle = 180f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(center.x - r * 1.25f, center.y - r * 1.25f),
            size = Size(r * 2.5f, r * 2.5f),
            style = Stroke(width = 2.5f * scale, cap = StrokeCap.Round)
        )
    }
    drawCircle(color = Color(0xFF1F1638), radius = r, center = center)
    drawCircle(color = CompanionViolet, radius = r * 0.45f, center = center)
}

private fun DrawScope.drawDroneUnit(world: GameWorldState, center: Offset, scale: Float) {
    val drone = world.drone
    val r = drone.radius * scale
    val isPiloted = world.pilotUnit == PilotUnit.DRONE

    // Drop shadow offset slightly downward-right to convey aerial elevation
    drawCircle(
        color = Color.Black.copy(alpha = 0.42f),
        radius = r * 0.85f,
        center = center + Offset(8f * scale, 16f * scale)
    )

    // Thruster exhaust flame opposite thrust direction
    if (drone.thrustDir.length() > 0.1f) {
        val tail = center - Offset(drone.thrustDir.x * r * 1.45f, drone.thrustDir.y * r * 1.45f)
        drawLine(
            color = DroneCyan.copy(alpha = 0.65f),
            start = center,
            end = tail,
            strokeWidth = 6f * scale,
            cap = StrokeCap.Round
        )
    }

    if (isPiloted) {
        drawCircle(
            color = DroneCyan.copy(alpha = 0.24f),
            radius = r * 1.6f,
            center = center,
            style = Stroke(width = 2.5f * scale)
        )
    }

    // Rotate chassis by heading + subtle visual bank distortion
    val headingDeg = drone.headingRad * (180f / PI.toFloat())
    val bankSkew = 1f - kotlin.math.abs(drone.bankAngle) * 0.18f
    rotate(degrees = headingDeg + 90f, pivot = center) {
        val armDist = r * 0.92f
        val rotors = listOf(
            Offset(center.x - armDist * bankSkew, center.y - armDist),
            Offset(center.x + armDist * bankSkew, center.y - armDist),
            Offset(center.x - armDist * bankSkew, center.y + armDist),
            Offset(center.x + armDist * bankSkew, center.y + armDist)
        )
        for (rp in rotors) {
            drawLine(color = Color(0xFF4F6B94), start = center, end = rp, strokeWidth = 3.5f * scale)
            drawCircle(color = DroneCyan.copy(alpha = 0.28f), radius = r * 0.48f, center = rp)
            drawCircle(color = DroneCyan, radius = r * 0.48f, center = rp, style = Stroke(width = 2f * scale))
            val bladeAngle = drone.rotorPhase * (180f / PI.toFloat())
            rotate(degrees = bladeAngle, pivot = rp) {
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = rp - Offset(r * 0.36f, 0f),
                    end = rp + Offset(r * 0.36f, 0f),
                    strokeWidth = 1.8f * scale
                )
            }
        }
        // Central fuselage
        drawCircle(color = Color(0xFF0D2238), radius = r * 0.55f, center = center)
        drawCircle(color = DroneCyan, radius = r * 0.55f, center = center, style = Stroke(width = 2.5f * scale))
        // Nose beacon
        drawCircle(color = Color.White, radius = 3.5f * scale, center = Offset(center.x, center.y - r * 0.42f))
    }
}

private data class ArenaMetrics(val scale: Float, val offsetX: Float, val offsetY: Float)

private fun computeArenaMetrics(width: Float, height: Float): ArenaMetrics {
    val scale = min(width / WORLD_WIDTH, height / WORLD_HEIGHT)
    val offsetX = (width - WORLD_WIDTH * scale) * 0.5f
    val offsetY = (height - WORLD_HEIGHT * scale) * 0.5f
    return ArenaMetrics(scale, offsetX, offsetY)
}
