package eu.budgetcompanion.app.domain.model

/** Records one statement import. [checksum] of the source file powers whole-file dedup. */
data class ImportBatch(
    val id: Long = 0,
    val accountId: Long,
    val fileName: String,
    val importedAtEpochMs: Long,
    val checksum: String,
    val bankProfileId: Long? = null,
    val rowCount: Int,
)
