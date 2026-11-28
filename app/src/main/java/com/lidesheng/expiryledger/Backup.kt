package com.lidesheng.expiryledger

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** 数据导出 / 导入（JSON 文本，包含回收站） */
object Backup {

    data class ImportResult(val inserted: Int, val skipped: Int, val failed: Int)

    fun exportJson(repo: LedgerRepository): String {
        val arr = JSONArray()
        for (b in repo.listAll()) {
            arr.put(JSONObject().apply {
                put("barcode", b.barcode)
                put("name", b.name)
                put("productionDate", b.productionDate.toString())
                put("shelfLifeValue", b.shelfLifeValue)
                put("shelfLifeUnit", b.unit.label)
                put("expiryDate", b.expiryDate.toString())
                if (b.deletedAt == null) put("deletedAt", JSONObject.NULL) else put("deletedAt", b.deletedAt)
                put("createdAt", b.createdAt)
            })
        }
        return JSONObject().apply {
            put("app", "expiry_ledger")
            put("version", 1)
            put("exportedAt", LocalDateTime.now().toString())
            put("count", arr.length())
            put("batches", arr)
        }.toString(2)
    }

    fun importJson(repo: LedgerRepository, text: String): ImportResult {
        val arr: JSONArray = try {
            JSONArray(text.trim())
        } catch (_: Exception) {
            try {
                JSONObject(text.trim()).getJSONArray("batches")
            } catch (_: Exception) {
                return ImportResult(0, 0, 1)
            }
        }

        var inserted = 0
        var skipped = 0
        var failed = 0

        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                val barcode = o.optString("barcode").trim()
                val name = o.optString("name").trim().ifBlank { "未命名商品" }
                val prod = LocalDate.parse(o.optString("productionDate"))
                val value = o.optInt("shelfLifeValue", 0)
                val unit = LifeUnit.from(o.optString("shelfLifeUnit"))
                val deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt")
                val createdAt = if (o.isNull("createdAt")) null else o.optLong("createdAt")

                if (barcode.isBlank() || value <= 0) {
                    failed++
                    continue
                }
                if (repo.importOne(barcode, name, prod, value, unit, deletedAt, createdAt)) {
                    inserted++
                } else {
                    skipped++
                }
            } catch (_: Exception) {
                failed++
            }
        }
        return ImportResult(inserted, skipped, failed)
    }
}

/**
 * 每做一次保存（新增/编辑/已处理/恢复/彻底删除/导入）就自动拍一份快照，
 * 写到手机根目录的 /sdcard/赏味期/ 下，文件名带时间和动作。
 */
object AutoBackup {

    const val DIR_NAME = "赏味期"
    private const val PREFS = "expiry_settings"
    private const val KEY_ENABLED = "auto_backup_enabled"

    /** 用户是否开启"每次保存自动备份"，默认开 */
    fun isEnabled(context: android.content.Context): Boolean =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: android.content.Context, on: Boolean) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun dir(): java.io.File =
        java.io.File(android.os.Environment.getExternalStorageDirectory(), DIR_NAME)

    fun canWrite(): Boolean = android.os.Environment.isExternalStorageManager()

    /** 最近一次备份文件（没有则 null） */
    fun latestFile(): java.io.File? {
        val d = dir()
        if (!d.isDirectory) return null
        return d.listFiles { f ->
            f.isFile && Regex("^\\d{14} - 存档\\.json$").matches(f.name)
        }?.maxByOrNull { it.lastModified() }
    }

    /** 拍一份快照，返回写入的文件（失败返回 null）。文件名：20261120121354 - 存档.json */
    fun snapshot(repo: LedgerRepository, action: String): java.io.File? {
        if (!canWrite()) return null
        return try {
            val d = dir()
            if (!d.exists()) d.mkdirs()
            val now = java.time.LocalDateTime.now()
            val stamp = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
            val file = java.io.File(d, "$stamp - 存档.json")
            file.writeText(Backup.exportJson(repo), Charsets.UTF_8)
            file
        } catch (_: Exception) {
            null
        }
    }
}
