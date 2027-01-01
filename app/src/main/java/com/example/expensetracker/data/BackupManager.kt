package com.example.expensetracker.data

import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.AppThemeMode
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.LoanRecord
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.filterTransactionsForMonth
import java.util.Calendar
import java.util.Locale

data class BackupPayload(
    val version: Int = BACKUP_VERSION,
    val scope: String = SCOPE_FULL,
    val month: YearMonthKey? = null,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val currencyCode: String,
    val themeMode: AppThemeMode,
    val monthlyBudgetMinor: Long,
    val categoryBudgets: Map<ExpenseCategory, Long>,
    val transactions: List<ExpenseTransaction>,
    val plannedItems: List<PlannedItem>,
    val loans: List<LoanRecord> = emptyList()
) {
    companion object {
        const val BACKUP_VERSION = 1
        const val SCOPE_FULL = "FULL"
        const val SCOPE_MONTH = "MONTH"
    }
}

object BackupManager {

    fun monthlyFileBaseName(month: YearMonthKey): String =
        String.format(Locale.US, "DailyLedger_%04d-%02d", month.year, month.monthZeroBased + 1)

    fun availableMonths(transactions: List<ExpenseTransaction>): List<YearMonthKey> {
        val cal = Calendar.getInstance()
        return transactions.map { tx ->
            cal.timeInMillis = tx.timestampMillis
            YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        }.distinct().sortedWith(compareByDescending<YearMonthKey> { it.year }.thenByDescending { it.monthZeroBased })
    }

    fun encodeMonthToJson(
        state: ExpenseUiState,
        month: YearMonthKey,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val monthTxs = filterTransactionsForMonth(state.transactions, month)
        return encodeInternal(
            state = state.copy(transactions = monthTxs),
            scope = BackupPayload.SCOPE_MONTH,
            month = month,
            nowMillis = nowMillis
        )
    }

    fun encodeToJson(state: ExpenseUiState, nowMillis: Long = System.currentTimeMillis()): String =
        encodeInternal(
            state = state,
            scope = BackupPayload.SCOPE_FULL,
            month = null,
            nowMillis = nowMillis
        )

