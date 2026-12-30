package se.carlsmeister.strive.ui

import androidx.compose.animation.core.Ease
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import se.carlsmeister.strive.theme.FixedTextSize
import se.carlsmeister.strive.theme.LocalGlassSource
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.StriveMaterials
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.glass
import se.carlsmeister.strive.theme.sized

internal enum class StartChoice { Continue, Create, Empty, Template, Run }

/**
 * With a workout open, Start only continues it (SH-03-inprog), so nothing starts a second one. Without [templates] to start from, it offers
 * to create one first (SH-03-first).
 */
internal fun startChoices(workoutOpen: Boolean, templates: Boolean) =
    if (workoutOpen) listOf(StartChoice.Continue)
    else listOfNotNull(StartChoice.Create.takeIf { !templates }, StartChoice.Empty, StartChoice.Template, StartChoice.Run)

/** The bubbles' centres from Start's centre, raised by [lift] (P2: one on SH-03-inprog, three on SH-03-run, four on SH-03-first). */
internal fun bubbleCentres(count: Int, lift: Dp = 0.dp): List<DpOffset> {
    require(count == 1 || count in 3..4) { "Start has one, three or four bubbles, not $count" }
    val arc = when (count) {
        1 -> listOf(0 to -160)
        3 -> listOf(-112 to -106, 0 to -164, 112 to -106)
        else -> listOf(-112 to -106, -47 to -157, 47 to -157, 112 to -106)
    }
    return arc.map { (x, y) -> DpOffset(x.dp, y.dp - lift) }
}

/** MO-start's turn of the plus and growth of the panel: 350 ms, on CSS's `ease`, the curve its 120 ms frame (30°, .85) sits on. */
internal fun <T> startOpening(): TweenSpec<T> = tween(350, easing = Ease)

private val BubbleSize = 56.dp

/** One bubble: [label] and [sub] under its [icon]; [filled] is `.bub.main`; [description] is what a screen reader says. */
internal class BubbleItem(
    val icon: ImageVector,
    val label: String,
    val sub: String? = null,
    val filled: Boolean = false,
    val description: String = label,
    val onClick: () -> Unit,
)

/**
 * `.bub`: a 56 dp circle of thick material with edge and shadow (primary, no edge, when filled), its 24 dp icon in the middle and
 * its label 6 dp under it, at most 160 dp wide and on one line, or two where the label breaks itself (SH-03-first). The click and
 * description sit on the circle.
 */
