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

    fun load(context: Context): List<SavedPlace> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PLACES, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                SavedPlace(
                    item.optString("id"),
                    item.optString("name", "Saved location"),
                    item.optDouble("lat", Double.NaN),
                    item.optDouble("lon", Double.NaN)
                ).takeIf { it.latitude.isFinite() && it.longitude.isFinite() }
            }
        } catch (_: Exception) { emptyList() }
    }

    fun add(context: Context, name: String, lat: Double, lon: Double): List<SavedPlace> {
        val updated = load(context).toMutableList()
        updated.add(0, SavedPlace(UUID.randomUUID().toString(), name.trim().ifBlank { "Saved location" }, lat, lon))
        persist(context, updated)
        saveLast(context, lat, lon)
        return updated
    }

    fun delete(context: Context, id: String): List<SavedPlace> {
        val updated = load(context).filterNot { it.id == id }
        persist(context, updated)
        return updated
    }

    fun saveLast(context: Context, lat: Double, lon: Double) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_LAT, lat.toString())
            .putString(KEY_LAST_LON, lon.toString())
            .apply()
    }

    fun last(context: Context): Pair<Double, Double>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LAST_LON, null)?.toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
    }

    private fun persist(context: Context, places: List<SavedPlace>) {
        val array = JSONArray()
        places.forEach { place ->
            array.put(JSONObject().put("id", place.id).put("name", place.name).put("lat", place.latitude).put("lon", place.longitude))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PLACES, array.toString()).apply()
    }
}
