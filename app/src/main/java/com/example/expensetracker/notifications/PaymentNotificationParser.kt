package com.example.expensetracker.notifications

import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.TransactionType
import java.util.Locale
import kotlin.math.roundToLong

data class DetectedPayment(
    val amountMinor: Long,
    val type: TransactionType,
    val title: String,
    val category: ExpenseCategory,
    val paymentMethod: PaymentMethod,
    val sourceAppLabel: String,
    val rawSummary: String
)

object PaymentNotificationParser {

    val SUPPORTED_PAYMENT_PACKAGES: Map<String, String> = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.dreamplug.androidapp" to "CRED",
        "com.mobikwik_new" to "MobiKwik",
        "com.freecharge.android" to "Freecharge",
        "com.naviapp" to "Navi UPI",
        "indwin.c3.shareapp" to "Slice",
        "money.jupiter" to "Jupiter",
        "com.epifi.paisa" to "Fi Money",
        "com.csam.icici.bank.imobile" to "iMobile Pay",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.sbi.lotusintouch" to "YONO SBI",
        "com.axis.mobile" to "Axis Mobile"
    )

    private val IGNORE_KEYWORDS = listOf(
        "offer", "cashback up to", "scratch card", "reward", "reminder", "otp",
        "verification code", "failed", "declined", "cancelled", "canceled",
        "pending request", "collect request", "requested", "has requested",
        "win ₹", "flat ₹", "discount", "coupon", "voucher", "loan approved",
        "pre-approved", "apply now", "due tomorrow"
    )

    private val PAID_KEYWORDS = listOf(
        "paid", "sent", "debited", "spent", "transferred", "payment of",
        "payment successful", "you paid", "money sent", "auto-paid", "autopay",
        "withdrawn", "purchase of", "charged"
    )

    private val RECEIVED_KEYWORDS = listOf(
        "received", "credited", "deposited", "refund", "cashback received",
        "added to", "money received"
    )

    fun parse(
        packageName: String,
        notificationTitle: String,
        notificationText: String
    ): DetectedPayment? {
        val appLabel = SUPPORTED_PAYMENT_PACKAGES[packageName] ?: return null
        val combined = "$notificationTitle $notificationText".replace(Regex("\\s+"), " ").trim()
        if (combined.length < 6) return null

        val lower = combined.lowercase(Locale.US)
        if (IGNORE_KEYWORDS.any { lower.contains(it) }) return null

        val isReceived = RECEIVED_KEYWORDS.any { lower.contains(it) }
        val isPaid = PAID_KEYWORDS.any { lower.contains(it) }
        if (!isPaid && !isReceived) return null

        // Extract ₹ / Rs. / INR amount
        val amountMinor = extractCurrencyAmountMinor(combined) ?: return null
        if (amountMinor <= 0L) return null

        val type = if (isReceived && !isPaid) TransactionType.INCOME else TransactionType.EXPENSE
        val merchant = extractMerchantName(combined, type) ?: "$appLabel payment"
        val category = inferCategory(merchant, type)
        val paymentMethod = inferPaymentMethod(lower, appLabel)

        return DetectedPayment(
            amountMinor = amountMinor,
            type = type,
            title = merchant,
            category = category,
            paymentMethod = paymentMethod,
            sourceAppLabel = appLabel,
            rawSummary = combined.take(140)
        )
    }

    private fun extractCurrencyAmountMinor(text: String): Long? {
        // Matches: ₹250, ₹1,250.50, Rs. 450, Rs 1,200, INR 340.00
        val regex = Regex(
            "(?:₹|rs\\.?|inr)\\s*(\\d+(?:,\\d{2,3})*(?:\\.\\d{1,2})?)",
            RegexOption.IGNORE_CASE
        )
        val match = regex.find(text) ?: return null
        val cleaned = match.groupValues[1].replace(",", "")
        val parsed = cleaned.toDoubleOrNull() ?: return null
        if (!parsed.isFinite() || parsed <= 0.0) return null
        return (parsed * 100.0).roundToLong().takeIf { it > 0L }
    }

    private fun extractMerchantName(text: String, type: TransactionType): String? {
        val pattern = if (type == TransactionType.INCOME) {
            Regex("\\bfrom\\s+([A-Za-z0-9 &.'-]+)", RegexOption.IGNORE_CASE)
        } else {
            Regex("\\b(?:to|at)\\s+([A-Za-z0-9 &.'-]+)", RegexOption.IGNORE_CASE)
        }
        val raw = pattern.find(text)?.groupValues?.getOrNull(1)?.trim() ?: return null
        val trimmed = raw
            .replace(Regex("\\s+(?:via|using|on|from|through|for|successfully|upi|ref|txn|avbl|bal).*$", RegexOption.IGNORE_CASE), "")
            .trim()
            .trimEnd('.', ',', '-', ':')
        return trimmed.takeIf { it.length >= 2 }?.split(" ")?.take(4)?.joinToString(" ")
    }

    private fun inferCategory(merchant: String, type: TransactionType): ExpenseCategory {
        val lower = merchant.lowercase(Locale.US)
        if (type == TransactionType.INCOME) {
            return when {
                lower.contains("salary") -> ExpenseCategory.SALARY
                lower.contains("dividend") || lower.contains("interest") -> ExpenseCategory.INVESTMENT
                else -> ExpenseCategory.OTHER_INCOME
            }
        }
        return when {
            lower.containsAny("car emi", "auto loan", "car loan") -> ExpenseCategory.CAR_EMI
            lower.containsAny("gold emi", "gold loan") -> ExpenseCategory.GOLD_EMI
            lower.containsAny("emi", "loan", "bajaj finserv") -> ExpenseCategory.OTHER_EMI
            lower.containsAny("tanishq", "malabar", "kalyan", "caratlane", "gold", "jewel") -> ExpenseCategory.GOLD
            lower.containsAny("swiggy", "zomato", "restaurant", "food", "pizza", "burger", "domino", "kfc", "mcdonald") ->
                ExpenseCategory.FOOD
            lower.containsAny("starbucks", "coffee", "cafe", "tea", "chai", "third wave") ->
                ExpenseCategory.COFFEE
            lower.containsAny("blinkit", "zepto", "bigbasket", "dmart", "instamart", "grocer", "supermarket", "fresh") ->
                ExpenseCategory.GROCERIES
            lower.containsAny("uber", "ola", "rapido", "metro", "petrol", "hpcl", "iocl", "bpcl", "shell", "fuel", "irctc") ->
                ExpenseCategory.TRANSPORT
            lower.containsAny("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "reliance") ->
                ExpenseCategory.SHOPPING
            lower.containsAny("airtel", "jio", "vi ", "bescom", "electricity", "broadband", "act fiber", "bill") ->
                ExpenseCategory.BILLS
            lower.containsAny("apollo", "pharmeasy", "1mg", "hospital", "clinic", "medplus", "pharmacy") ->
                ExpenseCategory.HEALTH
            lower.containsAny("bookmyshow", "pvr", "inox", "netflix", "spotify", "hotstar") ->
                ExpenseCategory.ENTERTAINMENT
            else -> ExpenseCategory.OTHER
        }
    }

    private fun inferPaymentMethod(lower: String, appLabel: String): PaymentMethod {
        return when {
            lower.contains("credit card") || lower.contains("debit card") -> PaymentMethod.CARD
            appLabel.contains("Bank", ignoreCase = true) || appLabel == "iMobile Pay" || appLabel == "YONO SBI" ->
                if (lower.contains("upi")) PaymentMethod.UPI else PaymentMethod.BANK
            else -> PaymentMethod.UPI
        }
    }

    private fun String.containsAny(vararg tokens: String): Boolean =
        tokens.any { this.contains(it) }
}
