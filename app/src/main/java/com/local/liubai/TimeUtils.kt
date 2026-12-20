package com.local.liubai

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object TimeUtils {

    val PRESETS = listOf(
        TimezonePreset("香港 (UTC+8)", "Asia/Hong_Kong"),
        TimezonePreset("槟城 (UTC+8)", "Asia/Kuala_Lumpur"),
        TimezonePreset("珀斯 (UTC+8)", "Australia/Perth"),
        TimezonePreset("新加坡 (UTC+8)", "Asia/Singapore")
    )

    private val NOTE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm")

    private val FILE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")

    private val LEADING_TIME_REGEX = Regex("^\\d{4}年\\d{2}月\\d{2}日 \\d{2}:\\d{2}")

    fun safeZoneId(zoneIdStr: String): ZoneId {
        return try {
            ZoneId.of(zoneIdStr.trim())
        } catch (_: Exception) {
            ZoneId.of("Asia/Hong_Kong")
        }
    }

    fun formatMillis(millis: Long, zoneIdStr: String): String {
        val zone = safeZoneId(zoneIdStr)
        return Instant.ofEpochMilli(millis).atZone(zone).format(NOTE_TIME_FORMATTER)
    }

    fun formatNow(zoneIdStr: String): String {
        val zone = safeZoneId(zoneIdStr)
        return ZonedDateTime.now(zone).format(NOTE_TIME_FORMATTER)
    }

    fun formatFileTimestamp(zoneIdStr: String): String {
        val zone = safeZoneId(zoneIdStr)
        return ZonedDateTime.now(zone).format(FILE_TIME_FORMATTER)
    }

    fun startsWithFormattedTime(text: String): Boolean {
        return LEADING_TIME_REGEX.containsMatchIn(text.trimStart())
    }
}
