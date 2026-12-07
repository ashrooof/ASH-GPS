package com.ashrooof.ashgps

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pageReady = false
    private var pendingStart: Pair<Double, Double>? = null
    private var waitingForMockSelection = false

    private val statusReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != MockLocationService.ACTION_STATUS) return
            val state = intent.getStringExtra(MockLocationService.EXTRA_STATUS) ?: "STOPPED"
            val detail = intent.getStringExtra(MockLocationService.EXTRA_DETAIL) ?: ""
            val lat = intent.getDoubleExtra(MockLocationService.EXTRA_LAT, Double.NaN)
            val lon = intent.getDoubleExtra(MockLocationService.EXTRA_LON, Double.NaN)
            notifyStatus(state, detail, lat, lon)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(10, 47, 168)
        window.navigationBarColor = android.graphics.Color.rgb(10, 47, 168)
        window.decorView.systemUiVisibility = 0

        webView = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(10, 47, 168))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.loadsImagesAutomatically = true
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = true
                    view?.evaluateJavascript("document.querySelector('#ic2 .v').textContent='0.7.1';document.querySelectorAll('.soc').forEach(function(e){e.style.top='1644px'})", null)
                    val last = PlaceStore.last(this@MainActivity)
                    val prefs = getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE)
                    val wanted = prefs.getBoolean(MockLocationService.KEY_WANTED, false)
                    val mockSelected = isMockLocationSelected()
                    val active = hasFreshServiceHeartbeat() && prefs.getBoolean(MockLocationService.KEY_ACTIVE, false) && wanted && mockSelected
                    val stale = !hasFreshServiceHeartbeat()
                    val state = when {
                        active -> "CONNECTED"
                        wanted && !mockSelected -> "SETUP REQUIRED"
                        wanted -> "RECONNECTING"
                        else -> "STOPPED"
                    }
                    val detail = when {
                        active -> "Mock location is active"
                        wanted && !mockSelected -> "Select ASH GPS in Developer options"
                        wanted -> "Restoring the mock location session…"
                        else -> "Mock location is inactive"
                    }
                    notifyStatus(state, detail, last?.first ?: Double.NaN, last?.second ?: Double.NaN)
                    if (wanted && stale && mockSelected && last != null) {
                        startMockSession(last.first, last.second)
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    if (uri.scheme == "https" || uri.scheme == "http") {
                        if (uri.host == "fonts.googleapis.com" || uri.host == "fonts.gstatic.com") return false
                        openExternal(uri.toString())
                        return true
                    }
                    return true
                }
            }
            addJavascriptInterface(AshGpsBridge(), "ASHGPS")
            val compressedText = assets.open("ashgps.html.gz.b64").bufferedReader().use { it.readText() }
            val compressedBytes = Base64.decode(compressedText, Base64.DEFAULT)
            val html = GZIPInputStream(ByteArrayInputStream(compressedBytes)).use { gzip ->
                val output = ByteArrayOutputStream()
                gzip.copyTo(output)
                output.toString(Charsets.UTF_8.name())
            }
            loadDataWithBaseURL("file:///android_asset/", html, "text/html", "UTF-8", null)
        }
        setContentView(webView)

        val filter = android.content.IntentFilter(MockLocationService.ACTION_STATUS)
        ContextCompat.registerReceiver(this, statusReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        if (waitingForMockSelection) {
            if (isMockLocationSelected()) {
                waitingForMockSelection = false
                val coords = pendingStart
                pendingStart = null
                if (coords != null) startMockSession(coords.first, coords.second)
            }
            // Keep the setup instruction visible until the user selects ASH GPS.
            return
        }
        // Refresh the visible state when returning from system settings or the notification shade.
        // KEY_ACTIVE alone can be stale after an OEM process kill, so verify the last publish time too.
        if (pageReady) {
            val prefs = getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE)
            val wanted = prefs.getBoolean(MockLocationService.KEY_WANTED, false)
            val mockSelected = isMockLocationSelected()
            val active = hasFreshServiceHeartbeat() && prefs.getBoolean(MockLocationService.KEY_ACTIVE, false) && wanted && mockSelected
            val stale = !hasFreshServiceHeartbeat()
            val coords = PlaceStore.last(this)
            val state = when {
                active -> "CONNECTED"
                wanted && !mockSelected -> "SETUP REQUIRED"
                wanted -> "RECONNECTING"
                else -> "STOPPED"
            }
            val detail = when {
                active -> "Mock location is active"
                wanted && !mockSelected -> "Select ASH GPS in Developer options"
                wanted && coords == null -> "Enter coordinates before restoring the session"
                wanted -> "Restoring the mock location session…"
                else -> "Mock location is inactive"
            }
            notifyStatus(state, detail, coords?.first ?: Double.NaN, coords?.second ?: Double.NaN)

            // Recover a session if Android/OEM stopped the foreground service while ASH GPS was away.
            if (wanted && stale && mockSelected && coords != null) {
                startMockSession(coords.first, coords.second)
            }
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) { }
        if (::webView.isInitialized) {
            pageReady = false
            webView.removeJavascriptInterface("ASHGPS")
            webView.destroy()
        }
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_LOCATION) return
        val granted = hasLocationPermission()
        if (granted) {
            val coords = pendingStart
            pendingStart = null
            if (coords != null) continueStart(coords.first, coords.second) else notifyStatus("COORDINATES REQUIRED", "Enter latitude and longitude before starting")
        } else {
            pendingStart = null
            notifyStatus("PERMISSION REQUIRED", "Allow location permission to start ASH GPS")
        }
    }

    private inner class AshGpsBridge {
        @JavascriptInterface fun toggleLocation(enable: Boolean, coordinateText: String) {
            runOnUiThread {
                if (enable) {
                    val coords = parseCoordinates(coordinateText)
                    if (coords == null) {
                        notifyStatus("COORDINATES REQUIRED", "Enter latitude and longitude before starting")
                        return@runOnUiThread
                    }
                    beginStart(coords.first, coords.second)
                } else {
                    waitingForMockSelection = false
                    pendingStart = null
                    requestStopMockService()
                }
            }
        }

        @JavascriptInterface fun applyCoordinates(value: String) {
            val parts = value.split(',', ';', ' ', '\n', '\t').filter { it.isNotBlank() }
            if (parts.size != 2) return
            val lat = parts[0].toDoubleOrNull() ?: return
            val lon = parts[1].toDoubleOrNull() ?: return
            if (!validCoordinates(lat, lon)) return
            PlaceStore.saveLast(this@MainActivity, lat, lon)
            runOnUiThread {
                if (isServiceActive()) startMockSession(lat, lon)
                notifyCoordinates(lat, lon)
            }
        }

        @JavascriptInterface fun getSavedLocations(): String = PlaceStore.toJson(this@MainActivity)

        @JavascriptInterface fun saveLocation(name: String, lat: Double, lon: Double): Boolean {
            if (!validCoordinates(lat, lon)) return false
            PlaceStore.add(this@MainActivity, name, lat, lon)
            return true
        }

        @JavascriptInterface fun updateLocation(id: String, name: String): Boolean = PlaceStore.rename(this@MainActivity, id, name)

        @JavascriptInterface fun deleteSavedLocation(id: String): Boolean = PlaceStore.delete(this@MainActivity, id)

        @JavascriptInterface fun selectSavedLocation(id: String) {
            val place = PlaceStore.find(this@MainActivity, id) ?: return
            PlaceStore.saveLast(this@MainActivity, place.latitude, place.longitude)
            runOnUiThread {
                notifyCoordinates(place.latitude, place.longitude)
                if (isServiceActive()) startMockSession(place.latitude, place.longitude)
            }
        }

        @JavascriptInterface fun copyCoordinates(value: String) {
            runOnUiThread {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ASH GPS coordinates", value))
            }
        }

        @JavascriptInterface fun openExternalLink(url: String) { runOnUiThread { openExternal(url) } }
    }

    private fun beginStart(lat: Double, lon: Double) {
        if (!validCoordinates(lat, lon)) {
            notifyStatus("INVALID COORDINATES", "Enter valid latitude and longitude")
            return
        }
        if (!hasLocationPermission()) {
            pendingStart = lat to lon
            val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            requestPermissions(permissions.toTypedArray(), REQUEST_LOCATION)
            return
        }
        continueStart(lat, lon)
    }

    private fun continueStart(lat: Double, lon: Double) {
        if (!isMockLocationSelected()) {
            pendingStart = lat to lon
            waitingForMockSelection = true
            notifyStatus("SETUP REQUIRED", "Select ASH GPS in Developer options, then return here")
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            return
        }
        startMockSession(lat, lon)
    }

    private fun startMockSession(lat: Double, lon: Double) {
        if (!validCoordinates(lat, lon)) return
        PlaceStore.saveLast(this, lat, lon)
        getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE).edit()
            .putBoolean(MockLocationService.KEY_WANTED, true)
            .apply()
        val intent = Intent(this, MockLocationService::class.java)
            .putExtra(MockLocationService.EXTRA_LAT, lat)
            .putExtra(MockLocationService.EXTRA_LON, lon)
        try {
            ContextCompat.startForegroundService(this, intent)
            notifyStatus("STARTING", "Publishing mock location…", lat, lon)
            requestBatteryOptimizationExemptionIfNeeded()
        } catch (error: Exception) {
            getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE).edit()
                .putBoolean(MockLocationService.KEY_WANTED, false)
                .putBoolean(MockLocationService.KEY_ACTIVE, false)
                .apply()
            notifyStatus("ERROR", error.message ?: "Unable to start location service", lat, lon)
        }
    }

    private fun requestBatteryOptimizationExemptionIfNeeded() {
        val powerManager = getSystemService(POWER_SERVICE) as android.os.PowerManager
        if (powerManager.isIgnoringBatteryOptimizations(packageName)) return
        val prefs = getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_BATTERY_PROMPT_SHOWN, false)) return
        prefs.edit().putBoolean(KEY_BATTERY_PROMPT_SHOWN, true).apply()
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) { }
        }
    }

    private fun requestStopMockService() {
        getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE).edit()
            .putBoolean(MockLocationService.KEY_WANTED, false)
            .apply()
        stopService(Intent(this, MockLocationService::class.java))
        notifyStatus("STOPPED", "Mock location is inactive")
    }

    private fun isMockLocationSelected(): Boolean {
        return try {
            val appOps = getSystemService(APP_OPS_SERVICE) as AppOpsManager
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    private fun isServiceActive(): Boolean {
        val prefs = getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE)
        return prefs.getBoolean(MockLocationService.KEY_WANTED, false) &&
            prefs.getBoolean(MockLocationService.KEY_ACTIVE, false) &&
            hasFreshServiceHeartbeat() && isMockLocationSelected()
    }

    private fun hasFreshServiceHeartbeat(): Boolean {
        val lastPublish = getSharedPreferences(MockLocationService.PREFS, MODE_PRIVATE)
            .getLong(MockLocationService.KEY_LAST_PUBLISH, 0L)
        val now = System.currentTimeMillis()
        return lastPublish in (now - SERVICE_STALE_MS)..now
    }

    private fun notifyStatus(state: String, detail: String, lat: Double = Double.NaN, lon: Double = Double.NaN) {
        if (!pageReady || !::webView.isInitialized) return
        runOnUiThread {
            val latArg = if (lat.isFinite()) lat.toString() else "null"
            val lonArg = if (lon.isFinite()) lon.toString() else "null"
            webView.evaluateJavascript("window.onNativeStatus&&window.onNativeStatus(${JSONObject.quote(state)},${JSONObject.quote(detail)},$latArg,$lonArg)", null)
        }
    }

    private fun notifyCoordinates(lat: Double, lon: Double) {
        if (!pageReady || !::webView.isInitialized) return
        webView.evaluateJavascript("window.onNativeCoordinates&&window.onNativeCoordinates($lat,$lon)", null)
    }

    private fun openExternal(value: String) {
        val uri = try { Uri.parse(value) } catch (_: Exception) { return }
        if (uri.scheme != "https" && uri.scheme != "http") return
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) { }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun parseCoordinates(value: String): Pair<Double, Double>? = LocationCoordinates.parse(value)

    private fun validCoordinates(lat: Double, lon: Double) = LocationCoordinates.isValid(lat, lon)

    companion object {
        private const val KEY_BATTERY_PROMPT_SHOWN = "battery_prompt_shown"
        private const val REQUEST_LOCATION = 4108
        private const val SERVICE_STALE_MS = 8_000L
    }
}
