package com.example.game.ai

import com.example.game.model.HazardBot
import com.example.game.model.HazardType
import com.example.game.model.ObstacleRect
import com.example.game.model.Vec2
import com.example.game.model.WORLD_HEIGHT
import com.example.game.model.WORLD_WIDTH
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Grid-based A* pathfinder with dynamic threat cost-field weighting.
 * Ground units respect both lowProfile and tall obstacles; air units fly over lowProfile obstacles.
 */
class GridPathfinder(
    private val cols: Int = 20,
    private val rows: Int = 30
) {
    private val cellW = WORLD_WIDTH / cols
    private val cellH = WORLD_HEIGHT / rows

    private data class Node(
        val idx: Int,
        val fCost: Float
    ) : Comparable<Node> {
        override fun compareTo(other: Node): Int = fCost.compareTo(other.fCost)
    }

    fun findPath(
        start: Vec2,
        goal: Vec2,
        obstacles: List<ObstacleRect>,
        hazards: List<HazardBot>,
        ignoreLowProfile: Boolean,
        unitRadius: Float
    ): List<Vec2> {
        val blocked = BooleanArray(cols * rows)
        val penalty = FloatArray(cols * rows)

        val pad = unitRadius * 0.72f
        for (r in 0 until rows) {
            val cy = (r + 0.5f) * cellH
            for (c in 0 until cols) {
                val cx = (c + 0.5f) * cellW
                val idx = r * cols + c
                for (obs in obstacles) {
                    if (ignoreLowProfile && obs.lowProfile) continue
                    if (cx >= obs.left - pad && cx <= obs.right + pad &&
                        cy >= obs.top - pad && cy <= obs.bottom + pad
                    ) {
                        blocked[idx] = true
                        break
                    }
                }
                if (!blocked[idx]) {
                    // Add dynamic hazard danger cost so AI steers smoothly around active threats
                    var danger = 0f
                    for (h in hazards) {
                        if (h.stunTimer > 0f) continue
                        val d = Vec2(cx, cy).distanceTo(h.pos)
                        val dangerRadius = if (h.type == HazardType.LASER_TURRET) 140f else 115f
                        if (d < dangerRadius) {
                            danger += (1f - d / dangerRadius) * 4.5f
                        }
                    }
                    penalty[idx] = danger
                }
            }
        }

        val startCell = findNearestWalkable(toCol(start.x), toRow(start.y), blocked) ?: return listOf(goal)
        val goalCell = findNearestWalkable(toCol(goal.x), toRow(goal.y), blocked) ?: return listOf(goal)

        val startIdx = startCell.second * cols + startCell.first
        val goalIdx = goalCell.second * cols + goalCell.first
        if (startIdx == goalIdx) return listOf(goal)

        val gScore = FloatArray(cols * rows) { Float.POSITIVE_INFINITY }
        val cameFrom = IntArray(cols * rows) { -1 }
        val closed = BooleanArray(cols * rows)
        val open = PriorityQueue<Node>()

        gScore[startIdx] = 0f
        open.add(Node(startIdx, heuristic(startCell.first, startCell.second, goalCell.first, goalCell.second)))

        val dirs = arrayOf(
            intArrayOf(1, 0, 10),
            intArrayOf(-1, 0, 10),
            intArrayOf(0, 1, 10),
            intArrayOf(0, -1, 10),
            intArrayOf(1, 1, 14),
            intArrayOf(-1, 1, 14),
            intArrayOf(1, -1, 14),
            intArrayOf(-1, -1, 14)
        )

        var iterations = 0
        val maxIterations = cols * rows * 2

        while (open.isNotEmpty() && iterations < maxIterations) {
            iterations++
            val current = open.poll() ?: break
            val curIdx = current.idx
            if (curIdx == goalIdx) {
                return reconstructAndSmooth(cameFrom, goalIdx, startIdx, goal)
            }
            if (closed[curIdx]) continue
            closed[curIdx] = true

            val curC = curIdx % cols
            val curR = curIdx / cols

            for (d in dirs) {
                val nc = curC + d[0]
                val nr = curR + d[1]
                if (nc !in 0 until cols || nr !in 0 until rows) continue
                val nIdx = nr * cols + nc
                if (blocked[nIdx] || closed[nIdx]) continue

                // Prevent diagonal corner cutting through blocked orthogonal neighbors
                if (d[0] != 0 && d[1] != 0) {
                    if (blocked[curR * cols + nc] || blocked[nr * cols + curC]) continue
                }

                val stepCost = (d[2] / 10f) + penalty[nIdx]
                val tentativeG = gScore[curIdx] + stepCost
                if (tentativeG < gScore[nIdx]) {
                    cameFrom[nIdx] = curIdx
                    gScore[nIdx] = tentativeG
                    val f = tentativeG + heuristic(nc, nr, goalCell.first, goalCell.second)
                    open.add(Node(nIdx, f))
                }
            }
        }

        return listOf(goal)
    }

    private fun reconstructAndSmooth(
        cameFrom: IntArray,
        goalIdx: Int,
        startIdx: Int,
        exactGoal: Vec2
    ): List<Vec2> {
        val raw = mutableListOf<Vec2>()
        var cur = goalIdx
        while (cur != -1 && cur != startIdx) {
            val c = cur % cols
            val r = cur / cols
            raw.add(Vec2((c + 0.5f) * cellW, (r + 0.5f) * cellH))
            cur = cameFrom[cur]
        }
        raw.reverse()
        if (raw.isEmpty()) return listOf(exactGoal)
        raw[raw.lastIndex] = exactGoal
        return raw
    }

    private fun findNearestWalkable(col: Int, row: Int, blocked: BooleanArray): Pair<Int, Int>? {
        val c0 = col.coerceIn(0, cols - 1)
        val r0 = row.coerceIn(0, rows - 1)
        if (!blocked[r0 * cols + c0]) return c0 to r0

        for (radius in 1..4) {
            for (dr in -radius..radius) {
                for (dc in -radius..radius) {
                    val nc = c0 + dc
                    val nr = r0 + dr
                    if (nc in 0 until cols && nr in 0 until rows && !blocked[nr * cols + nc]) {
                        return nc to nr
                    }
                }
            }
        }
        return null
    }

    private fun heuristic(c1: Int, r1: Int, c2: Int, r2: Int): Float {
        val dx = abs(c1 - c2)
        val dy = abs(r1 - r2)
        return max(dx, dy) + 0.414f * min(dx, dy)
    }

    private fun toCol(x: Float): Int = floor(x / cellW).toInt().coerceIn(0, cols - 1)
    private fun toRow(y: Float): Int = floor(y / cellH).toInt().coerceIn(0, rows - 1)

    fun isSegmentClear(
        a: Vec2,
        b: Vec2,
        obstacles: List<ObstacleRect>,
        ignoreLowProfile: Boolean,
        pad: Float
    ): Boolean {
        val dist = a.distanceTo(b)
        val steps = max(2, ceil(dist / 20f).toInt())
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            val px = a.x + (b.x - a.x) * t
            val py = a.y + (b.y - a.y) * t
            for (obs in obstacles) {
                if (ignoreLowProfile && obs.lowProfile) continue
                if (px >= obs.left - pad && px <= obs.right + pad &&
                    py >= obs.top - pad && py <= obs.bottom + pad
                ) {
                    return false
                }
            }
        }
        return true
    }
}
