package com.example.game.engine

import com.example.game.model.CompanionStance
import com.example.game.model.CompanionState
import com.example.game.model.DebrisNode
import com.example.game.model.DebrisType
import com.example.game.model.DroneState
import com.example.game.model.GamePhase
import com.example.game.model.GameWorldState
import com.example.game.model.HazardBot
import com.example.game.model.HazardType
import com.example.game.model.ObstacleRect
import com.example.game.model.PilotUnit
import com.example.game.model.RoomMap
import com.example.game.model.SectorId
import com.example.game.model.VacuumState
import com.example.game.model.Vec2
import com.example.game.model.WORLD_HEIGHT
import com.example.game.model.WORLD_WIDTH
import com.example.game.model.WindZone
import kotlin.random.Random

object SectorGenerator {

    fun createSector(
        sector: SectorId,
        defaultStance: CompanionStance,
        seed: Int = sector.ordinal * 911 + 42
    ): GameWorldState {
        val rng = Random(seed)
        val obstacles = buildObstacles(sector)
        val windZones = buildWindZones(sector)
        val ambientWind = when (sector) {
            SectorId.ATRIUM_LAB -> Vec2(16f, -8f)
            SectorId.SERVER_CORRIDOR -> Vec2(0f, 34f)
            SectorId.BIO_REACTOR -> Vec2(-30f, 18f)
            SectorId.APEX_SURGE -> Vec2(28f, -24f)
        }
        val dockPos = Vec2(WORLD_WIDTH * 0.5f, WORLD_HEIGHT - 140f)

        val debris = mutableListOf<DebrisNode>()
        var nextId = 1

        val clusterCount = when (sector) {
            SectorId.ATRIUM_LAB -> 9
            SectorId.SERVER_CORRIDOR -> 11
            SectorId.BIO_REACTOR -> 12
            SectorId.APEX_SURGE -> 10
        }

        repeat(clusterCount) { cIdx ->
            val center = findFreePoint(obstacles, rng, margin = 95f, minFrom = dockPos, minFromDist = 210f)
            val nodesInCluster = rng.nextInt(4, 7)
            repeat(nodesInCluster) {
                val offset = Vec2(
                    (rng.nextFloat() - 0.5f) * 115f,
                    (rng.nextFloat() - 0.5f) * 115f
                )
                val p = Vec2(
                    (center.x + offset.x).coerceIn(55f, WORLD_WIDTH - 55f),
                    (center.y + offset.y).coerceIn(75f, WORLD_HEIGHT - 75f)
                )
                if (!isInsideAnyObstacle(p, obstacles, pad = 22f)) {
                    val isSpill = (sector == SectorId.BIO_REACTOR && rng.nextFloat() < 0.28f) ||
                        (cIdx % 3 == 1 && rng.nextFloat() < 0.2f)
                    val isGold = !isSpill && rng.nextFloat() < 0.1f
                    val type = when {
                        isGold -> DebrisType.GOLD_CORE
                        isSpill -> DebrisType.SPILL
                        else -> DebrisType.DUST
                    }
                    debris.add(
                        DebrisNode(
                            id = nextId++,
                            pos = p,
                            type = type,
                            radius = when (type) {
                                DebrisType.SPILL -> 22f
                                DebrisType.GOLD_CORE -> 17f
                                else -> 13f
                            },
                            value = when (type) {
                                DebrisType.GOLD_CORE -> 75
                                DebrisType.SPILL -> 35
                                else -> 20
                            }
                        )
                    )
                }
            }
        }

        repeat(4) {
            val p = findFreePoint(obstacles, rng, margin = 100f, minFrom = dockPos, minFromDist = 180f)
            debris.add(
                DebrisNode(
                    id = nextId++,
                    pos = p,
                    type = DebrisType.ENERGY_ORB,
                    radius = 16f,
                    value = 40
                )
            )
        }

        val hazards = buildHazards(sector, obstacles, dockPos, rng, startId = 1000)
        val cleanCount = debris.count {
            it.type == DebrisType.DUST || it.type == DebrisType.SPILL || it.type == DebrisType.GOLD_CORE
        }

        return GameWorldState(
            sector = sector,
            phase = GamePhase.PLAYING,
            pilotUnit = PilotUnit.DRONE,
            dockPos = dockPos,
            drone = DroneState(pos = dockPos + Vec2(0f, -110f)),
            vacuum = VacuumState(pos = dockPos + Vec2(0f, -18f)),
            companion = CompanionState(
                pos = dockPos + Vec2(-95f, -70f),
                stance = defaultStance
            ),
            obstacles = obstacles,
            windZones = windZones,
            ambientWind = ambientWind,
            roomMap = RoomMap(),
            debris = debris,
            hazards = hazards,
            initialDebrisCount = cleanCount.coerceAtLeast(1)
        )
    }

