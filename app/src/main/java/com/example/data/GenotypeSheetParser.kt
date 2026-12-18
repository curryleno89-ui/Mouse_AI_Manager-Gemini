package com.example.data

/**
 * Parses the lab's pasted genotype worksheet format.
 *
 * Supported blocks look like:
 *   *ErbB4
 *   +/+: 544, 545
 *   F/+: 546-548
 *   处死: 561
 *
 * Numeric ranges are expanded inclusively. The parser only prepares a preview;
 * it does not mutate mouse records or decide whether a cull marker means death.
 */
object GenotypeSheetParser {
    private val idToken = Regex("\\d+(?:\\s*[-~至]\\s*\\d+)?")

    fun detectToePadWidth(existingToeIds: List<String>): Int =
        existingToeIds.map { it.trim().length }
            .filter { it in 1..6 }
            .maxOrNull() ?: 0

    fun extractKnownLoci(genotypes: List<String>): List<String> =
        genotypes.asSequence()
            .flatMap { text ->
                Regex("(?:^|[;；|])\\s*([^:：;；|]+)\\s*[:：]")
                    .findAll(text).map { it.groupValues[1].trim() }
            }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

    fun suggestGeneName(rawGene: String, knownLoci: List<String>): String {
        val raw = normalizeGene(rawGene)
        return knownLoci.firstOrNull { normalizeGene(it) == raw } ?: rawGene.trim()
    }

    fun parseGenotypeSheet(rawText: String, toePadWidth: Int = 0): GenotypeSheetParseResult {
        val genes = linkedSetOf<String>()
        val results = linkedMapOf<String, MutableMap<String, String>>()
        val cullIds = linkedSetOf<String>()
        val warnings = mutableListOf<String>()
        var currentGene = ""

        rawText.lines().forEachIndexed { index, source ->
            val line = source.trim()
            if (line.isEmpty()) return@forEachIndexed

            if (line.startsWith("*")) {
                currentGene = line.removePrefix("*").trim().trimEnd(':', '：')
                if (currentGene.isBlank()) {
                    warnings += "第 ${index + 1} 行的基因位点名称为空"
                } else {
                    genes += currentGene
                }
                return@forEachIndexed
            }

            val colon = line.indexOfAny(charArrayOf(':', '：'))
            if (colon < 0) {
                warnings += "第 ${index + 1} 行无法识别，已跳过：$line"
                return@forEachIndexed
            }

            val label = line.substring(0, colon).trim()
            val values = line.substring(colon + 1)
            val isCull = label.contains("处死") || label.contains("条带弱") || label.contains("淘汰")
            val ids = parseIds(values, toePadWidth)
            if (ids.isEmpty()) {
                warnings += "第 ${index + 1} 行未识别到有效编号：$line"
                return@forEachIndexed
            }

            ids.forEach { id ->
                if (isCull) {
                    cullIds += id
                } else {
                    if (currentGene.isBlank()) {
                        warnings += "第 ${index + 1} 行缺少以 * 开头的基因位点标题，编号 $id 未写入基因型"
                    } else {
                        results.getOrPut(id) { linkedMapOf() }[currentGene] = label
                    }
                }
            }
        }

        val mice = (results.keys + cullIds).distinct().map { id ->
            val genotype = results[id].orEmpty().entries.joinToString("；") { (gene, value) -> "$gene: $value" }
            GenotypeSheetMouse(id, genotype, id in cullIds)
        }
        val rows = mice.map { mouse ->
            ImportRowLike(
                toeId = mouse.toeId,
                genotype = mouse.combinedGenotype,
                status = if (mouse.isCull) "待处置" else "存活",
                notes = if (mouse.isCull) "鉴定表标记处死/条带弱，待人工确认" else "来自基因鉴定表导入"
            )
        }
        return GenotypeSheetParseResult(
            rows = rows,
            genes = genes.map(::GenotypeSheetGene),
            mice = mice,
            cullIds = cullIds,
            warnings = warnings
        )
    }

    private fun parseIds(text: String, padWidth: Int): List<String> {
        val tokens = idToken.findAll(text).map { it.value }.toList()
        return tokens.flatMap { token ->
            val range = Regex("^(\\d+)\\s*[-~至]\\s*(\\d+)$").matchEntire(token)
            if (range == null) {
                listOf(normalizeId(token, padWidth))
            } else {
                val startText = range.groupValues[1]
                val endText = range.groupValues[2]
                val start = startText.toIntOrNull()
                val end = endText.toIntOrNull()
                if (start == null || end == null || end < start || end - start > 1000) {
                    emptyList()
                } else {
                    (start..end).map { normalizeId(it.toString(), padWidth.coerceAtLeast(startText.length)) }
                }
            }
        }.distinct()
    }

    private fun normalizeId(value: String, padWidth: Int): String =
        value.padStart(padWidth.coerceIn(0, 6), '0')

    private fun normalizeGene(value: String): String =
        value.trim().removePrefix("*").replace(Regex("\\s+"), "").lowercase()
}
