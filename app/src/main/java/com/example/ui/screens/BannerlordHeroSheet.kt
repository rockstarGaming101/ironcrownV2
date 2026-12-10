package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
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
import com.example.audio.SoundManager
import com.example.data.BannerlordRpgCatalog
import com.example.data.WorldCatalog
import com.example.engine.BannerlordProgressionEngine
import com.example.engine.CampaignEngine
import com.example.engine.DiplomacyEngine
import com.example.model.*
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun BannerlordHeroSheet(
    campaign: CampaignState,
    onInvestAttribute: (BannerAttribute) -> Unit,
    onInvestFocus: (BannerSkill) -> Unit,
    onUnlockPerk: (String) -> Unit,
    onEquipOwnedGear: (String) -> Unit
) {
    val hero = campaign.hero
    val nextXp = BannerlordProgressionEngine.xpForNextHeroLevel(hero.level)
    var expandedAttr by remember { mutableStateOf(BannerAttribute.VIGOR) }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Hero Bio, Age, Level & XP Header
        item {
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        painter = painterResource(id = cultureNpcPortraitRes(hero.culture, hero.isFemale, hero.age)),
                        contentDescription = hero.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${hero.name} — Level ${hero.level}", style = MaterialTheme.typography.headlineSmall, color = PaleGold)
                        Text(
                            "Age ${hero.age} • ${if (hero.isFemale) "Lady" else "Warchief"} • ${hero.culture.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AgedScroll
                        )
                        Text(hero.background.title, style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (hero.xp.toFloat() / nextXp).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = BurnishedGold,
                    trackColor = ObsidianNight
                )
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("XP ${hero.xp}/$nextXp  •  HP ${hero.currentHp}/${hero.maxHp}", style = MaterialTheme.typography.labelMedium, color = WarmParchment)
                    Text(
                        "Attr Pts: ${hero.attributePoints}  •  Focus Pts: ${hero.focusPointsAvailable}",
                        style = MaterialTheme.typography.labelMedium,
                        color = BurnishedGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. Full-Fledged Fame Tier & Dread Banner
        item {
            val fameInfo = CampaignEngine.fameTierInfo(hero.fame)
            val span = (fameInfo.nextFame - fameInfo.minFame).coerceAtLeast(1)
            val tierProgress = ((hero.fame - fameInfo.minFame).toFloat() / span).coerceIn(0f, 1f)
            WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Fame ${hero.fame} • Tier ${fameInfo.tier}: ${fameInfo.rankTitle}",
                            style = MaterialTheme.typography.titleMedium,
                            color = PaleGold
                        )
                        Text(
                            "+${fameInfo.partyCapBonus} Party Cap • +${fameInfo.dailyInfluenceBonus} Inf/d • +${fameInfo.tournamentPurseBonus}g Tourney • +${fameInfo.persuasionBonusPct}% Persuasion",
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostCyan
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { tierProgress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = ForestEmerald,
                    trackColor = ObsidianNight
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Next Rank at ${fameInfo.nextFame} Fame  •  Dread: ${campaign.dread}  •  Tournaments Won: ${hero.tournamentWins}  •  Year ${campaign.currentYear}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AgedScroll
                )
            }
        }

        // 3. Bannerlord 6 Attributes Selector Bar + Skills & Perks
        item {
            Text("ATTRIBUTES & 18 SKILLS (TAP TO INSPECT)", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }

        items(BannerAttribute.entries, key = { it.name }) { attr ->
            val attrVal = BannerlordProgressionEngine.attributeValue(hero, attr)
            val isExpanded = expandedAttr == attr
            val skillsUnderAttr = BannerSkill.entries.filter { it.attribute == attr }

            WarPanelCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        SoundManager.playUiClick()
                        expandedAttr = attr
                    },
                borderColor = if (isExpanded) BurnishedGold else IronBorder
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${attr.title} (${attr.code}): $attrVal / 10", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(attr.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                    }
                    Button(
                        onClick = {
                            SoundManager.playLevelUp()
                            onInvestAttribute(attr)
                        },
                        enabled = hero.attributePoints > 0 && attrVal < 10,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp).testTag("invest_attr_${attr.name}"),
                        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
                    ) {
                        Text("+Attr")
                    }
                }

                if (isExpanded) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = IronBorder)
                    Spacer(Modifier.height(8.dp))
                    skillsUnderAttr.forEach { skill ->
                        val level = BannerlordProgressionEngine.skillLevel(hero, skill)
                        val focus = BannerlordProgressionEngine.focusLevel(hero, skill)
                        val limit = BannerlordProgressionEngine.learningLimit(hero, skill)
                        val rate = BannerlordProgressionEngine.learningRate(hero, skill)
                        val xpCur = hero.skillXp[skill.name] ?: 0
                        val xpReq = BannerlordProgressionEngine.xpForNextSkillPoint(level)
                        val skillPerks = BannerlordRpgCatalog.perks.filter { it.skill == skill }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .background(ObsidianNight.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${skill.title}: $level", style = MaterialTheme.typography.titleSmall, color = PaleGold)
                                    Text(
                                        "Cap: $limit • Rate: ${String.format(Locale.US, "%.1f", rate)}x • XP $xpCur/$xpReq",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (level < limit) ForestEmerald else AmberTorch
                                    )
                                }
                                // 5 Focus Pips
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    repeat(5) { pip ->
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (pip < focus) BurnishedGold else SmokedBronze)
                                                .border(1.dp, IronBorder, RoundedCornerShape(2.dp))
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    OutlinedButton(
                                        onClick = {
                                            SoundManager.playUiClick()
                                            onInvestFocus(skill)
                                        },
                                        enabled = hero.focusPointsAvailable > 0 && focus < 5,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(32.dp).testTag("invest_focus_${skill.name}")
                                    ) {
                                        Text("+Focus", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                                    }
                                }
                            }
                            Text(skill.summary, style = MaterialTheme.typography.bodySmall, color = AgedScroll)

                            // Perks for this skill
                            skillPerks.forEach { perk ->
                                val unlocked = perk.id in hero.unlockedPerkIds
                                val eligible = level >= perk.requiredLevel && !unlocked
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        unlocked -> ForestEmerald.copy(alpha = 0.22f)
                                        eligible -> BurnishedGold.copy(alpha = 0.16f)
                                        else -> SmokedBronze
                                    },
                                    border = BorderStroke(1.dp, if (unlocked) ForestEmerald else if (eligible) BurnishedGold else IronBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = eligible) {
                                            SoundManager.playLevelUp()
                                            onUnlockPerk(perk.id)
                                        }
                                        .testTag("perk_${perk.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Lv.${perk.requiredLevel} Perk: ${perk.name}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (unlocked) ForestEmerald else PaleGold,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(perk.effectSummary, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                        }
                                        Text(
                                            when {
                                                unlocked -> "ACTIVE"
                                                eligible -> "UNLOCK"
                                                else -> "LOCKED"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                unlocked -> ForestEmerald
                                                eligible -> BurnishedGold
                                                else -> AshGrey
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Owned Wargear & Mount
        item {
            Text("OWNED WARGEAR & MOUNT", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
        }

        items(campaign.ownedEquipmentIds.distinct(), key = { it }) { eqId ->
            val item = WorldCatalog.findEquipment(campaign, eqId) ?: return@items
            val equipped = eqId == hero.weaponId || eqId == hero.armorId || eqId == hero.shieldId || eqId == hero.mountId
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${item.name} (${item.slot.label})", style = MaterialTheme.typography.titleMedium, color = PaleGold)
                        Text(item.description, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    }
                    OutlinedButton(
                        onClick = {
                            SoundManager.playUiClick()
                            onEquipOwnedGear(eqId)
                        },
                        enabled = !equipped
                    ) {
                        Text(if (equipped) "Equipped" else "Equip", color = if (equipped) AgedScroll else BurnishedGold)
                    }
                }
            }
        }
    }
}
