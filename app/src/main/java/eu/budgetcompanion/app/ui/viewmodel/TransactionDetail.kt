package eu.budgetcompanion.app.ui.viewmodel

import eu.budgetcompanion.app.domain.model.Transaction

/** The "merchant, or transfer target account" line shown in the transaction detail view. */
data class MerchantOrTransferInfo(val label: String, val value: String)

private const val MERCHANT_LABEL = "Merchant"
private const val TRANSFER_ACCOUNT_LABEL = "Other account"
private const val NOT_AVAILABLE = "Not available"
private const val UNKNOWN_TRANSFER_ACCOUNT = "Unknown"

/**
 * Resolves what to show for "merchant if available, otherwise the other account for a detected
 * transfer" on a transaction's detail view. [transferAccountName] is the already-resolved name of
 * the account on the other side of [transaction]'s transfer pair (null when the transaction isn't
 * a transfer, or its pair couldn't be resolved).
 */
fun resolveMerchantOrTransferInfo(transaction: Transaction, transferAccountName: String?): MerchantOrTransferInfo {
    transaction.normalizedMerchant?.let { return MerchantOrTransferInfo(MERCHANT_LABEL, it) }
    if (transaction.isTransfer && transaction.transferPairId != null) {
        return MerchantOrTransferInfo(TRANSFER_ACCOUNT_LABEL, transferAccountName ?: UNKNOWN_TRANSFER_ACCOUNT)
    }
    return MerchantOrTransferInfo(MERCHANT_LABEL, NOT_AVAILABLE)
}
