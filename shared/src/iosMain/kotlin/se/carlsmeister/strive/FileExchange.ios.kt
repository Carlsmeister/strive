package se.carlsmeister.strive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileHandle
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.fileHandleForReadingFromURL
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.data
import se.carlsmeister.strive.data.readPicked
import se.carlsmeister.strive.data.toByteArray

@Composable
internal actual fun rememberFileExchange(host: AppHost): FileExchange {
    val controller = LocalUIViewController.current
    return remember(host, controller) { IosFileExchange(host, controller) }
}

@OptIn(ExperimentalForeignApi::class)
private class IosFileExchange(private val host: AppHost, private val controller: UIViewController) : FileExchange {
    private val reading = CoroutineScope(Dispatchers.IO)

    /** Held here, since UIKit keeps only a weak reference. One for all pickers: it knows nothing of the one that is up, so a dismissed or doubled one leaves nothing behind. */
    private val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
            val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
            reading.launch { host.pick(picked(url)) }
        }
    }

    override fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)?) {
        val path = NSTemporaryDirectory() + name
        check(bytes.data().writeToFile(path, atomically = true)) { "$name was not written" }
        val sheet = UIActivityViewController(listOf(NSURL.fileURLWithPath(path)), null)
        if (onShared != null) {
            sheet.completionWithItemsHandler = { _, completed, _, error -> if (completed && error == null) onShared() }
        }
        present(sheet)
    }

    override fun shareText(text: String) = present(UIActivityViewController(listOf(text), null))

    private fun present(sheet: UIActivityViewController) {
        // On an iPad the sheet is a popover, which crashes without a place to point at.
        sheet.popoverPresentationController?.let { popover ->
            popover.sourceView = controller.view
            popover.sourceRect = controller.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
        }
        controller.presentViewController(sheet, animated = true, completion = null)
    }

    override fun pick() {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeData), asCopy = true)
        picker.delegate = delegate
        controller.presentViewController(picker, animated = true, completion = null)
    }
}

/** The bytes at [url], or null when they cannot be read. A file handle returns fewer bytes than asked for only at the end of a file. */
@OptIn(ExperimentalForeignApi::class)
private fun picked(url: NSURL): ByteArray? = try {
    val file = NSFileHandle.fileHandleForReadingFromURL(url, null)!!
    try {
        readPicked({ file.readDataUpToLength(it.toULong(), null)!!.toByteArray() }, { file.readDataToEndOfFileAndReturnError(null)!!.toByteArray() })
    } finally {
        file.closeAndReturnError(null)
    }
} catch (_: Exception) {
    null
}
