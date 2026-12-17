package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SoundManager
import com.example.data.BannerlordRpgCatalog
import com.example.model.CampaignState
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

@Composable
fun StoryAndQuestsDialog(
    campaign: CampaignState,
    onClaimQuest: (String) -> Unit,
    onSkipTutorial: () -> Unit = {},
    onEstablishClan: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val currentChapter = BannerlordRpgCatalog.storyChapters.firstOrNull { it.chapter == campaign.story.chapter }
        ?: BannerlordRpgCatalog.storyChapters.last()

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
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = BurnishedGold)
                Text("Chronicle & Quests", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                        Text(
                            "Chapter ${campaign.story.chapter} / ${BannerlordRpgCatalog.storyChapters.size}: ${currentChapter.title}",
                            style = MaterialTheme.typography.titleMedium,
                            color = PaleGold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(currentChapter.summary, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        Spacer(Modifier.height(6.dp))
                        Text("Objective: ${currentChapter.objectiveHint}", style = MaterialTheme.typography.labelMedium, color = FrostCyan)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (campaign.story.chapter.toFloat() / BannerlordRpgCatalog.storyChapters.size.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = BurnishedGold,
                            trackColor = ObsidianNight
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Kin: ${campaign.story.brotherName} (Brother) • ${campaign.story.sisterName}: ${if (campaign.story.sisterRescued) "Rescued & Safe" else "Held Hostage by Radagos"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (campaign.story.sisterRescued) ForestEmerald else CrimsonBanner,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (campaign.story.dragonBannerAssembled) {
                                "Neretzes' Dragon Banner: ASSEMBLED • Conspiracy Halted: ${campaign.story.conspiracyRaidsDefeated}"
                            } else {
                                "Dragon Banner Fragments: ${campaign.story.cluesGathered} / 3 (Question Town Elders across distinct cultures)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestEmerald
                        )
                        if (!campaign.story.tutorialCompleted) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playUiClick()
                                    onSkipTutorial()
                                },
                                modifier = Modifier.fillMaxWidth().testTag("skip_prologue_tutorial_button")
                            ) {
                                Text("Skip Prologue Tutorial (+150g)", color = BurnishedGold, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (!campaign.clan.clanFounded) {
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    SoundManager.playVictoryFanfare()
                                    onEstablishClan()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                                modifier = Modifier.fillMaxWidth().testTag("establish_clan_button")
                            ) {
                                Text("Establish Clan Banner (Tier 1)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Text("ACTIVE SETTLEMENT & WAR QUESTS (${campaign.activeQuests.size})", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                }

                if (campaign.activeQuests.isEmpty()) {
                    item {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No active contracts. Enter any Town, Castle, or Village Keep to take Bandit, Freight, Kidnapped Kin, or Aid-in-War quests!",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                        }
                    }
                } else {
                    items(campaign.activeQuests, key = { it.id }) { q ->
                        val destName = q.destinationSettlementId?.let { did ->
                            campaign.settlements.firstOrNull { it.id == did }?.name
                        }
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(q.title, style = MaterialTheme.typography.titleSmall, color = PaleGold)
                            Text(q.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            if (destName != null) {
                                Text("Destination: $destName (Completes automatically on arrival)", style = MaterialTheme.typography.labelSmall, color = AmberTorch)
                            }
                            Text(
                                "Progress: ${q.progress}/${q.targetCount}  •  Reward: ${q.rewardGold}g, +${q.rewardRenown} Fame  •  Due Day ${q.expiresDay}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FrostCyan
                            )
                            if (q.progress >= q.targetCount) {
                                Spacer(Modifier.height(6.dp))
                                Button(
                                    onClick = {
                                        SoundManager.playCoins()
                                        onClaimQuest(q.id)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                                    modifier = Modifier.testTag("claim_quest_${q.id}")
                                ) {
                                    Text("Claim Reward")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    SoundManager.playUiClick()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
            ) {
                Text("Close")
            }
        }
    )
}
