package com.example.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.*

fun DrawScope.drawBattleGroundDetailed(battle: BattleState) {
    val brush = when (battle.battleType) {
        BattleType.TOURNAMENT -> Brush.radialGradient(
            colors = listOf(Color(0xFF9E835D), Color(0xFF776143), Color(0xFF4F3E2A)),
            center = Offset(battle.arenaWidth / 2f, battle.arenaHeight / 2f),
            radius = 1150f
        )
        BattleType.SIEGE_ASSAULT, BattleType.SIEGE_DEFENSE -> Brush.verticalGradient(
            colors = listOf(Color(0xFF534E44), Color(0xFF435035), Color(0xFF2D3922))
        )
        else -> Brush.verticalGradient(
            colors = listOf(Color(0xFF465F36), Color(0xFF3A502D), Color(0xFF2B3E21))
        )
    }
    drawRect(brush = brush, topLeft = Offset.Zero, size = Size(battle.arenaWidth, battle.arenaHeight))

    // Castle courtyard flagstones behind battlements in Siege battles
    if (battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE) {
        drawRect(
            color = Color(0xFF5C554C).copy(alpha = 0.65f),
            topLeft = Offset.Zero,
            size = Size(battle.arenaWidth, 430f)
        )
        for (fx in 40 until battle.arenaWidth.toInt() step 110) {
            for (fy in 24 until 412 step 76) {
                val stagger = if ((fy / 76) % 2 == 0) 0f else 48f
                drawRect(
                    color = Color(0xFF766F63).copy(alpha = 0.42f),
                    topLeft = Offset(fx.toFloat() + stagger, fy.toFloat()),
                    size = Size(96f, 62f)
                )
                drawRect(
                    color = Color(0xFF3E3830).copy(alpha = 0.35f),
                    topLeft = Offset(fx.toFloat() + stagger, fy.toFloat()),
                    size = Size(96f, 62f),
                    style = Stroke(width = 1.5f)
                )
            }
        }
    }

    if (battle.battleType == BattleType.TOURNAMENT) {
        drawOval(
            color = Color(0xFFB59A72).copy(alpha = 0.48f),
            topLeft = Offset(180f, 110f),
            size = Size(battle.arenaWidth - 360f, battle.arenaHeight - 220f),
            style = Stroke(width = 24f)
        )
        drawCircle(
            color = CrimsonBanner.copy(alpha = 0.22f),
            radius = 126f,
            center = Offset(battle.arenaWidth / 2f, battle.arenaHeight / 2f)
        )
    } else {
        // War-torn earthen road & mud ruts down center
        drawRect(
            color = Color(0xFF57442B).copy(alpha = 0.22f),
            topLeft = Offset(0f, battle.arenaHeight * 0.43f),
            size = Size(battle.arenaWidth, battle.arenaHeight * 0.14f)
        )
        for (i in 0 until 54) {
            val px = ((i * 239 + 110) % (battle.arenaWidth.toInt() - 160)) + 80f
            val py = ((i * 173 + 90) % (battle.arenaHeight.toInt() - 140)) + 70f
            drawOval(
                color = if (i % 2 == 0) Color(0xFF544129).copy(alpha = 0.28f) else Color(0xFF567940).copy(alpha = 0.28f),
                topLeft = Offset(px - 62f, py - 26f),
                size = Size(124f, 52f)
            )
            if (i % 3 == 0) {
                drawLine(Color(0xFF6B9150).copy(alpha = 0.55f), Offset(px, py), Offset(px - 8f, py - 12f), strokeWidth = 2.2f)
                drawLine(Color(0xFF6B9150).copy(alpha = 0.55f), Offset(px, py), Offset(px + 7f, py - 11f), strokeWidth = 2.2f)
            }
        }
    }

    val gridColor = Color.White.copy(alpha = 0.035f)
    for (x in 0..battle.arenaWidth.toInt() step 200) {
        drawLine(gridColor, Offset(x.toFloat(), 0f), Offset(x.toFloat(), battle.arenaHeight), strokeWidth = 2f)
    }
    for (y in 0..battle.arenaHeight.toInt() step 200) {
        drawLine(gridColor, Offset(0f, y.toFloat()), Offset(battle.arenaWidth, y.toFloat()), strokeWidth = 2f)
    }

    if (battle.isDeploymentPhase) {
        val deployLineY = if (battle.battleType == BattleType.SIEGE_DEFENSE) 400f else battle.arenaHeight * 0.49f
        drawLine(
            color = BurnishedGold.copy(alpha = 0.80f),
            start = Offset(30f, deployLineY),
            end = Offset(battle.arenaWidth - 30f, deployLineY),
            strokeWidth = 4f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        )
    }

    if (battle.hasEscapeZones) {
        val northIsEnemyEscape = battle.battleType != BattleType.SIEGE_DEFENSE
        val northColor = if (northIsEnemyEscape) CrimsonBanner else ForestEmerald
        val southColor = if (northIsEnemyEscape) ForestEmerald else CrimsonBanner
        drawRect(
            color = northColor.copy(alpha = 0.16f),
            topLeft = Offset.Zero,
            size = Size(battle.arenaWidth, 72f)
        )
        drawLine(
            color = northColor.copy(alpha = 0.72f),
            start = Offset(0f, 72f),
            end = Offset(battle.arenaWidth, 72f),
            strokeWidth = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 14f))
        )
        drawRect(
            color = southColor.copy(alpha = 0.16f),
            topLeft = Offset(0f, battle.arenaHeight - 72f),
            size = Size(battle.arenaWidth, 72f)
        )
        drawLine(
            color = southColor.copy(alpha = 0.72f),
            start = Offset(0f, battle.arenaHeight - 72f),
            end = Offset(battle.arenaWidth, battle.arenaHeight - 72f),
            strokeWidth = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 14f))
        )
    }

    drawRect(
        color = BurnishedGold.copy(alpha = 0.55f),
        topLeft = Offset.Zero,
        size = Size(battle.arenaWidth, battle.arenaHeight),
        style = Stroke(width = 6f)
    )
}

