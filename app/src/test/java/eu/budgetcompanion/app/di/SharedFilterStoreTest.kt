package eu.budgetcompanion.app.di

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.filter.SharedFilter
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SharedFilterStoreTest {

    @Test
    fun `defaults to all accounts, all time`() {
        val store = SharedFilterStore()

        assertThat(store.filter.value).isEqualTo(SharedFilter())
    }

    @Test
    fun `update replaces the current filter`() {
        val store = SharedFilterStore()
        val filter = SharedFilter(accountIds = setOf(1L, 2L))

        store.update(filter)

        assertThat(store.filter.value).isEqualTo(filter)
    }

    @Test
    fun `independent collectors observe the same emission, simulating two screens sharing state`() = runTest {
        val store = SharedFilterStore()
        val seenByScreenA = mutableListOf<SharedFilter>()
        val seenByScreenB = mutableListOf<SharedFilter>()

        val jobA = launch { store.filter.collect { seenByScreenA.add(it) } }
        val jobB = launch { store.filter.collect { seenByScreenB.add(it) } }

        advanceUntilIdle()
        val newFilter = SharedFilter(accountIds = setOf(5L))
        store.update(newFilter)
        advanceUntilIdle()

        jobA.cancel()
        jobB.cancel()

        assertThat(seenByScreenA.last()).isEqualTo(newFilter)
        assertThat(seenByScreenB.last()).isEqualTo(newFilter)
    }
}
