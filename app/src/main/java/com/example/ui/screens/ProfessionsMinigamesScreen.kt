package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.audio.SoundManager
import com.example.engine.BannerlordProgressionEngine
import com.example.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun ProfessionWorkDialog(
    profession: ProfessionKind,
    settlementName: String,
    campaign: CampaignState,
    onDismiss: () -> Unit,
    onCompleteWork: (kind: ProfessionKind, goldEarned: Int, skill: BannerSkill, xpAmount: Int) -> Unit,
    onStartCargoHaul: () -> Unit
) {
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
                val icon = when (profession) {
                    ProfessionKind.BARTENDER -> Icons.Default.LocalBar
                    ProfessionKind.VILLAGE_FARMER -> Icons.Default.Spa
                    ProfessionKind.BLACKSMITH -> Icons.Default.Build
                    ProfessionKind.CARGO_HAULER -> Icons.Default.LocalShipping
                }
                Icon(icon, contentDescription = null, tint = BurnishedGold)
                Column {
                    Text(profession.title, style = MaterialTheme.typography.titleLarge)
                    Text(settlementName, style = MaterialTheme.typography.labelMedium, color = AgedScroll)
                }
            }
        },
        text = {
            when (profession) {
                ProfessionKind.BARTENDER -> BartenderMinigameBody(campaign, onCompleteWork)
                ProfessionKind.VILLAGE_FARMER -> VillageFarmerMinigameBody(campaign, onCompleteWork)
                ProfessionKind.BLACKSMITH -> BlacksmithMinigameBody(campaign, onCompleteWork)
                ProfessionKind.CARGO_HAULER -> CargoHaulerBody(settlementName, onStartCargoHaul, onDismiss)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = {
                SoundManager.playUiClick()
                onDismiss()
            }) {
                Text("Leave Guild", color = AgedScroll)
            }
        }
    )
}

