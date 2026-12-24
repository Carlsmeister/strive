package se.carlsmeister.strive

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.readPicked
import java.io.File
import java.io.InputStream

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
            override fun share(name: String, bytes: ByteArray) = context.share(name, bytes)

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

private fun Context.share(name: String, bytes: ByteArray) {
    val folder = File(cacheDir, "backup")
    folder.deleteRecursively()
    folder.mkdirs()
    val file = File(folder, name)
    file.writeBytes(bytes)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/octet-stream")
        .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this, "$packageName.files", file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, null))
}
