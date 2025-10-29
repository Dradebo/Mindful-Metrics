package com.ash.mindfulmetrics.data.service

import com.ash.mindfulmetrics.data.AccountDao
import com.ash.mindfulmetrics.data.JournalEntryDao
import com.ash.mindfulmetrics.data.AccountBalance
import com.ash.mindfulmetrics.data.model.*
import java.text.SimpleDateFormat
import java.util.*

class AccountingService(
    private val accountDao: AccountDao,
    private val journalEntryDao: JournalEntryDao
) {

    private fun inferAccountType(accountName: String): AccountType {
        return when {
            accountName.contains("Mobile Money", ignoreCase = true) ||
            accountName.contains("Bank", ignoreCase = true) ||
            accountName.contains("Cash", ignoreCase = true) -> AccountType.ASSET

            accountName.contains("Salary", ignoreCase = true) ||
            accountName.contains("Income", ignoreCase = true) ||
            accountName.contains("Deposit", ignoreCase = true) -> AccountType.INCOME

            else -> AccountType.EXPENSE // Default to expense for unknown accounts
        }
    }

    suspend fun initializeDefaultAccounts() {
        // Initialize default chart of accounts if not already present
        val existingAccounts = accountDao.getAllActiveAccounts()
        if (existingAccounts.isEmpty()) {
            val defaultAccounts = listOf(
                // Assets
                Account(name = "Mobile Money", accountType = AccountType.ASSET, description = "MTN/Airtel Mobile Money"),
                Account(name = "Bank Account", accountType = AccountType.ASSET, description = "Bank savings/current account"),
                Account(name = "Cash", accountType = AccountType.ASSET, description = "Physical cash on hand"),

                // Income
                Account(name = "Salary", accountType = AccountType.INCOME, description = "Employment income"),
                Account(name = "Business Income", accountType = AccountType.INCOME, description = "Business/freelance earnings"),
                Account(name = "Other Income", accountType = AccountType.INCOME, description = "Miscellaneous income"),

                // Expenses
                Account(name = "Food & Dining", accountType = AccountType.EXPENSE, description = "Meals and restaurants"),
                Account(name = "Transportation", accountType = AccountType.EXPENSE, description = "Transport costs"),
                Account(name = "Utilities & Bills", accountType = AccountType.EXPENSE, description = "Electricity, water, internet"),
                Account(name = "Shopping & Retail", accountType = AccountType.EXPENSE, description = "General purchases"),
                Account(name = "Health & Medical", accountType = AccountType.EXPENSE, description = "Medical expenses"),
                Account(name = "Entertainment & Subscriptions", accountType = AccountType.EXPENSE, description = "Movies, games, leisure, streaming"),
                Account(name = "Software & Tools", accountType = AccountType.EXPENSE, description = "Software subscriptions and tools"),
                Account(name = "Mobile Money & Transfers", accountType = AccountType.EXPENSE, description = "Money transfers and withdrawals"),
                Account(name = "Bank & Financial Services", accountType = AccountType.EXPENSE, description = "Bank fees, ATM, loans"),
                Account(name = "Other", accountType = AccountType.EXPENSE, description = "Miscellaneous expenses"),

                // SMS Parser specific categories
                Account(name = "ATM Withdrawal", accountType = AccountType.EXPENSE, description = "ATM cash withdrawals"),
                Account(name = "Bank Transfer", accountType = AccountType.EXPENSE, description = "Bank transfers"),
                Account(name = "Mobile Money Withdrawal", accountType = AccountType.EXPENSE, description = "Mobile money withdrawals"),
                Account(name = "Money Transfer", accountType = AccountType.EXPENSE, description = "Money transfers"),
                Account(name = "Loan Repayment", accountType = AccountType.EXPENSE, description = "Loan repayments"),
                Account(name = "Bank Deposit", accountType = AccountType.INCOME, description = "Bank deposits"),
                Account(name = "Mobile Money Deposit", accountType = AccountType.INCOME, description = "Mobile money deposits")
            )

            accountDao.insertAccounts(defaultAccounts)
        }
    }

    suspend fun recordTransaction(
        debitAccountName: String,
        creditAccountName: String,
        amount: Double,
        description: String,
        transactionDate: Long,
        sourceTransactionId: String
    ): Boolean {
        // Check if transaction already exists
        val existingEntry = journalEntryDao.getJournalEntryBySourceId(sourceTransactionId)
        if (existingEntry != null) {
            return false // Transaction already recorded
        }

        // Get accounts
        val debitAccount = accountDao.getAccountByName(debitAccountName)
        val creditAccount = accountDao.getAccountByName(creditAccountName)

        if (debitAccount == null || creditAccount == null) {
            android.util.Log.d("AccountingService", "Missing accounts - Debit: $debitAccountName (${debitAccount==null}), Credit: $creditAccountName (${creditAccount==null})")
            // If account doesn't exist, create it dynamically
            if (debitAccount == null) {
                val accountType = inferAccountType(debitAccountName)
                android.util.Log.d("AccountingService", "Creating debit account: $debitAccountName as $accountType")
                accountDao.insertAccount(Account(name = debitAccountName, accountType = accountType, description = "Auto-created account"))
            }
            if (creditAccount == null) {
                val accountType = inferAccountType(creditAccountName)
                android.util.Log.d("AccountingService", "Creating credit account: $creditAccountName as $accountType")
                accountDao.insertAccount(Account(name = creditAccountName, accountType = accountType, description = "Auto-created account"))
            }
            // Retry fetching accounts
            val retryDebitAccount = accountDao.getAccountByName(debitAccountName)
            val retryCreditAccount = accountDao.getAccountByName(creditAccountName)
            if (retryDebitAccount == null || retryCreditAccount == null) {
                android.util.Log.e("AccountingService", "FAILED to create accounts: $debitAccountName or $creditAccountName")
                throw IllegalArgumentException("Failed to create accounts: $debitAccountName or $creditAccountName")
            }
            android.util.Log.d("AccountingService", "Successfully created accounts, creating journal entry")
            // Use the newly created accounts
            val journalEntry = JournalEntry(
                debitAccountId = retryDebitAccount.id,
                creditAccountId = retryCreditAccount.id,
                amount = amount,
                description = description,
                transactionDate = transactionDate,
                sourceTransactionId = sourceTransactionId
            )
            journalEntryDao.insertJournalEntry(journalEntry)
            return true
        }

        // Create journal entry
        val journalEntry = JournalEntry(
            debitAccountId = debitAccount.id,
            creditAccountId = creditAccount.id,
            amount = amount,
            description = description,
            transactionDate = transactionDate,
            sourceTransactionId = sourceTransactionId
        )

        journalEntryDao.insertJournalEntry(journalEntry)
        return true
    }

    suspend fun recordExpenseTransaction(
        amount: Double,
        expenseCategory: String,
        paymentMethod: String = "Mobile Money",
        description: String,
        transactionDate: Long,
        sourceTransactionId: String
    ): Boolean {
        // For expenses: Debit expense account, Credit asset account
        return recordTransaction(
            debitAccountName = expenseCategory,
            creditAccountName = paymentMethod,
            amount = amount,
            description = description,
            transactionDate = transactionDate,
            sourceTransactionId = sourceTransactionId
        )
    }

    suspend fun recordIncomeTransaction(
        amount: Double,
        incomeSource: String,
        receivingAccount: String = "Mobile Money",
        description: String,
        transactionDate: Long,
        sourceTransactionId: String
    ): Boolean {
        // For income: Debit asset account, Credit income account
        return recordTransaction(
            debitAccountName = receivingAccount,
            creditAccountName = incomeSource,
            amount = amount,
            description = description,
            transactionDate = transactionDate,
            sourceTransactionId = sourceTransactionId
        )
    }

    suspend fun getBalanceSheet(asOfDate: Long = System.currentTimeMillis()): BalanceSheet {
        val assets = journalEntryDao.getAccountBalancesByType(AccountType.ASSET, asOfDate)
        val liabilities = journalEntryDao.getAccountBalancesByType(AccountType.LIABILITY, asOfDate)
        val equity = journalEntryDao.getAccountBalancesByType(AccountType.EQUITY, asOfDate)

        return BalanceSheet(
            assets = assets,
            liabilities = liabilities,
            equity = equity,
            asOfDate = asOfDate
        )
    }

    suspend fun getIncomeStatement(startDate: Long, endDate: Long): IncomeStatement {
        val income = journalEntryDao.getAccountBalancesByType(AccountType.INCOME, endDate)
            .filter { entry ->
                // Filter by date range
                val accountEntries = journalEntryDao.getJournalEntriesForAccount(entry.id)
                accountEntries.any { it.transactionDate >= startDate && it.transactionDate <= endDate }
            }

        val expenses = journalEntryDao.getAccountBalancesByType(AccountType.EXPENSE, endDate)
            .filter { entry ->
                // Filter by date range
                val accountEntries = journalEntryDao.getJournalEntriesForAccount(entry.id)
                accountEntries.any { it.transactionDate >= startDate && it.transactionDate <= endDate }
            }

        val totalIncome = journalEntryDao.getTotalIncomeForPeriod(startDate, endDate)
        val totalExpenses = journalEntryDao.getTotalExpensesForPeriod(startDate, endDate)

        return IncomeStatement(
            income = income,
            expenses = expenses,
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            netIncome = totalIncome - totalExpenses,
            startDate = startDate,
            endDate = endDate
        )
    }

    suspend fun getSimpleTransactionSummary(startDate: Long, endDate: Long): TransactionSummary {
        val entries = journalEntryDao.getJournalEntriesForPeriod(startDate, endDate)

        var totalIncome = 0.0
        var totalExpenses = 0.0
        val expensesByCategory = mutableMapOf<String, Double>()
        val incomeBySource = mutableMapOf<String, Double>()

        for (entry in entries) {
            val debitAccount = accountDao.getAccountById(entry.debitAccountId)
            val creditAccount = accountDao.getAccountById(entry.creditAccountId)

            when {
                debitAccount?.accountType == AccountType.EXPENSE -> {
                    totalExpenses += entry.amount
                    expensesByCategory[debitAccount.name] =
                        expensesByCategory.getOrDefault(debitAccount.name, 0.0) + entry.amount
                }
                creditAccount?.accountType == AccountType.INCOME -> {
                    totalIncome += entry.amount
                    incomeBySource[creditAccount.name] =
                        incomeBySource.getOrDefault(creditAccount.name, 0.0) + entry.amount
                }
            }
        }

        return TransactionSummary(
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            netAmount = totalIncome - totalExpenses,
            expensesByCategory = expensesByCategory,
            incomeBySource = incomeBySource
        )
    }

    suspend fun getAccountBalance(accountName: String, asOfDate: Long = System.currentTimeMillis()): Double {
        val account = accountDao.getAccountByName(accountName)
        return if (account != null) {
            journalEntryDao.getAccountBalance(account.id, asOfDate)
        } else {
            0.0
        }
    }

    // Get expense recipients (credited accounts when expenses are debited)
    suspend fun getExpenseRecipients(startDate: Long, endDate: Long): List<RecipientBreakdown> {
        val expenseAccounts = accountDao.getAccountsByType(AccountType.EXPENSE)
        val expenseAccountIds = expenseAccounts.map { it.id }

        // Get all journal entries where an expense account is debited
        val recipients = mutableMapOf<String, Double>()

        for (expenseAccountId in expenseAccountIds) {
            val entries = journalEntryDao.getJournalEntriesForAccount(expenseAccountId)
                .filter { it.transactionDate >= startDate && it.transactionDate <= endDate }

            for (entry in entries) {
                if (entry.debitAccountId == expenseAccountId) {
                    // The credited account is the recipient
                    val creditedAccount = accountDao.getAccountById(entry.creditAccountId)
                    if (creditedAccount != null) {
                        recipients[creditedAccount.name] = recipients.getOrDefault(creditedAccount.name, 0.0) + entry.amount
                    }
                }
            }
        }

        return recipients.map { entry ->
            RecipientBreakdown(entry.key, entry.value)
        }.sortedByDescending { it.totalAmount }
    }

    // Get income sources (debited accounts when income is credited)
    suspend fun getIncomeSources(startDate: Long, endDate: Long): List<IncomeSourceBreakdown> {
        val incomeAccounts = accountDao.getAccountsByType(AccountType.INCOME)
        val incomeAccountIds = incomeAccounts.map { it.id }

        // Get all journal entries where an income account is credited
        val sources = mutableMapOf<String, Double>()

        for (incomeAccountId in incomeAccountIds) {
            val entries = journalEntryDao.getJournalEntriesForAccount(incomeAccountId)
                .filter { it.transactionDate >= startDate && it.transactionDate <= endDate }

            for (entry in entries) {
                if (entry.creditAccountId == incomeAccountId) {
                    // The debited account is the source
                    val debitedAccount = accountDao.getAccountById(entry.debitAccountId)
                    if (debitedAccount != null) {
                        sources[debitedAccount.name] = sources.getOrDefault(debitedAccount.name, 0.0) + entry.amount
                    }
                }
            }
        }

        return sources.map { entry ->
            IncomeSourceBreakdown(entry.key, entry.value)
        }.sortedByDescending { it.totalAmount }
    }
}

data class RecipientBreakdown(
    val recipientName: String,
    val totalAmount: Double
)

data class IncomeSourceBreakdown(
    val sourceName: String,
    val totalAmount: Double
)

data class TransactionSummary(
    val totalIncome: Double,
    val totalExpenses: Double,
    val netAmount: Double,
    val expensesByCategory: Map<String, Double>,
    val incomeBySource: Map<String, Double>
)

data class BalanceSheet(
    val assets: List<AccountBalance>,
    val liabilities: List<AccountBalance>,
    val equity: List<AccountBalance>,
    val asOfDate: Long
) {
    val totalAssets: Double get() = assets.sumOf { it.balance }
    val totalLiabilities: Double get() = liabilities.sumOf { it.balance }
    val totalEquity: Double get() = equity.sumOf { it.balance }
}

data class IncomeStatement(
    val income: List<AccountBalance>,
    val expenses: List<AccountBalance>,
    val totalIncome: Double,
    val totalExpenses: Double,
    val netIncome: Double,
    val startDate: Long,
    val endDate: Long
)