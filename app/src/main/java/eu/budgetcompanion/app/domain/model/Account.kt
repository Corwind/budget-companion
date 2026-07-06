package eu.budgetcompanion.app.domain.model

/** A user-owned account whose transactions are tracked. Amounts are single-currency (EUR in v1). */
data class Account(
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    val currency: String = "EUR",
)

enum class AccountType {
    CHECKING,
    SAVINGS,
    CARD,
    CASH,
    OTHER,
}
