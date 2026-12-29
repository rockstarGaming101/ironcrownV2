package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.model.CultureId
import com.example.model.TroopFormation
import com.example.model.TroopType
import com.example.ui.render3d.TroopPortraitRenderer
import com.example.ui.screens.HdAssetRegistry
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private val BronzeFrameDark = Color(0xFF5A4021)
private val BronzeFrameMid = Color(0xFFA97F43)
private val BronzeFrameLight = Color(0xFFE5C175)
private val TreeConnectorBronze = Color(0xFFC08A47)
private val TreeConnectorGold = Color(0xFFFFD878)
private val SlateHeaderDark = Color(0xFF2B2721)
private val SlateHeaderLight = Color(0xFF423B30)
private val TreeCanvasCharcoal = Color(0xFF14110E)
private val TreeCanvasWarm = Color(0xFF211B15)

/** Filter options for the Bannerlord-style Encyclopedia Troop Tree. */
enum class TroopTreeFilter(val label: String, val culture: CultureId?) {
    EMPIRE("Empire", CultureId.EMPIRE),
    VLANDIR("Vlandia", CultureId.VLANDIR),
    STYRGJA("Sturgia", CultureId.STYRGJA),
    KHUZAAR("Khuzait", CultureId.KHUZAAR),
    ASARAI("Aserai", CultureId.ASARAI),
    BATTANIA("Battania", CultureId.BATTANIA),
    MERC_BANDIT("Mercenaries & Bandits", null);

    companion object {
        fun forCulture(culture: CultureId?): TroopTreeFilter =
            entries.firstOrNull { it.culture == culture } ?: MERC_BANDIT
    }
}

/**
 * Dedicated 3D-rendered bust portrait card for any single [TroopType] in Bannerlord style:
 * antique bronze beveled frame, top-left class emblem, top-right stacked golden tier chevrons,
 * and optional troop name beneath.
 */
@Composable
fun TroopPortraitCard(
    troop: TroopType,
    modifier: Modifier = Modifier,
    width: Dp = 88.dp,
    height: Dp = 66.dp,
    showName: Boolean = false,
    showOverlays: Boolean = true,
    selected: Boolean = false,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    var portrait by remember(troop.id) {
        mutableStateOf<ImageBitmap?>(TroopPortraitRenderer.getCachedPortrait(troop.id))
    }
    LaunchedEffect(troop.id) {
        if (portrait == null) {
            portrait = withContext(Dispatchers.Default) {
                TroopPortraitRenderer.getOrRenderPortrait(troop)
            }
        }
    }

    val borderBrush = remember(selected, highlighted) {
        when {
            selected -> Brush.linearGradient(listOf(Color(0xFFFFEBA8), BurnishedGold, Color(0xFFC98B2E)))
            highlighted -> Brush.linearGradient(listOf(FrostCyan, Color(0xFF5FA8C4), BurnishedGold))
            else -> Brush.linearGradient(listOf(BronzeFrameLight.copy(alpha = 0.85f), BronzeFrameMid, BronzeFrameDark))
        }
    }
    val borderWidth = if (selected || highlighted) 2.2.dp else 1.4.dp
    val shape = RoundedCornerShape(3.dp)

    val rootModifier = modifier
        .then(if (showName) Modifier.width(width + 10.dp) else Modifier.width(width))
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                        SoundManager.playUiClick()
                        onClick()
                    }
            } else {
                Modifier
            }
        )
        .testTag("troop_icon_${troop.id}")

    Column(
        modifier = rootModifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = width, height = height)
                .clip(shape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF33281D), TreeCanvasCharcoal)
                    )
                )
                .border(BorderStroke(borderWidth, borderBrush), shape)
        ) {
            val bmp = portrait
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "${troop.name} portrait",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Warm placeholder shimmer matching studio backdrop while software PBR renders off-thread
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF2B221A), Color(0xFF17120E))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val banner = TroopPortraitRenderer.cultureBannerRgb(troop.culture)
                    Box(
                        modifier = Modifier
                            .size(width * 0.28f)
                            .clip(CircleShape)
                            .background(Color(banner.first, banner.second, banner.third, 0.45f))
                    )
                }
            }

            if (showOverlays) {
                // Top-left subtle dark scrim + crisp class emblem (matching reference image)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(width = (width * 0.24f).coerceIn(14.dp, 24.dp), height = (height * 0.30f).coerceIn(14.dp, 24.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                                center = Offset.Zero,
                                radius = 64f
                            )
                        )
                        .padding(2.dp)
                ) {
                    TroopClassEmblem(
                        troop = troop,
                        tint = if (selected) TreeConnectorGold else Color(0xFFEBD9B4),
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Top-right stacked golden tier chevrons (Tier 1..6)
                TroopTierChevrons(
                    tier = troop.tier,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(width = (width * 0.16f).coerceIn(10.dp, 16.dp), height = (height * 0.46f).coerceIn(14.dp, 32.dp))
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, Color(0x66FFE8A0), shape)
                )
            }
        }

        if (showName) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = shortTroopLabel(troop.name),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 11.5.sp,
                    fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium
                ),
                color = when {
                    selected -> Color(0xFFFFEBA8)
                    highlighted -> FrostCyan
                    else -> WarmParchment.copy(alpha = 0.94f)
                },
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun shortTroopLabel(name: String): String = name

