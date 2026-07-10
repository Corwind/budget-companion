package eu.budgetcompanion.app.domain.filter

import java.time.LocalDate

/**
 * The account + timeframe scope shared between the Transactions and Reports screens — set it on
 * either screen and the other reflects the same filter. `accountIds = null` means "all accounts";
 * an empty set means "no accounts" (matches nothing), which is a real, distinct state.
 */
data class SharedFilter(
    val accountIds: Set<Long>? = null,
    val timeframe: Timeframe = Timeframe.AllTime,
)

sealed interface Timeframe {
    data object AllTime : Timeframe
    data object ThisMonth : Timeframe
    data object ThisYear : Timeframe
    data class Custom(val start: LocalDate, val end: LocalDate) : Timeframe

    /** [today] is injectable for tests; defaults to the real current date at call sites. */
    fun contains(date: LocalDate, today: LocalDate = LocalDate.now()): Boolean = when (this) {
        AllTime -> true
        ThisMonth -> date.year == today.year && date.monthValue == today.monthValue
        ThisYear -> date.year == today.year
        is Custom -> !date.isBefore(start) && !date.isAfter(end)
    }
}

/** True when [accountId] is included by this filter. */
fun SharedFilter.matchesAccount(accountId: Long): Boolean = accountIds == null || accountId in accountIds
