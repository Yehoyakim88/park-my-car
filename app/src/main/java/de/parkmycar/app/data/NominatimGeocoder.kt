package de.parkmycar.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException

/**
 * Stadtsuche über den öffentlichen Nominatim-Server von OpenStreetMap.
 *
 * WICHTIG – Nutzungsrichtlinie: https://operations.osmfoundation.org/policies/nominatim/
 *  - höchstens 1 Anfrage pro Sekunde, gerechnet über ALLE Nutzer der App zusammen
 *  - eigener, identifizierender User-Agent
 *  - Ergebnisse cachen, keine Autovervollständigung beim Tippen
 * Für eine veröffentlichte App mit vielen Nutzern: eigenen Nominatim-Server oder einen
 * kommerziellen Geocoder verwenden (die Klasse ist dafür austauschbar gehalten).
 */
class NominatimGeocoder(
    private val http: OkHttpClient,
    private val userAgent: String,
) {
    private val mutex = Mutex()
    private var lastRequestAt = 0L
    private val cache = HashMap<String, Place?>()

    suspend fun findCity(query: String): Place? = mutex.withLock {
        val key = query.trim().lowercase()
        if (cache.containsKey(key)) return@withLock cache[key]

        // Mindestens 1,1 s Abstand zwischen zwei Anfragen dieses Geräts.
        val wait = 1_100 - (System.currentTimeMillis() - lastRequestAt)
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()

        val url = HttpUrl.Builder()
            .scheme("https")
            .host("nominatim.openstreetmap.org")
            .addPathSegment("search")
            .addQueryParameter("q", query.trim())
            .addQueryParameter("countrycodes", "de")
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", "1")
            .addQueryParameter("accept-language", "de")
            .build()

        val place = withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Ortssuche fehlgeschlagen (HTTP ${response.code}).")
                }
                val arr = JSONArray(response.body?.string().orEmpty().ifBlank { "[]" })
                if (arr.length() == 0) null else arr.getJSONObject(0).let {
                    Place(
                        name = it.optString("display_name", query),
                        lat = it.getString("lat").toDouble(),
                        lon = it.getString("lon").toDouble(),
                    )
                }
            }
        }
        cache[key] = place
        place
    }
}
