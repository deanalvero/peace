package io.github.deanalvero.peace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize

public sealed interface CustomPropertyKey {
    public val id: Int
}

public data class FloatProperty(override val id: Int, public val default: Float = 0f) : CustomPropertyKey
public data class IntProperty(override val id: Int, public val default: Int = 0) : CustomPropertyKey
public data class StringProperty(override val id: Int, public val default: String = "") : CustomPropertyKey
public data class ColorProperty(override val id: Int, public val default: Color = Color.Unspecified) : CustomPropertyKey
public data class FloatReturnProperty(override val id: Int) : CustomPropertyKey
public data class IntReturnProperty(override val id: Int) : CustomPropertyKey
public data class TextReturnProperty(override val id: Int) : CustomPropertyKey
public data class ColorReturnProperty(override val id: Int) : CustomPropertyKey

public interface CustomPropertyReader {
    public fun hasProperty(property: CustomPropertyKey): Boolean
    @Composable public fun floatState(property: FloatProperty): State<Float>
    @Composable public fun intState(property: IntProperty): State<Int>
    @Composable public fun textState(property: StringProperty): State<String>
    @Composable public fun colorState(property: ColorProperty): State<Color>
    public fun returnFloatHandler(property: FloatReturnProperty): (Float) -> Unit
    public fun returnIntHandler(property: IntReturnProperty): (Int) -> Unit
    public fun returnTextHandler(property: TextReturnProperty): (String) -> Unit
    public fun returnColorHandler(property: ColorReturnProperty): (Color) -> Unit
}

public interface CustomComposablePlugin<T : Any> {
    public val name: String
    public val compositionKey: Any get() = this
    public val handlesClick: Boolean get() = false
    public val probeSize: DpSize? get() = null

    public fun supports(component: CustomComponentScope): Boolean? = null

    @Composable
    public fun extract(component: CustomComponentScope): T?

    @Composable
    public fun Content(data: T, component: CustomComponentScope, modifier: Modifier)
}

private typealias PluginIndex = Map<String, List<CustomComposablePlugin<*>>>

private fun PluginIndex.withFallback(other: PluginIndex): PluginIndex {
    if (other.isEmpty()) return this
    if (isEmpty()) return other
    return toMutableMap().apply {
        for ((name, plugins) in other) this[name] = this[name].orEmpty() + plugins
    }
}

public class CustomPluginRegistry private constructor(
    private val entries: PluginIndex,
    private val fallback: ComposeCustomSupport?
) : ComposeCustomSupport {
    public constructor(plugins: List<CustomComposablePlugin<*>>, fallback: ComposeCustomSupport? = null) : this(
        plugins.asReversed().groupBy { it.name }.withFallback((fallback as? CustomPluginRegistry)?.entries.orEmpty()),
        if (fallback is CustomPluginRegistry) fallback.fallback else fallback
    )

    public constructor(vararg plugins: CustomComposablePlugin<*>) : this(plugins.toList())

    public operator fun plus(other: CustomPluginRegistry): CustomPluginRegistry {
        require(fallback == null || other.fallback == null || fallback === other.fallback) {
            "Cannot merge registries with different terminal fallbacks"
        }
        return CustomPluginRegistry(other.entries.withFallback(entries), other.fallback ?: fallback)
    }

    @Composable
    override fun Content(
        config: String,
        properties: List<CustomProperty>,
        modifier: Modifier,
        children: @Composable () -> Unit
    ) {
        Render(config, properties, LocalCustomComponent.current, { modifier }, children)
    }

    @Composable
    internal fun Render(
        config: String,
        properties: List<CustomProperty>,
        component: CustomComponentScope?,
        modifier: @Composable (Boolean) -> Modifier,
        children: @Composable () -> Unit
    ) {
        if (component != null) {
            val candidates = entries[config].orEmpty()
            for (index in candidates.indices) {
                val plugin = candidates[index]
                val handled = key(index, plugin.compositionKey) {
                    val scope = if (plugin.handlesClick) component.clickOwner else component
                    plugin.renderIfSupported(scope, modifier)
                }
                if (handled) return
            }
        }
        val layout = modifier(false)
        CompositionLocalProvider(LocalCustomComponent provides component) {
            when {
                fallback != null -> fallback.Content(config, properties, layout, children)
                config.startsWith("peace:") -> Spacer(layout)
                else -> Box(layout) { children() }
            }
        }
    }
}

@Composable
private fun <T : Any> CustomComposablePlugin<T>.renderIfSupported(
    component: CustomComponentScope,
    modifier: @Composable (Boolean) -> Modifier
): Boolean {
    val supported = supports(component)
    if (supported == false) return false
    val size = if (component.isMeasureProbe) probeSize else null
    if (size != null) {
        if (supported == null && extract(component) == null) return false
        Spacer(modifier(false).size(size))
    } else {
        val data = extract(component) ?: return false
        CompositionLocalProvider(LocalCustomComponent provides component) {
            Content(data, component, modifier(handlesClick))
        }
    }
    return true
}
