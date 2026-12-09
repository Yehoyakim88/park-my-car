package de.parkmycar.app.ui

import android.content.Context
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.parkmycar.app.R
import de.parkmycar.app.data.Area
import de.parkmycar.app.data.FeeStatus
import de.parkmycar.app.data.ParkingSpot
import de.parkmycar.app.data.SpotKind
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/** Hält MapView und Standort-Overlay, damit der Screen darauf zugreifen kann. */
class MapHandle(context: Context) {
    val mapView: MapView = MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        isTilesScaledToDpi = true
        minZoomLevel = 5.0
        controller.setZoom(6.5)
        controller.setCenter(GeoPoint(51.1657, 10.4515)) // Mitte Deutschlands
    }
    val myLocation = MyLocationNewOverlay(GpsMyLocationProvider(context), mapView)

    val zoom get() = mapView.zoomLevelDouble

    fun visibleArea(): Area = mapView.boundingBox.let {
        Area(south = it.latSouth, west = it.lonWest, north = it.latNorth, east = it.lonEast)
    }
}

@Composable
fun rememberMapHandle(): MapHandle {
    val context = LocalContext.current
    val handle = remember { MapHandle(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> handle.mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> handle.mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            handle.myLocation.disableMyLocation()
            handle.mapView.onDetach()
        }
    }
    return handle
}

@Composable
fun OsmMap(
    handle: MapHandle,
    spots: List<ParkingSpot>,
    selectedKey: String?,
    camera: CameraTarget?,
    onCameraDone: () -> Unit,
    onSpotClick: (ParkingSpot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnClick by rememberUpdatedState(onSpotClick)

    AndroidView(factory = { handle.mapView }, modifier = modifier)

    LaunchedEffect(camera?.id) {
        camera ?: return@LaunchedEffect
        handle.mapView.controller.animateTo(GeoPoint(camera.lat, camera.lon), camera.zoom, 800L)
        onCameraDone()
    }

    LaunchedEffect(spots, selectedKey) {
        val map = handle.mapView
        map.overlays.removeAll { it !is MyLocationNewOverlay }
        if (handle.myLocation !in map.overlays) map.overlays.add(handle.myLocation)

        val freeIcon = ContextCompat.getDrawable(context, R.drawable.marker_free)
        val unknownIcon = ContextCompat.getDrawable(context, R.drawable.marker_unknown)

        // Erst Straßenabschnitte (unten), dann Marker (oben).
        spots.filter { it.kind == SpotKind.STREET && it.geometry.size >= 2 }.forEach { spot ->
            val selected = spot.key == selectedKey
            map.overlays.add(Polyline(map).apply {
                setPoints(spot.geometry.map { GeoPoint(it.lat, it.lon) })
                outlinePaint.color = if (selected) Color.rgb(13, 71, 161) else Color.rgb(30, 142, 62)
                outlinePaint.strokeWidth = if (selected) 16f else 10f
                title = spot.title
                setOnClickListener { _, _, _ -> currentOnClick(spot); true }
            })
        }
        spots.filter { it.kind == SpotKind.LOT || it.geometry.size < 2 }.forEach { spot ->
            map.overlays.add(Marker(map).apply {
                position = GeoPoint(spot.position.lat, spot.position.lon)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = if (spot.fee == FeeStatus.FREE && !spot.customersOnly) freeIcon else unknownIcon
                title = spot.title
                setOnMarkerClickListener { _, _ -> currentOnClick(spot); true }
            })
        }
        map.invalidate()
    }
}
