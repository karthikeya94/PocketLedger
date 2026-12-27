package com.tallyra.ledger.data.legacy

import android.content.ContentValues
import android.database.Cursor
import com.tallyra.ledger.domain.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private fun Cursor.getStringOrEmpty(index: Int): String =
    if (index < 0 || isNull(index)) "" else getString(index) ?: ""

private fun Cursor.getLongOrZero(index: Int): Long =
    if (index < 0 || isNull(index)) 0L else getLong(index)

private fun Cursor.getIntOrZero(index: Int): Int =
    if (index < 0 || isNull(index)) 0 else getInt(index)

private fun Cursor.getDoubleOrZero(index: Int): Double =
    if (index < 0 || isNull(index)) 0.0 else getDouble(index)

class TransactionDao(private val legacyDb: LegacyLedgerDb) {

    private val baseSelect = """
        SELECT i.AID, i.uid, i.DO_TYPE, i.AMOUNT_ACCOUNT, i.ZMONEY, i.WDATE, i.ZDATE,
               i.ctgUid, COALESCE(c.NAME, i.CATEGORY_NAME, '') AS cat_name,
               COALESCE(c.pUid, '0') AS parent_uid,
               COALESCE(p.NAME, c.NAME, i.CATEGORY_NAME, '') AS parent_name,
               i.assetUid, COALESCE(a.NIC_NAME, i.ASSET_NIC, '') AS acc_name,
               COALESCE(i.toAssetUid, '') AS to_asset_uid,
               COALESCE(i.ZCONTENT, '') AS note,
               COALESCE(i.ZDATA, '') AS desc_text,
               COALESCE(i.currencyUid, 'INR_INR') AS currency_uid
        FROM INOUTCOME i
        LEFT JOIN ZCATEGORY c ON i.ctgUid = c.uid
        LEFT JOIN ZCATEGORY p ON c.pUid = p.uid AND c.pUid != '0'
        LEFT JOIN ASSETS a ON i.assetUid = a.uid
        WHERE COALESCE(i.IS_DEL, 0) = 0
    """.trimIndent()

    fun getTransactionsInRange(
        startDate: LocalDate,
        endDate: LocalDate,
        orderAsc: Boolean = false
    ): List<LedgerTransaction> {
        val db = legacyDb.getDatabase()
        val order = if (orderAsc) "ASC" else "DESC"
        val sql = "$baseSelect AND i.WDATE >= ? AND i.WDATE <= ? ORDER BY i.WDATE $order, i.ZDATE $order, i.AID $order"
        return db.rawQuery(sql, arrayOf(startDate.toString(), endDate.toString())).use { c ->
            buildList {
                while (c.moveToNext()) add(c.toLedgerTransaction())
            }
        }
    }

    fun getAllActiveTransactions(orderAsc: Boolean = false): List<LedgerTransaction> {
        val db = legacyDb.getDatabase()
        val order = if (orderAsc) "ASC" else "DESC"
        val sql = "$baseSelect ORDER BY i.WDATE $order, i.ZDATE $order, i.AID $order"
        return db.rawQuery(sql, null).use { c ->
            buildList {
                while (c.moveToNext()) add(c.toLedgerTransaction())
            }
        }
    }

    fun getByUid(uid: String): LedgerTransaction? {
        val db = legacyDb.getDatabase()
        val sql = "$baseSelect AND i.uid = ? LIMIT 1"
        return db.rawQuery(sql, arrayOf(uid)).use { c ->
            if (c.moveToFirst()) c.toLedgerTransaction() else null
        }
    }

