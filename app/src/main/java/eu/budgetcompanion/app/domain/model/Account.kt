package eu.budgetcompanion.app.domain.model

/** A user-owned account whose transactions are tracked. Amounts are single-currency (EUR in v1). */
data class Account(
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    val currency: String = "EUR",
    /** The supported bank this account belongs to (a BankProfile id). Required at creation. */
    val bankProfileId: Long? = null,
    /** The bank's account number, if known — used to auto-detect the target account on import. */
    val accountNumber: String? = null,
)

enum class AccountType {
    CHECKING,
    SAVINGS,
    CARD,
    CASH,
    OTHER,
}
