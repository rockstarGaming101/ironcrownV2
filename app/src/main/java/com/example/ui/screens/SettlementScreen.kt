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
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.engine.EconomyEngine
import com.example.model.*
import com.example.ui.components.ResourcePill
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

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
    onTalkToNoble: (String) -> Unit = {}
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
    val tabs = listOf("Market", "Recruit", "Tavern", "Keep & Arena")

    if (showMerchantHall) {
        MerchantHallDialog(
            campaign = campaign,
            settlement = settlement,
            onDismiss = { showMerchantHall = false }
        )
    }

    Scaffold(
        containerColor = ObsidianNight,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgedIron)
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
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
                        Text(settlement.name, style = MaterialTheme.typography.headlineMedium, color = PaleGold)
                        Text(
                            "${settlement.type.label} • ${faction?.name ?: "Independent"} • Warchief: ${settlement.ownerName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AgedScroll
                        )
                    }
                    ResourcePill(icon = Icons.Default.MonetizationOn, value = "${campaign.playerGold}", tint = BurnishedGold)
                }

                // Quick Settlement Stats & Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ResourcePill(icon = Icons.AutoMirrored.Filled.TrendingUp, value = "Prosp ${settlement.prosperity}", tint = ForestEmerald)
                    val garrisonCount = settlement.garrison.sumOf { it.healthyCount } + settlement.militia
                    ResourcePill(icon = Icons.Default.Security, value = "Garr $garrisonCount", tint = FrostCyan)
                    Spacer(Modifier.weight(1f))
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
                        Text("Merchant Hall", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onWaitInSettlement(settlement.id)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Rest", color = PaleGold, style = MaterialTheme.typography.labelSmall)
                    }
                    if (!settlement.ownedByPlayer && settlement.type != SettlementType.VILLAGE) {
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
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            when (selectedTab) {
                0 -> MarketTab(campaign, settlement, relation, onBuyGood, onSellGood, onBuyGear)
                1 -> RecruitTab(campaign, settlement, onRecruitTroop)
                2 -> TavernTab(campaign, settlement, onHireCompanion, onRansomPrisoners)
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
                    onTalkToNoble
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
                    label = { Text("Trade Goods") }
                )
                if (settlement.type != SettlementType.VILLAGE) {
                    FilterChip(
                        selected = showGear,
                        onClick = {
                            SoundManager.playTabSwitch()
                            showGear = true
                        },
                        label = { Text("Armory & Stables") }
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
                                    Text("FOOD", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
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

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                "Warband Capacity: $partySize / $partyLimit",
                style = MaterialTheme.typography.titleMedium,
                color = PaleGold
            )
        }

        item {
            Text("LOCAL VOLUNTEERS (${settlement.culture.displayName})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${troop.name} (Tier ${troop.tier})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text(
                                "${troop.formation.label}  •  Available: $count  •  Wage ${troop.wage}g/d",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        }
                        Button(
                            onClick = { onRecruitTroop(settlement.id, troopId, false) },
                            enabled = partySize < partyLimit && campaign.playerGold >= troop.recruitCost,
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                            modifier = Modifier.testTag("recruit_${troopId}_button")
                        ) {
                            Text("Hire ${troop.recruitCost}g")
                        }
                    }
                }
            }
        }

        if (settlement.tavernMercenaries.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("TAVERN MERCENARIES", style = MaterialTheme.typography.labelLarge, color = AmberTorch)
            }
            items(settlement.tavernMercenaries) { merc ->
                val troop = WorldCatalog.troops[merc.troopId] ?: return@items
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${troop.name} (Tier ${troop.tier})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text("Available: ${merc.healthyCount}  •  Veteran Sellsword", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                        }
                        Button(
                            onClick = { onRecruitTroop(settlement.id, merc.troopId, true) },
                            enabled = partySize < partyLimit && campaign.playerGold >= troop.recruitCost,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight)
                        ) {
                            Text("Hire ${troop.recruitCost}g")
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
    onRansomPrisoners: () -> Unit
) {
    val localIds = settlement.tavernCompanionIds.toSet()
    val companionsHere = settlement.tavernCompanionIds.mapNotNull { id ->
        WorldCatalog.findCommander(campaign, id)
    }.filter { it.id !in campaign.clan.companionIds }
    val remoteAvailable = if (settlement.type == SettlementType.TOWN) {
        WorldCatalog.companions
            .filter { it.id !in localIds && it.id !in campaign.clan.companionIds }
            .sortedByDescending { it.culture == settlement.culture }
            .take(4)
    } else emptyList()
    val prisonerCount = CampaignEngine.totalPrisonerSize(campaign.playerPrisoners)

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Image(
                painter = painterResource(id = R.drawable.img_tavern_hall_1796799554727),
                contentDescription = "${settlement.name} Tavern Hall",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.5.dp, IronBorder, RoundedCornerShape(10.dp))
            )
        }

        if (settlement.type == SettlementType.TOWN) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ransom Broker", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text("Prisoners in chains: $prisonerCount", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                        }
                        Button(
                            onClick = onRansomPrisoners,
                            enabled = prisonerCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
                        ) {
                            Text("Ransom All")
                        }
                    }
                }
            }
        }

        item {
            Text(
                "RECRUIT NPC COMMANDERS (${campaign.clan.companionIds.size}/${CampaignEngine.maxCompanionLimit(campaign)})",
                style = MaterialTheme.typography.labelLarge,
                color = BurnishedGold
            )
        }

        val allShown = companionsHere + remoteAvailable
        if (allShown.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (settlement.type == SettlementType.TOWN) "All available tavern commanders have already sworn to your banner."
                        else "Visit a major Town Tavern to recruit named NPC Commanders and ransom prisoners.",
                        color = AgedScroll
                    )
                }
            }
        } else {
            items(allShown, key = { it.id }) { comp ->
                val isLocal = comp.id in localIds || comp.homeTownId == settlement.id
                val cost = if (isLocal) comp.hireCost else comp.hireCost + 120
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = if (isLocal) BurnishedGold else IronBorder) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Image(
                                painter = painterResource(id = cultureNpcPortraitRes(comp.culture)),
                                contentDescription = comp.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, BurnishedGold, RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${comp.name} ${comp.epithet}", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                                Text(
                                    "${comp.culture.displayName} • ${comp.specialty.label} Captain${if (!isLocal) " (Courier Summon)" else ""}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BurnishedGold
                                )
                            }
                            Button(
                                onClick = { onHireCompanion(settlement.id, comp.id) },
                                enabled = campaign.playerGold >= cost,
                                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                modifier = Modifier.testTag("hire_commander_${comp.id}")
                            ) {
                                Text("Hire ${cost}g")
                            }
                        }
                        Text(comp.bio, style = MaterialTheme.typography.bodyLarge, color = WarmParchment)
                        Text(
                            "Bonuses: +${comp.leadershipBonus} Lead • +${comp.medicineBonus} Med • +${comp.tradeBonus} Trade • +${comp.tacticsBonus} Tactics",
                            style = MaterialTheme.typography.labelMedium,
                            color = FrostCyan
                        )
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
    onTalkToNoble: (String) -> Unit
) {
    val activeHere = campaign.activeQuests.firstOrNull { it.giverSettlementId == settlement.id }
    var showCaravanDialog by remember { mutableStateOf(false) }
    val warchiefsInCourt = remember(campaign.nobles, settlement.id) {
        campaign.nobles.filter { n ->
            n.alive && (n.currentLocationId == settlement.id || n.homeSettlementId == settlement.id)
        }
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
        if (settlement.type != SettlementType.VILLAGE) {
            item {
                val heroStam = campaign.smithing.staminaByChar["HERO"] ?: 100
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = AmberTorch) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Calradian Smithy & Forge", style = MaterialTheme.typography.titleLarge, color = PaleGold)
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
                            Text("Open Smithy", fontWeight = FontWeight.Bold)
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
                            Text("Grand Arena Tournament", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                            Text(
                                "3-round Bannerlord bracket with wagering! Win rare gear, Denars & Fame.",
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
                            Text("Enter Arena")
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
            Text("LOCAL PROFESSIONS & WORK MINIGAMES", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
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
                Text("Local Contracts & Warfare Quests", style = MaterialTheme.typography.titleLarge, color = PaleGold)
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
                            Text("Claim Reward")
                        }
                    }
                } else {
                    Text("Choose a settlement contract or ask local Warchiefs for war aid:", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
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

        // Warchiefs Holding Court Here
        if (warchiefsInCourt.isNotEmpty()) {
            item {
                Text("WARCHIEFS IN COURT (${warchiefsInCourt.size})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
            }
            items(warchiefsInCourt, key = { it.id }) { noble ->
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painter = painterResource(id = noblePortraitRes(noble)),
                            contentDescription = noble.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, BurnishedGold, RoundedCornerShape(8.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${noble.title} ${noble.name}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text(
                                "${noble.clanName} • Favor ${noble.favorWithPlayer} • Loyalty ${noble.loyaltyToRuler}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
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
                            Text("Talk")
                        }
                    }
                }
            }
        }

        // Faction Audience
        if (faction != null && settlement.type != SettlementType.VILLAGE && campaign.clan.allegianceFactionId != faction.id) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Warchief's Hall — ${faction.name}", style = MaterialTheme.typography.titleLarge, color = PaleGold)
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
                            Text("Mercenary Oath", color = BurnishedGold)
                        }
                        Button(
                            onClick = {
                                SoundManager.playUiClick()
                                onSwearVassal(faction.id)
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
                        ) {
                            Text("Swear Vassalage")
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
                Text("Merchant Hall: ${settlement.name}")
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
                        Text("LOCAL PRODUCT", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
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
                    Text("BEST BUYS HERE & SELL ROUTES", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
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
                    Text("SEARCH SELL MARKETS BY ITEM", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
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
                Text("Close Ledger", color = PaleGold)
            }
        }
    )
}
