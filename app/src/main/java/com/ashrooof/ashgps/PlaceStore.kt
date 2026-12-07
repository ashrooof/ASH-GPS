package com.ashrooof.ashgps

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class SavedPlace(val id: String, val name: String, val latitude: Double, val longitude: Double)

object PlaceStore {
    private const val PREFS = "ash_gps_places"
    private const val KEY_PLACES = "places"
    private const val KEY_LAST_LAT = "last_lat"
    private const val KEY_LAST_LON = "last_lon"
    private const val KEY_DEFAULT_COORDINATES_MIGRATED = "legacy_default_coordinates_migrated"

    @Synchronized fun load(context: Context): List<SavedPlace> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PLACES, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val lat = item.optDouble("lat", Double.NaN)
                val lon = item.optDouble("lon", Double.NaN)
                if (!valid(lat, lon)) return@mapNotNull null
                SavedPlace(item.optString("id"), item.optString("name", "Saved location"), lat, lon)
            }
        } catch (_: Exception) { emptyList() }
    }

    @Synchronized fun add(context: Context, name: String, lat: Double, lon: Double): List<SavedPlace> {
        if (!valid(lat, lon)) return load(context)
        val updated = load(context).toMutableList()
        updated.add(0, SavedPlace(UUID.randomUUID().toString(), cleanName(name), lat, lon))
        persist(context, updated)
        saveLast(context, lat, lon)
        return updated
    }

    @Synchronized fun rename(context: Context, id: String, name: String): Boolean {
        var found = false
        val updated = load(context).map {
            if (it.id == id) { found = true; it.copy(name = cleanName(name)) } else it
        }
        if (found) persist(context, updated)
        return found
    }

    @Synchronized fun delete(context: Context, id: String): Boolean {
        val before = load(context)
        val updated = before.filterNot { it.id == id }
        if (updated.size == before.size) return false
        persist(context, updated)
        return true
    }

    fun find(context: Context, id: String): SavedPlace? = load(context).firstOrNull { it.id == id }

    fun toJson(context: Context): String {
        val array = JSONArray()
        load(context).forEach { place ->
            array.put(JSONObject().put("id", place.id).put("name", place.name).put("lat", place.latitude).put("lon", place.longitude))
        }
        return array.toString()
    }

    fun saveLast(context: Context, lat: Double, lon: Double) {
        if (!valid(lat, lon)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_LAT, lat.toString())
            .putString(KEY_LAST_LON, lon.toString())
            .apply()
    }

    fun last(context: Context): Pair<Double, Double>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_DEFAULT_COORDINATES_MIGRATED, false)) {
            val oldLat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull()
            val oldLon = prefs.getString(KEY_LAST_LON, null)?.toDoubleOrNull()
            val editor = prefs.edit().putBoolean(KEY_DEFAULT_COORDINATES_MIGRATED, true)
            if (oldLat == 30.0444 && oldLon == 31.2357) {
                editor.remove(KEY_LAST_LAT).remove(KEY_LAST_LON)
            }
            editor.apply()
        }
        val lat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LAST_LON, null)?.toDoubleOrNull() ?: return null
        return if (valid(lat, lon)) lat to lon else null
    }

    private fun persist(context: Context, places: List<SavedPlace>) {
        val array = JSONArray()
        places.forEach { place ->
            array.put(JSONObject().put("id", place.id).put("name", place.name).put("lat", place.latitude).put("lon", place.longitude))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PLACES, array.toString()).commit()
    }

    private fun cleanName(value: String) = value.trim().take(42).ifBlank { "Saved location" }
    private fun valid(lat: Double, lon: Double) = lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0
}
