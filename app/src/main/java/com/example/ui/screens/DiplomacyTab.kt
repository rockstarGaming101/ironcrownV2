package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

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
        // Treasury & Cheat Vault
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

        // Trade Goods & Provisions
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

        // Owned Equipment & Armory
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
    onAssembleArmy: () -> Unit
) {
    val myFacId = campaign.clan.allegianceFactionId
    val myFac = campaign.factions.firstOrNull { it.id == myFacId }
    val isRuler = campaign.clan.allegianceType == AllegianceType.RULER

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Sovereign Status & Royal Army
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Text("Royal Chancellery & Diplomacy", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                Text(
                    "Status: ${campaign.clan.allegianceType.label}  •  Inf: ${campaign.clan.influence}  •  Fame ${campaign.hero.fame} (${CampaignEngine.fameRankTitle(campaign.hero.fame)}, +${DiplomacyEngine.fameMultiplier(campaign.hero.fame)}%)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AgedScroll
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
                            Text("Proclaim Kingdom")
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
                            Text("Call Army (30 Inf)")
                        }
                    }
                }
            }
        }

        // Royal Council & Kingdom Policies (when in a faction)
        if (myFac != null) {
            item {
                Text("ROYAL COUNCIL & REALM LAWS", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
            }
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

        item {
            Text("KINGDOMS & TREATIES", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }

        items(campaign.factions, key = { it.id }) { fac ->
            val fiefCount = campaign.settlements.count { it.factionId == fac.id && it.type != SettlementType.VILLAGE }
            val isMine = fac.id == myFacId
            val rel = campaign.clan.relationWithFactions[fac.id] ?: 0
            val stance = if (myFacId != null && !isMine) DiplomacyEngine.getStance(campaign, myFacId, fac.id) else DiplomaticStance.NEUTRAL
            val treaty = if (myFacId != null && !isMine) DiplomacyEngine.getTreaty(campaign, myFacId, fac.id) else null
            val atWar = stance == DiplomaticStance.WAR || (myFac?.warsWith?.contains(fac.id) == true)

            WarPanelCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = when {
                    isMine -> ForestEmerald
                    atWar -> CrimsonBanner
                    stance == DiplomaticStance.ALLIANCE -> FrostCyan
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
                                "Ruler: ${fac.rulerName} • Fiefs: $fiefCount • Clans: ${fac.nobleClansCount}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                            Text(
                                "Relation: ${if (rel >= 0) "+$rel" else "$rel"}  •  Stance: ${if (isMine) "Your Realm" else stance.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    isMine -> ForestEmerald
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
                            val estTribute = if (myFacId != null) DiplomacyEngine.calculatePeaceTribute(campaign, myFacId, fac.id) else 0
                            val tributeText = when {
                                estTribute > 0 -> "Est. Peace Tribute: You pay ${estTribute}g/d"
                                estTribute < 0 -> "Est. Peace Tribute: They pay ${-estTribute}g/d"
                                else -> "Est. White Peace"
                            }
                            Text(
                                "War Score: ${if (myWarScore >= 0) "+$myWarScore" else "$myWarScore"}  •  $tributeText",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTorch
                            )
                        } else if (treaty.tributePerDay != 0 && myFacId != null) {
                            val net = if (treaty.factionA == myFacId) -treaty.tributePerDay else treaty.tributePerDay
                            Text(
                                if (net >= 0) "Receiving Tribute: +${net}g/day" else "Paying Tribute: ${-net}g/day",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (net >= 0) ForestEmerald else CrimsonBanner
                            )
                        }
                    }

                    if (!isMine) {
                        // Row 1: Envoy Gift + Mercenary/Vassal or War/Peace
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
                            } else if (atWar) {
                                val peaceChance = DiplomacyEngine.persuasionChancePercent(campaign.hero, rel, 14)
                                Button(
                                    onClick = { onProposePeace(fac.id) },
                                    modifier = Modifier.weight(1.6f),
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Peace Envoy (${peaceChance}%)", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onDeclareWar(fac.id) },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, CrimsonBanner),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Declare War", color = CrimsonBanner, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        // Row 2: Treaties & Warchief Defection when player belongs to a Kingdom and is not at war
                        if (myFacId != null && !atWar) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { onProposeTreaty(fac.id, DiplomaticStance.TRADE_PACT) },
                                    enabled = stance != DiplomaticStance.TRADE_PACT && stance != DiplomaticStance.ALLIANCE,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("Trade (15)", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                                }
                                OutlinedButton(
                                    onClick = { onProposeTreaty(fac.id, DiplomaticStance.NON_AGGRESSION) },
                                    enabled = stance == DiplomaticStance.NEUTRAL,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("NAP (20)", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                                }
                                OutlinedButton(
                                    onClick = { onProposeTreaty(fac.id, DiplomaticStance.ALLIANCE) },
                                    enabled = stance != DiplomaticStance.ALLIANCE,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("Ally (35)", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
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
                                Text("Persuade Rival Warchief to Defect — 2,500g / 30 Inf (${defectChance}%)", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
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
