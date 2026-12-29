package io.github.deanalvero.peace.internal

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.BitmapLoader
import io.github.deanalvero.peace.ComposeCustomSupport
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.CustomPluginRegistry
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.LocalCustomComponent
import io.github.deanalvero.peace.RcPlayerFeatureSet
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.TypefaceResolver

private const val DocumentScrollId = -1

private class MeasurementState {
    val previous = mutableMapOf<Int, Float>()
    var size: IntSize? = null
}

internal class DocumentPlacement {
    var root: LayoutCoordinates? = null
}

internal fun Measurement.resolve(size: IntSize, padding: IntSize, parent: Offset, root: Offset): Float =
    when (kind) {
        0 -> size.width.toFloat()
        1 -> size.height.toFloat()
        2 -> parent.x
        3 -> parent.y
        4 -> root.x
        5 -> root.y
        6 -> (size.width - padding.width).coerceAtLeast(0).toFloat()
        else -> (size.height - padding.height).coerceAtLeast(0).toFloat()
    }

internal data class Renderer(
    val player: Playback,
    val density: Density,
    val dark: Boolean,
    val debug: Boolean,
    val callbacks: State<Callbacks>,
    val bitmapLoader: BitmapLoader?,
    val typefaceResolver: TypefaceResolver?,
    val customSupport: ComposeCustomSupport?,
    val pool: DocumentPool,
    val host: RemotePlayerHost,
    val placement: DocumentPlacement = DocumentPlacement(),
    val trustedContent: Boolean = host.trustedContent,
    val ancestors: Set<DocumentSource> = emptySet(),
    val hostCallbacks: State<Callbacks> = callbacks,
    val input: Node? = null,
    val probe: Boolean = false,
    val interactive: Boolean = true,
    val repeats: Int = 1,
    val transition: ElementTransition? = null,
    val inheritedAnimation: Attribute.Animation? = null,
    val featureOverride: RcPlayerFeatureSet? = null,
    val session: SessionScope? = null
) {
    val reduceMotion: Boolean get() = host.reduceMotion || player.replay != null
    val features: RcPlayerFeatureSet get() = featureOverride ?: player.defaultFeatures

    fun dimension(value: Scalar, inDp: Boolean = player.scene.header.densityMode == 2): Dp {
        val raw = player.number(value)
        return (if (inDp) raw else raw / density.density).coerceIn(-8192f, 8192f).dp
    }

    @Composable
    fun Document(modifier: Modifier) {
        val scene = player.scene
        Resources()
        val particles = (Op.ParticleLoop.code in scene.operations || Op.ParticleCompare.code in scene.operations) &&
            features.features.any { Op.ParticleLoop.code in it.opcodes || Op.ParticleCompare.code in it.opcodes }
        val clock = player.ClockVariables(particles)
        if (!reduceMotion) player.Animations()
        Images()
        SideEffect { player.updateDensity(density.density, density.fontScale) }
        val description = scene.descriptionId?.let(player::text) ?: scene.header.description
        val outer = if (description != null) {
            modifier.semantics { contentDescription = description }
        } else modifier
        val bounds = if (debug) outer.border(1.dp, Color(0xAAEC407A)) else outer
        val observer = if (probe) Modifier else session?.observe(dark) ?: Modifier
        Box(bounds.then(observer).inspectRoot(player).then(clock).clipToBounds().onPlaced { placement.root = it }.onSizeChanged { player.updateSize(it.width, it.height) }) {
            val viewport = when (scene.behavior?.scroll) {
                1 -> Modifier.horizontalScroll(rememberDocumentScroll(vertical = false))
                2 -> Modifier.verticalScroll(rememberDocumentScroll(vertical = true))
                else -> Modifier
            }
            val content = viewport.fillMaxSize().documentScale(scene)
            Box(attributes(content, scene.root, visible = true)) {
                Background(scene.root, Modifier.matchParentSize())
                Children(scene.root)
            }
        }
    }

    @Composable
    private fun rememberDocumentScroll(vertical: Boolean): ScrollState {
        val state = rememberScrollState()
        SyncScroll(state) { DocumentScrollId }
        if (vertical) ReportOverflow(state) { DocumentScrollId }
        return state
    }

    @Composable
    private fun Children(group: Group, parentData: (Node) -> Modifier = { Modifier }) {
        for (child in group.children) {
            Component(child, parentData(child))
        }
        if (!probe && interactive) for (area in group.areas) Area(area)
    }

    fun weight(child: Node, width: Boolean): Float {
        val size = child.content.modifiers.filterIsInstance<Attribute.Size>()
            .firstOrNull { it.type == 3 && it.width == width } ?: return 0f
        return player.number(size.value)
    }

    private fun RowScope.rowModifier(child: Node): Modifier {
        val weight = weight(child, width = true)
        val base = if (weight > 0f) Modifier.weight(weight) else Modifier
        val line = child.content.modifiers.filterIsInstance<Attribute.AlignBy>().firstOrNull()?.line
        return when (line?.variable) {
            1 -> base.alignByBaseline()
            2 -> base.alignBy(LastBaseline)
            else -> base
        }
    }

    @Composable
    fun Component(node: Node, start: Modifier) {
        val group = node.content
        val program = node.program
        if (program != null) {
            val args = player.iterations(program.rule, 256 / repeats).toList()
            for ((index, arguments) in args.withIndex()) {
                key(node.id, index) {
                    val child = remember(player, program, arguments) {
                        Playback(player.document, player, program.locals + arguments)
                    }
                    val scope = remember(session, node, index) { session?.repeated(node, index) }
                    SideEffect { child.session = scope }
                    copy(player = child, repeats = repeats * args.size, session = scope).Children(group)
                }
            }
            return
        }
        val rule = group.modifiers.lastOrNull { it is Attribute.Visibility } as? Attribute.Visibility
        val state = if (rule == null) Visibility.Visible else remember(player, rule) {
            derivedStateOf(structuralEqualityPolicy()) { visibility(player.int(rule.id, 1)) }
        }.value
        val animation = group.animation ?: inheritedAnimation
        val enabled = interactive && state == Visibility.Visible &&
            group.modifiers.none { it is Attribute.Semantics && !it.enabled }
        val renderer = if (animation == inheritedAnimation && interactive == enabled) {
            this
        } else {
            copy(inheritedAnimation = animation, interactive = enabled)
        }
        if (!reduceMotion && !probe && animation != null && animation.id != 0 && rule != null) {
            renderer.AnimatedComponent(node, animation, state, start) { effect ->
                renderer.Content(node, effect, true)
            }
        } else if (state != Visibility.Gone) {
            renderer.Content(node, start, state == Visibility.Visible)
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Content(node: Node, start: Modifier, visible: Boolean) {
        val group = node.content
        val base = if (debug) start.border(1.dp, Color(0xAAEC407A)) else start
        val shared = if (probe) null else transition?.decoration(this, node)
        val decorated = base.inspectComponent(player, node).then(shared ?: Modifier).then(measurements(node))
            .then(tracking(node, visible))
        if (node.layout == Layout.Custom && customSupport != null) {
            Custom(node, customSupport, decorated, visible)
            return
        }
        val modifier = attributes(decorated, group, visible).inspectComponent(player, node, content = true)
        val gap = dimension(node.gap).coerceAtLeast(0.dp)
        when (node.layout) {
            Layout.Root, Layout.Box, Layout.Canvas -> {
                val box = if (node.layout == Layout.Root) modifier.fillMaxSize() else modifier
                val alignment = BiasAbsoluteAlignment(
                    bias(node.horizontal, end = 3),
                    bias(node.vertical, end = 5)
                )
                Box(box, contentAlignment = alignment) {
                    Background(group, Modifier.matchParentSize())
                    group.legacyCanvas?.let { legacy ->
                        Background(legacy, Modifier.matchParentSize())
                        legacy.canvas?.let { Background(it, Modifier.matchParentSize()) }
                    }
                    Children(group)
                }
            }
            Layout.Row -> Row(
                modifier = modifier,
                horizontalArrangement = rowArrangement(node.horizontal, gap),
                verticalAlignment = vertical(node.vertical)
            ) {
                Children(group) { rowModifier(it) }
            }
            Layout.Flow -> FlowRow(
                modifier = modifier,
                horizontalArrangement = rowArrangement(node.horizontal, gap),
                verticalArrangement = columnArrangement(node.vertical, 0.dp),
                itemVerticalAlignment = vertical(node.vertical),
                maxItemsInEachRow = node.maxItems,
                maxLines = node.maxLines
            ) {
                Children(group) { rowModifier(it) }
            }
            Layout.Column -> Column(
                modifier = modifier,
                verticalArrangement = columnArrangement(node.vertical, gap),
                horizontalAlignment = horizontal(node.horizontal)
            ) {
                Children(group) {
                    val weight = weight(it, width = false)
                    if (weight > 0f) Modifier.weight(weight) else Modifier
                }
            }
            Layout.State -> StateLayout(node, modifier)
            Layout.FitBox -> FitBox(node, modifier)
            Layout.CollapsibleRow, Layout.CollapsibleColumn -> Collapsible(node, modifier, gap)
            Layout.TextInput -> Box(modifier) {
                val fields = copy(input = node)
                if (group.children.isEmpty()) fields.Editor(node.dataId, Modifier)
                else fields.Children(group)
            }
            Layout.Text -> Label(node, modifier)
            Layout.Image -> Picture(node, modifier)
            Layout.Custom -> Box(modifier) {
                if (player.text(node.dataId)?.startsWith("peace:") != true) Children(group)
            }
            Layout.Nested -> Nested(node, modifier)
        }
    }

    @Composable
    private fun Custom(node: Node, support: ComposeCustomSupport, base: Modifier, visible: Boolean) {
        val config = player.text(node.dataId).orEmpty()
        val scope = remember(this, node, visible) {
            CustomComponentScope(
                player, node, callbacks, probe, visible && interactive, session = session,
                slotAttributes = { slot ->
                    attributes(Modifier, slot.content, visible, custom = true, delegatesClick = true)
                }
            ) { child, modifier ->
                Component(child, modifier)
            }
        }
        val group = node.content
        if (!probe && group.modifiers.any { it is Attribute.Size && it.type in 4..5 }) {
            LaunchedEffect(host, node) {
                host.report(DiagnosticKind.Unsupported, "Custom layout uses bounded content sizing for intrinsic dimensions", node.id)
            }
        }
        key(config) {
            val modifier: @Composable (Boolean) -> Modifier = { delegated ->
                val layout = attributes(base, group, visible, custom = true, delegatesClick = delegated)
                    .inspectComponent(player, node, content = true)
                    .boundedCustomLayout()
                if (probe) layout.focusProperties { canFocus = false } else layout
            }
            if (support is CustomPluginRegistry) {
                support.Render(config, scope.properties, scope, modifier) { Children(group) }
            } else {
                CompositionLocalProvider(LocalCustomComponent provides scope) {
                    support.Content(config, scope.properties, modifier(false)) { Children(group) }
                }
            }
        }
    }

    private fun Modifier.boundedCustomLayout(): Modifier = layout { measurable, constraints ->
        val bounds = if (constraints.hasBoundedWidth && constraints.hasBoundedHeight) constraints else {
            constraints.copy(
                maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(constraints.minWidth, 8191),
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else maxOf(constraints.minHeight, 8191)
            )
        }
        val child = measurable.measure(bounds)
        layout(child.width, child.height) { child.place(0, 0) }
    }

    @Composable
    private fun tracking(node: Node, visible: Boolean): Modifier {
        val scope = session?.takeIf { !probe && visible && interactive } ?: return Modifier
        return remember(scope, node) { scope.track(node) }
    }

    @Composable
    private fun Area(area: ClickArea) {
        val (left, top, right, bottom) = area.bounds.map { dimension(it, inDp = false) }
        val label = player.text(area.description)
        val bounds = Modifier.absoluteOffset(left, top)
            .size((right - left).coerceAtLeast(0.dp), (bottom - top).coerceAtLeast(0.dp))
        val tracked = remember(session, area) { session?.track(area) ?: Modifier }
        Spacer(
            bounds.then(tracked).semantics { if (label != null) contentDescription = label }
                .clickable(role = Role.Button) {
                    callbacks.value.id(area.id, player.text(area.metadata))
                }
        )
    }

    @Composable
    private fun measurements(node: Node): Modifier {
        if (probe) return Modifier
        val ids = remember(player, node) { player.scene.measurementsFor(node) }
        val buffers = player.scene.bufferOwners.isNotEmpty()
        if (ids.isEmpty() && !buffers) return Modifier
        val padding = if (ids.any { it.kind == 6 || it.kind == 7 }) {
            var horizontal = 0
            var vertical = 0
            for (item in node.content.modifiers) if (item is Attribute.Padding) {
                fun px(i: Int) = with(density) { dimension(item.edges[i]).coerceAtLeast(0.dp).roundToPx() }
                horizontal += px(0) + px(2)
                vertical += px(1) + px(3)
            }
            IntSize(horizontal, vertical)
        } else IntSize.Zero
        val state = remember(node, player) { MeasurementState() }
        fun publish(size: IntSize, parent: Offset, root: Offset, contentOnly: Boolean) {
            for (binding in ids) {
                if (contentOnly && binding.kind < 6) continue
                val value = binding.resolve(size, padding, parent, root)
                val old = state.previous[binding.id]
                if (old != null && (old == value || binding.kind in 4..5 && kotlin.math.abs(old - value) <= 2f)) continue
                state.previous[binding.id] = value
                player.publish(binding.id, value)
            }
        }
        if (ids.any { it.kind >= 6 }) {
            SideEffect { state.size?.let { publish(it, Offset.Zero, Offset.Zero, true) } }
        }
        return Modifier.onPlaced { coordinates ->
            val size = coordinates.size
            state.size = size
            if (buffers) {
                player.componentSizes[node.id] = size
                for (id in node.content.contentIds) player.componentSizes[id] = size
            }
            if (ids.isNotEmpty()) {
                val root = placement.root?.takeIf { it.isAttached }
                val offset = root?.localPositionOf(coordinates, Offset.Zero) ?: Offset.Zero
                publish(size, coordinates.positionInParent(), offset, false)
            }
        }
    }

    @Composable
    private fun Picture(node: Node, modifier: Modifier) {
        val bitmap = player.value(node.dataId) as? ImageBitmap
        if (bitmap == null) {
            Spacer(modifier)
        } else {
            val dynamicAlpha = node.alpha.variable != null
            val image = if (dynamicAlpha) modifier.graphicsLayer {
                alpha = player.number(node.alpha, 1f).coerceIn(0f, 1f)
            } else modifier
            Image(
                bitmap, contentDescription = null, modifier = image,
                alpha = if (dynamicAlpha) 1f else player.number(node.alpha, 1f).coerceIn(0f, 1f),
                colorFilter = if ((player.scene.definitions[node.dataId] as? ImageSource)?.alphaOnly == true) {
                    ColorFilter.tint(Color.Black)
                } else null,
                contentScale = when (node.scale) {
                    0, 7 -> ContentScale.None
                    1 -> ContentScale.Inside
                    2 -> ContentScale.FillWidth
                    3 -> ContentScale.FillHeight
                    5 -> ContentScale.Crop
                    6 -> ContentScale.FillBounds
                    else -> ContentScale.Fit
                }
            )
        }
    }
}

internal fun bias(position: Int, end: Int): Float = when (position) {
    2 -> 0f
    end -> 1f
    else -> -1f
}

internal fun vertical(position: Int): Alignment.Vertical = when (position) {
    2 -> Alignment.CenterVertically
    5 -> Alignment.Bottom
    else -> Alignment.Top
}

internal fun horizontal(position: Int): Alignment.Horizontal = when (position) {
    2 -> Alignment.CenterHorizontally
    3 -> AbsoluteAlignment.Right
    else -> AbsoluteAlignment.Left
}

internal fun rowArrangement(position: Int, gap: Dp): Arrangement.Horizontal = when (position) {
    6 -> Arrangement.Absolute.SpaceBetween
    7 -> Arrangement.Absolute.SpaceEvenly
    8 -> Arrangement.Absolute.SpaceAround
    else -> Arrangement.Absolute.spacedBy(gap, horizontal(position))
}

internal fun columnArrangement(position: Int, gap: Dp): Arrangement.Vertical = when (position) {
    6 -> Arrangement.SpaceBetween
    7 -> Arrangement.SpaceEvenly
    8 -> Arrangement.SpaceAround
    else -> Arrangement.spacedBy(gap, vertical(position))
}

private fun Modifier.documentScale(scene: Scene): Modifier {
    val behavior = scene.behavior ?: return this
    val width = scene.header.width
    val height = scene.header.height
    if (behavior.sizing != 2 || width !in 1..8191 || height !in 1..8191) return this
    return layout { measurable, constraints ->
        val placeable = measurable.measure(Constraints.fixed(width, height))
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else width
        val h = if (constraints.hasBoundedHeight) constraints.maxHeight else height
        val sx = w.toFloat() / width
        val sy = h.toFloat() / height
        val factor = when (behavior.mode) {
            1 -> minOf(1f, sx, sy)
            2 -> sx
            3 -> sy
            4 -> minOf(sx, sy)
            5 -> maxOf(sx, sy)
            else -> 1f
        }
        val x = if (behavior.mode == 6) sx else factor
        val y = if (behavior.mode == 6) sy else factor
        val left = when (behavior.alignment and 240) {
            32 -> 0.5f
            64 -> 1f
            else -> 0f
        }
        val top = when (behavior.alignment and 15) {
            2 -> 0.5f
            4 -> 1f
            else -> 0f
        }
        layout(w, h) {
            placeable.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = (w - width * x) * left
                translationY = (h - height * y) * top
                scaleX = x
                scaleY = y
            }
        }
    }
}
