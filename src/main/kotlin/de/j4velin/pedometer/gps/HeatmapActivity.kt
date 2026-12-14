package de.j4velin.pedometer.gps

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import de.j4velin.pedometer.PedometerApp

/** The recorded walking and vehicle routes as a heatmap on an OpenStreetMap map */
class HeatmapActivity : ComponentActivity() {

    private lateinit var web: WebView

    // only the page from the app's assets runs; links are not followed
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.allowFileAccess = false
        // the map's tile servers require every app to identify itself
        web.settings.userAgentString += " PedometerGPS/1.0 ($packageName)"
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        web.fitsSystemWindows = true
        setContentView(web)

        val today = PedometerApp.get(this).accounting.today()
        val points = TrackStore(this).use { it.json() }
        val page = asset("heatmap.html")
            .replace("/*LEAFLET_CSS*/", asset("leaflet.css"))
            .replace("/*LEAFLET_JS*/", asset("leaflet.js"))
            .replace("/*HEAT_JS*/", asset("leaflet-heat.js"))
            .replace(
                "/*DATA*/{\"today\":0,\"points\":[]}", "{\"today\":$today,\"points\":$points}"
            )
        // the base address is sent as the referrer of the tile requests
        web.loadDataWithBaseURL(
            "https://github.com/RabiulHassanJomman/pedometer-gps", page, "text/html", "utf-8", null
        )
    }

    private fun asset(name: String) = assets.open("map/$name").bufferedReader().use { it.readText() }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
