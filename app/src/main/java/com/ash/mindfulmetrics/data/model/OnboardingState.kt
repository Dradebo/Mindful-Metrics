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

enum class TransactionType {
    INCOME,    // Money received (salary, payments to you, refunds)
    EXPENSE,   // Money spent (purchases, transfers out, fees)
    TRANSFER   // Asset to asset transfers (e.g., bank to mobile money)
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