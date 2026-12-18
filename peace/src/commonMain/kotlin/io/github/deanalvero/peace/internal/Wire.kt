package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DocumentException

internal enum class Op(val code: Int) {
    Header(0), Width(16), Paint(40), Rect(42), DrawText(43), Circle(46), Line(47),
    RoundRect(51), Sector(52), RoundedClip(54), Background(55), Oval(56), Padding(58),
    Click(59), Theme(63), ClickArea(64), RootBehavior(65), Height(67), FloatData(80),
    Custom(93), Bitmap(101), TextData(102), Description(103), Border(107), Clip(108),
    Nested(121), AnchoredText(133), Named(137), Color(138), IntData(140), BooleanData(143), LongData(148),
    Arc(152), CanvasOperations(173), Comment(185), Root(200), Content(201), Box(202),
    Row(203), Column(204), Canvas(205), CanvasContent(207), Text(208), Host(209),
    HostNamed(210), Visibility(211), SetInt(212), SetText(213), End(214), HostMetadata(216),
    Offset(221), SetFloat(222), ZIndex(223), Graphics(224), Scroll(226), WidthIn(231),
    HeightIn(232), Image(234), RunActions(236), AlignBy(237), CoreText(239), Flow(240), TextStyle(242),
    Constraints(243), Semantics(250),
    Animation(14), ClipPath(38), ClipRect(39), DrawBitmap(44), DrawBitmapInt(66),
    FloatExpression(81), PathData(123), DrawPath(124), DrawTweenPath(125), Scale(126),
    Translate(127), Skew(128), Rotate(129), Save(130), Restore(131), ColorExpression(134),
    TextFromFloat(135), TextMerge(136), IntegerExpression(144), IdList(146), FloatList(147),
    DrawBitmapScaled(149), ComponentValue(150), TextLookup(151), TextLookupInt(153),
    TextLength(156), TouchExpression(157), PathTween(158), PathCreate(159), PathAppend(160),
    ImageAttribute(171), Subtext(182), SetIntExpression(218), TouchDown(219), TouchUp(220),
    TouchCancel(225), SetFloatExpression(227), PathClipModifier(109),
    MultiClick(83), Ripple(229), ColorAttribute(180), TextTransform(199),
    Binary(41), MapVariable(122), State(217), FitBox(176), CollapsibleRow(230),
    CollapsibleColumn(233), Priority(235), Marquee(228), TextInput(60);

    companion object {
        val byCode = entries.associateBy(Op::code)
    }
}

internal class Wire(private val bytes: ByteArray) {
    var position = 0
        private set

    val exhausted get() = position == bytes.size
    private var operations = 0

    init {
        if (bytes.size > 4 * 1024 * 1024) fail("Document exceeds 4 MiB")
    }

    fun fail(reason: String): Nothing = throw DocumentException(position, reason)

    fun byte(): Int {
        if (exhausted) fail("Unexpected end of document")
        return bytes[position++].toInt() and 255
    }

    fun op(): Op {
        if (++operations > 20_000) fail("Too many operations")
        val code = byte()
        return Op.byCode[code] ?: throw DocumentException(position - 1, "Unsupported opcode $code")
    }

    fun short(): Int = (byte() shl 8) or byte()
    fun int(): Int = (short() shl 16) or short()
    fun long(): Long = (int().toLong() shl 32) or (int().toLong() and 0xffffffffL)
    val systemIds = mutableSetOf<Int>()

    fun observe(value: Scalar): Scalar {
        value.variable?.takeIf { it in 1..35 }?.let(systemIds::add)
        return value
    }

    fun scalar(): Scalar = observe(Scalar(int()))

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

    fun text(limit: Int = 4_000): String {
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

    fun header(): Header {
        if (op() != Op.Header) fail("Expected a Remote Compose header")
        val major = int()
        val minor = int()
        val patch = int()
        val properties = major == 0x048c0001
        if ((!properties && major != 1) || minor !in 0..2 || patch < 0) {
            fail("Unsupported header or document version")
        }
        val api = 6 + minor
        if (!properties) {
            val width = int()
            val height = int()
            long()
            return Header(api, width, height, 0, 0, null)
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
        if (number(31) != 0) fail("Compressed documents are unsupported")
        val density = number(27)
        if (density !in 0..2) fail("Unknown density behavior $density")
        return Header(api, number(5, 256), number(6, 256), number(14), density, fields[9] as? String)
    }
}
