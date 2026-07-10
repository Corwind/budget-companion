package eu.budgetcompanion.app.domain.usecase

/** Deletes a category, reassigning any transactions on it to Uncategorized first. */
interface DeleteCategoryUseCase {
    suspend fun delete(categoryId: Long)
}
