package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.EntryInput
import java.time.LocalDate

@Composable
fun QuantityField(value: String, onChange: (String) -> Unit, label: String, min: Int = 0, max: Int = 1000, modifier: Modifier = Modifier) {
    val n = value.toIntOrNull()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onChange(((n ?: min) - 1).coerceAtLeast(min).toString()) }, enabled = n != null && n > min, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(40.dp)) { Text("−") }
        OutlinedTextField(value, { onChange(it) }, label = { Text(label) }, singleLine = true, modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = n == null || n !in min..max)
        TextButton(onClick = { onChange(((n ?: min) + 1).coerceAtMost(max).toString()) }, enabled = n == null || n < max, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(40.dp)) { Text("+") }
    }
}

@Composable
fun DateEntry(value: String, onChange: (String) -> Unit, label: String, unknown: Boolean = true, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val parsed = EntryInput.date(value)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(value, onChange, label = { Text(label) }, placeholder = { Text(if (unknown) "未知 / MMDD" else "YYYY-MM-DD / MMDD") },
                singleLine = true, isError = value.isNotBlank() && parsed == null, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                val date = parsed ?: LocalDate.now()
                DatePickerDialog(context, { _, y, m, d -> onChange(LocalDate.of(y, m + 1, d).toString()) }, date.year, date.monthValue - 1, date.dayOfMonth)
                    .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }) { Text("日历") }
            if (unknown) TextButton(onClick = { onChange("") }) { Text("未知") }
        }
        if (value.isNotBlank() && parsed == null) Text("日期无效或晚于今天", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        else if (parsed != null) Text("日期：$parsed", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun EntryChoice(value: String, onChange: (String) -> Unit, label: String, options: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$label：${value.ifBlank { "待选择" }} ▾") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            (options + value).filter { it.isNotBlank() }.distinct().forEach { choice ->
                DropdownMenuItem(text = { Text(choice) }, onClick = { onChange(choice); expanded = false; custom = false })
            }
            DropdownMenuItem(text = { Text("新增 / 手动输入") }, onClick = { custom = true; expanded = false })
        }
        if (custom) OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    }
}
