package com.example.ui.screens

import com.example.model.CultureId
import com.example.model.Faction
import com.example.model.NoblePerson

// All portraits, crests, and scene banners are now rendered directly via
// stylized low-poly Compose Canvas composables in LowPolyArt.kt with zero external bitmap assets.
fun cultureDisplayTag(culture: CultureId): String = culture.displayName
fun nobleDisplayTag(noble: NoblePerson): String = noble.name
fun factionDisplayTag(faction: Faction): String = faction.name
