package com.example.ui.screens

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.example.R
import com.example.model.CultureId
import com.example.model.Faction
import com.example.model.NoblePerson

class GameSpriteAtlas(resources: Resources) {
    val heroWarlord: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_hero_warlord)
    val cavalryKnight: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_cavalry_knight)
    val horseArcher: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_horse_archer)
    val infantrySpear: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_infantry_spear)
    val archerBow: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_archer_bow)
    val banditRaider: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_bandit_raider)
    val greatswordChamp: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_greatsword_champ)
    val caravanWagon: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_caravan_wagon)
    val townCitadel: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_town_citadel)
    val castleKeep: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_castle_keep)
    val villageCluster: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_village_cluster)
    val forestCluster: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_forest_cluster)

    // HD Noble & Cultural Sprites
    val npcEmpire: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_empire)
    val npcVlandia: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_vlandia)
    val npcSturgia: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_sturgia)
    val npcKhuzait: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_khuzait)
    val npcAserai: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_aserai)
    val npcBattania: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_battania)
    val npcLady: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_lady)
    val npcElder: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_npc_elder)

    // HD Kingdom & Clan Heraldic Crests
    val facEmpire: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_fac_empire)
    val facVlandia: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_fac_vlandia)
    val facSturgia: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_fac_sturgia)
    val facKhuzait: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_fac_khuzait)
    val facAserai: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_fac_aserai)
    val facBattania: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_fac_battania)
    val clanRoyal: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_clan_royal)
    val clanWarband: ImageBitmap = ImageBitmap.imageResource(resources, R.drawable.spr_clan_warband)
}

@Composable
fun rememberGameSpriteAtlas(): GameSpriteAtlas {
    val resources = LocalContext.current.resources
    return remember(resources) { GameSpriteAtlas(resources) }
}

@DrawableRes
fun cultureNpcPortraitRes(culture: CultureId, isFemale: Boolean = false, age: Int = 30): Int {
    if (isFemale && age >= 52) return R.drawable.spr_npc_elder
    if (isFemale) return R.drawable.spr_npc_lady
    return when (culture) {
        CultureId.EMPIRE -> R.drawable.spr_npc_empire
        CultureId.VLANDIR -> R.drawable.spr_npc_vlandia
        CultureId.STYRGJA -> R.drawable.spr_npc_sturgia
        CultureId.KHUZAAR -> R.drawable.spr_npc_khuzait
        CultureId.ASARAI -> R.drawable.spr_npc_aserai
        CultureId.BATTANIA -> R.drawable.spr_npc_battania
    }
}

@DrawableRes
fun noblePortraitRes(noble: NoblePerson): Int =
    cultureNpcPortraitRes(noble.culture, noble.isFemale, noble.age)

@DrawableRes
fun factionCrestRes(culture: CultureId, factionId: String? = null): Int {
    if (factionId == "player_kingdom") return R.drawable.spr_clan_royal
    return when (culture) {
        CultureId.EMPIRE -> R.drawable.spr_fac_empire
        CultureId.VLANDIR -> R.drawable.spr_fac_vlandia
        CultureId.STYRGJA -> R.drawable.spr_fac_sturgia
        CultureId.KHUZAAR -> R.drawable.spr_fac_khuzait
        CultureId.ASARAI -> R.drawable.spr_fac_aserai
        CultureId.BATTANIA -> R.drawable.spr_fac_battania
    }
}

@DrawableRes
fun factionCrestRes(faction: Faction): Int = factionCrestRes(faction.culture, faction.id)
