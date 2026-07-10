package eu.budgetcompanion.app.ui.chart

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PieChartTest {

    @Test
    fun `sweep angles sum to 360 degrees`() {
        val slices = listOf(
            PieSlice("A", 100, Color.Red),
            PieSlice("B", 200, Color.Blue),
            PieSlice("C", 300, Color.Green),
        )

        val angles = computeSweepAngles(slices)

        assertThat(angles.sum()).isWithin(0.01f).of(360f)
    }

    @Test
    fun `a single 100 percent slice gets the full circle`() {
        val slices = listOf(PieSlice("All", 500, Color.Red))

        val angles = computeSweepAngles(slices)

        assertThat(angles).containsExactly(360f)
    }

    @Test
    fun `zero-total input does not divide by zero`() {
        val slices = listOf(PieSlice("Empty", 0, Color.Red))

        val angles = computeSweepAngles(slices)

        assertThat(angles).containsExactly(0f)
    }

    @Test
    fun `empty input yields an empty result`() {
        assertThat(computeSweepAngles(emptyList())).isEmpty()
    }

    @Test
    fun `angles are proportional to each slice's share`() {
        val slices = listOf(
            PieSlice("Half", 50, Color.Red),
            PieSlice("Half2", 50, Color.Blue),
        )

        val angles = computeSweepAngles(slices)

        assertThat(angles).containsExactly(180f, 180f).inOrder()
    }
}
