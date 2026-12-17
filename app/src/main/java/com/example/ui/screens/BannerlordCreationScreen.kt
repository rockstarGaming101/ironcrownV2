package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SoundManager
import com.example.data.BannerlordRpgCatalog
import com.example.model.*
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun BannerlordCreationScreen(
    onBack: () -> Unit,
    onConfirmCreate: (
        heroName: String,
        culture: CultureId,
        background: HeroBackground,
        sigil: BannerSigil,
        colorHex: Long,
        stageIds: List<String>,
        age: Int,
        isFemale: Boolean,
        skipTutorial: Boolean
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    var step by remember { mutableIntStateOf(0) }
    var heroName by remember { mutableStateOf("Alden") }
    var isFemale by remember { mutableStateOf(false) }
    var startingAge by remember { mutableFloatStateOf(22f) }
    var skipTutorial by remember { mutableStateOf(false) }
    var selectedCulture by remember { mutableStateOf(CultureId.VLANDIR) }
    var selectedBackground by remember { mutableStateOf(HeroBackground.NOBLE_SQUIRE) }
    var selectedSigil by remember { mutableStateOf(BannerSigil.CROWN) }
    var selectedColor by remember { mutableStateOf(0xFFB23A36L) }

    // 4 Bannerlord Childhood-to-Adulthood Stages
    val stageSelections = remember {
        mutableStateMapOf(
            0 to "fam_retainers",
            1 to "child_attention",
            2 to "youth_squire",
            3 to "adult_commander"
        )
    }

    val bannerPalette = listOf(
        0xFFB23A36L, 0xFF7B4E93L, 0xFF3E6F9EL,
        0xFF3E7D54L, 0xFFC29B48L, 0xFF2B8C82L, 0xFF423A32L
    )

    val chosenStageIds = (0..3).mapNotNull { stageSelections[it] }
    val previewAttrs = remember(chosenStageIds.toList(), selectedBackground) {
        val map = BannerAttribute.entries.associateWith { 2 }.toMutableMap()
        chosenStageIds.forEach { sid ->
            BannerlordRpgCatalog.creationStages.firstOrNull { it.id == sid }?.attrBonuses?.forEach { (attr, pts) ->
                map[attr] = (map[attr] ?: 2) + pts
            }
        }
        map
    }
    val previewFocus = remember(chosenStageIds.toList()) {
        val map = mutableMapOf<BannerSkill, Int>()
        chosenStageIds.forEach { sid ->
            BannerlordRpgCatalog.creationStages.firstOrNull { it.id == sid }?.focusBonuses?.forEach { (sk, pts) ->
                map[sk] = ((map[sk] ?: 0) + pts).coerceAtMost(5)
            }
        }
        map
    }

    Scaffold(
        containerColor = ObsidianNight,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgedIron)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            SoundManager.playUiClick()
                            if (step > 0) step-- else onBack()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = WarmParchment)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GAME CHARACTER FORGE", style = MaterialTheme.typography.titleLarge, color = PaleGold)
                        Text(
                            when (step) {
                                0 -> "Step 1 of 3 — Identity, Age & Heraldry"
                                1 -> "Step 2 of 3 — Realm Culture & Archetype"
                                else -> "Step 3 of 3 — Calradian Upbringing (Attributes & Focus)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = BurnishedGold
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = BurnishedGold,
                    trackColor = ObsidianNight
                )
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgedIron)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = {
                            SoundManager.playUiClick()
                            step--
                        },
                        modifier = Modifier.weight(0.75f).height(50.dp),
                        border = BorderStroke(1.dp, AgedScroll)
                    ) {
                        Text("Previous", color = AgedScroll)
                    }
                }
                Button(
                    onClick = {
                        SoundManager.playUiClick()
                        if (step < 2) {
                            step++
                        } else {
                            SoundManager.playWarHorn()
                            onConfirmCreate(
                                heroName.ifBlank { "Alden" },
                                selectedCulture,
                                selectedBackground,
                                selectedSigil,
                                selectedColor,
                                chosenStageIds,
                                startingAge.roundToInt(),
                                isFemale,
                                skipTutorial
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag(if (step < 2) "creation_next_button" else "start_campaign_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        if (step < 2) "CONTINUE" else "EMBARK TO CALRADIA",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (step) {
                0 -> {
                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            HeraldicBannerIcon(sigil = selectedSigil, bannerColorHex = selectedColor, size = 64.dp)
                            OutlinedTextField(
                                value = heroName,
                                onValueChange = { if (it.length <= 20) heroName = it },
                                label = { Text("Hero Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("hero_name_input")
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Gender & Dynasty Title", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = !isFemale,
                                onClick = { SoundManager.playUiClick(); isFemale = false },
                                label = { Text("Warchief (Male)") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = isFemale,
                                onClick = { SoundManager.playUiClick(); isFemale = true },
                                label = { Text("Lady (Female)") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val ageInt = startingAge.roundToInt()
                        Text("Starting Age: $ageInt Years (Calradian lifespan & heirs)", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                        Slider(
                            value = startingAge,
                            onValueChange = { startingAge = it },
                            valueRange = 18f..40f,
                            steps = 21,
                            colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = BurnishedGold)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Skip Prologue Tutorial", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                                Text(
                                    "Jump straight into hunting Radagos (+150g & +15 Fame) instead of training drills.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgedScroll
                                )
                            }
                            Switch(
                                checked = skipTutorial,
                                onCheckedChange = {
                                    SoundManager.playUiClick()
                                    skipTutorial = it
                                },
                                modifier = Modifier.testTag("skip_tutorial_toggle")
                            )
                        }
                    }

                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Heraldic Sigil & Field Color", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BannerSigil.entries) { sigil ->
                                FilterChip(
                                    selected = sigil == selectedSigil,
                                    onClick = { SoundManager.playUiClick(); selectedSigil = sigil },
                                    label = { Text(sigil.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            bannerPalette.forEach { hex ->
                                val active = hex == selectedColor
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            SoundManager.playUiClick()
                                            selectedColor = hex
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .border(if (active) 3.dp else 1.dp, if (active) PaleGold else IronBorder, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Text("SELECT REALM CULTURE", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
                    CultureId.entries.forEach { culture ->
                        val selected = culture == selectedCulture
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SoundManager.playUiClick()
                                    selectedCulture = culture
                                    selectedColor = culture.colorHex
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) WornLeather else SmokedBronze,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) BurnishedGold else IronBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(culture.colorHex)))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(culture.displayName, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                    Text(culture.bonusSummary, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                }
                                if (selected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = BurnishedGold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("STARTING WARGEAR ARCHETYPE", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
                    HeroBackground.entries.forEach { bg ->
                        val selected = bg == selectedBackground
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SoundManager.playUiClick()
                                    selectedBackground = bg
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) WornLeather else SmokedBronze,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) BurnishedGold else IronBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(bg.title, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                                Text(bg.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                            }
                        }
                    }
                }

                else -> {
                    // Live Attributes & Focus Preview Banner
                    WarPanelCard(modifier = Modifier.fillMaxWidth(), borderColor = BurnishedGold) {
                        Text("LIVE CHARACTER BUILD PREVIEW", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            BannerAttribute.entries.forEach { attr ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(attr.code, style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                                    Text("${previewAttrs[attr] ?: 2}", style = MaterialTheme.typography.titleMedium, color = PaleGold, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (previewFocus.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Focus Points: " + previewFocus.entries.joinToString(" • ") { "${it.key.title} +${it.value}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestEmerald
                            )
                        }
                    }

                    val stageTitles = listOf(
                        0 to "STAGE 1: FAMILY ORIGIN",
                        1 to "STAGE 2: EARLY CHILDHOOD",
                        2 to "STAGE 3: YOUTH TRAINING",
                        3 to "STAGE 4: ADULTHOOD CALLING"
                    )
                    stageTitles.forEach { (stageIdx, heading) ->
                        Text(heading, style = MaterialTheme.typography.titleSmall, color = BurnishedGold)
                        val options = BannerlordRpgCatalog.creationStages.filter { it.stageIndex == stageIdx }
                        options.forEach { stage ->
                            val selected = stageSelections[stageIdx] == stage.id
                            val bonusSummary = buildString {
                                append(stage.attrBonuses.entries.joinToString(", ") { "+${it.value} ${it.key.code}" })
                                if (stage.focusBonuses.isNotEmpty()) {
                                    append("  •  ")
                                    append(stage.focusBonuses.entries.joinToString(", ") { "+${it.value} ${it.key.title} Focus" })
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        SoundManager.playUiClick()
                                        stageSelections[stageIdx] = stage.id
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) WornLeather else SmokedBronze,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) BurnishedGold else IronBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stage.title, style = MaterialTheme.typography.titleMedium, color = PaleGold, modifier = Modifier.weight(1f))
                                        if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                                    }
                                    Text(stage.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                    Text(bonusSummary, style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
