package eu.budgetcompanion.app.data.parser

import eu.budgetcompanion.app.domain.model.ParseError
import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import eu.budgetcompanion.app.domain.parser.Camt053Parser
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.SAXException

/**
 * DOM-based CAMT.053 (ISO 20022 bank-to-customer statement) parser. Namespace-agnostic: matches
 * elements by local name so it works regardless of whether the document declares a default
 * namespace or a prefixed one.
 *
 * Hardened against XXE / entity-expansion attacks since the input is an untrusted bank file:
 * DOCTYPE declarations are disallowed outright, external general/parameter entities and external
 * DTD loading are disabled, entity references are not expanded, and secure processing is enabled.
 */
class DefaultCamt053Parser : Camt053Parser {

    override fun parse(bytes: ByteArray): ParseResult {
        val document = try {
            newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (e: SAXException) {
            return ParseResult(emptyList(), listOf(ParseError(0, e.message ?: "invalid XML", "")))
        } catch (e: Exception) {
            return ParseResult(emptyList(), listOf(ParseError(0, e.message ?: "invalid XML", "")))
        }

        val entries = document.getElementsByLocalName("Ntry")
        val transactions = mutableListOf<ParsedTransaction>()
        val errors = mutableListOf<ParseError>()

        for (index in 0 until entries.length) {
            val entry = entries.item(index) as? Element ?: continue
            try {
                transactions.add(toTransaction(entry))
            } catch (e: Exception) {
                errors.add(ParseError(index + 1, e.message ?: "parse error", snippet(entry)))
            }
        }

        return ParseResult(transactions, errors)
    }

    private fun toTransaction(entry: Element): ParsedTransaction {
        val amtElement = entry.firstChildByLocalName("Amt")
            ?: error("missing Amt")
        val amtText = amtElement.textContent?.trim().orEmpty()
        if (amtText.isEmpty()) error("blank Amt")
        val amountCents = try {
            BigDecimal(amtText)
                .movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (e: Exception) {
            error("invalid Amt value: $amtText")
        }

        val indText = entry.firstChildByLocalName("CdtDbtInd")?.textContent?.trim().orEmpty()
        val signedCents = when (indText.uppercase()) {
            "DBIT" -> -amountCents
            "CRDT" -> amountCents
            else -> error("missing or unknown CdtDbtInd: $indText")
        }

        val extracted = extractDate(entry) ?: error("no parseable date")
        val description = extractDescription(entry)

        return ParsedTransaction(extracted.date, signedCents, description, bookedAt = extracted.bookedAt)
    }

    /** [bookedAt] is non-null only when the source carried a real DtTm (date+time) element,
     *  not merely a date-only Dt. */
    private data class ExtractedDate(val date: LocalDate, val bookedAt: LocalDateTime?)

    private fun extractDate(entry: Element): ExtractedDate? {
        val bookgDt = entry.firstChildByLocalName("BookgDt")
        val valDt = entry.firstChildByLocalName("ValDt")
        return dateFrom(bookgDt) ?: dateFrom(valDt)
    }

    private fun dateFrom(container: Element?): ExtractedDate? {
        if (container == null) return null
        container.firstChildByLocalName("Dt")?.textContent?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { text ->
                try {
                    return ExtractedDate(LocalDate.parse(text), bookedAt = null)
                } catch (e: DateTimeParseException) {
                    // fall through to DtTm
                }
            }
        container.firstChildByLocalName("DtTm")?.textContent?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { text ->
                val dateTime = parseDateTime(text)
                if (dateTime != null) return ExtractedDate(dateTime.toLocalDate(), bookedAt = dateTime)
                val fallbackDate = try {
                    LocalDate.parse(text.substringBefore('T'))
                } catch (e: DateTimeParseException) {
                    null
                }
                return fallbackDate?.let { ExtractedDate(it, bookedAt = null) }
            }
        return null
    }

    private fun parseDateTime(text: String): LocalDateTime? {
        return try {
            OffsetDateTime.parse(text).toLocalDateTime()
        } catch (e: DateTimeParseException) {
            try {
                LocalDateTime.parse(text)
            } catch (e2: DateTimeParseException) {
                null
            }
        }
    }

    private fun extractDescription(entry: Element): String {
        val ustrdNodes = entry.getElementsByTagNameNS("*", "Ustrd")
        val ustrdTexts = (0 until ustrdNodes.length)
            .mapNotNull { ustrdNodes.item(it).textContent?.trim()?.takeIf { text -> text.isNotEmpty() } }
        if (ustrdTexts.isNotEmpty()) {
            return ustrdTexts.joinToString(" ").collapseWhitespace()
        }
        val addtl = entry.firstChildByLocalName("AddtlNtryInf")?.textContent?.trim().orEmpty()
        return addtl.collapseWhitespace()
    }

    private fun String.collapseWhitespace(): String =
        trim().replace(Regex("\\s+"), " ")

    private fun snippet(entry: Element): String {
        val text = entry.textContent?.trim().orEmpty().collapseWhitespace()
        return if (text.length > 120) text.take(120) else text
    }

    private fun newDocumentBuilder(): javax.xml.parsers.DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.isExpandEntityReferences = false
        factory.isXIncludeAware = false
        factory.isNamespaceAware = true
        return factory.newDocumentBuilder()
    }
}

private fun org.w3c.dom.Document.getElementsByLocalName(localName: String): org.w3c.dom.NodeList =
    getElementsByTagNameNS("*", localName)

private fun Element.firstChildByLocalName(localName: String): Element? {
    val children = childNodes
    for (i in 0 until children.length) {
        val node = children.item(i)
        if (node.nodeType == Node.ELEMENT_NODE && node.localName == localName) {
            return node as Element
        }
    }
    return null
}