    fun getDistinctNoteSuggestions(prefix: String, limit: Int = 8): List<String> {
        if (prefix.isBlank()) return emptyList()
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT DISTINCT ZCONTENT FROM INOUTCOME
            WHERE COALESCE(IS_DEL, 0) = 0 AND ZCONTENT LIKE ? AND TRIM(ZCONTENT) != ''
            ORDER BY UTIME DESC LIMIT ?
            """.trimIndent(),
            arrayOf("%$prefix%", limit.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(c.getString(0))
            }
        }
    }

    fun countByCategory(categoryUid: String): Int {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            "SELECT COUNT(*) FROM INOUTCOME WHERE COALESCE(IS_DEL, 0) = 0 AND ctgUid = ?",
            arrayOf(categoryUid)
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun getTopFrequentCategories(sinceDate: LocalDate, limit: Int = 5): List<FrequentCategory> {
        if (limit <= 0) return emptyList()
        val db = legacyDb.getDatabase()
        val sql = """
            SELECT i.ctgUid,
                   COALESCE(c.NAME, '') AS cat_name,
                   COALESCE(c.pUid, '0') AS parent_uid,
                   COALESCE(p.NAME, c.NAME, '') AS parent_name,
                   i.DO_TYPE,
                   COUNT(*) AS usage_count,
                   MAX(i.WDATE) AS latest_date,
                   MAX(i.ZDATE) AS latest_ts
            FROM INOUTCOME i
            INNER JOIN ZCATEGORY c ON i.ctgUid = c.uid AND COALESCE(c.C_IS_DEL, 0) = 0
            LEFT JOIN ZCATEGORY p ON c.pUid = p.uid AND c.pUid != '0' AND COALESCE(p.C_IS_DEL, 0) = 0
            WHERE COALESCE(i.IS_DEL, 0) = 0
              AND i.DO_TYPE IN ('0', '1')
              AND i.WDATE >= ?
              AND i.ctgUid IS NOT NULL AND TRIM(i.ctgUid) != ''
            GROUP BY i.ctgUid, i.DO_TYPE
            ORDER BY usage_count DESC, latest_date DESC, latest_ts DESC
            LIMIT ?
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(sinceDate.toString(), limit.toString())).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val catUid = c.getStringOrEmpty(0)
                    val catName = c.getStringOrEmpty(1)
                    val rawParentUid = c.getStringOrEmpty(2)
                    val rawParentName = c.getStringOrEmpty(3)
                    val effectiveParentUid = if (rawParentUid == "0" || rawParentUid.isBlank()) catUid else rawParentUid
                    val effectiveParentName = if (rawParentName.isBlank()) catName else rawParentName
                    add(
                        FrequentCategory(
                            categoryUid = catUid,
                            categoryName = catName,
                            parentCategoryUid = effectiveParentUid,
                            parentCategoryName = effectiveParentName,
                            type = TxType.fromDoType(c.getStringOrEmpty(4)),
                            usageCount = c.getIntOrZero(5)
                        )
                    )
                }
            }
        }
    }

    fun insert(
        type: TxType,
        amount: Money,
        date: LocalDate,
        timestampMs: Long,
        categoryUid: String,
        accountUid: String,
        toAccountUid: String = "",
        note: String = "",
        description: String = "",
        currencyUid: String = "INR_INR",
        uid: String = UUID.randomUUID().toString()
    ): String {
        val db = legacyDb.getDatabase()
        val amountStr = amount.toPlainDecimalString()
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("uid", uid)
            put("assetUid", accountUid)
            put("CARDDIVIDMONTH", "0")
            put("ctgUid", categoryUid)
            put("toAssetUid", toAccountUid)
            put("ZCONTENT", note)
            put("ZDATE", timestampMs.toString())
            put("WDATE", date.toString())
            putNull("wtime")
            putNull("paid")
            put("DO_TYPE", type.doType)
            put("ZMONEY", amountStr)
            put("txUidTrans", "")
            put("ZDATA", description)
            put("SMS_RDATE", "")
            put("IN_ZMONEY", amountStr)
            putNull("ASSET_NIC")
            putNull("CATEGORY_NAME")
            put("cardDivideUid", "")
            put("CARD_DIVIDE_MONTH_STR", "")
            put("MARK", 0)
            putNull("txUidFee")
            putNull("SMS_ORIGIN")
            putNull("SMS_PARSE_CONTENT")
            put("IS_DEL", 0)
            put("UTIME", now)
            put("currencyUid", currencyUid)
            put("AMOUNT_ACCOUNT", amount.toDouble())
            putNull("lat")
            putNull("lng")
            putNull("gstd")
            put("isSynced", 0)
            putNull("syncTime")
            put("syncVersion", 0)
        }
        db.insertOrThrow("INOUTCOME", null, values)
        legacyDb.notifyChanged("INOUTCOME")
        return uid
    }

    fun update(
        uid: String,
        type: TxType,
        amount: Money,
        date: LocalDate,
        timestampMs: Long,
        categoryUid: String,
        accountUid: String,
        toAccountUid: String,
        note: String,
        description: String
    ) {
        val db = legacyDb.getDatabase()
        val amountStr = amount.toPlainDecimalString()
        val values = ContentValues().apply {
            put("DO_TYPE", type.doType)
            put("AMOUNT_ACCOUNT", amount.toDouble())
            put("ZMONEY", amountStr)
            put("IN_ZMONEY", amountStr)
            put("WDATE", date.toString())
            put("ZDATE", timestampMs.toString())
            put("ctgUid", categoryUid)
            put("assetUid", accountUid)
            put("toAssetUid", toAccountUid)
            put("ZCONTENT", note)
            put("ZDATA", description)
            put("UTIME", System.currentTimeMillis())
            put("isSynced", 0)
        }
        db.update("INOUTCOME", values, "uid = ?", arrayOf(uid))
        legacyDb.notifyChanged("INOUTCOME")
    }

    fun deleteHard(uid: String) {
        val db = legacyDb.getDatabase()
        db.delete("INOUTCOME", "uid = ?", arrayOf(uid))
        db.delete("TX_TAG", "txUid = ?", arrayOf(uid))
        db.delete("PHOTO", "txUid = ?", arrayOf(uid))
        legacyDb.notifyChanged("INOUTCOME", "TX_TAG", "PHOTO")
    }

    fun getAccountNetMap(upToDate: LocalDate? = null): Map<String, Money> {
        val db = legacyDb.getDatabase()
        val whereClause = if (upToDate != null) {
            "WHERE COALESCE(IS_DEL, 0) = 0 AND WDATE <= ?"
        } else {
            "WHERE COALESCE(IS_DEL, 0) = 0"
        }
        val args = if (upToDate != null) arrayOf(upToDate.toString()) else null
        val sql = """
            SELECT assetUid,
                   COALESCE(SUM(CASE
                       WHEN DO_TYPE = '0' THEN ROUND(AMOUNT_ACCOUNT * 100)
                       WHEN DO_TYPE = '1' THEN -ROUND(AMOUNT_ACCOUNT * 100)
                       ELSE 0
                   END), 0) AS net_minor
            FROM INOUTCOME
            $whereClause
            GROUP BY assetUid
        """.trimIndent()
        return db.rawQuery(sql, args).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    put(c.getStringOrEmpty(0), Money(c.getLongOrZero(1)))
                }
            }
        }
    }

    fun clearContentsOnly() {
        val db = legacyDb.getDatabase()
        db.beginTransaction()
        try {
            listOf(
                "INOUTCOME", "MEMO", "TX_TAG", "PHOTO",
                "BUDGET", "BUDGET_AMOUNT", "FAVTRANSACTION", "REPEATTRANSACTION"
            ).forEach { table ->
                db.delete(table, null, null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        legacyDb.notifyAllChanged()
    }

    private fun Cursor.toLedgerTransaction(): LedgerTransaction {
        val tsRaw = getStringOrEmpty(6)
        val tsMs = tsRaw.toLongOrNull() ?: System.currentTimeMillis()
        val wdateRaw = getStringOrEmpty(5)
        val date = runCatching { LocalDate.parse(wdateRaw) }.getOrElse {
            Instant.ofEpochMilli(tsMs).atZone(ZoneId.systemDefault()).toLocalDate()
        }
        val amount = Money.fromDouble(getDoubleOrZero(3))
        val catUid = getStringOrEmpty(7)
        val catName = getStringOrEmpty(8)
        val pUidRaw = getStringOrEmpty(9)
        val pName = getStringOrEmpty(10)
        val effectiveParentUid = if (pUidRaw == "0" || pUidRaw.isBlank()) catUid else pUidRaw
        val effectiveParentName = if (pName.isBlank()) catName else pName
        return LedgerTransaction(
            aid = getLongOrZero(0),
            uid = getStringOrEmpty(1),
            type = TxType.fromDoType(getStringOrEmpty(2)),
            amount = amount,
            date = date,
            timestampMs = tsMs,
            categoryUid = catUid,
            categoryName = catName,
            parentCategoryUid = effectiveParentUid,
            parentCategoryName = effectiveParentName,
            accountUid = getStringOrEmpty(11),
            accountName = getStringOrEmpty(12),
            toAccountUid = getStringOrEmpty(13),
            note = getStringOrEmpty(14),
            description = getStringOrEmpty(15),
            currencyUid = getStringOrEmpty(16).ifBlank { "INR_INR" }
        )
    }
}

class CategoryDao(private val legacyDb: LegacyLedgerDb) {

    fun getAllActive(): List<Category> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT uid, COALESCE(NAME, ''), COALESCE(TYPE, 1), COALESCE(STATUS, 0),
                   COALESCE(pUid, '0'), COALESCE(ORDERSEQ, 0)
            FROM ZCATEGORY
            WHERE COALESCE(C_IS_DEL, 0) = 0
            ORDER BY TYPE ASC, ORDERSEQ ASC, ID ASC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Category(
                            uid = c.getStringOrEmpty(0),
                            name = c.getStringOrEmpty(1),
                            type = c.getIntOrZero(2),
                            status = c.getIntOrZero(3),
                            parentUid = c.getStringOrEmpty(4).ifBlank { "0" },
                            orderSeq = c.getIntOrZero(5)
                        )
                    )
                }
            }
        }
    }

    fun getByUid(uid: String): Category? =
        getAllActive().firstOrNull { it.uid == uid }

    fun existsActive(uid: String): Boolean {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            "SELECT 1 FROM ZCATEGORY WHERE uid = ? AND COALESCE(C_IS_DEL, 0) = 0 LIMIT 1",
            arrayOf(uid)
        ).use { it.moveToFirst() }
    }

    fun insert(name: String, type: Int, parentUid: String = "0"): String {
        val db = legacyDb.getDatabase()
        val maxSeq = db.rawQuery("SELECT COALESCE(MAX(ORDERSEQ), 0) FROM ZCATEGORY", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val uid = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("uid", uid)
            put("NAME", name.trim())
            put("TYPE", type)
            put("STATUS", if (parentUid == "0") 0 else 2)
            put("pUid", parentUid)
            put("ORDERSEQ", maxSeq + 1)
            put("C_IS_DEL", 0)
            put("C_UTIME", System.currentTimeMillis())
            put("isSynced", 0)
        }
        db.insertOrThrow("ZCATEGORY", null, values)
        legacyDb.notifyChanged("ZCATEGORY")
        return uid
    }

    fun updateName(uid: String, name: String) {
        val db = legacyDb.getDatabase()
        val values = ContentValues().apply {
            put("NAME", name.trim())
            put("C_UTIME", System.currentTimeMillis())
            put("isSynced", 0)
        }
        db.update("ZCATEGORY", values, "uid = ?", arrayOf(uid))
        legacyDb.notifyChanged("ZCATEGORY")
    }

    fun updateCategory(uid: String, name: String, parentUid: String) {
        val normalizedParent = parentUid.trim().ifBlank { "0" }.let { if (it == uid) "0" else it }
        val db = legacyDb.getDatabase()
        val values = ContentValues().apply {
            put("NAME", name.trim())
            put("pUid", normalizedParent)
            put("STATUS", if (normalizedParent == "0") 0 else 2)
            put("C_UTIME", System.currentTimeMillis())
            put("isSynced", 0)
        }
        db.update("ZCATEGORY", values, "uid = ?", arrayOf(uid))
        legacyDb.notifyChanged("ZCATEGORY")
    }

    fun updateOrder(orderedUids: List<String>) {
        val db = legacyDb.getDatabase()
        db.beginTransaction()
        try {
            orderedUids.forEachIndexed { idx, uid ->
                val v = ContentValues().apply {
                    put("ORDERSEQ", idx + 1)
                    put("C_UTIME", System.currentTimeMillis())
                }
                db.update("ZCATEGORY", v, "uid = ?", arrayOf(uid))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        legacyDb.notifyChanged("ZCATEGORY")
    }

    fun softDelete(uid: String) {
        val db = legacyDb.getDatabase()
        val v = ContentValues().apply {
            put("C_IS_DEL", 1)
            put("C_UTIME", System.currentTimeMillis())
            put("isSynced", 0)
        }
        db.update("ZCATEGORY", v, "uid = ?", arrayOf(uid))
        legacyDb.notifyChanged("ZCATEGORY")
    }

    fun softDeleteWithChildren(uid: String) {
        val db = legacyDb.getDatabase()
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val v = ContentValues().apply {
                put("C_IS_DEL", 1)
                put("C_UTIME", now)
                put("isSynced", 0)
            }
            db.update("ZCATEGORY", v, "uid = ? OR pUid = ?", arrayOf(uid, uid))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        legacyDb.notifyChanged("ZCATEGORY")
    }
}

class AccountDao(private val legacyDb: LegacyLedgerDb) {

    fun getAssetGroups(): List<AssetGroup> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT uid, COALESCE(ACC_GROUP_NAME, ''), COALESCE(TYPE, 1), COALESCE(ORDERSEQ, 0)
            FROM ASSETGROUP
            WHERE COALESCE(IS_DEL, 0) = 0
            ORDER BY ORDERSEQ ASC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(AssetGroup(c.getStringOrEmpty(0), c.getStringOrEmpty(1), c.getIntOrZero(2), c.getIntOrZero(3)))
                }
            }
        }
    }

    fun getAccounts(): List<Account> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT uid, COALESCE(NIC_NAME, ''), COALESCE(groupUid, '1'), COALESCE(currencyUid, 'INR_INR'),
                   COALESCE(cardAssetUid, ''), COALESCE(CARD_DAY_FIN, '1'), COALESCE(CARD_DAY_PAY, '1'),
                   COALESCE(ORDERSEQ, 0), COALESCE(IS_TRANS_EXPENSE, 0)
            FROM ASSETS
            ORDER BY ORDERSEQ ASC, ID ASC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Account(
                            uid = c.getStringOrEmpty(0),
                            name = c.getStringOrEmpty(1),
                            groupUid = c.getStringOrEmpty(2),
                            currencyUid = c.getStringOrEmpty(3),
                            cardAssetUid = c.getStringOrEmpty(4),
                            cardDayFin = c.getStringOrEmpty(5),
                            cardDayPay = c.getStringOrEmpty(6),
                            orderSeq = c.getIntOrZero(7),
                            isTransExpense = c.getIntOrZero(8)
                        )
                    )
                }
            }
        }
    }

    fun exists(uid: String): Boolean {
        val db = legacyDb.getDatabase()
        return db.rawQuery("SELECT 1 FROM ASSETS WHERE uid = ? LIMIT 1", arrayOf(uid))
            .use { it.moveToFirst() }
    }

    fun getMainCurrency(): CurrencyInfo {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT uid, COALESCE(NAME, 'INR - India (₹)'), COALESCE(ISO, 'INR'),
                   COALESCE(SYMBOL, '₹'), COALESCE(DECIMAL_POINT, 2), COALESCE(RATE, 1.0),
                   COALESCE(IS_MAIN_CURRENCY, 1), COALESCE(SYMBOL_POSITION, 'P')
            FROM CURRENCY
            WHERE COALESCE(IS_DEL, 0) = 0
            ORDER BY IS_MAIN_CURRENCY DESC, ORDER_SEQ ASC LIMIT 1
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                CurrencyInfo(
                    uid = c.getStringOrEmpty(0),
                    name = c.getStringOrEmpty(1),
                    iso = c.getStringOrEmpty(2),
                    symbol = c.getStringOrEmpty(3),
                    decimalPoint = c.getIntOrZero(4),
                    rate = c.getDoubleOrZero(5),
                    isMain = c.getIntOrZero(6) == 1,
                    symbolPosition = c.getStringOrEmpty(7)
                )
            } else {
                CurrencyInfo("INR_INR", "INR - India (₹)", "INR", "₹", 2, 1.0, true, "P")
            }
        }
    }

    fun insertAccount(
        name: String,
        groupUid: String,
        currencyUid: String = "INR_INR",
        cardDayFin: String = "1",
        cardDayPay: String = "1",
        cardAssetUid: String = ""
    ): String {
        val db = legacyDb.getDatabase()
        val maxSeq = db.rawQuery("SELECT COALESCE(MAX(ORDERSEQ), 0) FROM ASSETS", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val uid = UUID.randomUUID().toString()
        val v = ContentValues().apply {
            put("uid", uid)
            put("NIC_NAME", name.trim())
            put("groupUid", groupUid)
            put("currencyUid", currencyUid)
            put("cardAssetUid", cardAssetUid)
            put("CARD_DAY_FIN", cardDayFin)
            put("CARD_DAY_PAY", cardDayPay)
            put("ORDERSEQ", maxSeq + 1)
            put("ZDATA", "")
            put("ZDATA1", "")
            put("ZDATA2", "0")
            put("IS_TRANS_EXPENSE", 0)
            put("IS_CARD_AUTO_PAY", 0)
            put("SMS_TEL", "")
            put("SMS_STRING", "")
            put("A_UTIME", System.currentTimeMillis())
            put("CARD_USAGE_HURDLE_TYPE", 1)
            put("CARD_USAGE_HURDLE_AMOUNT", 0.0)
            put("isSynced", 0)
        }
        db.insertOrThrow("ASSETS", null, v)
        legacyDb.notifyChanged("ASSETS")
        return uid
    }

    fun updateAccount(uid: String, name: String, groupUid: String, cardDayFin: String, cardDayPay: String) {
        val db = legacyDb.getDatabase()
        val v = ContentValues().apply {
            put("NIC_NAME", name.trim())
            put("groupUid", groupUid)
            put("CARD_DAY_FIN", cardDayFin)
            put("CARD_DAY_PAY", cardDayPay)
            put("A_UTIME", System.currentTimeMillis())
            put("isSynced", 0)
        }
        db.update("ASSETS", v, "uid = ?", arrayOf(uid))
        legacyDb.notifyChanged("ASSETS")
    }
}

