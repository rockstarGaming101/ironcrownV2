package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.engine.*
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun InventoryAndCheatTab(
    campaign: CampaignState,
    onCheatAddDenars: (Int) -> Unit,
    onEquipOwnedGear: (String) -> Unit
) {
    val foodStock = CampaignEngine.calculateFoodStock(campaign)
    val foodNeed = CampaignEngine.calculateDailyFoodNeed(campaign)
    val foodDays = if (foodNeed > 0) foodStock / foodNeed else 0
    val cargoGoods = TradeGoodId.entries.mapNotNull { good ->
        val qty = campaign.inventoryGoods[good.name] ?: 0
        if (qty > 0) good to qty else null
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(30.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Warchest & Treasury", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                        Text(
                            "${campaign.playerGold} Denars  •  Food Supply: $foodStock ($foodDays days)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AgedScroll
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("TREASURY CHEAT TOOLS", style = MaterialTheme.typography.labelMedium, color = AmberTorch)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCheatAddDenars(5000) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cheat_gold_5k_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
                    ) {
                        Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("+5,000 Denars", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onCheatAddDenars(25000) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cheat_gold_25k_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("+25,000", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text("CARRIED TRADE GOODS & PROVISIONS", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }
        if (cargoGoods.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Your pack mules are empty. Visit Town or Village Markets to buy Grain and Trade Goods.", color = AgedScroll)
                }
            }
        } else {
            items(cargoGoods, key = { it.first.name }) { (good, qty) ->
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(good.displayName, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                if (good.isFood) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = ForestEmerald.copy(alpha = 0.25f)) {
                                        Text(
                                            "FOOD",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ForestEmerald,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                "Base Value: ${good.basePrice}g  •  Weight: ${(good.weight * qty).toInt()} st",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        }
                        Text("x$qty", style = MaterialTheme.typography.titleLarge, color = BurnishedGold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("PERSONAL ARMORY & MOUNTS", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
        }
        items(campaign.ownedEquipmentIds.distinct(), key = { it }) { eqId ->
            val item = WorldCatalog.findEquipment(campaign, eqId) ?: return@items
            val equipped = eqId == campaign.hero.weaponId ||
                eqId == campaign.hero.armorId ||
                eqId == campaign.hero.shieldId ||
                eqId == campaign.hero.mountId
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${item.name} (${item.slot.label})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(item.description, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    }
                    OutlinedButton(
                        onClick = { onEquipOwnedGear(eqId) },
                        enabled = !equipped,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(if (equipped) "Equipped" else "Equip", color = if (equipped) AgedScroll else BurnishedGold)
                    }
                }
            }
        }
    }
}

@Composable
fun KingdomsAndChronicleTab(
    campaign: CampaignState,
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
    onExecuteNegotiationDeal: (String, NegotiationDeal) -> Unit = { _, _ -> },
    onManageKingdomTreasury: (Boolean, Int) -> Unit = { _, _ -> },
    onContributeToFactionTreasury: (String, Int) -> Unit = { _, _ -> },
    onSetKingdomTaxRate: (Int) -> Unit = {},
    onAllocateTreasuryStipend: (String, Int) -> Unit = { _, _ -> },
    onHireDiplomat: (String) -> Unit = {},
    onIssueStrategicOrder: (StrategicOrderType, String?, Float?, Float?) -> Unit = { _, _, _, _ -> }
) {
    val myFacId = campaign.clan.allegianceFactionId
    val myFac = campaign.factions.firstOrNull { it.id == myFacId }
    val isRuler = campaign.clan.allegianceType == AllegianceType.RULER
    val isCommander = remember(campaign.clan, campaign.factions) {
        LegacyAndPoliticsEngine.isPlayerFactionCommander(campaign)
    }

    var subTab by remember { mutableIntStateOf(0) }
    var negotiatingFactionId by remember { mutableStateOf<String?>(null) }
    var presetDeal by remember { mutableStateOf(NegotiationDeal()) }
    var showChangeDiplomat by remember { mutableStateOf(false) }
    var selectedDirectiveType by remember { mutableStateOf(StrategicOrderType.ATTACK_SETTLEMENT) }
    var selectedDirectiveTargetId by remember(myFacId, campaign.settlements) { mutableStateOf<String?>(null) }

    val quickOpportunities = remember(
        campaign.factions, campaign.settlements, campaign.treaties,
        campaign.playerGold, campaign.clan.influence, campaign.clan.diplomaticCredibility, campaign.hero.fame
    ) {
        DiplomacyEngine.findQuickDealOpportunities(campaign)
    }
    val diplomatRecommendations = remember(
        campaign.factions, campaign.settlements, campaign.treaties,
        campaign.playerGold, campaign.clan.influence, campaign.clan.diplomaticCredibility, campaign.hero.fame
    ) {
        DiplomacyEngine.analyzeDiplomaticSituation(campaign)
    }

    val targetForDialog = negotiatingFactionId?.let { fid -> campaign.factions.firstOrNull { it.id == fid } }
    if (targetForDialog != null) {
        DiplomaticNegotiationDialog(
            campaign = campaign,
            targetFaction = targetForDialog,
            initialDeal = presetDeal,
            onDismiss = { negotiatingFactionId = null },
            onSubmitDeal = { finalDeal ->
                onExecuteNegotiationDeal(targetForDialog.id, finalDeal)
                negotiatingFactionId = null
            }
        )
    }

    val subTabs = listOf("Chancellery", "Realms", "Council Laws", "Chronicle")

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Sovereign Header + Diplomatic Credibility
        item {
            val cred = campaign.clan.diplomaticCredibility
            val credColor = when {
                cred >= 75 -> ForestEmerald
                cred >= 45 -> BurnishedGold
                else -> CrimsonBanner
            }
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Text("Royal Chancellery & Grand Statecraft", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                Text(
                    "${campaign.clan.allegianceType.label}  •  Inf: ${campaign.clan.influence}  •  Fame ${campaign.hero.fame} (+${DiplomacyEngine.fameMultiplier(campaign.hero.fame)}%)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AgedScroll
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Diplomatic Credibility: $cred/100", style = MaterialTheme.typography.labelMedium, color = credColor, fontWeight = FontWeight.Bold)
                    Text(DiplomacyEngine.credibilityTitle(cred), style = MaterialTheme.typography.labelSmall, color = PaleGold)
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (cred / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                    color = credColor,
                    trackColor = ObsidianNight
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isRuler) {
                        Button(
                            onClick = onDeclareKingdom,
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("found_kingdom_button")
                        ) {
                            Text("Proclaim Kingdom", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (myFacId != null) {
                        Button(
                            onClick = onAssembleArmy,
                            enabled = campaign.clan.influence >= 30,
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assemble_army_button")
                        ) {
                            Text("Call Royal Army (30 Inf)")
                        }
                    }
                }
            }
        }

        // Sub-tab selector chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(subTabs.indices.toList()) { idx ->
                    FilterChip(
                        selected = subTab == idx,
                        onClick = { SoundManager.playTabSwitch(); subTab = idx },
                        label = {
                            val suffix = if (idx == 0 && quickOpportunities.isNotEmpty()) " (${quickOpportunities.size})" else ""
                            Text("${subTabs[idx]}$suffix", style = MaterialTheme.typography.labelMedium)
                        },
                        modifier = Modifier.testTag("diplomacy_subtab_$idx")
                    )
                }
            }
        }

        when (subTab) {
            0 -> {
                // SOVEREIGN DIPLOMATIC AUTHORITY GATE
                if (!isRuler) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = AmberTorch) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Gavel, contentDescription = null, tint = AmberTorch, modifier = Modifier.size(20.dp))
                                    Text(
                                        if (myFac != null) "Sovereign Authority Required" else "Independent Banner",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AmberTorch
                                    )
                                }
                                Text(
                                    if (myFac != null) {
                                        "Only Sovereign ${myFac.rulerName} may declare wars, sign peace, or dispatch royal envoys for ${myFac.name}. Ride to ${myFac.rulerName} in person and open Politics -> Counsel Sovereign to sway realm policy!"
                                    } else {
                                        "Independent houses cannot sign kingdom treaties or send royal envoys. Swear fealty as a Vassal/Mercenary or proclaim your own Kingdom to unlock the Royal Chancellery."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmParchment
                                )
                            }
                        }
                    }
                }

                // ACTIVE DIPLOMATIC ENVOYS ON THE ROAD
                if (campaign.activeEnvoys.isNotEmpty()) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "ACTIVE ROYAL ENVOYS RIDING (${campaign.activeEnvoys.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BurnishedGold
                                )
                                campaign.activeEnvoys.forEach { envoy ->
                                    val distLeft = hypot(envoy.targetX - envoy.x, envoy.targetY - envoy.y).roundToInt()
                                    val targetFac = campaign.factions.firstOrNull { it.id == envoy.targetFactionId }
                                    val purposeLabel = when (envoy.purpose) {
                                        EnvoyPurpose.DECLARE_WAR -> "War Herald"
                                        EnvoyPurpose.PROPOSE_PEACE -> "Peace Envoy"
                                        EnvoyPurpose.TREATY_DEAL -> "Treaty Envoy"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${envoy.envoyName} • $purposeLabel -> ${targetFac?.name ?: envoy.targetRulerName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PaleGold,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "Seeking ${envoy.targetRulerName} • ~${distLeft} leagues away",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AgedScroll
                                            )
                                        }
                                        Text("En Route", style = MaterialTheme.typography.labelSmall, color = FrostCyan, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // ROYAL DIPLOMAT ADVISOR (RECRUITABLE ONCE RULER)
                if (isRuler && myFac != null) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(20.dp))
                                        Text("ROYAL DIPLOMAT & CHANCELLERY COUNSEL", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                                    }
                                    if (myFac.diplomatId != null) {
                                        TextButton(
                                            onClick = { SoundManager.playUiClick(); showChangeDiplomat = !showChangeDiplomat },
                                            modifier = Modifier.testTag("toggle_change_diplomat_button")
                                        ) {
                                            Text(if (showChangeDiplomat) "Hide List" else "Replace", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                        }
                                    }
                                }

                                if (myFac.diplomatId == null || showChangeDiplomat) {
                                    Text(
                                        if (myFac.diplomatId == null) {
                                            "Recruit a Royal Diplomat to analyze wars & pacts, boost envoy acceptance odds, and speed royal heralds across Calradia:"
                                        } else {
                                            "Current: ${myFac.diplomatName} (${myFac.diplomatTitle}, +${myFac.diplomatSkill * 4} Score). Select another envoy if desired:"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AgedScroll
                                    )
                                    DiplomacyEngine.diplomatCatalog.forEach { cand ->
                                        val isCurrent = myFac.diplomatId == cand.id
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = SmokedBronze,
                                            border = BorderStroke(1.dp, if (isCurrent) ForestEmerald else IronBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        "${cand.name} — ${cand.title}",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = PaleGold
                                                    )
                                                    Text(
                                                        "${cand.culture.displayName} • +${cand.skill * 4} Deal Score • ${cand.specialty}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FrostCyan
                                                    )
                                                    Text(cand.bio, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                                }
                                                Button(
                                                    onClick = {
                                                        SoundManager.playVictoryFanfare()
                                                        onHireDiplomat(cand.id)
                                                        showChangeDiplomat = false
                                                    },
                                                    enabled = !isCurrent && campaign.playerGold >= cand.hireCost,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (isCurrent) ForestEmerald else BurnishedGold,
                                                        contentColor = if (isCurrent) WarmParchment else ObsidianNight
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("hire_diplomat_${cand.id}")
                                                ) {
                                                    Text(
                                                        if (isCurrent) "Active" else "${cand.hireCost}g",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (myFac.diplomatId != null) {
                                    Text(
                                        "${myFac.diplomatName} (${myFac.diplomatTitle}) — +${myFac.diplomatSkill * 4} Deal Score & Swift Couriers",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ForestEmerald,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (diplomatRecommendations.isEmpty()) {
                                        Text(
                                            "\"Sire, the realm stands balanced. Dispatch envoys from the Realms tab when new frontiers open.\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WarmParchment
                                        )
                                    } else {
                                        diplomatRecommendations.forEach { rec ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = SmokedBronze,
                                                border = BorderStroke(1.dp, Color(rec.colorHex).copy(alpha = 0.7f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(rec.headline, style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                                    Text(rec.rationale, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                                    AcceptanceMeter(
                                                        percent = rec.acceptanceChancePct,
                                                        label = "Projected Acceptance"
                                                    )
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = {
                                                                if (rec.isWarDeclaration) {
                                                                    SoundManager.playWarHorn()
                                                                    onDeclareWar(rec.targetFactionId)
                                                                } else if (rec.deal != null) {
                                                                    SoundManager.playMapMarch()
                                                                    onExecuteNegotiationDeal(rec.targetFactionId, rec.deal)
                                                                }
                                                            },
                                                            colors = ButtonDefaults.buttonColors(
                                                                containerColor = if (rec.isWarDeclaration) CrimsonBanner else ForestEmerald,
                                                                contentColor = WarmParchment
                                                            ),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("diplomat_advise_dispatch_${rec.targetFactionId}")
                                                        ) {
                                                            Text(rec.recommendedAction, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                        }
                                                        if (rec.deal != null) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    SoundManager.playUiClick()
                                                                    presetDeal = rec.deal
                                                                    negotiatingFactionId = rec.targetFactionId
                                                                },
                                                                modifier = Modifier.minimumInteractiveComponentSize()
                                                            ) {
                                                                Text("Customize", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // CHIEF OF WAR (MARSHAL) & WAR COUNCIL DIRECTIVES
                if (myFac != null) {
                    val daysToElection = ((myFac.lastMarshalElectionDay + LegacyAndPoliticsEngine.MARSHAL_TERM_DAYS) - campaign.day).coerceAtLeast(0)
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = CrimsonBanner.copy(alpha = 0.8f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Shield, contentDescription = null, tint = CrimsonBanner, modifier = Modifier.size(20.dp))
                                        Text("WAR COUNCIL & CHIEF OF WAR (MARSHAL)", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                                    }
                                    Text("${daysToElection}d to Vote", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                }
                                Text(
                                    "Chief of War: ${myFac.chiefOfWarName ?: "Vacant"}" +
                                        (if (myFac.chiefOfWarId == "PLAYER") " (YOU — 2-Year Marshal)" else "") +
                                        "  •  Biennial Election Cycle (${LegacyAndPoliticsEngine.MARSHAL_TERM_DAYS}d)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (myFac.chiefOfWarId == "PLAYER") ForestEmerald else WarmParchment
                                )
                                if (myFac.strategicOrder != StrategicOrderType.NONE) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ObsidianNight.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, AmberTorch)
                                    ) {
                                        Text(
                                            "Active Directive: ${myFac.strategicOrder.label} — ${myFac.strategicTargetLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberTorch,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                if (isCommander) {
                                    Text("Issue Realm Campaign Order (Lords & Vassals Obey):", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(
                                            listOf(
                                                StrategicOrderType.ATTACK_SETTLEMENT,
                                                StrategicOrderType.DEFEND_SETTLEMENT,
                                                StrategicOrderType.RALLY_POINT
                                            )
                                        ) { ot ->
                                            FilterChip(
                                                selected = selectedDirectiveType == ot,
                                                onClick = {
                                                    SoundManager.playUiClick()
                                                    selectedDirectiveType = ot
                                                    selectedDirectiveTargetId = null
                                                },
                                                label = { Text(ot.label, style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.testTag("directive_mode_${ot.name}")
                                            )
                                        }
                                    }
                                    val candidateTargets = remember(campaign.settlements, myFacId, myFac.warsWith, selectedDirectiveType) {
                                        val majors = campaign.settlements.filter { it.type != SettlementType.VILLAGE }
                                        when (selectedDirectiveType) {
                                            StrategicOrderType.ATTACK_SETTLEMENT ->
                                                majors.filter { it.factionId in myFac.warsWith }.ifEmpty { majors.filter { it.factionId != myFacId } }
                                            StrategicOrderType.DEFEND_SETTLEMENT ->
                                                majors.filter { it.factionId == myFacId }.sortedByDescending { it.isUnderSiege }
                                            else -> majors
                                        }.take(8)
                                    }
                                    val activeTarget = candidateTargets.firstOrNull { it.id == selectedDirectiveTargetId }
                                        ?: candidateTargets.firstOrNull()
                                    if (candidateTargets.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(candidateTargets, key = { it.id }) { s ->
                                                FilterChip(
                                                    selected = activeTarget?.id == s.id,
                                                    onClick = { SoundManager.playUiClick(); selectedDirectiveTargetId = s.id },
                                                    label = {
                                                        Text(
                                                            if (s.isUnderSiege) "${s.name} (!)" else s.name,
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = {
                                                onIssueStrategicOrder(selectedDirectiveType, activeTarget?.id, activeTarget?.x, activeTarget?.y)
                                            },
                                            enabled = activeTarget != null,
                                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("issue_strategic_order_button")
                                        ) {
                                            Text(
                                                "Order: ${activeTarget?.name ?: "Select"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                onIssueStrategicOrder(StrategicOrderType.FOLLOW_MARSHAL, null, campaign.playerX, campaign.playerY)
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("follow_marshal_button")
                                        ) {
                                            Text("Follow Me", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (myFac.strategicOrder != StrategicOrderType.NONE) {
                                        OutlinedButton(
                                            onClick = { onIssueStrategicOrder(StrategicOrderType.NONE, null, null, null) },
                                            modifier = Modifier.fillMaxWidth().testTag("clear_strategic_order_button")
                                        ) {
                                            Text("Stand Down / Release Lords to Frontier Patrols", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                        }
                                    }
                                } else {
                                    Text(
                                        "Stand for Chief of War at the next biennial War Council (or earn high Prowess & Vassal Merit) to command allied lords in battle!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AgedScroll
                                    )
                                }
                            }
                        }
                    }
                }

                // KINGDOM & FACTION TREASURY
                if (myFac != null) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = FrostCyan) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("KINGDOM & FACTION TREASURY", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
                                    Text(
                                        "${myFac.treasury} Denars",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = BurnishedGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    "Realm Tax Rate: ${myFac.taxRatePct}%  •  ${if (isRuler) "Sovereign Purse Control" else "Steward: ${myFac.rulerName}"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgedScroll
                                )
                                if (myFac.lastTreasuryNote.isNotBlank()) {
                                    Text(myFac.lastTreasuryNote, style = MaterialTheme.typography.labelSmall, color = PaleGold)
                                }
                                if (isRuler) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { SoundManager.playCoins(); onManageKingdomTreasury(true, 500) },
                                            enabled = campaign.playerGold >= 500,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).testTag("kingdom_deposit_500")
                                        ) {
                                            Text("+500g Crown", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
                                        }
                                        OutlinedButton(
                                            onClick = { SoundManager.playCoins(); onManageKingdomTreasury(true, 1500) },
                                            enabled = campaign.playerGold >= 1500,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).testTag("kingdom_deposit_1500")
                                        ) {
                                            Text("+1,500g", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
                                        }
                                        OutlinedButton(
                                            onClick = { SoundManager.playCoins(); onManageKingdomTreasury(false, 500) },
                                            enabled = myFac.treasury >= 500,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).testTag("kingdom_withdraw_500")
                                        ) {
                                            Text("Draw 500g", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                        }
                                    }
                                    Text("Crown Tax Levy Rate:", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(10, 15, 20, 25).forEach { pct ->
                                            FilterChip(
                                                selected = myFac.taxRatePct == pct,
                                                onClick = { SoundManager.playUiClick(); onSetKingdomTaxRate(pct) },
                                                label = { Text("$pct%", style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.testTag("kingdom_tax_$pct")
                                            )
                                        }
                                    }
                                    val loyalWarbands = campaign.worldParties.filter {
                                        it.factionId == myFacId && it.type == WorldPartyType.LORD && it.defeatedUntilDay <= campaign.day
                                    }
                                    if (loyalWarbands.isNotEmpty()) {
                                        Text("War Stipends (Expand Vassal Armies from Coffers):", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                        loyalWarbands.take(4).forEach { lordParty ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    "${lordParty.name} (${lordParty.totalHealthy} men)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = WarmParchment,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(
                                                    onClick = { SoundManager.playCoins(); onAllocateTreasuryStipend(lordParty.id, 450) },
                                                    enabled = myFac.treasury >= 450,
                                                    modifier = Modifier.testTag("kingdom_stipend_${lordParty.id}")
                                                ) {
                                                    Text("Grant 450g Stipend", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val myContrib = myFac.patronContributions[campaign.clan.clanName]
                                        ?: myFac.patronContributions["PLAYER"]
                                        ?: 0
                                    Text(
                                        "Your Patron Contributions: ${myContrib}g  •  Only Sovereign ${myFac.rulerName} may draw from royal coffers.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FrostCyan
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(250, 500, 1000).forEach { amt ->
                                            OutlinedButton(
                                                onClick = { SoundManager.playCoins(); onContributeToFactionTreasury(myFac.id, amt) },
                                                enabled = campaign.playerGold >= amt,
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                                modifier = Modifier.weight(1f).testTag("contribute_faction_$amt")
                                            ) {
                                                Text("+${amt}g (+Inf)", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // CHANCELLERY OVERVIEW + QUICK-DEAL OPPORTUNITIES
                item {
                    Text("QUICK DIPLOMATIC OPPORTUNITIES", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                }
                if (myFacId == null || !isRuler) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Proclaim your own Sovereign Kingdom to unlock Vassal Subjugation, Peaceful Confederation & Annexation, Fief Trading, Coalitions, Proxy Wars, and Ultimatums!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        }
                    }
                } else if (quickOpportunities.isEmpty()) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No instant deals ready right now. Open any Realm's Negotiation Table to offer Denars, tributes, or border fiefs to sway rivals!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        }
                    }
                } else {
                    items(quickOpportunities, key = { "${it.targetFactionId}_${it.title}" }) { opp ->
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = Color(opp.colorHex)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(opp.colorHex))
                                    )
                                    Text(opp.title, style = MaterialTheme.typography.titleMedium, color = PaleGold, modifier = Modifier.weight(1f))
                                    Text("${opp.evaluation.acceptanceChancePercent}% Odds", style = MaterialTheme.typography.labelMedium, color = ForestEmerald, fontWeight = FontWeight.Bold)
                                }
                                Text(opp.subtitle, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                AcceptanceMeter(percent = opp.evaluation.acceptanceChancePercent, label = "Deal Acceptance Meter")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            SoundManager.playMapMarch()
                                            onExecuteNegotiationDeal(opp.targetFactionId, opp.suggestedDeal)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                                        modifier = Modifier.weight(1f).testTag("quick_deal_sign_${opp.targetFactionId}")
                                    ) {
                                        Text("Dispatch Envoy", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            SoundManager.playUiClick()
                                            presetDeal = opp.suggestedDeal
                                            negotiatingFactionId = opp.targetFactionId
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Customize Terms", color = BurnishedGold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Vassal Realms & Power Balance Overview
                val vassalRealms = campaign.factions.filter { myFacId != null && it.vassalOfFactionId == myFacId }
                item {
                    Text("REALM POWER & VASSALAGE", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
                }
                if (vassalRealms.isNotEmpty()) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = ForestEmerald) {
                            Text("Sworn Tributary Vassal Realms (${vassalRealms.size})", style = MaterialTheme.typography.titleMedium, color = ForestEmerald)
                            vassalRealms.forEach { vf ->
                                val vfFiefs = campaign.settlements.count { it.factionId == vf.id && it.type != SettlementType.VILLAGE }
                                Text(
                                    "• ${vf.name} (${vf.rulerName}) — $vfFiefs major fief(s) • Pays +${vfFiefs * 75}g/day",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmParchment
                                )
                            }
                        }
                    }
                }
                items(campaign.factions, key = { "pwr_${it.id}" }) { fac ->
                    val pwr = DiplomacyEngine.realmTotalPower(campaign, fac.id)
                    val fiefs = campaign.settlements.count { it.factionId == fac.id && it.type != SettlementType.VILLAGE }
                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeraldicBannerIcon(sigil = fac.sigil, bannerColorHex = fac.colorHex, size = 24.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    fac.name + if (fac.id == myFacId) " (Your Realm)" else if (fac.vassalOfFactionId == myFacId) " (Vassal)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PaleGold
                                )
                                Text("$fiefs Strongholds • Power $pwr • War Exhaustion ${fac.warExhaustion}%", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            }
                            if (fac.id != myFacId && isRuler) {
                                OutlinedButton(
                                    onClick = {
                                        SoundManager.playUiClick()
                                        presetDeal = NegotiationDeal()
                                        negotiatingFactionId = fac.id
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Send Envoy", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // REALMS & FULL NEGOTIATION ACCESS
                item {
                    Text("KINGDOMS & TREATIES", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                }

                items(campaign.factions, key = { it.id }) { fac ->
                    val fiefCount = campaign.settlements.count { it.factionId == fac.id && it.type != SettlementType.VILLAGE }
                    val power = DiplomacyEngine.realmTotalPower(campaign, fac.id)
                    val isMine = fac.id == myFacId
                    val isMyVassal = myFacId != null && fac.vassalOfFactionId == myFacId
                    val rel = campaign.clan.relationWithFactions[fac.id] ?: 0
                    val stance = if (myFacId != null && !isMine) DiplomacyEngine.getStance(campaign, myFacId, fac.id) else DiplomaticStance.NEUTRAL
                    val treaty = if (myFacId != null && !isMine) DiplomacyEngine.getTreaty(campaign, myFacId, fac.id) else null
                    val atWar = stance == DiplomaticStance.WAR || (myFac?.warsWith?.contains(fac.id) == true)

                    WarPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = when {
                            isMine || isMyVassal -> ForestEmerald
                            atWar -> CrimsonBanner
                            stance == DiplomaticStance.ALLIANCE || stance == DiplomaticStance.COALITION -> FrostCyan
                            else -> IronBorder
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Image(
                                    painter = painterResource(id = factionCrestRes(fac)),
                                    contentDescription = fac.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, Color(fac.colorHex), RoundedCornerShape(8.dp))
                                )
                                HeraldicBannerIcon(sigil = fac.sigil, bannerColorHex = fac.colorHex, size = 28.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(fac.name, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                    Text(
                                        "Ruler: ${fac.rulerName} • Fiefs: $fiefCount • Power: $power",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AgedScroll
                                    )
                                    Text(
                                        "Rel: ${if (rel >= 0) "+$rel" else "$rel"} • Trust: ${fac.trustWithPlayer} • ${if (isMine) "Your Realm" else stance.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            isMine || isMyVassal -> ForestEmerald
                                            atWar -> CrimsonBanner
                                            rel >= 15 -> ForestEmerald
                                            else -> BurnishedGold
                                        }
                                    )
                                }
                            }

                            if (treaty != null && !isMine) {
                                if (atWar) {
                                    val myWarScore = if (treaty.factionA == myFacId) treaty.warScoreAtoB else -treaty.warScoreAtoB
                                    Text(
                                        "War Score: ${if (myWarScore >= 0) "+$myWarScore" else "$myWarScore"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberTorch
                                    )
                                } else if ((treaty.tributePerDay != 0 || treaty.foodPerDay != 0) && myFacId != null) {
                                    val netGold = if (treaty.factionA == myFacId) -treaty.tributePerDay else treaty.tributePerDay
                                    val netFood = if (treaty.factionA == myFacId) -treaty.foodPerDay else treaty.foodPerDay
                                    Text(
                                        "Daily Pact: ${if (netGold >= 0) "+${netGold}g" else "${netGold}g"} • ${if (netFood >= 0) "+${netFood}" else "$netFood"} Grain/day",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (netGold >= 0) ForestEmerald else AmberTorch
                                    )
                                }
                                val totalHostages = treaty.hostageCountA + treaty.hostageCountB
                                if (treaty.marriagePact || totalHostages > 0) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (treaty.marriagePact) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = CrimsonBanner.copy(alpha = 0.22f)
                                            ) {
                                                Text(
                                                    "Dynastic Marriage Pact",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PaleGold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (totalHostages > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = RoyalBlue.copy(alpha = 0.28f)
                                            ) {
                                                Text(
                                                    "Royal Wards: $totalHostages",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FrostCyan,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isMine) {
                                if (isRuler) {
                                    val previewDeal = remember(campaign, fac.id, atWar, stance) {
                                        val req = when {
                                            atWar -> DiplomaticPactRequest.PEACE
                                            stance == DiplomaticStance.TRADE_PACT -> DiplomaticPactRequest.ALLIANCE
                                            else -> DiplomaticPactRequest.TRADE_PACT
                                        }
                                        NegotiationDeal(pactRequest = req)
                                    }
                                    val previewEval = remember(campaign, fac.id, previewDeal) {
                                        DiplomacyEngine.evaluateNegotiationDeal(campaign, fac.id, previewDeal)
                                    }
                                    AcceptanceMeter(
                                        percent = previewEval.acceptanceChancePercent,
                                        label = "${previewDeal.pactRequest.label} Odds"
                                    )
                                    Button(
                                        onClick = {
                                            SoundManager.playUiClick()
                                            presetDeal = NegotiationDeal()
                                            negotiatingFactionId = fac.id
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                        modifier = Modifier.fillMaxWidth().testTag("open_negotiation_${fac.id}")
                                    ) {
                                        Icon(Icons.Default.Handshake, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Draft Envoy Terms (${fac.rulerName})", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SmokedBronze,
                                        border = BorderStroke(1.dp, IronBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            if (myFac != null) {
                                                "Sovereign Only: Speak in person with ${myFac.rulerName} to urge war, peace, or treaties with ${fac.name}."
                                            } else {
                                                "Independent House: Swear fealty or proclaim a Kingdom before sending diplomatic envoys."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AgedScroll,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onSendGift(fac.id, 300) },
                                        enabled = campaign.playerGold >= 300,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("Gift 300g", color = BurnishedGold, style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (myFacId == null) {
                                        OutlinedButton(
                                            onClick = { onJoinMercenary(fac.id) },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Mercenary", color = FrostCyan, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Button(
                                            onClick = { onSwearVassal(fac.id) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Vassal", style = MaterialTheme.typography.labelMedium)
                                        }
                                    } else if (isRuler && atWar) {
                                        val peaceEval = DiplomacyEngine.evaluateNegotiationDeal(
                                            campaign, fac.id, NegotiationDeal(pactRequest = DiplomaticPactRequest.PEACE)
                                        )
                                        Button(
                                            onClick = { onProposePeace(fac.id) },
                                            modifier = Modifier.weight(1.6f).testTag("send_peace_envoy_${fac.id}"),
                                            colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Send Peace Envoy (${peaceEval.acceptanceChancePercent}%)", style = MaterialTheme.typography.labelMedium)
                                        }
                                    } else if (isRuler) {
                                        OutlinedButton(
                                            onClick = { onDeclareWar(fac.id) },
                                            modifier = Modifier.weight(1f).testTag("send_war_herald_${fac.id}"),
                                            border = BorderStroke(1.dp, CrimsonBanner),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Send War Herald", color = CrimsonBanner, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }

                                if (isRuler) {
                                    val defectChance = DiplomacyEngine.persuasionChancePercent(campaign.hero, rel, 28)
                                    OutlinedButton(
                                        onClick = { onRecruitNoble(fac.id) },
                                        enabled = campaign.playerGold >= 2500 && campaign.clan.influence >= 30,
                                        modifier = Modifier.fillMaxWidth(),
                                        border = BorderStroke(1.dp, BurnishedGold)
                                    ) {
                                        Text("Sway Warchief to Defect — 2,500g / 30 Inf (${defectChance}%)", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    Text("ROYAL COUNCIL & REALM LAWS", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
                }
                if (myFac == null) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Join or found a Kingdom to enact Realm Laws.", color = AgedScroll)
                        }
                    }
                } else {
                    items(KingdomPolicy.entries, key = { it.name }) { policy ->
                        val active = policy in myFac.activePolicies
                        WarPanelCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (active) ForestEmerald else IronBorder
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(policy.title, style = MaterialTheme.typography.titleMedium, color = if (active) ForestEmerald else PaleGold)
                                    Text(policy.effectSummary, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                                }
                                OutlinedButton(
                                    onClick = { onTogglePolicy(policy) },
                                    enabled = campaign.clan.influence >= policy.influenceCost,
                                    border = BorderStroke(1.dp, if (active) CrimsonBanner else BurnishedGold),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        if (active) "Repeal (${policy.influenceCost})" else "Enact (${policy.influenceCost})",
                                        color = if (active) CrimsonBanner else BurnishedGold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                item {
                    Text("REALM CHRONICLE", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
                }
                items(campaign.chronicle) { log ->
                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Day ${log.day} • ${log.category.name}", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                        Text(log.text, style = MaterialTheme.typography.bodyMedium, color = WarmParchment)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiplomaticNegotiationDialog(
    campaign: CampaignState,
    targetFaction: Faction,
    initialDeal: NegotiationDeal,
    onDismiss: () -> Unit,
    onSubmitDeal: (NegotiationDeal) -> Unit
) {
    val myFacId = campaign.clan.allegianceFactionId
    var deal by remember(targetFaction.id, initialDeal) { mutableStateOf(initialDeal) }
    val eval = remember(campaign, targetFaction.id, deal) {
        DiplomacyEngine.evaluateNegotiationDeal(campaign, targetFaction.id, deal)
    }

    val myMajorSettlements = remember(campaign.settlements, myFacId) {
        campaign.settlements.filter { (it.ownedByPlayer || (myFacId != null && it.factionId == myFacId)) && it.type != SettlementType.VILLAGE }
    }
    val targetMajorSettlements = remember(campaign.settlements, targetFaction.id) {
        campaign.settlements.filter { it.factionId == targetFaction.id && it.type != SettlementType.VILLAGE }
    }
    val thirdPartyFactions = remember(campaign.factions, myFacId, targetFaction.id) {
        campaign.factions.filter { it.id != targetFaction.id && it.id != myFacId }
    }

    val isUltimatum = deal.pactRequest in setOf(
        DiplomaticPactRequest.THREATEN_FIEF,
        DiplomaticPactRequest.THREATEN_VASSAL
    )
    val scoreColor = when {
        eval.accepted -> ForestEmerald
        isUltimatum -> AmberTorch
        else -> CrimsonBanner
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
                HeraldicBannerIcon(sigil = targetFaction.sigil, bannerColorHex = targetFaction.colorHex, size = 28.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Treaty Table: ${targetFaction.name}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                    Text(
                        "Envoy: ${targetFaction.rulerName} • Trust ${targetFaction.trustWithPlayer}/100",
                        style = MaterialTheme.typography.labelSmall,
                        color = AgedScroll
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live AI Deal Evaluation Banner + Acceptance Percentage Meter
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.5.dp, scoreColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (eval.accepted) "LIKELY ACCEPTED" else if (isUltimatum) "ULTIMATUM DEFIED (WAR!)" else "COUNTER-TERMS LIKELY",
                                style = MaterialTheme.typography.labelLarge,
                                color = scoreColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Score: ${if (eval.netScore >= 0) "+${eval.netScore}" else "${eval.netScore}"} (${eval.acceptanceChancePercent}%)",
                                style = MaterialTheme.typography.labelLarge,
                                color = scoreColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AcceptanceMeter(percent = eval.acceptanceChancePercent, label = "Deal Acceptance Meter")
                        Text(eval.summary, style = MaterialTheme.typography.bodySmall, color = WarmParchment)
                        eval.reasons.take(5).forEach { (label, pts) ->
                            val ptColor = if (pts >= 0) ForestEmerald else CrimsonBanner
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("• $label", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                Text(if (pts >= 0) "+$pts" else "$pts", style = MaterialTheme.typography.labelSmall, color = ptColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 1. Treaty / Statecraft Objective
                Text("1. STATECRAFT OBJECTIVE", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DiplomaticPactRequest.entries) { req ->
                        FilterChip(
                            selected = deal.pactRequest == req,
                            onClick = { SoundManager.playUiClick(); deal = deal.copy(pactRequest = req) },
                            label = { Text(req.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("pact_chip_${req.name}")
                        )
                    }
                }
                Text(deal.pactRequest.shortDescription, style = MaterialTheme.typography.labelSmall, color = FrostCyan)

                if (deal.pactRequest == DiplomaticPactRequest.INCITE_WAR || deal.pactRequest == DiplomaticPactRequest.BROKER_PEACE) {
                    Text("Select Third Kingdom:", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(thirdPartyFactions, key = { it.id }) { tf ->
                            FilterChip(
                                selected = deal.thirdPartyFactionId == tf.id,
                                onClick = { SoundManager.playUiClick(); deal = deal.copy(thirdPartyFactionId = tf.id) },
                                label = { Text(tf.name.split(" ").first(), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // 2. Offer Gold & Daily Tributes
                Text("2. YOUR OFFERS (Your Gold: ${campaign.playerGold}g)", style = MaterialTheme.typography.labelLarge, color = ForestEmerald)
                val maxOfferGold = campaign.playerGold.coerceIn(0, 50000).toFloat()
                if (maxOfferGold >= 500f) {
                    Text("Offer Lump Denars: ${deal.offeredGold}g", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                    Slider(
                        value = deal.offeredGold.toFloat().coerceAtMost(maxOfferGold),
                        onValueChange = { v -> deal = deal.copy(offeredGold = ((v / 250f).roundToInt() * 250).coerceIn(0, campaign.playerGold)) },
                        valueRange = 0f..maxOfferGold
                    )
                }
                Text("Offer Daily Tribute: ${deal.offeredGoldPerDay}g/day & ${deal.offeredFoodPerDay} Grain/day", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                Slider(
                    value = deal.offeredGoldPerDay.toFloat(),
                    onValueChange = { v -> deal = deal.copy(offeredGoldPerDay = ((v / 50f).roundToInt() * 50).coerceIn(0, 1200)) },
                    valueRange = 0f..1200f
                )
                Slider(
                    value = deal.offeredFoodPerDay.toFloat(),
                    onValueChange = { v -> deal = deal.copy(offeredFoodPerDay = v.roundToInt().coerceIn(0, 20)) },
                    valueRange = 0f..20f
                )

                // 3. Demand Gold & Tributes
                Text("3. YOUR DEMANDS (Their Treasury: ${targetFaction.treasury}g)", style = MaterialTheme.typography.labelLarge, color = AmberTorch)
                val maxDemandGold = (targetFaction.treasury + 500).coerceIn(500, 30000).toFloat()
                Text("Demand Lump Denars: ${deal.demandedGold}g", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                Slider(
                    value = deal.demandedGold.toFloat().coerceAtMost(maxDemandGold),
                    onValueChange = { v -> deal = deal.copy(demandedGold = ((v / 250f).roundToInt() * 250).coerceIn(0, maxDemandGold.toInt())) },
                    valueRange = 0f..maxDemandGold
                )
                Text("Demand Daily Tribute: ${deal.demandedGoldPerDay}g/day & ${deal.demandedFoodPerDay} Grain/day", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                Slider(
                    value = deal.demandedGoldPerDay.toFloat(),
                    onValueChange = { v -> deal = deal.copy(demandedGoldPerDay = ((v / 50f).roundToInt() * 50).coerceIn(0, 1000)) },
                    valueRange = 0f..1000f
                )

                // 4. Fief Trading (Buy / Swap Castles & Towns!)
                if (myMajorSettlements.isNotEmpty()) {
                    Text("4A. OFFER YOUR FIEFS (+Bound Villages):", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(myMajorSettlements, key = { it.id }) { s ->
                            val sel = s.id in deal.offeredSettlementIds
                            val pts = DiplomacyEngine.settlementDiplomaticValue(campaign, s)
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    SoundManager.playUiClick()
                                    val next = if (sel) deal.offeredSettlementIds - s.id else deal.offeredSettlementIds + s.id
                                    deal = deal.copy(offeredSettlementIds = next)
                                },
                                label = { Text("${s.name} (+$pts)", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                if (targetMajorSettlements.isNotEmpty()) {
                    Text("4B. DEMAND THEIR FIEFS (+Bound Villages):", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(targetMajorSettlements, key = { it.id }) { s ->
                            val sel = s.id in deal.demandedSettlementIds
                            val pts = DiplomacyEngine.settlementDiplomaticValue(campaign, s)
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    SoundManager.playUiClick()
                                    val next = if (sel) deal.demandedSettlementIds - s.id else deal.demandedSettlementIds + s.id
                                    deal = deal.copy(demandedSettlementIds = next)
                                },
                                label = { Text("${s.name} (-$pts)", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("demand_fief_${s.id}")
                            )
                        }
                    }
                }

                // 4C. Medieval Guarantees (Hostages, Dynastic Marriage Pact & Prisoners)
                val captivesFromTarget = remember(campaign.capturedLords, targetFaction.id) {
                    campaign.capturedLords.filter { it.factionId == targetFaction.id }
                }
                Text("4C. MEDIEVAL GUARANTEES & PRISONERS", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                Text("Offer Royal Hostages (Wards):", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 2).forEach { cnt ->
                        FilterChip(
                            selected = deal.offeredHostages == cnt,
                            onClick = { SoundManager.playUiClick(); deal = deal.copy(offeredHostages = cnt) },
                            label = { Text(if (cnt == 0) "None" else "$cnt Ward(s)", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("offer_hostages_$cnt")
                        )
                    }
                }
                Text("Demand Royal Hostages:", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 2).forEach { cnt ->
                        FilterChip(
                            selected = deal.demandedHostages == cnt,
                            onClick = { SoundManager.playUiClick(); deal = deal.copy(demandedHostages = cnt) },
                            label = { Text(if (cnt == 0) "None" else "$cnt Ward(s)", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("demand_hostages_$cnt")
                        )
                    }
                }
                FilterChip(
                    selected = deal.includeMarriagePact,
                    onClick = { SoundManager.playUiClick(); deal = deal.copy(includeMarriagePact = !deal.includeMarriagePact) },
                    label = { Text("Seal Dynastic Marriage Pact (+Favor & Ties)", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("toggle_marriage_pact")
                )
                if (captivesFromTarget.isNotEmpty()) {
                    Text("Release Captured ${targetFaction.name} Lords (${captivesFromTarget.size} held):", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0..captivesFromTarget.size.coerceAtMost(3)).forEach { cnt ->
                            FilterChip(
                                selected = deal.offeredPrisonerCount == cnt,
                                onClick = { SoundManager.playUiClick(); deal = deal.copy(offeredPrisonerCount = cnt) },
                                label = { Text(if (cnt == 0) "Keep" else "Free $cnt", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("release_prisoners_$cnt")
                            )
                        }
                    }
                }

                // 5. Envoy Influence Boost
                Text("5. ENVOY INFLUENCE WEIGHT (Avail: ${campaign.clan.influence})", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 15, 30, 50).forEach { inf ->
                        FilterChip(
                            selected = deal.influenceToSpend == inf,
                            enabled = campaign.clan.influence >= inf,
                            onClick = { SoundManager.playUiClick(); deal = deal.copy(influenceToSpend = inf) },
                            label = { Text("+${inf} Inf", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            val hasTerms = deal.pactRequest != DiplomaticPactRequest.NONE ||
                deal.offeredGold > 0 || deal.demandedGold > 0 ||
                deal.offeredSettlementIds.isNotEmpty() || deal.demandedSettlementIds.isNotEmpty()
            Button(
                onClick = {
                    SoundManager.playMapMarch()
                    onSubmitDeal(deal)
                },
                enabled = hasTerms,
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        eval.accepted -> ForestEmerald
                        isUltimatum -> CrimsonBanner
                        else -> BurnishedGold
                    },
                    contentColor = if (eval.accepted || isUltimatum) WarmParchment else ObsidianNight
                ),
                modifier = Modifier.testTag("submit_negotiation_deal_button")
            ) {
                Text(
                    when {
                        eval.accepted -> "Dispatch Envoy (${eval.acceptanceChancePercent}%)"
                        isUltimatum -> "Send Ultimatum Herald"
                        else -> "Dispatch Proposal (${eval.acceptanceChancePercent}%)"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { SoundManager.playUiClick(); onDismiss() }) {
                Text("Cancel", color = PaleGold)
            }
        }
    )
}

@Composable
fun AcceptanceMeter(
    percent: Int,
    label: String = "Acceptance Odds",
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    val barColor = when {
        clamped >= 70 -> ForestEmerald
        clamped >= 45 -> BurnishedGold
        else -> CrimsonBanner
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AgedScroll)
            Text(
                "$clamped%",
                style = MaterialTheme.typography.labelMedium,
                color = barColor,
                fontWeight = FontWeight.Bold
            )
        }
        LinearProgressIndicator(
            progress = { clamped / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = ObsidianNight
        )
    }
}