    private fun encodeInternal(
        state: ExpenseUiState,
        scope: String,
        month: YearMonthKey?,
        nowMillis: Long
    ): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"app\": \"DailyLedger\",\n")
        sb.append("  \"version\": ${BackupPayload.BACKUP_VERSION},\n")
        sb.append("  \"scope\": ${jsonStr(scope)},\n")
        if (month != null) {
            sb.append("  \"monthYear\": ${month.year},\n")
            sb.append("  \"monthZeroBased\": ${month.monthZeroBased},\n")
        }
        sb.append("  \"exportedAtMillis\": $nowMillis,\n")
        sb.append("  \"currencyCode\": ${jsonStr(state.currency.code)},\n")
        sb.append("  \"themeMode\": ${jsonStr(state.themeMode.name)},\n")
        sb.append("  \"monthlyBudgetMinor\": ${state.monthlyBudgetMinor},\n")

        sb.append("  \"categoryBudgets\": {")
        state.categoryBudgetsMinor.entries.forEachIndexed { idx, (cat, cap) ->
            if (idx > 0) sb.append(", ")
            sb.append("${jsonStr(cat.name)}: $cap")
        }
        sb.append("},\n")

        sb.append("  \"transactions\": [\n")
        state.transactions.forEachIndexed { idx, tx ->
            sb.append("    {")
            sb.append("\"title\": ${jsonStr(tx.title)}, ")
            sb.append("\"amountMinor\": ${tx.amountMinor}, ")
            sb.append("\"type\": ${jsonStr(tx.type.name)}, ")
            sb.append("\"category\": ${jsonStr(tx.category.name)}, ")
            sb.append("\"paymentMethod\": ${jsonStr(tx.paymentMethod.name)}, ")
            sb.append("\"timestampMillis\": ${tx.timestampMillis}, ")
            sb.append("\"note\": ${jsonStr(tx.note)}")
            sb.append("}")
            if (idx < state.transactions.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        sb.append("  \"plannedItems\": [\n")
        state.plannedItems.forEachIndexed { idx, plan ->
            sb.append("    {")
            sb.append("\"title\": ${jsonStr(plan.title)}, ")
            sb.append("\"amountMinor\": ${plan.amountMinor}, ")
            sb.append("\"type\": ${jsonStr(plan.type.name)}, ")
            sb.append("\"category\": ${jsonStr(plan.category.name)}, ")
            sb.append("\"paymentMethod\": ${jsonStr(plan.paymentMethod.name)}, ")
            sb.append("\"dayOfMonth\": ${plan.dayOfMonth}, ")
            sb.append("\"note\": ${jsonStr(plan.note)}")
            sb.append("}")
            if (idx < state.plannedItems.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        sb.append("  \"loans\": [\n")
        state.loans.forEachIndexed { idx, loan ->
            sb.append("    {")
            sb.append("\"borrowerName\": ${jsonStr(loan.borrowerName)}, ")
            sb.append("\"amountMinor\": ${loan.amountMinor}, ")
            sb.append("\"lentDateMillis\": ${loan.lentDateMillis}, ")
            sb.append("\"dueDateMillis\": ${loan.dueDateMillis ?: "null"}, ")
            sb.append("\"paymentMethod\": ${jsonStr(loan.paymentMethod.name)}, ")
            sb.append("\"note\": ${jsonStr(loan.note)}, ")
            sb.append("\"isPaidBack\": ${loan.isPaidBack}, ")
            sb.append("\"paidBackDateMillis\": ${loan.paidBackDateMillis ?: "null"}")
            sb.append("}")
            if (idx < state.loans.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun decodeFromJson(rawJson: String): Result<BackupPayload> = runCatching {
        val root = MiniJsonParser(rawJson).parseValue() as? Map<*, *>
            ?: error("Backup file must be a JSON object.")

        val appName = root["app"] as? String
        if (appName != null && appName != "DailyLedger") {
            error("This file is not a Daily Ledger backup.")
        }

        val version = (root["version"] as? Number)?.toInt() ?: 1
        val scope = (root["scope"] as? String) ?: BackupPayload.SCOPE_FULL
        val monthYear = (root["monthYear"] as? Number)?.toInt()
        val monthZeroBased = (root["monthZeroBased"] as? Number)?.toInt()
        val month = if (scope == BackupPayload.SCOPE_MONTH && monthYear != null && monthZeroBased != null && monthZeroBased in 0..11) {
            YearMonthKey(monthYear, monthZeroBased)
        } else {
            null
        }
        val exportedAt = (root["exportedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
        val currencyCode = AppCurrency.fromCode(root["currencyCode"] as? String).code
        val themeMode = AppThemeMode.fromName(root["themeMode"] as? String)
        val monthlyBudget = (root["monthlyBudgetMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L

        val catBudgets = mutableMapOf<ExpenseCategory, Long>()
        (root["categoryBudgets"] as? Map<*, *>)?.forEach { (k, v) ->
            val cat = ExpenseCategory.entries.firstOrNull { it.name == k }
            val amt = (v as? Number)?.toLong() ?: 0L
            if (cat != null && amt > 0L) catBudgets[cat] = amt
        }

        val transactions = (root["transactions"] as? List<*>)?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val amount = (obj["amountMinor"] as? Number)?.toLong() ?: return@mapNotNull null
            if (amount <= 0L) return@mapNotNull null
            val txType = TransactionType.fromName(obj["type"] as? String)
            ExpenseTransaction(
                title = (obj["title"] as? String).orEmpty().ifBlank { "Entry" },
                amountMinor = amount,
                type = txType,
                category = ExpenseCategory.fromName(obj["category"] as? String, txType),
                paymentMethod = PaymentMethod.fromName(obj["paymentMethod"] as? String),
                timestampMillis = (obj["timestampMillis"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                note = (obj["note"] as? String).orEmpty()
            )
        } ?: emptyList()

        val plannedItems = (root["plannedItems"] as? List<*>)?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val amount = (obj["amountMinor"] as? Number)?.toLong() ?: return@mapNotNull null
            if (amount <= 0L) return@mapNotNull null
            val txType = TransactionType.fromName(obj["type"] as? String)
            PlannedItem(
                title = (obj["title"] as? String).orEmpty().ifBlank { "Plan" },
                amountMinor = amount,
                type = txType,
                category = ExpenseCategory.fromName(obj["category"] as? String, txType),
                paymentMethod = PaymentMethod.fromName(obj["paymentMethod"] as? String),
                dayOfMonth = ((obj["dayOfMonth"] as? Number)?.toInt() ?: 5).coerceIn(1, 28),
                note = (obj["note"] as? String).orEmpty()
            )
        } ?: emptyList()

        val loans = (root["loans"] as? List<*>)?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val amount = (obj["amountMinor"] as? Number)?.toLong() ?: return@mapNotNull null
            if (amount <= 0L) return@mapNotNull null
            LoanRecord(
                borrowerName = (obj["borrowerName"] as? String).orEmpty().ifBlank { "Borrower" },
                amountMinor = amount,
                lentDateMillis = (obj["lentDateMillis"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                dueDateMillis = (obj["dueDateMillis"] as? Number)?.toLong(),
                paymentMethod = PaymentMethod.fromName(obj["paymentMethod"] as? String),
                note = (obj["note"] as? String).orEmpty(),
                isPaidBack = (obj["isPaidBack"] as? Boolean) ?: false,
                paidBackDateMillis = (obj["paidBackDateMillis"] as? Number)?.toLong()
            )
        } ?: emptyList()

        BackupPayload(
            version = version,
            scope = scope,
            month = month,
            exportedAtMillis = exportedAt,
            currencyCode = currencyCode,
            themeMode = themeMode,
            monthlyBudgetMinor = monthlyBudget,
            categoryBudgets = catBudgets,
            transactions = transactions,
            plannedItems = plannedItems,
            loans = loans
        )
    }

    private fun jsonStr(value: String): String {
        val sb = StringBuilder("\"")
        value.forEach { ch ->
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format("\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append("\"")
        return sb.toString()
    }

    /**
     * Minimal RFC 8259 recursive-descent JSON parser so backup/restore is pure Kotlin,
     * zero-dependency, and fully unit-testable on JVM.
     */
    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected end of JSON")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected character '$ch' at position $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek('}')) {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (!peek('"')) error("Expected string key at position $pos")
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when {
                    peek(',') -> pos++
                    peek('}') -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at position $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (peek(']')) {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                when {
                    peek(',') -> pos++
                    peek(']') -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at position $pos")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    if (pos >= src.length) error("Unterminated escape sequence")
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > src.length) error("Invalid unicode escape")
                            val code = src.substring(pos, pos + 4).toInt(16)
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string literal")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek('-')) pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isFloat = false
            if (peek('.')) {
                isFloat = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (peek('e') || peek('E')) {
                isFloat = true
                pos++
                if (peek('+') || peek('-')) pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun expectLiteral(literal: String, value: Any?): Any? {
            if (!src.startsWith(literal, pos)) error("Expected '$literal' at position $pos")
            pos += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(expected: Char): Boolean = pos < src.length && src[pos] == expected

        private fun expect(expected: Char) {
            if (!peek(expected)) error("Expected '$expected' at position $pos")
            pos++
        }
    }
}
