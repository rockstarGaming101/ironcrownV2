package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.SoundManager
import com.example.data.local.CampaignSaveEntity
import com.example.model.BannerSigil
import com.example.model.CultureId
import com.example.model.HeroBackground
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

@Composable
fun TitleScreen(
    savedCampaigns: List<CampaignSaveEntity>,
    onNewCampaign: () -> Unit,
    onLoadCampaign: (String) -> Unit,
    onDeleteCampaign: (String) -> Unit
) {
    var showSavesDialog by remember { mutableStateOf(false) }
    val latestSave = savedCampaigns.firstOrNull()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        val isLandscape = maxWidth > maxHeight

        // Full-bleed pure HD painted key art spanning 100% of screen
        LowPolySceneBanner(
            scene = LowPolyScene.CAMPAIGN_HERO,
            contentDescription = "Mounted knight with crimson banner overlooking sunlit river valley fortress",
            modifier = Modifier.fillMaxSize()
        )

        // Asymmetric cinematic scrim: leaves the knight, sunlit valley & castle crisp and bright
        if (isLandscape) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.42f to Color.Transparent,
                            0.62f to ObsidianNight.copy(alpha = 0.42f),
                            0.82f to ObsidianNight.copy(alpha = 0.80f),
                            1.0f to ObsidianNight.copy(alpha = 0.94f)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianNight.copy(alpha = 0.25f),
                            0.25f to Color.Transparent,
                            0.80f to Color.Transparent,
                            1.0f to ObsidianNight.copy(alpha = 0.65f)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 30.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left side stays open to showcase the HD painted knight & valley castle
                Spacer(modifier = Modifier.weight(0.54f))

                // Right floating AAA title crest & launch dock
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .widthIn(max = 356.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TitleEmblemLockup(compact = true)
                    Spacer(Modifier.height(2.dp))
                    TitleActionDock(
                        latestSave = latestSave,
                        saveCount = savedCampaigns.size,
                        onContinue = { saveId ->
                            SoundManager.playUiClick()
                            onLoadCampaign(saveId)
                        },
                        onNewCampaign = {
                            SoundManager.playUiClick()
                            onNewCampaign()
                        },
                        onOpenSaves = {
                            SoundManager.playUiClick()
                            showSavesDialog = true
                        }
                    )
                    Text(
                        text = "Realms of calradia",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = CinzelFamily,
                            letterSpacing = 2.4.sp,
                            fontSize = 10.sp
                        ),
                        color = AgedScroll.copy(alpha = 0.78f)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianNight.copy(alpha = 0.56f),
                            0.28f to Color.Transparent,
                            0.58f to ObsidianNight.copy(alpha = 0.22f),
                            0.82f to ObsidianNight.copy(alpha = 0.80f),
                            1.0f to ObsidianNight.copy(alpha = 0.96f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TitleEmblemLockup(compact = false)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TitleActionDock(
                        latestSave = latestSave,
                        saveCount = savedCampaigns.size,
                        onContinue = { saveId ->
                            SoundManager.playUiClick()
                            onLoadCampaign(saveId)
                        },
                        onNewCampaign = {
                            SoundManager.playUiClick()
                            onNewCampaign()
                        },
                        onOpenSaves = {
                            SoundManager.playUiClick()
                            showSavesDialog = true
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Realms of calradia",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = CinzelFamily,
                            letterSpacing = 2.4.sp,
                            fontSize = 10.sp
                        ),
                        color = AgedScroll.copy(alpha = 0.78f)
                    )
                }
            }
        }

        if (showSavesDialog) {
            SavedChroniclesDialog(
                savedCampaigns = savedCampaigns,
                onDismiss = { showSavesDialog = false },
                onLoad = { saveId ->
                    SoundManager.playUiClick()
                    showSavesDialog = false
                    onLoadCampaign(saveId)
                },
                onDelete = { saveId ->
                    SoundManager.playUiClick()
                    onDeleteCampaign(saveId)
                }
            )
        }
    }
}

