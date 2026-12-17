package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HowToVote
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
import com.example.engine.BannerlordProgressionEngine
import com.example.model.*
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

fun LazyListScope.clanRolesAndFamilySection(
    campaign: CampaignState,
    onAssignClanRole: (ClanRole, String) -> Unit
) {
    item {
        Text("CLAN ROLES (GAME OFFICERS)", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
    }

    val candidates = buildList {
        add("HERO" to campaign.hero.name)
        campaign.clan.spouse?.let { add("SPOUSE" to "${it.name} (Spouse)") }
        campaign.clan.companionIds.forEach { cid ->
            WorldCatalog.findCommander(campaign, cid)?.let { add(cid to it.name) }
        }
    }

    items(ClanRole.entries, key = { it.name }) { role ->
        val assigned = campaign.clan.clanRoles[role.name] ?: "HERO"
        val rating = BannerlordProgressionEngine.clanRoleBonusRating(campaign, role)
        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${role.label} (${role.skill.title})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                    Text("Rating: $rating", style = MaterialTheme.typography.labelMedium, color = ForestEmerald, fontWeight = FontWeight.Bold)
                }
                Text(role.summary, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(candidates) { (id, label) ->
                        FilterChip(
                            selected = assigned == id,
                            onClick = {
                                SoundManager.playUiClick()
                                onAssignClanRole(role, id)
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }

    item {
        Text("DYNASTY & FAMILY LINEAGE", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
    }

    item {
        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold.copy(alpha = 0.7f)) {
            val sp = campaign.clan.spouse
            if (sp == null) {
                Text(
                    "Unmarried — Visit the Nobles tab to court an eligible Warchief/Lady or win a father's Favor (+15+) to propose marriage!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AgedScroll
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(id = cultureNpcPortraitRes(sp.culture, sp.isFemale, sp.age)),
                        contentDescription = sp.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.5.dp, CrimsonBanner, RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Spouse: ${sp.name} (Age ${sp.age})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text("${sp.culture.displayName} • Vigor ${sp.vigor} • Social ${sp.social}", style = MaterialTheme.typography.bodySmall, color = ForestEmerald)
                        Text("Church Law: 1 Living Spouse Permitted", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                    }
                    Icon(Icons.Default.Favorite, contentDescription = "Married", tint = CrimsonBanner, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.height(8.dp))
                if (campaign.clan.spousePregnant) {
                    val daysLeft = (campaign.clan.pregnancyDueDay - campaign.day).coerceAtLeast(1)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BurnishedGold.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, BurnishedGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Expecting a Child! Birth expected in $daysLeft day(s) (Day ${campaign.clan.pregnancyDueDay}).",
                            style = MaterialTheme.typography.labelMedium,
                            color = PaleGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    val anchorDay = maxOf(campaign.clan.marriageDay, campaign.clan.lastPregnancyRollDay)
                    val daysUntilNext = (7 - (campaign.day - anchorDay)).coerceIn(0, 7)
                    val motherAge = if (campaign.hero.isFemale) campaign.hero.age else sp.age
                    val chance = when {
                        motherAge <= 32 -> 68
                        motherAge <= 40 -> 46
                        motherAge <= 46 -> 22
                        else -> 6
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SmokedBronze,
                        border = BorderStroke(1.dp, IronBorder),
                        modifier = Modifier.fillMaxWidth().testTag("weekly_fertility_status_card")
                    ) {
                        Text(
                            if (campaign.clan.children.size >= 5) {
                                "Noble Household Complete (5/5 heirs)."
                            } else {
                                "Fertility Checked Automatically Every 7 Days • Next Check in ${daysUntilNext}d (${chance}% odds at Age $motherAge)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = FrostCyan,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Children & Heirs (${campaign.clan.children.size})", style = MaterialTheme.typography.labelLarge, color = FrostCyan)
            if (campaign.clan.children.isEmpty()) {
                Text("No children born yet. Years pass every 84 days.", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
            } else {
                campaign.clan.children.forEach { child ->
                    val stageLabel = when {
                        child.age < 3 -> "Infant (0-2)"
                        child.age < 8 -> "Child (3-7)"
                        child.age < 14 -> "Adolescent (8-13)"
                        child.age < 18 -> "Squire/Ward (14-17)"
                        else -> "Adult Heir (18+)"
                    }
                    val traitTxt = if (child.traitTag.isNotBlank()) " • ${child.traitTag}" else ""
                    Text(
                        "• ${child.name} (${child.relation}, Age ${child.age} • $stageLabel$traitTxt) — VIG ${child.vigor}, SOC ${child.social}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmParchment
                    )
                }
            }
            if (campaign.clan.siblings.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Brothers & Sisters (${campaign.clan.siblings.size})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                campaign.clan.siblings.forEach { sib ->
                    Text(
                        "• ${sib.name} (${sib.relation}, Age ${sib.age} • ${sib.traitTag}) — VIG ${sib.vigor}, SOC ${sib.social}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmParchment
                    )
                }
            }
        }
    }
}

@Composable
fun NoblesDirectoryTab(
    campaign: CampaignState,
    onGiftNoble: (String, Int) -> Unit,
    onProposeMarriage: (String) -> Unit,
    onPersuadeDefection: (String) -> Unit,
    onTalkToNoble: (String) -> Unit = {}
) {
    var selectedFactionId by remember { mutableStateOf<String?>("ALL") }
    var onlyMarriageEligible by remember { mutableStateOf(false) }

    val filteredNobles = remember(campaign.nobles, selectedFactionId, onlyMarriageEligible) {
        campaign.nobles.filter { n ->
            n.alive &&
                (selectedFactionId == "ALL" || n.factionId == selectedFactionId) &&
                (!onlyMarriageEligible || (n.age >= 18 && n.spouseNobleId == null))
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Text("NOBLES, COURTS & MARRIAGE ALLIANCES", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                Text(
                    "Nobles travel between field campaigns and Great Halls. Meet them inside a settlement's Great Hall or hail their host on the road to negotiate marriage, quests, or defection (wedded spouses can always speak in Household).",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFactionId == "ALL",
                            onClick = { SoundManager.playUiClick(); selectedFactionId = "ALL" },
                            label = { Text("All Realms") }
                        )
                    }
                    items(campaign.factions) { fac ->
                        FilterChip(
                            selected = selectedFactionId == fac.id,
                            onClick = { SoundManager.playUiClick(); selectedFactionId = fac.id },
                            label = { Text(fac.name.split(" ").first()) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                FilterChip(
                    selected = onlyMarriageEligible,
                    onClick = { SoundManager.playUiClick(); onlyMarriageEligible = !onlyMarriageEligible },
                    label = { Text("Show Marriage Eligible Scions Only") }
                )
            }
        }

        items(filteredNobles, key = { it.id }) { noble ->
            val fac = campaign.factions.firstOrNull { it.id == noble.factionId }
            val parent = noble.parentNobleId?.let { pid -> campaign.nobles.firstOrNull { it.id == pid } }
            val homeName = campaign.settlements.firstOrNull { it.id == noble.homeSettlementId }?.name ?: noble.homeSettlementId
            val currentHallName = noble.currentLocationId?.let { lid -> campaign.settlements.firstOrNull { it.id == lid }?.name }
            val lastSeenName = campaign.settlements.firstOrNull { it.id == (noble.lastSeenSettlementId ?: noble.homeSettlementId) }?.name ?: homeName
            val capturedRecord = campaign.aiHeldPrisoners.firstOrNull { it.prisonerNobleId == noble.id }

            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painter = painterResource(id = noblePortraitRes(noble)),
                            contentDescription = noble.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.5.dp, Color(fac?.colorHex ?: 0xFFC29B48L), RoundedCornerShape(8.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${noble.title} ${noble.name} (${noble.age}y)",
                                style = MaterialTheme.typography.titleMedium,
                                color = PaleGold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (fac != null) {
                                    com.example.ui.components.HeraldicBannerIcon(
                                        sigil = fac.sigil,
                                        bannerColorHex = fac.colorHex,
                                        size = 18.dp
                                    )
                                }
                                Text(
                                    "${noble.clanName} • ${noble.personality.label} • Home: $homeName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgedScroll
                                )
                            }
                        }
                        if (noble.spouseNobleId == "PLAYER_HERO") {
                            Badge(containerColor = ForestEmerald) {
                                Text("YOUR SPOUSE", color = WarmParchment, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        } else if (noble.isRuler) {
                            Badge(containerColor = BurnishedGold) {
                                Text("RULER", color = ObsidianNight, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        } else if (noble.spouseNobleId != null) {
                            Badge(containerColor = IronBorder) {
                                Text("MARRIED", color = AgedScroll, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        } else if (noble.isWidowed) {
                            Badge(containerColor = RoyalBlue) {
                                Text("WIDOWED", color = WarmParchment, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        } else if (noble.age >= 18) {
                            Badge(containerColor = CrimsonBanner) {
                                Text("UNWED", color = WarmParchment, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }

                    if (parent != null) {
                        Text(
                            "Kin / Guardian: ${parent.title} ${parent.name} (Guardian Favor: ${parent.favorWithPlayer})",
                            style = MaterialTheme.typography.labelSmall,
                            color = FrostCyan
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Favor: ${noble.favorWithPlayer}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (noble.favorWithPlayer >= 15) ForestEmerald else BurnishedGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Loyalty to Liege: ${noble.loyaltyToRuler}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (noble.loyaltyToRuler < 40) AmberTorch else WarmParchment
                        )
                    }

                    val intelText = when {
                        noble.spouseNobleId == "PLAYER_HERO" -> "In Your Household — travels beside your banner."
                        capturedRecord != null -> "Held captive by ${capturedRecord.captorName} since Day ${capturedRecord.capturedDay}."
                        currentHallName != null -> "Resting in Great Hall of $currentHallName (Day ${noble.lastSeenDay}) — visit Keep to parley."
                        else -> "On campaign — last seen near $lastSeenName (Day ${noble.lastSeenDay}). Meet on road or in Great Hall."
                    }
                    Text(intelText, style = MaterialTheme.typography.bodySmall, color = FrostCyan)

                    if (noble.spouseNobleId == "PLAYER_HERO") {
                        Button(
                            onClick = { SoundManager.playUiClick(); onTalkToNoble(noble.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                            modifier = Modifier.testTag("talk_noble_${noble.id}")
                        ) {
                            Text("Speak With Spouse", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RoyalElectionDialog(
    election: RoyalElectionState,
    playerInfluence: Int,
    onCastVote: (candidateId: String, influenceSpent: Int) -> Unit
) {
    var selectedCandidateId by remember(election.factionId) {
        mutableStateOf(election.candidates.firstOrNull { it.isPlayer }?.candidateId ?: election.candidates.first().candidateId)
    }
    var influenceToSpend by remember { mutableIntStateOf(30) }

    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.HowToVote, contentDescription = null, tint = BurnishedGold)
                Text("Royal Succession: ${election.factionName}")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${election.deceasedRulerName} can no longer hold the throne! The Council of Warchiefs convenes to elect the next Sovereign. Spend Influence to swing noble votes!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AgedScroll
                )
                election.candidates.forEach { cand ->
                    val active = cand.candidateId == selectedCandidateId
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) WornLeather else SmokedBronze,
                        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) BurnishedGold else IronBorder),
                        onClick = { SoundManager.playUiClick(); selectedCandidateId = cand.candidateId },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(if (cand.isPlayer) "${cand.name} (YOU)" else cand.name, style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                Text(cand.clanName, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            }
                            Text("${cand.baseSupportVotes} Base Votes", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                        }
                    }
                }
                Text("Influence Campaigning: $influenceToSpend / $playerInfluence available", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 30, 60, 90).forEach { amt ->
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
                    SoundManager.playWarHorn()
                    onCastVote(selectedCandidateId, influenceToSpend.coerceAtMost(playerInfluence))
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("cast_royal_vote_button")
            ) {
                Text("Cast Royal Vote")
            }
        }
    )
}

@Composable
fun HeirSuccessionDialog(
    campaign: CampaignState,
    onContinueAsHeir: (String?) -> Unit
) {
    val heirs = buildList {
        addAll(campaign.clan.children)
        campaign.clan.spouse?.let { add(it) }
    }
    var selectedHeirId by remember(campaign.hero.name) { mutableStateOf(heirs.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = CrimsonBanner,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Gavel, contentDescription = null, tint = CrimsonBanner)
                Text("${campaign.hero.name} Has Fallen")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    campaign.hero.deathReason ?: "Your warlord's chronicle has come to an end.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaleGold
                )
                Text("Choose an Heir to inherit ${campaign.clan.clanName} and continue your dynasty:", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                if (heirs.isEmpty()) {
                    Text("Your cousin Alden II will step forward to preserve the clan's banner.", style = MaterialTheme.typography.bodySmall, color = BurnishedGold)
                } else {
                    heirs.forEach { heir ->
                        val active = heir.id == selectedHeirId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) WornLeather else SmokedBronze,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) BurnishedGold else IronBorder),
                            onClick = { SoundManager.playUiClick(); selectedHeirId = heir.id },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("${heir.name} (${heir.relation}, Age ${heir.age.coerceAtLeast(18)})", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                Text("VIG ${heir.vigor} • SOC ${heir.social} • ${heir.culture.displayName}", style = MaterialTheme.typography.bodySmall, color = FrostCyan)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    SoundManager.playWarHorn()
                    onContinueAsHeir(selectedHeirId)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("continue_as_heir_button")
            ) {
                Text("Inherit & Continue Campaign")
            }
        }
    )
}
