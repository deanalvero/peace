package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DocumentException

internal class ZlibReader(private val input: ByteArray, start: Int) {
    private var bit = start * 8
    private var output = ByteArray(4096)
    private var size = 0
    private val end = (input.size - 4) * 8

    private fun malformed(): Nothing = throw DocumentException(bit / 8, "Invalid zlib stream")

    private fun read(count: Int): Int {
        if (bit + count > end) malformed()
        var value = 0
        repeat(count) {
            value = value or (((input[bit / 8].toInt() ushr (bit % 8)) and 1) shl it)
            bit++
        }
        return value
    }

    private fun append(value: Int) {
        if (size == output.size) {
            if (size == 4 * 1024 * 1024) throw DocumentException(bit / 8, "Inflated document exceeds 4 MiB")
            output = output.copyOf(size * 2)
        }
        output[size++] = value.toByte()
    }

    private inner class Table(lengths: IntArray) {
        private val counts = IntArray(16)
        private val symbols = IntArray(lengths.size)

        init {
            for (length in lengths) if (length != 0) counts[length]++
            var left = 1
            var next = 0
            for (length in 1..15) {
                left = left * 2 - counts[length]
                if (left < 0) malformed()
                for (n in lengths.indices) if (lengths[n] == length) symbols[next++] = n
            }
        }

        fun symbol(): Int {
            var code = 0
            var index = 0
            for (length in 1..15) {
                code = code * 2 + read(1)
                if (code < counts[length]) return symbols[index + code]
                index += counts[length]
                code -= counts[length]
            }
            malformed()
        }
    }

    private fun dynamic() {
        val literals = read(5) + 257
        val distances = read(5) + 1
        if (literals > 286 || distances > 32) malformed()
        val order = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)
        val lengths = IntArray(19)
        repeat(4 + read(4)) { lengths[order[it]] = read(3) }
        val codes = Table(lengths)
        val sizes = IntArray(literals + distances)
        var n = 0
        while (n < sizes.size) {
            val value = codes.symbol()
            val count = when (value) {
                16 -> read(2) + 3
                17 -> read(3) + 3
                18 -> read(7) + 11
                else -> 1
            }
            if (n + count > sizes.size || value == 16 && n == 0) malformed()
            val length = if (value == 16) sizes[n - 1] else if (value < 16) value else 0
            repeat(count) { sizes[n++] = length }
        }
        if (sizes[256] == 0) malformed()
        compressed(Table(sizes.copyOf(literals)), Table(sizes.copyOfRange(literals, sizes.size)))
    }

    private fun compressed(literals: Table, distances: Table) {
        while (true) {
            val code = literals.symbol()
            when {
                code < 256 -> append(code)
                code == 256 -> return
                code > 285 -> malformed()
                else -> {
                    val n = code - 257
                    val extra = (n / 4 - 1).coerceAtLeast(0)
                    val length = when {
                        n < 8 -> n + 3
                        n == 28 -> 258
                        else -> ((4 + n % 4) shl extra) + 3 + read(extra)
                    }
                    val d = distances.symbol()
                    if (d >= 30) malformed()
                    val bits = d / 2 - 1
                    val back = if (d < 4) d + 1 else ((2 + d % 2) shl bits) + 1 + read(bits)
                    if (back > size) malformed()
                    repeat(length) { append(output[size - back].toInt()) }
                }
            }
        }
    }

    fun inflate(): ByteArray {
        val method = read(8)
        val flags = read(8)
        if (method and 15 != 8 || method > 120 || flags and 32 != 0 || (method * 256 + flags) % 31 != 0) malformed()
        var blocks = 0
        val fixed by lazy {
            val lengths = IntArray(288) {
                when (it) {
                    in 0..143 -> 8
                    in 144..255 -> 9
                    in 256..279 -> 7
                    else -> 8
                }
            }
            Table(lengths) to Table(IntArray(32) { 5 })
        }
        do {
            if (++blocks > 8192) malformed()
            val last = read(1)
            when (read(2)) {
                0 -> {
                    bit = (bit + 7) and -8
                    val count = read(16)
                    if (count xor read(16) != 65535) malformed()
                    repeat(count) { append(read(8)) }
                }
                1 -> compressed(fixed.first, fixed.second)
                2 -> dynamic()
                else -> malformed()
            }
        } while (last == 0)
        if ((bit + 7) and -8 != end) malformed()
        var a = 1
        var b = 0
        for (i in 0 until size) {
            a = (a + (output[i].toInt() and 255)) % 65521
            b = (b + a) % 65521
        }
        var checksum = 0
        for (i in input.size - 4 until input.size) checksum = checksum * 256 + (input[i].toInt() and 255)
        if (checksum != (b shl 16 or a)) malformed()
        return output.copyOf(size)
    }
}
