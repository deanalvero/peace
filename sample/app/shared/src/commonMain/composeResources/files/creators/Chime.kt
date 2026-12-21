package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemotePlayerState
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

internal class ChimeHost(private val player: RemotePlayerState) : RemotePlayerHost {
    override fun sound(id: Int, data: ByteArray, left: Float, right: Float, rate: Float, parameters: List<Float>) {
        val hz = parameters.singleOrNull()?.toInt() ?: return
        val channel = when {
            left > right -> "left"
            right > left -> "right"
            else -> "centre"
        }
        player.stringState("request").value = "$hz Hz   /   $channel   /   ${data.size} B"
    }
}

private val notes = listOf("C" to 262, "E" to 330, "G" to 392)

fun noteDescription(soundId: Int, bytes: Int): String? {
    val index = soundId - 60
    val frequency = notes.getOrNull(index)?.second ?: return null
    val channel = listOf("left", "centre", "right")[index]
    return "$frequency Hz   /   $channel   /   $bytes B"
}

internal fun chime() = document("Inspect three station chime requests without playing audio", layout = true) {
    val readout = text("Choose a note")
    val prompt = text("STATION CHIME")
    val title = text("STATION CHIME")
    val pressed = text("KEY DOWN")
    val inspect = text("inspectNote")
    bind(readout, 0, "request")
    bind(title, 0, "key")
    notes.forEachIndexed { index, (_, frequency) ->
        val id = 60 + index
        op(Rc.IntData, 80 + index, id)
        op(Rc.Sound, id)
        data(tone(frequency))
        op(Rc.SoundExpression, id, (1 - index * 0.5f).f, (index * 0.5f).f, 1.f, 1, frequency.f)
    }
    root {
        container(Rc.Column, vertical = 6, modifiers = {
            fill()
            height(248)
            background(0xff173340.toInt())
            padding(20, 16)
        }) {
            label(title, 13, 700, mint, 3)
            container(Rc.Row, gap = 10) {
                op(Rc.Reference, 70)
                op(Rc.TouchDown)
                op(Rc.SetText, title, pressed)
                end()
                for (event in listOf(Rc.TouchUp, Rc.TouchCancel)) {
                    op(event)
                    op(Rc.SetText, title, prompt)
                    end()
                }
                end()
                notes.forEachIndexed { index, (name, frequency) ->
                    container(Rc.Column, gap = 10, modifiers = {
                        width(84)
                        height(126)
                        corners(14)
                        background(if (index == 1) amber else cream)
                        op(Rc.Include, 70)
                        op(Rc.Ripple)
                        click(text("Inspect $name at $frequency hertz")) {
                            op(Rc.PlaySound, 60 + index)
                            op(Rc.HostNamed, inspect, 1, 80 + index)
                        }
                    }) {
                        label(text(name), 28, 700, ink)
                        label(text("$frequency Hz"), 13, 500, ink, 3)
                    }
                }
            }
            label(readout, 14, 600, cream, 3)
        }
    }
}
