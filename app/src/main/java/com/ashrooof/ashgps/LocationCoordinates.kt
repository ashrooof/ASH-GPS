package com.ashrooof.ashgps

/**
 * Shared validation for user-entered and persisted mock coordinates.
 * Parsing is deliberately locale-independent: coordinates always use a dot decimal separator.
 */
internal object LocationCoordinates {
    fun isValid(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

    fun parse(value: String): Pair<Double, Double>? {
        val parts = value.trim().split(Regex("[,;\\s]+")).filter { it.isNotBlank() }
        if (parts.size != 2) return null
        val latitude = parts[0].toDoubleOrNull() ?: return null
        val longitude = parts[1].toDoubleOrNull() ?: return null
        return if (isValid(latitude, longitude)) latitude to longitude else null
    }
}
