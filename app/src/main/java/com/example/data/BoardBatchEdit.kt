package com.example.data

/** Selection is always by immutable internal ID, never by the visible toe number. */
object BoardMouseSelection {
    fun toggle(ids: List<String>, id: String): List<String> =
        if (id in ids) ids.filterNot { it == id } else ids + id

    fun toggleGroup(ids: List<String>, group: List<String>): List<String> {
        val unique = group.distinct()
        return if (unique.all { it in ids }) ids.filterNot { it in unique } else (ids + unique).distinct()
    }

    fun activeIds(ids: List<String>, mice: List<Mouse>): List<String> {
        val active = mice.filter { isMouseAlive(it.status) }.map { it.id }.toSet()
        return ids.distinct().filter { it in active }
    }
}

enum class BoardBatchKind(val title: String) {
    MOVE("调笼"), GENDER("修改性别"), STRAIN("修改品系"), CLASSIFY("用途与阶段"), DEATH("登记死亡")
}

/** Frozen preview, checked again inside the same transaction as the write. */
data class BoardBatchEdit(
    val mice: List<Mouse>,
    val sourceCages: List<Cage>,
    val kind: BoardBatchKind,
    val target: Cage? = null,
    val value: String = "",
    val strainId: String = "",
    val field: MouseField? = null,
    val clearField: Boolean = false
) {
    fun validate() {
        require(mice.isNotEmpty() && mice.map { it.id }.distinct().size == mice.size &&
            mice.all { it.id.isNotBlank() && isMouseAlive(it.status) }) { "请选择有效在养小鼠" }
        when (kind) {
            BoardBatchKind.MOVE -> require(target != null && mice.any { it.cageId != target.id }) { "请选择不同的现有目标笼位" }
            BoardBatchKind.GENDER -> require(value in listOf(MouseGender.M, MouseGender.F, MouseGender.UNKNOWN)) { "请选择性别" }
            BoardBatchKind.STRAIN -> require(value.isNotBlank()) { "请选择或填写品系" }
            BoardBatchKind.CLASSIFY -> {
                require(field != null && field in MouseField.editable) { "请选择分类字段" }
                require(if (clearField) value.isBlank() else value.isNotBlank()) { "请选择分类值或明确清空" }
            }
            BoardBatchKind.DEATH -> Unit
        }
    }
}
