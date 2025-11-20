package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "onboarding_state")
data class OnboardingState(
    @PrimaryKey
    val id: Int = 1,
    val isCompleted: Boolean = false,
    val smsTemplateConfigured: Boolean = false,
    val appsSelected: Boolean = false,
    val foldersSelected: Boolean = false,
    val lastUpdated: Long = System.currentTimeMillis()
)

// Direction of money flow (separate from transaction type)
enum class TransactionDirection {
    INCOME,    // Money coming in
    EXPENSE    // Money going out
}

// Specific transaction types as per SMS parsing specification
enum class TransactionType {
    // Expense types
    PAYMENT,           // "You have paid UGX X to MERCHANT"
    CASH_OUT,          // "You have withdrawn UGX X"
    BILL_PAYMENT,      // Utility/bill payments
    DONATE,            // Donations
    VOICE_BUNDLE,      // Voice airtime purchases
    INTERNET_BUNDLE,   // Data bundle purchases

    // Income types
    CASH_IN,           // "You have received UGX X from SENDER"

    // Transfer types
    MOMO_USER,         // MoMo user to user transfers
    OTHER_NETWORKS,    // Cross-network transfers (MTN to Airtel, etc.)
    MOMO_TO_BANK,      // Mobile money to bank transfers

    // Fallback
    UNKNOWN,           // Could not determine transaction type

    // Legacy types for backward compatibility (deprecated)
    @Deprecated("Use TransactionDirection.INCOME with specific type instead")
    INCOME,
    @Deprecated("Use TransactionDirection.EXPENSE with specific type instead")
    EXPENSE,
    @Deprecated("Use MOMO_TO_BANK or OTHER_NETWORKS instead")
    TRANSFER
}

@Entity(tableName = "sms_templates")
data class SmsTemplate(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val originalMessage: String,
    val sender: String,
    val amountPattern: String, // regex to extract amount
    val recipientPattern: String?, // regex to extract recipient
    val sourcePattern: String?, // regex to extract source/method
    val balancePattern: String? = null, // regex to extract balance
    val transactionType: TransactionType = TransactionType.EXPENSE, // Default to expense
    val defaultDebitAccount: String? = null, // Default account to debit (e.g., "Cash", "Mobile Money")
    val defaultCreditAccount: String? = null, // Default account to credit (e.g., "Food Expenses", "Transport")
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tracked_apps")
data class TrackedApp(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isSelected: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tracked_folders")
data class TrackedFolder(
    @PrimaryKey
    val folderPath: String,
    val displayName: String,
    val isSelected: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
)