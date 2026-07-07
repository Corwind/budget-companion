package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.Kdf
import eu.budgetcompanion.app.domain.security.KeyWrapper
import eu.budgetcompanion.app.domain.security.WrongKeyException
import eu.budgetcompanion.app.domain.security.model.LockoutPolicy
import eu.budgetcompanion.app.domain.security.model.UnlockResult
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository

class DefaultUnlockProfileUseCase(
    private val kdf: Kdf,
    private val keyWrapper: KeyWrapper,
    private val repository: ProfileRepository,
    private val policy: LockoutPolicy = LockoutPolicy(),
    private val now: () -> Long = System::currentTimeMillis,
) : UnlockProfileUseCase {

    override suspend fun unlockWithPin(profileId: Long, pin: CharArray): UnlockResult {
        val creds = repository.getCredentials(profileId)
            ?: return UnlockResult.WrongPin(policy.maxAttemptsBeforeLockout)

        val lockedUntil = creds.lockedUntilEpochMs
        if (lockedUntil != null && lockedUntil > now()) {
            return UnlockResult.LockedOut(lockedUntil)
        }

        val kek = kdf.deriveKey(pin, creds.kdfSalt, 32)
        try {
            val dek = keyWrapper.unwrap(kek, creds.pinWrappedDek)
            repository.resetFailedAttempts(profileId)
            return UnlockResult.Success(dek)
        } catch (e: WrongKeyException) {
            val newFailed = creds.failedAttempts + 1
            val wipeAfterFailures = policy.wipeAfterFailures
            return when {
                wipeAfterFailures != null && newFailed >= wipeAfterFailures -> {
                    repository.deleteProfile(profileId)
                    UnlockResult.Wiped
                }
                newFailed >= policy.maxAttemptsBeforeLockout -> {
                    val lockedUntilEpochMs = now() + policy.lockoutDurationMs
                    repository.recordFailedAttempt(profileId, newFailed, lockedUntilEpochMs)
                    UnlockResult.LockedOut(lockedUntilEpochMs)
                }
                else -> {
                    repository.recordFailedAttempt(profileId, newFailed, null)
                    UnlockResult.WrongPin(policy.maxAttemptsBeforeLockout - newFailed)
                }
            }
        } finally {
            kek.fill(0)
        }
    }
}
