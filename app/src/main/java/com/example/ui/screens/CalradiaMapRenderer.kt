package com.example.ui.screens

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.*

data class CalradiaViewBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun contains(x: Float, y: Float, pad: Float = 80f): Boolean =
        x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad

    fun intersectsSegment(x1: Float, y1: Float, x2: Float, y2: Float, pad: Float = 60f): Boolean =
        max(x1, x2) >= left - pad && min(x1, x2) <= right + pad &&
            max(y1, y2) >= top - pad && min(y1, y2) <= bottom + pad
}

class CalradiaStaticGeometry {
    val oceanBrush: Brush = Brush.verticalGradient(
        colors = listOf(Color(0xFF132736), Color(0xFF1A3A4F), Color(0xFF122534))
    )
    val mainContinent: Path = buildMainContinentPath()
    val aseraiContinent: Path = buildAseraiContinentPath()
    val snowZone: Path = Path().apply {
        moveTo(640f, 175f)
        lineTo(2560f, 210f)
        cubicTo(2600f, 360f, 2320f, 435f, 1950f, 420f)
        cubicTo(1550f, 445f, 1180f, 395f, 780f, 375f)
        close()
    }
    val loch: Path = Path().apply {
        moveTo(1075f, 650f)
        cubicTo(1140f, 615f, 1215f, 640f, 1205f, 705f)
        cubicTo(1185f, 755f, 1085f, 745f, 1075f, 650f)
        close()
    }
    val rivers: List<Path> = listOf(
        Path().apply { moveTo(1020f, 735f); cubicTo(900f, 765f, 760f, 805f, 405f, 835f) },
        Path().apply { moveTo(1610f, 610f); cubicTo(1520f, 490f, 1450f, 380f, 1385f, 220f) },
        Path().apply { moveTo(1920f, 720f); cubicTo(1960f, 940f, 1980f, 1150f, 1825f, 1385f) },
        Path().apply {
            moveTo(2760f, 340f)
            cubicTo(2860f, 540f, 2970f, 720f, 2995f, 845f)
            cubicTo(2950f, 1010f, 2820f, 1180f, 2720f, 1340f)
        },
        Path().apply { moveTo(1885f, 2060f); cubicTo(1820f, 1940f, 1740f, 1860f, 1695f, 1740f) }
    )
    val treeClusters: List<Pair<Float, Float>> = listOf(
        595f to 530f, 650f to 620f, 745f to 560f, 930f to 545f,
        995f to 630f, 1095f to 575f, 1280f to 670f, 1140f to 895f,
        1005f to 810f, 1330f to 495f, 1620f to 360f, 1900f to 325f,
        2280f to 370f, 770f to 1120f, 610f to 1010f
    )
    val mountainPaths: List<Triple<Path, Path, Path>> = listOf(
        860f to 415f, 1050f to 370f, 1240f to 375f, 1530f to 395f, 1980f to 380f, 2290f to 440f, 2570f to 360f,
        875f to 695f, 895f to 875f, 945f to 1045f,
        1390f to 690f, 1380f to 855f, 1295f to 1020f,
        2475f to 665f, 2495f to 825f, 2505f to 1035f, 2610f to 1225f,
        1330f to 1980f, 1670f to 2110f, 2060f to 1965f, 2490f to 1995f, 2820f to 1795f
    ).map { (mx, my) ->
        val peak = Path().apply {
            moveTo(mx, my - 30f); lineTo(mx + 34f, my + 20f); lineTo(mx - 34f, my + 20f); close()
        }
        val shade = Path().apply {
            moveTo(mx, my - 30f); lineTo(mx + 34f, my + 20f); lineTo(mx + 2f, my + 20f); close()
        }
        val cap = Path().apply {
            moveTo(mx, my - 30f); lineTo(mx + 13f, my - 11f); lineTo(mx - 12f, my - 11f); close()
        }
        Triple(peak, shade, cap)
    }

    val dashTerritory: PathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
    val dashFeeder: PathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
    val dashRoute: PathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))

    val imperialRoadSegments: List<Pair<Offset, Offset>> = run {
        val nodeById = CalradiaNavGraph.roadNodes.associateBy { it.id }
        CalradiaNavGraph.roadEdges.mapNotNull { edge ->
            if (edge.isBridge) return@mapNotNull null
            val a = nodeById[edge.a] ?: return@mapNotNull null
            val b = nodeById[edge.b] ?: return@mapNotNull null
            Offset(a.x, a.y) to Offset(b.x, b.y)
        }
    }

    data class BridgeGeometry(
        val p1: Offset,
        val p2: Offset,
        val rail1Start: Offset,
        val rail1End: Offset,
        val rail2Start: Offset,
        val rail2End: Offset,
        val piers: List<Offset>
    )

    val bridgeGeometries: List<BridgeGeometry> = CalradiaNavGraph.bridges.map { br ->
        val dx = br.x2 - br.x1
        val dy = br.y2 - br.y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val halfSpan = 14f
        val pierCount = (len / 45f).toInt().coerceAtLeast(2)
        val piers = ArrayList<Offset>((pierCount + 1) * 2)
        for (k in 0..pierCount) {
            val t = k.toFloat() / pierCount
            val px = br.x1 + dx * t
            val py = br.y1 + dy * t
            piers.add(Offset(px + nx * halfSpan, py + ny * halfSpan))
            piers.add(Offset(px - nx * halfSpan, py - ny * halfSpan))
        }
        BridgeGeometry(
            p1 = Offset(br.x1, br.y1),
            p2 = Offset(br.x2, br.y2),
            rail1Start = Offset(br.x1 + nx * halfSpan, br.y1 + ny * halfSpan),
            rail1End = Offset(br.x2 + nx * halfSpan, br.y2 + ny * halfSpan),
            rail2Start = Offset(br.x1 - nx * halfSpan, br.y1 - ny * halfSpan),
            rail2End = Offset(br.x2 - nx * halfSpan, br.y2 - ny * halfSpan),
            piers = piers
        )
    }

    val realmTitles: List<Triple<String, Float, Float>> = listOf(
        Triple("VLANDIA", 585f, 955f),
        Triple("STURGIA", 1540f, 210f),
        Triple("BATTANIA", 1135f, 675f),
        Triple("CALRADIAN EMPIRE", 1815f, 990f),
        Triple("KHUZAIT", 2890f, 620f),
        Triple("ASERAI", 1910f, 1945f),
        Triple("PERASSIC SEA", 1630f, 1575f)
    )

    // Reusable scratch path so sprite/pennant drawing allocates zero objects per frame
    val scratchPath: Path = Path()
}

