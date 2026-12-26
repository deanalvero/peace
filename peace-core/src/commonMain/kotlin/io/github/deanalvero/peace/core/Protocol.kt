package io.github.deanalvero.peace.core

public enum class Op(val code: Int) {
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
        val byCode: Map<Int, Op> = entries.associateBy(Op::code)
    }
}

public object Protocol {
    const val HeaderMagic = 0x048c0001
    const val AndroidX = 0x200
    const val ApiLevel = 8
    const val SystemIds = 35
    const val MaxBytes = 4 * 1024 * 1024
    const val MaxExpansionBytes = 8 * 1024 * 1024
    const val MaxOperations = 20_000
    const val MaxDepth = 48
    const val MaxModifiers = 96
    const val MaxProperties = 256
    const val MaxTextBytes = 4_000
    const val MaxStateIds = 10_000
    const val MaxPixels = 16_777_216

    fun reference(id: Int): Int {
        require(id in 1..0x7fffff)
        return 0xff800000.toInt() or id
    }

    fun permits(op: Op, api: Int, profiles: Int, allowTextOnCircle: Boolean = false): Boolean {
        val family = profiles and 0x300
        val androidX = family == 0x200
        val experimental = api >= 7 && family != 0 && profiles and 1 != 0
        return when (op) {
            Op.ParticleCompare, Op.CoreText, Op.TextStyle, Op.AlignBy, Op.Subtext, Op.TextTransform, Op.MeasureBitmapText,
            Op.BitmapPath, Op.AnchorBitmapText, Op.DynamicList, Op.ListUpdate, Op.ThemeColor,
            Op.IdLookup, Op.MatrixPath, Op.PathExpression, Op.Wake, Op.Skip, Op.Offscreen ->
                api >= 7 && family != 0
            Op.CircleText -> api >= 7 && allowTextOnCircle
            Op.Shader -> api == 6 || androidX
            Op.Font -> api >= 7 && androidX
            Op.PropertyBundle, Op.PropertyLookup, Op.PropertyListener, Op.EventHandler,
            Op.Custom, Op.TextInput -> experimental && androidX
            Op.Mesh3D, Op.Camera, Op.Matrix3D, Op.Draw3D, Op.Paint3D, Op.Lights, Op.Surface3D, Op.Texture, Op.Primitive,
            Op.AddMesh, Op.DrawMesh, Op.MatrixMesh,
            Op.VectorExpression, Op.Constraints, Op.Nested, Op.Flow, Op.MultiClick, Op.PathClipModifier,
            Op.Compute, Op.Reference, Op.Include, Op.Define, Op.Expand, Op.Argument, Op.Block, Op.ForEach,
            Op.Sound, Op.SoundExpression, Op.PlaySound, Op.Binary, Op.MapVariable -> experimental
            Op.RootBehavior -> api == 6 || (family != 0 && profiles and 2 != 0)
            Op.Comment, Op.MatrixData, Op.MatrixExpression, Op.MatrixVector -> api >= 7
            else -> true
        }
    }
}
