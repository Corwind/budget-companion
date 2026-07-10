package eu.budgetcompanion.app.domain.filter

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test

class SharedFilterTest {

    private val today = LocalDate.of(2026, 6, 15)

    @Test
    fun `AllTime always contains any date`() {
        assertThat(Timeframe.AllTime.contains(LocalDate.of(2000, 1, 1), today)).isTrue()
        assertThat(Timeframe.AllTime.contains(LocalDate.of(2099, 12, 31), today)).isTrue()
    }

    @Test
    fun `ThisMonth contains only dates in the same year and month, including boundaries`() {
        assertThat(Timeframe.ThisMonth.contains(LocalDate.of(2026, 6, 1), today)).isTrue()
        assertThat(Timeframe.ThisMonth.contains(LocalDate.of(2026, 6, 30), today)).isTrue()
        assertThat(Timeframe.ThisMonth.contains(LocalDate.of(2026, 5, 31), today)).isFalse()
        assertThat(Timeframe.ThisMonth.contains(LocalDate.of(2026, 7, 1), today)).isFalse()
        assertThat(Timeframe.ThisMonth.contains(LocalDate.of(2025, 6, 15), today)).isFalse()
    }

    @Test
    fun `ThisYear contains only dates in the same year, including boundaries`() {
        assertThat(Timeframe.ThisYear.contains(LocalDate.of(2026, 1, 1), today)).isTrue()
        assertThat(Timeframe.ThisYear.contains(LocalDate.of(2026, 12, 31), today)).isTrue()
        assertThat(Timeframe.ThisYear.contains(LocalDate.of(2025, 12, 31), today)).isFalse()
        assertThat(Timeframe.ThisYear.contains(LocalDate.of(2027, 1, 1), today)).isFalse()
    }

    @Test
    fun `Custom range is inclusive of both boundary dates`() {
        val custom = Timeframe.Custom(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))

        assertThat(custom.contains(LocalDate.of(2026, 3, 1))).isTrue()
        assertThat(custom.contains(LocalDate.of(2026, 3, 31))).isTrue()
        assertThat(custom.contains(LocalDate.of(2026, 2, 28))).isFalse()
        assertThat(custom.contains(LocalDate.of(2026, 4, 1))).isFalse()
    }

    @Test
    fun `null accountIds means all accounts`() {
        val filter = SharedFilter(accountIds = null)

        assertThat(filter.matchesAccount(1L)).isTrue()
        assertThat(filter.matchesAccount(999L)).isTrue()
    }

    @Test
    fun `empty accountIds means no accounts match, distinct from null`() {
        val filter = SharedFilter(accountIds = emptySet())

        assertThat(filter.matchesAccount(1L)).isFalse()
    }

    @Test
    fun `non-empty accountIds matches only the listed accounts`() {
        val filter = SharedFilter(accountIds = setOf(1L, 2L))

        assertThat(filter.matchesAccount(1L)).isTrue()
        assertThat(filter.matchesAccount(2L)).isTrue()
        assertThat(filter.matchesAccount(3L)).isFalse()
    }
}