class CalradiaLabelCache {
    private var lastZoomBucket: Int = -1
    private val realmCache = HashMap<String, TextLayoutResult>(8)
    private val settlementCache = HashMap<String, TextLayoutResult>(128)
    private val partyBadgeCache = HashMap<String, TextLayoutResult>(64)
    private val playerBadgeCache = HashMap<String, TextLayoutResult>(4)

    fun syncZoom(zoom: Float): Int {
        val bucket = (zoom * 6f).roundToInt().coerceIn(1, 40)
        if (bucket != lastZoomBucket) {
            lastZoomBucket = bucket
            settlementCache.clear()
            partyBadgeCache.clear()
            playerBadgeCache.clear()
        }
        return bucket
    }

    fun getRealmLayout(
        title: String,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        realmCache[title]?.let { return it }
        val measured = textMeasurer.measure(
            text = title,
            style = TextStyle(
                color = if (title == "PERASSIC SEA") Color(0xFF7BB3CC).copy(alpha = 0.62f) else PaleGold.copy(alpha = 0.36f),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 5.sp
            )
        )
        realmCache[title] = measured
        return measured
    }

    fun getSettlementLayout(
        s: Settlement,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        val key = if (s.isUnderSiege) "${s.id}_S" else s.id
        settlementCache[key]?.let { return it }
        val baseSp = when (s.type) {
            SettlementType.TOWN -> 13f
            SettlementType.CASTLE -> 11f
            SettlementType.VILLAGE -> 10f
        }
        val labelText = if (s.isUnderSiege) "${s.name} [SIEGE]" else s.name
        val measured = textMeasurer.measure(
            text = labelText,
            style = TextStyle(
                color = when (s.type) {
                    SettlementType.TOWN -> PaleGold
                    SettlementType.CASTLE -> WarmParchment
                    SettlementType.VILLAGE -> AgedScroll
                },
                fontSize = (baseSp * labelScale).coerceIn(5.5f, 17f).sp,
                fontWeight = if (s.type == SettlementType.TOWN) FontWeight.Bold else FontWeight.Medium
            )
        )
        settlementCache[key] = measured
        return measured
    }

    fun getPartyBadgeLayout(
        key: String,
        badgeText: String,
        color: Color,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        partyBadgeCache[key]?.let { return it }
        if (partyBadgeCache.size > 160) partyBadgeCache.clear()
        val measured = textMeasurer.measure(
            text = badgeText,
            style = TextStyle(
                color = color,
                fontSize = (10f * labelScale).coerceIn(5.2f, 13f).sp,
                fontWeight = FontWeight.Bold
            )
        )
        partyBadgeCache[key] = measured
        return measured
    }

    fun getPlayerBadgeLayout(
        heroName: String,
        partyTotal: Int,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        val key = "${heroName}_$partyTotal"
        playerBadgeCache[key]?.let { return it }
        playerBadgeCache.clear()
        val measured = textMeasurer.measure(
            text = "$heroName ($partyTotal)",
            style = TextStyle(
                color = PaleGold,
                fontSize = (12f * labelScale).coerceIn(6f, 15f).sp,
                fontWeight = FontWeight.Bold
            )
        )
        playerBadgeCache[key] = measured
        return measured
    }
}

private fun buildMainContinentPath(): Path = Path().apply {
    moveTo(310f, 250f)
    cubicTo(250f, 340f, 270f, 470f, 410f, 520f)
    cubicTo(450f, 620f, 390f, 770f, 410f, 920f)
    cubicTo(340f, 1020f, 330f, 1140f, 430f, 1270f)
    cubicTo(380f, 1410f, 430f, 1520f, 630f, 1510f)
    cubicTo(780f, 1490f, 890f, 1450f, 1040f, 1480f)
    cubicTo(1180f, 1510f, 1320f, 1380f, 1490f, 1395f)
    cubicTo(1640f, 1415f, 1730f, 1345f, 1890f, 1380f)
    cubicTo(2030f, 1425f, 2170f, 1450f, 2320f, 1375f)
    cubicTo(2520f, 1310f, 2660f, 1290f, 2860f, 1350f)
    cubicTo(3040f, 1375f, 3180f, 1320f, 3240f, 1180f)
    cubicTo(3340f, 980f, 3380f, 750f, 3310f, 540f)
    cubicTo(3270f, 380f, 3080f, 290f, 2840f, 265f)
    cubicTo(2560f, 220f, 2340f, 180f, 2110f, 170f)
    cubicTo(1880f, 155f, 1660f, 195f, 1460f, 215f)
    cubicTo(1280f, 185f, 1100f, 165f, 920f, 175f)
    cubicTo(810f, 120f, 680f, 145f, 650f, 230f)
    cubicTo(560f, 200f, 410f, 190f, 310f, 250f)
    close()
}

private fun buildAseraiContinentPath(): Path = Path().apply {
    moveTo(760f, 1890f)
    cubicTo(810f, 1710f, 960f, 1620f, 1140f, 1690f)
    cubicTo(1320f, 1765f, 1460f, 1720f, 1660f, 1735f)
    cubicTo(1890f, 1755f, 2090f, 1705f, 2290f, 1685f)
    cubicTo(2540f, 1625f, 2720f, 1545f, 2890f, 1370f)
    cubicTo(3060f, 1340f, 3220f, 1520f, 3260f, 1780f)
    cubicTo(3240f, 2080f, 2940f, 2260f, 2420f, 2265f)
    cubicTo(1860f, 2275f, 1260f, 2255f, 840f, 2120f)
    cubicTo(740f, 2060f, 730f, 1970f, 760f, 1890f)
    close()
}

