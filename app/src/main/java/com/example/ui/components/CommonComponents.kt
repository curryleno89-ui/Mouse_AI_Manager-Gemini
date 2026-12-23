package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.sp
import com.example.data.Cage
import com.example.data.CageIdentity
import com.example.data.CageTreeNode
import com.example.data.CageType
import com.example.data.DataCenterExporter
import com.example.data.ExecutionResult
import com.example.data.FacilityRack
import com.example.data.FacilityZone
import com.example.data.Litter
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.PendingConfirmation
import com.example.data.ProposedAction
import com.example.data.ageInDays
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.genderSymbol
import com.example.data.isZoneDuplicateMouse
import com.example.data.isMouseAlive
import com.example.data.litterLabel
import com.example.data.mouseToeDisplay
import com.example.data.naturalCompare
import com.example.data.shortDate
import com.example.ui.AiUiState
import org.json.JSONArray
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
import java.time.LocalDate

private fun visibleActionParams(action: ProposedAction): String {
    val p = action.payloadObj()
    listOf("_targets", "_locations", "_occupants", "ambiguousCandidates").forEach { p.remove(it) }
    return p.toString()
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun GenderBadge(gender: String, modifier: Modifier = Modifier) {
    val (label, color) = when (gender.uppercase()) {
        MouseGender.F -> "♀ 母" to FemalePink
        MouseGender.M -> "♂ 公" to MaleBlue
        else -> "? 未知" to TextSecondary
    }
    StatusPill(label, color, modifier)
}

@Composable
fun MouseStatusBadge(status: String, modifier: Modifier = Modifier) {
    val color = when {
        status == "配繁" -> VioletAccent
        status == "待离乳" -> AmberAccent
        status == "已离乳" -> IndigoLight
        !isMouseAlive(status) -> RoseError
        else -> EmeraldAccent
    }
    StatusPill(status.ifBlank { "存活" }, color, modifier)
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
            }
        }
    }
}

@Composable
fun EmptyStateCard(title: String, subtitle: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = TextMuted, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

// ===== Toe / Ear Clipping Calculator =====

@Composable
fun ToeClippingCalculatorCard(
    defaultPrefix: String = "",
    onApplyId: (calculatedId: String, numericCode: Int) -> Unit
) {
    var prefix by remember(defaultPrefix) { mutableStateOf(defaultPrefix) }
    var selectedToes by remember { mutableStateOf(emptySet<Int>()) }

    val totalCode = selectedToes.sum()
    val formattedNum = if (totalCode > 0) totalCode.toString().padStart(4, '0') else "0001"
    val finalId = "$prefix$formattedNum"

    fun toggle(v: Int) {
        selectedToes = if (v in selectedToes) selectedToes - v else selectedToes + v
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.4f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = IndigoLight, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("剪脚趾 / 剪耳编号推算器", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                }
                TextButton(onClick = { selectedToes = emptySet() }, modifier = Modifier.testTag("toe_calc_reset")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "重置剪趾计算器", modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("重置", style = MaterialTheme.typography.labelSmall)
                }
            }

            ToeGroupRow("右前肢（个位 +1~+4）", listOf(1, 2, 3, 4), selectedToes, IndigoPrimary, ::toggle)
            ToeGroupRow("左前肢（十位 +10~+40）", listOf(10, 20, 30, 40), selectedToes, IndigoPrimary, ::toggle)
            ToeGroupRow("右后肢（百位 +100~+400）", listOf(100, 200, 300, 400), selectedToes, EmeraldAccent, ::toggle)
            ToeGroupRow("左后肢（千位 +1000~+4000）", listOf(1000, 2000, 3000, 4000), selectedToes, EmeraldAccent, ::toggle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("", "A-", "B-", "C57-").forEach { p ->
                    FilterChip(
                        selected = prefix == p,
                        onClick = { prefix = p },
                        label = { Text(if (p.isEmpty()) "纯数字" else p, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateSurfaceVariant, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("物理编号 #$totalCode", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                    Text(finalId, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFont), color = EmeraldAccent)
                }
                Button(
                    onClick = { onApplyId(finalId, totalCode) },
                    modifier = Modifier.testTag("toe_calc_apply"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("填入编号")
                }
            }
        }
    }
}

@Composable
private fun ToeGroupRow(
    title: String,
    values: List<Int>,
    selected: Set<Int>,
    activeColor: Color,
    onToggle: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            values.forEach { v ->
                val isSelected = v in selected
                Surface(
                    onClick = { onToggle(v) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) activeColor else SlateSurfaceVariant,
                    border = BorderStroke(1.dp, if (isSelected) activeColor else SlateBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(
                            "+$v",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) Color.White else TextSecondary
                        )
                    }
                }
            }
        }
    }
}

