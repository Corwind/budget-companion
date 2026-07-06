package eu.budgetcompanion.app.data.dedup

import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.dedup.KeyedTransaction
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import java.security.MessageDigest

class DefaultDeduplicator : Deduplicator {

    override fun fileChecksum(bytes: ByteArray): String = sha256Hex(bytes)

    override fun dedupKey(accountId: Long, transaction: ParsedTransaction): String {
        val joined = listOf(
            accountId.toString(),
            transaction.date.toString(),
            transaction.amountCents.toString(),
            normalizeDescription(transaction.rawDescription),
        ).joinToString(FIELD_SEPARATOR)
        return sha256Hex(joined.toByteArray(Charsets.UTF_8))
    }

    override fun selectNew(
        accountId: Long,
        parsed: List<ParsedTransaction>,
        existingKeys: Set<String>,
    ): List<KeyedTransaction> =
        parsed
            .map { KeyedTransaction(it, dedupKey(accountId, it)) }
            .filter { it.dedupKey !in existingKeys }

    private fun normalizeDescription(description: String): String =
        description.trim().replace(WHITESPACE_RUN, " ").uppercase()

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) {
                val v = b.toInt() and 0xFF
                append(HEX_CHARS[v ushr 4])
                append(HEX_CHARS[v and 0x0F])
            }
        }
    }

    private companion object {
        const val FIELD_SEPARATOR = "|"
        val WHITESPACE_RUN = Regex("\\s+")
        const val HEX_CHARS = "0123456789abcdef"
    }
}