/** Crisp Bannerlord-style tiny white/gold unit class emblem in the top-left of every portrait icon. */
@Composable
fun TroopClassEmblem(
    troop: TroopType,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = (w * 0.11f).coerceAtLeast(1.1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when {
            troop.isMounted && (troop.isRanged || troop.formation == TroopFormation.HORSE_ARCHERS) -> {
                // Horse silhouette head + tiny bow arc
                val head = Path().apply {
                    moveTo(w * 0.22f, h * 0.84f)
                    lineTo(w * 0.24f, h * 0.42f)
                    lineTo(w * 0.36f, h * 0.22f)
                    lineTo(w * 0.40f, h * 0.36f)
                    lineTo(w * 0.62f, h * 0.50f)
                    lineTo(w * 0.56f, h * 0.68f)
                    lineTo(w * 0.42f, h * 0.64f)
                    lineTo(w * 0.40f, h * 0.84f)
                    close()
                }
                drawPath(head, color = tint)
                val bow = Path().apply {
                    moveTo(w * 0.72f, h * 0.14f)
                    quadraticTo(w * 0.94f, h * 0.36f, w * 0.72f, h * 0.58f)
                }
                drawPath(bow, color = tint, style = stroke)
            }
            troop.isMounted || troop.formation == TroopFormation.CAVALRY -> {
                // Iconic Bannerlord knight/horse head silhouette
                val horse = Path().apply {
                    moveTo(w * 0.18f, h * 0.86f)
                    lineTo(w * 0.20f, h * 0.44f)
                    quadraticTo(w * 0.28f, h * 0.26f, w * 0.44f, h * 0.16f)
                    lineTo(w * 0.48f, h * 0.28f)
                    lineTo(w * 0.64f, h * 0.20f)
                    lineTo(w * 0.60f, h * 0.34f)
                    lineTo(w * 0.82f, h * 0.54f)
                    lineTo(w * 0.72f, h * 0.70f)
                    lineTo(w * 0.50f, h * 0.62f)
                    lineTo(w * 0.48f, h * 0.86f)
                    close()
                }
                drawPath(horse, color = tint)
            }
            troop.isCrossbow -> {
                // Crossbow stock + curved steel prod
                drawLine(tint, Offset(w * 0.22f, h * 0.82f), Offset(w * 0.78f, h * 0.22f), strokeWidth = stroke.width * 1.1f, cap = StrokeCap.Round)
                val prod = Path().apply {
                    moveTo(w * 0.30f, h * 0.22f)
                    quadraticTo(w * 0.68f, h * 0.28f, w * 0.82f, h * 0.68f)
                }
                drawPath(prod, color = tint, style = stroke)
            }
            troop.isRanged || troop.formation == TroopFormation.ARCHERS -> {
                // Recurve bow + arrow
                val arc = Path().apply {
                    moveTo(w * 0.24f, h * 0.16f)
                    quadraticTo(w * 0.80f, h * 0.50f, w * 0.24f, h * 0.84f)
                }
                drawPath(arc, color = tint, style = stroke)
                drawLine(tint, Offset(w * 0.24f, h * 0.18f), Offset(w * 0.24f, h * 0.82f), strokeWidth = (w * 0.06f).coerceAtLeast(0.8f))
                drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), strokeWidth = stroke.width * 0.9f, cap = StrokeCap.Round)
            }
            else -> {
                // Diagonal infantry sword
                drawLine(tint, Offset(w * 0.22f, h * 0.18f), Offset(w * 0.76f, h * 0.72f), strokeWidth = stroke.width * 1.15f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.54f, h * 0.78f), Offset(w * 0.82f, h * 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.68f, h * 0.64f), Offset(w * 0.84f, h * 0.80f), strokeWidth = stroke.width * 1.1f, cap = StrokeCap.Round)
            }
        }
    }
}