@Composable
private fun TitleEmblemLockup(compact: Boolean) {
    val logoSize = if (compact) 92.dp else 112.dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(logoSize + 10.dp)
                .background(
                    Brush.radialGradient(
                        0.0f to BurnishedGold.copy(alpha = 0.28f),
                        0.72f to BurnishedGold.copy(alpha = 0.14f),
                        1.0f to Color.Transparent
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(logoSize)
                    .clip(CircleShape)
                    .background(Color(0xFF0D0F14))
                    .border(2.2.dp, BurnishedGold, CircleShape)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .border(1.dp, PaleGold.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = HdAssetRegistry.gameLogoRes),
                    contentDescription = "Ironcrown Royal Emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
        Text(
            text = "Ironcrown",
            style = (if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayLarge).copy(
                fontFamily = CinzelFamily,
                letterSpacing = 2.sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.92f),
                    offset = Offset(0f, 4f),
                    blurRadius = 14f
                )
            ),
            color = PaleGold,
            textAlign = TextAlign.Center
        )
        GildedDivider(modifier = Modifier.width(if (compact) 210.dp else 250.dp))
        Text(
            text = "Conquest  •  trade  •  warfare",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = CinzelFamily,
                letterSpacing = 1.0.sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.95f),
                    offset = Offset(0f, 2f),
                    blurRadius = 8f
                )
            ),
            color = WarmParchment,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TitleActionDock(
    latestSave: CampaignSaveEntity?,
    saveCount: Int,
    onContinue: (String) -> Unit,
    onNewCampaign: () -> Unit,
    onOpenSaves: () -> Unit
) {
    if (latestSave != null) {
        // Quick resume badge for most recent chronicle
        WarPanelCard(
            borderColor = BurnishedGold.copy(alpha = 0.85f),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onContinue(latestSave.saveId) }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = PaleGold,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = latestSave.campaignName.toTitleSentenceCase(),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily),
                        color = PaleGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Day ${latestSave.day}  •  ${latestSave.partyCount} Troops  •  ${latestSave.gold}g",
                        style = MaterialTheme.typography.labelSmall,
                        color = AgedScroll,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Continue",
                    tint = ForestEmerald,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        GameActionButton(
            text = "Continue Campaign",
            onClick = { onContinue(latestSave.saveId) },
            style = GameButtonStyle.PRIMARY_GOLD,
            leadingIcon = Icons.Default.PlayArrow,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GameActionButton(
                text = "New Campaign",
                onClick = onNewCampaign,
                style = GameButtonStyle.SECONDARY_IRON,
                leadingIcon = Icons.Default.Add,
                modifier = Modifier
                    .weight(1.15f)
                    .testTag("new_campaign_button")
            )
            GameActionButton(
                text = "Saves ($saveCount)",
                onClick = onOpenSaves,
                style = GameButtonStyle.SECONDARY_IRON,
                leadingIcon = Icons.Default.FolderOpen,
                modifier = Modifier.weight(0.85f)
            )
        }
    } else {
        GameActionButton(
            text = "New Campaign",
            onClick = onNewCampaign,
            style = GameButtonStyle.PRIMARY_GOLD,
            leadingIcon = Icons.Default.Add,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_campaign_button")
        )
    }
}

