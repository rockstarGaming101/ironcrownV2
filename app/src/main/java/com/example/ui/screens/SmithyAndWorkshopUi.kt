package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.SoundManager
import com.example.data.SmithingAndWorkshopCatalog
import com.example.data.WorldCatalog
import com.example.engine.SmithingEngine
import com.example.engine.WorkshopAndCaravanEngine
import com.example.model.*
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmithyDialog(
    campaign: CampaignState,
    settlementId: String,
    settlementName: String,
    lastResultBanner: String?,
    onDismiss: () -> Unit,
    onBuySupplies: (SmithingMaterial, Int) -> Unit,
    onRefine: (String, String) -> Unit,
    onSmelt: (String, String) -> Unit,
    onForge: (String, SmithingWeaponClass, List<String>, String, Float) -> Unit,
    onFulfillOrder: (String, String, String, List<String>) -> Unit
) {
    val smithChars = remember(campaign.clan.companionIds, campaign.dispatchedCommanders, campaign.clan.caravans) {
        SmithingEngine.availableSmithCharacters(campaign)
    }
    var selectedCharId by remember { mutableStateOf("HERO") }
    if (smithChars.none { it.first == selectedCharId }) {
        selectedCharId = "HERO"
    }

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Forge", "Smelt", "Refine", "Orders")

    var weaponClass by remember { mutableStateOf(SmithingWeaponClass.ONE_HANDED_SWORD) }
    var customName by remember { mutableStateOf("") }
    var sizeScale by remember { mutableFloatStateOf(1.0f) }

    val unlockedParts = remember(campaign.smithing.unlockedPartIds) {
        SmithingEngine.effectiveUnlockedParts(campaign)
    }

    var bladeId by remember(weaponClass) {
        mutableStateOf(
            SmithingAndWorkshopCatalog.parts.first {
                it.weaponClass == weaponClass && it.slot == SmithingPartSlot.BLADE
            }.id
        )
    }
    var guardId by remember(weaponClass) {
        mutableStateOf(
            SmithingAndWorkshopCatalog.parts.first {
                it.weaponClass == weaponClass && it.slot == SmithingPartSlot.GUARD
            }.id
        )
    }
    var gripId by remember(weaponClass) {
        mutableStateOf(
            SmithingAndWorkshopCatalog.parts.first {
                it.weaponClass == weaponClass && it.slot == SmithingPartSlot.GRIP
            }.id
        )
    }
    var pommelId by remember(weaponClass) {
        mutableStateOf(
            SmithingAndWorkshopCatalog.parts.first {
                it.weaponClass == weaponClass && it.slot == SmithingPartSlot.POMMEL
            }.id
        )
    }

    val stamina = SmithingEngine.staminaFor(campaign, selectedCharId)
    val smithSkill = SmithingEngine.smithingSkillFor(campaign, selectedCharId)

    Dialog(
        onDismissRequest = {
            SoundManager.playUiClick()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ForgedIron,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, BurnishedGold),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SmokedBronze)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("$settlementName Smithy", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                        Text(
                            "Forged: ${campaign.smithing.totalWeaponsForged}  •  Gold: ${campaign.playerGold}g",
                            style = MaterialTheme.typography.labelMedium,
                            color = BurnishedGold
                        )
                    }
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onDismiss()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("close_smithy_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Smithy", tint = WarmParchment)
                    }
                }

                // Smith Character Selector & Stamina Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianNight.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(smithChars) { (id, label) ->
                            val stam = SmithingEngine.staminaFor(campaign, id)
                            FilterChip(
                                selected = selectedCharId == id,
                                onClick = {
                                    SoundManager.playUiClick()
                                    selectedCharId = id
                                },
                                label = { Text("$label (${stam}%)", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Skill $smithSkill", style = MaterialTheme.typography.labelMedium, color = FrostCyan, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(
                            progress = { (stamina / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (stamina >= 22) ForestEmerald else CrimsonBanner,
                            trackColor = SmokedBronze
                        )
                        Text("Stam $stamina/100", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                    }
                    // Materials strip
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SmithingMaterial.entries) { mat ->
                            val qty = campaign.smithing.materials[mat.name] ?: 0
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SmokedBronze,
                                border = BorderStroke(1.dp, if (qty > 0) IronBorder else CrimsonBanner.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    "${mat.displayName}: $qty",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (qty > 0) WarmParchment else AshGrey,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    // Quick supply purchase row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                SmithingMaterial.HARDWOOD to 4,
                                SmithingMaterial.CRUDE_IRON to 4,
                                SmithingMaterial.CHARCOAL to 3
                            )
                        ) { (mat, qty) ->
                            val cost = (mat.baseValue * 1.15f).roundToInt() * qty
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playCoins()
                                    onBuySupplies(mat, qty)
                                },
                                enabled = campaign.playerGold >= cost,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Buy +$qty ${mat.displayName} (${cost}g)", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                            }
                        }
                    }
                }

                if (lastResultBanner != null) {
                    Surface(
                        color = ForestEmerald.copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, ForestEmerald),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            lastResultBanner,
                            style = MaterialTheme.typography.labelMedium,
                            color = PaleGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = activeTab,
                    containerColor = ForgedIron,
                    contentColor = BurnishedGold
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = activeTab == idx,
                            onClick = {
                                SoundManager.playTabSwitch()
                                activeTab = idx
                            },
                            text = { Text(title, style = MaterialTheme.typography.labelLarge) }
                        )
                    }
                }

                when (activeTab) {
                    0 -> ForgeTabContent(
                        campaign = campaign,
                        charId = selectedCharId,
                        stamina = stamina,
                        smithSkill = smithSkill,
                        weaponClass = weaponClass,
                        onWeaponClassChange = { weaponClass = it },
                        customName = customName,
                        onCustomNameChange = { customName = it },
                        sizeScale = sizeScale,
                        onSizeScaleChange = { sizeScale = it },
                        unlockedParts = unlockedParts,
                        bladeId = bladeId,
                        guardId = guardId,
                        gripId = gripId,
                        pommelId = pommelId,
                        onSelectPart = { slot, id ->
                            when (slot) {
                                SmithingPartSlot.BLADE -> bladeId = id
                                SmithingPartSlot.GUARD -> guardId = id
                                SmithingPartSlot.GRIP -> gripId = id
                                SmithingPartSlot.POMMEL -> pommelId = id
                            }
                        },
                        onForge = onForge
                    )
                    1 -> SmeltTabContent(
                        campaign = campaign,
                        charId = selectedCharId,
                        stamina = stamina,
                        onSmelt = onSmelt
                    )
                    2 -> RefineTabContent(
                        campaign = campaign,
                        charId = selectedCharId,
                        stamina = stamina,
                        onRefine = onRefine
                    )
                    3 -> OrdersTabContent(
                        campaign = campaign,
                        settlementId = settlementId,
                        charId = selectedCharId,
                        stamina = stamina,
                        unlockedParts = unlockedParts,
                        onFulfillOrder = onFulfillOrder
                    )
                }
            }
        }
    }
}

