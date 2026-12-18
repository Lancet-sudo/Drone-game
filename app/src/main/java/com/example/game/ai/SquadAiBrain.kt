package com.example.game.ai

import com.example.game.model.CompanionStance
import com.example.game.model.CompanionState
import com.example.game.model.DebrisType
import com.example.game.model.GameWorldState
import com.example.game.model.HazardBot
import com.example.game.model.HazardType
import com.example.game.model.ObstacleRect
import com.example.game.model.PilotUnit
import com.example.game.model.RoomMap
import com.example.game.model.Vec2
import com.example.game.model.WORLD_HEIGHT
import com.example.game.model.WORLD_WIDTH
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class AiCommand(
    val moveDir: Vec2,
    val triggerAbility: Boolean = false,
    val triggerDash: Boolean = false,
    val intentLabel: String,
    val targetPos: Vec2? = null,
    val path: List<Vec2> = emptyList(),
    val stunHazardId: Int? = null,
    val activateShield: Boolean = false,
    val tetherTarget: Vec2? = null,
    val herdDebrisId: Int? = null
)

/**
 * Coordinates advanced autonomous decisions across all three squad units:
 * - Sweep-Vac: Utility-weighted A* pathfinding + SLAM frontier exploration + dynamic LiDAR whisker avoidance
 * - Aero-Drone: High-ground aerial intercept, tractor-pull herding, and threat suppression
 * - ECHO-7 Companion: 4-stance Utility AI with SLAM territory partitioning, laser beam avoidance, & player assist
 */
