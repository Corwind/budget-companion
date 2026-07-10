package eu.budgetcompanion.app.data.parser

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Test

class DefaultCamt053ParserTest {

    private val parser = DefaultCamt053Parser()

    @Test
    fun `default namespace document parses debit and credit entries with signed cents`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt>
                  <Ntry>
                    <Amt Ccy="EUR">42.50</Amt>
                    <CdtDbtInd>DBIT</CdtDbtInd>
                    <BookgDt><Dt>2024-01-15</Dt></BookgDt>
                    <NtryDtls>
                      <TxDtls>
                        <RmtInf><Ustrd>Grocery store</Ustrd></RmtInf>
                      </TxDtls>
                    </NtryDtls>
                  </Ntry>
                  <Ntry>
                    <Amt Ccy="EUR">100.00</Amt>
                    <CdtDbtInd>CRDT</CdtDbtInd>
                    <BookgDt><Dt>2024-01-16</Dt></BookgDt>
                    <NtryDtls>
                      <TxDtls>
                        <RmtInf><Ustrd>Salary</Ustrd></RmtInf>
                      </TxDtls>
                    </NtryDtls>
                  </Ntry>
                </Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray()

        val result = parser.parse(xml)

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(2)

        val debit = result.transactions[0]
        assertThat(debit.date).isEqualTo(LocalDate.of(2024, 1, 15))
        assertThat(debit.amountCents).isEqualTo(-4250L)
        assertThat(debit.rawDescription).isEqualTo("Grocery store")

