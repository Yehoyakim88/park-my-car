# Park My Car – kostenlose Parkplätze finden (Android-Prototyp)

Stadt eingeben (oder eigenen Standort nutzen). Die App zeigt kostenlose Parkplätze und Straßenabschnitte mit kostenlosem Parken auf einer Karte. Ein Tippen auf den Treffer startet die Navigation mit Google Maps oder Waze.

**Technik:** Kotlin · Jetpack Compose · Material 3 · osmdroid (OpenStreetMap-Karte) · OkHttp
**Kosten:** keine – kein API-Key nötig.

## 📲 Auf dem Smartphone installieren

**APK herunterladen:** https://github.com/Yehoyakim88/park-my-car/releases/latest/download/ParkMyCar.apk

Den Link auf dem Handy öffnen und die Datei antippen. Beim ersten Mal fragt Android, ob der Browser Apps installieren darf: *Einstellungen › Diese Quelle zulassen*. Danach auf **Installieren** tippen.
Jeder Push auf `main` baut über GitHub Actions automatisch eine neue APK unter demselben Link.

## Selbst bauen

1. Ordner in **Android Studio** öffnen (*File › Open › ParkMyCar*).
2. Gradle-Sync abwarten. Android Studio lädt Gradle 8.14.3, das Android-Gradle-Plugin 8.7.3 und alle Bibliotheken.
3. Gerät oder Emulator wählen und auf ▶ klicken. Voraussetzung ist Android 8.0 (API 26) oder neuer.
4. **Vor der Weitergabe an andere:** in `AppConfig.kt` die Kontaktadresse im `USER_AGENT` durch deine eigene ersetzen.

> Hinweis: Der Code wurde ohne Android SDK geschrieben und noch nicht kompiliert. Falls beim ersten Build eine Versionsnummer nicht passt, schlägt Android Studio meist automatisch ein Update vor.

## Bedienung

| Element | Funktion |
|---|---|
| Suchfeld | Stadt oder Adresse in Deutschland → Karte springt hin, Umkreis von ca. 2,5 km wird abgesucht |
| 📍-Knopf | eigener Standort (fragt nach der Berechtigung) und Suche drumherum |
| **Hier suchen** | sucht im sichtbaren Kartenausschnitt (ab Zoomstufe 13) |
| Chip *Gebühr unbekannt* | zeigt auch Parkplätze ohne Gebührenangabe in OSM (orange) |
| Chip *Kundenparkplätze* | zeigt auch kostenlose Kundenparkplätze, z. B. am Supermarkt (orange) |
| Chip *Liste* | Treffer nach Entfernung sortiert |
| Grüne Linien | Straßenabschnitte mit kostenlosem Parken am Rand |
| Detailkarte | Höchstparkdauer, Parkscheibe, Bedingungen, Öffnungszeiten sowie Buttons für Google Maps, Waze und OSM |

## Datenquellen – was geht, was nicht

| Quelle | Bewertung | In der App |
|---|---|---|
| **OpenStreetMap über die Overpass-API** | Beste freie Quelle: Parkplätze mit `fee=no` sowie Straßenparken (`parking:*:fee=no`) samt Höchstparkdauer und Parkscheibe. In Deutschland gut erfasst, aber lückenhaft | ✅ Hauptquelle |
| **Nominatim** (OSM-Geocoder) | Wandelt Stadtnamen in Koordinaten um. Kostenlos, aber mit strengen Regeln, siehe unten | ✅ Stadtsuche |
| **Google Places / Geocoding API** | Liefert pro Ort (z. B. Restaurant) Flags wie `freeParkingLot` und `freeStreetParking`. Das ist eine Eigenschaft des Ziels, keine Karte freier Stellplätze. Kostenpflichtig nach dem Freikontingent; die Parkinfo im Geocoding-Endpunkt ist noch experimentell | ❌ optional später |
| **Waze** | Keine öffentliche Daten-API. Daten gibt es nur für Partner (z. B. Kommunen im Programm „Waze for Cities“). Scraping der Live-Map verstößt gegen die Nutzungsbedingungen | ✅ nur als Navi-Ziel per Deep-Link |
| Städtische Open-Data-Portale | Oft Belegung von Parkhäusern (meist kostenpflichtig) und je nach Stadt Parkraumbewirtschaftungs-Zonen | ❌ mögliche Erweiterung |