fun DrawScope.drawCalradiaTerrain(
    geometry: CalradiaStaticGeometry,
    labelCache: CalradiaLabelCache,
    atlas: GameSpriteAtlas,
    settlements: List<Settlement>,
    factionColors: Map<String, Color>,
    showTerritoryOverlay: Boolean,
    textMeasurer: TextMeasurer,
    zoom: Float,
    viewBounds: CalradiaViewBounds
) {
    // 1. Deep Ocean Backdrop
    drawRect(
        brush = geometry.oceanBrush,
        topLeft = Offset.Zero,
        size = Size(WorldCatalog.MAP_WIDTH, WorldCatalog.MAP_HEIGHT)
    )

    val mainContinent = geometry.mainContinent
    val aseraiContinent = geometry.aseraiContinent

    // Coastal shallow shelf + continent base
    drawPath(mainContinent, color = Color(0xFF28586E).copy(alpha = 0.72f), style = Stroke(width = 36f))
    drawPath(mainContinent, color = Color(0xFF4F693E))

    drawPath(aseraiContinent, color = Color(0xFF28586E).copy(alpha = 0.72f), style = Stroke(width = 36f))
    drawPath(aseraiContinent, color = Color(0xFFC29C5F))

    // 2. Regional Biomes + Territory Overlay in a single mainContinent clip pass
    clipPath(mainContinent) {
        drawPath(geometry.snowZone, color = Color(0xFFD0DCE0).copy(alpha = 0.70f))
        drawOval(color = Color(0xFF456436).copy(alpha = 0.78f), topLeft = Offset(340f, 290f), size = Size(580f, 1180f))
        drawOval(color = Color(0xFF254124).copy(alpha = 0.85f), topLeft = Offset(870f, 405f), size = Size(555f, 650f))
        drawOval(color = Color(0xFF5D7242).copy(alpha = 0.72f), topLeft = Offset(1120f, 520f), size = Size(1380f, 890f))
        drawOval(color = Color(0xFF918149).copy(alpha = 0.84f), topLeft = Offset(2490f, 300f), size = Size(820f, 960f))

        if (showTerritoryOverlay) {
            for (s in settlements) {
                if (s.type == SettlementType.VILLAGE || s.y >= 1560f) continue
                val r = if (s.type == SettlementType.TOWN) 225f else 150f
                if (!viewBounds.contains(s.x, s.y, r)) continue
                val c = factionColors[s.factionId] ?: Color(0xFF888888)
                drawCircle(color = c.copy(alpha = 0.30f), radius = r, center = Offset(s.x, s.y))
                drawCircle(
                    color = c.copy(alpha = 0.65f),
                    radius = r,
                    center = Offset(s.x, s.y),
                    style = Stroke(width = 3f, pathEffect = geometry.dashTerritory)
                )
            }
        }
    }

    clipPath(aseraiContinent) {
        drawOval(color = Color(0xFFD4B072).copy(alpha = 0.78f), topLeft = Offset(1040f, 1840f), size = Size(1920f, 380f))
        if (showTerritoryOverlay) {
            for (s in settlements) {
                if (s.type == SettlementType.VILLAGE || s.y < 1340f) continue
                val r = if (s.type == SettlementType.TOWN) 235f else 160f
                if (!viewBounds.contains(s.x, s.y, r)) continue
                val c = factionColors[s.factionId] ?: Color(0xFF888888)
                drawCircle(color = c.copy(alpha = 0.30f), radius = r, center = Offset(s.x, s.y))
                drawCircle(
                    color = c.copy(alpha = 0.65f),
                    radius = r,
                    center = Offset(s.x, s.y),
                    style = Stroke(width = 3f, pathEffect = geometry.dashTerritory)
                )
            }
        }
    }

    // Crisp Coastline Rim
    drawPath(mainContinent, color = Color(0xFF8E7B56).copy(alpha = 0.78f), style = Stroke(width = 5f))
    drawPath(aseraiContinent, color = Color(0xFF9C7B48).copy(alpha = 0.80f), style = Stroke(width = 5f))

    // 4. Inland Lakes
    drawPath(geometry.loch, color = Color(0xFF224F64))
    drawPath(geometry.loch, color = Color(0xFF6B8A72).copy(alpha = 0.5f), style = Stroke(width = 4f))
    drawOval(color = Color(0xFF235266), topLeft = Offset(2920f, 790f), size = Size(155f, 110f))

    // 5. Major Calradian Rivers
    for (r in geometry.rivers) {
        drawPath(r, color = Color(0xFF25576E), style = Stroke(width = 13f, cap = StrokeCap.Round))
        drawPath(r, color = Color(0xFF4785A0).copy(alpha = 0.65f), style = Stroke(width = 4.5f, cap = StrokeCap.Round))
    }

    // 6. HD Painted Forest Clusters (viewport culled)
    val forestW = 86
    val forestH = (forestW * atlas.forestCluster.height.toFloat() / atlas.forestCluster.width).roundToInt()
    for ((tx, ty) in geometry.treeClusters) {
        if (!viewBounds.contains(tx, ty, 75f)) continue
        drawOval(
            color = ObsidianNight.copy(alpha = 0.34f),
            topLeft = Offset(tx - forestW * 0.42f, ty + forestH * 0.08f),
            size = Size(forestW * 0.84f, forestH * 0.32f)
        )
        drawImage(
            image = atlas.forestCluster,
            dstOffset = IntOffset((tx - forestW / 2f).roundToInt(), (ty - forestH * 0.58f).roundToInt()),
            dstSize = IntSize(forestW, forestH),
            filterQuality = FilterQuality.Medium
        )
    }

    // 7. Mountain Peaks
    for ((peak, shade, cap) in geometry.mountainPaths) {
        drawPath(peak, color = Color(0xFF6B6359))
        drawPath(shade, color = Color(0xFF47413A))
        drawPath(cap, color = Color(0xFFE5EAEB).copy(alpha = 0.85f))
    }

    // 8. Cartography Labels (only at strategic zoomed-out overview, cached!)
    if (zoom < 0.72f) {
        for ((title, rx, ry) in geometry.realmTitles) {
            val measured = labelCache.getRealmLayout(title, textMeasurer)
            drawText(measured, topLeft = Offset(rx - measured.size.width / 2f, ry))
        }
    }

    // 9. Ornate Border
    drawRect(
        color = BurnishedGold.copy(alpha = 0.45f),
        topLeft = Offset(14f, 14f),
        size = Size(WorldCatalog.MAP_WIDTH - 28f, WorldCatalog.MAP_HEIGHT - 28f),
        style = Stroke(width = 8f)
    )
}

