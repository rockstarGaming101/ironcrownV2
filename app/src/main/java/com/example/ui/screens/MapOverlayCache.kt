package com.example.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.model.Settlement
import com.example.model.SettlementType
import com.example.ui.theme.AgedScroll
import com.example.ui.theme.PaleGold
import com.example.ui.theme.WarmParchment
import kotlin.math.roundToInt

val CALRADIA_REALM_TITLES: List<Triple<String, Float, Float>> = listOf(
    Triple("VLANDIA", 585f, 955f),
    Triple("STURGIA", 1540f, 210f),
    Triple("BATTANIA", 1135f, 675f),
    Triple("NORTHERN EMPIRE", 1915f, 595f),
    Triple("WESTERN EMPIRE", 1335f, 1130f),
    Triple("SOUTHERN EMPIRE", 2065f, 1185f),
    Triple("KHUZAIT", 2890f, 620f),
    Triple("ASERAI", 1910f, 1945f),
    Triple("PERASSIC SEA", 1630f, 1575f)
)

class MapOverlayCache {
    private var lastZoomBucket: Int = -1
    private val realmCache = HashMap<String, TextLayoutResult>(8)
    private val settlementCache = HashMap<String, TextLayoutResult>(128)
    private val partyBadgeCache = HashMap<String, TextLayoutResult>(64)
    private val playerBadgeCache = HashMap<String, TextLayoutResult>(4)
    private class CachedBadge(val text: String, val colorValue: ULong, val layout: TextLayoutResult)
    private val partyBadgeByIdCache = HashMap<String, CachedBadge>(96)

    fun syncZoom(zoom: Float): Int {
        val bucket = (zoom * 6f).roundToInt().coerceIn(1, 40)
        if (bucket != lastZoomBucket) {
            lastZoomBucket = bucket
            settlementCache.clear()
            partyBadgeCache.clear()
            partyBadgeByIdCache.clear()
            playerBadgeCache.clear()
        }
        return bucket
    }

    fun getRealmLayout(
        title: String,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        realmCache[title]?.let { return it }
        val measured = textMeasurer.measure(
            text = title,
            style = TextStyle(
                color = if (title == "PERASSIC SEA") Color(0xFF7BB3CC).copy(alpha = 0.62f) else PaleGold.copy(alpha = 0.42f),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 5.sp
            )
        )
        realmCache[title] = measured
        return measured
    }

    fun getSettlementLayout(
        s: Settlement,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        val key = if (s.isUnderSiege) "${s.id}_S" else s.id
        settlementCache[key]?.let { return it }
        val baseSp = when (s.type) {
            SettlementType.TOWN -> 13f
            SettlementType.CASTLE -> 11f
            SettlementType.VILLAGE -> 10f
        }
        val labelText = if (s.isUnderSiege) "${s.name} [SIEGE]" else s.name
        val measured = textMeasurer.measure(
            text = labelText,
            style = TextStyle(
                color = when (s.type) {
                    SettlementType.TOWN -> PaleGold
                    SettlementType.CASTLE -> WarmParchment
                    SettlementType.VILLAGE -> AgedScroll
                },
                fontSize = (baseSp * labelScale).coerceIn(6.5f, 17f).sp,
                fontWeight = if (s.type == SettlementType.TOWN) FontWeight.Bold else FontWeight.Medium
            )
        )
        settlementCache[key] = measured
        return measured
    }

    fun getPartyBadgeLayoutByPartyId(
        partyId: String,
        badgeText: String,
        color: Color,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        val existing = partyBadgeByIdCache[partyId]
        if (existing != null && existing.text == badgeText && existing.colorValue == color.value) {
            return existing.layout
        }
        if (partyBadgeByIdCache.size > 180) partyBadgeByIdCache.clear()
        val measured = textMeasurer.measure(
            text = badgeText,
            style = TextStyle(
                color = color,
                fontSize = (10f * labelScale).coerceIn(6f, 13.5f).sp,
                fontWeight = FontWeight.Bold
            )
        )
        partyBadgeByIdCache[partyId] = CachedBadge(badgeText, color.value, measured)
        return measured
    }

    fun getPartyBadgeLayout(
        key: String,
        badgeText: String,
        color: Color,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        partyBadgeCache[key]?.let { return it }
        if (partyBadgeCache.size > 160) partyBadgeCache.clear()
        val measured = textMeasurer.measure(
            text = badgeText,
            style = TextStyle(
                color = color,
                fontSize = (10f * labelScale).coerceIn(6f, 13.5f).sp,
                fontWeight = FontWeight.Bold
            )
        )
        partyBadgeCache[key] = measured
        return measured
    }

    fun getPlayerBadgeLayout(
        heroName: String,
        partyTotal: Int,
        labelScale: Float,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        val key = "${heroName}_$partyTotal"
        playerBadgeCache[key]?.let { return it }
        playerBadgeCache.clear()
        val measured = textMeasurer.measure(
            text = "$heroName ($partyTotal)",
            style = TextStyle(
                color = PaleGold,
                fontSize = (12f * labelScale).coerceIn(7f, 15.5f).sp,
                fontWeight = FontWeight.Bold
            )
        )
        playerBadgeCache[key] = measured
        return measured
    }
}
