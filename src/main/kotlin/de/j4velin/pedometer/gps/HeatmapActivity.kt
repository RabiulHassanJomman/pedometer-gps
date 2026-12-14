package de.j4velin.pedometer.gps

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.j4velin.pedometer.PedometerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The recorded walking and vehicle routes on an OpenStreetMap map, updated while it is open */
class HeatmapActivity : ComponentActivity() {

    private lateinit var web: WebView
    private lateinit var track: TrackStore
    private val loaded = MutableStateFlow(false)

    // only the page from the app's assets runs; links are not followed
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        track = TrackStore(this)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.allowFileAccess = false
        // the map's tile servers require every app to identify itself
        web.settings.userAgentString += " PedometerGPS/1.0 ($packageName)"
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onPageFinished(view: WebView, url: String) {
                loaded.value = true
            }
        }
        // keeps the map's buttons clear of the status and navigation bars
        val frame = FrameLayout(this)
        frame.addView(web)
        ViewCompat.setOnApplyWindowInsetsListener(frame) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(frame)

        val page = asset("heatmap.html")
            .replace("/*LEAFLET_CSS*/", asset("leaflet.css"))
            .replace("/*LEAFLET_JS*/", asset("leaflet.js"))
        // the base address is sent as the referrer of the tile requests
        web.loadDataWithBaseURL(
            "https://github.com/RabiulHassanJomman/pedometer-gps", page, "text/html", "utf-8", null
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                loaded.first { it }
                // every update of the tracking service, at most one redraw per second
                GpsService.state.conflate().collect { state ->
                    val data = withContext(Dispatchers.IO) { data(state.running) }
                    web.evaluateJavascript("update($data)", null)
                    delay(1000)
                }
            }
        }
    }

    private fun data(tracking: Boolean): String {
        val today = PedometerApp.get(this).accounting.today()
        val here = GpsService.here?.let { "[${it.latitude},${it.longitude}]" }
        return "{\"today\":$today,\"points\":${track.json()},\"here\":$here,\"tracking\":$tracking}"
    }

    private fun asset(name: String) = assets.open("map/$name").bufferedReader().use { it.readText() }

    override fun onDestroy() {
        web.destroy()
        track.close()
        super.onDestroy()
    }
}
