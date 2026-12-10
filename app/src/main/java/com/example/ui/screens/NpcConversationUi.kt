package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.engine.LegacyAndPoliticsEngine
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun NpcConversationDialog(
    campaign: CampaignState,
    nobleId: String,
    partyId: String? = null,
    onDismiss: () -> Unit,
    onGiftNoble: (String, Int) -> Unit,
    onAcceptQuestForNoble: (String, QuestType) -> Unit,
    onClaimQuest: (String) -> Unit,
    onProposeMarriageTerms: (nobleId: String, dowry: Int, subjectId: String, mode: MarriageTransferMode) -> Unit,
    onPersuadeDefection: (String) -> Unit,
    onJoinMercenary: (String) -> Unit,
    onSwearVassal: (String) -> Unit,
    onAttackParty: (String) -> Unit
) {
    val noble = campaign.nobles.firstOrNull { it.id == nobleId } ?: return
    val fac = campaign.factions.firstOrNull { it.id == noble.factionId }
    val parent = noble.parentNobleId?.let { pid -> campaign.nobles.firstOrNull { it.id == pid } }
    val home = campaign.settlements.firstOrNull { it.id == noble.homeSettlementId }
    val party = (partyId ?: noble.partyId)?.let { pid ->
        campaign.worldParties.firstOrNull { it.id == pid && it.defeatedUntilDay <= campaign.day && it.totalHealthy > 0 }
    }
    val rel = campaign.clan.relationWithFactions[noble.factionId] ?: 0
    val isRhagaea = noble.id == "nob_fac_empire_ruler"
    val myFacId = campaign.clan.allegianceFactionId
    val atWar = myFacId != null && fac != null && DiplomacyEngine.getStance(campaign, myFacId, fac.id) == DiplomaticStance.WAR

    // Tabs: 0 = Speak & Gift, 1 = Contracts, 2 = Marriage, 3 = Politics
    var activeTab by remember(nobleId) { mutableIntStateOf(0) }

    val adultChildren = remember(campaign.clan.children) {
        campaign.clan.children.filter { it.age >= 18 && !it.traitTag.startsWith("Wed ", ignoreCase = true) }
    }
    val validSubjects = remember(campaign.hero, campaign.clan.spouse, adultChildren, noble.isFemale) {
        buildList {
            if (campaign.clan.spouse == null && campaign.hero.isFemale != noble.isFemale) {
                add("HERO" to "${campaign.hero.name} (Self)")
            }
            adultChildren
                .filter { it.isFemale != noble.isFemale }
                .forEach { child ->
                    add(child.id to "${child.name} (${child.age}y Heir)")
                }
        }
    }
    var selectedSubjectId by remember(nobleId, validSubjects) {
        mutableStateOf(validSubjects.firstOrNull()?.first ?: "HERO")
    }
    var transferMode by remember(nobleId) {
        mutableStateOf(MarriageTransferMode.JOIN_PLAYER_CLAN)
    }
    var dowryFloat by remember(nobleId) { mutableFloatStateOf(1500f) }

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
                Image(
                    painter = painterResource(id = noblePortraitRes(noble)),
                    contentDescription = noble.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, Color(fac?.colorHex ?: 0xFFC29B48L), RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("${noble.title} ${noble.name}", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                    Text(
                        "${noble.clanName} • ${fac?.name ?: "Independent"} • ${noble.age}y",
                        style = MaterialTheme.typography.bodySmall,
                        color = AgedScroll
                    )
                    Text(
                        "Favor: ${noble.favorWithPlayer} • Loyalty: ${noble.loyaltyToRuler}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (noble.favorWithPlayer >= 15) ForestEmerald else BurnishedGold
                    )
                }
                if (fac != null) {
                    HeraldicBannerIcon(sigil = fac.sigil, bannerColorHex = fac.colorHex, size = 32.dp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val greeting = when {
                    !noble.alive -> "May their soul rest in the halls of Calradia."
                    atWar -> "\"Speak quickly, enemy of ${fac?.name ?: "our realm"}. My steel is bare.\""
                    isRhagaea -> "\"Since Emperor Arenicos' death, the Southern Empire stands on steel and loyalty. What brings you before the Empress?\""
                    noble.favorWithPlayer >= 25 -> "\"Well met, trusted friend ${campaign.hero.name}! Speak openly as kin.\""
                    noble.isRuler -> "\"${fac?.name ?: "Our realm"} welcomes wise counsel. State your business, Warchief.\""
                    else -> "\"Greetings, traveler. I hold court for ${noble.clanName} in ${home?.name ?: "Calradia"}.\""
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.dp, IronBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        greeting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchment,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                // Conversation Topics Selector
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val topics = listOf(0 to "Speak & Gift", 1 to "Tasks", 2 to "Marriage", 3 to "Politics")
                    items(topics) { (idx, label) ->
                        FilterChip(
                            selected = activeTab == idx,
                            onClick = { SoundManager.playTabSwitch(); activeTab = idx },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("npc_talk_tab_$idx")
                        )
                    }
                }

                when (activeTab) {
                    0 -> {
                        Text(
                            "Home Fief: ${home?.name ?: "Calradia"}  •  Faction Relation: ${if (rel >= 0) "+$rel" else "$rel"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostCyan
                        )
                        if (noble.deceasedSpouseName != null) {
                            Text("Widowed of ${noble.deceasedSpouseName}", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                        } else if (noble.spouseNobleId != null) {
                            val spLabel = if (noble.spouseNobleId == "PLAYER_HERO") campaign.hero.name
                            else campaign.nobles.firstOrNull { it.id == noble.spouseNobleId }?.name ?: "Noble Spouse"
                            Text("Spouse: $spLabel", style = MaterialTheme.typography.labelMedium, color = AgedScroll)
                        }
                        Text("Bestow Denars to earn Favor (+Favor helps Politics & Marriage):", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(250, 500, 1000).forEach { amt ->
                                OutlinedButton(
                                    onClick = { SoundManager.playCoins(); onGiftNoble(noble.id, amt) },
                                    enabled = campaign.playerGold >= amt && noble.alive,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f).testTag("npc_gift_${amt}_button")
                                ) {
                                    Text("${amt}g", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                }
                            }
                        }
                        if (party != null) {
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    SoundManager.playWarHorn()
                                    onDismiss()
                                    onAttackParty(party.id)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                                modifier = Modifier.fillMaxWidth().testTag("npc_talk_attack_button")
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Draw Steel Against ${party.name} (${party.totalHealthy} Troops)")
                            }
                        }
                    }

                    1 -> {
                        val existing = campaign.activeQuests.firstOrNull { it.giverNobleId == noble.id }
                        if (existing != null) {
                            Text(existing.title, style = MaterialTheme.typography.titleSmall, color = BurnishedGold)
                            Text(existing.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            Text(
                                "Progress: ${existing.progress}/${existing.targetCount} • Due Day ${existing.expiresDay}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FrostCyan
                            )
                            if (existing.progress >= existing.targetCount) {
                                Button(
                                    onClick = { SoundManager.playCoins(); onClaimQuest(existing.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Claim Reward (+14 Favor, +${existing.rewardGold}g)") }
                            }
                        } else {
                            Text("Ask ${noble.title} ${noble.name} if they have any task for your warband:", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            Button(
                                onClick = { SoundManager.playOrderDrum(); onAcceptQuestForNoble(noble.id, QuestType.AID_IN_WAR) },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_war_button")
                            ) { Text("Aid in War (Defeat 2 Foes • +1250g & +14 Favor)") }
                            OutlinedButton(
                                onClick = { SoundManager.playOrderDrum(); onAcceptQuestForNoble(noble.id, QuestType.DELIVER_GRAIN) },
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_grain_button")
                            ) { Text("Deliver Grain Levy (8 Grain • +580g & +14 Favor)", color = BurnishedGold) }
                            OutlinedButton(
                                onClick = { SoundManager.playOrderDrum(); onAcceptQuestForNoble(noble.id, QuestType.HUNT_BANDITS) },
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_bandit_button")
                            ) { Text("Clear Roads of Raiders (+720g & +14 Favor)", color = PaleGold) }
                        }
                    }

                    2 -> {
                        val canCourt = noble.alive &&
                            noble.spouseNobleId == null &&
                            noble.age >= 18 &&
                            (noble.isEligibleForMarriage || noble.isWidowed || isRhagaea)

                        if (!canCourt) {
                            Text(
                                "${noble.title} ${noble.name} is not currently available for marriage.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        } else if (validSubjects.isEmpty()) {
                            Text(
                                "Marriage is permitted only between a man and a woman, with 1 living spouse max. No eligible unmarried clan member of opposite sex is currently available.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgedScroll
                            )
                        } else {
                            if (isRhagaea) {
                                Text(
                                    "Imperial Privilege: Empress Rhagaea accepts proposals only from your clan — AI warchiefs never court her.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FrostCyan
                                )
                            }
                            Text("Propose Match For:", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(validSubjects) { (subId, subName) ->
                                    FilterChip(
                                        selected = selectedSubjectId == subId,
                                        onClick = { SoundManager.playUiClick(); selectedSubjectId = subId },
                                        label = { Text(subName, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            if (selectedSubjectId != "HERO") {
                                Text("Dynastic Arrangement:", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN,
                                        onClick = { transferMode = MarriageTransferMode.JOIN_PLAYER_CLAN },
                                        label = { Text("Join Your Clan", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = transferMode == MarriageTransferMode.MARRY_OFF_TO_TARGET_CLAN,
                                        onClick = { transferMode = MarriageTransferMode.MARRY_OFF_TO_TARGET_CLAN },
                                        label = { Text("Marry Off (Receive Dowry)", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                transferMode = MarriageTransferMode.JOIN_PLAYER_CLAN
                            }

                            val dowryInt = dowryFloat.roundToInt().coerceIn(1, 20000)
                            val odds = LegacyAndPoliticsEngine.marriageAcceptanceChance(
                                state = campaign,
                                target = noble,
                                parent = parent,
                                dowryGold = dowryInt,
                                transferMode = transferMode
                            )
                            Text(
                                if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) {
                                    "Offered Dowry: ${dowryInt} Denars (1 - 20,000g) • Odds: ${odds}%"
                                } else {
                                    "Requested Dowry: ${dowryInt} Denars (1 - 20,000g) • Odds: ${odds}%"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (odds >= 70) ForestEmerald else BurnishedGold
                            )
                            Slider(
                                value = dowryFloat,
                                onValueChange = { dowryFloat = it },
                                valueRange = 1f..20000f,
                                colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = BurnishedGold),
                                modifier = Modifier.testTag("marriage_dowry_slider")
                            )
                            Button(
                                onClick = {
                                    SoundManager.playMarriageBells()
                                    onProposeMarriageTerms(noble.id, dowryInt, selectedSubjectId, transferMode)
                                },
                                enabled = transferMode != MarriageTransferMode.JOIN_PLAYER_CLAN || campaign.playerGold >= dowryInt,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = PaleGold),
                                modifier = Modifier.fillMaxWidth().testTag("npc_propose_marriage_button")
                            ) {
                                Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Propose Marriage at the Church (${dowryInt}g)")
                            }
                        }
                    }

                    else -> {
                        if (fac != null && myFacId != fac.id) {
                            if (myFacId == null) {
                                Text("Swear Oath to ${fac.name}:", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { SoundManager.playWarHorn(); onJoinMercenary(fac.id) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Mercenary", color = FrostCyan) }
                                    Button(
                                        onClick = { SoundManager.playWarHorn(); onSwearVassal(fac.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Swear Vassal") }
                                }
                            } else if (campaign.clan.allegianceType == AllegianceType.RULER && !noble.isRuler) {
                                Button(
                                    onClick = { SoundManager.playUiClick(); onPersuadeDefection(noble.id) },
                                    enabled = noble.favorWithPlayer >= 12 && campaign.playerGold >= 2200 && campaign.clan.influence >= 25,
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Persuade ${noble.title} ${noble.name} to Defect (2,200g / 25 Inf)")
                                }
                            } else {
                                val vassalRank = CampaignEngine.vassalRankTitle(campaign.clan.vassalMerit)
                                Text(
                                    "Your Current Rank: $vassalRank (${campaign.clan.vassalMerit} Merit)\nLead sieges and field victories for your Liege to earn Fief Awards!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgedScroll
                                )
                            }
                        } else {
                            Text(
                                "${noble.title} ${noble.name} serves alongside your banner (${noble.loyaltyToRuler}% loyalty).",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestEmerald
                            )
                        }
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
fun CaptiveBribeDialog(
    captivity: PlayerCaptivityState,
    playerGold: Int,
    onPayBribe: () -> Unit,
    onEndureEscape: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = CrimsonBanner,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = CrimsonBanner)
                Text("Held Captive!")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Defeated on the field, you were taken prisoner by ${captivity.captorName} on Day ${captivity.capturedDay}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaleGold
                )
                Text(
                    "The sentries whisper they will unlock your irons for a bribe of ${captivity.ransomDemandGold} Denars, or you may wait in chains for a chance to slip away.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { SoundManager.playCoins(); onPayBribe() },
                enabled = playerGold >= captivity.ransomDemandGold,
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("pay_captivity_bribe_button")
            ) {
                Text("Bribe Guards (${captivity.ransomDemandGold}g)", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { SoundManager.playUiClick(); onEndureEscape() },
                border = BorderStroke(1.dp, IronBorder),
                modifier = Modifier.testTag("endure_escape_button")
            ) {
                Text("Escape After Captivity (+Days)", color = AgedScroll)
            }
        }
    )
}

@Composable
fun FiefDistributionDialog(
    vote: FiefDistributionVote,
    playerInfluence: Int,
    onVoteCandidate: (candidateId: String, influenceSpent: Int) -> Unit
) {
    var selectedCandidateId by remember(vote.settlementId) {
        mutableStateOf(vote.candidates.firstOrNull { it.isPlayer }?.candidateId ?: vote.candidates.first().candidateId)
    }
    var influenceToSpend by remember { mutableIntStateOf(24.coerceAtMost(playerInfluence)) }

    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Castle, contentDescription = null, tint = BurnishedGold)
                Text("Fief Award: ${vote.settlementName}")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${vote.factionName} has captured ${vote.settlementName}! Cast your vote in the Warchief Council:",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
                vote.candidates.forEach { c ->
                    val active = c.candidateId == selectedCandidateId
                    Surface(
                        onClick = { SoundManager.playUiClick(); selectedCandidateId = c.candidateId },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) WornLeather else SmokedBronze,
                        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) BurnishedGold else IronBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(if (c.isPlayer) "${c.name} (YOU)" else "Warchief ${c.name}", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                Text("${c.clanName} • Fiefs: ${c.existingFiefCount} • Merit: ${c.meritScore}", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                            }
                            Text("${c.baseVotes} Votes", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                        }
                    }
                }
                Text("Spend Influence ($playerInfluence avail): $influenceToSpend", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 12, 24, 48).forEach { amt ->
                        FilterChip(
                            selected = influenceToSpend == amt,
                            onClick = { SoundManager.playUiClick(); influenceToSpend = amt.coerceAtMost(playerInfluence) },
                            enabled = playerInfluence >= amt,
                            label = { Text("${amt}i") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    SoundManager.playVictoryFanfare()
                    onVoteCandidate(selectedCandidateId, influenceToSpend.coerceAtMost(playerInfluence))
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("confirm_fief_vote_button")
            ) { Text("Cast Council Vote", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
fun RhagaeaSuccessionDialog(
    heroName: String,
    onAssumeLeadership: () -> Unit,
    onLetRhagaeaRetain: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = BurnishedGold)
                Text("Imperial Crown of the South")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "By holy matrimony at the Church, $heroName has wed Empress Rhagaea, widow of Emperor Arenicos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaleGold
                )
                Text(
                    "Will you ascend as Emperor & Ruler of the Southern Empire, or rule by her side and let Empress Rhagaea retain the Imperial Scepter?",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { SoundManager.playVictoryFanfare(); onAssumeLeadership() },
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("rhagaea_assume_leadership_button")
            ) { Text("Assume Imperial Leadership", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { SoundManager.playUiClick(); onLetRhagaeaRetain() },
                border = BorderStroke(1.dp, RoyalBlue),
                modifier = Modifier.testTag("rhagaea_retain_button")
            ) { Text("Let Rhagaea Retain Crown", color = FrostCyan) }
        }
    )
}
