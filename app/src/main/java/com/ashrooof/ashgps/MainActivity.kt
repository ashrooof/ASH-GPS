package com.ashrooof.ashgps

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.Locale

private val Canvas = Color(0xFFF5F7FA)
private val Paper = Color.White
private val Ink = Color(0xFF172033)
private val Muted = Color(0xFF7D8797)
private val Blue = Color(0xFF315EFB)
private val SoftBlue = Color(0xFFEDF2FF)
private val Line = Color(0xFFE7EBF2)
private val Green = Color(0xFF16845B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AshGpsApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AshGpsApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var lat by remember { mutableStateOf(PlaceStore.last(context)?.first?.let { String.format(Locale.US, "%.6f", it) } ?: "30.044400") }
    var lon by remember { mutableStateOf(PlaceStore.last(context)?.second?.let { String.format(Locale.US, "%.6f", it) } ?: "31.235700") }
    var map by remember { mutableStateOf<WebView?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var places by remember { mutableStateOf(PlaceStore.load(context)) }
    var placeName by remember { mutableStateOf("") }
    var showSave by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var mockAllowed by remember { mutableStateOf(isMockLocationSelected(context)) }
    var mockActive by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("READY") }

    val startSession = {
        val latitude = lat.toDoubleOrNull()
        val longitude = lon.toDoubleOrNull()
        if (latitude == null || longitude == null || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            status = "CHECK COORDINATES"
        } else {
            val intent = Intent(context, MockLocationService::class.java)
                .putExtra(MockLocationService.EXTRA_LAT, latitude)
                .putExtra(MockLocationService.EXTRA_LON, longitude)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
                PlaceStore.saveLast(context, latitude, longitude)
                mockActive = true
                status = "SESSION REQUESTED"
            } catch (_: Exception) {
                status = "SETUP REQUIRED"
                showSetup = true
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startSession() else status = "LOCATION PERMISSION DENIED"
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, onPrimary = Color.White, background = Canvas, surface = Paper, onSurface = Ink)) {
        Scaffold(
            containerColor = Canvas,
            bottomBar = {
                NavigationBar(containerColor = Paper, tonalElevation = 0.dp) {
                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Explore") })
                    NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Layers, null) }, label = { Text("Location Stack") })
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Ink), Alignment.Center) {
                        Text("A", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("ASH GPS", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        Text("LOCATION STUDIO", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                    }
                    Surface(color = if (mockActive) Color(0xFFE8F6EF) else SoftBlue, shape = CircleShape) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (mockActive) Green else Blue))
                            Spacer(Modifier.width(6.dp))
                            Text(if (mockActive) "ACTIVE" else status, color = if (mockActive) Green else Blue, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (tab == 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Location Stack", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
                            Text("Your saved coordinates, always on this device.", color = Muted, fontSize = 11.sp)
                        }
                        Surface(color = SoftBlue, shape = RoundedCornerShape(15.dp)) {
                            Icon(Icons.Default.Layers, null, tint = Blue, modifier = Modifier.padding(12.dp).size(22.dp))
                        }
                    }
                    if (places.isEmpty()) {
                        Surface(color = Paper, shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
                            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Surface(color = SoftBlue, shape = CircleShape) { Icon(Icons.Default.Layers, null, tint = Blue, modifier = Modifier.padding(17.dp).size(28.dp)) }
                                Text("Your stack is empty", color = Ink, fontWeight = FontWeight.Bold)
                                Text("Choose a point on the map, then add it here.", color = Muted, fontSize = 11.sp)
                                Button(onClick = { tab = 0 }, shape = RoundedCornerShape(12.dp)) { Text("EXPLORE MAP") }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                            items(places, key = { it.id }) { place ->
                                Surface(color = Paper, shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
                                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(color = SoftBlue, shape = RoundedCornerShape(12.dp)) {
                                            Icon(Icons.Default.Place, null, tint = Blue, modifier = Modifier.padding(10.dp).size(19.dp))
                                        }
                                        Spacer(Modifier.width(11.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(place.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text(String.format(Locale.US, "%.6f, %.6f", place.latitude, place.longitude), color = Muted, fontSize = 10.sp)
                                        }
                                        TextButton(onClick = {
                                            lat = String.format(Locale.US, "%.6f", place.latitude)
                                            lon = String.format(Locale.US, "%.6f", place.longitude)
                                            PlaceStore.saveLast(context, place.latitude, place.longitude)
                                            map?.evaluateJavascript("setPoint(${place.latitude},${place.longitude})", null)
                                            tab = 0
                                        }) { Text("OPEN", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                        IconButton(onClick = { places = PlaceStore.delete(context, place.id) }) {
                                            Icon(Icons.Default.DeleteOutline, null, tint = Muted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Explore the world", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
                        Text("Choose a point, save it, or start a mock location session.", color = Muted, fontSize = 11.sp)
                    }
                    Surface(color = Paper, shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
                        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE8EDF4))) {
                                LocationMap(
                                    onPoint = { a, b ->
                                        lat = String.format(Locale.US, "%.6f", a)
                                        lon = String.format(Locale.US, "%.6f", b)
                                        PlaceStore.saveLast(context, a, b)
                                    },
                                    onReady = { map = it }
                                )
                                Surface(Modifier.align(Alignment.TopEnd).padding(9.dp), color = Paper, shape = CircleShape) {
                                    IconButton(onClick = { map?.evaluateJavascript("map.setView([30.0444,31.2357],12)", null) }) {
                                        Icon(Icons.Default.CenterFocusStrong, null, tint = Ink)
                                    }
                                }
                            }
                            Text("MAP DATA © OPENSTREETMAP", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
                        }
                    }
                    Surface(color = Paper, shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("SELECTED COORDINATES", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                    Text("Tap the map or edit the values.", color = Muted, fontSize = 10.sp)
                                }
                                Icon(Icons.Default.MyLocation, null, tint = Blue)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                CoordinateField("LATITUDE", lat, { lat = it }, Modifier.weight(1f))
                                CoordinateField("LONGITUDE", lon, { lon = it }, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { map?.evaluateJavascript("setPoint(Number(${JSONObject.quote(lat)}),Number(${JSONObject.quote(lon)}))", null) },
                                    modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(13.dp)
                                ) { Icon(Icons.Default.Place, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("Show on map", fontSize = 11.sp) }

                                FilledTonalButton(
                                    onClick = { placeName = "Location ${places.size + 1}"; showSave = true },
                                    modifier = Modifier.height(48.dp), shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = SoftBlue, contentColor = Blue)
                                ) {
                                    Icon(Icons.Default.Layers, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("LOCATION STACK", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .3.sp)
                                }
                            }
                        }
                    }
                    Surface(color = Paper, shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("MOCK LOCATION", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                    Text("Android developer option required.", color = Muted, fontSize = 10.sp)
                                }
                                Icon(Icons.Default.GpsFixed, null, tint = Blue)
                            }
                            Button(
                                onClick = {
                                    mockAllowed = isMockLocationSelected(context)
                                    if (!mockAllowed) showSetup = true
                                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                        permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                    } else startSession()
                                },
                                modifier = Modifier.fillMaxWidth().height(49.dp), shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (mockActive) Color(0xFF273246) else Ink)
                            ) {
                                Icon(if (mockActive) Icons.Default.Refresh else Icons.Default.PlayArrow, null)
                                Spacer(Modifier.width(7.dp))
                                Text(if (mockActive) "UPDATE MOCK LOCATION" else "START MOCK LOCATION", fontWeight = FontWeight.Bold, letterSpacing = .4.sp)
                            }
                            Text("A persistent foreground session publishes the selected point through Android's mock-location provider. Use it for app testing and development.", color = Muted, fontSize = 9.sp)
                        }
                    }
                }

                Spacer(Modifier.height(3.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Text("ASH GPS  •  LOCATION STUDIO  •  © أشـــــــروف", color = Muted, fontSize = 8.sp, letterSpacing = .5.sp)
                }
                Spacer(Modifier.height(5.dp))
            }
        }

        if (showSave) {
            AlertDialog(
                onDismissRequest = { showSave = false },
                title = { Text("Add to Location Stack", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = placeName, onValueChange = { placeName = it }, label = { Text("Location name") }, singleLine = true)
                        Text("$lat, $lon", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val a = lat.toDoubleOrNull(); val b = lon.toDoubleOrNull()
                        if (a != null && b != null && a in -90.0..90.0 && b in -180.0..180.0) {
                            places = PlaceStore.add(context, placeName, a, b)
                            showSave = false
                        }
                    }) { Text("SAVE LOCATION") }
                },
                dismissButton = { TextButton(onClick = { showSave = false }) { Text("CANCEL") } }
            )
        }

        if (showSetup) {
            AlertDialog(
                onDismissRequest = { showSetup = false },
                title = { Text("Enable ASH GPS") },
                text = { Text("Open Developer options, find “Select mock location app”, and choose ASH GPS. Android requires this one-time system approval before mock locations can be published.") },
                confirmButton = {
                    TextButton(onClick = {
                        showSetup = false
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("OPEN DEVELOPER OPTIONS") }
                },
                dismissButton = { TextButton(onClick = { showSetup = false }) { Text("LATER") } }
            )
        }
    }
}

