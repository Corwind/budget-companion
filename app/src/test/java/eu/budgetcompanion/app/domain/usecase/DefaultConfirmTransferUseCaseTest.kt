package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DefaultConfirmTransferUseCaseTest {

    @Test
    fun `confirm links the given ids exactly once`() = runTest {
        val repository = FakeTransactionRepository()
        val useCase = DefaultConfirmTransferUseCase(repository)

        useCase.confirm(outgoingId = 10L, incomingId = 20L)

        assertThat(repository.linkedPairs).containsExactly(10L to 20L)
    }
}
