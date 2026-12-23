package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.data.Cage
import com.example.data.BoardMouseSelection
import com.example.data.CageIdentity
import com.example.data.CageLayoutHelper
import com.example.data.CageType
import com.example.data.ColonyRepository
import com.example.data.ColonySnapshot
import com.example.data.DataCenterExporter
import com.example.data.FacilityRack
import com.example.data.Litter
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.ageInDays
import com.example.data.buildNumberedIds
import com.example.data.computeZoneDuplicateMouseIds
import com.example.ui.components.QuantityField
import com.example.data.genderSymbol
import com.example.data.isActiveForBoard
import com.example.data.isZoneDuplicateMouse
import com.example.data.isMouseAlive
import com.example.data.litterLabel
import com.example.data.mouseCompactLabel
import com.example.data.mousePrimaryLabel
import com.example.data.mouseToeDisplay
import com.example.data.naturalCompare
import com.example.data.nextMouseSerial
import com.example.ui.MainViewModel
import com.example.ui.components.CageTreePickerDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullscreenToggleButton
import com.example.ui.components.MouseStatusBadge
import com.example.ui.components.RichCageDetailCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.FemalePink
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MaleBlue
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent
import kotlin.math.roundToInt

private fun collectRacksForZone(colony: ColonySnapshot, zoneName: String): List<String> {
    val configured = colony.racks.filter { it.zone == zoneName }.sortedBy { it.sortOrder }.map { it.code }
    val base = if (configured.isNotEmpty()) configured else CageLayoutHelper.getRoomLayout(zoneName)?.racks?.keys?.toList().orEmpty()
    val fromCages = colony.cages.filter { it.zone == zoneName }
        .map { DataCenterExporter.resolveCagePlacement(it).rackNo }
        .filter { it.isNotBlank() && it != "OTHER" }
    return (base + fromCages).distinct()
}

private fun sortCagesWithCustomOrder(cages: List<Cage>, savedOrder: List<String>): List<Cage> {
    if (savedOrder.isEmpty()) return cages.sortedWith { a, b -> naturalCompare(CageIdentity.display(a), CageIdentity.display(b)) }
    val rank = savedOrder.mapIndexed { idx, id -> id.uppercase() to idx }.toMap()
    return cages.sortedWith { a, b ->
        val ia = rank[a.id.uppercase()] ?: Int.MAX_VALUE
        val ib = rank[b.id.uppercase()] ?: Int.MAX_VALUE
        if (ia != ib) ia.compareTo(ib) else naturalCompare(CageIdentity.display(a), CageIdentity.display(b))
    }
}

private fun buildReorderedCageIds(
    visibleIds: List<String>,
    savedOrder: List<String>,
    fromId: String,
    toId: String
): List<String> {
    if (fromId.equals(toId, ignoreCase = true)) return savedOrder
    val mutableVisible = visibleIds.toMutableList()
    val fromIdx = mutableVisible.indexOfFirst { it.equals(fromId, ignoreCase = true) }
    val toIdx = mutableVisible.indexOfFirst { it.equals(toId, ignoreCase = true) }
    if (fromIdx == -1 || toIdx == -1) return savedOrder
    val moved = mutableVisible.removeAt(fromIdx)
    mutableVisible.add(toIdx, moved)
    val visibleSet = mutableVisible.map { it.uppercase() }.toSet()
    val untouched = savedOrder.filter { it.uppercase() !in visibleSet }
    return mutableVisible + untouched
}

private fun clampBoardPan(raw: Offset, zoom: Float, vp: IntSize, content: IntSize): Offset {
    if (vp.width <= 0 || vp.height <= 0 || content.width <= 0 || content.height <= 0) return raw
    val scaledW = content.width * zoom
    val scaledH = content.height * zoom
    val minX: Float
    val maxX: Float
    if (scaledW <= vp.width) {
        val centeredX = (vp.width - scaledW) / 2f
        minX = centeredX - 36f
        maxX = centeredX + 36f
    } else {
        minX = vp.width - scaledW - 48f
        maxX = 48f
    }
    val minY: Float
    val maxY: Float
    if (scaledH <= vp.height) {
        minY = -24f
        maxY = (vp.height - scaledH).coerceAtLeast(0f) + 24f
    } else {
        minY = vp.height - scaledH - 48f
        maxY = 48f
    }
    return Offset(
        x = raw.x.coerceIn(minX, maxX),
        y = raw.y.coerceIn(minY, maxY)
    )
}

@Composable
private fun FloatingPhotoZoomOverlay(
    zoomScale: Float,
    onZoomOut: () -> Unit,
    onReset100: () -> Unit,
    onZoomIn: () -> Unit,
    onFitScreen: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, SlateBorder),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onZoomOut,
                shape = RoundedCornerShape(10.dp),
                color = androidx.compose.ui.graphics.Color.Transparent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .testTag("${tagPrefix}_zoom_out")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ZoomOut,
                        contentDescription = "缩小画布",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Surface(
                onClick = onReset100,
                shape = RoundedCornerShape(10.dp),
                color = SlateSurfaceContainer.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, if ((zoomScale - 1f) !in -0.02f..0.02f) IndigoPrimary else SlateBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .testTag("${tagPrefix}_zoom_reset")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        "${(zoomScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont),
                        color = IndigoLight
                    )
                    if ((zoomScale - 1f) !in -0.02f..0.02f) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "恢复 100%", tint = IndigoLight, modifier = Modifier.size(13.dp))
                    }
                }
            }
            Surface(
                onClick = onZoomIn,
                shape = RoundedCornerShape(10.dp),
                color = androidx.compose.ui.graphics.Color.Transparent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .testTag("${tagPrefix}_zoom_in")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ZoomIn,
                        contentDescription = "放大画布",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Surface(
                onClick = onFitScreen,
                shape = RoundedCornerShape(10.dp),
                color = IndigoPrimary.copy(alpha = 0.14f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .testTag("${tagPrefix}_zoom_fit")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("全览", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                }
            }
        }
    }
}

