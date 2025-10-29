package com.ash.mindfulmetrics.data.service

import com.ash.mindfulmetrics.data.model.TransactionType
import java.util.regex.Pattern

data class ParsedTransaction(
    val amount: Double,
    val transactionType: TransactionType,
    val merchant: String?,
    val balance: Double?,
    val fee: Double?,
    val tax: Double?,
    val transactionId: String?,
    val category: String,
    val description: String
)

class SmsParserService {

    companion object {
        // Amount extraction patterns - handles various formats
        private val AMOUNT_PATTERNS = listOf(
            Pattern.compile("UGX\\s*([\\d,]+\\.?\\d*)"),
            Pattern.compile("USh\\s*([\\d,]+\\.?\\d*)"),
            Pattern.compile("([\\d,]+\\.?\\d*)\\s*UGX", Pattern.CASE_INSENSITIVE)
        )

        // Balance patterns
        private val BALANCE_PATTERNS = listOf(
            Pattern.compile("balance.*?UGX\\s*([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Bal\\s*UGX\\s*([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("New balance.*?([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE)
        )

        // Fee patterns
        private val FEE_PATTERNS = listOf(
            Pattern.compile("Fee:?\\s*UGX\\s*([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Charge\\s*UGX\\s*([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE)
        )

        // Tax patterns
        private val TAX_PATTERNS = listOf(
            Pattern.compile("Tax:?\\s*UGX\\s*([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE)
        )

        // Transaction ID patterns
        private val TRANSACTION_ID_PATTERNS = listOf(
            Pattern.compile("ID:?\\s*([\\d]+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("TID\\s*([\\d]+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Transaction ID:?\\s*([\\d]+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("ref\\.?\\s*([\\d]+)", Pattern.CASE_INSENSITIVE)
        )

        // Merchant/recipient patterns
        private val MERCHANT_PATTERNS = listOf(
            // Bank card transactions
            Pattern.compile("at\\s+([A-Z][A-Za-z0-9\\s]+?)\\s+on\\s+\\d{4}-\\d{2}-\\d{2}"),
            // MTN payments
            Pattern.compile("to\\s+([A-Z][A-Za-z\\s]+?)[,\\s]+\\d{12}"),
            Pattern.compile("paid\\s+UGX.*?to\\s+([A-Z][A-Za-z\\s]+?)\\s+on\\s+\\d{4}"),
            // Airtel payments
            Pattern.compile("to\\s+([A-Za-z\\s&]+?)\\s+Charge"),
            Pattern.compile("to\\s+([A-Z][A-Za-z\\s]+?)\\s+\\d{10}"),
            // Deposits from
            Pattern.compile("from\\s+([A-Z][A-Za-z\\s&.]+?)\\s*\\.?\\s+on\\s+\\d{4}"),
            Pattern.compile("from\\s+([A-Z][A-Za-z\\s&.]+?)\\s*\\.?\\s+Bal\\s+UGX", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Source:\\s+([A-Za-z\\s]+)\\."),
            Pattern.compile("DEPOSIT.*?from\\s+([A-Z][A-Za-z\\s&.]+?)\\.", Pattern.CASE_INSENSITIVE)
        )
    }

    fun parseMessage(sender: String, messageBody: String): ParsedTransaction? {
        // Determine provider/bank
        return when {
            isStandardCharteredBank(sender) -> parseStandardCharteredMessage(messageBody)
            isMTNMobileMoney(sender) -> parseMTNMessage(messageBody)
            isAirtelMoney(sender) -> parseAirtelMessage(messageBody)
            else -> null
        }
    }

    private fun isStandardCharteredBank(sender: String): Boolean {
        val senderLower = sender.lowercase()
        return senderLower.contains("stanchart") ||
                senderLower.contains("scb") ||
                senderLower.contains("standard") ||
                senderLower.contains("chartered") ||
                senderLower.contains("stanbic")
    }

    private fun isMTNMobileMoney(sender: String): Boolean {
        val senderLower = sender.lowercase()
        return senderLower.contains("mtn") ||
                senderLower.contains("166") ||
                senderLower.contains("momo") ||
                senderLower.contains("mobile money")
    }

    private fun isAirtelMoney(sender: String): Boolean {
        val senderLower = sender.lowercase()
        return senderLower.contains("airtel") ||
                senderLower.contains("185") ||
                senderLower.contains("airtelmoney")
    }

    private fun parseStandardCharteredMessage(body: String): ParsedTransaction? {
        return when {
            // Card transactions (expenses)
            body.contains("transaction was made on card", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val merchant = extractMerchant(body) ?: "Card Purchase"
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = merchant,
                    balance = null,
                    fee = null,
                    tax = null,
                    transactionId = null,
                    category = categorizeMerchant(merchant),
                    description = "Card payment at $merchant"
                )
            }
            // Deposits (income)
            body.contains("deposited", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val source = extractMerchant(body) ?: "Bank Deposit"
                val balance = extractBalance(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.INCOME,
                    merchant = source,
                    balance = balance,
                    fee = null,
                    tax = null,
                    transactionId = null,
                    category = "Bank Deposit",
                    description = "Deposit from $source"
                )
            }
            // ATM withdrawals (expenses)
            body.contains("withdrawn", ignoreCase = true) && body.contains("ATM", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val balance = extractBalance(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = "ATM Withdrawal",
                    balance = balance,
                    fee = null,
                    tax = null,
                    transactionId = null,
                    category = "ATM Withdrawal",
                    description = "ATM cash withdrawal"
                )
            }
            // Bank transfer to mobile money
            body.contains("to MTN MobileMoney", ignoreCase = true) ||
            body.contains("to MTN Mobile Money", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = "MTN Mobile Money",
                    balance = null,
                    fee = null,
                    tax = null,
                    transactionId = transactionId,
                    category = "Bank Transfer",
                    description = "Transfer to MTN Mobile Money"
                )
            }
            else -> null
        }
    }

    private fun parseMTNMessage(body: String): ParsedTransaction? {
        return when {
            // Withdrawals (expenses)
            body.contains("You have withdrawn", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val fee = extractFee(body)
                val tax = extractTax(body)
                val balance = extractBalance(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = "MTN Withdrawal",
                    balance = balance,
                    fee = fee,
                    tax = tax,
                    transactionId = null,
                    category = "Mobile Money Withdrawal",
                    description = "Cash withdrawal"
                )
            }
            // Sent money (expenses)
            body.contains("You have sent", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val recipient = extractMerchant(body) ?: "Unknown Recipient"
                val fee = extractFee(body)
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = recipient,
                    balance = balance,
                    fee = fee,
                    tax = null,
                    transactionId = transactionId,
                    category = "Money Transfer",
                    description = "Sent to $recipient"
                )
            }
            // Payments (expenses)
            body.contains("You have paid", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val merchant = extractMerchant(body) ?: "Payment"
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = merchant,
                    balance = balance,
                    fee = null,
                    tax = null,
                    transactionId = transactionId,
                    category = categorizeMerchant(merchant),
                    description = "Payment to $merchant"
                )
            }
            // Received money (income)
            body.contains("You have received", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val sender = extractMerchant(body) ?: "Unknown Sender"
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.INCOME,
                    merchant = sender,
                    balance = balance,
                    fee = null,
                    tax = null,
                    transactionId = transactionId,
                    category = if (sender.contains("BANK", ignoreCase = true)) "Bank Transfer" else "Money Received",
                    description = "Received from $sender"
                )
            }
            // Loan repayment (expenses)
            body.contains("repay your OVERDRAFT", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = "MTN MoMo",
                    balance = null,
                    fee = null,
                    tax = null,
                    transactionId = transactionId,
                    category = "Loan Repayment",
                    description = "Overdraft repayment"
                )
            }
            else -> null
        }
    }

    private fun parseAirtelMessage(body: String): ParsedTransaction? {
        return when {
            // Withdrawals (expenses)
            body.contains("WITHDRAWN", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val fee = extractFee(body)
                val tax = extractTax(body)
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = "Airtel Withdrawal",
                    balance = balance,
                    fee = fee,
                    tax = tax,
                    transactionId = transactionId,
                    category = "Mobile Money Withdrawal",
                    description = "Cash withdrawal"
                )
            }
            // Cash deposits (income)
            body.contains("CASH DEPOSIT", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val source = extractMerchant(body) ?: "Cash Deposit"
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.INCOME,
                    merchant = source,
                    balance = balance,
                    fee = null,
                    tax = null,
                    transactionId = transactionId,
                    category = if (source.contains("MTN", ignoreCase = true)) "Mobile Money Transfer" else "Cash Deposit",
                    description = "Deposit from $source"
                )
            }
            // Payments (expenses)
            body.contains("PAID", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val merchant = extractMerchant(body) ?: "Payment"
                val fee = extractFee(body)
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = merchant,
                    balance = balance,
                    fee = fee,
                    tax = null,
                    transactionId = transactionId,
                    category = categorizeMerchant(merchant),
                    description = "Payment to $merchant"
                )
            }
            // Sent money (expenses)
            body.contains("SENT", ignoreCase = true) -> {
                val amount = extractAmount(body) ?: return null
                val recipient = extractMerchant(body) ?: "Unknown Recipient"
                val fee = extractFee(body)
                val balance = extractBalance(body)
                val transactionId = extractTransactionId(body)
                ParsedTransaction(
                    amount = amount,
                    transactionType = TransactionType.EXPENSE,
                    merchant = recipient,
                    balance = balance,
                    fee = fee,
                    tax = null,
                    transactionId = transactionId,
                    category = "Money Transfer",
                    description = "Sent to $recipient"
                )
            }
            else -> null
        }
    }

    private fun extractAmount(text: String): Double? {
        for (pattern in AMOUNT_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                val amountStr = matcher.group(1)?.replace(",", "") ?: continue
                return amountStr.toDoubleOrNull()
            }
        }
        return null
    }

    private fun extractBalance(text: String): Double? {
        for (pattern in BALANCE_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                val balanceStr = matcher.group(1)?.replace(",", "") ?: continue
                return balanceStr.toDoubleOrNull()
            }
        }
        return null
    }

    private fun extractFee(text: String): Double? {
        for (pattern in FEE_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                val feeStr = matcher.group(1)?.replace(",", "") ?: continue
                return feeStr.toDoubleOrNull()
            }
        }
        return null
    }

    private fun extractTax(text: String): Double? {
        for (pattern in TAX_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                val taxStr = matcher.group(1)?.replace(",", "") ?: continue
                return taxStr.toDoubleOrNull()
            }
        }
        return null
    }

    private fun extractTransactionId(text: String): String? {
        for (pattern in TRANSACTION_ID_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                return matcher.group(1)
            }
        }
        return null
    }

    private fun extractMerchant(text: String): String? {
        for (pattern in MERCHANT_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                return matcher.group(1)?.trim()
            }
        }
        return null
    }

    private fun categorizeMerchant(merchant: String): String {
        return when {
            // Entertainment & Subscriptions
            merchant.contains("GOOGLE", ignoreCase = true) ||
            merchant.contains("YOUTUBE", ignoreCase = true) ||
            merchant.contains("NETFLIX", ignoreCase = true) ||
            merchant.contains("SPOTIFY", ignoreCase = true) ||
            merchant.contains("DSTV", ignoreCase = true) ||
            merchant.contains("SHOWMAX", ignoreCase = true) ||
            merchant.contains("AMAZON", ignoreCase = true) ||
            merchant.contains("APPLE", ignoreCase = true) ||
            merchant.contains("DISNEY", ignoreCase = true) -> "Entertainment & Subscriptions"

            // Food & Dining
            merchant.contains("BAR", ignoreCase = true) ||
            merchant.contains("LIQUOR", ignoreCase = true) ||
            merchant.contains("RESTAURANT", ignoreCase = true) ||
            merchant.contains("CAFE", ignoreCase = true) ||
            merchant.contains("COFFEE", ignoreCase = true) ||
            merchant.contains("PIZZA", ignoreCase = true) ||
            merchant.contains("FOOD", ignoreCase = true) ||
            merchant.contains("JUMIA", ignoreCase = true) ||
            merchant.contains("GLOVO", ignoreCase = true) ||
            merchant.contains("UBER EATS", ignoreCase = true) -> "Food & Dining"

            // Software & Tools
            merchant.contains("CLAUDE", ignoreCase = true) ||
            merchant.contains("ANTHROPIC", ignoreCase = true) ||
            merchant.contains("OPENAI", ignoreCase = true) ||
            merchant.contains("AI", ignoreCase = true) ||
            merchant.contains("SOFTWARE", ignoreCase = true) ||
            merchant.contains("GITHUB", ignoreCase = true) ||
            merchant.contains("MICROSOFT", ignoreCase = true) ||
            merchant.contains("ADOBE", ignoreCase = true) -> "Software & Tools"

            // Transportation
            merchant.contains("UBER", ignoreCase = true) ||
            merchant.contains("BOLT", ignoreCase = true) ||
            merchant.contains("TAXI", ignoreCase = true) ||
            merchant.contains("FUEL", ignoreCase = true) ||
            merchant.contains("PETROL", ignoreCase = true) ||
            merchant.contains("SHELL", ignoreCase = true) ||
            merchant.contains("TOTAL", ignoreCase = true) -> "Transportation"

            // Utilities & Bills
            merchant.contains("UMEME", ignoreCase = true) ||
            merchant.contains("NWSC", ignoreCase = true) ||
            merchant.contains("ELECTRICITY", ignoreCase = true) ||
            merchant.contains("WATER", ignoreCase = true) ||
            merchant.contains("UTILITY", ignoreCase = true) -> "Utilities & Bills"

            // Shopping & Retail
            merchant.contains("SHOP", ignoreCase = true) ||
            merchant.contains("STORE", ignoreCase = true) ||
            merchant.contains("MART", ignoreCase = true) ||
            merchant.contains("SUPERMARKET", ignoreCase = true) ||
            merchant.contains("CARREFOUR", ignoreCase = true) ||
            merchant.contains("NAKUMATT", ignoreCase = true) -> "Shopping & Retail"

            // Health & Medical
            merchant.contains("HOSPITAL", ignoreCase = true) ||
            merchant.contains("CLINIC", ignoreCase = true) ||
            merchant.contains("PHARMACY", ignoreCase = true) ||
            merchant.contains("MEDICAL", ignoreCase = true) ||
            merchant.contains("DOCTOR", ignoreCase = true) ||
            merchant.contains("HEALTH", ignoreCase = true) -> "Health & Medical"

            // Bank & Financial Services
            merchant.contains("BANK", ignoreCase = true) ||
            merchant.contains("ATM", ignoreCase = true) ||
            merchant.contains("STANCHART", ignoreCase = true) ||
            merchant.contains("STANDARD CHARTERED", ignoreCase = true) ||
            merchant.contains("OVERDRAFT", ignoreCase = true) ||
            merchant.contains("LOAN", ignoreCase = true) -> "Bank & Financial Services"

            // Mobile Money & Transfers
            merchant.contains("MTN", ignoreCase = true) ||
            merchant.contains("AIRTEL", ignoreCase = true) ||
            merchant.contains("WITHDRAWAL", ignoreCase = true) ||
            merchant.contains("DEPOSIT", ignoreCase = true) ||
            merchant.contains("TRANSFER", ignoreCase = true) -> "Mobile Money & Transfers"

            else -> "Other"
        }
    }
}