class ConfigDao(private val legacyDb: LegacyLedgerDb) {

    fun getRawMap(): Map<String, String> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            "SELECT dataTypeKey, COALESCE(ZDATA, '') FROM ZETC WHERE COALESCE(isDel, 0) = 0 AND dataTypeKey IS NOT NULL AND dataTypeKey != ''",
            null
        ).use { c ->
            buildMap {
                while (c.moveToNext()) put(c.getStringOrEmpty(0), c.getStringOrEmpty(1))
            }
        }
    }

    fun getConfig(): LedgerConfig {
        val map = getRawMap()
        return LedgerConfig(
            startDay = map["start_day"]?.toIntOrNull()?.coerceIn(1, 28) ?: 1,
            weekStartDay = map["week_start_day"]?.toIntOrNull() ?: 0,
            carryOver = map["carry_over"] == "1",
            moneyColorSet = map["money_color"]?.toIntOrNull() ?: 0,
            useSubCategory = (map["use_sub_category"] ?: "1") == "1",
            showMemoOnDayList = (map["show_tx_memo_on_day_list"] ?: "1") == "1",
            useAutoComplete = (map["use_auto_complete"] ?: "1") == "1",
            inputFormOrder = map["input_form_order"]?.toIntOrNull() ?: 1,
            timeDisplayOrder = map["time_display_order"]?.toIntOrNull() ?: 2,
            mainTabFirstView = map["main_tab_first_view"]?.toIntOrNull() ?: 0,
            mainTabScrollType = map["main_tab_scroll_type"]?.toIntOrNull() ?: 1
        )
    }

    fun setKey(key: String, value: String) {
        val db = legacyDb.getDatabase()
        val now = System.currentTimeMillis()
        val updated = db.update(
            "ZETC",
            ContentValues().apply {
                put("ZDATA", value)
                put("E_UTIME", now)
                put("isSynced", 0)
            },
            "dataTypeKey = ?",
            arrayOf(key)
        )
        if (updated == 0) {
            db.insertOrThrow(
                "ZETC",
                null,
                ContentValues().apply {
                    put("uid", UUID.randomUUID().toString())
                    put("E_UTIME", now)
                    put("ZDATATYPE", 0)
                    put("ZDATA", value)
                    put("ZZDATA", "")
                    put("ZZDATA1", "")
                    put("ZZDATA2", "")
                    put("dataTypeKey", key)
                    put("isDel", 0)
                    put("isSynced", 0)
                }
            )
        }
        legacyDb.notifyChanged("ZETC")
    }
}

