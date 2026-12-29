package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SoundManager
import com.example.data.BannerlordRpgCatalog
import com.example.model.*
import com.example.ui.components.GameActionButton
import com.example.ui.components.GameButtonStyle
import com.example.ui.components.GameStatBar
import com.example.ui.components.GameStepIndicator
import com.example.ui.components.GameTextInput
import com.example.ui.components.GildedDivider
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.WarPanelCard
import com.example.ui.components.toTitleSentenceCase
import com.example.ui.theme.*

private data class RealmRatings(
    val shortLabel: String,
    val infantry: Int,
    val cavalry: Int,
    val archery: Int,
    val economy: Int
)

private fun ratingsFor(culture: CultureId): RealmRatings = when (culture) {
    CultureId.EMPIRE -> RealmRatings("Empire", 5, 3, 3, 4)
    CultureId.VLANDIR -> RealmRatings("Vlandia", 3, 5, 3, 3)
    CultureId.STYRGJA -> RealmRatings("Sturgia", 5, 2, 3, 3)
    CultureId.KHUZAAR -> RealmRatings("Khuzait", 2, 5, 5, 3)
    CultureId.ASARAI -> RealmRatings("Aserai", 3, 4, 3, 5)
    CultureId.BATTANIA -> RealmRatings("Battania", 4, 2, 5, 3)
}

private fun iconForBackground(bg: HeroBackground): ImageVector = when (bg) {
    HeroBackground.NOBLE_SQUIRE -> Icons.Default.Shield
    HeroBackground.MERCHANT_CARAVANER -> Icons.Default.Storefront
    HeroBackground.STEPPE_OUTRIDER -> Icons.Default.DirectionsRun
    HeroBackground.SIEGE_ENGINEER -> Icons.Default.Build
}

