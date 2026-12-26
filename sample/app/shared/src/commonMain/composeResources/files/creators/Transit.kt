package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal const val modeKey = 7


internal fun transit() = peaceCanvasDocument("Pixel travel sign. Pick a train, ferry or bus.") {
    val modes = listOf("TRAIN", "FERRY", "BUS")
    val labels = 0x200040
    val pictures = 0x200041
    val selected = 70
    val picture = 71
    val title = 72
    val letters = 73
    op(Op.PropertyBundle, 0, 64, -1, 1, modeKey, 0)
    op(Op.PropertyLookup, 0, selected, -1, modeKey, 0)
    op(Op.PropertyListener)
    short(0)
    word(2)
    word(-1)
    word(modeKey)
    haptic(1)
    end()
    bind(selected, 4, "mode")
    strings(labels, modes)
    op(Op.TextLookupInt, title, labels, selected)
    bind(title, 0, "vehicle")

    fun sprite(id: Int, rows: List<String>) {
        val palette = listOf(0, ink, amber, cream, 0xff489384.toInt())
        val pixels = rows.flatMap { row -> row.map { palette[it.digitToInt()] } }
        op(Op.Bitmap, id, (3 shl 16) or rows.first().length, rows.size, pixels.size * 4, *pixels.toIntArray())
    }
    sprite(80, listOf(
        "000011110000", "001122221100", "012222222210", "013331133310",
        "013331133310", "014444444410", "014334433410", "011111111110",
        "000110011000", "001111111100", "011000000110", "000000000000"
    ))
    sprite(81, listOf(
        "000001000000", "000001220000", "000111111000", "000134431000",
        "001111111100", "001343343100", "111111111111", "012222222210",
        "001111111100", "044404440444", "440444044404", "000000000000"
    ))
    sprite(82, listOf(
        "000000000000", "001111111100", "012233332210", "011111111110",
        "013333333310", "013333333310", "012222222210", "013322223310",
        "011111111110", "001100001100", "001100001100", "000000000000"
    ))
    op(Op.IdList, pictures, 3, 80, 81, 82)
    op(Op.IdLookup, picture, pictures, ref(selected))

    val glyphs = mapOf(
        'A' to listOf(14, 17, 17, 31, 17, 17, 17),
        'B' to listOf(30, 17, 17, 30, 17, 17, 30),
        'E' to listOf(31, 16, 16, 30, 16, 16, 31),
        'F' to listOf(31, 16, 16, 30, 16, 16, 16),
        'I' to listOf(31, 4, 4, 4, 4, 4, 31),
        'N' to listOf(17, 25, 25, 21, 19, 19, 17),
        'R' to listOf(30, 17, 17, 30, 20, 18, 17),
        'S' to listOf(15, 16, 16, 14, 1, 1, 30),
        'T' to listOf(31, 4, 4, 4, 4, 4, 4),
        'U' to listOf(17, 17, 17, 17, 17, 17, 14),
        'Y' to listOf(17, 17, 10, 4, 4, 4, 4)
    )
    glyphs.values.forEachIndexed { index, bits ->
        val rows = bits.flatMap { mask ->
            val expanded = mask.toString(2).padStart(5, '0').map { it.toString().repeat(4) }.joinToString("")
            List(4) { expanded }
        }
        sprite(90 + index, rows)
    }
    op(Op.BitmapFont, letters)
    short(0)
    short(glyphs.size)
    glyphs.keys.forEachIndexed { index, char ->
        data(char.toString().encodeToByteArray())
        word(90 + index)
        for (v in listOf(0, 0, 4, 0, 20, 28)) short(v)
    }

    paper(0xffd2ece0)
    op(Op.Paint, 1, 10)
    op(Op.DrawBitmapScaled, picture, 0.f, 0.f, 12.f, 12.f, 118.f, 16.f, 226.f, 124.f, 0x106, 1.f, title)
    op(Op.AnchorBitmapText, title, letters, 0.f, (-1).f, 172.f, 148.f, 0.f, 0.f)
    modes.forEachIndexed { i, name ->
        val left = 18 + 105 * i
        color(0xff153d39)
        pill(left, 186, 98, 44)
        font(14, cream, 3)
        drawText(text(name), left + 49, 213, centered = true)
        area(i, name, left, 184, 98, 48)
    }
}
