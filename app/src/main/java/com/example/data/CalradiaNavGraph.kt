package com.example.data

import com.example.model.MapWaypoint
import kotlin.math.*

data class CalradiaBridge(
    val id: String,
    val name: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val halfWidth: Float = 26f
)

data class RoadNode(
    val id: String,
    val x: Float,
    val y: Float
)

data class RoadEdge(
    val a: String,
    val b: String,
    val isBridge: Boolean = false
)

object CalradiaNavGraph {

    // Main Northern/Central Calradia polygon (matches CalradiaMapRenderer coastline)
    private val mainContinentPoly = listOf(
        310f to 250f,
        265f to 420f,
        390f to 520f,
        395f to 880f,
        345f to 1090f,
        410f to 1290f,
        405f to 1470f,
        595f to 1525f,
        840f to 1485f,
        1085f to 1485f,
        1340f to 1405f,
        1555f to 1420f,
        1775f to 1365f,
        2075f to 1435f,
        2385f to 1385f,
        2660f to 1320f,
        2960f to 1365f,
        3225f to 1230f,
        3340f to 870f,
        3315f to 500f,
        3040f to 310f,
        2590f to 220f,
        2120f to 165f,
        1660f to 190f,
        1250f to 170f,
        910f to 168f,
        740f to 135f,
        640f to 215f,
        430f to 195f
    )

    // Southern Aserai continent polygon (matches CalradiaMapRenderer coastline)
    private val aseraiContinentPoly = listOf(
        755f to 1895f,
        860f to 1685f,
        1060f to 1645f,
        1350f to 1735f,
        1710f to 1720f,
        2140f to 1700f,
        2520f to 1615f,
        2820f to 1410f,
        2965f to 1365f,
        3160f to 1520f,
        3265f to 1810f,
        3185f to 2110f,
        2780f to 2255f,
        2120f to 2275f,
        1350f to 2250f,
        850f to 2125f
    )

    // Stone Bridges across Rivers and Perassic Sea Straits
    val bridges: List<CalradiaBridge> = listOf(
        CalradiaBridge("br_quyaz_strait", "Ortysia–Quyaz Causeway", 1075f, 1460f, 1020f, 1675f, 34f),
        CalradiaBridge("br_danustica_isthmus", "Danustica–Fulq Bridge", 2785f, 1315f, 2905f, 1425f, 36f),
        CalradiaBridge("br_pravend_river", "Ocs Ford Bridge", 785f, 775f, 855f, 805f, 24f),
        CalradiaBridge("br_omor_river", "Omor Crossing", 1435f, 340f, 1515f, 370f, 24f),
        CalradiaBridge("br_lycaron_river", "Lycaron Stone Span", 1915f, 1065f, 2005f, 1095f, 24f),
        CalradiaBridge("br_steppe_river", "Baltakhand Steppe Bridge", 2875f, 595f, 2955f, 625f, 24f),
        CalradiaBridge("br_odokh_river", "Odokh River Bridge", 2795f, 1135f, 2875f, 1165f, 24f),
        CalradiaBridge("br_sanala_oasis", "Sanala Oasis Bridge", 1740f, 1855f, 1825f, 1895f, 24f)
    )