class MemoDao(private val legacyDb: LegacyLedgerDb) {

    fun getAll(): List<MemoItem> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT id, uid, COALESCE(title, ''), COALESCE(content, ''),
                   COALESCE(memoDate, ''), COALESCE(memoTime, 0), COALESCE(pinned, 0), COALESCE(color, '')
            FROM MEMO WHERE COALESCE(isDel, 0) = 0
            ORDER BY pinned DESC, memoTime DESC, id DESC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MemoItem(
                            id = c.getLongOrZero(0),
                            uid = c.getStringOrEmpty(1),
                            title = c.getStringOrEmpty(2),
                            content = c.getStringOrEmpty(3),
                            memoDate = c.getStringOrEmpty(4),
                            memoTime = c.getLongOrZero(5),
                            pinned = c.getIntOrZero(6) == 1,
                            color = c.getStringOrEmpty(7)
                        )
                    )
                }
            }
        }
    }

    fun upsert(uid: String?, title: String, content: String, pinned: Boolean = false) {
        val db = legacyDb.getDatabase()
        val now = System.currentTimeMillis()
        val dateStr = LocalDate.now().toString()
        if (uid.isNullOrBlank()) {
            db.insertOrThrow(
                "MEMO",
                null,
                ContentValues().apply {
                    put("uid", UUID.randomUUID().toString())
                    put("title", title.trim())
                    put("content", content.trim())
                    put("memoTime", now.toDouble())
                    put("memoDate", dateStr)
                    put("pinned", if (pinned) 1 else 0)
                    put("pinnedTime", if (pinned) now.toDouble() else 0.0)
                    put("orderSeq", 0)
                    put("color", "")
                    put("isDel", 0)
                    put("utime", now.toDouble())
                    put("isSynced", 0)
                }
            )
        } else {
            db.update(
                "MEMO",
                ContentValues().apply {
                    put("title", title.trim())
                    put("content", content.trim())
                    put("pinned", if (pinned) 1 else 0)
                    put("utime", now.toDouble())
                    put("isSynced", 0)
                },
                "uid = ?",
                arrayOf(uid)
            )
        }
        legacyDb.notifyChanged("MEMO")
    }

    fun softDelete(uid: String) {
        val db = legacyDb.getDatabase()
        db.update(
            "MEMO",
            ContentValues().apply { put("isDel", 1); put("utime", System.currentTimeMillis().toDouble()) },
            "uid = ?",
            arrayOf(uid)
        )
        legacyDb.notifyChanged("MEMO")
    }
}

