package eu.budgetcompanion.app.domain.model

data class WidgetConfig(
    val id: Long = 0,
    val type: WidgetType,
    val position: Int,
)

enum class WidgetType {
    PIE_CATEGORY,
    BAR_CATEGORY,
    NEEDS_WANTS_CHART,
    TEXT_NEEDS_WANTS,
    TEXT_CATEGORIES,
    TEXT_MONTHLY,
    TEXT_ANNUAL,
}
