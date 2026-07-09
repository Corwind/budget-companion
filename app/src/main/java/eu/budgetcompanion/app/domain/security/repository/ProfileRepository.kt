package eu.budgetcompanion.app.domain.security.repository

import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.domain.security.model.ProfileCredentials
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import kotlinx.coroutines.flow.Flow

/**
 * The unencrypted profiles registry: public metadata + wrapped (never plaintext) secret material.
 * Backed by its own plain Room database, separate from the per-profile encrypted databases.
 */
interface ProfileRepository {
    fun observeProfiles(): Flow<List<Profile>>
    suspend fun listProfiles(): List<Profile>
    suspend fun getProfile(id: Long): Profile?

    suspend fun createProfile(name: String, kdfSalt: ByteArray, pinWrappedDek: WrappedKey): Long
    suspend fun getCredentials(id: Long): ProfileCredentials?

    suspend fun recordFailedAttempt(id: Long, failedAttempts: Int, lockedUntilEpochMs: Long?)
    suspend fun resetFailedAttempts(id: Long)
    suspend fun setBiometricWrappedDek(id: Long, wrapped: WrappedKey?)
    suspend fun updateName(id: Long, name: String)
    /** Replaces the PIN-derived wrapping (new salt + re-wrapped DEK) and clears lockout state. */
    suspend fun updatePinCredentials(id: Long, kdfSalt: ByteArray, pinWrappedDek: WrappedKey)
    suspend fun deleteProfile(id: Long)
}
