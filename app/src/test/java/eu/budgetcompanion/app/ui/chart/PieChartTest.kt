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

    @Test
    fun `slice percentages sum to approximately 100`() {
        val slices = listOf(
            PieSlice("A", 100, Color.Red),
            PieSlice("B", 200, Color.Blue),
            PieSlice("C", 300, Color.Green),
        )

        val percentages = computeSlicePercentages(slices)

        assertThat(percentages.sum()).isWithin(0.01).of(100.0)
    }

    @Test
    fun `a single slice gets 100 percent`() {
        val slices = listOf(PieSlice("All", 500, Color.Red))

        val percentages = computeSlicePercentages(slices)

        assertThat(percentages).containsExactly(100.0)
    }

    @Test
    fun `empty or all-zero total returns all zero percentages without dividing by zero`() {
        assertThat(computeSlicePercentages(emptyList())).isEmpty()
        assertThat(computeSlicePercentages(listOf(PieSlice("Empty", 0, Color.Red)))).containsExactly(0.0)
    }

    @Test
    fun `percentages are proportional to each slice's value`() {
        val slices = listOf(
            PieSlice("Small", 100, Color.Red),
            PieSlice("Big", 200, Color.Blue),
        )

        val percentages = computeSlicePercentages(slices)

        assertThat(percentages[1]).isWithin(0.001).of(percentages[0] * 2)
    }
}
