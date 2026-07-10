package eu.budgetcompanion.app.ui.format

import com.google.common.truth.Truth.assertThat
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class TimeFormatTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun `formats an epoch millis instant as a human-readable local time`() {
        val epochMs = ZonedDateTime.of(2026, 7, 9, 21, 42, 15, 0, utc).toInstant().toEpochMilli()

        assertThat(formatEpochMs(epochMs, utc)).isEqualTo("21:42:15 on 9 Jul 2026")
    }

    @Test
    fun `pads single-digit hours minutes and seconds`() {
        val epochMs = ZonedDateTime.of(2026, 1, 1, 1, 2, 3, 0, utc).toInstant().toEpochMilli()

        assertThat(formatEpochMs(epochMs, utc)).isEqualTo("01:02:03 on 1 Jan 2026")
    }
}
