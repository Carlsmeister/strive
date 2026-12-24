package se.carlsmeister.strive

import androidx.compose.ui.window.ComposeUIViewController
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.data.IosDatabaseFiles

/** One host per process: a second one could settle files in the middle of a swap. */
private val host by lazy { AppHost(IosDatabaseFiles) }

fun MainViewController() = ComposeUIViewController { App(host) }