class BudgetDao(private val legacyDb: LegacyLedgerDb) {

    fun getAll(): List<BudgetItem> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT b.uid, COALESCE(b.targetUid, ''), COALESCE(c.NAME, 'Total'),
                   COALESCE(b.DO_TYPE, 1), COALESCE(b.PERIOD_TYPE, 0), COALESCE(b.IS_TOTAL, 0),
                   COALESCE(ba.AMOUNT, 0.0), COALESCE(ba.BUDGET_PERIOD, 0)
            FROM BUDGET b
            LEFT JOIN BUDGET_AMOUNT ba ON b.uid = ba.budgetUid AND COALESCE(ba.IS_DEL, 0) = 0
            LEFT JOIN ZCATEGORY c ON b.targetUid = c.uid
            WHERE COALESCE(b.IS_DEL, 0) = 0
            ORDER BY b.IS_TOTAL DESC, b.ORDER_SEQ ASC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        BudgetItem(
                            uid = c.getStringOrEmpty(0),
                            targetUid = c.getStringOrEmpty(1),
                            targetName = c.getStringOrEmpty(2),
                            doType = c.getIntOrZero(3),
                            periodType = c.getIntOrZero(4),
                            isTotal = c.getIntOrZero(5) == 1,
                            amount = Money.fromDouble(c.getDoubleOrZero(6)),
                            budgetPeriod = c.getIntOrZero(7)
                        )
                    )
                }
            }
        }
    }

    fun insertMonthlyBudget(targetUid: String, amount: Money, isTotal: Boolean = false) {
        val db = legacyDb.getDatabase()
        val now = System.currentTimeMillis()
        val budgetUid = UUID.randomUUID().toString()
        db.beginTransaction()
        try {
            db.insertOrThrow(
                "BUDGET",
                null,
                ContentValues().apply {
                    put("uid", budgetUid)
                    put("targetUid", targetUid)
                    put("DO_TYPE", 1)
                    put("PERIOD_TYPE", 0)
                    put("IS_TOTAL", if (isTotal) 1 else 0)
                    put("IS_DEL", 0)
                    put("TRANSFER_TYPE", 0)
                    put("ORDER_SEQ", 0)
                    put("MODIFY_DATE", now)
                    put("isSynced", 0)
                }
            )
            db.insertOrThrow(
                "BUDGET_AMOUNT",
                null,
                ContentValues().apply {
                    put("uid", UUID.randomUUID().toString())
                    put("budgetUid", budgetUid)
                    put("IS_DEL", 0)
                    put("AMOUNT", amount.toDouble())
                    put("BUDGET_PERIOD", 0)
                    put("MODIFY_DATE", now)
                    put("isSynced", 0)
                }
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        legacyDb.notifyChanged("BUDGET", "BUDGET_AMOUNT")
    }

    fun delete(uid: String) {
        val db = legacyDb.getDatabase()
        db.update("BUDGET", ContentValues().apply { put("IS_DEL", 1) }, "uid = ?", arrayOf(uid))
        db.update("BUDGET_AMOUNT", ContentValues().apply { put("IS_DEL", 1) }, "budgetUid = ?", arrayOf(uid))
        legacyDb.notifyChanged("BUDGET", "BUDGET_AMOUNT")
    }
}

class TagDao(private val legacyDb: LegacyLedgerDb) {

    fun getAll(): List<TagItem> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            "SELECT uid, COALESCE(name, ''), COALESCE(orderSeq, 0) FROM TAG WHERE COALESCE(isDel, 0) = 0 ORDER BY orderSeq ASC, id ASC",
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(TagItem(c.getStringOrEmpty(0), c.getStringOrEmpty(1), c.getIntOrZero(2)))
            }
        }
    }

    fun insert(name: String): String {
        val db = legacyDb.getDatabase()
        val uid = UUID.randomUUID().toString()
        db.insertOrThrow(
            "TAG",
            null,
            ContentValues().apply {
                put("uid", uid)
                put("name", name.trim())
                put("orderSeq", 10)
                put("isDel", 0)
                put("utime", System.currentTimeMillis().toDouble())
                put("isSynced", 0)
            }
        )
        legacyDb.notifyChanged("TAG")
        return uid
    }

    fun linkTransactionTag(txUid: String, tagUid: String) {
        val db = legacyDb.getDatabase()
        db.insertOrThrow(
            "TX_TAG",
            null,
            ContentValues().apply {
                put("uid", UUID.randomUUID().toString())
                put("txUid", txUid)
                put("tagUid", tagUid)
                put("objName", "INOUTCOME")
                put("orderSeq", 0)
                put("isDel", 0)
                put("utime", System.currentTimeMillis().toDouble())
                put("isSynced", 0)
            }
        )
        legacyDb.notifyChanged("TX_TAG")
    }

    fun getTagUidsForTransaction(txUid: String): Set<String> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            "SELECT tagUid FROM TX_TAG WHERE txUid = ? AND COALESCE(isDel, 0) = 0",
            arrayOf(txUid)
        ).use { c ->
            buildSet {
                while (c.moveToNext()) add(c.getStringOrEmpty(0))
            }
        }
    }

    fun delete(uid: String) {
        val db = legacyDb.getDatabase()
        db.update("TAG", ContentValues().apply { put("isDel", 1) }, "uid = ?", arrayOf(uid))
        legacyDb.notifyChanged("TAG")
    }
}

