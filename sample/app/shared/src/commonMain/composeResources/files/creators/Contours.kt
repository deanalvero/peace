package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.geometry.Offset
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.StateUpdater

internal class ContourHost(private val player: RemotePlayerState) : RemotePlayerHost {
    override val observeTransforms = true

    fun adjust(zoom: Float, rotation: Float) {
        player.edit {
            val scale = floatState("scale")
            val heading = floatState("heading")
            scale.value = (scale.value * zoom).coerceIn(0.6f, 3f)
            heading.value = (heading.value + rotation) % 360f
        }
    }

    override fun transform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float, state: StateUpdater) {
        adjust(zoom, rotation)
    }

    fun control(id: Int) {
        when (id) {
            1 -> adjust(0.8f, 0f)
            2 -> adjust(1.25f, 0f)
            3 -> adjust(1f, 30f)
        }
    }
}

internal fun contours() = document("Zoom and rotate a contour map of a small island") {
    val scale = 60
    val angle = 61
    val island = 62
    val rings = 0x200040
    val ring = 63
    op(Rc.FloatData, scale, 1.f)
    op(Rc.FloatData, angle, 0.f)
    bind(scale, 1, "scale")
    bind(angle, 1, "heading")
    op(Rc.PathExpression, island, 9, 0.f, 6.2831855f.f, 96.f,
        15, math(70), 3.f, math(3), math(18), 12.f, math(3), 76.f, math(1),
        math(70), 5.f, math(3), math(19), 9.f, math(3), math(1),
        2, 0.f, 0.f,
    )
    op(Rc.FloatList, rings, 5, 1.f, 0.8f.f, 0.6f.f, 0.4f.f, 0.2f.f)

    paper(0xffb9e2e7)
    color(0xff9bd1d7)
    for (x in 12..344 step 32) rect(x, 0, x + 1, 248)
    for (y in 12..248 step 32) rect(0, y, 344, y + 1)
    op(Rc.Save)
    op(Rc.Translate, 135.f, 124.f)
    op(Rc.Rotate, ref(angle), 0.f, 0.f)
    op(Rc.Scale, ref(scale), ref(scale), 0.f, 0.f)
    op(Rc.Scale, 1.22f.f, 1.f, 0.f, 0.f)
    color(0xfff6e4ac)
    op(Rc.DrawPath, island)
    color(0xff387962)
    stroke(2)
    op(Rc.ForEach, rings, ring)
    op(Rc.Save)
    op(Rc.Scale, ref(ring), ref(ring), 0.f, 0.f)
    op(Rc.DrawPath, island)
    op(Rc.Restore)
    end()
    solid()
    color(0xffcf572f)
    circle(0, 0, 6)
    op(Rc.Restore)
    for ((index, label) in listOf("Out", "In", "Turn").withIndex()) {
        val top = 41 + 60 * index
        color(0xff153d39)
        pill(262, top, 66, 46)
        font(14, cream)
        drawText(text(label), 295, top + 28, centered = true)
        area(index + 1, label, 262, top - 1, 66, 48)
    }
}
