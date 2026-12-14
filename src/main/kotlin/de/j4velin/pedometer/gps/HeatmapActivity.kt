package de.j4velin.pedometer.gps

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.insights.Walk
import de.j4velin.pedometer.insights.Walks
import java.util.Locale
import de.j4velin.pedometer.ui.theme.PedometerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The map on its own screen: all routes, or with [forWalk] only one walk or ride */
class HeatmapActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // dark status bar icons on the light background, light ones in dark mode
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val range = if (intent.hasExtra(EXTRA_FROM)) {
            intent.getLongExtra(EXTRA_FROM, 0)..intent.getLongExtra(EXTRA_TO, 0)
        } else null
        setContent {
            PedometerTheme {
                // keeps the map's buttons clear of the status and navigation bars
                Surface(Modifier.fillMaxSize()) { RouteMap(Modifier.safeDrawingPadding(), range) }
            }
        }
    }

    companion object {
        private const val EXTRA_FROM = "from"
        private const val EXTRA_TO = "to"

        /** The map with only [walk] on it */
        fun forWalk(context: Context, walk: Walk): Intent =
            Intent(context, HeatmapActivity::class.java)
                .putExtra(EXTRA_FROM, walk.start).putExtra(EXTRA_TO, walk.end)
    }
}

/**
 * The recorded walking and vehicle routes on an OpenStreetMap map, updated while it is shown.
 *
 * @param range only the route between these times
 */
// only the page from the app's assets runs; links are not followed
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouteMap(modifier: Modifier = Modifier, range: LongRange? = null) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var loaded by remember { mutableStateOf(false) }
    val web = remember {
        WebView(context).apply {
            // the page's height is the view's: with WRAP_CONTENT it would be 0 and the map empty
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            // the map's tile servers require every app to identify itself
            settings.userAgentString += " PedometerGPS/1.0 (${context.packageName})"
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    true

                override fun onPageFinished(view: WebView, url: String) {
                    loaded = true
                }
            }
            fun asset(name: String) =
                context.assets.open("map/$name").bufferedReader().use { it.readText() }
            val page = asset("heatmap.html")
                .replace("/*LEAFLET_CSS*/", asset("leaflet.css"))
                .replace("/*LEAFLET_JS*/", asset("leaflet.js"))
            // the base address is sent as the referrer of the tile requests
            loadDataWithBaseURL(
                "https://github.com/RabiulHassanJomman/pedometer-gps", page, "text/html", "utf-8",
                null
            )
        }
    }
    DisposableEffect(web) { onDispose { web.destroy() } }
    LaunchedEffect(loaded) {
        if (!loaded) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // every update of the tracking service, at most one redraw per second
            GpsService.state.collect { state ->
                val data = withContext(Dispatchers.IO) { mapData(context, state.running, range) }
                web.evaluateJavascript("update($data)", null)
                delay(1000)
            }
        }
    }
    AndroidView({ web }, modifier.fillMaxSize())
}

private fun mapData(context: Context, tracking: Boolean, range: LongRange?): String {
    val today = PedometerApp.get(context).accounting.today()
    val here = GpsService.here?.let { "[${it.latitude},${it.longitude}]" }
    val walk = range?.let { "[${it.first},${it.last}]" } ?: "null"
    val all = TrackStore(context).use { it.points(0) }
    val points = Walks.onMap(all, System.currentTimeMillis()).joinToString(",", "[", "]") {
        String.format(Locale.US, "[%d,%.6f,%.6f,%d]", it.time, it.lat, it.lon, if (it.vehicle) 1 else 0)
    }
    return "{\"today\":$today,\"points\":$points,\"here\":$here," +
        "\"tracking\":$tracking,\"walk\":$walk}"
}
