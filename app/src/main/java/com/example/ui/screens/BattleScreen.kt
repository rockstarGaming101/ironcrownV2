package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SoundManager
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.*
import kotlin.random.Random

@Composable
fun BattleScreen(
    battle: BattleState,
    lastResult: BattleResult?,
    onJoystickMove: (Float, Float) -> Unit,
    onAttack: () -> Unit,
    onPowerStrike: () -> Unit,
    onSetBlocking: (Boolean) -> Unit,
    onRally: () -> Unit,
    onSelectFormation: (FormationSelection) -> Unit,
    onIssueOrder: (FormationOrder) -> Unit,
    onTapBattlefield: (Float, Float) -> Unit,
    onApplyPreset: (TacticalPreset) -> Unit,
    onBeginBattle: () -> Unit,
    onSkipDeployment: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleSpeed: () -> Unit,
    onToggleOverview: () -> Unit,
    onRetreat: () -> Unit,
    onDismissResult: () -> Unit
) {
    BackHandler {
        if (!battle.isFinished) {
            SoundManager.playUiClick()
            onRetreat()
        }
    }

    var canvasSize by remember { mutableStateOf(IntSize(1080, 900)) }
    var userZoom by remember { mutableFloatStateOf(battle.arenaZoom.coerceIn(0.45f, 3.6f)) }
    var overviewPan by remember { mutableStateOf(Offset.Zero) }
    val hero = battle.heroUnit
    val textMeasurer = rememberTextMeasurer()
    val spriteAtlas = rememberGameSpriteAtlas()

    val followHeroCamera = !battle.tacticalOverview &&
        !battle.isDeploymentPhase &&
        battle.battleType != BattleType.TOURNAMENT &&
        hero != null

    LaunchedEffect(battle.tacticalOverview, battle.isDeploymentPhase) {
        if (followHeroCamera) {
            overviewPan = Offset.Zero
        }
    }

    val latestBattle by rememberUpdatedState(battle)
    val latestFollowHero by rememberUpdatedState(followHeroCamera)
    val latestHero by rememberUpdatedState(hero)
    val latestOnTap by rememberUpdatedState(onTapBattlefield)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Top Status + Pause + Battle Controls Strip
            Surface(
                color = ForgedIron,
                border = BorderStroke(1.dp, IronBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val pCount = battle.playerAliveCount
                    val eCount = battle.enemyAliveCount
                    val total = (pCount + eCount).coerceAtLeast(1)
                    val pRes = battle.playerReserveQueue.size
                    val eRes = battle.enemyReserveQueue.size

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Left: Compact Allies/Foes Balance & Hero HP
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    if (pRes > 0) "Allies $pCount+$pRes" else "Allies $pCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForestEmerald,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(CrimsonBanner)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(pCount.toFloat() / total)
                                            .background(ForestEmerald)
                                    )
                                }
                                Text(
                                    if (eRes > 0) "$eCount+$eRes Foes" else "$eCount Foes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonBanner,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            if (hero != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "HP ${hero.hp.toInt()}/${hero.maxHp.toInt()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarmParchment,
                                        fontSize = 10.sp
                                    )
                                    LinearProgressIndicator(
                                        progress = { (hero.hp / hero.maxHp).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = if (hero.alive) CrimsonBanner else AshGrey,
                                        trackColor = ObsidianNight
                                    )
                                    if (hero.maxAmmo > 0) {
                                        Text(
                                            "Arrows ${hero.ammo}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hero.ammo > 0) PaleGold else CrimsonBanner,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                    if (battle.rallyActiveTimer > 0f) {
                                        Text("RALLY!", style = MaterialTheme.typography.labelSmall, color = BurnishedGold, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                }
                            }
                        }

                        // Right: Pause, Overview, Speed, Retreat
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (battle.isDeploymentPhase) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = BurnishedGold.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, BurnishedGold)
                                ) {
                                    Text(
                                        "SETUP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGold,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (battle.isPaused) BurnishedGold else SmokedBronze,
                                    border = BorderStroke(1.dp, if (battle.isPaused) PaleGold else IronBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onTogglePause() }
                                        .testTag("battle_pause_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            if (battle.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                            contentDescription = if (battle.isPaused) "Resume Battle" else "Pause Battle",
                                            tint = if (battle.isPaused) ObsidianNight else PaleGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            if (battle.isPaused) "Play" else "Pause",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (battle.isPaused) ObsidianNight else PaleGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (battle.tacticalOverview) RoyalBlue else SmokedBronze,
                                    border = BorderStroke(1.dp, IronBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            SoundManager.playUiClick()
                                            overviewPan = Offset.Zero
                                            onToggleOverview()
                                        }
                                        .testTag("toggle_overview_button")
                                ) {
                                    Text(
                                        if (battle.tacticalOverview) "Hero" else "Map",
                                        color = FrostCyan,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SmokedBronze,
                                    border = BorderStroke(1.dp, IronBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            SoundManager.playUiClick()
                                            onToggleSpeed()
                                        }
                                ) {
                                    Text(
                                        "${battle.battleSpeed}x",
                                        color = BurnishedGold,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ObsidianNight.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, CrimsonBanner.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        SoundManager.playUiClick()
                                        onRetreat()
                                    }
                                    .testTag("retreat_battle_button")
                            ) {
                                Text(
                                    "Flee",
                                    color = CrimsonBanner,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Always-Visible 2-Row Top Tactics Bar (Never covers the screen, works in Setup + Live Battle + Pause!)
            if (battle.battleType != BattleType.TOURNAMENT) {
                var activePreset by remember(battle.enemyName, battle.battleType) { mutableStateOf<TacticalPreset?>(null) }
                val currentOrderForSelected = when (battle.selectedFormation) {
                    FormationSelection.ALL -> battle.orders[TroopFormation.INFANTRY]
                    FormationSelection.INFANTRY -> battle.orders[TroopFormation.INFANTRY]
                    FormationSelection.ARCHERS -> battle.orders[TroopFormation.ARCHERS]
                    FormationSelection.CAVALRY -> battle.orders[TroopFormation.CAVALRY]
                    FormationSelection.HORSE_ARCHERS -> battle.orders[TroopFormation.HORSE_ARCHERS]
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SmokedBronze.copy(alpha = 0.96f))
                        .border(0.5.dp, IronBorder)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    // Row 1: All 7 Combat & Flank Orders fit cleanly across 7 columns
                    val orderCols = listOf(
                        FormationOrder.CHARGE to "Engage",
                        FormationOrder.FOLLOW_ME to "Follow",
                        FormationOrder.HOLD_POSITION to "Hold",
                        FormationOrder.SHIELD_WALL to "Wall",
                        FormationOrder.SKIRMISH to "Skirm",
                        FormationOrder.FLANK_LEFT to "Flk L",
                        FormationOrder.FLANK_RIGHT to "Flk R"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        orderCols.forEach { (ord, shortLabel) ->
                            val activeOrder = currentOrderForSelected == ord
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (activeOrder) BurnishedGold else WornLeather,
                                border = BorderStroke(1.dp, if (activeOrder) PaleGold else IronBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(5.dp))
                                    .clickable {
                                        activePreset = null
                                        SoundManager.playOrderDrum()
                                        onIssueOrder(ord)
                                    }
                                    .testTag("order_${ord.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = if (activeOrder) ObsidianNight else WarmParchment,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Row 2: 5 Formations (left) + 4 Army Tactics Presets (right) in 2 balanced sections
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val formationCols = listOf(
                            Triple(FormationSelection.ALL, "All", 0.78f),
                            Triple(FormationSelection.INFANTRY, "Inf", 0.78f),
                            Triple(FormationSelection.ARCHERS, "Bow", 0.86f),
                            Triple(FormationSelection.CAVALRY, "Cav", 0.86f),
                            Triple(FormationSelection.HORSE_ARCHERS, "H.A", 0.86f)
                        )
                        formationCols.forEach { (sel, label, wt) ->
                            val active = sel == battle.selectedFormation
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (active) RoyalBlue else ObsidianNight.copy(alpha = 0.76f),
                                border = BorderStroke(1.dp, if (active) PaleGold else IronBorder),
                                modifier = Modifier
                                    .weight(wt)
                                    .clip(RoundedCornerShape(5.dp))
                                    .clickable {
                                        SoundManager.playUiClick()
                                        onSelectFormation(sel)
                                    }
                                    .testTag("formation_select_${sel.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = if (active) PaleGold else AgedScroll,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(BurnishedGold.copy(alpha = 0.55f))
                        )

                        val presetCols = listOf(
                            Triple(TacticalPreset.BALANCED, "Line", 0.92f),
                            Triple(TacticalPreset.HORSE_ARCHER_FLANK, "HA Flk", 1.15f),
                            Triple(TacticalPreset.HAMMER_AND_ANVIL, "Hammer", 1.22f),
                            Triple(TacticalPreset.SHIELD_FORTRESS, "Square", 1.15f)
                        )
                        presetCols.forEach { (preset, label, wt) ->
                            val isSelected = activePreset == preset
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (isSelected) ForestEmerald else ObsidianNight.copy(alpha = 0.82f),
                                border = BorderStroke(1.dp, if (isSelected) PaleGold else BurnishedGold.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .weight(wt)
                                    .clip(RoundedCornerShape(5.dp))
                                    .clickable {
                                        activePreset = preset
                                        SoundManager.playOrderDrum()
                                        onApplyPreset(preset)
                                    }
                                    .testTag("tactic_preset_${preset.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.5.sp,
                                        color = if (isSelected) PaleGold else BurnishedGold,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main 2D Tactical Arena Canvas with Pinch-to-Zoom + Overview Pan + Hero Camera
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF2B3A24))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(14f)
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                var totalPan = Offset.Zero
                                var wasMultiTouch = false
                                var movedPastSlop = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount == 0) break
                                    if (pressedCount > 1) {
                                        wasMultiTouch = true
                                        val gestureZoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        val oldZ = userZoom
                                        val newZ = (oldZ * gestureZoom).coerceIn(0.45f, 3.6f)
                                        userZoom = newZ
                                        if (!latestFollowHero) {
                                            val factor = newZ / oldZ
                                            val viewCenter = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                                            overviewPan = (overviewPan * factor) + pan + (centroid - viewCenter) * (1f - factor)
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        val change = event.changes.first()
                                        val delta = change.positionChange()
                                        totalPan += delta
                                        if (totalPan.getDistance() > touchSlop) {
                                            movedPastSlop = true
                                        }
                                        if (movedPastSlop && !wasMultiTouch && !latestFollowHero) {
                                            overviewPan += delta
                                            change.consume()
                                        }
                                    }
                                }

                                if (!wasMultiTouch && !movedPastSlop) {
                                    val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                    val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                    val (scale, ox, oy) = computeBattleViewport(
                                        latestBattle, w, h, latestFollowHero, latestHero, userZoom, overviewPan
                                    )
                                    val ax = (downPos.x - ox) / scale
                                    val ay = (downPos.y - oy) / scale
                                    SoundManager.playUiClick()
                                    latestOnTap(ax, ay)
                                }
                            }
                        }
                ) {
                    val (scale, offsetX, offsetY) = computeBattleViewport(
                        battle, size.width, size.height, followHeroCamera, hero, userZoom, overviewPan
                    )
                    val shakeAmp = if (battle.screenShakeTimer > 0f) (battle.screenShakeTimer * 28f).coerceAtMost(9f) else 0f
                    val shakeX = if (shakeAmp > 0f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f
                    val shakeY = if (shakeAmp > 0f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f

                    withTransform({
                        translate(left = offsetX + shakeX, top = offsetY + shakeY)
                        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                    }) {
                        drawBattleGroundDetailed(battle)
                        drawHoldFlagsDetailed(battle)
                        drawObstaclesAndSiegeDetailed(battle, spriteAtlas)
                        drawBattleUnitsDetailed(battle, spriteAtlas)
                        drawBattleProjectilesDetailed(battle.projectiles)
                        drawBattleParticlesAndPops(battle.particles, battle.damagePops, textMeasurer)
                    }
                }

                // Battle Zoom Controls Pill (Top-Left of Arena)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ObsidianNight.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, IronBorder),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                SoundManager.playUiClick()
                                userZoom = (userZoom / 1.22f).coerceIn(0.45f, 3.6f)
                            },
                            modifier = Modifier.size(44.dp).testTag("battle_zoom_out_button")
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom Out Battlefield", tint = PaleGold)
                        }
                        Text(
                            text = "${"%.1f".format(userZoom)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = WarmParchment,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    SoundManager.playUiClick()
                                    userZoom = 1.0f
                                    overviewPan = Offset.Zero
                                }
                                .padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = {
                                SoundManager.playUiClick()
                                userZoom = (userZoom * 1.22f).coerceIn(0.45f, 3.6f)
                            },
                            modifier = Modifier.size(44.dp).testTag("battle_zoom_in_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom In Battlefield", tint = PaleGold)
                        }
                    }
                }

                // Tactical Pause Floating Indicator Banner (Center-Top of Arena)
                if (!battle.isDeploymentPhase && battle.isPaused) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianNight.copy(alpha = 0.90f),
                        border = BorderStroke(1.5.dp, BurnishedGold),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clickable { onTogglePause() }
                            .testTag("battle_paused_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.PauseCircle, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                            Text(
                                "TACTICAL PAUSE — Tap orders or field, tap to Resume",
                                style = MaterialTheme.typography.labelSmall,
                                color = PaleGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Safe Retreat Zone Banner when Hero steps into Allied Escape Zone
                if (!battle.isDeploymentPhase && !battle.isFinished && battle.playerInEscapeZone) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ForestEmerald.copy(alpha = 0.92f),
                        border = BorderStroke(1.5.dp, PaleGold),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (battle.isPaused) 52.dp else 10.dp)
                            .clickable {
                                SoundManager.playUiClick()
                                onRetreat()
                            }
                            .testTag("escape_zone_withdraw_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, tint = PaleGold, modifier = Modifier.size(16.dp))
                            Text(
                                "IN RETREAT ZONE — Tap to Withdraw Safely",
                                style = MaterialTheme.typography.labelSmall,
                                color = PaleGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Kill Feed Overlay (Top-Right)
                if (battle.killFeed.isNotEmpty() && !battle.isPaused) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(ObsidianNight.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        battle.killFeed.take(3).forEach { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = PaleGold)
                        }
                    }
                }

                if (battle.isDeploymentPhase) {
                    // Slim Pre-Battle Tactical Deployment Bar (doesn't cover the battlefield!)
                    Surface(
                        color = ForgedIron.copy(alpha = 0.94f),
                        border = BorderStroke(1.5.dp, BurnishedGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("deployment_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Tap the battlefield to place the selected formation, or choose Orders/Tactics above.",
                                style = MaterialTheme.typography.labelSmall,
                                color = PaleGold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        SoundManager.playUiClick()
                                        onSkipDeployment()
                                    },
                                    modifier = Modifier.weight(0.9f).height(44.dp).testTag("skip_deployment_button"),
                                    border = BorderStroke(1.dp, AgedScroll)
                                ) {
                                    Text("Skip Setup", color = AgedScroll, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = {
                                        SoundManager.playWarHorn()
                                        onBeginBattle()
                                    },
                                    modifier = Modifier.weight(1.3f).height(44.dp).testTag("begin_battle_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CrimsonBanner,
                                        contentColor = PaleGold
                                    )
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Begin Battle!", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    // Virtual Thumbstick (Bottom-Left) + Combat Controls (Bottom-Right)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        VirtualJoystick(
                            onMove = onJoystickMove,
                            modifier = Modifier.testTag("battle_joystick")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            val rallyReady = battle.rallyCooldown <= 0f
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (rallyReady) AmberTorch.copy(alpha = 0.9f) else SmokedBronze.copy(alpha = 0.8f))
                                    .border(2.dp, if (rallyReady) PaleGold else IronBorder, CircleShape)
                                    .clickable(enabled = rallyReady) { onRally() }
                                    .testTag("battle_rally_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (rallyReady) {
                                    Icon(Icons.Default.Campaign, contentDescription = "Rally Horn", tint = ObsidianNight)
                                } else {
                                    Text("${battle.rallyCooldown.toInt()}s", style = MaterialTheme.typography.labelMedium, color = AgedScroll)
                                }
                            }

                            val specialReady = battle.heroSpecialCooldown <= 0f
                            val isBowReady = hero?.isRanged == true && hero.ammo > 0
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(if (specialReady) BurnishedGold.copy(alpha = 0.94f) else SmokedBronze.copy(alpha = 0.8f))
                                    .border(2.dp, if (specialReady) PaleGold else IronBorder, CircleShape)
                                    .clickable(enabled = specialReady) { onPowerStrike() }
                                    .testTag("battle_special_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (specialReady) {
                                    Text(
                                        if (isBowReady) "PIERCE" else "SHOVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ObsidianNight,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                } else {
                                    Text("${battle.heroSpecialCooldown.toInt()}s", style = MaterialTheme.typography.labelMedium, color = AgedScroll)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(if (battle.heroBlocking) RoyalBlue else SmokedBronze.copy(alpha = 0.88f))
                                    .border(2.dp, if (battle.heroBlocking) PaleGold else IronBorder, CircleShape)
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown()
                                            onSetBlocking(true)
                                            do {
                                                val event = awaitPointerEvent()
                                            } while (event.changes.any { it.pressed })
                                            onSetBlocking(false)
                                        }
                                    }
                                    .testTag("battle_block_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = "Block with Shield", tint = WarmParchment)
                            }

                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(CircleShape)
                                    .background(CrimsonBanner.copy(alpha = 0.94f))
                                    .border(2.5.dp, BurnishedGold, CircleShape)
                                    .clickable { onAttack() }
                                    .testTag("battle_attack_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (isBowReady) "SHOOT" else "STRIKE",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PaleGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (lastResult != null) {
            BattleResultDialog(result = lastResult, onContinue = {
                SoundManager.playUiClick()
                onDismissResult()
            })
        }
    }
}

private fun computeBattleViewport(
    battle: BattleState,
    viewW: Float,
    viewH: Float,
    followHero: Boolean,
    hero: BattleUnit?,
    userZoom: Float,
    overviewPan: Offset
): Triple<Float, Float, Float> {
    val fitScale = min(viewW / battle.arenaWidth, viewH / battle.arenaHeight).coerceAtLeast(0.1f)
    if (!followHero || hero == null) {
        val scale = (fitScale * userZoom.coerceIn(0.45f, 3.6f)).coerceAtLeast(0.15f)
        val ox = (viewW - battle.arenaWidth * scale) / 2f + overviewPan.x
        val oy = (viewH - battle.arenaHeight * scale) / 2f + overviewPan.y
        return Triple(scale, ox, oy)
    }
    // Wide tactical follow-hero framing: shows ~1350 world units across at 1.0x zoom instead of hyper-cropping
    val baseFollowScale = max(fitScale * 1.72f, min(viewW / 1420f, viewH / 980f))
    val zoomScale = (baseFollowScale * userZoom.coerceIn(0.45f, 3.6f)).coerceAtLeast(fitScale * 0.72f)
    val worldSpanW = viewW / zoomScale
    val worldSpanH = viewH / zoomScale
    val camLeft = (hero.x - worldSpanW / 2f).coerceIn(0f, (battle.arenaWidth - worldSpanW).coerceAtLeast(0f))
    val camTop = (hero.y - worldSpanH / 2f).coerceIn(0f, (battle.arenaHeight - worldSpanH).coerceAtLeast(0f))
    val ox = if (worldSpanW > battle.arenaWidth) (viewW - battle.arenaWidth * zoomScale) / 2f else -camLeft * zoomScale
    val oy = if (worldSpanH > battle.arenaHeight) (viewH - battle.arenaHeight * zoomScale) / 2f else -camTop * zoomScale
    return Triple(zoomScale, ox, oy)
}

@Composable
private fun VirtualJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadius = 46f

    Box(
        modifier = modifier
            .size(112.dp)
            .clip(CircleShape)
            .background(ObsidianNight.copy(alpha = 0.45f))
            .border(2.dp, BurnishedGold.copy(alpha = 0.65f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    }
                ) { change, dragAmount ->
                    change.consume()
                    val next = knobOffset + dragAmount
                    val mag = hypot(next.x, next.y)
                    val clamped = if (mag > maxRadius) {
                        Offset(next.x / mag * maxRadius, next.y / mag * maxRadius)
                    } else next
                    knobOffset = clamped
                    onMove(clamped.x / maxRadius, clamped.y / maxRadius)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(44.dp)
                .clip(CircleShape)
                .background(BurnishedGold.copy(alpha = 0.85f))
                .border(1.5.dp, PaleGold, CircleShape)
        )
    }
}