@Composable
private fun SavedChroniclesDialog(
    savedCampaigns: List<CampaignSaveEntity>,
    onDismiss: () -> Unit,
    onLoad: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WarPanelCard(
            borderColor = BurnishedGold,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 520.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Saved chronicles",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = CinzelFamily, letterSpacing = 0.8.sp),
                    color = PaleGold
                )
                IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = AgedScroll)
                }
            }
            GildedDivider()
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(savedCampaigns, key = { it.saveId }) { save ->
                    val rowShape = CutCornerShape(5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(Color(0xFF14110E))
                            .border(1.dp, IronBorder, rowShape)
                            .clickable { onLoad(save.saveId) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = save.campaignName,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily),
                                color = PaleGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${save.cultureName}  •  Day ${save.day}  •  Tier ${save.clanTier}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AgedScroll
                            )
                            Text(
                                text = "${save.partyCount} Troops  •  ${save.gold} Denars",
                                style = MaterialTheme.typography.labelSmall,
                                color = BurnishedGold
                            )
                        }
                        IconButton(
                            onClick = { onLoad(save.saveId) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume Campaign", tint = ForestEmerald)
                        }
                        IconButton(
                            onClick = { onDelete(save.saveId) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Save", tint = CrimsonBanner)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CharacterCreationScreen(
    onBack: () -> Unit,
    onConfirmCreate: (String, CultureId, HeroBackground, BannerSigil, Long) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var heroName by remember { mutableStateOf("Alden") }
    var selectedCulture by remember { mutableStateOf(CultureId.VLANDIR) }
    var selectedBackground by remember { mutableStateOf(HeroBackground.NOBLE_SQUIRE) }
    var selectedSigil by remember { mutableStateOf(BannerSigil.CROWN) }
    var selectedColor by remember { mutableStateOf(0xFFB23A36L) }

    BackHandler {
        if (step > 0) step-- else onBack()
    }

    val bannerPalette = listOf(
        0xFFB23A36L, 0xFF7B4E93L, 0xFF3E6F9EL,
        0xFF3E7D54L, 0xFFC29B48L, 0xFF2B8C82L, 0xFF423A32L
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(selectedCulture.colorHex).copy(alpha = 0.24f), ObsidianNight),
                    center = Offset(500f, 180f),
                    radius = 1200f
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ForgedIron.copy(alpha = 0.90f))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                            "Forge warchief",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = CinzelFamily, letterSpacing = 1.6.sp),
                            color = PaleGold
                        )
                    }
                    GameStepIndicator(
                        steps = listOf("Realm", "Origin", "Banner", "Oath"),
                        currentStep = step,
                        onStepSelected = { step = it }
                    )
                }
            },
            bottomBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ForgedIron.copy(alpha = 0.94f))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (step > 0) {
                        GameActionButton(
                            text = "Back",
                            onClick = { SoundManager.playUiClick(); step-- },
                            style = GameButtonStyle.SECONDARY_IRON,
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                    GameActionButton(
                        text = if (step < 3) "Next" else "Embark",
                        onClick = {
                            SoundManager.playUiClick()
                            if (step < 3) step++
                            else onConfirmCreate(heroName.ifBlank { "Alden" }, selectedCulture, selectedBackground, selectedSigil, selectedColor)
                        },
                        style = GameButtonStyle.PRIMARY_GOLD,
                        modifier = Modifier
                            .weight(1.35f)
                            .testTag(if (step < 3) "creation_next_button" else "start_campaign_button")
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                when (step) {
                    0 -> {
                        WarPanelCard(borderColor = Color(selectedCulture.colorHex), modifier = Modifier.fillMaxWidth()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                LowPolyPortrait(
                                    culture = selectedCulture,
                                    age = 22,
                                    isProtagonist = true,
                                    modifier = Modifier.size(84.dp).clip(CutCornerShape(6.dp))
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(selectedCulture.displayName.toTitleSentenceCase(), style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily), color = PaleGold)
                                    Text(selectedCulture.bonusSummary, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            GameStatBar("Infantry", 4, accentColor = Color(selectedCulture.colorHex))
                            Spacer(Modifier.height(4.dp))
                            GameStatBar("Cavalry", if (selectedCulture == CultureId.VLANDIR || selectedCulture == CultureId.KHUZAAR) 5 else 3, accentColor = BurnishedGold)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CultureId.entries) { culture ->
                                val active = culture == selectedCulture
                                val shape = CutCornerShape(6.dp)
                                Column(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .clip(shape)
                                        .background(if (active) WornLeather else ForgedIron)
                                        .border(if (active) 2.dp else 1.dp, if (active) BurnishedGold else IronBorder, shape)
                                        .clickable {
                                            SoundManager.playUiClick()
                                            selectedCulture = culture
                                            selectedColor = culture.colorHex
                                        }
                                        .padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    LowPolyFactionCrest(culture = culture, modifier = Modifier.size(44.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text(culture.name, style = MaterialTheme.typography.labelSmall, color = if (active) PaleGold else AgedScroll, maxLines = 1)
                                }
                            }
                        }
                    }
                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HeroBackground.entries.forEach { bg ->
                                val selected = bg == selectedBackground
                                WarPanelCard(
                                    borderColor = if (selected) BurnishedGold else IronBorder,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        SoundManager.playUiClick()
                                        selectedBackground = bg
                                    }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(bg.title, style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily), color = PaleGold)
                                        Text("${bg.startingGold}g", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(bg.description, style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                                }
                            }
                        }
                    }
                    2 -> {
                        WarPanelCard(borderColor = BurnishedGold, modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                LowPolyFactionCrest(
                                    culture = selectedCulture,
                                    sigil = selectedSigil,
                                    bannerColorHex = selectedColor,
                                    isPlayerKingdom = true,
                                    modifier = Modifier.size(112.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                BannerSigil.entries.forEach { sigil ->
                                    val active = sigil == selectedSigil
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(CutCornerShape(4.dp))
                                            .background(if (active) WornLeather else ObsidianNight)
                                            .border(if (active) 2.dp else 1.dp, if (active) BurnishedGold else IronBorder, CutCornerShape(4.dp))
                                            .clickable { SoundManager.playUiClick(); selectedSigil = sigil },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        HeraldicBannerIcon(sigil = sigil, bannerColorHex = selectedColor, size = 28.dp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                bannerPalette.forEach { hex ->
                                    val active = hex == selectedColor
                                    Box(
                                        modifier = Modifier.size(48.dp).clickable { SoundManager.playUiClick(); selectedColor = hex },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .border(if (active) 3.dp else 1.dp, if (active) PaleGold else IronBorder, CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        WarPanelCard(borderColor = BurnishedGold, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LowPolyPortrait(
                                    culture = selectedCulture,
                                    age = 22,
                                    isProtagonist = true,
                                    bannerColorHex = selectedColor,
                                    modifier = Modifier.size(72.dp).clip(CutCornerShape(6.dp))
                                )
                                LowPolyFactionCrest(culture = selectedCulture, sigil = selectedSigil, bannerColorHex = selectedColor, isPlayerKingdom = true, modifier = Modifier.size(72.dp))
                            }
                            Spacer(Modifier.height(12.dp))
                            GameTextInput(
                                value = heroName,
                                onValueChange = { heroName = it },
                                label = "Warchief name",
                                inputModifier = Modifier.testTag("hero_name_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("${selectedCulture.displayName}  •  ${selectedBackground.title}  •  ${selectedBackground.startingGold}g", style = MaterialTheme.typography.bodySmall, color = AgedScroll)
                        }
                    }
                }
            }
        }
    }
}
