package se.carlsmeister.strive

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.readPicked
import java.io.File
import java.io.InputStream
import java.util.UUID

private const val DAY_MILLIS = 24 * 60 * 60 * 1_000L

@Composable
internal actual fun rememberFileExchange(host: AppHost): FileExchange {
    val context = LocalContext.current
    // Not the composition's scope: a rotation must not drop the file.
    val reading = remember { CoroutineScope(Dispatchers.IO) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) reading.launch { host.pick(context.picked(uri)) }
    }
    return remember(context, picker) {
        object : FileExchange {
            override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) = context.share(name, bytes, onShared)

            override fun shareText(text: String) = context.startActivity(
                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
            )

            // Every type: `.db` has no registered one.
            override fun pick() = picker.launch(arrayOf("*/*"))
        }
    }
}

/** The bytes behind [uri], or null when they cannot be read. */
private fun Context.picked(uri: Uri): ByteArray? = try {
    contentResolver.openInputStream(uri)!!.use { input -> readPicked(input::readUpTo, input::readBytes) }
} catch (_: Exception) {
    null
}

/** [count] bytes, or fewer only at the end: one `read` may return fewer before that, and Android 7 has no `readNBytes`. */
internal fun InputStream.readUpTo(count: Int): ByteArray {
    val bytes = ByteArray(count)
    var size = 0
    while (size < count) {
        val n = read(bytes, size, count - size)
        if (n < 0) break
        size += n
    }
    return bytes.copyOf(size)
}

/**
 * [bytes] as a file called [name], which the receiving app shows. In a folder of its own, and kept for a day: that app may read it long after
 * the share, when a mail is sent or an upload gets its turn. Shares older than that at [now] are cleared from [cache].
 */
internal fun fileToShare(cache: File, name: String, bytes: ByteArray, now: Long): File {
    val shares = File(cache, "backup")
    shares.listFiles()?.filter { now - it.lastModified() > DAY_MILLIS }?.forEach { it.deleteRecursively() }
    val folder = File(shares, UUID.randomUUID().toString())
    folder.mkdirs()
    return File(folder, name).apply { writeBytes(bytes) }
}

private fun Context.share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) {
    val file = fileToShare(cacheDir, name, bytes, System.currentTimeMillis())
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/octet-stream")
        .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this, "$packageName.files", file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (onShared == null) {
        startActivity(Intent.createChooser(send, null))
        return
    }
    val app = applicationContext
    // Unique to this share, so the receiver of an earlier, dismissed one never answers it.
    val action = "$packageName.shared.${System.nanoTime()}"
    val chosen = PendingIntent.getBroadcast(
        app, 0, Intent(action).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
    )
    // shortcut: a dismissed chooser reports nothing, so its receiver stays until the process ends; hold and drop it if that ever adds up.
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            app.unregisterReceiver(this)
            onShared()
        }
    }
    ContextCompat.registerReceiver(app, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    try {
        startActivity(Intent.createChooser(send, null, chosen.intentSender))
    } catch (e: Exception) {
        app.unregisterReceiver(receiver)
        throw e
    }
}
