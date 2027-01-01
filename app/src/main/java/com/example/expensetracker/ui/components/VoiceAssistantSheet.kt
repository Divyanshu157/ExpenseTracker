package com.example.expensetracker.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.expensetracker.R
import com.example.expensetracker.model.ExpenseTransaction
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.TransactionType
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.model.formatFullDate
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.InvestBlue
import com.example.expensetracker.ui.theme.WarningAmber
import com.example.expensetracker.voice.OfflineSpeechStatus
import com.example.expensetracker.voice.OfflineVoiceEngine
import com.example.expensetracker.voice.VoiceCommand
import com.example.expensetracker.voice.VoiceCommandParser
import com.example.expensetracker.voice.VoiceQueryResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantSheet(
    uiState: ExpenseUiState,
    onDismiss: () -> Unit,
    onSaveTransaction: (ExpenseTransaction) -> Unit,
    onEditTransaction: (ExpenseTransaction) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var commandText by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var speakReplies by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showDownloadAction by remember { mutableStateOf(false) }
    var speechStatus by remember { mutableStateOf(OfflineSpeechStatus()) }
    var parsedCommand by remember { mutableStateOf<VoiceCommand?>(null) }
    var queryResult by remember { mutableStateOf<VoiceQueryResult?>(null) }

    var engineRef by remember { mutableStateOf<OfflineVoiceEngine?>(null) }

    val runCommand: (String) -> Unit = { input ->
        val trimmed = input.trim()
        if (trimmed.isNotEmpty()) {
            statusMessage = null
            showDownloadAction = false
            val cmd = VoiceCommandParser.parse(trimmed)
            parsedCommand = cmd
            when (cmd) {
                is VoiceCommand.AddTransaction -> {
                    queryResult = null
                    val tx = cmd.transaction
                    val verb = when (tx.type) {
                        TransactionType.INCOME -> "Ready to add income"
                        TransactionType.INVESTMENT -> "Ready to log investment"
                        TransactionType.EXPENSE -> "Ready to add expense"
                    }
                    if (speakReplies) {
                        engineRef?.speak("$verb ${formatCurrency(tx.amountMinor, uiState.currency)} for ${tx.title}. Tap Save to confirm.")
                    }
                }
                is VoiceCommand.QueryTransactions -> {
                    val result = VoiceCommandParser.executeQuery(cmd, uiState.transactions, uiState.currency)
                    queryResult = result
                    if (speakReplies) {
                        engineRef?.speak(result.spokenSummary)
                    }
                }
                is VoiceCommand.Unknown -> {
                    queryResult = null
                    if (speakReplies) {
                        engineRef?.speak("Sorry, try saying add 250 lunch, or get me expenses of 12 december.")
                    }
                }
            }
        }
    }

    val voiceEngine = remember {
        OfflineVoiceEngine(
            context = context,
            onListeningChanged = { listening -> isListening = listening },
            onPartialText = { partial ->
                commandText = partial
                statusMessage = null
                showDownloadAction = false
            },
            onFinalText = { finalText ->
                commandText = finalText
                runCommand(finalText)
            },
            onError = { message, needsPack ->
                statusMessage = message
                showDownloadAction = needsPack
            },
            onStatusChanged = { status ->
                speechStatus = status
            }
        )
    }

    DisposableEffect(voiceEngine) {
        engineRef = voiceEngine
        onDispose {
            voiceEngine.destroy()
            engineRef = null
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            statusMessage = null
            showDownloadAction = false
            voiceEngine.startListening()
        } else {
            statusMessage = "Microphone permission denied. You can still type commands below offline."
            showDownloadAction = false
        }
    }

    val toggleMic: () -> Unit = {
        if (isListening) {
            voiceEngine.stopListening()
        } else {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                statusMessage = null
                showDownloadAction = false
                voiceEngine.startListening()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.18f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val examples = remember {
        listOf(
            "Expenses of 12 december",
            "Today's expenses",
            "Add 250 lunch",
            "Car EMI 14500",
            "Gold EMI 5000",
            "Invest 10000 mutual funds",
            "This month investments"
        )
    }

    val statusLine = when {
        speechStatus.needsLanguagePack -> "100% offline · Offline voice pack needed"
        speechStatus.activeLocaleTag != null -> "100% offline · Ready (${speechStatus.activeLocaleTag})"
        speechStatus.isServiceAvailable -> "100% offline · On-device speech"
        else -> "100% offline · Type commands anytime"
    }
    val statusColor = if (speechStatus.needsLanguagePack) WarningAmber else IncomeGreen

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Pinned Header with Back, Mute, Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_left),
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice Assistant",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
                IconButton(onClick = { speakReplies = !speakReplies }) {
                    Icon(
                        painter = painterResource(
                            if (speakReplies) R.drawable.ic_volume_up else R.drawable.ic_volume_off
                        ),
                        contentDescription = if (speakReplies) "Mute replies" else "Speak replies",
                        tint = if (speakReplies) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Big Mic Button
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(90.dp)
                    ) {
                        if (isListening) {
                            Box(
                                modifier = Modifier
                                    .size(86.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(ExpenseRed.copy(alpha = 0.22f))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(if (isListening) ExpenseRed else MaterialTheme.colorScheme.primary)
                                .clickable(onClick = toggleMic),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mic),
                                contentDescription = if (isListening) "Stop listening" else "Speak command",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isListening) "Listening offline... Tap to stop" else "Tap mic to speak or type below",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isListening) ExpenseRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Offline pack helper banner with 1-tap Download / Settings action
                if (statusMessage != null || speechStatus.needsLanguagePack) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = statusMessage
                                    ?: "Offline English voice pack isn't downloaded yet. Install it once in Android Voice Settings to speak without internet, or type commands below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (showDownloadAction || speechStatus.needsLanguagePack) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = { voiceEngine.triggerOfflinePackDownload() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Download Voice Pack")
                                    }
                                    TextButton(
                                        onClick = { voiceEngine.openVoiceInputSettings() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Open Settings")
                                    }
                                }
                            }
                        }
                    }
                }

                // Command Text Input (works 100% offline even without speech pack)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        placeholder = { Text("e.g. Expenses of 12 december") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { runCommand(commandText) }),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { runCommand(commandText) },
                        enabled = commandText.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Text("Run")
                    }
                }

                // Quick Try Example Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    examples.forEach { sample ->
                        AssistChip(
                            onClick = {
                                commandText = sample
                                runCommand(sample)
                            },
                            label = { Text(sample, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Parsed Result Display
                when (val cmd = parsedCommand) {
                    is VoiceCommand.AddTransaction -> {
                        val tx = cmd.transaction
                        val accent = when (tx.type) {
                            TransactionType.EXPENSE -> ExpenseRed
                            TransactionType.INVESTMENT -> InvestBlue
                            TransactionType.INCOME -> IncomeGreen
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryIconBadge(category = tx.category, size = 44.dp, iconSize = 21.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${tx.type.label} · ${tx.category.label} · ${tx.paymentMethod.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = formatFullDate(tx.timestampMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = formatCurrency(tx.amountMinor, uiState.currency),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onEditTransaction(tx) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Edit details")
                                    }
                                    Button(
                                        onClick = {
                                            onSaveTransaction(tx)
                                            if (speakReplies) {
                                                voiceEngine.speak("Saved ${formatCurrency(tx.amountMinor, uiState.currency)} for ${tx.title}.")
                                            }
                                            parsedCommand = null
                                            commandText = ""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save Entry")
                                    }
                                }
                            }
                        }
                    }

                    is VoiceCommand.QueryTransactions -> {
                        queryResult?.let { result ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "${result.title} · ${result.periodLabel}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formatCurrency(result.totalMinor, uiState.currency),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = result.spokenSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (result.matchedTransactions.isNotEmpty()) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        )
                                        result.matchedTransactions.take(6).forEachIndexed { idx, tx ->
                                            TransactionRow(
                                                transaction = tx,
                                                currency = uiState.currency,
                                                onClick = { onEditTransaction(tx) }
                                            )
                                            if (idx < result.matchedTransactions.take(6).lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 58.dp),
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                                )
                                            }
                                        }
                                        if (result.matchedTransactions.size > 6) {
                                            Text(
                                                text = "+ ${result.matchedTransactions.size - 6} more entries in History",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is VoiceCommand.Unknown -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Try phrasing like:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "• \"Add 250 for lunch via UPI\"\n• \"Car EMI 14500\" or \"Gold EMI 5000\"\n• \"Invest 10000 in mutual funds\"\n• \"Get me expenses of 12 december\"\n• \"This year investments\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    null -> Unit
                }
            }
        }
    }
}
