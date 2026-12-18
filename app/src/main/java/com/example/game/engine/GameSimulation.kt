package com.example.game.engine

import com.example.game.ai.SquadAiBrain
import com.example.game.model.BeamFx
import com.example.game.model.DebrisNode
import com.example.game.model.DebrisType
import com.example.game.model.FloatingTextFx
import com.example.game.model.GamePhase
import com.example.game.model.GameWorldState
import com.example.game.model.HazardBot
import com.example.game.model.HazardType
import com.example.game.model.ObstacleRect
import com.example.game.model.ParticleFx
import com.example.game.model.PilotUnit
import com.example.game.model.PlayerInput
import com.example.game.model.RoomMap
import com.example.game.model.ShockwaveFx
import com.example.game.model.Vec2
import com.example.game.model.WORLD_HEIGHT
import com.example.game.model.WORLD_WIDTH
import com.example.game.model.WaypointPing
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin deterministic-step simulation engine for AeroSweep.
 * Features realistic Drone aerodynamics (momentum, quadratic wind resistance, vent currents,
 * counter-thrust steering, banking), SLAM room mapping, and tri-unit cooperative combat.
 */
class GameSimulation(
    private val aiBrain: SquadAiBrain = SquadAiBrain()
) {
    private var nextEntityId = 5000
    private val rng = Random(2026)

    fun step(world: GameWorldState, rawDt: Float, input: PlayerInput): GameWorldState {
        if (world.phase != GamePhase.PLAYING) return world
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        var state = world.copy(
            elapsedSeconds = world.elapsedSeconds + dt,
            screenShake = max(0f, world.screenShake - dt * 28f),
            comboTimer = max(0f, world.comboTimer - dt)
        )
        if (state.comboTimer <= 0f && state.combo > 1) {
            state = state.copy(combo = 1)
        }

        if (input.swapUnitPressed) {
            val nextPilot = if (state.pilotUnit == PilotUnit.DRONE) PilotUnit.VACUUM else PilotUnit.DRONE
            state = state.copy(
                pilotUnit = nextPilot,
                floatingTexts = state.floatingTexts + FloatingTextFx(
                    pos = if (nextPilot == PilotUnit.DRONE) state.drone.pos else state.vacuum.pos,
                    text = if (nextPilot == PilotUnit.DRONE) "DRONE LINKED" else "VAC LINKED",
                    colorType = if (nextPilot == PilotUnit.DRONE) 0 else 1,
                    ttl = 0.9f
                )
            )
        }

        val ping = when {
            input.pingWorldPos != null -> WaypointPing(input.pingWorldPos, ttl = 6.5f)
            state.waypointPing != null -> {
                val rem = state.waypointPing!!.ttl - dt
                if (rem > 0f) state.waypointPing!!.copy(ttl = rem) else null
            }
            else -> null
        }
        state = state.copy(waypointPing = ping)

        val companionCmd = aiBrain.computeCompanionAi(state, dt, input.callAssistPressed)
        val vacuumAiCmd = if (state.pilotUnit == PilotUnit.DRONE) {
            aiBrain.computeVacuumAi(state, dt, companionCmd.targetPos)
        } else null
        val droneAiCmd = if (state.pilotUnit == PilotUnit.VACUUM) {
            aiBrain.computeDroneAi(state)
        } else null

        val newShockwaves = state.shockwaves.toMutableList()
        val newParticles = state.particles.toMutableList()
        val newTexts = state.floatingTexts.toMutableList()
        val newBeams = state.beams.toMutableList()
        var score = state.score
        var combo = state.combo
        var comboTimer = state.comboTimer
        var aiAssists = state.aiAssists
        var hazardsNeutralized = state.hazardsNeutralized
        var shake = state.screenShake

        fun addComboScore(base: Int, atPos: Vec2, colorType: Int, labelPrefix: String = "+") {
            val earned = base * combo
            score += earned
            combo = (combo + 1).coerceAtMost(12)
            comboTimer = 3.2f
            newTexts.add(
                FloatingTextFx(
                    pos = atPos + Vec2(0f, -18f),
                    text = "$labelPrefix$earned",
                    colorType = colorType,
                    ttl = 0.85f
                )
            )
        }

        // 1. Update Aero-Drone with Realistic Momentum, Wind Resistance & Intuitive Steering
        var drone = state.drone
        val rawStick = if (state.pilotUnit == PilotUnit.DRONE) input.moveVector else (droneAiCmd?.moveDir ?: Vec2.Zero)
        val droneAction = if (state.pilotUnit == PilotUnit.DRONE) input.primaryActionPressed else (droneAiCmd?.triggerAbility == true)
        val droneDash = if (state.pilotUnit == PilotUnit.DRONE) input.dashPressed else (droneAiCmd?.triggerDash == true)

        // Apply intuitive non-linear steering curve for fine hover control & snappy max thrust
        val stickMag = rawStick.length().coerceIn(0f, 1f)
        val shapedMag = if (stickMag > 0.001f) stickMag.pow(input.steeringCurveExponent) else 0f
        val shapedThrustDir = if (stickMag > 0.001f) rawStick.normalized() * shapedMag else Vec2.Zero

        // Compute local airflow (ambient wind + active ventilation WindZones)
        var localWind = state.ambientWind
        var inCrosswind = false
        for (wz in state.windZones) {
            if (drone.pos.x in wz.left..wz.right && drone.pos.y in wz.top..wz.bottom) {
                localWind = localWind + wz.windVelocity
                inCrosswind = true
            }
        }

        drone = drone.copy(
            pulseCooldown = max(0f, drone.pulseCooldown - dt),
            dashCooldown = max(0f, drone.dashCooldown - dt),
            dashTimer = max(0f, drone.dashTimer - dt),
            tractorActiveTimer = max(0f, drone.tractorActiveTimer - dt),
            energy = (drone.energy + dt * 11f).coerceAtMost(drone.maxEnergy),
            rotorPhase = (drone.rotorPhase + dt * (22f + shapedMag * 16f)) % (2f * PI.toFloat()),
            inCrosswind = inCrosswind,
            thrustDir = shapedThrustDir,
            aiIntentLabel = if (state.pilotUnit == PilotUnit.DRONE) "MANUAL PILOT" else (droneAiCmd?.intentLabel ?: "AIR SUPPORT"),
            aiTarget = if (state.pilotUnit == PilotUnit.DRONE) null else droneAiCmd?.targetPos
        )

        var nextDroneVel = drone.vel
        if (droneDash && drone.dashCooldown <= 0f && drone.energy >= 18f) {
            val dashDir = if (shapedThrustDir.length() > 0.08f) shapedThrustDir.normalized() else Vec2(cos(drone.headingRad), sin(drone.headingRad))
            nextDroneVel = dashDir * 820f
            drone = drone.copy(
                dashCooldown = 1.4f,
                dashTimer = 0.24f,
                energy = drone.energy - 18f
            )
            newShockwaves.add(ShockwaveFx(drone.pos, 18f, 75f, colorType = 0))
            spawnBurst(newParticles, drone.pos, colorType = 0, count = 10)
        } else if (drone.dashTimer <= 0f) {
            // Realistic thrust acceleration + counter-thrust braking for intuitive cornering
            val baseThrustAccel = 1950f
            val dotProduct = if (shapedMag > 0.05f && nextDroneVel.length() > 15f) {
                (nextDroneVel.normalized().x * shapedThrustDir.normalized().x) +
                    (nextDroneVel.normalized().y * shapedThrustDir.normalized().y)
            } else 1f
            val counterThrustMultiplier = if (dotProduct < 0f) 1.38f else 1.0f
            val thrustAccel = shapedThrustDir * (baseThrustAccel * counterThrustMultiplier)

            // Relative velocity against air mass for realistic quadratic wind resistance
            val relativeVel = nextDroneVel - localWind
            val relSpeed = relativeVel.length()
            val linearDrag = if (stickMag < 0.05f && input.autoHoverBrake) 3.4f else 1.65f
            val quadraticDrag = 0.0048f
            val dragAccel = relativeVel * -(linearDrag + relSpeed * quadraticDrag)

            val totalAccel = thrustAccel + dragAccel
            nextDroneVel = nextDroneVel + totalAccel * dt
        } else {
            // Minimal drag during dash burst
            nextDroneVel = nextDroneVel * (1f - dt * 1.4f)
        }

        // Clamp terminal velocity & compute realistic visual bank + pitch
        val speed = nextDroneVel.length()
        if (speed > 860f) {
            nextDroneVel = nextDroneVel.normalized() * 860f
        }

        val movedDronePos = resolveCollisions(
            pos = drone.pos + nextDroneVel * dt,
            radius = drone.radius,
            obstacles = state.obstacles,
            ignoreLowProfile = true
        )
        // Smooth angular turn interpolation toward thrust or velocity direction
        val desiredHeading = when {
            shapedThrustDir.length() > 0.08f -> atan2(shapedThrustDir.y, shapedThrustDir.x)
            nextDroneVel.length() > 28f -> atan2(nextDroneVel.y, nextDroneVel.x)
            else -> drone.headingRad
        }
        val headingDelta = shortestAngleDiff(drone.headingRad, desiredHeading)
        val newHeading = drone.headingRad + headingDelta * (dt * 12f).coerceIn(0f, 1f)

        // Bank angle proportional to lateral velocity relative to heading
        val headingRight = Vec2(-sin(newHeading), cos(newHeading))
        val lateralSpeed = nextDroneVel.x * headingRight.x + nextDroneVel.y * headingRight.y
        val targetBank = (lateralSpeed / 360f).coerceIn(-1f, 1f)
        val nextBank = drone.bankAngle + (targetBank - drone.bankAngle) * (dt * 10f).coerceIn(0f, 1f)
        val nextPitch = drone.pitchFactor + (shapedMag - drone.pitchFactor) * (dt * 10f).coerceIn(0f, 1f)

        drone = drone.copy(
            pos = movedDronePos,
            vel = nextDroneVel,
            headingRad = newHeading,
            bankAngle = nextBank,
            pitchFactor = nextPitch,
            airspeed = (nextDroneVel - localWind).length()
        )

        // Emit subtle thruster slipstream particles at high speed
        if (shapedMag > 0.45f && rng.nextFloat() < 0.35f) {
            newParticles.add(
                ParticleFx(
                    pos = drone.pos - shapedThrustDir.normalized() * 18f,
                    vel = -shapedThrustDir.normalized() * 110f + localWind * 0.4f,
                    colorType = 0,
                    size = 3f,
                    ttl = 0.25f,
                    maxTtl = 0.25f
                )
            )
        }

        // Drone Sonic Pulse + Tractor Pull
        val hazards = state.hazards.toMutableList()
        val debris = state.debris.toMutableList()

        if (droneAction && drone.pulseCooldown <= 0f && drone.energy >= 14f) {
            drone = drone.copy(
                pulseCooldown = 0.65f,
                tractorActiveTimer = 0.55f,
                energy = drone.energy - 14f
            )
            newShockwaves.add(ShockwaveFx(drone.pos, 20f, 210f, colorType = 0))
            spawnBurst(newParticles, drone.pos, colorType = 0, count = 14)
            shake = max(shake, 6f)

            for (i in hazards.indices) {
                val h = hazards[i]
                if (h.type != HazardType.LASER_TURRET && h.pos.distanceTo(drone.pos) <= 205f) {
                    val push = (h.pos - drone.pos).normalized() * 260f
                    val nextHp = h.hp - 1
                    hazards[i] = h.copy(
                        hp = nextHp,
                        stunTimer = 2.6f,
                        vel = push
                    )
                    newBeams.add(BeamFx(drone.pos, h.pos, colorType = 0, ttl = 0.22f))
                    if (nextHp <= 0) {
                        hazardsNeutralized++
                        addComboScore(120, h.pos, colorType = 0, labelPrefix = "ZAP +")
                        spawnBurst(newParticles, h.pos, colorType = 3, count = 16)
                    } else {
                        newTexts.add(FloatingTextFx(h.pos + Vec2(0f, -20f), "STUNNED", 0, 0.7f))
                    }
                }
            }
            hazards.removeAll { it.hp <= 0 }
        }

        if (drone.tractorActiveTimer > 0f) {
            for (i in debris.indices) {
                val d = debris[i]
                if (d.pos.distanceTo(drone.pos) < 235f) {
                    val pullDest = state.vacuum.pos
                    val pullDir = (pullDest - d.pos).normalized()
                    debris[i] = d.copy(
                        vel = pullDir * 400f,
                        pulledByDrone = true
                    )
                    if (rng.nextFloat() < 0.25f) {
                        newBeams.add(BeamFx(drone.pos, d.pos, colorType = 0, ttl = 0.08f))
                    }
                }
            }
        }

        // 2. Update Vacuum (Player or A* Autonomous)
        var vac = state.vacuum
        val vacMoveInput = if (state.pilotUnit == PilotUnit.VACUUM) input.moveVector else (vacuumAiCmd?.moveDir ?: Vec2.Zero)
        val vacAction = if (state.pilotUnit == PilotUnit.VACUUM) input.primaryActionPressed else (vacuumAiCmd?.triggerAbility == true)
        val vacDash = if (state.pilotUnit == PilotUnit.VACUUM) input.dashPressed else (vacuumAiCmd?.triggerDash == true)

        val isDocked = vac.pos.distanceTo(state.dockPos) < 58f
        vac = vac.copy(
            vortexCooldown = max(0f, vac.vortexCooldown - dt),
            vortexTimer = max(0f, vac.vortexTimer - dt),
            dashCooldown = max(0f, vac.dashCooldown - dt),
            dashTimer = max(0f, vac.dashTimer - dt),
            invulnTimer = max(0f, vac.invulnTimer - dt),
            isDocked = isDocked,
            charge = if (isDocked) {
                (vac.charge + dt * 36f).coerceAtMost(vac.maxCharge)
            } else {
                (vac.charge - dt * 1.15f).coerceAtLeast(5f)
            },
            hull = if (isDocked) (vac.hull + dt * 10f).coerceAtMost(vac.maxHull) else vac.hull,
            aiIntentLabel = if (state.pilotUnit == PilotUnit.VACUUM) "MANUAL PILOT" else (vacuumAiCmd?.intentLabel ?: "A* SWEEP"),
            aiTarget = if (state.pilotUnit == PilotUnit.VACUUM) null else vacuumAiCmd?.targetPos,
            aiPath = if (state.pilotUnit == PilotUnit.VACUUM) emptyList() else (vacuumAiCmd?.path ?: emptyList())
        )

        if (vacDash && vac.dashCooldown <= 0f && vac.charge >= 14f) {
            val dashDir = if (vacMoveInput.length() > 0.1f) vacMoveInput.normalized() else Vec2(cos(vac.headingRad), sin(vac.headingRad))
            vac = vac.copy(
                vel = dashDir * 680f,
                dashCooldown = 1.6f,
                dashTimer = 0.22f,
                invulnTimer = max(vac.invulnTimer, 0.35f),
                charge = vac.charge - 14f
            )
            newShockwaves.add(ShockwaveFx(vac.pos, 20f, 80f, colorType = 1))
        } else {
            val baseSpeed = if (vac.vortexTimer > 0f) 340f else 295f
            val targetVel = vacMoveInput * baseSpeed
            val blend = (dt * 9.5f).coerceIn(0f, 1f)
            vac = vac.copy(vel = vac.vel + (targetVel - vac.vel) * blend)
        }

        val movedVacPos = resolveCollisions(
            pos = vac.pos + vac.vel * dt,
            radius = vac.radius,
            obstacles = state.obstacles,
            ignoreLowProfile = false
        )
        val vacHeading = if (vac.vel.length() > 14f) atan2(vac.vel.y, vac.vel.x) else vac.headingRad
        vac = vac.copy(pos = movedVacPos, headingRad = vacHeading)

        if (vacAction && vac.vortexCooldown <= 0f && vac.charge >= 12f) {
            vac = vac.copy(
                vortexCooldown = 1.35f,
                vortexTimer = 0.75f,
                charge = vac.charge - 12f
            )
            newShockwaves.add(ShockwaveFx(vac.pos, 24f, 175f, colorType = 1))
            spawnBurst(newParticles, vac.pos, colorType = 1, count = 14)

            for (i in hazards.indices) {
                val h = hazards[i]
                if (h.type != HazardType.LASER_TURRET && h.pos.distanceTo(vac.pos) <= 135f) {
                    hazards[i] = h.copy(
                        stunTimer = max(h.stunTimer, 1.4f),
                        vel = (h.pos - vac.pos).normalized() * 310f
                    )
                }
            }
        }

        // 3. Update ECHO-7 Companion AI
        var comp = state.companion
        comp = comp.copy(
            shieldCooldown = max(0f, comp.shieldCooldown - dt),
            shieldActiveTimer = max(0f, comp.shieldActiveTimer - dt),
            arcCooldown = max(0f, comp.arcCooldown - dt),
            orbitPhase = (comp.orbitPhase + dt * 2.4f) % (2f * PI.toFloat()),
            activeSubRole = companionCmd.intentLabel,
            targetPos = companionCmd.targetPos,
            path = companionCmd.path,
            tetherTargetPos = companionCmd.tetherTarget
        )

        val compTargetVel = companionCmd.moveDir * 365f
        comp = comp.copy(
            vel = comp.vel + (compTargetVel - comp.vel) * (dt * 10f).coerceIn(0f, 1f)
        )
        val movedCompPos = resolveCollisions(
            pos = comp.pos + comp.vel * dt,
            radius = comp.radius,
            obstacles = state.obstacles,
            ignoreLowProfile = true
        )
        comp = comp.copy(pos = movedCompPos)

        if (companionCmd.activateShield && comp.shieldCooldown <= 0f) {
            comp = comp.copy(shieldCooldown = 5.5f, shieldActiveTimer = 2.6f)
            aiAssists++
            newShockwaves.add(ShockwaveFx(vac.pos, 25f, 120f, colorType = 2))
            newTexts.add(FloatingTextFx(comp.pos + Vec2(0f, -20f), "AEGIS SHIELD", 2, 0.9f))
        }

        if (companionCmd.tetherTarget != null) {
            vac = vac.copy(charge = (vac.charge + dt * 14f).coerceAtMost(vac.maxCharge))
            drone = drone.copy(energy = (drone.energy + dt * 14f).coerceAtMost(drone.maxEnergy))
            if (rng.nextFloat() < 0.2f) {
                newBeams.add(BeamFx(comp.pos, companionCmd.tetherTarget, colorType = 2, ttl = 0.1f))
            }
        }

        val stunId = companionCmd.stunHazardId
        if (stunId != null && comp.arcCooldown <= 0f) {
            val hIdx = hazards.indexOfFirst { it.id == stunId }
            if (hIdx >= 0) {
                val h = hazards[hIdx]
                val nextHp = h.hp - 1
                comp = comp.copy(arcCooldown = 1.65f)
                aiAssists++
                newBeams.add(BeamFx(comp.pos, h.pos, colorType = 2, ttl = 0.25f))
                spawnBurst(newParticles, h.pos, colorType = 2, count = 10)
                if (nextHp <= 0) {
                    hazards.removeAt(hIdx)
                    hazardsNeutralized++
                    addComboScore(110, h.pos, colorType = 2, labelPrefix = "ECHO +")
                } else {
                    hazards[hIdx] = h.copy(hp = nextHp, stunTimer = 2.2f)
                    newTexts.add(FloatingTextFx(h.pos + Vec2(0f, -18f), "ARC STUN", 2, 0.7f))
                }
            }
        }

        val herdId = companionCmd.herdDebrisId
        if (herdId != null) {
            val dIdx = debris.indexOfFirst { it.id == herdId }
            if (dIdx >= 0) {
                val d = debris[dIdx]
                val pull = (vac.pos - d.pos).normalized() * 260f
                debris[dIdx] = d.copy(vel = pull, pulledByDrone = true)
                newBeams.add(BeamFx(comp.pos, d.pos, colorType = 2, ttl = 0.08f))
            }
        }

        // 4. Automatic SLAM Room Mapping update across all 3 squad scanners
        val updatedRoomMap = updateRoomMap(
            map = state.roomMap,
            obstacles = state.obstacles,
            dronePos = drone.pos,
            vacPos = vac.pos,
            compPos = comp.pos
        )

        // 5. Debris physics & collection
        val vacIntakeRadius = if (vac.vortexTimer > 0f) 145f else 54f
        val dIter = debris.listIterator()
        while (dIter.hasNext()) {
            var d = dIter.next()
            if (d.vel.length() > 1f) {
                val nextP = resolveCollisions(d.pos + d.vel * dt, d.radius, state.obstacles, ignoreLowProfile = true)
                d = d.copy(pos = nextP, vel = d.vel * 0.88f, pulledByDrone = d.vel.length() > 25f)
                dIter.set(d)
            }

            val distToVac = d.pos.distanceTo(vac.pos)
            if (distToVac < vacIntakeRadius && distToVac > 30f) {
                val suctionDir = (vac.pos - d.pos).normalized()
                val speedMove = if (vac.vortexTimer > 0f) 460f else 220f
                d = d.copy(pos = d.pos + suctionDir * speedMove * dt)
                dIter.set(d)
            }

            val collectedByVac = d.pos.distanceTo(vac.pos) <= (vac.radius + d.radius + 8f)
            val collectedByComp = d.pos.distanceTo(comp.pos) <= (comp.radius + d.radius + 10f)
            val collectedByDrone = d.type == DebrisType.ENERGY_ORB && d.pos.distanceTo(drone.pos) <= (drone.radius + d.radius + 8f)

            if (collectedByVac || collectedByComp || collectedByDrone) {
                dIter.remove()
                when (d.type) {
                    DebrisType.ENERGY_ORB -> {
                        drone = drone.copy(energy = (drone.energy + 35f).coerceAtMost(drone.maxEnergy))
                        vac = vac.copy(
                            charge = (vac.charge + 30f).coerceAtMost(vac.maxCharge),
                            hull = (vac.hull + 12f).coerceAtMost(vac.maxHull)
                        )
                        addComboScore(d.value, d.pos, colorType = 1, labelPrefix = "CELL +")
                    }
                    else -> {
                        val colorIdx = if (collectedByComp) 2 else 1
                        if (collectedByComp) aiAssists++
                        if (d.pulledByDrone && collectedByVac) {
                            aiAssists++
                            addComboScore(d.value + 15, d.pos, colorType = 0, labelPrefix = "SYNERGY +")
                        } else {
                            addComboScore(d.value, d.pos, colorType = colorIdx)
                        }
                    }
                }
                spawnBurst(newParticles, d.pos, colorType = if (d.type == DebrisType.GOLD_CORE) 0 else 1, count = 6)
            }
        }

        // 6. Update Hazards
        for (i in hazards.indices) {
            var h = hazards[i]
            val stunned = h.stunTimer > 0f
            h = h.copy(stunTimer = max(0f, h.stunTimer - dt))

            when (h.type) {
                HazardType.STATIC_MITE, HazardType.SPILL_SPREADER -> {
                    if (!stunned) {
                        val targetUnitPos = if (h.pos.distanceTo(vac.pos) < 390f) vac.pos else h.homePos
                        val desired = (targetUnitPos - h.pos).normalized()
                        val miteSpeed = if (h.type == HazardType.STATIC_MITE) 155f else 115f
                        val nextVel = h.vel + (desired * miteSpeed - h.vel) * (dt * 4.5f).coerceIn(0f, 1f)
                        val nextPos = resolveCollisions(h.pos + nextVel * dt, h.radius, state.obstacles, ignoreLowProfile = false)
                        h = h.copy(pos = nextPos, vel = nextVel, actionTimer = h.actionTimer + dt)

                        if (h.type == HazardType.SPILL_SPREADER && h.actionTimer >= 4.2f && debris.size < 95) {
                            h = h.copy(actionTimer = 0f)
                            debris.add(
                                DebrisNode(
                                    id = nextEntityId++,
                                    pos = h.pos,
                                    type = DebrisType.SPILL,
                                    radius = 20f,
                                    value = 30
                                )
                            )
                        }
                    } else {
                        val nextPos = resolveCollisions(h.pos + h.vel * dt, h.radius, state.obstacles, ignoreLowProfile = false)
                        h = h.copy(pos = nextPos, vel = h.vel * 0.85f)
                    }

                    if (!stunned && h.pos.distanceTo(vac.pos) < (h.radius + vac.radius - 4f)) {
                        if (comp.shieldActiveTimer > 0f) {
                            h = h.copy(stunTimer = 2.0f, vel = (h.pos - vac.pos).normalized() * 340f)
                            newTexts.add(FloatingTextFx(vac.pos + Vec2(0f, -24f), "BLOCKED!", 2, 0.7f))
                            newShockwaves.add(ShockwaveFx(vac.pos, 25f, 95f, colorType = 2))
                        } else if (vac.invulnTimer <= 0f) {
                            vac = vac.copy(hull = (vac.hull - 16f).coerceAtLeast(0f), invulnTimer = 1.1f)
                            combo = 1
                            shake = max(shake, 14f)
                            newShockwaves.add(ShockwaveFx(vac.pos, 20f, 110f, colorType = 3))
                            newTexts.add(FloatingTextFx(vac.pos + Vec2(0f, -24f), "-16 HULL", 3, 0.9f))
                            h = h.copy(vel = (h.pos - vac.pos).normalized() * 260f)
                        }
                    }
                }

                HazardType.LASER_TURRET -> {
                    val cycle = (h.actionTimer + dt) % 6.0f
                    val telegraph = cycle in 2.6f..3.6f
                    val firing = cycle in 3.6f..5.3f
                    val sweepRate = if (firing) 0.75f else 0.4f
                    val nextAngle = h.laserAngle + sweepRate * dt
                    h = h.copy(
                        actionTimer = cycle,
                        telegraphing = telegraph,
                        laserActive = firing,
                        laserAngle = nextAngle
                    )

                    if (firing) {
                        val beamEnd = h.pos + Vec2(cos(nextAngle), sin(nextAngle)) * 720f
                        if (vac.invulnTimer <= 0f && comp.shieldActiveTimer <= 0f &&
                            distancePointToSegment(vac.pos, h.pos, beamEnd) < vac.radius * 0.85f
                        ) {
                            vac = vac.copy(hull = (vac.hull - 18f).coerceAtLeast(0f), invulnTimer = 1.0f)
                            combo = 1
                            shake = max(shake, 15f)
                            newTexts.add(FloatingTextFx(vac.pos + Vec2(0f, -26f), "LASER HIT!", 3, 0.9f))
                        }
                        if (drone.dashTimer <= 0f &&
                            distancePointToSegment(drone.pos, h.pos, beamEnd) < drone.radius * 0.75f
                        ) {
                            drone = drone.copy(energy = (drone.energy - dt * 38f).coerceAtLeast(0f))
                        }
                    }
                }
            }
            hazards[i] = h
        }

        // 7. Update FX lifetimes
        val updatedShockwaves = newShockwaves.mapNotNull { sw ->
            val nextR = sw.radius + (sw.maxRadius - sw.radius) * (dt * 9f).coerceIn(0f, 1f) + dt * 110f
            val alpha = (1f - nextR / sw.maxRadius).coerceIn(0f, 1f)
            if (nextR >= sw.maxRadius || alpha <= 0.04f) null else sw.copy(radius = nextR, alpha = alpha)
        }
        val updatedParticles = newParticles.mapNotNull { p ->
            val rem = p.ttl - dt
            if (rem <= 0f) null else p.copy(pos = p.pos + p.vel * dt, vel = p.vel * 0.92f, ttl = rem)
        }
        val updatedTexts = newTexts.mapNotNull { t ->
            val rem = t.ttl - dt
            if (rem <= 0f) null else t.copy(pos = t.pos + Vec2(0f, -34f * dt), ttl = rem)
        }
        val updatedBeams = newBeams.mapNotNull { b ->
            val rem = b.ttl - dt
            if (rem <= 0f) null else b.copy(ttl = rem)
        }

        // 8. Check Wave Progression / Victory / Defeat
        val remainingCleanNodes = debris.count {
            it.type == DebrisType.DUST || it.type == DebrisType.SPILL || it.type == DebrisType.GOLD_CORE
        }

        var waveNumber = state.waveNumber
        var initialCount = state.initialDebrisCount
        var nextPhase = state.phase

        if (vac.hull <= 0f) {
            nextPhase = GamePhase.DEFEAT
        } else if (remainingCleanNodes == 0) {
            if (state.sector.isEndless) {
                waveNumber++
                val waveAdditions = spawnWaveDebrisAndHazards(state.obstacles, state.dockPos, waveNumber)
                debris.addAll(waveAdditions.first)
                hazards.addAll(waveAdditions.second)
                initialCount = debris.count {
                    it.type == DebrisType.DUST || it.type == DebrisType.SPILL || it.type == DebrisType.GOLD_CORE
                }.coerceAtLeast(1)
                score += 500 * waveNumber
                vac = vac.copy(hull = (vac.hull + 25f).coerceAtMost(vac.maxHull))
            } else {
                nextPhase = GamePhase.VICTORY
                score += (vac.hull.toInt() * 10) + (updatedRoomMap.mappedPercent * 5)
            }
        }

        return state.copy(
            phase = nextPhase,
            drone = drone,
            vacuum = vac,
            companion = comp,
            roomMap = updatedRoomMap,
            debris = debris,
            hazards = hazards,
            shockwaves = updatedShockwaves,
            particles = updatedParticles,
            floatingTexts = updatedTexts,
            beams = updatedBeams,
            initialDebrisCount = initialCount,
            score = score,
            combo = combo,
            comboTimer = comboTimer,
            waveNumber = waveNumber,
            aiAssists = aiAssists,
            hazardsNeutralized = hazardsNeutralized,
            screenShake = shake
        )
    }

    private fun updateRoomMap(
        map: RoomMap,
        obstacles: List<ObstacleRect>,
        dronePos: Vec2,
        vacPos: Vec2,
        compPos: Vec2
    ): RoomMap {
        val nextTiles = map.tiles.copyOf()
        val cellW = WORLD_WIDTH / map.cols
        val cellH = WORLD_HEIGHT / map.rows
        var changed = false

        fun scanAround(center: Vec2, scanRadius: Float, sweepRadius: Float) {
            val minC = floor((center.x - scanRadius) / cellW).toInt().coerceIn(0, map.cols - 1)
            val maxC = floor((center.x + scanRadius) / cellW).toInt().coerceIn(0, map.cols - 1)
            val minR = floor((center.y - scanRadius) / cellH).toInt().coerceIn(0, map.rows - 1)
            val maxR = floor((center.y + scanRadius) / cellH).toInt().coerceIn(0, map.rows - 1)

            for (r in minR..maxR) {
                val cy = (r + 0.5f) * cellH
                for (c in minC..maxC) {
                    val cx = (c + 0.5f) * cellW
                    val d = hypot(cx - center.x, cy - center.y)
                    if (d > scanRadius) continue
                    val idx = r * map.cols + c
                    val isObs = obstacles.any { o ->
                        cx >= o.left && cx <= o.right && cy >= o.top && cy <= o.bottom
                    }
                    val targetVal = when {
                        isObs -> 2
                        d <= sweepRadius -> 3
                        nextTiles[idx] == 3 -> 3
                        else -> 1
                    }
                    if (nextTiles[idx] != targetVal) {
                        nextTiles[idx] = targetVal
                        changed = true
                    }
                }
            }
        }

        scanAround(dronePos, scanRadius = 215f, sweepRadius = -1f)
        scanAround(vacPos, scanRadius = 175f, sweepRadius = 56f)
        scanAround(compPos, scanRadius = 195f, sweepRadius = 40f)

        return if (changed) map.copy(tiles = nextTiles) else map
    }

    private fun shortestAngleDiff(from: Float, to: Float): Float {
        var diff = (to - from) % (2f * PI.toFloat())
        if (diff > PI) diff -= 2f * PI.toFloat()
        if (diff < -PI) diff += 2f * PI.toFloat()
        return diff
    }

    private fun spawnWaveDebrisAndHazards(
        obstacles: List<ObstacleRect>,
        dockPos: Vec2,
        wave: Int
    ): Pair<List<DebrisNode>, List<HazardBot>> {
        val newDebris = mutableListOf<DebrisNode>()
        val newHazards = mutableListOf<HazardBot>()

        repeat(6 + wave) {
            val center = SectorGenerator.findFreePoint(obstacles, rng, 95f, dockPos, 210f)
            repeat(4) {
                val p = Vec2(
                    (center.x + (rng.nextFloat() - 0.5f) * 100f).coerceIn(55f, WORLD_WIDTH - 55f),
                    (center.y + (rng.nextFloat() - 0.5f) * 100f).coerceIn(75f, WORLD_HEIGHT - 75f)
                )
                if (!SectorGenerator.isInsideAnyObstacle(p, obstacles, 20f)) {
                    val t = if (rng.nextFloat() < 0.25f) DebrisType.SPILL else DebrisType.DUST
                    newDebris.add(
                        DebrisNode(
                            id = nextEntityId++,
                            pos = p,
                            type = t,
                            radius = if (t == DebrisType.SPILL) 21f else 13f,
                            value = if (t == DebrisType.SPILL) 35 else 20
                        )
                    )
                }
            }
        }

        val energyPos = SectorGenerator.findFreePoint(obstacles, rng, 95f, dockPos, 180f)
        newDebris.add(DebrisNode(nextEntityId++, energyPos, type = DebrisType.ENERGY_ORB, radius = 16f, value = 45))

        repeat(min(3, 1 + wave / 2)) {
            val hp = SectorGenerator.findFreePoint(obstacles, rng, 90f, dockPos, 350f)
            val spreader = rng.nextFloat() < 0.35f
            newHazards.add(
                HazardBot(
                    id = nextEntityId++,
                    pos = hp,
                    homePos = hp,
                    type = if (spreader) HazardType.SPILL_SPREADER else HazardType.STATIC_MITE,
                    radius = if (spreader) 26f else 22f,
                    hp = if (spreader) 3 else 2
                )
            )
        }
        return newDebris to newHazards
    }

    private fun spawnBurst(list: MutableList<ParticleFx>, origin: Vec2, colorType: Int, count: Int) {
        if (list.size > 160) return
        repeat(count) {
            val angle = rng.nextFloat() * 2f * PI.toFloat()
            val speed = 60f + rng.nextFloat() * 190f
            list.add(
                ParticleFx(
                    pos = origin,
                    vel = Vec2(cos(angle) * speed, sin(angle) * speed),
                    colorType = colorType,
                    size = 3.5f + rng.nextFloat() * 4f,
                    ttl = 0.45f,
                    maxTtl = 0.45f
                )
            )
        }
    }

    private fun resolveCollisions(
        pos: Vec2,
        radius: Float,
        obstacles: List<ObstacleRect>,
        ignoreLowProfile: Boolean
    ): Vec2 {
        var x = pos.x.coerceIn(radius + 16f, WORLD_WIDTH - radius - 16f)
        var y = pos.y.coerceIn(radius + 20f, WORLD_HEIGHT - radius - 20f)

        for (obs in obstacles) {
            if (ignoreLowProfile && obs.lowProfile) continue
            val closestX = x.coerceIn(obs.left, obs.right)
            val closestY = y.coerceIn(obs.top, obs.bottom)
            val dx = x - closestX
            val dy = y - closestY
            val distSq = dx * dx + dy * dy
            if (distSq < radius * radius) {
                val dist = kotlin.math.sqrt(distSq)
                if (dist > 0.001f) {
                    val push = radius - dist
                    x += (dx / dist) * push
                    y += (dy / dist) * push
                } else {
                    x += radius
                }
            }
        }
        return Vec2(
            x.coerceIn(radius + 16f, WORLD_WIDTH - radius - 16f),
            y.coerceIn(radius + 20f, WORLD_HEIGHT - radius - 20f)
        )
    }

    private fun distancePointToSegment(p: Vec2, a: Vec2, b: Vec2): Float {
        val ab = b - a
        val lenSq = ab.x * ab.x + ab.y * ab.y
        if (lenSq < 1e-4f) return p.distanceTo(a)
        val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / lenSq).coerceIn(0f, 1f)
        val proj = a + ab * t
        return p.distanceTo(proj)
    }
}
