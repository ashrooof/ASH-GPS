package com.ashrooof.ashgps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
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
    private val handler = Handler(Looper.getMainLooper())
    private var latitude = 30.0444
    private var longitude = 31.2357
    private lateinit var locationManager: LocationManager
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val ticker = object : Runnable {
        override fun run() {
            publishLocation()
            handler.postDelayed(this, 2500L)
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
        latitude = intent?.getDoubleExtra(EXTRA_LAT, Double.NaN)
            ?.takeIf { it.isFinite() } ?: getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_LAT, 30.0444f).toDouble()
        longitude = intent?.getDoubleExtra(EXTRA_LON, Double.NaN)
            ?.takeIf { it.isFinite() } ?: getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_LON, 31.2357f).toDouble()

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putFloat(KEY_LAT, latitude.toFloat())
            .putFloat(KEY_LON, longitude.toFloat())
            .apply()

        startForeground(NOTIFICATION_ID, buildNotification())
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        return START_STICKY
    }

    private fun publishLocation() {
        for (provider in providers) {
            try {
                if (provider !in locationManager.allProviders || !isTestProvider(provider)) {
                    try { locationManager.addTestProvider(provider, false, false, false, false, true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE) }
                    catch (_: IllegalArgumentException) { }
                }
                locationManager.setTestProviderEnabled(provider, true)
                val location = Location(provider).apply {
                    latitude = this@MockLocationService.latitude
                    longitude = this@MockLocationService.longitude
                    accuracy = 3f
                    altitude = 0.0
                    speed = 0f
                    bearing = 0f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                }
                locationManager.setTestProviderLocation(provider, location)
            } catch (error: SecurityException) {
                Log.e(TAG, "Mock location permission is not enabled for ASH GPS", error)
                updateNotification("Select ASH GPS in Developer options")
            } catch (error: Exception) {
                Log.e(TAG, "Unable to publish mock location for $provider", error)
            }
        }
    }

    private fun isTestProvider(provider: String): Boolean {
        return try {
            locationManager.getProvider(provider) != null
        } catch (_: Exception) { false }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "ASH GPS location session", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String = "Mock location session is active"): Notification {
        val stopIntent = Intent(this, MockLocationService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("ASH GPS")
            .setContentText(message)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        for (provider in providers) {
            try {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            } catch (_: Exception) { }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.ashrooof.ashgps.STOP_MOCK"
        const val EXTRA_LAT = "extra_latitude"
        const val EXTRA_LON = "extra_longitude"
        private const val TAG = "ASH_GPS_MOCK"
        private const val CHANNEL_ID = "ash_gps_location"
        private const val NOTIFICATION_ID = 4107
        private const val PREFS = "ash_gps_session"
        private const val KEY_LAT = "last_lat"
        private const val KEY_LON = "last_lon"
    }
}
