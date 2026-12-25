package se.carlsmeister.strive

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import se.carlsmeister.strive.workout.openedFrom
import se.carlsmeister.strive.workout.readyRestAlerts

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        readyRestAlerts()
        openedFrom(this, intent)

        setContent {
            App(appHost(this))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openedFrom(this, intent)
    }
}
