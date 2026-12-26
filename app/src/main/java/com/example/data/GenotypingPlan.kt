package com.example.data

enum class LocusState(val label: String) {
    NONE("不涉及"), PENDING("待鉴定"), ACTIVE("已纳入鉴定批次"),
    AWAITING("待人工确认"), DONE("已确认"), REVIEW("需要复核")
}

data class MouseLocus(val mouse: String, val gene: String)
data class MousePlan(
    val id: String, val litter: String, val states: Map<String, LocusState>,
    val issues: List<String>, val references: List<BreedingGenotypeInference>,
    val versions: Map<String, String>
) {
    fun state(gene: String) = states[gene] ?: LocusState.NONE
    val pending get() = states.filterValues { it == LocusState.PENDING }.keys
}

// Scope edits never alter the underlying eligibility or completed results.
data class PlanSelection(
    val mice: Set<String>, val excluded: Set<MouseLocus> = emptySet(),
    val explicit: Set<MouseLocus> = emptySet()
) {
    fun select(ids: Set<String>, checked: Boolean) = copy(mice = if (checked) mice + ids else mice - ids)
    fun invert(ids: Set<String>) = copy(mice = (mice - ids) + (ids - mice))
    fun choose(keys: Set<MouseLocus>, checked: Boolean) =
        copy(excluded = if (checked) excluded - keys else excluded + keys)
    fun manual(key: MouseLocus, checked: Boolean) = copy(
        mice = if (checked) mice + key.mouse else mice,
        explicit = if (checked) explicit + key else explicit - key, excluded = excluded - key
    )
    fun candidates(plans: List<MousePlan>): Set<MouseLocus> = buildSet {
        for (p in plans) if (p.id in mice) {
            p.pending.forEach { add(MouseLocus(p.id, it)) }
            explicit.filter { it.mouse == p.id && p.state(it.gene) in manualStates && it.gene in p.versions }
                .forEach { add(it) }
        }
    }
    companion object {
        val manualStates = setOf(LocusState.NONE, LocusState.DONE, LocusState.REVIEW)
        fun defaults(plans: List<MousePlan>) = PlanSelection(plans.filter { it.pending.isNotEmpty() }.map { it.id }.toSet())
    }
}

internal fun PCRInterpretation.isDefinitive() = !isNonGenotypeStatus && resultValue.isNotBlank() &&
    resultValue.trim() !in GenotypingStatuses.NON_GENOTYPE_OPTIONS &&
    resultValue.trim() !in setOf("未测", "未知", "待鉴定", "待复核", "待测", "不涉及", "未确认")

// A confirmation belongs to one batch. It cannot approve later edits or another locus.
private fun ColonySnapshot.locusHistory(): Map<String, Map<String, LocusState>> {
    val batches = genotypingBatches.associateBy { it.id }
    val confirmations = genotypeConfirmations.associateBy { it.batchId to it.mouseId }
    val results = pcrInterpretations.groupBy { it.sampleId }
    val tasks = pcrTasks.flatMap { task -> task.sampleIds.map { it to task.geneId } }.groupBy({ it.first }, { it.second })
    val history = mutableMapOf<String, MutableMap<String, LocusState>>()
    for (s in genotypingSamples.sortedBy { batches[it.batchId]?.createdAt }) {
        val b = batches[s.batchId] ?: continue
        val confirmed = confirmations[b.id to s.mouseId]?.takeIf { it.confirmed }
        val reads = results[s.id].orEmpty().groupBy { it.geneId }
        val genes = s.recommendedGeneIds.ifEmpty { b.selectedGeneIds }.toSet() + tasks[s.id].orEmpty() + reads.keys
        val states = history.getOrPut(s.mouseId) { linkedMapOf() }
        for (gene in genes) {
            val records = reads[gene].orEmpty()
            val read = records.maxByOrNull { it.interpretedAt }
            val next = when {
                read == null && gene in tasks[s.id].orEmpty() && s.clipStatus != GenotypingStatuses.CLIP_LOST -> LocusState.ACTIVE
                read == null && (b.status == GenotypingStatuses.BATCH_CONFIRMED ||
                    s.clipStatus == GenotypingStatuses.CLIP_LOST) -> LocusState.PENDING
                read == null -> LocusState.ACTIVE
                records.map { it.resultValue }.distinct().size > 1 -> LocusState.REVIEW
                read.resultValue.trim() in setOf("未测", "未检测", "待测", "待鉴定") -> LocusState.PENDING
                !read.isDefinitive() -> LocusState.REVIEW
                confirmed != null && confirmed.locusResults[read.geneName] == read.resultValue &&
                    confirmed.confirmedAt >= read.interpretedAt -> LocusState.DONE
                else -> LocusState.AWAITING
            }
            // Never requeue an active task because a different batch was archived.
            if (states[gene] !in setOf(LocusState.ACTIVE, LocusState.AWAITING) &&
                (next != LocusState.PENDING || gene !in states)) states[gene] = next
        }
    }
    return history
}

