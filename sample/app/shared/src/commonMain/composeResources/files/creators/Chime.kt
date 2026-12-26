package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import kotlin.math.PI
import kotlin.math.sin

private fun tone(frequency: Int): ByteArray {
    val rate = 8000
    val samples = rate / 4
    val wav = ByteArray(44 + samples)
    fun put(offset: Int, value: Int, size: Int = 4) {
        repeat(size) { wav[offset + it] = (value ushr (8 * it)).toByte() }
    }
    "RIFF".encodeToByteArray().copyInto(wav)
    put(4, wav.size - 8)
    "WAVEfmt ".encodeToByteArray().copyInto(wav, 8)
    put(16, 16)
    put(20, 1, 2)
    put(22, 1, 2)
    put(24, rate)
    put(28, rate)
    put(32, 1, 2)
    put(34, 8, 2)
    "data".encodeToByteArray().copyInto(wav, 36)
    put(40, samples)
    repeat(samples) { i ->
        val envelope = 1.0 - i.toDouble() / samples
        val wave = sin(2 * PI * frequency * i / rate)
        wav[44 + i] = (128 + 90 * wave * envelope).toInt().toByte()
    }
    return wav
}


private val notes = listOf("C" to 262, "E" to 330, "G" to 392)

fun noteDescription(soundId: Int, bytes: Int): String? {
    val index = soundId - 60
    val frequency = notes.getOrNull(index)?.second ?: return null
    val channel = listOf("left", "centre", "right")[index]
    return "$frequency Hz   /   $channel   /   $bytes B"
}

internal fun chime() = peaceLayoutDocument("Inspect three station chime requests without playing audio") {
    val readout = text("Choose a note")
    val prompt = text("STATION CHIME")
    val title = text("STATION CHIME")
    val pressed = text("KEY DOWN")
    val inspect = text("inspectNote")
    bind(readout, 0, "request")
    bind(title, 0, "key")
    notes.forEachIndexed { index, (_, frequency) ->
        val id = 60 + index
        op(Op.IntData, 80 + index, id)
        op(Op.Sound, id)
        data(tone(frequency))
        op(Op.SoundExpression, id, (1 - index * 0.5f).f, (index * 0.5f).f, 1.f, 1, frequency.f)
    }
    root {
        Column(vertical = 6, modifiers = {
            fill()
            height(248)
            background(0xff173340.toInt())
            padding(20, 16)
        }) {
            Text(title, 13, 700, mint, 3)
            Row(gap = 10) {
                op(Op.Reference, 70)
                op(Op.TouchDown)
                setText(title, pressed)
                end()
                for (event in listOf(Op.TouchUp, Op.TouchCancel)) {
                    op(event)
                    setText(title, prompt)
                    end()
                }
                end()
                notes.forEachIndexed { index, (name, frequency) ->
                    Column(gap = 10, modifiers = {
                        width(84)
                        height(126)
                        corners(14)
                        background(if (index == 1) amber else cream)
                        op(Op.Include, 70)
                        ripple()
                        click(text("Inspect $name at $frequency hertz")) {
                            op(Op.PlaySound, 60 + index)
                            op(Op.HostNamed, inspect, 1, 80 + index)
                        }
                    }) {
                        Text(name, 28, 700, ink)
                        Text("$frequency Hz", 13, 500, ink, 3)
                    }
                }
            }
            Text(readout, 14, 600, cream, 3)
        }
    }
}