class SquadAiBrain(
    private val pathfinder: GridPathfinder = GridPathfinder()
) {
    private var vacuumRepathCooldown = 0f
    private var companionRepathCooldown = 0f

    fun resetTimers() {
        vacuumRepathCooldown = 0f
        companionRepathCooldown = 0f
    }

    fun computeVacuumAi(
        world: GameWorldState,
        dt: Float,
        companionClaimPos: Vec2?
    ): AiCommand {
        vacuumRepathCooldown = max(0f, vacuumRepathCooldown - dt)
        val vac = world.vacuum

        // 1. Emergency return to charging dock if charge is critically low
        if (vac.charge < 22f || (vac.isDocked && vac.charge < 78f)) {
            val path = computeOrReusePath(
                from = vac.pos,
                goal = world.dockPos,
                existingPath = vac.aiPath,
                world = world,
                ignoreLowProfile = false,
                unitRadius = vac.radius,
                forceRepath = vacuumRepathCooldown <= 0f
            )
            if (vacuumRepathCooldown <= 0f) vacuumRepathCooldown = 0.35f
            val moveDir = steerWithDynamicAvoidance(
                pos = vac.pos,
                path = path,
                obstacles = world.obstacles,
                hazards = world.hazards,
                ignoreLowProfile = false,
                unitRadius = vac.radius
            )
            return AiCommand(
                moveDir = moveDir,
                intentLabel = "DOCK RECHARGE",
                targetPos = world.dockPos,
                path = path
            )
        }

        // 2. Trigger Turbo Vortex when surrounded by cluster or mite is dangerously close
        val nearbyDebris = world.debris.count { it.pos.distanceTo(vac.pos) < 115f }
        val closeThreat = world.hazards.firstOrNull {
            it.type != HazardType.LASER_TURRET && it.stunTimer <= 0f && it.pos.distanceTo(vac.pos) < 95f
        }
        val shouldVortex = vac.vortexCooldown <= 0f && (nearbyDebris >= 3 || closeThreat != null)

        // 3. Dash away if mite or active laser is threatening Vacuum
        val imminentDanger = world.hazards.any { h ->
            (h.type != HazardType.LASER_TURRET && h.stunTimer <= 0f && h.pos.distanceTo(vac.pos) < 58f) ||
                isThreatenedByLaser(vac.pos, h, 52f)
        }
        val shouldDash = vac.dashCooldown <= 0f && imminentDanger && vac.charge > 25f

        // 4. Utility scoring for target selection (prefers clusters, waypoint pings, avoids companion claim)
        val ping = world.waypointPing
        var bestTarget: Vec2? = null
        var bestScore = Float.NEGATIVE_INFINITY

        if (ping != null && world.debris.any { it.pos.distanceTo(ping.pos) < 220f }) {
            val pingDebris = world.debris
                .filter { it.pos.distanceTo(ping.pos) < 220f }
                .minByOrNull { it.pos.distanceTo(vac.pos) }
            if (pingDebris != null) {
                bestTarget = pingDebris.pos
                bestScore = 999f
            }
        }

        if (bestTarget == null) {
            for (node in world.debris) {
                val dist = max(35f, vac.pos.distanceTo(node.pos))
                var utility = (node.value * 18f) / dist
                if (node.type == DebrisType.SPILL) utility *= 1.45f
                if (node.type == DebrisType.GOLD_CORE) utility *= 2.0f
                if (node.type == DebrisType.ENERGY_ORB && vac.charge < 65f) utility *= 1.8f

                var clusterCount = 0
                for (other in world.debris) {
                    if (other.id != node.id && other.pos.distanceTo(node.pos) < 110f) {
                        clusterCount++
                    }
                }
                utility += clusterCount * 0.14f

                if (companionClaimPos != null && node.pos.distanceTo(companionClaimPos) < 130f) {
                    utility *= 0.45f
                }

                for (h in world.hazards) {
                    if (h.stunTimer <= 0f) {
                        val hd = node.pos.distanceTo(h.pos)
                        if (hd < 120f) utility -= (120f - hd) * 0.03f
                    }
                }

                if (utility > bestScore) {
                    bestScore = utility
                    bestTarget = node.pos
                }
            }
        }

        // SLAM Frontier Exploration fallback if no debris target was picked
        val frontierTarget = if (bestTarget == null) findNearestUnmappedFrontier(vac.pos, world.roomMap) else null
        val goal = bestTarget ?: frontierTarget ?: world.dockPos

        val path = computeOrReusePath(
            from = vac.pos,
            goal = goal,
            existingPath = vac.aiPath,
            world = world,
            ignoreLowProfile = false,
            unitRadius = vac.radius,
            forceRepath = vacuumRepathCooldown <= 0f
        )
        if (vacuumRepathCooldown <= 0f) vacuumRepathCooldown = 0.28f

        val dir = steerWithDynamicAvoidance(
            pos = vac.pos,
            path = path,
            obstacles = world.obstacles,
            hazards = world.hazards,
            ignoreLowProfile = false,
            unitRadius = vac.radius
        )
        val label = when {
            shouldVortex -> "TURBO VORTEX"
            ping != null && bestScore > 500f -> "PING SWEEP"
            frontierTarget != null -> "SLAM EXPLORE"
            else -> "A* SWEEP"
        }

        return AiCommand(
            moveDir = dir,
            triggerAbility = shouldVortex,
            triggerDash = shouldDash,
            intentLabel = label,
            targetPos = goal,
            path = path
        )
    }

    fun computeDroneAi(world: GameWorldState): AiCommand {
        val drone = world.drone
        val vac = world.vacuum

        val threateningMite = world.hazards
            .filter { it.type != HazardType.LASER_TURRET && it.stunTimer <= 0f }
            .minByOrNull { it.pos.distanceTo(vac.pos) }

        if (threateningMite != null && threateningMite.pos.distanceTo(vac.pos) < 340f) {
            val intercept = threateningMite.pos + threateningMite.vel * 0.22f
            val distToDrone = drone.pos.distanceTo(threateningMite.pos)
            val triggerPulse = drone.pulseCooldown <= 0f && distToDrone < 165f
            val shouldDash = drone.dashCooldown <= 0f && distToDrone > 260f && drone.energy > 35f

            val move = steerWithDynamicAvoidance(
                pos = drone.pos,
                path = listOf(intercept),
                obstacles = world.obstacles,
                hazards = world.hazards,
                ignoreLowProfile = true,
                unitRadius = drone.radius
            )
            return AiCommand(
                moveDir = move,
                triggerAbility = triggerPulse,
                triggerDash = shouldDash,
                intentLabel = "AIR INTERCEPT",
                targetPos = intercept
            )
        }

        val outlierDebris = world.debris
            .filter { it.type == DebrisType.DUST || it.type == DebrisType.GOLD_CORE }
            .maxByOrNull { it.pos.distanceTo(vac.pos) }

        if (outlierDebris != null) {
            val hoverPos = outlierDebris.pos + (outlierDebris.pos - vac.pos).normalized() * 65f
            val dist = drone.pos.distanceTo(outlierDebris.pos)
            val triggerTractor = drone.pulseCooldown <= 0f && dist < 155f
            return AiCommand(
                moveDir = (hoverPos - drone.pos).normalized(),
                triggerAbility = triggerTractor,
                intentLabel = "HERD DEBRIS",
                targetPos = outlierDebris.pos
            )
        }

        val escortSpot = vac.pos + Vec2(0f, -95f)
        return AiCommand(
            moveDir = (escortSpot - drone.pos).normalized(),
            intentLabel = "ESCORT OVERWATCH",
            targetPos = escortSpot
        )
    }

    fun computeCompanionAi(
        world: GameWorldState,
        dt: Float,
        assistBeaconActive: Boolean
    ): AiCommand {
        companionRepathCooldown = max(0f, companionRepathCooldown - dt)
        val comp = world.companion
        val vac = world.vacuum
        val drone = world.drone

        val activeMite = world.hazards
            .filter { it.type != HazardType.LASER_TURRET && it.stunTimer <= 0f }
            .minByOrNull { it.pos.distanceTo(vac.pos) }

        val vacThreatDist = activeMite?.pos?.distanceTo(vac.pos) ?: Float.MAX_VALUE
        val ping = world.waypointPing

        // Interactive Call-Assist overrides into immediate tactical support at player's position
        if (assistBeaconActive) {
            val playerPos = if (world.pilotUnit == PilotUnit.DRONE) drone.pos else vac.pos
            val nearThreat = world.hazards
                .filter { it.type != HazardType.LASER_TURRET && it.stunTimer <= 0f }
                .minByOrNull { it.pos.distanceTo(playerPos) }

            val stunId = if (comp.arcCooldown <= 0f && nearThreat != null &&
                nearThreat.pos.distanceTo(comp.pos) < 185f
            ) {
                nearThreat.id
            } else {
                null
            }
            val tether = if (drone.energy < 85f && world.pilotUnit == PilotUnit.DRONE) drone.pos else vac.pos
            return AiCommand(
                moveDir = steerWithDynamicAvoidance(
                    pos = comp.pos,
                    path = listOf(playerPos + Vec2(-56f, 44f)),
                    obstacles = world.obstacles,
                    hazards = world.hazards,
                    ignoreLowProfile = true,
                    unitRadius = comp.radius
                ),
                intentLabel = "PLAYER ASSIST",
                targetPos = playerPos,
                stunHazardId = stunId,
                activateShield = comp.shieldCooldown <= 0f,
                tetherTarget = tether
            )
        }

        val effectiveRole = when (comp.stance) {
            CompanionStance.ADAPTIVE -> when {
                vac.hull < 48f || vacThreatDist < 170f -> CompanionStance.GUARDIAN
                ping != null -> CompanionStance.SWEEPER
                world.hazards.count { it.stunTimer <= 0f && it.type != HazardType.LASER_TURRET } >= 2 &&
                    vacThreatDist < 340f -> CompanionStance.HUNTER
                else -> CompanionStance.SWEEPER
            }
            else -> comp.stance
        }

        return when (effectiveRole) {
            CompanionStance.GUARDIAN -> {
                val guardAnchor = vac.pos
                val threatDir = if (activeMite != null && vacThreatDist < 280f) {
                    (activeMite.pos - guardAnchor).normalized()
                } else {
                    Vec2(cos(comp.orbitPhase), sin(comp.orbitPhase))
                }
                val desiredPos = guardAnchor + threatDir * 72f
                val activateShield = comp.shieldCooldown <= 0f &&
                    (vacThreatDist < 185f || vac.hull < 65f)
                val stunId = if (comp.arcCooldown <= 0f && activeMite != null &&
                    activeMite.pos.distanceTo(comp.pos) < 155f
                ) {
                    activeMite.id
                } else {
                    null
                }
                val tether = if (vac.charge < 68f) vac.pos else if (drone.energy < 55f) drone.pos else null

                AiCommand(
                    moveDir = steerWithDynamicAvoidance(
                        pos = comp.pos,
                        path = listOf(desiredPos),
                        obstacles = world.obstacles,
                        hazards = world.hazards,
                        ignoreLowProfile = true,
                        unitRadius = comp.radius
                    ),
                    intentLabel = if (tether != null) "AEGIS TETHER" else "SHIELD GUARD",
                    targetPos = desiredPos,
                    stunHazardId = stunId,
                    activateShield = activateShield,
                    tetherTarget = tether
                )
            }

            CompanionStance.HUNTER -> {
                val targetHazard = world.hazards
                    .filter { it.type != HazardType.LASER_TURRET }
                    .minByOrNull { h ->
                        val stunPenalty = if (h.stunTimer > 0f) 420f else 0f
                        h.pos.distanceTo(comp.pos) + stunPenalty
                    }

                if (targetHazard != null) {
                    val intercept = targetHazard.pos + targetHazard.vel * 0.28f
                    val path = computeOrReusePath(
                        from = comp.pos,
                        goal = intercept,
                        existingPath = comp.path,
                        world = world,
                        ignoreLowProfile = true,
                        unitRadius = comp.radius,
                        forceRepath = companionRepathCooldown <= 0f
                    )
                    if (companionRepathCooldown <= 0f) companionRepathCooldown = 0.24f

                    val stunId = if (comp.arcCooldown <= 0f &&
                        targetHazard.stunTimer <= 0f &&
                        targetHazard.pos.distanceTo(comp.pos) < 165f
                    ) {
                        targetHazard.id
                    } else {
                        null
                    }
                    AiCommand(
                        moveDir = steerWithDynamicAvoidance(
                            pos = comp.pos,
                            path = path,
                            obstacles = world.obstacles,
                            hazards = world.hazards,
                            ignoreLowProfile = true,
                            unitRadius = comp.radius,
                            avoidMites = false
                        ),
                        intentLabel = if (stunId != null) "ARC STUN" else "HUNTER FLANK",
                        targetPos = intercept,
                        path = path,
                        stunHazardId = stunId
                    )
                } else {
                    computeSweeperCommand(comp, world, ping?.pos)
                }
            }

            CompanionStance.SWEEPER, CompanionStance.ADAPTIVE -> {
                computeSweeperCommand(comp, world, ping?.pos)
            }
        }
    }

    private fun computeSweeperCommand(
        comp: CompanionState,
        world: GameWorldState,
        pingPos: Vec2?
    ): AiCommand {
        val vacPos = world.vacuum.pos
        val targetNode = if (pingPos != null) {
            world.debris
                .filter { it.pos.distanceTo(pingPos) < 250f }
                .minByOrNull { it.pos.distanceTo(comp.pos) }
        } else {
            null
        } ?: world.debris.maxByOrNull { node ->
            val distFromVac = node.pos.distanceTo(vacPos)
            val distFromComp = max(40f, node.pos.distanceTo(comp.pos))
            (node.value * 20f + distFromVac * 0.45f) / distFromComp
        }

        val frontierGoal = if (targetNode == null) findNearestUnmappedFrontier(comp.pos, world.roomMap) else null
        val goal = targetNode?.pos ?: frontierGoal ?: (vacPos + Vec2(90f, -60f))
        val path = computeOrReusePath(
            from = comp.pos,
            goal = goal,
            existingPath = comp.path,
            world = world,
            ignoreLowProfile = true,
            unitRadius = comp.radius,
            forceRepath = companionRepathCooldown <= 0f
        )
        if (companionRepathCooldown <= 0f) companionRepathCooldown = 0.25f

        val opportunityHazard = world.hazards.firstOrNull {
            it.type != HazardType.LASER_TURRET && it.stunTimer <= 0f && it.pos.distanceTo(comp.pos) < 130f
        }
        val stunId = if (comp.arcCooldown <= 0f) opportunityHazard?.id else null

        val herdId = targetNode?.takeIf {
            it.pos.distanceTo(comp.pos) < 135f && it.pos.distanceTo(vacPos) > 150f
        }?.id

        val label = when {
            pingPos != null && targetNode != null && targetNode.pos.distanceTo(pingPos) < 250f -> "PING ASSIST"
            frontierGoal != null -> "SLAM MAPPING"
            else -> "PARTITION SWEEP"
        }

        return AiCommand(
            moveDir = steerWithDynamicAvoidance(
                pos = comp.pos,
                path = path,
                obstacles = world.obstacles,
                hazards = world.hazards,
                ignoreLowProfile = true,
                unitRadius = comp.radius
            ),
            intentLabel = label,
            targetPos = goal,
            path = path,
            stunHazardId = stunId,
            herdDebrisId = herdId
        )
    }

    private fun findNearestUnmappedFrontier(pos: Vec2, map: RoomMap): Vec2? {
        val cellW = WORLD_WIDTH / map.cols
        val cellH = WORLD_HEIGHT / map.rows
        var best: Vec2? = null
        var bestDist = Float.MAX_VALUE

        for (r in 1 until map.rows - 1) {
            for (c in 1 until map.cols - 1) {
                if (map.tiles[r * map.cols + c] != 0) continue
                // Frontier: unmapped cell adjacent to a mapped clear cell
                val hasMappedNeighbor =
                    map.tiles[r * map.cols + (c - 1)] == 1 ||
                        map.tiles[r * map.cols + (c + 1)] == 1 ||
                        map.tiles[(r - 1) * map.cols + c] == 1 ||
                        map.tiles[(r + 1) * map.cols + c] == 1
                if (!hasMappedNeighbor) continue
                val center = Vec2((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                val d = pos.distanceTo(center)
                if (d < bestDist) {
                    bestDist = d
                    best = center
                }
            }
        }
        return best
    }

    private fun computeOrReusePath(
        from: Vec2,
        goal: Vec2,
        existingPath: List<Vec2>,
        world: GameWorldState,
        ignoreLowProfile: Boolean,
        unitRadius: Float,
        forceRepath: Boolean
    ): List<Vec2> {
        if (!forceRepath && existingPath.isNotEmpty() && existingPath.last().distanceTo(goal) < 55f) {
            val trimmed = existingPath.dropWhile { it.distanceTo(from) < 32f }
            if (trimmed.isNotEmpty()) return trimmed
        }
        if (pathfinder.isSegmentClear(from, goal, world.obstacles, ignoreLowProfile, unitRadius * 0.65f)) {
            return listOf(goal)
        }
        return pathfinder.findPath(from, goal, world.obstacles, world.hazards, ignoreLowProfile, unitRadius)
    }

    /**
     * Multi-ray LiDAR whisker + potential field dynamic obstacle and laser avoidance.
     */
    private fun steerWithDynamicAvoidance(
        pos: Vec2,
        path: List<Vec2>,
        obstacles: List<ObstacleRect>,
        hazards: List<HazardBot>,
        ignoreLowProfile: Boolean,
        unitRadius: Float,
        avoidMites: Boolean = true
    ): Vec2 {
        val waypoint = path.firstOrNull { it.distanceTo(pos) > 22f } ?: path.lastOrNull() ?: return Vec2.Zero
        var steer = (waypoint - pos).normalized()

        // 1. Dynamic Obstacle Corner Whiskers (forward-left and forward-right rays)
        val baseAngle = kotlin.math.atan2(steer.y, steer.x)
        val lookDist = unitRadius + 44f
        val leftWhisker = pos + Vec2(cos(baseAngle - 0.55f), sin(baseAngle - 0.55f)) * lookDist
        val rightWhisker = pos + Vec2(cos(baseAngle + 0.55f), sin(baseAngle + 0.55f)) * lookDist

        val leftBlocked = hitsObstacle(leftWhisker, obstacles, ignoreLowProfile, unitRadius * 0.55f)
        val rightBlocked = hitsObstacle(rightWhisker, obstacles, ignoreLowProfile, unitRadius * 0.55f)
        if (leftBlocked && !rightBlocked) {
            steer = steer + Vec2(cos(baseAngle + 1.25f), sin(baseAngle + 1.25f)) * 0.95f
        } else if (rightBlocked && !leftBlocked) {
            steer = steer + Vec2(cos(baseAngle - 1.25f), sin(baseAngle - 1.25f)) * 0.95f
        }

        // 2. Dynamic Hazard Repulsion (mites + sweeping laser beams)
        for (h in hazards) {
            if (h.type == HazardType.LASER_TURRET) {
                if (h.laserActive || h.telegraphing) {
                    val beamDir = Vec2(cos(h.laserAngle), sin(h.laserAngle))
                    val beamEnd = h.pos + beamDir * 720f
                    val perpDist = distanceToSegment(pos, h.pos, beamEnd)
                    if (perpDist < 95f) {
                        val normal = Vec2(-beamDir.y, beamDir.x)
                        val sideSign = if ((pos.x - h.pos.x) * normal.x + (pos.y - h.pos.y) * normal.y >= 0f) 1f else -1f
                        steer = steer + normal * (sideSign * (1f - perpDist / 95f) * 2.1f)
                    }
                }
            } else if (avoidMites && h.stunTimer <= 0f) {
                val away = pos - h.pos
                val d = away.length()
                if (d in 1f..115f) {
                    val weight = (1f - d / 115f) * 1.45f
                    steer = steer + away.normalized() * weight
                }
            }
        }
        return steer.normalized()
    }

    private fun hitsObstacle(
        p: Vec2,
        obstacles: List<ObstacleRect>,
        ignoreLowProfile: Boolean,
        pad: Float
    ): Boolean {
        if (p.x < pad || p.x > WORLD_WIDTH - pad || p.y < pad || p.y > WORLD_HEIGHT - pad) return true
        return obstacles.any { obs ->
            if (ignoreLowProfile && obs.lowProfile) return@any false
            p.x >= obs.left - pad && p.x <= obs.right + pad &&
                p.y >= obs.top - pad && p.y <= obs.bottom + pad
        }
    }

    private fun isThreatenedByLaser(pos: Vec2, h: HazardBot, threshold: Float): Boolean {
        if (h.type != HazardType.LASER_TURRET || (!h.laserActive && !h.telegraphing)) return false
        val beamEnd = h.pos + Vec2(cos(h.laserAngle), sin(h.laserAngle)) * 720f
        return distanceToSegment(pos, h.pos, beamEnd) < threshold
    }

    private fun distanceToSegment(p: Vec2, a: Vec2, b: Vec2): Float {
        val ab = b - a
        val lenSq = ab.x * ab.x + ab.y * ab.y
        if (lenSq < 1e-4f) return p.distanceTo(a)
        val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / lenSq).coerceIn(0f, 1f)
        return p.distanceTo(a + ab * t)
    }
}