fun DrawScope.drawCalradiaTradeRoads(
    geometry: CalradiaStaticGeometry,
    settlements: List<Settlement>,
    settlementById: Map<String, Settlement>,
    viewBounds: CalradiaViewBounds
) {
    // Bound village feeder dirt tracks
    for (s in settlements) {
        val parent = s.boundTownId?.let { settlementById[it] } ?: continue
        if (!viewBounds.intersectsSegment(parent.x, parent.y, s.x, s.y)) continue
        drawLine(
            color = Color(0xFF6B583B).copy(alpha = 0.55f),
            start = Offset(parent.x, parent.y),
            end = Offset(s.x, s.y),
            strokeWidth = 3f,
            pathEffect = geometry.dashFeeder
        )
    }

    // Major cobbled imperial roads from CalradiaNavGraph (cached + culled)
    for ((start, end) in geometry.imperialRoadSegments) {
        if (!viewBounds.intersectsSegment(start.x, start.y, end.x, end.y)) continue
        drawLine(
            color = Color(0xFF473723).copy(alpha = 0.72f),
            start = start,
            end = end,
            strokeWidth = 9f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFC2A87A).copy(alpha = 0.78f),
            start = start,
            end = end,
            strokeWidth = 4.6f,
            cap = StrokeCap.Round
        )
    }
}

fun DrawScope.drawCalradiaBridges(
    geometry: CalradiaStaticGeometry,
    viewBounds: CalradiaViewBounds
) {
    for (br in geometry.bridgeGeometries) {
        if (!viewBounds.intersectsSegment(br.p1.x, br.p1.y, br.p2.x, br.p2.y, 80f)) continue
        drawLine(
            color = ObsidianNight.copy(alpha = 0.55f),
            start = br.p1,
            end = br.p2,
            strokeWidth = 28f,
            cap = StrokeCap.Butt
        )
        drawLine(
            color = Color(0xFF9C7B52),
            start = br.p1,
            end = br.p2,
            strokeWidth = 18f,
            cap = StrokeCap.Butt
        )
        drawLine(
            color = Color(0xFFD2C7B4),
            start = br.rail1Start,
            end = br.rail1End,
            strokeWidth = 4.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFD2C7B4),
            start = br.rail2Start,
            end = br.rail2End,
            strokeWidth = 4.5f,
            cap = StrokeCap.Round
        )
        for (pier in br.piers) {
            drawCircle(color = Color(0xFF8C8479), radius = 7.5f, center = pier)
        }
    }
}

private fun DrawScope.drawMapSprite(
    image: ImageBitmap,
    cx: Float,
    cy: Float,
    targetWidth: Float,
    verticalAnchor: Float = 0.55f,
    faceRight: Boolean = true
) {
    val aspect = image.height.toFloat() / image.width.coerceAtLeast(1)
    val w = targetWidth
    val h = targetWidth * aspect
    if (faceRight) {
        drawImage(
            image = image,
            dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - h * verticalAnchor).roundToInt()),
            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
            filterQuality = FilterQuality.Medium
        )
    } else {
        withTransform({
            translate(left = cx, top = cy - h * verticalAnchor + h / 2f)
            scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawImage(
                image = image,
                dstOffset = IntOffset((-w / 2f).roundToInt(), (-h / 2f).roundToInt()),
                dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                filterQuality = FilterQuality.Medium
            )
        }
    }
}