class FavoriteDao(private val legacyDb: LegacyLedgerDb) {

    fun getAll(): List<FavoriteItem> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT uid, COALESCE(DO_TYPE, 1), COALESCE(AMOUNT_SUB, 0.0), COALESCE(ctgUid, ''),
                   COALESCE(assetUid, ''), COALESCE(toAssetUid, ''), COALESCE(MEMO, ''), COALESCE(PAYEE, '')
            FROM FAVTRANSACTION WHERE COALESCE(IS_DEL, 0) = 0 ORDER BY ORDERSEQ ASC, DEVICE_ID DESC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        FavoriteItem(
                            uid = c.getStringOrEmpty(0),
                            type = TxType.fromDoType(c.getIntOrZero(1).toString()),
                            amount = Money.fromDouble(c.getDoubleOrZero(2)),
                            categoryUid = c.getStringOrEmpty(3),
                            accountUid = c.getStringOrEmpty(4),
                            toAccountUid = c.getStringOrEmpty(5),
                            memo = c.getStringOrEmpty(6),
                            payee = c.getStringOrEmpty(7)
                        )
                    )
                }
            }
        }
    }

    fun insert(type: TxType, amount: Money, categoryUid: String, accountUid: String, memo: String) {
        val db = legacyDb.getDatabase()
        db.insertOrThrow(
            "FAVTRANSACTION",
            null,
            ContentValues().apply {
                put("uid", UUID.randomUUID().toString())
                put("IS_DEL", 0)
                put("USETIME", System.currentTimeMillis())
                put("MARK", 0)
                put("DO_TYPE", type.doType.toIntOrNull() ?: 1)
                put("assetUid", accountUid)
                put("toAssetUid", "")
                put("ctgUid", categoryUid)
                put("AMOUNT_SUB", amount.toDouble())
                put("MEMO", memo)
                put("PAYEE", "")
                put("ORDERSEQ", 0)
                put("isSynced", 0)
            }
        )
        legacyDb.notifyChanged("FAVTRANSACTION")
    }
}