## ⚠️ Nutzungsregeln der OSM-Dienste (wichtig vor einer Veröffentlichung)

- **Nominatim:** höchstens **1 Anfrage pro Sekunde für die gesamte App über alle Nutzer zusammen**. Außerdem sind ein eigener User-Agent und Caching Pflicht, Autovervollständigung beim Tippen ist nicht erlaubt.
  Richtlinie: https://operations.osmfoundation.org/policies/nominatim/
  Die App hält das auf einem einzelnen Gerät ein: Suche nur beim Absenden, Cache, mindestens 1,1 s Abstand. **Für eine Veröffentlichung mit vielen Nutzern reicht das nicht.** Dann einen eigenen Nominatim-Server, Photon oder einen kommerziellen Geocoder einsetzen (`NominatimGeocoder` lässt sich austauschen).
- **Overpass-API:** Der öffentliche Server ist für moderate Nutzung gedacht. Für eine veröffentlichte App sollte ein eigener Server laufen oder ein Backend, das Ergebnisse cacht (`AppConfig.OVERPASS_ENDPOINT`).
- **Kartenkacheln** (tile.openstreetmap.org): Ein eigener User-Agent ist gesetzt. Bei vielen Nutzern einen eigenen oder kommerziellen Kachelanbieter verwenden, z. B. MapTiler oder Stadia.
- **Namensnennung** „© OpenStreetMap-Mitwirkende“ ist Pflicht und auf der Karte eingeblendet.

## Projektstruktur

```
app/src/main/java/de/parkmycar/app/
├── MainActivity.kt          osmdroid-Konfiguration, Compose-Start
├── AppConfig.kt             User-Agent, Endpunkte, Mindest-Zoom
├── data/
│   ├── Models.kt            ParkingSpot, Area, Entfernungsberechnung
│   ├── OverpassClient.kt    Overpass-Abfrage + JSON-Auswertung
│   └── NominatimGeocoder.kt Stadtsuche mit Rate-Limit + Cache
└── ui/
    ├── ParkingViewModel.kt  Zustand, Suchlogik, Filter
    ├── ParkMyCarApp.kt      Hauptscreen: Suche, Filter, Liste, Detailkarte
    ├── OsmMap.kt            Karte, Marker, Straßen-Linien, Standort
    ├── Navigation.kt        Übergabe an Google Maps / Waze / geo:
    └── Theme.kt
```

## Ideen für die nächsten Schritte

1. **Eigenes kleines Backend**: Overpass-Ergebnisse pro Stadt cachen und Geocoding bündeln. Das löst die Rate-Limit-Frage und macht die App schneller.
2. **Zeitregeln auswerten**: `fee:conditional` und `maxstay:conditional` (z. B. „kostenlos Mo–Fr 18–8 Uhr“) parsen und anzeigen, ob jetzt gerade kostenlos geparkt werden darf.
3. **„Mein Auto“-Funktion**: Parkposition speichern, Parkscheiben-Timer, Erinnerung vor Ablauf der Höchstparkdauer.
4. **Community-Meldungen**: Nutzer melden fehlende kostenlose Plätze. Am besten direkt in OSM, dann profitieren alle.
5. **Optional Google**: für das Navigationsziel die Google-`parkingOptions` abfragen, nur mit eigenem API-Key und hinter einem Schalter.
6. **Offline-Cache** der zuletzt gesuchten Städte (z. B. mit Room).