/** Stacked golden tier chevrons (`▲`, 1..6) drawn in the top-right corner of every unit portrait. */
@Composable
fun TroopTierChevrons(
    tier: Int,
    modifier: Modifier = Modifier
) {
    val count = tier.coerceIn(1, 6)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Subtle dark corner scrim for guaranteed legibility on bright helmets/plumes
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.55f),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5f, 2.5f)
        )
        val step = (h - 4f) / 6f
        val strokeW = (w * 0.16f).coerceAtLeast(1.1f)
        val startY = 2.5f
        for (i in 0 until count) {
            val cy = startY + i * step + step * 0.68f
            val peakY = cy - step * 0.48f
            val path = Path().apply {
                moveTo(w * 0.18f, cy)
                lineTo(w * 0.50f, peakY)
                lineTo(w * 0.82f, cy)
            }
            val color = when {
                tier >= 6 -> Color(0xFFFFE585)
                tier >= 5 -> Color(0xFFEFC668)
                else -> Color(0xFFD8B064)
            }
            drawPath(path, color = color, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Miter))
        }
    }
}

// =====================================================================
// DETERMINISTIC BANNERLORD DAG TROOP TREE LAYOUT ENGINE
// =====================================================================

private data class TreeNodeLayout(
    val troop: TroopType,
    val row: Int,
    var xSlot: Float,
    val isNobleBranch: Boolean
)

private data class TreeEdge(
    val fromId: String,
    val toId: String,
    val isNoble: Boolean
)

private data class ComputedTroopTree(
    val nodes: List<TreeNodeLayout>,
    val edges: List<TreeEdge>,
    val nodeById: Map<String, TreeNodeLayout>,
    val dividerAfterSlot: Float?,
    val totalSlots: Float,
    val minRow: Int,
    val maxRow: Int
)

private fun buildBranchLayout(
    rootIds: List<String>,
    poolIds: Set<String>,
    isNoble: Boolean,
    slotOffset: Float
): Triple<List<TreeNodeLayout>, List<TreeEdge>, Float> {
    val visited = mutableSetOf<String>()
    val treeChildren = mutableMapOf<String, MutableList<String>>()
    val allEdges = mutableListOf<TreeEdge>()
    val nodesInOrder = mutableListOf<String>()

    // Build deterministic BFS/DFS spanning forest so cycles/merges never stall or duplicate nodes
    fun dfs(id: String) {
        if (id !in poolIds || id in visited) return
        visited.add(id)
        nodesInOrder.add(id)
        val troop = WorldCatalog.troops[id] ?: return
        val children = treeChildren.getOrPut(id) { mutableListOf() }
        for (target in troop.upgradeOptions) {
            if (target in poolIds) {
                allEdges.add(TreeEdge(id, target, isNoble))
                if (target !in visited) {
                    children.add(target)
                    dfs(target)
                }
            }
        }
    }
    rootIds.forEach { dfs(it) }

    // Catch any orphan nodes in pool that weren't reached from roots
    poolIds.forEach { if (it !in visited) dfs(it) }

    if (nodesInOrder.isEmpty()) return Triple(emptyList(), emptyList(), slotOffset)

    // Assign initial X slot via recursive leaf placement
    var nextLeafSlot = slotOffset
    val slotMap = mutableMapOf<String, Float>()
    fun assignSlots(id: String): Float {
        val ch = treeChildren[id].orEmpty()
        if (ch.isEmpty()) {
            val s = nextLeafSlot
            nextLeafSlot += 1f
            slotMap[id] = s
            return s
        }
        val childSlots = ch.map { assignSlots(it) }
        val avg = childSlots.average().toFloat()
        slotMap[id] = avg
        return avg
    }
    rootIds.filter { it in nodesInOrder }.forEach { assignSlots(it) }
    nodesInOrder.filter { it !in slotMap }.forEach { assignSlots(it) }

    val nodeLayouts = nodesInOrder.mapNotNull { id ->
        val t = WorldCatalog.troops[id] ?: return@mapNotNull null
        TreeNodeLayout(
            troop = t,
            row = (t.tier - 1).coerceIn(0, 5),
            xSlot = slotMap[id] ?: slotOffset,
            isNobleBranch = isNoble
        )
    }

    // Guarantee ZERO card overlap per tier row via deterministic sweep
    var maxSlotUsed = slotOffset
    val byRow = nodeLayouts.groupBy { it.row }
    for ((_, rowNodes) in byRow) {
        val sorted = rowNodes.sortedBy { it.xSlot }
        var prevX = slotOffset - 1.0f
        for (n in sorted) {
            if (n.xSlot < prevX + 1.0f) {
                n.xSlot = prevX + 1.0f
            }
            prevX = n.xSlot
            if (n.xSlot > maxSlotUsed) maxSlotUsed = n.xSlot
        }
    }

    // Re-center single-branch parents gently toward their children when space permits
    val nodeById = nodeLayouts.associateBy { it.troop.id }
    for (pass in 0 until 2) {
        for (n in nodeLayouts.sortedByDescending { it.row }) {
            val ch = treeChildren[n.troop.id].orEmpty().mapNotNull { nodeById[it] }
            if (ch.isEmpty()) continue
            val desired = ch.map { it.xSlot }.average().toFloat()
            val rowPeers = byRow[n.row].orEmpty().sortedBy { it.xSlot }
            val myIdx = rowPeers.indexOf(n)
            val minAllowed = if (myIdx > 0) rowPeers[myIdx - 1].xSlot + 1.0f else slotOffset
            val maxAllowed = if (myIdx < rowPeers.lastIndex) rowPeers[myIdx + 1].xSlot - 1.0f else maxSlotUsed
            if (minAllowed <= maxAllowed) {
                n.xSlot = desired.coerceIn(minAllowed, maxAllowed)
            }
        }
    }

    return Triple(nodeLayouts, allEdges, maxSlotUsed + 1f)
}

