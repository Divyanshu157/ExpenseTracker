package com.example.expensetracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.expensetracker.data.ExpenseRepository
import com.example.expensetracker.model.AppThemeMode
import com.example.expensetracker.model.ExpenseCategory
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.LoanRecord
import com.example.expensetracker.model.MainTab
import com.example.expensetracker.model.PaymentMethod
import com.example.expensetracker.model.PlannedItem
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.buildCsvExport
import com.example.expensetracker.notifications.PaymentPromptNotifier
import com.example.expensetracker.ui.components.AddEditLoanSheet
import com.example.expensetracker.ui.components.AddEditTransactionSheet
import com.example.expensetracker.ui.components.PlannedItemSheet
import com.example.expensetracker.ui.components.VoiceAssistantSheet
import com.example.expensetracker.ui.screens.BudgetScreen
import com.example.expensetracker.ui.screens.HistoryScreen
import com.example.expensetracker.ui.screens.HomeScreen
import com.example.expensetracker.ui.screens.InsightsScreen
import com.example.expensetracker.ui.screens.LoansScreen
import com.example.expensetracker.ui.screens.PinLockScreen
import com.example.expensetracker.ui.screens.PinScreenMode
import com.example.expensetracker.ui.theme.ExpenseTrackerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : FragmentActivity() {
    private val pendingPrefilledTx = MutableStateFlow<ExpenseTransaction?>(null)
    private lateinit var repository: ExpenseRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = ExpenseRepository(applicationContext)
        handleIncomingIntent(intent)

        setContent {
            val uiState by repository.uiState.collectAsState()
            val prefilled by pendingPrefilledTx.collectAsState()
            val darkTheme = when (uiState.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            ExpenseTrackerTheme(darkTheme = darkTheme) {
                ExpenseTrackerRoot(
                    repository = repository,
                    prefilledTransaction = prefilled,
                    onConsumePrefilled = { pendingPrefilledTx.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PaymentPromptNotifier.EXTRA_OPEN_PREFILLED, false) == true) {
            val amountMinor = intent.getLongExtra(PaymentPromptNotifier.EXTRA_AMOUNT_MINOR, 0L)
            if (amountMinor > 0L) {
                val txType = TransactionType.fromName(intent.getStringExtra(PaymentPromptNotifier.EXTRA_TYPE))
                pendingPrefilledTx.value = ExpenseTransaction(
                    id = 0L,
                    title = intent.getStringExtra(PaymentPromptNotifier.EXTRA_TITLE).orEmpty().ifBlank { "Payment" },
                    amountMinor = amountMinor,
                    type = txType,
                    category = ExpenseCategory.fromName(
                        intent.getStringExtra(PaymentPromptNotifier.EXTRA_CATEGORY),
                        txType
                    ),
                    paymentMethod = PaymentMethod.fromName(
                        intent.getStringExtra(PaymentPromptNotifier.EXTRA_PAYMENT_METHOD)
                    ),
                    timestampMillis = intent.getLongExtra(
                        PaymentPromptNotifier.EXTRA_TIMESTAMP,
                        System.currentTimeMillis()
                    ),
                    note = intent.getStringExtra(PaymentPromptNotifier.EXTRA_NOTE).orEmpty()
                )
            }
            intent.removeExtra(PaymentPromptNotifier.EXTRA_OPEN_PREFILLED)
        }
    }
}

private data class SheetRequest(
    val existing: ExpenseTransaction? = null,
    val initialCategory: ExpenseCategory? = null,
    val initialType: TransactionType = TransactionType.EXPENSE
)

private data class PlanSheetRequest(
    val existing: PlannedItem? = null,
    val initialCategory: ExpenseCategory = ExpenseCategory.CAR_EMI,
    val initialType: TransactionType = TransactionType.EXPENSE,
    val initialTitle: String = ""
)

private data class LoanSheetRequest(
    val existing: LoanRecord? = null
)

@Composable
private fun ExpenseTrackerRoot(
    repository: ExpenseRepository,
    prefilledTransaction: ExpenseTransaction?,
    onConsumePrefilled: () -> Unit
) {
    val uiState by repository.uiState.collectAsState()
    var isUnlocked by remember { mutableStateOf(!uiState.isPinLockEnabled) }
    var isSettingUpPin by remember { mutableStateOf(false) }

    when {
        uiState.isPinLockEnabled && !isUnlocked -> {
            PinLockScreen(
                mode = PinScreenMode.UNLOCK,
                biometricEnabled = uiState.biometricEnabled,
                onAuthenticated = { isUnlocked = true },
                onVerifyPin = { pin ->
                    val ok = repository.verifyPin(pin)
                    if (ok) isUnlocked = true
                    ok
                },
                onPinSet = {}
            )
        }
        isSettingUpPin -> {
            PinLockScreen(
                mode = PinScreenMode.SETUP,
                onVerifyPin = { true },
                onPinSet = { newPin ->
                    repository.enablePinLock(newPin)
                    isUnlocked = true
                    isSettingUpPin = false
                },
                onCancel = { isSettingUpPin = false }
            )
        }
        else -> {
            ExpenseTrackerApp(
                repository = repository,
                prefilledTransaction = prefilledTransaction,
                onConsumePrefilled = onConsumePrefilled,
                onOpenPinSetup = { isSettingUpPin = true }
            )
        }
    }
}

@Composable
private fun ExpenseTrackerApp(
    repository: ExpenseRepository,
    prefilledTransaction: ExpenseTransaction?,
    onConsumePrefilled: () -> Unit,
    onOpenPinSetup: () -> Unit
) {
    val uiState by repository.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun undoDemo() {
        repository.undoSampleData {
            scope.launch { snackbarHostState.showSnackbar("Demo data removed") }
        }
    }

    fun loadDemo() {
        repository.loadSampleData { loaded ->
            scope.launch {
                if (loaded) {
                    val result = snackbarHostState.showSnackbar(
                        "Demo entries loaded", actionLabel = "Undo",
                        duration = androidx.compose.material3.SnackbarDuration.Short
                    )
                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) undoDemo()
                } else {
                    snackbarHostState.showSnackbar("Demo entries require an empty ledger")
                }
            }
        }
    }

    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var sheetRequest by remember { mutableStateOf<SheetRequest?>(null) }
    var planSheetRequest by remember { mutableStateOf<PlanSheetRequest?>(null) }
    var loanSheetRequest by remember { mutableStateOf<LoanSheetRequest?>(null) }
    var showVoiceSheet by remember { mutableStateOf(false) }

    // Refresh SQLite & notification-access state whenever returning from Settings or notification action
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                repository.refreshFromDisk()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Open AddEditSheet pre-filled when user taps a detected payment notification
    LaunchedEffect(prefilledTransaction) {
        if (prefilledTransaction != null) {
            sheetRequest = SheetRequest(existing = prefilledTransaction)
            onConsumePrefilled()
        }
    }

    // Folder picker for monthly-wise backups (DailyLedger_YYYY-MM.json + .csv in File Manager)
    val backupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            repository.setBackupFolder(treeUri) { result ->
                scope.launch {
                    result.onSuccess { summary ->
                        snackbarHostState.showSnackbar(
                            "Saved ${summary.fileCount} files (${summary.monthsWritten} months) to ${summary.folderLabel}"
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar("Monthly backup failed: ${err.message ?: "unknown error"}")
                    }
                }
            }
        }
    }

    // Offline JSON backup via Storage Access Framework (zero storage permission)
    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = repository.createBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
            }.onSuccess {
                scope.launch {
                    snackbarHostState.showSnackbar("Backup saved successfully")
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar("Backup failed: ${err.message ?: "unknown error"}")
                }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Unable to read backup file.")
            }.onSuccess { rawJson ->
                repository.restoreFromBackupJson(rawJson) { result ->
                    scope.launch {
                        result.onSuccess { payload ->
                            snackbarHostState.showSnackbar(
                                "Restored ${payload.transactions.size} entries, ${payload.plannedItems.size} plans & ${payload.loans.size} loans"
                            )
                        }.onFailure { err ->
                            snackbarHostState.showSnackbar("Restore failed: ${err.message ?: "invalid file"}")
                        }
                    }
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar("Could not open file: ${err.message ?: "unknown error"}")
                }
            }
        }
    }

    val restoreFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            repository.restoreFromBackupFolder(treeUri) { result ->
                scope.launch {
                    result.onSuccess { payload ->
                        snackbarHostState.showSnackbar(
                            "Restored ${payload.transactions.size} entries, ${payload.plannedItems.size} plans & ${payload.loans.size} loans"
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar("Folder restore failed: ${err.message ?: "no backup files found"}")
                    }
                }
            }
        }
    }

    val shareFullBackupFile: () -> Unit = {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val dir = File(context.cacheDir, "backups").apply { mkdirs() }
            val file = File(dir, "daily-ledger-backup-$stamp.json")
            file.writeText(repository.createBackupJson(), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Daily Ledger Backup ($stamp)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Send backup to new phone"))
        }.onFailure { err ->
            scope.launch {
                snackbarHostState.showSnackbar("Could not share backup: ${err.message ?: "error"}")
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            repository.setDailyReminderEnabled(true)
            scope.launch {
                snackbarHostState.showSnackbar("Daily reminder set for 9:00 PM")
            }
        } else {
            repository.setDailyReminderEnabled(false)
            scope.launch {
                snackbarHostState.showSnackbar("Notification permission denied")
            }
        }
    }

    val paymentNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            repository.setPaymentDetectEnabled(true)
            if (!PaymentPromptNotifier.isNotificationAccessGranted(context)) {
                PaymentPromptNotifier.openNotificationAccessSettings(context)
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Notification permission needed to prompt detected payments")
            }
        }
    }

    val shiftYear: (Int) -> Unit = { delta ->
        repository.selectMonth(
            YearMonthKey(
                uiState.selectedMonth.year + delta,
                uiState.selectedMonth.monthZeroBased
            )
        )
    }

    val logPlannedItem: (PlannedItem) -> Unit = { plan ->
        repository.logPlannedItemForMonth(plan, uiState.selectedMonth) { savedTx ->
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Logged ${savedTx.title}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    repository.deleteTransaction(savedTx)
                }
            }
        }
    }

    val markLoanPaidBack: (LoanRecord, Boolean) -> Unit = { loan, paidBack ->
        repository.setLoanPaidBack(loan, paidBack) {
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = if (paidBack) "${loan.borrowerName}'s loan marked paid back" else "Reopened ${loan.borrowerName}'s loan",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    repository.setLoanPaidBack(loan, !paidBack)
                }
            }
        }
    }

    val exportCsv: () -> Unit = {
        val csv = buildCsvExport(uiState.transactions, uiState.currency)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "Daily Ledger Export")
            putExtra(Intent.EXTRA_TEXT, csv)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export expenses (CSV)"))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            when (activeTab) {
                MainTab.HOME, MainTab.HISTORY -> Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    SmallFloatingActionButton(
                        onClick = { showVoiceSheet = true },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_mic),
                            contentDescription = "Offline voice assistant",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    FloatingActionButton(
                        onClick = { sheetRequest = SheetRequest() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = "Add expense, investment, or income",
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                MainTab.LOANS -> FloatingActionButton(
                    onClick = { loanSheetRequest = LoanSheetRequest() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = "Add loan given",
                        modifier = Modifier.size(26.dp)
                    )
                }
                else -> Unit
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = tab },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = tab.label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = { Text(tab.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                MainTab.HOME -> HomeScreen(
                    uiState = uiState,
                    onPreviousMonth = { repository.selectMonth(uiState.selectedMonth.shifted(-1)) },
                    onNextMonth = { repository.selectMonth(uiState.selectedMonth.shifted(1)) },
                    onCarryChange = repository::setCarryMonth,
                    onQuickAddCategory = { category, type ->
                        sheetRequest = SheetRequest(initialCategory = category, initialType = type)
                    },
                    onEditTransaction = { tx ->
                        sheetRequest = SheetRequest(existing = tx)
                    },
                    onLogPlannedItem = logPlannedItem,
                    onMarkLoanPaidBack = { loan -> markLoanPaidBack(loan, true) },
                    onOpenLoans = { activeTab = MainTab.LOANS },
                    onSeeAllHistory = { activeTab = MainTab.HISTORY },
                    onOpenBudget = { activeTab = MainTab.BUDGET },
                    onRestoreBackup = {
                        restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onLoadSampleData = ::loadDemo
                )

                MainTab.HISTORY -> HistoryScreen(
                    uiState = uiState,
                    onPreviousMonth = { repository.selectMonth(uiState.selectedMonth.shifted(-1)) },
                    onNextMonth = { repository.selectMonth(uiState.selectedMonth.shifted(1)) },
                    onShiftYear = shiftYear,
                    onEditTransaction = { tx ->
                        sheetRequest = SheetRequest(existing = tx)
                    },
                    onExportCsv = exportCsv
                )

                MainTab.LOANS -> LoansScreen(
                    uiState = uiState,
                    onAddLoan = { loanSheetRequest = LoanSheetRequest() },
                    onEditLoan = { loan -> loanSheetRequest = LoanSheetRequest(existing = loan) },
                    onMarkPaidBack = markLoanPaidBack
                )

                MainTab.INSIGHTS -> InsightsScreen(
                    uiState = uiState,
                    onPreviousMonth = { repository.selectMonth(uiState.selectedMonth.shifted(-1)) },
                    onNextMonth = { repository.selectMonth(uiState.selectedMonth.shifted(1)) },
                    onShiftYear = shiftYear
                )

                MainTab.BUDGET -> BudgetScreen(
                    uiState = uiState,
                    onPreviousMonth = { repository.selectMonth(uiState.selectedMonth.shifted(-1)) },
                    onNextMonth = { repository.selectMonth(uiState.selectedMonth.shifted(1)) },
                    onAddPlannedItem = { category, type, title ->
                        planSheetRequest = PlanSheetRequest(
                            initialCategory = category,
                            initialType = type,
                            initialTitle = title
                        )
                    },
                    onEditPlannedItem = { plan ->
                        planSheetRequest = PlanSheetRequest(existing = plan)
                    },
                    onLogPlannedItem = logPlannedItem,
                    onSetMonthlyBudget = repository::setMonthlyBudget,
                    onSetCategoryBudget = repository::setCategoryBudget,
                    onSetCurrency = repository::setCurrency,
                    onSetThemeMode = repository::setThemeMode,
                    onBiometricChange = { enabled ->
                        if (!enabled || BiometricManager.from(context).canAuthenticate(
                                BiometricManager.Authenticators.BIOMETRIC_WEAK
                            ) == BiometricManager.BIOMETRIC_SUCCESS
                        ) {
                            repository.setBiometricEnabled(enabled)
                        } else {
                            scope.launch {
                                snackbarHostState.showSnackbar("Biometrics unavailable. Check enrollment in device settings.")
                            }
                        }
                    },
                    onRequestTogglePinLock = { enable ->
                        if (enable) {
                            onOpenPinSetup()
                        } else {
                            repository.disablePinLock()
                            scope.launch {
                                snackbarHostState.showSnackbar("App PIN lock disabled")
                            }
                        }
                    },
                    onRequestToggleDailyReminder = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                repository.setDailyReminderEnabled(true)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Daily reminder set for 9:00 PM")
                                }
                            }
                        } else {
                            repository.setDailyReminderEnabled(false)
                            scope.launch {
                                snackbarHostState.showSnackbar("Daily reminder turned off")
                            }
                        }
                    },
                    onRequestTogglePaymentDetect = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                paymentNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                repository.setPaymentDetectEnabled(true)
                                if (!PaymentPromptNotifier.isNotificationAccessGranted(context)) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Enable 'Daily Ledger Payment Detector' in Notification Access")
                                    }
                                    PaymentPromptNotifier.openNotificationAccessSettings(context)
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Payment auto-detect is active")
                                    }
                                }
                            }
                        } else {
                            repository.setPaymentDetectEnabled(false)
                            scope.launch {
                                snackbarHostState.showSnackbar("Payment auto-detect paused")
                            }
                        }
                    },
                    onBackupJson = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        backupLauncher.launch("daily-ledger-backup-$stamp.json")
                    },
                    onShareFullBackup = shareFullBackupFile,
                    onSaveMonthlyBackups = {
                        if (repository.hasBackupFolder()) {
                            repository.saveAllMonthlyBackupsNow { result ->
                                scope.launch {
                                    result.onSuccess { summary ->
                                        snackbarHostState.showSnackbar(
                                            "Updated ${summary.fileCount} files (${summary.monthsWritten} months) in ${summary.folderLabel}"
                                        )
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar("Backup failed: ${err.message ?: "re-pick folder"}")
                                    }
                                }
                            }
                        } else {
                            backupFolderLauncher.launch(null)
                        }
                    },
                    onPickBackupFolder = {
                        backupFolderLauncher.launch(null)
                    },
                    onToggleAutoMonthlyBackup = { enabled ->
                        repository.setAutoMonthlyBackupEnabled(enabled)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (enabled) "Auto-save monthly backups turned on" else "Auto-save monthly backups turned off"
                            )
                        }
                    },
                    onRestoreJson = {
                        restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onRestoreFolder = {
                        restoreFolderLauncher.launch(null)
                    },
                    onExportCsv = exportCsv,
                    onLoadSampleData = ::loadDemo,
                    onUndoDemo = ::undoDemo,
                    onClearAllData = {
                        repository.clearAllData()
                        scope.launch {
                            snackbarHostState.showSnackbar("All transactions cleared")
                        }
                    },
                    onResetAllData = {
                        repository.resetAllData {
                            scope.launch {
                                snackbarHostState.showSnackbar("All app data reset")
                            }
                        }
                    }
                )
            }
        }
    }

    if (showVoiceSheet) {
        VoiceAssistantSheet(
            uiState = uiState,
            onDismiss = { showVoiceSheet = false },
            onSaveTransaction = { tx ->
                repository.saveTransaction(tx) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Saved ${tx.title}")
                    }
                }
            },
            onEditTransaction = { tx ->
                showVoiceSheet = false
                sheetRequest = SheetRequest(existing = tx)
            }
        )
    }

    sheetRequest?.let { req ->
        AddEditTransactionSheet(
            currency = uiState.currency,
            existing = req.existing,
            initialCategory = req.initialCategory,
            initialType = req.initialType,
            onDismiss = { sheetRequest = null },
            onSave = { tx ->
                repository.saveTransaction(tx) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (req.existing == null) "Saved ${tx.title}" else "Updated ${tx.title}"
                        )
                    }
                }
                sheetRequest = null
            },
            onDelete = { toDelete ->
                sheetRequest = null
                repository.deleteTransaction(toDelete) {
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = "Deleted ${toDelete.title}",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            repository.saveTransaction(toDelete.copy(id = 0L))
                        }
                    }
                }
            }
        )
    }

    planSheetRequest?.let { req ->
        PlannedItemSheet(
            currency = uiState.currency,
            existing = req.existing,
            initialCategory = req.initialCategory,
            initialType = req.initialType,
            initialTitle = req.initialTitle,
            onDismiss = { planSheetRequest = null },
            onSave = { plan ->
                repository.savePlannedItem(plan) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (req.existing == null) "Saved plan: ${plan.title}" else "Updated plan: ${plan.title}"
                        )
                    }
                }
                planSheetRequest = null
            },
            onDelete = { toDelete ->
                planSheetRequest = null
                repository.deletePlannedItem(toDelete) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Removed plan: ${toDelete.title}")
                    }
                }
            }
        )
    }

    loanSheetRequest?.let { req ->
        AddEditLoanSheet(
            currency = uiState.currency,
            existing = req.existing,
            onDismiss = { loanSheetRequest = null },
            onSave = { loan ->
                repository.saveLoan(loan) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (req.existing == null) "Recorded loan to ${loan.borrowerName}" else "Updated loan for ${loan.borrowerName}"
                        )
                    }
                }
                loanSheetRequest = null
            },
            onDelete = { toDelete ->
                loanSheetRequest = null
                repository.deleteLoan(toDelete) {
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = "Deleted loan for ${toDelete.borrowerName}",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            repository.saveLoan(toDelete.copy(id = 0L))
                        }
                    }
                }
            }
        )
    }
}
