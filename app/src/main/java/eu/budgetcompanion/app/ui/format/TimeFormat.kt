package eu.budgetcompanion.app.ui.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val lockoutFormatter = DateTimeFormatter.ofPattern("HH:mm:ss 'on' d MMM yyyy", Locale.ENGLISH)

/** Formats an epoch-millis instant (e.g. a lockout expiry) as a human-readable local time, e.g. "21:42:15 on 9 Jul 2026". */
fun formatEpochMs(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMs).atZone(zone).format(lockoutFormatter)
