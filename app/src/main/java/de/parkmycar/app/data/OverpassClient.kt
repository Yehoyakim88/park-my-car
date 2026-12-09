package de.parkmycar.app.data

import de.parkmycar.app.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Fragt kostenlose Parkmöglichkeiten aus OpenStreetMap über die Overpass-API ab.
 *
 * Erfasst werden:
 *  - Parkplätze/Parkhäuser (amenity=parking) mit fee=no
 *  - optional Parkplätze ohne fee-Angabe (oft kostenlos, aber nicht sicher)
 *  - Straßenabschnitte mit kostenlosem Parken am Rand
 *    (neues Schema parking:<seite>:fee=no, altes Schema parking:condition:<seite>=free)
 */
class OverpassClient(
    private val http: OkHttpClient,
    private val userAgent: String,
    private val endpoint: String = AppConfig.OVERPASS_ENDPOINT,
) {
    suspend fun findFreeParking(area: Area, filters: Filters): List<ParkingSpot> =
        withContext(Dispatchers.IO) {
            val body = FormBody.Builder().add("data", buildQuery(area, filters)).build()
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", userAgent)
                .post(body)
                .build()
            http.newCall(request).execute().use { response ->
                when {
                    response.code == 429 ->
                        throw IOException("Der Parkdaten-Server ist gerade ausgelastet. Bitte in ein paar Sekunden erneut versuchen.")
                    response.code == 504 ->
                        throw IOException("Zeitüberschreitung beim Parkdaten-Server. Bitte weiter hineinzoomen oder erneut versuchen.")
                    !response.isSuccessful ->
                        throw IOException("Parkdaten konnten nicht geladen werden (HTTP ${response.code}).")
                }
                parse(response.body?.string().orEmpty(), filters)
            }
        }

    companion object {
        private const val SIDES = "both|left|right"

        fun buildQuery(area: Area, filters: Filters): String {
            val bb = area.toOverpass()
            val blockedAccess = buildList {
                addAll(listOf("private", "no", "permit", "delivery", "agricultural", "forestry", "residents"))
                if (!filters.includeCustomers) add("customers")
            }.joinToString("|")
            val accessFilter = "[\"access\"!~\"^($blockedAccess)\$\"]"

            val unknownFeeLots = if (filters.includeUnknownFee)
                "  nwr[\"amenity\"=\"parking\"][!\"fee\"]$accessFilter($bb);\n" else ""

            return buildString {
                append("[out:json][timeout:25];\n")
                append("(\n")
                append("  nwr[\"amenity\"=\"parking\"][\"fee\"=\"no\"]$accessFilter($bb);\n")
                append(unknownFeeLots)
                append(")->.lots;\n")
                append("(\n")
                append("  way[\"highway\"][~\"^parking:($SIDES):fee\$\"~\"^no\$\"]($bb);\n")
                append("  way[\"highway\"][~\"^parking:condition:($SIDES)\$\"~\"^free\$\"]($bb);\n")
                append(")->.streets;\n")
                append(".lots out center;\n")
                append(".streets out geom;\n")
            }
        }

        fun parse(json: String, filters: Filters): List<ParkingSpot> {
            if (json.isBlank()) return emptyList()
            val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
            val result = LinkedHashMap<String, ParkingSpot>()

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val type = el.optString("type")
                val id = el.optLong("id")
                val tags = el.optJSONObject("tags")?.toStringMap() ?: emptyMap()
                val geometry = el.optJSONArray("geometry")?.toLatLonList() ?: emptyList()

                val position = when {
                    el.has("lat") && el.has("lon") -> LatLon(el.getDouble("lat"), el.getDouble("lon"))
                    el.has("center") -> el.getJSONObject("center").let { LatLon(it.getDouble("lat"), it.getDouble("lon")) }
                    geometry.isNotEmpty() -> geometry[geometry.size / 2]
                    else -> null
                } ?: continue

                val isLot = tags["amenity"] == "parking"
                val customers = tags["access"] == "customers"
                if (customers && !filters.includeCustomers) continue

                val spot = ParkingSpot(
                    osmType = type,
                    osmId = id,
                    kind = if (isLot) SpotKind.LOT else SpotKind.STREET,
                    position = position,
                    geometry = if (isLot) emptyList() else geometry,
                    // Bei Straßen ist "name" der Straßenname – passt gut als Titel.
                    name = tags["name"] ?: if (!isLot) tags["official_name"] else null,
                    fee = if (!isLot || tags["fee"] == "no") FeeStatus.FREE else FeeStatus.UNKNOWN,
                    customersOnly = customers,
                    capacity = tags["capacity"] ?: sideTag(tags, "parking:%s:capacity"),
                    maxStay = tags["maxstay"] ?: sideTag(tags, "parking:%s:maxstay")
                        ?: sideTag(tags, "parking:condition:%s:maxstay"),
                    parkingDisc = tags.any { (k, v) -> k.endsWith("authentication:disc") && v == "yes" },
                    conditions = tags["fee:conditional"] ?: tags["maxstay:conditional"]
                        ?: sideTag(tags, "parking:%s:fee:conditional")
                        ?: sideTag(tags, "parking:%s:maxstay:conditional")
                        ?: sideTag(tags, "parking:%s:restriction:conditional"),
                    openingHours = tags["opening_hours"],
                    side = if (isLot) null else sideLabel(tags),
                    surface = if (isLot) tags["surface"] else sideTag(tags, "parking:%s:surface"),
                )
                result[spot.key] = spot
            }
            return result.values.toList()
        }

        /** Erstes vorhandenes Tag für both/right/left; [pattern] enthält %s als Platzhalter für die Seite. */
        private fun sideTag(tags: Map<String, String>, pattern: String): String? =
            listOf("both", "right", "left").firstNotNullOfOrNull { side -> tags[pattern.replace("%s", side)] }

        private fun sideLabel(tags: Map<String, String>): String? {
            fun free(side: String) =
                tags["parking:$side:fee"] == "no" || tags["parking:condition:$side"] == "free"
            return when {
                free("both") || (free("left") && free("right")) -> "beide Straßenseiten"
                free("right") -> "rechte Straßenseite (in Zeichenrichtung)"
                free("left") -> "linke Straßenseite (in Zeichenrichtung)"
                else -> null
            }
        }

        private fun JSONObject.toStringMap(): Map<String, String> =
            keys().asSequence().associateWith { optString(it) }

        private fun JSONArray.toLatLonList(): List<LatLon> =
            (0 until length()).mapNotNull { j ->
                optJSONObject(j)?.let { p ->
                    if (p.has("lat") && p.has("lon")) LatLon(p.getDouble("lat"), p.getDouble("lon")) else null
                }
            }
    }
}
