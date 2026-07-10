package eu.budgetcompanion.app.data.parser

import eu.budgetcompanion.app.data.bankprofile.SeedBankProfiles
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.parser.StatementFormat
import eu.budgetcompanion.app.domain.parser.StatementFormatDetector

/**
 * Content-based statement recognizer. Matches a file against the known bank formats by header
 * signature (namespace/encoding-agnostic: decodes bytes as Latin-1 so ASCII header tokens are
 * readable regardless of the real charset) and extracts the bank account number where the format
 * exposes one (BoursoBank column, Crédit Agricole preamble). Returns [StatementFormat.Camt053] for
 * ISO 20022 XML, or [StatementFormat.Unrecognized].
 */
class DefaultStatementFormatDetector(
    private val profiles: List<BankProfile> = SeedBankProfiles.profiles,
) : StatementFormatDetector {

    override fun detect(bytes: ByteArray): StatementFormat {
        // Strip a UTF-8 BOM at the byte level: decoding it as Latin-1 would otherwise leave 3 junk
        // chars ("Ï»¿") in front of the first header token and break signature matching.
        val body = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
        // Latin-1 is a lossless byte->char map; enough to read the ASCII header tokens we key on.
        val text = String(body, Charsets.ISO_8859_1)

        if (text.contains("BkToCstmrStmt") || text.contains("camt.053")) {
            return StatementFormat.Camt053
        }

        return when {
            text.contains("Date;Date valeur;Libellé") ->
                csv("Crédit Agricole", creditAgricoleAccount(text))
            text.contains("dateOp;dateVal;label") ->
                csv("BoursoBank", boursoAccount(text))
            text.contains("Current Accounts Transaction Statements") ->
                csv("Revolut Consolidated", null)
            text.contains("Type,Product,Started Date,Completed Date,Description,Amount") ->
                csv("Revolut", null)
            text.contains("\"datetime\",\"date\",\"account_type\"") ->
                csv("Trade Republic", null)
            else -> StatementFormat.Unrecognized
        }
    }

    private fun csv(bankName: String, accountNumber: String?): StatementFormat {
        val profile = profiles.firstOrNull { it.bankName == bankName } ?: return StatementFormat.Unrecognized
        return StatementFormat.Csv(profile, accountNumber)
    }

    /** Crédit Agricole preamble: `Compte de Dépôt carte n° 96420847243`. */
    private fun creditAgricoleAccount(text: String): String? =
        Regex("n[°º]\\s*([A-Za-z0-9]+)").find(text)?.groupValues?.get(1)

    /** BoursoBank: `accountNum` is column index 8 of the first data row after the header. */
    private fun boursoAccount(text: String): String? {
        val lines = text.split(Regex("\\r\\n|\\r|\\n")).filter { it.isNotBlank() }
        val headerIdx = lines.indexOfFirst { it.startsWith("dateOp;") }
        val dataRow = lines.getOrNull(headerIdx + 1) ?: return null
        val fields = dataRow.split(';')
        return fields.getOrNull(8)?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }
    }
}
