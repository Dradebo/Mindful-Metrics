package com.ash.mindfulmetrics.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.ui.theme.MindfulPrimary
import com.ash.mindfulmetrics.viewmodel.OnboardingViewModel
import com.ash.mindfulmetrics.data.model.TransactionType

data class SmsMessage(
    val id: Long,
    val sender: String,
    val body: String,
    val date: Long
)

@Composable
fun SmsTemplateScreen(
    onNext: () -> Unit,
    onboardingViewModel: OnboardingViewModel = viewModel()
) {
    val context = LocalContext.current
    var smsMessages by remember { mutableStateOf<List<SmsMessage>>(emptyList()) }
    var selectedMessages by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var isLoading by remember { mutableStateOf(true) }
    var showPatternDialog by remember { mutableStateOf(false) }
    var currentMessageForPattern by remember { mutableStateOf<SmsMessage?>(null) }

    // Load SMS messages
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            val messages = mutableListOf<SmsMessage>()
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE
                ),
                null,
                null,
                "${Telephony.Sms.DATE} DESC LIMIT 100"
            )

            cursor?.use {
                val idIndex = it.getColumnIndex(Telephony.Sms._ID)
                val addressIndex = it.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIndex = it.getColumnIndex(Telephony.Sms.BODY)
                val dateIndex = it.getColumnIndex(Telephony.Sms.DATE)

                while (it.moveToNext()) {
                    val body = it.getString(bodyIndex)
                    // Much broader filter for potential financial messages
                    if (body.contains("UGX", ignoreCase = true) ||
                        body.contains("USh", ignoreCase = true) ||
                        body.contains("Ksh", ignoreCase = true) ||
                        body.contains("KES", ignoreCase = true) ||
                        body.contains("USD", ignoreCase = true) ||
                        body.contains("$", ignoreCase = true) ||
                        body.contains("paid", ignoreCase = true) ||
                        body.contains("received", ignoreCase = true) ||
                        body.contains("sent", ignoreCase = true) ||
                        body.contains("balance", ignoreCase = true) ||
                        body.contains("transaction", ignoreCase = true) ||
                        body.contains("transfer", ignoreCase = true) ||
                        body.contains("withdraw", ignoreCase = true) ||
                        body.contains("deposit", ignoreCase = true) ||
                        body.contains("account", ignoreCase = true) ||
                        body.contains("bank", ignoreCase = true) ||
                        body.contains("mobile money", ignoreCase = true) ||
                        body.contains("mpesa", ignoreCase = true) ||
                        body.contains("airtel", ignoreCase = true) ||
                        body.contains("purchase", ignoreCase = true) ||
                        body.contains("payment", ignoreCase = true) ||
                        body.contains("bill", ignoreCase = true) ||
                        body.contains("amount", ignoreCase = true) ||
                        // Include any message with numbers that might be amounts
                        body.matches(Regex(".*\\d+[.,]?\\d*.*", RegexOption.IGNORE_CASE))) {

                        messages.add(
                            SmsMessage(
                                id = it.getLong(idIndex),
                                sender = it.getString(addressIndex) ?: "Unknown",
                                body = body,
                                date = it.getLong(dateIndex)
                            )
                        )
                    }
                }
            }
            smsMessages = messages
        }
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = "Select Financial SMS Templates",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Choose financial SMS messages from different senders (MTN, Airtel, banks, etc.). You can select multiple templates to track all your financial transactions.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "${selectedMessages.size} messages selected",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (smsMessages.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "No Financial Messages Found",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "We couldn't find any SMS messages that appear to contain financial information. Make sure you have financial SMS messages in your inbox and try again.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(smsMessages) { message ->
                    SmsMessageCard(
                        message = message,
                        isSelected = selectedMessages.contains(message.id),
                        onSelect = {
                            selectedMessages = if (selectedMessages.contains(message.id)) {
                                selectedMessages - message.id
                            } else {
                                selectedMessages + message.id
                            }
                        },
                        onPatternClick = {
                            currentMessageForPattern = message
                            showPatternDialog = true
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedButton(
                onClick = {
                    // Skip SMS template configuration and proceed to next screen
                    onNext()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Skip for Now")
            }

            Spacer(modifier = Modifier.width(12.dp))

            Button(
                onClick = {
                    // Process all selected messages
                    selectedMessages.forEach { messageId ->
                        val message = smsMessages.find { it.id == messageId }
                        message?.let {
                            onboardingViewModel.processSmsTemplate(it)
                        }
                    }
                    onNext()
                },
                enabled = selectedMessages.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Text("Process Templates (${selectedMessages.size})")
            }
        }
    }

    // Pattern Guidance Dialog
    if (showPatternDialog && currentMessageForPattern != null) {
        PatternGuidanceDialog(
            message = currentMessageForPattern!!,
            onDismiss = {
                showPatternDialog = false
                currentMessageForPattern = null
            },
            onSavePattern = { patternInfo ->
                // Process the user-defined pattern
                onboardingViewModel.processSmsTemplateWithPattern(
                    currentMessageForPattern!!,
                    patternInfo
                )
                showPatternDialog = false
                currentMessageForPattern = null
            }
        )
    }
}

@Composable
private fun SmsMessageCard(
    message: SmsMessage,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onPatternClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MindfulPrimary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
        ),
        border = if (isSelected) {
            androidx.compose.foundation.BorderStroke(2.dp, MindfulPrimary)
        } else null
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onSelect() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MindfulPrimary
                    )
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = message.sender,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )

                        Text(
                            text = java.text.SimpleDateFormat("MMM dd", java.util.Locale.getDefault())
                                .format(java.util.Date(message.date)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSelected) {
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onPatternClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MindfulPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Configure Pattern",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Guide Pattern Recognition")
                }
            }
        }
    }
}

