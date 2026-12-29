package com.example.ui.screens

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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.ResourcePill
import com.example.ui.components.WarPanelCard
import com.example.ui.render3d.CalradiaGLSurfaceView
import com.example.ui.render3d.CampaignRenderSnapshot
import com.example.ui.render3d.WorldMath
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CampaignMapScreen(
    campaign: CampaignState,
    selectedPartyId: String?,
    pendingBriefing: BattleBriefing?,
    lastBattleResult: BattleResult?,
    onMarchToPoint: (Float, Float) -> Unit,
    onJoystickMove: (Float, Float) -> Unit,
    onSelectSettlement: (String) -> Unit,
    onEnterSettlement: (String) -> Unit,
    onSelectParty: (String) -> Unit,
    onClearSelectedParty: () -> Unit,
    onChaseParty: (String) -> Unit,
    onRaidOrAttackParty: (String) -> Unit,
    onExtortCaravan: (String) -> Unit,
    onRecallCommander: (String) -> Unit,
    onSendGift: (String, Int) -> Unit,
    onProposePeace: (String) -> Unit,
    onDeclareWar: (String) -> Unit,
    onTogglePause: () -> Unit,
    onSetTimeSpeed: (Int) -> Unit,
    onOpenPartyAndClan: (Int) -> Unit,
    onToggleSoundMute: () -> Unit,
    onSaveCampaign: () -> Unit,
    onLaunchLiveBattle: (BattleBriefing) -> Unit,
    onAutoResolveBattle: () -> Unit,
    onLaunchSiegeDefense: (String) -> Unit,
    onCastRoyalVote: (String, Int) -> Unit,
    onContinueAsHeir: (String?) -> Unit,
    onClaimQuest: (String) -> Unit,
    onDismissBriefing: () -> Unit,
    onDismissBattleResult: () -> Unit,
    pendingFocusCoords: Pair<Float, Float>? = null,
    onClearFocusCoords: () -> Unit = {},
    onOpenEncyclopedia: () -> Unit = {},
    onTalkToParty: (String) -> Unit = {},
    onOpenBannerCustomizer: () -> Unit = {},
    onSkipTutorial: () -> Unit = {},
    onEstablishClan: () -> Unit = {},
    onExitToTitle: () -> Unit
) {
    var canvasSize by remember { mutableStateOf(IntSize(2400, 1080)) }
    var zoom by remember { mutableFloatStateOf(1.85f) }
    var camTarget by remember { mutableStateOf(Offset(campaign.playerX, campaign.playerY)) }
    var camYawRad by remember { mutableFloatStateOf(0f) }
    var initializedCenter by remember { mutableStateOf(false) }
    var joystickActive by remember { mutableStateOf(false) }
    var showTerritoryOverlay by remember { mutableStateOf(true) }
    var showStoryDialog by remember { mutableStateOf(false) }
    var parleyFactionId by remember { mutableStateOf<String?>(null) }
    var parleyPartyName by remember { mutableStateOf<String?>(null) }

    val latestCampaign by rememberUpdatedState(campaign)
    val effectiveTarget = if (joystickActive) Offset(campaign.playerX, campaign.playerY) else camTarget
    val latestTarget by rememberUpdatedState(effectiveTarget)
    val latestZoom by rememberUpdatedState(zoom)
    val latestYaw by rememberUpdatedState(camYawRad)
    val latestOnSelectParty by rememberUpdatedState(onSelectParty)
    val latestOnSelectSettlement by rememberUpdatedState(onSelectSettlement)
    val latestOnMarchToPoint by rememberUpdatedState(onMarchToPoint)

    val labelCache = remember { MapOverlayCache() }
    val partyTotalHealthy = remember(campaign.playerTroops) {
        CampaignEngine.totalHealthySize(campaign.playerTroops)
    }
    var lastPlayerHeading by remember(campaign.saveId) { mutableFloatStateOf(0f) }
    val activeGoal = campaign.targetWaypoints.firstOrNull()
    val moveDx = (activeGoal?.x ?: campaign.targetX) - campaign.playerX
    val moveDy = (activeGoal?.y ?: campaign.targetY) - campaign.playerY
    SideEffect {
        if (!campaign.isPaused && hypot(moveDx, moveDy) > 2f) {
            val targetAng = atan2(moveDy, moveDx)
            var diff = targetAng - lastPlayerHeading
            while (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
            while (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
            lastPlayerHeading += diff * 0.25f
        }
    }

    LaunchedEffect(campaign.saveId) {
        if (!initializedCenter) {
            camTarget = Offset(campaign.playerX, campaign.playerY)
            initializedCenter = true
        }
    }

    LaunchedEffect(pendingFocusCoords) {
        if (pendingFocusCoords != null) {
            zoom = zoom.coerceAtLeast(1.95f)
            camTarget = Offset(pendingFocusCoords.first, pendingFocusCoords.second)
            onClearFocusCoords()
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val lifecycleOwner = LocalLifecycleOwner.current
    var glSurfaceRef by remember { mutableStateOf<CalradiaGLSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, glSurfaceRef) {
        val view = glSurfaceRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF142A3A))
    ) {
        // Realistic 3D Interactive Calradia World Map (GLES 3.0)
        AndroidView(
            factory = { ctx ->
                CalradiaGLSurfaceView(ctx).also { glSurfaceRef = it }
            },
            update = { glView ->
                glView.renderer.snapshot = CampaignRenderSnapshot(
                    campaign = campaign,
                    cameraTargetX = effectiveTarget.x,
                    cameraTargetZ = effectiveTarget.y,
                    zoom = zoom,
                    yawRad = camYawRad,
                    showTerritoryOverlay = showTerritoryOverlay,
                    playerHeadingRad = lastPlayerHeading
                )
                glView.updatePowerState(campaign.isPaused, effectiveTarget.x, effectiveTarget.y, zoom, camYawRad)
            },
            onRelease = { glView -> glView.onPause() },
            modifier = Modifier.fillMaxSize()
        )

        // Transparent Vector Labels & 3D Raycast Touch Overlay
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
                                val oldZoom = zoom
                                val newZoom = (oldZoom * gestureZoom).coerceIn(0.28f, 3.6f)
                                zoom = newZoom
                                val panScale = (1.15f / newZoom).coerceIn(0.20f, 5.0f)
                                val sx = -pan.x * panScale
                                val sz = -pan.y * panScale
                                val rx = sx * cos(camYawRad) + sz * sin(camYawRad)
                                val rz = -sx * sin(camYawRad) + sz * cos(camYawRad)
                                camTarget = Offset(
                                    (camTarget.x + rx).coerceIn(80f, WorldCatalog.MAP_WIDTH - 80f),
                                    (camTarget.y + rz).coerceIn(80f, WorldCatalog.MAP_HEIGHT - 80f)
                                )
                                event.changes.forEach { it.consume() }
                            } else {
                                val change = event.changes.first()
                                val delta = change.positionChange()
                                totalPan += delta
                                if (totalPan.getDistance() > touchSlop) {
                                    movedPastSlop = true
                                }
                                if (movedPastSlop && !wasMultiTouch) {
                                    val panScale = (1.15f / zoom).coerceIn(0.20f, 5.0f)
                                    val sx = -delta.x * panScale
                                    val sz = -delta.y * panScale
                                    val rx = sx * cos(camYawRad) + sz * sin(camYawRad)
                                    val rz = -sx * sin(camYawRad) + sz * cos(camYawRad)
                                    camTarget = Offset(
                                        (camTarget.x + rx).coerceIn(80f, WorldCatalog.MAP_WIDTH - 80f),
                                        (camTarget.y + rz).coerceIn(80f, WorldCatalog.MAP_HEIGHT - 80f)
                                    )
                                    change.consume()
                                }
                            }
                        }

                        if (!wasMultiTouch && !movedPastSlop) {
                            val curCamp = latestCampaign
                            val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                            val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                            WorldMath.buildCampaignCameraMatrices(
                                targetX = latestTarget.x,
                                targetZ = latestTarget.y,
                                zoom = latestZoom,
                                yawRad = latestYaw,
                                viewW = w,
                                viewH = h,
                                outView = scratchView,
                                outProj = scratchProj,
                                outViewProj = scratchVp,
                                outCamPos = scratchCam
                            )

                            // 1. Check screen-projected taps on 3D World Parties
                            var tappedParty: WorldParty? = null
                            var bestPartyDist = 56f
                            for (p in curCamp.worldParties) {
                                if (p.defeatedUntilDay > curCamp.day || p.totalHealthy <= 0) continue
                                val py = WorldMath.campaignTerrainHeight(p.x, p.y) + 8f
                                if (WorldMath.projectWorldToScreenOut(p.x, py, p.y, scratchVp, w, h, projIn, projOut, projScreen)) {
                                    val d = hypot(projScreen[0] - downPos.x, projScreen[1] - downPos.y)
                                    if (d < bestPartyDist) {
                                        bestPartyDist = d
                                        tappedParty = p
                                    }
                                }
                            }
                            if (tappedParty != null) {
                                latestOnSelectParty(tappedParty.id)
                                return@awaitEachGesture
                            }

                            // 2. Check screen-projected taps on 3D Settlements
                            var tappedSettlement: Settlement? = null
                            var bestSettDist = Float.MAX_VALUE
                            for (s in curCamp.settlements) {
                                val sy = WorldMath.cachedSettlementTerrainHeight(s.id, s.x, s.y) + if (s.type == SettlementType.TOWN) 26f else 18f
                                if (WorldMath.projectWorldToScreenOut(s.x, sy, s.y, scratchVp, w, h, projIn, projOut, projScreen)) {
                                    val rad = if (s.type == SettlementType.TOWN) 74f else 54f
                                    val d = hypot(projScreen[0] - downPos.x, projScreen[1] - downPos.y)
                                    if (d < rad && d < bestSettDist) {
                                        bestSettDist = d
                                        tappedSettlement = s
                                    }
                                }
                            }
                            if (tappedSettlement != null) {
                                latestOnSelectSettlement(tappedSettlement.id)
                                return@awaitEachGesture
                            }

                            // 3. Raycast onto 3D ground plane to march!
                            val hit = WorldMath.raycastScreenToGround(
                                downPos.x, downPos.y, w, h, scratchVp, planeY = 4.2f, scratchInvVp = scratchInvVp
                            )
                            if (hit != null) {
                                latestOnMarchToPoint(
                                    hit.first.coerceIn(40f, WorldCatalog.MAP_WIDTH - 40f),
                                    hit.second.coerceIn(40f, WorldCatalog.MAP_HEIGHT - 40f)
                                )
                            }
                        }
                    }
                }
        ) {
            labelCache.syncZoom(zoom)
            WorldMath.buildCampaignCameraMatrices(
                targetX = effectiveTarget.x,
                targetZ = effectiveTarget.y,
                zoom = zoom,
                yawRad = camYawRad,
                viewW = size.width,
                viewH = size.height,
                outView = scratchView,
                outProj = scratchProj,
                outViewProj = scratchVp,
                outCamPos = scratchCam
            )
            val labelScale = (zoom.pow(0.28f)).coerceIn(0.68f, 1.25f)

            // Realm Titles at Strategic Overview
            if (zoom < 0.72f) {
                for ((title, rx, rz) in CALRADIA_REALM_TITLES) {
                    val ry = WorldMath.campaignTerrainHeight(rx, rz) + 28f
                    if (!WorldMath.projectWorldToScreenOut(rx, ry, rz, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                        continue
                    }
                    val measured = labelCache.getRealmLayout(title, textMeasurer)
                    drawText(measured, topLeft = Offset(projScreen[0] - measured.size.width / 2f, projScreen[1]))
                }
            }

            // Projected Settlement Labels
            for (s in campaign.settlements) {
                val showLabel = when (s.type) {
                    SettlementType.TOWN -> zoom >= 0.42f
                    SettlementType.CASTLE -> zoom >= 0.85f
                    SettlementType.VILLAGE -> zoom >= 1.50f
                }
                if (!showLabel) continue
                val sy = WorldMath.cachedSettlementTerrainHeight(s.id, s.x, s.y) + when (s.type) {
                    SettlementType.TOWN -> 56f
                    SettlementType.CASTLE -> 42f
                    SettlementType.VILLAGE -> 22f
                }
                if (!WorldMath.projectWorldToScreenOut(s.x, sy, s.y, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                    continue
                }
                val measured = labelCache.getSettlementLayout(s, labelScale, textMeasurer)
                val tx = projScreen[0] - measured.size.width / 2f
                val ty = projScreen[1] - measured.size.height - 4f
                drawRoundRect(
                    color = ObsidianNight.copy(alpha = 0.78f),
                    topLeft = Offset(tx - 5f, ty - 2f),
                    size = Size(measured.size.width + 10f, measured.size.height + 4f),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                drawText(measured, topLeft = Offset(tx, ty))
            }

            // Projected World Party Badges
            for (p in campaign.worldParties) {
                if (p.defeatedUntilDay > campaign.day || p.totalHealthy <= 0) continue
                val showLabel = (p.clashAnimTicks > 0 && zoom >= 0.52f) || zoom >= 0.75f
                if (!showLabel) continue
                val py = WorldMath.campaignTerrainHeight(p.x, p.y) + 27f
                if (!WorldMath.projectWorldToScreenOut(p.x, py, p.y, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                    continue
                }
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
                val badge = labelCache.getPartyBadgeLayoutByPartyId(p.id, badgeText, badgeColor, labelScale, textMeasurer)
                val bx = projScreen[0] - badge.size.width / 2f
                val by = projScreen[1] - badge.size.height
                drawRoundRect(
                    color = ObsidianNight.copy(alpha = 0.76f),
                    topLeft = Offset(bx - 4f, by - 1f),
                    size = Size(badge.size.width + 8f, badge.size.height + 2f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawText(badge, topLeft = Offset(bx, by))
            }

            // Projected Overland Diplomatic Envoys & Strategic Command Beacons
            for (envoy in campaign.activeEnvoys) {
                val ey = WorldMath.campaignTerrainHeight(envoy.x, envoy.y) + 18f
                val ty = WorldMath.campaignTerrainHeight(envoy.targetX, envoy.targetY) + 18f
                if (!WorldMath.projectWorldToScreenOut(envoy.x, ey, envoy.y, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                    continue
                }
                val spx = projScreen[0]
                val spy = projScreen[1]
                if (WorldMath.projectWorldToScreenOut(envoy.targetX, ty, envoy.targetY, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                    drawLine(
                        color = BurnishedGold.copy(alpha = 0.72f),
                        start = Offset(spx, spy),
                        end = Offset(projScreen[0], projScreen[1]),
                        strokeWidth = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }
                drawCircle(
                    color = BurnishedGold,
                    radius = 7f,
                    center = Offset(spx, spy)
                )
                drawCircle(
                    color = ObsidianNight,
                    radius = 7f,
                    center = Offset(spx, spy),
                    style = Stroke(width = 2f)
                )
                val envoyBadge = labelCache.getPartyBadgeLayoutByPartyId(
                    envoy.id,
                    "Envoy → ${envoy.targetRulerName}",
                    BurnishedGold,
                    labelScale,
                    textMeasurer
                )
                val ex = spx - envoyBadge.size.width / 2f
                val eyScreen = spy - envoyBadge.size.height - 10f
                drawRoundRect(
                    color = ObsidianNight.copy(alpha = 0.85f),
                    topLeft = Offset(ex - 4f, eyScreen - 2f),
                    size = Size(envoyBadge.size.width + 8f, envoyBadge.size.height + 4f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawText(envoyBadge, topLeft = Offset(ex, eyScreen))
            }

            val myFacForOrder = campaign.clan.allegianceFactionId?.let { fid -> campaign.factions.firstOrNull { it.id == fid } }
            if (myFacForOrder != null && myFacForOrder.strategicOrder != StrategicOrderType.NONE) {
                val ox = myFacForOrder.strategicTargetX
                val oz = myFacForOrder.strategicTargetY
                if (ox != null && oz != null) {
                    val oy = WorldMath.campaignTerrainHeight(ox, oz) + 28f
                    if (WorldMath.projectWorldToScreenOut(ox, oy, oz, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                        val opx = projScreen[0]
                        val opy = projScreen[1]
                        val orderColor = when (myFacForOrder.strategicOrder) {
                            StrategicOrderType.ATTACK_SETTLEMENT -> CrimsonBanner
                            StrategicOrderType.DEFEND_SETTLEMENT -> RoyalBlue
                            else -> BurnishedGold
                        }
                        drawCircle(
                            color = orderColor.copy(alpha = 0.25f),
                            radius = 22f,
                            center = Offset(opx, opy)
                        )
                        drawCircle(
                            color = orderColor,
                            radius = 22f,
                            center = Offset(opx, opy),
                            style = Stroke(width = 3f)
                        )
                        val orderBadge = labelCache.getPartyBadgeLayoutByPartyId(
                            myFacForOrder.id,
                            myFacForOrder.strategicOrder.label,
                            orderColor,
                            labelScale,
                            textMeasurer
                        )
                        val obx = opx - orderBadge.size.width / 2f
                        val oby = opy - orderBadge.size.height - 26f
                        drawRoundRect(
                            color = ObsidianNight.copy(alpha = 0.84f),
                            topLeft = Offset(obx - 4f, oby - 2f),
                            size = Size(orderBadge.size.width + 8f, orderBadge.size.height + 4f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawText(orderBadge, topLeft = Offset(obx, oby))
                    }
                }
            }

            // Projected Player Warband Badge
            if (zoom >= 0.65f) {
                val py = WorldMath.campaignTerrainHeight(campaign.playerX, campaign.playerY) + 28f
                if (WorldMath.projectWorldToScreenOut(campaign.playerX, py, campaign.playerY, scratchVp, size.width, size.height, projIn, projOut, projScreen)) {
                    val badge = labelCache.getPlayerBadgeLayout(campaign.hero.name, partyTotalHealthy, labelScale, textMeasurer)
                    val bx = projScreen[0] - badge.size.width / 2f
                    val by = projScreen[1] - badge.size.height
                    drawRoundRect(
                        color = ObsidianNight.copy(alpha = 0.82f),
                        topLeft = Offset(bx - 5f, by - 2f),
                        size = Size(badge.size.width + 10f, badge.size.height + 4f),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawText(badge, topLeft = Offset(bx, by))
                }
            }
        }

        // Slim Landscape Top HUD Bar (combines resources + party stats + tools on wide screens)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeraldicBannerIcon(
                    sigil = campaign.clan.bannerSigil ?: campaign.hero.sigil,
                    bannerColorHex = campaign.hero.bannerColorHex,
                    secondaryColorHex = campaign.hero.bannerSecondaryColorHex,
                    size = 32.dp,
                    modifier = Modifier
                        .clickable {
                            SoundManager.playUiClick()
                            onOpenBannerCustomizer()
                        }
                        .testTag("map_banner_customizer_button")
                )

                val hourInt = campaign.hourOfDay.toInt().coerceIn(0, 23)
                val dayPhase = when {
                    hourInt in 5..7 -> "Dawn"
                    hourInt in 8..17 -> "Day"
                    hourInt in 18..20 -> "Dusk"
                    else -> "Night"
                }
                val hourPadded = if (hourInt < 10) "0$hourInt" else "$hourInt"
                val partySize = remember(campaign.playerTroops) {
                    CampaignEngine.totalPartySize(campaign.playerTroops)
                }
                val partyLimit = remember(
                    campaign.hero,
                    campaign.clan,
                    campaign.settlements,
                    campaign.factions
                ) {
                    CampaignEngine.calculatePartyLimit(campaign)
                }
                val foodStock = remember(campaign.inventoryGoods) {
                    CampaignEngine.calculateFoodStock(campaign)
                }

                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        ResourcePill(
                            icon = Icons.Default.CalendarToday,
                            value = "Yr${campaign.currentYear} D${campaign.day} ${hourPadded}h ($dayPhase)",
                            tint = if (dayPhase == "Night") FrostCyan else PaleGold
                        )
                    }
                    item {
                        ResourcePill(
                            icon = Icons.Default.MonetizationOn,
                            value = "${campaign.playerGold}",
                            tint = BurnishedGold
                        )
                    }
                    item {
                        ResourcePill(
                            icon = Icons.Default.Groups,
                            value = "$partySize/$partyLimit",
                            tint = FrostCyan,
                            modifier = Modifier.clickable { onOpenPartyAndClan(0) }
                        )
                    }
                    item {
                        ResourcePill(
                            icon = Icons.Default.Favorite,
                            value = "${campaign.hero.currentHp}/${campaign.hero.maxHp}",
                            tint = CrimsonBanner
                        )
                    }
                    item {
                        ResourcePill(
                            icon = Icons.Default.Restaurant,
                            value = "$foodStock",
                            tint = ForestEmerald
                        )
                    }
                    item {
                        ResourcePill(
                            icon = Icons.Default.Flag,
                            value = "Age ${campaign.hero.age} • M ${campaign.playerMorale}%",
                            tint = AmberTorch
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            SoundManager.playTabSwitch()
                            onOpenEncyclopedia()
                        },
                        modifier = Modifier.testTag("encyclopedia_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ObsidianNight.copy(alpha = 0.8f))
                                .border(1.dp, FrostCyan.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Calradia Encyclopedia", tint = FrostCyan, modifier = Modifier.size(17.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            showStoryDialog = true
                        },
                        modifier = Modifier.testTag("story_quests_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ObsidianNight.copy(alpha = 0.8f))
                                .border(1.dp, BurnishedGold.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "Story & Quests", tint = BurnishedGold, modifier = Modifier.size(17.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onToggleSoundMute()
                        },
                        modifier = Modifier.testTag("sound_toggle_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ObsidianNight.copy(alpha = 0.8f))
                                .border(1.dp, IronBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (campaign.soundMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (campaign.soundMuted) "Unmute Sound" else "Mute Sound",
                                tint = if (campaign.soundMuted) AgedScroll else PaleGold,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onSaveCampaign,
                        modifier = Modifier.testTag("save_campaign_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ObsidianNight.copy(alpha = 0.8f))
                                .border(1.dp, IronBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Save Campaign", tint = BurnishedGold, modifier = Modifier.size(17.dp))
                        }
                    }
                    IconButton(
                        onClick = onExitToTitle
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ObsidianNight.copy(alpha = 0.8f))
                                .border(1.dp, IronBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Home, contentDescription = "Title Menu", tint = AgedScroll, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }

            // Combined Slim Row: Besieged Alert + Chronicle + Borders Toggle & Faction Fief Legend
            val besiegedOwned = remember(campaign.settlements) {
                campaign.settlements.firstOrNull { it.ownedByPlayer && it.isUnderSiege && it.type != SettlementType.VILLAGE }
            }
            val fiefCounts = remember(campaign.settlements) {
                campaign.settlements.filter { it.type != SettlementType.VILLAGE }.groupingBy { it.factionId }.eachCount()
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (besiegedOwned != null) {
                    item {
                        Button(
                            onClick = {
                                SoundManager.playWarHorn()
                                onLaunchSiegeDefense(besiegedOwned.id)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("defend_besieged_fief_button")
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Defend ${besiegedOwned.name}!", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                campaign.waitingInSettlementId?.let { restingId ->
                    val restingName = campaign.settlements.firstOrNull { it.id == restingId }?.name ?: "Settlement"
                    item {
                        Surface(
                            shape = CutCornerShape(6.dp),
                            color = ForestEmerald.copy(alpha = 0.90f),
                            border = BorderStroke(1.dp, PaleGold.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("resting_status_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Hotel, contentDescription = "Resting", tint = WarmParchment, modifier = Modifier.size(13.dp))
                                Text(
                                    text = "Resting & Healing in $restingName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmParchment,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                item {
                    Surface(
                        shape = CutCornerShape(6.dp),
                        color = if (showTerritoryOverlay) BurnishedGold.copy(alpha = 0.9f) else ObsidianNight.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, BurnishedGold),
                        modifier = Modifier
                            .clickable { showTerritoryOverlay = !showTerritoryOverlay }
                            .testTag("territory_overlay_toggle")
                    ) {
                        Text(
                            text = if (showTerritoryOverlay) "Borders: ON" else "Borders: OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showTerritoryOverlay) ObsidianNight else PaleGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                campaign.chronicle.firstOrNull()?.let { latest ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianNight.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, IronBorder.copy(alpha = 0.7f)),
                            modifier = Modifier.clickable {
                                SoundManager.playUiClick()
                                onOpenPartyAndClan(5)
                            }
                        ) {
                            Text(
                                text = "Day ${latest.day}: ${latest.text}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmParchment,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
                items(campaign.factions, key = { it.id }) { fac ->
                    val count = fiefCounts[fac.id] ?: 0
                    if (count > 0 || fac.id == campaign.clan.allegianceFactionId) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianNight.copy(alpha = 0.76f),
                            border = BorderStroke(1.dp, Color(fac.colorHex).copy(alpha = 0.85f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(fac.colorHex))
                                )
                                Text(
                                    text = "${fac.name.split(" ").first()} $count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmParchment
                                )
                            }
                        }
                    }
                }
            }
        }

        // Map 3D Zoom, Orbit & Recenter Controls (Top-End below HUD strip so proximity actions never collide)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                .padding(top = 68.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            IconButton(
                onClick = {
                    SoundManager.playUiClick()
                    zoom = (zoom / 1.32f).coerceIn(0.28f, 3.6f)
                },
                modifier = Modifier.testTag("map_zoom_out_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SmokedBronze)
                        .border(1.dp, IronBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = PaleGold, modifier = Modifier.size(18.dp))
                }
            }
            Surface(
                onClick = {
                    SoundManager.playUiClick()
                    zoom = 1.45f
                    camYawRad = 0f
                },
                shape = RoundedCornerShape(10.dp),
                color = ObsidianNight.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, IronBorder)
            ) {
                val zoomTenths = (zoom * 10f).roundToInt()
                Text(
                    "${zoomTenths / 10}.${zoomTenths % 10}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = BurnishedGold,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            IconButton(
                onClick = {
                    SoundManager.playUiClick()
                    zoom = (zoom * 1.32f).coerceIn(0.28f, 3.6f)
                },
                modifier = Modifier.testTag("map_zoom_in_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SmokedBronze)
                        .border(1.dp, IronBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = PaleGold, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(
                onClick = {
                    SoundManager.playUiClick()
                    camYawRad += 0.55f
                },
                modifier = Modifier.testTag("map_rotate_3d_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SmokedBronze)
                        .border(1.dp, IronBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Orbit 3D Camera", tint = FrostCyan, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(
                onClick = {
                    SoundManager.playUiClick()
                    camTarget = Offset(campaign.playerX, campaign.playerY)
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SmokedBronze)
                        .border(1.dp, IronBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center on Warband", tint = BurnishedGold, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Virtual Map Movement Joystick (Bottom-Left above bottom bar)
        MapJoystick(
            onMove = { dx, dy ->
                val activeNow = hypot(dx, dy) > 0.12f
                if (joystickActive && !activeNow) {
                    camTarget = Offset(latestCampaign.playerX, latestCampaign.playerY)
                }
                joystickActive = activeNow
                val worldDx = dx * cos(camYawRad) + dy * sin(camYawRad)
                val worldDy = -dx * sin(camYawRad) + dy * cos(camYawRad)
                onJoystickMove(worldDx, worldDy)
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start))
                .padding(start = 12.dp, bottom = 58.dp)
                .testTag("map_joystick")
        )

        // Proximity Contextual Interaction HUD (Bottom-Right above bottom bar when no inspector card is blocking)
        val nearbyParty = remember(campaign.worldParties, campaign.playerX, campaign.playerY, campaign.day) {
            var best: WorldParty? = null
            var bestDistSq = 85f * 85f
            for (p in campaign.worldParties) {
                if (p.defeatedUntilDay > campaign.day || p.totalHealthy <= 0) continue
                val dx = p.x - campaign.playerX
                val dy = p.y - campaign.playerY
                val d2 = dx * dx + dy * dy
                if (d2 < bestDistSq) {
                    bestDistSq = d2
                    best = p
                }
            }
            best
        }
        val nearbySettlement = remember(campaign.settlements, campaign.playerX, campaign.playerY) {
            var best: Settlement? = null
            var bestDistSq = 62f * 62f
            for (s in campaign.settlements) {
                val dx = s.x - campaign.playerX
                val dy = s.y - campaign.playerY
                val d2 = dx * dx + dy * dy
                if (d2 < bestDistSq) {
                    bestDistSq = d2
                    best = s
                }
            }
            best
        }

        if (selectedPartyId == null && (nearbyParty != null || nearbySettlement != null)) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
                    .padding(end = 12.dp, bottom = 60.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (nearbyParty != null) {
                    when (nearbyParty.type) {
                        WorldPartyType.CARAVAN -> {
                            if (nearbyParty.isPlayerCaravan) {
                                Button(
                                    onClick = { onSelectParty(nearbyParty.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                                    modifier = Modifier.testTag("proximity_inspect_player_caravan")
                                ) {
                                    Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Inspect ${nearbyParty.name}")
                                }
                            } else {
                                Button(
                                    onClick = { onRaidOrAttackParty(nearbyParty.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                                    modifier = Modifier.testTag("proximity_raid_caravan_button")
                                ) {
                                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Raid ${nearbyParty.name}")
                                }
                                Button(
                                    onClick = { onExtortCaravan(nearbyParty.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight),
                                    modifier = Modifier.testTag("proximity_extort_caravan_button")
                                ) {
                                    Icon(Icons.Default.MonetizationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Demand toll")
                                }
                            }
                        }
                        WorldPartyType.BANDIT -> {
                            Button(
                                onClick = { onRaidOrAttackParty(nearbyParty.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                                modifier = Modifier.testTag("proximity_attack_bandit_button")
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Attack ${nearbyParty.name}")
                            }
                        }
                        WorldPartyType.LORD -> {
                            Button(
                                onClick = { onSelectParty(nearbyParty.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                modifier = Modifier.testTag("proximity_interact_lord_button")
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Interact: ${nearbyParty.name}")
                            }
                        }
                        WorldPartyType.COMMANDER -> {
                            Button(
                                onClick = { onSelectParty(nearbyParty.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                                modifier = Modifier.testTag("proximity_interact_commander_button")
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Orders: ${nearbyParty.name}")
                            }
                        }
                    }
                }
                if (nearbySettlement != null) {
                    Button(
                        onClick = { onEnterSettlement(nearbySettlement.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                        modifier = Modifier.testTag("proximity_enter_settlement_button")
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Enter ${nearbySettlement.name}")
                    }
                }
            }
        }

        // Selected AI World Party Inspector (Tap any Caravan, Lord, or Bandit to interact!)
        val selectedParty = remember(campaign.worldParties, selectedPartyId) {
            selectedPartyId?.let { id -> campaign.worldParties.firstOrNull { it.id == id } }
        }
        if (selectedParty != null) {
            val facName = remember(campaign.factions, selectedParty.factionId) {
                campaign.factions.firstOrNull { it.id == selectedParty.factionId }?.name ?: "Outlaws"
            }
            val hostile = remember(campaign.clan.allegianceFactionId, campaign.factions, selectedParty.factionId) {
                CampaignEngine.isHostileToFaction(campaign, selectedParty.factionId)
            }
            val dist = hypot(selectedParty.x - campaign.playerX, selectedParty.y - campaign.playerY)
            val rel = selectedParty.factionId?.let { campaign.clan.relationWithFactions[it] ?: 0 } ?: -100
            val partyPower = remember(selectedParty.id, selectedParty.troops) {
                CampaignEngine.calculatePartyPower(selectedParty.troops)
            }
            WarPanelCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 56.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                borderColor = if (hostile) CrimsonBanner else BurnishedGold
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedParty.name, style = MaterialTheme.typography.titleLarge, color = PaleGold)
                        val typeLabel = when (selectedParty.type) {
                            WorldPartyType.LORD -> "Warchief Host"
                            WorldPartyType.CARAVAN -> "Trade Caravan"
                            WorldPartyType.BANDIT -> "Raider Band"
                            WorldPartyType.COMMANDER -> "Clan Warband"
                        }
                        Text(
                            "$facName ($typeLabel)  •  ${selectedParty.totalHealthy} Troops  •  Power $partyPower",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AgedScroll
                        )
                        if (selectedParty.factionId != null) {
                            Text(
                                "Faction Relation: ${if (rel >= 0) "+$rel" else "$rel"}  •  Distance: ${dist.toInt()}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hostile) CrimsonBanner else FrostCyan
                            )
                        }
                    }
                    IconButton(onClick = onClearSelectedParty) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgedScroll)
                    }
                }
                Spacer(Modifier.height(10.dp))
                when (selectedParty.type) {
                    WorldPartyType.CARAVAN -> {
                        if (selectedParty.isPlayerCaravan) {
                            val caravanRecord = campaign.clan.caravans.firstOrNull { it.id == selectedParty.caravanId }
                            Text(
                                "Clan Trade Caravan • Leader: ${caravanRecord?.leaderName ?: "Trader"} • Earned: +${caravanRecord?.totalProfitEarned ?: 0}g",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestEmerald
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onChaseParty(selectedParty.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Escort caravan", color = PaleGold)
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onChaseParty(selectedParty.id) },
                                    modifier = Modifier.weight(0.9f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Follow", color = PaleGold)
                                }
                                Button(
                                    onClick = { onExtortCaravan(selectedParty.id) },
                                    modifier = Modifier.weight(1.1f).testTag("extort_caravan_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Demand toll")
                                }
                                Button(
                                    onClick = { onRaidOrAttackParty(selectedParty.id) },
                                    modifier = Modifier.weight(1.2f).testTag("raid_caravan_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Raid caravan!")
                                }
                            }
                        }
                    }
                    WorldPartyType.LORD -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onChaseParty(selectedParty.id) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Intercept", color = PaleGold)
                            }
                            if (selectedParty.factionId != null) {
                                Button(
                                    onClick = { onTalkToParty(selectedParty.id) },
                                    modifier = Modifier.weight(1f).testTag("parley_lord_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Talk")
                                }
                            }
                            Button(
                                onClick = { onRaidOrAttackParty(selectedParty.id) },
                                modifier = Modifier.weight(1f).testTag("attack_lord_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(if (hostile) "Attack!" else "Start war!")
                            }
                        }
                    }
                    WorldPartyType.BANDIT -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { onChaseParty(selectedParty.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Intercept", color = PaleGold)
                            }
                            Button(
                                onClick = { onRaidOrAttackParty(selectedParty.id) },
                                modifier = Modifier.weight(1.2f).testTag("attack_bandit_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner)
                            ) {
                                Text("Attack bandits!")
                            }
                        }
                    }
                    WorldPartyType.COMMANDER -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { onChaseParty(selectedParty.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Escort", color = PaleGold)
                            }
                            selectedParty.commanderId?.let { cid ->
                                Button(
                                    onClick = {
                                        onRecallCommander(cid)
                                        onClearSelectedParty()
                                    },
                                    modifier = Modifier.weight(1.2f).testTag("recall_commander_map_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment)
                                ) {
                                    Text("Recall to warband")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom War-Room Action Bar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            color = ForgedIron.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, IronBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Day/Night Indicator & Time Speed (Continuous Campaign — No Pause)
                val barHour = campaign.hourOfDay.toInt().coerceIn(0, 23)
                val isNightBar = barHour < 5 || barHour >= 21
                val isDuskOrDawnBar = (barHour in 5..7) || (barHour in 18..20)
                val nextSpeed = when (campaign.timeSpeed) {
                    1 -> 2
                    2 -> 3
                    else -> 1
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CutCornerShape(6.dp))
                            .background(
                                when {
                                    isNightBar -> ObsidianNight
                                    isDuskOrDawnBar -> Color(0xFF4A2E1A)
                                    else -> SmokedBronze
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    isNightBar -> FrostCyan
                                    isDuskOrDawnBar -> AmberTorch
                                    else -> BurnishedGold
                                },
                                CutCornerShape(6.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isNightBar -> Icons.Default.Nightlight
                                isDuskOrDawnBar -> Icons.Default.WbTwilight
                                else -> Icons.Default.WbSunny
                            },
                            contentDescription = if (isNightBar) "Night" else if (isDuskOrDawnBar) "Twilight" else "Daylight",
                            tint = when {
                                isNightBar -> FrostCyan
                                isDuskOrDawnBar -> AmberTorch
                                else -> PaleGold
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Surface(
                        onClick = { onSetTimeSpeed(nextSpeed) },
                        shape = CutCornerShape(6.dp),
                        color = if (campaign.timeSpeed > 1) BurnishedGold else SmokedBronze,
                        border = BorderStroke(1.dp, if (campaign.timeSpeed > 1) PaleGold else IronBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("time_speed_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (campaign.timeSpeed >= 3) Icons.Default.FastForward else Icons.Default.Schedule,
                                contentDescription = "Cycle Campaign Speed",
                                tint = if (campaign.timeSpeed > 1) ObsidianNight else PaleGold,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${campaign.timeSpeed}x",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (campaign.timeSpeed > 1) ObsidianNight else BurnishedGold
                            )
                        }
                    }
                }

                // Management tabs
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MapNavChip("Party", Icons.Default.Groups, "nav_party_button") { onOpenPartyAndClan(0) }
                    MapNavChip("Inv", Icons.Default.Inventory2, "nav_inventory_button") { onOpenPartyAndClan(1) }
                    MapNavChip("Hero", Icons.Default.Person, "nav_hero_button") { onOpenPartyAndClan(2) }
                    MapNavChip("Clan", Icons.Default.AccountBalance, "nav_clan_button") { onOpenPartyAndClan(3) }
                    MapNavChip("Nobles", Icons.Default.Favorite, "nav_nobles_button") { onOpenPartyAndClan(4) }
                    MapNavChip("Realm", Icons.Default.Public, "nav_realm_button") { onOpenPartyAndClan(5) }
                }
            }
        }

        // Pre-Battle Briefing Dialog
        if (pendingBriefing != null) {
            AlertDialog(
                onDismissRequest = onDismissBriefing,
                containerColor = SmokedBronze,
                title = {
                    Text(
                        "${pendingBriefing.battleType.label}: ${pendingBriefing.enemyName}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = PaleGold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val scene = if (pendingBriefing.battleType == BattleType.SIEGE_ASSAULT) {
                            LowPolyScene.SIEGE_ASSAULT
                        } else {
                            LowPolyScene.CAMPAIGN_HERO
                        }
                        LowPolySceneBanner(
                            scene = scene,
                            contentDescription = pendingBriefing.battleType.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, IronBorder, RoundedCornerShape(8.dp))
                        )
                        Text(
                            "Your Force Power: ${pendingBriefing.playerTotalPower}  vs  Enemy Power: ${pendingBriefing.enemyTotalPower}",
                            style = MaterialTheme.typography.titleMedium,
                            color = WarmParchment
                        )
                        val enemyCount = pendingBriefing.enemyTroops.sumOf { it.healthyCount }
                        Text(
                            "Enemy Strength: $enemyCount fighting men across ${pendingBriefing.enemyTroops.size} unit types.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AgedScroll
                        )
                        if (pendingBriefing.alliedLordNames.isNotEmpty()) {
                            Text(
                                "Allied Reinforcements Joining: ${pendingBriefing.alliedLordNames.joinToString(", ")}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ForestEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "Lead your warband personally on the 3D tactical field, or send your troops in with auto-resolve.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmParchment
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onLaunchLiveBattle(pendingBriefing) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                        modifier = Modifier.testTag("lead_battle_button")
                    ) {
                        Text("Lead 3d battle")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pendingBriefing.canRetreat) {
                            TextButton(onClick = onDismissBriefing) {
                                Text("Leave", color = AgedScroll)
                            }
                        }
                        OutlinedButton(
                            onClick = onAutoResolveBattle,
                            modifier = Modifier.testTag("auto_resolve_button")
                        ) {
                            Text("Send troops", color = BurnishedGold)
                        }
                    }
                }
            )
        }

        // Warchief Parley Dialog fallback right on the Campaign Map
        val pFacId = parleyFactionId
        if (pFacId != null) {
            val fac = campaign.factions.firstOrNull { it.id == pFacId }
            val myFacId = campaign.clan.allegianceFactionId
            val rel = campaign.clan.relationWithFactions[pFacId] ?: 0
            val atWar = myFacId != null && DiplomacyEngine.getStance(campaign, myFacId, pFacId) == DiplomaticStance.WAR
            AlertDialog(
                onDismissRequest = { parleyFactionId = null },
                containerColor = SmokedBronze,
                title = {
                    Text("Parley: ${parleyPartyName ?: fac?.rulerName ?: "Warchief"}", style = MaterialTheme.typography.headlineSmall, color = PaleGold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${fac?.name ?: "Realm"}  •  Relation: ${if (rel >= 0) "+$rel" else "$rel"}", color = AgedScroll)
                        Text(
                            "Negotiate directly in the field using your Charisma (${campaign.hero.charisma}) & Fame (${campaign.hero.fame}).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmParchment
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onSendGift(pFacId, 300)
                                    parleyFactionId = null
                                },
                                enabled = campaign.playerGold >= 300,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Gift 300g", color = BurnishedGold)
                            }
                            val isRuler = campaign.clan.allegianceType == AllegianceType.RULER
                            if (myFacId != null && isRuler && atWar) {
                                Button(
                                    onClick = {
                                        onProposePeace(pFacId)
                                        parleyFactionId = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald)
                                ) {
                                    Text("Peace envoy")
                                }
                            } else if (myFacId != null && isRuler) {
                                Button(
                                    onClick = {
                                        onDeclareWar(pFacId)
                                        parleyFactionId = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner)
                                ) {
                                    Text("War envoy")
                                }
                            }
                        }
                        if (myFacId != null && campaign.clan.allegianceType != AllegianceType.RULER) {
                            Text(
                                "Only a Sovereign Ruler may dispatch War or Peace Envoys. Counsel your Faction Leader in person.",
                                style = MaterialTheme.typography.labelSmall,
                                color = AgedScroll
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { parleyFactionId = null }) {
                        Text("Close", color = PaleGold)
                    }
                }
            )
        }

        // Battle Result Summary Dialog (from Auto-Resolve)
        if (lastBattleResult != null) {
            BattleResultDialog(result = lastBattleResult, onContinue = onDismissBattleResult)
        }

        // Royal Succession Election Dialog (when Faction Monarch dies)
        campaign.pendingElection?.let { election ->
            RoyalElectionDialog(
                election = election,
                playerInfluence = campaign.clan.influence,
                onCastVote = onCastRoyalVote
            )
        }

        // Dynasty Heir Succession Dialog (when Hero falls in battle or dies of old age)
        if (!campaign.hero.alive) {
            HeirSuccessionDialog(
                campaign = campaign,
                onContinueAsHeir = onContinueAsHeir
            )
        }

        // Main Storyline & Active Quests Dialog
        if (showStoryDialog) {
            StoryAndQuestsDialog(
                campaign = campaign,
                onClaimQuest = onClaimQuest,
                onSkipTutorial = onSkipTutorial,
                onEstablishClan = onEstablishClan,
                onDismiss = { showStoryDialog = false }
            )
        }
    }
}

@Composable
private fun MapJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxDist = 48f

    Box(
        modifier = modifier
            .size(94.dp)
            .clip(CircleShape)
            .background(ObsidianNight.copy(alpha = 0.65f))
            .border(1.5.dp, BurnishedGold.copy(alpha = 0.7f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    while (true) {
                        val event = awaitPointerEvent()
                        val ptr = event.changes.firstOrNull() ?: break
                        if (!ptr.pressed) {
                            knobOffset = Offset.Zero
                            onMove(0f, 0f)
                            ptr.consume()
                            break
                        }
                        val raw = ptr.position - center
                        val len = raw.getDistance()
                        val clamped = if (len > maxDist) raw * (maxDist / len) else raw
                        knobOffset = clamped
                        onMove((clamped.x / maxDist).coerceIn(-1f, 1f), (clamped.y / maxDist).coerceIn(-1f, 1f))
                        ptr.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(38.dp)
                .clip(CircleShape)
                .background(BurnishedGold.copy(alpha = 0.85f))
                .border(1.dp, ObsidianNight, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Navigation, contentDescription = "Move Warband", tint = ObsidianNight, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun MapNavChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = WarmParchment, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = AgedScroll)
    }
}

@Composable
fun BattleResultDialog(
    result: BattleResult,
    onContinue: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onContinue,
        containerColor = SmokedBronze,
        title = {
            Text(
                if (result.victory) "Victory!" else "Defeat",
                style = MaterialTheme.typography.headlineLarge,
                color = if (result.victory) BurnishedGold else CrimsonBanner
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Engagement: ${result.enemyName}", style = MaterialTheme.typography.titleMedium, color = WarmParchment)
                val killed = result.playerLossesKilled.values.sum()
                val wounded = result.playerLossesWounded.values.sum()
                Text("Enemies defeated: ${result.allyKills}", style = MaterialTheme.typography.bodyMedium, color = ForestEmerald)
                Text("Your casualties: $killed slain, $wounded wounded", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                if (result.victory) {
                    HorizontalDivider(color = IronBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Spoils: +${result.lootGold} denars", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                    Text("Renown: +${result.renownGained}  •  Influence: +${result.influenceGained}", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                    val prisonerCount = result.enemyCapturedPrisoners.sumOf { it.count }
                    if (prisonerCount > 0) {
                        Text("Prisoners captured: $prisonerCount", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                    }
                    if (result.enemyCommanderEscaped) {
                        Text("Enemy commander escaped through the retreat zone!", style = MaterialTheme.typography.labelMedium, color = AmberTorch)
                    }
                    Text("XP Earned: +${result.heroXpGained} Hero, +${result.troopXpGained} Troop", style = MaterialTheme.typography.labelMedium, color = WarmParchment)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onContinue,
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("battle_result_continue")
            ) {
                Text("Continue")
            }
        }
    )
}
