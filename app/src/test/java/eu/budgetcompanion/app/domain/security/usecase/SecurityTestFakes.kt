package eu.budgetcompanion.app.domain.security.usecase

import eu.budgetcompanion.app.domain.security.Kdf
import eu.budgetcompanion.app.domain.security.KeyWrapper
import eu.budgetcompanion.app.domain.security.KeystoreKeyWrapper
import eu.budgetcompanion.app.domain.security.WrongKeyException
import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.domain.security.model.ProfileCredentials
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Deterministic KDF: derives a key purely from (pin, salt, length) so distinct inputs yield distinct keys. */
class FakeKdf : Kdf {
    override fun deriveKey(pin: CharArray, salt: ByteArray, keyLengthBytes: Int): ByteArray {
        val pinBytes = String(pin).toByteArray()
        val key = ByteArray(keyLengthBytes)
        for (i in key.indices) {
            val pinByte = pinBytes[i % pinBytes.size]
            val saltByte = salt[i % salt.size]
            key[i] = (pinByte + saltByte).toByte()
        }
        return key
    }
}

/**
 * Tags ciphertext with the wrapping key so unwrap only succeeds (returning the original dek) when
 * the SAME key is presented; otherwise throws [WrongKeyException].
 */
class FakeKeyWrapper : KeyWrapper {
    override fun wrap(key: ByteArray, dek: ByteArray): WrappedKey {
        return WrappedKey(ciphertext = dek.copyOf(), iv = key.copyOf())
    }

    override fun unwrap(key: ByteArray, wrapped: WrappedKey): ByteArray {
        if (!wrapped.iv.contentEquals(key)) throw WrongKeyException()
        return wrapped.ciphertext.copyOf()
    }
}

class FakeKeystoreKeyWrapper(private var available: Boolean = true) : KeystoreKeyWrapper {
    private val wrappedDeks = mutableMapOf<WrappedKey, ByteArray>()

    fun setAvailable(value: Boolean) {
        available = value
    }

    override fun isAvailable(): Boolean = available

    override fun wrap(dek: ByteArray): WrappedKey {
        val wrapped = WrappedKey(ciphertext = dek.copyOf(), iv = ByteArray(12).also { it[0] = wrappedDeks.size.toByte() })
        wrappedDeks[wrapped] = dek.copyOf()
        return wrapped
    }

    override fun unwrap(wrapped: WrappedKey): ByteArray {
        return wrappedDeks[wrapped]?.copyOf() ?: throw WrongKeyException()
    }
}

class FakeProfileRepository : ProfileRepository {
    private var nextId = 1L
    private val profiles = mutableMapOf<Long, Profile>()
    private val credentials = mutableMapOf<Long, ProfileCredentials>()
    private val profilesFlow = MutableStateFlow<List<Profile>>(emptyList())

    override fun observeProfiles() = profilesFlow.asStateFlow()

    override suspend fun listProfiles(): List<Profile> = profiles.values.toList()

    override suspend fun getProfile(id: Long): Profile? = profiles[id]

    override suspend fun createProfile(name: String, kdfSalt: ByteArray, pinWrappedDek: WrappedKey): Long {
        val id = nextId++
        profiles[id] = Profile(id = id, name = name, hasBiometric = false)
        credentials[id] = ProfileCredentials(
            profileId = id,
            kdfSalt = kdfSalt,
            pinWrappedDek = pinWrappedDek,
            biometricWrappedDek = null,
            failedAttempts = 0,
            lockedUntilEpochMs = null,
        )
        profilesFlow.value = profiles.values.toList()
        return id
    }

    override suspend fun getCredentials(id: Long): ProfileCredentials? = credentials[id]

    override suspend fun recordFailedAttempt(id: Long, failedAttempts: Int, lockedUntilEpochMs: Long?) {
        val current = credentials[id] ?: return
        credentials[id] = current.copy(failedAttempts = failedAttempts, lockedUntilEpochMs = lockedUntilEpochMs)
    }

    override suspend fun resetFailedAttempts(id: Long) {
        val current = credentials[id] ?: return
        credentials[id] = current.copy(failedAttempts = 0, lockedUntilEpochMs = null)
    }

    override suspend fun setBiometricWrappedDek(id: Long, wrapped: WrappedKey?) {
        val current = credentials[id] ?: return
        credentials[id] = current.copy(biometricWrappedDek = wrapped)
        profiles[id]?.let { profiles[id] = it.copy(hasBiometric = wrapped != null) }
        profilesFlow.value = profiles.values.toList()
    }

    override suspend fun updateName(id: Long, name: String) {
        profiles[id]?.let { profiles[id] = it.copy(name = name) }
        profilesFlow.value = profiles.values.toList()
    }

    override suspend fun updatePinCredentials(id: Long, kdfSalt: ByteArray, pinWrappedDek: WrappedKey) {
        val current = credentials[id] ?: return
        credentials[id] = current.copy(
            kdfSalt = kdfSalt,
            pinWrappedDek = pinWrappedDek,
            failedAttempts = 0,
            lockedUntilEpochMs = null,
        )
    }

    override suspend fun deleteProfile(id: Long) {
        profiles.remove(id)
        credentials.remove(id)
        profilesFlow.value = profiles.values.toList()
    }
}
