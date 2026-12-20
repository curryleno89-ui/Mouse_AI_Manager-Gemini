package com.example.data

object SeedData {
    fun defaultZones(): List<FacilityZone> = listOf(
        FacilityZone(
            id = "zone_104",
            name = "104副楼二楼鼠房",
            code = "104F2",
            description = "主力 SPF 实验鼠房（含 1号架 E-H 列与 2号架 A-D 列）",
            color = "#4F46E5",
            isDefault = true
        ),
        FacilityZone(
            id = "zone_ac",
            name = "动物中心",
            code = "AC",
            description = "实验动物中心屏障繁育区（1号架、2号架）",
            color = "#10B981",
            isDefault = false
        )
    )

    fun defaultRacks(): List<FacilityRack> = listOf(
        FacilityRack(
            id = "rack_104_1",
            code = "1",
            name = "1号架 (E-H)",
            zone = "104副楼二楼鼠房",
            type = "IVC 独立送风笼架",
            capacity = 28,
            description = "E-H 列 × 7 行",
            sortOrder = 1
        ),
        FacilityRack(
            id = "rack_104_2",
            code = "2",
            name = "2号架 (A-D)",
            zone = "104副楼二楼鼠房",
            type = "IVC 独立送风笼架",
            capacity = 28,
            description = "A-D 列 × 7 行",
            sortOrder = 2
        ),
        FacilityRack(
            id = "rack_ac_1",
            code = "1",
            name = "1号架 (1A-1E)",
            zone = "动物中心",
            type = "中心屏障笼架",
            capacity = 40,
            description = "1A-1E 列 × 8 行",
            sortOrder = 3
        ),
        FacilityRack(
            id = "rack_ac_2",
            code = "2",
            name = "2号架 (2A-2E)",
            zone = "动物中心",
            type = "中心屏障笼架",
            capacity = 40,
            description = "2A-2E 列 × 8 行",
            sortOrder = 4
        )
    )

    fun defaultCages(): List<Cage> = listOf(
        Cage("E1", CageType.BREEDING, "104副楼二楼鼠房", 5, "ErbB4-flox 种鼠繁育对", "1"),
        Cage("E2", CageType.BREEDING, "104副楼二楼鼠房", 5, "Villin-Cre × ErbB4-flox 繁育对", "1"),
        Cage("E3", CageType.NORMAL, "104副楼二楼鼠房", 5, "断奶待鉴定公鼠", "1"),
        Cage("E4", CageType.NORMAL, "104副楼二楼鼠房", 5, "断奶待鉴定母鼠", "1"),
        Cage("A1", CageType.NORMAL, "104副楼二楼鼠房", 5, "实验留种雄鼠", "2"),
        Cage("B1", CageType.NORMAL, "104副楼二楼鼠房", 5, "实验留种雌鼠", "2"),
        Cage("1A1", CageType.BREEDING, "动物中心", 5, "中心屏障备份种鼠", "1"),
        Cage("2A1", CageType.NORMAL, "动物中心", 5, "备份雌鼠", "2")
    )

