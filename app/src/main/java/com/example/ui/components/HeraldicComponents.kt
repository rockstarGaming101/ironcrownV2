package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BannerSigil
import com.example.ui.screens.HdAssetRegistry
import com.example.ui.theme.*

enum class GameButtonStyle {
    PRIMARY_GOLD,
    SECONDARY_IRON,
    DANGER_CRIMSON
}

@Composable
fun HeraldicBannerIcon(
    sigil: BannerSigil,
    bannerColorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    secondaryColorHex: Long = 0xFFD7AF5AL
) {
    val primaryColor = Color(bannerColorHex)
    val secColor = Color(secondaryColorHex)
    val frameTint = remember(bannerColorHex, secondaryColorHex) {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, (primaryColor.red * 0.65f + secColor.red * 0.35f) * 38f,
                    0f, 0.90f, 0f, 0f, (primaryColor.green * 0.65f + secColor.green * 0.35f) * 28f,
                    0f, 0f, 0.90f, 0f, (primaryColor.blue * 0.65f + secColor.blue * 0.35f) * 28f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Two-tone heraldic field backing matching chosen primary + secondary clan colors
        Box(
            modifier = Modifier
                .fillMaxSize(0.74f)
                .clip(CutCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = size * 0.28f, bottomEnd = size * 0.28f))
                .background(
                    Brush.horizontalGradient(
                        0.0f to primaryColor,
                        0.49f to primaryColor,
                        0.51f to secColor.copy(alpha = 0.85f),
                        1.0f to secColor.copy(alpha = 0.72f)
                    )
                )
        )
        Image(
            painter = painterResource(id = HdAssetRegistry.blankCrestFrameRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = frameTint,
            modifier = Modifier.fillMaxSize()
        )
        Image(
            painter = painterResource(id = HdAssetRegistry.sigilRes(sigil)),
            contentDescription = sigil.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(0.56f)
        )
    }
}

/**
 * Forged, chamfered medieval game panel with beveled iron/gold inner trim,
 * directional sheen, and subtle corner rivets. Replaces generic rounded web cards.
 */
@Composable
fun WarPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = IronBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = CutCornerShape(6.dp)
    val rivetColor = if (borderColor == BurnishedGold || borderColor == PaleGold) PaleGold else Color(0xFF7D6F5D)
    val topSheen = Color.White.copy(alpha = 0.07f)
    val bottomLip = Color.Black.copy(alpha = 0.40f)

    Surface(
        modifier = modifier,
        shape = shape,
        color = Color(0xFF1C1814),
        border = BorderStroke(1.2.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF2B241E), Color(0xFF1A1612), Color(0xFF14110E))
                    )
                )
                .drawWithContent {
                    drawContent()
                    val inset = 3.dp.toPx()
                    val r = 2.dp.toPx()
                    // Subtle inner hairline bevel
                    drawLine(topSheen, Offset(inset + 4.dp.toPx(), inset), Offset(size.width - inset - 4.dp.toPx(), inset), strokeWidth = 1.dp.toPx())
                    drawLine(bottomLip, Offset(inset + 4.dp.toPx(), size.height - inset), Offset(size.width - inset - 4.dp.toPx(), size.height - inset), strokeWidth = 1.5.dp.toPx())
                    // Corner rivets
                    val rivOffset = 7.dp.toPx()
                    drawCircle(rivetColor.copy(alpha = 0.72f), radius = r, center = Offset(rivOffset, rivOffset))
                    drawCircle(rivetColor.copy(alpha = 0.72f), radius = r, center = Offset(size.width - rivOffset, rivOffset))
                    drawCircle(rivetColor.copy(alpha = 0.55f), radius = r, center = Offset(rivOffset, size.height - rivOffset))
                    drawCircle(rivetColor.copy(alpha = 0.55f), radius = r, center = Offset(size.width - rivOffset, size.height - rivOffset))
                }
                .padding(14.dp),
            content = content
        )
    }
}

/**
 * Tactile native Android game button with beveled metallic rim, bottom thickness lip,
 * top specular sheen, and spring press-scale animation. Minimum height 48.dp.
 */
