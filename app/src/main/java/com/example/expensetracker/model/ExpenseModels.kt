package com.example.expensetracker.model

import androidx.compose.ui.graphics.Color
import com.example.expensetracker.R
import com.example.expensetracker.ui.theme.CatBills
import com.example.expensetracker.ui.theme.CatCarEmi
import com.example.expensetracker.ui.theme.CatCoffee
import com.example.expensetracker.ui.theme.CatEducation
import com.example.expensetracker.ui.theme.CatEntertainment
import com.example.expensetracker.ui.theme.CatFixedDeposit
import com.example.expensetracker.ui.theme.CatFood
import com.example.expensetracker.ui.theme.CatFreelance
import com.example.expensetracker.ui.theme.CatGift
import com.example.expensetracker.ui.theme.CatGold
import com.example.expensetracker.ui.theme.CatGoldEmi
import com.example.expensetracker.ui.theme.CatGroceries
import com.example.expensetracker.ui.theme.CatHealth
import com.example.expensetracker.ui.theme.CatHome
import com.example.expensetracker.ui.theme.CatInvestment
import com.example.expensetracker.ui.theme.CatMutualFunds
import com.example.expensetracker.ui.theme.CatOther
import com.example.expensetracker.ui.theme.CatOtherEmi
import com.example.expensetracker.ui.theme.CatPpfNps
import com.example.expensetracker.ui.theme.CatSalary
import com.example.expensetracker.ui.theme.CatShopping
import com.example.expensetracker.ui.theme.CatStocks
import com.example.expensetracker.ui.theme.CatTransport
import com.example.expensetracker.ui.theme.CatTravel

enum class TransactionType(val label: String) {
    EXPENSE("Expense"),
    INVESTMENT("Invest"),
    INCOME("Income");

    companion object {
        fun fromName(name: String?): TransactionType =
            entries.firstOrNull { it.name == name } ?: EXPENSE
    }
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    CARD("Card"),
    BANK("Bank");

    companion object {
        fun fromName(name: String?): PaymentMethod =
            entries.firstOrNull { it.name == name } ?: UPI
    }
}

