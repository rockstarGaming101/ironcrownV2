package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.engine.EconomyEngine
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.ResourcePill
import com.example.ui.components.TroopPortraitCard
import com.example.ui.components.TroopTreeDialog
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyAndClanScreen(
    campaign: CampaignState,
    initialTab: Int,
    onBack: () -> Unit,
    onPromoteTroop: (String, String, Int) -> Unit,
    onRecruitPrisoner: (String) -> Unit,
    onCheatAddDenars: (Int) -> Unit,
    onInvestAttribute: (BannerAttribute) -> Unit,
    onInvestFocus: (BannerSkill) -> Unit,
    onUnlockPerk: (String) -> Unit,
    onAssignClanRole: (ClanRole, String) -> Unit,
    onRecallCaravan: (String) -> Unit,
    onEquipOwnedGear: (String) -> Unit,
    onClaimQuest: (String) -> Unit,
    onAssignCaptain: (String, TroopFormation?) -> Unit,
    onDispatchCommander: (String) -> Unit,
    onRecallCommander: (String) -> Unit,
    onRansomLord: (String) -> Unit,
    onReleaseLord: (String) -> Unit,
    onPersuadeLord: (String) -> Unit,
    onExecuteLord: (String) -> Unit,
    onGiftNoble: (String, Int) -> Unit,
    onProposeMarriage: (String) -> Unit,
    onPersuadeDefection: (String) -> Unit,
    onJoinMercenary: (String) -> Unit,
    onSwearVassal: (String) -> Unit,
    onDeclareKingdom: () -> Unit,
    onSendGift: (String, Int) -> Unit,
    onDeclareWar: (String) -> Unit,
    onProposePeace: (String) -> Unit,
    onProposeTreaty: (String, DiplomaticStance) -> Unit,
    onRecruitNoble: (String) -> Unit,
    onTogglePolicy: (KingdomPolicy) -> Unit,
    onAssembleArmy: () -> Unit,
    onOpenBannerCustomizer: () -> Unit = {},
    onTalkToNoble: (String) -> Unit = {},
    onEstablishClan: () -> Unit = {},
    onGrantFiefToCompanion: (String, String) -> Unit = { _, _ -> },
    onExecuteNegotiationDeal: (String, com.example.engine.NegotiationDeal) -> Unit = { _, _ -> },
    onTalkToCompanion: (String) -> Unit = {},
    onTransferClanTreasury: (Boolean, Int) -> Unit = { _, _ -> },
    onManageKingdomTreasury: (Boolean, Int) -> Unit = { _, _ -> },
    onContributeToFactionTreasury: (String, Int) -> Unit = { _, _ -> },
    onSetKingdomTaxRate: (Int) -> Unit = {},
    onAllocateTreasuryStipend: (String, Int) -> Unit = { _, _ -> },
    onHireDiplomat: (String) -> Unit = {},
    onIssueStrategicOrder: (StrategicOrderType, String?, Float?, Float?) -> Unit = { _, _, _, _ -> }
) {
    BackHandler {
        SoundManager.playUiClick()
        onBack()
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 5)) }
    val tabs = listOf("Party", "Goods", "Hero", "Clan", "Nobles", "Realm")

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
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onBack()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Map", tint = WarmParchment)
                    }
                    HeraldicBannerIcon(
                        sigil = campaign.clan.bannerSigil ?: campaign.hero.sigil,
                        bannerColorHex = campaign.hero.bannerColorHex,
                        secondaryColorHex = campaign.hero.bannerSecondaryColorHex,
                        size = 32.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(campaign.clan.clanName, style = MaterialTheme.typography.headlineMedium, color = PaleGold)
                        Text(
                            "${campaign.clan.allegianceType.label} • Tier ${campaign.clan.tier} • Yr ${campaign.currentYear}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AgedScroll
                        )
                    }
                    ResourcePill(icon = Icons.Default.MonetizationOn, value = "${campaign.playerGold}", tint = BurnishedGold)
                }

                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = ForgedIron,
                    contentColor = BurnishedGold,
                    edgePadding = 8.dp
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
                0 -> PartyRosterTab(
                    campaign = campaign,
                    onPromoteTroop = onPromoteTroop,
                    onRecruitPrisoner = onRecruitPrisoner,
                    onRansomLord = onRansomLord,
                    onReleaseLord = onReleaseLord,
                    onPersuadeLord = onPersuadeLord,
                    onExecuteLord = onExecuteLord
                )
                1 -> InventoryAndCheatTab(campaign, onCheatAddDenars, onEquipOwnedGear)
                2 -> BannerlordHeroSheet(
                    campaign = campaign,
                    onInvestAttribute = onInvestAttribute,
                    onInvestFocus = onInvestFocus,
                    onUnlockPerk = onUnlockPerk,
                    onEquipOwnedGear = onEquipOwnedGear
                )
                3 -> ClanAndFiefsTab(
                    campaign = campaign,
                    onClaimQuest = onClaimQuest,
                    onAssignCaptain = onAssignCaptain,
                    onDispatchCommander = onDispatchCommander,
                    onRecallCommander = onRecallCommander,
                    onAssignClanRole = onAssignClanRole,
                    onRecallCaravan = onRecallCaravan,
                    onOpenBannerCustomizer = onOpenBannerCustomizer,
                    onEstablishClan = onEstablishClan,
                    onGrantFiefToCompanion = onGrantFiefToCompanion,
                    onTalkToCompanion = onTalkToCompanion,
                    onTransferClanTreasury = onTransferClanTreasury,
                    onAllocateTreasuryStipend = onAllocateTreasuryStipend
                )
                4 -> NoblesDirectoryTab(
                    campaign = campaign,
                    onGiftNoble = onGiftNoble,
                    onProposeMarriage = onProposeMarriage,
                    onPersuadeDefection = onPersuadeDefection,
                    onTalkToNoble = onTalkToNoble
                )
                5 -> KingdomsAndChronicleTab(
                    campaign = campaign,
                    onJoinMercenary = onJoinMercenary,
                    onSwearVassal = onSwearVassal,
                    onDeclareKingdom = onDeclareKingdom,
                    onSendGift = onSendGift,
                    onDeclareWar = onDeclareWar,
                    onProposePeace = onProposePeace,
                    onProposeTreaty = onProposeTreaty,
                    onRecruitNoble = onRecruitNoble,
                    onTogglePolicy = onTogglePolicy,
                    onAssembleArmy = onAssembleArmy,
                    onExecuteNegotiationDeal = onExecuteNegotiationDeal,
                    onManageKingdomTreasury = onManageKingdomTreasury,
                    onContributeToFactionTreasury = onContributeToFactionTreasury,
                    onSetKingdomTaxRate = onSetKingdomTaxRate,
                    onAllocateTreasuryStipend = onAllocateTreasuryStipend,
                    onHireDiplomat = onHireDiplomat,
                    onIssueStrategicOrder = onIssueStrategicOrder
                )
            }
        }
    }
}

