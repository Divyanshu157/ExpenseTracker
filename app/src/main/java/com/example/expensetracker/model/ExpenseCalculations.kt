package com.example.expensetracker.model

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

val YearMonthKey.storageKey: String get() = "$year-$monthZeroBased"

fun openingBalanceMinor(
    transactions: List<ExpenseTransaction>,
    month: YearMonthKey,
    carryMonths: Set<String>
): Long {
    var first = month
    while (first.shifted(-1).storageKey in carryMonths) first = first.shifted(-1)
    if (first == month) return 0L

    val start = monthBoundsMillis(first).first
    val end = monthBoundsMillis(month).first
    val totals = mutableMapOf<YearMonthKey, Long>()
    for (tx in transactions) {
        if (tx.timestampMillis !in start until end) continue
        val key = currentYearMonth(tx.timestampMillis)
        val amount = if (tx.type == TransactionType.INCOME) tx.amountMinor else -tx.amountMinor
        totals[key] = totals.getOrDefault(key, 0L) + amount
    }
    var balance = 0L
    while (first != month) {
        balance = (balance + totals.getOrDefault(first, 0L)).coerceAtLeast(0L)
        first = first.shifted(1)
    }
    return balance
}

fun defaultCurrency(): AppCurrency = AppCurrency.fromCode("INR")

fun currentYearMonth(nowMillis: Long = System.currentTimeMillis()): YearMonthKey {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
}

fun startOfDayMillis(timestampMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = timestampMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

fun endOfDayMillis(timestampMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = startOfDayMillis(timestampMillis)
        add(Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis - 1L
}

fun monthBoundsMillis(month: YearMonthKey): Pair<Long, Long> {
    val startCal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, month.year)
        set(Calendar.MONTH, month.monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val endCal = (startCal.clone() as Calendar).apply {
        add(Calendar.MONTH, 1)
    }
    return startCal.timeInMillis to (endCal.timeInMillis - 1L)
}

fun yearBoundsMillis(year: Int): Pair<Long, Long> {
    val start = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, Calendar.JANUARY)
        set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
    val end = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, year + 1)
        set(Calendar.MONTH, Calendar.JANUARY)
        set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis - 1L
    return start to end
}

fun daysInMonth(month: YearMonthKey): Int {
    val cal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, month.year)
        set(Calendar.MONTH, month.monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
}

fun plannedTimestampForMonth(month: YearMonthKey, dayOfMonth: Int): Long {
    val maxDay = daysInMonth(month)
    val safeDay = dayOfMonth.coerceIn(1, maxDay)
    return Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, month.year)
        set(Calendar.MONTH, month.monthZeroBased)
        set(Calendar.DAY_OF_MONTH, safeDay)
        set(Calendar.HOUR_OF_DAY, 10)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

fun isPlannedItemLoggedInMonth(
    item: PlannedItem,
    monthTransactions: List<ExpenseTransaction>
): Boolean = monthTransactions.any { tx ->
    tx.type == item.type &&
        tx.category == item.category &&
        tx.title.equals(item.title, ignoreCase = true)
}

fun formatDayOrdinal(day: Int): String {
    val mod100 = day % 100
    val suffix = if (mod100 in 11..13) {
        "th"
    } else {
        when (day % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
    }
    return "$day$suffix"
}

fun formatMonthLabel(month: YearMonthKey): String {
    val cal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, month.year)
        set(Calendar.MONTH, month.monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
}

fun formatFullDate(timestampMillis: Long): String {
    return SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(timestampMillis))
}

fun formatTime(timestampMillis: Long): String {
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMillis))
}

fun formatDayHeaderLabel(dayStartMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val todayStart = startOfDayMillis(nowMillis)
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = todayStart
        add(Calendar.DAY_OF_YEAR, -1)
    }
    return when (dayStartMillis) {
        todayStart -> "Today"
        yesterdayCal.timeInMillis -> "Yesterday"
        else -> {
            val todayYear = Calendar.getInstance().apply { timeInMillis = todayStart }.get(Calendar.YEAR)
            val targetYear = Calendar.getInstance().apply { timeInMillis = dayStartMillis }.get(Calendar.YEAR)
            val pattern = if (todayYear == targetYear) "EEE, d MMM" else "EEE, d MMM yyyy"
            SimpleDateFormat(pattern, Locale.getDefault()).format(Date(dayStartMillis))
        }
    }
}

