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
import com.example.engine.SovereignPolicyIntent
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
    onAttackParty: (String) -> Unit,
    onProposePeace: (String) -> Unit = {},
    onPersuadeSovereign: (nobleId: String, targetFactionId: String, intent: SovereignPolicyIntent, giftGold: Int) -> Unit = { _, _, _, _ -> }
) {
    val noble = campaign.nobles.firstOrNull { it.id == nobleId } ?: return
    val fac = campaign.factions.firstOrNull { it.id == noble.factionId }
    val parent = noble.parentNobleId?.let { pid -> campaign.nobles.firstOrNull { it.id == pid } }
    val home = campaign.settlements.firstOrNull { it.id == noble.homeSettlementId }
    val party = (partyId ?: noble.partyId)?.let { pid ->
        campaign.worldParties.firstOrNull { it.id == pid && it.defeatedUntilDay <= campaign.day && it.totalHealthy > 0 }
    }
    val capturedRecord = campaign.aiHeldPrisoners.firstOrNull { it.prisonerNobleId == noble.id }
    val rel = campaign.clan.relationWithFactions[noble.factionId] ?: 0
    val myFacId = campaign.clan.allegianceFactionId
    val atWar = myFacId != null && fac != null && DiplomacyEngine.getStance(campaign, myFacId, fac.id) == DiplomaticStance.WAR

    // Post-marriage & kinship recognition
    val isPlayerSpouse = noble.spouseNobleId == "PLAYER_HERO"
    val playerSpouseNoble = campaign.nobles.firstOrNull { it.spouseNobleId == "PLAYER_HERO" }
    val isParentInLaw = playerSpouseNoble != null && playerSpouseNoble.parentNobleId == noble.id
    val isSiblingInLaw = playerSpouseNoble != null && !isPlayerSpouse && (
        (noble.parentNobleId != null && noble.parentNobleId == playerSpouseNoble.parentNobleId) ||
            (playerSpouseNoble.parentNobleId != null && noble.id == playerSpouseNoble.parentNobleId)
        )
    val isChildInLaw = (noble.spouseNobleId?.startsWith("child_") == true) ||
        (noble.spouseDisplayName != null && campaign.clan.children.any { it.name.equals(noble.spouseDisplayName, ignoreCase = true) })

    // Tabs: 0 = Speak & Gift, 1 = Tasks, 2 = Marriage / Family, 3 = Politics
    var activeTab by remember(nobleId) { mutableIntStateOf(0) }

    val initialGreeting = when {
        !noble.alive -> "Here rests the memory of ${noble.title} ${noble.name}. ${noble.deathReason ?: "May their soul rest in the halls of Calradia."}"
        capturedRecord != null -> "\"My chains bite deep under ${capturedRecord.captorName}'s watch. Will no friendly host deliver me?\""
        isPlayerSpouse -> when {
            campaign.clan.spousePregnant -> "\"My beloved ${campaign.hero.name}! Our unborn heir stirs — our house ${campaign.clan.clanName} stands blessed.\""
            campaign.clan.children.isNotEmpty() -> "\"My love, ${campaign.hero.name}! I was just thinking of ${campaign.clan.children.first().name} and our hearth.\""
            else -> "\"My heart lifts to see your banner, ${campaign.hero.name}! Speak freely with your ${if (noble.isFemale) "wife" else "husband"}.\""
        }
        isParentInLaw -> "\"Well met, good-${if (campaign.hero.isFemale) "daughter" else "son"} ${campaign.hero.name}! How fares ${playerSpouseNoble.name} under your banner?\""
        isChildInLaw -> "\"Hail, honored good-parent ${campaign.hero.name}! Both ${noble.clanName} and ${campaign.clan.clanName} stand proud of our union.\""
        isSiblingInLaw -> "\"Greetings, kinsman ${campaign.hero.name}! Our houses are bound in blood and honor.\""
        atWar -> "\"Speak quickly, enemy of ${fac.name}. My steel is bare, though even foes may parley.\""
        noble.favorWithPlayer >= 25 -> "\"Well met, trusted friend ${campaign.hero.name}! Speak openly as kin.\""
        noble.isRuler -> "\"${fac?.name ?: "Our realm"} welcomes wise counsel, ${campaign.hero.name}. What matter brings you before me?\""
        else -> "\"Well met, ${campaign.hero.name}. I ride for ${noble.clanName} out of ${home?.name ?: "Calradia"}. What matter do we discuss?\""
    }
    var npcSpeech by remember(nobleId, noble.spouseNobleId, noble.alive, capturedRecord?.id) {
        mutableStateOf(initialGreeting)
    }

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
                    val relBadge = when {
                        !noble.alive -> "DECEASED"
                        isPlayerSpouse -> if (noble.isFemale) "YOUR WIFE" else "YOUR HUSBAND"
                        isParentInLaw -> "PARENT-IN-LAW"
                        isChildInLaw -> "CHILD-IN-LAW"
                        isSiblingInLaw -> "KIN BY MARRIAGE"
                        capturedRecord != null -> "CAPTIVE"
                        atWar -> "AT WAR"
                        noble.isRuler -> "SOVEREIGN"
                        else -> "WARCHIEF"
                    }
                    Text(
                        "$relBadge • Favor: ${noble.favorWithPlayer} • Loyalty: ${noble.loyaltyToRuler}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            !noble.alive || atWar -> CrimsonBanner
                            isPlayerSpouse || isParentInLaw || isChildInLaw -> ForestEmerald
                            else -> BurnishedGold
                        }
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
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.dp, if (isPlayerSpouse) CrimsonBanner else IronBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        npcSpeech,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchment,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                // Conversation Topics Selector
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val topics = listOf(
                        0 to "Speak & Gift",
                        1 to "Tasks",
                        2 to if (isPlayerSpouse) "Hearth & Kin" else "Marriage",
                        3 to "Politics"
                    )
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
                            "Home Fief: ${home?.name ?: "Calradia"} • Temperament: ${noble.personality.label} • Faction Rel: ${if (rel >= 0) "+$rel" else "$rel"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostCyan
                        )
                        Text(
                            noble.personality.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = AgedScroll
                        )
                        val spLabel = when {
                            isPlayerSpouse -> "${campaign.hero.name} (You)"
                            noble.spouseNobleId != null -> campaign.nobles.firstOrNull { it.id == noble.spouseNobleId }?.name ?: noble.spouseDisplayName ?: "Noble Spouse"
                            noble.spouseDisplayName != null -> noble.spouseDisplayName
                            else -> null
                        }
                        if (spLabel != null) {
                            Text("Spouse: $spLabel", style = MaterialTheme.typography.labelMedium, color = ForestEmerald)
                        } else if (noble.deceasedSpouseName != null) {
                            Text("Widowed of ${noble.deceasedSpouseName}", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                        }

                        if (noble.alive) {
                            Text("Speak With ${noble.title} ${noble.name}:", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    val kinStr = parent?.let { " Born of ${it.title} ${it.name}'s bloodline." } ?: ""
                                    val story = noble.personalStory.ifBlank {
                                        "I hail from ${noble.clanName} of ${home?.name ?: "Calradia"}."
                                    }
                                    val ambition = noble.ambitionNote.ifBlank { "My banner endures through war and winter alike." }
                                    npcSpeech = "\"$story$kinStr $ambition\""
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_ask_personal_info")
                            ) {
                                Text("Tell me your personal story and ambitions.", color = PaleGold, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    npcSpeech = LegacyAndPoliticsEngine.generateNobleOpinionOfPlayer(campaign, noble)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_ask_opinion_player")
                            ) {
                                Text("What do you make of me and my banner?", color = ForestEmerald, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    npcSpeech = LegacyAndPoliticsEngine.generateNobleOpinionOfLiege(campaign, noble)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_ask_opinion_liege")
                            ) {
                                Text("What is your view of ${fac?.rulerName ?: "your liege"} and this war?", color = AmberTorch, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    val wars = fac?.warsWith?.mapNotNull { wid -> campaign.factions.firstOrNull { it.id == wid }?.name } ?: emptyList()
                                    npcSpeech = if (wars.isEmpty()) {
                                        "\"${fac?.name ?: "Our realm"} keeps an uneasy peace for now, though war exhaustion sits at ${fac?.warExhaustion ?: 0}%. Keep your warband ready.\""
                                    } else {
                                        "\"Our banners clash against ${wars.joinToString(", ")}! War exhaustion stands at ${fac?.warExhaustion ?: 0}% — every victory tips the realm.\""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_ask_realm_news")
                            ) {
                                Text("What news of the realm & current wars?", color = FrostCyan, style = MaterialTheme.typography.labelSmall)
                            }
                            if (!campaign.story.dragonBannerAssembled) {
                                OutlinedButton(
                                    onClick = {
                                        SoundManager.playUiClick()
                                        npcSpeech = "\"You seek Emperor Neretzes' Dragon Banner? Seek elders in the major Towns of Vlandir, Battanir, Styrgja, and Empire — each remembers a fragment of Pendraic.\""
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("npc_ask_dragon_banner")
                                ) {
                                    Text("What do you know of the Battle of Pendraic?", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (isPlayerSpouse) {
                                OutlinedButton(
                                    onClick = {
                                        SoundManager.playUiClick()
                                        npcSpeech = if (campaign.clan.spousePregnant) {
                                            "\"Only ${(campaign.clan.pregnancyDueDay - campaign.day).coerceAtLeast(1)} day(s) remain until our child is born, my love. Visit our Hearth tab anytime.\""
                                        } else {
                                            "\"My sword and my heart belong to House ${campaign.clan.clanName}, ${campaign.hero.name}. Let us grow our dynasty together!\""
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("npc_spouse_banter")
                                ) {
                                    Text("Speak warmly of our marriage & family", color = ForestEmerald, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        Text("Bestow Denars to earn Favor (+Favor helps Politics & Marriage):", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(250, 500, 1000).forEach { amt ->
                                OutlinedButton(
                                    onClick = {
                                        SoundManager.playCoins()
                                        onGiftNoble(noble.id, amt)
                                        npcSpeech = "\"A generous purse of ${amt} Denars, ${campaign.hero.name}! House ${noble.clanName} remembers your friendship.\""
                                    },
                                    enabled = campaign.playerGold >= amt && noble.alive,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f).testTag("npc_gift_${amt}_button")
                                ) {
                                    Text("${amt}g", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                }
                            }
                        }
                        if (party != null && !isPlayerSpouse) {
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
                                    onClick = {
                                        SoundManager.playCoins()
                                        onClaimQuest(existing.id)
                                        npcSpeech = "\"Splendid deed! Take your gold and my clan's gratitude.\""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Claim Reward (+14 Favor, +${existing.rewardGold}g)") }
                            }
                        } else if (!noble.alive) {
                            Text("This warchief has passed from the realm.", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        } else {
                            Text("Ask ${noble.title} ${noble.name} if they have any task for your warband:", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            Button(
                                onClick = {
                                    SoundManager.playOrderDrum()
                                    onAcceptQuestForNoble(noble.id, QuestType.AID_IN_WAR)
                                    npcSpeech = "\"Strike our enemies on the open field and prove your banner's worth!\""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_war_button")
                            ) { Text("Aid in War (Defeat 2 Foes • +1250g & +14 Favor)") }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playOrderDrum()
                                    onAcceptQuestForNoble(noble.id, QuestType.DELIVER_GRAIN)
                                    npcSpeech = "\"Our granaries run thin. Deliver 8 Grain to ${home?.name ?: "my fief"} market!\""
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_grain_button")
                            ) { Text("Deliver Grain Levy (8 Grain • +580g & +14 Favor)", color = BurnishedGold) }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playOrderDrum()
                                    onAcceptQuestForNoble(noble.id, QuestType.HUNT_BANDITS)
                                    npcSpeech = "\"Bandits prey on our villagers. Clear 2 outlaw bands and return to me.\""
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_bandit_button")
                            ) { Text("Clear Roads of Raiders (+720g & +14 Favor)", color = PaleGold) }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playOrderDrum()
                                    onAcceptQuestForNoble(noble.id, QuestType.RESCUE_CAPTIVE)
                                    npcSpeech = "\"Brigands snatched one of my kin! Hunt them down before they cross the border.\""
                                },
                                modifier = Modifier.fillMaxWidth().testTag("npc_quest_rescue_button")
                            ) { Text("Rescue Kidnapped Kin (+980g & +14 Favor)", color = FrostCyan) }
                        }
                    }

                    2 -> {
                        if (isPlayerSpouse) {
                            // Post-marriage Spouse Recognition & Intimate Time panel
                            Text(
                                "Wedded to ${noble.title} ${noble.name} — House ${campaign.clan.clanName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = PaleGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Spouse Affection / Favor: ${noble.favorWithPlayer} • Children & Heirs: ${campaign.clan.children.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestEmerald
                            )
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
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                val anchorDay = maxOf(campaign.clan.marriageDay, campaign.clan.lastPregnancyRollDay)
                                val daysUntilNext = (7 - (campaign.day - anchorDay)).coerceIn(0, 7)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SmokedBronze,
                                    border = BorderStroke(1.dp, IronBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (campaign.clan.children.size >= 5) {
                                            "Noble Household Complete (5/5 heirs)."
                                        } else {
                                            "Household fertility is checked automatically every 7 days (next check in ${daysUntilNext}d)."
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FrostCyan,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            if (campaign.clan.children.isNotEmpty()) {
                                campaign.clan.children.forEach { child ->
                                    Text(
                                        "• ${child.name} (${child.relation}, ${child.age}y) — VIG ${child.vigor}, SOC ${child.social}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarmParchment
                                    )
                                }
                            }
                        } else {
                            val guardianWards = remember(campaign.nobles, noble.id) {
                                LegacyAndPoliticsEngine.eligibleWardsForGuardian(campaign, noble.id)
                            }
                            val targetCandidates = remember(noble, guardianWards) {
                                buildList {
                                    if (noble.alive && noble.spouseNobleId == null && noble.age >= 18) {
                                        add(noble)
                                    }
                                    guardianWards.forEach { ward ->
                                        if (none { it.id == ward.id }) add(ward)
                                    }
                                }
                            }
                            var selectedTargetId by remember(nobleId, targetCandidates) {
                                mutableStateOf(targetCandidates.firstOrNull()?.id ?: noble.id)
                            }
                            val proposedTarget = targetCandidates.firstOrNull { it.id == selectedTargetId } ?: noble
                            val targetParent = proposedTarget.parentNobleId?.let { pid ->
                                campaign.nobles.firstOrNull { it.id == pid && it.alive }
                            } ?: parent
                            val subjectsForTarget = remember(campaign.hero, campaign.clan.spouse, adultChildren, proposedTarget.isFemale) {
                                buildList {
                                    if (campaign.clan.spouse == null && campaign.hero.isFemale != proposedTarget.isFemale) {
                                        add("HERO" to "${campaign.hero.name} (Self)")
                                    }
                                    adultChildren
                                        .filter { it.isFemale != proposedTarget.isFemale }
                                        .forEach { child ->
                                            add(child.id to "${child.name} (${child.age}y Heir)")
                                        }
                                }
                            }
                            LaunchedEffect(proposedTarget.id, subjectsForTarget) {
                                if (subjectsForTarget.none { it.first == selectedSubjectId }) {
                                    selectedSubjectId = subjectsForTarget.firstOrNull()?.first ?: "HERO"
                                }
                            }

                            if (targetCandidates.isEmpty()) {
                                Text(
                                    when {
                                        !noble.alive -> "${noble.title} ${noble.name} has passed away."
                                        noble.spouseNobleId != null -> "${noble.title} ${noble.name} is already wed to ${campaign.nobles.firstOrNull { it.id == noble.spouseNobleId }?.name ?: noble.spouseDisplayName ?: "a spouse"}, and has no unmarried adult wards."
                                        else -> "${noble.title} ${noble.name} must be at least 18 years old to wed."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AgedScroll
                                )
                            } else {
                                if (guardianWards.isNotEmpty()) {
                                    Text(
                                        if (proposedTarget.id == noble.id) "Speak of Marriage / Guardian Wards:"
                                        else "Asking Guardian ${noble.name} for Ward's Hand:",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = FrostCyan
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(targetCandidates, key = { it.id }) { cand ->
                                            val label = if (cand.id == noble.id) {
                                                "${cand.name} (Direct)"
                                            } else {
                                                "${cand.name} (${if (cand.isFemale) "Daughter" else "Son"}, ${cand.age}y)"
                                            }
                                            FilterChip(
                                                selected = proposedTarget.id == cand.id,
                                                onClick = { SoundManager.playUiClick(); selectedTargetId = cand.id },
                                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.testTag("marriage_target_${cand.id}")
                                            )
                                        }
                                    }
                                }
                                if (subjectsForTarget.isEmpty()) {
                                    Text(
                                        "Marriage is permitted only between a man and a woman, with 1 living spouse max. No eligible unmarried clan member of opposite sex matches ${proposedTarget.name}.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AgedScroll
                                    )
                                } else {
                                    val readiness = if (selectedSubjectId == "HERO") {
                                        LegacyAndPoliticsEngine.evaluateMarriageReadiness(campaign, proposedTarget, targetParent)
                                    } else {
                                        LegacyAndPoliticsEngine.MarriageReadinessResult(true, "", "")
                                    }
                                    Text("Propose Match For:", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(subjectsForTarget) { (subId, subName) ->
                                            FilterChip(
                                                selected = selectedSubjectId == subId,
                                                onClick = { SoundManager.playUiClick(); selectedSubjectId = subId },
                                                label = { Text(subName, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }

                                    if (!readiness.allowed) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = SmokedBronze,
                                            border = BorderStroke(1.dp, AmberTorch),
                                            modifier = Modifier.fillMaxWidth().testTag("marriage_readiness_gate_card")
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    "Not Yet Worthy of Betrothal",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = AmberTorch,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(readiness.refusalLine, style = MaterialTheme.typography.bodySmall, color = WarmParchment)
                                                Text(readiness.requirementHint, style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                SoundManager.playUiClick()
                                                npcSpeech = readiness.refusalLine
                                            },
                                            modifier = Modifier.fillMaxWidth().testTag("npc_inquire_marriage_button")
                                        ) {
                                            Text("Ask About ${proposedTarget.name}'s Hand", color = BurnishedGold)
                                        }
                                    } else {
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
                                                label = { Text("Wed Into Their Clan", style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (proposedTarget.isRuler) {
                                            Text(
                                                if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) {
                                                    "Note: ${proposedTarget.title} ${proposedTarget.name} will marry off into your clan, vacating their throne and triggering a Royal Succession Election."
                                                } else {
                                                    "Note: Taking a spouse into ${proposedTarget.clanName} lets ${proposedTarget.title} ${proposedTarget.name} keep their crown with no election."
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FrostCyan
                                            )
                                        }

                                        val dowryInt = dowryFloat.roundToInt().coerceIn(1, 20000)
                                        val odds = LegacyAndPoliticsEngine.marriageAcceptanceChance(
                                            state = campaign,
                                            target = proposedTarget,
                                            parent = targetParent,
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
                                                onProposeMarriageTerms(proposedTarget.id, dowryInt, selectedSubjectId, transferMode)
                                            },
                                            enabled = transferMode != MarriageTransferMode.JOIN_PLAYER_CLAN || campaign.playerGold >= dowryInt,
                                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = PaleGold),
                                            modifier = Modifier.fillMaxWidth().testTag("npc_propose_marriage_button")
                                        ) {
                                            Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (proposedTarget.id != noble.id) {
                                                    "Ask ${noble.name} for ${proposedTarget.name} (${dowryInt}g)"
                                                } else {
                                                    "Propose Marriage at the Church (${dowryInt}g)"
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (fac != null && myFacId != fac.id) {
                            if (atWar) {
                                if (campaign.clan.allegianceType == AllegianceType.RULER) {
                                    Button(
                                        onClick = {
                                            SoundManager.playCoins()
                                            onProposePeace(fac.id)
                                            npcSpeech = "\"A Royal Envoy rides for ${fac.name}'s court with our peace terms.\""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                        modifier = Modifier.fillMaxWidth().testTag("npc_parley_peace_button")
                                    ) {
                                        Text("Dispatch Peace Envoy to ${fac.name}", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SmokedBronze,
                                        border = BorderStroke(1.dp, IronBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "Only a Sovereign Ruler may dispatch Peace Envoys. Counsel your own Faction Leader to seek peace with ${fac.name}.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AgedScroll,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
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
                                val defection = remember(campaign, noble.id) {
                                    LegacyAndPoliticsEngine.persuadeDefectionBreakdown(campaign, noble)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SmokedBronze,
                                    border = BorderStroke(1.dp, if (defection.blocker == null) ForestEmerald else IronBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Persuade Fealty to ${campaign.clan.clanName}", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                                            Text("${defection.chancePct}% Odds", style = MaterialTheme.typography.labelLarge, color = ForestEmerald, fontWeight = FontWeight.Bold)
                                        }
                                        defection.reasons.forEach { (label, pts) ->
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("• $label", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                                Text(if (pts >= 0) "+$pts" else "$pts", style = MaterialTheme.typography.labelSmall, color = if (pts >= 0) ForestEmerald else CrimsonBanner)
                                            }
                                        }
                                        if (defection.blocker != null) {
                                            Text(defection.blocker, style = MaterialTheme.typography.labelSmall, color = AmberTorch)
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        SoundManager.playUiClick()
                                        onPersuadeDefection(noble.id)
                                        npcSpeech = "\"You make a compelling case for switching crowns, ${campaign.hero.name}...\""
                                    },
                                    enabled = defection.blocker == null,
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                    modifier = Modifier.fillMaxWidth().testTag("npc_persuade_defection_button")
                                ) {
                                    Text("Persuade ${noble.title} ${noble.name} (${defection.bribeGold}g / ${defection.influenceCost} Inf)")
                                }
                            } else {
                                val vassalRank = CampaignEngine.vassalRankTitle(campaign.clan.vassalMerit)
                                Text(
                                    "Your Current Rank: $vassalRank (${campaign.clan.vassalMerit} Merit)\nLead sieges and field victories for your Liege to earn Fief Awards!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgedScroll
                                )
                            }
                        } else if (fac != null && myFacId == fac.id && noble.isRuler && campaign.clan.allegianceType != AllegianceType.RULER) {
                            val foreignFactions = remember(campaign.factions, myFacId) {
                                campaign.factions.filter { it.id != myFacId }
                            }
                            var selectedIntent by remember(noble.id) { mutableStateOf(SovereignPolicyIntent.URGE_PEACE) }
                            var selectedTargetId by remember(noble.id, foreignFactions) {
                                mutableStateOf(foreignFactions.firstOrNull()?.id ?: "")
                            }
                            var giftGold by remember(noble.id) { mutableIntStateOf(0) }

                            val persuasionReport = remember(campaign, noble.id, selectedTargetId, selectedIntent, giftGold) {
                                DiplomacyEngine.evaluateSovereignPersuasion(
                                    state = campaign,
                                    sovereignNoble = noble,
                                    targetFactionId = selectedTargetId,
                                    intent = selectedIntent,
                                    giftGold = giftGold
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SmokedBronze,
                                border = BorderStroke(1.dp, BurnishedGold),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "Counsel Sovereign ${noble.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = BurnishedGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "As a sworn ${campaign.clan.allegianceType.label}, you cannot dispatch royal envoys alone—persuade your Liege through favor, kinship, merit, treasury gifts, and realm strength.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AgedScroll
                                    )

                                    Text("Royal Policy Petition:", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(SovereignPolicyIntent.entries.toList()) { intentOpt ->
                                            FilterChip(
                                                selected = selectedIntent == intentOpt,
                                                onClick = { SoundManager.playUiClick(); selectedIntent = intentOpt },
                                                label = { Text(intentOpt.label) }
                                            )
                                        }
                                    }

                                    Text("Target Realm:", style = MaterialTheme.typography.labelMedium, color = PaleGold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(foreignFactions, key = { it.id }) { tf ->
                                            val st = DiplomacyEngine.getStance(campaign, fac.id, tf.id)
                                            FilterChip(
                                                selected = selectedTargetId == tf.id,
                                                onClick = { SoundManager.playUiClick(); selectedTargetId = tf.id },
                                                label = { Text("${tf.name} (${st.label})") }
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Crown Gift:", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                        listOf(0, 500).forEach { amt ->
                                            FilterChip(
                                                selected = giftGold == amt,
                                                onClick = { SoundManager.playUiClick(); giftGold = amt },
                                                enabled = amt == 0 || campaign.playerGold >= amt,
                                                label = { Text(if (amt == 0) "No Gift" else "+${amt}g Treasury") }
                                            )
                                        }
                                    }

                                    AcceptanceMeter(
                                        percent = persuasionReport.chancePct,
                                        label = "Sovereign Persuasion Odds"
                                    )

                                    persuasionReport.factors.forEach { (factorLabel, pts) ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("• $factorLabel", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                            Text(
                                                if (pts >= 0) "+$pts" else "$pts",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (pts >= 0) ForestEmerald else CrimsonBanner,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Text(
                                        persuasionReport.summary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (persuasionReport.blocker != null) CrimsonBanner else FrostCyan
                                    )

                                    Button(
                                        onClick = {
                                            SoundManager.playWarHorn()
                                            onPersuadeSovereign(noble.id, selectedTargetId, selectedIntent, giftGold)
                                            npcSpeech = "\"Your counsel on ${selectedIntent.label.lowercase()} is weighed before our bannerlords, ${campaign.hero.name}.\""
                                        },
                                        enabled = persuasionReport.blocker == null && selectedTargetId.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                        modifier = Modifier.fillMaxWidth().testTag("npc_counsel_sovereign_button")
                                    ) {
                                        Text(
                                            "Present Counsel (${persuasionReport.influenceCost} Inf" +
                                                (if (giftGold > 0) " + ${giftGold}g" else "") + ")",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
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
    onAwaitRescue: () -> Unit = {},
    onAttemptEscape: () -> Unit = {},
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
                Text("Prisoner in Chains (${captivity.daysInCaptivity}d)")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Taken captive by ${captivity.captorName} on Day ${captivity.capturedDay}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaleGold
                )
                if (captivity.statusNote.isNotBlank()) {
                    Text(captivity.statusNote, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.dp, if (captivity.rescueBannerActive) BurnishedGold else IronBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "RESCUE BANNER: ${captivity.rescueSourceLabel.orEmpty().ifBlank { "Allied Retainers" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = BurnishedGold,
                            fontWeight = FontWeight.Bold
                        )
                        LinearProgressIndicator(
                            progress = { (captivity.rescueProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = ForestEmerald,
                            trackColor = ObsidianNight
                        )
                        Text(
                            "Rescue Readiness: ${captivity.rescueProgress}% • Escape Attempts: ${captivity.escapeAttempts}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FrostCyan
                        )
                    }
                }
                Button(
                    onClick = { SoundManager.playOrderDrum(); onAwaitRescue() },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                    modifier = Modifier.fillMaxWidth().testTag("await_rescue_button")
                ) {
                    Text("Await Rescue Banner (+2 Days)")
                }
                OutlinedButton(
                    onClick = { SoundManager.playUiClick(); onAttemptEscape() },
                    border = BorderStroke(1.dp, FrostCyan),
                    modifier = Modifier.fillMaxWidth().testTag("attempt_escape_button")
                ) {
                    Text("Attempt Midnight Jailbreak (Roguery Check)", color = FrostCyan)
                }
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
                Text("Endure Until Ransom (+Days)", color = AgedScroll)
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
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    buildString {
                        append("${vote.factionName} has captured ${vote.settlementName}")
                        if (vote.capturedByName.isNotBlank()) append(" (Stormed by ${vote.capturedByName})")
                        append(". ")
                        append(
                            if (vote.canKeepInCrown) {
                                "Grant this fief by merit or retain it in your Crown Demesne:"
                            } else {
                                "Sovereign ${vote.rulerName.ifBlank { "of ${vote.factionName}" }} weighs campaign performance and council votes:"
                            }
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
                vote.candidates.forEach { c ->
                    val active = c.candidateId == selectedCandidateId
                    Surface(
                        onClick = { SoundManager.playUiClick(); selectedCandidateId = c.candidateId },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) WornLeather else SmokedBronze,
                        border = BorderStroke(
                            if (active) 2.dp else 1.dp,
                            when {
                                active -> BurnishedGold
                                c.isCrownKeep -> RoyalBlue
                                else -> IronBorder
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        when {
                                            c.isCrownKeep -> "${c.name} (Crown Demesne)"
                                            c.isPlayer -> "${c.name} (YOU)"
                                            else -> c.name
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (c.isCrownKeep) FrostCyan else PaleGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (c.wasCaptor) {
                                        Surface(shape = RoundedCornerShape(4.dp), color = ForestEmerald.copy(alpha = 0.25f)) {
                                            Text(
                                                "CAPTOR",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ForestEmerald,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "${c.clanName} • Fiefs: ${c.existingFiefCount} • Merit: ${c.meritScore} • Perf: ${c.performanceScore}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AgedScroll
                                )
                                if (c.performanceNote.isNotBlank()) {
                                    Text(c.performanceNote, style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                }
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
fun CompanionConversationDialog(
    campaign: CampaignState,
    companionId: String,
    activeSettlementId: String?,
    onDismiss: () -> Unit,
    onHireCompanion: (settlementId: String, companionId: String) -> Unit
) {
    val comp = com.example.data.WorldCatalog.findCommander(campaign, companionId) ?: return
    val isHired = companionId in campaign.clan.companionIds
    val currentTown = activeSettlementId?.let { sid -> campaign.settlements.firstOrNull { it.id == sid } }
    val inThisTavern = currentTown != null && companionId in currentTown.tavernCompanionIds

    var speech by remember(companionId, isHired) {
        mutableStateOf(
            if (isHired) {
                "\"Commander ${campaign.hero.name}, my steel and counsel stand ready for ${campaign.clan.clanName}.\""
            } else {
                "\"Pull up a stool, traveler. Care to buy a drink and hear why ${comp.name} ${comp.epithet} sits in ${currentTown?.name ?: "this"} tavern?\""
            }
        )
    }

    AlertDialog(
        onDismissRequest = { SoundManager.playUiClick(); onDismiss() },
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(id = cultureNpcPortraitRes(comp.culture)),
                    contentDescription = comp.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("${comp.name} ${comp.epithet}", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                    Text(
                        "${comp.culture.displayName} • ${comp.specialty.label} • ${comp.personalityTag.ifBlank { "Seasoned" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BurnishedGold
                    )
                    Text(
                        if (isHired) "Sworn Companion (${comp.dailyWage}g/day)" else "Tavern Traveler (Fee: ${comp.hireCost}g)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isHired) ForestEmerald else FrostCyan
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.dp, IronBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        speech,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchment,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    "Skills: +${comp.leadershipBonus} Leadership • +${comp.medicineBonus} Medicine • +${comp.tradeBonus} Trade • +${comp.tacticsBonus} Tactics",
                    style = MaterialTheme.typography.labelSmall,
                    color = FrostCyan
                )

                OutlinedButton(
                    onClick = {
                        SoundManager.playUiClick()
                        speech = "\"${comp.personalStory.ifBlank { comp.bio }}\""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("companion_ask_story_$companionId")
                ) {
                    Text("Tell me your story before we ride.", color = PaleGold, style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = {
                        SoundManager.playUiClick()
                        val customOpinion = if (campaign.hero.fame < 50 && !isHired) {
                            "\"You look green out on the roads, friend (${campaign.hero.fame} Fame), yet coin and grit open many doors. ${comp.opinionLine}\""
                        } else {
                            "\"${comp.opinionLine.ifBlank { comp.bio }}\""
                        }
                        speech = customOpinion
                    },
                    modifier = Modifier.fillMaxWidth().testTag("companion_ask_opinion_$companionId")
                ) {
                    Text("What is your view of this war-torn land?", color = FrostCyan, style = MaterialTheme.typography.labelSmall)
                }

                if (!isHired && inThisTavern) {
                    Button(
                        onClick = {
                            onHireCompanion(currentTown.id, comp.id)
                            onDismiss()
                        },
                        enabled = campaign.playerGold >= comp.hireCost &&
                            campaign.clan.companionIds.size < CampaignEngine.maxCompanionLimit(campaign),
                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                        modifier = Modifier.fillMaxWidth().testTag("companion_dialog_hire_$companionId")
                    ) {
                        Text("Take Into Your Company (${comp.hireCost} Denars)", fontWeight = FontWeight.Bold)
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
fun EnvoyResponseDialog(
    offer: EnvoyResponseOffer,
    playerGold: Int,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val isCounter = offer.status == EnvoyOutcomeStatus.COUNTER_OFFER && offer.counterTerms != null
    val isAccepted = offer.status == EnvoyOutcomeStatus.ACCEPTED
    val requiredGold = offer.counterTerms?.offeredGold ?: offer.originalTerms.offeredGold
    val canAfford = !isCounter || playerGold >= requiredGold

    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = when (offer.status) {
                        EnvoyOutcomeStatus.ACCEPTED -> Icons.Default.CheckCircle
                        EnvoyOutcomeStatus.COUNTER_OFFER -> Icons.Default.Handshake
                        EnvoyOutcomeStatus.REJECTED -> Icons.Default.Cancel
                    },
                    contentDescription = offer.status.label,
                    tint = when (offer.status) {
                        EnvoyOutcomeStatus.ACCEPTED -> ForestEmerald
                        EnvoyOutcomeStatus.COUNTER_OFFER -> BurnishedGold
                        EnvoyOutcomeStatus.REJECTED -> CrimsonBanner
                    }
                )
                Text("${offer.purpose.label}: ${offer.status.label}")
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Court of ${offer.targetFactionName} (${offer.targetRulerName})",
                    style = MaterialTheme.typography.titleSmall,
                    color = BurnishedGold,
                    fontWeight = FontWeight.Bold
                )
                AcceptanceMeter(
                    percent = offer.acceptanceChancePct,
                    label = "Court Acceptance Likelihood"
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SmokedBronze,
                    border = BorderStroke(1.dp, IronBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        offer.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchment,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                if (offer.reasons.isNotEmpty()) {
                    offer.reasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                    }
                }
                if (isCounter) {
                    val ct = offer.counterTerms
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WornLeather,
                        border = BorderStroke(1.dp, BurnishedGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Proposed Counter-Terms:", style = MaterialTheme.typography.labelLarge, color = BurnishedGold, fontWeight = FontWeight.Bold)
                            if (ct.offeredGold > 0) {
                                Text("• Pay ${ct.offeredGold} Denars (Have ${playerGold}g)", style = MaterialTheme.typography.bodySmall, color = if (canAfford) PaleGold else CrimsonBanner)
                            }
                            if (ct.offeredGoldPerDay > 0) {
                                Text("• Tribute ${ct.offeredGoldPerDay}g/day", style = MaterialTheme.typography.bodySmall, color = PaleGold)
                            }
                            if (ct.offeredFoodPerDay > 0) {
                                Text("• Supply ${ct.offeredFoodPerDay} food/day", style = MaterialTheme.typography.bodySmall, color = PaleGold)
                            }
                            if (ct.demandedGold > 0) {
                                Text("• Receive ${ct.demandedGold} Denars", style = MaterialTheme.typography.bodySmall, color = ForestEmerald)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isAccepted || isCounter) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
                    onAccept()
                },
                enabled = !isCounter || canAfford,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (offer.status == EnvoyOutcomeStatus.REJECTED) IronBorder else BurnishedGold,
                    contentColor = if (offer.status == EnvoyOutcomeStatus.REJECTED) WarmParchment else ObsidianNight
                ),
                modifier = Modifier.testTag("envoy_response_confirm_button")
            ) {
                Text(
                    when (offer.status) {
                        EnvoyOutcomeStatus.ACCEPTED -> "Seal Accord"
                        EnvoyOutcomeStatus.COUNTER_OFFER -> "Accept Counter-Terms"
                        EnvoyOutcomeStatus.REJECTED -> "Acknowledge"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = if (isCounter) {
            {
                OutlinedButton(
                    onClick = { SoundManager.playUiClick(); onDecline() },
                    border = BorderStroke(1.dp, CrimsonBanner),
                    modifier = Modifier.testTag("envoy_response_decline_button")
                ) {
                    Text("Reject Counter-Terms", color = CrimsonBanner)
                }
            }
        } else null
    )
}

@Composable
fun MarshalElectionDialog(
    election: MarshalElectionState,
    playerInfluence: Int,
    onCastVote: (candidateId: String, influenceSpent: Int) -> Unit
) {
    var selectedCandidateId by remember(election.factionId, election.nextElectionDay) {
        mutableStateOf(
            election.candidates.firstOrNull { it.isPlayer }?.candidateId
                ?: election.candidates.firstOrNull()?.candidateId.orEmpty()
        )
    }
    var influenceToSpend by remember(election.factionId) {
        mutableIntStateOf(20.coerceAtMost(playerInfluence))
    }

    AlertDialog(
        onDismissRequest = {},
        containerColor = ForgedIron,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.MilitaryTech, contentDescription = "Chief of War Election", tint = BurnishedGold)
                Text("Chief of War Election: ${election.factionName}")
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "${election.reason}. The Marshal commands allied banners, sets attack/defense objectives, and calls armies to muster for a 2-year term (until Day ${election.nextElectionDay}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
                election.candidates.forEach { c ->
                    val active = c.candidateId == selectedCandidateId
                    Surface(
                        onClick = { SoundManager.playUiClick(); selectedCandidateId = c.candidateId },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) WornLeather else SmokedBronze,
                        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) BurnishedGold else IronBorder),
                        modifier = Modifier.fillMaxWidth().testTag("marshal_candidate_${c.candidateId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (c.isPlayer) "${c.name} (YOU)" else c.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (c.isPlayer) BurnishedGold else PaleGold,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${c.clanName} • Merit: ${c.meritScore} • Ldr ${c.leadership} / Tac ${c.tactics} / Prw ${c.prowess}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AgedScroll
                                )
                                if (c.summary.isNotBlank()) {
                                    Text(c.summary, style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                }
                            }
                            Text("${c.baseSupportVotes} Votes", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                        }
                    }
                }
                Text("Support with Influence ($playerInfluence avail): $influenceToSpend", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 15, 30, 50).forEach { amt ->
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
                enabled = selectedCandidateId.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("confirm_marshal_vote_button")
            ) {
                Text("Cast Marshal Vote", fontWeight = FontWeight.Bold)
            }
        }
    )
}



