package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.TransferCandidate
import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.model.TransferPair
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DefaultDetectTransfersUseCaseTest {

    @Test
    fun `passes non-transfer transactions and default window to detector`() = runTest {
        val outgoing = tx(1L, "out")
        val incoming = tx(2L, "in")
        val repository = FakeTransactionRepository(nonTransfer = listOf(outgoing, incoming))
        val detector = FakeTransferDetector(TransferDetectionResult(emptyList(), emptyList()))
        val useCase = DefaultDetectTransfersUseCase(detector, repository)

        useCase.detectAndAutoLink()

        assertThat(detector.calls).hasSize(1)
        assertThat(detector.calls[0].first).containsExactly(outgoing, incoming)
        assertThat(detector.calls[0].second).isEqualTo(3)
    }

    @Test
    fun `passes custom window days to detector`() = runTest {
        val repository = FakeTransactionRepository()
        val detector = FakeTransferDetector(TransferDetectionResult(emptyList(), emptyList()))
        val useCase = DefaultDetectTransfersUseCase(detector, repository, windowDays = 7)

        useCase.detectAndAutoLink()

        assertThat(detector.calls[0].second).isEqualTo(7)
    }

    @Test
    fun `links each autoLink pair and does not link ambiguous`() = runTest {
        val out1 = tx(1L, "out1")
        val in1 = tx(2L, "in1")
        val out2 = tx(3L, "out2")
        val in2 = tx(4L, "in2")
        val ambiguousOut = tx(5L, "ambOut")
        val ambiguousIn = tx(6L, "ambIn")
        val result = TransferDetectionResult(
            autoLink = listOf(TransferPair(out1, in1), TransferPair(out2, in2)),
            ambiguous = listOf(TransferCandidate(ambiguousOut, ambiguousIn, dayGap = 1)),
        )
        val repository = FakeTransactionRepository()
        val detector = FakeTransferDetector(result)
        val useCase = DefaultDetectTransfersUseCase(detector, repository)

        useCase.detectAndAutoLink()

        assertThat(repository.linkedPairs).containsExactly(1L to 2L, 3L to 4L)
    }

    @Test
    fun `does not call linkTransfer when autoLink is empty`() = runTest {
        val result = TransferDetectionResult(
            autoLink = emptyList(),
            ambiguous = listOf(TransferCandidate(tx(1L, "a"), tx(2L, "b"), dayGap = 0)),
        )
        val repository = FakeTransactionRepository()
        val detector = FakeTransferDetector(result)
        val useCase = DefaultDetectTransfersUseCase(detector, repository)

        useCase.detectAndAutoLink()

        assertThat(repository.linkedPairs).isEmpty()
    }

    @Test
    fun `returns the detector's result unchanged`() = runTest {
        val result = TransferDetectionResult(
            autoLink = listOf(TransferPair(tx(1L, "out"), tx(2L, "in"))),
            ambiguous = listOf(TransferCandidate(tx(3L, "a"), tx(4L, "b"), dayGap = 2)),
        )
        val repository = FakeTransactionRepository()
        val detector = FakeTransferDetector(result)
        val useCase = DefaultDetectTransfersUseCase(detector, repository)

        val returned = useCase.detectAndAutoLink()

        assertThat(returned).isEqualTo(result)
    }
}
