package com.example.expensetracker.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.example.expensetracker.MainActivity
import com.example.expensetracker.R
import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.defaultCurrency
import com.example.expensetracker.model.formatCurrency

object PaymentPromptNotifier {
    const val CHANNEL_ID = "payment_detect_prompt"
    const val ACTION_QUICK_ADD = "com.example.expensetracker.ACTION_QUICK_ADD_PAYMENT"
    const val ACTION_IGNORE = "com.example.expensetracker.ACTION_IGNORE_PAYMENT"

    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_AMOUNT_MINOR = "extra_amount_minor"
    const val EXTRA_TYPE = "extra_type"
    const val EXTRA_CATEGORY = "extra_category"
    const val EXTRA_PAYMENT_METHOD = "extra_payment_method"
    const val EXTRA_TIMESTAMP = "extra_timestamp"
    const val EXTRA_NOTE = "extra_note"
    const val EXTRA_OPEN_PREFILLED = "extra_open_prefilled"

    private const val PREFS_NAME = "expense_tracker_prefs"
    private const val KEY_CURRENCY_CODE = "currency_code"
    const val KEY_PAYMENT_DETECT_ENABLED = "payment_detect_enabled"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Payment detection prompts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Asks if you'd like to log detected PhonePe, GPay, Paytm, or bank payments"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun isNotificationAccessGranted(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val expected = ComponentName(context, PaymentNotificationListenerService::class.java)
            .flattenToString()
        return enabledListeners.split(":").any { it.equals(expected, ignoreCase = true) }
    }

    fun openNotificationAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun postPrompt(context: Context, payment: DetectedPayment, timestampMillis: Long) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_PAYMENT_DETECT_ENABLED, true)
        if (!enabled) return

        ensureChannel(context)
        val savedCode = prefs.getString(KEY_CURRENCY_CODE, null)
        val currency = if (savedCode != null) AppCurrency.fromCode(savedCode) else defaultCurrency()
        val formattedAmount = formatCurrency(payment.amountMinor, currency)
        val notifId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        val note = "Auto-detected from ${payment.sourceAppLabel}"

        // Tap notification -> open app directly into pre-filled AddEditSheet
        val reviewIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_PREFILLED, true)
            putExtra(EXTRA_NOTIF_ID, notifId)
            putExtra(EXTRA_TITLE, payment.title)
            putExtra(EXTRA_AMOUNT_MINOR, payment.amountMinor)
            putExtra(EXTRA_TYPE, payment.type.name)
            putExtra(EXTRA_CATEGORY, payment.category.name)
            putExtra(EXTRA_PAYMENT_METHOD, payment.paymentMethod.name)
            putExtra(EXTRA_TIMESTAMP, timestampMillis)
            putExtra(EXTRA_NOTE, note)
        }
        val reviewPending = PendingIntent.getActivity(
            context,
            notifId,
            reviewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action 1: Quick Add directly into SQLite
        val quickAddIntent = Intent(context, PaymentPromptActionReceiver::class.java).apply {
            action = ACTION_QUICK_ADD
            putExtra(EXTRA_NOTIF_ID, notifId)
            putExtra(EXTRA_TITLE, payment.title)
            putExtra(EXTRA_AMOUNT_MINOR, payment.amountMinor)
            putExtra(EXTRA_TYPE, payment.type.name)
            putExtra(EXTRA_CATEGORY, payment.category.name)
            putExtra(EXTRA_PAYMENT_METHOD, payment.paymentMethod.name)
            putExtra(EXTRA_TIMESTAMP, timestampMillis)
            putExtra(EXTRA_NOTE, note)
        }
        val quickAddPending = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            quickAddIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action 2: Ignore / dismiss
        val ignoreIntent = Intent(context, PaymentPromptActionReceiver::class.java).apply {
            action = ACTION_IGNORE
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        val ignorePending = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            ignoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val noun = if (payment.type.name == "INCOME") "income" else "expense"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_budget)
            .setContentTitle("Add $formattedAmount $noun?")
            .setContentText("${payment.sourceAppLabel} · ${payment.title}. Would you like to log this?")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${payment.sourceAppLabel} · ${payment.title} (${payment.category.label}). Would you like to add this $noun to Daily Ledger?")
            )
            .setContentIntent(reviewPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(R.drawable.ic_check, "Add expense", quickAddPending)
            .addAction(R.drawable.ic_close, "Ignore", ignorePending)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            nm.notify(notifId, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted on Android 13+
        }
    }
}

class PaymentNotificationListenerService : NotificationListenerService() {

    private var lastSignature: String = ""
    private var lastTimestamp: Long = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (!PaymentNotificationParser.SUPPORTED_PAYMENT_PACKAGES.containsKey(pkg)) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()

        val detected = PaymentNotificationParser.parse(pkg, title, text) ?: return

        val now = System.currentTimeMillis()
        val signature = "$pkg|${detected.amountMinor}|${detected.title}"
        if (signature == lastSignature && (now - lastTimestamp) < 120_000L) {
            return // deduplicate duplicate alerts within 2 minutes
        }
        lastSignature = signature
        lastTimestamp = now

        PaymentPromptNotifier.postPrompt(
            context = applicationContext,
            payment = detected,
            timestampMillis = sbn.postTime.takeIf { it > 0L } ?: now
        )
    }
}
