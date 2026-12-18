package com.example.game.model

import kotlin.math.hypot

const val WORLD_WIDTH = 1000f
const val WORLD_HEIGHT = 1500f

data class Vec2(val x: Float = 0f, val y: Float = 0f) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Float) = Vec2(x * scalar, y * scalar)
    operator fun unaryMinus() = Vec2(-x, -y)

    fun length(): Float = hypot(x, y)

    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-4f) Vec2(x / len, y / len) else Zero
    }

    fun distanceTo(other: Vec2): Float = hypot(x - other.x, y - other.y)

    companion object {
        val Zero = Vec2(0f, 0f)
    }
}

enum class PilotUnit {
    DRONE,
    VACUUM
}

enum class CompanionStance(val label: String, val shortTag: String, val description: String) {
    ADAPTIVE(
        label = "Adaptive Brain",
        shortTag = "AUTO",
        description = "Balances territory sweeping, hazard interception, and emergency shielding dynamically."
    ),
    SWEEPER(
        label = "Partition Sweep",
        shortTag = "SWEEP",
        description = "Claims opposite high-density dust sectors via A* pathfinding so units never overlap."
    ),
    HUNTER(
        label = "Threat Hunter",
        shortTag = "HUNT",
        description = "Predictively intercepts Static Mites and Spill Spreaders with stun arcs."
    ),
    GUARDIAN(
        label = "Aegis Tether",
        shortTag = "GUARD",
        description = "Orbits Sweep-Vac with a deflection barrier and energy recharge tether."
    )
}

enum class SectorId(
    val title: String,
    val code: String,
    val difficultyLabel: String,
    val description: String,
    val isEndless: Boolean = false
) {
    ATRIUM_LAB(
        title = "Atrium Robotics Lab",
        code = "SEC-01",
        difficultyLabel = "STANDARD",
        description = "Open modular floor with low cable conduits and agile Static Mites."
    ),
    SERVER_CORRIDOR(
        title = "Cryo Server Bay",
        code = "SEC-02",
        difficultyLabel = "TACTICAL",
        description = "Tight cooling corridors for Sweep-Vac A* routing while Drone flies overhead."
    ),
    BIO_REACTOR(
        title = "Bio-Pulse Reactor",
        code = "SEC-03",
        difficultyLabel = "HAZARD",
        description = "Active Spill Spreaders and sweeping laser turrets test squad synergy."
    ),
    APEX_SURGE(
        title = "Apex Endless Surge",
        code = "SEC-∞",
        difficultyLabel = "ENDLESS",
        description = "Continuous escalating waves of grime clusters, laser sweeps, and glitch swarms.",
        isEndless = true
    )
}

data class ObstacleRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val lowProfile: Boolean,
    val label: String
) {
    val center: Vec2 get() = Vec2((left + right) * 0.5f, (top + bottom) * 0.5f)
}

enum class DebrisType {
    DUST,
    SPILL,
    ENERGY_ORB,
    GOLD_CORE
}

data class DebrisNode(
    val id: Int,
    val pos: Vec2,
    val vel: Vec2 = Vec2.Zero,
    val type: DebrisType,
    val radius: Float,
    val value: Int,
    val pulledByDrone: Boolean = false
)

enum class HazardType {
    STATIC_MITE,
    SPILL_SPREADER,
    LASER_TURRET
}

data class HazardBot(
    val id: Int,
    val pos: Vec2,
    val vel: Vec2 = Vec2.Zero,
    val homePos: Vec2,
    val type: HazardType,
    val radius: Float = 24f,
    val hp: Int = 2,
    val stunTimer: Float = 0f,
    val actionTimer: Float = 0f,
    val laserAngle: Float = 0f,
    val laserActive: Boolean = false,
    val telegraphing: Boolean = false
)

data class WindZone(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val windVelocity: Vec2,
    val label: String
)

data class DroneState(
    val pos: Vec2,
    val vel: Vec2 = Vec2.Zero,
    val thrustDir: Vec2 = Vec2.Zero,
    val headingRad: Float = -1.57f,
    val bankAngle: Float = 0f,
    val pitchFactor: Float = 0f,
    val radius: Float = 24f,
    val energy: Float = 100f,
    val maxEnergy: Float = 100f,
    val pulseCooldown: Float = 0f,
    val dashCooldown: Float = 0f,
    val dashTimer: Float = 0f,
    val tractorActiveTimer: Float = 0f,
    val rotorPhase: Float = 0f,
    val airspeed: Float = 0f,
    val inCrosswind: Boolean = false,
    val aiIntentLabel: String = "AIR SUPPORT",
    val aiTarget: Vec2? = null
)

data class VacuumState(
    val pos: Vec2,
    val vel: Vec2 = Vec2.Zero,
    val headingRad: Float = -1.57f,
    val radius: Float = 28f,
    val hull: Float = 100f,
    val maxHull: Float = 100f,
    val charge: Float = 100f,
    val maxCharge: Float = 100f,
    val vortexCooldown: Float = 0f,
    val vortexTimer: Float = 0f,
    val dashCooldown: Float = 0f,
    val dashTimer: Float = 0f,
    val invulnTimer: Float = 0f,
    val isDocked: Boolean = false,
    val aiIntentLabel: String = "A* SWEEP",
    val aiTarget: Vec2? = null,
    val aiPath: List<Vec2> = emptyList()
)

