package eu.budgetcompanion.app.data.security.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.security.db.ProfileRegistryDatabase
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomProfileRepositoryTest {

    private lateinit var db: ProfileRegistryDatabase
    private lateinit var repository: RoomProfileRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ProfileRegistryDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomProfileRepository(db.profileDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private val salt = byteArrayOf(1, 2, 3)
    private val pinWrapped = WrappedKey(byteArrayOf(4, 5, 6), byteArrayOf(7, 8))
    private val bioWrapped = WrappedKey(byteArrayOf(9, 9, 9), byteArrayOf(1, 1))

    @Test
    fun createProfile_thenGetProfile_roundTripsMetadata() = runTest {
        val id = repository.createProfile("Alice", salt, pinWrapped)

        val profile = repository.getProfile(id)

        assertThat(profile?.id).isEqualTo(id)
        assertThat(profile?.name).isEqualTo("Alice")
        assertThat(profile?.hasBiometric).isFalse()
    }

    @Test
    fun createProfile_thenGetCredentials_roundTripsAllByteArrays() = runTest {
        val id = repository.createProfile("Bob", salt, pinWrapped)

        val credentials = repository.getCredentials(id)

        assertThat(credentials).isNotNull()
        assertThat(credentials!!.profileId).isEqualTo(id)
        assertThat(credentials.kdfSalt).isEqualTo(salt)
        assertThat(credentials.pinWrappedDek.ciphertext).isEqualTo(pinWrapped.ciphertext)
        assertThat(credentials.pinWrappedDek.iv).isEqualTo(pinWrapped.iv)
        assertThat(credentials.biometricWrappedDek).isNull()
        assertThat(credentials.failedAttempts).isEqualTo(0)
        assertThat(credentials.lockedUntilEpochMs).isNull()
    }

    @Test
    fun setBiometricWrappedDek_setsHasBiometricTrue_andPersistsBytes() = runTest {
        val id = repository.createProfile("Carol", salt, pinWrapped)

        repository.setBiometricWrappedDek(id, bioWrapped)

        val profile = repository.getProfile(id)
        val credentials = repository.getCredentials(id)
        assertThat(profile?.hasBiometric).isTrue()
        assertThat(credentials?.biometricWrappedDek?.ciphertext).isEqualTo(bioWrapped.ciphertext)
        assertThat(credentials?.biometricWrappedDek?.iv).isEqualTo(bioWrapped.iv)
    }

    @Test
    fun setBiometricWrappedDek_null_clearsHasBiometric() = runTest {
        val id = repository.createProfile("Dave", salt, pinWrapped)
        repository.setBiometricWrappedDek(id, bioWrapped)

        repository.setBiometricWrappedDek(id, null)

        val profile = repository.getProfile(id)
        val credentials = repository.getCredentials(id)
        assertThat(profile?.hasBiometric).isFalse()
        assertThat(credentials?.biometricWrappedDek).isNull()
    }

    @Test
    fun recordFailedAttempt_persistsAttemptsAndLockout() = runTest {
        val id = repository.createProfile("Erin", salt, pinWrapped)

        repository.recordFailedAttempt(id, 3, 123456L)

        val credentials = repository.getCredentials(id)
        assertThat(credentials?.failedAttempts).isEqualTo(3)
        assertThat(credentials?.lockedUntilEpochMs).isEqualTo(123456L)
    }

    @Test
    fun resetFailedAttempts_clearsAttemptsAndLockout() = runTest {
        val id = repository.createProfile("Frank", salt, pinWrapped)
        repository.recordFailedAttempt(id, 5, 999L)

        repository.resetFailedAttempts(id)

        val credentials = repository.getCredentials(id)
        assertThat(credentials?.failedAttempts).isEqualTo(0)
        assertThat(credentials?.lockedUntilEpochMs).isNull()
    }

    @Test
    fun getCredentials_missingId_returnsNull() = runTest {
        assertThat(repository.getCredentials(999)).isNull()
    }

    @Test
    fun getProfile_missingId_returnsNull() = runTest {
        assertThat(repository.getProfile(999)).isNull()
    }

    @Test
    fun deleteProfile_removesIt() = runTest {
        val id = repository.createProfile("Grace", salt, pinWrapped)

        repository.deleteProfile(id)

        assertThat(repository.getProfile(id)).isNull()
        assertThat(repository.getCredentials(id)).isNull()
    }

    @Test
    fun listProfiles_ordersByName() = runTest {
        repository.createProfile("Zoe", salt, pinWrapped)
        repository.createProfile("Amy", salt, pinWrapped)

        assertThat(repository.listProfiles().map { it.name }).containsExactly("Amy", "Zoe").inOrder()
    }

    @Test
    fun observeProfiles_emitsCurrentData() = runTest {
        val id = repository.createProfile("Hank", salt, pinWrapped)

        val emitted = repository.observeProfiles().first()

        assertThat(emitted).hasSize(1)
        assertThat(emitted.first().id).isEqualTo(id)
        assertThat(emitted.first().name).isEqualTo("Hank")
    }
}
