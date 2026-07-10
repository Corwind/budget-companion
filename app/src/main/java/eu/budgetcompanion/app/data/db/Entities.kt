package eu.budgetcompanion.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entities are plain-primitive rows; conversion to/from domain models (enums, [Char],
 * [java.time.LocalDate]) lives in the repository mappers, keeping domain models framework-free.
 */

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val currency: String,
    val bankProfileId: Long? = null,
    val accountNumber: String? = null,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("accountId"),
        Index(value = ["accountId", "dedupKey"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    /** Epoch-second representation of [eu.budgetcompanion.app.domain.model.Transaction.bookedAt], null when unknown. */
    val bookedAtEpochSecond: Long? = null,
    val categoryManuallySet: Boolean = false,
    val needsWantsManuallySet: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: String,
    val parentId: Long?,
)

@Entity(
    tableName = "category_rules",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("categoryId")],
)
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val matcherType: String,
    val pattern: String,
    val categoryId: Long,
    val priority: Int,
    val enabled: Boolean,
)

@Entity(
    tableName = "import_batches",
    indices = [Index("checksum")],
)
data class ImportBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val fileName: String,
    val importedAtEpochMs: Long,
    val checksum: String,
    val bankProfileId: Long?,
    val rowCount: Int,
)

@Entity(tableName = "widget_configs")
data class WidgetConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val position: Int,
)

@Entity(tableName = "bank_profiles")
data class BankProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankName: String,
    val delimiter: String,
    val decimalSeparator: String,
    val groupingSeparator: String?,
    val dateFormat: String,
    val charset: String,
    val hasHeader: Boolean,
    val headerMarker: String?,
    val amountMode: String,
    val dateColumn: Int,
    val descriptionColumn: Int,
    val amountColumn: Int?,
    val debitColumn: Int?,
    val creditColumn: Int?,
    val currencySymbol: String? = null,
    val sectionTerminator: String? = null,
)