    // Major Road Network Nodes (aligned to key Calradia towns, passes, and bridge ends)
    val roadNodes: List<RoadNode> = listOf(
        // Vlandia
        RoadNode("n_rovalt", 370f, 340f),
        RoadNode("n_ostican", 545f, 430f),
        RoadNode("n_pravend", 560f, 825f),
        RoadNode("n_ocshall", 845f, 795f),
        RoadNode("n_galend", 435f, 1085f),
        RoadNode("n_jaculan", 650f, 1170f),
        RoadNode("n_sargot", 805f, 1320f),
        RoadNode("n_charas", 495f, 1435f),
        // Sturgia
        RoadNode("n_revyl", 785f, 205f),
        RoadNode("n_varcheg", 1040f, 255f),
        RoadNode("n_omor", 1390f, 290f),
        RoadNode("n_balgard", 1745f, 255f),
        RoadNode("n_sibir", 2135f, 240f),
        RoadNode("n_tyal", 2445f, 305f),
        // Battania
        RoadNode("n_carbanseth", 1075f, 495f),
        RoadNode("n_seonon", 1225f, 575f),
        RoadNode("n_dunglanys", 1020f, 735f),
        RoadNode("n_marunath", 1205f, 790f),
        RoadNode("n_pencannoc", 1070f, 975f),
        // Empire
        RoadNode("n_epicrotea", 1535f, 540f),
        RoadNode("n_argoron", 1715f, 645f),
        RoadNode("n_diathma", 1885f, 505f),
        RoadNode("n_sanaea", 2015f, 620f),
        RoadNode("n_marathea", 2190f, 535f),
        RoadNode("n_amprela", 2395f, 565f),
        RoadNode("n_lageta", 1135f, 1140f),
        RoadNode("n_rhotae", 1335f, 975f),
        RoadNode("n_jalmarys", 1450f, 1135f),
        RoadNode("n_ortysia", 1075f, 1405f),
        RoadNode("n_amitatys", 1585f, 920f),
        RoadNode("n_zeonica", 1565f, 1320f),
        RoadNode("n_myzea", 2155f, 795f),
        RoadNode("n_syronea", 1895f, 880f),
        RoadNode("n_phycaon", 1845f, 1085f),
        RoadNode("n_poros", 1745f, 1285f),
        RoadNode("n_lycaron", 2045f, 1140f),
        RoadNode("n_onira", 2305f, 1030f),
        RoadNode("n_vostrum", 2085f, 1365f),
        RoadNode("n_danustica", 2385f, 1295f),
        // Khuzait
        RoadNode("n_baltakhand", 2860f, 385f),
        RoadNode("n_makeb", 2625f, 545f),
        RoadNode("n_chaikand", 3045f, 645f),
        RoadNode("n_akkalat", 2685f, 825f),
        RoadNode("n_ortongard", 3165f, 895f),
        RoadNode("n_odokh", 2785f, 1085f),
        // Bridges & Crossroads
        RoadNode("n_br_quyaz_n", 1075f, 1460f),
        RoadNode("n_br_quyaz_s", 1020f, 1675f),
        RoadNode("n_br_east_n", 2785f, 1315f),
        RoadNode("n_br_east_s", 2905f, 1425f),
        // Aserai
        RoadNode("n_quyazz", 1145f, 1815f),
        RoadNode("n_sanala", 1695f, 1825f),
        RoadNode("n_askar", 1885f, 2060f),
        RoadNode("n_hubyar", 2295f, 1945f),
        RoadNode("n_iyakis", 2445f, 1745f),
        RoadNode("n_razih", 2725f, 1665f),
        RoadNode("n_husnfulq", 2925f, 1445f)
    )

    private val nodeMap = roadNodes.associateBy { it.id }

