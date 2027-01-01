package com.example.expensetracker.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.LoanRecord
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.monthBoundsMillis

class ExpenseDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TRANSACTIONS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_AMOUNT_MINOR INTEGER NOT NULL,
                $COL_TYPE TEXT NOT NULL,
                $COL_CATEGORY TEXT NOT NULL,
                $COL_PAYMENT_METHOD TEXT NOT NULL,
                $COL_TIMESTAMP INTEGER NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_tx_timestamp ON $TABLE_TRANSACTIONS ($COL_TIMESTAMP DESC)"
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_CATEGORY_BUDGETS (
                $COL_CATEGORY TEXT PRIMARY KEY,
                $COL_BUDGET_MINOR INTEGER NOT NULL
            )
            """.trimIndent()
        )
        createPlannedItemsTable(db)
        createLoansTable(db)
        addDemoColumns(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createPlannedItemsTable(db)
        }
        if (oldVersion < 3) {
            createLoansTable(db)
        }
        if (oldVersion < 4) addDemoColumns(db)
    }

    private val demoTables = listOf(TABLE_TRANSACTIONS, TABLE_PLANNED_ITEMS, TABLE_CATEGORY_BUDGETS)

    private fun addDemoColumns(db: SQLiteDatabase) {
        demoTables.forEach { table ->
            db.execSQL("ALTER TABLE $table ADD COLUMN is_demo INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun hasDemoRows(): Boolean = demoTables.any { table ->
        readableDatabase.rawQuery("SELECT 1 FROM $table WHERE is_demo = 1 LIMIT 1", null)
            .use { it.moveToFirst() }
    }

    fun loadDemoIfEmpty(currency: com.example.expensetracker.model.AppCurrency): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            fun hasRows(table: String) =
                db.rawQuery("SELECT 1 FROM $table LIMIT 1", null).use { it.moveToFirst() }
            if (hasRows(TABLE_TRANSACTIONS) || hasRows(TABLE_PLANNED_ITEMS) ||
                hasRows(TABLE_LOANS) || hasDemoRows()) return false

            fun insertDemo(table: String, values: ContentValues) {
                values.put("is_demo", 1)
                db.insertOrThrow(table, null, values)
            }
            SampleDataProvider.createSampleTransactions(currency).forEach {
                insertDemo(TABLE_TRANSACTIONS, it.toContentValues())
            }
            SampleDataProvider.samplePlannedItems(currency).forEach {
                insertDemo(TABLE_PLANNED_ITEMS, it.toContentValues())
            }
            if (!hasRows(TABLE_CATEGORY_BUDGETS)) {
                SampleDataProvider.sampleCategoryBudgets(currency).forEach { (category, amount) ->
                    insertDemo(TABLE_CATEGORY_BUDGETS, ContentValues().apply {
                        put(COL_CATEGORY, category.name)
                        put(COL_BUDGET_MINOR, amount)
                    })
                }
            }
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun undoDemo() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            demoTables.forEach { db.delete(it, "is_demo = 1", null) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun createLoansTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_LOANS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_BORROWER_NAME TEXT NOT NULL,
                $COL_AMOUNT_MINOR INTEGER NOT NULL,
                $COL_LENT_DATE INTEGER NOT NULL,
                $COL_DUE_DATE INTEGER,
                $COL_PAYMENT_METHOD TEXT NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_IS_PAID_BACK INTEGER NOT NULL DEFAULT 0,
                $COL_PAID_BACK_DATE INTEGER
            )
            """.trimIndent()
        )
    }

    private fun createPlannedItemsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PLANNED_ITEMS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_AMOUNT_MINOR INTEGER NOT NULL,
                $COL_TYPE TEXT NOT NULL,
                $COL_CATEGORY TEXT NOT NULL,
                $COL_PAYMENT_METHOD TEXT NOT NULL,
                $COL_DAY_OF_MONTH INTEGER NOT NULL DEFAULT 5,
                $COL_NOTE TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    fun getAllTransactions(): List<ExpenseTransaction> {
        val result = mutableListOf<ExpenseTransaction>()
        readableDatabase.query(
            TABLE_TRANSACTIONS,
            null,
            null,
            null,
            null,
            null,
            "$COL_TIMESTAMP DESC, $COL_ID DESC"
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(COL_ID)
            val titleIdx = cursor.getColumnIndexOrThrow(COL_TITLE)
            val amountIdx = cursor.getColumnIndexOrThrow(COL_AMOUNT_MINOR)
            val typeIdx = cursor.getColumnIndexOrThrow(COL_TYPE)
            val categoryIdx = cursor.getColumnIndexOrThrow(COL_CATEGORY)
            val paymentIdx = cursor.getColumnIndexOrThrow(COL_PAYMENT_METHOD)
            val timeIdx = cursor.getColumnIndexOrThrow(COL_TIMESTAMP)
            val noteIdx = cursor.getColumnIndexOrThrow(COL_NOTE)

            while (cursor.moveToNext()) {
                val txType = TransactionType.fromName(cursor.getString(typeIdx))
                result.add(
                    ExpenseTransaction(
                        id = cursor.getLong(idIdx),
                        title = cursor.getString(titleIdx),
                        amountMinor = cursor.getLong(amountIdx),
                        type = txType,
                        category = ExpenseCategory.fromName(cursor.getString(categoryIdx), txType),
                        paymentMethod = PaymentMethod.fromName(cursor.getString(paymentIdx)),
                        timestampMillis = cursor.getLong(timeIdx),
                        note = cursor.getString(noteIdx) ?: ""
                    )
                )
            }
        }
        return result
    }

    fun insertTransaction(tx: ExpenseTransaction): Long {
        return writableDatabase.insertOrThrow(TABLE_TRANSACTIONS, null, tx.toContentValues())
    }

    fun insertTransactionsBatch(items: List<ExpenseTransaction>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            items.forEach { tx ->
                db.insert(TABLE_TRANSACTIONS, null, tx.toContentValues())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateTransaction(tx: ExpenseTransaction): Int {
        return writableDatabase.update(
            TABLE_TRANSACTIONS,
            tx.toContentValues().apply { put("is_demo", 0) },
            "$COL_ID = ?",
            arrayOf(tx.id.toString())
        )
    }

    fun deleteTransaction(id: Long): Int {
        return writableDatabase.delete(
            TABLE_TRANSACTIONS,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun clearAllTransactions() {
        writableDatabase.delete(TABLE_TRANSACTIONS, null, null)
    }

    fun resetAllData() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_TRANSACTIONS, null, null)
            db.delete(TABLE_PLANNED_ITEMS, null, null)
            db.delete(TABLE_CATEGORY_BUDGETS, null, null)
            db.delete(TABLE_LOANS, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getAllLoans(): List<LoanRecord> {
        val result = mutableListOf<LoanRecord>()
        readableDatabase.query(
            TABLE_LOANS,
            null,
            null,
            null,
            null,
            null,
            "$COL_IS_PAID_BACK ASC, $COL_LENT_DATE DESC, $COL_ID DESC"
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(COL_ID)
            val borrowerIdx = cursor.getColumnIndexOrThrow(COL_BORROWER_NAME)
            val amountIdx = cursor.getColumnIndexOrThrow(COL_AMOUNT_MINOR)
            val lentDateIdx = cursor.getColumnIndexOrThrow(COL_LENT_DATE)
            val dueDateIdx = cursor.getColumnIndexOrThrow(COL_DUE_DATE)
            val paymentIdx = cursor.getColumnIndexOrThrow(COL_PAYMENT_METHOD)
            val noteIdx = cursor.getColumnIndexOrThrow(COL_NOTE)
            val paidIdx = cursor.getColumnIndexOrThrow(COL_IS_PAID_BACK)
            val paidDateIdx = cursor.getColumnIndexOrThrow(COL_PAID_BACK_DATE)

            while (cursor.moveToNext()) {
                result.add(
                    LoanRecord(
                        id = cursor.getLong(idIdx),
                        borrowerName = cursor.getString(borrowerIdx),
                        amountMinor = cursor.getLong(amountIdx),
                        lentDateMillis = cursor.getLong(lentDateIdx),
                        dueDateMillis = if (cursor.isNull(dueDateIdx)) null else cursor.getLong(dueDateIdx),
                        paymentMethod = PaymentMethod.fromName(cursor.getString(paymentIdx)),
                        note = cursor.getString(noteIdx) ?: "",
                        isPaidBack = cursor.getInt(paidIdx) == 1,
                        paidBackDateMillis = if (cursor.isNull(paidDateIdx)) null else cursor.getLong(paidDateIdx)
                    )
                )
            }
        }
        return result
    }

    fun insertLoan(loan: LoanRecord): Long {
        return writableDatabase.insertOrThrow(TABLE_LOANS, null, loan.toContentValues())
    }

    fun updateLoan(loan: LoanRecord): Int {
        return writableDatabase.update(
            TABLE_LOANS,
            loan.toContentValues(),
            "$COL_ID = ?",
            arrayOf(loan.id.toString())
        )
    }

    fun deleteLoan(id: Long): Int {
        return writableDatabase.delete(
            TABLE_LOANS,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun replaceMonthTransactions(
        month: YearMonthKey,
        monthTransactions: List<ExpenseTransaction>
    ) {
        val (start, end) = monthBoundsMillis(month)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                TABLE_TRANSACTIONS,
                "$COL_TIMESTAMP >= ? AND $COL_TIMESTAMP <= ?",
                arrayOf(start.toString(), end.toString())
            )
            monthTransactions.forEach { tx ->
                db.insert(TABLE_TRANSACTIONS, null, tx.toContentValues())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceAllData(
        transactions: List<ExpenseTransaction>,
        plannedItems: List<PlannedItem>,
        categoryBudgets: Map<ExpenseCategory, Long>,
        loans: List<LoanRecord> = emptyList()
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_TRANSACTIONS, null, null)
            db.delete(TABLE_PLANNED_ITEMS, null, null)
            db.delete(TABLE_CATEGORY_BUDGETS, null, null)
            db.delete(TABLE_LOANS, null, null)

            transactions.forEach { tx ->
                db.insert(TABLE_TRANSACTIONS, null, tx.toContentValues())
            }
            plannedItems.forEach { item ->
                db.insert(TABLE_PLANNED_ITEMS, null, item.toContentValues())
            }
            loans.forEach { loan ->
                db.insert(TABLE_LOANS, null, loan.toContentValues())
            }
            categoryBudgets.forEach { (category, budgetMinor) ->
                if (budgetMinor > 0L) {
                    val values = ContentValues().apply {
                        put(COL_CATEGORY, category.name)
                        put(COL_BUDGET_MINOR, budgetMinor)
                    }
                    db.insertWithOnConflict(
                        TABLE_CATEGORY_BUDGETS,
                        null,
                        values,
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getAllPlannedItems(): List<PlannedItem> {
        val result = mutableListOf<PlannedItem>()
        readableDatabase.query(
            TABLE_PLANNED_ITEMS,
            null,
            null,
            null,
            null,
            null,
            "$COL_DAY_OF_MONTH ASC, $COL_ID ASC"
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(COL_ID)
            val titleIdx = cursor.getColumnIndexOrThrow(COL_TITLE)
            val amountIdx = cursor.getColumnIndexOrThrow(COL_AMOUNT_MINOR)
            val typeIdx = cursor.getColumnIndexOrThrow(COL_TYPE)
            val categoryIdx = cursor.getColumnIndexOrThrow(COL_CATEGORY)
            val paymentIdx = cursor.getColumnIndexOrThrow(COL_PAYMENT_METHOD)
            val dayIdx = cursor.getColumnIndexOrThrow(COL_DAY_OF_MONTH)
            val noteIdx = cursor.getColumnIndexOrThrow(COL_NOTE)

            while (cursor.moveToNext()) {
                val txType = TransactionType.fromName(cursor.getString(typeIdx))
                result.add(
                    PlannedItem(
                        id = cursor.getLong(idIdx),
                        title = cursor.getString(titleIdx),
                        amountMinor = cursor.getLong(amountIdx),
                        type = txType,
                        category = ExpenseCategory.fromName(cursor.getString(categoryIdx), txType),
                        paymentMethod = PaymentMethod.fromName(cursor.getString(paymentIdx)),
                        dayOfMonth = cursor.getInt(dayIdx).coerceIn(1, 28),
                        note = cursor.getString(noteIdx) ?: ""
                    )
                )
            }
        }
        return result
    }

    fun insertPlannedItem(item: PlannedItem): Long {
        return writableDatabase.insertOrThrow(TABLE_PLANNED_ITEMS, null, item.toContentValues())
    }

    fun insertPlannedItemsBatch(items: List<PlannedItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            items.forEach { item ->
                db.insert(TABLE_PLANNED_ITEMS, null, item.toContentValues())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updatePlannedItem(item: PlannedItem): Int {
        return writableDatabase.update(
            TABLE_PLANNED_ITEMS,
            item.toContentValues().apply { put("is_demo", 0) },
            "$COL_ID = ?",
            arrayOf(item.id.toString())
        )
    }

    fun deletePlannedItem(id: Long): Int {
        return writableDatabase.delete(
            TABLE_PLANNED_ITEMS,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun getCategoryBudgets(): Map<ExpenseCategory, Long> {
        val map = mutableMapOf<ExpenseCategory, Long>()
        readableDatabase.query(
            TABLE_CATEGORY_BUDGETS,
            null,
            null,
            null,
            null,
            null,
            null
        ).use { cursor ->
            val catIdx = cursor.getColumnIndexOrThrow(COL_CATEGORY)
            val budgetIdx = cursor.getColumnIndexOrThrow(COL_BUDGET_MINOR)
            while (cursor.moveToNext()) {
                val catName = cursor.getString(catIdx)
                val category = ExpenseCategory.entries.firstOrNull { it.name == catName }
                val amount = cursor.getLong(budgetIdx)
                if (category != null && amount > 0L) {
                    map[category] = amount
                }
            }
        }
        return map
    }

    fun setCategoryBudget(category: ExpenseCategory, budgetMinor: Long) {
        val db = writableDatabase
        if (budgetMinor <= 0L) {
            db.delete(TABLE_CATEGORY_BUDGETS, "$COL_CATEGORY = ?", arrayOf(category.name))
        } else {
            val values = ContentValues().apply {
                put(COL_CATEGORY, category.name)
                put(COL_BUDGET_MINOR, budgetMinor)
            }
            db.insertWithOnConflict(
                TABLE_CATEGORY_BUDGETS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    private fun ExpenseTransaction.toContentValues(): ContentValues =
        ContentValues().apply {
            put(COL_TITLE, title)
            put(COL_AMOUNT_MINOR, amountMinor)
            put(COL_TYPE, type.name)
            put(COL_CATEGORY, category.name)
            put(COL_PAYMENT_METHOD, paymentMethod.name)
            put(COL_TIMESTAMP, timestampMillis)
            put(COL_NOTE, note)
        }

    private fun PlannedItem.toContentValues(): ContentValues =
        ContentValues().apply {
            put(COL_TITLE, title)
            put(COL_AMOUNT_MINOR, amountMinor)
            put(COL_TYPE, type.name)
            put(COL_CATEGORY, category.name)
            put(COL_PAYMENT_METHOD, paymentMethod.name)
            put(COL_DAY_OF_MONTH, dayOfMonth.coerceIn(1, 28))
            put(COL_NOTE, note)
        }

    private fun LoanRecord.toContentValues(): ContentValues =
        ContentValues().apply {
            put(COL_BORROWER_NAME, borrowerName)
            put(COL_AMOUNT_MINOR, amountMinor)
            put(COL_LENT_DATE, lentDateMillis)
            if (dueDateMillis != null) put(COL_DUE_DATE, dueDateMillis) else putNull(COL_DUE_DATE)
            put(COL_PAYMENT_METHOD, paymentMethod.name)
            put(COL_NOTE, note)
            put(COL_IS_PAID_BACK, if (isPaidBack) 1 else 0)
            if (paidBackDateMillis != null) put(COL_PAID_BACK_DATE, paidBackDateMillis) else putNull(COL_PAID_BACK_DATE)
        }

    companion object {
        private const val DATABASE_NAME = "expense_tracker.db"
        private const val DATABASE_VERSION = 4

        private const val TABLE_TRANSACTIONS = "transactions"
        private const val TABLE_CATEGORY_BUDGETS = "category_budgets"
        private const val TABLE_PLANNED_ITEMS = "planned_items"
        private const val TABLE_LOANS = "loans_given"

        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_AMOUNT_MINOR = "amount_minor"
        private const val COL_TYPE = "type"
        private const val COL_CATEGORY = "category"
        private const val COL_PAYMENT_METHOD = "payment_method"
        private const val COL_TIMESTAMP = "timestamp_millis"
        private const val COL_NOTE = "note"
        private const val COL_BUDGET_MINOR = "budget_minor"
        private const val COL_DAY_OF_MONTH = "day_of_month"
        private const val COL_BORROWER_NAME = "borrower_name"
        private const val COL_LENT_DATE = "lent_date_millis"
        private const val COL_DUE_DATE = "due_date_millis"
        private const val COL_IS_PAID_BACK = "is_paid_back"
        private const val COL_PAID_BACK_DATE = "paid_back_date_millis"
    }
}
