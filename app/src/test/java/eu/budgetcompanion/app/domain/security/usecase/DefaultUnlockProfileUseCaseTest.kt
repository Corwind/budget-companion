package eu.budgetcompanion.app.domain.security.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.security.model.LockoutPolicy
import eu.budgetcompanion.app.domain.security.model.UnlockResult
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DefaultUnlockProfileUseCaseTest {

    private lateinit var kdf: FakeKdf
    private lateinit var keyWrapper: FakeKeyWrapper
    private lateinit var repository: FakeProfileRepository
    private var currentTime = 1_000_000L

    private lateinit var createUseCase: DefaultCreateProfileUseCase
    private var profileId: Long = 0
    private val correctPin = "1234".toCharArray()

    private fun unlockUseCase(policy: LockoutPolicy = LockoutPolicy()) =
        DefaultUnlockProfileUseCase(kdf, keyWrapper, repository, policy, now = { currentTime })

    @Before
    fun setUp() = runTest {
        kdf = FakeKdf()
        keyWrapper = FakeKeyWrapper()
        repository = FakeProfileRepository()
        createUseCase = DefaultCreateProfileUseCase(
            kdf = kdf,
            keyWrapper = keyWrapper,
            repository = repository,
            randomBytes = { size -> ByteArray(size) { i -> (i + 1).toByte() } },
        )
        profileId = createUseCase.create("Alice", correctPin).id
    }

    @Test
    fun `unknown profile returns wrong pin without contacting kdf state`() = runTest {
        val result = unlockUseCase().unlockWithPin(999L, correctPin)

        assertThat(result).isInstanceOf(UnlockResult.WrongPin::class.java)
        assertThat((result as UnlockResult.WrongPin).remainingBeforeLockout).isEqualTo(5)
    }

    @Test
    fun `correct pin returns success with the original dek and resets attempts`() = runTest {
        val credsBefore = repository.getCredentials(profileId)!!
        val expectedDek = keyWrapper.unwrap(
            kdf.deriveKey(correctPin, credsBefore.kdfSalt, 32),
            credsBefore.pinWrappedDek,
        )

        val useCase = unlockUseCase()
        repository.recordFailedAttempt(profileId, 3, null)

        val result = useCase.unlockWithPin(profileId, correctPin)

        assertThat(result).isInstanceOf(UnlockResult.Success::class.java)
        assertThat((result as UnlockResult.Success).dek).isEqualTo(expectedDek)

        val credsAfter = repository.getCredentials(profileId)!!
        assertThat(credsAfter.failedAttempts).isEqualTo(0)
        assertThat(credsAfter.lockedUntilEpochMs).isNull()
    }

    @Test
    fun `wrong pin returns decreasing remaining and increments stored attempts`() = runTest {
        val useCase = unlockUseCase()
        val wrongPin = "0000".toCharArray()

        val first = useCase.unlockWithPin(profileId, wrongPin)
        assertThat(first).isInstanceOf(UnlockResult.WrongPin::class.java)
        assertThat((first as UnlockResult.WrongPin).remainingBeforeLockout).isEqualTo(4)
        assertThat(repository.getCredentials(profileId)!!.failedAttempts).isEqualTo(1)

        val second = useCase.unlockWithPin(profileId, wrongPin)
        assertThat(second).isInstanceOf(UnlockResult.WrongPin::class.java)
        assertThat((second as UnlockResult.WrongPin).remainingBeforeLockout).isEqualTo(3)
        assertThat(repository.getCredentials(profileId)!!.failedAttempts).isEqualTo(2)
    }

    @Test
    fun `reaching max attempts locks out with now plus duration`() = runTest {
        val policy = LockoutPolicy(maxAttemptsBeforeLockout = 3, lockoutDurationMs = 30_000)
        val useCase = unlockUseCase(policy)
        val wrongPin = "0000".toCharArray()

        useCase.unlockWithPin(profileId, wrongPin)
        useCase.unlockWithPin(profileId, wrongPin)
        val result = useCase.unlockWithPin(profileId, wrongPin)

        assertThat(result).isInstanceOf(UnlockResult.LockedOut::class.java)
        assertThat((result as UnlockResult.LockedOut).untilEpochMs).isEqualTo(currentTime + 30_000)

        val creds = repository.getCredentials(profileId)!!
        assertThat(creds.failedAttempts).isEqualTo(3)
        assertThat(creds.lockedUntilEpochMs).isEqualTo(currentTime + 30_000)
    }

    @Test
    fun `attempt while locked out returns locked out without invoking kdf or wrapper`() = runTest {
        val policy = LockoutPolicy(maxAttemptsBeforeLockout = 1, lockoutDurationMs = 30_000)
        val useCase = unlockUseCase(policy)
        val wrongPin = "0000".toCharArray()

        val lockoutResult = useCase.unlockWithPin(profileId, wrongPin) as UnlockResult.LockedOut

        var kdfCalled = false
        val trackingKdf = object : eu.budgetcompanion.app.domain.security.Kdf {
            override fun deriveKey(pin: CharArray, salt: ByteArray, keyLengthBytes: Int): ByteArray {
                kdfCalled = true
                return kdf.deriveKey(pin, salt, keyLengthBytes)
            }
        }
        val trackingUseCase = DefaultUnlockProfileUseCase(trackingKdf, keyWrapper, repository, policy, now = { currentTime })

        val secondAttempt = trackingUseCase.unlockWithPin(profileId, correctPin)

        assertThat(secondAttempt).isInstanceOf(UnlockResult.LockedOut::class.java)
        assertThat((secondAttempt as UnlockResult.LockedOut).untilEpochMs).isEqualTo(lockoutResult.untilEpochMs)
        assertThat(kdfCalled).isFalse()
    }

    @Test
    fun `attempt after lockout window has passed proceeds normally`() = runTest {
        val policy = LockoutPolicy(maxAttemptsBeforeLockout = 1, lockoutDurationMs = 30_000)
        val useCase = unlockUseCase(policy)
        val wrongPin = "0000".toCharArray()

        useCase.unlockWithPin(profileId, wrongPin)
        currentTime += 30_001

        val result = useCase.unlockWithPin(profileId, correctPin)

        assertThat(result).isInstanceOf(UnlockResult.Success::class.java)
    }

    @Test
    fun `wipe after failures deletes the profile and returns wiped`() = runTest {
        val policy = LockoutPolicy(maxAttemptsBeforeLockout = 5, wipeAfterFailures = 2)
        val useCase = unlockUseCase(policy)
        val wrongPin = "0000".toCharArray()

        val first = useCase.unlockWithPin(profileId, wrongPin)
        assertThat(first).isInstanceOf(UnlockResult.WrongPin::class.java)

        val second = useCase.unlockWithPin(profileId, wrongPin)

        assertThat(second).isInstanceOf(UnlockResult.Wiped::class.java)
        assertThat(repository.getProfile(profileId)).isNull()
        assertThat(repository.getCredentials(profileId)).isNull()
    }
}