@Composable
private fun PhotoZoomViewport(
    modifier: Modifier = Modifier,
    zoomScale: Float,
    panOffset: Offset,
    dragMode: Boolean,
    isDraggingItem: Boolean,
    onViewportSizeChanged: (IntSize) -> Unit,
    onContentSizeChanged: (IntSize) -> Unit,
    onPinchZoomPan: (factor: Float, centroid: Offset, panDelta: Offset) -> Unit,
    onSingleFingerPan: (delta: Offset) -> Unit,
    onCancelActiveDrag: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(SlateSurface.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .onSizeChanged(onViewportSizeChanged)
            .pointerInput(dragMode) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    var panAccum = Offset.Zero
                    var panGestureActive = false
                    var wasPinching = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val changes = event.changes
                        val pressedCount = changes.count { it.pressed }
                        if (pressedCount == 0) break

                        if (pressedCount >= 2) {
                            wasPinching = true
                            onCancelActiveDrag()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (centroid != Offset.Unspecified && (zoom != 1f || pan != Offset.Zero)) {
                                onPinchZoomPan(zoom, centroid, pan)
                            }
                            changes.forEach { it.consume() }
                        } else if (!wasPinching && !dragMode && !isDraggingItem) {
                            val first = changes.firstOrNull()
                            if (first != null && !first.isConsumed) {
                                val delta = first.position - first.previousPosition
                                if (!panGestureActive) {
                                    panAccum += delta
                                    if (panAccum.getDistance() > touchSlop) {
                                        panGestureActive = true
                                        onSingleFingerPan(panAccum)
                                        first.consume()
                                    }
                                } else if (delta != Offset.Zero) {
                                    onSingleFingerPan(delta)
                                    first.consume()
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(unbounded = true, align = Alignment.TopStart)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = panOffset.x
                    translationY = panOffset.y
                    scaleX = zoomScale
                    scaleY = zoomScale
                }
                .onSizeChanged(onContentSizeChanged)
        ) {
            content()
        }
    }
}

private fun extractColumnKey(cageId: String): String {
    val clean = cageId.trim().uppercase().replace(Regex("""[’′`"]"""), "'")
    val prefixed = Regex("""^(\d+)([A-Z]'?)(.*)$""").matchEntire(clean)
    if (prefixed != null) return prefixed.groupValues[2]
    val plain = Regex("""^([A-Z]+'?)(.*)$""").matchEntire(clean)
    if (plain != null) return plain.groupValues[1]
    return "其他"
}

private data class AlignedRackMatrix(
    val columns: List<String>,
    val rowNumbers: List<Int>,
    val slotsByCoord: Map<Pair<String, Int>, Cage>,
    val unslottedCages: List<Cage>
)

private fun parseCageColumnAndRow(cageId: String): Pair<String, Int?> {
    val clean = cageId.trim().uppercase().replace(Regex("""[’′`"]"""), "'")
    val prefixed = Regex("""^(\d+)([A-Z]'?)(\d+)$""").matchEntire(clean)
    if (prefixed != null) {
        return prefixed.groupValues[2] to prefixed.groupValues[3].toIntOrNull()
    }
    val plain = Regex("""^([A-Z]+'?)(\d+)$""").matchEntire(clean)
    if (plain != null) {
        return plain.groupValues[1] to plain.groupValues[2].toIntOrNull()
    }
    return extractColumnKey(clean) to null
}

private fun formatSlotIdForCoord(
    roomName: String,
    rackNo: String,
    colKey: String,
    rowNum: Int
): String {
    val prefixed = CageLayoutHelper.getRoomLayout(roomName)?.prefixed == true
    return if (prefixed) "${rackNo}${colKey}${rowNum}" else "${colKey}${rowNum}"
}

private fun suggestNextCageIdInColumn(
    roomName: String,
    rackNo: String,
    columnKey: String,
    existingCages: List<Cage>
): String {
    val prefixed = CageLayoutHelper.getRoomLayout(roomName)?.prefixed == true
    val usedRows = existingCages
        .filter { it.zone == roomName && CageIdentity.rack(it).equals(rackNo, true) }
        .mapNotNull { c ->
            val (col, row) = parseCageColumnAndRow(CageIdentity.display(c))
            if (col.equals(columnKey, ignoreCase = true)) row else null
        }
        .toSet()
    var nextRow = 1
    while (nextRow in usedRows) nextRow++
    return if (prefixed) "${rackNo}${columnKey}${nextRow}" else "${columnKey}${nextRow}"
}

private fun buildAlignedRackMatrix(
    roomName: String,
    rackNo: String,
    rackCages: List<Cage>
): AlignedRackMatrix {
    val parsed = rackCages.map { c -> c to parseCageColumnAndRow(CageIdentity.display(c)) }
    val knownLetters = CageLayoutHelper.rackGroupLetters(roomName, rackNo)
    val orderedCols = mutableListOf<String>()

    if (knownLetters.isNotEmpty()) {
        if (knownLetters.size <= 4) {
            orderedCols.addAll(knownLetters)
        } else {
            val occupiedKnown = knownLetters.filter { k ->
                parsed.any { (_, cr) -> cr.first.equals(k, ignoreCase = true) }
            }
            val starter = knownLetters.take(4)
            knownLetters.forEach { k ->
                if (k in occupiedKnown || (occupiedKnown.size < 4 && k in starter)) {
                    orderedCols.add(k)
                }
            }
        }
    }

    val extraCols = parsed.map { it.second.first }
        .filter { k -> k != "其他" && orderedCols.none { it.equals(k, ignoreCase = true) } }
        .distinct()
        .sortedWith { a, b -> naturalCompare(a, b) }
    orderedCols.addAll(extraCols)

    if (orderedCols.isEmpty() && rackCages.isNotEmpty()) {
        orderedCols.addAll(
            parsed.map { it.second.first }.distinct().sortedWith { a, b -> naturalCompare(a, b) }
        )
    }

    val slotsByCoord = linkedMapOf<Pair<String, Int>, Cage>()
    val unslotted = mutableListOf<Cage>()
    var maxOccupiedRow = 0

    parsed.forEach { (cage, cr) ->
        val canonicalCol = orderedCols.find { it.equals(cr.first, ignoreCase = true) } ?: cr.first
        val rowNum = cr.second
        if (rowNum != null && rowNum >= 1 && canonicalCol != "其他") {
            val coord = canonicalCol to rowNum
            if (coord !in slotsByCoord) {
                slotsByCoord[coord] = cage
                if (rowNum > maxOccupiedRow) maxOccupiedRow = rowNum
            } else {
                unslotted.add(cage)
            }
        } else {
            unslotted.add(cage)
        }
    }

    val layoutMaxRow = CageLayoutHelper.getRoomLayout(roomName)?.slots?.size ?: 0
    val maxRow = maxOf(layoutMaxRow, maxOccupiedRow, if (orderedCols.isNotEmpty()) 4 else 0)
    val rowNumbers = if (maxRow > 0) (1..maxRow).toList() else emptyList()

    return AlignedRackMatrix(
        columns = orderedCols,
        rowNumbers = rowNumbers,
        slotsByCoord = slotsByCoord,
        unslottedCages = unslotted
    )
}

// ===== Physical Rack Board (笼位管理) =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CageBoardScreen(
    colony: ColonySnapshot,
    selectedZone: String = "全部分区",
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    onQuickAddMouse: (String) -> Unit = {},
    onQuickAddLitter: (String) -> Unit = {},
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    weaningSelection: MutableList<String>? = null,
    onPickWeaning: (() -> Unit)? = null
) {
    val picking = weaningSelection != null
    val allRooms = remember(colony.zones, colony.cages, selectedZone, picking) {
        if (picking && selectedZone != "全部分区") return@remember listOf(selectedZone)
        (colony.zones.map { it.name } + colony.cages.map { it.zone }.filter { it.isNotBlank() }).distinct()
            .ifEmpty { listOf("104副楼二楼鼠房", "动物中心") }
    }
    var room by rememberSaveable {
        mutableStateOf(
            if (selectedZone != "全部分区" && selectedZone in allRooms) selectedZone else viewModel.lastBoardRoom.takeIf { it in allRooms } ?: allRooms.first()
        )
    }
    val activeRoom = if (room in allRooms) room else allRooms.first()

    val roomCages = remember(colony.cages, activeRoom) {
        colony.cages.filter { it.zone == activeRoom }
    }
    val availableRacks = remember(colony, activeRoom) {
        collectRacksForZone(colony, activeRoom).ifEmpty { listOf("1") }
    }
    var rackNo by rememberSaveable {
        mutableStateOf(viewModel.lastBoardRack.takeIf { activeRoom == viewModel.lastBoardRoom && it in availableRacks } ?: availableRacks.first())
    }
    val activeRackNo = if (rackNo in availableRacks) rackNo else availableRacks.first()

    LaunchedEffect(selectedZone, allRooms) {
        if (selectedZone != "全部分区" && selectedZone in allRooms && room != selectedZone) {
            room = selectedZone
            rackNo = collectRacksForZone(colony, selectedZone).firstOrNull() ?: "1"
        }
    }

    // "cards" = 笼图卡片（真实物理行列对齐）, "grid" = 矩阵图, "compact" = 紧凑图
    var viewMode by rememberSaveable { mutableStateOf(if (picking) viewModel.lastBoardMode else "cards") }
    var zoomScale by rememberSaveable { mutableFloatStateOf(1f) }
    var panOffset by rememberSaveable(stateSaver = Saver<Offset, ArrayList<Float>>(
        save = { arrayListOf(it.x, it.y) }, restore = { Offset(it[0], it[1]) }
    )) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var contentSize by remember { mutableStateOf(IntSize.Zero) }
    var hasManualZoom by rememberSaveable(activeRoom, activeRackNo, viewMode) { mutableStateOf(false) }
    var fittedViewport by remember(activeRoom, activeRackNo, viewMode) { mutableStateOf(IntSize.Zero) }
    var dragMode by remember { mutableStateOf(false) }
    var toolbarExpanded by rememberSaveable { mutableStateOf(true) }

    var activeCageId by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    var showEditRackDialog by remember { mutableStateOf(false) }
    var creatingNewRack by remember { mutableStateOf(false) }
    var showAddCage by remember { mutableStateOf(false) }
    var addCagePrefillColumn by remember { mutableStateOf<String?>(null) }
    var addCagePrefillSlotId by remember { mutableStateOf<String?>(null) }
    var litterActionTarget by remember { mutableStateOf<Litter?>(null) }
    var batchNumLitter by remember { mutableStateOf<Litter?>(null) }
    var detailedLitter by remember { mutableStateOf<Litter?>(null) }
    var selectedMouseIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var batchMice by remember { mutableStateOf<List<Mouse>?>(null) }
    val activeSelectedIds = BoardMouseSelection.activeIds(selectedMouseIds, colony.mice)
    val selection = activeSelectedIds.toSet()
    LaunchedEffect(colony.mice, selectedMouseIds) {
        if (selectedMouseIds != activeSelectedIds) selectedMouseIds = ArrayList(activeSelectedIds)
    }
    val toggleMouse: (Mouse) -> Unit = { m ->
        selectedMouseIds = ArrayList(BoardMouseSelection.toggle(BoardMouseSelection.activeIds(selectedMouseIds, colony.mice), m.id))
    }
    val toggleGroup: (List<String>) -> Unit = { ids ->
        selectedMouseIds = ArrayList(BoardMouseSelection.toggleGroup(BoardMouseSelection.activeIds(selectedMouseIds, colony.mice), ids))
    }
    val openBatch: () -> Unit = {
        val selected = colony.mice.filter { it.id in selection && isMouseAlive(it.status) }
        if (selected.isNotEmpty()) batchMice = selected
    }
    val selectedSingle = colony.mice.singleOrNull { it.id in selection }.takeIf { selection.size == 1 }


    // Drag & drop state across cells/cards & rack chips
    var boardRootTopLeft by remember { mutableStateOf(Offset.Zero) }
    val dragItemBounds = remember { mutableStateMapOf<String, Rect>() }
    val rackChipBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggingCageId by remember { mutableStateOf<String?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var hoverTargetSlot by remember { mutableStateOf<String?>(null) }
    var hoverTargetRack by remember { mutableStateOf<String?>(null) }

    val grid = remember(activeRoom, activeRackNo) { CageLayoutHelper.buildRackGrid(activeRoom, activeRackNo) }
    val rackCages = remember(roomCages, activeRackNo, availableRacks, colony.settings.cageOrder) {
        val list = roomCages.filter { c ->
            val p = DataCenterExporter.resolveCagePlacement(c)
            p.rackNo.equals(activeRackNo, ignoreCase = true) ||
                (availableRacks.size == 1 && (p.rackNo.isBlank() || p.rackNo == "OTHER"))
        }
        sortCagesWithCustomOrder(list, colony.settings.cageOrder)
    }
    val alignedMatrix = remember(activeRoom, activeRackNo, rackCages) {
        buildAlignedRackMatrix(activeRoom, activeRackNo, rackCages)
    }
    val archivedMice = remember(colony.mice) {
        colony.mice.filter { !isActiveForBoard(it.status) }
    }
    val duplicateToeKeys = remember(colony.mice) {
        computeZoneDuplicateMouseIds(colony.mice, aliveOnly = true)
    }
    val allDuplicateToeKeys = remember(colony.mice) {
        computeZoneDuplicateMouseIds(colony.mice, aliveOnly = false)
    }

    val fitBoardToViewport: (Boolean) -> Unit = { markManual ->
        if (markManual) hasManualZoom = true
        val fit = if (viewportSize.width > 0 && contentSize.width > 0) {
            (viewportSize.width.toFloat() / contentSize.width.toFloat()).coerceIn(0.25f, 1.0f)
        } else {
            0.55f
        }
        zoomScale = fit
        val centeredX = if (viewportSize.width > 0 && contentSize.width > 0) {
            ((viewportSize.width - contentSize.width * fit) / 2f).coerceAtLeast(0f)
        } else 0f
        panOffset = clampBoardPan(Offset(centeredX, 0f), fit, viewportSize, contentSize)
    }

    val applyPhotoZoomAt: (Float, Offset, Offset) -> Unit = { factor, focalInViewport, panDelta ->
        hasManualZoom = true
        val oldZoom = zoomScale
        val newZoom = (oldZoom * factor).coerceIn(0.25f, 4.00f)
        val ratio = newZoom / oldZoom
        val rawNextPan = focalInViewport + panDelta - (focalInViewport - panOffset) * ratio
        zoomScale = newZoom
        panOffset = clampBoardPan(rawNextPan, newZoom, viewportSize, contentSize)
    }

    LaunchedEffect(viewportSize, contentSize, activeRoom, activeRackNo, viewMode) {
        if (!hasManualZoom && viewportSize.width > 0 && contentSize.width > 0 && fittedViewport.width != viewportSize.width) {
            fitBoardToViewport(false)
            fittedViewport = viewportSize
        } else if (viewportSize.width > 0 && contentSize.width > 0) {
            panOffset = clampBoardPan(panOffset, zoomScale, viewportSize, contentSize)
        }
    }

    val updateDragTargetAtRoot: (Offset) -> Unit = { rootPos ->
        dragPointerRoot = rootPos
        hoverTargetRack = rackChipBounds.entries.firstOrNull { (_, r) ->
            r.contains(rootPos)
        }?.key
        hoverTargetSlot = if (hoverTargetRack == null) {
            dragItemBounds.entries.firstOrNull { (id, rect) ->
                !id.equals(draggingCageId?.let(CageIdentity::explicit), ignoreCase = true) && rect.contains(rootPos)
            }?.key
        } else null
    }

    val clearDragState: () -> Unit = {
        draggingCageId = null
        hoverTargetSlot = null
        hoverTargetRack = null
    }

    LaunchedEffect(activeRoom, activeRackNo, viewMode) {
        viewModel.lastBoardRoom = activeRoom
        viewModel.lastBoardRack = activeRackNo
        viewModel.lastBoardMode = viewMode
        dragItemBounds.clear()
        clearDragState()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { boardRootTopLeft = it.positionInRoot() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isFullscreen) 8.dp else 10.dp, vertical = if (isFullscreen) 4.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        grid?.title ?: "${activeRoom} · ${activeRackNo}号架(${rackCages.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(
                        onClick = { toolbarExpanded = !toolbarExpanded },
                        modifier = Modifier.testTag("board_rack_strip_toggle")
                    ) {
                        Icon(
                            if (toolbarExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (toolbarExpanded) "收起架号栏" else "展开架号栏",
                            tint = IndigoLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!picking) OutlinedButton(
                        onClick = { dragMode = !dragMode },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, if (dragMode) EmeraldAccent else SlateBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 36.dp)
                            .testTag("board_drag_mode_btn")
                    ) {
                        Icon(
                            Icons.Rounded.OpenWith,
                            contentDescription = "拖动调笼",
                            modifier = Modifier.size(15.dp),
                            tint = if (dragMode) EmeraldAccent else TextSecondary
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            if (dragMode) "拖动中" else "拖动",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (dragMode) EmeraldAccent else TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewMode = when (viewMode) {
                                "cards" -> "grid"
                                "grid" -> "compact"
                                else -> "cards"
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 36.dp)
                            .testTag("board_mode_toggle")
                    ) {
                        Icon(Icons.Rounded.ViewAgenda, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            when (viewMode) {
                                "cards" -> "笼图"
                                "grid" -> "矩阵"
                                else -> "紧凑"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (picking) {
                        val pending = colony.litters.filter { l -> l.count > 0 && rackCages.any { it.id == l.cageId } }
                        val allPicked = pending.isNotEmpty() && pending.all { it.id in viewModel.plannedLitters }
                        TextButton(enabled = pending.isNotEmpty(), onClick = {
                            val ids = pending.map { it.id }
                            if (allPicked) viewModel.plannedLitters.removeAll(ids.toSet())
                            else viewModel.plannedLitters.addAll(ids.filterNot { it in viewModel.plannedLitters })
                        }) { Text(if (allPicked) "取消本架" else "选本架 " + pending.size) }
                    } else Button(
                        onClick = {
                            addCagePrefillSlotId = null
                            addCagePrefillColumn = null
                            showAddCage = true
                        },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 36.dp)
                            .testTag("add_cage_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "新增笼位", modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("笼位", style = MaterialTheme.typography.labelSmall)
                    }
                    if (onToggleFullscreen != null) {
                        FullscreenToggleButton(
                            isFullscreen = isFullscreen,
                            onToggle = onToggleFullscreen,
                            testTag = "board_fullscreen_btn"
                        )
                    }
                }
            }

            if (selection.isNotEmpty()) {
                BoardSelectionBar(selection.size, { selectedMouseIds = arrayListOf() },
                    selectedSingle?.let { m -> { onSelectMouse(m) } }, openBatch)
            }

            // Dynamic room & rack chips (collapsible, auto-shown when dragging a cage to drop onto racks)
            AnimatedVisibility(visible = toolbarExpanded || draggingCageId != null) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!picking && onPickWeaning != null) item {
                        OutlinedButton(onClick = onPickWeaning, modifier = Modifier.testTag("board_pick_weaning")) { Text("选窝离乳") }
                    }
                    items(allRooms) { rName ->
                        val shortLbl = when (rName) {
                            "104副楼二楼鼠房" -> "104 鼠房"
                            else -> rName
                        }
                        FilterChip(
                            selected = activeRoom == rName,
                            onClick = {
                                room = rName
                                rackNo = collectRacksForZone(colony, rName).firstOrNull() ?: "1"
                                if (!picking) viewModel.setGlobalZone(rName)
                            },
                            label = { Text(shortLbl) }
                        )
                    }
                    item {
                        Text("│", color = SlateBorder, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                    items(availableRacks) { r ->
                        val isRackHover = hoverTargetRack.equals(r, ignoreCase = true)
                        FilterChip(
                            selected = activeRackNo == r || isRackHover,
                            onClick = { rackNo = r },
                            label = {
                                Text(
                                    if (isRackHover) "移入 ${r}架" else "${r}号架",
                                    color = if (isRackHover) EmeraldAccent else androidx.compose.ui.graphics.Color.Unspecified
                                )
                            },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                rackChipBounds[r] = coords.boundsInRoot()
                            }
                        )
                    }
                    if (!picking) item {
                        OutlinedButton(
                            onClick = {
                                creatingNewRack = false
                                showEditRackDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 34.dp)
                                .testTag("board_edit_rack_btn")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "修改当前架号", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("改架号", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!picking) item {
                        OutlinedButton(
                            onClick = {
                                creatingNewRack = true
                                showEditRackDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 34.dp)
                                .testTag("board_add_rack_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "新建笼架", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("新架", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!picking) item {
                        OutlinedButton(
                            onClick = { showArchiveDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 34.dp)
                                .testTag("board_archive_btn")
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = "归档复活", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("归档 ${archivedMice.size}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!picking && colony.settings.cageOrder.isNotEmpty()) {
                        item {
                            TextButton(
                                onClick = { viewModel.saveCageOrder(emptyList()) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 34.dp)
                                    .testTag("reset_cage_order_btn")
                            ) {
                                Text("恢复默认", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if ((viewMode == "cards" || grid == null) && alignedMatrix.columns.isEmpty()) {
                    EmptyStateCard(
                        title = "${activeRoom} ${activeRackNo}号架暂无笼位",
                        subtitle = if (picking) "请切换到有待离乳窝的笼架" else "点击右上角「+ 笼位」新增笼位并选此架号，或将其他笼位拖到上方「${activeRackNo}号架」芯片，即会显示在此处。",
                        icon = Icons.Rounded.GridOn
                    )
                } else {
                    PhotoZoomViewport(
                        modifier = Modifier.fillMaxSize(),
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        dragMode = dragMode,
                        isDraggingItem = draggingCageId != null,
                        onViewportSizeChanged = { viewportSize = it },
                        onContentSizeChanged = { contentSize = it },
                    onPinchZoomPan = { factor, centroid, panDelta ->
                        hasManualZoom = true
                        val oldZoom = zoomScale
                        val newZoom = (oldZoom * factor).coerceIn(0.20f, 4.00f)
                        val ratio = newZoom / oldZoom
                        val rawNextPan = centroid + panDelta - (centroid - panOffset) * ratio
                        zoomScale = newZoom
                        panOffset = clampBoardPan(rawNextPan, newZoom, viewportSize, contentSize)
                    },
                    onSingleFingerPan = { delta ->
                        hasManualZoom = true
                        panOffset = clampBoardPan(panOffset + delta, zoomScale, viewportSize, contentSize)
                    },
                    onCancelActiveDrag = {
                        if (draggingCageId != null) clearDragState()
                    }
                ) {
                    if (viewMode == "cards" || grid == null) {
                        val cols = alignedMatrix.columns.size.coerceAtLeast(1)
                        val rowLabelWidth = 36.dp
                        val rowLabelGap = 8.dp
                        val cardWidth = 344.dp
                        val cardGap = 12.dp
                        val framePad = 14.dp
                        val outerPad = 10.dp
                        val gridWidth = rowLabelWidth + rowLabelGap + cardWidth * cols + cardGap * (cols - 1)
                        val frameWidth = gridWidth + framePad * 2
                        val rackFrameTitle = grid?.title ?: "${activeRackNo} 号笼架（${rackCages.size} 个笼位）"

                        val finishAlignedSlotDrag = {
                            val src = draggingCageId
                            val targetRack = hoverTargetRack
                            val targetSlot = hoverTargetSlot
                            if (src != null) {
                                if (targetRack != null && !targetRack.equals(activeRackNo, ignoreCase = true)) {
                                    viewModel.moveCageToRack(src, activeRoom, targetRack)
                                } else if (targetSlot != null && !CageIdentity.explicit(src).equals(targetSlot, ignoreCase = true)) {
                                    viewModel.swapOrMoveCage(src, targetSlot, activeRoom, activeRackNo)
                                }
                            }
                            clearDragState()
                        }

                        Column(
                            modifier = Modifier
                                .width(frameWidth + outerPad * 2)
                                .padding(outerPad),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "${activeRoom} · ${roomCages.size} 个笼位",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = TextSecondary
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = SlateSurface.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier
                                    .width(frameWidth)
                                    .drawBehind {
                                        val step = 28.dp.toPx()
                                        val gridColor = SlateBorder.copy(alpha = 0.16f)
                                        var x = step
                                        while (x < size.width) {
                                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                                            x += step
                                        }
                                        var y = step
                                        while (y < size.height) {
                                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                            y += step
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(framePad),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        rackFrameTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    // Column headers row aligned with cards
                                    Row(
                                        modifier = Modifier.width(gridWidth),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.width(rowLabelWidth),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "层",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                        Spacer(Modifier.width(rowLabelGap))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(cardGap),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            alignedMatrix.columns.forEach { colKey ->
                                                val colCount = alignedMatrix.slotsByCoord.count { (coord, _) ->
                                                    coord.first.equals(colKey, ignoreCase = true)
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = SlateSurfaceContainer.copy(alpha = 0.92f),
                                                    border = BorderStroke(1.dp, SlateBorder),
                                                    modifier = Modifier.width(cardWidth)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            "${colKey} 列",
                                                            style = MaterialTheme.typography.titleSmall.copy(
                                                                fontFamily = MonoFont,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = IndigoLight
                                                        )
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                "${colCount} 笼",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = TextSecondary
                                                            )
                                                            if (!picking) Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = IndigoPrimary.copy(alpha = 0.16f),
                                                                border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.45f)),
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .clickable(enabled = !dragMode) {
                                                                        addCagePrefillSlotId = null
                                                                        addCagePrefillColumn = colKey
                                                                        showAddCage = true
                                                                    }
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Icon(
                                                                        Icons.Rounded.Add,
                                                                        contentDescription = "新增${colKey}列笼位",
                                                                        tint = IndigoLight,
                                                                        modifier = Modifier.size(13.dp)
                                                                    )
                                                                    Spacer(Modifier.width(2.dp))
                                                                    Text("加笼", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Row-aligned physical rack tiers (Row 1, Row 2, ... aligned horizontally across columns)
                                    alignedMatrix.rowNumbers.forEach { rowNum ->
                                        val rowHasAnyCage = alignedMatrix.columns.any { colKey ->
                                            (colKey to rowNum) in alignedMatrix.slotsByCoord
                                        }
                                        Row(
                                            modifier = Modifier
                                                .width(gridWidth)
                                                .height(IntrinsicSize.Max),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = SlateSurfaceContainer.copy(alpha = if (rowHasAnyCage) 0.72f else 0.35f),
                                                border = BorderStroke(1.dp, SlateBorder.copy(alpha = if (rowHasAnyCage) 0.65f else 0.3f)),
                                                modifier = Modifier
                                                    .width(rowLabelWidth)
                                                    .fillMaxHeight()
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        "$rowNum",
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontFamily = MonoFont,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = if (rowHasAnyCage) IndigoLight else TextMuted
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(rowLabelGap))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(cardGap),
                                                modifier = Modifier.fillMaxHeight()
                                            ) {
                                                alignedMatrix.columns.forEach { colKey ->
                                                    val c = alignedMatrix.slotsByCoord[colKey to rowNum]
                                                    val slotId = c?.id?.let(CageIdentity::explicit) ?: formatSlotIdForCoord(activeRoom, activeRackNo, colKey, rowNum)
                                                    val isBeingDragged = draggingCageId?.let(CageIdentity::explicit).equals(slotId, ignoreCase = true)
                                                    val isHoverTarget = hoverTargetSlot.equals(slotId, ignoreCase = true)
                                                    var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                                    if (c != null) {
                                                        val cellMice = colony.mice.filter {
                                                            it.cageId.equals(c.id, true) && isActiveForBoard(it.status)
                                                        }.sortedWith { a, b ->
                                                            val tCmp = naturalCompare(a.toeId.ifBlank { "zzzz" }, b.toeId.ifBlank { "zzzz" })
                                                            if (tCmp != 0) tCmp else naturalCompare(a.id, b.id)
                                                        }
                                                        val cellLitters = colony.litters.filter {
                                                            it.cageId.equals(c.id, true)
                                                        }

                                                        Box(
                                                            modifier = Modifier
                                                                .width(cardWidth)
                                                                .fillMaxHeight()
                                                                .alpha(if (isBeingDragged) 0.4f else 1f)
                                                                .onGloballyPositioned { coords ->
                                                                    itemCoords = coords
                                                                    dragItemBounds[CageIdentity.explicit(c.id)] = coords.boundsInRoot()
                                                                }
                                                                .pointerInput(c.id, dragMode, picking) {
                                                                    if (picking) return@pointerInput
                                                                    if (dragMode) {
                                                                        detectDragGestures(
                                                                            onDragStart = { startOffset ->
                                                                                draggingCageId = c.id
                                                                                val rootPos = itemCoords?.localToRoot(startOffset)
                                                                                if (rootPos != null) updateDragTargetAtRoot(rootPos)
                                                                            },
                                                                            onDrag = { change, _ ->
                                                                                change.consume()
                                                                                val rootPos = itemCoords?.localToRoot(change.position)
                                                                                if (rootPos != null) updateDragTargetAtRoot(rootPos)
                                                                            },
                                                                            onDragEnd = { finishAlignedSlotDrag() },
                                                                            onDragCancel = { clearDragState() }
                                                                        )
                                                                    } else {
                                                                        detectDragGesturesAfterLongPress(
                                                                            onDragStart = { startOffset ->
                                                                                draggingCageId = c.id
                                                                                val rootPos = itemCoords?.localToRoot(startOffset)
                                                                                if (rootPos != null) updateDragTargetAtRoot(rootPos)
                                                                            },
                                                                            onDrag = { change, _ ->
                                                                                change.consume()
                                                                                val rootPos = itemCoords?.localToRoot(change.position)
                                                                                if (rootPos != null) updateDragTargetAtRoot(rootPos)
                                                                            },
                                                                            onDragEnd = { finishAlignedSlotDrag() },
                                                                            onDragCancel = { clearDragState() }
                                                                        )
                                                                    }
                                                                }
                                                                .then(
                                                                    if (isHoverTarget) {
                                                                        Modifier.background(EmeraldAccent.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                                                                    } else Modifier
                                                                )
                                                        ) {
                                                            RichCageDetailCard(
                                                                cage = c,
                                                                mice = cellMice,
                                                                litters = cellLitters,
                                                                weaningSelection = weaningSelection,
                                                                selectedMouseIds = selection,
                                                                onToggleMouse = toggleMouse,
                                                                onToggleGroup = toggleGroup,
                                                                duplicateToeKeys = duplicateToeKeys,
                                                                dragMode = dragMode,
                                                                compact = false,
                                                                scaleFactor = 1f,
                                                                modifier = Modifier.fillMaxSize(),
                                                                onSelectMouse = onSelectMouse,
                                                                onQuickAddMouse = { onQuickAddMouse(CageIdentity.explicit(c.id)) },
                                                                onQuickAddLitter = { onQuickAddLitter(CageIdentity.explicit(c.id)) },
                                                                onManageLitter = { litterActionTarget = it },
                                                                onOpenSettings = { activeCageId = c.id }
                                                            )
                                                        }
                                                    } else {
                                                        Surface(
                                                            shape = RoundedCornerShape(14.dp),
                                                            color = if (isHoverTarget) EmeraldAccent.copy(alpha = 0.18f) else SlateSurface.copy(alpha = 0.42f),
                                                            border = BorderStroke(
                                                                width = if (isHoverTarget) 2.dp else 1.dp,
                                                                color = if (isHoverTarget) EmeraldAccent else SlateBorder.copy(alpha = 0.42f)
                                                            ),
                                                            modifier = Modifier
                                                                .width(cardWidth)
                                                                .fillMaxHeight()
                                                                .heightIn(min = 66.dp)
                                                                .onGloballyPositioned { coords ->
                                                                    itemCoords = coords
                                                                    dragItemBounds[slotId] = coords.boundsInRoot()
                                                                }
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .clickable(enabled = !dragMode && !picking) {
                                                                    addCagePrefillSlotId = slotId
                                                                    addCagePrefillColumn = colKey
                                                                    showAddCage = true
                                                                }
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                                                                verticalArrangement = Arrangement.Center,
                                                                horizontalAlignment = Alignment.CenterHorizontally
                                                            ) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Text(
                                                                        slotId,
                                                                        style = MaterialTheme.typography.titleSmall.copy(
                                                                            fontFamily = MonoFont,
                                                                            fontWeight = FontWeight.Bold
                                                                        ),
                                                                        color = if (isHoverTarget) EmeraldAccent else TextMuted
                                                                    )
                                                                    Text(
                                                                        if (isHoverTarget) "松手移入此笼位" else if (picking) "空位" else "空位 · 点击启用",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = if (isHoverTarget) EmeraldAccent else TextMuted.copy(alpha = 0.78f)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (alignedMatrix.unslottedCages.isNotEmpty()) {
                                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                                        Text(
                                            "其他自定义编号笼位 (${alignedMatrix.unslottedCages.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldAccent
                                        )
                                        alignedMatrix.unslottedCages.chunked(cols).forEach { extraRow ->
                                            Row(
                                                modifier = Modifier
                                                    .width(gridWidth)
                                                    .height(IntrinsicSize.Max),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Spacer(Modifier.width(rowLabelWidth + rowLabelGap))
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(cardGap),
                                                    modifier = Modifier.fillMaxHeight()
                                                ) {
                                                    extraRow.forEach { c ->
                                                        val cellMice = colony.mice.filter {
                                                            it.cageId.equals(c.id, true) && isActiveForBoard(it.status)
                                                        }.sortedWith { a, b ->
                                                            val tCmp = naturalCompare(a.toeId.ifBlank { "zzzz" }, b.toeId.ifBlank { "zzzz" })
                                                            if (tCmp != 0) tCmp else naturalCompare(a.id, b.id)
                                                        }
                                                        val cellLitters = colony.litters.filter {
                                                            it.cageId.equals(c.id, true)
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .width(cardWidth)
                                                                .fillMaxHeight()
                                                        ) {
                                                            RichCageDetailCard(
                                                                cage = c,
                                                                mice = cellMice,
                                                                litters = cellLitters,
                                                                weaningSelection = weaningSelection,
                                                                selectedMouseIds = selection,
                                                                onToggleMouse = toggleMouse,
                                                                onToggleGroup = toggleGroup,
                                                                duplicateToeKeys = duplicateToeKeys,
                                                                dragMode = dragMode,
                                                                compact = false,
                                                                scaleFactor = 1f,
                                                                modifier = Modifier.fillMaxSize(),
                                                                onSelectMouse = onSelectMouse,
                                                                onQuickAddMouse = { onQuickAddMouse(CageIdentity.explicit(c.id)) },
                                                                onQuickAddLitter = { onQuickAddLitter(CageIdentity.explicit(c.id)) },
                                                                onManageLitter = { litterActionTarget = it },
                                                                onOpenSettings = { activeCageId = c.id }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val compactMode = viewMode == "compact"
                        val colWidth = if (compactMode) 124.dp else 164.dp
                        val cellMinHeight = if (compactMode) 68.dp else 98.dp
                        val cellSpacing = 8.dp
                        val canvasPad = 12.dp
                        val matrixWidth = (canvasPad * 2 + colWidth * grid.colCount + cellSpacing * (grid.colCount - 1))
                            .coerceAtLeast(360.dp)

                        val gridSlotIds = remember(grid) {
                            buildSet {
                                for (y in 0 until grid.rowCount) {
                                    for (x in 0 until grid.colCount) {
                                        add(CageIdentity.slotKey(grid.slotLabel(x, y), activeRackNo))
                                    }
                                }
                            }
                        }
                        val extraRackCages = remember(rackCages, gridSlotIds) {
                            rackCages.groupBy { CageIdentity.slotKey(CageIdentity.display(it), activeRackNo) }.flatMap { (slot, cages) -> if (slot in gridSlotIds) cages.drop(1) else cages }
                        }

                        val finishMatrixDrag = {
                            val src = draggingCageId
                            val dstRack = hoverTargetRack
                            val dstSlot = hoverTargetSlot
                            if (src != null) {
                                if (dstRack != null && !dstRack.equals(activeRackNo, ignoreCase = true)) {
                                    viewModel.moveCageToRack(src, activeRoom, dstRack)
                                } else if (dstSlot != null && !CageIdentity.explicit(src).equals(dstSlot, ignoreCase = true)) {
                                    viewModel.swapOrMoveCage(src, dstSlot, activeRoom, activeRackNo)
                                }
                            }
                            clearDragState()
                        }

                        Column(
                            modifier = Modifier
                                .width(matrixWidth)
                                .padding(canvasPad),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(cellSpacing)) {
                                for (y in 0 until grid.rowCount) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(cellSpacing)) {
                                        for (x in 0 until grid.colCount) {
                                            val cid = grid.slotLabel(x, y)
                                            val cageObj = CageIdentity.slotMatches(rackCages, activeRoom, activeRackNo, cid).firstOrNull()
                                            val actualId = cageObj?.id
                                            val targetKey = actualId?.let(CageIdentity::explicit) ?: cid
                                            val cellMice = if (actualId == null) emptyList() else colony.mice.filter { it.cageId.equals(actualId, true) && isActiveForBoard(it.status) }
                                            val cellLitters = if (actualId == null) emptyList() else colony.litters.filter { it.cageId.equals(actualId, true) && it.count > 0 }
                                            BoardMatrixCell(
                                                cid = cid,
                                                cageObj = cageObj,
                                                cellMice = cellMice,
                                                cellLitters = cellLitters,
                                                weaningSelection = weaningSelection,
                                                duplicateToeKeys = duplicateToeKeys,
                                                selectedMouseIds = selection,
                                                onToggleMouse = toggleMouse,
                                                onOpenMouse = onSelectMouse,
                                                colWidth = colWidth,
                                                minHeight = cellMinHeight,
                                                compactMode = compactMode,
                                                isDragging = actualId != null && draggingCageId.equals(actualId, ignoreCase = true),
                                                isHoverTarget = hoverTargetSlot.equals(targetKey, ignoreCase = true),
                                                dragMode = dragMode,
                                                onPositioned = { rect -> dragItemBounds[targetKey] = rect },
                                                onDragStartAtRoot = { rootPos ->
                                                    if (actualId != null) {
                                                        draggingCageId = actualId
                                                        updateDragTargetAtRoot(rootPos)
                                                    }
                                                },
                                                onDragToRoot = updateDragTargetAtRoot,
                                                onDragFinish = finishMatrixDrag,
                                                onDragCancel = clearDragState,
                                                onClick = { if (actualId != null) activeCageId = actualId else { addCagePrefillSlotId = cid; showAddCage = true } }
                                            )
                                        }
                                    }
                                }
                            }

                            if (extraRackCages.isNotEmpty()) {
                                HorizontalDivider(color = SlateBorder)
                                Text(
                                    "本架新增 / 动态追加笼位 (${extraRackCages.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmeraldAccent
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(cellSpacing),
                                    verticalArrangement = Arrangement.spacedBy(cellSpacing)
                                ) {
                                    extraRackCages.forEach { extraCage ->
                                        val cellMice = colony.mice.filter { it.cageId.equals(extraCage.id, true) && isActiveForBoard(it.status) }
                                            .sortedWith { a, b ->
                                                val tCmp = naturalCompare(a.toeId.ifBlank { "zzzz" }, b.toeId.ifBlank { "zzzz" })
                                                if (tCmp != 0) tCmp else naturalCompare(a.id, b.id)
                                            }
                                        val cellLitters = colony.litters.filter { it.cageId.equals(extraCage.id, true) && it.count > 0 }
                                        BoardMatrixCell(
                                            cid = CageIdentity.display(extraCage),
                                            cageObj = extraCage,
                                            cellMice = cellMice,
                                            cellLitters = cellLitters,
                                            weaningSelection = weaningSelection,
                                            duplicateToeKeys = duplicateToeKeys,
                                            selectedMouseIds = selection,
                                            onToggleMouse = toggleMouse,
                                            onOpenMouse = onSelectMouse,
                                            colWidth = colWidth,
                                            minHeight = cellMinHeight,
                                            compactMode = compactMode,
                                            isDragging = draggingCageId.equals(extraCage.id, ignoreCase = true),
                                            isHoverTarget = hoverTargetSlot.equals(CageIdentity.explicit(extraCage.id), ignoreCase = true),
                                            dragMode = dragMode,
                                            onPositioned = { rect -> dragItemBounds[CageIdentity.explicit(extraCage.id)] = rect },
                                            onDragStartAtRoot = { rootPos ->
                                                draggingCageId = extraCage.id
                                                updateDragTargetAtRoot(rootPos)
                                            },
                                            onDragToRoot = updateDragTargetAtRoot,
                                            onDragFinish = finishMatrixDrag,
                                            onDragCancel = clearDragState,
                                            onClick = { activeCageId = extraCage.id }
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }

                // Floating drag-mode / active-drag guidance pill (only visible when dragging)
                androidx.compose.animation.AnimatedVisibility(
                    visible = dragMode || draggingCageId != null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .zIndex(8f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SlateSurface.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.65f)),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = if (draggingCageId != null) {
                                "拖到任意空位/笼位换位，或拖到上方架号改架"
                            } else {
                                "拖动调笼中 · 拖笼换位或移入空位 · 双指仍可缩放"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Floating zoom controls overlay at bottom-start (opposite AiAssistantLauncher at bottom-end)
                if (!((viewMode == "cards" || grid == null) && alignedMatrix.columns.isEmpty())) {
                    FloatingPhotoZoomOverlay(
                        zoomScale = zoomScale,
                        onZoomOut = {
                            val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                            applyPhotoZoomAt(0.80f, center, Offset.Zero)
                        },
                        onReset100 = {
                            val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                            applyPhotoZoomAt(1f / zoomScale.coerceAtLeast(0.01f), center, Offset.Zero)
                        },
                        onZoomIn = {
                            val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                            applyPhotoZoomAt(1.25f, center, Offset.Zero)
                        },
                        onFitScreen = { fitBoardToViewport(true) },
                        tagPrefix = "board",
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .zIndex(8f)
                    )
                }
            }
        }

        draggingCageId?.let { activeDragId ->
            val rel = dragPointerRoot - boardRootTopLeft - Offset(72f, 36f)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = IndigoPrimary.copy(alpha = 0.94f),
                border = BorderStroke(1.5.dp, EmeraldAccent),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .zIndex(20f)
                    .offset { IntOffset(rel.x.roundToInt(), rel.y.roundToInt()) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = when {
                            hoverTargetRack != null -> "$activeDragId → ${hoverTargetRack}号架"
                            hoverTargetSlot != null -> "$activeDragId ↔ $hoverTargetSlot"
                            else -> "拖动笼位 $activeDragId"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    activeCageId?.let { cid ->
        val cageObj = roomCages.find { it.id.equals(cid, true) }
            ?: colony.cages.find { it.id.equals(cid, true) }

        if (cageObj != null) CageDetailDialog(
            cage = cageObj,
            colony = colony,
            viewModel = viewModel,
            onSelectMouse = onSelectMouse,
            selectedMouseIds = selection,
            onToggleMouse = toggleMouse,
            onToggleGroup = toggleGroup,
            onClearSelection = { selectedMouseIds = arrayListOf() },
            onOpenBatch = openBatch,
            onOpenSingleBatch = { m -> batchMice = listOf(m) },
            onQuickAddMouse = onQuickAddMouse,
            onQuickAddLitter = onQuickAddLitter,
            onDismiss = { activeCageId = null }
        )
    }

    batchMice?.let { frozen ->
        BoardBatchDialog(frozen, colony, viewModel::applyBoardBatch,
            onSuccess = { selectedMouseIds = ArrayList(selectedMouseIds.filterNot { id -> frozen.any { it.id == id } }); batchMice = null },
            onDismiss = { batchMice = null })
    }

    if (showEditRackDialog) {
        val existingRack = if (!creatingNewRack) {
            colony.racks.find { it.zone == activeRoom && it.code.equals(activeRackNo, ignoreCase = true) }
        } else null
        var rackCodeInput by remember(showEditRackDialog, creatingNewRack, activeRackNo) {
            mutableStateOf(if (creatingNewRack) "" else activeRackNo)
        }
        var rackNameInput by remember(showEditRackDialog, creatingNewRack, existingRack) {
            mutableStateOf(existingRack?.name ?: if (creatingNewRack) "" else "${activeRackNo} 号笼架")
        }
        var rackCapInput by remember(showEditRackDialog, creatingNewRack, existingRack) {
            mutableStateOf((existingRack?.capacity ?: 32).toString())
        }

        AlertDialog(
            onDismissRequest = { showEditRackDialog = false },
            title = {
                Text(if (creatingNewRack) "在「$activeRoom」新建笼架" else "修改架号（当前：${activeRackNo}号架）")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rackCodeInput,
                        onValueChange = { rackCodeInput = it.uppercase() },
                        label = { Text("架号（可自由输入数字或字母，如 1 / 3 / K）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("board_rack_code_input")
                    )
                    OutlinedTextField(
                        value = rackNameInput,
                        onValueChange = { rackNameInput = it },
                        label = { Text("笼架名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    QuantityField(rackCapInput, { rackCapInput = it }, "设计笼位容量", min = 1, modifier = Modifier.fillMaxWidth())
                    if (!creatingNewRack) {
                        Text(
                            "保存后，当前分区中所有属于「${activeRackNo}号架」的笼位都会自动同步迁移到新架号。",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = rackCodeInput.isNotBlank() && (rackCapInput.toIntOrNull() ?: 0) in 1..1000,
                    onClick = {
                        val nextCode = rackCodeInput.trim().uppercase()
                        viewModel.upsertRack(
                            FacilityRack(
                                id = existingRack?.id ?: "",
                                code = nextCode,
                                name = rackNameInput.trim().ifBlank { "$nextCode 号笼架" },
                                zone = activeRoom,
                                type = existingRack?.type ?: "general",
                                capacity = rackCapInput.toIntOrNull() ?: 32,
                                description = existingRack?.description ?: "",
                                sortOrder = existingRack?.sortOrder ?: (availableRacks.size + 1)
                            ),
                            previousCode = if (creatingNewRack) null else activeRackNo
                        )
                        rackNo = nextCode
                        showEditRackDialog = false
                    },
                    modifier = Modifier.testTag("board_save_rack_btn")
                ) { Text("保存架号") }
            },
            dismissButton = {
                TextButton(onClick = { showEditRackDialog = false }) { Text("取消") }
            }
        )
    }

    litterActionTarget?.let { l ->
        LitterQuickManageDialog(
            litter = l,
            onAdjust = { remaining, delta -> viewModel.adjustLitterCounts(l.id, newRemaining = remaining, deadDelta = delta); litterActionTarget = null },
            onBatchWean = { batchNumLitter = l; litterActionTarget = null },
            onDetailedWean = { detailedLitter = l; litterActionTarget = null },
            onDismiss = { litterActionTarget = null }
        )
    }

    detailedLitter?.let { l ->
        WeanLitterDetailDialog(litter = l, colony = colony,
            onConfirm = { specs -> viewModel.weanLitterDetailed(l, specs); detailedLitter = null },
            onDismiss = { detailedLitter = null })
    }
    batchNumLitter?.let { l ->
        BatchNumberLitterDialog(
            litter = l,
            defaultTargetCage = CageIdentity.explicit(l.cageId),
            colony = colony,
            onConfirm = { specs ->
                viewModel.weanLitterDetailed(l, specs, com.example.data.ActionType.NUMBER_LITTER)
                batchNumLitter = null
            },
            onDismiss = { batchNumLitter = null }
        )
    }

    if (showArchiveDialog) {
        Dialog(onDismissRequest = { showArchiveDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 580.dp),
                shape = MaterialTheme.shapes.large,
                color = SlateSurface,
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("已归档 / 死亡 / 处死小鼠 (${archivedMice.size})", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { showArchiveDialog = false }) { Icon(Icons.Rounded.Close, contentDescription = "关闭归档列表") }
                    }
                    if (archivedMice.isEmpty()) {
                        EmptyStateCard("暂无归档小鼠", "没有记录为死亡或实验处死的小鼠", Icons.Rounded.Archive)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(archivedMice, key = { it.id }) { m ->
                                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(mousePrimaryLabel(m), style = MaterialTheme.typography.titleSmall)
                                                if (isZoneDuplicateMouse(m, allDuplicateToeKeys)) {
                                                    StatusPill("重号", AmberAccent)
                                                }
                                                MouseStatusBadge(m.status)
                                            }
                                            Text("ID:${m.id} · 原笼:${m.cageId} · ${m.genotype}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        }
                                        OutlinedButton(onClick = { viewModel.restoreMiceAlive(listOf(m.id)) }) {
                                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("恢复存活")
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

    if (showAddCage) {
        val suggestedId = remember(showAddCage, addCagePrefillSlotId, addCagePrefillColumn, activeRoom, activeRackNo, colony.cages) {
            val exactSlot = addCagePrefillSlotId
            if (!exactSlot.isNullOrBlank()) {
                exactSlot
            } else {
                val col = addCagePrefillColumn
                if (!col.isNullOrBlank() && col != "其他") {
                    suggestNextCageIdInColumn(activeRoom, activeRackNo, col, colony.cages)
                } else ""
            }
        }
        var newId by remember(showAddCage, suggestedId) { mutableStateOf(suggestedId) }
        var newZone by remember(showAddCage, activeRoom) { mutableStateOf(activeRoom) }
        val rackChoices = remember(colony, newZone) { collectRacksForZone(colony, newZone) }
        var newRackCode by remember(showAddCage, activeRackNo, newZone) {
            mutableStateOf(
                if (newZone == activeRoom) activeRackNo else (rackChoices.firstOrNull() ?: "1")
            )
        }
        var rackManuallyEdited by remember(showAddCage, newZone) {
            mutableStateOf(addCagePrefillSlotId != null || addCagePrefillColumn != null || newZone == activeRoom)
        }
        var newType by remember { mutableStateOf(CageType.NORMAL) }
        var newCap by remember { mutableStateOf("5") }
        var newNotes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddCage = false },
            title = { Text("新增笼位") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newId,
                        onValueChange = { raw ->
                            val clean = raw.uppercase()
                            newId = clean
                            if (!rackManuallyEdited) {
                                val inferred = CageLayoutHelper.resolvePhysicalRack(clean, newZone)
                                if (!inferred.isNullOrBlank()) {
                                    newRackCode = inferred
                                }
                            }
                        },
                        label = { Text("笼号（如 A1、B2、E4、1A4）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_cage_id_input")
                    )

                    Text("所属分区", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        allRooms.forEach { zName ->
                            FilterChip(
                                selected = newZone == zName,
                                onClick = {
                                    newZone = zName
                                    rackManuallyEdited = false
                                    val nextRacks = collectRacksForZone(colony, zName)
                                    val inferred = CageLayoutHelper.resolvePhysicalRack(newId, zName)
                                    newRackCode = inferred ?: nextRacks.firstOrNull() ?: ""
                                },
                                label = { Text(zName) }
                            )
                        }
                    }

                    Text("所属架号（可直接输入任意架号或点选）", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rackChoices.forEach { r ->
                            FilterChip(
                                selected = newRackCode.equals(r, ignoreCase = true),
                                onClick = {
                                    newRackCode = r
                                    rackManuallyEdited = true
                                },
                                label = { Text("${r}号架") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newRackCode,
                        onValueChange = {
                            newRackCode = it.uppercase()
                            rackManuallyEdited = true
                        },
                        label = { Text("架号（支持自由修改，如 1 / 2 / 3 / K）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_cage_rack_input")
                    )

                    Text("笼位类型", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CageType.ALL.forEach { t ->
                            FilterChip(selected = newType == t, onClick = { newType = t }, label = { Text(t) })
                        }
                    }
                    QuantityField(newCap, { newCap = it }, "额定容量", min = 1)
                    OutlinedTextField(value = newNotes, onValueChange = { newNotes = it }, label = { Text("备注") })
                }
            },
            confirmButton = {
                Button(
                    enabled = newId.isNotBlank() && (newCap.toIntOrNull() ?: 0) in 1..1000 && CageIdentity.slotMatches(colony.cages, newZone, newRackCode.trim(), newId).isEmpty(),
                    onClick = {
                        val finalRack = newRackCode.trim().uppercase()
                        viewModel.createCage(
                            Cage(
                                id = newId.trim().uppercase(),
                                type = newType,
                                zone = newZone,
                                capacity = newCap.toIntOrNull() ?: 5,
                                notes = newNotes.trim(),
                                rackCode = finalRack
                            )
                        )
                        room = newZone
                        if (finalRack.isNotBlank()) rackNo = finalRack
                        showAddCage = false
                    },
                    modifier = Modifier.testTag("confirm_add_cage_btn")
                ) { Text("保存笼位") }
            },
            dismissButton = { TextButton(onClick = { showAddCage = false }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun BoardMatrixCell(
    cid: String,
    cageObj: Cage?,
    cellMice: List<Mouse>,
    cellLitters: List<Litter>,
    weaningSelection: MutableList<String>? = null,
    duplicateToeKeys: Set<String> = emptySet(),
    selectedMouseIds: Set<String>,
    onToggleMouse: (Mouse) -> Unit,
    onOpenMouse: (Mouse) -> Unit,
    colWidth: androidx.compose.ui.unit.Dp,
    minHeight: androidx.compose.ui.unit.Dp,
    compactMode: Boolean,
    isDragging: Boolean,
    isHoverTarget: Boolean,
    dragMode: Boolean,
    onPositioned: (Rect) -> Unit,
    onDragStartAtRoot: (Offset) -> Unit,
    onDragToRoot: (Offset) -> Unit,
    onDragFinish: () -> Unit,
    onDragCancel: () -> Unit,
    onClick: () -> Unit
) {
    val picked = weaningSelection != null && cellLitters.any { it.id in weaningSelection }
    val pupSum = cellLitters.sumOf { it.count }
    val isOccupied = cageObj != null || cellMice.isNotEmpty() || pupSum > 0
    var cellCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Surface(
        onClick = {
            if (weaningSelection == null) onClick()
            else cellLitters.singleOrNull()?.let { if (!weaningSelection.remove(it.id)) weaningSelection.add(it.id) }
        },
        enabled = !dragMode && (weaningSelection == null || cellLitters.size == 1),
        shape = RoundedCornerShape(10.dp),
        color = when {
            picked -> EmeraldAccent.copy(alpha = 0.22f)
            isHoverTarget -> EmeraldAccent.copy(alpha = 0.22f)
            isOccupied -> SlateSurfaceContainer
            else -> SlateSurface
        },
        border = BorderStroke(
            width = if (isHoverTarget || isDragging) 2.dp else 1.dp,
            color = when {
                picked -> EmeraldAccent
                isHoverTarget -> EmeraldAccent
                isDragging -> IndigoLight
                cageObj != null && cellMice.size > cageObj.capacity -> AmberAccent
                pupSum > 0 -> EmeraldAccent.copy(alpha = 0.7f)
                isOccupied -> IndigoPrimary.copy(alpha = 0.55f)
                else -> SlateBorder.copy(alpha = 0.5f)
            }
        ),
        modifier = Modifier
            .width(colWidth)
            .heightIn(min = minHeight)
            .alpha(if (isDragging) 0.4f else 1f)
            .onGloballyPositioned { coords ->
                cellCoords = coords
                onPositioned(coords.boundsInRoot())
            }
            .pointerInput(cid, dragMode, isOccupied, weaningSelection != null) {
                if (weaningSelection != null) return@pointerInput
                if (dragMode) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val rootPos = cellCoords?.localToRoot(startOffset)
                            if (rootPos != null) onDragStartAtRoot(rootPos)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val rootPos = cellCoords?.localToRoot(change.position)
                            if (rootPos != null) onDragToRoot(rootPos)
                        },
                        onDragEnd = onDragFinish,
                        onDragCancel = onDragCancel
                    )
                } else if (isOccupied) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startOffset ->
                            val rootPos = cellCoords?.localToRoot(startOffset)
                            if (rootPos != null) onDragStartAtRoot(rootPos)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val rootPos = cellCoords?.localToRoot(change.position)
                            if (rootPos != null) onDragToRoot(rootPos)
                        },
                        onDragEnd = onDragFinish,
                        onDragCancel = onDragCancel
                    )
                }
            }
    ) {
        Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(cid, style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont, fontSize = 13.sp), color = if (isOccupied) IndigoLight else TextMuted, maxLines = 1)
                if (isOccupied) {
                    Text(
                        "${cellMice.size}${if (pupSum > 0) "+${pupSum}" else ""}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = EmeraldAccent,
                        maxLines = 1
                    )
                }
            }
            if (weaningSelection != null) {
                com.example.ui.components.BoardLitterRows(cellLitters, weaningSelection)
                return@Column
            }
            if (!compactMode && cageObj?.notes?.isNotBlank() == true) {
                Text(cageObj.notes, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (cellMice.isNotEmpty()) {
                if (compactMode) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        cellMice.forEach { m ->
                            val isDup = isZoneDuplicateMouse(m, duplicateToeKeys)
                            val color = when (m.gender) {
                                MouseGender.F -> FemalePink
                                MouseGender.M -> MaleBlue
                                else -> TextSecondary
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (m.id in selectedMouseIds) IndigoPrimary.copy(alpha = 0.35f) else color.copy(alpha = 0.14f),
                                border = BorderStroke(if (m.id in selectedMouseIds) 2.dp else if (isDup) 0.8.dp else 0.5.dp, if (m.id in selectedMouseIds) IndigoLight else if (isDup) AmberAccent.copy(alpha = 0.7f) else color.copy(alpha = 0.35f)),
                                modifier = Modifier.combinedClickable(enabled = !dragMode, onClick = { onToggleMouse(m) }, onDoubleClick = { onOpenMouse(m) })
                            ) {
                                Text(
                                    "${mouseCompactLabel(m)}${if (isDup) "·重" else ""}${genderSymbol(m.gender)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp),
                                    color = color,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        cellMice.forEach { m ->
                            val isDup = isZoneDuplicateMouse(m, duplicateToeKeys)
                            val color = when (m.gender) {
                                MouseGender.F -> FemalePink
                                MouseGender.M -> MaleBlue
                                else -> TextSecondary
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (m.id in selectedMouseIds) IndigoPrimary.copy(alpha = 0.35f) else color.copy(alpha = 0.14f),
                                border = BorderStroke(if (m.id in selectedMouseIds) 2.dp else if (isDup) 0.8.dp else 0.5.dp, if (m.id in selectedMouseIds) IndigoLight else if (isDup) AmberAccent.copy(alpha = 0.7f) else color.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().combinedClickable(enabled = !dragMode, onClick = { onToggleMouse(m) }, onDoubleClick = { onOpenMouse(m) })
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${mouseToeDisplay(m)}${if (isDup) "#${m.id.takeLast(3)}" else ""} ${genderSymbol(m.gender)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                                        color = color,
                                        maxLines = 1
                                    )
                                    if (m.genotype.isNotBlank()) {
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            m.genotype,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (cellLitters.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    cellLitters.forEach { l ->
                        val age = ageInDays(l.birthDate)
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = AmberAccent.copy(alpha = 0.14f),
                            border = BorderStroke(0.5.dp, AmberAccent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                "${litterLabel(l.id)}:${l.count}仔${age?.let { "(${it}d)" } ?: ""}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = AmberAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ===== Enlarged D1-Style Cage Detail Dialog =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CageDetailDialog(
    cage: Cage,
    colony: ColonySnapshot,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    selectedMouseIds: Set<String>,
    onToggleMouse: (Mouse) -> Unit,
    onToggleGroup: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onOpenBatch: () -> Unit,
    onOpenSingleBatch: (Mouse) -> Unit,
    onQuickAddMouse: (String) -> Unit,
    onQuickAddLitter: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cageMice = remember(colony.mice, cage.id) {
        colony.mice.filter { it.cageId.equals(cage.id, true) && isMouseAlive(it.status) }
            .sortedWith { a, b ->
                val tCmp = naturalCompare(a.toeId.ifBlank { "zzzz" }, b.toeId.ifBlank { "zzzz" })
                if (tCmp != 0) tCmp else naturalCompare(a.id, b.id)
            }
    }
    val duplicateToeKeys = remember(colony.mice) {
        computeZoneDuplicateMouseIds(colony.mice, aliveOnly = true)
    }
    val cageLitters = remember(colony.litters, cage.id) {
        colony.litters.filter { it.cageId.equals(cage.id, true) }
    }

    var showSettingsPanel by remember { mutableStateOf(false) }
    var editZone by remember(cage) { mutableStateOf(cage.zone) }
    var editRackCode by remember(cage) {
        mutableStateOf(cage.rackCode.ifBlank { DataCenterExporter.resolveCagePlacement(cage).rackNo })
    }
    var replacement by remember(cage) { mutableStateOf<Pair<Cage, Cage>?>(null) }
    replacement?.let { (change, target) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { replacement = null },
            title = { Text("替换空笼？") },
            text = { Text("将删除空笼 " + CageIdentity.qualified(target) + " 及其备注：" + target.notes.ifBlank { "无" } + "。保留当前笼及其关联记录。") },
            confirmButton = { TextButton(onClick = {
                viewModel.upsertCage(change, target)
                replacement = null
                showSettingsPanel = false
            }) { Text("确认替换") } },
            dismissButton = { TextButton(onClick = { replacement = null }) { Text("取消") } }
        )
    }
    var editLabel by remember(cage) { mutableStateOf(CageIdentity.display(cage)) }
    var editType by remember(cage) { mutableStateOf(cage.type) }
    var editCap by remember(cage) { mutableStateOf(cage.capacity.toString()) }
    var editNotes by remember(cage) { mutableStateOf(cage.notes) }

    var litterActionTarget by remember { mutableStateOf<Litter?>(null) }
    var batchNumLitter by remember { mutableStateOf<Litter?>(null) }
    var detailedLitter by remember { mutableStateOf<Litter?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.98f)
                .fillMaxHeight(0.92f),
            shape = MaterialTheme.shapes.large,
            color = SlateBgSurfaceFallback(),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(cage.zone, IndigoPrimary)
                        val rackDisplay = cage.rackCode.ifBlank { DataCenterExporter.resolveCagePlacement(cage).rackNo }
                        Surface(
                            onClick = { showSettingsPanel = !showSettingsPanel },
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (rackDisplay.isNotBlank() && rackDisplay != "OTHER") "${rackDisplay}架 · 改架" else "设置架号",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldAccent
                                )
                                Icon(Icons.Rounded.Edit, contentDescription = "修改架号", tint = EmeraldAccent, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭笼位详情")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedMouseIds.isNotEmpty()) {
                        val single = colony.mice.singleOrNull { it.id in selectedMouseIds }
                        BoardSelectionBar(selectedMouseIds.size, onClearSelection,
                            single?.let { m -> { onSelectMouse(m) } }, onOpenBatch)
                    }
                    RichCageDetailCard(
                        cage = cage,
                        selectedMouseIds = selectedMouseIds,
                        onToggleMouse = onToggleMouse,
                        onToggleGroup = onToggleGroup,
                        mice = cageMice,
                        litters = cageLitters,
                        duplicateToeKeys = duplicateToeKeys,
                        showTransferAction = true,
                        onSelectMouse = onSelectMouse,
                        onTransferMouse = onOpenSingleBatch,
                        onQuickAddMouse = { onQuickAddMouse(CageIdentity.explicit(cage.id)) },
                        onQuickAddLitter = { onQuickAddLitter(CageIdentity.explicit(cage.id)) },
                        onManageLitter = { litterActionTarget = it },
                        onOpenSettings = { showSettingsPanel = !showSettingsPanel }
                    )

                    AnimatedVisibility(visible = showSettingsPanel) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("笼位参数与架位设置", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                                OutlinedTextField(editLabel, { editLabel = it.uppercase() }, label = { Text("显示笼号（仅本架唯一）") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                Text("所属分区", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    colony.zones.forEach { z ->
                                        FilterChip(
                                            selected = editZone == z.name,
                                            onClick = {
                                                editZone = z.name
                                                val zoneRacks = collectRacksForZone(colony, z.name)
                                                if (editRackCode !in zoneRacks) {
                                                    editRackCode = zoneRacks.firstOrNull() ?: ""
                                                }
                                            },
                                            label = { Text(z.name) }
                                        )
                                    }
                                }

                                val rackChoices = remember(colony, editZone) { collectRacksForZone(colony, editZone) }
                                Text("所属架号（可点击或直接输入任意架号）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rackChoices.forEach { r ->
                                        FilterChip(
                                            selected = editRackCode.equals(r, ignoreCase = true),
                                            onClick = { editRackCode = r },
                                            label = { Text("${r}号架") }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = editRackCode,
                                    onValueChange = { editRackCode = it.uppercase() },
                                    label = { Text("架号前缀（可直接修改）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("detail_rack_code_input")
                                )

                                Text("笼位类型", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CageType.ALL.forEach { t ->
                                        FilterChip(selected = editType == t, onClick = { editType = t }, label = { Text(t) })
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    QuantityField(editCap, { editCap = it }, "容量", min = 1, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(
                                        value = editNotes,
                                        onValueChange = { editNotes = it },
                                        label = { Text("笼位备注") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.deleteCage(cage.id); onDismiss() },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("删除笼位")
                                    }
                                    Button(
                                        enabled = editLabel.isNotBlank() && (editCap.toIntOrNull() ?: 0) in 1..1000,
                                        onClick = {
                                            val change = cage.copy(
                                                    label = editLabel,
                                                    zone = editZone,
                                                    rackCode = editRackCode.trim().uppercase(),
                                                    type = editType,
                                                    capacity = editCap.toIntOrNull() ?: 5,
                                                    notes = editNotes
                                                )
                                            val other = colony.cages.firstOrNull { it.id != cage.id && CageIdentity.sameSlot(change, it) }
                                            when {
                                                other == null -> {
                                                    viewModel.upsertCage(change)
                                                    showSettingsPanel = false
                                                }
                                                colony.mice.any { it.cageId.equals(other.id, true) } ||
                                                    colony.litters.any { it.cageId.equals(other.id, true) } ->
                                                    viewModel.showNotice("目标笼仍关联小鼠或出生窝，请先移走关联记录")
                                                else -> replacement = change to other
                                            }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_cage_detail_btn")
                                    ) { Text("保存笼位设置") }
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
            }
        }
    }

    litterActionTarget?.let { l ->
        LitterQuickManageDialog(
            litter = l,
            onAdjust = { remaining, delta -> viewModel.adjustLitterCounts(l.id, newRemaining = remaining, deadDelta = delta); litterActionTarget = null },
            onBatchWean = { batchNumLitter = l; litterActionTarget = null },
            onDetailedWean = { detailedLitter = l; litterActionTarget = null },
            onDismiss = { litterActionTarget = null }
        )
    }

    detailedLitter?.let { l ->
        WeanLitterDetailDialog(litter = l, colony = colony,
            onConfirm = { specs -> viewModel.weanLitterDetailed(l, specs); detailedLitter = null },
            onDismiss = { detailedLitter = null })
    }
    batchNumLitter?.let { l ->
        BatchNumberLitterDialog(
            litter = l,
            defaultTargetCage = CageIdentity.explicit(cage.id),
            colony = colony,
            onConfirm = { specs ->
                viewModel.weanLitterDetailed(l, specs, com.example.data.ActionType.NUMBER_LITTER)
                batchNumLitter = null
            },
            onDismiss = { batchNumLitter = null }
        )
    }
}

@Composable
private fun SlateBgSurfaceFallback() = SlateSurfaceContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LitterQuickManageDialog(
    litter: Litter,
    onAdjust: (Int?, Int) -> Unit,
    onBatchWean: () -> Unit,
    onDetailedWean: () -> Unit,
    onDismiss: () -> Unit
) {
    val age = ageInDays(litter.birthDate)
    var mode by remember(litter.id) { mutableStateOf("") }
    var number by remember(mode) { mutableStateOf(if (mode == "correct" || mode == "remaining") litter.count.toString() else "1") }
    val quantity = number.toIntOrNull()
    val valid = when (mode) {
        "death" -> quantity != null && quantity in 1..litter.count
        "remaining" -> quantity != null && quantity in 0 until litter.count
        "undo" -> quantity != null && quantity in 1..litter.deadCount
        "correct" -> quantity != null && quantity >= 0 && quantity.toLong() + litter.deadCount + litter.weanedCount <= Int.MAX_VALUE
        else -> false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("未编号幼鼠 · ${litterLabel(litter.id)}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("笼号 ${litter.cageId} · 出生 ${litter.birthDate} · ${age?.let { "${it} 日龄" } ?: "日龄未知"}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("剩余未编号 ${litter.count} 只", style = MaterialTheme.typography.titleLarge, color = AmberAccent)
                Text("出生 ${litter.birthCount} · 已建档 ${litter.weanedCount} · 离乳前死亡 ${litter.deadCount}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(color = SlateBorder)
                Button(onClick = onBatchWean, enabled = litter.count > 0, modifier = Modifier.fillMaxWidth()) { Text("连续剪趾号编号建档") }
                OutlinedButton(onClick = onDetailedWean, enabled = litter.count > 0, modifier = Modifier.fillMaxWidth()) { Text("逐只录入 / 离乳分笼") }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == "death", onClick = { mode = "death" }, enabled = litter.count > 0, label = { Text("登记死亡") })
                    FilterChip(selected = mode == "remaining", onClick = { mode = "remaining" }, enabled = litter.count > 0, label = { Text("填写剩余") })
                    FilterChip(selected = mode == "undo", onClick = { mode = "undo" }, enabled = litter.deadCount > 0, label = { Text("撤销死亡") })
                    FilterChip(selected = mode == "correct", onClick = { mode = "correct" }, label = { Text("盘点数量修正") })
                }
                if (mode.isNotEmpty()) {
                    QuantityField(number, { number = it }, when (mode) { "death" -> "本次死亡只数"; "undo" -> "误记死亡只数"; else -> "实际剩余未编号只数" },
                        min = if (mode == "death" || mode == "undo") 1 else 0,
                        max = when(mode) { "death", "remaining" -> litter.count; "undo" -> litter.deadCount; else -> 1000 },
                        modifier = Modifier.fillMaxWidth())
                    if (valid && quantity != null) {
                        val remaining = when (mode) { "death" -> litter.count - quantity; "undo" -> litter.count + quantity; else -> quantity }
                        Text("保存后剩余未编号：$remaining 只" + if (mode == "correct") "（同步修正出生总数，不新增死亡）" else if (mode == "remaining") "（登记死亡 ${litter.count - quantity} 只）" else "",
                            color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (mode.isNotEmpty()) Button(enabled = valid, onClick = {
                val n = quantity ?: return@Button
                when (mode) { "death" -> onAdjust(null, n); "remaining" -> onAdjust(null, litter.count - n); "undo" -> onAdjust(null, -n); else -> onAdjust(n, 0) }
            }) { Text("确认记录") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun BatchNumberLitterDialog(
    litter: Litter,
    defaultTargetCage: String,
    colony: ColonySnapshot,
    onConfirm: (List<ColonyRepository.PupWeanSpec>) -> Unit,
    onDismiss: () -> Unit
) {
    val cageMice = remember(colony.mice, litter.cageId) {
        colony.mice.filter { it.cageId.equals(litter.cageId, true) && isMouseAlive(it.status) }
    }
    var startInput by remember { mutableStateOf("") }
    var countInput by remember { mutableStateOf(litter.count.toString()) }
    var targetCage by remember { mutableStateOf(defaultTargetCage) }
    val previewIds = remember(startInput, countInput) {
        val count = countInput.toIntOrNull() ?: 0
        if (count in 1..litter.count && startInput.isNotBlank()) buildNumberedIds(startInput, count) else emptyList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("一键编号建卡（窝 ${litterLabel(litter.id)}）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startInput,
                    onValueChange = { startInput = it },
                    label = { Text("起始剪趾号（如 620 或 0620，可与已有剪趾号重复）") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = countInput,
                    onValueChange = { countInput = it },
                    label = { Text("建卡数量") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = targetCage,
                    onValueChange = { targetCage = it.uppercase() },
                    label = { Text("目标笼位") },
                    singleLine = true
                )
                if (previewIds.isNotEmpty()) {
                    Text(
                        "将生成剪趾号：${previewIds.first()} ~ ${previewIds.last()}（共 ${previewIds.size} 只，系统自动分配唯一内部ID）",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldAccent
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = previewIds.isNotEmpty() && previewIds.size <= litter.count && targetCage.isNotBlank(),
                onClick = {
                    val strain = colony.mice.firstOrNull { it.id == litter.damId || it.id == litter.sireId }?.strain.orEmpty()
                    val specs = previewIds.map { toe ->
                        ColonyRepository.PupWeanSpec(
                            toeId = toe,
                            gender = MouseGender.UNKNOWN,
                            targetCage = targetCage,
                            genotype = "待鉴定",
                            strain = strain
                        )
                    }
                    onConfirm(specs)
                }
            ) { Text("确认建卡") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