data class CompanionState(
    val pos: Vec2,
    val vel: Vec2 = Vec2.Zero,
    val radius: Float = 19f,
    val stance: CompanionStance = CompanionStance.ADAPTIVE,
    val activeSubRole: String = "PARTITION SWEEP",
    val targetPos: Vec2? = null,
    val path: List<Vec2> = emptyList(),
    val shieldCooldown: Float = 0f,
    val shieldActiveTimer: Float = 0f,
    val arcCooldown: Float = 0f,
    val tetherTargetPos: Vec2? = null,
    val orbitPhase: Float = 0f
)

data class WaypointPing(
    val pos: Vec2,
    val ttl: Float,
    val maxTtl: Float = 6.5f
)

data class ShockwaveFx(
    val pos: Vec2,
    val radius: Float,
    val maxRadius: Float,
    val colorType: Int, // 0 = cyan pulse, 1 = emerald vortex, 2 = violet arc, 3 = crimson hit
    val alpha: Float = 1f
)

data class ParticleFx(
    val pos: Vec2,
    val vel: Vec2,
    val colorType: Int,
    val size: Float,
    val ttl: Float,
    val maxTtl: Float
)

data class FloatingTextFx(
    val pos: Vec2,
    val text: String,
    val colorType: Int,
    val ttl: Float,
    val maxTtl: Float = 1.0f
)

data class BeamFx(
    val from: Vec2,
    val to: Vec2,
    val colorType: Int,
    val ttl: Float
)

enum class GamePhase {
    PLAYING,
    PAUSED,
    VICTORY,
    DEFEAT
}

data class PlayerInput(
    val moveVector: Vec2 = Vec2.Zero,
    val primaryActionPressed: Boolean = false,
    val dashPressed: Boolean = false,
    val swapUnitPressed: Boolean = false,
    val pingWorldPos: Vec2? = null,
    val callAssistPressed: Boolean = false,
    val autoHoverBrake: Boolean = true,
    val steeringCurveExponent: Float = 1.45f
)

/**
 * Real-time SLAM occupancy & coverage map (cols x rows).
 * Tile values: 0 = UNSCANNED, 1 = MAPPED_CLEAR, 2 = MAPPED_OBSTACLE, 3 = SWEPT_CLEAN
 */
data class RoomMap(
    val cols: Int = 20,
    val rows: Int = 30,
    val tiles: IntArray = IntArray(20 * 30) { 0 }
) {
    val mappedPercent: Int
        get() {
            if (tiles.isEmpty()) return 0
            val known = tiles.count { it != 0 }
            return ((known.toFloat() / tiles.size.toFloat()) * 100f).toInt().coerceIn(0, 100)
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RoomMap) return false
        return cols == other.cols && rows == other.rows && tiles.contentEquals(other.tiles)
    }

    override fun hashCode(): Int {
        var result = cols
        result = 31 * result + rows
        result = 31 * result + tiles.contentHashCode()
        return result
    }
}

data class GameWorldState(
    val sector: SectorId = SectorId.ATRIUM_LAB,
    val phase: GamePhase = GamePhase.PLAYING,
    val pilotUnit: PilotUnit = PilotUnit.DRONE,
    val dockPos: Vec2 = Vec2(500f, 1340f),
    val drone: DroneState = DroneState(pos = Vec2(500f, 1220f)),
    val vacuum: VacuumState = VacuumState(pos = Vec2(500f, 1320f)),
    val companion: CompanionState = CompanionState(pos = Vec2(410f, 1250f)),
    val obstacles: List<ObstacleRect> = emptyList(),
    val windZones: List<WindZone> = emptyList(),
    val ambientWind: Vec2 = Vec2.Zero,
    val roomMap: RoomMap = RoomMap(),
    val debris: List<DebrisNode> = emptyList(),
    val hazards: List<HazardBot> = emptyList(),
    val waypointPing: WaypointPing? = null,
    val shockwaves: List<ShockwaveFx> = emptyList(),
    val particles: List<ParticleFx> = emptyList(),
    val floatingTexts: List<FloatingTextFx> = emptyList(),
    val beams: List<BeamFx> = emptyList(),
    val initialDebrisCount: Int = 1,
    val score: Int = 0,
    val combo: Int = 1,
    val comboTimer: Float = 0f,
    val waveNumber: Int = 1,
    val elapsedSeconds: Float = 0f,
    val aiAssists: Int = 0,
    val hazardsNeutralized: Int = 0,
    val screenShake: Float = 0f
) {
    val cleanlinessPercent: Int
        get() {
            val remainingCleaningNodes = debris.count {
                it.type == DebrisType.DUST || it.type == DebrisType.SPILL || it.type == DebrisType.GOLD_CORE
            }
            if (initialDebrisCount <= 0) return 100
            val cleaned = (initialDebrisCount - remainingCleaningNodes).coerceAtLeast(0)
            return ((cleaned.toFloat() / initialDebrisCount.toFloat()) * 100f).toInt().coerceIn(0, 100)
        }
}
