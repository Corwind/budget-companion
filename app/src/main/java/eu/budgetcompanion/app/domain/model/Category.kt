package eu.budgetcompanion.app.domain.model

/**
 * Included in the schema from Phase 1 so transactions can reference it, but categorization
 * logic (rules, learn-from-correction) lands in Phase 2.
 */
data class Category(
    val id: Long = 0,
    val name: String,
    val type: CategoryType,
    val parentId: Long? = null,
)

enum class CategoryType {
    NECESSARY,
    UNNECESSARY,
    INCOME,
    SAVINGS,
    TRANSFER,
}
