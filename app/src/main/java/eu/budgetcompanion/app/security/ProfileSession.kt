package eu.budgetcompanion.app.security

import android.content.Context
import eu.budgetcompanion.app.data.db.DatabaseProvider
import eu.budgetcompanion.app.data.security.crypto.SqlCipherFactory
import eu.budgetcompanion.app.di.AppContainer

/** An unlocked profile: its opened (encrypted) database exposed via a profile-scoped [AppContainer]. */
class ProfileSession(
    val profileId: Long,
    val container: AppContainer,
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
        // First-run seeding of the EUR starter categories into this profile's encrypted DB.
        container.seedDefaultsUseCase.seedIfEmpty()
        return ProfileSession(profileId, container)
    }
}
