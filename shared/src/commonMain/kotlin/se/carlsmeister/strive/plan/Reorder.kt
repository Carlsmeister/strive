package se.carlsmeister.strive.plan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.settle
import kotlin.math.sign

/** How many pixels a second the page scrolls, for each one the finger is into its edge. */
private const val EdgeSpeed = 10f

/** Where the block at [from] lands, dropped [offset] from its place among blocks of [heights] that lie [gap] apart. */
internal fun dropIndex(heights: List<Int>, gap: Int, from: Int, offset: Float): Int {
    val tops = heights.runningFold(0) { top, height -> top + height + gap }
    val top = tops[from] + offset
    val bottom = top + heights[from]
    fun middle(i: Int) = tops[i] + heights[i] / 2f
    return from + (from + 1..heights.lastIndex).count { middle(it) < bottom } - (0..<from).count { middle(it) > top }
}

/**
 * How far the finger is into the bottom [edge] of a [page] that tall, or as a negative its top one. An edge it [grabbed] the block in starts there,
 * or a drag out of it would scroll the page the wrong way.
 */
internal fun intoEdge(finger: Float, grabbed: Float, page: Int, edge: Float): Float {
    val top = minOf(edge, grabbed)
    val bottom = maxOf(page - edge, grabbed)
    return (if (finger < top) finger - top else (finger - bottom).coerceAtLeast(0f)).coerceIn(-edge, edge)
}

/** The place of the block that holds the exercise [key]; -1 without one. */
internal fun TemplateDraft.blockOf(key: Long): Int = blocks.indexOfFirst { block -> block.any { it.key == key } }

/** The block at [from], lifted by a finger at [grabbed] on the page. */
internal class Lift(val from: Int, private val heights: List<Int>, private val gap: Int, val grabbed: Float, private val scroll: ScrollState) {
    private val scrolled = scroll.value
    /** Where the finger is, from the top of what shows of the page. */
    var finger by mutableFloatStateOf(grabbed)
    /** The offset once it is let go; until then the finger and the scroll give it. */
    var landing by mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)
        private set
    private var to by mutableStateOf<Int?>(null)

    val offset: Float get() = landing?.value ?: (finger - grabbed + scroll.value - scrolled)
    /** The place it lands at if let go now, or was let go to. */
    val place: Int by derivedStateOf { to ?: dropIndex(heights, gap, from, offset) }
    /** How far each other block has moved out of the way. */
    val asides = heights.map { Animatable(0f) }

    fun letGo(at: Int) {
        landing = Animatable(offset)
        to = at
    }

    fun asideOf(i: Int): Float = when (i) {
        in from + 1..place -> -(heights[from] + gap)
        in place..<from -> heights[from] + gap
        else -> 0
    }.toFloat()

    /** From its own place to [place]. */
    fun way(): Float = ((from + 1..place).sumOf { heights[it] + gap } - (place..<from).sumOf { heights[it] + gap }).toFloat()
}

/**
 * Reorders the blocks of [editor] by drag, on a page [scroll] scrolls, whose blocks lie [gap] px apart and whose top and bottom [edge] px scroll it.
 * The draft changes only once a block let go has settled, or at [finish]. [onLift] runs as a drag starts.
 */
