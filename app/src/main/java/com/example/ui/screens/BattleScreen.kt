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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.audio.SoundManager
import com.example.model.*
import com.example.ui.components.TacticalStrategyMap2D
import com.example.ui.render3d.BattleGLSurfaceView
import com.example.ui.render3d.BattleRenderSnapshot
import com.example.ui.render3d.WorldMath
import com.example.ui.theme.*
import kotlin.math.*
import kotlin.random.Random

private val BATTLE_ORDER_COLS = listOf(
    FormationOrder.CHARGE to "Engage",
    FormationOrder.FOLLOW_ME to "Follow",
    FormationOrder.HOLD_POSITION to "Hold",
    FormationOrder.SHIELD_WALL to "Wall",
    FormationOrder.SKIRMISH to "Skirm",
    FormationOrder.FLANK_LEFT to "Flk L",
    FormationOrder.FLANK_RIGHT to "Flk R"
)

private val BATTLE_FORMATION_COLS = listOf(
    Triple(FormationSelection.ALL, "All", 0.78f),
    Triple(FormationSelection.INFANTRY, "Inf", 0.78f),
    Triple(FormationSelection.ARCHERS, "Bow", 0.86f),
    Triple(FormationSelection.CAVALRY, "Cav", 0.86f),
    Triple(FormationSelection.HORSE_ARCHERS, "H.A", 0.86f)
)