fun DrawScope.drawCalradiaSettlements(
    geometry: CalradiaStaticGeometry,
    labelCache: CalradiaLabelCache,
    atlas: GameSpriteAtlas,
    orderedSettlements: List<Settlement>,
    factionColors: Map<String, Color>,
    textMeasurer: TextMeasurer,
    zoom: Float,
    viewBounds: CalradiaViewBounds
) {
    val labelScale = (1f / zoom.pow(0.45f)).coerceIn(0.42f, 1.35f)
    val scratch = geometry.scratchPath

    for (s in orderedSettlements) {
        if (!viewBounds.contains(s.x, s.y, 100f)) continue
        val facColor = factionColors[s.factionId] ?: Color(0xFF888888)
        val radius = when (s.type) {
            SettlementType.TOWN -> 26f
            SettlementType.CASTLE -> 18f
            SettlementType.VILLAGE -> 11f
        }

        if (s.isUnderSiege) {
            drawCircle(color = CrimsonBanner.copy(alpha = 0.50f), radius = radius + 16f, center = Offset(s.x, s.y))
        }
        if (s.ownedByPlayer) {
            drawCircle(color = BurnishedGold, radius = radius + 10f, center = Offset(s.x, s.y), style = Stroke(width = 3.2f))
        }

        // Ground shadow + Faction heraldic base medallion
        drawOval(
            color = ObsidianNight.copy(alpha = 0.48f),
            topLeft = Offset(s.x - radius * 1.1f, s.y - radius * 0.1f),
            size = Size(radius * 2.2f, radius * 0.9f)
        )

        when (s.type) {
            SettlementType.TOWN -> {
                drawMapSprite(atlas.townCitadel, s.x, s.y + 4f, targetWidth = 74f, verticalAnchor = 0.62f)
                val bannerPri = if (s.ownedByPlayer) factionColors["__player_primary"] ?: facColor else facColor
                val bannerSec = if (s.ownedByPlayer) factionColors["__player_secondary"] ?: PaleGold else PaleGold
                val bannerSig = if (s.ownedByPlayer) s.culture.sigil else s.culture.sigil
                drawClanHeraldicBanner(
                    scratch = scratch,
                    poleBaseX = s.x,
                    poleBottomY = s.y - 34f,
                    flagW = 20f,
                    flagH = 14f,
                    primaryColor = bannerPri,
                    secondaryColor = bannerSec,
                    sigil = bannerSig,
                    flutter = 0f
                )
            }
            SettlementType.CASTLE -> {
                drawMapSprite(atlas.castleKeep, s.x, s.y + 3f, targetWidth = 54f, verticalAnchor = 0.62f)
                val bannerPri = if (s.ownedByPlayer) factionColors["__player_primary"] ?: facColor else facColor
                val bannerSec = if (s.ownedByPlayer) factionColors["__player_secondary"] ?: PaleGold else PaleGold
                drawClanHeraldicBanner(
                    scratch = scratch,
                    poleBaseX = s.x,
                    poleBottomY = s.y - 24f,
                    flagW = 16f,
                    flagH = 11f,
                    primaryColor = bannerPri,
                    secondaryColor = bannerSec,
                    sigil = s.culture.sigil,
                    flutter = 0f
                )
            }
            SettlementType.VILLAGE -> {
                drawCircle(color = facColor.copy(alpha = 0.35f), radius = 14f, center = Offset(s.x, s.y + 2f))
                drawMapSprite(atlas.villageCluster, s.x, s.y + 2f, targetWidth = 36f, verticalAnchor = 0.58f)
            }
        }

        val showLabel = when (s.type) {
            SettlementType.TOWN -> zoom >= 0.45f
            SettlementType.CASTLE -> zoom >= 0.90f
            SettlementType.VILLAGE -> zoom >= 1.55f
        }
        if (showLabel) {
            val measured = labelCache.getSettlementLayout(s, labelScale, textMeasurer)
            val tx = s.x - measured.size.width / 2f
            val ty = s.y + radius + 5f * labelScale
            if (s.type == SettlementType.TOWN || s.isUnderSiege || zoom >= 1.1f) {
                drawRoundRect(
                    color = ObsidianNight.copy(alpha = 0.80f),
                    topLeft = Offset(tx - 4f * labelScale, ty - 1f),
                    size = Size(measured.size.width + 8f * labelScale, measured.size.height + 2f),
                    cornerRadius = CornerRadius(4f * labelScale, 4f * labelScale)
                )
            }
            drawText(textLayoutResult = measured, topLeft = Offset(tx, ty))
        }
    }
}

private fun DrawScope.drawSpinningHorseHoofArcs(
    cx: Float,
    cy: Float,
    spinDeg: Float,
    halfSpread: Float = 8.5f,
    hoofColor: Color = WarmParchment.copy(alpha = 0.72f)
) {
    // Rotating circular stride wheels under fore & hind legs (level horizontal gallop, zero vertical bounce)
    val wheelR = 4.6f
    val centers = listOf(cx - halfSpread, cx + halfSpread)
    centers.forEachIndexed { idx, lx ->
        val angle = (spinDeg + idx * 140f) % 360f
        drawArc(
            color = hoofColor,
            startAngle = angle,
            sweepAngle = 125f,
            useCenter = false,
            topLeft = Offset(lx - wheelR, cy - wheelR),
            size = Size(wheelR * 2f, wheelR * 2f),
            style = Stroke(width = 2.0f)
        )
        drawArc(
            color = PaleGold.copy(alpha = 0.45f),
            startAngle = (angle + 180f) % 360f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = Offset(lx - wheelR * 0.78f, cy - wheelR * 0.78f),
            size = Size(wheelR * 1.56f, wheelR * 1.56f),
            style = Stroke(width = 1.4f)
        )
    }
}

private fun DrawScope.drawClanHeraldicBanner(
    scratch: Path,
    poleBaseX: Float,
    poleBottomY: Float,
    flagW: Float,
    flagH: Float,
    primaryColor: Color,
    secondaryColor: Color,
    sigil: BannerSigil,
    flutter: Float
) {
    val poleTopY = poleBottomY - flagH - 10f
    drawLine(color = PaleGold, start = Offset(poleBaseX, poleBottomY), end = Offset(poleBaseX, poleTopY), strokeWidth = 2.2f)
    // Two-tone Swallowtail/Gonfalon Clan Banner
    scratch.reset()
    scratch.moveTo(poleBaseX, poleTopY)
    scratch.lineTo(poleBaseX + flagW, poleTopY + flagH * 0.25f + flutter)
    scratch.lineTo(poleBaseX + flagW * 0.84f, poleTopY + flagH * 0.52f + flutter)
    scratch.lineTo(poleBaseX + flagW, poleTopY + flagH * 0.82f + flutter)
    scratch.lineTo(poleBaseX, poleTopY + flagH)
    scratch.close()
    drawPath(scratch, color = primaryColor)

    // Secondary heraldic half/chevron band
    scratch.reset()
    scratch.moveTo(poleBaseX, poleTopY + flagH * 0.50f)
    scratch.lineTo(poleBaseX + flagW * 0.84f, poleTopY + flagH * 0.52f + flutter)
    scratch.lineTo(poleBaseX + flagW, poleTopY + flagH * 0.82f + flutter)
    scratch.lineTo(poleBaseX, poleTopY + flagH)
    scratch.close()
    drawPath(scratch, color = secondaryColor)

    // Re-trace border in gold
    scratch.reset()
    scratch.moveTo(poleBaseX, poleTopY)
    scratch.lineTo(poleBaseX + flagW, poleTopY + flagH * 0.25f + flutter)
    scratch.lineTo(poleBaseX + flagW * 0.84f, poleTopY + flagH * 0.52f + flutter)
    scratch.lineTo(poleBaseX + flagW, poleTopY + flagH * 0.82f + flutter)
    scratch.lineTo(poleBaseX, poleTopY + flagH)
    scratch.close()
    drawPath(scratch, color = PaleGold, style = Stroke(width = 1.3f))

    // Sigil charge inside flag
    val cx = poleBaseX + flagW * 0.38f
    val cy = poleTopY + flagH * 0.50f + flutter * 0.35f
    val r = (flagH * 0.23f).coerceAtLeast(2.2f)
    val emblemColor = Color.White.copy(alpha = 0.92f)
    when (sigil) {
        BannerSigil.CROWN -> {
            scratch.reset()
            scratch.moveTo(cx - r, cy + r * 0.6f)
            scratch.lineTo(cx - r, cy - r * 0.6f)
            scratch.lineTo(cx, cy)
            scratch.lineTo(cx + r, cy - r * 0.6f)
            scratch.lineTo(cx + r, cy + r * 0.6f)
            scratch.close()
            drawPath(scratch, color = emblemColor)
        }
        BannerSigil.LION -> drawCircle(color = emblemColor, radius = r, center = Offset(cx, cy))
        BannerSigil.DRAGON -> {
            scratch.reset()
            scratch.moveTo(cx, cy - r)
            scratch.lineTo(cx + r, cy)
            scratch.lineTo(cx, cy + r)
            scratch.lineTo(cx - r, cy)
            scratch.close()
            drawPath(scratch, color = emblemColor)
        }
        BannerSigil.AXE -> {
            drawLine(emblemColor, Offset(cx - r, cy - r), Offset(cx + r, cy + r), strokeWidth = 1.4f)
            drawLine(emblemColor, Offset(cx + r, cy - r), Offset(cx - r, cy + r), strokeWidth = 1.4f)
        }
        BannerSigil.CRESCENT -> {
            drawCircle(color = emblemColor, radius = r, center = Offset(cx, cy))
            drawCircle(color = primaryColor, radius = r * 0.72f, center = Offset(cx + r * 0.35f, cy - r * 0.1f))
        }
        BannerSigil.STAG -> {
            drawLine(emblemColor, Offset(cx, cy + r), Offset(cx, cy - r * 0.5f), strokeWidth = 1.4f)
            drawLine(emblemColor, Offset(cx, cy), Offset(cx - r, cy - r), strokeWidth = 1.2f)
            drawLine(emblemColor, Offset(cx, cy), Offset(cx + r, cy - r), strokeWidth = 1.2f)
        }
    }
}

