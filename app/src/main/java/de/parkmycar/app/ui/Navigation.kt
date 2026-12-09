package de.parkmycar.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import de.parkmycar.app.data.ParkingSpot

/** Übergabe an Navi-Apps per Deep-Link – kein API-Key und keine Kosten. */
object Navigation {

    fun googleMaps(context: Context, spot: ParkingSpot) {
        val (lat, lon) = spot.position
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lon"))
            .setPackage("com.google.android.apps.maps")
        if (!tryStart(context, intent)) openAny(context, spot)
    }

    /** Waze-Deep-Link: öffnet Waze bzw. die Waze-Webseite, falls die App fehlt. */
    fun waze(context: Context, spot: ParkingSpot) {
        val (lat, lon) = spot.position
        tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?ll=$lat,$lon&navigate=yes")))
    }

    /** Beliebige Karten-App über das geo:-Schema. */
    fun openAny(context: Context, spot: ParkingSpot) {
        val (lat, lon) = spot.position
        val label = Uri.encode(spot.title)
        if (!tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon($label)")))) {
            Toast.makeText(context, "Keine Karten-App installiert", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrl(context: Context, url: String) {
        tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
