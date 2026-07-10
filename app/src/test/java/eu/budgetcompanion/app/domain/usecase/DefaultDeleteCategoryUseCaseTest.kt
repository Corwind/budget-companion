package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Category
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DefaultDeleteCategoryUseCaseTest {

    @Test
    fun `delete reassigns transactions on that category to Uncategorized before deleting it`() = runTest {
        val categoryRepository = FakeCategoryRepository()
        val transactionRepository = FakeTransactionRepository()
        val categoryId = categoryRepository.upsert(Category(name = "Dining", color = "#111111"))
        val useCase = DefaultDeleteCategoryUseCase(categoryRepository, transactionRepository)

        useCase.delete(categoryId)

        assertThat(transactionRepository.clearedCategoryIds).containsExactly(categoryId)
        assertThat(categoryRepository.getById(categoryId)).isNull()
    }

    @Test
    fun `delete of a category with no transactions is a no-op beyond the row delete`() = runTest {
        val categoryRepository = FakeCategoryRepository()
        val transactionRepository = FakeTransactionRepository()
        val categoryId = categoryRepository.upsert(Category(name = "Unused", color = "#222222"))
        val useCase = DefaultDeleteCategoryUseCase(categoryRepository, transactionRepository)

        useCase.delete(categoryId)

        assertThat(categoryRepository.getById(categoryId)).isNull()
        assertThat(transactionRepository.clearedCategoryIds).containsExactly(categoryId)
    }
}