private data class BranchPartition(
    val commonPool: Set<String>,
    val noblePool: Set<String>,
    val commonRoots: List<String>,
    val nobleRoots: List<String>
)

private fun computeCultureTroopTree(filter: TroopTreeFilter): ComputedTroopTree {
    val troops = if (filter.culture != null) {
        WorldCatalog.troops.values.filter { it.culture == filter.culture }
    } else {
        WorldCatalog.troops.values.filter { it.culture == null }
    }
    val allIds = troops.map { it.id }.toSet()

    val partition = if (filter.culture != null) {
        val nRoot = WorldCatalog.nobleRecruitFor(filter.culture)
        val cRoot = WorldCatalog.starterRecruitFor(filter.culture)
        val nSet = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(nRoot)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur in nSet || cur !in allIds) continue
            nSet.add(cur)
            WorldCatalog.troops[cur]?.upgradeOptions?.forEach { next ->
                if (next in allIds && next !in nSet) queue.add(next)
            }
        }
        BranchPartition(
            commonPool = allIds - nSet,
            noblePool = nSet,
            commonRoots = listOf(cRoot),
            nobleRoots = listOf(nRoot)
        )
    } else {
        val mercSet = allIds.filter { it.startsWith("merc_") }.toSet()
        BranchPartition(
            commonPool = mercSet,
            noblePool = allIds - mercSet,
            commonRoots = listOf("merc_sellsword"),
            nobleRoots = listOf("bandit_looter")
        )
    }

    val (cNodes, cEdges, afterCommon) = buildBranchLayout(partition.commonRoots, partition.commonPool, isNoble = false, slotOffset = 0f)
    val gapBeforeNoble = if (cNodes.isNotEmpty() && partition.noblePool.isNotEmpty()) 0.55f else 0f
    val dividerX = if (cNodes.isNotEmpty() && partition.noblePool.isNotEmpty()) afterCommon + gapBeforeNoble * 0.5f - 0.5f else null
    val (nNodes, nEdges, afterNoble) = buildBranchLayout(partition.nobleRoots, partition.noblePool, isNoble = true, slotOffset = afterCommon + gapBeforeNoble)

    val allNodes = cNodes + nNodes
    val allEdges = (cEdges + nEdges).distinct()
    val minRow = allNodes.minOfOrNull { it.row } ?: 0
    val maxRow = allNodes.maxOfOrNull { it.row } ?: 0
    return ComputedTroopTree(
        nodes = allNodes,
        edges = allEdges,
        nodeById = allNodes.associateBy { it.troop.id },
        dividerAfterSlot = dividerX,
        totalSlots = max(afterNoble, 1f),
        minRow = minRow,
        maxRow = maxRow
    )
}

