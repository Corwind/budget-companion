package eu.budgetcompanion.app.data.security.repository

import eu.budgetcompanion.app.data.security.db.ProfileDao
import eu.budgetcompanion.app.data.security.db.ProfileEntity
import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.domain.security.model.ProfileCredentials
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomProfileRepository(private val dao: ProfileDao) : ProfileRepository {

    override fun observeProfiles(): Flow<List<Profile>> =
        dao.observeAll().map { list -> list.map { it.toProfile() } }

    override suspend fun listProfiles(): List<Profile> = dao.getAll().map { it.toProfile() }

    override suspend fun getProfile(id: Long): Profile? = dao.getById(id)?.toProfile()

    override suspend fun createProfile(name: String, kdfSalt: ByteArray, pinWrappedDek: WrappedKey): Long =
        dao.insert(
            ProfileEntity(
                name = name,
                kdfSalt = kdfSalt,
                pinCiphertext = pinWrappedDek.ciphertext,
                pinIv = pinWrappedDek.iv,
                biometricCiphertext = null,
                biometricIv = null,
                failedAttempts = 0,
                lockedUntilEpochMs = null,
            ),
        )

    override suspend fun getCredentials(id: Long): ProfileCredentials? = dao.getById(id)?.toCredentials()

    override suspend fun recordFailedAttempt(id: Long, failedAttempts: Int, lockedUntilEpochMs: Long?) =
        dao.updateLockout(id, failedAttempts, lockedUntilEpochMs)

    override suspend fun resetFailedAttempts(id: Long) = dao.updateLockout(id, 0, null)

    override suspend fun setBiometricWrappedDek(id: Long, wrapped: WrappedKey?) =
        dao.updateBiometric(id, wrapped?.ciphertext, wrapped?.iv)

    override suspend fun updateName(id: Long, name: String) = dao.updateName(id, name)

    override suspend fun updatePinCredentials(id: Long, kdfSalt: ByteArray, pinWrappedDek: WrappedKey) =
        dao.updatePinCredentials(id, kdfSalt, pinWrappedDek.ciphertext, pinWrappedDek.iv)

    override suspend fun deleteProfile(id: Long) = dao.delete(id)
}

private fun ProfileEntity.toProfile() =
    Profile(id = id, name = name, hasBiometric = biometricCiphertext != null && biometricIv != null)

private fun ProfileEntity.toCredentials() = ProfileCredentials(
    profileId = id,
    kdfSalt = kdfSalt,
    pinWrappedDek = WrappedKey(pinCiphertext, pinIv),
    biometricWrappedDek = if (biometricCiphertext != null && biometricIv != null) {
        WrappedKey(biometricCiphertext, biometricIv)
    } else {
        null
    },
    failedAttempts = failedAttempts,
    lockedUntilEpochMs = lockedUntilEpochMs,
)