fun formatCurrency(
    amountMinor: Long,
    currency: AppCurrency,
    showDecimalsWhenZero: Boolean = false,
    showPlusSign: Boolean = false
): String {
    val isNegative = amountMinor < 0
    val absMinor = abs(amountMinor)
    val major = absMinor / 100.0
    val hasFraction = (absMinor % 100L) != 0L
    val showDecimals = currency.code != "JPY" && (hasFraction || showDecimalsWhenZero)

    val formatted = if (currency.code == "INR") {
        formatIndianMinor(absMinor, showDecimals)
    } else {
        val pattern = when {
            currency.code == "JPY" -> "#,##0"
            showDecimals -> "#,##0.00"
            else -> "#,##0"
        }
        DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.getDefault())).format(major)
    }

    val sign = when {
        isNegative -> "-"
        showPlusSign && amountMinor > 0 -> "+"
        else -> ""
    }
    return "$sign${currency.symbol}$formatted"
}

private fun formatIndianMinor(absMinor: Long, showDecimals: Boolean): String {
    val integerPart = (absMinor / 100L).toString()
    val grouped = if (integerPart.length <= 3) {
        integerPart
    } else {
        val lastThree = integerPart.takeLast(3)
        val remaining = integerPart.dropLast(3)
        val prefix = remaining.reversed().chunked(2).joinToString(",").reversed()
        "$prefix,$lastThree"
    }
    return if (showDecimals) {
        val frac = String.format(Locale.US, "%02d", absMinor % 100L)
        "$grouped.$frac"
    } else {
        grouped
    }
}

fun formatCompactAmount(amountMinor: Long, currency: AppCurrency): String {
    val absVal = abs(amountMinor) / 100.0
    val sign = if (amountMinor < 0) "-" else ""
    val df = DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.US))
    return if (currency.code == "INR") {
        when {
            absVal >= 10_000_000 -> "$sign${currency.symbol}${df.format(absVal / 10_000_000.0)}Cr"
            absVal >= 100_000 -> "$sign${currency.symbol}${df.format(absVal / 100_000.0)}L"
            absVal >= 1_000 -> "$sign${currency.symbol}${df.format(absVal / 1_000.0)}k"
            else -> "$sign${currency.symbol}${DecimalFormat("0").format(absVal)}"
        }
    } else {
        when {
            absVal >= 1_000_000 -> "$sign${currency.symbol}${df.format(absVal / 1_000_000.0)}M"
            absVal >= 1_000 -> "$sign${currency.symbol}${df.format(absVal / 1_000.0)}k"
            else -> "$sign${currency.symbol}${DecimalFormat("0").format(absVal)}"
        }
    }
}

fun parseAmountToMinor(raw: String): Long? {
    val cleaned = raw.trim().replace(",", "")
    if (cleaned.isEmpty()) return null
    val parsed = cleaned.toDoubleOrNull() ?: return null
    if (!parsed.isFinite() || parsed <= 0.0) return null
    val minor = (parsed * 100.0).roundToLong()
    return if (minor > 0L) minor else null
}

fun minorToEditableString(amountMinor: Long): String {
    if (amountMinor <= 0L) return ""
    return if (amountMinor % 100L == 0L) {
        (amountMinor / 100L).toString()
    } else {
        String.format(Locale.US, "%.2f", amountMinor / 100.0)
    }
}

fun filterTransactionsForMonth(
    transactions: List<ExpenseTransaction>,
    month: YearMonthKey
): List<ExpenseTransaction> {
    val (start, end) = monthBoundsMillis(month)
    return transactions.filter { it.timestampMillis in start..end }
}

fun filterTransactionsForYear(
    transactions: List<ExpenseTransaction>,
    year: Int
): List<ExpenseTransaction> {
    val (start, end) = yearBoundsMillis(year)
    return transactions.filter { it.timestampMillis in start..end }
}