@Composable
fun GameActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GameButtonStyle = GameButtonStyle.PRIMARY_GOLD,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 900f),
        label = "btn_scale"
    )
    val shape = CutCornerShape(7.dp)

    val (bgBrush, borderCol, lipCol, textCol) = when (style) {
        GameButtonStyle.PRIMARY_GOLD -> Quadruple(
            Brush.verticalGradient(listOf(Color(0xFFF3CF79), Color(0xFFD59D3E), Color(0xFFAC7623))),
            Color(0xFFFFE6A3),
            Color(0xFF6B4610),
            Color(0xFF17120A)
        )
        GameButtonStyle.SECONDARY_IRON -> Quadruple(
            Brush.verticalGradient(listOf(Color(0xFF39322B), Color(0xFF231E1A), Color(0xFF171310))),
            Color(0xFF7B6B56),
            Color(0xFF0A0807),
            PaleGold
        )
        GameButtonStyle.DANGER_CRIMSON -> Quadruple(
            Brush.verticalGradient(listOf(Color(0xFFCA4842), Color(0xFF9C2C27), Color(0xFF6B1A17))),
            Color(0xFFEB8A84),
            Color(0xFF3F0D0B),
            WarmParchment
        )
    }

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .background(if (enabled) bgBrush else SolidColor(Color(0xFF2A2622)))
            .border(1.3.dp, borderCol, shape)
            .drawWithContent {
                drawContent()
                // Crisp top glint
                drawLine(
                    Color.White.copy(alpha = if (style == GameButtonStyle.PRIMARY_GOLD) 0.45f else 0.16f),
                    Offset(8.dp.toPx(), 1.5.dp.toPx()),
                    Offset(size.width - 8.dp.toPx(), 1.5.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
                // Bottom beveled lip for grounded game weight
                drawLine(
                    lipCol,
                    Offset(4.dp.toPx(), size.height - 2.dp.toPx()),
                    Offset(size.width - 4.dp.toPx(), size.height - 2.dp.toPx()),
                    strokeWidth = 3.5.dp.toPx()
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = textCol,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = text.toTitleSentenceCase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = CinzelFamily,
                    letterSpacing = 0.6.sp,
                    fontSize = 14.sp
                ),
                fontWeight = FontWeight.Bold,
                color = textCol,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * Converts a UI title or label to sentence case: first letter capitalized, rest lowercase.
 */
fun String.toTitleSentenceCase(): String {
    var foundFirst = false
    return buildString(length) {
        for (ch in this@toTitleSentenceCase) {
            if (!foundFirst && ch.isLetter()) {
                append(ch.titlecaseChar())
                foundFirst = true
            } else {
                append(ch.lowercaseChar())
            }
        }
    }
}

/**
 * Compact diamond step indicator for multi-stage game creation flows.
 */
@Composable
fun GameStepIndicator(
    steps: List<String>,
    currentStep: Int,
    onStepSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        steps.forEachIndexed { idx, label ->
            val active = idx == currentStep
            val completed = idx < currentStep
            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable { onStepSelected(idx) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                if (idx == 0) Color.Transparent
                                else if (completed || active) BurnishedGold
                                else IronBorder.copy(alpha = 0.55f)
                            )
                    )
                    Canvas(modifier = Modifier.size(if (active) 14.dp else 10.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = size.minDimension / 2f
                        val diamond = Path().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + r, cy)
                            lineTo(cx, cy + r)
                            lineTo(cx - r, cy)
                            close()
                        }
                        val fill = when {
                            active -> PaleGold
                            completed -> BurnishedGold
                            else -> Color(0xFF28221D)
                        }
                        drawPath(diamond, color = fill)
                        drawPath(
                            diamond,
                            color = if (active || completed) PaleGold else IronBorder,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                if (idx == steps.lastIndex) Color.Transparent
                                else if (completed) BurnishedGold
                                else IronBorder.copy(alpha = 0.55f)
                            )
                    )
                }
                Text(
                    text = label.toTitleSentenceCase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = CinzelFamily,
                        fontSize = 10.sp,
                        letterSpacing = 0.4.sp
                    ),
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        active -> PaleGold
                        completed -> BurnishedGold
                        else -> AshGrey
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Segmented tactical stat gauge used for faction strengths and hero previews.
 */
@Composable
fun GameStatBar(
    label: String,
    value: Int,
    maxSegments: Int = 5,
    accentColor: Color = BurnishedGold,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label.toTitleSentenceCase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
            color = AgedScroll,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(78.dp),
            maxLines = 1
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (i in 1..maxSegments) {
                val filled = i <= value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(CutCornerShape(1.5.dp))
                        .background(
                            if (filled) accentColor else Color(0xFF13100E)
                        )
                        .border(
                            0.8.dp,
                            if (filled) accentColor.copy(alpha = 0.9f) else IronBorder.copy(alpha = 0.6f),
                            CutCornerShape(1.5.dp)
                        )
                )
            }
        }
        Text(
            text = "$value/$maxSegments",
            style = MaterialTheme.typography.labelSmall,
            color = PaleGold,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(26.dp)
        )
    }
}

