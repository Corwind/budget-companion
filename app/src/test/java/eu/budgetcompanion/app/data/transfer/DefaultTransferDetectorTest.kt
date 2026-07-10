package eu.budgetcompanion.app.data.transfer

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DefaultTransferDetectorTest {

    private val detector = DefaultTransferDetector()

    private fun tx(
        id: Long,
        accountId: Long,
        date: LocalDate,
        amountCents: Long,
        isTransfer: Boolean = false,
        bookedAt: LocalDateTime? = null,
    ) = Transaction(
        id = id,
        accountId = accountId,
        date = date,
        amountCents = amountCents,
        rawDescription = "tx-$id",
        dedupKey = "dedup-$id",
        isTransfer = isTransfer,
        bookedAt = bookedAt,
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

    @Test
    fun `tight time match resolves one of two same-day same-amount pairs, other stays ambiguous`() {
        // Hub b (in, 500) has two same-day out candidates for the same amount: a (close in time,
        // within 20s) and c (same day but no timestamp). Day-based degree alone would make both
        // edges ambiguous (b has degree 2); the tight time match should promote (a, b) to auto-link
        // while (c, b) remains governed by the day-based rule and stays ambiguous.
        val a = tx(
            1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 0),
        )
        val b = tx(
            2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 10),
        )
        val c = tx(3, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -500)

        val result = detector.detect(listOf(a, b, c), windowDays = 3)

        assertThat(result.autoLink).hasSize(1)
        assertThat(result.autoLink[0].outgoing.id).isEqualTo(1L)
        assertThat(result.autoLink[0].incoming.id).isEqualTo(2L)
        assertThat(result.ambiguous).hasSize(1)
        assertThat(result.ambiguous[0].outgoing.id).isEqualTo(3L)
        assertThat(result.ambiguous[0].incoming.id).isEqualTo(2L)
    }

    @Test
    fun `timestamps exactly at 20 second boundary count as a tight match`() {
        val out = tx(
            1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 0),
        )
        val a = tx(
            2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 20),
        )
        val distinctAmountNoise = tx(3, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -500)

        // Without the extra noise candidate, this pair is already day-unique; add a second
        // same-amount, same-day, no-timestamp candidate on the outgoing side so the day-based rule
        // alone would mark it ambiguous, isolating the boundary behaviour of the time rule.
        val result = detector.detect(listOf(out, a, distinctAmountNoise), windowDays = 3)

        assertThat(result.autoLink).hasSize(1)
        assertThat(result.autoLink[0].outgoing.id).isEqualTo(1L)
        assertThat(result.autoLink[0].incoming.id).isEqualTo(2L)
        assertThat(result.ambiguous).hasSize(1)
        assertThat(result.ambiguous[0].outgoing.id).isEqualTo(3L)
    }

    @Test
    fun `timestamps just outside the 20 second tolerance fall back to day-based rule`() {
        val a = tx(
            1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 0),
        )
        val b = tx(
            2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 21),
        )
        val c = tx(3, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -500)

        val result = detector.detect(listOf(a, b, c), windowDays = 3)

        // No tight time match anywhere: falls back to plain day-based degree counting, so both
        // edges sharing hub b remain ambiguous — exactly as before bookedAt existed.
        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).hasSize(2)
        val pairs = result.ambiguous.map { it.outgoing.id to it.incoming.id }
        assertThat(pairs).containsExactly(1L to 2L, 3L to 2L)
    }

    @Test
    fun `three way ambiguity resolves exactly one pair by time, others stay ambiguous`() {
        val hub = tx(
            1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = 500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 9, 0, 0),
        )
        val closeInTime = tx(
            2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 9, 0, 5),
        )
        val distantInTime = tx(
            3, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 18, 0, 0),
        )
        val noTimestamp = tx(4, accountId = 40, date = LocalDate.of(2024, 1, 1), amountCents = -500)

        val result = detector.detect(listOf(hub, closeInTime, distantInTime, noTimestamp), windowDays = 3)

        assertThat(result.autoLink).hasSize(1)
        assertThat(result.autoLink[0].outgoing.id).isEqualTo(2L)
        assertThat(result.autoLink[0].incoming.id).isEqualTo(1L)
        assertThat(result.ambiguous).hasSize(2)
        val pairs = result.ambiguous.map { it.outgoing.id to it.incoming.id }
        assertThat(pairs).containsExactly(3L to 1L, 4L to 1L)
    }

    @Test
    fun `pair missing bookedAt on one side behaves exactly as before`() {
        val a = tx(
            1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 0),
        )
        val b = tx(2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500)
        val c = tx(3, accountId = 30, date = LocalDate.of(2024, 1, 1), amountCents = -500)

        val result = detector.detect(listOf(a, b, c), windowDays = 3)

        // One side lacking bookedAt means the time rule cannot apply at all: plain day-based
        // degree counting governs, same as the pre-existing "two candidate partners" behaviour.
        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).hasSize(2)
        val pairs = result.ambiguous.map { it.outgoing.id to it.incoming.id }
        assertThat(pairs).containsExactly(1L to 2L, 3L to 2L)
    }

    @Test
    fun `two same-amount timestamped candidates not within tolerance stay governed by day-based rule alone`() {
        val a = tx(
            1, accountId = 10, date = LocalDate.of(2024, 1, 1), amountCents = -500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 0),
        )
        val b = tx(
            2, accountId = 20, date = LocalDate.of(2024, 1, 1), amountCents = 500,
            bookedAt = LocalDateTime.of(2024, 1, 1, 13, 0, 0),
        )

        val result = detector.detect(listOf(a, b), windowDays = 3)

        // Already day-unique (no other candidates), so it auto-links via the existing rule — the
        // distant timestamps must not force it into ambiguity.
        assertThat(result.autoLink).hasSize(1)
        assertThat(result.autoLink[0].outgoing.id).isEqualTo(1L)
        assertThat(result.autoLink[0].incoming.id).isEqualTo(2L)
        assertThat(result.ambiguous).isEmpty()
    }
}
