package io.github.deanalvero.peace

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
    public val handlesClick: Boolean get() = false
    public val probeSize: DpSize? get() = null

    @Composable
    public fun extract(component: CustomComponentScope): T?

    @Composable
    public fun Content(data: T, component: CustomComponentScope, modifier: Modifier)
}

public class CustomPluginRegistry(
    plugins: List<CustomComposablePlugin<*>>,
    private val fallback: ComposeCustomSupport? = null,
) : ComposeCustomSupport {
    public constructor(vararg plugins: CustomComposablePlugin<*>) : this(plugins.toList())

    private val entries = plugins.associateBy { it.name }

    internal operator fun get(config: String): CustomComposablePlugin<*>? = entries[config]

    @Composable
    override fun Content(
        config: String,
        properties: List<CustomProperty>,
        modifier: Modifier,
        children: @Composable () -> Unit,
    ) {
        Render(config, properties, { modifier }, children)
    }

    @Composable
    internal fun Render(
        config: String,
        properties: List<CustomProperty>,
        modifier: @Composable (Boolean) -> Modifier,
        children: @Composable () -> Unit,
    ) {
        val component = LocalCustomComponent.current
        val plugin = entries[config]
        val render = if (plugin != null && component != null) plugin.bind(component) else null
        val layout = modifier(render != null && plugin?.handlesClick == true)
        when {
            render != null -> render(layout)
            fallback != null -> fallback.Content(config, properties, layout, children)
            else -> Box(layout) { children() }
        }
    }
}

@Composable
private fun <T : Any> CustomComposablePlugin<T>.bind(
    component: CustomComponentScope,
): (@Composable (Modifier) -> Unit)? {
    val data = extract(component) ?: return null
    return { modifier -> Content(data, component, modifier) }
}