    fun defaultMice(): List<Mouse> = listOf(
        Mouse(
            id = "M-2026-000001",
            toeId = "0241",
            gender = MouseGender.M,
            strain = "ErbB4-flox",
            genotype = "ErbB4-flox F/F; Villin-Cre -/-",
            cageId = "E1",
            origin = MouseOrigin.BORN_HERE,
            birthDate = "2026-01-12",
            litterId = "201",
            status = MouseStatus.BREEDING,
            createdAt = "2026-01-12",
            updatedAt = "2026-01-12",
            zone = "104副楼二楼鼠房"
        ),
        Mouse(
            id = "M-2026-000002",
            toeId = "0242",
            gender = MouseGender.F,
            strain = "ErbB4-flox",
            genotype = "ErbB4-flox F/+; Villin-Cre -/-",
            cageId = "E1",
            origin = MouseOrigin.BORN_HERE,
            birthDate = "2026-01-15",
            litterId = "202",
            status = MouseStatus.BREEDING,
            createdAt = "2026-01-15",
            updatedAt = "2026-01-15",
            zone = "104副楼二楼鼠房"
        ),
        Mouse(
            id = "M-2026-000003",
            toeId = "0315",
            gender = MouseGender.M,
            strain = "ErbB4-flox; Villin-Cre",
            genotype = "ErbB4-flox F/F; Villin-Cre +/-",
            cageId = "E2",
            origin = MouseOrigin.BORN_HERE,
            birthDate = "2026-02-01",
            litterId = "210",
            status = MouseStatus.BREEDING,
            createdAt = "2026-02-01",
            updatedAt = "2026-02-01",
            zone = "104副楼二楼鼠房"
        ),
        Mouse(
            id = "M-2026-000004",
            toeId = "0316",
            gender = MouseGender.F,
            strain = "ErbB4-flox",
            genotype = "ErbB4-flox F/F; Villin-Cre -/-",
            cageId = "E2",
            origin = MouseOrigin.BORN_HERE,
            birthDate = "2026-02-02",
            litterId = "211",
            status = MouseStatus.BREEDING,
            createdAt = "2026-02-02",
            updatedAt = "2026-02-02",
            zone = "104副楼二楼鼠房"
        ),
        Mouse(
            id = "M-2026-000005",
            toeId = "0541",
            gender = MouseGender.M,
            strain = "ErbB4-flox",
            genotype = "待鉴定",
            cageId = "E3",
            origin = MouseOrigin.BORN_HERE,
            birthDate = "2026-03-10",
            litterId = "240",
            status = MouseStatus.ALIVE,
            createdAt = "2026-03-10",
            updatedAt = "2026-03-10",
            zone = "104副楼二楼鼠房"
        ),
        Mouse(
            id = "M-2026-000006",
            toeId = "0542",
            gender = MouseGender.F,
            strain = "ErbB4-flox",
            genotype = "待鉴定",
            cageId = "E4",
            origin = MouseOrigin.BORN_HERE,
            birthDate = "2026-03-10",
            litterId = "240",
            status = MouseStatus.ALIVE,
            createdAt = "2026-03-10",
            updatedAt = "2026-03-10",
            zone = "104副楼二楼鼠房"
        )
    )

    fun defaultLitters(): List<Litter> = listOf(
        Litter(
            id = "240",
            cageId = "E1",
            birthCount = 5,
            birthDate = "2026-03-10",
            sireId = "M-2026-000001",
            damId = "M-2026-000002",
            deadCount = 0,
            notes = "已部分断奶 2 只",
            weanedCount = 2,
            zone = "104副楼二楼鼠房"
        ),
        Litter(
            id = "241",
            cageId = "E2",
            birthCount = 6,
            birthDate = "2026-03-20",
            sireId = "M-2026-000003",
            damId = "M-2026-000004",
            deadCount = 0,
            notes = "新出生幼鼠待观察",
            weanedCount = 0,
            zone = "104副楼二楼鼠房"
        )
    )

    fun defaultPrimerLoci(): List<PrimerLocus> = listOf(
        PrimerLocus(
            id = "locus_erbb4",
            name = "ErbB4-flox",
            description = "ErbB4 Exon 2 Floxed 等位基因检测",
            systemType = "多重 PCR",
            forwardPrimer = "5'-CAA ATG CTC TCT CTG TGC TTT G-3'",
            reversePrimer = "5'-GTA TTG GCT GCT GTG TAG TGG-3'",
            reversePrimer2 = "5'-CCT GTA GTT CTG CAT CGT TGG-3'",
            tm = 58.5,
            wtBand = "363 bp",
            mutBand = "500 bp",
            creBand = "",
            isCustom = false
        ),
        PrimerLocus(
            id = "locus_villin_cre",
            name = "Villin-Cre",
            description = "Villin-Cre 重组酶与 WT 内参双体系检测",
            systemType = "目标基因 + 内参 PCR",
            forwardPrimer = "5'-GTG TGG GAC AGA GAA CAA ACC-3'",
            reversePrimer = "5'-ACA TCT TCA GGT TCT GCG GG-3'",
            reversePrimer2 = "5'-CTA GGC CAC AGA ATT GAA AGA TCT-3'",
            tm = 60.0,
            wtBand = "180 bp",
            mutBand = "",
            creBand = "150 bp",
            isCustom = false
        )
    )

    fun defaultAuditLogs(): List<AuditLog> = listOf(
        AuditLog(
            id = "LOG-SEED-1",
            timestamp = nowIso(),
            eventType = "SYSTEM_INIT",
            targetMice = emptyList(),
            targetCage = "",
            targetLitter = "",
            details = "初始化实验鼠房双编号系统与基因鉴定基因库",
            operatorPrompt = "系统启动自检",
            status = "SUCCESS"
        )
    )

