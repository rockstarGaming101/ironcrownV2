package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.model.CampaignState
import com.example.model.TournamentSession
import com.example.ui.components.ResourcePill
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

@Composable
fun TournamentScreen(
    campaign: CampaignState,
    session: TournamentSession,
    onSetBet: (Int) -> Unit,
    onFightRound: () -> Unit,
    onExitTournament: () -> Unit
) {
    BackHandler(onBack = onExitTournament)

    val prizeItem = WorldCatalog.equipmentCatalog[session.prizeItemId]

    Scaffold(
        containerColor = ObsidianNight,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgedIron)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onExitTournament, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Leave Arena", tint = WarmParchment)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("${session.townName} Tournament", style = MaterialTheme.typography.headlineMedium, color = PaleGold)
                    Text("3-Round Elimination Bracket", style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                }
                ResourcePill(icon = Icons.Default.MonetizationOn, value = "${campaign.playerGold}", tint = BurnishedGold)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_tournament_arena_1796799555640),
                contentDescription = "${session.townName} Arena",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
            )

            // Bracket Progress
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("R1 Melee", "R2 Semifinal", "Final 1v1").forEachIndexed { idx, label ->
                        val stepRound = idx + 1
                        val active = session.round == stepRound && !session.eliminated && !session.champion
                        val cleared = session.champion || session.round > stepRound
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                cleared -> ForestEmerald.copy(alpha = 0.85f)
                                active -> BurnishedGold
                                else -> ObsidianNight
                            },
                            border = BorderStroke(1.dp, IronBorder)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) ObsidianNight else WarmParchment,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Grand Prize & Fame Standing Banner
            val fameTier = CampaignEngine.fameTierInfo(campaign.hero.fame)
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = "Champion Prize", tint = BurnishedGold, modifier = Modifier.size(34.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Grand Champion Prize", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                        Text(
                            "${prizeItem?.name ?: "Noble Wargear"} + ${session.prizeGold + fameTier.tournamentPurseBonus} Denars + ${session.prizeFame} Fame",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BurnishedGold
                        )
                        Text(
                            "Fame Rank: ${fameTier.rankTitle} (${campaign.hero.fame} Fame • +${fameTier.tournamentPurseBonus}g Purse Bonus)",
                            style = MaterialTheme.typography.labelSmall,
                            color = FrostCyan
                        )
                    }
                }
            }

            if (session.roundSummary != null) {
                WarPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (session.eliminated) CrimsonBanner else ForestEmerald
                ) {
                    Text(
                        text = session.roundSummary,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (session.eliminated) CrimsonBanner else PaleGold
                    )
                }
            }

            when {
                session.champion -> {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                        Text("TOURNAMENT CHAMPION!", style = MaterialTheme.typography.headlineMedium, color = BurnishedGold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "The crowd roars your name across ${session.townName}! You claimed ${prizeItem?.name ?: "your trophy"}, ${session.prizeGold} Denars, and +${session.prizeFame} Fame.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = WarmParchment
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onExitTournament,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
                        ) {
                            Text("Claim Glory & Return", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                session.eliminated -> {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = CrimsonBanner) {
                        Text("ELIMINATED", style = MaterialTheme.typography.headlineMedium, color = CrimsonBanner)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "You fought bravely in the arena sands, though another champion claimed the day. Heal up and enter again anytime.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = WarmParchment
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onExitTournament,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedBronze, contentColor = PaleGold)
                        ) {
                            Text("Return to ${session.townName}")
                        }
                    }
                }
                else -> {
                    // Active Round Setup + Betting
                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text(session.roundTitle, style = MaterialTheme.typography.headlineMedium, color = PaleGold)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = FrostCyan, modifier = Modifier.size(18.dp))
                            Text(
                                "Assigned Loadout: ${session.loadout.label} (${session.loadout.weaponName})",
                                style = MaterialTheme.typography.titleMedium,
                                color = FrostCyan
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Wager on Yourself (Odds: ${session.betOddsMultiplier}x)",
                            style = MaterialTheme.typography.labelLarge,
                            color = BurnishedGold
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 150, 300, 500).forEach { bet ->
                                val selected = session.currentBet == bet
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        SoundManager.playUiClick()
                                        onSetBet(bet)
                                    },
                                    enabled = campaign.playerGold >= bet,
                                    label = { Text(if (bet == 0) "No Bet" else "${bet}g") }
                                )
                            }
                        }
                        if (session.currentBet > 0) {
                            val expectedWin = (session.currentBet * session.betOddsMultiplier).toInt()
                            Text(
                                "Win payout this round: ${expectedWin} Denars",
                                style = MaterialTheme.typography.labelMedium,
                                color = ForestEmerald
                            )
                        }
                    }

                    Button(
                        onClick = onFightRound,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("fight_tournament_round_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("ENTER ARENA (${session.roundTitle})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
