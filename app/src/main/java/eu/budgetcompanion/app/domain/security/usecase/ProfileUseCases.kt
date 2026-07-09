package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.domain.security.model.UnlockResult

/** Creates a new profile: generates a DEK, wraps it under a PIN-derived key, stores the registry row. */
interface CreateProfileUseCase {
    suspend fun create(name: String, pin: CharArray): Profile
}

/** Attempts to unlock a profile with a PIN, enforcing the lockout policy. */
interface UnlockProfileUseCase {
    suspend fun unlockWithPin(profileId: Long, pin: CharArray): UnlockResult
}

/** Enrolls biometric unlock for a profile by wrapping its (already-unlocked) DEK via the Keystore. */
interface EnableBiometricUseCase {
    suspend fun enable(profileId: Long, dek: ByteArray)
}

/**
 * Changes a profile's PIN: verifies [currentPin] (by unwrapping the DEK), then re-wraps the DEK
 * under [newPin] with a fresh salt. Returns false if [currentPin] is wrong (nothing changes).
 */
interface ChangePinUseCase {
    suspend fun changePin(profileId: Long, currentPin: CharArray, newPin: CharArray): Boolean
}

/**
 * Unlocks a profile via biometrics. Requires a prior successful BiometricPrompt (which releases the
 * Keystore key). Returns the DEK, or null if biometric unlock is unavailable/not enrolled.
 */
interface UnlockWithBiometricUseCase {
    suspend fun unlock(profileId: Long): ByteArray?
}
