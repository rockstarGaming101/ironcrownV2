package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.model.*
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import kotlin.math.roundToInt

fun LazyListScope.capturedLordsSection(
    campaign: CampaignState,
    onRansomLord: (String) -> Unit,
    onReleaseLord: (String) -> Unit,
    onPersuadeLord: (String) -> Unit,
    onRequestExecuteLord: (CapturedLord) -> Unit
) {
    if (campaign.capturedLords.isEmpty()) return

    item {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Gavel, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
            Text(
                "NOBLE CAPTIVES IN CHAINS (${campaign.capturedLords.size})",
                style = MaterialTheme.typography.labelLarge,
                color = BurnishedGold
            )
        }
    }

    items(campaign.capturedLords, key = { it.id }) { lord ->
        val facName = campaign.factions.firstOrNull { it.id == lord.factionId }?.name ?: lord.culture.displayName
        val ransomEst = (lord.ransomValue * (1f + campaign.hero.charisma * 0.05f)).roundToInt()

        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = CrimsonBanner.copy(alpha = 0.85f)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(id = cultureNpcPortraitRes(lord.culture)),
                        contentDescription = lord.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, CrimsonBanner, CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(lord.name, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(
                            "$facName • Lvl ${lord.level} • Captured Day ${lord.capturedDay}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onRansomLord(lord.id) },
                        modifier = Modifier.weight(1f).testTag("ransom_lord_${lord.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("Ransom ${ransomEst}g", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onReleaseLord(lord.id) },
                        modifier = Modifier.weight(1f).testTag("release_lord_${lord.id}"),
                        border = BorderStroke(1.dp, ForestEmerald),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("Release +Fame", style = MaterialTheme.typography.labelSmall, color = ForestEmerald)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onPersuadeLord(lord.id) },
                        enabled = campaign.playerGold >= 1400,
                        modifier = Modifier.weight(1f).testTag("persuade_lord_${lord.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = WarmParchment),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("Recruit (1400g)", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = { onRequestExecuteLord(lord) },
                        modifier = Modifier.weight(1f).testTag("execute_lord_${lord.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("Execute (+Dread)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

fun LazyListScope.npcCommandersSection(
    campaign: CampaignState,
    onAssignCaptain: (String, TroopFormation?) -> Unit,
    onDispatchCommander: (String) -> Unit,
    onRecallCommander: (String) -> Unit,
    onTalkToCompanion: (String) -> Unit = {}
) {
    item {
        Text(
            "NPC COMMANDERS (${campaign.clan.companionIds.size}/${CampaignEngine.maxCompanionLimit(campaign)})",
            style = MaterialTheme.typography.labelLarge,
            color = BurnishedGold
        )
    }

    if (campaign.clan.companionIds.isEmpty()) {
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Visit Town Taverns to hire NPC Commanders, or capture & persuade defeated Warchiefs to serve your banner!",
                    color = AgedScroll
                )
            }
        }
        return
    }

    items(campaign.clan.companionIds, key = { it }) { cid ->
        val cmp = WorldCatalog.findCommander(campaign, cid) ?: return@items
        val dispatchedPartyId = campaign.dispatchedCommanders[cid]
        val fieldParty = dispatchedPartyId?.let { pid -> campaign.worldParties.firstOrNull { it.id == pid } }
        val assignedRole = campaign.commanderRoles[cid]

        WarPanelCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (fieldParty != null) ForestEmerald else if (assignedRole != null) BurnishedGold else IronBorder
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(id = cultureNpcPortraitRes(cmp.culture)),
                        contentDescription = cmp.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.5.dp, BurnishedGold, RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${cmp.name} ${cmp.epithet}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(
                            "${cmp.culture.displayName} • Specialty: ${cmp.specialty.label} • ${cmp.dailyWage}g/d",
                            style = MaterialTheme.typography.labelMedium,
                            color = BurnishedGold
                        )
                        Text(cmp.bio, style = MaterialTheme.typography.bodySmall, color = AgedScroll, maxLines = 2)
                    }
                    OutlinedButton(
                        onClick = { onTalkToCompanion(cid) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("talk_squad_companion_$cid")
                    ) {
                        Text("Speak", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                    }
                }

                if (fieldParty != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = ForestEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                "Patrolling Field (${fieldParty.totalHealthy} Troops)",
                                style = MaterialTheme.typography.labelMedium,
                                color = ForestEmerald
                            )
                        }
                        Button(
                            onClick = { onRecallCommander(cid) },
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("recall_commander_$cid")
                        ) {
                            Text("Recall")
                        }
                    }
                } else {
                    Text(
                        "Assign Formation Captain (+18% Attack & Armor + Banner in 3D Battle):",
                        style = MaterialTheme.typography.labelSmall,
                        color = FrostCyan
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TroopFormation.entries) { form ->
                            val selected = assignedRole == form
                            FilterChip(
                                selected = selected,
                                onClick = { onAssignCaptain(cid, if (selected) null else form) },
                                label = { Text(form.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Button(
                        onClick = { onDispatchCommander(cid) },
                        modifier = Modifier.fillMaxWidth().testTag("dispatch_commander_$cid"),
                        colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment)
                    ) {
                        Text("Dispatch Field Warband (Splits 12 Troops to Hunt Enemies)")
                    }
                }
            }
        }
    }
}

@Composable
fun ExecuteLordConfirmDialog(
    lord: CapturedLord?,
    onConfirmExecute: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (lord == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SmokedBronze,
        title = {
            Text("Execute ${lord.name}?", style = MaterialTheme.typography.headlineSmall, color = CrimsonBanner)
        },
        text = {
            Text(
                "Beheading a captive noble grants +20 Dread and inflicts +20 War Exhaustion & an immediate clan delay on their realm, but lowers your relations (-45 with their kingdom, -10 with others). This cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = WarmParchment
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmExecute(lord.id)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                modifier = Modifier.testTag("confirm_execute_lord_button")
            ) {
                Text("Execute Prisoner")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Spare Life", color = PaleGold)
            }
        }
    )
}