    val roadEdges: List<RoadEdge> = listOf(
        // Vlandia highways
        RoadEdge("n_rovalt", "n_ostican"),
        RoadEdge("n_rovalt", "n_revyl"),
        RoadEdge("n_ostican", "n_pravend"),
        RoadEdge("n_ostican", "n_varcheg"),
        RoadEdge("n_ostican", "n_carbanseth"),
        RoadEdge("n_pravend", "n_ocshall"),
        RoadEdge("n_pravend", "n_galend"),
        RoadEdge("n_pravend", "n_jaculan"),
        RoadEdge("n_ocshall", "n_dunglanys"),
        RoadEdge("n_galend", "n_jaculan"),
        RoadEdge("n_galend", "n_charas"),
        RoadEdge("n_jaculan", "n_sargot"),
        RoadEdge("n_jaculan", "n_charas"),
        RoadEdge("n_sargot", "n_ortysia"),
        RoadEdge("n_sargot", "n_lageta"),
        RoadEdge("n_charas", "n_ortysia"),
        // Sturgia highways
        RoadEdge("n_revyl", "n_varcheg"),
        RoadEdge("n_varcheg", "n_omor"),
        RoadEdge("n_varcheg", "n_carbanseth"),
        RoadEdge("n_omor", "n_balgard"),
        RoadEdge("n_omor", "n_epicrotea"),
        RoadEdge("n_balgard", "n_sibir"),
        RoadEdge("n_balgard", "n_diathma"),
        RoadEdge("n_sibir", "n_tyal"),
        RoadEdge("n_sibir", "n_marathea"),
        RoadEdge("n_tyal", "n_baltakhand"),
        RoadEdge("n_tyal", "n_amprela"),
        // Battania passes (around Battanian Loch)
        RoadEdge("n_carbanseth", "n_seonon"),
        RoadEdge("n_carbanseth", "n_dunglanys"),
        RoadEdge("n_seonon", "n_marunath"),
        RoadEdge("n_seonon", "n_epicrotea"),
        RoadEdge("n_dunglanys", "n_pencannoc"),
        RoadEdge("n_marunath", "n_pencannoc"),
        RoadEdge("n_marunath", "n_rhotae"),
        RoadEdge("n_pencannoc", "n_lageta"),
        RoadEdge("n_pencannoc", "n_ocshall"),
        // Aurelian Empire heartland roads
        RoadEdge("n_epicrotea", "n_argoron"),
        RoadEdge("n_epicrotea", "n_rhotae"),
        RoadEdge("n_argoron", "n_diathma"),
        RoadEdge("n_argoron", "n_amitatys"),
        RoadEdge("n_argoron", "n_syronea"),
        RoadEdge("n_diathma", "n_sanaea"),
        RoadEdge("n_sanaea", "n_marathea"),
        RoadEdge("n_sanaea", "n_myzea"),
        RoadEdge("n_marathea", "n_amprela"),
        RoadEdge("n_amprela", "n_makeb"),
        RoadEdge("n_amprela", "n_myzea"),
        RoadEdge("n_lageta", "n_rhotae"),
        RoadEdge("n_lageta", "n_jalmarys"),
        RoadEdge("n_lageta", "n_ortysia"),
        RoadEdge("n_rhotae", "n_amitatys"),
        RoadEdge("n_rhotae", "n_jalmarys"),
        RoadEdge("n_jalmarys", "n_amitatys"),
        RoadEdge("n_jalmarys", "n_zeonica"),
        RoadEdge("n_ortysia", "n_zeonica"),
        RoadEdge("n_ortysia", "n_br_quyaz_n"),
        RoadEdge("n_amitatys", "n_syronea"),
        RoadEdge("n_amitatys", "n_phycaon"),
        RoadEdge("n_zeonica", "n_poros"),
        RoadEdge("n_zeonica", "n_phycaon"),
        RoadEdge("n_poros", "n_phycaon"),
        RoadEdge("n_poros", "n_vostrum"),
        RoadEdge("n_syronea", "n_myzea"),
        RoadEdge("n_syronea", "n_phycaon"),
        RoadEdge("n_syronea", "n_lycaron"),
        RoadEdge("n_phycaon", "n_lycaron"),
        RoadEdge("n_myzea", "n_onira"),
        RoadEdge("n_myzea", "n_akkalat"),
        RoadEdge("n_lycaron", "n_onira"),
        RoadEdge("n_lycaron", "n_vostrum"),
        RoadEdge("n_vostrum", "n_danustica"),
        RoadEdge("n_onira", "n_danustica"),
        RoadEdge("n_onira", "n_odokh"),
        RoadEdge("n_danustica", "n_odokh"),
        RoadEdge("n_danustica", "n_br_east_n"),
        // Khuzait steppe roads
        RoadEdge("n_baltakhand", "n_makeb"),
        RoadEdge("n_baltakhand", "n_chaikand"),
        RoadEdge("n_makeb", "n_akkalat"),
        RoadEdge("n_makeb", "n_chaikand"),
        RoadEdge("n_chaikand", "n_ortongard"),
        RoadEdge("n_chaikand", "n_akkalat"),
        RoadEdge("n_akkalat", "n_odokh"),
        RoadEdge("n_ortongard", "n_odokh"),
        RoadEdge("n_odokh", "n_br_east_n"),
        // Perassic Sea Bridges
        RoadEdge("n_br_quyaz_n", "n_br_quyaz_s", isBridge = true),
        RoadEdge("n_br_east_n", "n_br_east_s", isBridge = true),
        // Aserai desert & coastal roads
        RoadEdge("n_br_quyaz_s", "n_quyazz"),
        RoadEdge("n_quyazz", "n_sanala"),
        RoadEdge("n_quyazz", "n_askar"),
        RoadEdge("n_sanala", "n_askar"),
        RoadEdge("n_sanala", "n_iyakis"),
        RoadEdge("n_askar", "n_hubyar"),
        RoadEdge("n_hubyar", "n_iyakis"),
        RoadEdge("n_iyakis", "n_razih"),
        RoadEdge("n_razih", "n_husnfulq"),
        RoadEdge("n_husnfulq", "n_br_east_s")
    )

