package eu.budgetcompanion.app

import android.app.Application
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.security.ProfileSessionFactory
import eu.budgetcompanion.app.security.SecurityContainer

class BudgetApplication : Application() {

    /** Pre-unlock graph (profiles registry + vault use-cases). Always available. */
    val securityContainer by lazy { SecurityContainer(this) }

    /** Opens the encrypted database for [profileId] using [dek] and returns the unlocked session. */
    suspend fun openSession(profileId: Long, dek: ByteArray): ProfileSession =
        ProfileSessionFactory.open(this, profileId, dek)
}
