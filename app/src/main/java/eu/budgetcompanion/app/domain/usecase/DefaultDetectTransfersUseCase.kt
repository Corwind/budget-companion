package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.transfer.TransferDetector

class DefaultDetectTransfersUseCase(
    private val detector: TransferDetector,
    private val transactionRepository: TransactionRepository,
    private val windowDays: Int = 3,
) : DetectTransfersUseCase {

    override suspend fun detectAndAutoLink(): TransferDetectionResult {
        val transactions = transactionRepository.getAllNonTransfer()
        val result = detector.detect(transactions, windowDays)
        result.autoLink.forEach { pair ->
            transactionRepository.linkTransfer(pair.outgoing.id, pair.incoming.id)
        }
        return result
    }
}
