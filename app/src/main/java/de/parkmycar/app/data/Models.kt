package de.parkmycar.app.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

/** Rechteckiger Suchbereich in WGS84-Grad. */
data class Area(val south: Double, val west: Double, val north: Double, val east: Double) {
    val centerLat get() = (south + north) / 2
    val centerLon get() = (west + east) / 2

    /** Overpass erwartet (Süd, West, Nord, Ost). Double.toString nutzt immer einen Punkt. */
    fun toOverpass() = "$south,$west,$north,$east"

    companion object {
        /** Ca. 2,6 km × 2,8 km um einen Punkt (in Deutschland). */
        fun around(lat: Double, lon: Double, halfLat: Double = 0.012, halfLon: Double = 0.02) =
            Area(lat - halfLat, lon - halfLon, lat + halfLat, lon + halfLon)
    }
}

enum class SpotKind { LOT, STREET }

enum class FeeStatus { FREE, UNKNOWN }

data class ParkingSpot(
    val osmType: String,          // node / way / relation
    val osmId: Long,
    val kind: SpotKind,
    val position: LatLon,
    val geometry: List<LatLon>,   // nur bei Straßenabschnitten
    val name: String?,
    val fee: FeeStatus,
    val customersOnly: Boolean,
    val capacity: String?,
    val maxStay: String?,
    val parkingDisc: Boolean,
    val conditions: String?,
    val openingHours: String?,
    val side: String?,            // bei Straßen: beide Seiten / rechts / links
    val surface: String?,
) {
    val key get() = "$osmType/$osmId"
    val osmUrl get() = "https://www.openstreetmap.org/$osmType/$osmId"

    val title: String
        get() = name ?: when (kind) {
            SpotKind.LOT -> "Parkplatz"
            SpotKind.STREET -> "Parken am Straßenrand"
        }
}

data class Place(val name: String, val lat: Double, val lon: Double)

data class Filters(val includeUnknownFee: Boolean, val includeCustomers: Boolean)

/** Luftlinie in Metern (Haversine). */
fun distanceMeters(a: LatLon, b: LatLon): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}
