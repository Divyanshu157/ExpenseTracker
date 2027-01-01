package com.example.expensetracker

import com.example.expensetracker.model.openingBalanceMinor
import com.example.expensetracker.model.storageKey
import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.InsightsPeriod
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.buildCsvExport
import com.example.expensetracker.model.buildPeriodChartPoints
import com.example.expensetracker.model.computeCategoryBreakdown
import com.example.expensetracker.model.computeMonthSummary
import com.example.expensetracker.model.defaultCurrency
import com.example.expensetracker.model.filterTransactionsForYear
import com.example.expensetracker.model.formatCompactAmount
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.formatDayOrdinal
import com.example.expensetracker.model.groupTransactionsByDate
import com.example.expensetracker.model.isPlannedItemLoggedInMonth
import com.example.expensetracker.model.minorToEditableString
import com.example.expensetracker.model.parseAmountToMinor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExpenseCalculationsTest {

    @Test
    fun demoRequiresLoadedEmptyLedgerAcrossAllMonths() {
        val state = com.example.expensetracker.model.ExpenseUiState()
        assertFalse(state.canLoadDemo)
        val empty = state.copy(isLoaded = true)
        assertTrue(empty.canLoadDemo)
        assertFalse(empty.copy(hasDemoData = true).canLoadDemo)
        val samples = com.example.expensetracker.data.SampleDataProvider
        assertFalse(empty.copy(
            selectedMonth = YearMonthKey(2000, 0),
            transactions = samples.createSampleTransactions(empty.currency)
        ).canLoadDemo)
        assertFalse(empty.copy(plannedItems = samples.samplePlannedItems(empty.currency)).canLoadDemo)
        assertFalse(empty.copy(loans = listOf(com.example.expensetracker.model.LoanRecord(
            borrowerName = "Test", amountMinor = 1, lentDateMillis = 1
        ))).canLoadDemo)
    }

    @Test
    fun carryover_recalculatesAcrossYearsAndStopsAtZeroOrDisabledMonth() {
        val december = YearMonthKey(2026, 11)
        val january = december.shifted(1)
        val february = january.shifted(1)
        val months = setOf(december.storageKey, january.storageKey)
        val income = ExpenseTransaction(
            title = "Pay", amountMinor = 10000, type = TransactionType.INCOME,
            category = ExpenseCategory.entries.first(), paymentMethod = PaymentMethod.UPI,
            timestampMillis = timestamp(2026, 11, 31)
        )
        val expense = income.copy(type = TransactionType.EXPENSE, amountMinor = 3000)
        val transactions = listOf(income, expense,
            expense.copy(type = TransactionType.INVESTMENT, amountMinor = 2000),
            expense.copy(timestampMillis = timestamp(2027, 0, 1)))
        assertEquals(5000L, openingBalanceMinor(transactions, january, months))
        assertEquals(2000L, openingBalanceMinor(transactions, february, months))
        assertEquals(0L, openingBalanceMinor(transactions, february, setOf(december.storageKey)))
        assertEquals(0L, openingBalanceMinor(transactions - income, january, months))
        assertEquals(0L, openingBalanceMinor(transactions + expense, february, months))
    }

    private fun timestamp(year: Int, monthZero: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZero, day, hour, 0, 0)
        }.timeInMillis
    }

    @Test
    fun defaultCurrency_isINR() {
        val currency = defaultCurrency()
        assertEquals("INR", currency.code)
        assertEquals("₹", currency.symbol)
    }

    @Test
    fun parseAndFormatAmounts_handlesIndianGroupingAndCompact() {
        assertEquals(12345L, parseAmountToMinor("123.45"))
        assertEquals(50000L, parseAmountToMinor("500"))
        assertNull(parseAmountToMinor(""))
        assertNull(parseAmountToMinor("0"))
        assertNull(parseAmountToMinor("-12"))
        assertNull(parseAmountToMinor("abc"))

        assertEquals("500", minorToEditableString(50000L))
        assertEquals("123.45", minorToEditableString(12345L))
        assertEquals("", minorToEditableString(0L))

        val inr = AppCurrency.fromCode("INR")
        val usd = AppCurrency.fromCode("USD")
        assertEquals("₹250", formatCurrency(25000L, inr))
        assertEquals("₹1,25,000", formatCurrency(12500000L, inr))
        assertEquals("+₹12,50,000.50", formatCurrency(125000050L, inr, showPlusSign = true))
        assertEquals("₹1.5L", formatCompactAmount(15000000L, inr))
        assertEquals("-$12.50", formatCurrency(-1250L, usd))
    }

    @Test
    fun yearMonthShifted_wrapsYearBoundaries() {
        val dec = YearMonthKey(2026, 11)
        assertEquals(YearMonthKey(2027, 0), dec.shifted(1))
        val jan = YearMonthKey(2026, 0)
        assertEquals(YearMonthKey(2025, 11), jan.shifted(-1))
        assertEquals(YearMonthKey(2024, 11), jan.shifted(-13))
    }

    @Test
    fun computeMonthSummary_separatesExpensesInvestmentsAndIncome() {
        val now = timestamp(2026, 11, 10, 15)
        val month = YearMonthKey(2026, 11)
        val txs = listOf(
            ExpenseTransaction(1, "Car EMI", 1450000L, TransactionType.EXPENSE, ExpenseCategory.CAR_EMI, PaymentMethod.BANK, timestamp(2026, 11, 5, 10)),
            ExpenseTransaction(2, "Gold Savings", 500000L, TransactionType.EXPENSE, ExpenseCategory.GOLD, PaymentMethod.UPI, timestamp(2026, 11, 10, 9)),
            ExpenseTransaction(3, "Nifty SIP", 1000000L, TransactionType.INVESTMENT, ExpenseCategory.MUTUAL_FUNDS, PaymentMethod.BANK, timestamp(2026, 11, 8, 11)),
            ExpenseTransaction(4, "Salary", 8500000L, TransactionType.INCOME, ExpenseCategory.SALARY, PaymentMethod.BANK, timestamp(2026, 11, 1, 10))
        )

        val summary = computeMonthSummary(txs, month, now)
        assertEquals(1950000L, summary.totalExpenseMinor)
        assertEquals(1000000L, summary.totalInvestmentMinor)
        assertEquals(8500000L, summary.totalIncomeMinor)
        assertEquals(5550000L, summary.netMinor) // 85,000 - 19,500 - 10,000 = 55,500
        assertEquals(500000L, summary.todayExpenseMinor)
    }

    @Test
    fun filterTransactionsForYear_returnsOnlyMatchingYear() {
        val txs = listOf(
            ExpenseTransaction(1, "Car EMI", 1450000L, TransactionType.EXPENSE, ExpenseCategory.CAR_EMI, PaymentMethod.BANK, timestamp(2025, 11, 20)),
            ExpenseTransaction(2, "Gold", 500000L, TransactionType.EXPENSE, ExpenseCategory.GOLD, PaymentMethod.UPI, timestamp(2026, 0, 5)),
            ExpenseTransaction(3, "SIP", 1000000L, TransactionType.INVESTMENT, ExpenseCategory.MUTUAL_FUNDS, PaymentMethod.BANK, timestamp(2026, 11, 15))
        )
        val result2026 = filterTransactionsForYear(txs, 2026)
        assertEquals(2, result2026.size)
        assertTrue(result2026.none { it.id == 1L })
    }

    @Test
    fun plannedItems_detectLoggedStatusAndFormatOrdinals() {
        val carEmi = PlannedItem(1, "Car EMI", 1450000L, TransactionType.EXPENSE, ExpenseCategory.CAR_EMI, PaymentMethod.BANK, 5)
        val goldPlan = PlannedItem(2, "Gold Savings", 500000L, TransactionType.EXPENSE, ExpenseCategory.GOLD, PaymentMethod.UPI, 10)
        val monthTxs = listOf(
            ExpenseTransaction(10, "car emi", 1450000L, TransactionType.EXPENSE, ExpenseCategory.CAR_EMI, PaymentMethod.BANK, timestamp(2026, 11, 5))
        )
        assertTrue(isPlannedItemLoggedInMonth(carEmi, monthTxs))
        assertFalse(isPlannedItemLoggedInMonth(goldPlan, monthTxs))
        assertEquals("1st", formatDayOrdinal(1))
        assertEquals("2nd", formatDayOrdinal(2))
        assertEquals("3rd", formatDayOrdinal(3))
        assertEquals("5th", formatDayOrdinal(5))
        assertEquals("11th", formatDayOrdinal(11))
        assertEquals("21st", formatDayOrdinal(21))
    }

    @Test
    fun groupAndBreakdown_separatesInvestmentAndExpense() {
        val now = timestamp(2026, 11, 10, 18)
        val txs = listOf(
            ExpenseTransaction(1, "Lunch", 30000L, TransactionType.EXPENSE, ExpenseCategory.FOOD, PaymentMethod.UPI, timestamp(2026, 11, 10, 13)),
            ExpenseTransaction(2, "Dinner", 45000L, TransactionType.EXPENSE, ExpenseCategory.FOOD, PaymentMethod.CARD, timestamp(2026, 11, 9, 20)),
            ExpenseTransaction(3, "Stocks", 250000L, TransactionType.INVESTMENT, ExpenseCategory.STOCKS, PaymentMethod.UPI, timestamp(2026, 11, 9, 10))
        )

        val groups = groupTransactionsByDate(txs, now)
        assertEquals(2, groups.size)
        assertEquals(250000L, groups[1].investmentMinor)
        assertEquals(-295000L, groups[1].netMinor)

        val investBreakdown = computeCategoryBreakdown(txs, TransactionType.INVESTMENT)
        assertEquals(1, investBreakdown.size)
        assertEquals(ExpenseCategory.STOCKS, investBreakdown[0].category)
    }

    @Test
    fun buildPeriodChartPoints_andCsvExport() {
        val now = timestamp(2026, 11, 15, 12)
        val month = YearMonthKey(2026, 11)
        assertEquals(7, buildPeriodChartPoints(emptyList(), InsightsPeriod.WEEK, month, now).size)
        assertEquals(5, buildPeriodChartPoints(emptyList(), InsightsPeriod.MONTH, month, now).size)
        assertEquals(12, buildPeriodChartPoints(emptyList(), InsightsPeriod.YEAR, month, now).size)

        val txs = listOf(
            ExpenseTransaction(
                id = 1,
                title = "Gold, \"22K\"",
                amountMinor = 500000L,
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.GOLD,
                paymentMethod = PaymentMethod.UPI,
                timestampMillis = timestamp(2026, 11, 10, 9),
                note = "Scheme"
            )
        )
        val csv = buildCsvExport(txs, AppCurrency.fromCode("INR"))
        assertTrue(csv.contains("Amount (INR)"))
        assertTrue(csv.contains("\"Gold, \"\"22K\"\"\""))
        assertTrue(csv.contains("5000.00"))
    }
}