fun DrawScope.drawCalradiaWorldParties(
    geometry: CalradiaStaticGeometry,
    labelCache: CalradiaLabelCache,
    atlas: GameSpriteAtlas,
    parties: List<WorldParty>,
    factionColors: Map<String, Color>,
    day: Int,
    textMeasurer: TextMeasurer,
    zoom: Float,
    viewBounds: CalradiaViewBounds,
    hourOfDay: Float = 12f,
    playerBannerColor: Color = BurnishedGold,
    playerSecondaryColor: Color = Color(0xFFD7AF5AL),
    playerSigil: BannerSigil = BannerSigil.CROWN
) {
    val labelScale = (1f / zoom.pow(0.45f)).coerceIn(0.42f, 1.35f)
    val scratch = geometry.scratchPath
    val phase = hourOfDay * 16f

    for (p in parties) {
        if (p.defeatedUntilDay > day || p.totalHealthy <= 0) continue
        if (!viewBounds.contains(p.x, p.y, 75f)) continue

        val color = when (p.type) {
            WorldPartyType.BANDIT -> CrimsonBanner
            WorldPartyType.CARAVAN -> AmberTorch
            WorldPartyType.COMMANDER -> playerBannerColor
            WorldPartyType.LORD -> factionColors[p.factionId] ?: BurnishedGold
        }
        val faceRight = p.targetX >= p.x
        val pMoving = hypot(p.targetX - p.x, p.targetY - p.y) > 4f
        val partySpinDeg = ((phase * 42f + p.x * 3f) % 360f) * (if (faceRight) 1f else -1f)

        drawOval(color = ObsidianNight.copy(alpha = 0.50f), topLeft = Offset(p.x - 16f, p.y + 3f), size = Size(32f, 11f))

        when (p.type) {
            WorldPartyType.CARAVAN -> {
                if (p.isPlayerCaravan) {
                    drawCircle(color = ForestEmerald.copy(alpha = 0.35f), radius = 21f, center = Offset(p.x, p.y))
                    drawCircle(color = BurnishedGold, radius = 21f, center = Offset(p.x, p.y), style = Stroke(width = 2.2f))
                }
                if (pMoving) drawSpinningHorseHoofArcs(p.x, p.y + 5f, partySpinDeg, halfSpread = 9f)
                drawMapSprite(atlas.caravanWagon, p.x, p.y + 4f, targetWidth = 46f, verticalAnchor = 0.68f, faceRight = faceRight)
                if (p.isPlayerCaravan) {
                    drawClanHeraldicBanner(scratch, p.x - 8f, p.y - 10f, 14f, 10f, playerBannerColor, playerSecondaryColor, playerSigil, sin(phase * 0.6f) * 1.5f)
                }
            }
            WorldPartyType.BANDIT -> {
                drawOval(
                    color = CrimsonBanner.copy(alpha = 0.45f),
                    topLeft = Offset(p.x - 15f, p.y - 4f),
                    size = Size(30f, 14f),
                    style = Stroke(width = 2.0f)
                )
                drawMapSprite(atlas.banditRaider, p.x, p.y + 3f, targetWidth = 34f, verticalAnchor = 0.72f, faceRight = faceRight)
            }
            WorldPartyType.LORD, WorldPartyType.COMMANDER -> {
                if (p.type == WorldPartyType.COMMANDER) {
                    drawCircle(color = ForestEmerald.copy(alpha = 0.42f), radius = 22f, center = Offset(p.x, p.y))
                } else {
                    drawOval(
                        color = color.copy(alpha = 0.78f),
                        topLeft = Offset(p.x - 17f, p.y - 4f),
                        size = Size(34f, 15f),
                        style = Stroke(width = 2.0f)
                    )
                }
                if (pMoving) drawSpinningHorseHoofArcs(p.x, p.y + 4f, partySpinDeg, halfSpread = 8.5f)
                drawMapSprite(atlas.cavalryKnight, p.x, p.y + 3f, targetWidth = 42f, verticalAnchor = 0.70f, faceRight = faceRight)

                val clanSigil = if (p.type == WorldPartyType.COMMANDER) {
                    playerSigil
                } else {
                    p.homeCulture?.sigil ?: BannerSigil.entries[kotlin.math.abs(p.id.hashCode()) % BannerSigil.entries.size]
                }
                val secTrim = if (p.type == WorldPartyType.COMMANDER) {
                    playerSecondaryColor
                } else {
                    val altColors = listOf(Color(0xFFD7AF5A), Color(0xFF1E2D3D), Color(0xFFF3E6C9), Color(0xFF8C3B2B), Color(0xFF2D6A4F))
                    altColors[kotlin.math.abs(p.id.hashCode()) % altColors.size]
                }
                drawClanHeraldicBanner(
                    scratch = scratch,
                    poleBaseX = p.x + 8f,
                    poleBottomY = p.y - 12f,
                    flagW = 17f,
                    flagH = 12f,
                    primaryColor = color,
                    secondaryColor = secTrim,
                    sigil = clanSigil,
                    flutter = sin(phase * 0.65f + p.x * 0.04f) * 1.8f
                )
            }
        }

        if (p.clashAnimTicks > 0) {
            drawCircle(color = CrimsonBanner.copy(alpha = 0.45f), radius = 26f, center = Offset(p.x, p.y), style = Stroke(width = 3f))
            drawLine(color = PaleGold, start = Offset(p.x - 14f, p.y - 14f), end = Offset(p.x + 14f, p.y + 14f), strokeWidth = 3f)
            drawLine(color = PaleGold, start = Offset(p.x + 14f, p.y - 14f), end = Offset(p.x - 14f, p.y + 14f), strokeWidth = 3f)
        }

        val showPartyLabel = p.clashAnimTicks > 0 && zoom >= 0.55f || zoom >= 0.72f
        if (showPartyLabel) {
            val badgeText = when {
                p.clashAnimTicks > 0 -> "CLASH! ${p.totalHealthy}"
                zoom >= 1.35f && p.isPlayerCaravan -> "My Caravan (${p.totalHealthy})"
                zoom >= 1.35f -> "${p.name} (${p.totalHealthy})"
                p.type == WorldPartyType.COMMANDER -> "Cmd ${p.totalHealthy}"
                p.isPlayerCaravan -> "Caravan ${p.totalHealthy}"
                else -> "${p.totalHealthy}"
            }
            val badgeColor = when {
                p.clashAnimTicks > 0 -> AmberTorch
                p.isPlayerCaravan -> ForestEmerald
                else -> WarmParchment
            }
            val badgeKey = "${p.id}_${badgeText}_${badgeColor.value}"
            val badge = labelCache.getPartyBadgeLayout(badgeKey, badgeText, badgeColor, labelScale, textMeasurer)
            val bx = p.x - badge.size.width / 2f
            val by = p.y - 28f - badge.size.height
            drawRoundRect(
                color = ObsidianNight.copy(alpha = 0.76f),
                topLeft = Offset(bx - 3f * labelScale, by - 1f),
                size = Size(badge.size.width + 6f * labelScale, badge.size.height + 2f),
                cornerRadius = CornerRadius(3f * labelScale, 3f * labelScale)
            )
            drawText(badge, topLeft = Offset(bx, by))
        }
    }
}

