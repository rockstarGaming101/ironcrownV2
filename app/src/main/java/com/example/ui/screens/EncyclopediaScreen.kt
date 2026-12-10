package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.SoundManager
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.engine.EconomyEngine
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

private enum class WikiTab(val label: String) {
    NOBLES("Nobles"),
    CLANS("Clans"),
    KINGDOMS("Kingdoms"),
    SETTLEMENTS("Fiefs & Economy")
}

private enum class NobleFilterStatus(val label: String) {
    ALL("All"),
    ALIVE("Alive"),
    UNWED("Unwed"),
    WIDOWED("Widowed"),
    DECEASED("Deceased")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncyclopediaScreen(
    campaign: CampaignState,
    onBack: () -> Unit,
    onLocateOnMap: (Float, Float) -> Unit,
    onTalkToNoble: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(WikiTab.NOBLES) }
    var searchQuery by remember { mutableStateOf("") }
    var factionFilter by remember { mutableStateOf("ALL") }
    var nobleStatusFilter by remember { mutableStateOf(NobleFilterStatus.ALL) }

    val settlementById = remember(campaign.settlements) {
        campaign.settlements.associateBy { it.id }
    }
    val partyById = remember(campaign.worldParties) {
        campaign.worldParties.associateBy { it.id }
    }
    val factionById = remember(campaign.factions) {
        campaign.factions.associateBy { it.id }
    }
    val nobleById = remember(campaign.nobles) {
        campaign.nobles.associateBy { it.id }
    }

