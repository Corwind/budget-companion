package eu.budgetcompanion.app.domain.security.model

/** Public profile metadata for the pre-unlock picker. Contains no secrets. */
data class Profile(
    val id: Long = 0,
    val name: String,
    val hasBiometric: Boolean = false,
)

/** A key encrypted (wrapped) under another key: AES-GCM ciphertext + its random [iv]. */
class WrappedKey(val ciphertext: ByteArray, val iv: ByteArray) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WrappedKey) return false
        return ciphertext.contentEquals(other.ciphertext) && iv.contentEquals(other.iv)
    }

    override fun hashCode(): Int = 31 * ciphertext.contentHashCode() + iv.contentHashCode()
}

/**
 * A profile's stored secret material (in the unencrypted registry). The DEK is never stored in the
 * clear — only [pinWrappedDek] (and optionally [biometricWrappedDek]) plus the [kdfSalt].
 */
data class ProfileCredentials(
    val profileId: Long,
    val kdfSalt: ByteArray,
    val pinWrappedDek: WrappedKey,
    val biometricWrappedDek: WrappedKey?,
    val failedAttempts: Int,
    val lockedUntilEpochMs: Long?,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProfileCredentials) return false
        return profileId == other.profileId &&
            kdfSalt.contentEquals(other.kdfSalt) &&
            pinWrappedDek == other.pinWrappedDek &&
            biometricWrappedDek == other.biometricWrappedDek &&
            failedAttempts == other.failedAttempts &&
            lockedUntilEpochMs == other.lockedUntilEpochMs
    }

    override fun hashCode(): Int {
        var result = profileId.hashCode()
        result = 31 * result + kdfSalt.contentHashCode()
        result = 31 * result + pinWrappedDek.hashCode()
        result = 31 * result + (biometricWrappedDek?.hashCode() ?: 0)
        result = 31 * result + failedAttempts
        result = 31 * result + (lockedUntilEpochMs?.hashCode() ?: 0)
        return result
    }
}

/**
 * Lockout configuration. After [maxAttemptsBeforeLockout] consecutive wrong PINs the profile is
 * locked for [lockoutDurationMs]. If [wipeAfterFailures] is non-null, reaching that many total
 * consecutive failures wipes the profile instead.
 */
data class LockoutPolicy(
    val maxAttemptsBeforeLockout: Int = 5,
    val lockoutDurationMs: Long = 30_000,
    val wipeAfterFailures: Int? = null,
)

/** Outcome of a PIN unlock attempt. On [Success] the caller receives the raw DEK to open the DB. */
sealed interface UnlockResult {
    class Success(val dek: ByteArray) : UnlockResult
    data class WrongPin(val remainingBeforeLockout: Int) : UnlockResult
    data class LockedOut(val untilEpochMs: Long) : UnlockResult
    data object Wiped : UnlockResult
}
