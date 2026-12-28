package se.carlsmeister.strive.library

import se.carlsmeister.strive.data.Muscle

/** An ellipse on the figure's body, which is 60 wide and 120 tall. */
internal data class Oval(val x: Float, val y: Float, val rx: Float, val ry: Float)

/** Where a muscle shows on the front and the back of the body. */
internal data class Marks(val front: List<Oval> = emptyList(), val back: List<Oval> = emptyList())

/** The oval and its mirror on the body's other side. */
private fun pair(x: Float, y: Float, rx: Float, ry: Float) = listOf(Oval(x, y, rx, ry), Oval(60 - x, y, rx, ry))

private val shoulders = pair(12f, 30f, 5f, 5f)
private val forearms = pair(10.5f, 58f, 3.5f, 6.5f)

internal val Muscle.marks: Marks
    get() = when (this) {
        Muscle.Chest -> Marks(front = pair(23.5f, 35f, 7f, 6f))
        Muscle.Back -> Marks(back = listOf(Oval(30f, 31f, 10f, 5f)) + pair(22f, 47f, 6f, 13f))
        Muscle.Shoulders -> Marks(shoulders, shoulders)
        Muscle.Biceps -> Marks(front = pair(10.5f, 40f, 3.5f, 9f))
        Muscle.Triceps -> Marks(back = pair(10.5f, 42f, 3.5f, 9f))
        Muscle.Forearms -> Marks(forearms, forearms)
        Muscle.Quads -> Marks(front = pair(23.5f, 82f, 4.5f, 13f))
        Muscle.Hamstrings -> Marks(back = pair(23.5f, 85f, 4.5f, 10f))
        Muscle.Glutes -> Marks(back = pair(23.5f, 67f, 5.5f, 6f))
        Muscle.Calves -> Marks(back = pair(23.5f, 105f, 4f, 9f))
        Muscle.Core -> Marks(front = pair(22f, 54f, 4f, 10f))
        Muscle.FullBody -> (Muscle.entries - Muscle.FullBody).map { it.marks }
            .let { all -> Marks(all.flatMap { it.front }, all.flatMap { it.back }) }
    }
