package io.github.deanalvero.peace.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.CustomComposablePlugin
import io.github.deanalvero.peace.CustomPluginRegistry
import io.github.deanalvero.peace.components.core.Contracts
import io.github.deanalvero.peace.components.core.PeaceComponentIds

public object PeaceComponents {
    public val contracts: Map<String, Int> get() = Contracts.all.associate { it.config to it.version }

    public const val Scaffold = PeaceComponentIds.Scaffold
    public const val TopAppBar = PeaceComponentIds.TopAppBar
    public const val NavigationBar = PeaceComponentIds.NavigationBar
    public const val NavigationSuiteScaffold = PeaceComponentIds.NavigationSuiteScaffold
    public const val NavigationItem = PeaceComponentIds.NavigationItem
    public const val NavController = PeaceComponentIds.NavController
    public const val NavHost = PeaceComponentIds.NavHost
    public const val Destination = PeaceComponentIds.Destination
    public const val Navigate = PeaceComponentIds.Navigate
    public const val Back = PeaceComponentIds.Back

    public const val TopBar = PeaceComponentIds.TopBar
    public const val BottomBar = PeaceComponentIds.BottomBar
    public const val FloatingActionButton = PeaceComponentIds.FloatingActionButton
    public const val SnackbarHost = PeaceComponentIds.SnackbarHost
    public const val NavigationIcon = PeaceComponentIds.NavigationIcon
    public const val TitleSlot = PeaceComponentIds.TitleSlot
    public const val Actions = PeaceComponentIds.Actions

    public const val Route = PeaceComponentIds.Route
    public const val Label = PeaceComponentIds.Label
    public const val Title = PeaceComponentIds.Title
    public const val StartDestination = PeaceComponentIds.StartDestination
    public const val CurrentRoute = PeaceComponentIds.CurrentRoute
    public const val BackLabel = PeaceComponentIds.BackLabel
    public const val SelectedRoute = PeaceComponentIds.SelectedRoute
}

private val defaultComponents by lazy { CustomPluginRegistry(materialPlugins()) }

public fun peaceComponents(): CustomPluginRegistry = defaultComponents

public fun peaceComponents(
    controllerContent: @Composable (PeaceNavController) -> Unit
): CustomPluginRegistry = CustomPluginRegistry(materialPlugins(controllerContent))

@Composable
public fun rememberPeaceComponents(
    controllerContent: @Composable (PeaceNavController) -> Unit = {}
): CustomPluginRegistry {
    val current = rememberUpdatedState(controllerContent)
    return remember { peaceComponents { controller -> current.value.invoke(controller) } }
}

public fun materialPlugins(
    controllerContent: @Composable (PeaceNavController) -> Unit = {}
): List<MaterialPlugin> = listOf(
    MaterialPlugin(PeaceComponents.Scaffold) { RemoteScaffold(it) },
    MaterialPlugin(PeaceComponents.TopAppBar, height = 64) { RemoteTopAppBar(it) },
    MaterialPlugin(PeaceComponents.NavigationBar, height = 80) { RemoteNavigationBar(it) },
    MaterialPlugin(PeaceComponents.NavigationSuiteScaffold) { RemoteNavigationSuite(it) },
    MaterialPlugin(PeaceComponents.NavController) { RemoteNavController(it, controllerContent) },
    MaterialPlugin(PeaceComponents.NavHost) { RemoteNavHost(it) },
    MaterialPlugin(PeaceComponents.Navigate, height = 48, handlesClick = true) { RouteButton(it, back = false) },
    MaterialPlugin(PeaceComponents.Back, height = 48, handlesClick = true) { RouteButton(it, back = true) }
) + listOf(
    PeaceComponents.TopBar, PeaceComponents.BottomBar,
    PeaceComponents.FloatingActionButton, PeaceComponents.SnackbarHost
).map { name -> MaterialPlugin(name) { Box(it) { Children() } } }

public class MaterialPlugin internal constructor(
    override val name: String,
    height: Int = 240,
    override val handlesClick: Boolean = false,
    private val render: @Composable MaterialNode.(Modifier) -> Unit
) : CustomComposablePlugin<Unit> {
    override val compositionKey: Any get() = name
    override val probeSize = DpSize(320.dp, height.dp)
    override fun supports(component: CustomComponentScope) = true

    @Composable
    override fun extract(component: CustomComponentScope) = Unit

    @Composable
    override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) {
        Render(PeaceNode(component), modifier)
    }

    @Composable
    public fun Render(component: MaterialNode, modifier: Modifier = Modifier) {
        component.render(modifier)
    }
}
