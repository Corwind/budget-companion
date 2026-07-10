package eu.budgetcompanion.app.data.backup

import eu.budgetcompanion.app.domain.backup.BackupAccount
import eu.budgetcompanion.app.domain.backup.BackupBankProfile
import eu.budgetcompanion.app.domain.backup.BackupCategory
import eu.budgetcompanion.app.domain.backup.BackupCategoryRule
import eu.budgetcompanion.app.domain.backup.BackupTransaction
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

fun Account.toBackup(): BackupAccount =
    BackupAccount(id = id, name = name, type = type.name, currency = currency, bankProfileId = bankProfileId, accountNumber = accountNumber)

fun BackupAccount.toDomain(): Account =
    Account(id = id, name = name, type = AccountType.valueOf(type), currency = currency, bankProfileId = bankProfileId, accountNumber = accountNumber)

fun Category.toBackup(): BackupCategory =
    BackupCategory(id = id, name = name, color = color, parentId = parentId)

fun BackupCategory.toDomain(): Category =
    Category(id = id, name = name, color = color, parentId = parentId)

fun CategoryRule.toBackup(): BackupCategoryRule = BackupCategoryRule(
    id = id,
    matcherType = matcherType.name,
    pattern = pattern,
    categoryId = categoryId,
    priority = priority,
    enabled = enabled,
)

fun BackupCategoryRule.toDomain(): CategoryRule = CategoryRule(
    id = id,
    matcherType = MatcherType.valueOf(matcherType),
    pattern = pattern,
    categoryId = categoryId,
    priority = priority,
    enabled = enabled,
)

fun BankProfile.toBackup(): BackupBankProfile = BackupBankProfile(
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

fun BackupBankProfile.toDomain(): BankProfile = BankProfile(
    id = id,
    bankName = bankName,
    delimiter = delimiter[0],
    decimalSeparator = decimalSeparator[0],
    groupingSeparator = groupingSeparator?.get(0),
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

fun Transaction.toBackup(): BackupTransaction = BackupTransaction(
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

fun BackupTransaction.toDomain(): Transaction = Transaction(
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
