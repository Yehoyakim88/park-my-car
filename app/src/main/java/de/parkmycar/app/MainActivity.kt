package de.parkmycar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.parkmycar.app.ui.ParkMyCarApp
import de.parkmycar.app.ui.ParkMyCarTheme
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // osmdroid: Einstellungen laden und User-Agent für die OSM-Kachelserver setzen
        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = AppConfig.USER_AGENT
        }

        enableEdgeToEdge()
        setContent {
            ParkMyCarTheme { ParkMyCarApp() }
        }
    }
}
