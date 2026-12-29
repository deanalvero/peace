package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DocumentException
import io.github.deanalvero.peace.core.Protocol

internal const val PlayerApiLevel = Protocol.ApiLevel
internal const val PlayerProfile = Protocol.AndroidX
internal const val IndirectId = 1 shl 30

internal typealias Op = io.github.deanalvero.peace.core.Op

internal class Wire(private var bytes: ByteArray) {
    var position = 0
        private set

    val exhausted get() = position == bytes.size
    val counts = mutableMapOf<Int, Int>()
    private var operations = 0

    init {
        if (bytes.size > Protocol.MaxBytes) fail("Document exceeds 4 MiB")
    }

    fun fail(reason: String): Nothing = throw DocumentException(position, reason)

    fun byte(): Int {
        if (exhausted) fail("Unexpected end of document")
        return bytes[position++].toInt() and 255
    }

    fun op(): Op {
        if (++operations > Protocol.MaxOperations) fail("Too many operations")
        val code = byte()
        counts[code] = (counts[code] ?: 0) + 1
        return Op.byCode[code] ?: throw DocumentException(position - 1, "Unsupported opcode $code")
    }

    fun short(): Int = (byte() shl 8) or byte()
    fun int(): Int = (short() shl 16) or short()
    fun long(): Long = (int().toLong() shl 32) or (int().toLong() and 0xffffffffL)
    val systemIds = mutableSetOf<Int>()

    fun observe(value: Scalar): Scalar {
        value.variable?.takeIf { it in 1..Protocol.SystemIds }?.let(systemIds::add)
        return value
    }

    private var remap = mutableMapOf<Int, Int>()
    private var expanding = false
    private var fresh = 0x1fffff
    private var expandedBytes = 0

    fun resolve(value: Int): Int = remap[value] ?: value

    fun id(): Int = resolve(int())

    fun paintId(): Int {
        val raw = int()
        val target = resolve(raw and 0xffff)
        return target or (raw and IndirectId)
    }

    fun declare() = declaration(int())

    fun declaration(value: Int): Int {
        return if (expanding && value > 35) remap.getOrPut(value) { fresh-- } else value
    }

    fun scalar(): Scalar {
        val raw = Scalar(int())
        val mapped = raw.variable?.let(remap::get)
        return observe(if (mapped == null) raw else Scalar.reference(mapped))
    }

    fun skip(length: Int) {
        if (length !in 0..bytes.size - position) fail("Invalid skip length")
        position += length
    }

    fun <T> expand(body: ByteArray, arguments: Map<Int, Int>, read: () -> T): T {
        expandedBytes += body.size
        if (expandedBytes > Protocol.MaxExpansionBytes) fail("Expansion limit exceeded")
        val outer = bytes
        val cursor = position
        val previous = remap
        val nested = expanding
        remap = arguments.toMutableMap()
        expanding = true
        bytes = body
        position = 0
        return try {
            read().also { if (!exhausted) fail("Unexpected end inside macro") }
        } finally {
            position = cursor
            bytes = outer
            remap = previous
            expanding = nested
        }
    }

    fun buffer(limit: Int): ByteArray {
        val length = count(int(), limit)
        if (length > bytes.size - position) fail("Truncated binary payload")
        val start = position
        position += length
        return bytes.copyOfRange(start, position)
    }

    fun scalars(count: Int): List<Scalar> = List(count) { scalar() }

    fun boolean(): Boolean = when (byte()) {
        0 -> false
        1 -> true
        else -> fail("Invalid boolean")
    }

    fun count(value: Int, limit: Int): Int {
        if (value !in 0..limit) fail("Invalid count $value (maximum $limit)")
        return value
    }

    fun text(limit: Int = Protocol.MaxTextBytes): String {
        val length = count(int(), limit)
        if (length > bytes.size - position) fail("Truncated string")
        val start = position
        position += length
        return try {
            bytes.decodeToString(start, position, throwOnInvalidSequence = true)
        } catch (_: Exception) {
            throw DocumentException(start, "Malformed UTF-8")
        }
    }

    private fun dimension(value: Int): Int {
        if (value !in 0..Protocol.MaxDimension) fail("Invalid document dimension")
        return value
    }

    fun header(): Header {
        if (op() != Op.Header) fail("Expected a Remote Compose header")
        val major = int()
        val minor = int()
        val patch = int()
        val properties = major == Protocol.HeaderMagic
        if ((!properties && major != 1) || minor !in 0..2 || patch < 0) {
            fail("Unsupported header or document version")
        }
        val api = 6 + minor
        if (!properties) {
            val width = dimension(int())
            val height = dimension(int())
            return Header(api, width, height, 0, 0, null, capabilities = long())
        }
        if (api < 7) fail("Property header requires API 7 or later")
        val fields = mutableMapOf<Int, Any>()
        repeat(count(int(), 1_000)) {
            val tag = short()
            val length = short()
            val start = position
            val value: Any = when (tag ushr 10) {
                0 -> int()
                1 -> scalar()
                2 -> long()
                3 -> text()
                else -> fail("Unknown header property type")
            }
            if (position - start != length) fail("Invalid header property length")
            fields[tag and 63] = value
        }
        fun number(key: Int, default: Int = 0): Int {
            val value = fields[key] ?: return default
            return value as? Int ?: fail("Expected integer property $key")
        }
        when (number(31)) {
            0 -> Unit
            1 -> {
                if (bytes.getOrNull(position)?.toInt() == 0x77) position++
                bytes = ZlibReader(bytes, position).inflate()
                position = 0
            }
            else -> fail("Unknown compression method")
        }
        val density = number(27)
        if (density !in 0..2) fail("Unknown density behavior $density")
        return Header(
            api, dimension(number(5, 256)), dimension(number(6, 256)),
            number(14), density, fields[9] as? String, fields
        )
    }
}
