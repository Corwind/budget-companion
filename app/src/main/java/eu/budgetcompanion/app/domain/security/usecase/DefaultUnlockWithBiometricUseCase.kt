package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.KeystoreKeyWrapper
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository

class DefaultUnlockWithBiometricUseCase(
    private val keystore: KeystoreKeyWrapper,
    private val repository: ProfileRepository,
) : UnlockWithBiometricUseCase {

    override suspend fun unlock(profileId: Long): ByteArray? {
        if (!keystore.isAvailable()) return null
        val wrapped = repository.getCredentials(profileId)?.biometricWrappedDek ?: return null
        return keystore.unwrap(wrapped)
    }
}
