package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.repository.TransactionRepository

class DefaultConfirmTransferUseCase(
    private val transactionRepository: TransactionRepository,
) : ConfirmTransferUseCase {

    override suspend fun confirm(outgoingId: Long, incomingId: Long) {
        transactionRepository.linkTransfer(outgoingId, incomingId)
    }
}