    private val adjacency: Map<String, List<Pair<String, Float>>> by lazy {
        val map = mutableMapOf<String, MutableList<Pair<String, Float>>>()
        roadNodes.forEach { map[it.id] = mutableListOf() }
        roadEdges.forEach { edge ->
            val a = nodeMap[edge.a] ?: return@forEach
            val b = nodeMap[edge.b] ?: return@forEach
            val dist = hypot(a.x - b.x, a.y - b.y) * (if (edge.isBridge) 1.05f else 1.0f)
            map[a.id]?.add(b.id to dist)
            map[b.id]?.add(a.id to dist)
        }
        map
    }

    private fun pointInPolygon(x: Float, y: Float, poly: List<Pair<Float, Float>>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].first
            val yi = poly[i].second
            val xj = poly[j].first
            val yj = poly[j].second
            val intersect = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).let { if (abs(it) < 1e-4f) 1e-4f else it }) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    private fun distToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val vx = x2 - x1
        val vy = y2 - y1
        val lenSq = vx * vx + vy * vy
        if (lenSq <= 1e-3f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * vx + (py - y1) * vy) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (x1 + t * vx), py - (y1 + t * vy))
    }

    fun isPointOnBridge(x: Float, y: Float): Boolean =
        bridges.any { b -> distToSegment(x, y, b.x1, b.y1, b.x2, b.y2) <= b.halfWidth }

    fun isPointNearRoad(x: Float, y: Float, maxDist: Float = 28f): Boolean =
        roadEdges.any { edge ->
            val a = nodeMap[edge.a] ?: return@any false
            val b = nodeMap[edge.b] ?: return@any false
            distToSegment(x, y, a.x, a.y, b.x, b.y) <= maxDist
        }

    private fun isInInlandLake(x: Float, y: Float): Boolean {
        // Battanian Loch oval center (1140, 685), rx ~58, ry ~46
        val dxLoch = (x - 1140f) / 56f
        val dyLoch = (y - 685f) / 44f
        if (dxLoch * dxLoch + dyLoch * dyLoch <= 1f) return true

        // Khuzait Steppe Salt Lake center (2997, 845), rx ~74, ry ~52
        val dxSalt = (x - 2997f) / 72f
        val dySalt = (y - 845f) / 50f
        return dxSalt * dxSalt + dySalt * dySalt <= 1f
    }

    fun isWalkableLand(x: Float, y: Float): Boolean {
        if (isPointOnBridge(x, y)) return true
        if (isInInlandLake(x, y)) return false
        return pointInPolygon(x, y, mainContinentPoly) || pointInPolygon(x, y, aseraiContinentPoly)
    }

    fun isSegmentWalkable(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val dist = hypot(x2 - x1, y2 - y1)
        val steps = (dist / 22f).toInt().coerceIn(2, 48)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val sx = x1 + (x2 - x1) * t
            val sy = y1 + (y2 - y1) * t
            if (!isWalkableLand(sx, sy)) return false
        }
        return true
    }

    fun clampToNearestLand(x: Float, y: Float): Pair<Float, Float> {
        val cx = x.coerceIn(60f, WorldCatalog.MAP_WIDTH - 60f)
        val cy = y.coerceIn(60f, WorldCatalog.MAP_HEIGHT - 60f)
        if (isWalkableLand(cx, cy)) return cx to cy

        for (r in 24..420 step 24) {
            for (deg in 0 until 360 step 20) {
                val rad = Math.toRadians(deg.toDouble())
                val tx = (cx + cos(rad) * r).toFloat().coerceIn(60f, WorldCatalog.MAP_WIDTH - 60f)
                val ty = (cy + sin(rad) * r).toFloat().coerceIn(60f, WorldCatalog.MAP_HEIGHT - 60f)
                if (isWalkableLand(tx, ty)) return tx to ty
            }
        }
        val nearestNode = roadNodes.minByOrNull { hypot(it.x - cx, it.y - cy) }
        return if (nearestNode != null) nearestNode.x to nearestNode.y else 1600f to 1000f
    }

    /**
     * Moves a character/party safely on land or bridge, sliding cleanly along coastlines
     * rather than stepping into open sea.
     */
    fun stepLandSafe(curX: Float, curY: Float, dx: Float, dy: Float): Pair<Float, Float> {
        val nx = (curX + dx).coerceIn(50f, WorldCatalog.MAP_WIDTH - 50f)
        val ny = (curY + dy).coerceIn(50f, WorldCatalog.MAP_HEIGHT - 50f)
        if (isWalkableLand(nx, ny)) return nx to ny
        if (isWalkableLand(nx, curY)) return nx to curY
        if (isWalkableLand(curX, ny)) return curX to ny
        return if (isWalkableLand(curX, curY)) curX to curY else clampToNearestLand(curX, curY)
    }

    /**
     * Computes a land-and-bridge waypoint route using the Calradia road network (Dijkstra)
     * whenever the direct line would cross open water or is a long overland march.
     */
    fun findLandRoute(fromX: Float, fromY: Float, rawToX: Float, rawToY: Float): List<MapWaypoint> {
        val (toX, toY) = clampToNearestLand(rawToX, rawToY)
        val directDist = hypot(toX - fromX, toY - fromY)
        if (directDist <= 240f && isSegmentWalkable(fromX, fromY, toX, toY)) {
            return listOf(MapWaypoint(toX, toY))
        }

        val startNode = roadNodes
            .filter { isSegmentWalkable(fromX, fromY, it.x, it.y) }
            .minByOrNull { hypot(it.x - fromX, it.y - fromY) }
            ?: roadNodes.minByOrNull { hypot(it.x - fromX, it.y - fromY) }
            ?: return listOf(MapWaypoint(toX, toY))

        val endNode = roadNodes
            .filter { isSegmentWalkable(toX, toY, it.x, it.y) }
            .minByOrNull { hypot(it.x - toX, it.y - toY) }
            ?: roadNodes.minByOrNull { hypot(it.x - toX, it.y - toY) }
            ?: return listOf(MapWaypoint(toX, toY))

        if (startNode.id == endNode.id && isSegmentWalkable(fromX, fromY, toX, toY)) {
            return listOf(MapWaypoint(toX, toY))
        }

        val dists = mutableMapOf<String, Float>().withDefault { Float.MAX_VALUE }
        val prev = mutableMapOf<String, String?>()
        val visited = mutableSetOf<String>()
        val unvisited = roadNodes.map { it.id }.toMutableSet()
        dists[startNode.id] = 0f

        while (unvisited.isNotEmpty()) {
            val u = unvisited.minByOrNull { dists.getValue(it) } ?: break
            unvisited.remove(u)
            if (u == endNode.id || dists.getValue(u) == Float.MAX_VALUE) break
            visited.add(u)
            val baseD = dists.getValue(u)
            adjacency[u]?.forEach { (v, w) ->
                if (v !in visited) {
                    val cand = baseD + w
                    if (cand < dists.getValue(v)) {
                        dists[v] = cand
                        prev[v] = u
                    }
                }
            }
        }

        val pathIds = mutableListOf<String>()
        var curr: String? = endNode.id
        while (curr != null) {
            pathIds.add(curr)
            curr = prev[curr]
        }
        pathIds.reverse()

        val result = mutableListOf<MapWaypoint>()
        pathIds.forEach { id ->
            val n = nodeMap[id] ?: return@forEach
            if (hypot(n.x - fromX, n.y - fromY) > 22f) {
                result.add(MapWaypoint(n.x, n.y))
            }
        }
        if (result.isEmpty() || hypot(result.last().x - toX, result.last().y - toY) > 12f) {
            result.add(MapWaypoint(toX, toY))
        }
        return result
    }
}