@Composable
private fun ForgeTabContent(
    campaign: CampaignState,
    charId: String,
    stamina: Int,
    smithSkill: Int,
    weaponClass: SmithingWeaponClass,
    onWeaponClassChange: (SmithingWeaponClass) -> Unit,
    customName: String,
    onCustomNameChange: (String) -> Unit,
    sizeScale: Float,
    onSizeScaleChange: (Float) -> Unit,
    unlockedParts: Set<String>,
    bladeId: String,
    guardId: String,
    gripId: String,
    pommelId: String,
    onSelectPart: (SmithingPartSlot, String) -> Unit,
    onForge: (String, SmithingWeaponClass, List<String>, String, Float) -> Unit
) {
    val selectedParts = listOfNotNull(
        SmithingAndWorkshopCatalog.partById(bladeId),
        SmithingAndWorkshopCatalog.partById(guardId),
        SmithingAndWorkshopCatalog.partById(gripId),
        SmithingAndWorkshopCatalog.partById(pommelId)
    )
    val (estDmg, difficulty, matCost) = SmithingEngine.calculateForgePreview(weaponClass, selectedParts, sizeScale)
    val canPayMats = matCost.all { (m, req) -> (campaign.smithing.materials[m.name] ?: 0) >= req }
    val allUnlocked = selectedParts.size == 4 && selectedParts.all { it.id in unlockedParts }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text("WEAPON DESIGN CLASS", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
            Spacer(Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SmithingWeaponClass.entries) { wc ->
                    FilterChip(
                        selected = wc == weaponClass,
                        onClick = { SoundManager.playUiClick(); onWeaponClassChange(wc) },
                        label = { Text(wc.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        items(SmithingPartSlot.entries) { slot ->
            val classParts = SmithingAndWorkshopCatalog.parts.filter { it.weaponClass == weaponClass && it.slot == slot }
            val currentId = when (slot) {
                SmithingPartSlot.BLADE -> bladeId
                SmithingPartSlot.GUARD -> guardId
                SmithingPartSlot.GRIP -> gripId
                SmithingPartSlot.POMMEL -> pommelId
            }
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Text(slot.label, style = MaterialTheme.typography.titleSmall, color = PaleGold)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(classParts, key = { it.id }) { part ->
                        val isUnlocked = part.id in unlockedParts
                        val selected = part.id == currentId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                selected -> BurnishedGold.copy(alpha = 0.25f)
                                isUnlocked -> ObsidianNight.copy(alpha = 0.6f)
                                else -> SmokedBronze.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) BurnishedGold else if (isUnlocked) IronBorder else CrimsonBanner.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.clickable(enabled = isUnlocked) {
                                SoundManager.playUiClick()
                                onSelectPart(slot, part.id)
                            }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
                                Text(
                                    "T${part.tier} ${part.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isUnlocked) PaleGold else AshGrey,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (isUnlocked) "+${part.damageBonus} Dmg • Diff ${part.difficulty}" else "LOCKED (Smelt/Forge to Unlock)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isUnlocked) FrostCyan else CrimsonBanner
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Text("BLADE SIZE & CUSTOM NAME", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${(sizeScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                    Slider(
                        value = sizeScale,
                        onValueChange = onSizeScaleChange,
                        valueRange = 0.85f..1.15f,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = customName,
                    onValueChange = onCustomNameChange,
                    label = { Text("Custom Weapon Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Preview: ~$estDmg ATK  •  Difficulty $difficulty vs Skill $smithSkill",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (smithSkill >= difficulty) ForestEmerald else AmberTorch
                )
                Text(
                    "Materials: " + matCost.entries.joinToString(", ") { "${it.value} ${it.key.displayName}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (canPayMats) AgedScroll else CrimsonBanner
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onForge(charId, weaponClass, listOf(bladeId, guardId, gripId, pommelId), customName, sizeScale)
                    },
                    enabled = stamina >= 22 && canPayMats && allUnlocked,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = PaleGold),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("forge_weapon_button")
                ) {
                    Icon(Icons.Default.Hardware, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("FORGE WEAPON (22 Stamina)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SmeltTabContent(
    campaign: CampaignState,
    charId: String,
    stamina: Int,
    onSmelt: (String, String) -> Unit
) {
    val weapons = campaign.ownedEquipmentIds.mapNotNull { id ->
        WorldCatalog.findEquipment(campaign, id)?.takeIf { it.slot == EquipmentSlot.WEAPON }
    }
    val hasCharcoal = (campaign.smithing.materials[SmithingMaterial.CHARCOAL.name] ?: 0) >= 1

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                "Smelt spare weapons for ingots & blueprints (15 Stamina + 1 Charcoal).",
                style = MaterialTheme.typography.bodySmall,
                color = AgedScroll
            )
        }
        if (weapons.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No spare weapons owned to smelt.", color = AgedScroll)
                }
            }
        } else {
            items(weapons, key = { it.id }) { item ->
                val isEquipped = item.id == campaign.hero.weaponId
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.name} (Tier ${item.tier})", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                            Text("ATK +${item.attackBonus} • Value ${item.price}g", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        }
                        Button(
                            onClick = { onSmelt(charId, item.id) },
                            enabled = !isEquipped && stamina >= 15 && hasCharcoal,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberTorch, contentColor = ObsidianNight),
                            modifier = Modifier.testTag("smelt_${item.id}")
                        ) {
                            Text(if (isEquipped) "Equipped" else "Smelt")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefineTabContent(
    campaign: CampaignState,
    charId: String,
    stamina: Int,
    onRefine: (String, String) -> Unit
) {
    val recipes = listOf(
        Triple("charcoal", "2 Hardwood -> 3 Charcoal", 12 to mapOf(SmithingMaterial.HARDWOOD to 2)),
        Triple("wrought", "2 Crude Iron + 1 Charcoal -> 1 Wrought Iron", 12 to mapOf(SmithingMaterial.CRUDE_IRON to 2, SmithingMaterial.CHARCOAL to 1)),
        Triple("iron", "2 Wrought Iron + 1 Charcoal -> 1 Iron Ingot", 14 to mapOf(SmithingMaterial.WROUGHT_IRON to 2, SmithingMaterial.CHARCOAL to 1)),
        Triple("steel", "2 Iron Ingots + 1 Charcoal -> 1 Steel Ingot", 16 to mapOf(SmithingMaterial.IRON to 2, SmithingMaterial.CHARCOAL to 1)),
        Triple("fine_steel", "2 Steel + 1 Charcoal -> 1 Fine Steel", 18 to mapOf(SmithingMaterial.STEEL to 2, SmithingMaterial.CHARCOAL to 1)),
        Triple("thamaskene", "2 Fine Steel + 1 Charcoal -> 1 Thamaskene Steel", 22 to mapOf(SmithingMaterial.FINE_STEEL to 2, SmithingMaterial.CHARCOAL to 1))
    )

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(recipes, key = { it.first }) { (recipeId, label, spec) ->
            val (stamCost, reqs) = spec
            val hasInputs = reqs.all { (m, q) -> (campaign.smithing.materials[m.name] ?: 0) >= q }
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleSmall, color = PaleGold)
                        Text("Cost: $stamCost Stamina", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                    }
                    Button(
                        onClick = { onRefine(charId, recipeId) },
                        enabled = stamina >= stamCost && hasInputs,
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                        modifier = Modifier.testTag("refine_$recipeId")
                    ) {
                        Text("Refine")
                    }
                }
            }
        }
    }
}

@Composable
private fun OrdersTabContent(
    campaign: CampaignState,
    settlementId: String,
    charId: String,
    stamina: Int,
    unlockedParts: Set<String>,
    onFulfillOrder: (String, String, String, List<String>) -> Unit
) {
    val orders = campaign.smithing.ordersByTown[settlementId].orEmpty()

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (orders.isEmpty()) {
            item {
                WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text("All smithing commissions in this town have been fulfilled. Check back soon!", color = AgedScroll)
                }
            }
        } else {
            items(orders, key = { it.id }) { ord ->
                // Pick the highest-tier unlocked parts for this weapon class
                val bestParts = SmithingPartSlot.entries.mapNotNull { slot ->
                    SmithingAndWorkshopCatalog.parts
                        .filter { it.weaponClass == ord.weaponClass && it.slot == slot && it.id in unlockedParts }
                        .maxByOrNull { it.tier }
                }
                val (estDmg, _, matCost) = SmithingEngine.calculateForgePreview(ord.weaponClass, bestParts, 1.05f)
                val canPayMats = matCost.all { (m, q) -> (campaign.smithing.materials[m.name] ?: 0) >= q }

                WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold.copy(alpha = 0.7f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${ord.clientName} — ${ord.weaponClass.label}", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(
                            "Target ATK: ${ord.minDamage}+ (Best Unlocked Est: ~$estDmg)  •  Difficulty: ${ord.difficulty}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (estDmg >= ord.minDamage) ForestEmerald else AmberTorch
                        )
                        Text(
                            "Payout: ${ord.rewardGold}g + ${ord.rewardFavor} Favor • Expires Day ${ord.expiresDay}",
                            style = MaterialTheme.typography.labelMedium,
                            color = FrostCyan
                        )
                        Text(
                            "Needs: " + matCost.entries.joinToString(", ") { "${it.value} ${it.key.displayName}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canPayMats) AgedScroll else CrimsonBanner
                        )
                        Button(
                            onClick = {
                                onFulfillOrder(charId, settlementId, ord.id, bestParts.map { it.id })
                            },
                            enabled = stamina >= 22 && canPayMats && bestParts.size == 4,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald, contentColor = WarmParchment),
                            modifier = Modifier.fillMaxWidth().testTag("fulfill_order_${ord.id}")
                        ) {
                            Text("Forge & Deliver Commission (22 Stam)")
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.townWorkshopsAndCaravanSection(
    campaign: CampaignState,
    settlement: Settlement,
    onBuyWorkshopPlot: (String, String) -> Unit,
    onConvertWorkshopType: (String, String, WorkshopType) -> Unit,
    onToggleWorkshopWarehouse: (String, String) -> Unit,
    onDepositWorkshopInput: (String, String) -> Unit,
    onCollectWorkshopOutput: (String, String) -> Unit,
    onSellWorkshopPlot: (String, String) -> Unit,
    onOpenCaravanDialog: () -> Unit
) {
    if (settlement.type != SettlementType.TOWN) return

    val activeCaravans = campaign.clan.caravans.count { it.isActive }
    val maxCaravans = 1 + campaign.clan.tier
    item {
        WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = FrostCyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Merchant Guild — Caravans ($activeCaravans/$maxCaravans)", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                    Text(
                        "Assign an idle companion to lead a permanent Calradian Trade Caravan from ${settlement.name} (2,800g Standard / 4,500g Elite).",
                        style = MaterialTheme.typography.bodySmall,
                        color = AgedScroll
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        SoundManager.playUiClick()
                        onOpenCaravanDialog()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                    modifier = Modifier.testTag("open_form_caravan_button")
                ) {
                    Text("Form Caravan")
                }
            }
        }
    }

    val ownedCount = WorkshopAndCaravanEngine.syncWorkshopsList(campaign.settlements, campaign.clan.clanName).size
    val maxWs = WorkshopAndCaravanEngine.maxWorkshops(campaign)
    item {
        Text(
            "TOWN WORKSHOPS — ${settlement.name.uppercase()} ($ownedCount/$maxWs CLAN SLOTS)",
            style = MaterialTheme.typography.labelLarge,
            color = BurnishedGold
        )
    }

    items(settlement.workshops, key = { it.id }) { ws ->
        var showRetool by remember(ws.id) { mutableStateOf(false) }
        val townInputStock = settlement.market[ws.type.inputGood.name]?.stock ?: 0
        WarPanelCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (ws.isPlayerOwned) ForestEmerald else IronBorder
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${ws.type.label}${if (ws.isPlayerOwned) " [OWNED]" else ""}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (ws.isPlayerOwned) ForestEmerald else PaleGold
                        )
                        Text(
                            "Owner: ${ws.ownerName} • Input: ${ws.type.inputGood.displayName} (Market $townInputStock)",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                    }
                    if (!ws.isPlayerOwned) {
                        Button(
                            onClick = {
                                SoundManager.playCoins()
                                onBuyWorkshopPlot(settlement.id, ws.id)
                            },
                            enabled = ownedCount < maxWs && campaign.playerGold >= ws.type.cost,
                            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                            modifier = Modifier.testTag("buy_workshop_plot_${ws.id}")
                        ) {
                            Text("Buy ${ws.type.cost}g")
                        }
                    } else {
                        Text(
                            if (ws.haltedReason != null) "HALTED" else "+${ws.dailyProfit}g/d",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (ws.haltedReason != null) CrimsonBanner else BurnishedGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (ws.isPlayerOwned) {
                    if (ws.haltedReason != null) {
                        Text("Status: ${ws.haltedReason}", style = MaterialTheme.typography.labelSmall, color = CrimsonBanner)
                    }
                    Text(
                        "Warehouse Input: ${ws.storedInput} • Stored Output Batches: ${ws.storedOutput} (${if (ws.storeOutputInWarehouse) "Storing" else "Auto-Selling"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = FrostCyan
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            OutlinedButton(
                                onClick = { SoundManager.playUiClick(); onToggleWorkshopWarehouse(settlement.id, ws.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(if (ws.storeOutputInWarehouse) "Mode: Store" else "Mode: Sell", style = MaterialTheme.typography.labelSmall, color = PaleGold)
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { SoundManager.playUiClick(); onDepositWorkshopInput(settlement.id, ws.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Stock ${ws.type.inputGood.displayName}", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                            }
                        }
                        if (ws.storedOutput > 0) {
                            item {
                                Button(
                                    onClick = { SoundManager.playCoins(); onCollectWorkshopOutput(settlement.id, ws.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestEmerald),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Collect Output", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { SoundManager.playUiClick(); showRetool = !showRetool },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Retool (200g)", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                            }
                        }
                        item {
                            TextButton(
                                onClick = { SoundManager.playCoins(); onSellWorkshopPlot(settlement.id, ws.id) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Sell (+${(ws.type.cost * 0.65f).roundToInt()}g)", style = MaterialTheme.typography.labelSmall, color = CrimsonBanner)
                            }
                        }
                    }
                    if (showRetool) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(WorkshopType.entries.filter { it != ws.type }) { alt ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        SoundManager.playCoins()
                                        onConvertWorkshopType(settlement.id, ws.id, alt)
                                        showRetool = false
                                    },
                                    label = { Text("${alt.label} (${alt.inputGood.displayName})", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FormCaravanDialog(
    campaign: CampaignState,
    settlementName: String,
    settlementId: String,
    onDismiss: () -> Unit,
    onFormCaravan: (String, String, Boolean) -> Unit
) {
    val leaders = remember(campaign.clan.companionIds, campaign.dispatchedCommanders, campaign.clan.caravans) {
        WorkshopAndCaravanEngine.availableCaravanLeaders(campaign)
    }
    var selectedLeaderId by remember(leaders) { mutableStateOf(leaders.firstOrNull()?.id) }
    var isElite by remember { mutableStateOf(false) }
    val cost = if (isElite) 4500 else 2800

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("Form Caravan — $settlementName", color = PaleGold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Assign an idle companion from a Town Tavern to lead a trading party across Calradia's roads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
                if (leaders.isEmpty()) {
                    Text(
                        "No idle companions available! Hire a companion in a Town Tavern or recall a field commander.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CrimsonBanner
                    )
                } else {
                    Text("Caravan Master:", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                    leaders.forEach { cmp ->
                        val active = cmp.id == selectedLeaderId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) WornLeather else SmokedBronze,
                            border = BorderStroke(1.dp, if (active) BurnishedGold else IronBorder),
                            onClick = { SoundManager.playUiClick(); selectedLeaderId = cmp.id },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${cmp.name} ${cmp.epithet}", color = PaleGold, style = MaterialTheme.typography.titleSmall)
                                Text("Trade +${cmp.tradeBonus}", color = ForestEmerald, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isElite,
                            onClick = { SoundManager.playUiClick(); isElite = false },
                            label = { Text("Standard (2,800g)") }
                        )
                        FilterChip(
                            selected = isElite,
                            onClick = { SoundManager.playUiClick(); isElite = true },
                            label = { Text("Elite Guarded (4,500g)") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            val lid = selectedLeaderId
            Button(
                onClick = {
                    if (lid != null) {
                        SoundManager.playCoins()
                        onFormCaravan(settlementId, lid, isElite)
                        onDismiss()
                    }
                },
                enabled = lid != null && campaign.playerGold >= cost,
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("confirm_form_caravan_button")
            ) {
                Text("Dispatch ($cost g)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AgedScroll)
            }
        }
    )
}