enum class ExpenseCategory(
    val label: String,
    val type: TransactionType,
    val color: Color,
    val iconRes: Int
) {
    // Expense categories
    FOOD("Food", TransactionType.EXPENSE, CatFood, R.drawable.ic_cat_food),
    COFFEE("Coffee", TransactionType.EXPENSE, CatCoffee, R.drawable.ic_cat_coffee),
    GROCERIES("Groceries", TransactionType.EXPENSE, CatGroceries, R.drawable.ic_cat_groceries),
    CAR_EMI("Car EMI", TransactionType.EXPENSE, CatCarEmi, R.drawable.ic_cat_car_emi),
    OTHER_EMI("Other EMI", TransactionType.EXPENSE, CatOtherEmi, R.drawable.ic_cat_emi),
    GOLD_EMI("Gold EMI", TransactionType.EXPENSE, CatGoldEmi, R.drawable.ic_cat_gold),
    GOLD("Gold", TransactionType.EXPENSE, CatGold, R.drawable.ic_cat_gold),
    TRANSPORT("Transport", TransactionType.EXPENSE, CatTransport, R.drawable.ic_cat_transport),
    SHOPPING("Shopping", TransactionType.EXPENSE, CatShopping, R.drawable.ic_cat_shopping),
    BILLS("Bills", TransactionType.EXPENSE, CatBills, R.drawable.ic_cat_bills),
    HEALTH("Health", TransactionType.EXPENSE, CatHealth, R.drawable.ic_cat_health),
    ENTERTAINMENT("Fun", TransactionType.EXPENSE, CatEntertainment, R.drawable.ic_cat_entertainment),
    EDUCATION("Learning", TransactionType.EXPENSE, CatEducation, R.drawable.ic_cat_education),
    TRAVEL("Travel", TransactionType.EXPENSE, CatTravel, R.drawable.ic_cat_travel),
    HOME("Home", TransactionType.EXPENSE, CatHome, R.drawable.ic_cat_home),
    OTHER("Other", TransactionType.EXPENSE, CatOther, R.drawable.ic_cat_other),

    // Investment categories
    MUTUAL_FUNDS("Mutual Funds", TransactionType.INVESTMENT, CatMutualFunds, R.drawable.ic_cat_mutual_fund),
    STOCKS("Stocks", TransactionType.INVESTMENT, CatStocks, R.drawable.ic_cat_stocks),
    GOLD_SAVINGS("Gold / SGB", TransactionType.INVESTMENT, CatGold, R.drawable.ic_cat_gold),
    FIXED_DEPOSIT("FD / RD", TransactionType.INVESTMENT, CatFixedDeposit, R.drawable.ic_cat_fd),
    PPF_NPS("PPF / NPS", TransactionType.INVESTMENT, CatPpfNps, R.drawable.ic_cat_ppf),
    OTHER_INVEST("Other", TransactionType.INVESTMENT, CatOther, R.drawable.ic_cat_investment),

    // Income categories
    SALARY("Salary", TransactionType.INCOME, CatSalary, R.drawable.ic_cat_salary),
    FREELANCE("Freelance", TransactionType.INCOME, CatFreelance, R.drawable.ic_cat_freelance),
    INVESTMENT("Returns", TransactionType.INCOME, CatInvestment, R.drawable.ic_cat_investment),
    GIFT("Gift", TransactionType.INCOME, CatGift, R.drawable.ic_cat_gift),
    OTHER_INCOME("Other", TransactionType.INCOME, CatOther, R.drawable.ic_cat_other);

    companion object {
        val expenseCategories: List<ExpenseCategory> =
            entries.filter { it.type == TransactionType.EXPENSE }

        val investmentCategories: List<ExpenseCategory> =
            entries.filter { it.type == TransactionType.INVESTMENT }

        val incomeCategories: List<ExpenseCategory> =
            entries.filter { it.type == TransactionType.INCOME }

        val quickAddCategories: List<ExpenseCategory> =
            listOf(FOOD, CAR_EMI, GOLD_EMI, OTHER_EMI, GOLD, GROCERIES, TRANSPORT, COFFEE)

        fun categoriesFor(type: TransactionType): List<ExpenseCategory> = when (type) {
            TransactionType.EXPENSE -> expenseCategories
            TransactionType.INVESTMENT -> investmentCategories
            TransactionType.INCOME -> incomeCategories
        }

        fun defaultFor(type: TransactionType): ExpenseCategory = when (type) {
            TransactionType.EXPENSE -> FOOD
            TransactionType.INVESTMENT -> MUTUAL_FUNDS
            TransactionType.INCOME -> SALARY
        }

        fun fromName(name: String?, fallbackType: TransactionType = TransactionType.EXPENSE): ExpenseCategory =
            entries.firstOrNull { it.name == name } ?: defaultFor(fallbackType)
    }
}

data class ExpenseTransaction(
    val id: Long = 0L,
    val title: String,
    val amountMinor: Long,
    val type: TransactionType,
    val category: ExpenseCategory,
    val paymentMethod: PaymentMethod,
    val timestampMillis: Long,
    val note: String = ""
)

data class PlannedItem(
    val id: Long = 0L,
    val title: String,
    val amountMinor: Long,
    val type: TransactionType,
    val category: ExpenseCategory,
    val paymentMethod: PaymentMethod,
    val dayOfMonth: Int = 5,
    val note: String = ""
)

data class AppCurrency(
    val code: String,
    val symbol: String,
    val label: String
) {
    companion object {
        val supported = listOf(
            AppCurrency("INR", "₹", "Indian Rupee"),
            AppCurrency("USD", "$", "US Dollar"),
            AppCurrency("EUR", "€", "Euro"),
            AppCurrency("GBP", "£", "British Pound"),
            AppCurrency("JPY", "¥", "Japanese Yen"),
            AppCurrency("AUD", "A$", "Australian Dollar"),
            AppCurrency("CAD", "C$", "Canadian Dollar")
        )

        fun fromCode(code: String?): AppCurrency =
            supported.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: supported.first()
    }
}

