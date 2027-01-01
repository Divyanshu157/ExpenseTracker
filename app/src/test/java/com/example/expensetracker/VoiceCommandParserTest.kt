package com.example.expensetracker

import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.voice.VoiceCommand
import com.example.expensetracker.voice.VoiceCommandParser
import com.example.expensetracker.voice.VoiceQueryScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VoiceCommandParserTest {

    private fun ts(year: Int, monthZero: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZero, day, hour, 0, 0)
        }.timeInMillis
    }

    @Test
    fun parseQuery_expensesOf12December() {
        val now = ts(2026, 11, 27, 14)
        val cmd = VoiceCommandParser.parse("get me expenses of 12 december", now)
        assertTrue(cmd is VoiceCommand.QueryTransactions)
        val q = cmd as VoiceCommand.QueryTransactions
        assertEquals(TransactionType.EXPENSE, q.filterType)
        assertEquals(VoiceQueryScope.Day(2026, 11, 12), q.scope)

        val txs = listOf(
            ExpenseTransaction(1, "Lunch", 35000L, TransactionType.EXPENSE, ExpenseCategory.FOOD, PaymentMethod.UPI, ts(2026, 11, 12, 13)),
            ExpenseTransaction(2, "Gold", 500000L, TransactionType.EXPENSE, ExpenseCategory.GOLD, PaymentMethod.UPI, ts(2026, 11, 12, 17)),
            ExpenseTransaction(3, "Coffee", 18000L, TransactionType.EXPENSE, ExpenseCategory.COFFEE, PaymentMethod.UPI, ts(2026, 11, 13, 9))
        )
        val result = VoiceCommandParser.executeQuery(q, txs, AppCurrency.fromCode("INR"))
        assertEquals(535000L, result.totalMinor)
        assertEquals(2, result.matchedTransactions.size)
        assertTrue(result.spokenSummary.contains("₹5,350"))
    }

    @Test
    fun parseAdd_handlesExpensesEmisGoldInvestmentsAndIncome() {
        val now = ts(2026, 11, 27, 14)

        val lunch = VoiceCommandParser.parse("add 250 lunch via cash", now) as VoiceCommand.AddTransaction
        assertEquals(25000L, lunch.transaction.amountMinor)
        assertEquals(TransactionType.EXPENSE, lunch.transaction.type)
        assertEquals(ExpenseCategory.FOOD, lunch.transaction.category)
        assertEquals(PaymentMethod.CASH, lunch.transaction.paymentMethod)

        val carEmi = VoiceCommandParser.parse("car emi 14500", now) as VoiceCommand.AddTransaction
        assertEquals(1450000L, carEmi.transaction.amountMinor)
        assertEquals(ExpenseCategory.CAR_EMI, carEmi.transaction.category)

        val goldEmi = VoiceCommandParser.parse("gold emi 5000", now) as VoiceCommand.AddTransaction
        assertEquals(500000L, goldEmi.transaction.amountMinor)
        assertEquals(ExpenseCategory.GOLD_EMI, goldEmi.transaction.category)

        val otherEmi = VoiceCommandParser.parse("paid phone emi 3500 by card", now) as VoiceCommand.AddTransaction
        assertEquals(350000L, otherEmi.transaction.amountMinor)
        assertEquals(ExpenseCategory.OTHER_EMI, otherEmi.transaction.category)
        assertEquals(PaymentMethod.CARD, otherEmi.transaction.paymentMethod)

        val invest = VoiceCommandParser.parse("invest 10k in mutual funds", now) as VoiceCommand.AddTransaction
        assertEquals(1000000L, invest.transaction.amountMinor)
        assertEquals(TransactionType.INVESTMENT, invest.transaction.type)
        assertEquals(ExpenseCategory.MUTUAL_FUNDS, invest.transaction.category)

        val income = VoiceCommandParser.parse("received salary 85000", now) as VoiceCommand.AddTransaction
        assertEquals(8500000L, income.transaction.amountMinor)
        assertEquals(TransactionType.INCOME, income.transaction.type)
        assertEquals(ExpenseCategory.SALARY, income.transaction.category)
    }

    @Test
    fun parseAdd_extractsDateWithoutConfusingWithAmount() {
        val now = ts(2026, 11, 27, 14)
        val cmd = VoiceCommandParser.parse("spent 1200 dinner on 12 december", now) as VoiceCommand.AddTransaction
        assertEquals(120000L, cmd.transaction.amountMinor)
        val cal = Calendar.getInstance().apply { timeInMillis = cmd.transaction.timestampMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(11, cal.get(Calendar.MONTH))
        assertEquals(12, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun parseQuery_handlesInvestmentsAndCategoryFilters() {
        val now = ts(2026, 11, 27, 14)
        val investQuery = VoiceCommandParser.parse("this year investments", now) as VoiceCommand.QueryTransactions
        assertEquals(TransactionType.INVESTMENT, investQuery.filterType)
        assertEquals(VoiceQueryScope.Year(2026), investQuery.scope)

        val goldQuery = VoiceCommandParser.parse("how much did i spend on gold this month", now) as VoiceCommand.QueryTransactions
        assertEquals(ExpenseCategory.GOLD, goldQuery.category)
        assertEquals(VoiceQueryScope.Month(2026, 11), goldQuery.scope)
    }
}
