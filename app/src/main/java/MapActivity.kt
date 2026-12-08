package com.example.ai_baseddietandhealthmonitoring

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MapDemoActivity : AppCompatActivity() {

    private lateinit var mapWebView: WebView
    private lateinit var mapStatus: TextView
    private lateinit var locationManager: LocationManager
    private var locationUpdatesActive = false

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            startLocationUpdates()
        } else {
            mapStatus.text = "Location permission denied. Search for a place instead."
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val coordinates = "${location.latitude},${location.longitude}"
            mapStatus.text = "Live location: $coordinates"
            mapWebView.evaluateJavascript(
                "window.updateMap(${org.json.JSONObject.quote(coordinates)})",
                null
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_map)

        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        mapWebView = findViewById(R.id.embeddedMapWebView)
        mapStatus = findViewById(R.id.mapStatusText)
        mapWebView.webViewClient = WebViewClient()
        mapWebView.settings.javaScriptEnabled = true
        showMap("Bangladesh")

        val searchInput = findViewById<EditText>(R.id.mapSearchInput)
        findViewById<Button>(R.id.openMapButton).setOnClickListener {
            val query = searchInput.text.toString().trim()
            if (query.isEmpty()) {
                searchInput.error = "Enter a place or address"
                return@setOnClickListener
            }
            showMap(query)
        }

        findViewById<Button>(R.id.openMapsAppButton).setOnClickListener {
            val query = searchInput.text.toString().trim()
            if (query.isEmpty()) {
                searchInput.error = "Enter a place or address"
                return@setOnClickListener
            }
            openInMapsApp(query)
        }

        findViewById<Button>(R.id.liveLocationButton).setOnClickListener {
            requestLocationAccess()
        }
    }

    private fun openInMapsApp(query: String) {
        val mapsUri = Uri.parse("geo:0,0?q=${Uri.encode(query)}")
        val mapsIntent = Intent(Intent.ACTION_VIEW, mapsUri).apply {
            setPackage("com.google.android.apps.maps")
        }

        try {
            startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, mapsUri))
            } catch (_: ActivityNotFoundException) {
                mapStatus.text = "No maps app is available on this device."
            }
        }
    }

    private fun showMap(query: String) {
        val mapQuery = Uri.encode(query)
        val html = """
            <!doctype html>
            <html><head><meta name="viewport" content="width=device-width, initial-scale=1">
            <style>html,body,iframe{width:100%;height:100%;margin:0;border:0}</style>
            <script>
              function updateMap(q) {
                document.getElementById('map').src =
                  'https://maps.google.com/maps?q=' + encodeURIComponent(q) +
                  '&z=15&output=embed';
              }
            </script></head>
            <body><iframe id="map"
              src="https://maps.google.com/maps?q=$mapQuery&z=13&output=embed"
              allowfullscreen loading="lazy"></iframe></body></html>
        """.trimIndent()
        mapWebView.loadDataWithBaseURL(
            "https://maps.google.com/",
            html,
            "text/html",
            "UTF-8",
            null
        )
        mapStatus.text = "Showing: $query"
    }

    private fun requestLocationAccess() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            startLocationUpdates()
        } else {
            locationPermissionRequest.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (locationUpdatesActive) return

        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val provider = when {
            fineGranted && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            else -> {
                mapStatus.text = "Enable GPS or network location in device settings."
                return
            }
        }

        locationUpdatesActive = true
        mapStatus.text = "Waiting for location..."
        locationManager.requestLocationUpdates(provider, 5_000L, 10f, locationListener)
        locationManager.getLastKnownLocation(provider)?.let(locationListener::onLocationChanged)
    }

    override fun onDestroy() {
        if (locationUpdatesActive) {
            locationManager.removeUpdates(locationListener)
        }
        mapWebView.destroy()
        super.onDestroy()
    }
}
