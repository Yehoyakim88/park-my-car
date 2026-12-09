package de.parkmycar.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.parkmycar.app.AppConfig
import de.parkmycar.app.data.Area
import de.parkmycar.app.data.Filters
import de.parkmycar.app.data.LatLon
import de.parkmycar.app.data.NominatimGeocoder
import de.parkmycar.app.data.OverpassClient
import de.parkmycar.app.data.ParkingSpot
import de.parkmycar.app.data.distanceMeters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Einmaliges Kommando an die Karte: dorthin schwenken. */
data class CameraTarget(val lat: Double, val lon: Double, val zoom: Double, val id: Long = System.nanoTime())

data class UiState(
    val query: String = "",
    val loading: Boolean = false,
    val message: String? = null,
    val spots: List<ParkingSpot> = emptyList(),
    val searchCenter: LatLon? = null,
    val selected: ParkingSpot? = null,
    val includeUnknownFee: Boolean = false,
    val includeCustomers: Boolean = false,
    val showList: Boolean = false,
    val camera: CameraTarget? = null,
)

class ParkingViewModel : ViewModel() {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()
    private val geocoder = NominatimGeocoder(http, AppConfig.USER_AGENT)
    private val overpass = OverpassClient(http, AppConfig.USER_AGENT)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var lastArea: Area? = null

    fun onQueryChange(value: String) = _state.update { it.copy(query = value) }

    /** Stadt (oder Adresse) suchen, Karte hinbewegen und Umgebung nach Parkplätzen absuchen. */
    fun searchCity() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        launchSearch {
            val place = geocoder.findCity(q)
            if (place == null) {
                _state.update { it.copy(loading = false, message = "„$q“ wurde in Deutschland nicht gefunden.") }
                return@launchSearch
            }
            _state.update { it.copy(camera = CameraTarget(place.lat, place.lon, 15.0)) }
            loadSpots(Area.around(place.lat, place.lon))
        }
    }

    /** Rund um einen Punkt suchen (z. B. eigener Standort). */
    fun searchAround(lat: Double, lon: Double) = launchSearch {
        _state.update { it.copy(camera = CameraTarget(lat, lon, 16.0)) }
        loadSpots(Area.around(lat, lon))
    }

    /** Den aktuell sichtbaren Kartenausschnitt absuchen. */
    fun searchArea(area: Area) = launchSearch { loadSpots(area) }

    fun setIncludeUnknownFee(value: Boolean) {
        _state.update { it.copy(includeUnknownFee = value) }
        lastArea?.let { searchArea(it) }
    }

    fun setIncludeCustomers(value: Boolean) {
        _state.update { it.copy(includeCustomers = value) }
        lastArea?.let { searchArea(it) }
    }

    fun toggleList() = _state.update { it.copy(showList = !it.showList) }
    fun select(spot: ParkingSpot?) = _state.update { it.copy(selected = spot, showList = false) }
    fun cameraConsumed() = _state.update { it.copy(camera = null) }
    fun messageShown() = _state.update { it.copy(message = null) }
    fun showMessage(text: String) = _state.update { it.copy(message = text) }

    private fun launchSearch(block: suspend () -> Unit) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, message = null, selected = null) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                _state.update { it.copy(loading = false, message = e.message ?: "Keine Verbindung zum Server.") }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, message = "Unerwarteter Fehler: ${e.message}") }
            }
        }
    }

    private suspend fun loadSpots(area: Area) {
        lastArea = area
        val s = _state.value
        val center = LatLon(area.centerLat, area.centerLon)
        val spots = overpass
            .findFreeParking(area, Filters(s.includeUnknownFee, s.includeCustomers))
            .sortedBy { distanceMeters(center, it.position) }
        _state.update {
            it.copy(
                loading = false,
                spots = spots,
                searchCenter = center,
                message = if (spots.isEmpty())
                    "Hier sind in OpenStreetMap keine kostenlosen Parkplätze eingetragen."
                else "${spots.size} kostenlose Parkmöglichkeiten gefunden",
            )
        }
    }
}