/**
 * Full Bannerlord Encyclopedia-style Troop Upgrade Tree panel:
 * - Carved slate/bronze header breadcrumb (`Home \ Troops \ <Culture>`)
 * - Culture filter strip (6 kingdoms + Mercenaries & Bandits)
 * - Heraldic culture banner on left (wide screens) or compact crest header (narrow phones)
 * - Scrollable top-to-bottom DAG tree with orthogonal bronze/gold elbow connectors
 * - Interactive Troop Inspector card showing large portrait, stats, role flags, and clickable upgrades.
 */
@Composable
fun TroopUpgradeTreePanel(
    initialCulture: CultureId? = CultureId.STYRGJA,
    highlightTroopId: String? = null,
    searchQuery: String = "",
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var activeFilter by remember(initialCulture) {
        mutableStateOf(TroopTreeFilter.forCulture(initialCulture))
    }
    var selectedTroopId by remember(highlightTroopId, activeFilter) {
        val validHighlight = highlightTroopId?.takeIf { id ->
            val t = WorldCatalog.troops[id]
            t != null && t.culture == activeFilter.culture
        }
        mutableStateOf(validHighlight)
    }

    val tree = remember(activeFilter) { computeCultureTroopTree(activeFilter) }
    val allCultureTroops = remember(activeFilter) { tree.nodes.map { it.troop } }
    val q = searchQuery.trim().lowercase()

    // Pre-warm portraits smoothly in background for this culture so scrolling is silky
    LaunchedEffect(activeFilter) {
        withContext(Dispatchers.Default) {
            allCultureTroops.forEach { TroopPortraitRenderer.getOrRenderPortrait(it) }
        }
    }

    // Build reverse parent lookup so inspector can navigate up and down the tree
    val parentsByChild = remember(tree) {
        val map = mutableMapOf<String, MutableList<TroopType>>()
        tree.edges.forEach { e ->
            val parent = WorldCatalog.troops[e.fromId] ?: return@forEach
            map.getOrPut(e.toId) { mutableListOf() }.add(parent)
        }
        map
    }

    val selectedTroop = selectedTroopId?.let { WorldCatalog.troops[it] }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(TreeCanvasWarm, TreeCanvasCharcoal, Color(0xFF0E0C0A))
                )
            )
    ) {
        // Bannerlord Carved Slate Encyclopedia Header Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(SlateHeaderDark, SlateHeaderLight, SlateHeaderDark)
                    )
                )
                .border(BorderStroke(1.dp, BronzeFrameDark))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home  \\  Troops  \\  ${activeFilter.label}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BronzeFrameLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${allCultureTroops.size} Units • Commoner & Noble Upgrade Paths",
                            style = MaterialTheme.typography.labelSmall,
                            color = AgedScroll
                        )
                    }
                    if (onClose != null) {
                        IconButton(
                            onClick = {
                                SoundManager.playUiClick()
                                onClose()
                            },
                            modifier = Modifier
                                .border(1.5.dp, BronzeFrameMid, CircleShape)
                                .background(Color(0xFF1D1813), CircleShape)
                                .testTag("troop_tree_close_button")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close Troop Tree",
                                tint = BronzeFrameLight
                            )
                        }
                    }
                }

                // Culture selector strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(TroopTreeFilter.entries) { filter ->
                        val isActive = filter == activeFilter
                        FilterChip(
                            selected = isActive,
                            onClick = {
                                SoundManager.playUiClick()
                                activeFilter = filter
                                selectedTroopId = null
                            },
                            label = {
                                Text(
                                    filter.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BronzeFrameDark,
                                selectedLabelColor = Color(0xFFFFEBA8),
                                containerColor = Color(0xFF201A14),
                                labelColor = AgedScroll
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isActive,
                                borderColor = BronzeFrameDark,
                                selectedBorderColor = BronzeFrameLight
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("troop_tree_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Main Split Area matching reference: Left Culture Banner + Right Branching Troop Tree
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWide = maxWidth >= 600.dp

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left Culture Banner Column (like Sturgia panel in reference picture)
                    CultureHeraldicBannerColumn(
                        filter = activeFilter,
                        troopCount = allCultureTroops.size,
                        modifier = Modifier
                            .width(156.dp)
                            .fillMaxHeight()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF191511), Color(0xFF110E0B))
                                )
                            )
                            .border(BorderStroke(1.dp, BronzeFrameDark.copy(alpha = 0.65f)))
                            .padding(12.dp)
                    )
                    // Right Scrollable Tree Canvas
                    TroopTreeGraphViewport(
                        tree = tree,
                        filter = activeFilter,
                        selectedTroopId = selectedTroopId,
                        highlightTroopId = highlightTroopId,
                        searchQueryLower = q,
                        onSelectTroop = { selectedTroopId = it.id },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Compact Top Banner Header on handheld phones so tree gets max breathing room
                    CultureHeraldicCompactHeader(
                        filter = activeFilter,
                        troopCount = allCultureTroops.size
                    )
                    TroopTreeGraphViewport(
                        tree = tree,
                        filter = activeFilter,
                        selectedTroopId = selectedTroopId,
                        highlightTroopId = highlightTroopId,
                        searchQueryLower = q,
                        onSelectTroop = { selectedTroopId = it.id },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }

        // Bottom Selected Troop Inspector Drawer
        if (selectedTroop != null) {
            TroopInspectorBar(
                troop = selectedTroop,
                parents = parentsByChild[selectedTroop.id].orEmpty(),
                upgrades = selectedTroop.upgradeOptions.mapNotNull { WorldCatalog.troops[it] },
                onSelectRelated = { selectedTroopId = it.id },
                onDismiss = { selectedTroopId = null }
            )
        }
    }
}

