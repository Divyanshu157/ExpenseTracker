package com.example.expensetracker.notifications

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.example.expensetracker.data.ExpenseDatabaseHelper
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.TransactionType

class PaymentPromptActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(PaymentPromptNotifier.EXTRA_NOTIF_ID, -1)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (notifId != -1) {
            nm.cancel(notifId)
        }

        if (intent.action == PaymentPromptNotifier.ACTION_QUICK_ADD) {
            val amountMinor = intent.getLongExtra(PaymentPromptNotifier.EXTRA_AMOUNT_MINOR, 0L)
            if (amountMinor <= 0L) return

            val txType = TransactionType.fromName(intent.getStringExtra(PaymentPromptNotifier.EXTRA_TYPE))
            val tx = ExpenseTransaction(
                title = intent.getStringExtra(PaymentPromptNotifier.EXTRA_TITLE).orEmpty().ifBlank { "Payment" },
                amountMinor = amountMinor,
                type = txType,
                category = ExpenseCategory.fromName(intent.getStringExtra(PaymentPromptNotifier.EXTRA_CATEGORY), txType),
                paymentMethod = PaymentMethod.fromName(intent.getStringExtra(PaymentPromptNotifier.EXTRA_PAYMENT_METHOD)),
                timestampMillis = intent.getLongExtra(PaymentPromptNotifier.EXTRA_TIMESTAMP, System.currentTimeMillis()),
                note = intent.getStringExtra(PaymentPromptNotifier.EXTRA_NOTE).orEmpty()
            )
            val dbHelper = ExpenseDatabaseHelper(context.applicationContext)
            dbHelper.insertTransaction(tx)
            Toast.makeText(context, "Saved ${tx.title} to Daily Ledger", Toast.LENGTH_SHORT).show()
        }
    }
}
