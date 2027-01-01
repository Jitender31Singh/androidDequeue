package com.appvendor.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtils {
    fun formatToIstReadableTime(isoString: String): String {
        if (isoString.isBlank()) return "--:--"
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
            parser.timeZone = TimeZone.getTimeZone("UTC")
            var date = parser.parse(isoString)
            if (date == null) {
                val parser2 = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.getDefault())
                parser2.timeZone = TimeZone.getTimeZone("UTC")
                date = parser2.parse(isoString)
            }
            if (date != null) {
                val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                formatter.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
                formatter.format(date)
            } else {
                isoString
            }
        } catch (e: Exception) {
            isoString
        }
    }

    fun formatMillisToIstReadableTime(millis: Long): String {
        return try {
            val date = Date(millis)
            val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
            formatter.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            formatter.format(date)
        } catch (e: Exception) {
            "--:--"
        }
    }

    fun waitingMinutes(isoString: String, nowMillis: Long = System.currentTimeMillis()): Long {
        if (isoString.isBlank()) return 0L
        return try {
            val formats = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ss"
            )
            var parsed: Date? = null
            for (pattern in formats) {
                val p = SimpleDateFormat(pattern, Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                parsed = runCatching { p.parse(isoString) }.getOrNull()
                if (parsed != null) break
            }
            if (parsed != null) ((nowMillis - parsed.time) / 60_000L).coerceAtLeast(0L) else 0L
        } catch (e: Exception) {
            0L
        }
    }
}