fun computeMonthSummary(
    monthTransactions: List<ExpenseTransaction>,
    month: YearMonthKey,
    nowMillis: Long = System.currentTimeMillis()
): MonthSummary {
    val totalExpense = monthTransactions
        .filter { it.type == TransactionType.EXPENSE }
        .sumOf { it.amountMinor }
    val totalInvestment = monthTransactions
        .filter { it.type == TransactionType.INVESTMENT }
        .sumOf { it.amountMinor }
    val totalIncome = monthTransactions
        .filter { it.type == TransactionType.INCOME }
        .sumOf { it.amountMinor }

    val todayStart = startOfDayMillis(nowMillis)
    val todayEnd = endOfDayMillis(nowMillis)
    val todayExpense = monthTransactions
        .filter { it.type == TransactionType.EXPENSE && it.timestampMillis in todayStart..todayEnd }
        .sumOf { it.amountMinor }

    val weekStart = Calendar.getInstance().apply {
        timeInMillis = todayStart
        add(Calendar.DAY_OF_YEAR, -6)
    }.timeInMillis
    val weekExpense = monthTransactions
        .filter { it.type == TransactionType.EXPENSE && it.timestampMillis in weekStart..todayEnd }
        .sumOf { it.amountMinor }

    val totalDays = daysInMonth(month)
    val currentYm = currentYearMonth(nowMillis)
    val daysElapsed = when {
        month == currentYm -> Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.DAY_OF_MONTH)
        month.year < currentYm.year || (month.year == currentYm.year && month.monthZeroBased < currentYm.monthZeroBased) -> totalDays
        else -> 1
    }.coerceAtLeast(1)

    val daysRemaining = (totalDays - daysElapsed + 1).coerceAtLeast(0)
    val dailyAvg = if (totalExpense > 0L) totalExpense / daysElapsed else 0L

    return MonthSummary(
        totalExpenseMinor = totalExpense,
        totalInvestmentMinor = totalInvestment,
        totalIncomeMinor = totalIncome,
        netMinor = totalIncome - totalExpense - totalInvestment,
        todayExpenseMinor = todayExpense,
        weekExpenseMinor = weekExpense,
        dailyAverageMinor = dailyAvg,
        daysElapsedInMonth = daysElapsed,
        daysRemainingInMonth = daysRemaining,
        transactionCount = monthTransactions.size
    )
}

fun groupTransactionsByDate(
    transactions: List<ExpenseTransaction>,
    nowMillis: Long = System.currentTimeMillis()
): List<TransactionDateGroup> {
    return transactions
        .sortedByDescending { it.timestampMillis }
        .groupBy { startOfDayMillis(it.timestampMillis) }
        .entries
        .sortedByDescending { it.key }
        .map { (dayStart, items) ->
            val expense = items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor }
            val investment = items.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor }
            val income = items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor }
            TransactionDateGroup(
                dayStartMillis = dayStart,
                label = formatDayHeaderLabel(dayStart, nowMillis),
                netMinor = income - expense - investment,
                expenseMinor = expense,
                investmentMinor = investment,
                incomeMinor = income,
                transactions = items.sortedByDescending { it.timestampMillis }
            )
        }
}

fun computeCategoryBreakdown(
    transactions: List<ExpenseTransaction>,
    type: TransactionType = TransactionType.EXPENSE
): List<CategoryBreakdownItem> {
    val filtered = transactions.filter { it.type == type }
    val total = filtered.sumOf { it.amountMinor }
    if (total <= 0L) return emptyList()
    return filtered
        .groupBy { it.category }
        .map { (category, items) ->
            val sum = items.sumOf { it.amountMinor }
            CategoryBreakdownItem(
                category = category,
                amountMinor = sum,
                transactionCount = items.size,
                share = sum.toFloat() / total.toFloat()
            )
        }
        .sortedByDescending { it.amountMinor }
}

fun computePaymentBreakdown(
    transactions: List<ExpenseTransaction>,
    type: TransactionType = TransactionType.EXPENSE
): List<PaymentBreakdownItem> {
    val filtered = transactions.filter { it.type == type }
    val total = filtered.sumOf { it.amountMinor }
    if (total <= 0L) return emptyList()
    return filtered
        .groupBy { it.paymentMethod }
        .map { (method, items) ->
            val sum = items.sumOf { it.amountMinor }
            PaymentBreakdownItem(
                method = method,
                amountMinor = sum,
                transactionCount = items.size,
                share = sum.toFloat() / total.toFloat()
            )
        }
        .sortedByDescending { it.amountMinor }
}

fun filterTransactionsForPeriod(
    transactions: List<ExpenseTransaction>,
    period: InsightsPeriod,
    selectedMonth: YearMonthKey,
    nowMillis: Long = System.currentTimeMillis()
): List<ExpenseTransaction> {
    return when (period) {
        InsightsPeriod.WEEK -> {
            val todayEnd = endOfDayMillis(nowMillis)
            val weekStart = Calendar.getInstance().apply {
                timeInMillis = startOfDayMillis(nowMillis)
                add(Calendar.DAY_OF_YEAR, -6)
            }.timeInMillis
            transactions.filter { it.timestampMillis in weekStart..todayEnd }
        }
        InsightsPeriod.MONTH -> filterTransactionsForMonth(transactions, selectedMonth)
        InsightsPeriod.YEAR -> filterTransactionsForYear(transactions, selectedMonth.year)
    }
}

