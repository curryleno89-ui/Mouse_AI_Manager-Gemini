package com.example.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/** Room v5 data-only disaster recovery. Never executes SQL supplied by a backup. */
class ColonyBackupStore(private val database: MouseLabDatabase, private val filesDir: File) {
    companion object {
        const val FORMAT = "mouselab-backup-v2"
        // Base64 JSON is bounded to avoid unbounded allocations on phones.
        const val MAX_JSON_CHARS = 48 * 1024 * 1024
        private const val MAX_IMAGE_BYTES = 24L * 1024 * 1024
        private val TABLES = listOf(
            "facility_zones", "facility_racks", "cages", "mice", "litters", "genotype_tests",
            "tissue_samplings", "cage_change_sheets", "pending_confirmations", "audit_logs",
            "primer_loci", "system_settings", "genes", "gene_assay_versions", "genotyping_batches",
            "genotyping_samples", "pcr_tasks", "pcr_gel_images", "pcr_lane_mappings",
            "pcr_interpretations", "genotype_confirmations"
        )
        private val LEGACY = linkedMapOf("zones" to "facility_zones", "racks" to "facility_racks",
            "cages" to "cages", "mice" to "mice", "litters" to "litters", "genotypeTests" to "genotype_tests")
    }

    data class Preview(val summary: String, val replacesDatabase: Boolean)
    private data class Column(val name: String, val type: String, val required: Boolean, val key: Int)
    private data class Parsed(val legacy: Boolean, val tables: Map<String, MutableList<JSONObject>>,
                              val attachments: Map<String, ByteArray>, val exportedAt: String)

    private fun columns(db: SupportSQLiteDatabase, table: String): List<Column> {
        require(table in TABLES)
        return db.query("PRAGMA table_info($table)").use { c ->
            buildList {
                while (c.moveToNext()) add(Column(c.getString(1), c.getString(2), c.getInt(3) != 0, c.getInt(5)))
            }.also { require(it.isNotEmpty()) { "数据库缺少表 $table" } }
        }
    }

