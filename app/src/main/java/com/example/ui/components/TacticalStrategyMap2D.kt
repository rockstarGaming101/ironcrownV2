package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SoundManager
import com.example.model.*
import com.example.ui.render3d.WorldMath
import com.example.ui.theme.*
import kotlin.math.*

private data class FormationCluster(
    val isPlayer: Boolean,
    val formation: TroopFormation,
    val centerX: Float,
    val centerY: Float,
    val avgFacing: Float,
    val count: Int,
    val hpFrac: Float,
    val routingCount: Int,
    val rangedRange: Float,
    val color: Color
)

/**
 * Overhead 2D Cartographic Tactical Combat Strategy Map inspired by Bannerlord's command view.
 * Allows inspecting terrain elevation, roads, walls, live unit positions, facing cones,
 * archer range rings, and tapping/dragging to issue formation move & hold commands.
 */
@Composable
fun TacticalStrategyMap2D(
    battle: BattleState,
    onSelectFormation: (FormationSelection) -> Unit,
    onIssueMoveTarget: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var showContours by remember { mutableStateOf(true) }
    var showRanges by remember { mutableStateOf(true) }
    var viewSize by remember { mutableStateOf(IntSize(1600, 900)) }
    var dragStartWorld by remember { mutableStateOf<Offset?>(null) }
    var dragCurrentWorld by remember { mutableStateOf<Offset?>(null) }

    val textMeasurer = rememberTextMeasurer()
    val labelCache = remember { HashMap<String, TextLayoutResult>(32) }

    // Precompute coarse topographic height grid once per battle map
    val gridCols = 44
    val gridRows = 28
    val heightField = remember(battle.battleType, battle.biome, battle.terrainSeed, battle.arenaWidth, battle.arenaHeight) {
        val arr = FloatArray(gridCols * gridRows)
        var minH = Float.POSITIVE_INFINITY
        var maxH = Float.NEGATIVE_INFINITY
        for (rz in 0 until gridRows) {
            val z = ((rz + 0.5f) / gridRows) * battle.arenaHeight
            for (cx in 0 until gridCols) {
                val x = ((cx + 0.5f) / gridCols) * battle.arenaWidth
                val h = WorldMath.battleTerrainHeight(battle.battleType, x, z, battle.arenaWidth, battle.arenaHeight, battle.biome, battle.terrainSeed)
                arr[rz * gridCols + cx] = h
                if (h < minH) minH = h
                if (h > maxH) maxH = h
            }
        }
        Triple(arr, minH, (maxH - minH).coerceAtLeast(1f))
    }

    val latestBattle by rememberUpdatedState(battle)
    val latestOnSelect by rememberUpdatedState(onSelectFormation)
    val latestOnMove by rememberUpdatedState(onIssueMoveTarget)

    fun mapTransform(sizeW: Float, sizeH: Float, arenaW: Float, arenaH: Float): Triple<Float, Float, Float> {
        val pad = 26f
        val availW = (sizeW - pad * 2f).coerceAtLeast(1f)
        val availH = (sizeH - pad * 2f).coerceAtLeast(1f)
        val scale = min(availW / arenaW, availH / arenaH)
        val offX = (sizeW - arenaW * scale) * 0.5f
        val offY = (sizeH - arenaH * scale) * 0.5f
        return Triple(scale, offX, offY)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF2E261E), Color(0xFF1A1510))
                )
            )
            .testTag("tactical_strategy_map_2d")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewSize = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val b = latestBattle
                        val (scale, offX, offY) = mapTransform(
                            viewSize.width.toFloat(),
                            viewSize.height.toFloat(),
                            b.arenaWidth,
                            b.arenaHeight
                        )
                        val startWx = ((down.position.x - offX) / scale).coerceIn(24f, b.arenaWidth - 24f)
                        val startWy = ((down.position.y - offY) / scale).coerceIn(24f, b.arenaHeight - 24f)
                        dragStartWorld = Offset(startWx, startWy)
                        dragCurrentWorld = Offset(startWx, startWy)

                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!active.pressed) break
                            val wx = ((active.position.x - offX) / scale).coerceIn(24f, b.arenaWidth - 24f)
                            val wy = ((active.position.y - offY) / scale).coerceIn(24f, b.arenaHeight - 24f)
                            if (hypot(wx - startWx, wy - startWy) > 18f) {
                                moved = true
                            }
                            dragCurrentWorld = Offset(wx, wy)
                            active.consume()
                        }

                        val endW = dragCurrentWorld ?: Offset(startWx, startWy)
                        dragStartWorld = null
                        dragCurrentWorld = null

                        if (!moved) {
                            // Check if user tapped directly on a friendly formation marker to select it
                            val hitFormation = b.units
                                .filter { it.alive && it.isPlayerTeam && !it.isHero }
                                .groupBy { it.formation }
                                .entries
                                .firstOrNull { (_, list) ->
                                    val cx = list.map { it.x }.average().toFloat()
                                    val cy = list.map { it.y }.average().toFloat()
                                    hypot(startWx - cx, startWy - cy) < 92f
                                }?.key
                            if (hitFormation != null) {
                                SoundManager.playUiClick()
                                val sel = when (hitFormation) {
                                    TroopFormation.INFANTRY -> FormationSelection.INFANTRY
                                    TroopFormation.ARCHERS -> FormationSelection.ARCHERS
                                    TroopFormation.CAVALRY -> FormationSelection.CAVALRY
                                    TroopFormation.HORSE_ARCHERS -> FormationSelection.HORSE_ARCHERS
                                }
                                latestOnSelect(sel)
                            } else {
                                SoundManager.playOrderDrum()
                                latestOnMove(startWx, startWy)
                            }
                        } else {
                            // Dragged vector plots destination smoothly
                            SoundManager.playOrderDrum()
                            latestOnMove(endW.x, endW.y)
                        }
                    }
                }
        ) {
            val (scale, offX, offY) = mapTransform(size.width, size.height, battle.arenaWidth, battle.arenaHeight)
            val mapW = battle.arenaWidth * scale
            val mapH = battle.arenaHeight * scale

            fun toScreen(wx: Float, wy: Float) = Offset(offX + wx * scale, offY + wy * scale)

            // 1. Aged parchment map frame & subtle outer vignette
            drawRoundRect(
                color = Color(0xFF120E0A),
                topLeft = Offset(offX - 10f, offY - 10f),
                size = Size(mapW + 20f, mapH + 20f),
                cornerRadius = CornerRadius(12f, 12f)
            )
            drawRoundRect(
                color = Color(0xFFD6C39A),
                topLeft = Offset(offX, offY),
                size = Size(mapW, mapH),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // 2. Topographic elevation bands & contour shading
            val (heights, minH, rangeH) = heightField
            val cellW = mapW / gridCols
            val cellH = mapH / gridRows
            for (rz in 0 until gridRows) {
                for (cx in 0 until gridCols) {
                    val norm = ((heights[rz * gridCols + cx] - minH) / rangeH).coerceIn(0f, 1f)
                    val tint = when {
                        battle.battleType == BattleType.TOURNAMENT -> Color(0xFFCBB182)
                        norm < 0.25f -> Color(0xFFB5B98A) // low valley meadow
                        norm < 0.52f -> Color(0xFFC8C293) // rolling plain
                        norm < 0.78f -> Color(0xFFD3BE8D) // elevated ridge
                        else -> Color(0xFFC2A378)         // highland crest
                    }
                    drawRect(
                        color = tint,
                        topLeft = Offset(offX + cx * cellW, offY + rz * cellH),
                        size = Size(cellW + 0.8f, cellH + 0.8f)
                    )
                    if (showContours) {
                        val band = (norm * 5f).toInt()
                        val rightBand = if (cx + 1 < gridCols) {
                            (((heights[rz * gridCols + cx + 1] - minH) / rangeH).coerceIn(0f, 1f) * 5f).toInt()
                        } else band
                        val downBand = if (rz + 1 < gridRows) {
                            (((heights[(rz + 1) * gridCols + cx] - minH) / rangeH).coerceIn(0f, 1f) * 5f).toInt()
                        } else band
                        if (band != rightBand) {
                            drawLine(
                                color = Color(0xFF6B5335).copy(alpha = 0.28f),
                                start = Offset(offX + (cx + 1) * cellW, offY + rz * cellH),
                                end = Offset(offX + (cx + 1) * cellW, offY + (rz + 1) * cellH),
                                strokeWidth = 1.2f
                            )
                        }
                        if (band != downBand) {
                            drawLine(
                                color = Color(0xFF6B5335).copy(alpha = 0.28f),
                                start = Offset(offX + cx * cellW, offY + (rz + 1) * cellH),
                                end = Offset(offX + (cx + 1) * cellW, offY + (rz + 1) * cellH),
                                strokeWidth = 1.2f
                            )
                        }
                    }
                }
            }

            // 3. Tactical cartographic grid lines (every 300 arena units)
            val gridStep = 300f
            var gx = gridStep
            while (gx < battle.arenaWidth) {
                drawLine(
                    color = Color(0xFF5B472D).copy(alpha = 0.16f),
                    start = toScreen(gx, 0f),
                    end = toScreen(gx, battle.arenaHeight),
                    strokeWidth = 1f
                )
                gx += gridStep
            }
            var gy = gridStep
            while (gy < battle.arenaHeight) {
                drawLine(
                    color = Color(0xFF5B472D).copy(alpha = 0.16f),
                    start = toScreen(0f, gy),
                    end = toScreen(battle.arenaWidth, gy),
                    strokeWidth = 1f
                )
                gy += gridStep
            }

            // 4. Roads, Escape Zones, Siege Fortress Wall & Gatehouse
            if (battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE) {
                val wallY = battle.arenaHeight * 0.36f
                val gateX = battle.siegeGate?.x ?: (battle.arenaWidth * 0.5f)
                val gateW = battle.siegeGate?.width ?: 96f
                // Left wall
                drawLine(
                    color = Color(0xFF474038),
                    start = toScreen(40f, wallY),
                    end = toScreen(gateX - gateW * 0.5f, wallY),
                    strokeWidth = 12f * scale.coerceAtLeast(0.45f)
                )
                // Right wall
                drawLine(
                    color = Color(0xFF474038),
                    start = toScreen(gateX + gateW * 0.5f, wallY),
                    end = toScreen(battle.arenaWidth - 40f, wallY),
                    strokeWidth = 12f * scale.coerceAtLeast(0.45f)
                )
                // Gatehouse
                val gateBreached = battle.siegeGate?.isBreached == true
                drawRect(
                    color = if (gateBreached) Color(0xFF8E3B2E).copy(alpha = 0.55f) else Color(0xFF6B4226),
                    topLeft = toScreen(gateX - gateW * 0.5f, wallY - 12f),
                    size = Size(gateW * scale, 24f * scale)
                )
            } else if (battle.battleType == BattleType.TOURNAMENT) {
                drawOval(
                    color = Color(0xFF6A5337).copy(alpha = 0.55f),
                    topLeft = toScreen(battle.arenaWidth * 0.5f - 340f, battle.arenaHeight * 0.5f - 270f),
                    size = Size(680f * scale, 540f * scale),
                    style = Stroke(width = 3f)
                )
            } else {
                // Winding medieval dirt road across field battle
                val roadPath = Path()
                val steps = 36
                for (i in 0..steps) {
                    val rx = (i.toFloat() / steps) * battle.arenaWidth
                    val ry = battle.arenaHeight * 0.50f + sin(rx * 0.0042f) * 95f
                    val sp = toScreen(rx, ry)
                    if (i == 0) roadPath.moveTo(sp.x, sp.y) else roadPath.lineTo(sp.x, sp.y)
                }
                drawPath(
                    path = roadPath,
                    color = Color(0xFF9F8459).copy(alpha = 0.72f),
                    style = Stroke(width = 36f * scale, cap = StrokeCap.Round)
                )
            }

            if (battle.hasEscapeZones) {
                val playerEdgeY = if (battle.battleType == BattleType.SIEGE_DEFENSE) 0f else battle.arenaHeight - 70f
                drawRect(
                    color = Color(0xFF2D6A4F).copy(alpha = 0.22f),
                    topLeft = toScreen(0f, playerEdgeY),
                    size = Size(mapW, 70f * scale)
                )
            }

            // 5. Terrain Obstacles (Trees & Rocks)
            for (obs in battle.obstacles) {
                val sp = toScreen(obs.x, obs.y)
                val r = (obs.radius * scale).coerceAtLeast(3.5f)
                when (obs.kind) {
                    ObstacleKind.TREE -> {
                        drawCircle(color = Color(0xFF3E5A31).copy(alpha = 0.78f), radius = r * 1.15f, center = sp)
                        drawCircle(color = Color(0xFF283D1F).copy(alpha = 0.45f), radius = r * 1.15f, center = sp, style = Stroke(1.1f))
                    }
                    ObstacleKind.ROCK -> {
                        drawCircle(color = Color(0xFF6B655D).copy(alpha = 0.85f), radius = r * 0.95f, center = sp)
                    }
                    else -> {}
                }
            }

            // 6. Group Alive Units into Formation Clusters for NATO/Heraldic Markers & Range Rings
            val clusters = ArrayList<FormationCluster>(10)
            val grouped = battle.units.filter { it.alive }.groupBy { it.isPlayerTeam to it.formation }
            for ((key, list) in grouped) {
                val (isPlayer, formation) = key
                if (list.isEmpty()) continue
                var sx = 0f; var sy = 0f; var cosSum = 0f; var sinSum = 0f
                var hpSum = 0f; var maxHpSum = 0f; var routing = 0; var maxRange = 0f
                for (u in list) {
                    sx += u.x; sy += u.y
                    cosSum += cos(u.facingAngle)
                    sinSum += sin(u.facingAngle)
                    hpSum += u.hp; maxHpSum += u.maxHp
                    if (u.isRouting) routing++
                    if (u.isRanged && u.attackRange > maxRange) maxRange = u.attackRange
                }
                val colHex = if (isPlayer) battle.playerColorHex else battle.enemyFactionColorHex
                clusters.add(
                    FormationCluster(
                        isPlayer = isPlayer,
                        formation = formation,
                        centerX = sx / list.size,
                        centerY = sy / list.size,
                        avgFacing = atan2(sinSum, cosSum),
                        count = list.size,
                        hpFrac = (hpSum / maxHpSum.coerceAtLeast(1f)).coerceIn(0f, 1f),
                        routingCount = routing,
                        rangedRange = maxRange,
                        color = Color(colHex)
                    )
                )
            }

            // 7. Archer / Horse Archer Range Rings & Order Hold Vector Lines
            if (showRanges) {
                for (c in clusters) {
                    if (c.rangedRange > 40f) {
                        val sp = toScreen(c.centerX, c.centerY)
                        val rPx = c.rangedRange * scale
                        drawCircle(
                            color = c.color.copy(alpha = 0.09f),
                            radius = rPx,
                            center = sp
                        )
                        drawCircle(
                            color = c.color.copy(alpha = 0.36f),
                            radius = rPx,
                            center = sp,
                            style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                        )
                    }
                }
            }

            val selectedFormations = when (battle.selectedFormation) {
                FormationSelection.ALL -> TroopFormation.entries.toSet()
                FormationSelection.INFANTRY -> setOf(TroopFormation.INFANTRY)
                FormationSelection.ARCHERS -> setOf(TroopFormation.ARCHERS)
                FormationSelection.CAVALRY -> setOf(TroopFormation.CAVALRY)
                FormationSelection.HORSE_ARCHERS -> setOf(TroopFormation.HORSE_ARCHERS)
            }
            for (c in clusters) {
                if (!c.isPlayer) continue
                val hold = battle.holdPoints[c.formation] ?: continue
                val order = battle.orders[c.formation]
                if (order == FormationOrder.HOLD_POSITION || order == FormationOrder.SHIELD_WALL) {
                    val startP = toScreen(c.centerX, c.centerY)
                    val endP = toScreen(hold.first, hold.second)
                    if (hypot(endP.x - startP.x, endP.y - startP.y) > 12f) {
                        drawArrowLine(startP, endP, Color(0xFF1D4E89).copy(alpha = 0.72f), dashed = true)
                        drawCircle(color = BurnishedGold, radius = 6f, center = endP, style = Stroke(2f))
                    }
                }
            }

            // 8. Individual Soldier Dots + Facing/Velocity Ticks
            for (u in battle.units) {
                if (!u.alive) continue
                val sp = toScreen(u.x, u.y)
                val dotColor = when {
                    u.isHero -> Color(0xFFFFD166)
                    u.isPlayerTeam -> Color(0xFF1B5E7A)
                    else -> Color(0xFF8F2222)
                }
                val r = when {
                    u.isHero -> 6.8f
                    u.isCommanderLord -> 5.8f
                    u.isMounted -> 4.3f
                    else -> 3.4f
                }
                if (u.isHero || u.isCommanderLord) {
                    drawCircle(color = ObsidianNight, radius = r + 1.8f, center = sp)
                }
                drawCircle(color = dotColor, radius = r, center = sp)
                if (u.isBlocking && !u.isRanged) {
                    val fx = sp.x + cos(u.facingAngle) * (r + 2.5f)
                    val fy = sp.y + sin(u.facingAngle) * (r + 2.5f)
                    drawCircle(color = Color(0xFFF3D58D), radius = 1.6f, center = Offset(fx, fy))
                }
            }

            // 9. Live Airborne Projectiles & Impact Sparks
            for (p in battle.projectiles) {
                val sp = toScreen(p.x, p.y)
                val spd = hypot(p.vx, p.vy).coerceAtLeast(1f)
                val tail = Offset(sp.x - (p.vx / spd) * 10f, sp.y - (p.vy / spd) * 10f)
                drawLine(
                    color = if (p.isPlayerTeam) Color(0xFF16324F) else Color(0xFF6B1515),
                    start = tail,
                    end = sp,
                    strokeWidth = if (p.isJavelin) 2.2f else 1.4f
                )
            }
            for (pt in battle.particles) {
                val alpha = (pt.life / pt.maxLife.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                drawCircle(
                    color = Color(pt.colorHex).copy(alpha = alpha * 0.55f),
                    radius = (pt.radius * scale * 1.4f).coerceIn(2f, 9f),
                    center = toScreen(pt.x, pt.y)
                )
            }

            // 10. NATO / Heraldic Formation Banners + Facing Wedge Cones
            for (c in clusters) {
                val sp = toScreen(c.centerX, c.centerY)
                val isSelected = c.isPlayer && c.formation in selectedFormations

                // Directional facing wedge cone
                val coneLen = 36f
                val wedge = Path().apply {
                    moveTo(sp.x, sp.y)
                    lineTo(sp.x + cos(c.avgFacing - 0.36f) * coneLen, sp.y + sin(c.avgFacing - 0.36f) * coneLen)
                    lineTo(sp.x + cos(c.avgFacing + 0.36f) * coneLen, sp.y + sin(c.avgFacing + 0.36f) * coneLen)
                    close()
                }
                drawPath(wedge, color = c.color.copy(alpha = 0.22f))

                // Banner badge
                val bw = 34f
                val bh = 22f
                val topLeft = Offset(sp.x - bw * 0.5f, sp.y - bh * 0.5f)
                if (isSelected) {
                    drawRoundRect(
                        color = BurnishedGold,
                        topLeft = Offset(topLeft.x - 3f, topLeft.y - 3f),
                        size = Size(bw + 6f, bh + 6f),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = Stroke(2.4f)
                    )
                }
                drawRoundRect(
                    color = c.color.copy(alpha = 0.92f),
                    topLeft = topLeft,
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = if (c.isPlayer) PaleGold else Color(0xFF2B1B17),
                    topLeft = topLeft,
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(4f, 4f),
                    style = Stroke(1.5f)
                )

                // NATO unit type glyph inside badge
                val glyphCol = Color(0xFFF6EFE0)
                when (c.formation) {
                    TroopFormation.INFANTRY -> {
                        drawLine(glyphCol, Offset(topLeft.x + 6f, topLeft.y + 4f), Offset(topLeft.x + bw - 6f, topLeft.y + bh - 4f), 1.8f)
                        drawLine(glyphCol, Offset(topLeft.x + bw - 6f, topLeft.y + 4f), Offset(topLeft.x + 6f, topLeft.y + bh - 4f), 1.8f)
                    }
                    TroopFormation.CAVALRY -> {
                        drawLine(glyphCol, Offset(topLeft.x + 6f, topLeft.y + bh - 4f), Offset(topLeft.x + bw - 6f, topLeft.y + 4f), 2.2f)
                    }
                    TroopFormation.ARCHERS -> {
                        drawCircle(glyphCol, radius = 4.5f, center = sp)
                    }
                    TroopFormation.HORSE_ARCHERS -> {
                        drawLine(glyphCol, Offset(topLeft.x + 6f, topLeft.y + bh - 4f), Offset(topLeft.x + bw - 6f, topLeft.y + 4f), 1.8f)
                        drawCircle(glyphCol, radius = 3.2f, center = sp)
                    }
                }

                // Count pill beneath badge
                val tag = if (c.routingCount > c.count / 2) "${c.count}!" else "${c.count}"
                val measured = labelCache.getOrPut(tag) {
                    textMeasurer.measure(
                        tag,
                        TextStyle(color = Color(0xFFF8F1E1), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    )
                }
                val lblPos = Offset(sp.x - measured.size.width * 0.5f, topLeft.y + bh + 2f)
                drawRoundRect(
                    color = ObsidianNight.copy(alpha = 0.78f),
                    topLeft = Offset(lblPos.x - 4f, lblPos.y - 1f),
                    size = Size(measured.size.width + 8f, measured.size.height + 2f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
                drawText(measured, topLeft = lblPos)

                // Mini health bar above badge
                drawRect(
                    color = ObsidianNight.copy(alpha = 0.7f),
                    topLeft = Offset(topLeft.x, topLeft.y - 5f),
                    size = Size(bw, 3f)
                )
                drawRect(
                    color = if (c.isPlayer) Color(0xFF4CD97B) else Color(0xFFE05252),
                    topLeft = Offset(topLeft.x, topLeft.y - 5f),
                    size = Size(bw * c.hpFrac, 3f)
                )
            }

            // 11. Interactive Drag-to-Move Preview Arrow & Ghost Formation Line
            val ds = dragStartWorld
            val dc = dragCurrentWorld
            if (ds != null && dc != null && hypot(dc.x - ds.x, dc.y - ds.y) > 18f) {
                val p0 = toScreen(ds.x, ds.y)
                val p1 = toScreen(dc.x, dc.y)
                drawArrowLine(p0, p1, BurnishedGold, dashed = false)
                val ang = atan2(p1.y - p0.y, p1.x - p0.x)
                val perpX = -sin(ang)
                val perpY = cos(ang)
                for (k in -3..3) {
                    val gp = Offset(p1.x + perpX * k * 10f, p1.y + perpY * k * 10f)
                    drawCircle(color = BurnishedGold.copy(alpha = 0.85f), radius = 3.2f, center = gp)
                }
            }

            // 12. Subtle Compass Rose in Top-Right corner of parchment
            val roseCenter = Offset(offX + mapW - 30f, offY + 30f)
            drawCircle(color = Color(0xFF3A2C1D).copy(alpha = 0.25f), radius = 16f, center = roseCenter, style = Stroke(1.3f))
            rotate(degrees = 0f, pivot = roseCenter) {
                val nArrow = Path().apply {
                    moveTo(roseCenter.x, roseCenter.y - 13f)
                    lineTo(roseCenter.x - 4f, roseCenter.y + 3f)
                    lineTo(roseCenter.x + 4f, roseCenter.y + 3f)
                    close()
                }
                drawPath(nArrow, color = Color(0xFF7D2420).copy(alpha = 0.8f))
            }

            // Crisp map inner ink border
            drawRoundRect(
                color = Color(0xFF4A3722).copy(alpha = 0.72f),
                topLeft = Offset(offX, offY),
                size = Size(mapW, mapH),
                cornerRadius = CornerRadius(6f, 6f),
                style = Stroke(width = 2.4f)
            )
        }

        // Top-Left Strategy Mode Hint Pill
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianNight.copy(alpha = 0.84f),
            border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.8f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Explore, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(16.dp))
                Text(
                    "2D STRATEGY MAP • Tap banner to select • Tap or drag to reposition",
                    style = MaterialTheme.typography.labelSmall,
                    color = PaleGold,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Top-Right Map Layer Toggle Pills (accessible >= 48.dp touch target)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (showContours) BurnishedGold else ObsidianNight.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, BurnishedGold),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        SoundManager.playUiClick()
                        showContours = !showContours
                    }
                    .testTag("map2d_toggle_contours")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = "Toggle Elevation Contours",
                        tint = if (showContours) ObsidianNight else PaleGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "Hills",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showContours) ObsidianNight else PaleGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (showRanges) BurnishedGold else ObsidianNight.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, BurnishedGold),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        SoundManager.playUiClick()
                        showRanges = !showRanges
                    }
                    .testTag("map2d_toggle_ranges")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.TrackChanges,
                        contentDescription = "Toggle Archer Range Rings",
                        tint = if (showRanges) ObsidianNight else PaleGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "Ranges",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showRanges) ObsidianNight else PaleGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Bottom-Left Compact Legend
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = ObsidianNight.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, IronBorder),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendChip("✕ Inf", WarmParchment)
                LegendChip("● Bow", PaleGold)
                LegendChip("╱ Cav", FrostCyan)
                LegendChip("★ Hero", BurnishedGold)
            }
        }
    }
}

@Composable
private fun LegendChip(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp
    )
}

private fun DrawScope.drawArrowLine(start: Offset, end: Offset, color: Color, dashed: Boolean) {
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null
    )
    val ang = atan2(end.y - start.y, end.x - start.x)
    val headLen = 11f
    val left = Offset(end.x - cos(ang - 0.52f) * headLen, end.y - sin(ang - 0.52f) * headLen)
    val right = Offset(end.x - cos(ang + 0.52f) * headLen, end.y - sin(ang + 0.52f) * headLen)
    val head = Path().apply {
        moveTo(end.x, end.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(head, color = color)
}
