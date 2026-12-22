package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.Mouse
import com.example.data.MouseField
import com.example.data.matchesCategories

@Composable
fun ClassificationChoice(field: MouseField, mice: List<Mouse>, value: String, onChange: (String) -> Unit) {
    val choices = remember(field, mice) {
        (field.suggestions + mice.map { field.value(it) }.filter { it.isNotBlank() }.distinct().sorted()).distinct()
    }
    key(field) {
        EntryChoice(value, onChange, field.title, choices)
    }
}

@Composable
fun ClassificationFields(
    mice: List<Mouse>,
    values: Map<MouseField, String>,
    onChange: (Map<MouseField, String>) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val summary = MouseField.editable.mapNotNull { field -> values[field]?.takeIf { it.isNotBlank() } }.joinToString(" · ")
    TextButton({ open = !open }) {
        Text("用途与阶段 · " + summary.ifBlank { "未分类" } + if (open) "  ▴" else "  ▾")
    }
    if (open) {
        Text("按实际情况选择或自填项目名。分类不改变生存状态、配繁记录或基因型。", style = MaterialTheme.typography.bodySmall)
        MouseField.editable.forEach { field ->
            val current = values[field].orEmpty()
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) {
                    ClassificationChoice(field, mice, current) { onChange(values + (field to it)) }
                }
                if (current.isNotEmpty()) TextButton({ onChange(values - field) }) { Text("清空") }
            }
        }
    }
}

@Composable
fun ClassificationFilters(
    mice: List<Mouse>,
    selected: Map<MouseField, String>,
    onChange: (Map<MouseField, String>) -> Unit
) {
    Text("分类筛选 · 按其余已选条件计数，复合基因型可分位点查看", style = MaterialTheme.typography.labelMedium)
    MouseField.entries.forEach { field ->
        val counts = remember(mice, field, selected) {
            val others = selected - field
            mice.filter { it.matchesCategories(others) }.flatMap { field.options(it) }.groupingBy { it }.eachCount()
        }
        val current = selected[field]
        val options = remember(counts, current) {
            (counts.keys + listOfNotNull(current)).sortedWith(compareBy<String> { it.isBlank() }.thenBy { it })
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(current == null, { onChange(selected - field) }, { Text(field.title + " · 全部") })
            }
            items(options) { value ->
                val label = value.ifBlank { if (field == MouseField.GENOTYPE) "未填写" else "未分类" }
                FilterChip(current == value, {
                    onChange(if (current == value) selected - field else selected + (field to value))
                }, { Text(label + " (" + (counts[value] ?: 0) + ")") })
            }
        }
    }
    if (selected.isNotEmpty()) TextButton({ onChange(emptyMap()) }) { Text("重置分类筛选") }
}
