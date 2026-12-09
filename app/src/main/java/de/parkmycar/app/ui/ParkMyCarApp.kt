@file:OptIn(ExperimentalMaterial3Api::class)

package de.parkmycar.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.parkmycar.app.AppConfig
import de.parkmycar.app.data.FeeStatus
import de.parkmycar.app.data.LatLon
import de.parkmycar.app.data.ParkingSpot
import de.parkmycar.app.data.SpotKind
import de.parkmycar.app.data.distanceMeters

@Composable
fun ParkMyCarApp(vm: ParkingViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val snackbar = remember { SnackbarHostState() }
    val map = rememberMapHandle()

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    fun centerOnMyLocation() {
        map.myLocation.enableMyLocation()
        vm.showMessage("Standort wird ermittelt …")
        map.myLocation.runOnFirstFix {
            val p = map.myLocation.myLocation ?: return@runOnFirstFix
            map.mapView.post { vm.searchAround(p.latitude, p.longitude) }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) centerOnMyLocation()
        else vm.showMessage("Ohne Standortfreigabe bitte eine Stadt eingeben.")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Surface(shadowElevation = 4.dp) {
                Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = vm::onQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Stadt oder Adresse, z. B. Freiburg") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            TextButton(onClick = { focus.clearFocus(); vm.searchCity() }) { Text("Suchen") }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.searchCity() }),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.includeUnknownFee,
                            onClick = { vm.setIncludeUnknownFee(!state.includeUnknownFee) },
                            label = { Text("Gebühr unbekannt") },
                        )
                        FilterChip(
                            selected = state.includeCustomers,
                            onClick = { vm.setIncludeCustomers(!state.includeCustomers) },
                            label = { Text("Kundenparkplätze") },
                        )
                        FilterChip(
                            selected = state.showList,
                            onClick = vm::toggleList,
                            enabled = state.spots.isNotEmpty(),
                            leadingIcon = { Icon(Icons.Default.List, contentDescription = null) },
                            label = { Text("Liste") },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            OsmMap(
                handle = map,
                spots = state.spots,
                selectedKey = state.selected?.key,
                camera = state.camera,
                onCameraDone = vm::cameraConsumed,
                onSpotClick = vm::select,
                modifier = Modifier.fillMaxSize(),
            )

            if (state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }

            // Pflicht-Hinweis der OSM-Lizenz (ODbL)
            Text(
                "© OpenStreetMap-Mitwirkende",
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(Color.White.copy(alpha = 0.8f))
                    .clickable { Navigation.openUrl(context, "https://www.openstreetmap.org/copyright") }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )

            Column(
                Modifier.align(Alignment.BottomEnd).padding(16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SmallFloatingActionButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) centerOnMyLocation()
                    else permissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                }) { Icon(Icons.Default.LocationOn, contentDescription = "Mein Standort") }

                if (state.selected == null && !state.showList) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (map.zoom < AppConfig.MIN_SEARCH_ZOOM) {
                                vm.showMessage("Bitte weiter hineinzoomen, um diesen Bereich abzusuchen.")
                            } else {
                                vm.searchArea(map.visibleArea())
                            }
                        },
                        icon = { Icon(Icons.Default.Search, contentDescription = null) },
                        text = { Text("Hier suchen") },
                    )
                }
            }

            when {
                state.selected != null -> SpotDetailCard(
                    spot = state.selected!!,
                    from = state.searchCenter,
                    onClose = { vm.select(null) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                )
                state.showList -> SpotList(
                    spots = state.spots,
                    from = state.searchCenter,
                    onClick = { spot ->
                        vm.select(spot)
                        map.mapView.controller.animateTo(
                            org.osmdroid.util.GeoPoint(spot.position.lat, spot.position.lon), 17.0, 600L
                        )
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun SpotList(
    spots: List<ParkingSpot>,
    from: LatLon?,
    onClick: (ParkingSpot) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth().heightIn(max = 320.dp)) {
        LazyColumn {
            items(spots, key = { it.key }) { spot ->
                Row(
                    Modifier.fillMaxWidth().clickable { onClick(spot) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(spot.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(spot.subtitle(), style = MaterialTheme.typography.bodySmall)
                    }
                    from?.let { Text(formatDistance(distanceMeters(it, spot.position)), style = MaterialTheme.typography.bodySmall) }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SpotDetailCard(
    spot: ParkingSpot,
    from: LatLon?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spot.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(spot.subtitle(), style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Schließen") }
            }
            from?.let { InfoLine("Entfernung", "${formatDistance(distanceMeters(it, spot.position))} (Luftlinie)") }
            spot.side?.let { InfoLine("Wo", it) }
            spot.capacity?.let { InfoLine("Stellplätze", it) }
            spot.maxStay?.let { InfoLine("Höchstparkdauer", it) }
            if (spot.parkingDisc) InfoLine("Parkscheibe", "erforderlich")
            spot.conditions?.let { InfoLine("Bedingungen", it) }
            spot.openingHours?.let { InfoLine("Geöffnet", it) }
            spot.surface?.let { InfoLine("Belag", it) }
            Text(
                "Angaben aus OpenStreetMap – vor Ort Beschilderung beachten.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { Navigation.googleMaps(context, spot) }, modifier = Modifier.weight(1f)) {
                    Text("Google Maps")
                }
                Button(onClick = { Navigation.waze(context, spot) }, modifier = Modifier.weight(1f)) {
                    Text("Waze")
                }
            }
            OutlinedButton(
                onClick = { Navigation.openUrl(context, spot.osmUrl) },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) { Text("In OpenStreetMap ansehen / korrigieren") }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(top = 4.dp)) {
        Text("$label: ", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun ParkingSpot.subtitle(): String = buildString {
    append(if (kind == SpotKind.LOT) "Parkplatz" else "Straßenrand")
    append(" · ")
    append(
        when {
            customersOnly -> "kostenlos für Kunden"
            fee == FeeStatus.FREE -> "kostenlos"
            else -> "Gebühr nicht eingetragen"
        }
    )
    if (parkingDisc) append(" · Parkscheibe")
    maxStay?.let { append(" · max. $it") }
}

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else String.format(java.util.Locale.GERMANY, "%.1f km", meters / 1000)
