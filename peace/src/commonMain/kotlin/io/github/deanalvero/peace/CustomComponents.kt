package io.github.deanalvero.peace

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.Node
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar

public class CustomComponentScope internal constructor(
    private val player: Playback,
    private val node: Node,
    private val callbacks: State<Callbacks>,
) {
    public val componentId: Int get() = node.id
    public val config: String get() = player.text(node.dataId).orEmpty()
    public val properties: List<CustomProperty> = node.properties.map { CustomProperty(it.key, it.type, it.bits) }

    private fun property(key: Int, type: Int) = node.properties.firstOrNull { it.key == key && it.type == type }

    public fun float(key: Int): Float? = property(key, 1)?.let { player.number(Scalar(it.bits)) }

    public fun text(key: Int): String? = property(key, 2)?.let { player.text(it.bits) }

    public fun int(key: Int): Int? = property(key, 0)?.bits
        ?: property(key, 9)?.let { player.value(it.bits) as? Int }

    public fun color(key: Int): Color? {
        val argb = property(key, 8)?.bits ?: property(key, 7)?.let { player.value(it.bits) as? Int }
        return argb?.let { Color(it) }
    }

    public fun returnFloat(key: Int, value: Float) {
        require(value.isFinite())
        val target = property(key, 3)?.let { Scalar(it.bits).variable } ?: return
        player.write(target, value)
    }

    public fun returnText(key: Int, value: String) {
        property(key, 4)?.let { player.write(it.bits, value) }
    }

    public fun returnInt(key: Int, value: Int) {
        property(key, 5)?.let { player.write(it.bits, value) }
    }

    public fun returnColor(key: Int, value: Color) {
        property(key, 6)?.let { player.write(it.bits, value.toArgb()) }
    }

    public fun click() = dispatch(0)
    public fun longClick() = dispatch(1)
    public fun doubleClick() = dispatch(2)

    private fun dispatch(trigger: Int) {
        for (item in node.content.modifiers) {
            if (item is Attribute.Semantics && !item.enabled) return
        }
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
            Box(modifier) { children() }
        } else {
            component(scope, modifier, children)
        }
    }
}
