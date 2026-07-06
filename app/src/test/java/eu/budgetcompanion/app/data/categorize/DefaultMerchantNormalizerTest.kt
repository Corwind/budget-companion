package eu.budgetcompanion.app.data.categorize

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DefaultMerchantNormalizerTest {

    private val normalizer = DefaultMerchantNormalizer()

    @Test
    fun `strips CB prefix and date and reference number`() {
        val result = normalizer.normalize("CB CARREFOUR MARKET 12/03 PARIS 00012345")
        assertThat(result).isEqualTo("CARREFOUR MARKET PARIS")
    }

    @Test
    fun `strips PAIEMENT CB prefix`() {
        val result = normalizer.normalize("PAIEMENT CB FNAC PARIS")
        assertThat(result).isEqualTo("FNAC PARIS")
    }

    @Test
    fun `strips PAIEMENT PAR CARTE prefix`() {
        val result = normalizer.normalize("PAIEMENT PAR CARTE AMAZON")
        assertThat(result).isEqualTo("AMAZON")
    }

    @Test
    fun `strips VIR prefix`() {
        val result = normalizer.normalize("VIR JOHN DOE")
        assertThat(result).isEqualTo("JOHN DOE")
    }

    @Test
    fun `strips VIREMENT prefix without matching VIR only`() {
        val result = normalizer.normalize("VIREMENT SALAIRE ACME CORP")
        assertThat(result).isEqualTo("SALAIRE ACME CORP")
    }

    @Test
    fun `strips PRLV prefix`() {
        val result = normalizer.normalize("PRLV EDF ENERGIE")
        assertThat(result).isEqualTo("EDF ENERGIE")
    }

    @Test
    fun `strips PRELEVEMENT prefix`() {
        val result = normalizer.normalize("PRELEVEMENT ORANGE TELECOM")
        assertThat(result).isEqualTo("ORANGE TELECOM")
    }

    @Test
    fun `strips ACHAT prefix`() {
        val result = normalizer.normalize("ACHAT LECLERC DRIVE")
        assertThat(result).isEqualTo("LECLERC DRIVE")
    }

    @Test
    fun `removes date with two digit year`() {
        val result = normalizer.normalize("CARREFOUR 12/03/24 PARIS")
        assertThat(result).isEqualTo("CARREFOUR PARIS")
    }

    @Test
    fun `removes date with four digit year`() {
        val result = normalizer.normalize("CARREFOUR 12/03/2024 PARIS")
        assertThat(result).isEqualTo("CARREFOUR PARIS")
    }

    @Test
    fun `removes date with dots`() {
        val result = normalizer.normalize("CARREFOUR 12.03.2024 PARIS")
        assertThat(result).isEqualTo("CARREFOUR PARIS")
    }

    @Test
    fun `removes iso date`() {
        val result = normalizer.normalize("CARREFOUR 2024-03-12 PARIS")
        assertThat(result).isEqualTo("CARREFOUR PARIS")
    }

    @Test
    fun `removes standalone digit runs`() {
        val result = normalizer.normalize("AMAZON 123456789012 EU")
        assertThat(result).isEqualTo("AMAZON EU")
    }

    @Test
    fun `drops punctuation`() {
        val result = normalizer.normalize("MC-DONALD'S, PARIS #12")
        assertThat(result).isEqualTo("MC DONALD S PARIS")
    }

    @Test
    fun `collapses whitespace and trims`() {
        val result = normalizer.normalize("  CARREFOUR    MARKET   PARIS  ")
        assertThat(result).isEqualTo("CARREFOUR MARKET PARIS")
    }

    @Test
    fun `upper cases lower case merchant`() {
        val result = normalizer.normalize("netflix.com")
        assertThat(result).isEqualTo("NETFLIX COM")
    }

    @Test
    fun `does not strip prefix-like substrings that are not leading`() {
        val result = normalizer.normalize("CINEMA CB PARIS")
        assertThat(result).isEqualTo("CINEMA CB PARIS")
    }

    @Test
    fun `does not strip word containing prefix without boundary`() {
        val result = normalizer.normalize("VIRTUAL STORE")
        assertThat(result).isEqualTo("VIRTUAL STORE")
    }

    @Test
    fun `handles empty string`() {
        val result = normalizer.normalize("")
        assertThat(result).isEqualTo("")
    }

    @Test
    fun `handles blank string`() {
        val result = normalizer.normalize("   ")
        assertThat(result).isEqualTo("")
    }

    @Test
    fun `handles string that is only prefix`() {
        val result = normalizer.normalize("CB")
        assertThat(result).isEqualTo("")
    }

    @Test
    fun `handles string that is only digits and dates`() {
        val result = normalizer.normalize("12/03/2024 00012345")
        assertThat(result).isEqualTo("")
    }

    @Test
    fun `is deterministic across calls`() {
        val input = "CB CARREFOUR MARKET 12/03 PARIS 00012345"
        assertThat(normalizer.normalize(input)).isEqualTo(normalizer.normalize(input))
    }

    @Test
    fun `is idempotent when normalizing already normalized output`() {
        val input = "CB CARREFOUR MARKET 12/03 PARIS 00012345"
        val once = normalizer.normalize(input)
        val twice = normalizer.normalize(once)
        assertThat(twice).isEqualTo(once)
    }

    @Test
    fun `is idempotent for arbitrary merchant name`() {
        val input = "AMAZON EU SARL"
        val once = normalizer.normalize(input)
        val twice = normalizer.normalize(once)
        assertThat(twice).isEqualTo(once)
    }

    @Test
    fun `strips a prefix that is exposed only after a date is removed`() {
        // Regression: prefixes must be stripped AFTER dates, or the leading CB survives here.
        val result = normalizer.normalize("ACHAT 15/03 CB CARREFOUR 00012345")
        assertThat(result).isEqualTo("CARREFOUR")
    }

    @Test
    fun `is idempotent for a prefix-after-date input`() {
        val input = "ACHAT 15/03 CB CARREFOUR 00012345"
        val once = normalizer.normalize(input)
        val twice = normalizer.normalize(once)
        assertThat(twice).isEqualTo(once)
    }
}
