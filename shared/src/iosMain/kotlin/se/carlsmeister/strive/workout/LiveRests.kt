package se.carlsmeister.strive.workout

import androidx.compose.ui.text.intl.Locale
import org.jetbrains.compose.resources.getString
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.activity_elapsed
import strive.shared.generated.resources.activity_of
import strive.shared.generated.resources.free_rest
import strive.shared.generated.resources.next
import strive.shared.generated.resources.rest
import strive.shared.generated.resources.rest_channel_over

/**
 * A running rest as its Live Activity shows it, in finished words, since the extension that draws it holds no strings. Times are seconds
 * since 1970. [next] is the next set while the rest runs and [nextOver] once it is over, both null when none is left.
 */
class LiveRest(
    val startedAt: Double,
    val endsAt: Double,
    val title: String,
    val over: String,
    val length: String,
    val workout: String,
    val workoutStartedAt: Double,
    val elapsed: String,
    val nextLabel: String,
    val next: String?,
    val nextOver: String?,
)

/** The rest's Live Activity, which only Swift can start. Called on any thread. */
interface LiveRests {
    /** Shows [rest] in place of the one before it. */
    fun show(rest: LiveRest)

    /** Takes the activity down, if there is one. */
    fun end()
}

internal suspend fun RestNotice.live() = LiveRest(
    startedAt = rest.startedAt / 1_000.0,
    endsAt = endsAt / 1_000.0,
    title = getString(if (free) Res.string.free_rest else Res.string.rest),
    over = getString(Res.string.rest_channel_over),
    length = getString(Res.string.activity_of, clock(rest.seconds.toLong())),
    workout = workout,
    workoutStartedAt = workoutStartedAt / 1_000.0,
    elapsed = getString(Res.string.activity_elapsed),
    nextLabel = getString(Res.string.next) + ":",
    next = plannedLine(swedish = Locale.current.language == "sv"),
    nextOver = overLine()?.let { (line, args) -> getString(line, *args.toTypedArray()) } ?: next?.exercise,
)
