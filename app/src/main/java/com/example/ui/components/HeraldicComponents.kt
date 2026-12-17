package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.BannerSigil
import com.example.ui.theme.*

@Composable
fun HeraldicBannerIcon(
    sigil: BannerSigil,
    bannerColorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    secondaryColorHex: Long = 0xFFD7AF5AL
) {
    val bgColor = Color(bannerColorHex)
    val secColor = Color(secondaryColorHex)
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Kite shield silhouette
        val shieldPath = Path().apply {
            moveTo(w * 0.14f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.54f)
            lineTo(w * 0.50f, h * 0.94f)
            lineTo(w * 0.14f, h * 0.54f)
            close()
        }
        drawPath(shieldPath, color = bgColor)
        // Lower half / chevron trim in clan secondary color
        val halfPath = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.54f)
            lineTo(w * 0.50f, h * 0.94f)
            close()
        }
        drawPath(halfPath, color = secColor.copy(alpha = 0.72f))
        drawPath(shieldPath, color = BurnishedGold, style = Stroke(width = w * 0.07f))

        // Sigil emblem inside shield
        val gold = PaleGold
        when (sigil) {
            BannerSigil.CROWN -> {
                val p = Path().apply {
                    moveTo(w * 0.28f, h * 0.56f)
                    lineTo(w * 0.28f, h * 0.34f)
                    lineTo(w * 0.40f, h * 0.44f)
                    lineTo(w * 0.50f, h * 0.28f)
                    lineTo(w * 0.60f, h * 0.44f)
                    lineTo(w * 0.72f, h * 0.34f)
                    lineTo(w * 0.72f, h * 0.56f)
                    close()
                }
                drawPath(p, color = gold)
            }
            BannerSigil.LION -> {
                drawCircle(color = gold, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.44f))
                drawCircle(color = bgColor, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.44f))
            }
            BannerSigil.DRAGON -> {
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.24f)
                    lineTo(w * 0.70f, h * 0.46f)
                    lineTo(w * 0.50f, h * 0.68f)
                    lineTo(w * 0.30f, h * 0.46f)
                    close()
                }
                drawPath(p, color = gold)
            }
            BannerSigil.AXE -> {
                drawLine(gold, Offset(w * 0.32f, h * 0.28f), Offset(w * 0.68f, h * 0.64f), strokeWidth = w * 0.09f)
                drawLine(gold, Offset(w * 0.68f, h * 0.28f), Offset(w * 0.32f, h * 0.64f), strokeWidth = w * 0.09f)
            }
            BannerSigil.CRESCENT -> {
                drawCircle(color = gold, radius = w * 0.19f, center = Offset(w * 0.50f, h * 0.45f))
                drawCircle(color = bgColor, radius = w * 0.14f, center = Offset(w * 0.56f, h * 0.42f))
            }
            BannerSigil.STAG -> {
                drawLine(gold, Offset(w * 0.50f, h * 0.66f), Offset(w * 0.50f, h * 0.32f), strokeWidth = w * 0.08f)
                drawLine(gold, Offset(w * 0.50f, h * 0.44f), Offset(w * 0.30f, h * 0.26f), strokeWidth = w * 0.07f)
                drawLine(gold, Offset(w * 0.50f, h * 0.44f), Offset(w * 0.70f, h * 0.26f), strokeWidth = w * 0.07f)
            }
        }
    }
}

@Composable
fun WarPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = IronBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = SmokedBronze,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(SmokedBronze, ForgedIron)
                    )
                )
                .padding(14.dp),
            content = content
        )
    }
}

@Composable
fun ResourcePill(
    icon: ImageVector,
    value: String,
    label: String? = null,
    tint: Color = BurnishedGold,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianNight.copy(alpha = 0.80f))
            .border(1.dp, IronBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label ?: value, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = WarmParchment,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = AgedScroll,
                maxLines = 1
            )
        }
    }
}

private val BANNER_PALETTE = listOf(
    0xFF8C3B2BL, // Crimson
    0xFF3E6F9EL, // Royal Blue
    0xFF2D6A4FL, // Forest Emerald
    0xFF7B4E93L, // Imperial Purple
    0xFFB38632L, // Burnished Gold
    0xFF222831L, // Obsidian
    0xFF1F6E7AL, // Caspian Teal
    0xFFD96B27L  // Sunset Ochre
)

private val SECONDARY_PALETTE = listOf(
    0xFFD7AF5AL, // Pale Gold
    0xFFF3E6C9L, // Ivory Parchment
    0xFF14181FL, // Charcoal
    0xFF8C3B2BL, // Crimson
    0xFF3E6F9EL, // Azure
    0xFF2D6A4FL, // Emerald
    0xFF7B4E93L, // Tyrian Violet
    0xFF9EA7B3L  // Silver Steel
)

@Composable
fun ClanBannerCustomizerDialog(
    initialClanName: String,
    initialSigil: BannerSigil,
    initialPrimaryHex: Long,
    initialSecondaryHex: Long,
    onDismiss: () -> Unit,
    onSave: (clanName: String, sigil: BannerSigil, primaryHex: Long, secondaryHex: Long) -> Unit
) {
    var clanName by remember(initialClanName) { mutableStateOf(initialClanName) }
    var sigil by remember(initialSigil) { mutableStateOf(initialSigil) }
    var primaryHex by remember(initialPrimaryHex) { mutableStateOf(initialPrimaryHex) }
    var secondaryHex by remember(initialSecondaryHex) { mutableStateOf(initialSecondaryHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SmokedBronze,
        titleContentColor = PaleGold,
        textContentColor = WarmParchment,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeraldicBannerIcon(
                    sigil = sigil,
                    bannerColorHex = primaryHex,
                    secondaryColorHex = secondaryHex,
                    size = 42.dp
                )
                Text("Customize Clan Banner", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = clanName,
                    onValueChange = { if (it.length <= 28) clanName = it },
                    label = { Text("Clan Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Heraldic Sigil", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BannerSigil.entries.forEach { entry ->
                        val selected = entry == sigil
                        Surface(
                            onClick = { sigil = entry },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) ObsidianNight else ForgedIron,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) BurnishedGold else IronBorder),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                HeraldicBannerIcon(sigil = entry, bannerColorHex = primaryHex, secondaryColorHex = secondaryHex, size = 30.dp)
                            }
                        }
                    }
                }
                Text("Primary Field Color", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BANNER_PALETTE.forEach { hex ->
                        val selected = hex == primaryHex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { primaryHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(hex))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) PaleGold else IronBorder, RoundedCornerShape(6.dp))
                            )
                        }
                    }
                }
                Text("Secondary Heraldic Trim", style = MaterialTheme.typography.labelLarge, color = PaleGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SECONDARY_PALETTE.forEach { hex ->
                        val selected = hex == secondaryHex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { secondaryHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(hex))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) PaleGold else IronBorder, RoundedCornerShape(6.dp))
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(clanName.trim().ifEmpty { initialClanName }, sigil, primaryHex, secondaryHex) },
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight)
            ) { Text("Raise Banner", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AgedScroll) }
        }
    )
}
