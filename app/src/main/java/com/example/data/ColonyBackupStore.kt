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
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.security.MessageDigest
import java.util.UUID

/** Room v5/v6/v7 data-only disaster recovery. Never executes SQL supplied by a backup. */
class ColonyBackupStore(private val database: MouseLabDatabase, private val filesDir: File) {
    companion object {
        const val FORMAT = "mouselab-backup-v2"
        const val ZIP_FORMAT = "mouselab-backup-zip-v3"
        // Bound hostile archives and disk use without loading image bytes into RAM.
        const val MAX_ARCHIVE_BYTES = 2L * 1024 * 1024 * 1024 + 128L * 1024 * 1024
        private const val MAX_ZIP_IMAGE_BYTES = 2L * 1024 * 1024 * 1024
        private const val MAX_ENTRY_BYTES = 256L * 1024 * 1024
        private const val MAX_ENTRIES = 20000
        private const val SNAPSHOT_BUDGET = 4L * 1024 * 1024 * 1024
        private const val SNAPSHOT_COUNT = 30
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
                              val attachments: Map<String, ByteArray>, val exportedAt: String,
                              val zipImages: Map<String, ZipImage> = emptyMap()) {
        val imageCount get() = attachments.size + zipImages.size
    }
    private data class ZipImage(val entry: String, val size: Long, val sha256: String)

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
                    // Freeze the bundled directory too, so a later release restores exactly this catalog.
                    if (table == "system_settings" && row.getString("strainLibraryJson").isEmpty())
                        row.put("strainLibraryJson", Strains.encode(Strains.defaults))
                    add(row)
                }
            }.toMutableList()
        }
    }

    private fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun gelDir() = File(filesDir, "genotyping_gels").canonicalFile

    private fun encodeSnapshot(db: SupportSQLiteDatabase): String {
        val root = JSONObject().put("format", FORMAT).put("schemaVersion", 9).put("exportedAt", nowIso())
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

    private fun parse(db: SupportSQLiteDatabase, json: String, zip: Boolean = false): Parsed {
        require(json.length <= MAX_JSON_CHARS) { "备份文件过大" }
        val root = JSONObject(json)
        val version = root.getInt("schemaVersion")
        require(version in 5..9) { "仅接受 Room v5/v6/v7/v8/v9 备份；旧编号数据须走独立迁移" }
        val legacy = !root.has("format")
        require(if (zip) !legacy && root.getString("format") == ZIP_FORMAT else legacy || root.getString("format") == FORMAT) { "不支持的备份格式" }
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
                if (version < 9 && table == "mice") row.put("breedingRole", "").put("plannedExperiment", "")
                if (version < 8 && table == "mice") row.put("purpose", "").put("lifeStage", "")
                if (version < 7 && table == "mice") row.put("strainId", "")
                if (version < 7 && table == "system_settings") row.put("strainLibraryJson", "")
                if (table == "cages" && version == 5) {
                    require(row.keys().asSequence().toSet() == fields - "label") { "旧版笼位字段不匹配" }
                    row.put("label", row.getString("id"))
                }
                require(row.keys().asSequence().toSet() == fields) { "$table 第 ${i + 1} 行字段不匹配" }
                if (table == "cages") require(row.getString("label").isNotBlank()) { "笼位显示编号为空" }
                val values = values(row, schema)
                val pk = keys.map { values.getAsString(it.name) ?: error("缺少主键") }
                require(pk.isNotEmpty() && pk.none { it.isBlank() } && ids.add(pk)) { "$table 存在空或重复主键" }
                if (table == "mice") {
                    val id = row.getString("id")
                    require(isInternalMouseId(id) && id == normalizeInternalMouseId(id) && extractInternalMouseSeq(id) in 1 until Long.MAX_VALUE) { "小鼠内部编号无效，请使用旧编号迁移工具" }
                }
                if (table == "system_settings") {
                    Strains.decode(row.getString("strainLibraryJson"))
                    val seq = values.getAsLong("nextMouseSeq") ?: error("缺少流水号")
                    require(values.getAsLong("id") == 1L && seq in 1 until Long.MAX_VALUE) { "设置流水号无效" }
                }
                data.add(row)
            }
            tables[table] = data
        }
        if (!legacy && version >= 7) {
            val raw = tables.getValue("system_settings").singleOrNull()?.getString("strainLibraryJson").orEmpty()
            val ids = Strains.decode(raw).map { it.id }.toSet()
            require(tables.getValue("mice").all {
                val ref = it.getString("strainId")
                ref.isEmpty() || ref in ids
            }) { "备份含不存在的品系关联" }
        }
        val attachments = linkedMapOf<String, ByteArray>()
        val zipImages = linkedMapOf<String, ZipImage>()
        if (!legacy) {
            val images = root.getJSONObject("attachments")
            val expected = tables.getValue("pcr_gel_images").filter { it.getString("imagePath").isNotBlank() }
            require(expected.all { it.getString("imagePath") == "attachment" }) { "胶图引用无效" }
            require(images.keys().asSequence().toSet() == expected.map { it.getString("id") }.toSet()) { "备份胶图附件不完整" }
            var total = 0L
            for (row in expected) {
                val id = row.getString("id")
                val item = images.getJSONObject(id)
                if (zip) {
                    val entry = item.getString("entry")
                    val size = item.getLong("size")
                    val hash = item.getString("sha256")
                    require(entry.matches(Regex("images/[0-9]+[.]bin")) && size in 1..MAX_ENTRY_BYTES &&
                        hash.matches(Regex("[0-9a-f]{64}")) && zipImages.values.none { it.entry == entry }) { "胶图附件清单非法：$id" }
                    total += size
                    require(total <= MAX_ZIP_IMAGE_BYTES && zipImages.size < MAX_ENTRIES - 1) { "胶图归档超出安全容量" }
                    zipImages[id] = ZipImage(entry, size, hash)
                } else {
                    val bytes = Base64.decode(item.getString("base64"), Base64.DEFAULT)
                    total += bytes.size
                    require(bytes.isNotEmpty() && total <= MAX_IMAGE_BYTES && digest(bytes) == item.getString("sha256")) { "胶图校验失败或超出容量上限：$id" }
                    attachments[id] = bytes
                }
            }
        }
        return Parsed(legacy, tables, attachments, root.optString("exportedAt", "未知"), zipImages)
    }


    /** Image bytes are streamed; only table metadata and the manifest are held in memory. */
    private fun stream(input: InputStream, output: OutputStream?, limit: Long): Pair<Long, String> {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            require(total <= limit) { "附件大小超出安全限制" }
            hash.update(buffer, 0, n)
            output?.write(buffer, 0, n)
        }
        return total to hash.digest().joinToString("") { "%02x".format(it) }
    }

    private fun encodeZip(db: SupportSQLiteDatabase, file: File) {
        val root = JSONObject().put("format", ZIP_FORMAT).put("schemaVersion", 9).put("exportedAt", nowIso())
        val tables = JSONObject()
        val attachments = JSONObject()
        var imageBytes = 0L
        var imageIndex = 0
        ZipOutputStream(FileOutputStream(file).buffered()).use { zip ->
            TABLES.forEach { table ->
                val data = rows(db, table)
                if (table == "pcr_gel_images") data.forEach { row ->
                    val path = row.getString("imagePath")
                    if (path.isNotBlank()) {
                        val image = File(path).canonicalFile
                        require(image.parentFile == gelDir() && image.isFile) { "胶图文件缺失或不在私有目录：${row.getString("id")}" }
                        require(image.length() in 1..MAX_ENTRY_BYTES && imageBytes + image.length() <= MAX_ZIP_IMAGE_BYTES &&
                            imageIndex < MAX_ENTRIES - 1) { "胶图库超出 ZIP 安全容量" }
                        val entry = "images/${imageIndex++}.bin"
                        zip.putNextEntry(ZipEntry(entry))
                        val (size, sha) = image.inputStream().use { stream(it, zip, minOf(MAX_ENTRY_BYTES, MAX_ZIP_IMAGE_BYTES - imageBytes)) }
                        zip.closeEntry()
                        require(size > 0 && size == image.length()) { "胶图在备份时发生变化" }
                        imageBytes += size
                        attachments.put(row.getString("id"), JSONObject().put("entry", entry).put("size", size).put("sha256", sha))
                        row.put("imagePath", "attachment")
                    }
                }
                tables.put(table, JSONArray(data))
            }
            val manifest = root.put("tables", tables).put("attachments", attachments).toString()
            require(manifest.length <= MAX_JSON_CHARS) { "备份元数据过大" }
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        require(file.length() <= MAX_ARCHIVE_BYTES) { "ZIP 文件过大" }
        FileOutputStream(file, true).use { it.fd.sync() }
    }

    suspend fun exportZip(file: File) = database.withTransaction {
        // A failed export never replaces a previous file.
        require(!file.exists()) { "备份目标已经存在" }
        val temp = File(file.parentFile, file.name + ".tmp-${UUID.randomUUID()}")
        try {
            encodeZip(database.openHelper.writableDatabase, temp)
            require(!file.exists() && temp.renameTo(file)) { "备份保存失败" }
        } finally { temp.delete() }
    }

    private fun readBounded(input: InputStream): String = input.bufferedReader(Charsets.UTF_8).use { reader ->
        val out = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            val n = reader.read(buffer)
            if (n < 0) break
            require(out.length + n <= MAX_JSON_CHARS) { "备份元数据过大" }
            out.append(buffer, 0, n)
        }
        out.toString()
    }

    private fun isZip(file: File): Boolean = file.inputStream().use { it.read() == 0x50 && it.read() == 0x4b }

    private fun checkZip(db: SupportSQLiteDatabase, zip: ZipFile): Parsed {
        val names = mutableSetOf<String>()
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            require(!entry.isDirectory && names.size < MAX_ENTRIES && names.add(entry.name) &&
                (entry.name == "manifest.json" || entry.name.matches(Regex("images/[0-9]+[.]bin")))) { "ZIP 含重复或未知附件" }
        }
        val manifest = zip.getEntry("manifest.json") ?: error("ZIP 缺少备份清单")
        val p = parse(db, zip.getInputStream(manifest).use { readBounded(it) }, zip = true)
        require(names == p.zipImages.values.map { it.entry }.toSet() + "manifest.json") { "ZIP 附件集合不完整" }
        for (image in p.zipImages.values) verifyImage(zip, image, null)
        return p
    }

    private fun verifyImage(zip: ZipFile, image: ZipImage, output: OutputStream?) {
        val entry = zip.getEntry(image.entry) ?: error("缺少胶图")
        require(entry.size == image.size) { "胶图文件大小不匹配" }
        val (size, hash) = zip.getInputStream(entry).use { stream(it, output, image.size) }
        require(size == image.size && hash == image.sha256) { "胶图 SHA-256 校验失败" }
    }

    suspend fun previewFile(file: File): Preview {
        require(file.isFile && file.length() <= MAX_ARCHIVE_BYTES) { "备份文件无效或过大" }
        return if (!isZip(file)) preview(file.inputStream().use { readBounded(it) })
        else database.withTransaction {
            ZipFile(file).use { previewParsed(checkZip(database.openHelper.writableDatabase, it)) }
        }
    }

    suspend fun restoreFile(file: File): String {
        require(file.isFile && file.length() <= MAX_ARCHIVE_BYTES) { "备份文件无效或过大" }
        return if (!isZip(file)) restore(file.inputStream().use { readBounded(it) })
        else database.withTransaction {
            val db = database.openHelper.writableDatabase
            ZipFile(file).use { zip -> restoreParsed(db, checkZip(db, zip), zip) }
        }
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
        previewParsed(parse(database.openHelper.writableDatabase, json))
    }

    private fun previewParsed(p: Parsed): Preview =
        Preview("时间：${p.exportedAt}\n${p.tables.size} 张表 · ${p.tables.values.sumOf { it.size }} 条记录 · ${p.imageCount} 张胶图\n" +
            if (p.legacy) "旧版六表备份：仅补充不存在的记录；同主键内容不同则整单拒绝，不删除其他数据。"
            else "全量恢复将替换现有 21 张业务表；先保存本机快照。未执行的旧 AI 确认单将取消，内部编号不会回退。",
            !p.legacy)

    // The safety copy is durable before any destructive write. Old versions are
    // retained independently of the DB transaction. Never prune on write failure.
    private fun snapshot(db: SupportSQLiteDatabase): File {
        val dir = File(filesDir, "backup_snapshots")
        require(dir.isDirectory || dir.mkdirs()) { "无法创建保护快照目录" }
        val dest = File(dir, "snapshot-${System.currentTimeMillis()}-${UUID.randomUUID()}.zip")
        val temp = File(dir, dest.name + ".tmp")
        try {
            encodeZip(db, temp)
            require(temp.renameTo(dest)) { "保护快照保存失败" }
        } finally { temp.delete() }
        // File names generated exclusively here; unrelated files are untouched.
        val older = dir.listFiles()?.filter { it.isFile && it != dest && it.name.startsWith("snapshot-") &&
            (it.name.endsWith(".json") || it.name.endsWith(".zip")) }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name }).orEmpty()
        // The latest complete snapshot is always kept, even if it exceeds the target.
        // Pruning only happens after a durable replacement exists.
        val keep = snapshotRetentionCount(listOf(dest.length()) + older.map { it.length() }, SNAPSHOT_COUNT, SNAPSHOT_BUDGET)
        older.drop(keep - 1).forEach { if (!it.delete()) android.util.Log.w("ColonyBackup", "Old snapshot could not be pruned") }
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

    suspend fun restore(json: String): String = database.withTransaction {
        val db = database.openHelper.writableDatabase
        restoreParsed(db, parse(db, json), null)
    }

    private suspend fun restoreParsed(db: SupportSQLiteDatabase, p: Parsed, zip: ZipFile?): String {
                val highWater = nextSequence(db)
                val saved = snapshot(db)
                if (!p.legacy) {
                    val dir = gelDir()
                    require(dir.isDirectory || dir.mkdirs())
                    p.tables.getValue("pcr_gel_images").forEach { row ->
                        val id = row.getString("id")
                        val bytes = p.attachments[id]
                        val image = p.zipImages[id]
                        if (bytes == null && image == null) return@forEach
                        val dest = File(dir, "restored-${UUID.randomUUID()}.jpg")
                        FileOutputStream(dest).use { out ->
                            if (image != null) verifyImage(requireNotNull(zip), image, out) else out.write(requireNotNull(bytes))
                            out.fd.sync()
                        }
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
                return "恢复完成：${p.tables.size} 张表，${p.imageCount} 张胶图；操作前快照 ${saved.name}"
    }

    suspend fun saveProtectionSnapshot(): File = database.withTransaction { snapshot(database.openHelper.writableDatabase) }

    suspend fun listProtectionSnapshots(): List<String> = withContext(Dispatchers.IO) {
        File(filesDir, "backup_snapshots").listFiles()?.filter { it.isFile && it.name.startsWith("snapshot-") && (it.name.endsWith(".json") || it.name.endsWith(".zip")) }
            ?.sortedByDescending { it.lastModified() }?.map { it.name }.orEmpty()
    }

    suspend fun protectionSnapshotFile(name: String): File = withContext(Dispatchers.IO) {
        require(name in listProtectionSnapshots())
        val directory = File(filesDir, "backup_snapshots").canonicalFile
        File(directory, name).canonicalFile.also { require(it.parentFile == directory && it.isFile) }
    }

    suspend fun readProtectionSnapshot(name: String): String {
        val file = protectionSnapshotFile(name)
        require(file.name.endsWith(".json")) { "ZIP 快照请使用文件恢复入口" }
        return withContext(Dispatchers.IO) { file.inputStream().use { readBounded(it) } }
    }
}


/** Lengths are newest-first. Retain a contiguous history, never delete the newest. */
internal fun snapshotRetentionCount(lengths: List<Long>, maxCount: Int, budget: Long): Int {
    require(maxCount > 0 && budget > 0 && lengths.all { it >= 0 })
    if (lengths.isEmpty()) return 0
    var count = 1
    var used = lengths.first()
    for (size in lengths.drop(1)) {
        if (count >= maxCount || used > budget || size > budget - used) break
        used += size
        count++
    }
    return count
}
