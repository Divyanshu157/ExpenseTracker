package com.example.expensetracker.data

import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import java.util.Calendar

object SampleDataProvider {

    fun createSampleTransactions(
        currency: AppCurrency,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ExpenseTransaction> {
        fun amt(inrValue: Long, usdValue: Double): Long {
            return if (currency.code == "INR" || currency.code == "JPY") {
                inrValue * 100L
            } else {
                (usdValue * 100.0).toLong()
            }
        }

        fun daysAgo(days: Int, hour: Int, minute: Int = 15): Long {
            return Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -days)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        return listOf(
            ExpenseTransaction(
                title = "Morning Coffee",
                amountMinor = amt(180, 4.75),
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.COFFEE,
                paymentMethod = PaymentMethod.UPI,
                timestampMillis = daysAgo(0, 9, 10),
                note = "Filter coffee"
            ),
            ExpenseTransaction(
                title = "Lunch Bowl",
                amountMinor = amt(340, 14.50),
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.FOOD,
                paymentMethod = PaymentMethod.UPI,
                timestampMillis = daysAgo(0, 13, 25),
                note = "Work lunch"
            ),
            ExpenseTransaction(
                title = "Fresh Vegetables & Milk",
                amountMinor = amt(860, 42.30),
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.GROCERIES,
                paymentMethod = PaymentMethod.UPI,
                timestampMillis = daysAgo(1, 11, 20),
                note = "Weekly market run"
            ),
            ExpenseTransaction(
                title = "Car EMI",
                amountMinor = amt(14500, 320.00),
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.CAR_EMI,
                paymentMethod = PaymentMethod.BANK,
                timestampMillis = daysAgo(2, 10, 0),
                note = "Auto-debit"
            ),
            ExpenseTransaction(
                title = "Nifty 50 Index SIP",
                amountMinor = amt(10000, 250.00),
                type = TransactionType.INVESTMENT,
                category = ExpenseCategory.MUTUAL_FUNDS,
                paymentMethod = PaymentMethod.BANK,
                timestampMillis = daysAgo(3, 11, 0),
                note = "Monthly SIP"
            ),
            ExpenseTransaction(
                title = "Gold Savings",
                amountMinor = amt(5000, 120.00),
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.GOLD,
                paymentMethod = PaymentMethod.UPI,
                timestampMillis = daysAgo(4, 15, 30),
                note = "Monthly gold scheme"
            ),
            ExpenseTransaction(
                title = "Freelance UI Project",
                amountMinor = amt(18000, 450.00),
                type = TransactionType.INCOME,
                category = ExpenseCategory.FREELANCE,
                paymentMethod = PaymentMethod.BANK,
                timestampMillis = daysAgo(4, 16, 15),
                note = "Milestone payment"
            ),
            ExpenseTransaction(
                title = "Bluechip Equity",
                amountMinor = amt(4500, 150.00),
                type = TransactionType.INVESTMENT,
                category = ExpenseCategory.STOCKS,
                paymentMethod = PaymentMethod.UPI,
                timestampMillis = daysAgo(5, 14, 10)
            ),
            ExpenseTransaction(
                title = "Internet Bill",
                amountMinor = amt(999, 59.99),
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.BILLS,
                paymentMethod = PaymentMethod.BANK,
                timestampMillis = daysAgo(6, 10, 0),
                note = "Monthly fiber plan"
            ),
            ExpenseTransaction(
                title = "Monthly Salary",
                amountMinor = amt(85000, 3800.00),
                type = TransactionType.INCOME,
                category = ExpenseCategory.SALARY,
                paymentMethod = PaymentMethod.BANK,
                timestampMillis = daysAgo(12, 10, 30)
            ),
            ExpenseTransaction(
                title = "Recurring Deposit",
                amountMinor = amt(5000, 100.00),
                type = TransactionType.INVESTMENT,
                category = ExpenseCategory.FIXED_DEPOSIT,
                paymentMethod = PaymentMethod.BANK,
                timestampMillis = daysAgo(14, 11, 50)
            )
        )
    }

    fun samplePlannedItems(currency: AppCurrency): List<PlannedItem> {
        val isInr = currency.code == "INR" || currency.code == "JPY"
        return listOf(
            PlannedItem(
                title = "Car EMI",
                amountMinor = if (isInr) 14_500_00L else 320_00L,
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.CAR_EMI,
                paymentMethod = PaymentMethod.BANK,
                dayOfMonth = 5,
                note = "Auto-debit"
            ),
            PlannedItem(
                title = "Phone EMI",
                amountMinor = if (isInr) 3_500_00L else 60_00L,
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.OTHER_EMI,
                paymentMethod = PaymentMethod.CARD,
                dayOfMonth = 7,
                note = "No-cost EMI"
            ),
            PlannedItem(
                title = "Gold Savings",
                amountMinor = if (isInr) 5_000_00L else 120_00L,
                type = TransactionType.EXPENSE,
                category = ExpenseCategory.GOLD,
                paymentMethod = PaymentMethod.UPI,
                dayOfMonth = 10,
                note = "Monthly gold scheme"
            ),
            PlannedItem(
                title = "Nifty 50 Index SIP",
                amountMinor = if (isInr) 10_000_00L else 250_00L,
                type = TransactionType.INVESTMENT,
                category = ExpenseCategory.MUTUAL_FUNDS,
                paymentMethod = PaymentMethod.BANK,
                dayOfMonth = 15,
                note = "Monthly SIP"
            )
        )
    }

    fun sampleMonthlyBudget(currency: AppCurrency): Long =
        if (currency.code == "INR" || currency.code == "JPY") 45_000_00L else 1_800_00L

    fun sampleCategoryBudgets(currency: AppCurrency): Map<ExpenseCategory, Long> =
        if (currency.code == "INR" || currency.code == "JPY") {
            mapOf(
                ExpenseCategory.CAR_EMI to 15_000_00L,
                ExpenseCategory.GOLD to 5_000_00L,
                ExpenseCategory.FOOD to 6_000_00L,
                ExpenseCategory.GROCERIES to 5_000_00L,
                ExpenseCategory.BILLS to 4_500_00L
            )
        } else {
            mapOf(
                ExpenseCategory.CAR_EMI to 350_00L,
                ExpenseCategory.GOLD to 150_00L,
                ExpenseCategory.FOOD to 350_00L,
                ExpenseCategory.GROCERIES to 320_00L,
                ExpenseCategory.BILLS to 300_00L
            )
        }
}
