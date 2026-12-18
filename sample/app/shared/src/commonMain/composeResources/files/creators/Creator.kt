package io.github.deanalvero.peace.demoapp

internal fun document(
    description: String,
    layout: Boolean = false,
    width: Int = 344,
    height: Int = 248,
    create: Creator.() -> Unit,
): ByteArray = Creator().apply {
    op(Rc.Header, 0x048c0001, 1, 0, 4)
    property(5, width)
    property(6, height)
    property(14, if (layout) 0x201 else 0x203)
    property(27, if (layout) 2 else 0)
    if (!layout) op(Rc.RootBehavior, 0, 34, 2, 6)
    op(Rc.Description, text(description))
    create()
}.bytes()

internal val Number.f get() = toFloat().toBits()
internal fun ref(id: Int) = 0xff800000.toInt() or id
internal fun math(code: Int) = ref(0x310000 + code)
internal val ink = 0xff153d39.toInt()
internal val cream = 0xfff5f1de.toInt()
internal val amber = 0xfffcaa4d.toInt()
internal val mint = 0xffd2ece0.toInt()

internal class Creator {
    private var buffer = ByteArray(512)
    private var length = 0
    private var nextText = 0x100100
    private var nextNode = 1000

    fun bytes() = buffer.copyOf(length)

    private fun reserve(count: Int) {
        if (length + count > buffer.size) buffer = buffer.copyOf((length + count) * 2)
    }

    fun byte(value: Int) {
        reserve(1)
        buffer[length++] = value.toByte()
    }

    fun short(value: Int) {
        byte(value ushr 8)
        byte(value)
    }

    fun word(value: Int) {
        short(value ushr 16)
        short(value)
    }

    fun property(tag: Int, value: Int) {
        short(tag)
        short(4)
        word(value)
    }

    fun op(code: Int, vararg values: Int) {
        byte(code)
        values.forEach(::word)
    }

    fun data(bytes: ByteArray) {
        word(bytes.size)
        reserve(bytes.size)
        bytes.copyInto(buffer, length)
        length += bytes.size
    }

    fun text(value: String, id: Int = nextText++): Int {
        op(Rc.TextData, id)
        data(value.encodeToByteArray())
        return id
    }

    fun bind(id: Int, type: Int, name: String) {
        op(Rc.Named, id, type)
        data("USER:$name".encodeToByteArray())
    }

    fun transformPoint(matrix: Int, x: Int, y: Int, outX: Int, outY: Int) {
        op(Rc.MatrixVector)
        short(0)
        word(matrix)
        word(2)
        word(outX)
        word(outY)
        word(2)
        word(x.f)
        word(y.f)
    }

    fun loop(index: Int, from: Int, until: Int, block: Creator.() -> Unit) {
        op(Rc.Loop, index, from.f, 1.f, until.f)
        block()
        end()
    }

    fun whenLessThan(a: Int, b: Int, block: Creator.() -> Unit) {
        op(Rc.Conditional)
        byte(2)
        word(a)
        word(b)
        block()
        end()
    }

    fun function(id: Int, vararg parameters: Int, block: Creator.() -> Unit) {
        op(Rc.Function, id, parameters.size, *parameters)
        block()
        end()
    }

    fun call(id: Int, vararg inputs: Int) = op(Rc.Call, id, inputs.size, *inputs)

    fun expression(id: Int, vararg tokens: Int) = op(Rc.FloatExpression, id, tokens.size, *tokens)

    fun number(id: Int, source: Int, suffix: String) {
        op(Rc.TextFromFloat, id + 1, ref(source), 5 shl 16, 5)
        op(Rc.TextMerge, id, id + 1, text(suffix))
    }

    fun color(argb: Long) = op(Rc.Paint, 2, 4, argb.toInt())
    fun rect(x: Int, y: Int, right: Int, bottom: Int) = op(Rc.Rect, x.f, y.f, right.f, bottom.f)
    fun circle(x: Int, y: Int, radius: Int) = op(Rc.Circle, x.f, y.f, radius.f)
    fun oval(x: Int, y: Int, right: Int, bottom: Int) = op(Rc.Oval, x.f, y.f, right.f, bottom.f)

    fun pill(x: Int, y: Int, w: Int, h: Int) =
        op(Rc.RoundRect, x.f, y.f, (x + w).f, (y + h).f, (h / 2f).f, (h / 2f).f)

