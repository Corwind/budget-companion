package eu.budgetcompanion.app.domain.usecase

/**
 * Links a user-confirmed ambiguous transfer candidate, marking both transactions as a transfer pair.
 */
interface ConfirmTransferUseCase {
    suspend fun confirm(outgoingId: Long, incomingId: Long)
}