private val BATTLE_PRESET_COLS = listOf(
    Triple(TacticalPreset.BALANCED, "Line", 0.92f),
    Triple(TacticalPreset.HORSE_ARCHER_FLANK, "HA Flk", 1.15f),
    Triple(TacticalPreset.HAMMER_AND_ANVIL, "Hammer", 1.22f),
    Triple(TacticalPreset.SHIELD_FORTRESS, "Square", 1.15f)
)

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
    onDismissResult: () -> Unit,
    onAimAngleChange: (Float?) -> Unit = {}
) {
    BackHandler {
        if (!battle.isFinished) {
            SoundManager.playUiClick()
            onRetreat()
        }
    }

    var canvasSize by remember { mutableStateOf(IntSize(2400, 1080)) }
    var userZoom by remember(battle.battleType, battle.arenaWidth) { mutableFloatStateOf(1.0f) }
    val latestUserZoom by rememberUpdatedState(userZoom)
    var overviewTarget by remember(battle.battleType, battle.arenaWidth, battle.arenaHeight) {
        mutableStateOf(Offset(battle.arenaWidth * 0.5f, battle.arenaHeight * 0.5f))
    }
    val hero = battle.heroUnit
    var showTacticalMap2D by remember(battle.battleType, battle.enemyName) { mutableStateOf(false) }
    var camYawRad by remember(battle.battleType) {
        // Classic Age of Empires II: DE 45-degree diagonal isometric orientation
        mutableFloatStateOf((PI / 4.0).toFloat())
    }

    val followHeroCamera = battle.battleType == BattleType.TOURNAMENT && hero != null

    val textMeasurer = rememberTextMeasurer()
    val damageTextCache = remember { HashMap<String, TextLayoutResult>(32) }

    LaunchedEffect(battle.battleType, battle.isDeploymentPhase) {
        val curHero = hero
        if (followHeroCamera) {
            if (curHero != null) {
                overviewTarget = Offset(curHero.x, curHero.y)
            }
            val f = curHero?.facingAngle ?: 0f
            camYawRad = atan2(-cos(f), -sin(f))
            userZoom = userZoom.coerceIn(0.65f, 1.65f)
        } else {
            if (curHero != null) {
                overviewTarget = Offset(curHero.x, curHero.y)
            } else {
                overviewTarget = Offset(battle.arenaWidth * 0.5f, battle.arenaHeight * 0.5f)
            }
            camYawRad = (PI / 4.0).toFloat()
            userZoom = userZoom.coerceIn(0.42f, 2.4f)
        }
    }

    LaunchedEffect(followHeroCamera, camYawRad) {
        if (followHeroCamera) {
            onAimAngleChange(atan2(-cos(camYawRad), -sin(camYawRad)))
        } else {
            onAimAngleChange(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onAimAngleChange(null) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var glSurfaceRef by remember { mutableStateOf<BattleGLSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, glSurfaceRef, showTacticalMap2D) {
        val view = glSurfaceRef
        if (showTacticalMap2D) {
            view?.onPause()
        } else {
            view?.onResume()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!showTacticalMap2D) view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val scratchView = remember { FloatArray(16) }
    val scratchProj = remember { FloatArray(16) }
    val scratchVp = remember { FloatArray(16) }
    val scratchInvVp = remember { FloatArray(16) }
    val scratchCam = remember { FloatArray(3) }
    val projIn = remember { FloatArray(4) }
    val projOut = remember { FloatArray(4) }
    val projScreen = remember { FloatArray(2) }

    val latestBattle by rememberUpdatedState(battle)
    val latestFollowHero by rememberUpdatedState(followHeroCamera)
    val latestHero by rememberUpdatedState(hero)
    val latestOverviewTarget by rememberUpdatedState(overviewTarget)
    val latestCamYaw by rememberUpdatedState(camYawRad)
    val latestOnTap by rememberUpdatedState(onTapBattlefield)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Landscape Top Status + Pause + Battle Controls Strip
            Surface(
                color = ForgedIron.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, IronBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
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
                                        Text("Rally!", style = MaterialTheme.typography.labelSmall, color = BurnishedGold, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                    if (battle.battleType == BattleType.FIELD_BATTLE || battle.battleType == BattleType.BANDIT_AMBUSH) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = ObsidianNight.copy(alpha = 0.65f),
                                            border = BorderStroke(0.8.dp, PaleGold.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                battle.biome.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AgedScroll,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Right: Pause/Resume, 3D <-> 2D Tactical Map Switch, 3D Cam, Speed, Retreat
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (battle.isDeploymentPhase) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = BurnishedGold.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, BurnishedGold)
                                ) {
                                    Text(
                                        "Setup",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGold,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                                    )
                                }
                            } else if (battle.battleType != BattleType.TOURNAMENT) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (battle.isPaused) BurnishedGold else SmokedBronze,
                                    border = BorderStroke(1.2.dp, if (battle.isPaused) PaleGold else BurnishedGold.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            SoundManager.playUiClick()
                                            onTogglePause()
                                        }
                                        .testTag("battle_pause_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            if (battle.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                            contentDescription = if (battle.isPaused) "Resume Battle" else "Pause Battle",
                                            tint = if (battle.isPaused) ObsidianNight else PaleGold,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            if (battle.isPaused) "Resume" else "Pause",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (battle.isPaused) ObsidianNight else PaleGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (showTacticalMap2D) ForestEmerald else RoyalBlue,
                                border = BorderStroke(1.2.dp, PaleGold.copy(alpha = 0.85f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        SoundManager.playTabSwitch()
                                        showTacticalMap2D = !showTacticalMap2D
                                    }
                                    .testTag("toggle_tactical_map_2d_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        if (showTacticalMap2D) Icons.Default.ViewInAr else Icons.Default.Map,
                                        contentDescription = if (showTacticalMap2D) "Switch to 3D Battle" else "Switch to 2D Strategy Map",
                                        tint = PaleGold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        if (showTacticalMap2D) "3D View" else "2D Map",
                                        color = PaleGold,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            // Camera mode is locked by battle type: Arena duels = over-the-shoulder, all other battles = isometric
                            if (!battle.isDeploymentPhase) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SmokedBronze,
                                    border = BorderStroke(1.dp, IronBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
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
                                    .minimumInteractiveComponentSize()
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
                    battle.siegeGate?.let { gate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (gate.anyWallAccess) CrimsonBanner.copy(alpha = 0.85f) else BurnishedGold.copy(alpha = 0.25f),
                                border = BorderStroke(0.8.dp, if (gate.anyWallAccess) PaleGold else BurnishedGold)
                            ) {
                                Text(
                                    gate.phaseLabel,
                                    color = if (gate.anyWallAccess) WarmParchment else PaleGold,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Text(
                                if (gate.isBreached) "Gate breached" else "Gate ${(gate.hp / gate.maxHp * 100f).toInt()}%",
                                color = if (gate.isBreached) CrimsonBanner else PaleGold,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                if (!gate.ramAlive) "Ram LOST"
                                else if (gate.ramDocked) "Ram SLAMMING"
                                else "Ram ${(gate.batteringRamProgress * 100f).toInt()}%",
                                color = if (gate.ramDocked) BurnishedGold else if (gate.ramAlive) AgedScroll else CrimsonBanner,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                            Text(
                                if (gate.leftTowerHp <= 0f) "W-Twr LOST"
                                else if (gate.leftTowerDeployed) "W-Twr UP"
                                else "W-Twr ${(gate.leftTowerProgress * 100f).toInt()}%",
                                color = if (gate.leftTowerDeployed) ForestEmerald else if (gate.leftTowerHp > 0f) AgedScroll else CrimsonBanner,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                            Text(
                                if (gate.rightTowerHp <= 0f) "E-Twr LOST"
                                else if (gate.rightTowerDeployed) "E-Twr UP"
                                else "E-Twr ${(gate.rightTowerProgress * 100f).toInt()}%",
                                color = if (gate.rightTowerDeployed) ForestEmerald else if (gate.rightTowerHp > 0f) AgedScroll else CrimsonBanner,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                            Spacer(Modifier.weight(1f))
                            val kPct = (((gate.keepCaptureProgress + 1f) * 0.5f) * 100f).toInt().coerceIn(0, 100)
                            Text(
                                "Keep $kPct%",
                                color = if (kPct > 50) FrostCyan else PaleGold,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            LinearProgressIndicator(
                                progress = { ((gate.keepCaptureProgress + 1f) * 0.5f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = FrostCyan,
                                trackColor = CrimsonBanner.copy(alpha = 0.7f)
                            )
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
                        .background(SmokedBronze.copy(alpha = 0.86f))
                        .border(0.5.dp, IronBorder)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Row 1: All 7 Combat & Flank Orders fit cleanly across 7 columns
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        BATTLE_ORDER_COLS.forEach { (ord, shortLabel) ->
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
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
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
                        BATTLE_FORMATION_COLS.forEach { (sel, label, wt) ->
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
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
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
                                .height(18.dp)
                                .background(BurnishedGold.copy(alpha = 0.55f))
                        )

                        BATTLE_PRESET_COLS.forEach { (preset, label, wt) ->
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
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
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

            // Main Realistic 3D Tactical & Arena Battlefield with 3D Orbit + Raycast Orders
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF1D2832))
            ) {
                AndroidView(
                    factory = { ctx ->
                        BattleGLSurfaceView(ctx).also { glSurfaceRef = it }
                    },
                    update = { glView ->
                        glView.renderer.snapshot = BattleRenderSnapshot(
                            battle = battle,
                            followHero = followHeroCamera,
                            userZoom = userZoom,
                            overviewTargetX = overviewTarget.x,
                            overviewTargetZ = overviewTarget.y,
                            camYawRad = camYawRad
                        )
                        glView.updatePowerState(
                            pausedOrDeploy = battle.isPaused || battle.isDeploymentPhase,
                            followHero = followHeroCamera,
                            zoom = userZoom,
                            targetX = overviewTarget.x,
                            targetZ = overviewTarget.y,
                            yawRad = camYawRad
                        )
                    },
                    onRelease = { glView -> glView.onPause() },
                    modifier = Modifier.fillMaxSize()
                )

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
                                        val zoomDelta = event.calculateZoom()
                                        if (zoomDelta != 1f) {
                                            val minZ = if (latestFollowHero) 0.65f else 0.42f
                                            val maxZ = if (latestFollowHero) 1.65f else 2.4f
                                            userZoom = (latestUserZoom * zoomDelta).coerceIn(minZ, maxZ)
                                        }
                                        if (!latestFollowHero) {
                                            val pan = event.calculatePan()
                                            val panScale = 1.05f / latestUserZoom.coerceIn(0.42f, 2.4f)
                                            val sx = -pan.x * panScale
                                            val sz = -pan.y * panScale
                                            val yaw = latestCamYaw
                                            val rx = sx * cos(yaw) + sz * sin(yaw)
                                            val rz = -sx * sin(yaw) + sz * cos(yaw)
                                            val curB = latestBattle
                                            overviewTarget = Offset(
                                                (overviewTarget.x + rx).coerceIn(0f, curB.arenaWidth),
                                                (overviewTarget.y + rz).coerceIn(0f, curB.arenaHeight)
                                            )
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        val change = event.changes.first()
                                        val delta = change.positionChange()
                                        totalPan += delta
                                        if (totalPan.getDistance() > touchSlop) {
                                            movedPastSlop = true
                                        }
                                        if (movedPastSlop && !wasMultiTouch) {
                                            if (latestFollowHero) {
                                                camYawRad -= delta.x * 0.0055f
                                            } else {
                                                val panScale = 1.05f / latestUserZoom.coerceIn(0.38f, 2.4f)
                                                val sx = -delta.x * panScale
                                                val sz = -delta.y * panScale
                                                val yaw = latestCamYaw
                                                val rx = sx * cos(yaw) + sz * sin(yaw)
                                                val rz = -sx * sin(yaw) + sz * cos(yaw)
                                                val curB = latestBattle
                                                overviewTarget = Offset(
                                                    (overviewTarget.x + rx).coerceIn(0f, curB.arenaWidth),
                                                    (overviewTarget.y + rz).coerceIn(0f, curB.arenaHeight)
                                                )
                                            }
                                            change.consume()
                                        }
                                    }
                                }

                                if (!wasMultiTouch && !movedPastSlop) {
                                    val curB = latestBattle
                                    val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                    val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                    WorldMath.buildBattleCameraMatrices(
                                        battleType = curB.battleType,
                                        arenaW = curB.arenaWidth,
                                        arenaH = curB.arenaHeight,
                                        followHero = latestFollowHero,
                                        heroX = latestHero?.x ?: (curB.arenaWidth * 0.5f),
                                        heroZ = latestHero?.y ?: (curB.arenaHeight * 0.5f),
                                        userZoom = latestUserZoom,
                                        overviewTargetX = latestOverviewTarget.x,
                                        overviewTargetZ = latestOverviewTarget.y,
                                        camYawRad = latestCamYaw,
                                        shakeOffsetX = 0f,
                                        shakeOffsetY = 0f,
                                        viewW = w,
                                        viewH = h,
                                        outView = scratchView,
                                        outProj = scratchProj,
                                        outViewProj = scratchVp,
                                        outCamPos = scratchCam,
                                        heroMounted = latestHero?.isMounted ?: true,
                                        heroFacingRad = latestHero?.facingAngle ?: -PI.toFloat() * 0.5f
                                    )
                                    WorldMath.raycastScreenToGround(
                                        sx = downPos.x,
                                        sy = downPos.y,
                                        viewW = w,
                                        viewH = h,
                                        viewProj = scratchVp,
                                        planeY = 4f,
                                        scratchInvVp = scratchInvVp
                                    )?.let { (ax, az) ->
                                        SoundManager.playUiClick()
                                        latestOnTap(
                                            ax.coerceIn(20f, curB.arenaWidth - 20f),
                                            az.coerceIn(20f, curB.arenaHeight - 20f)
                                        )
                                    }
                                }
                            }
                        }
                ) {
                    val shakeAmp = if (battle.screenShakeTimer > 0f) (battle.screenShakeTimer * 18f).coerceAtMost(7f) else 0f
                    val shakeX = if (shakeAmp > 0f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f
                    val shakeY = if (shakeAmp > 0f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f

                    WorldMath.buildBattleCameraMatrices(
                        battleType = battle.battleType,
                        arenaW = battle.arenaWidth,
                        arenaH = battle.arenaHeight,
                        followHero = followHeroCamera,
                        heroX = hero?.x ?: (battle.arenaWidth * 0.5f),
                        heroZ = hero?.y ?: (battle.arenaHeight * 0.5f),
                        userZoom = userZoom,
                        overviewTargetX = overviewTarget.x,
                        overviewTargetZ = overviewTarget.y,
                        camYawRad = camYawRad,
                        shakeOffsetX = shakeX,
                        shakeOffsetY = shakeY,
                        viewW = size.width,
                        viewH = size.height,
                        outView = scratchView,
                        outProj = scratchProj,
                        outViewProj = scratchVp,
                        outCamPos = scratchCam,
                        heroMounted = hero?.isMounted ?: true,
                        heroFacingRad = hero?.facingAngle ?: -PI.toFloat() * 0.5f
                    )

                    // Projected Siege Gate HP bar
                    battle.siegeGate?.let { gate ->
                        if (!gate.isBreached) {
                            val gy = WorldMath.battleTerrainHeight(battle.battleType, gate.x, gate.y, battle.arenaWidth, battle.arenaHeight, battle.biome, battle.terrainSeed) + 52f
                            if (WorldMath.projectWorldToScreenOut(gate.x, gy, gate.y, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                                val sx = projScreen[0]
                                val sy = projScreen[1]
                                val barW = 92f
                                val ratio = (gate.hp / gate.maxHp).coerceIn(0f, 1f)
                                drawRoundRect(
                                    color = ObsidianNight.copy(alpha = 0.82f),
                                    topLeft = Offset(sx - barW / 2f - 2f, sy - 2f),
                                    size = Size(barW + 4f, 10f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                drawRect(
                                    color = Color(0xFFD4A246),
                                    topLeft = Offset(sx - barW / 2f, sy),
                                    size = Size(barW * ratio, 6f)
                                )
                            }
                        }
                    }

                    // Crisp AoE2:DE unit HP bars (always show Hero & Commanders; show injured soldiers in Isometric view)
                    if (!followHeroCamera && userZoom >= 0.45f) {
                        for (u in battle.units) {
                            if (!u.alive) continue
                            val showBar = u.isHero || u.isCommanderLord || u.hp < u.maxHp - 0.5f
                            if (!showBar) continue
                            val headY = WorldMath.battleTerrainHeight(battle.battleType, u.x, u.y, battle.arenaWidth, battle.arenaHeight, battle.biome, battle.terrainSeed) +
                                (if (u.isMounted) 36f else 27f)
                            if (WorldMath.projectWorldToScreenOut(u.x, headY, u.y, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                                val sx = projScreen[0]
                                val sy = projScreen[1]
                                val bw = when {
                                    u.isHero -> 42f
                                    u.isCommanderLord -> 34f
                                    else -> 24f
                                }
                                val bh = if (u.isHero) 5f else 3.5f
                                val ratio = (u.hp / u.maxHp).coerceIn(0f, 1f)
                                drawRect(
                                    color = if (u.isHero) BurnishedGold.copy(alpha = 0.92f) else ObsidianNight.copy(alpha = 0.85f),
                                    topLeft = Offset(sx - bw / 2f - 1.5f, sy - 1.5f),
                                    size = Size(bw + 3f, bh + 3f)
                                )
                                drawRect(
                                    color = ObsidianNight.copy(alpha = 0.90f),
                                    topLeft = Offset(sx - bw / 2f, sy),
                                    size = Size(bw, bh)
                                )
                                drawRect(
                                    color = when {
                                        u.isHero -> Color(0xFFFFD54F)
                                        u.teamId == 0 -> Color(0xFF4BE07A)
                                        else -> Color(0xFFEF5350)
                                    },
                                    topLeft = Offset(sx - bw / 2f, sy),
                                    size = Size(bw * ratio, bh)
                                )
                            }
                        }
                    }

                    // Projected crisp outlined floating Damage & Status Pops
                    if (damageTextCache.size > 64) damageTextCache.clear()
                    for (dp in battle.damagePops) {
                        val alpha = (dp.life / 0.85f).coerceIn(0f, 1f)
                        val rise = (0.85f - dp.life).coerceIn(0f, 0.85f) * 32f
                        val py = WorldMath.battleTerrainHeight(battle.battleType, dp.x, dp.y, battle.arenaWidth, battle.arenaHeight, battle.biome, battle.terrainSeed) + 28f + rise
                        if (WorldMath.projectWorldToScreenOut(dp.x, py, dp.y, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                            val sx = projScreen[0]
                            val sy = projScreen[1]
                            val measured = damageTextCache.getOrPut(dp.text) {
                                textMeasurer.measure(
                                    text = dp.text,
                                    style = TextStyle(
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                            val tx = sx - measured.size.width / 2f
                            drawText(
                                textLayoutResult = measured,
                                color = Color.Black.copy(alpha = alpha * 0.88f),
                                topLeft = Offset(tx + 1.5f, sy + 1.5f)
                            )
                            drawText(
                                textLayoutResult = measured,
                                color = Color(dp.colorHex).copy(alpha = alpha),
                                topLeft = Offset(tx, sy)
                            )
                        }
                    }
                }

                if (showTacticalMap2D) {
                    TacticalStrategyMap2D(
                        battle = battle,
                        onSelectFormation = onSelectFormation,
                        onIssueMoveTarget = onTapBattlefield,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Fixed Battle Camera Mode & 3D Orbit Pill (Top-Left of 3D Arena)
                if (!showTacticalMap2D) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = ObsidianNight.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, IronBorder),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Text(
                                text = if (followHeroCamera) "Arena cam" else "Isometric",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (followHeroCamera) PaleGold else FrostCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        SoundManager.playUiClick()
                                        if (!followHeroCamera) {
                                            camYawRad = (PI / 4.0).toFloat()
                                            userZoom = 1.0f
                                            val curHero = hero
                                            overviewTarget = if (curHero != null) {
                                                Offset(curHero.x, curHero.y)
                                            } else {
                                                Offset(battle.arenaWidth * 0.5f, battle.arenaHeight * 0.5f)
                                            }
                                        } else {
                                            val f = hero?.facingAngle ?: 0f
                                            camYawRad = atan2(-cos(f), -sin(f))
                                            userZoom = 1.0f
                                        }
                                    }
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                            )
                            IconButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    val minZ = if (followHeroCamera) 0.65f else 0.42f
                                    val maxZ = if (followHeroCamera) 1.65f else 2.4f
                                    userZoom = (userZoom * 0.80f).coerceIn(minZ, maxZ)
                                },
                                modifier = Modifier.testTag("battle_zoom_out_button")
                            ) {
                                Text("-", color = PaleGold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            }
                            IconButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    val minZ = if (followHeroCamera) 0.65f else 0.42f
                                    val maxZ = if (followHeroCamera) 1.65f else 2.4f
                                    userZoom = (userZoom * 1.25f).coerceIn(minZ, maxZ)
                                },
                                modifier = Modifier.testTag("battle_zoom_in_button")
                            ) {
                                Text("+", color = PaleGold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            }
                            IconButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    camYawRad = (camYawRad + (PI / 4.0).toFloat()) % (2f * PI.toFloat())
                                },
                                modifier = Modifier.testTag("battle_rotate_3d_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Rotate Isometric Camera", tint = BurnishedGold, modifier = Modifier.size(18.dp))
                            }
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
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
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
                    // Slim Landscape Pre-Battle Tactical Deployment Bar
                    Surface(
                        color = ForgedIron.copy(alpha = 0.94f),
                        border = BorderStroke(1.5.dp, BurnishedGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("deployment_panel")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Tap battlefield to place selected formation, or set Orders & Tactics above.",
                                style = MaterialTheme.typography.labelSmall,
                                color = PaleGold,
                                modifier = Modifier.weight(1.4f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    onSkipDeployment()
                                },
                                modifier = Modifier.testTag("skip_deployment_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, AgedScroll)
                            ) {
                                Text("Skip setup", color = AgedScroll, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    SoundManager.playWarHorn()
                                    onBeginBattle()
                                },
                                modifier = Modifier.testTag("begin_battle_button"),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonBanner,
                                    contentColor = PaleGold
                                )
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Begin battle!", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (!showTacticalMap2D) {
                    // Virtual Thumbstick (Bottom-Left) + Combat Controls (Bottom-Right)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        VirtualJoystick(
                            onMove = { jx, jy ->
                                val yaw = latestCamYaw
                                val wx = jx * cos(yaw) + jy * sin(yaw)
                                val wy = -jx * sin(yaw) + jy * cos(yaw)
                                onJoystickMove(wx, wy)
                            },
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
                                        if (isBowReady) "Pierce" else "Shove",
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
                                    if (isBowReady) "Shoot" else "Strike",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PaleGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    val rallyReady = battle.rallyCooldown <= 0f
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (rallyReady) AmberTorch.copy(alpha = 0.94f) else SmokedBronze.copy(alpha = 0.85f),
                        border = BorderStroke(1.5.dp, if (rallyReady) PaleGold else IronBorder),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(enabled = rallyReady) {
                                SoundManager.playWarHorn()
                                onRally()
                            }
                            .testTag("map2d_rally_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Default.Campaign,
                                contentDescription = "Sound Rally War Horn",
                                tint = if (rallyReady) ObsidianNight else AgedScroll,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                if (rallyReady) "War horn" else "${battle.rallyCooldown.toInt()}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rallyReady) ObsidianNight else AgedScroll,
                                fontWeight = FontWeight.ExtraBold
                            )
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


@Composable
private fun VirtualJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadius = 46f

    Box(
        modifier = modifier
            .size(96.dp)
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
