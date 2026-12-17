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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.SoundManager
import com.example.data.local.CampaignSaveEntity
import com.example.model.BannerSigil
import com.example.model.CultureId
import com.example.model.HeroBackground
import com.example.ui.components.HeraldicBannerIcon
import com.example.ui.components.WarPanelCard
import com.example.ui.theme.*

@Composable
fun TitleScreen(
    savedCampaigns: List<CampaignSaveEntity>,
    onNewCampaign: () -> Unit,
    onLoadCampaign: (String) -> Unit,
    onDeleteCampaign: (String) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        val isLandscape = maxWidth > maxHeight

        // Atmospheric Hero Artwork
        Image(
            painter = painterResource(id = R.drawable.img_campaign_hero_1796779682601),
            contentDescription = "Medieval warlord overlooking Calradia",
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (isLandscape) 0.85f else 0.45f),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianNight.copy(alpha = 0.35f),
                            ObsidianNight.copy(alpha = 0.72f),
                            ObsidianNight.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "IRONCROWN",
                        style = MaterialTheme.typography.displayLarge,
                        color = PaleGold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Sandbox Conquest, Dynamic Trade & 3D Tactical Warfare",
                        style = MaterialTheme.typography.bodyLarge,
                        color = WarmParchment.copy(alpha = 0.92f)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onNewCampaign,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("new_campaign_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BurnishedGold,
                            contentColor = ObsidianNight
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("NEW SANDBOX CAMPAIGN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "SAVED CHRONICLES",
                        style = MaterialTheme.typography.titleLarge,
                        color = BurnishedGold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (savedCampaigns.isEmpty()) {
                        WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = AgedScroll, modifier = Modifier.size(28.dp))
                                Column {
                                    Text("No Saved Chronicles Yet", style = MaterialTheme.typography.titleMedium, color = WarmParchment)
                                    Text(
                                        "Forge your banner and conquer Calradia. Your campaigns save automatically on-device.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AgedScroll
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(savedCampaigns, key = { it.saveId }) { save ->
                                WarPanelCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onLoadCampaign(save.saveId) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = save.campaignName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = PaleGold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${save.cultureName}  •  Day ${save.day}  •  Clan Tier ${save.clanTier}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AgedScroll
                                            )
                                            Text(
                                                text = "${save.partyCount} Troops  •  ${save.gold} Denars",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = BurnishedGold
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                SoundManager.playUiClick()
                                                onLoadCampaign(save.saveId)
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume Campaign", tint = ForestEmerald)
                                        }
                                        IconButton(
                                            onClick = {
                                                SoundManager.playUiClick()
                                                onDeleteCampaign(save.saveId)
                                            },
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
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .widthIn(max = 640.dp)
                    .align(Alignment.Center)
            ) {
                Spacer(modifier = Modifier.height(100.dp))

                Text(
                    text = "IRONCROWN",
                    style = MaterialTheme.typography.displayLarge,
                    color = PaleGold
                )
                Text(
                    text = "Sandbox Conquest, Dynamic Trade & 3D Tactical Warfare",
                    style = MaterialTheme.typography.bodyLarge,
                    color = WarmParchment.copy(alpha = 0.9f)
                )

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onNewCampaign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("new_campaign_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BurnishedGold,
                        contentColor = ObsidianNight
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("NEW SANDBOX CAMPAIGN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "SAVED CHRONICLES",
                    style = MaterialTheme.typography.titleLarge,
                    color = BurnishedGold
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (savedCampaigns.isEmpty()) {
                    WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = AgedScroll, modifier = Modifier.size(28.dp))
                            Column {
                                Text("No Saved Chronicles Yet", style = MaterialTheme.typography.titleMedium, color = WarmParchment)
                                Text(
                                    "Forge your banner and conquer Calradia. Your campaigns save automatically on-device.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AgedScroll
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(savedCampaigns, key = { it.saveId }) { save ->
                            WarPanelCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onLoadCampaign(save.saveId) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = save.campaignName,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = PaleGold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${save.cultureName}  •  Day ${save.day}  •  Clan Tier ${save.clanTier}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = AgedScroll
                                        )
                                        Text(
                                            text = "${save.partyCount} Troops  •  ${save.gold} Denars",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = BurnishedGold
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            SoundManager.playUiClick()
                                            onLoadCampaign(save.saveId)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume Campaign", tint = ForestEmerald)
                                    }
                                    IconButton(
                                        onClick = {
                                            SoundManager.playUiClick()
                                            onDeleteCampaign(save.saveId)
                                        },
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
        }
    }
}

@Composable
fun CharacterCreationScreen(
    onBack: () -> Unit,
    onConfirmCreate: (String, CultureId, HeroBackground, BannerSigil, Long) -> Unit
) {
    BackHandler(onBack = onBack)

    var heroName by remember { mutableStateOf("Alden") }
    var selectedCulture by remember { mutableStateOf(CultureId.VLANDIR) }
    var selectedBackground by remember { mutableStateOf(HeroBackground.NOBLE_SQUIRE) }
    var selectedSigil by remember { mutableStateOf(BannerSigil.CROWN) }
    var selectedColor by remember { mutableStateOf(0xFFB23A36L) }

    val bannerPalette = listOf(
        0xFFB23A36L, 0xFF7B4E93L, 0xFF3E6F9EL,
        0xFF3E7D54L, 0xFFC29B48L, 0xFF2B8C82L, 0xFF423A32L
    )

    Scaffold(
        containerColor = ObsidianNight,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = WarmParchment)
                }
                Text("FORGE YOUR WARLORD", style = MaterialTheme.typography.headlineMedium, color = PaleGold)
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgedIron)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Button(
                    onClick = { onConfirmCreate(heroName, selectedCulture, selectedBackground, selectedSigil, selectedColor) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("start_campaign_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("EMBARK TO CALRADIA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Identity & Banner Preview
            WarPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HeraldicBannerIcon(sigil = selectedSigil, bannerColorHex = selectedColor, size = 62.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = heroName,
                            onValueChange = { if (it.length <= 20) heroName = it },
                            label = { Text("Warlord Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hero_name_input")
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Banner Sigil & Field Color", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BannerSigil.entries) { sigil ->
                        val active = sigil == selectedSigil
                        FilterChip(
                            selected = active,
                            onClick = {
                                SoundManager.playUiClick()
                                selectedSigil = sigil
                            },
                            label = { Text(sigil.label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    bannerPalette.forEach { hex ->
                        val active = hex == selectedColor
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (active) 3.dp else 1.dp, if (active) PaleGold else IronBorder, CircleShape)
                                .clickable {
                                    SoundManager.playUiClick()
                                    selectedColor = hex
                                }
                        )
                    }
                }
            }

            // Culture Selection
            Text("SELECT REALM CULTURE", style = MaterialTheme.typography.titleLarge, color = BurnishedGold)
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
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(culture.colorHex))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(culture.displayName, style = MaterialTheme.typography.titleMedium, color = PaleGold)
                            Text(culture.bonusSummary, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                        }
                    }
                }
            }

            // Background Selection
            Text("SELECT EARLY LIFE", style = MaterialTheme.typography.titleLarge, color = BurnishedGold)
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
                        Spacer(Modifier.height(2.dp))
                        Text(bg.description, style = MaterialTheme.typography.bodyMedium, color = AgedScroll)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