@Composable
private fun BartenderMinigameBody(
    campaign: CampaignState,
    onCompleteWork: (ProfessionKind, Int, BannerSkill, Int) -> Unit
) {
    val drinks = listOf("Honeyed Ale", "Spiced Wine", "Oat Lager", "Mead")
    var timeLeft by remember { mutableIntStateOf(16) }
    var servedCount by remember { mutableIntStateOf(0) }
    var earnedTips by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    // 4 tavern tables requesting one of the drinks
    var tableOrders by remember {
        mutableStateOf(List(4) { drinks.random() })
    }
    var selectedDrink by remember { mutableStateOf(drinks.first()) }

    LaunchedEffect(finished) {
        while (!finished && timeLeft > 0) {
            delay(1000L)
            timeLeft--
            if (timeLeft <= 0) {
                finished = true
            }
        }
    }

    val charmBonus = 1f + BannerlordProgressionEngine.skillLevel(campaign.hero, BannerSkill.CHARM) * 0.004f

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Time: ${timeLeft}s", style = MaterialTheme.typography.labelLarge, color = if (timeLeft <= 4) CrimsonBanner else AmberTorch)
            Text("Served: $servedCount  •  Tips: ${earnedTips}g", style = MaterialTheme.typography.labelLarge, color = ForestEmerald)
        }
        Text(
            "Select the requested drink from the tap, then tap the matching patron table!",
            style = MaterialTheme.typography.bodySmall,
            color = AgedScroll
        )

        // Drink Tap Bar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            drinks.forEach { d ->
                val active = selectedDrink == d
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) BurnishedGold else SmokedBronze,
                    border = BorderStroke(1.dp, if (active) PaleGold else IronBorder),
                    onClick = {
                        SoundManager.playUiClick()
                        selectedDrink = d
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = d.split(" ").last(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) ObsidianNight else WarmParchment,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                    )
                }
            }
        }

        // 4 Tavern Tables
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in 0..1) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0..1) {
                        val idx = row * 2 + col
                        val order = tableOrders[idx]
                        val matches = order == selectedDrink
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (matches) WornLeather else SmokedBronze,
                            border = BorderStroke(1.5.dp, if (matches) ForestEmerald else IronBorder),
                            onClick = {
                                if (!finished) {
                                    if (matches) {
                                        SoundManager.playAlePour()
                                        servedCount++
                                        earnedTips += ((24 + Random.nextInt(14)) * charmBonus).roundToInt()
                                        tableOrders = tableOrders.toMutableList().also { it[idx] = drinks.random() }
                                    } else {
                                        SoundManager.playUiClick()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bartender_table_$idx")
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Table ${idx + 1}", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                Text(order, style = MaterialTheme.typography.titleSmall, color = PaleGold, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }

        if (finished || servedCount >= 12) {
            val totalGold = (earnedTips + 45).coerceAtLeast(50)
            val xp = 35 + servedCount * 5
            Button(
                onClick = {
                    SoundManager.playCoins()
                    onCompleteWork(ProfessionKind.BARTENDER, totalGold, BannerSkill.CHARM, xp)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                modifier = Modifier.fillMaxWidth().testTag("collect_profession_pay_button")
            ) {
                Text("Collect Shift Pay (+${totalGold}g, +$xp Charm XP)")
            }
        }
    }
}

private enum class PlotState { GOLDEN_WHEAT, WEED, HARVESTED }

@Composable
private fun VillageFarmerMinigameBody(
    campaign: CampaignState,
    onCompleteWork: (ProfessionKind, Int, BannerSkill, Int) -> Unit
) {
    var timeLeft by remember { mutableIntStateOf(16) }
    var bushels by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    var plots by remember {
        mutableStateOf(
            List(12) {
                if (Random.nextFloat() < 0.72f) PlotState.GOLDEN_WHEAT else PlotState.WEED
            }
        )
    }

    LaunchedEffect(finished) {
        while (!finished && timeLeft > 0) {
            delay(1000L)
            timeLeft--
            // Regrow empty plots periodically
            if (timeLeft > 0 && timeLeft % 3 == 0) {
                plots = plots.map { st ->
                    if (st == PlotState.HARVESTED && Random.nextFloat() < 0.65f) {
                        if (Random.nextFloat() < 0.75f) PlotState.GOLDEN_WHEAT else PlotState.WEED
                    } else st
                }
            }
            if (timeLeft <= 0) finished = true
        }
    }

    val athBonus = 1f + BannerlordProgressionEngine.skillLevel(campaign.hero, BannerSkill.ATHLETICS) * 0.004f

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Sun Left: ${timeLeft}s", style = MaterialTheme.typography.labelLarge, color = if (timeLeft <= 4) CrimsonBanner else AmberTorch)
            Text("Bushels: $bushels", style = MaterialTheme.typography.labelLarge, color = ForestEmerald)
        }
        Text(
            "Tap Ripe Wheat (+1 Bushel) & clear Thistles so fresh grain regrows!",
            style = MaterialTheme.typography.bodySmall,
            color = AgedScroll
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.height(180.dp)
        ) {
            itemsIndexed(plots) { idx, st ->
                val bg = when (st) {
                    PlotState.GOLDEN_WHEAT -> BurnishedGold.copy(alpha = 0.25f)
                    PlotState.WEED -> CrimsonBanner.copy(alpha = 0.25f)
                    PlotState.HARVESTED -> SmokedBronze
                }
                val border = when (st) {
                    PlotState.GOLDEN_WHEAT -> BurnishedGold
                    PlotState.WEED -> CrimsonBanner
                    PlotState.HARVESTED -> IronBorder
                }
                Box(
                    modifier = Modifier
                        .height(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(1.dp, border, RoundedCornerShape(8.dp))
                        .clickable {
                            if (!finished && st != PlotState.HARVESTED) {
                                SoundManager.playHarvest()
                                if (st == PlotState.GOLDEN_WHEAT) {
                                    bushels += 1
                                }
                                plots = plots.toMutableList().also { it[idx] = PlotState.HARVESTED }
                            }
                        }
                        .testTag("farm_plot_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (st) {
                            PlotState.GOLDEN_WHEAT -> "Wheat"
                            PlotState.WEED -> "Weed"
                            PlotState.HARVESTED -> "Soil"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (st) {
                            PlotState.GOLDEN_WHEAT -> PaleGold
                            PlotState.WEED -> WarmParchment
                            PlotState.HARVESTED -> AgedScroll
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (finished || bushels >= 14) {
            val earnedGold = ((bushels * 22 + 40) * athBonus).roundToInt()
            val xp = 30 + bushels * 4
            Button(
                onClick = {
                    SoundManager.playCoins()
                    onCompleteWork(ProfessionKind.VILLAGE_FARMER, earnedGold, BannerSkill.ATHLETICS, xp)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                modifier = Modifier.fillMaxWidth().testTag("collect_profession_pay_button")
            ) {
                Text("Sell Harvest (+${earnedGold}g, +$xp Athletics XP)")
            }
        }
    }
}

@Composable
private fun BlacksmithMinigameBody(
    campaign: CampaignState,
    onCompleteWork: (ProfessionKind, Int, BannerSkill, Int) -> Unit
) {
    var strikesDone by remember { mutableIntStateOf(0) }
    val maxStrikes = 5
    var forgeQuality by remember { mutableIntStateOf(0) }
    var lastHitMsg by remember { mutableStateOf("Strike when the hammer marker enters the glowing sweet spot!") }

    val transition = rememberInfiniteTransition(label = "anvilGauge")
    val cursor by transition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gaugeCursor"
    )

    val smithingLevel = BannerlordProgressionEngine.skillLevel(campaign.hero, BannerSkill.SMITHING)
    val perkMult = if (BannerlordProgressionEngine.hasPerk(campaign.hero, "perk_smi_forger")) 1.30f else 1f
    val skillMult = 1f + smithingLevel * 0.006f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Strikes: $strikesDone / $maxStrikes  •  Blade Quality: $forgeQuality%", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        Text(lastHitMsg, style = MaterialTheme.typography.bodySmall, color = PaleGold)

        // Anvil Heat & Strike Sweet Spot Bar
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SmokedBronze)
                .border(1.5.dp, IronBorder, RoundedCornerShape(8.dp))
        ) {
            val totalW = maxWidth
            // Sweet-spot band centered at 0.5 (width 0.24)
            Box(
                modifier = Modifier
                    .offset(x = totalW * 0.38f)
                    .width(totalW * 0.24f)
                    .fillMaxHeight()
                    .background(AmberTorch.copy(alpha = 0.45f))
                    .border(1.dp, BurnishedGold)
            )
            // Moving Strike Cursor
            Box(
                modifier = Modifier
                    .offset(x = (totalW - 8.dp) * cursor)
                    .width(8.dp)
                    .fillMaxHeight()
                    .background(PaleGold)
            )
        }

        if (strikesDone < maxStrikes) {
            Button(
                onClick = {
                    SoundManager.playForgeHammer()
                    val dist = abs(cursor - 0.5f)
                    val hitPts = when {
                        dist <= 0.08f -> {
                            lastHitMsg = "MASTERWORK STRIKE! (+24% Quality)"
                            24
                        }
                        dist <= 0.16f -> {
                            lastHitMsg = "Solid Temper Strike (+16% Quality)"
                            16
                        }
                        else -> {
                            lastHitMsg = "Glancing Blow (+8% Quality)"
                            8
                        }
                    }
                    forgeQuality = (forgeQuality + hitPts).coerceAtMost(120)
                    strikesDone++
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = WarmParchment),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("forge_strike_button")
            ) {
                Text("STRIKE ANVIL!", fontWeight = FontWeight.Bold)
            }
        } else {
            val payout = ((110 + forgeQuality * 3) * skillMult * perkMult).roundToInt()
            val xp = 45 + forgeQuality / 2
            Button(
                onClick = {
                    SoundManager.playCoins()
                    onCompleteWork(ProfessionKind.BLACKSMITH, payout, BannerSkill.SMITHING, xp)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                modifier = Modifier.fillMaxWidth().testTag("collect_profession_pay_button")
            ) {
                Text("Sell Forged Spatha (+${payout}g, +$xp Smithing XP)")
            }
        }
    }
}

@Composable
private fun CargoHaulerBody(
    settlementName: String,
    onStartCargoHaul: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "The Merchant Guild of $settlementName needs armored riders to haul crates of silk, ironware, and salted provisions across Calradia's trade roads.",
            style = MaterialTheme.typography.bodyMedium,
            color = WarmParchment
        )
        Text(
            "Accepting dispatches an overland Cargo Freight quest (780 Denars + Trade & Riding XP on arrival!).",
            style = MaterialTheme.typography.bodySmall,
            color = ForestEmerald
        )
        Button(
            onClick = {
                SoundManager.playOrderDrum()
                onStartCargoHaul()
                onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
            modifier = Modifier.fillMaxWidth().testTag("start_cargo_haul_button")
        ) {
            Text("Accept Guild Freight Contract", fontWeight = FontWeight.Bold)
        }
    }
}
