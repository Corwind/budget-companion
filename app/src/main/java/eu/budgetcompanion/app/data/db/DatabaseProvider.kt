package eu.budgetcompanion.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper

/**
 * Builds the app database. [openHelperFactory] is the SQLCipher seam: Phase 1 passes null
 * (plain SQLite); Phase 5 will pass a SQLCipher-backed factory to encrypt at rest, with no
 * schema change required.
 */
object DatabaseProvider {
    private const val DB_NAME = "budget.db"

    fun build(
        context: Context,
        openHelperFactory: SupportSQLiteOpenHelper.Factory? = null,
    ): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            .apply { openHelperFactory?.let { openHelperFactory(it) } }
            // Pre-release: no shipped databases to preserve, so a schema bump wipes and rebuilds
            // rather than requiring hand-written migrations. Replace with real migrations before
            // the first release.
            .fallbackToDestructiveMigration()
            .build()
}
