package eu.budgetcompanion.app.data.transfer

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import org.junit.Test
import java.time.LocalDate

class DefaultTransferDetectorTest {

    private val detector = DefaultTransferDetector()

    private fun tx(
        id: Long,
        accountId: Long,
        date: LocalDate,
        amountCents: Long,
        isTransfer: Boolean = false,
    ) = Transaction(
        id = id,
        accountId = accountId,
        date = date,
        amountCents = amountCents,
        rawDescription = "tx-$id",
        dedupKey = "dedup-$id",
        isTransfer = isTransfer,
    )

    @Test
    fun `clean unique pair auto-links with correct outgoing and incoming`() {
        val out = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val inc = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500)

        val result = detector.detect(listOf(out, inc), windowDays = 3)

        assertThat(result.autoLink).hasSize(1)
        assertThat(result.autoLink[0].outgoing).isEqualTo(out)
        assertThat(result.autoLink[0].incoming).isEqualTo(inc)
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `same account opposite amounts do not pair`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = 500)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `unequal magnitude does not pair`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 501)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `outside window does not pair`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 5), amountCents = 500)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `boundary equal to windowDays links`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 4), amountCents = 500)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).hasSize(1)
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `greater than windowDays does not link`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 5), amountCents = 500)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `transaction with two candidate partners makes all related edges ambiguous`() {
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500)
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val c = tx(3, accountId = 30, date = LocalDate.of(2024, 1, 2), amountCents = -500)

        val result = detector.detect(listOf(a, b, c), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).hasSize(2)
        val pairs = result.ambiguous.map { it.outgoing.id to it.incoming.id }
        assertThat(pairs).containsExactly(1L to 2L, 3L to 2L)
    }

    @Test
    fun `zero amount transactions are ignored`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = 0)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 0)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `already transfer transactions are ignored`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500, isTransfer = true)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500, isTransfer = true)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `dayGap computed correctly including same day`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500)

        val result = detector.detect(listOf(a, b), windowDays = 3)

        assertThat(result.autoLink[0].outgoing.id).isEqualTo(1L)
        val dayGapCheck = detector.detect(
            listOf(
                tx(3, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -700),
                tx(4, accountId = 40, date = LocalDate.of(2024, 1, 3), amountCents = 700),
                tx(5, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -700),
            ),
            windowDays = 3,
        )
        assertThat(dayGapCheck.ambiguous.map { it.dayGap }).containsExactly(2, 2)
    }

    @Test
    fun `ambiguous candidates sorted by dayGap ascending`() {
        val hub = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = 500)
        val far = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 4), amountCents = -500)
        val near = tx(3, accountId = 30, date = LocalDate.of(2024, 1, 2), amountCents = -500)
        val mid = tx(4, accountId = 40, date = LocalDate.of(2024, 1, 3), amountCents = -500)

        val result = detector.detect(listOf(hub, far, near, mid), windowDays = 5)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous.map { it.dayGap }).isEqualTo(listOf(1, 2, 3))
        assertThat(result.ambiguous.map { it.outgoing.id }).isEqualTo(listOf(3L, 4L, 2L))
    }

    @Test
    fun `empty input returns empty result`() {
        val result = detector.detect(emptyList(), windowDays = 3)

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).isEmpty()
    }

    @Test
    fun `multiple independent unique pairs all auto-link`() {
        val a1 = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val a2 = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500)
        val b1 = tx(3, accountId = 30, date = LocalDate.of(2024, 2, 1), amountCents = -900)
        val b2 = tx(4, accountId = 40, date = LocalDate.of(2024, 2, 2), amountCents = 900)

        val result = detector.detect(listOf(a1, a2, b1, b2), windowDays = 3)

        assertThat(result.autoLink).hasSize(2)
        assertThat(result.ambiguous).isEmpty()
        val pairs = result.autoLink.map { it.outgoing.id to it.incoming.id }
        assertThat(pairs).containsExactly(1L to 2L, 3L to 4L)
    }

    @Test
    fun `does not mutate input list`() {
        val a = tx(1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500)
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500)
        val input = listOf(a, b)

        detector.detect(input, windowDays = 3)

        assertThat(input).containsExactly(a, b).inOrder()
    }
}
