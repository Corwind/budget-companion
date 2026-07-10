package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.usecase.DeleteCategoryUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CategorySettingsUiState(
    val categories: List<Category> = emptyList(),
)

class CategorySettingsViewModel(
    private val categoryRepository: CategoryRepository,
    private val deleteCategoryUseCase: DeleteCategoryUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategorySettingsUiState())
    val uiState: StateFlow<CategorySettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            categoryRepository.observeAll().collect { categories ->
                _uiState.value = _uiState.value.copy(categories = categories)
            }
        }
    }

    fun addCategory(name: String, color: String) {
        viewModelScope.launch {
            categoryRepository.upsert(Category(name = name, color = color))
        }
    }

    fun updateCategory(id: Long, name: String, color: String) {
        viewModelScope.launch {
            val existing = _uiState.value.categories.firstOrNull { it.id == id } ?: return@launch
            categoryRepository.upsert(existing.copy(name = name, color = color))
        }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch {
            deleteCategoryUseCase.delete(id)
        }
    }
}