data class PatternInfo(
    val senderPattern: String?,
    val receiverPattern: String?,
    val amountPattern: String,
    val balancePattern: String?,
    val transactionType: TransactionType,
    val defaultDebitAccount: String?,
    val defaultCreditAccount: String?
)

@Composable
private fun PatternGuidanceDialog(
    message: SmsMessage,
    onDismiss: () -> Unit,
    onSavePattern: (PatternInfo) -> Unit
) {
    var senderHighlight by remember { mutableStateOf("") }
    var receiverHighlight by remember { mutableStateOf("") }
    var amountHighlight by remember { mutableStateOf("") }
    var balanceHighlight by remember { mutableStateOf("") }
    var selectedTransactionType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var defaultDebitAccount by remember { mutableStateOf("") }
    var defaultCreditAccount by remember { mutableStateOf("") }
    var messageTextField by remember { mutableStateOf(TextFieldValue(message.body)) }
    var activeField by remember { mutableStateOf<String?>(null) }

    // Default account suggestions based on transaction type
    val debitAccountSuggestions = when (selectedTransactionType) {
        TransactionType.EXPENSE -> listOf("Food & Dining", "Transportation", "Utilities", "Shopping", "Healthcare", "Entertainment", "Other Expenses")
        TransactionType.INCOME -> listOf("Mobile Money", "Bank Account", "Cash")
        TransactionType.TRANSFER -> listOf("Mobile Money", "Bank Account", "Cash")
        // New granular transaction types - map to appropriate accounts
        TransactionType.PAYMENT, TransactionType.CASH_OUT, TransactionType.BILL_PAYMENT,
        TransactionType.DONATE, TransactionType.VOICE_BUNDLE, TransactionType.INTERNET_BUNDLE ->
            listOf("Food & Dining", "Transportation", "Utilities", "Shopping", "Healthcare", "Entertainment", "Other Expenses")
        TransactionType.CASH_IN ->
            listOf("Mobile Money", "Bank Account", "Cash")
        TransactionType.MOMO_USER, TransactionType.OTHER_NETWORKS, TransactionType.MOMO_TO_BANK ->
            listOf("Mobile Money", "Bank Account", "Cash")
        TransactionType.UNKNOWN ->
            listOf("Other")
    }

    val creditAccountSuggestions = when (selectedTransactionType) {
        TransactionType.EXPENSE -> listOf("Mobile Money", "Bank Account", "Cash")
        TransactionType.INCOME -> listOf("Salary", "Business Income", "Other Income")
        TransactionType.TRANSFER -> listOf("Mobile Money", "Bank Account", "Cash")
        // New granular transaction types - map to appropriate accounts
        TransactionType.PAYMENT, TransactionType.CASH_OUT, TransactionType.BILL_PAYMENT,
        TransactionType.DONATE, TransactionType.VOICE_BUNDLE, TransactionType.INTERNET_BUNDLE ->
            listOf("Mobile Money", "Bank Account", "Cash")
        TransactionType.CASH_IN ->
            listOf("Salary", "Business Income", "Other Income")
        TransactionType.MOMO_USER, TransactionType.OTHER_NETWORKS, TransactionType.MOMO_TO_BANK ->
            listOf("Mobile Money", "Bank Account", "Cash")
        TransactionType.UNKNOWN ->
            listOf("Other")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Configure Transaction Pattern")
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(600.dp)
            ) {
                item {
                    Text(
                        text = "Configure pattern for messages from ${message.sender}:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "📋 How to use:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "1. Select text in the SMS message\n2. Click the button to assign it (Amount, Recipient, or Balance)\n3. Configure transaction type and accounts\n4. Save to create pattern",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // SMS Message Display - Selectable
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Select text below to assign to pattern:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            TextField(
                                value = messageTextField,
                                onValueChange = { messageTextField = it },
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                                ),
                                readOnly = false
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Quick action buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val selectedText = messageTextField.text.substring(
                                    messageTextField.selection.start.coerceAtLeast(0),
                                    messageTextField.selection.end.coerceAtMost(messageTextField.text.length)
                                )

                                OutlinedButton(
                                    onClick = {
                                        amountHighlight = selectedText
                                        activeField = "amount"
                                    },
                                    enabled = selectedText.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (activeField == "amount") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Text("→ Amount", style = MaterialTheme.typography.labelSmall)
                                }

                                OutlinedButton(
                                    onClick = {
                                        receiverHighlight = selectedText
                                        activeField = "receiver"
                                    },
                                    enabled = selectedText.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (activeField == "receiver") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Text("→ Recipient", style = MaterialTheme.typography.labelSmall)
                                }

                                OutlinedButton(
                                    onClick = {
                                        balanceHighlight = selectedText
                                        activeField = "balance"
                                    },
                                    enabled = selectedText.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (activeField == "balance") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Text("→ Balance", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Transaction Type Selection
                    Text(
                        text = "Transaction Type *",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selectedTransactionType == TransactionType.EXPENSE,
                                    onClick = { selectedTransactionType = TransactionType.EXPENSE }
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedTransactionType == TransactionType.EXPENSE,
                                onClick = { selectedTransactionType = TransactionType.EXPENSE }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Expense (Money Out)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Payments, purchases, transfers out",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selectedTransactionType == TransactionType.INCOME,
                                    onClick = { selectedTransactionType = TransactionType.INCOME }
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedTransactionType == TransactionType.INCOME,
                                onClick = { selectedTransactionType = TransactionType.INCOME }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Income (Money In)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Salary, payments received, refunds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Account Assignment
                    Text(
                        text = "Account Assignment",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    if (selectedTransactionType == TransactionType.EXPENSE) {
                        AccountDropdown(
                            label = "Expense Category *",
                            value = defaultDebitAccount,
                            onValueChange = { defaultDebitAccount = it },
                            suggestions = debitAccountSuggestions,
                            placeholder = "Select or enter expense category"
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        AccountDropdown(
                            label = "Payment Method *",
                            value = defaultCreditAccount,
                            onValueChange = { defaultCreditAccount = it },
                            suggestions = creditAccountSuggestions,
                            placeholder = "Select or enter payment method"
                        )
                    } else {
                        AccountDropdown(
                            label = "Receiving Account *",
                            value = defaultDebitAccount,
                            onValueChange = { defaultDebitAccount = it },
                            suggestions = debitAccountSuggestions,
                            placeholder = "Select or enter receiving account"
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        AccountDropdown(
                            label = "Income Source *",
                            value = defaultCreditAccount,
                            onValueChange = { defaultCreditAccount = it },
                            suggestions = creditAccountSuggestions,
                            placeholder = "Select or enter income source"
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Pattern Input Fields
                    Text(
                        text = "Assigned Patterns",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (amountHighlight.isNotEmpty())
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        OutlinedTextField(
                            value = amountHighlight,
                            onValueChange = {
                                amountHighlight = it
                                if (it.isNotEmpty()) activeField = "amount"
                            },
                            label = { Text("Amount Pattern *") },
                            placeholder = { Text("Select amount from SMS above or type manually") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = amountHighlight.isEmpty(),
                            supportingText = {
                                if (amountHighlight.isNotEmpty()) {
                                    Text("✓ Pattern assigned", color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Text("Required: Select or enter the amount")
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (receiverHighlight.isNotEmpty())
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        OutlinedTextField(
                            value = receiverHighlight,
                            onValueChange = {
                                receiverHighlight = it
                                if (it.isNotEmpty()) activeField = "receiver"
                            },
                            label = { Text("Recipient Pattern (Optional)") },
                            placeholder = { Text("Select recipient name from SMS above") },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = {
                                if (receiverHighlight.isNotEmpty()) {
                                    Text("✓ Pattern assigned", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (balanceHighlight.isNotEmpty())
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        OutlinedTextField(
                            value = balanceHighlight,
                            onValueChange = {
                                balanceHighlight = it
                                if (it.isNotEmpty()) activeField = "balance"
                            },
                            label = { Text("Balance Pattern (Optional)") },
                            placeholder = { Text("Select balance from SMS above") },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = {
                                if (balanceHighlight.isNotEmpty()) {
                                    Text("✓ Pattern assigned", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "💡 Double-Entry Accounting:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "• Expenses: Money goes FROM payment method TO expense category\n• Income: Money goes FROM income source TO receiving account\n• Pattern fields help identify similar messages automatically",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (amountHighlight.isNotEmpty() && defaultDebitAccount.isNotEmpty() && defaultCreditAccount.isNotEmpty()) {
                        onSavePattern(
                            PatternInfo(
                                senderPattern = if (senderHighlight.isNotEmpty()) senderHighlight else null,
                                receiverPattern = if (receiverHighlight.isNotEmpty()) receiverHighlight else null,
                                amountPattern = amountHighlight,
                                balancePattern = if (balanceHighlight.isNotEmpty()) balanceHighlight else null,
                                transactionType = selectedTransactionType,
                                defaultDebitAccount = defaultDebitAccount,
                                defaultCreditAccount = defaultCreditAccount
                            )
                        )
                    }
                },
                enabled = amountHighlight.isNotEmpty() && defaultDebitAccount.isNotEmpty() && defaultCreditAccount.isNotEmpty()
            ) {
                Text("Save Pattern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdown(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    placeholder: String
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(),
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            isError = value.isEmpty()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            suggestions.forEach { suggestion ->
                DropdownMenuItem(
                    text = { Text(suggestion) },
                    onClick = {
                        onValueChange(suggestion)
                        expanded = false
                    }
                )
            }
        }
    }
}