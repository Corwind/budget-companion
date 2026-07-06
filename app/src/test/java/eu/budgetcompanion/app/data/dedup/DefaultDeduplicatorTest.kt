package eu.budgetcompanion.app.data.dedup

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import java.time.LocalDate
import org.junit.Test

class DefaultDeduplicatorTest {

    private val dedup = DefaultDeduplicator()

    private fun tx(
        date: LocalDate = LocalDate.of(2024, 1, 15),
        amountCents: Long = -1299,
        rawDescription: String = "Coffee Shop",
    ) = ParsedTransaction(date, amountCents, rawDescription)

    // --- fileChecksum ---

    @Test
    fun `fileChecksum is deterministic for identical bytes`() {
        val bytes = "hello world".toByteArray()
        assertThat(dedup.fileChecksum(bytes)).isEqualTo(dedup.fileChecksum("hello world".toByteArray()))
    }

    @Test
    fun `fileChecksum differs for different bytes`() {
        assertThat(dedup.fileChecksum("a".toByteArray()))
            .isNotEqualTo(dedup.fileChecksum("b".toByteArray()))
    }

    @Test
    fun `fileChecksum is lowercase hex of expected length`() {
        val checksum = dedup.fileChecksum("anything".toByteArray())
        assertThat(checksum).matches("[0-9a-f]{64}")
    }

    @Test
    fun `fileChecksum of empty bytes is the known sha256`() {
        assertThat(dedup.fileChecksum(ByteArray(0)))
            .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
    }

    // --- dedupKey determinism ---

    @Test
    fun `dedupKey is deterministic`() {
        assertThat(dedup.dedupKey(1L, tx())).isEqualTo(dedup.dedupKey(1L, tx()))
    }

    @Test
    fun `dedupKey is lowercase hex of expected length`() {
        assertThat(dedup.dedupKey(1L, tx())).matches("[0-9a-f]{64}")
    }

    // --- normalization collisions ---

    @Test
    fun `dedupKey collapses whitespace and ignores case`() {
        val a = dedup.dedupKey(1L, tx(rawDescription = "  Coffee   Shop  "))
        val b = dedup.dedupKey(1L, tx(rawDescription = "coffee shop"))
        assertThat(a).isEqualTo(b)
    }

    @Test
    fun `dedupKey normalizes tabs and newlines as whitespace`() {
        val a = dedup.dedupKey(1L, tx(rawDescription = "Coffee\tShop"))
        val b = dedup.dedupKey(1L, tx(rawDescription = "Coffee Shop"))
        assertThat(a).isEqualTo(b)
    }

    // --- field sensitivity ---

    @Test
    fun `dedupKey differs when amount differs`() {
        assertThat(dedup.dedupKey(1L, tx(amountCents = -1299)))
            .isNotEqualTo(dedup.dedupKey(1L, tx(amountCents = -1300)))
    }

    @Test
    fun `dedupKey differs when date differs`() {
        assertThat(dedup.dedupKey(1L, tx(date = LocalDate.of(2024, 1, 15))))
            .isNotEqualTo(dedup.dedupKey(1L, tx(date = LocalDate.of(2024, 1, 16))))
    }

    @Test
    fun `dedupKey differs when account differs`() {
        assertThat(dedup.dedupKey(1L, tx())).isNotEqualTo(dedup.dedupKey(2L, tx()))
    }

    @Test
    fun `dedupKey differs when description differs`() {
        assertThat(dedup.dedupKey(1L, tx(rawDescription = "Coffee Shop")))
            .isNotEqualTo(dedup.dedupKey(1L, tx(rawDescription = "Tea Shop")))
    }

    // --- selectNew ---

    @Test
    fun `selectNew returns empty for empty input`() {
        assertThat(dedup.selectNew(1L, emptyList(), emptySet())).isEmpty()
    }

    @Test
    fun `selectNew maps each parsed tx to its dedupKey`() {
        val t = tx()
        val result = dedup.selectNew(1L, listOf(t), emptySet())
        assertThat(result).hasSize(1)
        assertThat(result[0].transaction).isEqualTo(t)
        assertThat(result[0].dedupKey).isEqualTo(dedup.dedupKey(1L, t))
    }

    @Test
    fun `selectNew filters out transactions whose key is already present`() {
        val existing = tx(rawDescription = "Rent")
        val fresh = tx(rawDescription = "Groceries")
        val existingKeys = setOf(dedup.dedupKey(1L, existing))

        val result = dedup.selectNew(1L, listOf(existing, fresh), existingKeys)

        assertThat(result).hasSize(1)
        assertThat(result[0].transaction).isEqualTo(fresh)
    }

    @Test
    fun `selectNew preserves intra-file duplicates`() {
        val t = tx()
        val result = dedup.selectNew(1L, listOf(t, t), emptySet())
        assertThat(result).hasSize(2)
        assertThat(result[0].dedupKey).isEqualTo(result[1].dedupKey)
    }

    @Test
    fun `selectNew preserves input order`() {
        val a = tx(rawDescription = "A")
        val b = tx(rawDescription = "B")
        val c = tx(rawDescription = "C")
        val result = dedup.selectNew(1L, listOf(a, b, c), emptySet())
        assertThat(result.map { it.transaction }).containsExactly(a, b, c).inOrder()
    }

    @Test
    fun `selectNew returns empty when all keys already present`() {
        val a = tx(rawDescription = "A")
        val b = tx(rawDescription = "B")
        val existingKeys = setOf(dedup.dedupKey(1L, a), dedup.dedupKey(1L, b))
        assertThat(dedup.selectNew(1L, listOf(a, b), existingKeys)).isEmpty()
    }
}
