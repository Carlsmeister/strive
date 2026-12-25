package se.carlsmeister.strive.workout

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.calm
import se.carlsmeister.strive.theme.win
import se.carlsmeister.strive.ui.Accent
import se.carlsmeister.strive.ui.edge
import se.carlsmeister.strive.ui.text

/** [Last] is 3, 2 or 1 s left. */
internal enum class RestTone { Counting, Last, Over }

internal sealed interface RestTitle {
    data object AfterSet : RestTitle
    data object Free : RestTitle
    /** [set] is the number of the set to do next, null when there is none or it has no number. */
    data class Over(val set: Int?) : RestTitle
}

/** How a rest is drawn at one moment (WO-06, MO-rest). Under Reduce Motion it never [pulses], [pops] or [travels]. */
internal class RestLook(val tone: RestTone, val title: RestTitle, val pulses: Boolean, val pops: Boolean, val travels: Boolean)

internal fun restLook(rest: Rest, now: Long, next: NextSet?, reduceMotion: Boolean): RestLook {
    val tone = when {
        rest.over -> RestTone.Over
        rest.left(now) <= 3 -> RestTone.Last
        else -> RestTone.Counting
    }
    val title = when {
        rest.over -> RestTitle.Over(next?.number)
        rest.setId == null -> RestTitle.Free
        else -> RestTitle.AfterSet
    }
    return RestLook(tone, title, pulses = tone == RestTone.Last && !reduceMotion, pops = tone == RestTone.Over && !reduceMotion, travels = !reduceMotion)
}

/** How the card leaves: [Drop] fades and drops 8 pt on the calm spring (MO-rest). */
internal enum class RestExit { AtOnce, Fade, Drop }

/** How the card of [rest], gone at [now] or hidden by an open dock, leaves. One that ended while the app was away is not shown ending. */
internal fun restExit(rest: Rest, now: Long, dockOpen: Boolean, reduceMotion: Boolean): RestExit = when {
    dockOpen || !rest.over && rest.endsAt <= now -> RestExit.AtOnce
    rest.over && !reduceMotion -> RestExit.Drop
    else -> RestExit.Fade
}

/** Per second: from rest, the calm spring then peaks at 1.04, as MO-rest draws the last seconds. */
internal const val RestPulseVelocity = 1.6f

/** Per second: from rest, the win spring then peaks at 1.14, as MO-rest draws 0:00. The ✓'s `PopVelocity` starts from its press. */
internal const val RestPopVelocity = 5f

/** A scale of 1, kicked up by [velocity] on each new [beat] and brought back by [spec]; null brings it back without a kick. */
@Composable
internal fun kicked(beat: Int?, velocity: Float, spec: SpringSpec<Float>): State<Float> {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(beat) { scale.animateTo(1f, spec, if (beat == null) 0f else velocity) }
    return scale.asState()
}

/** A rest's colours, on the card and in the bar. [lime] runs from 0 to 1 as the rest ends. */
internal class RestInk(val ring: Color, val digits: Color, val lime: Float)

/** [counting] is the digits' colour until the last seconds. */
@Composable
internal fun restInk(tone: RestTone, counting: Color): RestInk {
    val colors = MaterialTheme.colorScheme
    val moments = StriveTheme.moments
    val reduceMotion = StriveTheme.reduceMotion
    val teal: FiniteAnimationSpec<Color> = if (reduceMotion) snap() else Motion.fade()
    val ring by animateColorAsState(if (tone == RestTone.Counting) colors.tertiary else colors.primary, teal)
    val digits by animateColorAsState(if (tone == RestTone.Counting) counting else colors.primary, teal)
    val ended by animateFloatAsState(if (tone == RestTone.Over) 1f else 0f, when {
        reduceMotion -> Motion.fade()
        tone == RestTone.Over -> Motion.win()
        else -> Motion.calm()
    })
    val lime = ended.coerceIn(0f, 1f) // the springs overshoot
    return RestInk(lerp(ring, moments.edge(Accent.Lime), lime), lerp(digits, moments.text(Accent.Lime), lime), lime)
}

/** `.ring`, 64 units across: its track, and [share] of it in [color] from 12 o'clock clockwise. */
@Composable
internal fun RestDial(share: Float, color: Color, stroke: Dp, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier) {
        val radius = size.width * 23.5f / 64
        val corner = Offset(center.x - radius, center.y - radius)
        val box = Size(2 * radius, 2 * radius)
        drawArc(track, 0f, 360f, false, corner, box, style = Stroke(stroke.toPx()))
        drawArc(color, -90f, 360f * share, false, corner, box, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
    }
}