fun DrawScope.drawPlayerWarbandMarker(
    geometry: CalradiaStaticGeometry,
    labelCache: CalradiaLabelCache,
    atlas: GameSpriteAtlas,
    campaign: CampaignState,
    partyTotal: Int,
    escortFormations: List<TroopFormation>,
    heading: Float,
    textMeasurer: TextMeasurer,
    zoom: Float = 1.15f
) {
    val px = campaign.playerX
    val py = campaign.playerY
    val scratch = geometry.scratchPath

    // Draw multi-segment road & bridge route waypoints
    val route = campaign.targetWaypoints
    val dx = campaign.targetX - px
    val dy = campaign.targetY - py
    val distToTarget = hypot(dx, dy)
    if (route.isNotEmpty()) {
        var prevX = px
        var prevY = py
        for (wp in route) {
            drawLine(
                color = PaleGold.copy(alpha = 0.88f),
                start = Offset(prevX, prevY),
                end = Offset(wp.x, wp.y),
                strokeWidth = 3.8f,
                pathEffect = geometry.dashRoute
            )
            prevX = wp.x
            prevY = wp.y
        }
        drawCircle(color = BurnishedGold, radius = 7.5f, center = Offset(prevX, prevY))
    } else if (distToTarget > 12f) {
        drawLine(
            color = PaleGold.copy(alpha = 0.88f),
            start = Offset(px, py),
            end = Offset(campaign.targetX, campaign.targetY),
            strokeWidth = 3.8f,
            pathEffect = geometry.dashRoute
        )
        drawCircle(color = BurnishedGold, radius = 7.5f, center = Offset(campaign.targetX, campaign.targetY))
    }

    val bannerColor = Color(campaign.hero.bannerColorHex)
    val secondaryColor = Color(campaign.hero.bannerSecondaryColorHex)
    val clanSigil = campaign.clan.bannerSigil ?: campaign.hero.sigil
    val isMarching = !campaign.isPaused && campaign.waitingInSettlementId == null && distToTarget > 6f
    val faceRight = cos(heading) >= 0f
    val backX = -cos(heading)
    val backY = -sin(heading)
    val sideX = -backY
    val sideY = backX
    val phase = campaign.hourOfDay * 16f
    val heroSpinDeg = ((phase * 58f) % 360f) * (if (faceRight) 1f else -1f)

    // Real HD Miniature Trailing Escort Army Column (level horizontal movement, spinning hoof arcs when mounted!)
    val escortCount = (partyTotal / 5).coerceIn(if (partyTotal > 1) 2 else 0, 8)
    val formSize = escortFormations.size.coerceAtLeast(1)

    for (idx in escortCount - 1 downTo 0) {
        val rank = idx / 2 + 1
        val sideSign = if (idx % 2 == 0) -1f else 1f
        val tx = px + backX * (26f + rank * 16f) + sideX * (sideSign * 12f)
        val ty = py + backY * (26f + rank * 16f) + sideY * (sideSign * 12f)
        val form = escortFormations.getOrNull(idx % formSize) ?: TroopFormation.INFANTRY

        drawOval(color = ObsidianNight.copy(alpha = 0.42f), topLeft = Offset(tx - 9f, ty + 1f), size = Size(18f, 7f))
        val isEscortMounted = form == TroopFormation.CAVALRY || form == TroopFormation.HORSE_ARCHERS
        if (isMarching && isEscortMounted) {
            drawSpinningHorseHoofArcs(tx, ty + 3f, heroSpinDeg + idx * 45f, halfSpread = 6f)
        }
        val escortSprite = when (form) {
            TroopFormation.CAVALRY -> atlas.cavalryKnight
            TroopFormation.HORSE_ARCHERS -> atlas.horseArcher
            TroopFormation.ARCHERS -> atlas.archerBow
            TroopFormation.INFANTRY -> atlas.infantrySpear
        }
        val escortWidth = if (isEscortMounted) 28f else 22f
        drawMapSprite(escortSprite, tx, ty, targetWidth = escortWidth, verticalAnchor = 0.72f, faceRight = faceRight)
    }

    if (isMarching) {
        drawCircle(Color(0xFFBDA987).copy(alpha = 0.25f), radius = 7f, center = Offset(px + backX * 22f, py + backY * 22f + 5f))
    }

    drawCircle(color = PaleGold.copy(alpha = 0.25f), radius = 32f, center = Offset(px, py))
    drawOval(color = ObsidianNight.copy(alpha = 0.62f), topLeft = Offset(px - 22f, py + 4f), size = Size(44f, 14f))

    // Level Straight-Forward Horse Movement with Spinning Leg Hoof Motion (zero vertical bobbing!)
    if (isMarching) {
        drawSpinningHorseHoofArcs(px, py + 6f, heroSpinDeg, halfSpread = 10f, hoofColor = PaleGold.copy(alpha = 0.85f))
    }
    drawMapSprite(atlas.heroWarlord, px, py + 4f, targetWidth = 48f, verticalAnchor = 0.74f, faceRight = faceRight)

    // Custom Two-Tone Clan Heraldic Banner beside Warlord
    val bannerFlutter = if (isMarching) sin(phase * 0.75f) * 2.2f else 0.8f
    val poleBaseX = px + (if (faceRight) -10f else 10f)
    drawClanHeraldicBanner(
        scratch = scratch,
        poleBaseX = poleBaseX,
        poleBottomY = py - 14f,
        flagW = 20f,
        flagH = 14f,
        primaryColor = bannerColor,
        secondaryColor = secondaryColor,
        sigil = clanSigil,
        flutter = bannerFlutter
    )

    if (zoom >= 0.70f) {
        val labelScale = (1f / zoom.pow(0.45f)).coerceIn(0.42f, 1.35f)
        val badge = labelCache.getPlayerBadgeLayout(campaign.hero.name, partyTotal, labelScale, textMeasurer)
        val bx = px - badge.size.width / 2f
        val by = py - 50f - badge.size.height
        drawRoundRect(
            color = ObsidianNight.copy(alpha = 0.78f),
            topLeft = Offset(bx - 4f * labelScale, by - 1f),
            size = Size(badge.size.width + 8f * labelScale, badge.size.height + 2f),
            cornerRadius = CornerRadius(4f * labelScale, 4f * labelScale)
        )
        drawText(badge, topLeft = Offset(bx, by))
    }
}

