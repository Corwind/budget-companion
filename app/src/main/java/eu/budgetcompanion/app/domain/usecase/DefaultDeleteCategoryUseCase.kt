package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

class DefaultDeleteCategoryUseCase(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
) : DeleteCategoryUseCase {

    override suspend fun delete(categoryId: Long) {
        transactionRepository.clearCategory(categoryId)
        categoryRepository.delete(categoryId)
    }
}
