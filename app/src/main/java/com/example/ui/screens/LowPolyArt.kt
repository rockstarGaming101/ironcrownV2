package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.model.BannerSigil
import com.example.model.CultureId
import com.example.model.Faction
import com.example.model.NoblePerson

enum class LowPolyScene {
    CAMPAIGN_HERO,
    SIEGE_ASSAULT,
    TAVERN_HALL,
    TOURNAMENT_ARENA
}

/**
 * Pure HD oil-painted character portrait with collision-free unique face allocation.
 * Named nobles and procedurally generated NPCs receive distinct portraits with zero duplicates.
 */
@Composable
fun LowPolyPortrait(
    culture: CultureId,
    isFemale: Boolean = false,
    age: Int = 30,
    modifier: Modifier = Modifier,
    seed: Int = 0,
    contentDescription: String = culture.displayName,
    bannerColorHex: Long? = null,
    uniqueKey: String? = null,
    isProtagonist: Boolean = false
) {
    val resolvedKey = remember(uniqueKey, contentDescription, culture, isFemale, seed, age) {
        uniqueKey ?: buildString {
            append(contentDescription.trim().ifEmpty { culture.displayName })
            append('|')
            append(culture.name)
            append('|')
            append(if (isFemale) 'F' else 'M')
            append('|')
            append(seed)
        }
    }
    val resId = remember(resolvedKey, culture, isFemale, seed, age, isProtagonist) {
        if (isProtagonist) {
            HdAssetRegistry.resolveProtagonistPortraitResId(
                culture = culture,
                isFemale = isFemale,
                age = age
            )
        } else {
            HdAssetRegistry.resolvePortraitResId(
                uniqueKey = resolvedKey,
                culture = culture,
                isFemale = isFemale,
                seed = seed
            )
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF1A1612))
            .semantics { this.contentDescription = contentDescription }
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Subtle painted vignette framing the portrait inside dark medieval UI cards
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.08f),
                        0.68f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.36f)
                    )
                )
        )
        // Thin heraldic banner-color bottom trim bar indicating faction allegiance
        if (bannerColorHex != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color(bannerColorHex))
            )
        }
    }
}

@Composable
fun LowPolyNoblePortrait(
    noble: NoblePerson,
    modifier: Modifier = Modifier,
    bannerColorHex: Long? = null
) {
    HdAssetRegistry.registerNobleAlias(noble.name, noble.id, noble.isFemale)
    LowPolyPortrait(
        culture = noble.culture,
        isFemale = noble.isFemale,
        age = noble.age,
        modifier = modifier,
        seed = noble.id.hashCode(),
        contentDescription = noble.name,
        bannerColorHex = bannerColorHex,
        uniqueKey = noble.id
    )
}

@Composable
fun LowPolyFactionCrest(
    faction: Faction,
    modifier: Modifier = Modifier
) {
    LowPolyFactionCrest(
        culture = faction.culture,
        sigil = faction.sigil,
        bannerColorHex = faction.colorHex,
        isPlayerKingdom = faction.id == "player_kingdom",
        contentDescription = faction.name,
        modifier = modifier,
        factionId = faction.id
    )
}

/**
 * Pure HD hammered-metal kingdom shield emblem.
 * Uses dedicated sculpted shield artwork for all 8 major kingdoms, or composites the
 * custom player/clan heraldic sigil over the HD gold-filigree shield frame.
 */
@Composable
fun LowPolyFactionCrest(
    culture: CultureId,
    sigil: BannerSigil = culture.sigil,
    bannerColorHex: Long = culture.colorHex,
    isPlayerKingdom: Boolean = false,
    contentDescription: String = culture.displayName,
    modifier: Modifier = Modifier,
    factionId: String? = null
) {
    val exactFactionShield = remember(factionId) {
        HdAssetRegistry.factionShieldResOrNull(factionId)
    }
    val useCustomBanner = isPlayerKingdom ||
        (exactFactionShield == null && (sigil != culture.sigil || bannerColorHex != culture.colorHex))

    Box(
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        if (!useCustomBanner) {
            val shieldRes = exactFactionShield ?: HdAssetRegistry.cultureShieldRes(culture)
            Image(
                painter = painterResource(id = shieldRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val primaryColor = Color(bannerColorHex)
            // Subtle heraldic field wash inside the gold-filigree shield frame
            Box(
                modifier = Modifier
                    .fillMaxSize(0.76f)
                    .clip(CutCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(primaryColor, primaryColor.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.78f))
                        )
                    )
            )
            // Gold filigree blank shield frame subtly color-graded toward the banner tone
            val frameTint = remember(bannerColorHex) {
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            0.94f, 0f, 0f, 0f, primaryColor.red * 28f,
                            0f, 0.94f, 0f, 0f, primaryColor.green * 20f,
                            0f, 0f, 0.94f, 0f, primaryColor.blue * 20f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            Image(
                painter = painterResource(id = HdAssetRegistry.blankCrestFrameRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = frameTint,
                modifier = Modifier.fillMaxSize()
            )
            // Metallic HD sigil centered over the heraldic field
            Image(
                painter = painterResource(id = HdAssetRegistry.sigilRes(sigil)),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(0.54f)
            )
        }
    }
}

/**
 * Pure HD painted 16:9 scene banner artwork replacing all procedural low-poly Canvas banners.
 */
@Composable
fun LowPolySceneBanner(
    scene: LowPolyScene,
    modifier: Modifier = Modifier,
    contentDescription: String = scene.name
) {
    val resId = remember(scene) { HdAssetRegistry.sceneBannerRes(scene) }
    Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .background(Color(0xFF14110E))
            .semantics { this.contentDescription = contentDescription }
    )
}