@Composable
internal fun Bubble(item: BubbleItem, modifier: Modifier = Modifier) = FixedTextSize {
    val colors = MaterialTheme.colorScheme
    val materials = StriveTheme.materials
    // `.bub` sets no backdrop filter and `.no-glass` leaves it be: the scheme's thick tint laid over the panel, never blurred or solid.
    val fill = if (item.filled) StriveMaterials(colors.primary, colors.primary, Color.Transparent, materials.shadow) else materials
    Column(modifier.widthIn(max = 160.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(BubbleSize).pressable(true, item.onClick).semantics { contentDescription = item.description }
                .glass(null, fill, thick = true, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, null, Modifier.size(StriveTheme.sizes.icon), tint = if (item.filled) colors.onPrimary else colors.onSurface)
        }
        // The board's three text-shadows in the background colour, as one glow; `font:` resets `.strive`'s tabular-nums.
        val glow = Shadow(colors.background, blurRadius = with(LocalDensity.current) { 6.dp.toPx() })
        val small = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = null, shadow = glow)
        val label = small.copy(fontWeight = FontWeight(600)).sized(12.sp, 16.sp)
        // The label is inside `.bub`'s link, so a tap on it is the bubble's; a pointer handler, not a click, keeps the bubble's one
        // description and action on the circle.
        val onClick by rememberUpdatedState(item.onClick)
        Column(
            Modifier.padding(top = 6.dp).pointerInput(Unit) { detectTapGestures { onClick() } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(item.label, color = colors.onSurface, style = label, textAlign = TextAlign.Center, maxLines = item.label.lines().size,
                overflow = TextOverflow.Ellipsis)
            item.sub?.let { Text(it, color = colors.onSurfaceVariant, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** `.bpanel`: thick glass with 28 dp corners, edge and shadow, veiled in on-surface; solid under Reduce Transparency. */
@Composable
internal fun BubblePanel(modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.extraLarge
    val veil = MaterialTheme.colorScheme.onSurface.copy(alpha = StriveTheme.states.veilOpacity)
    // `::before`'s veil fills the padding box, inside the hairline edge.
    Box(modifier.glass(LocalGlassSource.current, StriveTheme.glass, thick = true, shape = shape).padding(StriveTheme.borders.hairline).background(veil, shape))
}

/** From the grid's panel's foot to Start's centre (SH-04-four: 746 and 792). */
private val GridOverStart = 46.dp

/** How far a bubble's two label lines reach past `.bgrid`'s foot: 6 + 16 + 13 dp under the circle, in 32 dp of padding. */
private val LabelOverhang = 3.dp

/** How wide the panel over a grid of [items] is in [full]: a row of fewer than three is only as wide as its bubbles (SH-04-none). */
internal fun gridWidth(full: Int, padding: Int, items: Int): Int = padding + (full - padding) * minOf(items, 3) / 3

/**
 * `.bgrid` (SH-04) on its panel, 12 dp larger all round: [items] three in a row, the circles 52 dp apart. At least 132 dp tall, a row whose
 * labels have two lines, also when they have one (SH-04-none). At most 404 dp tall, it scrolls, and fades at an edge only while there is
 * more past it. [alpha] is on the parts and not on [modifier]: the panel is faded as [StartBubbles]' is, and the content offscreen, which
 * the edges need.
 */
@Composable
private fun BubbleGrid(items: List<BubbleItem>, open: Boolean, alpha: () -> Float, modifier: Modifier) {
    val scroll = rememberScrollState()
    Box(modifier.heightIn(min = 132.dp, max = 404.dp)) {
        BubblePanel(Modifier.matchParentSize().graphicsLayer { this.alpha = alpha(); compositingStrategy = CompositingStrategy.ModulateAlpha })
        Column(
            Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp - LabelOverhang)
                .graphicsLayer { this.alpha = alpha(); compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (scroll.canScrollBackward) drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = 28.dp.toPx()), blendMode = BlendMode.DstIn,
                    )
                    val foot = size.height - LabelOverhang.toPx()
                    if (scroll.canScrollForward) drawRect(
                        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), foot - 40.dp.toPx(), foot), blendMode = BlendMode.DstIn,
                    )
                }
                // Closing, held where it was scrolled to, so that the screen behind takes taps again: a disabled scroll still takes them.
                .then(
                    if (open) Modifier.verticalScroll(scroll)
                    else Modifier.clipToBounds().offset { IntOffset(0, -scroll.value) }.wrapContentHeight(Alignment.Top, unbounded = true),
                )
                .padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp - LabelOverhang),
        ) {
            items.chunked(3).forEach { row ->
                Row {
                    row.forEach { Box(Modifier.weight(1f).padding(horizontal = 4.dp), Alignment.TopCenter) { Bubble(it) } }
                    repeat(minOf(items.size, 3) - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Start open (SH-03, MO-start): [items] as bubbles in the arc over Start on a panel sized to them, over a clear scrim that closes
 * Start with [closeLabel]. Fills its parent; Start's centre is [startAbove] over its bottom edge, centred, and the arc is raised by
 * [lift]. Opening, the panel grows from .6 and each bubble springs from Start's centre 40 ms after the one before; closing, all
 * return together; under Reduce Motion they only fade.
 *
 * [picking] shows [grid] in their place (SH-04): the bubbles shrink into the one that was tapped and the grid grows out of it, and back.
 */
@Composable
internal fun StartBubbles(
    open: Boolean,
    items: List<BubbleItem>,
    startAbove: Dp,
    lift: Dp,
    closeLabel: String,
    onDismiss: () -> Unit,
    grid: List<BubbleItem>,
    picking: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    if (!state.showsOrMoves) return
    // Closing keeps what was open, so the workout a bubble starts does not swap the bubbles while they fly back.
    val current = Triple(items, grid, picking)
    val frozen = remember(open) { current }
    val (shown, templates, picked) = if (open) current else frozen
    val transition = rememberTransition(state, "start")
    val still = StriveTheme.reduceMotion
    val release = Motion.release<Float>()
    val panel = transition.animateFloat({ if (targetState && !still) startOpening() else Motion.fade() }, "panel") { if (it) 1f else 0f }
    val bubbles = shown.indices.map { i ->
        transition.animateFloat(
            { if (targetState && !still) tween(release.durationMillis, i * Motion.staggerMillis, release.easing) else Motion.fade() },
            "bubble $i",
        ) { if (it) 1f else 0f }
    }
    val centres = bubbleCentres(shown.size, lift)
    // 0 with the bubbles, 1 with the grid.
    val swap = animateFloatAsState(if (picked) 1f else 0f, if (still) Motion.fade() else startOpening(), label = "grid")
    val swapping by remember { derivedStateOf { swap.value > 0f } }
    val swapped by remember { derivedStateOf { swap.value == 1f } }
    // The centre of the bubble last tapped, From template's while the grid shows.
    var from by remember { mutableStateOf(DpOffset.Zero) }
    // One act per opening, and per swap: a tap during the close, even a second tap in the same frame as the first, does nothing.
    val acted = remember(open, picked) { mutableStateOf(!open) }
    fun act(action: () -> Unit) {
        // Nothing acts while the bubbles and the grid swap: a second tap on From template or Back would act on what comes in under it.
        if (acted.value || swap.value != (if (picked) 1f else 0f)) return
        acted.value = true
        action()
    }
    fun GraphicsLayerScope.growFromStart() {
        if (still) return
        scaleX = .6f + .4f * panel.value
        scaleY = scaleX
        transformOrigin = TransformOrigin(.5f, 1f)
    }
    Box(modifier.fillMaxSize().testTag("start-bubbles")) {
        // `.scrim.clear`: a tap anywhere off the panel closes Start; gone as Start closes, so the screen behind takes taps again.
        if (open) Box(Modifier.fillMaxSize().clickable(null, null, onClickLabel = closeLabel) { act(onDismiss) })
        if (picked || swapping) BubbleGrid(
            templates.map { BubbleItem(it.icon, it.label, it.sub, it.filled, it.description) { act(it.onClick) } },
            open,
            alpha = { panel.value.coerceIn(0f, 1f) * swap.value },
            // What comes in lies on top: over the bubbles as it grows, under them as it leaves.
            Modifier.align(Alignment.BottomCenter).zIndex(if (picked) 1f else 0f)
                .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = startAbove + GridOverStart)
                .graphicsLayer { growFromStart() }
                .graphicsLayer {
                    if (still) return@graphicsLayer
                    scaleX = .2f + .8f * swap.value
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(.5f + from.x.toPx() / size.width, 1f + (GridOverStart + from.y).toPx() / size.height)
                }
                // The grid may be narrower, from the left. The layers above keep the full width, so both still grow about Start's middle.
                .layout { measurable, constraints ->
                    val width = gridWidth(constraints.maxWidth, padding = 24.dp.roundToPx(), templates.size)
                    val grid = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, grid.height) { grid.place(0, 0) }
                }
                .then(if (open) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier),
        )
        if (!(picked && swapped)) Layout(
            content = {
                BubblePanel(
                    // The panel lies over the scrim, as on the board: a tap on it, between the bubbles, does nothing.
                    // Only while open: closing, the panel shrinks inside its unscaled bounds, and the screen behind takes taps again.
                    (if (open) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier).graphicsLayer {
                        alpha = panel.value.coerceIn(0f, 1f) * (1 - swap.value)
                        // Faded per drawing, not offscreen: an offscreen layer cuts the shadow off at the layer's edge.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        growFromStart()
                    },
                )
                shown.forEachIndexed { i, item ->
                    Bubble(
                        BubbleItem(item.icon, item.label, item.sub, item.filled, item.description) {
                            act { from = centres[i]; item.onClick() }
                        },
                        Modifier.graphicsLayer {
                            val p = bubbles[i].value
                            val s = swap.value
                            alpha = p.coerceIn(0f, 1f) * (1 - s)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            if (!still) {
                                // From Start's centre, and into the tapped bubble's as the grid comes, growing about the circle's centre.
                                translationX = (from.x - centres[i].x).toPx() * s - centres[i].x.toPx() * (1 - p)
                                translationY = (from.y - centres[i].y).toPx() * s - centres[i].y.toPx() * (1 - p)
                                scaleX = (.2f + .8f * p) * (1 - .8f * s)
                                scaleY = scaleX
                                transformOrigin = TransformOrigin(.5f, BubbleSize.toPx() / 2 / size.height)
                            }
                        },
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val bubblesPlaced = measurables.drop(1).map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val half = BubbleSize.roundToPx() / 2
            val startX = constraints.maxWidth / 2
            val startY = constraints.maxHeight - startAbove.roundToPx()
            // Each bubble by its circle's centre, as `.bub`'s −28 margins place it; its column centres the circle over a wider label.
            val spots = bubblesPlaced.mapIndexed { i, b ->
                IntOffset(startX + centres[i].x.roundToPx() - ((b.width - 2 * half) / 2f).roundToInt() - half, startY + centres[i].y.roundToPx() - half)
            }
            // The panel holds the bubbles and their labels with 12 dp all round, as SH-03-today and SH-03-inprog draw it.
            val pad = 12.dp.roundToPx()
            val left = spots.minOf { it.x } - pad
            val top = spots.minOf { it.y } - pad
            val right = spots.indices.maxOf { spots[it].x + bubblesPlaced[it].width } + pad
            val bottom = spots.indices.maxOf { spots[it].y + bubblesPlaced[it].height } + pad
            val panelPlaced = measurables[0].measure(Constraints.fixed(right - left, bottom - top))
            layout(constraints.maxWidth, constraints.maxHeight) {
                panelPlaced.place(left, top)
                bubblesPlaced.forEachIndexed { i, b -> b.place(spots[i]) }
            }
        }
    }
}
