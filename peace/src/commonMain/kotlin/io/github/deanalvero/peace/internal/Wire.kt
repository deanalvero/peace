package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DocumentException

internal const val PlayerApiLevel = 8
internal const val PlayerProfile = 0x200
internal const val IndirectId = 1 shl 30

internal enum class Op(val code: Int) {
    Header(0), Width(16), Paint(40), Rect(42), DrawText(43), Circle(46), Line(47),
    RoundRect(51), Sector(52), RoundedClip(54), Background(55), Oval(56), CircleText(57), Padding(58),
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
    CollapsibleColumn(233), Priority(235), Marquee(228), TextInput(60),
    Component(2), BitmapText(48), BitmapPath(49), PathText(53), DrawContent(139),
    PlaySound(141), Reference(142), DataMap(145), MapLookup(154), MeasureText(155),
    Particles(161), ParticleLoop(163), Impulse(164), Process(165), Call(166), BitmapFont(167),
    Function(168), Sound(169), TextAttribute(170), TimeAttribute(172), ContentDrawing(174),
    CombinePath(175), Haptic(177), Conditional(178), Debug(179), MatrixPath(181),
    MeasureBitmapText(183), AnchorBitmapText(184), MatrixData(186), MatrixExpression(187),
    MatrixVector(188), Font(189), Offscreen(190), Wake(191), IdLookup(192), PathExpression(193),
    ThemeColor(196), DynamicList(197), ListUpdate(198), SoundExpression(206), Loop(215),
    Compute(238), Skip(241), ForEach(244), Include(245), Define(246), Expand(247), Argument(248), Block(249),
    Shader(45), PropertyBundle(95), PropertyLookup(96), PropertyListener(98), EventHandler(100),
    AddMesh(104), DrawMesh(105), MatrixMesh(106),
    Mesh3D(110), Camera(111), Matrix3D(112), Draw3D(113), Paint3D(114), Lights(115),
    VectorExpression(116), Surface3D(117), Texture(118), Primitive(120), ParticleCompare(194);

    companion object {
        val byCode = entries.associateBy(Op::code)
    }
}

internal class Wire(private var bytes: ByteArray) {
    var position = 0
        private set

    val exhausted get() = position == bytes.size
    val counts = mutableMapOf<Int, Int>()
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
        counts[code] = (counts[code] ?: 0) + 1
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
        if (expandedBytes > 8 * 1024 * 1024) fail("Expansion limit exceeded")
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
        return Header(api, number(5, 256), number(6, 256), number(14), density, fields[9] as? String, fields)
    }
}