@Composable
private fun PartyRosterTab(
    campaign: CampaignState,
    onPromoteTroop: (String, String, Int) -> Unit,
    onRecruitPrisoner: (String) -> Unit,
    onRansomLord: (String) -> Unit,
    onReleaseLord: (String) -> Unit,
    onPersuadeLord: (String) -> Unit,
    onExecuteLord: (String) -> Unit
) {
    val size = CampaignEngine.totalPartySize(campaign.playerTroops)
    val limit = CampaignEngine.calculatePartyLimit(campaign)
    val wages = CampaignEngine.calculateDailyWages(campaign)
    val food = CampaignEngine.calculateFoodStock(campaign)
    val foodNeed = CampaignEngine.calculateDailyFoodNeed(campaign)
    var confirmExecuteTarget by remember { mutableStateOf<CapturedLord?>(null) }
    var troopTreeTarget by remember { mutableStateOf<Pair<CultureId?, String?>?>(null) }

    troopTreeTarget?.let { (culture, troopId) ->
        TroopTreeDialog(
            initialCulture = culture,
            highlightTroopId = troopId,
            onDismiss = { troopTreeTarget = null }
        )
    }

    ExecuteLordConfirmDialog(
        lord = confirmExecuteTarget,
        onConfirmExecute = onExecuteLord,
        onDismiss = { confirmExecuteTarget = null }
    )

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Warband: $size / $limit", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text("Daily wages: ${wages}g/day", style = MaterialTheme.typography.bodyMedium, color = BurnishedGold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Morale: ${campaign.playerMorale}%", style = MaterialTheme.typography.titleMedium, color = AmberTorch)
                        Text("Food: $food (${foodNeed}/day)", style = MaterialTheme.typography.bodyMedium, color = ForestEmerald)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Troop roster & promotions", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                OutlinedButton(
                    onClick = {
                        SoundManager.playUiClick()
                        troopTreeTarget = campaign.hero.culture to null
                    },
                    border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.8f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("party_troop_tree_button")
                ) {
                    Icon(Icons.Default.AccountTree, contentDescription = "Open Troop Tree", tint = BurnishedGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Troop Tree", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                }
            }
        }

        items(campaign.playerTroops, key = { it.troopId }) { stack ->
            val type = WorldCatalog.troops[stack.troopId] ?: return@items
            val upgradableCount = if (type.upgradeOptions.isNotEmpty() && type.xpToUpgrade > 0) {
                minOf(stack.healthyCount, stack.xpPool / type.xpToUpgrade)
            } else 0

            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TroopPortraitCard(
                            troop = type,
                            width = 84.dp,
                            height = 63.dp,
                            showName = false,
                            onClick = { troopTreeTarget = type.culture to type.id }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${type.name} (T${type.tier})", style = MaterialTheme.typography.titleMedium, color = PaleGold, maxLines = 1)
                            Text(
                                "${type.formation.label}  •  Ready: ${stack.healthyCount}  •  Wounded: ${stack.woundedCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                            Text(
                                "Atk ${type.attack} • Arm ${type.armor} • HP ${type.maxHp} • Wage ${type.wage}g",
                                style = MaterialTheme.typography.labelSmall,
                                color = FrostCyan
                            )
                        }
                        if (upgradableCount > 0) {
                            Badge(containerColor = ForestEmerald) {
                                Text("+$upgradableCount Ready", color = WarmParchment, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }

                    if (type.upgradeOptions.isNotEmpty()) {
                        val progress = (stack.xpPool.toFloat() / type.xpToUpgrade.coerceAtLeast(1)).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = BurnishedGold,
                            trackColor = ObsidianNight
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            type.upgradeOptions.forEach { targetId ->
                                val target = WorldCatalog.troops[targetId] ?: return@forEach
                                OutlinedButton(
                                    onClick = { onPromoteTroop(stack.troopId, targetId, 1) },
                                    enabled = upgradableCount > 0 && campaign.playerGold >= type.upgradeCost,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("promote_${stack.troopId}_to_${targetId}")
                                ) {
                                    TroopPortraitCard(
                                        troop = target,
                                        width = 40.dp,
                                        height = 30.dp,
                                        showName = false,
                                        showOverlays = false
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "-> ${target.name} (${type.upgradeCost}g)",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        capturedLordsSection(
            campaign = campaign,
            onRansomLord = onRansomLord,
            onReleaseLord = onReleaseLord,
            onPersuadeLord = onPersuadeLord,
            onRequestExecuteLord = { confirmExecuteTarget = it }
        )

        if (campaign.playerPrisoners.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Prisoners (${CampaignEngine.totalPrisonerSize(campaign.playerPrisoners)}/${CampaignEngine.maxPrisonerLimit(campaign)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = CrimsonBanner
                )
            }
            items(campaign.playerPrisoners, key = { it.troopId }) { p ->
                val type = WorldCatalog.troops[p.troopId]
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (type != null) {
                            TroopPortraitCard(
                                troop = type,
                                width = 64.dp,
                                height = 48.dp,
                                showName = false,
                                onClick = { troopTreeTarget = type.culture to type.id }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(type?.name ?: p.troopId, style = MaterialTheme.typography.titleMedium, color = WarmParchment)
                            Text("Count: ${p.count}", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                        }
                        OutlinedButton(
                            onClick = {
                                SoundManager.playOrderDrum()
                                onRecruitPrisoner(p.troopId)
                            },
                            enabled = size < limit,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Recruit (-2 morale)", color = BurnishedGold)
                        }
                    }
                }
            }
        }
    }
}

// Hero tab moved to BannerlordHeroSheet.kt

@Composable
private fun ClanAndFiefsTab(
    campaign: CampaignState,
    onClaimQuest: (String) -> Unit,
    onAssignCaptain: (String, TroopFormation?) -> Unit,
    onDispatchCommander: (String) -> Unit,
    onRecallCommander: (String) -> Unit,
    onAssignClanRole: (ClanRole, String) -> Unit,
    onRecallCaravan: (String) -> Unit,
    onOpenBannerCustomizer: () -> Unit,
    onEstablishClan: () -> Unit,
    onGrantFiefToCompanion: (String, String) -> Unit,
    onTalkToCompanion: (String) -> Unit,
    onTransferClanTreasury: (Boolean, Int) -> Unit,
    onAllocateTreasuryStipend: (String, Int) -> Unit
) {
    val nextRenown = CampaignEngine.renownForNextClanTier(campaign.clan.tier)
    val ownedFiefs = campaign.settlements.filter { it.ownedByPlayer }
    val myFac = campaign.factions.firstOrNull { it.id == campaign.clan.allegianceFactionId }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeraldicBannerIcon(
                        sigil = campaign.clan.bannerSigil ?: campaign.hero.sigil,
                        bannerColorHex = campaign.hero.bannerColorHex,
                        secondaryColorHex = campaign.hero.bannerSecondaryColorHex,
                        size = 40.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${campaign.clan.clanName} — Tier ${campaign.clan.tier}" + if (!campaign.clan.clanFounded) " (Unfounded)" else "",
                            style = MaterialTheme.typography.titleLarge,
                            color = PaleGold
                        )
                        Text(
                            "Rank: ${CampaignEngine.vassalRankTitle(campaign.clan.vassalMerit)} (${campaign.clan.vassalMerit} Merit) • Vassal Houses: ${campaign.clan.vassalClansCreated}",
                            style = MaterialTheme.typography.labelMedium,
                            color = FrostCyan
                        )
                    }
                    OutlinedButton(
                        onClick = { SoundManager.playUiClick(); onOpenBannerCustomizer() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("clan_customize_banner_button")
                    ) {
                        Text("Edit banner", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (campaign.clan.renown.toFloat() / nextRenown).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = BurnishedGold,
                    trackColor = ObsidianNight
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Renown: ${campaign.clan.renown} / $nextRenown  •  Influence: ${campaign.clan.influence}",
                    style = MaterialTheme.typography.labelMedium,
                    color = BurnishedGold
                )
                if (!campaign.clan.clanFounded) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { SoundManager.playVictoryFanfare(); onEstablishClan() },
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                        modifier = Modifier.fillMaxWidth().testTag("clan_establish_button")
                    ) {
                        Text("Establish clan banner (tier 1)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Text("Clan & realm treasuries", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Personal purse", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                        Text("${campaign.playerGold}g", style = MaterialTheme.typography.titleSmall, color = WarmParchment, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Clan treasury", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                        Text("${campaign.clan.clanTreasury}g", style = MaterialTheme.typography.titleSmall, color = BurnishedGold, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(myFac?.name?.split(" ")?.first() ?: "Realm coffers", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                        Text(
                            if (myFac != null) "${myFac.treasury}g" else "None",
                            style = MaterialTheme.typography.titleSmall,
                            color = FrostCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "20% of fief tax flows into Clan Treasury automatically. Dispatched Clan Commanders draw from it to recruit & upgrade troops.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AgedScroll
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onTransferClanTreasury(true, 250) },
                        enabled = campaign.playerGold >= 250,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("clan_deposit_250")
                    ) { Text("+250g Clan", style = MaterialTheme.typography.labelSmall, color = ForestEmerald) }
                    OutlinedButton(
                        onClick = { onTransferClanTreasury(true, 1000) },
                        enabled = campaign.playerGold >= 1000,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("clan_deposit_1000")
                    ) { Text("+1,000g Clan", style = MaterialTheme.typography.labelSmall, color = ForestEmerald) }
                    OutlinedButton(
                        onClick = { onTransferClanTreasury(false, 250) },
                        enabled = campaign.clan.clanTreasury >= 250,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("clan_withdraw_250")
                    ) { Text("Draw 250g", style = MaterialTheme.typography.labelSmall, color = BurnishedGold) }
                }
                val activeCommanders = campaign.dispatchedCommanders.values.mapNotNull { pid ->
                    campaign.worldParties.firstOrNull { it.id == pid && it.defeatedUntilDay <= campaign.day }
                }
                if (activeCommanders.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    activeCommanders.forEach { cmdParty ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${cmdParty.name} (${cmdParty.totalHealthy} men)",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmParchment
                            )
                            TextButton(
                                onClick = { onAllocateTreasuryStipend(cmdParty.id, 400) },
                                enabled = campaign.clan.clanTreasury >= 400
                            ) {
                                Text("Fund +400g army", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                            }
                        }
                    }
                }
            }
        }

        clanRolesAndFamilySection(
            campaign = campaign,
            onAssignClanRole = onAssignClanRole
        )

        npcCommandersSection(
            campaign = campaign,
            onAssignCaptain = onAssignCaptain,
            onDispatchCommander = onDispatchCommander,
            onRecallCommander = onRecallCommander,
            onTalkToCompanion = onTalkToCompanion
        )

        item {
            Text("Trade caravans (${campaign.clan.caravans.count { it.isActive }}/${1 + campaign.clan.tier})", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
        }
        if (campaign.clan.caravans.none { it.isActive }) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No active caravans. Visit a Town Keep & Guild tab to dispatch a Companion Caravan.", color = AgedScroll)
                }
            }
        } else {
            items(campaign.clan.caravans.filter { it.isActive }, key = { it.id }) { car ->
                val curTown = campaign.settlements.firstOrNull { it.id == car.currentTownId }?.name ?: car.currentTownId
                val tgtTown = campaign.settlements.firstOrNull { it.id == car.targetTownId }?.name ?: car.targetTownId
                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = FrostCyan.copy(alpha = 0.7f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${car.leaderName}'s ${if (car.isElite) "Elite " else ""}Caravan",
                                style = MaterialTheme.typography.titleMedium,
                                color = PaleGold
                            )
                            Text(
                                "Route: $curTown -> $tgtTown  •  Guards: ${car.troopsCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                            Text(
                                "Total Earned: +${car.totalProfitEarned}g (Last Trade: +${car.lastArrivalProfit}g)",
                                style = MaterialTheme.typography.labelMedium,
                                color = ForestEmerald
                            )
                        }
                        OutlinedButton(
                            onClick = { SoundManager.playCoins(); onRecallCaravan(car.id) },
                            modifier = Modifier.testTag("recall_caravan_${car.id}")
                        ) {
                            Text("Recall", color = BurnishedGold)
                        }
                    }
                }
            }
        }

        item {
            Text("Workshops (${campaign.clan.workshops.size}/${1 + campaign.clan.tier})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }
        if (campaign.clan.workshops.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No workshops owned yet. Purchase existing workshop plots inside Town Keeps.", color = AgedScroll)
                }
            }
        } else {
            items(campaign.clan.workshops, key = { it.id }) { ws ->
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("${ws.type.label} in ${ws.townName}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                    Text(
                        if (ws.haltedReason != null) "Halted: ${ws.haltedReason}"
                        else "Income: +${ws.dailyProfit} Denars/day  •  Warehouse In ${ws.storedInput} / Out ${ws.storedOutput}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (ws.haltedReason != null) CrimsonBanner else ForestEmerald
                    )
                }
            }
        }

        item {
            Text("Owned fiefs (${ownedFiefs.size})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }
        if (ownedFiefs.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Capture a castle or town by siege to claim your first fief!", color = AgedScroll)
                }
            }
        } else {
            val canGrantFief = campaign.clan.allegianceType == AllegianceType.RULER && campaign.clan.companionIds.isNotEmpty()
            items(ownedFiefs, key = { it.id }) { fief ->
                val taxInfo = EconomyEngine.calculateSettlementTaxBreakdown(campaign, fief)
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${fief.name} (${fief.type.label})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(
                            "${if (taxInfo.netDailyIncome >= 0) "+" else ""}${taxInfo.netDailyIncome}g/d",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (taxInfo.netDailyIncome >= 0) ForestEmerald else CrimsonBanner,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "Prosperity: ${fief.prosperity}  •  Loyalty: ${fief.loyalty}%  •  Security: ${fief.security}%  •  Garrison: ${fief.garrison.sumOf { it.healthyCount }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AgedScroll
                    )
                    Text(
                        "Tax ${taxInfo.propertyTax}g + Tariffs ${taxInfo.tradeTariffs}g + Villages ${taxInfo.villageDues}g = ${taxInfo.grossBeforeUpkeep}g gross  •  Upkeep -${taxInfo.garrisonUpkeep}g" +
                            if (taxInfo.inefficiencyCutPct > 0) "  •  Inefficiency -${taxInfo.inefficiencyCutPct}%" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (taxInfo.raidedVillageCount > 0 || taxInfo.isUnderSiege) CrimsonBanner else FrostCyan
                    )
                    if (canGrantFief && fief.type != SettlementType.VILLAGE) {
                        Spacer(Modifier.height(6.dp))
                        Text("Elevate companion to vassal warchief (+30 renown, +25 inf):", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            campaign.clan.companionIds.take(3).forEach { cid ->
                                val comp = WorldCatalog.findCommander(campaign, cid) ?: return@forEach
                                OutlinedButton(
                                    onClick = { SoundManager.playVictoryFanfare(); onGrantFiefToCompanion(fief.id, cid) },
                                    enabled = campaign.playerGold >= 500,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("grant_fief_${fief.id}_$cid")
                                ) {
                                    Text("Grant to ${comp.name.split(" ").first()} (500g)", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (campaign.activeQuests.isNotEmpty()) {
            item {
                Text("Active contracts", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
            }
            items(campaign.activeQuests, key = { it.id }) { q ->
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(q.title, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                    Text(q.description, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    Text("Progress: ${q.progress}/${q.targetCount}  •  Due Day ${q.expiresDay}", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                    if (q.progress >= q.targetCount) {
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = { onClaimQuest(q.id) }, colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald)) {
                            Text("Claim ${q.rewardGold}g")
                        }
                    }
                }
            }
        }
    }
}

