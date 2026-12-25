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
        // A rotation, a killed app and the recents list bring back the intent of an old tap; a new tap then comes to onNewIntent.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openedFrom(this, intent)

        setContent {
            App(appHost(this))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openedFrom(this, intent)
    }
}
