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
                Account(name = "Utilities", accountType = AccountType.EXPENSE, description = "Electricity, water, internet"),
                Account(name = "Shopping", accountType = AccountType.EXPENSE, description = "General purchases"),
                Account(name = "Healthcare", accountType = AccountType.EXPENSE, description = "Medical expenses"),
                Account(name = "Entertainment", accountType = AccountType.EXPENSE, description = "Movies, games, leisure"),
                Account(name = "Transfer Fees", accountType = AccountType.EXPENSE, description = "Transaction fees"),
                Account(name = "Other Expenses", accountType = AccountType.EXPENSE, description = "Miscellaneous expenses")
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
            throw IllegalArgumentException("Invalid account names: $debitAccountName or $creditAccountName")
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

    suspend fun getAccountBalance(accountName: String, asOfDate: Long = System.currentTimeMillis()): Double {
        val account = accountDao.getAccountByName(accountName)
        return if (account != null) {
            journalEntryDao.getAccountBalance(account.id, asOfDate)
        } else {
            0.0
        }
    }
}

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