private fun tagForBackground(bg: HeroBackground): String = when (bg) {
    HeroBackground.NOBLE_SQUIRE -> "Heavy Mail"
    HeroBackground.MERCHANT_CARAVANER -> "High Gold"
    HeroBackground.STEPPE_OUTRIDER -> "Swift Mount"
    HeroBackground.SIEGE_ENGINEER -> "Siege Craft"
}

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
    var step by remember { mutableIntStateOf(0) }
    var destinySubStage by remember { mutableIntStateOf(0) }
    var heroName by remember { mutableStateOf("Alden") }
    var isFemale by remember { mutableStateOf(false) }
    var startingAge by remember { mutableIntStateOf(22) }
    var skipTutorial by remember { mutableStateOf(false) }
    var selectedCulture by remember { mutableStateOf(CultureId.VLANDIR) }
    var selectedBackground by remember { mutableStateOf(HeroBackground.NOBLE_SQUIRE) }
    var selectedSigil by remember { mutableStateOf(BannerSigil.CROWN) }
    var selectedColor by remember { mutableStateOf(0xFFB23A36L) }

    val stageSelections = remember {
        mutableStateMapOf(
            0 to "fam_retainers",
            1 to "child_attention",
            2 to "youth_squire",
            3 to "adult_commander"
        )
    }

    BackHandler {
        SoundManager.playUiClick()
        if (step == 3 && destinySubStage > 0) {
            destinySubStage--
        } else if (step > 0) {
            step--
        } else {
            onBack()
        }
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

    val cultureAccent = Color(selectedCulture.colorHex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        // Subtle faction-tinted atmospheric low-poly backdrop
        LowPolySceneBanner(
            scene = LowPolyScene.CAMPAIGN_HERO,
            contentDescription = "Low-poly valley backdrop",
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianNight.copy(alpha = 0.88f),
                            ObsidianNight.copy(alpha = 0.84f),
                            ObsidianNight.copy(alpha = 0.94f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(cultureAccent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(320f, 220f),
                        radius = 900f
                    )
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF161310).copy(alpha = 0.95f))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                SoundManager.playUiClick()
                                if (step > 0) step-- else onBack()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PaleGold)
                        }
                        Text(
                            text = "Campaign forge",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = CinzelFamily,
                                letterSpacing = 1.6.sp
                            ),
                            color = PaleGold,
                            modifier = Modifier.weight(1f)
                        )
                        // Live small banner preview badge in header
                        HeraldicBannerIcon(
                            sigil = selectedSigil,
                            bannerColorHex = selectedColor,
                            size = 32.dp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    GameStepIndicator(
                        steps = listOf("Realm", "Origin", "Banner", "Destiny"),
                        currentStep = step,
                        onStepSelected = { target ->
                            SoundManager.playUiClick()
                            step = target
                        }
                    )
                }
            },
            bottomBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF15120F).copy(alpha = 0.96f))
                        .border(1.dp, IronBorder.copy(alpha = 0.6f))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        GameActionButton(
                            text = "Back",
                            onClick = {
                                SoundManager.playUiClick()
                                if (step == 3 && destinySubStage > 0) destinySubStage-- else step--
                            },
                            style = GameButtonStyle.SECONDARY_IRON,
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                    val isFinalAction = step == 3 && destinySubStage == 3
                    GameActionButton(
                        text = when {
                            isFinalAction -> "Embark"
                            step == 3 -> "Next Stage"
                            else -> "Continue"
                        },
                        onClick = {
                            SoundManager.playUiClick()
                            when {
                                step < 3 -> step++
                                destinySubStage < 3 -> destinySubStage++
                                else -> {
                                    SoundManager.playWarHorn()
                                    onConfirmCreate(
                                        heroName.ifBlank { "Alden" },
                                        selectedCulture,
                                        selectedBackground,
                                        selectedSigil,
                                        selectedColor,
                                        chosenStageIds,
                                        startingAge,
                                        isFemale,
                                        skipTutorial
                                    )
                                }
                            }
                        },
                        style = GameButtonStyle.PRIMARY_GOLD,
                        leadingIcon = if (isFinalAction) Icons.Default.Shield else Icons.AutoMirrored.Filled.ArrowForward,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag(if (step < 3) "creation_next_button" else "start_campaign_button")
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val dir = if (targetState >= initialState) 1 else -1
                        (fadeIn(tween(180)) + slideInHorizontally(tween(200)) { dir * it / 5 }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -dir * it / 5 })
                    },
                    label = "creation_step",
                    modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)
                ) { activeStep ->
                    when (activeStep) {
                        0 -> RealmSelectionStep(
                            selectedCulture = selectedCulture,
                            isFemale = isFemale,
                            onSelectCulture = { c ->
                                SoundManager.playUiClick()
                                selectedCulture = c
                                selectedColor = c.colorHex
                                selectedSigil = c.sigil
                            }
                        )
                        1 -> OriginSelectionStep(
                            selectedBackground = selectedBackground,
                            onSelectBackground = { bg ->
                                SoundManager.playUiClick()
                                selectedBackground = bg
                            }
                        )
                        2 -> BannerAndIdentityStep(
                            heroName = heroName,
                            onHeroNameChange = { heroName = it },
                            isFemale = isFemale,
                            onFemaleChange = { SoundManager.playUiClick(); isFemale = it },
                            startingAge = startingAge,
                            onAgeChange = { startingAge = it.coerceIn(18, 40) },
                            skipTutorial = skipTutorial,
                            onSkipTutorialChange = { SoundManager.playUiClick(); skipTutorial = it },
                            selectedCulture = selectedCulture,
                            selectedSigil = selectedSigil,
                            onSelectSigil = { SoundManager.playUiClick(); selectedSigil = it },
                            selectedColor = selectedColor,
                            bannerPalette = bannerPalette,
                            onSelectColor = { SoundManager.playUiClick(); selectedColor = it }
                        )
                        else -> DestinySelectionStep(
                            subStage = destinySubStage,
                            onSubStageChange = { SoundManager.playUiClick(); destinySubStage = it },
                            stageSelections = stageSelections,
                            previewAttrs = previewAttrs,
                            previewFocus = previewFocus,
                            onSelectOption = { stageIdx, id ->
                                SoundManager.playUiClick()
                                stageSelections[stageIdx] = id
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RealmSelectionStep(
    selectedCulture: CultureId,
    isFemale: Boolean,
    onSelectCulture: (CultureId) -> Unit
) {
    val ratings = ratingsFor(selectedCulture)
    val accent = Color(selectedCulture.colorHex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Realm Showcase Card
        WarPanelCard(borderColor = accent, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(96.dp)) {
                    LowPolyPortrait(
                        culture = selectedCulture,
                        isFemale = isFemale,
                        age = 22,
                        contentDescription = selectedCulture.displayName,
                        isProtagonist = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CutCornerShape(6.dp))
                            .border(1.5.dp, accent, CutCornerShape(6.dp))
                    )
                    LowPolyFactionCrest(
                        culture = selectedCulture,
                        sigil = selectedCulture.sigil,
                        bannerColorHex = selectedCulture.colorHex,
                        contentDescription = "${selectedCulture.displayName} crest",
                        modifier = Modifier
                            .size(34.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CutCornerShape(4.dp))
                            .border(1.dp, PaleGold, CutCornerShape(4.dp))
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = selectedCulture.displayName.toTitleSentenceCase(),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = CinzelFamily, letterSpacing = 0.5.sp),
                        color = PaleGold,
                        maxLines = 2
                    )
                    Box(
                        modifier = Modifier
                            .clip(CutCornerShape(3.dp))
                            .background(accent.copy(alpha = 0.24f))
                            .border(1.dp, accent.copy(alpha = 0.75f), CutCornerShape(3.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = selectedCulture.bonusSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmParchment,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GildedDivider(color = accent)
            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                GameStatBar(label = "Infantry", value = ratings.infantry, accentColor = accent)
                GameStatBar(label = "Cavalry", value = ratings.cavalry, accentColor = BurnishedGold)
                GameStatBar(label = "Archery", value = ratings.archery, accentColor = ForestEmerald)
                GameStatBar(label = "Economy", value = ratings.economy, accentColor = FrostCyan)
            }
        }

        Text(
            text = "Choose your allegiance",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = CinzelFamily, letterSpacing = 0.8.sp),
            color = BurnishedGold
        )

        // Tactile Horizontal Realm Tile Selector
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(CultureId.entries) { culture ->
                val active = culture == selectedCulture
                val r = ratingsFor(culture)
                val cColor = Color(culture.colorHex)
                val shape = CutCornerShape(6.dp)
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                if (active) listOf(cColor.copy(alpha = 0.34f), Color(0xFF1F1A15))
                                else listOf(Color(0xFF231E19), Color(0xFF14110E))
                            )
                        )
                        .border(if (active) 2.dp else 1.dp, if (active) PaleGold else IronBorder, shape)
                        .clickable { onSelectCulture(culture) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LowPolyFactionCrest(
                        culture = culture,
                        sigil = culture.sigil,
                        bannerColorHex = culture.colorHex,
                        contentDescription = r.shortLabel,
                        modifier = Modifier.size(50.dp)
                    )
                    Text(
                        text = r.shortLabel.toTitleSentenceCase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily, fontSize = 10.sp),
                        color = if (active) PaleGold else AgedScroll,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OriginSelectionStep(
    selectedBackground: HeroBackground,
    onSelectBackground: (HeroBackground) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Starting wargear archetype",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = CinzelFamily, letterSpacing = 0.8.sp),
            color = BurnishedGold
        )

        // 2x2 Tactile Game Archetype Grid
        val rows = HeroBackground.entries.chunked(2)
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { bg ->
                    val selected = bg == selectedBackground
                    val shape = CutCornerShape(6.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(
                                Brush.verticalGradient(
                                    if (selected) listOf(Color(0xFF3E3122), Color(0xFF1F1913))
                                    else listOf(Color(0xFF231E19), Color(0xFF15120F))
                                )
                            )
                            .border(if (selected) 2.dp else 1.dp, if (selected) BurnishedGold else IronBorder, shape)
                            .clickable { onSelectBackground(bg) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CutCornerShape(4.dp))
                                    .background(if (selected) BurnishedGold else Color(0xFF120F0C))
                                    .border(1.dp, if (selected) PaleGold else IronBorder, CutCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconForBackground(bg),
                                    contentDescription = bg.title,
                                    tint = if (selected) ObsidianNight else PaleGold,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(CutCornerShape(3.dp))
                                    .background(Color(0xFF120F0C))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Icon(Icons.Default.Paid, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(13.dp))
                                Text("${bg.startingGold}", style = MaterialTheme.typography.labelSmall, color = PaleGold, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            text = bg.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = CinzelFamily),
                            color = if (selected) PaleGold else WarmParchment,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                        Text(
                            text = tagForBackground(bg).toTitleSentenceCase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.4.sp),
                            color = if (selected) BurnishedGold else AshGrey
                        )
                    }
                }
            }
        }

        // Focused Selected Archetype Dossier
        WarPanelCard(borderColor = BurnishedGold, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(iconForBackground(selectedBackground), contentDescription = null, tint = PaleGold, modifier = Modifier.size(24.dp))
                Text(
                    text = selectedBackground.title.toTitleSentenceCase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily),
                    color = PaleGold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${selectedBackground.startingGold} denars",
                    style = MaterialTheme.typography.labelMedium,
                    color = BurnishedGold,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(selectedBackground.description, style = MaterialTheme.typography.bodyMedium, color = WarmParchment)
        }
    }
}

@Composable
private fun BannerAndIdentityStep(
    heroName: String,
    onHeroNameChange: (String) -> Unit,
    isFemale: Boolean,
    onFemaleChange: (Boolean) -> Unit,
    startingAge: Int,
    onAgeChange: (Int) -> Unit,
    skipTutorial: Boolean,
    onSkipTutorialChange: (Boolean) -> Unit,
    selectedCulture: CultureId,
    selectedSigil: BannerSigil,
    onSelectSigil: (BannerSigil) -> Unit,
    selectedColor: Long,
    bannerPalette: List<Long>,
    onSelectColor: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Identity & Shield Studio
        WarPanelCard(borderColor = BurnishedGold, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LowPolyPortrait(
                    culture = selectedCulture,
                    isFemale = isFemale,
                    age = startingAge,
                    bannerColorHex = selectedColor,
                    contentDescription = "Warchief portrait",
                    isProtagonist = true,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CutCornerShape(6.dp))
                        .border(1.5.dp, Color(selectedColor), CutCornerShape(6.dp))
                )
                LowPolyFactionCrest(
                    culture = selectedCulture,
                    sigil = selectedSigil,
                    bannerColorHex = selectedColor,
                    isPlayerKingdom = true,
                    contentDescription = "Banner Preview",
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CutCornerShape(6.dp))
                        .border(1.5.dp, PaleGold.copy(alpha = 0.8f), CutCornerShape(6.dp))
                )
                GameTextInput(
                    value = heroName,
                    onValueChange = onHeroNameChange,
                    label = "Warchief name",
                    modifier = Modifier.weight(1f),
                    inputModifier = Modifier.testTag("hero_name_input")
                )
            }

            Spacer(Modifier.height(12.dp))

            // Tactile Gender Segmented Toggle + Sculpted Age Stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gender toggle pair
                Row(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .clip(CutCornerShape(5.dp))
                        .background(Color(0xFF120F0D))
                        .border(1.dp, IronBorder, CutCornerShape(5.dp))
                ) {
                    listOf(false to "Warchief", true to "Lady").forEach { (fem, label) ->
                        val active = isFemale == fem
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(if (active) BurnishedGold else Color.Transparent)
                                .clickable { onFemaleChange(fem) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label.toTitleSentenceCase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily, fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (active) ObsidianNight else AgedScroll
                            )
                        }
                    }
                }

                // Age Stepper (pure game control, zero web Slider)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CutCornerShape(5.dp))
                        .background(Color(0xFF120F0D))
                        .border(1.dp, IronBorder, CutCornerShape(5.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { SoundManager.playUiClick(); onAgeChange(startingAge - 1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease Age", tint = PaleGold, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "$startingAge YRS",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = CinzelFamily),
                        color = PaleGold,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { SoundManager.playUiClick(); onAgeChange(startingAge + 1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase Age", tint = PaleGold, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Heraldry Sigil & Field Color Forge
        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Heraldic sigil  •  ${selectedSigil.label.lowercase()}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily, letterSpacing = 0.5.sp),
                color = BurnishedGold
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BannerSigil.entries.forEach { sigil ->
                    val active = sigil == selectedSigil
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(CutCornerShape(5.dp))
                            .background(if (active) WornLeather else Color(0xFF120F0D))
                            .border(if (active) 2.dp else 1.dp, if (active) PaleGold else IronBorder, CutCornerShape(5.dp))
                            .clickable { onSelectSigil(sigil) },
                        contentAlignment = Alignment.Center
                    ) {
                        HeraldicBannerIcon(sigil = sigil, bannerColorHex = selectedColor, size = 30.dp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                bannerPalette.forEach { hex ->
                    val active = hex == selectedColor
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable { onSelectColor(hex) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (active) 36.dp else 30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (active) 2.5.dp else 1.dp, if (active) PaleGold else IronBorder, CircleShape)
                        )
                    }
                }
            }
        }

        // Compact Prologue Skip Toggle Badge (replaces web Switch)
        val toggleShape = CutCornerShape(5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(toggleShape)
                .background(if (skipTutorial) Color(0xFF2F281C) else Color(0xFF1A1612))
                .border(1.2.dp, if (skipTutorial) BurnishedGold else IronBorder, toggleShape)
                .clickable { onSkipTutorialChange(!skipTutorial) }
                .testTag("skip_tutorial_toggle")
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Skip prologue drills",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = CinzelFamily),
                    color = PaleGold,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Jump straight to hunting Radagos (+150g, +15 Fame)",
                    style = MaterialTheme.typography.bodySmall,
                    color = AgedScroll
                )
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CutCornerShape(3.dp))
                    .background(if (skipTutorial) BurnishedGold else Color(0xFF100E0C))
                    .border(1.2.dp, if (skipTutorial) PaleGold else IronBorder, CutCornerShape(3.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (skipTutorial) {
                    Icon(Icons.Default.Check, contentDescription = "Enabled", tint = ObsidianNight, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DestinySelectionStep(
    subStage: Int,
    onSubStageChange: (Int) -> Unit,
    stageSelections: Map<Int, String>,
    previewAttrs: Map<BannerAttribute, Int>,
    previewFocus: Map<BannerSkill, Int>,
    onSelectOption: (Int, String) -> Unit
) {
    val stageLabels = listOf("Family", "Child", "Youth", "Calling")
    val stageHeadings = listOf(
        "Family origin",
        "Early childhood",
        "Youth training",
        "Adulthood calling"
    )
    val options = BannerlordRpgCatalog.creationStages.filter { it.stageIndex == subStage }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Live Character Attributes Strip
        WarPanelCard(borderColor = BurnishedGold, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BannerAttribute.entries.forEach { attr ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(attr.code, style = MaterialTheme.typography.labelSmall, color = AgedScroll, fontSize = 10.sp)
                        Text(
                            "${previewAttrs[attr] ?: 2}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily),
                            color = PaleGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (previewFocus.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = previewFocus.entries.joinToString("  •  ") { "${it.key.title} +${it.value}" },
                    style = MaterialTheme.typography.labelSmall,
                    color = ForestEmerald,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Crisp 4-Tab Upbringing Selector (one stage per screen, zero giant scroll form)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            stageLabels.forEachIndexed { idx, label ->
                val active = idx == subStage
                val shape = CutCornerShape(4.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(shape)
                        .background(if (active) BurnishedGold else Color(0xFF1A1612))
                        .border(1.dp, if (active) PaleGold else IronBorder, shape)
                        .clickable { onSubStageChange(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label.toTitleSentenceCase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily, fontSize = 10.sp),
                        color = if (active) ObsidianNight else AgedScroll,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Text(
            text = stageHeadings[subStage],
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = CinzelFamily, letterSpacing = 1.4.sp),
            color = BurnishedGold,
            textAlign = TextAlign.Start
        )

        options.forEach { stage ->
            val selected = stageSelections[subStage] == stage.id
            val bonusSummary = buildString {
                append(stage.attrBonuses.entries.joinToString("  •  ") { "+${it.value} ${it.key.code}" })
                if (stage.focusBonuses.isNotEmpty()) {
                    append("  |  ")
                    append(stage.focusBonuses.entries.joinToString("  •  ") { "+${it.value} ${it.key.title}" })
                }
            }
            WarPanelCard(
                borderColor = if (selected) BurnishedGold else IronBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectOption(subStage, stage.id) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stage.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily),
                        color = if (selected) PaleGold else WarmParchment,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CutCornerShape(3.dp))
                                .background(BurnishedGold),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = ObsidianNight, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(stage.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                Spacer(Modifier.height(6.dp))
                Text(bonusSummary, style = MaterialTheme.typography.labelSmall, color = FrostCyan, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
