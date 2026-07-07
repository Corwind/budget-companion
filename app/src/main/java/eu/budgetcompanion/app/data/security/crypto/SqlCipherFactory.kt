package eu.budgetcompanion.app.data.security.crypto

import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Builds a SQLCipher-backed [SupportSQLiteOpenHelper.Factory] that encrypts the Room database at
 * rest using [dek] (the profile's raw Data Encryption Key) as the passphrase. Plug the result into
 * [eu.budgetcompanion.app.data.db.DatabaseProvider.build].
 */
object SqlCipherFactory {

    @Volatile
    private var loaded = false

    fun create(dek: ByteArray): SupportSQLiteOpenHelper.Factory {
        ensureNativeLibraryLoaded()
        return SupportOpenHelperFactory(dek)
    }

    private fun ensureNativeLibraryLoaded() {
        if (loaded) return
        synchronized(this) {
            if (!loaded) {
                System.loadLibrary("sqlcipher")
                loaded = true
            }
        }
    }
}
