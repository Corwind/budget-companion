package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.Kdf
import eu.budgetcompanion.app.domain.security.KeyWrapper
import eu.budgetcompanion.app.domain.security.WrongKeyException
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository
import java.security.SecureRandom

class DefaultChangePinUseCase(
    private val kdf: Kdf,
    private val keyWrapper: KeyWrapper,
    private val repository: ProfileRepository,
    private val randomBytes: (Int) -> ByteArray = { size ->
        ByteArray(size).also { bytes -> SecureRandom().nextBytes(bytes) }
    },
    private val saltLength: Int = 16,
) : ChangePinUseCase {

    override suspend fun changePin(profileId: Long, currentPin: CharArray, newPin: CharArray): Boolean {
        val creds = repository.getCredentials(profileId) ?: return false

        val currentKek = kdf.deriveKey(currentPin, creds.kdfSalt, KEY_LENGTH_BYTES)
        val dek = try {
            keyWrapper.unwrap(currentKek, creds.pinWrappedDek)
        } catch (e: WrongKeyException) {
            currentKek.fill(0)
            return false
        }

        try {
            val newSalt = randomBytes(saltLength)
            val newKek = kdf.deriveKey(newPin, newSalt, KEY_LENGTH_BYTES)
            try {
                val newWrapped = keyWrapper.wrap(newKek, dek)
                repository.updatePinCredentials(profileId, newSalt, newWrapped)
            } finally {
                newKek.fill(0)
            }
            return true
        } finally {
            currentKek.fill(0)
            dek.fill(0)
        }
    }

    private companion object {
        const val KEY_LENGTH_BYTES = 32
    }
}
