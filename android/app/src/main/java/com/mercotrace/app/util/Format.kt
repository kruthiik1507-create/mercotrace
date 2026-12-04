package com.mercotrace.app.util

import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.LocalTime
import java.util.Locale

private val dateTime = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
private val dateOnly = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

private fun parse(iso: String?): OffsetDateTime? = try {
    iso?.let { OffsetDateTime.parse(it) }
} catch (_: Exception) {
    null
}

fun formatDateTime(iso: String?): String =
    parse(iso)?.atZoneSameInstant(ZoneId.systemDefault())?.format(dateTime) ?: "—"

fun timeAgo(iso: String?): String {
    val t = parse(iso) ?: return ""
    val s = Duration.between(t.toInstant(), java.time.Instant.now()).seconds.coerceAtLeast(0)
    return when {
        s < 45 -> "just now"
        s < 3600 -> "${(s + 30) / 60} min ago"
        s < 86400 -> "${(s + 1800) / 3600} h ago"
        s < 7 * 86400 -> "${(s + 43200) / 86400} d ago"
        else -> t.atZoneSameInstant(ZoneId.systemDefault()).format(dateOnly)
    }
}

fun greeting(): String {
    val h = LocalTime.now().hour
    return when {
        h < 12 -> "Good morning"
        h < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}
