package com.example.data

/** Suggestions are labels only. They never change animal status or a confirmed result. */
enum class MouseField(val title: String, val suggestions: List<String>) {
    STAGE("生长阶段", listOf("哺乳期", "离乳后", "育成期", "成年期", "老龄期")),
    BREEDING("繁殖分类", listOf("候选种鼠", "待配", "配繁中", "妊娠期", "哺乳中", "繁殖休整", "退役种鼠", "非繁殖")),
    GENOTYPE("基因型", emptyList()),
    EXPERIMENT("后续实验", listOf("待安排", "行为学", "影像学", "组织学", "分子检测", "长期观察", "暂无计划")),
    PURPOSE("用途", listOf("繁育", "留种", "实验", "对照", "备用"));

    fun value(m: Mouse) = when (this) {
        STAGE -> m.lifeStage
        BREEDING -> m.breedingRole
        GENOTYPE -> m.genotype
        EXPERIMENT -> m.plannedExperiment
        PURPOSE -> m.purpose
    }

    fun options(m: Mouse): Set<String> {
        val text = value(m).trim()
        if (this != GENOTYPE || text.isEmpty()) return setOf(text)
        // Original full result and explicitly separated loci only. No inference from strain.
        return setOf(text) + text.split(';', '；').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun assign(m: Mouse, raw: String): Mouse {
        val text = raw.trim()
        return when (this) {
            STAGE -> m.copy(lifeStage = text)
            BREEDING -> m.copy(breedingRole = text)
            EXPERIMENT -> m.copy(plannedExperiment = text)
            PURPOSE -> m.copy(purpose = text)
            GENOTYPE -> error("基因型不能通过批量分类修改")
        }
    }

    companion object {
        val editable = entries.filterNot { it == GENOTYPE }
    }
}

fun Mouse.matchesCategories(filters: Map<MouseField, String>) =
    filters.all { (field, choice) -> choice in field.options(this) }

fun Mouse.categorySummary() = MouseField.editable.mapNotNull { field ->
    field.value(this).takeIf { it.isNotBlank() }?.let { field.title + " · " + it }
}.joinToString("  /  ")
