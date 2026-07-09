package eu.budgetcompanion.app

import android.app.Application
import eu.budgetcompanion.app.domain.security.model.UnlockResult
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.security.ProfileSessionFactory
import eu.budgetcompanion.app.security.SecurityContainer

class BudgetApplication : Application() {

    /** Pre-unlock graph (profiles registry + vault use-cases). Always available. */
    val securityContainer by lazy { SecurityContainer(this) }

    /** Opens the encrypted database for [profileId] using [dek] and returns the unlocked session. */
    suspend fun openSession(profileId: Long, dek: ByteArray): ProfileSession =
        ProfileSessionFactory.open(this, profileId, dek)

    /**
     * Recovers a backup into a brand-new profile: decode+verify the blob, create the profile with
     * [name]/[pin], open its encrypted session, and restore the data into it. Returns the unlocked
     * session. Throws (WrongPassphraseException / InvalidBackupException) if the blob can't be read.
     */
    suspend fun restoreFromBackup(
        bytes: ByteArray,
        passphrase: CharArray,
        name: String,
        pin: CharArray,
    ): ProfileSession {
        val data = securityContainer.importBackupUseCase.decode(bytes, passphrase)
        val profile = securityContainer.createProfileUseCase.create(name, pin)
        val unlocked = securityContainer.unlockProfileUseCase.unlockWithPin(profile.id, pin)
        check(unlocked is UnlockResult.Success) { "Freshly created profile failed to unlock" }
        val session = openSession(profile.id, unlocked.dek)
        session.container.restoreBackupUseCase.restore(data)
        return session
    }
}
