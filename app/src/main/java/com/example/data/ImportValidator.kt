package com.example.data

import org.json.JSONArray
import org.json.JSONObject

enum class MouseOrigin(val label: String) {
    BORN_HERE("自繁"), INHERITED("接手存量"), IMPORTED("外购导入")
}

data class ImportRowValidation(
    val index: Int,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

data class ImportBatchValidationReport(
    val rows: List<ImportRowValidation>,
    val duplicateToeIds: List<String> = emptyList()
) {
    val errorCount: Int get() = rows.sumOf { it.errors.size }
    val warningCount: Int get() = rows.sumOf { it.warnings.size }
}

object ImportValidator {
    fun parseCsvOrJsonImportRows(input: String): List<ImportRowLike> {
        val raw = input.trim().removePrefix("\uFEFF")
        if (raw.isBlank()) return emptyList()
        if (raw.startsWith("[")) {
            val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            return (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val values = buildMap {
                    val keys = item.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        put(normalizeHeader(key), item.optString(key, ""))
                    }
                }
                rowFromMap(index + 1) { key -> values[key] ?: "" }
            }
        }
        val lines = raw.lines().filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()
        val delimiter = if (lines.first().contains('\t')) '\t' else ','
        val header = splitDelimited(lines.first(), delimiter).map(::normalizeHeader)
        val aliases = mapOf(
            "mouseid" to listOf("mouseid", "内部id", "内部编号", "id"),
            "toeid" to listOf("toeid", "剪趾编号", "耳标编号", "编号", "鼠号"),
            "gender" to listOf("gender", "性别"),
            "cageid" to listOf("cageid", "当前笼号", "笼号", "笼位"),
            "genotype" to listOf("genotype", "基因型"),
            "strain" to listOf("strain", "品系"),
            "birthdate" to listOf("birthdate", "出生日期", "出生时间"),
            "litterid" to listOf("litterid", "窝号"),
            "status" to listOf("status", "状态"),
            "notes" to listOf("notes", "备注")
        )
        val positions = aliases.mapValues { (_, names) -> header.indexOfFirst { it in names } }
        return lines.drop(1).mapIndexedNotNull { index, line ->
            val cells = splitDelimited(line, delimiter)
            rowFromMap(index + 2) { key ->
                val cellIndex = positions[key] ?: -1
                cells.getOrNull(cellIndex).orEmpty()
            }
        }
    }

    fun validateImportBatch(
        rows: List<ImportRowLike>,
        existingMouseIds: List<String>,
        existingToeIds: List<String>,
        autoPrefixWithCage: Boolean,
        overwriteByInternalId: Boolean
    ): ImportBatchValidationReport {
        val duplicateKeys = rows.map { toeKey(it.toeId) }.filter(String::isNotBlank)
            .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        val existingIds = existingMouseIds.map(::normalizeInternalMouseId).toSet()
        val validation = rows.mapIndexed { index, row ->
            val errors = mutableListOf<String>()
            val warnings = mutableListOf<String>()
            if (row.mouseId.isNotBlank() && !isInternalMouseId(row.mouseId)) {
                errors += "内部ID格式不正确"
            }
            if (row.mouseId.isNotBlank() && normalizeInternalMouseId(row.mouseId) in existingIds && !overwriteByInternalId) {
                errors += "内部ID已存在，当前未允许覆盖"
            }
            if (row.gender.isNotBlank() && MouseGender.from(row.gender) == MouseGender.UNKNOWN &&
                row.gender !in setOf("未知", "未定", "不详")) {
                errors += "性别只能填写 M/F/未定"
            }
            if (row.birthDate.isNotBlank() && normalizeDateInput(row.birthDate) == null) {
                warnings += "出生日期无法识别，导入时将保留原始文本"
            }
            if (row.cageId.isBlank()) warnings += "未填写笼号"
            if (toeKey(row.toeId) in duplicateKeys || existingToeIds.any { toeKey(it) == toeKey(row.toeId) }) {
                warnings += "剪趾编号存在重号；系统仍以内部ID区分个体"
            }
            if (autoPrefixWithCage && row.toeId.isNotBlank() && row.cageId.isBlank()) {
                errors += "启用笼号前缀时必须填写笼号"
            }
            ImportRowValidation(index = index, errors = errors, warnings = warnings)
        }
        return ImportBatchValidationReport(validation, duplicateKeys.sorted())
    }

    private fun rowFromMap(rowNumber: Int, value: (String) -> String): ImportRowLike =
        ImportRowLike(
            mouseId = value("mouseid").trim(),
            toeId = value("toeid").trim(),
            gender = value("gender").trim(),
            cageId = value("cageid").trim(),
            genotype = value("genotype").trim(),
            strain = value("strain").trim(),
            birthDate = value("birthdate").trim(),
            litterId = value("litterid").trim(),
            status = value("status").trim().ifBlank { "存活" },
            notes = value("notes").trim(),
            rowNumber = rowNumber
        )

    private fun normalizeHeader(value: String): String =
        value.trim().lowercase().replace(Regex("[\\s_\\-（）()]+"), "")

    private fun splitDelimited(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    cell.append('"'); index++
                }
                char == '"' -> quoted = !quoted
                char == delimiter && !quoted -> {
                    result += cell.toString().trim(); cell.clear()
                }
                else -> cell.append(char)
            }
            index++
        }
        result += cell.toString().trim()
        return result
    }
}
