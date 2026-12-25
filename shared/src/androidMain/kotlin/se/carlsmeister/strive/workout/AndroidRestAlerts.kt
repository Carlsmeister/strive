package se.carlsmeister.strive.workout

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build.VERSION.SDK_INT
import android.os.Vibrator
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.appHost
import se.carlsmeister.strive.host
import se.carlsmeister.strive.shared.R
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.free_rest
import strive.shared.generated.resources.rest
import strive.shared.generated.resources.rest_channel_over
import java.io.File
import java.io.IOException

/** Each names a channel, and the one notification in it. */
private const val COUNTDOWN = "rest"
private const val OVER = "rest_over"

private const val TITLE = "title"
private const val BODY = "body"
private const val OPEN_WORKOUT = "open_workout"

/** The launcher of the activity on screen and the answer waited for; main thread only. */
private var launcher: ActivityResultLauncher<String>? = null
private var answer: CompletableDeferred<Boolean>? = null

/** Android's side of a rest, on the application's [context]. */
internal class AndroidRestAlerts(private val context: Context) : RestAlerts {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override suspend fun show(notice: RestNotice) {
        cancelAlarm() // first: one that fired while the words are read would say the same end twice
        val words = notice.words()
        val rest = getString(Res.string.rest)
        val countdown = notification(context, COUNTDOWN, if (notice.free) getString(Res.string.free_rest) else rest, words.body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(notice.endsAt)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (SDK_INT >= 26) {
            val over = NotificationChannel(OVER, getString(Res.string.rest_channel_over), NotificationManager.IMPORTANCE_HIGH)
            over.enableVibration(true)
            notifications.createNotificationChannels(listOf(NotificationChannel(COUNTDOWN, rest, NotificationManager.IMPORTANCE_LOW), over))
        }
        notifications.cancel(OVER, 0)
        val over = PendingIntent.getBroadcast(
            context, 0, overIntent().putExtra(TITLE, words.title).putExtra(BODY, words.body),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val left = notice.endsAt - now()
        if (left <= 0) {
            over.send() // Android holds every alarm for at least 5 seconds, also one whose time has passed
            return
        }
        // Before the alarm, whose receiver takes the countdown away: Android 7 has no timeout.
        notifications.notify(COUNTDOWN, 0, countdown.setTimeoutAfter(left).build())
        if (SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(notice.endsAt, openWorkout(context)), over)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, notice.endsAt, over)
        }
    }

    override fun clear() {
        cancelAlarm()
        notifications.cancel(COUNTDOWN, 0)
    }

    /** Clears first: an inexact alarm may come long after the end, when the app has left the screen, and would say it again. */
    @SuppressLint("MissingPermission") // VIBRATE is in androidApp's manifest, which lint does not read here
    override fun ring() {
        clear()
        RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
            play()
        }
        @Suppress("DEPRECATION") // its replacement needs Android 8
        context.getSystemService(Vibrator::class.java).vibrate(300)
    }

    override suspend fun permission() =
        notificationPermission(notifications.areNotificationsEnabled(), SDK_INT, askedFile(context).exists())

    @SuppressLint("InlinedApi") // called only after NotAsked, which needs API 33
    override suspend fun ask() = withContext(Dispatchers.Main) {
        val launcher = launcher ?: return@withContext false
        val answered = CompletableDeferred<Boolean>()
        answer = answered
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        answered.await()
    }

    override fun openSettings() {
        val settings = if (SDK_INT >= 26) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        }
        context.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Android matches the alarm by its intent without the extras, so this finds one a killed process set. */
    private fun cancelAlarm() {
        PendingIntent.getBroadcast(context, 0, overIntent(), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let(alarms::cancel)
    }

    private fun overIntent() = Intent(context, RestOverReceiver::class.java)
}

/** The rest's end, with the words in the intent. It builds no host: the process may have been started for this alone. */
class RestOverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.cancel(COUNTDOWN, 0)
        if (host?.graph?.resting?.visible == true) return // the rest's owner rings
        val over = notification(context, OVER, intent.getStringExtra(TITLE), intent.getStringExtra(BODY))
            .setAutoCancel(true)
            // Android 7 has no channels to say these.
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
        notifications.notify(OVER, 0, over.build())
    }
}

/** What [enabled] notifications mean on Android's [api] level: only from 33 is there a dialog, and only until it has been [asked]. */
internal fun notificationPermission(enabled: Boolean, api: Int, asked: Boolean) = when {
    enabled -> Permission.Allowed
    api >= 33 && !asked -> Permission.NotAsked
    else -> Permission.Denied
}

/** Called in every `onCreate`, in the same order: Android hands the dialog's answer to the activity that replaced the one that asked. */
fun ComponentActivity.readyRestAlerts() {
    val own = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        try { askedFile(this).createNewFile() } catch (_: IOException) { } // a full disk: it asks again another time
        answer?.complete(granted)
    }
    launcher = own
    // A new activity may be created before the old one is destroyed.
    lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY && launcher === own) launcher = null })
}

/** Asks for the workout if [intent] is a tap on a notification. */
fun openedFrom(context: Context, intent: Intent) {
    if (intent.hasExtra(OPEN_WORKOUT)) appHost(context).opening = true
}

/** There once the dialog has been answered. Never backed up: a new install has not asked. */
private fun askedFile(context: Context) = File(context.noBackupFilesDir, "notifications_asked")

private fun notification(context: Context, channel: String, title: String?, body: String?) = NotificationCompat.Builder(context, channel)
    .setSmallIcon(R.drawable.ic_rest)
    .setContentTitle(title)
    .setContentText(body)
    .setContentIntent(openWorkout(context))

private fun openWorkout(context: Context): PendingIntent {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        .setPackage(null) // as the app icon's intent, or the icon's next tap starts a second activity on top
        .putExtra(OPEN_WORKOUT, true)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
