package com.example.expensetracker.ui.screens

import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.ui.theme.ExpenseRed

enum class PinScreenMode {
    UNLOCK,
    SETUP
}

@Composable
fun PinLockScreen(
    mode: PinScreenMode,
    onVerifyPin: (String) -> Boolean,
    onPinSet: (String) -> Unit,
    biometricEnabled: Boolean = false,
    onAuthenticated: () -> Unit = {},
    onCancel: (() -> Unit)? = null
) {
    var entered by remember { mutableStateOf("") }
    var firstEntry by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val title = when {
        mode == PinScreenMode.UNLOCK -> "Enter App PIN"
        firstEntry == null -> "Create 4-digit PIN"
        else -> "Confirm your PIN"
    }
    val subtitle = when {
        errorMessage != null -> errorMessage!!
        mode == PinScreenMode.UNLOCK -> "Daily Ledger is locked for your privacy"
        firstEntry == null -> "Protect your expenses & investments offline"
        else -> "Re-enter the same 4 digits to enable lock"
    }

    val onDigit: (String) -> Unit = { digit ->
        if (entered.length < 4) {
            errorMessage = null
            val next = entered + digit
            entered = next
            if (next.length == 4) {
                when (mode) {
                    PinScreenMode.UNLOCK -> {
                        if (!onVerifyPin(next)) {
                            errorMessage = "Incorrect PIN. Try again."
                            entered = ""
                        }
                    }
                    PinScreenMode.SETUP -> {
                        val first = firstEntry
                        if (first == null) {
                            firstEntry = next
                            entered = ""
                        } else if (first == next) {
                            onPinSet(next)
                        } else {
                            errorMessage = "PINs didn't match. Start again."
                            firstEntry = null
                            entered = ""
                        }
                    }
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 40.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMessage != null) ExpenseRed else MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (mode == PinScreenMode.UNLOCK && biometricEnabled) {
                    val activity = LocalContext.current as? FragmentActivity
                    if (activity != null) {
                        val prompt = remember(activity) {
                            BiometricPrompt(activity, object : BiometricPrompt.AuthenticationCallback() {
                                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                    onAuthenticated()
                                }

                                override fun onAuthenticationError(code: Int, message: CharSequence) {
                                    if (code != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                                        code != BiometricPrompt.ERROR_USER_CANCELED &&
                                        code != BiometricPrompt.ERROR_CANCELED
                                    ) errorMessage = "Biometrics unavailable. Enter your PIN."
                                }
                            })
                        }
                        val info = remember {
                            BiometricPrompt.PromptInfo.Builder()
                                .setTitle("Unlock expense tracker")
                                .setNegativeButtonText("Use app PIN")
                                .build()
                        }
                        LaunchedEffect(prompt) { prompt.authenticate(info) }
                        DisposableEffect(prompt) {
                            onDispose { if (!activity.isChangingConfigurations) prompt.cancelAuthentication() }
                        }
                        TextButton(onClick = { prompt.authenticate(info) }) { Text("Use biometrics") }
                    }
                } else {
                    Spacer(modifier = Modifier.height(28.dp))
                }

                // 4 PIN dots
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        errorMessage != null -> ExpenseRed.copy(alpha = 0.4f)
                                        filled -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.outline
                                    }
                                )
                        )
                    }
                }
            }

            // Keypad
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { digit ->
                            KeypadButton(label = digit) { onDigit(digit) }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                        if (onCancel != null) {
                            TextButton(onClick = onCancel) {
                                Text("Cancel")
                            }
                        }
                    }
                    KeypadButton(label = "0") { onDigit("0") }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable(enabled = entered.isNotEmpty()) {
                                entered = entered.dropLast(1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_backspace),
                            contentDescription = "Backspace",
                            tint = if (entered.isNotEmpty()) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