fun buildPeriodChartPoints(
    transactions: List<ExpenseTransaction>,
    period: InsightsPeriod,
    selectedMonth: YearMonthKey,
    nowMillis: Long = System.currentTimeMillis()
): List<ChartBarPoint> {
    return when (period) {
        InsightsPeriod.WEEK -> {
            val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
            val fullFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
            val todayStart = startOfDayMillis(nowMillis)
            (6 downTo 0).map { daysAgo ->
                val cal = Calendar.getInstance().apply {
                    timeInMillis = todayStart
                    add(Calendar.DAY_OF_YEAR, -daysAgo)
                }
                val start = cal.timeInMillis
                val end = endOfDayMillis(start)
                val dayTx = transactions.filter { it.timestampMillis in start..end }
                ChartBarPoint(
                    label = dayFmt.format(Date(start)).take(3),
                    fullLabel = fullFmt.format(Date(start)),
                    expenseMinor = dayTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor },
                    investmentMinor = dayTx.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor },
                    incomeMinor = dayTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor },
                    isHighlighted = daysAgo == 0
                )
            }
        }
        InsightsPeriod.MONTH -> {
            val totalDays = daysInMonth(selectedMonth)
            val weekRanges = listOf(1..7, 8..14, 15..21, 22..28, 29..totalDays).filter { it.first <= it.last }
            val currentYm = currentYearMonth(nowMillis)
            val currentDay = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.DAY_OF_MONTH)
            val monthTx = filterTransactionsForMonth(transactions, selectedMonth)
            val cal = Calendar.getInstance()
            weekRanges.mapIndexed { idx, range ->
                val bucket = monthTx.filter {
                    cal.timeInMillis = it.timestampMillis
                    cal.get(Calendar.DAY_OF_MONTH) in range
                }
                ChartBarPoint(
                    label = "W${idx + 1}",
                    fullLabel = "Days ${range.first}–${range.last}",
                    expenseMinor = bucket.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor },
                    investmentMinor = bucket.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor },
                    incomeMinor = bucket.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor },
                    isHighlighted = selectedMonth == currentYm && currentDay in range
                )
            }
        }
        InsightsPeriod.YEAR -> {
            val monthNames = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
            val fullMonthFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())
            val currentYm = currentYearMonth(nowMillis)
            (0..11).map { m ->
                val ym = YearMonthKey(selectedMonth.year, m)
                val bucket = filterTransactionsForMonth(transactions, ym)
                val cal = Calendar.getInstance().apply {
                    clear()
                    set(Calendar.YEAR, ym.year)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                ChartBarPoint(
                    label = monthNames[m],
                    fullLabel = fullMonthFmt.format(cal.time),
                    expenseMinor = bucket.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountMinor },
                    investmentMinor = bucket.filter { it.type == TransactionType.INVESTMENT }.sumOf { it.amountMinor },
                    incomeMinor = bucket.filter { it.type == TransactionType.INCOME }.sumOf { it.amountMinor },
                    isHighlighted = ym == currentYm
                )
            }
        }
    }
}

fun buildCsvExport(transactions: List<ExpenseTransaction>, currency: AppCurrency): String {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val sb = StringBuilder()
    sb.appendLine("Date,Type,Title,Category,Payment Method,Amount (${currency.code}),Note")
    transactions.sortedByDescending { it.timestampMillis }.forEach { tx ->
        val amountFormatted = String.format(Locale.US, "%.2f", tx.amountMinor / 100.0)
        sb.append(csvEscape(dateFmt.format(Date(tx.timestampMillis)))).append(',')
        sb.append(csvEscape(tx.type.label)).append(',')
        sb.append(csvEscape(tx.title)).append(',')
        sb.append(csvEscape(tx.category.label)).append(',')
        sb.append(csvEscape(tx.paymentMethod.label)).append(',')
        sb.append(amountFormatted).append(',')
        sb.appendLine(csvEscape(tx.note))
    }
    return sb.toString()
}

private fun csvEscape(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
}
