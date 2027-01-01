package com.example.expensetracker

import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.notifications.PaymentNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNotificationParserTest {

    @Test
    fun parse_phonePePaymentToMerchant() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.phonepe.app",
            notificationTitle = "Payment successful",
            notificationText = "Paid ₹250 to Swiggy via UPI"
        )
        assertNotNull(result)
        assertEquals(25000L, result!!.amountMinor)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Swiggy", result.title)
        assertEquals(ExpenseCategory.FOOD, result.category)
        assertEquals(PaymentMethod.UPI, result.paymentMethod)
        assertEquals("PhonePe", result.sourceAppLabel)
    }

    @Test
    fun parse_googlePayReceivedMoney() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.google.android.apps.nbu.paisa.user",
            notificationTitle = "Money received",
            notificationText = "You received Rs. 1,500.50 from Rahul"
        )
        assertNotNull(result)
        assertEquals(150050L, result!!.amountMinor)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Rahul", result.title)
    }

    @Test
    fun parse_ignoresOffersFailedAndUnsupportedApps() {
        assertNull(
            PaymentNotificationParser.parse(
                "com.phonepe.app",
                "Scratch card!",
                "Win ₹500 cashback up to 50%"
            )
        )
        assertNull(
            PaymentNotificationParser.parse(
                "com.google.android.apps.nbu.paisa.user",
                "Payment failed",
                "Paid ₹250 to Zomato failed"
            )
        )
        assertNull(
            PaymentNotificationParser.parse(
                "com.random.messaging",
                "Message",
                "Paid ₹500 to Shop"
            )
        )
    }
}
