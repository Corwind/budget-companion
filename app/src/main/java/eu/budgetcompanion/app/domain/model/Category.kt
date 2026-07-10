package eu.budgetcompanion.app.domain.model

/** A pure label applied to transactions (e.g. "Transport"). Carries no income/expense/necessity judgment. */
data class Category(
    val id: Long = 0,
    val name: String,
    val color: String,
    val parentId: Long? = null,
)
