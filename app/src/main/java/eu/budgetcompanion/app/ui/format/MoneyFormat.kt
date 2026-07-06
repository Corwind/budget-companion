package eu.budgetcompanion.app.ui.format

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private val euroFormat: NumberFormat = NumberFormat.getCurrencyInstance(Locale.FRANCE)

/** Formats signed minor units (cents) as a French-style EUR string, e.g. -123456 -> "-1 234,56 €". */
fun formatCents(cents: Long): String =
    euroFormat.format(BigDecimal.valueOf(cents).movePointLeft(2))
