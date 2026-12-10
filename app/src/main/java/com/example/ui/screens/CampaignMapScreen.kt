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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.ResourcePill
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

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
    onExitToTitle: () -> Unit
) {
    var canvasSize by remember { mutableStateOf(IntSize(1080, 1920)) }
    var zoom by remember { mutableFloatStateOf(1.15f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var initializedCenter by remember { mutableStateOf(false) }
    var joystickActive by remember { mutableStateOf(false) }
    var showTerritoryOverlay by remember { mutableStateOf(true) }
    var showStoryDialog by remember { mutableStateOf(false) }
    var parleyFactionId by remember { mutableStateOf<String?>(null) }
    var parleyPartyName by remember { mutableStateOf<String?>(null) }

    val latestCampaign by rememberUpdatedState(campaign)
    val effectivePan = if (joystickActive && canvasSize.width > 0) {
        Offset(
            x = canvasSize.width / 2f - campaign.playerX * zoom,
            y = canvasSize.height / 2f - campaign.playerY * zoom
        )
    } else {
        panOffset
    }
    val latestPan by rememberUpdatedState(effectivePan)
    val latestZoom by rememberUpdatedState(zoom)
    val latestOnSelectParty by rememberUpdatedState(onSelectParty)
    val latestOnSelectSettlement by rememberUpdatedState(onSelectSettlement)
    val latestOnMarchToPoint by rememberUpdatedState(onMarchToPoint)

    val mapGeometry = remember { CalradiaStaticGeometry() }
    val labelCache = remember { CalradiaLabelCache() }
    val factionColors = remember(campaign.factions, campaign.hero.bannerColorHex, campaign.hero.bannerSecondaryColorHex) {
        campaign.factions.associate { it.id to Color(it.colorHex) } + mapOf(
            "__player_primary" to Color(campaign.hero.bannerColorHex),
            "__player_secondary" to Color(campaign.hero.bannerSecondaryColorHex)
        )
    }
    val orderedSettlements = remember(campaign.settlements) {
        campaign.settlements.sortedBy {
            when (it.type) {
                SettlementType.VILLAGE -> 0
                SettlementType.CASTLE -> 1
                SettlementType.TOWN -> 2
            }
        }
    }
    val settlementById = remember(campaign.settlements) {
        campaign.settlements.associateBy { it.id }
    }
    val partyTotalHealthy = remember(campaign.playerTroops) {
        CampaignEngine.totalHealthySize(campaign.playerTroops)
    }
    val escortFormations = remember(campaign.playerTroops) {
        campaign.playerTroops.flatMap { st ->
            val tr = WorldCatalog.troops[st.troopId]
            List((st.healthyCount / 4).coerceAtLeast(1)) { tr?.formation ?: TroopFormation.INFANTRY }
        }
    }
    var lastPlayerHeading by remember(campaign.saveId) { mutableFloatStateOf(0f) }
    val moveDx = campaign.targetX - campaign.playerX
    val moveDy = campaign.targetY - campaign.playerY
    if (!campaign.isPaused && hypot(moveDx, moveDy) > 4f) {
        lastPlayerHeading = atan2(moveDy, moveDx)
    }

    LaunchedEffect(canvasSize, campaign.saveId) {
        if (!initializedCenter && canvasSize.width > 0) {
            panOffset = Offset(
                x = canvasSize.width / 2f - campaign.playerX * zoom,
                y = canvasSize.height / 2f - campaign.playerY * zoom
            )
            initializedCenter = true
        }
    }

    LaunchedEffect(pendingFocusCoords, canvasSize) {
        if (pendingFocusCoords != null && canvasSize.width > 0) {
            val targetZoom = zoom.coerceAtLeast(1.55f)
            zoom = targetZoom
            panOffset = Offset(
                x = canvasSize.width / 2f - pendingFocusCoords.first * targetZoom,
                y = canvasSize.height / 2f - pendingFocusCoords.second * targetZoom
            )
            onClearFocusCoords()
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val spriteAtlas = rememberGameSpriteAtlas()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF142A3A))
    ) {
        // 2D Interactive Overworld Map Canvas (Unified gesture handler so taps never get dropped)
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
                            if (pressedCount == 0) {
                                break
                            }
                            if (pressedCount > 1) {
                                wasMultiTouch = true
                                val gestureZoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val oldZoom = zoom
                                val newZoom = (oldZoom * gestureZoom).coerceIn(0.24f, 5.5f)
                                val zoomFactor = newZoom / oldZoom
                                panOffset = centroid - (centroid - panOffset) * zoomFactor + pan
                                zoom = newZoom
                                event.changes.forEach { it.consume() }
                            } else {
                                val change = event.changes.first()
                                val delta = change.positionChange()
                                totalPan += delta
                                if (totalPan.getDistance() > touchSlop) {
                                    movedPastSlop = true
                                }
                                if (movedPastSlop && !wasMultiTouch) {
                                    panOffset += delta
                                    change.consume()
                                }
                            }
                        }

                        if (!wasMultiTouch && !movedPastSlop) {
                            val curCamp = latestCampaign
                            val worldX = (downPos.x - latestPan.x) / latestZoom
                            val worldY = (downPos.y - latestPan.y) / latestZoom

                            val tappedParty = curCamp.worldParties.firstOrNull { p ->
                                p.defeatedUntilDay <= curCamp.day && p.totalHealthy > 0 &&
                                    hypot(p.x - worldX, p.y - worldY) < 40f / latestZoom.coerceAtLeast(0.65f)
                            }
                            if (tappedParty != null) {
                                latestOnSelectParty(tappedParty.id)
                                return@awaitEachGesture
                            }

                            val tappedSettlement = curCamp.settlements.firstOrNull { s ->
                                val r = if (s.type == SettlementType.TOWN) 42f else 34f
                                hypot(s.x - worldX, s.y - worldY) < r / latestZoom.coerceAtLeast(0.65f)
                            }
                            if (tappedSettlement != null) {
                                latestOnSelectSettlement(tappedSettlement.id)
                                return@awaitEachGesture
                            }

                            latestOnMarchToPoint(worldX, worldY)
                        }
                    }
                }
        ) {
            labelCache.syncZoom(zoom)
            val viewBounds = CalradiaViewBounds(
                left = -effectivePan.x / zoom,
                top = -effectivePan.y / zoom,
                right = (size.width - effectivePan.x) / zoom,
                bottom = (size.height - effectivePan.y) / zoom
            )
            withTransform({
                translate(left = effectivePan.x, top = effectivePan.y)
                scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
            }) {
                drawCalradiaTerrain(mapGeometry, labelCache, spriteAtlas, campaign.settlements, factionColors, showTerritoryOverlay, textMeasurer, zoom, viewBounds)
                drawCalradiaTradeRoads(mapGeometry, campaign.settlements, settlementById, viewBounds)
                drawCalradiaBridges(mapGeometry, viewBounds)
                drawCalradiaSettlements(mapGeometry, labelCache, spriteAtlas, orderedSettlements, factionColors, textMeasurer, zoom, viewBounds)
                drawCalradiaWorldParties(
                    geometry = mapGeometry,
                    labelCache = labelCache,
                    atlas = spriteAtlas,
                    parties = campaign.worldParties,
                    factionColors = factionColors,
                    day = campaign.day,
                    textMeasurer = textMeasurer,
                    zoom = zoom,
                    viewBounds = viewBounds,
                    hourOfDay = campaign.hourOfDay,
                    playerBannerColor = Color(campaign.hero.bannerColorHex),
                    playerSecondaryColor = Color(campaign.hero.bannerSecondaryColorHex),
                    playerSigil = campaign.clan.bannerSigil ?: campaign.hero.sigil
                )
                drawPlayerWarbandMarker(mapGeometry, labelCache, spriteAtlas, campaign, partyTotalHealthy, escortFormations, lastPlayerHeading, textMeasurer, zoom)
                drawDayNightLightingOverlay(campaign.hourOfDay, campaign.settlements, campaign.playerX, campaign.playerY, viewBounds)
            }
        }

        // Top HUD Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    HeraldicBannerIcon(
                        sigil = campaign.clan.bannerSigil ?: campaign.hero.sigil,
                        bannerColorHex = campaign.hero.bannerColorHex,
                        secondaryColorHex = campaign.hero.bannerSecondaryColorHex,
                        size = 34.dp,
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
                    ResourcePill(
                        icon = Icons.Default.CalendarToday,
                        value = "Yr${campaign.currentYear} D${campaign.day} ${"%02d".format(hourInt)}h ($dayPhase)",
                        tint = if (dayPhase == "Night") FrostCyan else PaleGold
                    )
                    ResourcePill(
                        icon = Icons.Default.MonetizationOn,
                        value = "${campaign.playerGold}",
                        tint = BurnishedGold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    IconButton(
                        onClick = {
                            SoundManager.playTabSwitch()
                            onOpenEncyclopedia()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianNight.copy(alpha = 0.8f))
                            .border(1.dp, FrostCyan.copy(alpha = 0.7f), CircleShape)
                            .testTag("encyclopedia_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Calradia Encyclopedia", tint = FrostCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            showStoryDialog = true
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianNight.copy(alpha = 0.8f))
                            .border(1.dp, BurnishedGold.copy(alpha = 0.7f), CircleShape)
                            .testTag("story_quests_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Story & Quests", tint = BurnishedGold, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onToggleSoundMute()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianNight.copy(alpha = 0.8f))
                            .border(1.dp, IronBorder, CircleShape)
                            .testTag("sound_toggle_button")
                    ) {
                        Icon(
                            if (campaign.soundMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (campaign.soundMuted) "Unmute Sound" else "Mute Sound",
                            tint = if (campaign.soundMuted) AgedScroll else PaleGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onSaveCampaign,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianNight.copy(alpha = 0.8f))
                            .border(1.dp, IronBorder, CircleShape)
                            .testTag("save_campaign_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save Campaign", tint = BurnishedGold, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onExitToTitle,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianNight.copy(alpha = 0.8f))
                            .border(1.dp, IronBorder, CircleShape)
                    ) {
                        Icon(Icons.Default.Home, contentDescription = "Title Menu", tint = AgedScroll, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Secondary Status Row (Party, Morale, Food, HP)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val partySize = CampaignEngine.totalPartySize(campaign.playerTroops)
                val partyLimit = CampaignEngine.calculatePartyLimit(campaign)
                ResourcePill(
                    icon = Icons.Default.Groups,
                    value = "$partySize/$partyLimit",
                    tint = FrostCyan,
                    modifier = Modifier.clickable { onOpenPartyAndClan(0) }
                )
                ResourcePill(
                    icon = Icons.Default.Favorite,
                    value = "${campaign.hero.currentHp}/${campaign.hero.maxHp}",
                    tint = CrimsonBanner
                )
                ResourcePill(
                    icon = Icons.Default.Restaurant,
                    value = "${CampaignEngine.calculateFoodStock(campaign)}",
                    tint = ForestEmerald
                )
                ResourcePill(
                    icon = Icons.Default.Flag,
                    value = "Age ${campaign.hero.age} • M ${campaign.playerMorale}%",
                    tint = AmberTorch
                )
            }

            // Defend Besieged Player Fief Alert
            val besiegedOwned = remember(campaign.settlements) {
                campaign.settlements.firstOrNull { it.ownedByPlayer && it.isUnderSiege && it.type != SettlementType.VILLAGE }
            }
            if (besiegedOwned != null) {
                Button(
                    onClick = {
                        SoundManager.playWarHorn()
                        onLaunchSiegeDefense(besiegedOwned.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("defend_besieged_fief_button")
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Defend ${besiegedOwned.name} from Siege!", fontWeight = FontWeight.Bold)
                }
            }

            // Chronicle Latest Headline
            campaign.chronicle.firstOrNull()?.let { latest ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianNight.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, IronBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.clickable {
                        SoundManager.playUiClick()
                        onOpenPartyAndClan(5)
                    }
                ) {
                    Text(
                        text = "Day ${latest.day}: ${latest.text}",
                        style = MaterialTheme.typography.labelMedium,
                        color = WarmParchment,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        maxLines = 1
                    )
                }
            }

            // Faction Territory Control Legend & Toggle
            val fiefCounts = remember(campaign.settlements) {
                campaign.settlements.filter { it.type != SettlementType.VILLAGE }.groupingBy { it.factionId }.eachCount()
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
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
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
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
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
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

        // Map Zoom & Recenter Controls (Center-End)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = {
                    SoundManager.playUiClick()
                    val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                    val oldZ = zoom
                    val newZ = (oldZ * 1.32f).coerceIn(0.24f, 5.5f)
                    panOffset = center - (center - panOffset) * (newZ / oldZ)
                    zoom = newZ
                },
                containerColor = SmokedBronze,
                contentColor = PaleGold,
                modifier = Modifier.testTag("map_zoom_in_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Zoom In")
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianNight.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, IronBorder),
                modifier = Modifier.clickable {
                    SoundManager.playUiClick()
                    val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                    val oldZ = zoom
                    val newZ = 1.15f
                    panOffset = center - (center - panOffset) * (newZ / oldZ)
                    zoom = newZ
                }
            ) {
                Text(
                    "${"%.1f".format(zoom)}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = BurnishedGold,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            SmallFloatingActionButton(
                onClick = {
                    SoundManager.playUiClick()
                    val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                    val oldZ = zoom
                    val newZ = (oldZ / 1.32f).coerceIn(0.24f, 5.5f)
                    panOffset = center - (center - panOffset) * (newZ / oldZ)
                    zoom = newZ
                },
                containerColor = SmokedBronze,
                contentColor = PaleGold,
                modifier = Modifier.testTag("map_zoom_out_button")
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom Out")
            }
            SmallFloatingActionButton(
                onClick = {
                    SoundManager.playUiClick()
                    panOffset = Offset(
                        x = canvasSize.width / 2f - campaign.playerX * zoom,
                        y = canvasSize.height / 2f - campaign.playerY * zoom
                    )
                },
                containerColor = SmokedBronze,
                contentColor = BurnishedGold
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Center on Warband")
            }
        }

        // Virtual Map Movement Joystick (Bottom-Left above bottom bar)
        MapJoystick(
            onMove = { dx, dy ->
                val activeNow = hypot(dx, dy) > 0.12f
                if (joystickActive && !activeNow && canvasSize.width > 0) {
                    panOffset = Offset(
                        x = canvasSize.width / 2f - latestCampaign.playerX * zoom,
                        y = canvasSize.height / 2f - latestCampaign.playerY * zoom
                    )
                }
                joystickActive = activeNow
                onJoystickMove(dx, dy)
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 14.dp, bottom = 74.dp)
                .testTag("map_joystick")
        )

        // Proximity Contextual Interaction HUD (Bottom-Right above bottom bar when no inspector card is blocking)
        val nearbyParty = remember(campaign.worldParties, campaign.playerX, campaign.playerY, campaign.day) {
            campaign.worldParties
                .filter { it.defeatedUntilDay <= campaign.day && it.totalHealthy > 0 }
                .map { it to hypot(it.x - campaign.playerX, it.y - campaign.playerY) }
                .filter { it.second < 85f }
                .minByOrNull { it.second }
                ?.first
        }
        val nearbySettlement = remember(campaign.settlements, campaign.playerX, campaign.playerY) {
            campaign.settlements
                .map { it to hypot(it.x - campaign.playerX, it.y - campaign.playerY) }
                .filter { it.second < 62f }
                .minByOrNull { it.second }
                ?.first
        }

        if (selectedPartyId == null && (nearbyParty != null || nearbySettlement != null)) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 14.dp, bottom = 78.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    Text("Demand Toll")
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
        val selectedParty = campaign.worldParties.firstOrNull { it.id == selectedPartyId }
        if (selectedParty != null) {
            val facName = campaign.factions.firstOrNull { it.id == selectedParty.factionId }?.name ?: "Outlaws"
            val hostile = CampaignEngine.isHostileToFaction(campaign, selectedParty.factionId)
            val dist = hypot(selectedParty.x - campaign.playerX, selectedParty.y - campaign.playerY)
            val rel = selectedParty.factionId?.let { campaign.clan.relationWithFactions[it] ?: 0 } ?: -100
            WarPanelCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 82.dp)
                    .widthIn(max = 480.dp)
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
                            "$facName ($typeLabel)  •  ${selectedParty.totalHealthy} Troops  •  Power ${CampaignEngine.calculatePartyPower(selectedParty.troops)}",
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
                                Text("Escort Caravan", color = PaleGold)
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
                                    Text("Demand Toll")
                                }
                                Button(
                                    onClick = { onRaidOrAttackParty(selectedParty.id) },
                                    modifier = Modifier.weight(1.2f).testTag("raid_caravan_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Raid Caravan!")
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
                                Text(if (hostile) "Attack!" else "Start War!")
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
                                Text("Attack Bandits!")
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
                                    Text("Recall to Warband")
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
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Time controls
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(
                        onClick = onTogglePause,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (campaign.isPaused) BurnishedGold else SmokedBronze,
                            contentColor = if (campaign.isPaused) ObsidianNight else WarmParchment
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pause_time_button")
                    ) {
                        Icon(
                            if (campaign.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (campaign.isPaused) "Resume Time" else "Pause Time"
                        )
                    }
                    TextButton(
                        onClick = { onSetTimeSpeed(if (campaign.timeSpeed == 1) 3 else 1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = if (campaign.isPaused) "PAUSED" else "${campaign.timeSpeed}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = BurnishedGold
                        )
                    }
                }

                // Management tabs
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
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
                        style = MaterialTheme.typography.headlineMedium,
                        color = PaleGold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val artRes = if (pendingBriefing.battleType == BattleType.SIEGE_ASSAULT) {
                            R.drawable.img_siege_assault_1796799554460
                        } else {
                            R.drawable.img_campaign_hero_1796779682601
                        }
                        Image(
                            painter = painterResource(id = artRes),
                            contentDescription = pendingBriefing.battleType.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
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
                        Text(
                            "Lead your warband personally on the 2D tactical field, or send your troops in with auto-resolve.",
                            style = MaterialTheme.typography.bodyLarge,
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
                        Text("Lead 2D Battle")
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
                            Text("Send Troops", color = BurnishedGold)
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
                            if (myFacId != null && atWar) {
                                Button(
                                    onClick = {
                                        onProposePeace(pFacId)
                                        parleyFactionId = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald)
                                ) {
                                    Text("Make Peace")
                                }
                            } else if (myFacId != null) {
                                Button(
                                    onClick = {
                                        onDeclareWar(pFacId)
                                        parleyFactionId = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner)
                                ) {
                                    Text("Declare War")
                                }
                            }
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
            .size(104.dp)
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
                .size(40.dp)
                .clip(CircleShape)
                .background(BurnishedGold.copy(alpha = 0.85f))
                .border(1.dp, ObsidianNight, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Navigation, contentDescription = "Move Warband", tint = ObsidianNight, modifier = Modifier.size(18.dp))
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
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = WarmParchment, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = AgedScroll)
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
                if (result.victory) "VICTORY!" else "DEFEAT",
                style = MaterialTheme.typography.headlineLarge,
                color = if (result.victory) BurnishedGold else CrimsonBanner
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Engagement: ${result.enemyName}", style = MaterialTheme.typography.titleMedium, color = WarmParchment)
                val killed = result.playerLossesKilled.values.sum()
                val wounded = result.playerLossesWounded.values.sum()
                Text("Enemies Defeated: ${result.allyKills}", style = MaterialTheme.typography.bodyMedium, color = ForestEmerald)
                Text("Your Casualties: $killed Slain, $wounded Wounded", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                if (result.victory) {
                    HorizontalDivider(color = IronBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Spoils: +${result.lootGold} Denars", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                    Text("Renown: +${result.renownGained}  •  Influence: +${result.influenceGained}", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                    val prisonerCount = result.enemyCapturedPrisoners.sumOf { it.count }
                    if (prisonerCount > 0) {
                        Text("Prisoners Captured: $prisonerCount", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                    }
                    if (result.enemyCommanderEscaped) {
                        Text("Enemy Commander escaped through the Retreat Zone!", style = MaterialTheme.typography.labelMedium, color = AmberTorch)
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
