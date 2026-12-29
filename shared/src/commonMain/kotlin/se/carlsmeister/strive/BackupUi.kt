package se.carlsmeister.strive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.Notice
import se.carlsmeister.strive.data.Question
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.Alert
import se.carlsmeister.strive.ui.Toast
import se.carlsmeister.strive.workout.wallClock
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.backup_cannot_open
import strive.shared.generated.resources.backup_failed
import strive.shared.generated.resources.backup_newer
import strive.shared.generated.resources.backup_question
import strive.shared.generated.resources.backup_question_body
import strive.shared.generated.resources.backup_replace
import strive.shared.generated.resources.backup_restore_failed
import strive.shared.generated.resources.backup_restored
import strive.shared.generated.resources.backup_undo_body
import strive.shared.generated.resources.backup_undo_confirm
import strive.shared.generated.resources.backup_undo_failed
import strive.shared.generated.resources.backup_undo_question
import strive.shared.generated.resources.backup_undone

/**
 * The system's share sheet and file picker. A picked file goes to `AppHost.pick`; a cancelled picker does nothing. [share]'s `onShared`
 * runs when the phone reports the file as handed over: on iOS once the chosen service is done with it, on Android once an app is chosen.
 * A dismissed sheet never runs it. [shareText] opens the same sheet with plain text in place of a file.
 */
internal interface FileExchange {
    fun share(name: String, bytes: ByteArray, onShared: (() -> Unit)? = null)
    fun shareText(text: String)
    fun pick()
}

@Composable
internal expect fun rememberFileExchange(host: AppHost): FileExchange

/** What You's backup rows do; [undo] is null when no log is kept. */
internal class BackupActions(val backUp: () -> Unit, val restore: () -> Unit, val undo: (() -> Unit)?)

/** Null where the app runs without an [AppHost], and You then has no backup rows. */
internal val LocalBackup = staticCompositionLocalOf<BackupActions?> { null }

/** Null where the app runs without an [AppHost], and You then has no Export button and a template's menu no Share. */
internal val LocalFiles = staticCompositionLocalOf<FileExchange?> { null }

// The exchange is remembered here, not on You, so an Android result still arrives after the activity is recreated.
@Composable
fun App(host: AppHost) = App(host, rememberFileExchange(host))

/** The app over [host]'s log, and over that the question before a restore or undo and the word on how it went. */
@Composable
internal fun App(host: AppHost, files: FileExchange) = Box(Modifier.fillMaxSize()) {
    val scope = rememberCoroutineScope()
    val graph = host.graph
    if (graph == null) {
        StriveTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) }
        // Runs only after the old screens have left the composition, so none of them queries a closed database.
        LaunchedEffect(Unit) { host.swap() }
    } else {
        val actions = BackupActions(
            backUp = { scope.launch { host.backup { files.share("strive-${wallClock.todayIn(TimeZone.currentSystemDefault())}.db", it) } } },
            restore = files::pick,
            undo = if (host.kept) ({ scope.launch { host.undo() } }) else null,
        )
        // Keyed: a stopped activity can miss the moment without a graph, and must not show the new log with the old one's screens.
        CompositionLocalProvider(LocalBackup provides actions, LocalFiles provides files) { key(graph) { App(graph, host.opening, onOpened = { host.opening = false }) } }
    }
    StriveTheme {
        when (host.asking) {
            null -> {}
            Question.Restore -> Alert(stringResource(Res.string.backup_question), stringResource(Res.string.backup_question_body),
                stringResource(Res.string.backup_replace), host::confirm, host::cancel)
            Question.Undo -> Alert(stringResource(Res.string.backup_undo_question), stringResource(Res.string.backup_undo_body),
                stringResource(Res.string.backup_undo_confirm), host::confirm, host::cancel, destructive = false)
        }
        host.notice?.let { notice ->
            LaunchedEffect(notice) {
                delay(4_000)
                host.notice = null
            }
            Toast(stringResource(notice.text), Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(StriveTheme.spacing.s16))
        }
    }
}

private val Notice.text get() = when (this) {
    Notice.BackupFailed -> Res.string.backup_failed
    Notice.CannotOpen -> Res.string.backup_cannot_open
    Notice.Newer -> Res.string.backup_newer
    Notice.Restored -> Res.string.backup_restored
    Notice.RestoreFailed -> Res.string.backup_restore_failed
    Notice.Undone -> Res.string.backup_undone
    Notice.UndoFailed -> Res.string.backup_undo_failed
}
