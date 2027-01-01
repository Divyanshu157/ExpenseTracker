package com.example.expensetracker.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.AppThemeMode
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.LoanRecord
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.defaultCurrency
import com.example.expensetracker.model.plannedTimestampForMonth
import com.example.expensetracker.notifications.DailyReminderScheduler
import com.example.expensetracker.notifications.PaymentPromptNotifier
import com.example.expensetracker.security.SecurityHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors

class ExpenseRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dbHelper = ExpenseDatabaseHelper(appContext)
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val initialCurrency = run {
        val savedCode = prefs.getString(KEY_CURRENCY_CODE, null)
        if (savedCode != null) AppCurrency.fromCode(savedCode) else defaultCurrency()
    }
    private val initialBudget = prefs.getLong(KEY_MONTHLY_BUDGET_MINOR, 0L)
    private val initialTheme = AppThemeMode.fromName(prefs.getString(KEY_THEME_MODE, null))
    private val initialPinEnabled = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
    private val initialReminderEnabled = prefs.getBoolean(KEY_DAILY_REMINDER, false)
    private val initialPaymentDetectEnabled = prefs.getBoolean(PaymentPromptNotifier.KEY_PAYMENT_DETECT_ENABLED, true) &&
        PaymentPromptNotifier.isNotificationAccessGranted(appContext)
    private val initialBackupFolderLabel = prefs.getString(KEY_BACKUP_FOLDER_LABEL, null)
    private val initialAutoMonthlyBackup = prefs.getBoolean(KEY_AUTO_MONTHLY_BACKUP, false) &&
        !prefs.getString(KEY_BACKUP_TREE_URI, null).isNullOrBlank()

    private val _uiState = MutableStateFlow(
        ExpenseUiState(
            currency = initialCurrency,
            monthlyBudgetMinor = initialBudget,
            themeMode = initialTheme,
            carryMonths = prefs.getStringSet("carry_months", null).orEmpty().toSet(),
            biometricEnabled = initialPinEnabled && prefs.getBoolean("biometric", false),
            isPinLockEnabled = initialPinEnabled,
            isDailyReminderEnabled = initialReminderEnabled,
            isPaymentDetectEnabled = initialPaymentDetectEnabled,
            backupFolderLabel = initialBackupFolderLabel,
            isAutoMonthlyBackupEnabled = initialAutoMonthlyBackup
        )
    )
    val uiState: StateFlow<ExpenseUiState> = _uiState.asStateFlow()

    init {
        refreshFromDisk()
    }

    fun refreshFromDisk() {
        ioExecutor.execute {
            val txs = dbHelper.getAllTransactions()
            val plans = dbHelper.getAllPlannedItems()
            val loans = dbHelper.getAllLoans()
            val catBudgets = dbHelper.getCategoryBudgets()
            val detectActive = prefs.getBoolean(PaymentPromptNotifier.KEY_PAYMENT_DETECT_ENABLED, true) &&
                PaymentPromptNotifier.isNotificationAccessGranted(appContext)
            _uiState.update {
                it.copy(
                    transactions = txs,
                    plannedItems = plans,
                    loans = loans,
                    categoryBudgetsMinor = catBudgets,
                    isPaymentDetectEnabled = detectActive,
                    hasDemoData = dbHelper.hasDemoRows() || prefs.getBoolean(KEY_DEMO_BUDGET, false),
                    isLoaded = true
                )
            }
        }
    }

    fun selectMonth(month: YearMonthKey) {
        _uiState.update { it.copy(selectedMonth = month) }
    }

    fun saveTransaction(tx: ExpenseTransaction, onSaved: ((ExpenseTransaction) -> Unit)? = null) {
        ioExecutor.execute {
            val savedTx = if (tx.id <= 0L) {
                val id = dbHelper.insertTransaction(tx)
                tx.copy(id = id)
            } else {
                dbHelper.updateTransaction(tx)
                tx
            }
            val all = dbHelper.getAllTransactions()
            _uiState.update { it.copy(transactions = all) }
            autoBackupMonthIfEnabled(savedTx.timestampMillis)
            onSaved?.invoke(savedTx)
        }
    }

    fun deleteTransaction(tx: ExpenseTransaction, onDeleted: (() -> Unit)? = null) {
        ioExecutor.execute {
            dbHelper.deleteTransaction(tx.id)
            val all = dbHelper.getAllTransactions()
            _uiState.update { it.copy(transactions = all) }
            autoBackupMonthIfEnabled(tx.timestampMillis)
            onDeleted?.invoke()
        }
    }

    fun savePlannedItem(item: PlannedItem, onSaved: ((PlannedItem) -> Unit)? = null) {
        ioExecutor.execute {
            val saved = if (item.id <= 0L) {
                val id = dbHelper.insertPlannedItem(item)
                item.copy(id = id)
            } else {
                dbHelper.updatePlannedItem(item)
                item
            }
            val plans = dbHelper.getAllPlannedItems()
            _uiState.update { it.copy(plannedItems = plans) }
            onSaved?.invoke(saved)
        }
    }

    fun deletePlannedItem(item: PlannedItem, onDeleted: (() -> Unit)? = null) {
        ioExecutor.execute {
            dbHelper.deletePlannedItem(item.id)
            val plans = dbHelper.getAllPlannedItems()
            _uiState.update { it.copy(plannedItems = plans) }
            onDeleted?.invoke()
        }
    }

    fun saveLoan(loan: LoanRecord, onSaved: ((LoanRecord) -> Unit)? = null) {
        ioExecutor.execute {
            val saved = if (loan.id <= 0L) {
                val id = dbHelper.insertLoan(loan)
                loan.copy(id = id)
            } else {
                dbHelper.updateLoan(loan)
                loan
            }
            val loans = dbHelper.getAllLoans()
            _uiState.update { it.copy(loans = loans) }
            onSaved?.invoke(saved)
        }
    }

    fun setLoanPaidBack(loan: LoanRecord, paidBack: Boolean, onUpdated: (() -> Unit)? = null) {
        val updated = loan.copy(
            isPaidBack = paidBack,
            paidBackDateMillis = if (paidBack) System.currentTimeMillis() else null
        )
        saveLoan(updated) { onUpdated?.invoke() }
    }

    fun deleteLoan(loan: LoanRecord, onDeleted: (() -> Unit)? = null) {
        ioExecutor.execute {
            dbHelper.deleteLoan(loan.id)
            val loans = dbHelper.getAllLoans()
            _uiState.update { it.copy(loans = loans) }
            onDeleted?.invoke()
        }
    }

    fun setPaymentDetectEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(PaymentPromptNotifier.KEY_PAYMENT_DETECT_ENABLED, enabled).apply()
        val active = enabled && PaymentPromptNotifier.isNotificationAccessGranted(appContext)
        _uiState.update { it.copy(isPaymentDetectEnabled = active) }
    }

    fun logPlannedItemForMonth(
        item: PlannedItem,
        month: YearMonthKey,
        onLogged: ((ExpenseTransaction) -> Unit)? = null
    ) {
        val tx = ExpenseTransaction(
            title = item.title,
            amountMinor = item.amountMinor,
            type = item.type,
            category = item.category,
            paymentMethod = item.paymentMethod,
            timestampMillis = plannedTimestampForMonth(month, item.dayOfMonth),
            note = item.note
        )
        saveTransaction(tx, onLogged)
    }

    @Synchronized
    fun setMonthlyBudget(budgetMinor: Long) {
        val sanitized = budgetMinor.coerceAtLeast(0L)
        prefs.edit().remove(KEY_DEMO_BUDGET).putLong(KEY_MONTHLY_BUDGET_MINOR, sanitized).apply()
        _uiState.update { it.copy(monthlyBudgetMinor = sanitized) }
    }

    fun setCategoryBudget(category: ExpenseCategory, budgetMinor: Long) {
        val sanitized = budgetMinor.coerceAtLeast(0L)
        ioExecutor.execute {
            dbHelper.setCategoryBudget(category, sanitized)
            val updated = dbHelper.getCategoryBudgets()
            _uiState.update { it.copy(categoryBudgetsMinor = updated) }
        }
    }

    fun setCurrency(currency: AppCurrency) {
        prefs.edit().putString(KEY_CURRENCY_CODE, currency.code).apply()
        _uiState.update { it.copy(currency = currency) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun enablePinLock(pin: String) {
        val salt = SecurityHelper.generateSaltHex()
        val hash = SecurityHelper.hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .apply()
        _uiState.update { it.copy(isPinLockEnabled = true) }
    }

    fun setCarryMonth(key: String, enabled: Boolean) {
        val months = uiState.value.carryMonths
        val updated = if (enabled) months + key else months - key
        prefs.edit().putStringSet("carry_months", updated).apply()
        _uiState.update { it.copy(carryMonths = updated) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        if (!uiState.value.isPinLockEnabled) return
        prefs.edit().putBoolean("biometric", enabled).apply()
        _uiState.update { it.copy(biometricEnabled = enabled) }
    }

    fun disablePinLock() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .remove("biometric")
            .apply()
        _uiState.update { it.copy(isPinLockEnabled = false, biometricEnabled = false) }
    }

    fun verifyPin(candidatePin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val hash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return SecurityHelper.verifyPin(candidatePin, salt, hash)
    }

    fun setDailyReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DAILY_REMINDER, enabled).apply()
        if (enabled) {
            DailyReminderScheduler.scheduleDailyReminder(appContext, hourOfDay = 21, minute = 0)
        } else {
            DailyReminderScheduler.cancelDailyReminder(appContext)
        }
        _uiState.update { it.copy(isDailyReminderEnabled = enabled) }
    }

    fun setBackupFolder(treeUri: Uri, onComplete: (Result<MonthlyBackupWriter.WriteSummary>) -> Unit) {
        val label = MonthlyBackupWriter.extractFolderLabel(treeUri)
        prefs.edit()
            .putString(KEY_BACKUP_TREE_URI, treeUri.toString())
            .putString(KEY_BACKUP_FOLDER_LABEL, label)
            .putBoolean(KEY_AUTO_MONTHLY_BACKUP, true)
            .apply()
        _uiState.update {
            it.copy(
                backupFolderLabel = label,
                isAutoMonthlyBackupEnabled = true
            )
        }
        saveAllMonthlyBackupsNow(onComplete)
    }

    fun setAutoMonthlyBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_MONTHLY_BACKUP, enabled).apply()
        _uiState.update { it.copy(isAutoMonthlyBackupEnabled = enabled) }
    }

    fun hasBackupFolder(): Boolean = !prefs.getString(KEY_BACKUP_TREE_URI, null).isNullOrBlank()

    fun saveAllMonthlyBackupsNow(onComplete: (Result<MonthlyBackupWriter.WriteSummary>) -> Unit) {
        val uriString = prefs.getString(KEY_BACKUP_TREE_URI, null)
        if (uriString.isNullOrBlank()) {
            onComplete(Result.failure(IllegalStateException("Pick a backup folder first.")))
            return
        }
        ioExecutor.execute {
            val result = MonthlyBackupWriter.writeAllMonths(
                context = appContext,
                treeUri = Uri.parse(uriString),
                state = _uiState.value
            )
            onComplete(result)
        }
    }

    private fun autoBackupMonthIfEnabled(timestampMillis: Long) {
        if (!prefs.getBoolean(KEY_AUTO_MONTHLY_BACKUP, false)) return
        val uriString = prefs.getString(KEY_BACKUP_TREE_URI, null) ?: return
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val month = YearMonthKey(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH))
        runCatching {
            MonthlyBackupWriter.writeSingleMonth(
                context = appContext,
                treeUri = Uri.parse(uriString),
                state = _uiState.value,
                month = month
            )
        }
    }

    fun restoreFromBackupFolder(
        treeUri: Uri,
        onComplete: (Result<BackupPayload>) -> Unit
    ) {
        ioExecutor.execute {
            val result = MonthlyBackupWriter.readAllBackupsFromFolder(appContext, treeUri)
            result.onSuccess { payload ->
                applyFullRestore(payload)
            }
            onComplete(result)
        }
    }

    private fun applyFullRestore(payload: BackupPayload) {
        dbHelper.replaceAllData(
            transactions = payload.transactions,
            plannedItems = payload.plannedItems,
            categoryBudgets = payload.categoryBudgets,
            loans = payload.loans
        )
        val currency = AppCurrency.fromCode(payload.currencyCode)
        prefs.edit()
            .putString(KEY_CURRENCY_CODE, currency.code)
            .putString(KEY_THEME_MODE, payload.themeMode.name)
            .remove(KEY_DEMO_BUDGET).putLong(KEY_MONTHLY_BUDGET_MINOR, payload.monthlyBudgetMinor)
            .apply()

        val all = dbHelper.getAllTransactions()
        val plans = dbHelper.getAllPlannedItems()
        val loans = dbHelper.getAllLoans()
        val catBudgets = dbHelper.getCategoryBudgets()
        _uiState.update {
            it.copy(
                transactions = all,
                plannedItems = plans,
                loans = loans,
                categoryBudgetsMinor = catBudgets,
                currency = currency,
                themeMode = payload.themeMode,
                hasDemoData = dbHelper.hasDemoRows(),
                monthlyBudgetMinor = payload.monthlyBudgetMinor
            )
        }
    }

    fun createBackupJson(): String = BackupManager.encodeToJson(_uiState.value)

    fun restoreFromBackupJson(rawJson: String, onComplete: (Result<BackupPayload>) -> Unit) {
        ioExecutor.execute {
            val result = BackupManager.decodeFromJson(rawJson)
            result.onSuccess { payload ->
                if (payload.scope == BackupPayload.SCOPE_MONTH && payload.month != null) {
                    dbHelper.replaceMonthTransactions(payload.month, payload.transactions)
                    val currency = AppCurrency.fromCode(payload.currencyCode)
                    prefs.edit()
                        .putString(KEY_CURRENCY_CODE, currency.code)
                        .putString(KEY_THEME_MODE, payload.themeMode.name)
                        .remove(KEY_DEMO_BUDGET).putLong(KEY_MONTHLY_BUDGET_MINOR, payload.monthlyBudgetMinor)
                        .apply()

                    val all = dbHelper.getAllTransactions()
                    val plans = dbHelper.getAllPlannedItems()
                    val loans = dbHelper.getAllLoans()
                    val catBudgets = dbHelper.getCategoryBudgets()
                    _uiState.update {
                        it.copy(
                            transactions = all,
                            plannedItems = plans,
                            loans = loans,
                            categoryBudgetsMinor = catBudgets,
                            currency = currency,
                            themeMode = payload.themeMode,
                            hasDemoData = dbHelper.hasDemoRows(),
                            monthlyBudgetMinor = payload.monthlyBudgetMinor
                        )
                    }
                } else {
                    applyFullRestore(payload)
                }
            }
            onComplete(result)
        }
    }

    fun loadSampleData(onComplete: (Boolean) -> Unit) {
        ioExecutor.execute {
            val state = uiState.value
            val loaded = state.canLoadDemo && dbHelper.loadDemoIfEmpty(state.currency)
            if (loaded) {
                synchronized(this) {
                    if (uiState.value.monthlyBudgetMinor == 0L) {
                        val budget = SampleDataProvider.sampleMonthlyBudget(state.currency)
                        prefs.edit().putLong(KEY_MONTHLY_BUDGET_MINOR, budget)
                            .putBoolean(KEY_DEMO_BUDGET, true).apply()
                        _uiState.update { it.copy(monthlyBudgetMinor = budget) }
                    }
                }
                refreshFromDisk()
            }
            onComplete(loaded)
        }
    }

    fun undoSampleData(onDone: () -> Unit) {
        ioExecutor.execute {
            dbHelper.undoDemo()
            synchronized(this) {
                if (prefs.getBoolean(KEY_DEMO_BUDGET, false)) setMonthlyBudget(0L)
            }
            refreshFromDisk()
            onDone()
        }
    }

    fun clearAllData() {
        ioExecutor.execute {
            dbHelper.clearAllTransactions()
            _uiState.update { it.copy(transactions = emptyList()) }
        }
    }

    fun resetAllData(onDone: (() -> Unit)? = null) {
        ioExecutor.execute {
            dbHelper.resetAllData()
            prefs.edit().remove(KEY_DEMO_BUDGET).remove(KEY_MONTHLY_BUDGET_MINOR).apply()
            _uiState.update {
                it.copy(
                    transactions = emptyList(),
                    plannedItems = emptyList(),
                    categoryBudgetsMinor = emptyMap(),
                    loans = emptyList(),
                    hasDemoData = false,
                    monthlyBudgetMinor = 0L
                )
            }
            onDone?.invoke()
        }
    }

    companion object {
        private const val KEY_DEMO_BUDGET = "demo_budget"
        private const val PREFS_NAME = "expense_tracker_prefs"
        private const val KEY_CURRENCY_CODE = "currency_code"
        private const val KEY_MONTHLY_BUDGET_MINOR = "monthly_budget_minor"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_DAILY_REMINDER = "daily_reminder_enabled"
        private const val KEY_BACKUP_TREE_URI = "backup_tree_uri"
        private const val KEY_BACKUP_FOLDER_LABEL = "backup_folder_label"
        private const val KEY_AUTO_MONTHLY_BACKUP = "auto_monthly_backup"
    }
}
