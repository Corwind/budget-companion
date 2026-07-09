package eu.budgetcompanion.app.security

import android.content.Context
import eu.budgetcompanion.app.data.backup.DefaultBackupCipher
import eu.budgetcompanion.app.data.backup.DefaultBackupCodec
import eu.budgetcompanion.app.data.security.BiometricAuthenticator
import eu.budgetcompanion.app.data.security.crypto.AesGcmKeyWrapper
import eu.budgetcompanion.app.data.security.crypto.AndroidKeystoreKeyWrapper
import eu.budgetcompanion.app.data.security.crypto.Argon2idKdf
import eu.budgetcompanion.app.data.security.db.ProfileRegistryProvider
import eu.budgetcompanion.app.data.security.repository.RoomProfileRepository
import eu.budgetcompanion.app.domain.security.repository.ProfileRepository
import eu.budgetcompanion.app.domain.security.usecase.CreateProfileUseCase
import eu.budgetcompanion.app.domain.security.usecase.DefaultCreateProfileUseCase
import eu.budgetcompanion.app.domain.security.usecase.ChangePinUseCase
import eu.budgetcompanion.app.domain.security.usecase.DefaultChangePinUseCase
import eu.budgetcompanion.app.domain.security.usecase.DefaultEnableBiometricUseCase
import eu.budgetcompanion.app.domain.security.usecase.DefaultUnlockProfileUseCase
import eu.budgetcompanion.app.domain.security.usecase.DefaultUnlockWithBiometricUseCase
import eu.budgetcompanion.app.domain.backup.usecase.DefaultImportBackupUseCase
import eu.budgetcompanion.app.domain.backup.usecase.ImportBackupUseCase
import eu.budgetcompanion.app.domain.security.usecase.EnableBiometricUseCase
import eu.budgetcompanion.app.domain.security.usecase.UnlockProfileUseCase
import eu.budgetcompanion.app.domain.security.usecase.UnlockWithBiometricUseCase

/**
 * Pre-unlock dependency graph: the unencrypted profiles registry plus the vault use-cases used by
 * the profile picker / create / unlock screens. Holds no DEK and opens no encrypted database — that
 * happens in a [ProfileSession] after a successful unlock.
 */
class SecurityContainer(context: Context) {

    private val appContext = context.applicationContext
    private val registry by lazy { ProfileRegistryProvider.build(appContext) }

    val profileRepository: ProfileRepository by lazy { RoomProfileRepository(registry.profileDao()) }

    private val kdf by lazy { Argon2idKdf() }
    private val keyWrapper by lazy { AesGcmKeyWrapper() }
    private val keystoreKeyWrapper by lazy { AndroidKeystoreKeyWrapper(BIOMETRIC_KEY_ALIAS) }

    val biometricAuthenticator by lazy { BiometricAuthenticator() }

    val createProfileUseCase: CreateProfileUseCase by lazy {
        DefaultCreateProfileUseCase(kdf, keyWrapper, profileRepository)
    }
    val unlockProfileUseCase: UnlockProfileUseCase by lazy {
        DefaultUnlockProfileUseCase(kdf, keyWrapper, profileRepository)
    }
    val enableBiometricUseCase: EnableBiometricUseCase by lazy {
        DefaultEnableBiometricUseCase(keystoreKeyWrapper, profileRepository)
    }
    val changePinUseCase: ChangePinUseCase by lazy {
        DefaultChangePinUseCase(kdf, keyWrapper, profileRepository)
    }
    /** Removes biometric enrollment for a profile (clears its wrapped DEK in the registry). */
    suspend fun disableBiometric(profileId: Long) = profileRepository.setBiometricWrappedDek(profileId, null)
    val unlockWithBiometricUseCase: UnlockWithBiometricUseCase by lazy {
        DefaultUnlockWithBiometricUseCase(keystoreKeyWrapper, profileRepository)
    }

    /** Decodes a backup blob (decrypt + parse + version check) — no repositories needed. */
    val importBackupUseCase: ImportBackupUseCase by lazy {
        DefaultImportBackupUseCase(DefaultBackupCodec(), DefaultBackupCipher())
    }

    private companion object {
        const val BIOMETRIC_KEY_ALIAS = "budget_companion_biometric_dek"
    }
}