    private fun buildWindZones(sector: SectorId): List<WindZone> = when (sector) {
        SectorId.ATRIUM_LAB -> listOf(
            WindZone(120f, 480f, 880f, 610f, Vec2(125f, 0f), "VENT STREAM E")
        )
        SectorId.SERVER_CORRIDOR -> listOf(
            WindZone(380f, 180f, 620f, 1200f, Vec2(0f, 155f), "CRYO DOWNDRAFT"),
            WindZone(80f, 360f, 310f, 660f, Vec2(0f, -110f), "EXHAUST UP")
        )
        SectorId.BIO_REACTOR -> listOf(
            WindZone(110f, 300f, 890f, 460f, Vec2(-150f, 35f), "TURBINE GUST W"),
            WindZone(110f, 920f, 890f, 1080f, Vec2(150f, -35f), "TURBINE GUST E")
        )
        SectorId.APEX_SURGE -> listOf(
            WindZone(120f, 520f, 880f, 680f, Vec2(175f, 45f), "JET STREAM"),
            WindZone(120f, 760f, 880f, 920f, Vec2(-175f, -45f), "COUNTER DRAFT")
        )
    }

    private fun buildObstacles(sector: SectorId): List<ObstacleRect> = when (sector) {
        SectorId.ATRIUM_LAB -> listOf(
            ObstacleRect(180f, 320f, 410f, 430f, lowProfile = true, label = "CABLE MAT"),
            ObstacleRect(590f, 320f, 820f, 430f, lowProfile = true, label = "WORKBENCH"),
            ObstacleRect(380f, 650f, 620f, 790f, lowProfile = false, label = "CORE PILLAR"),
            ObstacleRect(140f, 940f, 340f, 1060f, lowProfile = true, label = "DRONE PAD"),
            ObstacleRect(660f, 940f, 860f, 1060f, lowProfile = false, label = "STORAGE BAY")
        )

        SectorId.SERVER_CORRIDOR -> listOf(
            ObstacleRect(150f, 250f, 430f, 340f, lowProfile = false, label = "RACK A1"),
            ObstacleRect(570f, 250f, 850f, 340f, lowProfile = false, label = "RACK A2"),
            ObstacleRect(320f, 480f, 680f, 570f, lowProfile = true, label = "COOLING DUCT"),
            ObstacleRect(140f, 700f, 390f, 810f, lowProfile = false, label = "RACK B1"),
            ObstacleRect(610f, 700f, 860f, 810f, lowProfile = false, label = "RACK B2"),
            ObstacleRect(340f, 950f, 660f, 1040f, lowProfile = true, label = "FIBER TRENCH")
        )

        SectorId.BIO_REACTOR -> listOf(
            ObstacleRect(410f, 280f, 590f, 440f, lowProfile = false, label = "BIO VAT"),
            ObstacleRect(140f, 540f, 340f, 650f, lowProfile = true, label = "CONDUIT W"),
            ObstacleRect(660f, 540f, 860f, 650f, lowProfile = true, label = "CONDUIT E"),
            ObstacleRect(390f, 770f, 610f, 930f, lowProfile = false, label = "REACTOR CORE"),
            ObstacleRect(160f, 1020f, 360f, 1110f, lowProfile = true, label = "VALVE BAY"),
            ObstacleRect(640f, 1020f, 840f, 1110f, lowProfile = true, label = "FILTER BANK")
        )

        SectorId.APEX_SURGE -> listOf(
            ObstacleRect(200f, 320f, 370f, 480f, lowProfile = false, label = "PYLON NW"),
            ObstacleRect(630f, 320f, 800f, 480f, lowProfile = false, label = "PYLON NE"),
            ObstacleRect(390f, 620f, 610f, 730f, lowProfile = true, label = "ENERGY BRIDGE"),
            ObstacleRect(200f, 890f, 370f, 1040f, lowProfile = true, label = "RELAY SW"),
            ObstacleRect(630f, 890f, 800f, 1040f, lowProfile = false, label = "RELAY SE")
        )
    }