        val credit = result.transactions[1]
        assertThat(credit.date).isEqualTo(LocalDate.of(2024, 1, 16))
        assertThat(credit.amountCents).isEqualTo(10000L)
        assertThat(credit.rawDescription).isEqualTo("Salary")
    }

    @Test
    fun `prefixed namespace document parses identically`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <camt:Document xmlns:camt="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <camt:BkToCstmrStmt>
                <camt:Stmt>
                  <camt:Ntry>
                    <camt:Amt Ccy="EUR">42.50</camt:Amt>
                    <camt:CdtDbtInd>DBIT</camt:CdtDbtInd>
                    <camt:BookgDt><camt:Dt>2024-01-15</camt:Dt></camt:BookgDt>
                    <camt:NtryDtls>
                      <camt:TxDtls>
                        <camt:RmtInf><camt:Ustrd>Grocery store</camt:Ustrd></camt:RmtInf>
                      </camt:TxDtls>
                    </camt:NtryDtls>
                  </camt:Ntry>
                </camt:Stmt>
              </camt:BkToCstmrStmt>
            </camt:Document>
        """.trimIndent().toByteArray()

        val result = parser.parse(xml)

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(1)
        val tx = result.transactions[0]
        assertThat(tx.date).isEqualTo(LocalDate.of(2024, 1, 15))
        assertThat(tx.amountCents).isEqualTo(-4250L)
        assertThat(tx.rawDescription).isEqualTo("Grocery store")
    }

    @Test
    fun `ValDt is used when BookgDt is absent`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<ValDt><Dt>2024-03-01</Dt></ValDt>",
        )

        val result = parser.parse(xml)

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(1)
        assertThat(result.transactions[0].date).isEqualTo(LocalDate.of(2024, 3, 1))
    }

    @Test
    fun `BookgDt takes precedence over ValDt when both present`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><Dt>2024-03-01</Dt></BookgDt><ValDt><Dt>2024-04-01</Dt></ValDt>",
        )

        val result = parser.parse(xml)

        assertThat(result.transactions[0].date).isEqualTo(LocalDate.of(2024, 3, 1))
    }

    @Test
    fun `DtTm datetime yields the correct LocalDate`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><DtTm>2024-05-20T14:30:00+01:00</DtTm></BookgDt>",
        )

        val result = parser.parse(xml)

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions[0].date).isEqualTo(LocalDate.of(2024, 5, 20))
    }

    @Test
    fun `DtTm with a real time component captures bookedAt`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><DtTm>2024-05-20T14:30:00+01:00</DtTm></BookgDt>",
        )

        val result = parser.parse(xml)

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions[0].bookedAt).isEqualTo(LocalDateTime.of(2024, 5, 20, 14, 30, 0))
    }

    @Test
    fun `DtTm without an offset still captures bookedAt`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><DtTm>2024-05-20T09:15:30</DtTm></BookgDt>",
        )

        val result = parser.parse(xml)

        assertThat(result.transactions[0].bookedAt).isEqualTo(LocalDateTime.of(2024, 5, 20, 9, 15, 30))
    }

    @Test
    fun `date-only Dt leaves bookedAt null`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><Dt>2024-05-20</Dt></BookgDt>",
        )

        val result = parser.parse(xml)

        assertThat(result.transactions[0].date).isEqualTo(LocalDate.of(2024, 5, 20))
        assertThat(result.transactions[0].bookedAt).isNull()
    }

    @Test
    fun `multiple Ustrd elements are joined with a space`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>",
            remitBlock = "<NtryDtls><TxDtls><RmtInf>" +
                "<Ustrd>Part one</Ustrd><Ustrd>part two</Ustrd>" +
                "</RmtInf></TxDtls></NtryDtls>",
        )

        val result = parser.parse(xml)

        assertThat(result.transactions[0].rawDescription).isEqualTo("Part one part two")
    }

    @Test
    fun `AddtlNtryInf is used as fallback when no RmtInf is present`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>",
            remitBlock = "<AddtlNtryInf>Card payment</AddtlNtryInf>",
        )

        val result = parser.parse(xml)

        assertThat(result.transactions[0].rawDescription).isEqualTo("Card payment")
    }

    @Test
    fun `missing description yields empty string`() {
        val xml = entryXml(
            amt = "10.00",
            ind = "CRDT",
            dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>",
            remitBlock = "",
        )

        val result = parser.parse(xml)

        assertThat(result.transactions[0].rawDescription).isEqualTo("")
    }

    @Test
    fun `exact cents are computed without rounding error`() {
        val xml = entryXml(amt = "1234.56", ind = "CRDT", dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>")
        val result = parser.parse(xml)
        assertThat(result.transactions[0].amountCents).isEqualTo(123456L)

        val xml2 = entryXml(amt = "0.10", ind = "DBIT", dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>")
        val result2 = parser.parse(xml2)
        assertThat(result2.transactions[0].amountCents).isEqualTo(-10L)
    }

    @Test
    fun `malformed entry missing Amt produces an error while other entries still parse`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt>
                  <Ntry>
                    <CdtDbtInd>DBIT</CdtDbtInd>
                    <BookgDt><Dt>2024-01-15</Dt></BookgDt>
                  </Ntry>
                  <Ntry>
                    <Amt Ccy="EUR">5.00</Amt>
                    <CdtDbtInd>CRDT</CdtDbtInd>
                    <BookgDt><Dt>2024-01-16</Dt></BookgDt>
                  </Ntry>
                </Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray()

        val result = parser.parse(xml)

        assertThat(result.transactions).hasSize(1)
        assertThat(result.transactions[0].amountCents).isEqualTo(500L)
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors[0].lineNumber).isEqualTo(1)
    }

    @Test
    fun `malformed entry with unknown CdtDbtInd produces an error`() {
        val xml = entryXml(amt = "5.00", ind = "XXXX", dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>")

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
    }

    @Test
    fun `malformed entry with no parseable date produces an error`() {
        val xml = entryXml(amt = "5.00", ind = "CRDT", dateBlock = "")

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
    }

    @Test
    fun `malformed entry with bad amount produces an error`() {
        val xml = entryXml(amt = "not-a-number", ind = "CRDT", dateBlock = "<BookgDt><Dt>2024-01-01</Dt></BookgDt>")

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
    }

    @Test
    fun `not well-formed XML returns an error result without throwing`() {
        val xml = "<Document><Unclosed></Document>".toByteArray()

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors[0].lineNumber).isEqualTo(0)
    }

    @Test
    fun `document with a DOCTYPE declaring an external entity is rejected without throwing or expanding it`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE Document [
              <!ENTITY xxe SYSTEM "file:///etc/passwd">
            ]>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt>
                  <Ntry>
                    <Amt Ccy="EUR">5.00</Amt>
                    <CdtDbtInd>CRDT</CdtDbtInd>
                    <BookgDt><Dt>2024-01-01</Dt></BookgDt>
                    <AddtlNtryInf>&xxe;</AddtlNtryInf>
                  </Ntry>
                </Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray()

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors[0].rawLine).isEmpty()
    }

    @Test
    fun `document with a DOCTYPE declaring an internal entity is rejected without throwing or expanding it`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE Document [
              <!ENTITY lol "lol">
            ]>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt>
                  <Ntry>
                    <Amt Ccy="EUR">5.00</Amt>
                    <CdtDbtInd>CRDT</CdtDbtInd>
                    <BookgDt><Dt>2024-01-01</Dt></BookgDt>
                    <AddtlNtryInf>&lol;</AddtlNtryInf>
                  </Ntry>
                </Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray()

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
    }

    @Test
    fun `document with no Ntry elements yields an empty transaction list`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt></Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray()

        val result = parser.parse(xml)

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).isEmpty()
    }

    private fun entryXml(
        amt: String,
        ind: String,
        dateBlock: String,
        remitBlock: String = "<NtryDtls><TxDtls><RmtInf><Ustrd>desc</Ustrd></RmtInf></TxDtls></NtryDtls>",
    ): ByteArray {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt>
                  <Ntry>
                    <Amt Ccy="EUR">$amt</Amt>
                    <CdtDbtInd>$ind</CdtDbtInd>
                    $dateBlock
                    $remitBlock
                  </Ntry>
                </Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray()
    }
}