@Composable
private fun CultureHeraldicBannerColumn(
    filter: TroopTreeFilter,
    troopCount: Int,
    modifier: Modifier = Modifier
) {
    val bannerRgb = TroopPortraitRenderer.cultureBannerRgb(filter.culture)
    val bannerColor = Color(bannerRgb.first, bannerRgb.second, bannerRgb.third)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = filter.label,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = BronzeFrameLight,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        // Tall vertical medieval cloth banner holding the faction shield crest
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(198.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(bannerColor.copy(alpha = 0.85f), bannerColor.copy(alpha = 0.45f), Color(0xFF0E0C0A))
                    ),
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
                )
                .border(
                    BorderStroke(1.2.dp, BronzeFrameMid.copy(alpha = 0.7f)),
                    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (filter.culture != null) {
                Image(
                    painter = painterResource(HdAssetRegistry.cultureShieldRes(filter.culture)),
                    contentDescription = "${filter.label} crest",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(86.dp)
                )
            } else {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = "Free Companies",
                    tint = BronzeFrameLight,
                    modifier = Modifier.size(62.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "$troopCount Troops",
            style = MaterialTheme.typography.labelMedium,
            color = WarmParchment
        )
        Text(
            text = if (filter.culture != null) "Tap any unit card to inspect stats & paths" else "Tavern sellswords & highland outlaws",
            style = MaterialTheme.typography.labelSmall,
            color = AgedScroll,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CultureHeraldicCompactHeader(
    filter: TroopTreeFilter,
    troopCount: Int
) {
    val bannerRgb = TroopPortraitRenderer.cultureBannerRgb(filter.culture)
    val bannerColor = Color(bannerRgb.first, bannerRgb.second, bannerRgb.third)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(bannerColor.copy(alpha = 0.34f), Color(0xFF16130F), Color(0xFF120F0C))
                )
            )
            .border(BorderStroke(0.8.dp, BronzeFrameDark.copy(alpha = 0.6f)))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (filter.culture != null) {
            Image(
                painter = painterResource(HdAssetRegistry.cultureShieldRes(filter.culture)),
                contentDescription = "${filter.label} crest",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(34.dp)
            )
        } else {
            Icon(
                Icons.Default.Shield,
                contentDescription = "Free Companies",
                tint = BronzeFrameLight,
                modifier = Modifier.size(28.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = filter.label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = BronzeFrameLight
            )
            Text(
                text = if (filter.culture != null) "$troopCount units • Commoner tree (left) | Noble line (right)" else "$troopCount units • Mercenaries (left) | Bandits (right)",
                style = MaterialTheme.typography.labelSmall,
                color = AgedScroll,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TroopTreeGraphViewport(
    tree: ComputedTroopTree,
    filter: TroopTreeFilter,
    selectedTroopId: String?,
    highlightTroopId: String?,
    searchQueryLower: String,
    onSelectTroop: (TroopType) -> Unit,
    modifier: Modifier = Modifier
) {
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current

    val cardW = 86.dp
    val cardH = 64.dp
    val labelReserveH = 30.dp
    val cellW = 104.dp
    val rowH = 124.dp
    val padX = 20.dp
    val padTop = 30.dp
    val padBottom = 24.dp

    val canvasW = padX * 2 + cellW * tree.totalSlots
    val rowCount = (tree.maxRow - tree.minRow + 1).coerceAtLeast(1)
    val canvasH = padTop + padBottom + rowH * rowCount

    val cellWPx = with(density) { cellW.toPx() }
    val rowHPx = with(density) { rowH.toPx() }
    val cardWPx = with(density) { cardW.toPx() }
    val cardHPx = with(density) { cardH.toPx() }
    val labelHPx = with(density) { labelReserveH.toPx() }
    val padXPx = with(density) { padX.toPx() }
    val padTopPx = with(density) { padTop.toPx() }

    Box(
        modifier = modifier
            .horizontalScroll(hScroll)
            .verticalScroll(vScroll)
    ) {
        Box(
            modifier = Modifier
                .width(canvasW)
                .height(canvasH)
        ) {
            // Subtle branch header labels ("COMMONER LINE" / "NOBLE LINE")
            val branchLeftLabel = if (filter.culture != null) "COMMONER LINE" else "MERCENARY LINE"
            val branchRightLabel = if (filter.culture != null) "NOBLE LINE" else "BANDIT LINE"
            Text(
                text = branchLeftLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    fontSize = 10.sp
                ),
                color = BronzeFrameMid.copy(alpha = 0.85f),
                modifier = Modifier.offset(x = padX, y = 8.dp)
            )
            tree.dividerAfterSlot?.let { divSlot ->
                Text(
                    text = branchRightLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        fontSize = 10.sp
                    ),
                    color = TreeConnectorGold.copy(alpha = 0.88f),
                    modifier = Modifier.offset(x = padX + cellW * (divSlot + 0.14f), y = 8.dp)
                )
            }

            // Tier gutter labels + orthogonal bronze/gold elbow connectors drawn cleanly behind cards
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Soft vertical divider separating commoner vs noble tree
                tree.dividerAfterSlot?.let { divSlot ->
                    val dx = padXPx + divSlot * cellWPx
                    drawLine(
                        color = BronzeFrameDark.copy(alpha = 0.55f),
                        start = Offset(dx, padTopPx - 14f),
                        end = Offset(dx, size.height - 16f),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                }

                // Very subtle horizontal tier guide bands
                for (r in tree.minRow..tree.maxRow) {
                    val y = padTopPx + (r - tree.minRow) * rowHPx - 6f
                    drawLine(
                        color = Color.White.copy(alpha = 0.04f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                }

                // Orthogonal bronze/gold upgrade connectors (matching Bannerlord reference lines!)
                val normalStroke = with(density) { 2.dp.toPx() }
                val activeStroke = with(density) { 2.8.dp.toPx() }

                tree.edges.forEach { edge ->
                    val from = tree.nodeById[edge.fromId] ?: return@forEach
                    val to = tree.nodeById[edge.toId] ?: return@forEach

                    val fx = padXPx + (from.xSlot + 0.5f) * cellWPx
                    val fyTop = padTopPx + (from.row - tree.minRow) * rowHPx
                    val fyBottom = fyTop + cardHPx + labelHPx * 0.90f

                    val tx = padXPx + (to.xSlot + 0.5f) * cellWPx
                    val tyTop = padTopPx + (to.row - tree.minRow) * rowHPx - 2f

                    val isConnectedToFocus = edge.fromId == selectedTroopId ||
                        edge.toId == selectedTroopId ||
                        edge.fromId == highlightTroopId ||
                        edge.toId == highlightTroopId

                    val color = if (isConnectedToFocus) TreeConnectorGold else TreeConnectorBronze
                    val strokeW = if (isConnectedToFocus) activeStroke else normalStroke

                    val path = Path()
                    if (to.row > from.row) {
                        // Standard top-to-bottom Bannerlord elbow: down -> horizontal -> down into child top
                        val midY = if (to.row - from.row == 1) {
                            (fyBottom + tyTop) * 0.5f
                        } else {
                            // Multi-tier skip edge routes cleanly just above target row
                            tyTop - 12f
                        }
                        path.moveTo(fx, fyBottom)
                        path.lineTo(fx, midY)
                        path.lineTo(tx, midY)
                        path.lineTo(tx, tyTop)
                    } else {
                        // Same-tier lateral upgrade (e.g., Palatine -> Bucellarii): side step connector
                        val startX = if (tx >= fx) fx + cardWPx * 0.5f + 2f else fx - cardWPx * 0.5f - 2f
                        val endX = if (tx >= fx) tx - cardWPx * 0.5f - 2f else tx + cardWPx * 0.5f + 2f
                        val cy = fyTop + cardHPx * 0.5f
                        path.moveTo(startX, cy)
                        path.lineTo(endX, cy)
                    }

                    if (isConnectedToFocus) {
                        drawPath(
                            path = path,
                            color = TreeConnectorGold.copy(alpha = 0.25f),
                            style = Stroke(width = strokeW * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = strokeW, cap = StrokeCap.Square, join = StrokeJoin.Miter)
                    )
                }
            }

            // Place every troop portrait node deterministically on the grid
            tree.nodes.forEach { node ->
                val xDp = padX + cellW * node.xSlot + (cellW - (cardW + 10.dp)) * 0.5f
                val yDp = padTop + rowH * (node.row - tree.minRow)
                val matchesSearch = searchQueryLower.isNotBlank() &&
                    node.troop.name.lowercase().contains(searchQueryLower)

                Box(
                    modifier = Modifier.offset(x = xDp, y = yDp)
                ) {
                    TroopPortraitCard(
                        troop = node.troop,
                        width = cardW,
                        height = cardH,
                        showName = true,
                        selected = node.troop.id == selectedTroopId,
                        highlighted = node.troop.id == highlightTroopId || matchesSearch,
                        onClick = { onSelectTroop(node.troop) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TroopInspectorBar(
    troop: TroopType,
    parents: List<TroopType>,
    upgrades: List<TroopType>,
    onSelectRelated: (TroopType) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = Color(0xFF1A1511),
        tonalElevation = 6.dp,
        border = BorderStroke(1.2.dp, BronzeFrameMid),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TroopPortraitCard(
                    troop = troop,
                    width = 104.dp,
                    height = 78.dp,
                    showName = false,
                    selected = true
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = troop.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFFFEBA8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tier ${troop.tier} • ${troop.formation.label} • ${troop.culture?.displayName ?: "Free Company"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BronzeFrameLight
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Inspector", tint = AgedScroll)
                        }
                    }
                    Text(
                        text = "HP ${troop.maxHp}  •  Atk ${troop.attack}  •  Arm ${troop.armor}  •  Spd ${troop.speed.toInt()}  •  Wage ${troop.wage}g/d  •  Hire ${troop.recruitCost}g",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmParchment
                    )
                    val traits = buildList {
                        if (troop.hasShield) add("Shield")
                        if (troop.isMounted) add("Mounted")
                        if (troop.isCrossbow) add("Crossbow")
                        else if (troop.isRanged) add("Bow")
                        if (troop.isAntiCavalry) add("Anti-Cav")
                        if (troop.hasThrowing) add("Throwing")
                    }
                    if (traits.isNotEmpty()) {
                        Text(
                            text = traits.joinToString("  •  "),
                            style = MaterialTheme.typography.labelSmall,
                            color = FrostCyan
                        )
                    }
                }
            }

            if (parents.isNotEmpty() || upgrades.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (parents.isNotEmpty()) {
                        item {
                            Text("From:", style = MaterialTheme.typography.labelSmall, color = AgedScroll)
                        }
                        items(parents.distinctBy { it.id }, key = { "p_${it.id}" }) { p ->
                            MiniRelatedTroopPill(troop = p, onClick = { onSelectRelated(p) })
                        }
                    }
                    if (upgrades.isNotEmpty()) {
                        item {
                            Text("Upgrades (${troop.upgradeCost}g):", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                        }
                        items(upgrades.distinctBy { it.id }, key = { "u_${it.id}" }) { u ->
                            MiniRelatedTroopPill(troop = u, onClick = { onSelectRelated(u) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniRelatedTroopPill(
    troop: TroopType,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF272019),
        border = BorderStroke(1.dp, BronzeFrameMid),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable {
                SoundManager.playUiClick()
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TroopPortraitCard(
                troop = troop,
                width = 40.dp,
                height = 30.dp,
                showName = false,
                showOverlays = false
            )
            Column {
                Text(
                    text = troop.name,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PaleGold,
                    maxLines = 1
                )
                Text(
                    text = "T${troop.tier} ${troop.formation.label}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = AgedScroll
                )
            }
        }
    }
}

/** Full-screen styled modal dialog hosting [TroopUpgradeTreePanel] from Recruitment & Party screens. */
@Composable
fun TroopTreeDialog(
    initialCulture: CultureId?,
    highlightTroopId: String? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            shape = RoundedCornerShape(10.dp),
            color = TreeCanvasCharcoal,
            border = BorderStroke(2.dp, BronzeFrameMid)
        ) {
            TroopUpgradeTreePanel(
                initialCulture = initialCulture,
                highlightTroopId = highlightTroopId,
                onClose = onDismiss
            )
        }
    }
}