@Stable
internal class Reorder(private val editor: TemplateEditor, private val scroll: ScrollState, private val scope: CoroutineScope, private val gap: Int,
                       private val edge: Float, private val onLift: () -> Unit) {
    /** Reduce Motion: nothing animates. */
    var still = false
    var lift by mutableStateOf<Lift?>(null)
        private set
    /** The part of the page that shows. */
    var page: LayoutCoordinates? = null
    /** Each block's height, by its first exercise. */
    val heights = mutableMapOf<Long, Int>()
    private var job: Job? = null

    /** Lifts the block of the exercise [key]; null while another finger holds one. */
    fun lift(key: Long, finger: Float): Lift? {
        lift?.let { if (it.landing == null) return null }
        finish()
        val from = editor.draft.blockOf(key)
        if (from < 0) return null
        val l = Lift(from, editor.draft.blocks.map { heights[it.first().key] ?: return null }, gap, finger, scroll)
        lift = l
        onLift()
        job = scope.launch {
            // Ends when every block is in its place: one still on its way would jump as the order changes.
            coroutineScope {
                val spec: AnimationSpec<Float> = if (still) snap() else Motion.settle()
                val edges = launch { scrollAtTheEdges(l) }
                snapshotFlow { l.place to l.landing }.first { (_, landing) ->
                    l.asides.forEachIndexed { i, aside -> launch { aside.animateTo(l.asideOf(i), spec) } }
                    if (landing != null) launch { landing.animateTo(l.way(), spec) }
                    landing != null
                }
                edges.cancel()
            }
            finish()
        }
        return l
    }

    /** Lets [l] settle at the place [at], if a finger still holds it. */
    fun drop(l: Lift, at: Int = l.place) {
        if (l == lift && l.landing == null) l.letGo(at)
    }

    /** Ends the drag at once: a block let go is moved in the draft, one still held is put back. */
    fun finish() {
        val l = lift ?: return
        lift = null
        job?.cancel()
        if (l.landing != null && l.place != l.from) editor.draft = editor.draft.move(l.from, l.place)
    }

    private suspend fun scrollAtTheEdges(l: Lift) {
        fun pull() = intoEdge(l.finger, l.grabbed, scroll.viewportSize, edge)
        snapshotFlow { sign(pull()) }.collectLatest { way ->
            if (way != 0f) scroll.scroll {
                var before = withFrameNanos { it }
                while (l.landing == null && if (way < 0) scroll.canScrollBackward else scroll.canScrollForward) withFrameNanos { now ->
                    scrollBy(pull() * EdgeSpeed * (now - before) / 1e9f)
                    before = now
                }
            }
        }
    }
}

/** Drags the block of the exercise [key] by the grip this is on. */
@Composable
internal fun Modifier.lifts(reorder: Reorder, key: Long): Modifier {
    val grip = remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { grip.value = it }.pointerInput(reorder, key) {
        // On the page: the grip itself moves with the finger.
        fun finger(at: Offset) = reorder.page!!.localPositionOf(grip.value!!, at).y
        var lift: Lift? = null
        fun putBack() = lift?.let { reorder.drop(it, it.from) }
        try {
            detectDragGestures(
                onDragStart = { lift = reorder.lift(key, finger(it)) },
                onDragEnd = { lift?.let { reorder.drop(it) } },
                onDragCancel = { putBack() },
            ) { change, _ -> lift?.finger = finger(change.position) }
        } finally {
            // Restarted during a drag, it calls neither, and a block still held keeps every grip from lifting.
            putBack()
        }
    }
}

/** The block at [index] of the page, whose first exercise is [key]; while one is lifted it follows the finger or makes room. */
@Composable
internal fun ReorderBlock(reorder: Reorder, key: Long, index: Int, content: @Composable ColumnScope.() -> Unit) {
    val still = StriveTheme.reduceMotion
    val lift = reorder.lift
    val lifted = lift?.from == index
    val raised = animateFloatAsState(if (lifted && lift.landing == null) 1f else 0f, if (still) snap() else Motion.settle())
    val shape = MaterialTheme.shapes.large
    val shadow = StriveTheme.materials.shadow
    Column(
        Modifier.zIndex(if (lifted) 1f else 0f).onSizeChanged { reorder.heights[key] = it.height }
            .graphicsLayer {
                // The picker can add a block that was not there at the lift.
                translationY = (if (lifted) lift.offset else lift?.asides?.getOrNull(index)?.value) ?: 0f
                scaleX = if (still) 1f else 1f + .02f * raised.value
                scaleY = scaleX
            }
            .then(if (!lifted) Modifier else Modifier.dropShadow(shape) {
                radius = 24.dp.toPx()
                offset = Offset(0f, 8.dp.toPx())
                color = shadow
                alpha = raised.value
            }.background(MaterialTheme.colorScheme.background, shape)),
        content = content,
    )
}