    fun defaultGenesAndVersions(): Pair<List<Gene>, List<GeneAssayVersion>> {
        val erbb4Stages = listOf(
            PcrProgramStage(
                id = "erbb4_s1",
                name = PcrStageKind.INITIAL_DENATURE.label,
                kind = PcrStageKind.INITIAL_DENATURE,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "erbb4_s1_1", stepNumber = 1, temperatureC = 95.0, durationValue = 3, durationUnit = PcrDurationUnit.MINUTES.symbol))
            ),
            PcrProgramStage(
                id = "erbb4_s2",
                name = PcrStageKind.CYCLING.label,
                kind = PcrStageKind.CYCLING,
                cycles = 35,
                steps = listOf(
                    PcrTempStep(id = "erbb4_s2_1", stepNumber = 1, temperatureC = 95.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep(id = "erbb4_s2_2", stepNumber = 2, temperatureC = 58.5, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep(id = "erbb4_s2_3", stepNumber = 3, temperatureC = 72.0, durationValue = 40, durationUnit = PcrDurationUnit.SECONDS.symbol)
                )
            ),
            PcrProgramStage(
                id = "erbb4_s3",
                name = PcrStageKind.FINAL_EXTENSION.label,
                kind = PcrStageKind.FINAL_EXTENSION,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "erbb4_s3_1", stepNumber = 1, temperatureC = 72.0, durationValue = 5, durationUnit = PcrDurationUnit.MINUTES.symbol))
            ),
            PcrProgramStage(
                id = "erbb4_s4",
                name = PcrStageKind.HOLD.label,
                kind = PcrStageKind.HOLD,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "erbb4_s4_1", stepNumber = 1, temperatureC = 4.0, durationValue = 0, durationUnit = PcrDurationUnit.INFINITE.symbol))
            )
        )

        val erbb4Bands = listOf(
            GeneBandSpec(label = "Flox", sizeBp = 500, shouldAppear = true, meaning = "存在 Flox 等位基因"),
            GeneBandSpec(label = "WT", sizeBp = 363, shouldAppear = true, meaning = "存在 WT 等位基因")
        )

        val erbb4Rules = listOf(
            GenotypeComboRule("rule_erbb4_ff", "F/F", mapOf("Flox" to true, "WT" to false), "纯合 Flox"),
            GenotypeComboRule("rule_erbb4_fp", "F/+", mapOf("Flox" to true, "WT" to true), "杂合 Flox/+"),
            GenotypeComboRule("rule_erbb4_wt", "+/+", mapOf("Flox" to false, "WT" to true), "野生型 WT")
        )

        val erbb4Primers = listOf(
            PrimerSpec(id = "p_e_f", name = "ErbB4-F", direction = "F", sequence = "5'-CAA ATG CTC TCT CTG TGC TTT G-3'", volumeUl = 0.5),
            PrimerSpec(id = "p_e_r1", name = "ErbB4-WT-R", direction = "R", sequence = "5'-GTA TTG GCT GCT GTG TAG TGG-3'", volumeUl = 0.5),
            PrimerSpec(id = "p_e_r2", name = "ErbB4-Flox-R", direction = "R2", sequence = "5'-CCT GTA GTT CTG CAT CGT TGG-3'", volumeUl = 0.5)
        )

        val erbb4Recipe = listOf(
            PcrRecipeIngredient(name = "2× Taq Master Mix", singleRxnVolumeUl = 10.0, unit = "μL", isCommonMasterMix = true),
            PcrRecipeIngredient(name = "引物混合 (F/R1/R2)", singleRxnVolumeUl = 1.5, unit = "μL", isCommonMasterMix = true),
            PcrRecipeIngredient(name = "ddH2O", singleRxnVolumeUl = 7.5, unit = "μL", isCommonMasterMix = true),
            PcrRecipeIngredient(name = "DNA 模板", singleRxnVolumeUl = 1.0, unit = "μL", isCommonMasterMix = false, notes = "独立单管加入")
        )

        val erbb4Ver = GeneAssayVersion(
            id = "ver_erbb4_v1",
            geneId = "gene_erbb4_flox",
            versionNumber = 1,
            versionLabel = "v1.0 标准方案",
            primerF = "5'-CAA ATG CTC TCT CTG TGC TTT G-3'",
            primerR1 = "5'-GTA TTG GCT GCT GTG TAG TGG-3'",
            primerR2 = "5'-CCT GTA GTT CTG CAT CGT TGG-3'",
            tm = 58.5,
            pcrProgram = PcrProgramFormatter.toReadableText(erbb4Stages),
            expectedBands = erbb4Bands,
            interpretationOptions = erbb4Rules.map { it.resultLabel },
            recipeItems = erbb4Recipe,
            positiveControlInfo = "已知 F/+ 或 F/F 鼠尾 DNA（应见 500 bp）",
            negativeControlInfo = "ddH2O 空白对照 + WT 鼠尾 DNA（仅见 363 bp）",
            notes = "2.0% 琼脂糖凝胶电泳，120V 30min",
            isActive = true,
            createdAt = nowIso(),
            primers = erbb4Primers,
            genotypeRules = erbb4Rules,
            programStages = erbb4Stages,
            legacyProgramNeedsReview = false,
            totalVolumeUl = 20.0,
            autoCalcWater = false
        )

        val erbb4Gene = Gene(
            id = "gene_erbb4_flox",
            name = "ErbB4-flox (神经调节蛋白受体 Flox 位点)",
            shortName = "ErbB4-flox",
            assayType = AssayTypeOption.MULTIPLEX_PCR.label,
            description = "三引物单管多重 PCR 区分纯合 F/F、杂合 F/+ 与野生型 +/+",
            defaultNotes = "注意 500 bp 与 363 bp 需充分分离",
            currentVersionId = erbb4Ver.id
        )

        val creStages = listOf(
            PcrProgramStage(
                id = "cre_s1",
                name = PcrStageKind.INITIAL_DENATURE.label,
                kind = PcrStageKind.INITIAL_DENATURE,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "cre_s1_1", stepNumber = 1, temperatureC = 95.0, durationValue = 3, durationUnit = PcrDurationUnit.MINUTES.symbol))
            ),
            PcrProgramStage(
                id = "cre_s2",
                name = PcrStageKind.CYCLING.label,
                kind = PcrStageKind.CYCLING,
                cycles = 35,
                steps = listOf(
                    PcrTempStep(id = "cre_s2_1", stepNumber = 1, temperatureC = 95.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep(id = "cre_s2_2", stepNumber = 2, temperatureC = 60.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep(id = "cre_s2_3", stepNumber = 3, temperatureC = 72.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol)
                )
            ),
            PcrProgramStage(
                id = "cre_s3",
                name = PcrStageKind.FINAL_EXTENSION.label,
                kind = PcrStageKind.FINAL_EXTENSION,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "cre_s3_1", stepNumber = 1, temperatureC = 72.0, durationValue = 5, durationUnit = PcrDurationUnit.MINUTES.symbol))
            ),
            PcrProgramStage(
                id = "cre_s4",
                name = PcrStageKind.HOLD.label,
                kind = PcrStageKind.HOLD,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "cre_s4_1", stepNumber = 1, temperatureC = 4.0, durationValue = 0, durationUnit = PcrDurationUnit.INFINITE.symbol))
            )
        )

        val creCtrlStages = listOf(
            PcrProgramStage(
                id = "cre_ctrl_s1",
                name = PcrStageKind.INITIAL_DENATURE.label,
                kind = PcrStageKind.INITIAL_DENATURE,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "cre_ctrl_s1_1", stepNumber = 1, temperatureC = 95.0, durationValue = 3, durationUnit = PcrDurationUnit.MINUTES.symbol))
            ),
            PcrProgramStage(
                id = "cre_ctrl_s2",
                name = PcrStageKind.CYCLING.label,
                kind = PcrStageKind.CYCLING,
                cycles = 32,
                steps = listOf(
                    PcrTempStep(id = "cre_ctrl_s2_1", stepNumber = 1, temperatureC = 95.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep(id = "cre_ctrl_s2_2", stepNumber = 2, temperatureC = 58.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep(id = "cre_ctrl_s2_3", stepNumber = 3, temperatureC = 72.0, durationValue = 30, durationUnit = PcrDurationUnit.SECONDS.symbol)
                )
            ),
            PcrProgramStage(
                id = "cre_ctrl_s3",
                name = PcrStageKind.FINAL_EXTENSION.label,
                kind = PcrStageKind.FINAL_EXTENSION,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "cre_ctrl_s3_1", stepNumber = 1, temperatureC = 72.0, durationValue = 5, durationUnit = PcrDurationUnit.MINUTES.symbol))
            ),
            PcrProgramStage(
                id = "cre_ctrl_s4",
                name = PcrStageKind.HOLD.label,
                kind = PcrStageKind.HOLD,
                cycles = 1,
                steps = listOf(PcrTempStep(id = "cre_ctrl_s4_1", stepNumber = 1, temperatureC = 4.0, durationValue = 0, durationUnit = PcrDurationUnit.INFINITE.symbol))
            )
        )

        val crePrimers = listOf(
            PrimerSpec(id = "p_c_f", name = "Cre 正向引物", direction = "F", sequence = "5'-GTG TGG GAC AGA GAA CAA ACC-3'", volumeUl = 1.0, targetSystem = PcrSystemTag.PRIMARY),
            PrimerSpec(id = "p_c_r", name = "Cre 反向引物", direction = "R", sequence = "5'-ACA TCT TCA GGT TCT GCG GG-3'", volumeUl = 1.0, targetSystem = PcrSystemTag.PRIMARY)
        )

        val creCtrlPrimers = listOf(
            PrimerSpec(id = "p_w_f", name = "WT 内参正向", direction = "F", sequence = "5'-CTA GGC CAC AGA ATT GAA AGA TCT-3'", volumeUl = 1.0, targetSystem = PcrSystemTag.CONTROL),
            PrimerSpec(id = "p_w_r", name = "WT 内参反向", direction = "R", sequence = "5'-GTA GGT GGA AAT TCT AGC ATC ATC C-3'", volumeUl = 1.0, targetSystem = PcrSystemTag.CONTROL)
        )

        val creBands = listOf(
            GeneBandSpec(label = "Cre", sizeBp = 150, shouldAppear = true, meaning = "存在 Cre", targetSystem = PcrSystemTag.PRIMARY),
            GeneBandSpec(label = "WT", sizeBp = 180, shouldAppear = true, meaning = "存在 WT 内参", targetSystem = PcrSystemTag.CONTROL)
        )

        val creRules = listOf(
            GenotypeComboRule("rule_cre_pos", "Cre+/-", mapOf("Cre" to true, "WT" to true), "Cre 阳性 + WT 内参正常"),
            GenotypeComboRule("rule_cre_neg", "Cre-/-", mapOf("Cre" to false, "WT" to true), "Cre 阴性 + WT 内参正常")
        )

        val crePrimaryRecipe = PcrRecipeHelper.assembleFullRecipeItems(
            targetTotalUl = 20.0,
            components = PcrRecipeHelper.createDefaultNewGeneComponents(),
            primers = crePrimers,
            autoCalcWater = true
        )

        val creControlRecipe = PcrRecipeHelper.assembleFullRecipeItems(
            targetTotalUl = 20.0,
            components = PcrRecipeHelper.createDefaultNewGeneComponents(),
            primers = creCtrlPrimers,
            autoCalcWater = true
        )

        val creVer = GeneAssayVersion(
            id = "ver_villin_v1",
            geneId = "gene_villin_cre",
            versionNumber = 1,
            versionLabel = "v1.0 双体系方案",
            primerF = "5'-GTG TGG GAC AGA GAA CAA ACC-3'",
            primerR1 = "5'-ACA TCT TCA GGT TCT GCG GG-3'",
            primerR2 = "WT内参: 5'-CTA GGC CAC AGA ATT GAA AGA TCT-3'",
            tm = 60.0,
            pcrProgram = PcrProgramFormatter.toReadableText(creStages),
            expectedBands = creBands,
            interpretationOptions = creRules.map { it.resultLabel },
            recipeItems = crePrimaryRecipe,
            positiveControlInfo = "已知 Villin-Cre +/- 鼠尾 DNA（150 bp + 180 bp）",
            negativeControlInfo = "WT DNA（仅见 180 bp 内参）与 ddH2O 空白对照",
            notes = "WT 内参未扩出时禁止直接判为 Cre-/-，需复查 DNA 质量",
            isActive = true,
            createdAt = nowIso(),
            primers = crePrimers,
            genotypeRules = creRules,
            programStages = creStages,
            legacyProgramNeedsReview = false,
            totalVolumeUl = 20.0,
            autoCalcWater = true,
            controlPrimers = creCtrlPrimers,
            controlPcrProgram = PcrProgramFormatter.toReadableText(creCtrlStages),
            controlProgramStages = creCtrlStages,
            controlTotalVolumeUl = 20.0,
            controlRecipeItems = creControlRecipe,
            controlAutoCalcWater = true
        )

        val creGene = Gene(
            id = "gene_villin_cre",
            name = "Villin-Cre (肠上皮特异性 Cre 重组酶)",
            shortName = "Villin-Cre",
            assayType = AssayTypeOption.TARGET_PLUS_CONTROL.label,
            description = "目标基因 Cre (150 bp) 与 WT 内参 (180 bp) 两套独立反应体系",
            defaultNotes = "必须同时观察 WT 内参条带有效性",
            currentVersionId = creVer.id
        )

        return Pair(listOf(erbb4Gene, creGene), listOf(erbb4Ver, creVer))
    }
}
