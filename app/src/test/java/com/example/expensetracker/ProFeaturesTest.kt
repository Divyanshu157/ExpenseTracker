package com.example.expensetracker

import com.example.expensetracker.data.BackupManager
import com.example.expensetracker.data.BackupPayload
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
import com.example.expensetracker.security.SecurityHelper
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProFeaturesTest {

    @Test
    fun backupRoundTrip_preservesTransactionsPlansBudgetsAndSettings() {
        val state = ExpenseUiState(
            transactions = listOf(
                ExpenseTransaction(
                    id = 1,
                    title = "Car \"EMI\" Payment",
                    amountMinor = 1450000L,
                    type = TransactionType.EXPENSE,
                    category = ExpenseCategory.CAR_EMI,
                    paymentMethod = PaymentMethod.BANK,
                    timestampMillis = 1765521000000L,
                    note = "Line 1\nLine 2"
                ),
                ExpenseTransaction(
                    id = 2,
                    title = "Nifty 50 SIP",
                    amountMinor = 1000000L,
                    type = TransactionType.INVESTMENT,
                    category = ExpenseCategory.MUTUAL_FUNDS,
                    paymentMethod = PaymentMethod.BANK,
                    timestampMillis = 1765607400000L,
                    note = "Monthly SIP"
                )
            ),
            plannedItems = listOf(
                PlannedItem(
                    id = 1,
                    title = "Phone EMI",
                    amountMinor = 350000L,
                    type = TransactionType.EXPENSE,
                    category = ExpenseCategory.OTHER_EMI,
                    paymentMethod = PaymentMethod.CARD,
                    dayOfMonth = 7,
                    note = "No-cost EMI"
                )
            ),
            loans = listOf(
                LoanRecord(
                    id = 1,
                    borrowerName = "Rahul",
                    amountMinor = 2000000L,
                    lentDateMillis = 1765500000000L,
                    paymentMethod = PaymentMethod.UPI,
                    note = "Emergency help",
                    isPaidBack = false
                )
            ),
            monthlyBudgetMinor = 4500000L,
            categoryBudgetsMinor = mapOf(
                ExpenseCategory.CAR_EMI to 1500000L,
                ExpenseCategory.GOLD to 500000L
            ),
            currency = AppCurrency.fromCode("INR"),
            themeMode = AppThemeMode.DARK
        )

        val json = BackupManager.encodeToJson(state, nowMillis = 1766000000000L)
        val decoded = BackupManager.decodeFromJson(json)
        assertTrue(decoded.isSuccess)
        val payload = decoded.getOrThrow()

        assertEquals("INR", payload.currencyCode)
        assertEquals(AppThemeMode.DARK, payload.themeMode)
        assertEquals(4500000L, payload.monthlyBudgetMinor)
        assertEquals(2, payload.categoryBudgets.size)
        assertEquals(1500000L, payload.categoryBudgets[ExpenseCategory.CAR_EMI])
        assertEquals(2, payload.transactions.size)
        assertEquals("Car \"EMI\" Payment", payload.transactions[0].title)
        assertEquals("Line 1\nLine 2", payload.transactions[0].note)
        assertEquals(TransactionType.INVESTMENT, payload.transactions[1].type)
        assertEquals(1, payload.plannedItems.size)
        assertEquals(ExpenseCategory.OTHER_EMI, payload.plannedItems[0].category)
        assertEquals(7, payload.plannedItems[0].dayOfMonth)
        assertEquals(1, payload.loans.size)
        assertEquals("Rahul", payload.loans[0].borrowerName)
        assertEquals(2000000L, payload.loans[0].amountMinor)
        assertFalse(payload.loans[0].isPaidBack)
    }

    @Test
    fun monthlyBackup_exportsOnlySelectedMonthAndDecodesScope() {
        val novTs = Calendar.getInstance().apply { clear(); set(2026, 10, 15, 12, 0, 0) }.timeInMillis
        val decTs = Calendar.getInstance().apply { clear(); set(2026, 11, 12, 12, 0, 0) }.timeInMillis
        val state = ExpenseUiState(
            transactions = listOf(
                ExpenseTransaction(1, "Nov Groceries", 90000L, TransactionType.EXPENSE, ExpenseCategory.GROCERIES, PaymentMethod.UPI, novTs),
                ExpenseTransaction(2, "Dec Gold EMI", 500000L, TransactionType.EXPENSE, ExpenseCategory.GOLD_EMI, PaymentMethod.BANK, decTs)
            ),
            currency = AppCurrency.fromCode("INR")
        )

        val decKey = YearMonthKey(2026, 11)
        assertEquals("DailyLedger_2026-12", BackupManager.monthlyFileBaseName(decKey))
        assertEquals(2, BackupManager.availableMonths(state.transactions).size)

        val decJson = BackupManager.encodeMonthToJson(state, decKey)
        val payload = BackupManager.decodeFromJson(decJson).getOrThrow()
        assertEquals(BackupPayload.SCOPE_MONTH, payload.scope)
        assertEquals(decKey, payload.month)
        assertEquals(1, payload.transactions.size)
        assertEquals("Dec Gold EMI", payload.transactions[0].title)
    }

    @Test
    fun backupDecode_rejectsForeignOrCorruptJson() {
        assertTrue(BackupManager.decodeFromJson("{not valid json").isFailure)
        assertTrue(BackupManager.decodeFromJson("{\"app\": \"OtherApp\"}").isFailure)
    }

    @Test
    fun securityHelper_hashesAndVerifiesPinWithSalt() {
        val saltA = SecurityHelper.generateSaltHex()
        val saltB = SecurityHelper.generateSaltHex()
        assertNotEquals(saltA, saltB)

        val hash = SecurityHelper.hashPin("2580", saltA)
        assertNotEquals("2580", hash)
        assertTrue(SecurityHelper.verifyPin("2580", saltA, hash))
        assertFalse(SecurityHelper.verifyPin("0000", saltA, hash))
        assertFalse(SecurityHelper.verifyPin("2580", saltB, hash))
    }
}