fun ColonySnapshot.planMice(ids: Set<String>): List<MousePlan> {
    val byId = mice.associateBy { it.id }
    val families = litters.groupBy { normalizeLitterId(it.id) }
    val strainsById = strains.associateBy { it.id }
    val labels = strains.flatMap { strain ->
        (listOf(strain.name) + strain.aliases.split(',', '，', '、', ';', '；')).map { it.trim().lowercase() to strain }
    }.groupBy({ it.first }, { it.second })
    val active = geneAssayVersions.filter { it.isActive }.associateBy { it.id }
    val versions = genes.filter { it.id.isNotBlank() && active[it.currentVersionId]?.geneId == it.id }
        .associate { it.id to it.currentVersionId }
    val history = locusHistory()
    val names = genes.flatMap { gene ->
        listOf(gene.name, gene.shortName).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.map { it to gene.id }
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.distinct() }
    val referenceGenes = genes.filter { it.id in setOf("gene_erbb4_flox", "gene_villin_cre") }
    val references = mutableMapOf<String, List<BreedingGenotypeInference>>()
    return ids.mapNotNull { id ->
        val m = byId[id]?.takeIf { isMouseAlive(it.status) } ?: return@mapNotNull null
        val issues = linkedSetOf<String>()
        val family = families[normalizeLitterId(m.litterId)].orEmpty()
        val litter = family.singleOrNull()?.takeIf { m.litterId.isNotBlank() }
        val parents = listOfNotNull(byId[litter?.sireId], byId[litter?.damId]).distinctBy { it.id }
        val invalidFamily = family.size > 1 || parents.any { it.id == id } ||
            (litter != null && litter.sireId.isNotBlank() && litter.sireId == litter.damId)
        if (invalidFamily) issues += "窝或亲本关联冲突"
        val sources = if (invalidFamily) listOf(m) else listOf(m) + parents
        val targets = linkedSetOf<String>()
        for (source in sources) {
            val matches = labels[source.strain.trim().lowercase()].orEmpty().distinctBy { it.id }
                .filter { source.strain.isNotBlank() }
            val strain = if (source.strainId.isBlank()) matches.singleOrNull() else strainsById[source.strainId]
            when {
                source.strainId.isBlank() && matches.size > 1 -> issues += "品系别名冲突"
                source.strainId.isNotBlank() && strain == null -> issues += "品系引用失效"
                strain != null && !strain.enabled -> issues += "品系已停用 ${strain.name}"
                strain != null && matches.isNotEmpty() && matches.none { it.id == strain.id } -> issues += "品系名称与引用冲突"
                strain != null -> targets += strain.genes
            }
        }
        // A recorded, explicitly named locus may link a custom project. Never match a substring.
        if (!invalidFamily) parents.forEach { parent ->
            parent.genotype.split(';', '；', '\n').forEach { part ->
                val term = part.trim().lowercase()
                val exact = names.keys.filter { term.startsWith("$it ") || term.startsWith("$it:") || term.startsWith("$it：") }
                    .maxByOrNull { it.length }
                if (exact != null) {
                    val match = names.getValue(exact).singleOrNull()
                    if (match == null) issues += "亲本位点名称冲突 $exact" else targets += match
                }
            }
        }
        // Use only the two stable IDs supported by the existing inheritance engine.
        // A similarly named custom gene is never inferred from a substring.
        val refs = if (invalidFamily || litter == null) emptyList() else references.getOrPut(litter.id) {
            ParentalInheritanceEngine.inferForMouse(m, parents, listOf(litter), referenceGenes, active)
                .filter { it.geneId != "__none__" }
        }.map { it.copy(mouseId = id) }
        targets += refs.map { it.geneId }
        if (targets.isEmpty()) {
            if (parents.size < 2) issues += "亲本信息不全"
            if (m.strainId.isBlank() && m.strain.isBlank()) issues += "缺少品系"
            issues += "未匹配检测项目"
        }
        val states = history[id].orEmpty().toMutableMap()
        for (gene in targets) {
            if (gene !in versions) issues += "缺少有效方案 $gene"
            else states.putIfAbsent(gene, LocusState.PENDING)
        }
        states.filterValues { it == LocusState.PENDING }.keys.filter { it !in versions }.forEach {
            issues += "缺少有效方案 $it"
            states.remove(it)
        }
        if (LocusState.REVIEW in states.values) issues += "已有结果需要复核"
        MousePlan(id, m.litterId, states, issues.toList(), refs, versions)
    }
}
