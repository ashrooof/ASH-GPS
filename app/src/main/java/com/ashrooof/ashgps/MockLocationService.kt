package com.ashrooof.ashgps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log

class MockLocationService : Service() {
    private lateinit var locationManager: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var latitude = Double.NaN
    private var longitude = Double.NaN
    private var lastNotificationText: String? = null
    private var lastBroadcastStatus: String? = null
    private var lastBroadcastDetail: String? = null
    private var lastBroadcastLat = Double.NaN
    private var lastBroadcastLon = Double.NaN
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val ticker = object : Runnable {
        override fun run() {
            publishLocation()
            handler.postDelayed(this, UPDATE_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val saved = getSharedPreferences(PREFS, MODE_PRIVATE)
        val incomingLat = intent?.getDoubleExtra(EXTRA_LAT, Double.NaN) ?: Double.NaN
        val incomingLon = intent?.getDoubleExtra(EXTRA_LON, Double.NaN) ?: Double.NaN
        val storedLat = saved.getFloat(KEY_LAT, Float.NaN).toDouble()
        val storedLon = saved.getFloat(KEY_LON, Float.NaN).toDouble()
        latitude = if (incomingLat.isFinite() && incomingLat in -90.0..90.0) incomingLat else storedLat
        longitude = if (incomingLon.isFinite() && incomingLon in -180.0..180.0) incomingLon else storedLon
        if (!validCoordinates(latitude, longitude)) {
            saveState(false, "COORDINATES REQUIRED", "Enter coordinates before starting ASH GPS")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        saved.edit().putFloat(KEY_LAT, latitude.toFloat()).putFloat(KEY_LON, longitude.toFloat()).apply()

        val notification = buildNotification("Preparing mock location…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        return START_STICKY
    }

    private fun publishLocation() {
        var published = false
        var firstError: String? = null
        for (provider in providers) {
            try {
                try {
                    locationManager.addTestProvider(
                        provider, false, false, false, false,
                        true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE
                    )
                } catch (_: IllegalArgumentException) {
                    // Existing test provider: update it rather than registering a second copy.
                }
                locationManager.setTestProviderEnabled(provider, true)
                val location = Location(provider).apply {
                    latitude = this@MockLocationService.latitude
                    longitude = this@MockLocationService.longitude
                    accuracy = 2.5f
                    altitude = 0.0
                    speed = 0f
                    bearing = 0f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                }
                locationManager.setTestProviderLocation(provider, location)
                published = true
            } catch (error: SecurityException) {
                firstError = error.message ?: "Select ASH GPS as the mock location app"
                Log.e(TAG, "Mock location permission is not enabled", error)
            } catch (error: Exception) {
                if (firstError == null) firstError = error.message ?: "Unable to publish mock location"
                Log.e(TAG, "Unable to publish mock location for $provider", error)
            }
        }

        if (published) {
            saveState(true, "CONNECTED", "Mock location is active")
            updateNotification("Mock location active • ${format(latitude)}, ${format(longitude)}")
            broadcastStatus("CONNECTED", "Mock location is active")
        } else {
            val detail = firstError ?: "Mock location could not be published"
            saveState(false, "ERROR", detail)
            updateNotification(detail)
            broadcastStatus("ERROR", detail)
        }
    }

    private fun saveState(active: Boolean, status: String, detail: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, active)
            .putString(KEY_STATUS, status)
            .putString(KEY_DETAIL, detail)
            .apply()
    }

    private fun broadcastStatus(status: String, detail: String) {
        if (status == lastBroadcastStatus && detail == lastBroadcastDetail && latitude == lastBroadcastLat && longitude == lastBroadcastLon) return
        lastBroadcastStatus = status
        lastBroadcastDetail = detail
        lastBroadcastLat = latitude
        lastBroadcastLon = longitude
        val intent = Intent(ACTION_STATUS).setPackage(packageName)
            .putExtra(EXTRA_STATUS, status)
            .putExtra(EXTRA_DETAIL, detail)
            .putExtra(EXTRA_LAT, latitude)
            .putExtra(EXTRA_LON, longitude)
        sendBroadcast(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "ASH GPS location session", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Keeps the selected mock location active while ASH GPS is running."
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = Intent(this, MockLocationService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 4107, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val openPending = PendingIntent.getActivity(this, 4108, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("ASH GPS")
            .setContentText(message)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
            .build()
    }

    private fun updateNotification(message: String) {
        if (message == lastNotificationText) return
        lastNotificationText = message
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // The foreground service intentionally remains alive when the app task is swiped away.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        for (provider in providers) {
            try {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            } catch (_: Exception) { }
        }
        saveState(false, "STOPPED", "Mock location is inactive")
        broadcastStatus("STOPPED", "Mock location is inactive")
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun format(value: Double) = String.format(java.util.Locale.US, "%.5f", value)
    private fun validCoordinates(lat: Double, lon: Double) = lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0

    companion object {
        const val ACTION_STOP = "com.ashrooof.ashgps.STOP_MOCK"
        const val ACTION_STATUS = "com.ashrooof.ashgps.MOCK_STATUS"
        const val EXTRA_LAT = "extra_latitude"
        const val EXTRA_LON = "extra_longitude"
        const val EXTRA_STATUS = "extra_status"
        const val EXTRA_DETAIL = "extra_detail"
        const val PREFS = "ash_gps_session"
        const val KEY_LAT = "last_lat"
        const val KEY_LON = "last_lon"
        const val KEY_ACTIVE = "active"
        const val KEY_STATUS = "status"
        const val KEY_DETAIL = "detail"
        private const val TAG = "ASH_GPS_MOCK"
        private const val CHANNEL_ID = "ash_gps_location"
        private const val NOTIFICATION_ID = 4107
        private const val UPDATE_INTERVAL_MS = 2000L
    }
}
