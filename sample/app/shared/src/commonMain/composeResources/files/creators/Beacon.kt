package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemoteSensor
import io.github.deanalvero.peace.RemoteShader

private const val glow = "uniform float radius; half4 main(float2 p) { return half4(1, 0.8, 0.35, 1) * max(0., 1. - length(p - float2(172, 85)) / radius); }"

internal class BeaconHost : RemotePlayerHost {
    override val trustedContent = true
    var lux by mutableFloatStateOf(100f)

    override fun sensor(sensor: RemoteSensor): Float? = if (sensor == RemoteSensor.Light) lux else null

    override fun shader(shader: RemoteShader): Brush? {
        if (shader.source != glow) return null
        val radius = shader.floats["radius"]?.singleOrNull() ?: return null
        return Brush.radialGradient(
            listOf(Color(0xffffcc59), Color(0x00ffcc59)),
            center = Offset(172f, 85f),
            radius = radius.coerceIn(1f, 110f),
        )
    }
}

internal fun beacon() = document("Harbour beacon with three simulated ambient light levels") {
    val light = 26
    val day = 60
    val radius = 61
    val sky = 62
    val shader = 63
    expression(day, ref(light), 500.f, math(4), 1.f, 0.f, math(27))
    expression(radius, 110.f, 100.f, ref(day), math(3), math(2))
    op(Rc.ColorExpression, sky, 0, 0xff112139.toInt(), 0xff609caf.toInt(), ref(day))
    op(Rc.Shader, shader, text(glow), 1)
    data("radius".encodeToByteArray())
    word(1)
    word(ref(radius))
    number(64, light, " lux")
    bind(64, 0, "reading")

    op(Rc.Paint, 2, 19, sky)
    rect(0, 0, 344, 248)
    op(Rc.Paint, 2, 9, shader)
    circle(172, 85, 110)
    op(Rc.Paint, 2, 9, 0)
    color(0xff12323e)
    rect(0, 152, 344, 248)
    oval(87, 140, 257, 173)
    rect(151, 66, 193, 101)
    pill(147, 64, 50, 6)
    color(0xffffd685)
    rect(156, 73, 188, 96)
    color(0xfff5f1de)
    rect(151, 101, 193, 147)
    color(0xffdd623e)
    rect(151, 115, 193, 130)
    op(Rc.Sector, 153.f, 46.f, 191.f, 84.f, 180.f, 180.f)
    font(13, cream, 3)
    drawText(text("HARBOUR"), 18, 27)
    op(Rc.AnchoredText, 64, 326.f, 27.f, 1.f, Float.NaN.toBits(), 0)
    for ((i, value) in listOf(5, 100, 500).withIndex()) {
        val x = 18 + i * 105
        color(0xffd2ece0)
        pill(x, 186, 98, 44)
        font(14, ink)
        drawText(text("$value lux"), x + 49, 213, centered = true)
        area(value, "Simulate $value lux", x, 184, 98, 48)
    }
}
