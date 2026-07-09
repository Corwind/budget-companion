package eu.budgetcompanion.app.data.security.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * The profiles registry row. Stored in a plain (unencrypted) database — it holds NO plaintext
 * secrets: the DEK is present only as ciphertext ([pinCiphertext]/[biometricCiphertext]).
 */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kdfSalt: ByteArray,
    val pinCiphertext: ByteArray,
    val pinIv: ByteArray,
    val biometricCiphertext: ByteArray?,
    val biometricIv: ByteArray?,
    val failedAttempts: Int,
    val lockedUntilEpochMs: Long?,
)

@Dao
interface ProfileDao {
    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: Long): ProfileEntity?

    @Query("SELECT * FROM profiles ORDER BY name")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles ORDER BY name")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("UPDATE profiles SET failedAttempts = :failedAttempts, lockedUntilEpochMs = :lockedUntilEpochMs WHERE id = :id")
    suspend fun updateLockout(id: Long, failedAttempts: Int, lockedUntilEpochMs: Long?)

    @Query("UPDATE profiles SET biometricCiphertext = :ciphertext, biometricIv = :iv WHERE id = :id")
    suspend fun updateBiometric(id: Long, ciphertext: ByteArray?, iv: ByteArray?)

    @Query("UPDATE profiles SET name = :name WHERE id = :id")
    suspend fun updateName(id: Long, name: String)

    @Query("UPDATE profiles SET kdfSalt = :kdfSalt, pinCiphertext = :pinCiphertext, pinIv = :pinIv, failedAttempts = 0, lockedUntilEpochMs = NULL WHERE id = :id")
    suspend fun updatePinCredentials(id: Long, kdfSalt: ByteArray, pinCiphertext: ByteArray, pinIv: ByteArray)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [ProfileEntity::class], version = 1, exportSchema = false)
abstract class ProfileRegistryDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
}

/** Builds the plain, unencrypted profiles-registry database (no SQLCipher). */
object ProfileRegistryProvider {
    private const val DB_NAME = "profiles.db"

    fun build(context: Context): ProfileRegistryDatabase =
        Room.databaseBuilder(context, ProfileRegistryDatabase::class.java, DB_NAME).build()
}