    Scaffold(
        containerColor = ObsidianNight,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                TopAppBar(
                    title = {
                        Column {
                            Text("Calradia Encyclopedia", color = PaleGold)
                            Text(
                                "Lore, Lineages, Clans & Realm Intelligence • Year ${campaign.currentYear}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                SoundManager.playUiClick()
                                onBack()
                            },
                            modifier = Modifier.testTag("encyclopedia_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Map", tint = PaleGold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = ForgedIron)
                )

                PrimaryTabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    containerColor = ForgedIron,
                    contentColor = BurnishedGold
                ) {
                    WikiTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = {
                                SoundManager.playTabSwitch()
                                selectedTab = tab
                            },
                            text = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.testTag("wiki_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Calradian Warchiefs, clans, kingdoms or towns...", color = AshGrey) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = BurnishedGold) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = AgedScroll)
                        }
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BurnishedGold,
                    unfocusedBorderColor = IronBorder,
                    focusedTextColor = WarmParchment,
                    unfocusedTextColor = WarmParchment,
                    focusedContainerColor = SmokedBronze,
                    unfocusedContainerColor = SmokedBronze
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("wiki_search_field")
            )

            when (selectedTab) {
                WikiTab.NOBLES -> {
                    val q = searchQuery.trim().lowercase()
                    val filteredNobles = remember(campaign.nobles, q, factionFilter, nobleStatusFilter) {
                        campaign.nobles.filter { n ->
                            val matchesQ = q.isBlank() ||
                                n.name.lowercase().contains(q) ||
                                n.clanName.lowercase().contains(q) ||
                                (factionById[n.factionId]?.name?.lowercase()?.contains(q) == true)
                            val matchesFac = factionFilter == "ALL" || n.factionId == factionFilter
                            val matchesStatus = when (nobleStatusFilter) {
                                NobleFilterStatus.ALL -> true
                                NobleFilterStatus.ALIVE -> n.alive
                                NobleFilterStatus.UNWED -> n.alive && (n.isEligibleForMarriage || n.isWidowed || n.id == "nob_fac_empire_ruler") && n.spouseNobleId == null
                                NobleFilterStatus.WIDOWED -> n.alive && n.isWidowed && n.spouseNobleId == null
                                NobleFilterStatus.DECEASED -> !n.alive
                            }
                            matchesQ && matchesFac && matchesStatus
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item {
                                        FilterChip(
                                            selected = factionFilter == "ALL",
                                            onClick = { SoundManager.playUiClick(); factionFilter = "ALL" },
                                            label = { Text("All Kingdoms") }
                                        )
                                    }
                                    items(campaign.factions, key = { it.id }) { fac ->
                                        FilterChip(
                                            selected = factionFilter == fac.id,
                                            onClick = { SoundManager.playUiClick(); factionFilter = fac.id },
                                            label = { Text(fac.name.split(" ").first()) }
                                        )
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(NobleFilterStatus.entries) { st ->
                                        FilterChip(
                                            selected = nobleStatusFilter == st,
                                            onClick = { SoundManager.playUiClick(); nobleStatusFilter = st },
                                            label = { Text(st.label) }
                                        )
                                    }
                                }
                            }
                        }

                        items(filteredNobles, key = { it.id }) { noble ->
                            val fac = factionById[noble.factionId]
                            val parent = noble.parentNobleId?.let { nobleById[it] }
                            val spouseLabel = when (noble.spouseNobleId) {
                                "PLAYER_HERO" -> campaign.hero.name
                                null -> null
                                else -> nobleById[noble.spouseNobleId]?.name
                            }
                            val party = noble.partyId?.let { partyById[it] }
                            val liveSettlement = noble.currentLocationId?.let { settlementById[it] }
                            val home = settlementById[noble.homeSettlementId]

                            val (whereaboutsText, coords) = when {
                                !noble.alive -> "Laid to rest in ${home?.name ?: "Calradia"}" to (home?.let { it.x to it.y })
                                party != null && party.defeatedUntilDay <= campaign.day ->
                                    "Commanding field party (${party.totalHealthy} men) across Calradia" to (party.x to party.y)
                                liveSettlement != null ->
                                    "Last seen at ${liveSettlement.name}" to (liveSettlement.x to liveSettlement.y)
                                home != null ->
                                    "Holding court at ${home.name}" to (home.x to home.y)
                                else -> "Wandering Calradia" to null
                            }

                            WarPanelCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = if (!noble.alive) AshGrey else if (noble.isRuler) BurnishedGold else IronBorder
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = noblePortraitRes(noble)),
                                            contentDescription = noble.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.5.dp, if (noble.alive) BurnishedGold else AshGrey, RoundedCornerShape(10.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${noble.title} ${noble.name}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (noble.alive) PaleGold else AshGrey
                                            )
                                            Text(
                                                "${noble.clanName} • ${fac?.name ?: "Independent"} • Age ${noble.age}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AgedScroll
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (fac != null) {
                                                    Image(
                                                        painter = painterResource(id = factionCrestRes(fac)),
                                                        contentDescription = fac.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(18.dp)
                                                            .clip(CircleShape)
                                                    )
                                                }
                                                val statusTag = when {
                                                    !noble.alive -> "DECEASED"
                                                    noble.isRuler -> "MONARCH"
                                                    noble.isWidowed && noble.spouseNobleId == null -> "WIDOWED"
                                                    noble.spouseNobleId != null -> "MARRIED"
                                                    noble.isEligibleForMarriage -> "UNWED"
                                                    else -> "NOBLE"
                                                }
                                                Text(
                                                    "$statusTag • Favor ${noble.favorWithPlayer} • Loyalty ${noble.loyaltyToRuler}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        !noble.alive -> CrimsonBanner
                                                        noble.isWidowed -> FrostCyan
                                                        noble.favorWithPlayer >= 15 -> ForestEmerald
                                                        else -> BurnishedGold
                                                    }
                                                )
                                            }
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                                            if (coords != null) {
                                                OutlinedButton(
                                                    onClick = {
                                                        SoundManager.playUiClick()
                                                        onLocateOnMap(coords.first, coords.second)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("locate_noble_${noble.id}")
                                                ) {
                                                    Icon(Icons.Default.MyLocation, contentDescription = "Locate", tint = BurnishedGold, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Track", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                                }
                                            }
                                            if (noble.alive) {
                                                Button(
                                                    onClick = {
                                                        SoundManager.playUiClick()
                                                        onTalkToNoble(noble.id)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                                                    modifier = Modifier.testTag("wiki_talk_noble_${noble.id}")
                                                ) {
                                                    Text("Speak", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        "Whereabouts: $whereaboutsText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FrostCyan
                                    )

                                    val kinParts = buildList {
                                        if (parent != null) add("Kin: ${parent.title} ${parent.name}")
                                        if (spouseLabel != null) add("Spouse: $spouseLabel")
                                        if (noble.deceasedSpouseName != null) add("Widowed of ${noble.deceasedSpouseName}")
                                    }
                                    if (kinParts.isNotEmpty()) {
                                        Text(kinParts.joinToString("  •  "), style = MaterialTheme.typography.labelSmall, color = WarmParchment)
                                    }
                                }
                            }
                        }
                    }
                }

                WikiTab.CLANS -> {
                    val q = searchQuery.trim().lowercase()
                    val clanGroups = remember(campaign.nobles, campaign.clan, q) {
                        campaign.nobles
                            .groupBy { it.clanName }
                            .entries
                            .map { (clanName, members) ->
                                val fac = factionById[members.first().factionId]
                                Triple(clanName, fac, members)
                            }
                            .filter { (clanName, fac, _) ->
                                q.isBlank() || clanName.lowercase().contains(q) || (fac?.name?.lowercase()?.contains(q) == true)
                            }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Player Clan Card
                        item {
                            val myFac = campaign.clan.allegianceFactionId?.let { factionById[it] }
                            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Image(
                                        painter = painterResource(
                                            id = if (campaign.clan.allegianceType == AllegianceType.RULER) R.drawable.spr_clan_royal
                                            else R.drawable.spr_clan_warband
                                        ),
                                        contentDescription = campaign.clan.clanName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${campaign.clan.clanName} (Your Clan)", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                        Text(
                                            "Tier ${campaign.clan.tier} • Renown ${campaign.clan.renown} • Influence ${campaign.clan.influence}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BurnishedGold
                                        )
                                        Text(
                                            "Allegiance: ${myFac?.name ?: campaign.clan.allegianceType.label} • Rank: ${CampaignEngine.fameRankTitle(campaign.hero.fame)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FrostCyan
                                        )
                                        Text(
                                            "Spouse: ${campaign.clan.spouse?.name ?: "None"} • Heirs: ${campaign.clan.children.size} • Commanders: ${campaign.clan.companionIds.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AgedScroll
                                        )
                                    }
                                }
                            }
                        }

                        items(clanGroups, key = { it.first }) { (clanName, fac, members) ->
                            val aliveCount = members.count { it.alive }
                            val fiefCount = campaign.settlements.count { s ->
                                s.type != SettlementType.VILLAGE && members.any { m -> m.name == s.ownerName || m.homeSettlementId == s.id }
                            }
                            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Image(
                                        painter = painterResource(
                                            id = if (members.any { it.isRuler }) R.drawable.spr_clan_royal else R.drawable.spr_clan_warband
                                        ),
                                        contentDescription = clanName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, Color(fac?.colorHex ?: 0xFFC29B48L), RoundedCornerShape(10.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(clanName, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                        Text(
                                            "${fac?.name ?: "Calradia"} • $aliveCount/${members.size} Living • Est. Fiefs: $fiefCount",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AgedScroll
                                        )
                                        Text(
                                            "Members: ${members.joinToString(", ") { "${it.name}${if (!it.alive) " (†)" else ""}" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarmParchment
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                WikiTab.KINGDOMS -> {
                    val q = searchQuery.trim().lowercase()
                    val filteredFacs = remember(campaign.factions, q) {
                        campaign.factions.filter {
                            q.isBlank() || it.name.lowercase().contains(q) || it.rulerName.lowercase().contains(q)
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredFacs, key = { it.id }) { fac ->
                            val towns = campaign.settlements.count { it.factionId == fac.id && it.type == SettlementType.TOWN }
                            val castles = campaign.settlements.count { it.factionId == fac.id && it.type == SettlementType.CASTLE }
                            val warNames = campaign.factions.filter { it.id != fac.id && DiplomacyEngine.getStance(campaign, fac.id, it.id) == DiplomaticStance.WAR }.map { it.name }
                            val allyNames = campaign.factions.filter { it.id != fac.id && DiplomacyEngine.getStance(campaign, fac.id, it.id) == DiplomaticStance.ALLIANCE }.map { it.name }
                            val rel = campaign.clan.relationWithFactions[fac.id] ?: 0

                            WarPanelCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = Color(fac.colorHex).copy(alpha = 0.85f)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Image(
                                            painter = painterResource(id = factionCrestRes(fac)),
                                            contentDescription = fac.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.5.dp, Color(fac.colorHex), RoundedCornerShape(10.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(fac.name, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                            Text(
                                                "Sovereign: ${fac.rulerName} • Culture: ${fac.culture.displayName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AgedScroll
                                            )
                                            Text(
                                                "Towns: $towns • Castles: $castles • Noble Clans: ${fac.nobleClansCount} • Treasury: ${fac.treasury}g",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BurnishedGold
                                            )
                                        }
                                        HeraldicBannerIcon(sigil = fac.sigil, bannerColorHex = fac.colorHex, size = 30.dp)
                                    }

                                    Text(
                                        "Your Relation: ${if (rel >= 0) "+$rel" else "$rel"}  •  War Exhaustion: ${fac.warExhaustion}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rel >= 10) ForestEmerald else if (rel <= -20) CrimsonBanner else WarmParchment
                                    )
                                    if (warNames.isNotEmpty()) {
                                        Text("At War With: ${warNames.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = CrimsonBanner)
                                    }
                                    if (allyNames.isNotEmpty()) {
                                        Text("Allied With: ${allyNames.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                    }
                                    if (fac.activePolicies.isNotEmpty()) {
                                        Text("Policies: ${fac.activePolicies.joinToString(", ") { it.title }}", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                    }
                                }
                            }
                        }
                    }
                }

                WikiTab.SETTLEMENTS -> {
                    val q = searchQuery.trim().lowercase()
                    val filteredSettlements = remember(campaign.settlements, q) {
                        campaign.settlements.filter {
                            q.isBlank() || it.name.lowercase().contains(q) || it.primaryGoodId.displayName.lowercase().contains(q)
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredSettlements, key = { it.id }) { s ->
                            val fac = factionById[s.factionId]
                            val tradeTip = remember(s.id, campaign.day) {
                                EconomyEngine.tradeHintForSettlement(campaign, s)
                            }
                            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        val iconRes = when (s.type) {
                                            SettlementType.TOWN -> R.drawable.spr_town_citadel
                                            SettlementType.CASTLE -> R.drawable.spr_castle_keep
                                            SettlementType.VILLAGE -> R.drawable.spr_village_cluster
                                        }
                                        Image(
                                            painter = painterResource(id = iconRes),
                                            contentDescription = s.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .border(1.dp, Color(fac?.colorHex ?: 0xFFC29B48L), RoundedCornerShape(8.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${s.name} (${s.type.name})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                            Text(
                                                "${fac?.name ?: "Independent"} • Warchief: ${s.ownerName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AgedScroll
                                            )
                                            Text(
                                                "Prosperity ${s.prosperity} • Primary Good: ${s.primaryGoodId.displayName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BurnishedGold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                SoundManager.playUiClick()
                                                onLocateOnMap(s.x, s.y)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("locate_settlement_${s.id}")
                                        ) {
                                            Icon(Icons.Default.MyLocation, contentDescription = "Locate", tint = BurnishedGold, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Locate", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                        }
                                    }
                                    if (s.lastSupplyNote.isNotBlank()) {
                                        Text(s.lastSupplyNote, style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                    }
                                    if (tradeTip.isNotBlank()) {
                                        Text(tradeTip, style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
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