    private fun rows(db: SupportSQLiteDatabase, table: String): MutableList<JSONObject> {
        require(table in TABLES)
        return db.query("SELECT * FROM $table").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val value: Any = when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                            Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                            Cursor.FIELD_TYPE_STRING -> c.getString(i)
                            else -> error("不支持的备份字段类型：$table")
                        }
                        row.put(c.getColumnName(i), value)
                    }
                    add(row)
                }
            }.toMutableList()
        }
    }

    private fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun gelDir() = File(filesDir, "genotyping_gels").canonicalFile

    private fun encodeSnapshot(db: SupportSQLiteDatabase): String {
        val root = JSONObject().put("format", FORMAT).put("schemaVersion", 5).put("exportedAt", nowIso())
        val tables = JSONObject()
        val attachments = JSONObject()
        var imageBytes = 0L
        TABLES.forEach { table ->
            val data = rows(db, table)
            if (table == "pcr_gel_images") data.forEach { row ->
                val path = row.getString("imagePath")
                if (path.isNotBlank()) {
                    val file = File(path).canonicalFile
                    require(file.parentFile == gelDir() && file.isFile) { "胶图文件缺失或不在私有胶图目录：${row.getString("id")}，未生成不完整备份" }
                    imageBytes += file.length()
                    require(imageBytes <= MAX_IMAGE_BYTES) { "胶图超过本版 JSON 备份容量上限（24 MiB）" }
                    val bytes = file.readBytes()
                    require(bytes.isNotEmpty())
                    val id = row.getString("id")
                    attachments.put(id, JSONObject().put("sha256", digest(bytes))
                        .put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP)))
                    // File names on another device are never interpreted as paths.
                    row.put("imagePath", "attachment")
                }
            }
            tables.put(table, JSONArray(data))
        }
        root.put("tables", tables).put("attachments", attachments)
        return root.toString().also { require(it.length <= MAX_JSON_CHARS) { "备份超过本版容量上限" } }
    }

    suspend fun export(): String = database.withTransaction { encodeSnapshot(database.openHelper.writableDatabase) }

    private fun parse(db: SupportSQLiteDatabase, json: String): Parsed {
        require(json.length <= MAX_JSON_CHARS) { "备份文件过大" }
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") == 5) { "仅接受 Room v5 备份；旧编号数据须走独立迁移" }
        val legacy = !root.has("format")
        require(legacy || root.getString("format") == FORMAT) { "不支持的备份格式" }
        val source = if (legacy) root else root.getJSONObject("tables")
        val mapping = if (legacy) LEGACY else TABLES.associateWith { it }
        if (!legacy) require(source.keys().asSequence().toSet() == TABLES.toSet()) { "备份表集合不完整或含未知表" }
        val tables = linkedMapOf<String, MutableList<JSONObject>>()
        for ((key, table) in mapping) {
            val array = source.getJSONArray(key)
            val schema = columns(db, table)
            val fields = schema.map { it.name }.toSet()
            val keys = schema.filter { it.key > 0 }.sortedBy { it.key }
            val ids = mutableSetOf<List<String>>()
            val data = mutableListOf<JSONObject>()
            for (i in 0 until array.length()) {
                val row = array.getJSONObject(i)
                require(row.keys().asSequence().toSet() == fields) { "$table 第 ${i + 1} 行字段不匹配" }
                val values = values(row, schema)
                val pk = keys.map { values.getAsString(it.name) ?: error("缺少主键") }
                require(pk.isNotEmpty() && pk.none { it.isBlank() } && ids.add(pk)) { "$table 存在空或重复主键" }
                if (table == "mice") {
                    val id = row.getString("id")
                    require(isInternalMouseId(id) && id == normalizeInternalMouseId(id) && extractInternalMouseSeq(id) in 1 until Long.MAX_VALUE) { "小鼠内部编号无效，请使用旧编号迁移工具" }
                }
                if (table == "system_settings") {
                    val seq = values.getAsLong("nextMouseSeq") ?: error("缺少流水号")
                    require(values.getAsLong("id") == 1L && seq in 1 until Long.MAX_VALUE) { "设置流水号无效" }
                }
                data.add(row)
            }
            tables[table] = data
        }
        val attachments = linkedMapOf<String, ByteArray>()
        if (!legacy) {
            val images = root.getJSONObject("attachments")
            val expected = tables.getValue("pcr_gel_images").filter { it.getString("imagePath").isNotBlank() }
            require(expected.all { it.getString("imagePath") == "attachment" }) { "胶图引用无效" }
            require(images.keys().asSequence().toSet() == expected.map { it.getString("id") }.toSet()) { "备份胶图附件不完整" }
            var total = 0L
            for (row in expected) {
                val id = row.getString("id")
                val item = images.getJSONObject(id)
                val bytes = Base64.decode(item.getString("base64"), Base64.DEFAULT)
                total += bytes.size
                require(bytes.isNotEmpty() && total <= MAX_IMAGE_BYTES && digest(bytes) == item.getString("sha256")) { "胶图校验失败或超出容量上限：$id" }
                attachments[id] = bytes
            }
        }
        return Parsed(legacy, tables, attachments, root.optString("exportedAt", "未知"))
    }

    private fun values(row: JSONObject, schema: List<Column>): ContentValues = ContentValues().apply {
        for (col in schema) {
            val value = row.get(col.name)
            when {
                value == JSONObject.NULL -> {
                    require(!col.required && col.key == 0) { "${col.name} 不允许为空" }
                    putNull(col.name)
                }
                col.type.equals("TEXT", true) -> {
                    require(value is String) { "${col.name} 不是文本" }
                    put(col.name, value)
                }
                col.type.equals("INTEGER", true) -> {
                    val number = when (value) {
                        is Boolean -> if (value) 1L else 0L  // legacy v5 JSON flags
                        is Int -> value.toLong()
                        is Long -> value
                        else -> error("${col.name} 不是整数")
                    }
                    put(col.name, number)
                }
                col.type.equals("REAL", true) -> {
                    require(value is Number && value.toDouble().isFinite()) { "${col.name} 不是有限数值" }
                    put(col.name, value.toDouble())
                }
                else -> error("不支持的字段类型：${col.type}")
            }
        }
    }

    suspend fun preview(json: String): Preview = database.withTransaction {
        val p = parse(database.openHelper.writableDatabase, json)
        Preview("时间：${p.exportedAt}\n${p.tables.size} 张表 · ${p.tables.values.sumOf { it.size }} 条记录 · ${p.attachments.size} 张胶图\n" +
            if (p.legacy) "旧版六表备份：仅补充不存在的记录；同主键内容不同则整单拒绝，不删除其他数据。"
            else "全量恢复将替换现有 21 张业务表；先保存本机快照。未执行的旧 AI 确认单将取消，内部编号不会回退。",
            !p.legacy)
    }

    // The safety copy is durable before any destructive write. Old versions are
    // retained independently of the DB transaction. Never prune on write failure.
    private fun snapshot(db: SupportSQLiteDatabase): File {
        val dir = File(filesDir, "backup_snapshots")
        require(dir.isDirectory || dir.mkdirs()) { "无法创建保护快照目录" }
        val dest = File(dir, "snapshot-${System.currentTimeMillis()}-${UUID.randomUUID()}.json")
        val temp = File(dir, dest.name + ".tmp")
        try {
            val bytes = encodeSnapshot(db).toByteArray(Charsets.UTF_8)
            FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
            require(temp.renameTo(dest)) { "保护快照保存失败" }
        } finally { temp.delete() }
        // File names generated exclusively here; unrelated files are untouched.
        dir.listFiles()?.filter { it.isFile && it.name.startsWith("snapshot-") && it.name.endsWith(".json") }
            ?.filter { it != dest }?.sortedByDescending { it.lastModified() }?.drop(29)?.forEach { it.delete() }
        return dest
    }

    private fun nextSequence(db: SupportSQLiteDatabase): Long {
        val setting = db.query("SELECT nextMouseSeq FROM system_settings WHERE id = 1").use {
            if (it.moveToFirst()) it.getLong(0) else 1L
        }
        val max = rows(db, "mice").maxOfOrNull { extractInternalMouseSeq(it.getString("id")) } ?: 0L
        require(max < Long.MAX_VALUE && setting in 1 until Long.MAX_VALUE)
        return maxOf(setting, max + 1)
    }

    suspend fun restore(json: String): String {
        return database.withTransaction {
                val db = database.openHelper.writableDatabase
                val p = parse(db, json) // no writes before validation
                val highWater = nextSequence(db)
                val saved = snapshot(db)
                if (!p.legacy) {
                    val dir = gelDir()
                    require(dir.isDirectory || dir.mkdirs())
                    p.tables.getValue("pcr_gel_images").forEach { row ->
                        val bytes = p.attachments[row.getString("id")] ?: return@forEach
                        val dest = File(dir, "restored-${UUID.randomUUID()}.jpg")
                        FileOutputStream(dest).use { it.write(bytes); it.fd.sync() }
                        row.put("imagePath", dest.absolutePath)
                    }
                    TABLES.asReversed().forEach { db.execSQL("DELETE FROM $it") }
                }
                for ((table, records) in p.tables) {
                    val schema = columns(db, table)
                    val existing = if (p.legacy) rows(db, table).associateBy { it.getString("id") } else emptyMap()
                    for (row in records) {
                        val content = values(row, schema)
                        val prior = if (p.legacy) existing[row.getString("id")] else null
                        if (prior != null) {
                            require(values(prior, schema).toString() == content.toString()) { "旧备份 $table 主键冲突；未覆盖现有记录" }
                            continue
                        }
                        if (!p.legacy && table == "pending_confirmations" && row.getString("status") in listOf("pending", "executing")) {
                            content.put("status", "cancelled")
                        }
                        require(db.insert(table, SQLiteDatabase.CONFLICT_ABORT, content) != -1L) { "写入 $table 失败" }
                    }
                }
                val dao = database.colonyDao()
                val settings = dao.getSettings()?.toDomain() ?: SystemSettings()
                dao.upsertSettings(SystemSettingsEntity.fromDomain(settings.copy(nextMouseSeq = maxOf(highWater, nextSequence(db)))))
                "恢复完成：${p.tables.size} 张表，${p.attachments.size} 张胶图；操作前快照 ${saved.name}"
        }
    }

    suspend fun saveProtectionSnapshot(): File = database.withTransaction { snapshot(database.openHelper.writableDatabase) }

    suspend fun listProtectionSnapshots(): List<String> = withContext(Dispatchers.IO) {
        File(filesDir, "backup_snapshots").listFiles()?.filter { it.isFile && it.name.startsWith("snapshot-") && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }?.map { it.name }.orEmpty()
    }

    suspend fun readProtectionSnapshot(name: String): String = withContext(Dispatchers.IO) {
        require(name in listProtectionSnapshots())
        File(File(filesDir, "backup_snapshots"), name).readText(Charsets.UTF_8)
    }
}