    private fun buildHazards(
        sector: SectorId,
        obstacles: List<ObstacleRect>,
        dockPos: Vec2,
        rng: Random,
        startId: Int
    ): List<HazardBot> {
        val list = mutableListOf<HazardBot>()
        var id = startId

        val miteCount = when (sector) {
            SectorId.ATRIUM_LAB -> 3
            SectorId.SERVER_CORRIDOR -> 4
            SectorId.BIO_REACTOR -> 4
            SectorId.APEX_SURGE -> 5
        }

        repeat(miteCount) {
            val p = findFreePoint(obstacles, rng, margin = 90f, minFrom = dockPos, minFromDist = 380f)
            val isSpreader = (sector == SectorId.BIO_REACTOR && it % 2 == 1) ||
                (sector == SectorId.APEX_SURGE && it == 0)
            list.add(
                HazardBot(
                    id = id++,
                    pos = p,
                    homePos = p,
                    type = if (isSpreader) HazardType.SPILL_SPREADER else HazardType.STATIC_MITE,
                    radius = if (isSpreader) 26f else 22f,
                    hp = if (isSpreader) 3 else 2
                )
            )
        }

        if (sector == SectorId.SERVER_CORRIDOR || sector == SectorId.BIO_REACTOR || sector == SectorId.APEX_SURGE) {
            val turretPos = Vec2(500f, 195f)
            list.add(
                HazardBot(
                    id = id++,
                    pos = turretPos,
                    homePos = turretPos,
                    type = HazardType.LASER_TURRET,
                    radius = 28f,
                    hp = 99,
                    actionTimer = 2.0f,
                    laserAngle = 1.57f
                )
            )
        }
        if (sector == SectorId.APEX_SURGE) {
            val turret2 = Vec2(130f, 680f)
            list.add(
                HazardBot(
                    id = id++,
                    pos = turret2,
                    homePos = turret2,
                    type = HazardType.LASER_TURRET,
                    radius = 28f,
                    hp = 99,
                    actionTimer = 3.5f,
                    laserAngle = 0f
                )
            )
        }

        return list
    }

    fun findFreePoint(
        obstacles: List<ObstacleRect>,
        rng: Random,
        margin: Float,
        minFrom: Vec2,
        minFromDist: Float
    ): Vec2 {
        repeat(45) {
            val x = margin + rng.nextFloat() * (WORLD_WIDTH - margin * 2f)
            val y = margin + rng.nextFloat() * (WORLD_HEIGHT - margin * 2f)
            val p = Vec2(x, y)
            if (p.distanceTo(minFrom) >= minFromDist && !isInsideAnyObstacle(p, obstacles, pad = 36f)) {
                return p
            }
        }
        return Vec2(WORLD_WIDTH * 0.5f, 260f)
    }

    fun isInsideAnyObstacle(p: Vec2, obstacles: List<ObstacleRect>, pad: Float): Boolean {
        return obstacles.any { obs ->
            p.x >= obs.left - pad && p.x <= obs.right + pad &&
                p.y >= obs.top - pad && p.y <= obs.bottom + pad
        }
    }
}
