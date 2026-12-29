package io.github.deanalvero.peace

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import io.github.deanalvero.peace.core.PropertyCode
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.Layout
import io.github.deanalvero.peace.internal.Node
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.SessionScope
import io.github.deanalvero.peace.session.StateKind

public class CustomComponentScope internal constructor(
    private val player: Playback,
    private val node: Node,
    private val callbacks: State<Callbacks>,
    public val isMeasureProbe: Boolean = false,
    private val visible: Boolean = true,
    private val handlesClick: Boolean = false,
    private val session: SessionScope? = null,
    private val slotAttributes: @Composable (Node) -> Modifier = { Modifier },
    private val childContent: @Composable (Node, Modifier) -> Unit = { _, _ -> }
) : CustomPropertyReader {
    public val componentId: Int get() = node.id
    public val isReplay: Boolean get() = player.replaying
    public val childCount: Int get() = node.content.children.size

    @Composable
    public fun slotModifier(): Modifier = slotAttributes(node)

    public fun tracked(part: String = "", enabled: Boolean = true): Modifier =
        if (isMeasureProbe) Modifier else session?.track(node, part, enabled) ?: Modifier

    @Composable
    public fun RecordedState(key: String, read: () -> List<String>, restore: (List<String>) -> Unit) {
        val scope = session?.takeIf { !isMeasureProbe } ?: return
        val currentRead by rememberUpdatedState(read)
        val currentRestore by rememberUpdatedState(restore)
        LaunchedEffect(scope, key) {
            scope.sync(StateKind.Plugin, node.id, key, read = { currentRead() }) { saved ->
                if (saved is List<*> && saved.all { it is String }) {
                    currentRestore(saved.filterIsInstance<String>())
                }
            }
        }
    }

    @Composable
    public fun Child(index: Int, modifier: Modifier = Modifier) {
        val child = node.content.children.getOrNull(index) ?: return
        childContent(child, modifier)
    }

    @Composable
    public fun Children() {
        for (child in node.content.children) childContent(child, Modifier)
    }

    internal val clickOwner: CustomComponentScope by lazy {
        CustomComponentScope(
            player, node, callbacks, isMeasureProbe, visible, true, session, slotAttributes, childContent
        )
    }

    private val inspectedChildren = mutableMapOf<Int, CustomComponentScope>()

    public fun customChild(index: Int): CustomComponentScope? {
        val child = node.content.children.getOrNull(index) ?: return null
        if (child.layout != Layout.Custom) return null
        return inspectedChildren.getOrPut(index) {
            CustomComponentScope(
                player, child, callbacks, isMeasureProbe, visible, session = session,
                slotAttributes = slotAttributes, childContent = childContent
            )
        }
    }

    public fun customChild(config: String): CustomComponentScope? {
        for (index in 0 until childCount) {
            val child = node.content.children[index]
            if (child.layout == Layout.Custom && player.text(child.dataId).orEmpty() == config) return customChild(index)
        }
        return null
    }

    public fun hasProperty(key: Int, type: Int): Boolean = property(key, type) != null

    public val config: String get() = player.text(node.dataId).orEmpty()
    public val properties: List<CustomProperty> = node.properties.map { CustomProperty(it.key, it.type, it.bits) }

    private fun property(key: Int, type: Int) = properties.firstOrNull { it.key == key && it.type == type }

    public fun findProperty(property: CustomPropertyKey): CustomProperty? = properties.firstOrNull {
        it.key == property.id && when (property) {
            is IntProperty -> it.type == PropertyCode.IntValue || it.type == PropertyCode.IntId
            is FloatProperty -> it.type == PropertyCode.FloatValue
            is StringProperty -> it.type == PropertyCode.Text
            is FloatReturnProperty -> it.type == PropertyCode.FloatReturn && Scalar(it.bits).variable != null
            is TextReturnProperty -> it.type == PropertyCode.TextReturn
            is IntReturnProperty -> it.type == PropertyCode.IntReturn
            is ColorReturnProperty -> it.type == PropertyCode.ColorReturn
            is ColorProperty -> it.type == PropertyCode.ColorId || it.type == PropertyCode.ColorValue
        }
    }

    override fun hasProperty(property: CustomPropertyKey): Boolean = findProperty(property) != null

    @Composable
    private fun <T> observe(property: CustomPropertyKey, read: () -> T): State<T> =
        remember(this, property) { derivedStateOf(structuralEqualityPolicy(), read) }

    @Composable
    override fun floatState(property: FloatProperty): State<Float> =
        observe(property) { float(property.id) ?: property.default }

    @Composable
    override fun intState(property: IntProperty): State<Int> =
        observe(property) { int(property.id) ?: property.default }

    @Composable
    override fun textState(property: StringProperty): State<String> =
        observe(property) { text(property.id) ?: property.default }

    @Composable
    override fun colorState(property: ColorProperty): State<Color> =
        observe(property) { color(property.id) ?: property.default }

    @Composable
    public fun imageState(bitmapId: Int): State<ImageBitmap?> {
        val image = player.imageState(bitmapId)
        if (!isMeasureProbe && LocalCustomComponent.current === this) {
            LaunchedEffect(player, bitmapId) { player.requestImage(bitmapId) }
        }
        return image
    }

    override fun returnFloatHandler(property: FloatReturnProperty): (Float) -> Unit = { returnFloat(property.id, it) }
    override fun returnIntHandler(property: IntReturnProperty): (Int) -> Unit = { returnInt(property.id, it) }
    override fun returnTextHandler(property: TextReturnProperty): (String) -> Unit = { returnText(property.id, it) }
    override fun returnColorHandler(property: ColorReturnProperty): (Color) -> Unit = { returnColor(property.id, it) }

    public fun float(key: Int): Float? = property(key, PropertyCode.FloatValue)?.let { player.number(Scalar(it.bits)) }

    public fun text(key: Int): String? = property(key, PropertyCode.Text)?.let { player.text(it.bits) }

    public fun int(key: Int): Int? = findProperty(IntProperty(key))?.resolvedInt()

    public fun color(key: Int): Color? = findProperty(ColorProperty(key))?.resolvedInt()?.let { Color(it) }

    private fun CustomProperty.resolvedInt(): Int? = when (type) {
        PropertyCode.IntValue, PropertyCode.ColorValue -> bits
        PropertyCode.ColorId, PropertyCode.IntId -> player.value(bits) as? Int
        else -> null
    }

    public fun returnFloat(key: Int, value: Float) {
        if (isMeasureProbe) return
        require(value.isFinite())
        val target = findProperty(FloatReturnProperty(key))?.let { Scalar(it.bits).variable } ?: return
        player.write(target, value)
    }

    public fun returnText(key: Int, value: String) {
        if (isMeasureProbe) return
        property(key, PropertyCode.TextReturn)?.let { player.write(it.bits, value) }
    }

    public fun returnInt(key: Int, value: Int) {
        if (isMeasureProbe) return
        property(key, PropertyCode.IntReturn)?.let { player.write(it.bits, value) }
    }

    public fun returnColor(key: Int, value: Color) {
        if (isMeasureProbe) return
        property(key, PropertyCode.ColorReturn)?.let { player.write(it.bits, value.toArgb()) }
    }

    public val enabled: Boolean = visible && !isMeasureProbe &&
        node.content.modifiers.none { it is Attribute.Semantics && !it.enabled }

    private fun handler(trigger: Int): (() -> Unit)? {
        if (!enabled || !handlesClick || !player.acceptsClick(trigger)) return null
        if (node.content.modifiers.none { it is Attribute.Click && it.trigger == trigger }) return null
        return { dispatch(trigger) }
    }

    public val onClick: (() -> Unit)? = handler(0)
    public val onLongClick: (() -> Unit)? = handler(1)
    public val onDoubleClick: (() -> Unit)? = handler(2)

    public fun click() = dispatch(0)
    public fun longClick() = dispatch(1)
    public fun doubleClick() = dispatch(2)

    private fun dispatch(trigger: Int) {
        if (!enabled || !player.acceptsClick(trigger)) return
        for (item in node.content.modifiers) {
            if (item is Attribute.Click && item.trigger == trigger) player.dispatch(item.actions, callbacks.value)
        }
    }
}

public val LocalCustomComponent = compositionLocalOf<CustomComponentScope?> { null }

public typealias CustomContent = @Composable CustomComponentScope.(Modifier, @Composable () -> Unit) -> Unit

public fun customComponents(components: Map<String, CustomContent>): ComposeCustomSupport {
    val registry = components.toMap()
    return ComposeCustomSupport { config, _, modifier, children ->
        val component = registry[config]
        val scope = LocalCustomComponent.current
        if (component == null || scope == null) {
            Box(modifier) { if (!config.startsWith("peace:")) children() }
        } else {
            component(scope, modifier, children)
        }
    }
}
