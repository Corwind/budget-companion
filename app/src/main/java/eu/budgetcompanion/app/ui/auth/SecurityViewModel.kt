package eu.budgetcompanion.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.domain.security.model.UnlockResult
import eu.budgetcompanion.app.security.SecurityContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Unlock outcome surfaced to [AuthFlow]. [Idle] means no attempt has been made yet. */
sealed interface UnlockUiState {
    data object Idle : UnlockUiState
    data class Success(val profileId: Long, val dek: ByteArray) : UnlockUiState
    data class WrongPin(val remainingBeforeLockout: Int) : UnlockUiState
    data class LockedOut(val untilEpochMs: Long) : UnlockUiState
    data object Wiped : UnlockUiState
}

/** Pre-unlock ViewModel: profile listing plus the create/unlock actions used by [AuthFlow]. */
class SecurityViewModel(private val securityContainer: SecurityContainer) : ViewModel() {

    val profiles: StateFlow<List<Profile>> = securityContainer.profileRepository
        .observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _unlockState = MutableStateFlow<UnlockUiState>(UnlockUiState.Idle)
    val unlockState: StateFlow<UnlockUiState> = _unlockState.asStateFlow()

    fun resetUnlockState() {
        _unlockState.value = UnlockUiState.Idle
    }

    fun createProfile(name: String, pin: CharArray, onDek: (profileId: Long, dek: ByteArray) -> Unit) {
        viewModelScope.launch {
            val profile = securityContainer.createProfileUseCase.create(name, pin)
            when (val result = securityContainer.unlockProfileUseCase.unlockWithPin(profile.id, pin)) {
                is UnlockResult.Success -> onDek(profile.id, result.dek)
                else -> Unit
            }
        }
    }

    fun unlockWithPin(profileId: Long, pin: CharArray) {
        viewModelScope.launch {
            _unlockState.value = when (val result = securityContainer.unlockProfileUseCase.unlockWithPin(profileId, pin)) {
                is UnlockResult.Success -> UnlockUiState.Success(profileId, result.dek)
                is UnlockResult.WrongPin -> UnlockUiState.WrongPin(result.remainingBeforeLockout)
                is UnlockResult.LockedOut -> UnlockUiState.LockedOut(result.untilEpochMs)
                is UnlockResult.Wiped -> UnlockUiState.Wiped
            }
        }
    }
}
