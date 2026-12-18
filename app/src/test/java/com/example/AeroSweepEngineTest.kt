package com.example

import com.example.game.ai.GridPathfinder
import com.example.game.ai.SquadAiBrain
import com.example.game.engine.GameSimulation
import com.example.game.engine.SectorGenerator
import com.example.game.model.CompanionStance
import com.example.game.model.ObstacleRect
import com.example.game.model.PilotUnit
import com.example.game.model.PlayerInput
import com.example.game.model.SectorId
import com.example.game.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AeroSweepEngineTest {

    @Test
    fun droneFlightCarriesMomentumAndAppliesWindResistance() {
        val sim = GameSimulation(SquadAiBrain())
        var world = SectorGenerator.createSector(SectorId.ATRIUM_LAB, CompanionStance.ADAPTIVE)

        // Accelerate forward for 12 frames
        repeat(12) {
            world = sim.step(
                world,
                0.016f,
                PlayerInput(moveVector = Vec2(0f, -1f), autoHoverBrake = false)
            )
        }
        val speedAfterThrust = world.drone.vel.length()
        assertTrue("Drone should build speed under thrust", speedAfterThrust > 120f)
        assertTrue("Drone should pitch forward", world.drone.pitchFactor > 0.2f)

        // Release stick: drone should retain momentum initially, then decelerate from air drag
        world = sim.step(world, 0.016f, PlayerInput(moveVector = Vec2.Zero, autoHoverBrake = false))
        val speedImmediatelyAfterRelease = world.drone.vel.length()
        assertTrue("Drone should keep momentum after releasing stick", speedImmediatelyAfterRelease > 80f)

        repeat(40) {
            world = sim.step(world, 0.016f, PlayerInput(moveVector = Vec2.Zero, autoHoverBrake = false))
        }
        assertTrue(
            "Wind resistance should slow drone down over time",
            world.drone.vel.length() < speedImmediatelyAfterRelease
        )
    }

    @Test
    fun pathfinderRoutesVacuumAroundLowProfileObstaclesWhileDroneIgnoresThem() {
        val pathfinder = GridPathfinder()
        val obstacles = listOf(
            ObstacleRect(300f, 500f, 700f, 650f, lowProfile = true, label = "COOLING DUCT")
        )
        val start = Vec2(500f, 800f)
        val goal = Vec2(500f, 350f)

        val vacPath = pathfinder.findPath(
            start = start,
            goal = goal,
            obstacles = obstacles,
            hazards = emptyList(),
            ignoreLowProfile = false,
            unitRadius = 28f
        )
        assertTrue("Vacuum path should detour around low-profile obstacle", vacPath.size > 1)
        val goesAround = vacPath.any { it.x < 300f || it.x > 700f }
        assertTrue("Vacuum waypoints must route around obstacle sides", goesAround)

        val airClear = pathfinder.isSegmentClear(
            a = start,
            b = goal,
            obstacles = obstacles,
            ignoreLowProfile = true,
            pad = 16f
        )
        assertTrue("Aero-Drone flies directly over low-profile obstacles", airClear)
    }

    @Test
    fun slamRoomMappingExpandsAsUnitsOperateAndAssistResponds() {
        val sim = GameSimulation(SquadAiBrain())
        var world = SectorGenerator.createSector(SectorId.SERVER_CORRIDOR, CompanionStance.ADAPTIVE)
        val initialMapped = world.roomMap.mappedPercent

        repeat(25) {
            world = sim.step(
                world,
                0.02f,
                PlayerInput(
                    moveVector = Vec2(0.4f, -0.8f),
                    callAssistPressed = it == 5
                )
            )
        }
        assertTrue("SLAM room mapping should increase during flight", world.roomMap.mappedPercent > initialMapped)

        // Swap to Vacuum control and verify pilot switches cleanly
        world = sim.step(world, 0.016f, PlayerInput(swapUnitPressed = true))
        assertEquals(PilotUnit.VACUUM, world.pilotUnit)
    }
}
