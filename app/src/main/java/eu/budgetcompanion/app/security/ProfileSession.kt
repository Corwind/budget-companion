package eu.budgetcompanion.app.security

import android.content.Context
import eu.budgetcompanion.app.data.bankprofile.SeedBankProfiles
import eu.budgetcompanion.app.data.db.DatabaseProvider
import eu.budgetcompanion.app.data.security.crypto.SqlCipherFactory
import eu.budgetcompanion.app.di.AppContainer

/**
 * An unlocked profile: its opened (encrypted) database exposed via a profile-scoped [AppContainer].
 * Retains the raw [dek] in memory for the session so profile settings can enroll biometric unlock
 * (which wraps the DEK in the Keystore). It is discarded when the session is dropped (lock).
 */
class ProfileSession(
    val profileId: Long,
    val container: AppContainer,
    val dek: ByteArray,
)

/** Opens the SQLCipher-encrypted database for a profile using its DEK and builds the session. */
object ProfileSessionFactory {

    suspend fun open(context: Context, profileId: Long, dek: ByteArray): ProfileSession {
        val database = DatabaseProvider.build(
            context = context.applicationContext,
            dbName = DatabaseProvider.dbNameForProfile(profileId),
            openHelperFactory = SqlCipherFactory.create(dek),
        )
        val container = AppContainer(database)
        // First-run seeding into this profile's encrypted DB: EUR starter categories + rules...
        container.seedDefaultsUseCase.seedIfEmpty()
        // ...and the starter bank profiles (BoursoBank / Crédit Agricole / Revolut / Trade Republic).
        if (container.bankProfileRepository.getAll().isEmpty()) {
            SeedBankProfiles.profiles.forEach { container.bankProfileRepository.upsert(it) }
        }
        return ProfileSession(profileId, container, dek)
    }
}
