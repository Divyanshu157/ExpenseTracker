package com.example.expensetracker.voice

import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.endOfDayMillis
import com.example.expensetracker.model.filterTransactionsForMonth
import com.example.expensetracker.model.filterTransactionsForYear
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.startOfDayMillis
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

sealed class VoiceQueryScope {
    data class Day(val year: Int, val monthZeroBased: Int, val dayOfMonth: Int) : VoiceQueryScope()
    data class Month(val year: Int, val monthZeroBased: Int) : VoiceQueryScope()
    data class Year(val year: Int) : VoiceQueryScope()
    data object AllTime : VoiceQueryScope()
}

sealed class VoiceCommand {
    data class AddTransaction(val transaction: ExpenseTransaction) : VoiceCommand()
    data class QueryTransactions(
        val filterType: TransactionType?,
        val category: ExpenseCategory?,
        val scope: VoiceQueryScope,
        val periodLabel: String
    ) : VoiceCommand()
    data class Unknown(val rawText: String) : VoiceCommand()
}

data class VoiceQueryResult(
    val title: String,
    val periodLabel: String,
    val totalMinor: Long,
    val expenseMinor: Long,
    val investmentMinor: Long,
    val incomeMinor: Long,
    val matchedTransactions: List<ExpenseTransaction>,
    val spokenSummary: String
)

object VoiceCommandParser {

    private val MONTH_MAP = mapOf(
        "january" to 0, "jan" to 0,
        "february" to 1, "feb" to 1,
        "march" to 2, "mar" to 2,
        "april" to 3, "apr" to 3,
        "may" to 4,
        "june" to 5, "jun" to 5,
        "july" to 6, "jul" to 6,
        "august" to 7, "aug" to 7,
        "september" to 8, "sept" to 8, "sep" to 8,
        "october" to 9, "oct" to 9,
        "november" to 10, "nov" to 10,
        "december" to 11, "dec" to 11
    )

    private val MONTH_REGEX_ALT = MONTH_MAP.keys.sortedByDescending { it.length }.joinToString("|")

    private val QUERY_VERBS = listOf(
        "get me", "get ", "show me", "show ", "tell me", "what did i", "what was my",
        "what is my", "what are my", "how much", "list ", "find ", "check ", "total ",
        "summary", "report", "balance"
    )

    private val ADD_VERBS = listOf(
        "add ", "log ", "record ", "spent ", "spend ", "paid ", "pay ", "bought ",
        "buy ", "invested ", "invest ", "received ", "receive ", "earned ", "earn ",
        "got salary", "credited "
    )

    private data class DateMatch(
        val scope: VoiceQueryScope,
        val label: String,
        val matchedText: String
    )

    fun parse(
        rawInput: String,
        nowMillis: Long = System.currentTimeMillis()
    ): VoiceCommand {
        val cleaned = rawInput.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isBlank()) return VoiceCommand.Unknown(rawInput)
        val lower = cleaned.lowercase(Locale.US)

        val dateMatch = extractDateScope(lower, nowMillis)
        val textWithoutDate = if (dateMatch != null) {
            lower.replace(dateMatch.matchedText, " ").replace(Regex("\\s+"), " ").trim()
        } else {
            lower
        }

        val hasQueryVerb = QUERY_VERBS.any { lower.startsWith(it) || lower.contains(" $it") }
        val hasAddVerb = ADD_VERBS.any { lower.startsWith(it) || lower.contains(" $it") }
        val amountMatch = extractAmountMinor(textWithoutDate)

        val shouldQuery = hasQueryVerb || (amountMatch == null && dateMatch != null && !hasAddVerb) ||
            (amountMatch == null && (lower.contains("expense") || lower.contains("invest") || lower.contains("income") || lower.contains("spending") || lower.contains("emi") || lower.contains("gold")))

        if (shouldQuery && !(hasAddVerb && amountMatch != null)) {
            val type = detectQueryType(textWithoutDate)
            val category = detectCategory(textWithoutDate, type)
            val resolvedScope = dateMatch?.scope ?: defaultScopeForQuery(lower, nowMillis)
            val resolvedLabel = dateMatch?.label ?: formatScopeLabel(resolvedScope)
            return VoiceCommand.QueryTransactions(
                filterType = type,
                category = category,
                scope = resolvedScope,
                periodLabel = resolvedLabel
            )
        }