class RepeatDao(private val legacyDb: LegacyLedgerDb) {

    fun getAll(): List<RepeatTemplate> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            """
            SELECT uid, COALESCE(DO_TYPE, 1), COALESCE(AMOUNT_SUB, 0.0), COALESCE(REPEAT_TYPE, 0),
                   COALESCE(NEXT_DATE, 0), COALESCE(ctgUid, ''), COALESCE(assetUid, ''),
                   COALESCE(MEMO, ''), COALESCE(PAYEE, '')
            FROM REPEATTRANSACTION WHERE COALESCE(IS_DEL, 0) = 0 ORDER BY NEXT_DATE ASC
            """.trimIndent(),
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        RepeatTemplate(
                            uid = c.getStringOrEmpty(0),
                            type = TxType.fromDoType(c.getIntOrZero(1).toString()),
                            amount = Money.fromDouble(c.getDoubleOrZero(2)),
                            repeatType = c.getIntOrZero(3),
                            nextDateMs = c.getLongOrZero(4),
                            categoryUid = c.getStringOrEmpty(5),
                            accountUid = c.getStringOrEmpty(6),
                            memo = c.getStringOrEmpty(7),
                            payee = c.getStringOrEmpty(8)
                        )
                    )
                }
            }
        }
    }
}

class PhotoDao(private val legacyDb: LegacyLedgerDb) {

    fun insertPhotoRef(txUid: String, filePath: String, fileName: String) {
        val db = legacyDb.getDatabase()
        db.insertOrThrow(
            "PHOTO",
            null,
            ContentValues().apply {
                put("uid", UUID.randomUUID().toString())
                put("IS_DEL", 0)
                put("USETIME", System.currentTimeMillis())
                put("txUid", txUid)
                put("FILE_SIZE", 0)
                put("FILE_PATH", filePath)
                put("FILE_NAME", fileName)
                put("ORG_FILE_NAME", fileName)
                put("ORG_FILE_PATH", filePath)
                put("isSynced", 0)
            }
        )
        legacyDb.notifyChanged("PHOTO")
    }

    fun getPathsForTransaction(txUid: String): List<String> {
        val db = legacyDb.getDatabase()
        return db.rawQuery(
            "SELECT FILE_PATH FROM PHOTO WHERE txUid = ? AND COALESCE(IS_DEL, 0) = 0",
            arrayOf(txUid)
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(c.getStringOrEmpty(0))
            }
        }
    }
}
