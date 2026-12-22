package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class Strain(
    val id: String,
    val name: String,
    val category: String = "",
    val aliases: String = "",
    val notes: String = "",
    val zones: List<String> = listOf("zone_ac"),
    val genes: List<String> = emptyList(),
    val choices: String = "",
    val enabled: Boolean = true,
    val rank: Int = 100
)

object Strains {
    private const val ERB = "gene_erbb4_flox"
    private const val CRE = "gene_villin_cre"
    private val room = listOf("zone_104")
    private val both = room + "zone_ac"
    val defaults = listOf(
        Strain("ac-1", "Fos-CreER", "Cre/CreER", "", "c-Fos+ERT2；活性依赖神经元标记"),
        Strain("ac-2", "Krt15-IRES-Cre", "Cre/CreER", "", "Krt15；毛囊/上皮干细胞谱系追踪"),
        Strain("ac-3", "VGAT-Cre", "Cre/CreER", "", "Slc32a1/VGAT；抑制性神经元"),
        Strain("ac-4", "GAD1-Cre", "Cre/CreER", "", "Gad1/GABA 能神经元"),
        Strain("ac-5", "Avil-Cre", "Cre/CreER", "Advilin-cre", "Advilin-cre 别名；感觉神经元"),
        Strain("ac-6", "L7-Cre", "Cre/CreER", "", "Pcp2/L7；浦肯野细胞"),
        Strain("ac-7", "GluN2C-iCre", "Cre/CreER", "", "Grin2c；小脑颗粒细胞"),
        Strain("ac-8", "PV-Cre", "Cre/CreER", "", "Pvalb；PV阳性中间神经元"),
        Strain("ac-9", "CaMKIIα-CreER", "Cre/CreER", "", "Camk2a+ERT2；前脑兴奋性神经元"),
        Strain("ac-10", "Nestin-CreER", "Cre/CreER", "", "Nes；神经干细胞，诱导型"),
        Strain("ac-11", "Nestin-Cre", "Cre/CreER", "", "Nes；神经干细胞"),
        Strain("ac-12", "K14-Cre", "Cre/CreER", "", "Krt14；基底表皮/上皮"),
        Strain("ac-13", "Dppa3-Cre", "Cre/CreER", "", "Stella/Pgc7；生殖细胞/早期胚胎"),
        Strain("ac-14", "Aldh1l1-CreER", "Cre/CreER", "", "星形胶质细胞"),
        Strain("ac-15", "Emx-Cre", "Cre/CreER", "", "Emx1；皮层/海马"),
        Strain("ac-16", "Villin-Cre", "Cre/CreER", "", "Vil1；肠上皮；与104共用身份", zones = both, genes = listOf(CRE), choices = "阳性,阴性"),
        Strain("ac-17", "Ai9-flox", "报告/荧光", "", "Rosa26-CAG-LSL-tdTomato"),
        Strain("ac-18", "Ai32", "报告/荧光", "", "Rosa26-CAG-LSL-ChR2(H134R)-EYFP"),
        Strain("ac-19", "PV-GFP", "报告/荧光", "", "Pvalb；GFP"),
        Strain("ac-20", "EGFP", "报告/荧光", "", "广谱表达，具体品系待确认"),
        Strain("ac-21", "Nestin-GFP", "报告/荧光", "", "Nes；GFP"),
        Strain("ac-22", "Tet1-flox", "Flox", "", "Tet1"),
        Strain("ac-23", "Tet2-flox", "Flox", "", "Tet2"),
        Strain("ac-24", "ErbB4-flox", "Flox", "", "ErbB4；与104共用身份", zones = both, genes = listOf(ERB), choices = "F/F,F/+,+/+"),
        Strain("ac-25", "Sik1-flox", "Flox", "Sik1fl/fl", "Sik1fl/fl 别名"),
        Strain("ac-26", "Tmprss2-flox", "Flox", "", "Tmprss2"),
        Strain("ac-27", "Ctr1-flox", "Flox", "Slc31a1fl/fl", "Slc31a1fl/fl 别名"),
        Strain("ac-28", "Tet3-KO", "全身基因修饰", "", "Tet3"),
        Strain("ac-29", "Ccdc172-Flag", "全身基因修饰", "", "5'端 Flag 标签敲入"),
        Strain("ac-30", "F5-KO", "全身基因修饰", "", "目录未提供具体检测参数"),
        Strain("ac-31", "5×FAD", "疾病模型", "", "APP/PSEN1；AD模型"),
        Strain("ai14", "Ai14-flox", "报告鼠", notes = "待配置", zones = room),
        Strain("sko", "SKO", "待确认", zones = room, choices = "HO,HET,WT"),
        Strain("c57", "C57", "背景鼠", zones = room, choices = "未测,未知"),
        Strain("cko", "CKO", "组合", notes = "ErbB4-flox × Villin-Cre，仅为分类", zones = room, genes = listOf(ERB, CRE)),
        Strain("report", "Ai14-flox × Villin-Cre", "报告组合", notes = "Ai14 位点待配置", zones = room, genes = listOf(CRE))
    )

    private fun validate(rows: List<Strain>) {
        require(rows.isNotEmpty() && rows.all { it.id.isNotBlank() && it.name.isNotBlank() } &&
            rows.distinctBy { it.id }.size == rows.size &&
            rows.distinctBy { it.name.trim().lowercase() }.size == rows.size) { "品系名称和 ID 必须唯一且非空" }
    }

    fun encode(rows: List<Strain>): String {
        validate(rows)
        return JSONArray().apply {
            rows.forEach { s ->
                put(JSONObject().put("id", s.id).put("name", s.name).put("category", s.category)
                    .put("aliases", s.aliases).put("notes", s.notes).put("zones", JSONArray(s.zones))
                    .put("genes", JSONArray(s.genes)).put("choices", s.choices)
                    .put("enabled", s.enabled).put("rank", s.rank))
            }
        }.toString()
    }

    fun decode(raw: String): List<Strain> {
        if (raw.isEmpty()) return defaults
        val array = JSONArray(raw)
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            fun strings(key: String) = o.getJSONArray(key).let { a -> List(a.length()) { a.getString(it) }.distinct() }
            Strain(o.getString("id"), o.getString("name"), o.getString("category"),
                o.getString("aliases"), o.getString("notes"), strings("zones"), strings("genes"),
                o.getString("choices"), o.getBoolean("enabled"), o.getInt("rank"))
        }.also(::validate)
    }
}

fun ColonySnapshot.entryZone(cage: String, preferred: String): FacilityZone? {
    val location = runCatching { CageIdentity.resolve(cages, cage)?.zone }.getOrNull()
    return zones.singleOrNull { it.name == location }
        ?: zones.singleOrNull { it.name == preferred }
        ?: zones.singleOrNull { it.name == settings.defaultZone }
}

fun ColonySnapshot.linkedGenes(mouseIds: Set<String>): Set<String> {
    val selected = mice.filter { it.id in mouseIds }.map { it.strainId }.toSet()
    val linked = strains.filter { it.enabled && it.id in selected }.flatMap { it.genes }.toSet()
    val active = geneAssayVersions.filter { it.isActive }.associateBy { it.id }
    return genes.filter { it.id in linked && active[it.currentVersionId]?.geneId == it.id }.map { it.id }.toSet()
}
