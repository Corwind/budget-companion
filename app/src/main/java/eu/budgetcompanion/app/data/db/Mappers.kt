package eu.budgetcompanion.app.data.db

import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.MatcherType
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.WidgetConfig
import eu.budgetcompanion.app.domain.model.WidgetType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

fun AccountEntity.toDomain(): Account = Account(
    id = id,
    name = name,
    type = AccountType.valueOf(type),
    currency = currency,
    bankProfileId = bankProfileId,
    accountNumber = accountNumber,
)

fun Account.toEntity(): AccountEntity = AccountEntity(
    id = id,
    name = name,
    type = type.name,
    currency = currency,
    bankProfileId = bankProfileId,
    accountNumber = accountNumber,
)

fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    accountId = accountId,
    date = LocalDate.ofEpochDay(dateEpochDay),
    amountCents = amountCents,
    rawDescription = rawDescription,
    normalizedMerchant = normalizedMerchant,
    categoryId = categoryId,
    needsWantsTag = needsWantsTag?.let { NeedsWants.valueOf(it) },
    isTransfer = isTransfer,
    transferPairId = transferPairId,
    sourceBatchId = sourceBatchId,
    dedupKey = dedupKey,
    bookedAt = bookedAtEpochSecond?.let { LocalDateTime.ofEpochSecond(it, 0, ZoneOffset.UTC) },
    categoryManuallySet = categoryManuallySet,
    needsWantsManuallySet = needsWantsManuallySet,
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    accountId = accountId,
    dateEpochDay = date.toEpochDay(),
    amountCents = amountCents,
    rawDescription = rawDescription,
    normalizedMerchant = normalizedMerchant,
    categoryId = categoryId,
    needsWantsTag = needsWantsTag?.name,
    isTransfer = isTransfer,
    transferPairId = transferPairId,
    sourceBatchId = sourceBatchId,
    dedupKey = dedupKey,
    bookedAtEpochSecond = bookedAt?.toEpochSecond(ZoneOffset.UTC),
    categoryManuallySet = categoryManuallySet,
    needsWantsManuallySet = needsWantsManuallySet,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    color = color,
    parentId = parentId,
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    name = name,
    color = color,
    parentId = parentId,
)

fun CategoryRuleEntity.toDomain(): CategoryRule = CategoryRule(
    id = id,
    matcherType = MatcherType.valueOf(matcherType),
    pattern = pattern,
    categoryId = categoryId,
    priority = priority,
    enabled = enabled,
)

fun CategoryRule.toEntity(): CategoryRuleEntity = CategoryRuleEntity(
    id = id,
    matcherType = matcherType.name,
    pattern = pattern,
    categoryId = categoryId,
    priority = priority,
    enabled = enabled,
)

fun ImportBatchEntity.toDomain(): ImportBatch = ImportBatch(
    id = id,
    accountId = accountId,
    fileName = fileName,
    importedAtEpochMs = importedAtEpochMs,
    checksum = checksum,
    bankProfileId = bankProfileId,
    rowCount = rowCount,
)

fun ImportBatch.toEntity(): ImportBatchEntity = ImportBatchEntity(
    id = id,
    accountId = accountId,
    fileName = fileName,
    importedAtEpochMs = importedAtEpochMs,
    checksum = checksum,
    bankProfileId = bankProfileId,
    rowCount = rowCount,
)

fun WidgetConfigEntity.toDomain(): WidgetConfig = WidgetConfig(
    id = id,
    type = WidgetType.valueOf(type),
    position = position,
)

fun WidgetConfig.toEntity(): WidgetConfigEntity = WidgetConfigEntity(
    id = id,
    type = type.name,
    position = position,
)

fun BankProfileEntity.toDomain(): BankProfile = BankProfile(
    id = id,
    bankName = bankName,
    delimiter = delimiter.first(),
    decimalSeparator = decimalSeparator.first(),
    groupingSeparator = groupingSeparator?.firstOrNull(),
    dateFormat = dateFormat,
    charset = charset,
    hasHeader = hasHeader,
    headerMarker = headerMarker,
    amountMode = AmountMode.valueOf(amountMode),
    dateColumn = dateColumn,
    descriptionColumn = descriptionColumn,
    amountColumn = amountColumn,
    debitColumn = debitColumn,
    creditColumn = creditColumn,
    currencySymbol = currencySymbol,
    sectionTerminator = sectionTerminator,
)

fun BankProfile.toEntity(): BankProfileEntity = BankProfileEntity(
    id = id,
    bankName = bankName,
    delimiter = delimiter.toString(),
    decimalSeparator = decimalSeparator.toString(),
    groupingSeparator = groupingSeparator?.toString(),
    dateFormat = dateFormat,
    charset = charset,
    hasHeader = hasHeader,
    headerMarker = headerMarker,
    amountMode = amountMode.name,
    dateColumn = dateColumn,
    descriptionColumn = descriptionColumn,
    amountColumn = amountColumn,
    debitColumn = debitColumn,
    creditColumn = creditColumn,
    currencySymbol = currencySymbol,
    sectionTerminator = sectionTerminator,
)
