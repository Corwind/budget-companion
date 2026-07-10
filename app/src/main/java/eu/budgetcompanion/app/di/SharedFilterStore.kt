package eu.budgetcompanion.app.di

import eu.budgetcompanion.app.domain.filter.SharedFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Session-scoped, in-memory holder for the account+timeframe filter shared between the
 * Transactions and Reports screens. Lives as long as the profile-scoped [AppContainer] does —
 * resets to the default (all accounts, all time) on app restart or re-lock, by design.
 */
class SharedFilterStore {
    private val _filter = MutableStateFlow(SharedFilter())
    val filter: StateFlow<SharedFilter> = _filter.asStateFlow()

    fun update(filter: SharedFilter) {
        _filter.value = filter
    }
}
