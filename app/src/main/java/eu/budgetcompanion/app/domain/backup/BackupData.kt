package eu.budgetcompanion.app.domain.backup

import kotlinx.serialization.Serializable

/**
 * The serializable snapshot of a profile's data for encrypted export/import. Ids are preserved so a
 * restore into a fresh (empty) profile keeps all cross-references (accountId, categoryId,
 * transferPairId, ...) valid without remapping. [version] guards forward/backward compatibility.
 *
 * ImportBatch history is intentionally omitted — it is dedup bookkeeping (no foreign keys point to
 * it) and is regenerated on future imports.
 */
@Serializable
data class BackupData(
    val version: Int = CURRENT_VERSION,
    val exportedAtEpochMs: Long,
    val accounts: List<BackupAccount>,
    val categories: List<BackupCategory>,
    val categoryRules: List<BackupCategoryRule>,
    val bankProfiles: List<BackupBankProfile>,
    val transactions: List<BackupTransaction>,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class BackupAccount(
    val id: Long,
    val name: String,
    val type: String,
    val currency: String,
    val bankProfileId: Long? = null,
    val accountNumber: String? = null,
)

@Serializable
data class BackupCategory(val id: Long, val name: String, val color: String, val parentId: Long?)

@Serializable
data class BackupCategoryRule(
    val id: Long,
    val matcherType: String,
    val pattern: String,
    val categoryId: Long,
    val priority: Int,
    val enabled: Boolean,
)

@Serializable
data class BackupBankProfile(
    val id: Long,
    val bankName: String,
    val delimiter: String,
    val decimalSeparator: String,
    val groupingSeparator: String?,
    val dateFormat: String,
    val charset: String,
    val hasHeader: Boolean,
    val headerMarker: String? = null,
    val amountMode: String,
    val dateColumn: Int,
    val descriptionColumn: Int,
    val amountColumn: Int?,
    val debitColumn: Int?,
    val creditColumn: Int?,
    val currencySymbol: String? = null,
    val sectionTerminator: String? = null,
)

@Serializable
data class BackupTransaction(
    val id: Long,
    val accountId: Long,
    val dateEpochDay: Long,
    val amountCents: Long,
    val rawDescription: String,
    val normalizedMerchant: String?,
    val categoryId: Long?,
    val needsWantsTag: String? = null,
    val isTransfer: Boolean,
    val transferPairId: Long?,
    val sourceBatchId: Long?,
    val dedupKey: String,
    val bookedAtEpochSecond: Long? = null,
    val categoryManuallySet: Boolean = false,
    val needsWantsManuallySet: Boolean = false,
)
