package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun planet() = peaceCanvasDocument("A rotating ocean planet and a small moon") {
    val turn = 60
    val sea = 61
    val globe = 62
    val moon = 63
    expression(turn, ref(30), 0.5f.f, math(3))
    val w = 96
    val h = 48
    val texture = IntArray(w * h) { pixel ->
        val longitude = 2 * PI * (pixel % w) / w
        val latitude = PI * ((pixel / w).toDouble() / h - 0.5)
        val height = cos(3 * longitude + 4 * latitude) + sin(5 * longitude - 2 * latitude) +
            0.7 * cos(9 * latitude + 2 * longitude)
        when {
            cos(latitude) < 0.4 -> 0xffe0f5e7
            height > 1.2 -> 0xff398d71
            height > 0.6 -> 0xff95d492
            height > 0.4 -> 0xfff3d294
            height > 0.2 -> 0xff58bcbc
            else -> 0xff3566a3
        }.toInt()
    }
    op(Op.Bitmap, sea, (3 shl 16) or w, h, texture.size * 4, *texture)
    op(Op.Surface3D, globe, 2, 0, 3, 0.76f.f, 33.f, 17.f, 0, 0, 0)
    op(Op.Primitive, moon, 0, 16.f, 0, 1, 4, 0.14f.f, 1.03f.f, 0.47f.f, 0.f)
    op(Op.Camera, 1, 6, (-1.387f).f, 1.387f.f, (-1).f, 1.f, 0.f, 10.f,
        9, 0.f, 0.f, 4.f, 0.f, 0.f, 0.f, 0.f, 1.f, 0.f
    )
    paper(0xff111f38)
    color(0xff92b0c6)
    repeat(34) { i -> circle((i * 73 + 34) % 344, (i * 151 + 27) % 248, 1) }
    color(0xffffecd0)
    op(Op.Draw3D, moon, 0)
    op(Op.Matrix3D, 3, 4, (-0.4f).f, 0.f, 0.f, 1.f)
    op(Op.Matrix3D, 3, 4, ref(turn), 0.f, 1.f, 0.f)
    op(Op.Texture, sea)
    op(Op.Draw3D, globe, 0)
}
