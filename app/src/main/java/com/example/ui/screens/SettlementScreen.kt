package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.engine.EconomyEngine
import com.example.engine.QuestAndStoryEngine
import com.example.model.*
import com.example.ui.components.ResourcePill
import com.example.ui.components.TroopPortraitCard
import com.example.ui.components.TroopTreeDialog
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettlementScreen(
    campaign: CampaignState,
    settlementId: String,
    onBackToMap: () -> Unit,
    onWaitInSettlement: (String) -> Unit,
    onBesiegeSettlement: (String) -> Unit,
    onBuyGood: (String, TradeGoodId, Int) -> Unit,
    onSellGood: (String, TradeGoodId, Int) -> Unit,
    onBuyGear: (String) -> Unit,
    onRecruitTroop: (String, String, Boolean) -> Unit,
    onHireCompanion: (String, String) -> Unit,
    onRansomPrisoners: () -> Unit,
    onBuyWorkshop: (String, WorkshopType) -> Unit,
    onOpenSmithy: (String) -> Unit,
    onBuyWorkshopPlot: (String, String) -> Unit,
    onConvertWorkshopType: (String, String, WorkshopType) -> Unit,
    onToggleWorkshopWarehouse: (String, String) -> Unit,
    onDepositWorkshopInput: (String, String) -> Unit,
    onCollectWorkshopOutput: (String, String) -> Unit,
    onSellWorkshopPlot: (String, String) -> Unit,
    onFormCaravan: (String, String, Boolean) -> Unit,
    onAcceptQuest: (String) -> Unit,
    onAcceptTypedQuest: (String, QuestType) -> Unit,
    onGatherStoryClue: (String) -> Unit,
    onOpenProfession: (ProfessionKind) -> Unit,
    onClaimQuest: (String) -> Unit,
    onStartTournament: (String) -> Unit,
    onJoinMercenary: (String) -> Unit,
    onSwearVassal: (String) -> Unit,
    onTalkToNoble: (String) -> Unit = {},
    onAcceptNotableQuest: (String, SettlementNotable, QuestType) -> Unit = { _, _, _ -> },
    onTalkToCompanion: (String) -> Unit = {},
    onToggleRestInSettlement: (String) -> Unit = {}
) {
    BackHandler {
        SoundManager.playUiClick()
        onBackToMap()
    }

    val settlement = campaign.settlements.firstOrNull { it.id == settlementId }
    if (settlement == null) {
        onBackToMap()
        return
    }

    val faction = campaign.factions.firstOrNull { it.id == settlement.factionId }
    val relation = campaign.clan.relationWithFactions[settlement.factionId] ?: 0
    val isHostile = CampaignEngine.isHostileToFaction(campaign, settlement.factionId)

    var selectedTab by remember { mutableIntStateOf(0) }
    var showMerchantHall by remember(settlement.id) { mutableStateOf(false) }
    var showTavernHall by remember(settlement.id) { mutableStateOf(false) }
    var showGreatHall by remember(settlement.id) { mutableStateOf(false) }
    var activeNotableDialog by remember(settlement.id) { mutableStateOf<SettlementNotable?>(null) }
    val tabs = listOf("Market", "Recruit", "Tavern", "Keep & Arena")

    activeNotableDialog?.let { notable ->
        SettlementNotableDialog(
            campaign = campaign,
            settlement = settlement,
            notable = notable,
            onDismiss = { activeNotableDialog = null },
            onAcceptNotableQuest = { qType -> onAcceptNotableQuest(settlement.id, notable, qType) },
            onClaimQuest = onClaimQuest,
            onGatherStoryClue = { onGatherStoryClue(settlement.id) }
        )
    }

    if (showMerchantHall) {
        MerchantHallDialog(
            campaign = campaign,
            settlement = settlement,
            onDismiss = { showMerchantHall = false }
        )
    }

    if (showTavernHall) {
        TavernHallDialog(
            campaign = campaign,
            settlement = settlement,
            onDismiss = { showTavernHall = false },
            onHireCompanion = onHireCompanion,
            onTalkToCompanion = onTalkToCompanion,
            onRansomPrisoners = onRansomPrisoners,
            onRecruitMercenary = { troopId -> onRecruitTroop(settlement.id, troopId, true) },
            onTalkToKeeper = { keeper ->
                showTavernHall = false
                activeNotableDialog = keeper
            },
            onWorkTavern = {
                showTavernHall = false
                onOpenProfession(ProfessionKind.BARTENDER)
            }
        )
    }

    if (showGreatHall) {
        GreatHallDialog(
            campaign = campaign,
            settlement = settlement,
            faction = faction,
            onDismiss = { showGreatHall = false },
            onTalkToNoble = { nobleId ->
                showGreatHall = false
                onTalkToNoble(nobleId)
            },
            onJoinMercenary = onJoinMercenary,
            onSwearVassal = onSwearVassal
        )
    }

    Scaffold(
        containerColor = ObsidianNight,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgedIron)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onBackToMap()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Leave Settlement", tint = WarmParchment)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(settlement.name, style = MaterialTheme.typography.titleLarge, color = PaleGold)
                        Text(
                            "${settlement.type.label} • ${faction?.name ?: "Independent"} • Warchief: ${settlement.ownerName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                    }
                    val isRestingHere = campaign.waitingInSettlementId == settlement.id && !campaign.isPaused
                    val hh = campaign.hourOfDay.toInt().coerceIn(0, 23)
                    val clockText = String.format(Locale.US, "D%d %02d:00", campaign.day, hh)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isRestingHere) ForestEmerald.copy(alpha = 0.25f) else ObsidianNight.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, if (isRestingHere) ForestEmerald else IronBorder),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (isRestingHere) Icons.Default.Hotel else Icons.Default.PauseCircle,
                                contentDescription = if (isRestingHere) "Resting, time running" else "Time paused in settlement",
                                tint = if (isRestingHere) ForestEmerald else AmberTorch,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                if (isRestingHere) "$clockText • Resting" else "$clockText • Paused",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRestingHere) ForestEmerald else AgedScroll,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    ResourcePill(icon = Icons.Default.MonetizationOn, value = "${campaign.playerGold}", tint = BurnishedGold)
                }

                // Quick Settlement Stats & Hall Access
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        ResourcePill(icon = Icons.AutoMirrored.Filled.TrendingUp, value = "Prosp ${settlement.prosperity}", tint = ForestEmerald)
                    }
                    item {
                        val garrisonCount = settlement.garrison.sumOf { it.healthyCount } + settlement.militia
                        ResourcePill(icon = Icons.Default.Security, value = "Garr $garrisonCount", tint = FrostCyan)
                    }
                    item {
                        OutlinedButton(
                            onClick = {
                                SoundManager.playUiClick()
                                showMerchantHall = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("merchant_hall_button")
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = "Merchant Hall", tint = BurnishedGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Merchant hall", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    item {
                        val hereCount = settlement.tavernCompanionIds.count { it !in campaign.clan.companionIds }
                        OutlinedButton(
                            onClick = {
                                SoundManager.playUiClick()
                                showTavernHall = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("tavern_hall_button")
                        ) {
                            Icon(Icons.Default.LocalBar, contentDescription = "Tavern", tint = AmberTorch, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (hereCount > 0) "Tavern ($hereCount)" else "Tavern",
                                color = AmberTorch,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (settlement.type != SettlementType.VILLAGE) {
                        item {
                            val hallCount = campaign.nobles.count { it.alive && it.currentLocationId == settlement.id }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    showGreatHall = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("great_hall_button")
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = "Great Hall", tint = FrostCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (hallCount > 0) "Great Hall ($hallCount)" else "Great Hall",
                                    color = FrostCyan,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    item {
                        val isRestingHere = campaign.waitingInSettlementId == settlement.id && !campaign.isPaused
                        if (isRestingHere) {
                            Button(
                                onClick = {
                                    SoundManager.playUiClick()
                                    onToggleRestInSettlement(settlement.id)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("toggle_rest_settlement_button")
                            ) {
                                Icon(Icons.Default.Pause, contentDescription = "Stop Resting", modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop resting", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    onToggleRestInSettlement(settlement.id)
                                },
                                border = BorderStroke(1.dp, PaleGold.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("toggle_rest_settlement_button")
                            ) {
                                Icon(Icons.Default.Hotel, contentDescription = "Rest & Heal", tint = PaleGold, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Rest & heal", color = PaleGold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (!settlement.ownedByPlayer && settlement.type != SettlementType.VILLAGE) {
                        item {
                            Button(
                                onClick = {
                                    SoundManager.playWarHorn()
                                    onBesiegeSettlement(settlement.id)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isHostile) CrimsonBanner else AmberTorch
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("besiege_button")
                            ) {
                                Text(if (isHostile) "Assault" else "Siege", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = ForgedIron,
                    contentColor = BurnishedGold
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = {
                                SoundManager.playTabSwitch()
                                selectedTab = idx
                            },
                            text = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        ) {
            when (selectedTab) {
                0 -> MarketTab(campaign, settlement, relation, onBuyGood, onSellGood, onBuyGear)
                1 -> RecruitTab(campaign, settlement, onRecruitTroop)
                2 -> TavernTab(
                    campaign = campaign,
                    settlement = settlement,
                    onHireCompanion = onHireCompanion,
                    onTalkToCompanion = onTalkToCompanion,
                    onRansomPrisoners = onRansomPrisoners,
                    onRecruitMercenary = { troopId -> onRecruitTroop(settlement.id, troopId, true) },
                    onTalkToKeeper = { keeper -> activeNotableDialog = keeper },
                    onOpenBartenderWork = { onOpenProfession(ProfessionKind.BARTENDER) }
                )
                3 -> KeepAndArenaTab(
                    campaign, settlement, faction,
                    onOpenSmithy,
                    onBuyWorkshopPlot, onConvertWorkshopType,
                    onToggleWorkshopWarehouse, onDepositWorkshopInput,
                    onCollectWorkshopOutput, onSellWorkshopPlot,
                    onFormCaravan,
                    onAcceptQuest, onAcceptTypedQuest,
                    onGatherStoryClue, onOpenProfession, onClaimQuest,
                    onStartTournament, onJoinMercenary, onSwearVassal,
                    onTalkToNoble, onAcceptNotableQuest
                )
            }
        }
    }
}

@Composable
private fun MarketTab(
    campaign: CampaignState,
    settlement: Settlement,
    relation: Int,
    onBuyGood: (String, TradeGoodId, Int) -> Unit,
    onSellGood: (String, TradeGoodId, Int) -> Unit,
    onBuyGear: (String) -> Unit
) {
    var showGear by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showGear,
                    onClick = {
                        SoundManager.playTabSwitch()
                        showGear = false
                    },
                    label = { Text("Trade goods") }
                )
                if (settlement.type != SettlementType.VILLAGE) {
                    FilterChip(
                        selected = showGear,
                        onClick = {
                            SoundManager.playTabSwitch()
                            showGear = true
                        },
                        label = { Text("Armory & stables") }
                    )
                }
            }
        }

        if (!showGear) {
            item {
                val tradeTip = remember(settlement.id, campaign.day) {
                    EconomyEngine.tradeHintForSettlement(campaign, settlement)
                }
                if (settlement.lastSupplyNote.isNotBlank() || tradeTip.isNotBlank()) {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = FrostCyan.copy(alpha = 0.65f)) {
                        if (settlement.lastSupplyNote.isNotBlank()) {
                            Text(
                                "Market Supply Chain: ${settlement.lastSupplyNote}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FrostCyan
                            )
                        }
                        if (tradeTip.isNotBlank()) {
                            Text(
                                tradeTip,
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestEmerald
                            )
                        }
                    }
                }
            }
            items(TradeGoodId.entries) { good ->
                val entry = settlement.market[good.name] ?: return@items
                val buyPrice = EconomyEngine.calculateBuyPrice(entry, campaign.hero.trade, campaign.hero.culture, relation)
                val sellPrice = EconomyEngine.calculateSellPrice(entry, campaign.hero.trade, campaign.hero.culture, relation)
                val owned = campaign.inventoryGoods[good.name] ?: 0
                val tag = EconomyEngine.priceRatioTag(entry)
                val tagColor = when (tag) {
                    EconomyEngine.PriceTag.BARGAIN -> ForestEmerald
                    EconomyEngine.PriceTag.FAIR -> AgedScroll
                    EconomyEngine.PriceTag.EXPENSIVE -> CrimsonBanner
                }

                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(good.displayName, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                if (good.isFood) {
                                    Text("Food", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
                                }
                            }
                            Text(
                                "Stock: ${entry.stock} • Supply ${entry.dailySupply}/d • Demand ${entry.dailyDemand}/d • Carry: $owned",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                            Text(
                                "Buy: ${buyPrice}g  |  Sell: ${sellPrice}g  (${tag.name})",
                                style = MaterialTheme.typography.labelMedium,
                                color = tagColor
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = { onBuyGood(settlement.id, good, 1) },
                                    enabled = entry.stock > 0 && campaign.playerGold >= buyPrice,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text("+1") }
                                OutlinedButton(
                                    onClick = { onBuyGood(settlement.id, good, 5) },
                                    enabled = entry.stock > 0 && campaign.playerGold >= buyPrice,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text("+5") }
                            }
                            if (owned > 0) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Button(
                                        onClick = { onSellGood(settlement.id, good, 1) },
                                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("Sell 1") }
                                    Button(
                                        onClick = { onSellGood(settlement.id, good, owned) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("All") }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(WorldCatalog.equipmentCatalog.values.toList(), key = { it.id }) { item ->
                val isOwned = item.id in campaign.ownedEquipmentIds
                val isEquipped = item.id == campaign.hero.weaponId ||
                    item.id == campaign.hero.armorId ||
                    item.id == campaign.hero.shieldId ||
                    item.id == campaign.hero.mountId
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.name} (${item.slot.label})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text(item.description, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                            val stats = buildList {
                                if (item.attackBonus > 0) add("+${item.attackBonus} Atk")
                                if (item.armorBonus > 0) add("+${item.armorBonus} Arm")
                                if (item.speedBonus != 0f) add("${if (item.speedBonus > 0) "+" else ""}${item.speedBonus.toInt()} Spd")
                            }.joinToString("  •  ")
                            Text(stats, style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                        }
                        Button(
                            onClick = { onBuyGear(item.id) },
                            enabled = !isEquipped && (isOwned || campaign.playerGold >= item.price),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isEquipped) IronBorder else if (isOwned) RoyalBlue else BurnishedGold,
                                contentColor = if (isOwned || isEquipped) WarmParchment else ObsidianNight
                            )
                        ) {
                            Text(
                                when {
                                    isEquipped -> "Equipped"
                                    isOwned -> "Equip"
                                    else -> "${item.price}g"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecruitTab(
    campaign: CampaignState,
    settlement: Settlement,
    onRecruitTroop: (String, String, Boolean) -> Unit
) {
    val partySize = CampaignEngine.totalPartySize(campaign.playerTroops)
    val partyLimit = CampaignEngine.calculatePartyLimit(campaign)
    var troopTreeTarget by remember(settlement.id) { mutableStateOf<Pair<CultureId?, String?>?>(null) }

    troopTreeTarget?.let { (culture, troopId) ->
        TroopTreeDialog(
            initialCulture = culture,
            highlightTroopId = troopId,
            onDismiss = { troopTreeTarget = null }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Warband Capacity: $partySize / $partyLimit",
                    style = MaterialTheme.typography.titleMedium,
                    color = PaleGold
                )
                OutlinedButton(
                    onClick = {
                        SoundManager.playUiClick()
                        troopTreeTarget = settlement.culture to null
                    },
                    border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.8f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("recruit_troop_tree_button")
                ) {
                    Icon(
                        Icons.Default.AccountTree,
                        contentDescription = "Open Troop Upgrade Tree",
                        tint = BurnishedGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Troop Tree", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                }
            }
        }

        item {
            Text("Local volunteers (${settlement.culture.displayName})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }

        val entries = settlement.recruitPool.entries.toList()
        if (entries.isEmpty() || entries.all { it.value <= 0 }) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No fresh recruits available right now. Check back in a few days.", color = AgedScroll)
                }
            }
        } else {
            items(entries) { (troopId, count) ->
                val troop = WorldCatalog.troops[troopId] ?: return@items
                if (count <= 0) return@items
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TroopPortraitCard(
                            troop = troop,
                            width = 84.dp,
                            height = 63.dp,
                            showName = false,
                            onClick = { troopTreeTarget = troop.culture to troop.id }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(troop.name, style = MaterialTheme.typography.titleMedium, color = PaleGold, maxLines = 1)
                            Text(
                                "T${troop.tier} ${troop.formation.label}  •  Avail: $count",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                            Text(
                                "HP ${troop.maxHp} • Atk ${troop.attack} • Arm ${troop.armor} • ${troop.wage}g/d",
                                style = MaterialTheme.typography.labelSmall,
                                color = FrostCyan
                            )
                        }
                        Button(
                            onClick = { onRecruitTroop(settlement.id, troopId, false) },
                            enabled = partySize < partyLimit && campaign.playerGold >= troop.recruitCost,
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("recruit_${troopId}_button")
                        ) {
                            Text("Hire\n${troop.recruitCost}g", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (settlement.tavernMercenaries.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Tavern mercenaries", style = MaterialTheme.typography.labelLarge, color = AmberTorch)
            }
            items(settlement.tavernMercenaries) { merc ->
                val troop = WorldCatalog.troops[merc.troopId] ?: return@items
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TroopPortraitCard(
                            troop = troop,
                            width = 84.dp,
                            height = 63.dp,
                            showName = false,
                            onClick = { troopTreeTarget = troop.culture to troop.id }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(troop.name, style = MaterialTheme.typography.titleMedium, color = PaleGold, maxLines = 1)
                            Text("T${troop.tier} ${troop.formation.label} • Avail: ${merc.healthyCount}", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            Text("Veteran sellsword • Wage ${troop.wage}g/d", style = MaterialTheme.typography.labelSmall, color = AmberTorch)
                        }
                        Button(
                            onClick = { onRecruitTroop(settlement.id, merc.troopId, true) },
                            enabled = partySize < partyLimit && campaign.playerGold >= troop.recruitCost,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("recruit_merc_${merc.troopId}_button")
                        ) {
                            Text("Hire\n${troop.recruitCost}g", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TavernTab(
    campaign: CampaignState,
    settlement: Settlement,
    onHireCompanion: (String, String) -> Unit,
    onTalkToCompanion: (String) -> Unit,
    onRansomPrisoners: () -> Unit,
    onRecruitMercenary: (String) -> Unit,
    onTalkToKeeper: (SettlementNotable) -> Unit,
    onOpenBartenderWork: () -> Unit
) {
    val companionsHere = settlement.tavernCompanionIds.mapNotNull { id ->
        WorldCatalog.findCommander(campaign, id)
    }.filter { it.id !in campaign.clan.companionIds }
    val tavernKeeper = remember(settlement.id, settlement.tavernCompanionIds, settlement.prosperity) {
        QuestAndStoryEngine.tavernKeeperForTown(settlement)
    }
    val localNotables = remember(settlement.id, settlement.prosperity, settlement.raidedUntilDay, settlement.isUnderSiege) {
        QuestAndStoryEngine.notablesForSettlement(settlement)
    }
    val prisonerCount = CampaignEngine.totalPrisonerSize(campaign.playerPrisoners)
    val partySize = CampaignEngine.totalPartySize(campaign.playerTroops)
    val partyLimit = CampaignEngine.calculatePartyLimit(campaign)

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            LowPolySceneBanner(
                scene = LowPolyScene.TAVERN_HALL,
                contentDescription = "${settlement.name} Tavern Hall",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.5.dp, IronBorder, RoundedCornerShape(10.dp))
            )
        }

        // Tavernkeeper NPC (Rumors & Local Quests)
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = AmberTorch) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LowPolyPortrait(
                        culture = tavernKeeper.culture,
                        isFemale = tavernKeeper.isFemale,
                        age = 42,
                        seed = tavernKeeper.name.hashCode(),
                        contentDescription = tavernKeeper.name,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, AmberTorch, RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${tavernKeeper.name} — Tavernkeeper", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(
                            "Local Rumors, Contracts & Drinks in ${settlement.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                    }
                    Button(
                        onClick = { SoundManager.playUiClick(); onTalkToKeeper(tavernKeeper) },
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                        modifier = Modifier.testTag("talk_tavernkeeper_${settlement.id}")
                    ) {
                        Text("Speak", fontWeight = FontWeight.Bold)
                    }
                }
                if (settlement.type == SettlementType.TOWN) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { SoundManager.playUiClick(); onOpenBartenderWork() },
                        modifier = Modifier.fillMaxWidth().testTag("tavern_work_bartender")
                    ) {
                        Text("Work shift as tavern keeper (earn denars & trade xp)", color = FrostCyan, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (settlement.type == SettlementType.TOWN) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ransom broker", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text("Prisoners in chains: $prisonerCount", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                        }
                        Button(
                            onClick = onRansomPrisoners,
                            enabled = prisonerCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
                        ) {
                            Text("Ransom all")
                        }
                    }
                }
            }
        }

        item {
            Text(
                "TRAVELERS IN THIS TAVERN (${companionsHere.size} Here • Squad ${campaign.clan.companionIds.size}/${CampaignEngine.maxCompanionLimit(campaign)})",
                style = MaterialTheme.typography.labelLarge,
                color = BurnishedGold
            )
        }

        if (companionsHere.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (settlement.type == SettlementType.TOWN) {
                            "No wandering captains are sitting by the hearth today. Travelers arrive & rotate across town taverns every couple of days."
                        } else {
                            "Wandering captains gather at major Town Taverns. Check the local notables below for work nearby."
                        },
                        color = AgedScroll
                    )
                }
            }
        } else {
            items(companionsHere, key = { it.id }) { comp ->
                val cost = comp.hireCost
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LowPolyPortrait(
                                culture = comp.culture,
                                seed = comp.id.hashCode(),
                                contentDescription = comp.name,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, BurnishedGold, RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${comp.name} ${comp.epithet}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                Text(
                                    "${comp.culture.displayName} • ${comp.specialty.label} • ${comp.personalityTag.ifBlank { "Traveler" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BurnishedGold
                                )
                            }
                        }
                        Text(comp.bio, style = MaterialTheme.typography.bodySmall, color = WarmParchment)
                        Text(
                            "Bonuses: +${comp.leadershipBonus} Lead • +${comp.medicineBonus} Med • +${comp.tradeBonus} Trade • +${comp.tacticsBonus} Tactics",
                            style = MaterialTheme.typography.labelSmall,
                            color = FrostCyan
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { SoundManager.playUiClick(); onTalkToCompanion(comp.id) },
                                modifier = Modifier.weight(1f).testTag("talk_tavern_companion_${comp.id}")
                            ) {
                                Text("Speak & hear story", color = FrostCyan, style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { onHireCompanion(settlement.id, comp.id) },
                                enabled = campaign.playerGold >= cost,
                                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                modifier = Modifier.weight(1f).testTag("hire_commander_${comp.id}")
                            ) {
                                Text("Hire ${cost}g", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        if (settlement.tavernMercenaries.isNotEmpty()) {
            item {
                Text("Sellswords at the bar", style = MaterialTheme.typography.labelLarge, color = AmberTorch)
            }
            items(settlement.tavernMercenaries) { merc ->
                val troop = WorldCatalog.troops[merc.troopId] ?: return@items
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TroopPortraitCard(
                            troop = troop,
                            width = 72.dp,
                            height = 54.dp,
                            showName = false
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${troop.name} (T${troop.tier})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text("Available: ${merc.healthyCount} • Hire ${troop.recruitCost}g each", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        }
                        Button(
                            onClick = { onRecruitMercenary(merc.troopId) },
                            enabled = partySize < partyLimit && campaign.playerGold >= troop.recruitCost,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Hire ${troop.recruitCost}g")
                        }
                    }
                }
            }
        }

        if (localNotables.isNotEmpty()) {
            item {
                Text("Settlement quest givers (${localNotables.size})", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
            }
            items(localNotables, key = { "tav_not_${it.id}" }) { notable ->
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${notable.name} — ${notable.roleTitle}", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                            Text(notable.factionTraitLabel, style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                        }
                        OutlinedButton(
                            onClick = { SoundManager.playUiClick(); onTalkToKeeper(notable) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Seek task", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeepAndArenaTab(
    campaign: CampaignState,
    settlement: Settlement,
    faction: Faction?,
    onOpenSmithy: (String) -> Unit,
    onBuyWorkshopPlot: (String, String) -> Unit,
    onConvertWorkshopType: (String, String, WorkshopType) -> Unit,
    onToggleWorkshopWarehouse: (String, String) -> Unit,
    onDepositWorkshopInput: (String, String) -> Unit,
    onCollectWorkshopOutput: (String, String) -> Unit,
    onSellWorkshopPlot: (String, String) -> Unit,
    onFormCaravan: (String, String, Boolean) -> Unit,
    onAcceptQuest: (String) -> Unit,
    onAcceptTypedQuest: (String, QuestType) -> Unit,
    onGatherStoryClue: (String) -> Unit,
    onOpenProfession: (ProfessionKind) -> Unit,
    onClaimQuest: (String) -> Unit,
    onStartTournament: (String) -> Unit,
    onJoinMercenary: (String) -> Unit,
    onSwearVassal: (String) -> Unit,
    onTalkToNoble: (String) -> Unit,
    onAcceptNotableQuest: (String, SettlementNotable, QuestType) -> Unit
) {
    val activeHere = campaign.activeQuests.firstOrNull { it.giverSettlementId == settlement.id }
    var showCaravanDialog by remember { mutableStateOf(false) }
    var activeNotable by remember(settlement.id) { mutableStateOf<SettlementNotable?>(null) }
    val settlementNotables = remember(settlement.id, settlement.prosperity, settlement.raidedUntilDay, settlement.isUnderSiege) {
        QuestAndStoryEngine.notablesForSettlement(settlement)
    }
    val warchiefsInCourt = remember(campaign.nobles, settlement.id) {
        campaign.nobles.filter { n ->
            n.alive && n.currentLocationId == settlement.id
        }
    }

    activeNotable?.let { notable ->
        SettlementNotableDialog(
            campaign = campaign,
            settlement = settlement,
            notable = notable,
            onDismiss = { activeNotable = null },
            onAcceptNotableQuest = { qType -> onAcceptNotableQuest(settlement.id, notable, qType) },
            onClaimQuest = onClaimQuest,
            onGatherStoryClue = { onGatherStoryClue(settlement.id) }
        )
    }

    if (showCaravanDialog) {
        FormCaravanDialog(
            campaign = campaign,
            settlementName = settlement.name,
            settlementId = settlement.id,
            onDismiss = { showCaravanDialog = false },
            onFormCaravan = onFormCaravan
        )
    }

    val availableProfessions = remember(settlement.type) {
        buildList {
            if (settlement.type == SettlementType.TOWN) add(ProfessionKind.BARTENDER)
            if (settlement.type == SettlementType.VILLAGE) add(ProfessionKind.VILLAGE_FARMER)
            if (settlement.type != SettlementType.VILLAGE) add(ProfessionKind.BLACKSMITH)
            add(ProfessionKind.CARGO_HAULER)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            val taxInfo = remember(settlement, campaign.factions, campaign.settlements, campaign.day) {
                EconomyEngine.calculateSettlementTaxBreakdown(campaign, settlement)
            }
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = FrostCyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Taxation & governance ledger", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                    Text(
                        "${if (taxInfo.netDailyIncome >= 0) "+" else ""}${taxInfo.netDailyIncome}g/day",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (taxInfo.netDailyIncome >= 0) ForestEmerald else CrimsonBanner,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Loyalty: ${settlement.loyalty}% (${String.format(Locale.US, "%.2fx", taxInfo.loyaltyMultiplier)})  •  Security: ${settlement.security}% (${String.format(Locale.US, "%.2fx", taxInfo.securityMultiplier)})  •  Tax Rate: ${(faction?.taxRatePct ?: 15)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = FrostCyan
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        settlement.isUnderSiege -> "UNDER SIEGE: Taxes & market tariffs halted until blockade is lifted."
                        settlement.type == SettlementType.VILLAGE && settlement.raidedUntilDay > campaign.day ->
                            "RAIDED: Hearth dues suspended until Day ${settlement.raidedUntilDay}."
                        settlement.type == SettlementType.VILLAGE ->
                            "Village Hearth Tax: +${taxInfo.grossBeforeUpkeep}g/day (supports parent fief)"
                        else -> {
                            val villageText = if (taxInfo.raidedVillageCount > 0) {
                                "${taxInfo.villageDues}g (${taxInfo.raidedVillageCount}/${taxInfo.boundVillageCount} raided)"
                            } else {
                                "${taxInfo.villageDues}g (${taxInfo.boundVillageCount} villages)"
                            }
                            "Property: ${taxInfo.propertyTax}g  •  Tariffs: ${taxInfo.tradeTariffs}g  •  Villages: $villageText"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (settlement.isUnderSiege || settlement.raidedUntilDay > campaign.day) CrimsonBanner else AgedScroll
                )
                if (settlement.type != SettlementType.VILLAGE) {
                    Text(
                        "Gross Yield: ${taxInfo.grossBeforeUpkeep}g  •  Garrison Upkeep: -${taxInfo.garrisonUpkeep}g" +
                            if (taxInfo.inefficiencyCutPct > 0) "  •  Tax Inefficiency: -${taxInfo.inefficiencyCutPct}%" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (taxInfo.inefficiencyCutPct > 0) AmberTorch else BurnishedGold
                    )
                }
            }
        }
        if (settlement.type != SettlementType.VILLAGE) {
            item {
                val heroStam = campaign.smithing.staminaByChar["Hero"] ?: 100
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = AmberTorch) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Calradian smithy & forge", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                            Text(
                                "Smelt loot, refine ingots, forge custom RNG weapons (Cracked -> Legendary) & take Town Orders. Stamina: $heroStam/100",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                SoundManager.playUiClick()
                                onOpenSmithy(settlement.id)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight),
                            modifier = Modifier.testTag("open_smithy_button")
                        ) {
                            Text("Open smithy", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (settlement.type == SettlementType.TOWN) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Grand arena tournament", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                            Text(
                                "3-round Game bracket with wagering! Win rare gear, Denars & Fame.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        }
                        Button(
                            onClick = {
                                SoundManager.playUiClick()
                                onStartTournament(settlement.id)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner),
                            modifier = Modifier.testTag("enter_tournament_button")
                        ) {
                            Text("Enter arena")
                        }
                    }
                }
            }
        }

        // Main Story: Neretzes' Dragon Banner Investigation
        if (!campaign.story.dragonBannerAssembled && settlement.type != SettlementType.VILLAGE) {
            val alreadyAskedCulture = settlement.culture.name in campaign.story.spokeWithCultureIds
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = RoyalBlue) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Main Story: Dragon Banner (${campaign.story.cluesGathered}/3)", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text(
                                if (alreadyAskedCulture) "Already questioned ${settlement.culture.displayName} elders."
                                else "Question ${settlement.name} veterans about Emperor Neretzes' Battle of Pendraic.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                        }
                        Button(
                            onClick = {
                                SoundManager.playUiClick()
                                onGatherStoryClue(settlement.id)
                            },
                            enabled = !alreadyAskedCulture,
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                            modifier = Modifier.testTag("gather_story_clue_button")
                        ) {
                            Text(if (alreadyAskedCulture) "Asked" else "Investigate")
                        }
                    }
                }
            }
        }

        // Dedicated Professions & Minigames
        item {
            Text("Local professions & work minigames", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }
        items(availableProfessions, key = { it.name }) { prof ->
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prof.title, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(prof.subtitle, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                    }
                    Button(
                        onClick = {
                            SoundManager.playUiClick()
                            onOpenProfession(prof)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                        modifier = Modifier.testTag("work_profession_${prof.name}")
                    ) {
                        Text("Work")
                    }
                }
            }
        }

        // Quests
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Text("Local contracts & warfare quests", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                Spacer(Modifier.height(6.dp))
                if (activeHere != null) {
                    Text(activeHere.title, style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
                    Text(activeHere.description, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    Text(
                        "Progress: ${activeHere.progress} / ${activeHere.targetCount}  •  Reward: ${activeHere.rewardGold}g, +${activeHere.rewardRenown} Renown",
                        style = MaterialTheme.typography.labelMedium,
                        color = FrostCyan
                    )
                    if (activeHere.progress >= activeHere.targetCount) {
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = {
                                SoundManager.playCoins()
                                onClaimQuest(activeHere.id)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald)
                        ) {
                            Text("Claim reward")
                        }
                    }
                } else {
                    Text("Choose a settlement contract or ask local warchiefs for war aid:", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    Spacer(Modifier.height(8.dp))
                    val questChoices = listOf(
                        QuestType.HUNT_BANDITS to "Bandits (680g)",
                        QuestType.DELIVER_GRAIN to "Grain (520g)",
                        QuestType.ESCORT_CARGO to "Freight Haul (780g)",
                        QuestType.RESCUE_CAPTIVE to "Rescue Kin (920g)",
                        QuestType.AID_IN_WAR to "Aid in War (+14 Favor)"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(questChoices) { (qType, label) ->
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    onAcceptTypedQuest(settlement.id, qType)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("accept_quest_${qType.name}")
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                            }
                        }
                        item {
                            TextButton(onClick = {
                                SoundManager.playUiClick()
                                onAcceptQuest(settlement.id)
                            }) {
                                Text("Random", color = PaleGold)
                            }
                        }
                    }
                }
            }
        }

        // Settlement Notables (Bannerlord NPC Quest Givers)
        item {
            Text("Settlement notables (${settlementNotables.size})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }
        items(settlementNotables, key = { it.id }) { notable ->
            val notableQuestHere = campaign.activeQuests.firstOrNull {
                it.giverSettlementId == settlement.id && it.giverNotableName == notable.name
            }
            WarPanelCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (notableQuestHere != null) ForestEmerald else IronBorder
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LowPolyPortrait(
                        culture = notable.culture,
                        isFemale = notable.isFemale,
                        age = 40,
                        seed = notable.id.hashCode(),
                        contentDescription = notable.name,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, BurnishedGold, RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${notable.name} — ${notable.roleTitle}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(notable.factionTraitLabel, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        if (notableQuestHere != null) {
                            Text(
                                "Active Quest: ${notableQuestHere.progress}/${notableQuestHere.targetCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Button(
                        onClick = {
                            SoundManager.playUiClick()
                            activeNotable = notable
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                        modifier = Modifier.testTag("talk_notable_${notable.id}")
                    ) {
                        Text("Talk", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Warchiefs & Nobles Resting in Great Hall
        item {
            Text(
                "GREAT HALL COURT (${warchiefsInCourt.size} Present)",
                style = MaterialTheme.typography.labelLarge,
                color = BurnishedGold
            )
        }
        if (warchiefsInCourt.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No nobles are resting in ${settlement.name}'s Great Hall right now. Check the Encyclopedia for their last-seen whereabouts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AgedScroll
                    )
                }
            }
        } else {
            items(warchiefsInCourt, key = { it.id }) { noble ->
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = if (noble.isRuler) BurnishedGold else IronBorder) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LowPolyNoblePortrait(
                            noble = noble,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, BurnishedGold, RoundedCornerShape(8.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${noble.title} ${noble.name}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text(
                                "${noble.clanName} • ${noble.personality.label} • Favor ${noble.favorWithPlayer}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                            Text(
                                if (noble.restingUntilDay > campaign.day) "Resting in Great Hall until Day ${noble.restingUntilDay}" else "Holding court in Great Hall",
                                style = MaterialTheme.typography.labelSmall,
                                color = FrostCyan
                            )
                        }
                        Button(
                            onClick = {
                                SoundManager.playUiClick()
                                onTalkToNoble(noble.id)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                            modifier = Modifier.testTag("talk_court_noble_${noble.id}")
                        ) {
                            Text("Speak")
                        }
                    }
                }
            }
        }

        // Faction Audience
        if (faction != null && settlement.type != SettlementType.VILLAGE && campaign.clan.allegianceFactionId != faction.id) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Warchief's hall — ${faction.name}", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                    Text("Ruler: ${faction.rulerName}", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                SoundManager.playUiClick()
                                onJoinMercenary(faction.id)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mercenary oath", color = BurnishedGold)
                        }
                        Button(
                            onClick = {
                                SoundManager.playUiClick()
                                onSwearVassal(faction.id)
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
                        ) {
                            Text("Swear vassalage")
                        }
                    }
                }
            }
        }

        // Carbon-Copy Bannerlord Town Workshops & Caravan Formation
        townWorkshopsAndCaravanSection(
            campaign = campaign,
            settlement = settlement,
            onBuyWorkshopPlot = onBuyWorkshopPlot,
            onConvertWorkshopType = onConvertWorkshopType,
            onToggleWorkshopWarehouse = onToggleWorkshopWarehouse,
            onDepositWorkshopInput = onDepositWorkshopInput,
            onCollectWorkshopOutput = onCollectWorkshopOutput,
            onSellWorkshopPlot = onSellWorkshopPlot,
            onOpenCaravanDialog = { showCaravanDialog = true }
        )
    }
}

@Composable
private fun MerchantHallDialog(
    campaign: CampaignState,
    settlement: Settlement,
    onDismiss: () -> Unit
) {
    val report = remember(settlement.id, campaign.day, campaign.hero.trade) {
        EconomyEngine.analyzeMerchantHall(campaign, settlement)
    }
    var searchQuery by remember(settlement.id) { mutableStateOf("") }
    val searchResults = remember(settlement.id, searchQuery, campaign.day) {
        EconomyEngine.searchSellDestinations(campaign, settlement, searchQuery)
    }

    AlertDialog(
        onDismissRequest = {
            SoundManager.playUiClick()
            onDismiss()
        },
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Storefront, contentDescription = null, tint = BurnishedGold)
                Text("Merchant hall: ${settlement.name}")
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Local Product & Best Export
                item {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                        Text("Local product", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                        val lp = report.localProductBestSell
                        if (lp != null) {
                            Text(
                                "${report.localProduct.displayName} (Buy ${lp.localBuyPrice}g • Stock ${lp.localStock})",
                                style = MaterialTheme.typography.titleSmall,
                                color = PaleGold
                            )
                            Text(
                                "Best Export: Sell in ${lp.bestSellTownName} for ${lp.bestSellPrice}g (+${lp.netProfitPerUnit}g/unit profit, ${lp.distance}m)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lp.netProfitPerUnit > 0) ForestEmerald else AgedScroll
                            )
                        } else {
                            Text(report.localProduct.displayName, style = MaterialTheme.typography.titleSmall, color = PaleGold)
                        }
                    }
                }

                // 2. What is Good to Buy Here & Where to Sell
                item {
                    Text("Best buys here & sell routes", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
                }
                items(report.bestBuysHere.take(4), key = { it.good.name }) { row ->
                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${row.good.displayName} (${row.localBuyPrice}g)", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                            Text(
                                "${if (row.netProfitPerUnit >= 0) "+" else ""}${row.netProfitPerUnit}g/u",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (row.netProfitPerUnit > 0) ForestEmerald else CrimsonBanner,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "Sell in ${row.bestSellTownName} (~${row.bestSellPrice}g) • Stock ${row.localStock} • ${row.distance}m",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                    }
                }

                // 3. Item Sell-Price Search (e.g. "Grain")
                item {
                    HorizontalDivider(color = IronBorder)
                    Spacer(Modifier.height(4.dp))
                    Text("Search sell markets by item", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search good (e.g. Grain, Silk, Iron)...", color = AshGrey) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Item", tint = BurnishedGold) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merchant_hall_search_field")
                    )
                }
                if (searchResults.isEmpty()) {
                    item {
                        Text("No matching trade good found. Try Grain, Iron Ore, Wine, Silk, or Olive Oil.", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                    }
                } else {
                    items(searchResults.take(5), key = { it.settlementId + it.good.name }) { dest ->
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = if (dest.profitSpread > 0) ForestEmerald else IronBorder) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${dest.settlementName} (${dest.good.displayName})", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                Text(
                                    "Sell ${dest.sellPrice}g",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BurnishedGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "Here: ${dest.cheapestBuyPrice}g • Est. Profit: ${if (dest.profitSpread >= 0) "+" else ""}${dest.profitSpread}g/u • ${dest.distance}m",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dest.profitSpread > 0) ForestEmerald else AgedScroll
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { SoundManager.playUiClick(); onDismiss() }) {
                Text("Close ledger", color = PaleGold)
            }
        }
    )
}

@Composable
private fun SettlementNotableDialog(
    campaign: CampaignState,
    settlement: Settlement,
    notable: SettlementNotable,
    onDismiss: () -> Unit,
    onAcceptNotableQuest: (QuestType) -> Unit,
    onClaimQuest: (String) -> Unit,
    onGatherStoryClue: () -> Unit
) {
    val activeHere = campaign.activeQuests.firstOrNull { it.giverSettlementId == settlement.id }
    val tradeTip = remember(settlement.id, campaign.day) {
        EconomyEngine.tradeHintForSettlement(campaign, settlement)
    }
    var speechLine by remember(notable.id) { mutableStateOf("\"${notable.greeting}\"") }
    var showQuestMenu by remember(notable.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            SoundManager.playUiClick()
            onDismiss()
        },
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LowPolyPortrait(
                    culture = notable.culture,
                    isFemale = notable.isFemale,
                    age = 40,
                    seed = notable.id.hashCode(),
                    contentDescription = notable.name,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(notable.name, style = MaterialTheme.typography.titleLarge, color = PaleGold)
                    Text("${notable.roleTitle} of ${settlement.name}", style = MaterialTheme.typography.bodySmall, color = BurnishedGold)
                    Text(notable.factionTraitLabel, style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.dp, IronBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        speechLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchment,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (activeHere != null) {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = ForestEmerald) {
                        Text(activeHere.title, style = MaterialTheme.typography.titleSmall, color = BurnishedGold)
                        Text(activeHere.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        Text(
                            "Progress: ${activeHere.progress}/${activeHere.targetCount} • Reward: ${activeHere.rewardGold}g (+15 Prosperity)",
                            style = MaterialTheme.typography.labelSmall,
                            color = FrostCyan
                        )
                        if (activeHere.progress >= activeHere.targetCount) {
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    SoundManager.playCoins()
                                    onClaimQuest(activeHere.id)
                                    speechLine = "\"Well done, Warchief! ${settlement.name} is forever in your debt.\""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                modifier = Modifier.fillMaxWidth().testTag("notable_claim_quest_button")
                            ) {
                                Text("Turn in contract & claim reward")
                            }
                        }
                    }
                } else if (showQuestMenu) {
                    Text("Available tasks from ${notable.name}:", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                    notable.offeredQuests.forEach { qType ->
                        val label = when (qType) {
                            QuestType.ESCORT_CARGO -> "Escort Caravan Freight (+780g, +15 Prosperity)"
                            QuestType.DELIVER_GRAIN -> "Deliver 8 Grain Shipment (+520g, +15 Prosperity)"
                            QuestType.RESCUE_CAPTIVE -> "Rescue Kidnapped Kin (+920g, +15 Prosperity)"
                            QuestType.HUNT_BANDITS -> "Clear Marauders on Roads (+680g, +15 Prosperity)"
                            QuestType.AID_IN_WAR -> "Aid Garrison War Patrols (+1,150g, +14 Favor)"
                            QuestType.BOUNTY_LORD -> "Strike Enemy Raiders (+1,100g, +14 Favor)"
                            QuestType.PATROL_AREA -> "Guard Trade Roads (+680g, +15 Prosperity)"
                        }
                        Button(
                            onClick = {
                                SoundManager.playOrderDrum()
                                onAcceptNotableQuest(qType)
                                speechLine = "\"Thank the heavens! Bring word to ${settlement.name} once the task is done.\""
                                showQuestMenu = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                            modifier = Modifier.fillMaxWidth().testTag("notable_accept_${qType.name}")
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Dialogue Choices
                OutlinedButton(
                    onClick = {
                        SoundManager.playUiClick()
                        showQuestMenu = true
                        speechLine = if (activeHere != null) {
                            "\"You already hold a writ in ${settlement.name}. Complete '${activeHere.title}' first.\""
                        } else {
                            "\"Aye, we could sorely use a capable warband in ${settlement.name}. Hear out these contracts:\""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("notable_ask_tasks_button")
                ) {
                    Text("Is there any work or trouble in ${settlement.name}?", color = BurnishedGold)
                }

                OutlinedButton(
                    onClick = {
                        SoundManager.playUiClick()
                        showQuestMenu = false
                        val supplyText = settlement.lastSupplyNote.ifBlank { "${settlement.name} trades steadily in ${settlement.primaryGoodId.displayName}." }
                        val hintText = if (tradeTip.isNotBlank()) " $tradeTip" else ""
                        speechLine = "\"$supplyText$hintText Our walls stand at ${settlement.loyalty}% loyalty and ${settlement.prosperity} prosperity.\""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("notable_ask_rumors_button")
                ) {
                    Text("What news of trade & local affairs?", color = FrostCyan)
                }

                if (!campaign.story.dragonBannerAssembled && settlement.type != SettlementType.VILLAGE) {
                    val askedCulture = settlement.culture.name in campaign.story.spokeWithCultureIds
                    OutlinedButton(
                        onClick = {
                            SoundManager.playUiClick()
                            showQuestMenu = false
                            if (askedCulture) {
                                speechLine = "\"Our elders have already shared all we know of Emperor Neretzes' Battle of Pendraic.\""
                            } else {
                                onGatherStoryClue()
                                speechLine = "\"Ah, the Dragon Banner of Neretzes... Speak with our elders—they still guard a relic of Pendraic!\""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("notable_ask_banner_button")
                    ) {
                        Text(
                            if (askedCulture) "Ask about Neretzes' Dragon Banner (Done)" else "Ask about Neretzes' Dragon Banner",
                            color = PaleGold
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { SoundManager.playUiClick(); onDismiss() }) {
                Text("Farewell", color = PaleGold)
            }
        }
    )
}

@Composable
private fun TavernHallDialog(
    campaign: CampaignState,
    settlement: Settlement,
    onDismiss: () -> Unit,
    onHireCompanion: (String, String) -> Unit,
    onTalkToCompanion: (String) -> Unit,
    onRansomPrisoners: () -> Unit,
    onRecruitMercenary: (String) -> Unit,
    onTalkToKeeper: (SettlementNotable) -> Unit,
    onWorkTavern: () -> Unit
) {
    val companionsHere = settlement.tavernCompanionIds.mapNotNull { id ->
        WorldCatalog.findCommander(campaign, id)
    }.filter { it.id !in campaign.clan.companionIds }
    val tavernKeeper = remember(settlement.id, settlement.tavernCompanionIds, settlement.prosperity) {
        QuestAndStoryEngine.tavernKeeperForTown(settlement)
    }
    val localNotables = remember(settlement.id, settlement.prosperity, settlement.raidedUntilDay, settlement.isUnderSiege) {
        QuestAndStoryEngine.notablesForSettlement(settlement)
    }
    val prisonerCount = CampaignEngine.totalPrisonerSize(campaign.playerPrisoners)
    val partySize = CampaignEngine.totalPartySize(campaign.playerTroops)
    val partyLimit = CampaignEngine.calculatePartyLimit(campaign)

    AlertDialog(
        onDismissRequest = { SoundManager.playUiClick(); onDismiss() },
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.LocalBar, contentDescription = null, tint = AmberTorch)
                Text("${settlement.name} Tavern")
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = AmberTorch) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tavernKeeper.name} — Tavernkeeper", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                Text("Rumors, bounties & local work", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                            }
                            Button(
                                onClick = { onTalkToKeeper(tavernKeeper) },
                                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("tavern_dialog_talk_keeper")
                            ) {
                                Text("Speak", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (settlement.type == SettlementType.TOWN) {
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = onWorkTavern,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Work tavern shift", color = FrostCyan, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (settlement.type == SettlementType.TOWN) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Ransom broker", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                    Text("Captives: $prisonerCount", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                }
                                Button(
                                    onClick = onRansomPrisoners,
                                    enabled = prisonerCount > 0,
                                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Ransom all", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }

                item {
                    Text("Arriving companions (${companionsHere.size})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                }
                if (companionsHere.isEmpty()) {
                    item {
                        Text(
                            "No wandering companions are staying here right now. Check back every 2 days as travelers rotate between town taverns.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                    }
                } else {
                    items(companionsHere, key = { it.id }) { comp ->
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${comp.name} ${comp.epithet}", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                Text(
                                    "${comp.culture.displayName} • ${comp.specialty.label} • ${comp.personalityTag.ifBlank { "Traveler" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BurnishedGold
                                )
                                Text(comp.bio, style = MaterialTheme.typography.bodySmall, color = WarmParchment)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { SoundManager.playUiClick(); onTalkToCompanion(comp.id) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) { Text("Speak", color = FrostCyan, style = MaterialTheme.typography.labelSmall) }
                                    Button(
                                        onClick = { onHireCompanion(settlement.id, comp.id) },
                                        enabled = campaign.playerGold >= comp.hireCost,
                                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) { Text("Hire ${comp.hireCost}g", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                }

                if (settlement.tavernMercenaries.isNotEmpty()) {
                    item {
                        Text("Hired blades", style = MaterialTheme.typography.labelLarge, color = AmberTorch)
                    }
                    items(settlement.tavernMercenaries) { merc ->
                        val troop = WorldCatalog.troops[merc.troopId] ?: return@items
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TroopPortraitCard(
                                troop = troop,
                                width = 56.dp,
                                height = 42.dp,
                                showName = false
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${troop.name} x${merc.healthyCount}", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                                Text("T${troop.tier} ${troop.formation.label}", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                            }
                            OutlinedButton(
                                onClick = { onRecruitMercenary(merc.troopId) },
                                enabled = partySize < partyLimit && campaign.playerGold >= troop.recruitCost,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("${troop.recruitCost}g", color = AmberTorch, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }

                if (localNotables.isNotEmpty()) {
                    item {
                        Text("Town & village quest givers", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
                    }
                    items(localNotables, key = { "dlg_not_${it.id}" }) { notable ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notable.name, style = MaterialTheme.typography.labelMedium, color = PaleGold)
                                Text(notable.roleTitle, style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                            }
                            TextButton(onClick = { onTalkToKeeper(notable) }) {
                                Text("Talk", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { SoundManager.playUiClick(); onDismiss() }) {
                Text("Step outside", color = PaleGold)
            }
        }
    )
}

@Composable
private fun GreatHallDialog(
    campaign: CampaignState,
    settlement: Settlement,
    faction: Faction?,
    onDismiss: () -> Unit,
    onTalkToNoble: (String) -> Unit,
    onJoinMercenary: (String) -> Unit,
    onSwearVassal: (String) -> Unit
) {
    val noblesHere = remember(campaign.nobles, settlement.id) {
        campaign.nobles.filter { it.alive && it.currentLocationId == settlement.id }
    }
    AlertDialog(
        onDismissRequest = { SoundManager.playUiClick(); onDismiss() },
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = FrostCyan)
                Text("${settlement.name} great hall")
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        "Speak directly with chiefs and royal heirs resting in this stronghold for marriage parleys, quests, or defection talks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AgedScroll
                    )
                }
                if (noblesHere.isEmpty()) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "The Great Hall is empty right now. Nobles return periodically from field patrols to rest inside friendly Towns and Castles.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                        }
                    }
                } else {
                    items(noblesHere, key = { it.id }) { noble ->
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = if (noble.isRuler) BurnishedGold else IronBorder) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LowPolyNoblePortrait(
                                    noble = noble,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, BurnishedGold, RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${noble.title} ${noble.name}", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                    Text(
                                        "${noble.clanName} • ${noble.personality.label} • Favor ${noble.favorWithPlayer}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AgedScroll
                                    )
                                    if (noble.restingUntilDay > campaign.day) {
                                        Text("Resting until day ${noble.restingUntilDay}", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                    }
                                }
                                Button(
                                    onClick = { onTalkToNoble(noble.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("great_hall_talk_${noble.id}")
                                ) {
                                    Text("Audience", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (faction != null && settlement.type != SettlementType.VILLAGE && campaign.clan.allegianceFactionId != faction.id) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Crown audience — ${faction.name}", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { SoundManager.playUiClick(); onJoinMercenary(faction.id); onDismiss() },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Mercenary", color = BurnishedGold, style = MaterialTheme.typography.labelSmall) }
                                Button(
                                    onClick = { SoundManager.playUiClick(); onSwearVassal(faction.id); onDismiss() },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Swear vassal", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { SoundManager.playUiClick(); onDismiss() }) {
                Text("Leave hall", color = PaleGold)
            }
        }
    )
}


