package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.model.TransferDetectionResult

/**
 * Scans all non-transfer transactions, auto-links mutually-unique transfer pairs, and returns the
 * result — including [TransferDetectionResult.ambiguous] candidates left for the user to confirm.
 */
interface DetectTransfersUseCase {
    suspend fun detectAndAutoLink(): TransferDetectionResult
}