enum class HistoryPeriod(val label: String) {
    MONTH("Monthly"),
    YEAR("Yearly")
}

enum class InsightsPeriod(val label: String) {
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year")
}

enum class TransactionFilter(val label: String) {
    ALL("All"),
    EXPENSE("Expenses"),
    INVESTMENT("Investments"),
    INCOME("Income")
}

data class YearMonthKey(
    val year: Int,
    val monthZeroBased: Int // 0 = Jan, 11 = Dec
) {
    fun shifted(deltaMonths: Int): YearMonthKey {
        val total = year * 12 + monthZeroBased + deltaMonths
        val newYear = total / 12
        val newMonth = total % 12
        return if (newMonth < 0) YearMonthKey(newYear - 1, newMonth + 12) else YearMonthKey(newYear, newMonth)
    }
}

data class CategoryBreakdownItem(
    val category: ExpenseCategory,
    val amountMinor: Long,
    val transactionCount: Int,
    val share: Float
)

data class PaymentBreakdownItem(
    val method: PaymentMethod,
    val amountMinor: Long,
    val transactionCount: Int,
    val share: Float
)

data class ChartBarPoint(
    val label: String,
    val fullLabel: String,
    val expenseMinor: Long,
    val investmentMinor: Long = 0L,
    val incomeMinor: Long,
    val isHighlighted: Boolean = false
)

data class TransactionDateGroup(
    val dayStartMillis: Long,
    val label: String,
    val netMinor: Long,
    val expenseMinor: Long,
    val investmentMinor: Long = 0L,
    val incomeMinor: Long,
    val transactions: List<ExpenseTransaction>
)

data class MonthSummary(
    val totalExpenseMinor: Long,
    val totalInvestmentMinor: Long = 0L,
    val totalIncomeMinor: Long,
    val netMinor: Long,
    val todayExpenseMinor: Long,
    val weekExpenseMinor: Long,
    val dailyAverageMinor: Long,
    val daysElapsedInMonth: Int,
    val daysRemainingInMonth: Int,
    val transactionCount: Int
)

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

data class LoanRecord(
    val id: Long = 0L,
    val borrowerName: String,
    val amountMinor: Long,
    val lentDateMillis: Long,
    val dueDateMillis: Long? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.UPI,
    val note: String = "",
    val isPaidBack: Boolean = false,
    val paidBackDateMillis: Long? = null
)

data class ExpenseUiState(
    val transactions: List<ExpenseTransaction> = emptyList(),
    val plannedItems: List<PlannedItem> = emptyList(),
    val loans: List<LoanRecord> = emptyList(),
    val selectedMonth: YearMonthKey = currentYearMonth(),
    val monthlyBudgetMinor: Long = 0L,
    val categoryBudgetsMinor: Map<ExpenseCategory, Long> = emptyMap(),
    val currency: AppCurrency = defaultCurrency(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val carryMonths: Set<String> = emptySet(),
    val biometricEnabled: Boolean = false,
    val isPinLockEnabled: Boolean = false,
    val isDailyReminderEnabled: Boolean = false,
    val isPaymentDetectEnabled: Boolean = false,
    val backupFolderLabel: String? = null,
    val isAutoMonthlyBackupEnabled: Boolean = false,
    val hasDemoData: Boolean = false,
    val isLoaded: Boolean = false
) {
    val canLoadDemo: Boolean
        get() = isLoaded && !hasDemoData && transactions.isEmpty() &&
            plannedItems.isEmpty() && loans.isEmpty()
}

enum class MainTab(val label: String, val iconRes: Int) {
    HOME("Home", R.drawable.ic_nav_home),
    HISTORY("History", R.drawable.ic_nav_history),
    LOANS("Loans", R.drawable.ic_nav_loans),
    INSIGHTS("Insights", R.drawable.ic_nav_insights),
    BUDGET("Settings", R.drawable.ic_nav_settings)
}
