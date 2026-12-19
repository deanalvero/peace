package io.github.deanalvero.peace.internal

import androidx.compose.foundation.Image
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.BitmapLoader
import io.github.deanalvero.peace.ComposeCustomSupport
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.LocalCustomComponent
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.TypefaceResolver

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
    val ancestors: Set<DocumentSource> = emptySet(),
    val hostCallbacks: State<Callbacks> = callbacks,
    val input: Node? = null,
    val probe: Boolean = false,
    val repeats: Int = 1,
    val transition: ElementTransition? = null,
) {
    fun dimension(value: Scalar, inDp: Boolean = player.scene.header.densityMode == 2): Dp {
        val raw = player.number(value)
        return (if (inDp) raw else raw / density.density).coerceIn(-8192f, 8192f).dp
    }

    @Composable
    fun Document(modifier: Modifier) {
        val scene = player.scene
        Resources()
        player.ClockVariables()
        if (!host.reduceMotion) player.Animations()
        Images()
        SideEffect { player.updateDensity(density.density, density.fontScale) }
        val description = scene.descriptionId?.let(player::text) ?: scene.header.description
        val outer = if (description != null) {
            modifier.semantics { contentDescription = description }
        } else modifier
        val bounds = if (debug) outer.border(1.dp, Color(0xAAEC407A)) else outer
        Box(bounds.clipToBounds().onSizeChanged { player.updateSize(it.width, it.height) }) {
            val viewport = when (scene.header.fields[32] ?: scene.behavior?.scroll) {
                1 -> Modifier.horizontalScroll(rememberScrollState())
                2 -> Modifier.verticalScroll(rememberScrollState())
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
    private fun Children(group: Group, parentData: (Node) -> Modifier = { Modifier }) {
        for (child in group.children) {
            Component(child, parentData(child))
        }
        for (area in group.areas) Area(area)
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
                    copy(player = child, repeats = repeats * args.size).Children(group)
                }
            }
            return
        }
        val visibility = group.modifiers.filterIsInstance<Attribute.Visibility>().lastOrNull()
        val flag = visibility?.let { player.int(it.id, 1) } ?: 1
        val removed = flag == 0 || flag and 16 != 0
        val visible = flag == 1 || flag and 32 != 0
        val animation = group.modifiers.filterIsInstance<Attribute.Animation>().lastOrNull()
        if (!host.reduceMotion && animation != null && visibility != null) {
            animation.Transition(!removed && visible) { Content(node, start, true) }
        } else if (!removed) {
            Content(node, start, visible)
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Content(node: Node, start: Modifier, visible: Boolean) {
        val group = node.content
        val base = if (debug) start.border(1.dp, Color(0xAAEC407A)) else start
        val animationId = node.animationId.takeUnless { it == -1 || it == 0 }
            ?: group.modifiers.filterIsInstance<Attribute.Animation>().lastOrNull()?.id
        val shared = if (probe || animationId == null || animationId == -1 || animationId == 0) null
        else transition?.modifier(animationId)
        val modifier = attributes(base.then(shared ?: Modifier), group, visible).then(measurements(node))
        val gap = dimension(node.gap).coerceAtLeast(0.dp)
        when (node.layout) {
            Layout.Root, Layout.Box, Layout.Canvas -> {
                val box = if (node.layout == Layout.Root) modifier.fillMaxSize() else modifier
                val alignment = BiasAbsoluteAlignment(
                    bias(node.horizontal, end = 3),
                    bias(node.vertical, end = 5),
                )
                Box(box, contentAlignment = alignment) {
                    Background(group, Modifier.matchParentSize())
                    Children(group)
                }
            }
            Layout.Row -> Row(
                modifier = modifier,
                horizontalArrangement = rowArrangement(node.horizontal, gap),
                verticalAlignment = vertical(node.vertical),
            ) {
                Children(group) { rowModifier(it) }
            }
            Layout.Flow -> FlowRow(
                modifier = modifier,
                horizontalArrangement = rowArrangement(node.horizontal, gap),
                verticalArrangement = columnArrangement(node.vertical, 0.dp),
                itemVerticalAlignment = vertical(node.vertical),
                maxItemsInEachRow = node.maxItems,
                maxLines = node.maxLines,
            ) {
                Children(group) { rowModifier(it) }
            }
            Layout.Column -> Column(
                modifier = modifier,
                verticalArrangement = columnArrangement(node.vertical, gap),
                horizontalAlignment = horizontal(node.horizontal),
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
            Layout.Custom -> {
                val plugin = customSupport
                if (plugin == null || probe) {
                    Box(modifier) { Children(group) }
                } else {
                    val scope = remember(node, player, callbacks) { CustomComponentScope(player, node, callbacks) }
                    key(scope.config) {
                        CompositionLocalProvider(LocalCustomComponent provides scope) {
                            plugin.Content(scope.config, scope.properties, modifier) { Children(group) }
                        }
                    }
                }
            }
            Layout.Nested -> Nested(node, modifier)
        }
    }

    @Composable
    private fun Area(area: ClickArea) {
        val (left, top, right, bottom) = area.bounds.map { dimension(it, inDp = false) }
        val label = player.text(area.description)
        val bounds = Modifier.absoluteOffset(left, top)
            .size((right - left).coerceAtLeast(0.dp), (bottom - top).coerceAtLeast(0.dp))
        Spacer(
            bounds.semantics { if (label != null) contentDescription = label }
                .clickable(role = Role.Button) {
                    callbacks.value.id(area.id, player.text(area.metadata))
                },
        )
    }

    @Composable
    private fun measurements(node: Node): Modifier {
        if (probe) return Modifier
        val ids = remember(player, node) { player.scene.measurementsFor(node) }
        val buffers = player.scene.bufferOwners.isNotEmpty()
        if (ids.isEmpty() && !buffers) return Modifier
        return Modifier.onGloballyPositioned { coordinates ->
            if (buffers) {
                player.componentSizes[node.id] = coordinates.size
                for (id in node.content.contentIds) player.componentSizes[id] = coordinates.size
            }
            for (binding in ids) {
                val value = when (binding.kind) {
                    0, 6 -> coordinates.size.width.toFloat()
                    1, 7 -> coordinates.size.height.toFloat()
                    2 -> coordinates.positionInParent().x
                    3 -> coordinates.positionInParent().y
                    4 -> coordinates.positionInRoot().x
                    else -> coordinates.positionInRoot().y
                }
                player.publish(binding.id, value)
            }
        }
    }

    @Composable
    private fun Picture(node: Node, modifier: Modifier) {
        val bitmap = player.value(node.dataId) as? ImageBitmap
        if (bitmap == null) {
            Spacer(modifier)
        } else {
            Image(
                bitmap, contentDescription = null, modifier = modifier,
                alpha = player.number(node.alpha, 1f).coerceIn(0f, 1f),
                contentScale = when (node.scale) {
                    0, 7 -> ContentScale.None
                    1 -> ContentScale.Inside
                    2 -> ContentScale.FillWidth
                    3 -> ContentScale.FillHeight
                    5 -> ContentScale.Crop
                    6 -> ContentScale.FillBounds
                    else -> ContentScale.Fit
                },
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
