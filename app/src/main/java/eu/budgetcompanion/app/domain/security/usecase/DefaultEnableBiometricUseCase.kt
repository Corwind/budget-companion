package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.KeystoreKeyWrapper
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository

class DefaultEnableBiometricUseCase(
    private val keystore: KeystoreKeyWrapper,
    private val repository: ProfileRepository,
) : EnableBiometricUseCase {

    override suspend fun enable(profileId: Long, dek: ByteArray) {
        repository.setBiometricWrappedDek(profileId, keystore.wrap(dek))
    }
}
