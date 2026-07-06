package eu.budgetcompanion.app.domain.usecase

/**
 * Seeds the starter EUR category set and their starter rules on first run — only when no
 * categories exist yet, so it never clobbers a user's edits. Rules reference categories by name
 * (resolved to ids after the categories are inserted).
 */
interface SeedDefaultsUseCase {
    /** @return true if seeding ran (categories were empty), false if it was a no-op. */
    suspend fun seedIfEmpty(): Boolean
}