    fun paper(argb: Long) {
        color(argb)
        rect(0, 0, 344, 248)
    }

    fun font(size: Int, color: Int, family: Int = 1, weight: Int = 600) =
        op(Rc.Paint, 6, 4, color, 1, size.f, (weight shl 16) or 16, family)

    fun drawText(id: Int, x: Int, y: Int, centered: Boolean = false) =
        op(Rc.AnchoredText, id, x.f, y.f, if (centered) 0.f else (-1).f, Float.NaN.toBits(), 0)

    fun bitmap(id: Int, x: Int = 0, y: Int = 0, w: Int = 344, h: Int = 248) =
        op(Rc.DrawBitmap, id, x.f, y.f, (x + w).f, (y + h).f, 0)

    fun end() = byte(214)
    fun root(content: Creator.() -> Unit) {
        op(Rc.Root, 1)
        content()
        end()
    }

    fun container(
        kind: Int,
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Int = 0,
        state: Int = 0,
        animation: Int = -1,
        modifiers: Creator.() -> Unit = {},
        content: Creator.() -> Unit,
    ) {
        op(kind, nextNode++, animation, horizontal, vertical)
        if (kind in listOf(Rc.Row, Rc.Column, Rc.CollapsibleRow, Rc.CollapsibleColumn)) word(gap.f)
        if (kind == Rc.State) word(state)
        modifiers()
        op(Rc.Content, nextNode++)
        content()
        end()
        end()
    }

    fun width(size: Int) = op(Rc.Width, 6, size.f)
    fun height(size: Int) = op(Rc.Height, 6, size.f)
    fun fill() = op(Rc.Width, 1, 1.f)
    fun corners(radius: Int) = op(Rc.RoundedClip, radius.f, radius.f, radius.f, radius.f)
    fun padding(x: Int, y: Int) = op(Rc.Padding, x.f, y.f, x.f, y.f)

    fun background(color: Int) {
        fun channel(shift: Int) = (((color ushr shift) and 255) / 255f).f
        op(Rc.Background, 0, 0, 0, 0, channel(16), channel(8), channel(0), channel(24), 0)
    }

    fun click(description: Int, actions: Creator.() -> Unit) {
        op(Rc.Semantics, description)
        byte(0)
        word(0)
        word(0)
        byte(2)
        byte(1)
        byte(1)
        op(Rc.Click)
        actions()
        end()
    }

    fun label(id: Int, size: Int, weight: Int, color: Int, family: Int = 1) {
        op(Rc.Text, nextNode++, -1, id, color, size.f, 0, weight.f, family, 1, 3, 1)
        end()
    }
}

internal object Rc {
    const val Header = 0
    const val Animation = 14
    const val Width = 16
    const val ClipRect = 39
    const val Paint = 40
    const val Binary = 41
    const val Rect = 42
    const val DrawBitmap = 44
    const val Circle = 46
    const val RoundRect = 51
    const val RoundedClip = 54
    const val Background = 55
    const val Oval = 56
    const val Padding = 58
    const val Click = 59
    const val RootBehavior = 65
    const val Height = 67
    const val FloatData = 80
    const val FloatExpression = 81
    const val Custom = 93
    const val Bitmap = 101
    const val TextData = 102
    const val Description = 103
    const val Nested = 121
    const val MapVariable = 122
    const val PathData = 123
    const val DrawPath = 124
    const val Translate = 127
    const val Rotate = 129
    const val Save = 130
    const val Restore = 131
    const val AnchoredText = 133
    const val TextFromFloat = 135
    const val TextMerge = 136
    const val Named = 137
    const val IntData = 140
    const val DataMap = 145
    const val MapLookup = 154
    const val MeasureText = 155
    const val TouchExpression = 157
    const val Call = 166
    const val Function = 168
    const val CombinePath = 175
    const val FitBox = 176
    const val Haptic = 177
    const val Conditional = 178
    const val MatrixExpression = 187
    const val MatrixVector = 188
    const val Offscreen = 190
    const val Root = 200
    const val Content = 201
    const val Box = 202
    const val Row = 203
    const val Column = 204
    const val Text = 208
    const val HostNamed = 210
    const val SetInt = 212
    const val Loop = 215
    const val HostMetadata = 216
    const val State = 217
    const val Scroll = 226
    const val CollapsibleRow = 230
    const val CollapsibleColumn = 233
    const val Priority = 235
    const val Define = 246
    const val Expand = 247
    const val Semantics = 250
}
