package de.parkmycar.app

object AppConfig {
    /**
     * OpenStreetMap-Dienste (Nominatim, Overpass, Kartenkacheln) verlangen einen
     * User-Agent, der die App eindeutig identifiziert. Bitte eine echte
     * Kontaktadresse eintragen, bevor die App an andere verteilt wird.
     */
    const val USER_AGENT = "ParkMyCar/${BuildConfig.VERSION_NAME} (Android; kontakt@example.com)"

    /** Öffentliche Overpass-Instanz. Für eine veröffentlichte App: eigene Instanz betreiben. */
    const val OVERPASS_ENDPOINT = "https://overpass-api.de/api/interpreter"

    /** Ab dieser Zoomstufe darf "Hier suchen" abfragen (sonst wird der Bereich zu groß). */
    const val MIN_SEARCH_ZOOM = 13.0
}