// ===== 3-Level Cage Tree Picker Dialog =====

@Composable
fun CageTreePickerDialog(
    cages: List<Cage>,
    mice: List<Mouse>,
    zones: List<FacilityZone>,
    racks: List<FacilityRack>,
    currentCageId: String,
    onSelect: (cageId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var manualCage by remember(currentCageId) { mutableStateOf(currentCageId) }
    val manualResolution = remember(cages, manualCage) { runCatching { CageIdentity.resolve(cages, manualCage) } }
    val tree = remember(cages, mice, zones, racks) {
        DataCenterExporter.buildCageTree(cages, mice, zones, racks)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 620.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("选择目标笼位（分区 → 笼架 → 笼号）", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭笼位选择器")
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("搜索笼号或分区") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualCage,
                        onValueChange = { manualCage = it.uppercase() },
                        label = { Text("或直接输入/新建笼号") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (manualCage.isNotBlank() && manualResolution.isSuccess) onSelect(manualResolution.getOrNull()?.id?.let(CageIdentity::explicit) ?: manualCage.trim().uppercase())
                        },
                        enabled = manualCage.isNotBlank() && manualResolution.isSuccess,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("确定")
                    }
                }

                manualResolution.exceptionOrNull()?.let { Text(it.message ?: "请选择明确笼位", color = RoseError, style = MaterialTheme.typography.labelSmall) }
                HorizontalDivider(color = SlateBorder)

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(tree, key = { it.id }) { zoneNode ->
                        ZoneTreeSection(zoneNode, search.trim().lowercase(), currentCageId, onSelect)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneTreeSection(
    node: CageTreeNode,
    query: String,
    currentCageId: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember(query) { mutableStateOf(true) }
    val hasLeafMatch = remember(node, query) {
        if (query.isEmpty()) true
        else node.label.lowercase().contains(query) ||
            node.children.any { rack ->
                rack.label.lowercase().contains(query) ||
                    (rack.cageId?.lowercase()?.contains(query) == true) ||
                    rack.children.any { it.label.lowercase().contains(query) }
            }
    }
    if (!hasLeafMatch) return

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(node.label, style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                    Text(node.meta, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TextSecondary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    node.children.forEach { child ->
                        if (child.cageId != null) {
                            CageLeafChip(child, currentCageId, onSelect)
                        } else {
                            RackTreeBranch(child, query, currentCageId, onSelect)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RackTreeBranch(
    rackNode: CageTreeNode,
    query: String,
    currentCageId: String,
    onSelect: (String) -> Unit
) {
    val visibleLeaves = remember(rackNode, query) {
        if (query.isEmpty() || rackNode.label.lowercase().contains(query)) rackNode.children
        else rackNode.children.filter { it.label.lowercase().contains(query) }
    }
    if (visibleLeaves.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(rackNode.label, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Text(rackNode.meta, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            visibleLeaves.forEach { leaf ->
                CageLeafChip(leaf, currentCageId, onSelect)
            }
        }
    }
}

@Composable
private fun CageLeafChip(
    leaf: CageTreeNode,
    currentCageId: String,
    onSelect: (String) -> Unit
) {
    val cid = leaf.cageId ?: return
    val isCurrent = cid.equals(currentCageId.removePrefix("@"), ignoreCase = true)
    Surface(
        onClick = { onSelect(CageIdentity.explicit(cid)) },
        shape = RoundedCornerShape(8.dp),
        color = if (isCurrent) IndigoPrimary.copy(alpha = 0.25f) else SlateSurfaceVariant,
        border = BorderStroke(1.dp, if (isCurrent) IndigoPrimary else SlateBorder),
        modifier = Modifier.heightIn(min = 42.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(leaf.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            if (leaf.meta.isNotBlank()) {
                Text(leaf.meta, style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
            }
        }
    }
}

// ===== AI Command Bar + Error Card + Templates Sheet =====

@Composable
fun AiCommandBar(
    prompt: String,
    onPromptChange: (String) -> Unit,
    aiState: AiUiState,
    onSubmitGemini: () -> Unit,
    onSubmitRuleEngine: () -> Unit,
    onOpenTemplates: () -> Unit,
    onDismissError: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            color = SlateSurfaceContainer,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = onPromptChange,
                        placeholder = {
                            Text(
                                "输入科研指令（如：E3新增545，546；或 L241 死亡）",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_prompt_input")
                    )
                    IconButton(
                        onClick = onOpenTemplates,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_templates_button")
                    ) {
                        Icon(Icons.Rounded.GridView, contentDescription = "指令模板库", tint = IndigoLight)
                    }
                    Button(
                        onClick = onSubmitGemini,
                        enabled = prompt.isNotBlank() && aiState !is AiUiState.Loading && aiState !is AiUiState.Streaming,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_submit_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        if (aiState is AiUiState.Loading || aiState is AiUiState.Streaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送 AI 解析", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI 解析")
                        }
                    }
                }
                if (aiState is AiUiState.Streaming) {
                    Text(
                        "Gemini AI 正在流式解析科研指令（已接收 ${aiState.charsCount} 字符）…",
                        style = MaterialTheme.typography.labelSmall,
                        color = IndigoLight
                    )
                }
            }
        }

        if (aiState is AiUiState.Error) {
            Card(
                colors = CardDefaults.cardColors(containerColor = RoseError.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, RoseError.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = RoseError)
                        Text(
                            "Gemini AI 调用失败：${aiState.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭错误提示", tint = TextSecondary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onSubmitGemini, modifier = Modifier.heightIn(min = 44.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("重试 Gemini")
                        }
                        Button(
                            onClick = onSubmitRuleEngine,
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("fallback_rule_button")
                        ) {
                            Icon(Icons.Rounded.Rule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("改用本地规则引擎")
                        }
                    }
                }
            }
        }
    }
}

data class AiTemplateItem(val category: String, val label: String, val prompt: String)

val AI_INSTRUCTION_TEMPLATES = listOf(
    AiTemplateItem("建卡录入", "多鼠带属性建卡", "D7笼录入三只小鼠，雄性，剪趾编号分别是0620、0621；基因型都是Tmprss2 F/F，品系是Tmprss2-flox，出生日期是2026-07-21"),
    AiTemplateItem("建卡录入", "连号快速建档", "A7新增630-633号，635号小鼠"),
    AiTemplateItem("换笼转移", "整笼换笼", "D2的全部小鼠换到D4笼"),
    AiTemplateItem("换笼转移", "指定个体调笼", "将E3笼的0542、0543号小鼠转移到E1笼"),
    AiTemplateItem("窝与离乳", "新窝出生登记", "E2笼新生8只幼鼠，窝号L242，出生日期2026-12-10"),
    AiTemplateItem("窝与离乳", "更新窝数 / 离乳", "L241还剩5只；239窝离乳2只公2只母放到C2"),
    AiTemplateItem("基因鉴定", "批量PCR基因型", "ErbB4-flox F/F、Villin-Cre +/- 的小鼠为 544、560；+/+、Villin-Cre -/- 的小鼠为 561"),
    AiTemplateItem("属性与死亡", "更正性别 / 处死", "把560的性别改成公；561判定为处死"),
    AiTemplateItem("属性与死亡", "撤销误标死亡", "撤销 M-2026-000010 的死亡状态，恢复存活")
)

@Composable
fun AiTemplatesSheetDialog(
    onPickTemplate: (prompt: String, runRuleDirectly: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 580.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = IndigoLight)
                        Spacer(Modifier.width(8.dp))
                        Text("科研自然语言指令模板库", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭模板库")
                    }
                }
                Text("点击模板自动填入顶部 AI 解析栏，支持一次连续输入多行批处理指令。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AI_INSTRUCTION_TEMPLATES) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickTemplate(item.prompt, false) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusPill(item.category, IndigoLight)
                                    Text(item.label, style = MaterialTheme.typography.titleSmall)
                                }
                                Text(item.prompt, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ===== Pending Confirmation Review Dialog (Human-in-the-loop) =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmationReviewDialog(
    confirmation: PendingConfirmation,
    onUpdateAction: (ProposedAction) -> Unit,
    onRemoveAction: (String) -> Unit,
    onResolveCandidate: (actionId: String, queryRef: String, chosenMouseId: String) -> Unit = { _, _, _ -> },
    onConfirm: () -> Unit,
    onReject: () -> Unit
) {
    var editingAction by remember { mutableStateOf<ProposedAction?>(null) }

    Dialog(onDismissRequest = onReject, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("科研指令二次复核确认", style = MaterialTheme.typography.titleMedium)
                            StatusPill(
                                if (confirmation.parseSource == "ai") "在线 AI (${confirmation.modelUsed})" else "规则引擎",
                                if (confirmation.parseSource == "ai") IndigoLight else AmberAccent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("原始指令：${confirmation.originalPrompt}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                    border = BorderStroke(1.dp, SlateBorder)
                ) {
                    Text(
                        confirmation.parsedSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldAccent,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(confirmation.actions, key = { it.id }) { act ->
                        val payloadObj = remember(act.payloadJson) { act.payloadObj() }
                        val ambiguousArr = remember(payloadObj) { payloadObj.optJSONArray("ambiguousCandidates") ?: JSONArray() }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (act.needsClarification) AmberAccent.copy(alpha = 0.1f) else SlateSurfaceContainer
                            ),
                            border = BorderStroke(1.dp, if (act.needsClarification) AmberAccent else SlateBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(act.type, IndigoLight)
                                    Row {
                                        IconButton(onClick = { editingAction = act }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "编辑动作参数", tint = TextSecondary)
                                        }
                                        IconButton(onClick = { onRemoveAction(act.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "移除该操作", tint = RoseError)
                                        }
                                    }
                                }
                                Text(act.summary, style = MaterialTheme.typography.bodyMedium)
                                payloadObj.optJSONObject("_locations")?.let { locations ->
                                    for ((field, title) in listOf("sourceCage" to "源笼", "targetCage" to "目标笼", "cageId" to "笼位")) {
                                        if (locations.has(field)) Text(title + " · " + locations.getString(field))
                                    }
                                }
                                payloadObj.optJSONObject("_targets")?.let { targets ->
                                    Text("涉及个体 · " + targets.keys().asSequence().joinToString("、"))
                                }
                                if (act.needsClarification && act.clarificationPrompt.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(16.dp))
                                        Text(act.clarificationPrompt, style = MaterialTheme.typography.bodySmall, color = AmberAccent)
                                    }
                                }
                                if (ambiguousArr.length() > 0) {
                                    for (gIdx in 0 until ambiguousArr.length()) {
                                        val group = ambiguousArr.optJSONObject(gIdx) ?: continue
                                        val qRef = group.optString("queryRef")
                                        val candidates = group.optJSONArray("candidates") ?: JSONArray()
                                        if (qRef.isNotBlank() && candidates.length() > 0) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    when (qRef) {
                                                        "cage:sourceCage" -> "选择源笼"
                                                        "cage:targetCage" -> "选择目标笼"
                                                        "cage:cageId" -> "选择操作笼位"
                                                        else -> "剪趾号 $qRef · 选择具体个体"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AmberAccent
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    for (cIdx in 0 until candidates.length()) {
                                                        val cand = candidates.optJSONObject(cIdx) ?: continue
                                                        val mid = cand.optString("mouseId").ifBlank { cand.optString("cageId") }
                                                        val label = cand.optString("displayLabel").ifBlank { mid }
                                                        Surface(
                                                            onClick = { onResolveCandidate(act.id, qRef, mid) },
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = IndigoPrimary.copy(alpha = 0.16f),
                                                            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.6f)),
                                                            modifier = Modifier
                                                                .heightIn(min = 40.dp)
                                                                .testTag("clarify_candidate_${act.id}_$mid")
                                                        ) {
                                                            Text(
                                                                label,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = IndigoLight,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(
                                    "参数：" + visibleActionParams(act),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_reject_button")
                    ) {
                        Text("放弃写入")
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = !confirmation.hasClarificationNeeded && confirmation.actions.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = SlateSurface),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_execute_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (confirmation.hasClarificationNeeded) "请先核对待澄清项"
                            else "确认写入 (${confirmation.actions.size})"
                        )
                    }
                }
            }
        }
    }

    editingAction?.let { act ->
        var summary by remember(act) { mutableStateOf(act.summary) }
        var payloadJson by remember(act) { mutableStateOf(visibleActionParams(act)) }
        AlertDialog(
            onDismissRequest = { editingAction = null },
            title = { Text("微调操作参数 (${act.type})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("操作摘要") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = payloadJson,
                        onValueChange = { payloadJson = it },
                        label = { Text("JSON 参数") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateAction(act.copy(summary = summary, payloadJson = payloadJson, needsClarification = false))
                    editingAction = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingAction = null }) { Text("取消") }
            }
        )
    }
}

@Composable
fun ExecutionSuccessCard(result: ExecutionResult, onDismiss: () -> Unit) {
    val accent = if (result.committed) EmeraldAccent else RoseError
    Card(
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.14f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (result.committed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, contentDescription = null, tint = accent)
                    Spacer(Modifier.width(6.dp))
                    Text(result.summary, style = MaterialTheme.typography.titleSmall, color = accent)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭执行反馈", tint = TextSecondary)
                }
            }
            result.logs.take(5).forEach { log ->
                Text("• ${log.details}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// ===== Shared Fullscreen Toggle Button =====

@Composable
fun FullscreenToggleButton(
    isFullscreen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "fullscreen_toggle_btn"
) {
    OutlinedButton(
        onClick = onToggle,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        border = BorderStroke(1.dp, if (isFullscreen) EmeraldAccent else SlateBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .testTag(testTag)
    ) {
        Icon(
            if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
            contentDescription = if (isFullscreen) "退出全屏" else "全屏显示",
            modifier = Modifier.size(16.dp),
            tint = if (isFullscreen) EmeraldAccent else IndigoLight
        )
        Spacer(Modifier.width(3.dp))
        Text(
            if (isFullscreen) "退出" else "全屏",
            style = MaterialTheme.typography.labelSmall,
            color = if (isFullscreen) EmeraldAccent else IndigoLight
        )
    }
}

// ===== D1-Style Rich Cage Detail Card (Matched to Reference Layout) =====

@Composable
fun RichCageDetailCard(
    cage: Cage,
    mice: List<Mouse>,
    litters: List<Litter>,
    weaningSelection: MutableList<String>? = null,
    modifier: Modifier = Modifier,
    highlightedMouseId: String? = null,
    selectedMouseIds: Set<String> = emptySet(),
    onToggleMouse: ((Mouse) -> Unit)? = null,
    onToggleGroup: ((List<String>) -> Unit)? = null,
    duplicateToeKeys: Set<String> = emptySet(),
    showTransferAction: Boolean = false,
    dragMode: Boolean = false,
    compact: Boolean = false,
    scaleFactor: Float = 1f,
    onSelectMouse: (Mouse) -> Unit,
    onTransferMouse: ((Mouse) -> Unit)? = null,
    onQuickAddMouse: () -> Unit,
    onQuickAddLitter: () -> Unit,
    onManageLitter: (Litter) -> Unit,
    onOpenSettings: () -> Unit
) {
    val s = scaleFactor.coerceIn(0.45f, 2.20f)
    val isDense = compact || s < 0.72f
    val resolvedDupKeys = remember(mice, duplicateToeKeys) {
        duplicateToeKeys + computeZoneDuplicateMouseIds(mice)
    }
    val aliveMice = remember(mice) {
        mice.filter { isMouseAlive(it.status) }.sortedWith { a, b ->
            val tCmp = naturalCompare(a.toeId.ifBlank { "zzzz" }, b.toeId.ifBlank { "zzzz" })
            if (tCmp != 0) tCmp else naturalCompare(a.id, b.id)
        }
    }
    val femaleMice = remember(aliveMice) { aliveMice.filter { it.gender == MouseGender.F } }
    val maleMice = remember(aliveMice) { aliveMice.filter { it.gender == MouseGender.M } }
    val unknownMice = remember(aliveMice) {
        aliveMice.filter { it.gender != MouseGender.F && it.gender != MouseGender.M }
    }
    val activeLitters = remember(litters) {
        litters.filter { it.count > 0 }.sortedBy { it.birthDate }
    }
    val clearedLitters = remember(litters) {
        litters.filter { it.count <= 0 }.sortedByDescending { it.birthDate }
    }
    val pupSum = remember(activeLitters) { activeLitters.sumOf { it.count } }
    val overloaded = cage.capacity > 0 && aliveMice.size > cage.capacity
    val picked = weaningSelection != null && activeLitters.any { it.id in weaningSelection }

    Surface(
        modifier = modifier.fillMaxWidth().then(
            if (weaningSelection != null && activeLitters.size == 1) Modifier.clickable {
                val id = activeLitters.single().id
                if (!weaningSelection.remove(id)) weaningSelection.add(id)
            } else Modifier
        ),
        shape = RoundedCornerShape(14.dp),
        color = if (picked) EmeraldAccent.copy(alpha = 0.18f) else SlateSurface,
        border = BorderStroke(
            1.dp,
            when {
                picked -> EmeraldAccent
                overloaded -> AmberAccent.copy(alpha = 0.7f)
                cage.type == CageType.BREEDING -> IndigoPrimary.copy(alpha = 0.55f)
                else -> SlateBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (weaningSelection != null) {
                Text(CageIdentity.display(cage) + " · " + aliveMice.size + " 只在笼",
                    style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                BoardLitterRows(activeLitters, weaningSelection)
                return@Column
            }
            // Header: Cage ID + count pill + "+ 小鼠" + settings button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    CageIdentity.display(cage),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = IndigoLight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SlateSurfaceContainer,
                        border = BorderStroke(1.dp, if (overloaded) AmberAccent.copy(alpha = 0.6f) else SlateBorder)
                    ) {
                        val summaryLabel = if (pupSum > 0) {
                            "${aliveMice.size}只已编号 + ${pupSum}只未编号"
                        } else {
                            "${aliveMice.size}只已编号"
                        }
                        Text(
                            summaryLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = if (overloaded) AmberAccent else TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SlateSurfaceContainer,
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !dragMode, onClick = onQuickAddMouse)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "新增小鼠", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("小鼠", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SlateSurfaceContainer,
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !dragMode, onClick = onOpenSettings)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Tune, contentDescription = "笼位设置", tint = TextSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            if (cage.notes.isNotBlank()) {
                Text(
                    "${cage.type} · ${cage.notes}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onToggleGroup != null && aliveMice.isNotEmpty() && !dragMode) {
                TextButton(onClick = { onToggleGroup(aliveMice.map { it.id }) }) {
                    Text(if (aliveMice.all { it.id in selectedMouseIds }) "取消本笼全选" else "本笼全选")
                }
            }

            // Gender-Grouped Mouse Rows
            if (aliveMice.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SlateSurfaceContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "当前笼内无已编号存活小鼠",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            } else {
                if (femaleMice.isNotEmpty()) {
                    GenderMouseGroupSection(
                        headerLabel = "♀ ${femaleMice.size}只",
                        headerColor = MaterialTheme.colorScheme.onSurface,
                        symbolColor = FemalePink,
                        mice = femaleMice,
                        highlightedMouseId = highlightedMouseId,
                        selectedMouseIds = selectedMouseIds,
                        onToggleMouse = onToggleMouse,
                        duplicateToeKeys = resolvedDupKeys,
                        showTransferAction = showTransferAction,
                        dragMode = dragMode,
                        isDense = isDense,
                        onSelectMouse = onSelectMouse,
                        onTransferMouse = onTransferMouse
                    )
                }
                if (maleMice.isNotEmpty()) {
                    GenderMouseGroupSection(
                        headerLabel = "♂ ${maleMice.size}只",
                        headerColor = MaterialTheme.colorScheme.onSurface,
                        symbolColor = MaleBlue,
                        mice = maleMice,
                        highlightedMouseId = highlightedMouseId,
                        selectedMouseIds = selectedMouseIds,
                        onToggleMouse = onToggleMouse,
                        duplicateToeKeys = resolvedDupKeys,
                        showTransferAction = showTransferAction,
                        dragMode = dragMode,
                        isDense = isDense,
                        onSelectMouse = onSelectMouse,
                        onTransferMouse = onTransferMouse
                    )
                }
                if (unknownMice.isNotEmpty()) {
                    GenderMouseGroupSection(
                        headerLabel = "? ${unknownMice.size}只",
                        headerColor = TextSecondary,
                        symbolColor = AmberAccent,
                        mice = unknownMice,
                        highlightedMouseId = highlightedMouseId,
                        selectedMouseIds = selectedMouseIds,
                        onToggleMouse = onToggleMouse,
                        duplicateToeKeys = resolvedDupKeys,
                        showTransferAction = showTransferAction,
                        dragMode = dragMode,
                        isDense = isDense,
                        onSelectMouse = onSelectMouse,
                        onTransferMouse = onTransferMouse
                    )
                }
            }

            // Unnumbered Litters Section (tight rows matched to reference)
            if (activeLitters.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "未编号窝（${activeLitters.size}窝，共${pupSum}只）",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = AmberAccent
                    )
                    activeLitters.forEach { l ->
                        val age = ageInDays(l.birthDate)
                        val bShort = shortDate(l.birthDate).ifBlank { l.birthDate }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = AmberAccent.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(enabled = !dragMode) { onManageLitter(l) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${litterLabel(l.id)} · ${l.count}只 · $bShort · ${age?.let { "${it}天" } ?: "未知"}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp
                                    ),
                                    color = AmberAccent,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "点击管理",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = AmberAccent
                                )
                            }
                        }
                    }
                }
            }

            if (clearedLitters.isNotEmpty()) {
                val previewIds = clearedLitters.take(7).joinToString("、") { litterLabel(it.id) }
                val suffix = if (clearedLitters.size > 7) " 等" else ""
                Text(
                    "另 ${clearedLitters.size} 个已清空的历史窝（$previewIds$suffix）",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Footer Row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SlateSurfaceContainer,
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !dragMode, onClick = onQuickAddLitter)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("新增一窝", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp), color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Text(
                    "笼位设置",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = TextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !dragMode, onClick = onOpenSettings)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GenderMouseGroupSection(
    headerLabel: String,
    headerColor: Color,
    symbolColor: Color,
    mice: List<Mouse>,
    highlightedMouseId: String?,
    selectedMouseIds: Set<String>,
    onToggleMouse: ((Mouse) -> Unit)?,
    duplicateToeKeys: Set<String> = emptySet(),
    showTransferAction: Boolean,
    dragMode: Boolean = false,
    isDense: Boolean = false,
    onSelectMouse: (Mouse) -> Unit,
    onTransferMouse: ((Mouse) -> Unit)?
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            headerLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            ),
            color = headerColor,
            modifier = Modifier.padding(start = 2.dp, bottom = 1.dp)
        )
        mice.forEach { m ->
            val isHighlighted = m.id in selectedMouseIds || (highlightedMouseId != null && m.id.equals(highlightedMouseId, ignoreCase = true))
            val isDupToe = isZoneDuplicateMouse(m, duplicateToeKeys)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isHighlighted) IndigoPrimary.copy(alpha = 0.24f) else SlateSurfaceContainer.copy(alpha = 0.72f),
                border = BorderStroke(
                    width = if (isHighlighted || isDupToe) 1.dp else 0.7.dp,
                    color = when {
                        isHighlighted -> IndigoPrimary.copy(alpha = 0.7f)
                        isDupToe -> AmberAccent.copy(alpha = 0.65f)
                        else -> SlateBorder.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .combinedClickable(enabled = !dragMode, onClick = { if (onToggleMouse != null) onToggleMouse(m) else onSelectMouse(m) }, onDoubleClick = if (onToggleMouse != null) ({ onSelectMouse(m) }) else null)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = null,
                        tint = TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        genderSymbol(m.gender),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                        color = symbolColor
                    )
                    Text(
                        mouseToeDisplay(m),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        ),
                        color = if (m.toeId.isBlank()) TextMuted else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (isDupToe) {
                        val suffix = buildString {
                            append("重")
                            if (m.litterId.isNotBlank()) append("·${m.litterId}")
                            append("#${m.id.takeLast(4)}")
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = AmberAccent.copy(alpha = 0.18f),
                            border = BorderStroke(0.5.dp, AmberAccent.copy(alpha = 0.5f))
                        ) {
                            Text(
                                suffix,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 9.5.sp),
                                color = AmberAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        m.genotype.ifBlank { m.strain },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val birthShort = shortDate(m.birthDate)
                    if (!isDense && birthShort.isNotBlank()) {
                        Text(
                            birthShort,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp
                            ),
                            color = TextMuted,
                            maxLines = 1
                        )
                    }
                    if (showTransferAction && onTransferMouse != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !dragMode) { onTransferMouse(m) }
                        ) {
                            Icon(
                                Icons.Rounded.SwapHoriz,
                                contentDescription = "转移 ${mouseToeDisplay(m)} (${m.id})",
                                tint = EmeraldAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoardLitterRows(litters: List<Litter>, selected: MutableList<String>) {
    if (litters.isEmpty()) Text("无待离乳窝", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    litters.sortedBy { it.birthDate.ifBlank { "9999" } }.forEach { litter ->
        val age = ageInDays(litter.birthDate)
        val chosen = litter.id in selected
        val color = when {
            chosen -> EmeraldAccent
            age != null && age >= 21 -> RoseError
            else -> IndigoLight
        }
        Surface(
            color = color.copy(alpha = if (chosen) 0.26f else 0.11f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.8f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("board_litter_" + litter.id).clickable {
                if (!selected.remove(litter.id)) selected.add(litter.id)
            }
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text((if (chosen) "✓ " else "") + litterLabel(litter.id) + " · " + litter.count + "只", color = color, fontWeight = FontWeight.Bold)
                Text((age?.let { "P$it" } ?: "日期未知") + when {
                    chosen -> " 已选"
                    age == null -> ""
                    age > 21 -> " 超龄"
                    age == 21 -> " 到龄"
                    else -> " 未到龄"
                }, style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}
