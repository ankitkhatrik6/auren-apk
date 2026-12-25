package com.auren.music.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyLocationSample
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.JourneyTrackMemory
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/**
 * Transforms standard, key-free OpenStreetMap Mapnik tiles into an obsidian dark theme
 * matching AUREN's palette (#09090B / #18181C) by inverting luminance, rotating hue 180°
 * so water stays cool slate-blue and roads stay warm, then desaturating for low glare.
 */
private fun createObsidianDarkTileFilter(): ColorMatrixColorFilter {
    val invert = ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val hueRotate180 = ColorMatrix(
        floatArrayOf(
            -0.574f, 1.430f, 0.144f, 0f, 0f,
            0.426f, 0.430f, 0.144f, 0f, 0f,
            0.426f, 1.430f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val desaturate = ColorMatrix().apply { setSaturation(0.48f) }
    val tone = ColorMatrix(
        floatArrayOf(
            1.02f, 0f, 0f, 0f, 4f,
            0f, 1.02f, 0f, 0f, 4f,
            0f, 0f, 1.04f, 0f, 7f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val combined = ColorMatrix()
    combined.postConcat(invert)
    combined.postConcat(hueRotate180)
    combined.postConcat(desaturate)
    combined.postConcat(tone)
    return ColorMatrixColorFilter(combined)
}

private fun ensureOsmConfigured(context: Context) {
    val cfg = Configuration.getInstance()
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty().ifBlank { "1.0" }
    cfg.userAgentValue = "AUREN/$version (${context.packageName})"
    val basePath = File(context.cacheDir, "osmdroid").apply { mkdirs() }
    val tileCache = File(basePath, "tiles").apply { mkdirs() }
    // Clean up any leftover Carto tiles that returned API-key watermark images
    File(tileCache, "CartoDarkMatter").takeIf { it.exists() }?.deleteRecursively()
    cfg.osmdroidBasePath = basePath
    cfg.osmdroidTileCache = tileCache
    cfg.expirationOverrideDuration = 1000L * 60L * 60L * 24L * 7L
}

@Composable
fun OsmDarkMapView(
    currentLocation: JourneyLocationSample? = null,
    destination: GeoPointData? = null,
    destinationTitle: String? = null,
    routes: List<JourneyRoute> = emptyList(),
    selectedRouteIndex: Int = 0,
    traveledPoints: List<GeoPointData> = emptyList(),
    memoryMarkers: List<JourneyTrackMemory> = emptyList(),
    recenterToken: Int = 0,
    zoomDeltaToken: Pair<Int, Double> = 0 to 0.0,
    fitBoundsAutomatically: Boolean = true,
    interactive: Boolean = true,
    onMapLongPress: ((Double, Double) -> Unit)? = null,
    onRouteTapped: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember(context) {
        ensureOsmConfigured(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(interactive)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            overlayManager.tilesOverlay.setColorFilter(createObsidianDarkTileFilter())
            // Light pre-filter tones invert through the dark tile filter into obsidian (#18181C)
            overlayManager.tilesOverlay.loadingBackgroundColor = AndroidColor.parseColor("#F0F0EE")
            overlayManager.tilesOverlay.loadingLineColor = AndroidColor.parseColor("#DFDFDA")
            controller.setZoom(if (currentLocation != null) 14.5 else 3.0)
            if (currentLocation != null) {
                controller.setCenter(GeoPoint(currentLocation.lat, currentLocation.lon))
            }
            if (!interactive) {
                setOnTouchListener { _, _ -> true }
            }
        }
    }

    val userMarkerIcon = remember(context) { createPuckDrawable(context, AndroidColor.parseColor("#F5F5F5"), AndroidColor.parseColor("#A52A42")) }
    val destMarkerIcon = remember(context) { createDestDrawable(context, AndroidColor.parseColor("#A52A42")) }
    val memoryPinIcon = remember(context) { createMemoryPinDrawable(context, AndroidColor.parseColor("#D9A664")) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    LaunchedEffect(recenterToken) {
        if (recenterToken > 0 && currentLocation != null) {
            mapView.controller.animateTo(GeoPoint(currentLocation.lat, currentLocation.lon), 15.2, 420L)
        }
    }

    LaunchedEffect(zoomDeltaToken.first) {
        if (zoomDeltaToken.first > 0) {
            val targetZoom = (mapView.zoomLevelDouble + zoomDeltaToken.second).coerceIn(3.0, 19.0)
            mapView.controller.animateTo(mapView.mapCenter, targetZoom, 240L)
        }
    }

    LaunchedEffect(routes, selectedRouteIndex, destination, traveledPoints, memoryMarkers) {
        if (!fitBoundsAutomatically) return@LaunchedEffect
        val boundPoints = buildList {
            routes.getOrNull(selectedRouteIndex)?.points?.forEach { add(GeoPoint(it.lat, it.lon)) }
            traveledPoints.forEach { add(GeoPoint(it.lat, it.lon)) }
            currentLocation?.let { add(GeoPoint(it.lat, it.lon)) }
            destination?.let { add(GeoPoint(it.lat, it.lon)) }
            memoryMarkers.forEach { m ->
                if (m.lat != null && m.lon != null) add(GeoPoint(m.lat, m.lon))
            }
        }
        if (boundPoints.size >= 2) {
            val box = BoundingBox.fromGeoPointsSafe(boundPoints)
            mapView.post {
                runCatching { mapView.zoomToBoundingBox(box, true, 120) }
            }
        } else if (boundPoints.size == 1) {
            mapView.controller.animateTo(boundPoints.first(), 14.5, 360L)
        }
    }

    Box(modifier = modifier.background(Color(0xFF09090B))) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                view.overlays.clear()

                if (onMapLongPress != null && interactive) {
                    val eventsReceiver = object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false
                        override fun longPressHelper(p: GeoPoint?): Boolean {
                            if (p != null) {
                                onMapLongPress(p.latitude, p.longitude)
                                return true
                            }
                            return false
                        }
                    }
                    view.overlays.add(MapEventsOverlay(eventsReceiver))
                }

                // Alternate routes underneath
                routes.forEachIndexed { idx, route ->
                    if (idx == selectedRouteIndex) return@forEachIndexed
                    val line = Polyline(view).apply {
                        setPoints(route.points.map { GeoPoint(it.lat, it.lon) })
                        outlinePaint.color = AndroidColor.parseColor("#6E6E78")
                        outlinePaint.strokeWidth = 9f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        setOnClickListener { _, _, _ ->
                            onRouteTapped?.invoke(idx)
                            true
                        }
                    }
                    view.overlays.add(line)
                }

                // Primary selected route in Auren Crimson (#A52A42) with subtle outer halo
                routes.getOrNull(selectedRouteIndex)?.let { active ->
                    val geoPts = active.points.map { GeoPoint(it.lat, it.lon) }
                    val halo = Polyline(view).apply {
                        setPoints(geoPts)
                        outlinePaint.color = AndroidColor.parseColor("#55A52A42")
                        outlinePaint.strokeWidth = 22f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }
                    val core = Polyline(view).apply {
                        setPoints(geoPts)
                        outlinePaint.color = AndroidColor.parseColor("#C93A56")
                        outlinePaint.strokeWidth = 11f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }
                    view.overlays.add(halo)
                    view.overlays.add(core)
                }

                // Traveled breadcrumb line
                if (traveledPoints.size >= 2) {
                    val trail = Polyline(view).apply {
                        setPoints(traveledPoints.map { GeoPoint(it.lat, it.lon) })
                        outlinePaint.color = AndroidColor.parseColor("#F5F5F5")
                        outlinePaint.strokeWidth = 8f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }
                    view.overlays.add(trail)
                }

                // Memory track markers
                memoryMarkers.forEach { memory ->
                    val lat = memory.lat ?: return@forEach
                    val lon = memory.lon ?: return@forEach
                    val marker = Marker(view).apply {
                        position = GeoPoint(lat, lon)
                        title = memory.title
                        snippet = memory.artist
                        icon = memoryPinIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                    view.overlays.add(marker)
                }

                // Destination marker
                if (destination != null && destination.isValid()) {
                    val destMarker = Marker(view).apply {
                        position = GeoPoint(destination.lat, destination.lon)
                        title = destinationTitle ?: "Destination"
                        icon = destMarkerIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    view.overlays.add(destMarker)
                }

                // Current user location puck
                if (currentLocation != null) {
                    val userMarker = Marker(view).apply {
                        position = GeoPoint(currentLocation.lat, currentLocation.lon)
                        title = "You"
                        icon = userMarkerIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                    view.overlays.add(userMarker)
                }

                view.invalidate()
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Minimal unobtrusive OSM attribution
        Text(
            text = "© OpenStreetMap contributors",
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun createPuckDrawable(context: Context, fillColor: Int, ringColor: Int): BitmapDrawable {
    val sizePx = (24 * context.resources.displayMetrics.density).toInt().coerceAtLeast(24)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val r = sizePx / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(90, AndroidColor.red(ringColor), AndroidColor.green(ringColor), AndroidColor.blue(ringColor))
        style = Paint.Style.FILL
    }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ringColor
        style = Paint.Style.STROKE
        strokeWidth = sizePx * 0.14f
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(r, r, r * 0.92f, haloPaint)
    canvas.drawCircle(r, r, r * 0.48f, fillPaint)
    canvas.drawCircle(r, r, r * 0.48f, ringPaint)
    return BitmapDrawable(context.resources, bmp)
}

private fun createDestDrawable(context: Context, accentColor: Int): BitmapDrawable {
    val w = (28 * context.resources.displayMetrics.density).toInt().coerceAtLeast(28)
    val h = (36 * context.resources.displayMetrics.density).toInt().coerceAtLeast(36)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = w * 0.08f
    }
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val r = w * 0.36f
    canvas.drawCircle(w / 2f, r + 4f, r, fill)
    canvas.drawCircle(w / 2f, r + 4f, r, stroke)
    val path = android.graphics.Path().apply {
        moveTo(w / 2f - r * 0.6f, r + r * 0.55f)
        lineTo(w / 2f, h - 2f)
        lineTo(w / 2f + r * 0.6f, r + r * 0.55f)
        close()
    }
    canvas.drawPath(path, fill)
    canvas.drawCircle(w / 2f, r + 4f, r * 0.34f, dot)
    return BitmapDrawable(context.resources, bmp)
}

private fun createMemoryPinDrawable(context: Context, color: Int): BitmapDrawable {
    val sizePx = (20 * context.resources.displayMetrics.density).toInt().coerceAtLeast(20)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val r = sizePx / 2f
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = AndroidColor.parseColor("#09090B")
        style = Paint.Style.STROKE
        strokeWidth = sizePx * 0.14f
    }
    canvas.drawCircle(r, r, r * 0.72f, fill)
    canvas.drawCircle(r, r, r * 0.72f, rim)
    return BitmapDrawable(context.resources, bmp)
}
