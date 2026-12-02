package app.veyl.core

import java.time.LocalDate

enum class Severity { ALERT, NOTICE, NORMAL }

/** top* -> OPEN; fg*, fgsvc* -> FOREGROUND_SERVICE; bg*, cch* -> BACKGROUND. */
enum class AccessState { OPEN, FOREGROUND_SERVICE, BACKGROUND, UNKNOWN }

data class AccessRecord(
    val pkg: String,
    val op: String,
    val state: AccessState,
    val timeMillis: Long,
    val viaProxy: Boolean,
)

sealed interface ParseResult<out T> {
    data class Ok<T>(val value: T) : ParseResult<T>
    data class Failed(val reason: String) : ParseResult<Nothing>
}

data class BatteryHealth(
    val healthPercent: Int?,
    val firstUseDate: LocalDate?,
    val maxTempC: Double?,
)

data class AppSnapshot(
    val pkg: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val installer: String?,
    val granted: Set<String>,
    val special: Set<String>,
)

/** [key] is the dedupe identity: the same key is never stored twice. */
data class Event(
    val time: Long,
    val severity: Severity,
    val kind: String,
    val pkg: String?,
    val title: String,
    val details: String,
    val key: String,
)

data class BatterySample(val time: Long, val level: Int, val plugged: Boolean, val tempC: Double)