fun DrawScope.drawHoldFlagsDetailed(battle: BattleState) {
    battle.holdPoints.forEach { (formation, pos) ->
        val ord = battle.orders[formation]
        val hasUnitsInFormation = battle.units.any { it.isPlayerTeam && it.alive && !it.isHero && it.formation == formation }
        if (!hasUnitsInFormation && !battle.isDeploymentPhase) return@forEach

        val flagColor = when (formation) {
            TroopFormation.INFANTRY -> PaleGold
            TroopFormation.ARCHERS -> ForestEmerald
            TroopFormation.CAVALRY -> AmberTorch
            TroopFormation.HORSE_ARCHERS -> FrostCyan
        }

        if (battle.isDeploymentPhase || ord == FormationOrder.HOLD_POSITION || ord == FormationOrder.SHIELD_WALL) {
            drawCircle(
                color = flagColor.copy(alpha = 0.35f),
                radius = 24f,
                center = Offset(pos.first, pos.second),
                style = Stroke(width = 3f)
            )
            drawLine(
                color = flagColor,
                start = Offset(pos.first, pos.second),
                end = Offset(pos.first, pos.second - 36f),
                strokeWidth = 3.2f
            )
            val pennant = Path().apply {
                moveTo(pos.first, pos.second - 36f)
                lineTo(pos.first + 20f, pos.second - 28f)
                lineTo(pos.first, pos.second - 20f)
                close()
            }
            drawPath(pennant, color = flagColor)
        }

        if (ord == FormationOrder.FLANK_LEFT || ord == FormationOrder.FLANK_RIGHT) {
            val targetFlankX = if (ord == FormationOrder.FLANK_LEFT) 220f else battle.arenaWidth - 220f
            val flankPath = Path().apply {
                moveTo(pos.first, pos.second)
                cubicTo(targetFlankX, pos.second - 90f, targetFlankX, 270f, battle.arenaWidth / 2f + (if (ord == FormationOrder.FLANK_LEFT) -120f else 120f), 255f)
            }
            drawPath(
                flankPath,
                color = flagColor.copy(alpha = 0.72f),
                style = Stroke(width = 4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            )
            drawCircle(color = flagColor, radius = 8f, center = Offset(targetFlankX, 280f))
        }
    }
}

fun DrawScope.drawObstaclesAndSiegeDetailed(
    battle: BattleState,
    atlas: GameSpriteAtlas
) {
    battle.obstacles.forEach { obs ->
        when (obs.kind) {
            ObstacleKind.TREE -> {
                val drawW = (obs.radius * 3.4f).roundToInt()
                val drawH = (drawW * atlas.forestCluster.height.toFloat() / atlas.forestCluster.width).roundToInt()
                drawOval(
                    color = ObsidianNight.copy(alpha = 0.42f),
                    topLeft = Offset(obs.x - drawW * 0.42f, obs.y + drawH * 0.14f),
                    size = Size(drawW * 0.84f, drawH * 0.34f)
                )
                drawImage(
                    image = atlas.forestCluster,
                    dstOffset = IntOffset((obs.x - drawW / 2f).roundToInt(), (obs.y - drawH * 0.65f).roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    filterQuality = FilterQuality.Medium
                )
            }
            ObstacleKind.ROCK -> {
                drawOval(color = ObsidianNight.copy(alpha = 0.48f), topLeft = Offset(obs.x - obs.radius + 3f, obs.y + 5f), size = Size(obs.radius * 2f, obs.radius * 1.3f))
                drawCircle(color = Color(0xFF4A4540), radius = obs.radius, center = Offset(obs.x, obs.y))
                drawCircle(color = Color(0xFF6B645D), radius = obs.radius * 0.78f, center = Offset(obs.x - 3f, obs.y - 3f))
                drawCircle(color = Color(0xFF8C847A).copy(alpha = 0.6f), radius = obs.radius * 0.42f, center = Offset(obs.x - 6f, obs.y - 6f))
            }
            ObstacleKind.CASTLE_WALL -> {
                val left = obs.x - obs.radius
                val top = obs.y - 24f
                val w = obs.radius * 2f
                drawRect(color = ObsidianNight.copy(alpha = 0.5f), topLeft = Offset(left + 4f, top + 8f), size = Size(w, 48f))
                drawRect(color = Color(0xFF6F685F), topLeft = Offset(left, top), size = Size(w, 46f))
                drawRect(color = Color(0xFF8C847A), topLeft = Offset(left, top), size = Size(w, 12f))
                for (mx in 0..2) {
                    drawRect(
                        color = Color(0xFFA29A8E),
                        topLeft = Offset(left + 4f + mx * (w / 3f), top - 4f),
                        size = Size(w / 4f, 10f)
                    )
                }
                drawRect(color = ObsidianNight, topLeft = Offset(left, top), size = Size(w, 46f), style = Stroke(width = 3f))
            }
            else -> {}
        }
    }

    battle.siegeGate?.let { gate ->
        val left = gate.x - gate.width / 2f
        if (!gate.isBreached) {
            drawRect(color = Color(0xFF4E2F1A), topLeft = Offset(left, gate.y - 16f), size = Size(gate.width, 32f))
            drawLine(color = Color(0xFF8A8E94), start = Offset(left + 8f, gate.y - 6f), end = Offset(left + gate.width - 8f, gate.y - 6f), strokeWidth = 4f)
            drawLine(color = Color(0xFF8A8E94), start = Offset(left + 8f, gate.y + 6f), end = Offset(left + gate.width - 8f, gate.y + 6f), strokeWidth = 4f)
            drawLine(color = ObsidianNight, start = Offset(gate.x, gate.y - 16f), end = Offset(gate.x, gate.y + 16f), strokeWidth = 3f)
            drawRect(color = ObsidianNight, topLeft = Offset(left, gate.y - 16f), size = Size(gate.width, 32f), style = Stroke(width = 2.5f))

            val pct = (gate.hp / gate.maxHp).coerceIn(0f, 1f)
            drawRect(color = ObsidianNight, topLeft = Offset(left, gate.y - 30f), size = Size(gate.width, 8f))
            drawRect(color = AmberTorch, topLeft = Offset(left, gate.y - 30f), size = Size(gate.width * pct, 8f))
        } else {
            drawRect(color = Color(0xFF2B1E14).copy(alpha = 0.55f), topLeft = Offset(left, gate.y - 12f), size = Size(gate.width, 24f))
        }
    }
}

private fun spriteForUnit(u: BattleUnit, atlas: GameSpriteAtlas): Pair<ImageBitmap, Float> {
    return when {
        u.isHero && u.isMounted -> atlas.heroWarlord to 86f
        u.isHero -> atlas.greatswordChamp to 72f
        u.formation == TroopFormation.HORSE_ARCHERS -> atlas.horseArcher to 76f
        u.formation == TroopFormation.CAVALRY || u.isMounted -> atlas.cavalryKnight to 80f
        !u.isPlayerTeam && (u.troopId.contains("bandit") || u.troopId.contains("looter") || u.troopId.contains("raider")) ->
            atlas.banditRaider to 60f
        u.isRanged -> atlas.archerBow to 58f
        u.weaponKind == WeaponKind.TWO_HANDED || u.tier >= 5 -> atlas.greatswordChamp to 64f
        else -> atlas.infantrySpear to 60f
    }
}

fun DrawScope.drawBattleUnitsDetailed(
    battle: BattleState,
    atlas: GameSpriteAtlas
) {
    val sorted = battle.units.filter { it.alive }.sortedBy { it.y }
    val wavePhase = battle.elapsedSeconds * 7.5f
    val hitFlashFilter = ColorFilter.tint(Color.White.copy(alpha = 0.72f), BlendMode.SrcAtop)

    for (u in sorted) {
        val (sprite, targetHeight) = spriteForUnit(u, atlas)
        val aspect = sprite.width.toFloat() / sprite.height.coerceAtLeast(1)
        val drawH = targetHeight
        val drawW = targetHeight * aspect

        val speedMag = hypot(u.vx, u.vy)
        val isMoving = speedMag > 8f
        val gallopStride = if (u.isMounted && isMoving) sin(battle.elapsedSeconds * 13f + u.volleyPhaseOffset * 2f) else 0f
        val bobY = if (u.isMounted) abs(gallopStride) * -4.2f else if (isMoving) abs(sin(battle.elapsedSeconds * 11f + u.volleyPhaseOffset)) * -2.8f else 0f

        val swingLunge = if (u.swingAnimTimer > 0f) 7f * sin(u.swingAnimTimer * 18f) else 0f
        val lungeX = cos(u.facingAngle) * swingLunge
        val lungeY = sin(u.facingAngle) * swingLunge

        val teamRingColor = when {
            u.isRouting -> AmberTorch
            battle.battleType == BattleType.TOURNAMENT -> when (u.teamId) {
                0 -> ForestEmerald
                1 -> CrimsonBanner
                2 -> RoyalBlue
                3 -> Color(0xFF9C6ADE)
                else -> BurnishedGold
            }
            u.isPlayerTeam -> ForestEmerald
            else -> CrimsonBanner
        }
        val bannerColor = Color(u.colorHex)

        // 1. Soft Oval Ground Shadow
        val shadowW = drawW * 0.78f
        val shadowH = drawH * 0.24f
        drawOval(
            color = ObsidianNight.copy(alpha = 0.48f),
            topLeft = Offset(u.x - shadowW / 2f, u.y - shadowH * 0.35f),
            size = Size(shadowW, shadowH)
        )

        // 2. Crisp Team / Hero / Commander Selection Ring beneath feet/hooves
        val ringRx = if (u.isMounted) 28f else 19f
        val ringRy = if (u.isMounted) 12f else 8.5f
        if (u.isHero || u.isCompanion || u.isCommanderLord) {
            val haloColor = if (u.isCommanderLord) CrimsonBanner else BurnishedGold
            val strokeColor = if (u.isCommanderLord) AmberTorch else PaleGold
            drawOval(
                color = haloColor.copy(alpha = 0.35f),
                topLeft = Offset(u.x - ringRx - 4f, u.y - ringRy - 2f),
                size = Size((ringRx + 4f) * 2f, (ringRy + 2f) * 2f)
            )
            drawOval(
                color = strokeColor,
                topLeft = Offset(u.x - ringRx - 4f, u.y - ringRy - 2f),
                size = Size((ringRx + 4f) * 2f, (ringRy + 2f) * 2f),
                style = Stroke(width = 2.6f)
            )
        } else {
            drawOval(
                color = teamRingColor.copy(alpha = 0.22f),
                topLeft = Offset(u.x - ringRx, u.y - ringRy),
                size = Size(ringRx * 2f, ringRy * 2f)
            )
            drawOval(
                color = teamRingColor.copy(alpha = 0.88f),
                topLeft = Offset(u.x - ringRx, u.y - ringRy),
                size = Size(ringRx * 2f, ringRy * 2f),
                style = Stroke(width = 2.0f)
            )
        }

        // Galloping hoof dust puffs
        if (u.isMounted && speedMag > 55f) {
            val dustX = u.x - cos(u.facingAngle) * 22f
            val dustY = u.y + 3f
            drawCircle(Color(0xFFA8987A).copy(alpha = 0.25f), radius = 7f, center = Offset(dustX, dustY))
            drawCircle(Color(0xFFA8987A).copy(alpha = 0.16f), radius = 10f, center = Offset(dustX - cos(u.facingAngle) * 10f, dustY - 2f))
        }

        // 3. HD 2D Painted Sprite (flipped left/right based on facingAngle so 2.5D horses/soldiers stay upright!)
        val faceRight = cos(u.facingAngle) >= 0f
        val tiltDeg = if (u.isMounted && isMoving) gallopStride * 2.8f else if (u.swingAnimTimer > 0f) (if (faceRight) 6f else -6f) else 0f
        val anchorX = u.x + lungeX
        val anchorY = u.y + bobY + lungeY

        withTransform({
            translate(left = anchorX, top = anchorY - drawH * 0.44f)
            if (tiltDeg != 0f) rotate(degrees = tiltDeg, pivot = Offset.Zero)
            if (!faceRight) scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawImage(
                image = sprite,
                dstOffset = IntOffset((-drawW / 2f).roundToInt(), (-drawH / 2f).roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                filterQuality = FilterQuality.Medium,
                colorFilter = if (u.hitFlashTimer > 0f) hitFlashFilter else null
            )
        }

        // 4. Blocking Shield Aura
        if (u.isBlocking) {
            drawCircle(
                color = FrostCyan.copy(alpha = 0.36f),
                radius = if (u.isMounted) 32f else 24f,
                center = Offset(anchorX, anchorY - drawH * 0.40f),
                style = Stroke(width = 3.2f)
            )
        }

        // 5. Melee Slash Arc Effect
        val usingBow = u.isRanged && (u.maxAmmo <= 0 || u.ammo > 0)
        if (u.swingAnimTimer > 0f && !usingBow) {
            val cy = anchorY - drawH * 0.42f
            val reach = if (u.weaponKind == WeaponKind.POLEARM) 48f else 36f
            val a1 = u.facingAngle - if (u.weaponKind == WeaponKind.POLEARM) 0.30f else 0.80f
            val a2 = u.facingAngle + if (u.weaponKind == WeaponKind.POLEARM) 0.30f else 0.80f
            val slashPath = Path().apply {
                moveTo(anchorX + cos(a1) * 20f, cy + sin(a1) * 20f)
                lineTo(anchorX + cos(u.facingAngle) * reach, cy + sin(u.facingAngle) * reach)
                lineTo(anchorX + cos(a2) * 20f, cy + sin(a2) * 20f)
            }
            drawPath(slashPath, color = PaleGold.copy(alpha = 0.88f), style = Stroke(width = 4.2f))
        }

        // 6. Fluttering Clan / Warchief Heraldic Banner
        if (u.isHero || u.isCompanion || u.isCommanderLord) {
            val poleX = anchorX - 10f
            val poleTop = anchorY - drawH * 0.98f
            val flutter = sin(wavePhase + u.x * 0.05f) * 3f
            drawLine(color = BurnishedGold, start = Offset(poleX, anchorY - drawH * 0.42f), end = Offset(poleX, poleTop), strokeWidth = 2.2f)
            val bannerPath = Path().apply {
                moveTo(poleX, poleTop)
                lineTo(poleX + 18f, poleTop + 5f + flutter)
                lineTo(poleX, poleTop + 12f)
                close()
            }
            val secPath = Path().apply {
                moveTo(poleX, poleTop + 6f)
                lineTo(poleX + 18f, poleTop + 5f + flutter)
                lineTo(poleX, poleTop + 12f)
                close()
            }
            drawPath(bannerPath, color = bannerColor)
            drawPath(secPath, color = Color(u.secondaryColorHex))
            drawPath(bannerPath, color = PaleGold, style = Stroke(width = 1.2f))
        }

        // 7. Clean HP Bar above injured units
        if (u.hp < u.maxHp) {
            val bw = if (u.isMounted) 38f else 28f
            val pct = (u.hp / u.maxHp).coerceIn(0f, 1f)
            val barY = anchorY - drawH * 0.94f - 6f
            drawRect(color = ObsidianNight, topLeft = Offset(anchorX - bw / 2f, barY), size = Size(bw, 4.5f))
            drawRect(
                color = if (u.isPlayerTeam) ForestEmerald else CrimsonBanner,
                topLeft = Offset(anchorX - bw / 2f, barY),
                size = Size(bw * pct, 4.5f)
            )
        }
    }
}

fun DrawScope.drawBattleProjectilesDetailed(projectiles: List<BattleProjectile>) {
    projectiles.forEach { p ->
        val groundAlpha = (0.38f - p.zHeight * 0.004f).coerceIn(0.12f, 0.38f)
        drawOval(
            color = ObsidianNight.copy(alpha = groundAlpha),
            topLeft = Offset(p.x - 6f, p.y - 2f),
            size = Size(12f, 4.5f)
        )

        val ay = p.y - p.zHeight
        val ang = atan2(p.vy - p.vz * 0.55f, p.vx)
        val tailX = p.x - cos(ang) * 18f
        val tailY = ay - sin(ang) * 18f

        drawLine(
            color = if (p.isPlayerTeam) PaleGold else Color(0xFFFF8E78),
            start = Offset(tailX, tailY),
            end = Offset(p.x, ay),
            strokeWidth = 2.8f,
            cap = StrokeCap.Round
        )
        drawCircle(color = WarmParchment.copy(alpha = 0.9f), radius = 2.2f, center = Offset(tailX, tailY))
        drawCircle(color = Color.White, radius = 2.2f, center = Offset(p.x, ay))
    }
}

fun DrawScope.drawBattleParticlesAndPops(
    particles: List<BattleParticle>,
    damagePops: List<DamagePop>,
    textMeasurer: TextMeasurer
) {
    particles.forEach { pt ->
        val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
        drawCircle(
            color = Color(pt.colorHex).copy(alpha = alpha),
            radius = pt.radius,
            center = Offset(pt.x, pt.y)
        )
    }
    damagePops.forEach { dp ->
        val alpha = (dp.life / 0.85f).coerceIn(0f, 1f)
        val measured = textMeasurer.measure(
            text = dp.text,
            style = TextStyle(
                color = Color(dp.colorHex).copy(alpha = alpha),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
        )
        drawText(measured, topLeft = Offset(dp.x - measured.size.width / 2f, dp.y))
    }
}