        if (amountMatch != null && amountMatch.first > 0L) {
            val (amountMinor, amountToken) = amountMatch
            val type = detectAddType(textWithoutDate)
            val category = detectCategory(textWithoutDate, type) ?: ExpenseCategory.defaultFor(type)
            val payment = detectPaymentMethod(textWithoutDate)
            val timestamp = scopeToTimestamp(dateMatch?.scope, nowMillis)
            val title = buildCleanTitle(
                rawLower = textWithoutDate,
                amountToken = amountToken,
                fallbackCategory = category
            )
            return VoiceCommand.AddTransaction(
                ExpenseTransaction(
                    title = title,
                    amountMinor = amountMinor,
                    type = type,
                    category = category,
                    paymentMethod = payment,
                    timestampMillis = timestamp
                )
            )
        }

        return VoiceCommand.Unknown(cleaned)
    }

    fun executeQuery(
        command: VoiceCommand.QueryTransactions,
        allTransactions: List<ExpenseTransaction>,
        currency: AppCurrency
    ): VoiceQueryResult {
        val inScope = when (val scope = command.scope) {
            is VoiceQueryScope.Day -> {
                val dayCal = Calendar.getInstance().apply {
                    clear()
                    set(scope.year, scope.monthZeroBased, scope.dayOfMonth, 12, 0, 0)
                }
                val start = startOfDayMillis(dayCal.timeInMillis)
                val end = endOfDayMillis(dayCal.timeInMillis)
                allTransactions.filter { it.timestampMillis in start..end }
            }
            is VoiceQueryScope.Month -> filterTransactionsForMonth(
                allTransactions,
                YearMonthKey(scope.year, scope.monthZeroBased)
            )
            is VoiceQueryScope.Year -> filterTransactionsForYear(allTransactions, scope.year)
            VoiceQueryScope.AllTime -> allTransactions
        }

        val matched = inScope.filter { tx ->
            val matchesType = command.filterType == null || tx.type == command.filterType
            val matchesCategory = command.category == null || tx.category == command.category
            matchesType && matchesCategory
        }.sortedByDescending { it.timestampMillis }

        val expenseMinor = matched.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor }
        val investMinor = matched.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor }
        val incomeMinor = matched.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor }

        val primaryTotal = when (command.filterType) {
            TransactionType.EXPENSE -> expenseMinor
            TransactionType.INVESTMENT -> investMinor
            TransactionType.INCOME -> incomeMinor
            null -> expenseMinor
        }

        val title = when {
            command.category != null -> command.category.label
            command.filterType == TransactionType.EXPENSE -> "Expenses"
            command.filterType == TransactionType.INVESTMENT -> "Investments"
            command.filterType == TransactionType.INCOME -> "Income"
            else -> "Summary"
        }

        val countWord = if (matched.size == 1) "entry" else "entries"
        val spokenSummary = when {
            matched.isEmpty() -> "No ${title.lowercase(Locale.US)} found for ${command.periodLabel}."
            command.filterType == TransactionType.INVESTMENT ->
                "For ${command.periodLabel}, you invested ${formatCurrency(investMinor, currency)} across ${matched.size} $countWord."
            command.filterType == TransactionType.INCOME ->
                "For ${command.periodLabel}, your income was ${formatCurrency(incomeMinor, currency)} across ${matched.size} $countWord."
            command.filterType == TransactionType.EXPENSE || command.category != null ->
                "For ${command.periodLabel}, you spent ${formatCurrency(primaryTotal, currency)} on ${title.lowercase(Locale.US)} across ${matched.size} $countWord."
            else -> {
                val parts = mutableListOf<String>()
                if (expenseMinor > 0L) parts.add("spent ${formatCurrency(expenseMinor, currency)}")
                if (investMinor > 0L) parts.add("invested ${formatCurrency(investMinor, currency)}")
                if (incomeMinor > 0L) parts.add("earned ${formatCurrency(incomeMinor, currency)}")
                "For ${command.periodLabel}, you ${parts.joinToString(", ")}."
            }
        }

        return VoiceQueryResult(
            title = title,
            periodLabel = command.periodLabel,
            totalMinor = primaryTotal,
            expenseMinor = expenseMinor,
            investmentMinor = investMinor,
            incomeMinor = incomeMinor,
            matchedTransactions = matched,
            spokenSummary = spokenSummary
        )
    }

    private fun extractDateScope(lower: String, nowMillis: Long): DateMatch? {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = nowCal.get(Calendar.YEAR)
        val currentMonth = nowCal.get(Calendar.MONTH)

        // Day-Month (e.g. "12 december", "12th dec 2026", "on 12 dec")
        val dayMonthRegex = Regex("\\b(?:on |of |for )?(\\d{1,2})(?:st|nd|rd|th)?\\s+($MONTH_REGEX_ALT)(?:\\s+(\\d{4}))?\\b")
        dayMonthRegex.find(lower)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val month = MONTH_MAP[match.groupValues[2]] ?: return@let
            val year = match.groupValues[3].toIntOrNull() ?: inferYear(month, day, currentYear, currentMonth)
            if (day in 1..31) {
                val scope = VoiceQueryScope.Day(year, month, day)
                return DateMatch(scope, formatScopeLabel(scope), match.value)
            }
        }

        // Month-Day (e.g. "december 12", "dec 12th 2026")
        val monthDayRegex = Regex("\\b(?:on |of |for )?($MONTH_REGEX_ALT)\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?\\b")
        monthDayRegex.find(lower)?.let { match ->
            val month = MONTH_MAP[match.groupValues[1]] ?: return@let
            val day = match.groupValues[2].toIntOrNull() ?: return@let
            val year = match.groupValues[3].toIntOrNull() ?: inferYear(month, day, currentYear, currentMonth)
            if (day in 1..31) {
                val scope = VoiceQueryScope.Day(year, month, day)
                return DateMatch(scope, formatScopeLabel(scope), match.value)
            }
        }

        // Numeric date DD/MM or DD-MM-YYYY
        val numericDateRegex = Regex("\\b(?:on |of |for )?(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?\\b")
        numericDateRegex.find(lower)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val month = (match.groupValues[2].toIntOrNull() ?: return@let) - 1
            val rawYear = match.groupValues[3]
            val year = when {
                rawYear.length == 4 -> rawYear.toIntOrNull() ?: currentYear
                rawYear.length == 2 -> 2000 + (rawYear.toIntOrNull() ?: (currentYear % 100))
                else -> currentYear
            }
            if (month in 0..11 && day in 1..31) {
                val scope = VoiceQueryScope.Day(year, month, day)
                return DateMatch(scope, formatScopeLabel(scope), match.value)
            }
        }

        // Today / Yesterday
        Regex("\\b(today'?s?|today)\\b").find(lower)?.let { match ->
            val scope = VoiceQueryScope.Day(currentYear, currentMonth, nowCal.get(Calendar.DAY_OF_MONTH))
            return DateMatch(scope, "Today", match.value)
        }
        Regex("\\b(yesterday'?s?|yesterday)\\b").find(lower)?.let { match ->
            val yCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
            val scope = VoiceQueryScope.Day(yCal.get(Calendar.YEAR), yCal.get(Calendar.MONTH), yCal.get(Calendar.DAY_OF_MONTH))
            return DateMatch(scope, "Yesterday", match.value)
        }

        // This month / Last month
        Regex("\\b(this month|current month|monthly)\\b").find(lower)?.let { match ->
            val scope = VoiceQueryScope.Month(currentYear, currentMonth)
            return DateMatch(scope, formatScopeLabel(scope), match.value)
        }
        Regex("\\blast month\\b").find(lower)?.let { match ->
            val prev = YearMonthKey(currentYear, currentMonth).shifted(-1)
            val scope = VoiceQueryScope.Month(prev.year, prev.monthZeroBased)
            return DateMatch(scope, formatScopeLabel(scope), match.value)
        }

        // Named month (e.g. "november", "in december 2025")
        val monthOnlyRegex = Regex("\\b(?:in |of |for )?($MONTH_REGEX_ALT)(?:\\s+(\\d{4}))?\\b")
        monthOnlyRegex.find(lower)?.let { match ->
            val month = MONTH_MAP[match.groupValues[1]] ?: return@let
            val year = match.groupValues[2].toIntOrNull() ?: if (month > currentMonth) currentYear - 1 else currentYear
            val scope = VoiceQueryScope.Month(year, month)
            return DateMatch(scope, formatScopeLabel(scope), match.value)
        }

        // This year / Last year / Specific year
        Regex("\\b(this year|yearly|annual)\\b").find(lower)?.let { match ->
            val scope = VoiceQueryScope.Year(currentYear)
            return DateMatch(scope, scope.year.toString(), match.value)
        }
        Regex("\\blast year\\b").find(lower)?.let { match ->
            val scope = VoiceQueryScope.Year(currentYear - 1)
            return DateMatch(scope, scope.year.toString(), match.value)
        }
        Regex("\\b(20\\d{2})\\b").find(lower)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let
            val scope = VoiceQueryScope.Year(year)
            return DateMatch(scope, year.toString(), match.value)
        }

        if (lower.contains("all time")) {
            return DateMatch(VoiceQueryScope.AllTime, "All time", "all time")
        }

        return null
    }

    private fun inferYear(monthZeroBased: Int, dayOfMonth: Int, currentYear: Int, currentMonth: Int): Int {
        // Keep current year if the date isn't far in the future; otherwise stay in current year when querying current month
        return if (monthZeroBased > currentMonth + 1) currentYear - 1 else currentYear
    }

    private fun defaultScopeForQuery(lower: String, nowMillis: Long): VoiceQueryScope {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return if (lower.contains("year")) {
            VoiceQueryScope.Year(cal.get(Calendar.YEAR))
        } else {
            VoiceQueryScope.Month(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        }
    }

    private fun formatScopeLabel(scope: VoiceQueryScope): String = when (scope) {
        is VoiceQueryScope.Day -> {
            val cal = Calendar.getInstance().apply {
                clear()
                set(scope.year, scope.monthZeroBased, scope.dayOfMonth)
            }
            SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(cal.time)
        }
        is VoiceQueryScope.Month -> {
            val cal = Calendar.getInstance().apply {
                clear()
                set(scope.year, scope.monthZeroBased, 1)
            }
            SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
        }
        is VoiceQueryScope.Year -> scope.year.toString()
        VoiceQueryScope.AllTime -> "All time"
    }

    private fun scopeToTimestamp(scope: VoiceQueryScope?, nowMillis: Long): Long {
        return when (scope) {
            is VoiceQueryScope.Day -> {
                val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
                Calendar.getInstance().apply {
                    clear()
                    set(
                        scope.year,
                        scope.monthZeroBased,
                        scope.dayOfMonth,
                        now.get(Calendar.HOUR_OF_DAY),
                        now.get(Calendar.MINUTE),
                        0
                    )
                }.timeInMillis
            }
            else -> nowMillis
        }
    }

    private fun extractAmountMinor(text: String): Pair<Long, String>? {
        val cleaned = text
            .replace("₹", " ")
            .replace("rs.", " ")
            .replace("rs ", " ")
            .replace("inr ", " ")
            .replace("rupees", " ")
            .replace("rupee", " ")

        val regex = Regex("\\b(\\d+(?:,\\d{2,3})*(?:\\.\\d{1,2})?)\\s*(k|thousand|lakh|lakhs|lac|lacs|hundred|cr|crore)?\\b")
        val match = regex.find(cleaned) ?: return null
        val numberStr = match.groupValues[1].replace(",", "")
        val base = numberStr.toDoubleOrNull() ?: return null
        val multiplier = when (match.groupValues[2]) {
            "hundred" -> 100.0
            "k", "thousand" -> 1_000.0
            "lakh", "lakhs", "lac", "lacs" -> 100_000.0
            "cr", "crore" -> 10_000_000.0
            else -> 1.0
        }
        val minor = (base * multiplier * 100.0).roundToLong()
        return if (minor > 0L) minor to match.value else null
    }

    private fun detectAddType(lower: String): TransactionType {
        return when {
            lower.containsAny("received", "salary", "earned", "credited", "income", "bonus", "refund", "dividend", "freelance") ->
                TransactionType.INCOME
            lower.containsAny("invest", "invested", "investment", "investments", "sip", "sips", "mutual fund", "mutual funds", "stock", "stocks", "share", "shares", "equity", "nifty", "etf", "ppf", "nps", "fd", "rd", "sgb", "fixed deposit", "recurring deposit") ->
                TransactionType.INVESTMENT
            else -> TransactionType.EXPENSE
        }
    }

    private fun detectQueryType(lower: String): TransactionType? {
        return when {
            lower.containsAny("investment", "investments", "invested", "invest", "sip", "sips", "mutual fund", "mutual funds", "stock", "stocks", "equity", "fd", "rd", "ppf", "nps") ->
                TransactionType.INVESTMENT
            lower.containsAny("income", "earned", "salary", "received") ->
                TransactionType.INCOME
            lower.containsAny("summary", "balance", "cash flow", "cashflow") ->
                null
            else -> TransactionType.EXPENSE
        }
    }

    private fun detectPaymentMethod(lower: String): PaymentMethod {
        return when {
            lower.containsAny("cash") -> PaymentMethod.CASH
            lower.containsAny("card", "credit", "debit", "visa", "mastercard") -> PaymentMethod.CARD
            lower.containsAny("bank", "netbanking", "net banking", "neft", "imps", "rtgs", "auto debit", "autodebit") ->
                PaymentMethod.BANK
            else -> PaymentMethod.UPI
        }
    }

    private fun detectCategory(lower: String, type: TransactionType?): ExpenseCategory? {
        if (type == TransactionType.INCOME) {
            return when {
                lower.containsAny("salary", "paycheck") -> ExpenseCategory.SALARY
                lower.containsAny("freelance", "project", "client") -> ExpenseCategory.FREELANCE
                lower.containsAny("dividend", "return", "interest", "profit") -> ExpenseCategory.INVESTMENT
                lower.containsAny("gift") -> ExpenseCategory.GIFT
                else -> null
            }
        }
        if (type == TransactionType.INVESTMENT) {
            return when {
                lower.containsAny("mutual fund", "mutual funds", "sip", "sips", "nifty", "index fund", "etf") -> ExpenseCategory.MUTUAL_FUNDS
                lower.containsAny("stock", "stocks", "share", "shares", "equity") -> ExpenseCategory.STOCKS
                lower.containsAny("gold", "sgb") -> ExpenseCategory.GOLD_SAVINGS
                lower.containsAny("fd", "rd", "fixed deposit", "recurring deposit") -> ExpenseCategory.FIXED_DEPOSIT
                lower.containsAny("ppf", "nps", "epf") -> ExpenseCategory.PPF_NPS
                else -> null
            }
        }
        return when {
            lower.containsAny("car emi", "car loan", "auto loan", "vehicle emi") -> ExpenseCategory.CAR_EMI
            lower.containsAny("gold emi", "gold loan", "gold scheme", "gold installment") -> ExpenseCategory.GOLD_EMI
            lower.containsAny("emi", "home loan", "phone emi", "bike emi", "personal loan", "loan", "installment") ->
                ExpenseCategory.OTHER_EMI
            lower.containsAny("gold", "jewellery", "jewelry", "ornament") -> ExpenseCategory.GOLD
            lower.containsAny("coffee", "tea", "chai", "latte", "cafe") -> ExpenseCategory.COFFEE
            lower.containsAny("grocery", "groceries", "vegetable", "vegetables", "milk", "fruit", "fruits", "supermarket", "dmart", "bigbasket", "blinkit") ->
                ExpenseCategory.GROCERIES
            lower.containsAny("lunch", "dinner", "breakfast", "food", "meal", "pizza", "burger", "swiggy", "zomato", "restaurant", "snack") ->
                ExpenseCategory.FOOD
            lower.containsAny("petrol", "diesel", "fuel", "uber", "ola", "auto", "cab", "taxi", "metro", "bus", "train", "transport", "commute") ->
                ExpenseCategory.TRANSPORT
            lower.containsAny("shopping", "clothes", "shirt", "shoes", "amazon", "flipkart", "myntra") ->
                ExpenseCategory.SHOPPING
            lower.containsAny("bill", "electricity", "internet", "wifi", "broadband", "recharge", "mobile bill", "water", "gas", "rent") ->
                ExpenseCategory.BILLS
            lower.containsAny("medicine", "pharmacy", "doctor", "hospital", "health", "medical", "gym") ->
                ExpenseCategory.HEALTH
            lower.containsAny("movie", "cinema", "netflix", "game", "concert", "party", "entertainment", "fun") ->
                ExpenseCategory.ENTERTAINMENT
            lower.containsAny("book", "course", "tuition", "class", "education", "fees") ->
                ExpenseCategory.EDUCATION
            lower.containsAny("flight", "hotel", "trip", "vacation", "travel") ->
                ExpenseCategory.TRAVEL
            else -> null
        }
    }

    private fun buildCleanTitle(
        rawLower: String,
        amountToken: String,
        fallbackCategory: ExpenseCategory
    ): String {
        var working = rawLower
            .replace(amountToken, " ")
            .replace(Regex("₹|rs\\.?|inr|rupees?"), " ")
            .replace(Regex("\\b(add|log|record|spent|spend|paid|pay|bought|buy|invested|invest|received|receive|earned|earn|credited|expense|expenses|income|investment|for|on|in|to|of|via|by|using|with|through|from|my|a|an|the|gpay|google pay|phonepe|paytm|upi|cash|card|credit|debit|bank|netbanking|neft|imps|rupee|rupees|today|yesterday)\\b"), " ")
            .replace(Regex("[^a-z0-9\\s/]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (working.length < 2) {
            return fallbackCategory.label
        }
        working = working.split(" ").take(4).joinToString(" ")
        return working.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
    }

    private fun String.containsAny(vararg tokens: String): Boolean =
        tokens.any { token ->
            Regex("\\b${Regex.escape(token)}\\b").containsMatchIn(this)
        }
}
