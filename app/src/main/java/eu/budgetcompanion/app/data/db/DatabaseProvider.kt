package eu.budgetcompanion.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper

/**
 * Builds a per-profile app database. [openHelperFactory] is the SQLCipher seam: pass null for a
 * plain SQLite database, or a SQLCipher-backed factory (from a profile's DEK) to encrypt at rest —
 * no schema change either way. [dbName] is per-profile so each profile has an isolated DB file.
 */
object DatabaseProvider {

    fun dbNameForProfile(profileId: Long): String = "budget_profile_$profileId.db"

    fun build(
        context: Context,
        dbName: String,
        openHelperFactory: SupportSQLiteOpenHelper.Factory? = null,
    ): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .apply { openHelperFactory?.let { openHelperFactory(it) } }
            // Pre-release: no shipped databases to preserve, so a schema bump wipes and rebuilds
            // rather than requiring hand-written migrations. Replace with real migrations before
            // the first release.
            .fallbackToDestructiveMigration()
            .build()
}
