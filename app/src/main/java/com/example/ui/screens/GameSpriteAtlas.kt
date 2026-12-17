package com.example.ui.screens

import androidx.annotation.DrawableRes
import com.example.R
import com.example.model.CultureId
import com.example.model.Faction
import com.example.model.NoblePerson

@DrawableRes
fun cultureNpcPortraitRes(culture: CultureId, isFemale: Boolean = false, age: Int = 30): Int {
    if (isFemale) return R.drawable.img_npc_lady_portrait_1797063551842
    return when (culture) {
        CultureId.EMPIRE -> R.drawable.img_npc_empire_portrait_1797063553492
        CultureId.VLANDIR -> R.drawable.img_warlord_portrait_1796799554652
        CultureId.STYRGJA -> R.drawable.img_npc_sturgia_portrait_1797063553248
        CultureId.KHUZAAR -> R.drawable.img_npc_khuzait_portrait_1797063553209
        CultureId.ASARAI -> R.drawable.img_npc_aserai_portrait_1797063553766
        CultureId.BATTANIA -> R.drawable.img_campaign_hero_1796779682601
    }
}

@DrawableRes
fun noblePortraitRes(noble: NoblePerson): Int =
    cultureNpcPortraitRes(noble.culture, noble.isFemale, noble.age)

@DrawableRes
fun factionCrestRes(culture: CultureId, factionId: String? = null): Int {
    if (factionId == "player_kingdom") return R.drawable.ic_ironcrown_emblem_1796779682805
    return cultureNpcPortraitRes(culture)
}

@DrawableRes
fun factionCrestRes(faction: Faction): Int = factionCrestRes(faction.culture, faction.id)
