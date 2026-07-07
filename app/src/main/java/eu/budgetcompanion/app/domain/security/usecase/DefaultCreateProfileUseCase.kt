package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.Kdf
import eu.budgetcompanion.app.domain.security.KeyWrapper
import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository
import java.security.SecureRandom

class DefaultCreateProfileUseCase(
    private val kdf: Kdf,
    private val keyWrapper: KeyWrapper,
    private val repository: ProfileRepository,
    private val randomBytes: (Int) -> ByteArray = { size ->
        ByteArray(size).also { bytes -> SecureRandom().nextBytes(bytes) }
    },
    private val saltLength: Int = 16,
    private val dekLength: Int = 32,
) : CreateProfileUseCase {

    override suspend fun create(name: String, pin: CharArray): Profile {
        val salt = randomBytes(saltLength)
        val dek = randomBytes(dekLength)
        var kek: ByteArray? = null
        try {
            kek = kdf.deriveKey(pin, salt, 32)
            val wrapped = keyWrapper.wrap(kek, dek)
            val id = repository.createProfile(name, salt, wrapped)
            return Profile(id = id, name = name, hasBiometric = false)
        } finally {
            // Wipe the DEK even if key derivation throws (it was generated before the try).
            kek?.fill(0)
            dek.fill(0)
        }
    }
}
