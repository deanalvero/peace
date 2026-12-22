package io.github.deanalvero.peace.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.CustomComposablePlugin
import io.github.deanalvero.peace.CustomPluginRegistry

public object PeaceComponents {
    public const val Scaffold = "peace:scaffold"
    public const val TopAppBar = "peace:top-app-bar"
    public const val NavigationBar = "peace:navigation-bar"
    public const val NavigationSuiteScaffold = "peace:navigation-suite-scaffold"
    public const val NavigationItem = "peace:navigation-item"
    public const val NavController = "peace:nav-controller"
    public const val NavHost = "peace:nav-host"
    public const val Destination = "peace:destination"
    public const val Navigate = "peace:navigate"
    public const val Back = "peace:back"

    public const val TopBar = "peace:top-bar"
    public const val BottomBar = "peace:bottom-bar"
    public const val FloatingActionButton = "peace:floating-action-button"
    public const val SnackbarHost = "peace:snackbar-host"
    public const val NavigationIcon = "peace:navigation-icon"
    public const val TitleSlot = "peace:title"
    public const val Actions = "peace:actions"

    public const val Route = 1
    public const val Label = 2
    public const val Title = 3
    public const val StartDestination = 4
    public const val CurrentRoute = 5
    public const val BackLabel = 6
    public const val SelectedRoute = 7
}

public fun peaceComponents(
    controllerContent: @Composable (PeaceNavController) -> Unit = {}
): CustomPluginRegistry = CustomPluginRegistry(materialPlugins(controllerContent))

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
