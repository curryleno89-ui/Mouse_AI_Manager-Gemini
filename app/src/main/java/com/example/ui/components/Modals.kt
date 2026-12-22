package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.BuildConfig
import androidx.compose.runtime.DisposableEffect
import java.io.File
import java.util.UUID
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.entryZone
import com.example.data.CageIdentity
import com.example.data.ColonySnapshot
import com.example.data.EntryInput
import java.time.LocalDate
import com.example.data.DataCenterExporter
import com.example.data.ImportRowLike
import com.example.data.ImportValidator
import com.example.data.Litter
import com.example.data.Mouse
import com.example.data.MouseField
import com.example.data.MouseGender
import com.example.data.MouseOrigin
import com.example.data.MouseStatus
import com.example.data.buildNumberedIds
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.formatMouseDisambiguationHint
import com.example.data.isZoneDuplicateMouse
import com.example.data.isMouseAlive
import com.example.data.mousePrimaryLabel
import com.example.data.nextMouseSerial
import com.example.data.todayIso
import com.example.data.toeMatches
import com.example.ui.MainViewModel
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import com.example.data.ColonyBackupStore

// ===== New Mouse / Register Litter / Fast Batch Modal =====

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NewMouseDialog(
    colony: ColonySnapshot,
    initialMode: Int = 0, // 0=Single Mouse, 1=Register Litter, 2=Fast Batch
    initialCageId: String = "",
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    var tab by remember(initialMode) { mutableIntStateOf(initialMode) }
    val scope = rememberCoroutineScope()
    val defaultNextNum = remember(colony.mice) { nextMouseSerial(colony.mice) }
    val presetCage = remember(initialCageId) { initialCageId.trim().uppercase() }
    val context = LocalContext.current
    val preferred = viewModel.selectedGlobalZone.value
    fun preferences(zone: com.example.data.FacilityZone?) =
        entryPreferences(context, zone)
    val home = colony.entryZone(presetCage, preferred)
    fun rememberedCage(key: String) = presetCage.ifBlank {
        val last = preferences(home).getString(key, "").orEmpty()
        runCatching { CageIdentity.resolve(colony.cages, last) }.getOrNull()
            ?.takeIf { it.zone == home?.name }?.id?.let(CageIdentity::explicit) ?: "待分笼"
    }
    var busy by remember { mutableStateOf(false) }
    var showToeCalc by remember { mutableStateOf(false) }
    var showCagePicker by remember { mutableStateOf(false) }
    fun android.content.SharedPreferences.text(key: String, fallback: String = "") = getString(key, fallback) ?: fallback
    fun android.content.SharedPreferences.profile(zone: com.example.data.FacilityZone?) =
        colony.strains.find { it.id == text("strainId") && it.enabled && zone != null && zone.id in it.zones }
    fun android.content.SharedPreferences.lastName(zone: com.example.data.FacilityZone?) =
        profile(zone)?.name ?: if (text("strainId").isBlank()) text("strain") else ""

    var cageId by remember(presetCage) { mutableStateOf(rememberedCage("cage")) }
    val singleZone = colony.entryZone(cageId, preferred)
    val single = preferences(singleZone)
    var toeId by remember(single) { mutableStateOf(single.text("nextToe")) }
    var gender by remember(single) { mutableStateOf(single.text("gender", MouseGender.UNKNOWN)) }
    var strain by remember(single) { mutableStateOf(single.lastName(singleZone)) }
    var singleTags by remember(single) { mutableStateOf(emptyMap<MouseField, String>()) }
    var strainId by remember(single) { mutableStateOf(single.profile(singleZone)?.id.orEmpty()) }
    var genotype by remember(single) { mutableStateOf("待鉴定") }
    var birthDate by remember(single) { mutableStateOf(single.text("birthDate")) }
    var litterId by remember { mutableStateOf("") }
    var origin by remember(single) { mutableStateOf(single.text("origin", MouseOrigin.BORN_HERE)) }
    var notes by remember { mutableStateOf("") }

    var litId by remember { mutableStateOf("") }
    var litCage by remember(presetCage) { mutableStateOf(rememberedCage("litCage")) }
    val prefs = preferences(colony.entryZone(litCage, preferred))
    var litCount by remember(prefs) { mutableStateOf(prefs.text("litCount", "6")) }
    var litDate by remember(prefs) { mutableStateOf(prefs.text("litDate", todayIso())) }
    var quickBirth by remember(prefs) { mutableStateOf(prefs.getBoolean("quickBirth", false)) }
    var birthAge by remember(prefs) { mutableStateOf(prefs.text("birthAge", "2")) }
    var recordedDate by remember { mutableStateOf(todayIso()) }
    val birthPreview = EntryInput.birth(litCount, birthAge, recordedDate)
    var litNotes by remember { mutableStateOf("") }

    var batchCage by remember(presetCage) { mutableStateOf(rememberedCage("batchCage")) }
    val batchZone = colony.entryZone(batchCage, preferred)
    val batch = preferences(batchZone)
    var batchStart by remember(batch) { mutableStateOf(batch.text("nextToe", defaultNextNum.toString())) }
    var batchRange by remember(batch) { mutableStateOf(false) }
    var batchEnd by remember(batch) { mutableStateOf("") }
    var batchCount by remember(batch) { mutableStateOf(batch.text("batchCount", "4")) }
    var batchStrain by remember(batch) { mutableStateOf(batch.lastName(batchZone)) }
    var batchTags by remember(batch) { mutableStateOf(emptyMap<MouseField, String>()) }
    var batchId by remember(batch) { mutableStateOf(batch.profile(batchZone)?.id.orEmpty()) }
    var batchGender by remember(batch) { mutableStateOf(batch.text("gender", MouseGender.UNKNOWN)) }
    var batchGenotype by remember(batch) { mutableStateOf("待鉴定") }
    var batchBirth by remember(batch) { mutableStateOf(batch.text("birthDate")) }
    val batchPreview = EntryInput.batch(batchStart, if (batchRange) batchEnd else batchCount, batchRange)

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("科研档案新建中心", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss, enabled = !busy) { Icon(Icons.Rounded.Close, contentDescription = "关闭新建弹窗") }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("默认沿用上次成功录入", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    TextButton(enabled = !busy, onClick = {
                        listOf(single, batch, prefs).distinct().forEach { it.edit().clear().apply() }
                        strainId = ""; batchId = ""; singleTags = emptyMap(); batchTags = emptyMap()
                        toeId = ""; gender = MouseGender.UNKNOWN; strain = ""; genotype = "待鉴定"; birthDate = ""; origin = MouseOrigin.BORN_HERE
                        cageId = presetCage.ifBlank { "待分笼" }; litCage = cageId; litCount = "6"; litDate = todayIso(); quickBirth = false; birthAge = "2"; recordedDate = todayIso()
                        batchStart = defaultNextNum.toString(); batchCount = "4"; batchCage = cageId; batchStrain = ""
                        batchGender = MouseGender.UNKNOWN; batchGenotype = "待鉴定"; batchBirth = ""
                    }) { Text("清除沿用") }
                }
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, enabled = !busy, text = { Text("建卡建档") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, enabled = !busy, text = { Text("新窝登记") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, enabled = !busy, text = { Text("连号批录") })
                }

                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tab) {
                        0 -> {
                            Text(
                                "系统将自动生成不可变的全局唯一内部 ID，剪趾编号允许留空或与其他小鼠重复。",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldAccent
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = toeId,
                                    onValueChange = { toeId = it },
                                    label = { Text("剪趾编号（可空 / 允许重号）") },
                                    placeholder = { Text("如 ${defaultNextNum.toString().padStart(4, '0')}（留空则为未编号）") },
                                    modifier = Modifier.weight(1f).testTag("new_mouse_toe_id_input"),
                                    singleLine = true
                                )
                                OutlinedButton(
                                    onClick = { showToeCalc = !showToeCalc },
                                    modifier = Modifier.heightIn(min = 52.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("剪趾号")
                                }
                            }
                            if (showToeCalc) {
                                ToeClippingCalculatorCard(
                                    defaultPrefix = "",
                                    onApplyId = { calcId, _ ->
                                        toeId = calcId
                                        showToeCalc = false
                                    }
                                )
                            }
                            Text("性别", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(MouseGender.M to "♂ 公", MouseGender.F to "♀ 母", MouseGender.UNKNOWN to "未知").forEach { (g, lbl) ->
                                    FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(lbl) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = cageId,
                                    onValueChange = { cageId = it.uppercase() },
                                    label = { Text("所在笼号") },
                                    supportingText = { Text(CageIdentity.referencePreview(colony.cages, cageId)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedButton(onClick = { showCagePicker = true }, modifier = Modifier.heightIn(min = 52.dp)) {
                                    Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("笼位树")
                                }
                            }
                            StrainPicker(colony, listOfNotNull(singleZone), strain, strainId) { name, key ->
                                if (name != strain || key != strainId) genotype = "待鉴定"
                                strain = name
                                strainId = key
                            }
                            GenotypePicker(colony, strainId, genotype) { genotype = it }
                            ClassificationFields(colony.mice, singleTags) { singleTags = it }
                            DateEntry(birthDate, { birthDate = it }, "出生日期")
                            OutlinedTextField(value = litterId, onValueChange = { litterId = it }, label = { Text("窝号（可选）") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Text("来源", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    MouseOrigin.BORN_HERE to "自繁",
                                    MouseOrigin.INHERITED to "接手存量",
                                    MouseOrigin.IMPORTED to "外购导入"
                                ).forEach { (o, lbl) ->
                                    FilterChip(selected = origin == o, onClick = { origin = o }, label = { Text(lbl) })
                                }
                            }
                            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())

                        }

                        1 -> {
                            OutlinedTextField(value = litId, onValueChange = { litId = it }, label = { Text("窝号（留空自动顺延生成）") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = litCage, onValueChange = { litCage = it.uppercase() }, label = { Text("所在繁育笼") }, supportingText = { Text(CageIdentity.referencePreview(colony.cages, litCage)) }, modifier = Modifier.weight(1f), singleLine = true)
                                OutlinedButton(onClick = { showCagePicker = true }) { Text("选择笼位") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = !quickBirth, onClick = { quickBirth = false }, label = { Text("出生日期") })
                                FilterChip(selected = quickBirth, onClick = { quickBirth = true }, label = { Text("数量·P日龄·记录日期") })
                            }
                            if (quickBirth) {
                                QuantityField(litCount, { litCount = it }, "出生总数", min = 1, modifier = Modifier.fillMaxWidth())
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("P", style = MaterialTheme.typography.titleMedium)
                                    QuantityField(birthAge, { birthAge = it }, "出生天数", max = 3650, modifier = Modifier.weight(1f))
                                }
                                DateEntry(recordedDate, { recordedDate = it }, "本次记录日期", unknown = false)
                                Text(birthPreview?.let { "登记 ${it.registered} · 出生 ${it.birth} · ${it.count} 只" } ?: "请检查数量、日龄和记录日期", color = if (birthPreview == null) RoseError else EmeraldAccent)
                            } else BoxWithConstraints(Modifier.fillMaxWidth()) {
                                if (maxWidth >= 600.dp) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        QuantityField(litCount, { litCount = it }, "出生总数", min = 1, modifier = Modifier.weight(1f))
                                        DateEntry(litDate, { litDate = it }, "出生日期", modifier = Modifier.weight(1.4f))
                                    }
                                } else Column {
                                    QuantityField(litCount, { litCount = it }, "出生总数", min = 1, modifier = Modifier.fillMaxWidth())
                                    DateEntry(litDate, { litDate = it }, "出生日期")
                                }
                            }
                            OutlinedTextField(value = litNotes, onValueChange = { litNotes = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())

                        }

                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = !batchRange, onClick = { batchRange = false }, label = { Text("起始 + 只数") })
                                FilterChip(selected = batchRange, onClick = { batchRange = true }, label = { Text("起始 - 结束") })
                            }
                            OutlinedTextField(batchStart, { batchStart = it }, label = { Text("起始剪趾号（只数模式可空）") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            if (batchRange) OutlinedTextField(batchEnd, { batchEnd = it }, label = { Text("结束剪趾号") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            else QuantityField(batchCount, { batchCount = it }, "连续只数", min = 1, max = 50, modifier = Modifier.fillMaxWidth())
                            Text(batchPreview?.let { "预计 ${it.size} 只 · ${it.first().ifBlank { "未编号" }} 至 ${it.last().ifBlank { "未编号" }}" } ?: "请输入有效号段（最多50只）", color = if (batchPreview == null) RoseError else EmeraldAccent)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = batchCage, onValueChange = { batchCage = it.uppercase() }, label = { Text("目标笼号（或 待分笼）") }, supportingText = { Text(CageIdentity.referencePreview(colony.cages, batchCage)) }, modifier = Modifier.weight(1f), singleLine = true)
                                OutlinedButton(onClick = { showCagePicker = true }) { Text("选择笼位") }
                            }
                            StrainPicker(colony, listOfNotNull(batchZone), batchStrain, batchId) { name, key ->
                                if (name != batchStrain || key != batchId) batchGenotype = "待鉴定"
                                batchStrain = name
                                batchId = key
                            }
                            GenotypePicker(colony, batchId, batchGenotype) { batchGenotype = it }
                            ClassificationFields(colony.mice, batchTags) { batchTags = it }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(MouseGender.UNKNOWN to "未知", MouseGender.M to "公", MouseGender.F to "母").forEach { (g, label) ->
                                    FilterChip(selected = batchGender == g, onClick = { batchGender = g }, label = { Text(label) })
                                }
                            }
                            DateEntry(batchBirth, { batchBirth = it }, "出生日期")

                        }
                    }
                }
                when (tab) {
                    0 -> {
                            Button(
                                enabled = !busy && (birthDate.isBlank() || EntryInput.date(birthDate) != null),
                                onClick = {
                                    busy = true
                                    val parsedBirth = EntryInput.date(birthDate)?.toString().orEmpty()
                                    val draft = Mouse(toeId = toeId, gender = gender, strain = strain, strainId = strainId, genotype = genotype,
                                        purpose = singleTags[MouseField.PURPOSE].orEmpty().trim(),
                                        lifeStage = singleTags[MouseField.STAGE].orEmpty().trim(),
                                        breedingRole = singleTags[MouseField.BREEDING].orEmpty().trim(),
                                        plannedExperiment = singleTags[MouseField.EXPERIMENT].orEmpty().trim(),
                                        cageId = cageId, origin = origin, birthDate = parsedBirth, litterId = litterId, notes = notes)
                                    scope.launch {
                                        try {
                                            viewModel.createMouseFromForm(draft)
                                            single.edit().putString("strainId", draft.strainId).putString("nextToe", EntryInput.nextToe(draft.toeId))
                                                .putString("gender", draft.gender).putString("strain", draft.strain)
                                                .putString("cage", draft.cageId).putString("birthDate", draft.birthDate).putString("origin", draft.origin).apply()
                                            onDismiss()
                                        } catch (e: CancellationException) { throw e } catch(e: Exception) { viewModel.showNotice("建档失败：${e.localizedMessage}") }
                                        finally { busy = false }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_new_mouse_btn")
                            ) { Text("确认建档保存") }
                    }
                    1 -> {
                            Button(
                                enabled = !busy && litCage.isNotBlank() && (if (quickBirth) birthPreview != null else (litCount.toIntOrNull() ?: 0) in 1..1000 && (litDate.isBlank() || EntryInput.date(litDate) != null)),
                                onClick = {
                                    busy = true
                                    val usedQuick = quickBirth
                                    val usedAge = birthAge
                                    val draft = Litter(id = litId, cageId = litCage, birthCount = litCount.toInt(), birthDate =
                                        if (quickBirth) requireNotNull(birthPreview).birth.toString() else EntryInput.date(litDate)?.toString().orEmpty(), notes = litNotes)
                                    scope.launch {
                                        try {
                                            viewModel.createLitterFromForm(draft)
                                            prefs.edit().putString("litCage", draft.cageId).putString("litCount", draft.birthCount.toString()).putString("litDate", draft.birthDate).putBoolean("quickBirth", usedQuick).putString("birthAge", usedAge).apply()
                                            onDismiss()
                                        } catch(e: CancellationException) { throw e } catch(e: Exception) { viewModel.showNotice("登记失败：${e.localizedMessage}") }
                                        finally { busy = false }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("登记新窝") }
                    }
                    else -> {
                            Button(enabled = !busy && batchPreview != null && (batchBirth.isBlank() || EntryInput.date(batchBirth) != null),
                                onClick = {
                                    val toes = requireNotNull(batchPreview)
                                    val date = EntryInput.date(batchBirth)?.toString().orEmpty()
                                    val rows = toes.map { t -> ImportRowLike(
                                        toeId = t, cageId = batchCage, strain = batchStrain, strainId = batchId,
                                        purpose = batchTags[MouseField.PURPOSE].orEmpty().trim(),
                                        lifeStage = batchTags[MouseField.STAGE].orEmpty().trim(),
                                        breedingRole = batchTags[MouseField.BREEDING].orEmpty().trim(),
                                        plannedExperiment = batchTags[MouseField.EXPERIMENT].orEmpty().trim(),
                                        gender = batchGender, genotype = batchGenotype, birthDate = date)
                                    }
                                    busy = true
                                    scope.launch {
                                        try {
                                            viewModel.batchImportMice(rows, autoPrefix = false, overwrite = false)
                                            batch.edit().putString("strainId", rows.first().strainId).putString("nextToe", EntryInput.nextToe(toes.last())).putString("batchCount", toes.size.toString())
                                                .putString("batchCage", rows.first().cageId).putString("strain", rows.first().strain)
                                                .putString("gender", rows.first().gender).putString("birthDate", date).apply()
                                            onDismiss()
                                        } catch (e: CancellationException) { throw e } catch (e: Exception) { viewModel.showNotice("导入失败：${e.localizedMessage}") }
                                        finally { busy = false }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("一键连号批录") }
                    }
                }
            }
        }
    }

    if (showCagePicker) {
        CageTreePickerDialog(
            cages = colony.cages,
            mice = colony.mice,
            zones = colony.zones,
            racks = colony.racks,
            currentCageId = when(tab) { 1 -> litCage; 2 -> batchCage; else -> cageId },
            onSelect = { when(tab) { 1 -> litCage = it; 2 -> batchCage = it; else -> cageId = it }; showCagePicker = false },
            onDismiss = { showCagePicker = false }
        )
    }
}

// ===== Mouse Detail & Quick Edit Dialog =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MouseDetailDialog(
    mouse: Mouse,
    colony: ColonySnapshot,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var toeId by remember(mouse) { mutableStateOf(mouse.toeId) }
    var gender by remember(mouse) { mutableStateOf(mouse.gender) }
    var detailTags by remember(mouse) { mutableStateOf(MouseField.editable.associateWith { it.value(mouse) }) }
    var strainId by remember(mouse) { mutableStateOf(mouse.strainId) }
    var strain by remember(mouse) { mutableStateOf(mouse.strain) }
    var genotype by remember(mouse) { mutableStateOf(mouse.genotype) }
    var cageId by remember(mouse) { mutableStateOf(CageIdentity.explicit(mouse.cageId)) }
    var birthDate by remember(mouse) { mutableStateOf(mouse.birthDate) }
    var litterId by remember(mouse) { mutableStateOf(mouse.litterId) }
    var status by remember(mouse) { mutableStateOf(mouse.status) }
    var notes by remember(mouse) { mutableStateOf(mouse.notes) }
    var showCagePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reviewConflict by remember { mutableStateOf<com.example.data.GenotypeTest?>(null) }

    val duplicateToeKeys = remember(colony.mice) { computeZoneDuplicateMouseIds(colony.mice) }
    val isDuplicateToe = remember(mouse, duplicateToeKeys) { isZoneDuplicateMouse(mouse, duplicateToeKeys) }
    val sameToePeers = remember(colony.mice, mouse) {
        if (mouse.toeId.isBlank()) emptyList()
        else colony.mice.filter { isMouseAlive(mouse.status) && isMouseAlive(it.status) && it.zone == mouse.zone && !it.id.equals(mouse.id, true) && toeMatches(it.toeId, mouse.toeId) }
    }
    val relatedTests = remember(colony.genotypeTests, mouse.id) {
        colony.genotypeTests.filter { it.mouseId.equals(mouse.id, ignoreCase = true) }
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 690.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "剪趾号：${mousePrimaryLabel(mouse)}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = IndigoLight
                            )
                            if (isDuplicateToe) {
                                StatusPill("存在重号", AmberAccent)
                            }
                        }
                        Text(
                            "内部唯一 ID：${mouse.id}（系统生成·不可修改）",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                            color = TextMuted
                        )
                        Text("分区：${mouse.zone} · 建档：${mouse.createdAt}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    IconButton(onClick = onDismiss, enabled = !busy) { Icon(Icons.Rounded.Close, contentDescription = "关闭小鼠详情") }
                }

                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (sameToePeers.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = AmberAccent.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("同名剪趾编号区分提示（另 ${sameToePeers.size} 只个体）", style = MaterialTheme.typography.labelLarge, color = AmberAccent)
                                Text("当前个体：${formatMouseDisambiguationHint(mouse)}", style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
                                sameToePeers.take(4).forEach { peer ->
                                    Text("其他重号：${formatMouseDisambiguationHint(peer)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = toeId,
                        onValueChange = { toeId = it },
                        label = { Text("剪趾编号（可随时修改 / 留空 / 允许重号）") },
                        modifier = Modifier.fillMaxWidth().testTag("detail_toe_id_input"),
                        singleLine = true
                    )

                    Text("性别", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(MouseGender.M to "♂ 公", MouseGender.F to "♀ 母", MouseGender.UNKNOWN to "未知").forEach { (g, lbl) ->
                            FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(lbl) })
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = cageId, onValueChange = { cageId = it.uppercase() }, label = { Text("当前笼号") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedButton(onClick = { showCagePicker = true }, modifier = Modifier.heightIn(min = 52.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("选笼换笼")
                        }
                    }

                    StrainPicker(colony, listOfNotNull(colony.entryZone(cageId, viewModel.selectedGlobalZone.value)), strain, strainId) { name, key ->
                        if (key != strainId || name != strain) genotype = mouse.genotype
                        strain = name
                        strainId = key
                    }
                    GenotypePicker(colony, strainId, genotype) { genotype = it }
                    ClassificationFields(colony.mice, detailTags) { detailTags = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = litterId, onValueChange = { litterId = it }, label = { Text("窝号") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = birthDate, onValueChange = { birthDate = it }, label = { Text("出生日期") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                    Text("生存与实验状态", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MouseStatus.ALL.forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }

                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注与处置记录") }, modifier = Modifier.fillMaxWidth(), minLines = 2)

                    if (relatedTests.isNotEmpty()) {
                        HorizontalDivider(color = SlateBorder)
                        Text("关联基因鉴定记录 (${relatedTests.size})", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                        relatedTests.forEach { gt ->
                            Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("${gt.combinedGenotype} · 建议:${gt.recommendation}", style = MaterialTheme.typography.bodySmall)
                                    Text("取样:${gt.samplingDate.ifBlank { "未记录" }}  鉴定:${gt.testDate.ifBlank { "待出结果" }}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    if (gt.comparisonStatus == "conflict") {
                                        Text("复核冲突 · 原档案未修改", color = AmberAccent, style = MaterialTheme.typography.labelSmall)
                                        OutlinedButton(onClick = { reviewConflict = gt }) { Text("人工处理冲突") }
                                    } else if (gt.comparisonStatus == "resolved") {
                                        Text("已人工处理", color = EmeraldAccent, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                saveError?.let { Text(it, color = RoseError) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isMouseAlive(mouse.status)) {
                        OutlinedButton(
                            onClick = { viewModel.restoreMiceAlive(listOf(mouse.id)); onDismiss() },
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("恢复存活") }
                    } else {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            enabled = !busy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("登记死亡")
                        }
                    }
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            saveError = null
                            scope.launch {
                              try {
                            viewModel.updateMouseFromForm(
                                mouseId = mouse.id,
                                toeId = toeId,
                                gender = gender,
                                strain = strain,
                                strainId = strainId,
                                purpose = detailTags[MouseField.PURPOSE].orEmpty().trim(),
                                lifeStage = detailTags[MouseField.STAGE].orEmpty().trim(),
                                breedingRole = detailTags[MouseField.BREEDING].orEmpty().trim(),
                                plannedExperiment = detailTags[MouseField.EXPERIMENT].orEmpty().trim(),
                                genotype = genotype,
                                cageId = cageId,
                                birthDate = birthDate,
                                litterId = litterId,
                                status = status,
                                notes = notes
                            )
                            onDismiss()
                              } catch (e: CancellationException) { throw e }
                              catch (e: Exception) { saveError = e.localizedMessage ?: "保存未完成" }
                              finally { busy = false }
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mouse_detail_save_btn")
                    ) { Text(if (busy) "保存中…" else "保存更改") }
                }
            }
        }
    }

    if (showCagePicker) {
        CageTreePickerDialog(
            cages = colony.cages,
            mice = colony.mice,
            zones = colony.zones,
            racks = colony.racks,
            currentCageId = cageId,
            onSelect = { cageId = it; showCagePicker = false },
            onDismiss = { showCagePicker = false }
        )
    }

    reviewConflict?.let { test ->
        AlertDialog(
            onDismissRequest = { reviewConflict = null },
            title = { Text("确认采用复核基因型？") },
            text = { Text("当前档案：${mouse.genotype}\n复核结果：${test.combinedGenotype}\n请核对完整基因型与小鼠内部 ID ${mouse.id}。确认后只改变基因型，不改变生存状态。") },
            confirmButton = { Button(onClick = {
                viewModel.resolveGenotypeConflict(test, mouse.genotype)
                reviewConflict = null
                onDismiss()
            }) { Text("确认采用") } },
            dismissButton = { TextButton(onClick = { reviewConflict = null }) { Text("保留原档案") } }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("确认登记死亡？") },
            text = { Text("剪趾号「${mousePrimaryLabel(mouse)}」（内部ID：${mouse.id}）将标记为死亡，保留全部档案和历史记录，可撤销死亡。") },
            confirmButton = {
                Button(
                    onClick = { viewModel.markMiceDead(listOf(mouse.id), MouseStatus.DEAD, "人工登记死亡"); confirmDelete = false; onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                ) { Text("确认死亡") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } }
        )
    }
}

// ===== Data Center Modal (Import / Export / Backup / Restore) =====

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataCenterDialog(
    colony: ColonySnapshot,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0=Import, 1=Export CSV, 2=Full Backup/Restore

    // Import states
    var pasteText by remember { mutableStateOf("") }
    var autoPrefixWithCage by remember { mutableStateOf(false) }
    var overwriteExisting by remember { mutableStateOf(true) }
    val parsedRows = remember(pasteText) { ImportValidator.parseCsvOrJsonImportRows(pasteText) }
    val validation = remember(parsedRows, colony.mice, autoPrefixWithCage, overwriteExisting) {
        ImportValidator.validateImportBatch(
            rows = parsedRows,
            existingMouseIds = colony.mice.map { it.id },
            existingToeIds = colony.mice.map { it.toeId },
            autoPrefixWithCage = autoPrefixWithCage,
            overwriteByInternalId = overwriteExisting
        )
    }

    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    val createCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        val content = pendingExportContent
        if (uri != null && content != null) {
            writeTextToUri(context, uri, content)
            viewModel.showNotice("CSV 文件导出成功")
        }
        pendingExportContent = null
    }

    var restoreCandidate by remember { mutableStateOf<Pair<File, ColonyBackupStore.Preview>?>(null) }
    var localSnapshots by remember { mutableStateOf<List<String>?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var confirmSeed by remember { mutableStateOf(false) }
    val stagedRestore = restoreCandidate?.first
    DisposableEffect(stagedRestore) {
        onDispose { if (stagedRestore?.parentFile == context.cacheDir) stagedRestore?.delete() }
    }
    val createZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                backupBusy = true
                val file = File(context.cacheDir, "backup-export-${UUID.randomUUID()}.zip")
                try {
                    viewModel.exportFullBackupZip(file)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            file.inputStream().use { it.copyTo(out, 64 * 1024) }
                        } ?: error("无法打开目标文件")
                    }
                    viewModel.showNotice("全量 ZIP 备份已导出")
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    viewModel.showNotice("导出失败：${e.localizedMessage}，请勿使用未完成文件")
                } finally { file.delete(); backupBusy = false }
            }
        }
    }

    val openImportFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            pasteText = readTextFromUri(context, uri)
        }
    }

    val openRestoreFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                backupBusy = true
                val file = File(context.cacheDir, "backup-restore-${UUID.randomUUID()}.tmp")
                var keep = false
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            file.outputStream().use { out ->
                                val buffer = ByteArray(64 * 1024)
                                var total = 0L
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    total += n
                                    require(total <= ColonyBackupStore.MAX_ARCHIVE_BYTES) { "备份文件过大" }
                                    out.write(buffer, 0, n)
                                }
                            }
                        } ?: error("无法读取备份文件")
                    }
                    val preview = viewModel.previewFullBackupFile(file)
                    restoreCandidate = file to preview
                    keep = true
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    viewModel.showNotice("备份校验失败：${e.localizedMessage}")
                } finally { if (!keep) file.delete(); backupBusy = false }
            }
        }
    }

    var confirmClear by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!backupBusy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("数据中心（导入 / 导出 / 全量备份）", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss, enabled = !backupBusy) { Icon(Icons.Rounded.Close, contentDescription = "关闭数据中心") }
                }

                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("批量导入") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("CSV 导出") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("备份恢复") })
                }

                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tab) {
                        0 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { openImportFileLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("选择 CSV / JSON 文件")
                                }
                            }
                            OutlinedTextField(
                                value = pasteText,
                                onValueChange = { pasteText = it },
                                label = { Text("或直接粘贴 CSV / TSV / JSON 数组内容") },
                                placeholder = { Text("剪趾编号,性别,品系,基因型,当前笼号,出生日期\n0701,M,C57BL/6J,WT,E1,2026-10-01") },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = overwriteExisting, onCheckedChange = { overwriteExisting = it })
                                Text("按内部ID覆盖已存在记录", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(12.dp))
                                Checkbox(checked = autoPrefixWithCage, onCheckedChange = { autoPrefixWithCage = it })
                                Text("剪趾号加笼号前缀", style = MaterialTheme.typography.bodySmall)
                            }
                            if (parsedRows.isNotEmpty()) {
                                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("解析预览：${parsedRows.size} 行 · 错误 ${validation.errorCount} · 提醒 ${validation.warningCount}", style = MaterialTheme.typography.titleSmall, color = if (validation.errorCount > 0) RoseError else EmeraldAccent)
                                        if (validation.duplicateToeIds.isNotEmpty()) {
                                            Text("含重号剪趾编号（${validation.duplicateToeIds.joinToString("、")}），将作为独立个体分别生成内部ID导入", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                                        }
                                        validation.rows.filter { it.errors.isNotEmpty() || it.warnings.isNotEmpty() }.take(5).forEach { rv ->
                                            val msg = (rv.errors + rv.warnings).joinToString("；")
                                            Text("第 ${rv.index + 1} 行：$msg", style = MaterialTheme.typography.labelSmall, color = if (rv.errors.isNotEmpty()) RoseError else AmberAccent)
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        try {
                                            viewModel.batchImportMice(parsedRows, autoPrefixWithCage, overwriteExisting)
                                            onDismiss()
                                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                                            viewModel.showNotice("导入失败：${e.localizedMessage}")
                                        }
                                    }
                                },
                                enabled = parsedRows.isNotEmpty() && validation.errorCount == 0,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("确认导入 (${parsedRows.size} 条)") }
                        }

                        1 -> {
                            Text("使用 Android 系统文件选择器直接导出标准 UTF-8 BOM CSV 表格（Excel 打开无乱码，含内部ID与剪趾编号双列）。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            ExportActionCard("平铺群体总表 CSV", "含内部ID、剪趾编号、屏障分区、物理笼架、笼号、基因型与窝号（${colony.mice.size} 条）") {
                                pendingExportContent = DataCenterExporter.buildFlatCsv(colony.mice, colony.cages)
                                createCsvLauncher.launch("MouseLab_群体清单_${todayIso()}.csv")
                            }
                            ExportActionCard("笼位分块清单 CSV（含未编号幼鼠）", "按分区 → 笼架 → 笼号分块，包含空笼及未建卡幼鼠行数") {
                                val blocks = DataCenterExporter.buildCageBlocks(
                                    mice = colony.mice,
                                    cages = colony.cages,
                                    includeEmptyCages = true,
                                    zoneOrder = colony.zones.map { it.name },
                                    litters = colony.litters
                                )
                                pendingExportContent = DataCenterExporter.buildCageBlockCsv(blocks)
                                createCsvLauncher.launch("MouseLab_笼位分块清单_${todayIso()}.csv")
                            }
                            ExportActionCard("基因鉴定记录汇总 CSV", "导出全部 ${colony.genotypeTests.size} 条鉴定工单与比对结果（含内部ID与剪趾号）") {
                                pendingExportContent = DataCenterExporter.buildGenotypeRecordsCsv(colony.genotypeTests, colony.mice)
                                createCsvLauncher.launch("MouseLab_基因鉴定记录_${todayIso()}.csv")
                            }
                        }

                        else -> {
                            ExportActionCard("导出全量 ZIP 备份", "21 张业务表及胶图原件 · 流式存储") {
                                if (!backupBusy) createZipLauncher.launch("MouseLab_FullBackup_${todayIso()}.zip")
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                                border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().clickable(enabled = !backupBusy) { openRestoreFileLauncher.launch(arrayOf("application/zip", "application/json", "*/*")) }
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = AmberAccent)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("校验并恢复 ZIP / JSON 备份", style = MaterialTheme.typography.titleSmall, color = AmberAccent)
                                        Text("预览后确认。新格式替换；旧六表格式仅补充无冲突记录。恢复前自动保存保护快照。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    try { localSnapshots = viewModel.listProtectionSnapshots() }
                                    catch (e: Exception) { viewModel.showNotice("读取保护快照失败：${e.localizedMessage}") }
                                }
                            }, enabled = !backupBusy, modifier = Modifier.fillMaxWidth()) { Text("本机保护快照（最多 30 份 / 目标 4 GiB）") }
                            if (backupBusy) Text("正在校验或备份，请等待", color = TextSecondary)
                            HorizontalDivider(color = SlateBorder)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { confirmSeed = true }, enabled = !backupBusy,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("恢复示例数据") }
                                OutlinedButton(
                                    onClick = { confirmClear = true }, enabled = !backupBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("清空群体库") }
                            }
                        }
                    }
                }
            }
        }
    }

    localSnapshots?.let { names ->
        AlertDialog(onDismissRequest = { localSnapshots = null },
            title = { Text("本机保护快照") },
            text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                if (names.isEmpty()) Text("暂无快照")
                names.forEach { name ->
                    TextButton(onClick = {
                        localSnapshots = null
                        scope.launch {
                            backupBusy = true
                            try {
                                val file = viewModel.protectionSnapshotFile(name)
                                restoreCandidate = file to viewModel.previewFullBackupFile(file)
                            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                                viewModel.showNotice("保护快照读取失败：${e.localizedMessage}")
                            } finally { backupBusy = false }
                        }
                    }) { Text(name, style = MaterialTheme.typography.bodySmall) }
                }
            } },
            confirmButton = { TextButton(onClick = { localSnapshots = null }) { Text("关闭") } })
    }
    restoreCandidate?.let { (file, preview) ->
        AlertDialog(onDismissRequest = { if (!backupBusy) restoreCandidate = null },
            title = { Text(if (preview.replacesDatabase) "确认全量恢复？" else "确认合并旧备份？") },
            text = { Text(preview.summary) },
            confirmButton = { Button(enabled = !backupBusy, onClick = {
                backupBusy = true
                // Run in this UI scope; cancellation rolls back database transaction.
                scope.launch {
                    try { viewModel.restoreFullBackupFile(file); restoreCandidate = null }
                    catch (e: CancellationException) { throw e } catch (e: Exception) {
                        viewModel.showNotice("恢复失败：${e.localizedMessage}")
                    } finally { backupBusy = false }
                }
            }) { Text("确认恢复") } },
            dismissButton = { TextButton(enabled = !backupBusy, onClick = { restoreCandidate = null }) { Text("取消") } })
    }
    if (confirmSeed) {
        AlertDialog(onDismissRequest = { confirmSeed = false },
            title = { Text("确认用示例数据替换现有数据？") },
            text = { Text("会清除全部业务记录，先生成本机保护快照，并为示例小鼠分配新内部编号。") },
            confirmButton = { Button(onClick = { viewModel.clearAllData(true); confirmSeed = false; onDismiss() }) { Text("确认替换") } },
            dismissButton = { TextButton(onClick = { confirmSeed = false }) { Text("取消") } })
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("确认清空所有业务档案？") },
            text = { Text("将清除全部业务记录（含园区、笼架、鉴定和审计），保留内部编号高水位，先生成本机保护快照。建议另存外部备份。") },
            confirmButton = {
                Button(
                    onClick = { viewModel.clearAllData(resetToSeed = false); confirmClear = false; onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                ) { Text("确认清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun ExportActionCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Download, contentDescription = null, tint = IndigoLight)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}

// ===== Settings & Changelog Dialog =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndChangelogDialog(colony: ColonySnapshot, viewModel: MainViewModel, onDismiss: () -> Unit) {
    var operator by remember(colony.settings.defaultOperator) { mutableStateOf(colony.settings.defaultOperator) }
    var zone by remember(colony.settings.defaultZone) { mutableStateOf(colony.settings.defaultZone) }
    val zones = colony.zones.map { it.name }.distinct()
    val canSave = operator.isNotBlank() && zone in zones
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).heightIn(max = 560.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = IndigoLight)
                        Spacer(Modifier.width(8.dp))
                        Text("系统配置与版本日志 (v${BuildConfig.VERSION_NAME})", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "关闭系统设置") }
                }

                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("常用设置", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(value = operator, onValueChange = { operator = it },
                        label = { Text("默认操作人") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("默认分区", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        zones.forEach { name -> FilterChip(selected = name == zone, onClick = { zone = name }, label = { Text(name) }) }
                    }
                    if (BuildConfig.STANDALONE) Text("独立安装：与 2.0、2.1 数据隔离。可从数据中心导入旧版备份，不要卸载旧版。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("下一内部流水号：${colony.settings.nextMouseSeq}（自动分配，不可编辑）", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Button(enabled = canSave, onClick = { viewModel.saveDefaultSettings(operator, zone) },
                        modifier = Modifier.fillMaxWidth()) { Text("保存常用设置") }
                    HorizontalDivider(color = SlateBorder)
                    Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (BuildConfig.OFFLINE_ONLY) "AI 解析引擎：本地离线规则" else if (!BuildConfig.GEMINI_ENABLED) "AI 解析引擎：离线规则 / DeepSeek" else "AI 解析引擎：Firebase AI Logic", style = MaterialTheme.typography.titleSmall, color = EmeraldAccent)
                            Text(if (BuildConfig.OFFLINE_ONLY) "当前安装包未配置在线 Firebase，使用本地规则解析；所有写入仍需人工确认。" else if (!BuildConfig.GEMINI_ENABLED) "默认离线。DeepSeek 仅在主动选择并输入单次密钥后发送当前指令。" else "• 主模型：gemini-4-hydrogen (ThinkingLevel.LOW)\n• 自动降级模型：gemini-3.5-flash-lite (ThinkingLevel.MINIMAL)\n• 离线兜底：本地科研指令规则引擎", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("本地持久化与数据安全", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                            Text("• 离线 Room SQLite 引擎 + 分区单点事实源 (Cage.zone SSOT)\n• 窝衍生计算与全窝死亡恢复保障\n• 支持无权限系统文件选择器导出 CSV 与全量 ZIP 备份与旧 JSON 恢复", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("v${BuildConfig.VERSION_NAME} 更新亮点", style = MaterialTheme.typography.titleSmall)
                            Text("• 快捷出生登记、跨笼多选与批量预览\n• 分区品系库、重号消歧与人工确认\n• 生长阶段、繁殖分类、基因型与后续实验筛选", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

private fun writeTextToUri(context: Context, uri: Uri, content: String) {
    context.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(content.toByteArray(Charsets.UTF_8))
    }
}

private fun readTextFromUri(context: Context, uri: Uri): String {
    return context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
}

internal fun entryPreferences(context: Context, zone: com.example.data.FacilityZone?) =
    context.getSharedPreferences("entry_form_zone_" + zone?.id, Context.MODE_PRIVATE)