/**
 * Forged game-style text input field without web Material outline borders.
 */
@Composable
fun GameTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    maxLength: Int = 20,
    inputModifier: Modifier = Modifier
) {
    val shape = CutCornerShape(5.dp)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label.toTitleSentenceCase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = CinzelFamily,
                letterSpacing = 0.4.sp
            ),
            color = BurnishedGold,
            fontWeight = FontWeight.Bold
        )
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= maxLength) onValueChange(it) },
            singleLine = true,
            cursorBrush = SolidColor(PaleGold),
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = WarmParchment,
                fontWeight = FontWeight.SemiBold
            ),
            modifier = inputModifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(Color(0xFF120F0D))
                .border(1.2.dp, BurnishedGold.copy(alpha = 0.72f), shape)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = "Enter name...",
                            style = MaterialTheme.typography.titleMedium,
                            color = AshGrey
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

/**
 * Ornate gilded divider line with centered diamond emblem.
 */
@Composable
fun GildedDivider(
    modifier: Modifier = Modifier,
    color: Color = BurnishedGold
) {
    Canvas(modifier = modifier.fillMaxWidth().height(12.dp)) {
        val midY = size.height / 2f
        val midX = size.width / 2f
        val gap = 10.dp.toPx()
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, color.copy(alpha = 0.85f)), startX = 0f, endX = midX - gap),
            Offset(0f, midY),
            Offset(midX - gap, midY),
            strokeWidth = 1.4.dp.toPx()
        )
        drawLine(
            Brush.horizontalGradient(listOf(color.copy(alpha = 0.85f), Color.Transparent), startX = midX + gap, endX = size.width),
            Offset(midX + gap, midY),
            Offset(size.width, midY),
            strokeWidth = 1.4.dp.toPx()
        )
        val r = 4.dp.toPx()
        val diamond = Path().apply {
            moveTo(midX, midY - r)
            lineTo(midX + r, midY)
            lineTo(midX, midY + r)
            lineTo(midX - r, midY)
            close()
        }
        drawPath(diamond, color = color)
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
    val shape = CutCornerShape(4.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF221D18).copy(alpha = 0.92f), Color(0xFF100E0C).copy(alpha = 0.94f)))
            )
            .border(1.dp, IronBorder.copy(alpha = 0.95f), shape)
            .drawWithContent {
                drawContent()
                drawLine(Color.White.copy(alpha = 0.10f), Offset(4.dp.toPx(), 1.dp.toPx()), Offset(size.width - 4.dp.toPx(), 1.dp.toPx()), strokeWidth = 1.dp.toPx())
            }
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
        shape = CutCornerShape(8.dp),
        containerColor = Color(0xFF1D1814),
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
                Text("Customize clan banner", style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFamily), color = PaleGold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GameTextInput(
                    value = clanName,
                    onValueChange = { clanName = it },
                    label = "Clan name",
                    maxLength = 28
                )
                Text("Heraldic sigil", style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily), color = PaleGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BannerSigil.entries.forEach { entry ->
                        val selected = entry == sigil
                        Surface(
                            onClick = { sigil = entry },
                            shape = CutCornerShape(4.dp),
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
                Text("Primary field color", style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily), color = PaleGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BANNER_PALETTE.forEach { hex ->
                        val selected = hex == primaryHex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { primaryHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                                    .clip(CutCornerShape(3.dp))
                                    .background(Color(hex))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) PaleGold else IronBorder, CutCornerShape(3.dp))
                            )
                        }
                    }
                }
                Text("Secondary heraldic trim", style = MaterialTheme.typography.labelSmall.copy(fontFamily = CinzelFamily), color = PaleGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SECONDARY_PALETTE.forEach { hex ->
                        val selected = hex == secondaryHex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { secondaryHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                                    .clip(CutCornerShape(3.dp))
                                    .background(Color(hex))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) PaleGold else IronBorder, CutCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            GameActionButton(
                text = "Raise Banner",
                onClick = { onSave(clanName.trim().ifEmpty { initialClanName }, sigil, primaryHex, secondaryHex) },
                style = GameButtonStyle.PRIMARY_GOLD
            )
        },
        dismissButton = {
            GameActionButton(
                text = "Cancel",
                onClick = onDismiss,
                style = GameButtonStyle.SECONDARY_IRON
            )
        }
    )
}