fun DrawScope.drawDayNightLightingOverlay(
    hourOfDay: Float,
    settlements: List<Settlement>,
    playerX: Float,
    playerY: Float,
    viewBounds: CalradiaViewBounds
) {
    val nightAlpha = when {
        hourOfDay in 7f..18f -> 0f
        hourOfDay > 18f && hourOfDay <= 20.5f -> ((hourOfDay - 18f) / 2.5f) * 0.35f
        hourOfDay >= 5f && hourOfDay < 7f -> ((7f - hourOfDay) / 2f) * 0.35f
        else -> 0.35f
    }
    val dawnDuskAlpha = when {
        hourOfDay in 5.2f..7.2f -> (1f - abs(hourOfDay - 6.2f)) * 0.14f
        hourOfDay in 17.5f..19.5f -> (1f - abs(hourOfDay - 18.5f)) * 0.15f
        else -> 0f
    }.coerceIn(0f, 0.16f)

    if (dawnDuskAlpha > 0.01f) {
        drawRect(
            color = Color(0xFFD97828).copy(alpha = dawnDuskAlpha),
            topLeft = Offset.Zero,
            size = Size(WorldCatalog.MAP_WIDTH, WorldCatalog.MAP_HEIGHT)
        )
    }

    if (nightAlpha > 0.01f) {
        drawRect(
            color = Color(0xFF0A1428).copy(alpha = nightAlpha),
            topLeft = Offset.Zero,
            size = Size(WorldCatalog.MAP_WIDTH, WorldCatalog.MAP_HEIGHT)
        )
        val glowStrength = (nightAlpha / 0.35f).coerceIn(0f, 1f)
        for (s in settlements) {
            if (s.type == SettlementType.VILLAGE) continue
            val r = if (s.type == SettlementType.TOWN) 58f else 36f
            if (!viewBounds.contains(s.x, s.y, r)) continue
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AmberTorch.copy(alpha = 0.34f * glowStrength),
                        Color.Transparent
                    ),
                    center = Offset(s.x, s.y),
                    radius = r
                ),
                radius = r,
                center = Offset(s.x, s.y)
            )
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    BurnishedGold.copy(alpha = 0.28f * glowStrength),
                    Color.Transparent
                ),
                center = Offset(playerX, playerY),
                radius = 52f
            ),
            radius = 52f,
            center = Offset(playerX, playerY)
        )
    }
}
