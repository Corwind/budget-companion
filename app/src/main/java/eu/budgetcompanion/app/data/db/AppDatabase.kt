package eu.budgetcompanion.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class,
        TransactionEntity::class,
        CategoryEntity::class,
        CategoryRuleEntity::class,
        ImportBatchEntity::class,
        BankProfileEntity::class,
        WidgetConfigEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun bankProfileDao(): BankProfileDao
    abstract fun widgetConfigDao(): WidgetConfigDao
}