private fun isMockLocationSelected(context: Context): Boolean {
    return try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }
}

@Composable
private fun CoordinateField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        OutlinedTextField(
            value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Line, focusedBorderColor = Blue)
        )
    }
}

@Suppress("SetJavaScriptEnabled")
@Composable
private fun LocationMap(onPoint: (Double, Double) -> Unit, onReady: (WebView) -> Unit) {
    val html = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
<style>html,body,#map{height:100%;width:100%;margin:0;background:#edf1f6}.leaflet-container{font-family:Arial,sans-serif}.leaflet-control-attribution{font-size:8px!important}.leaflet-bar{border:0!important;border-radius:11px!important;overflow:hidden}</style>
</head><body><div id="map"></div><script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script><script>
const map=L.map('map',{zoomControl:true,preferCanvas:true}).setView([30.0444,31.2357],12);
L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© OpenStreetMap'}).addTo(map);
const pin=L.divIcon({className:'ash-pin',html:'<div style="width:22px;height:22px;background:#315efb;border:4px solid white;border-radius:50%;box-shadow:0 2px 12px #17203366"></div>',iconSize:[22,22],iconAnchor:[11,11]});
let marker=L.marker([30.0444,31.2357],{icon:pin}).addTo(map);
function setPoint(a,b){if(!Number.isFinite(a)||!Number.isFinite(b)||a < -90||a>90||b < -180||b>180)return;marker.setLatLng([a,b]);map.setView([a,b],15);if(window.AndroidBridge)AndroidBridge.pointSelected(a,b);}
map.on('click',e=>setPoint(e.latlng.lat,e.latlng.lng));
</script></body></html>
""".trimIndent()
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                addJavascriptInterface(object {
                    @JavascriptInterface fun pointSelected(a: Double, b: Double) { post { onPoint(a, b) } }
                }, "AndroidBridge")
                loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
                onReady(this)
            }
        },
        update = {}
    )
}
