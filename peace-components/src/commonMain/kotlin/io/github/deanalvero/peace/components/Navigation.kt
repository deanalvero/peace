package io.github.deanalvero.peace.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.session.NavigationStateKey

@Stable
public class PeaceNavController internal constructor(
    private val routes: Set<String>,
    public val startDestination: String
) {
    internal var stack by mutableStateOf(listOf(startDestination))
        private set

    public val currentRoute: String get() = stack.last()
    public val canPop: Boolean get() = stack.size > 1

    internal fun restore(saved: List<String>) {
        if (saved.firstOrNull() == startDestination && saved.all { it in routes }) stack = saved
    }

    public fun hasRoute(route: String): Boolean = route in routes

    public fun navigate(route: String): Boolean {
        if (!hasRoute(route) || route == currentRoute) return false
        val index = stack.indexOf(route)
        stack = if (index < 0) stack + route else stack.take(index + 1)
        return true
    }

    public fun select(route: String): Boolean {
        if (!hasRoute(route) || route == currentRoute) return false
        stack = if (route == startDestination) listOf(route) else listOf(startDestination, route)
        return true
    }

    public fun popBackStack(): Boolean {
        if (!canPop) return false
        stack = stack.dropLast(1)
        return true
    }

    internal companion object {
        fun saver(routes: Set<String>, start: String) = listSaver<PeaceNavController, String>(
            save = { it.stack },
            restore = { saved -> PeaceNavController(routes, start).apply { restore(saved) } }
        )
    }
}

public val LocalPeaceNavController = compositionLocalOf<PeaceNavController?> { null }

private val LocalDestination = compositionLocalOf<MaterialNode?> { null }
internal val LocalDestinationTitle = compositionLocalOf { "" }

@Composable
internal fun MaterialNode.RemoteNavController(
    modifier: Modifier,
    controllerContent: @Composable (PeaceNavController) -> Unit
) {
    val destinations = linkedMapOf<String, MaterialNode>()
    val layout = mutableListOf<Int>()
    for (index in 0 until childCount) {
        val child = customChild(index)
        if (child?.config == PeaceComponents.Destination) {
            val route = child.text(PeaceComponents.Route)
            if (!route.isNullOrBlank() && route !in destinations) destinations[route] = child
        } else {
            layout += index
        }
    }
    val routes = destinations.keys.toSet()
    val start = text(PeaceComponents.StartDestination)?.takeIf { it in routes } ?: routes.firstOrNull()
    if (start == null) {
        Box(modifier)
        return
    }
    val controller = rememberSaveable(
        componentId, routes, start, saver = PeaceNavController.saver(routes, start)
    ) { PeaceNavController(routes, start) }
    RecordedState(NavigationStateKey, { controller.stack }, controller::restore)
    val route = controller.currentRoute
    val destination = destinations.getValue(route)
    if (enabled && !isReplay) {
        LaunchedEffect(componentId, route) { returnText(PeaceComponents.CurrentRoute, route) }
    }

    CompositionLocalProvider(
        LocalPeaceNavController provides controller,
        LocalDestination provides destination,
        LocalDestinationTitle provides (destination.text(PeaceComponents.Title) ?: route)
    ) {
        if (enabled && !isReplay) controllerContent(controller)
        key(componentId, routes, start) {
            Box(modifier) {
                if (layout.isEmpty()) {
                    RemoteNavHost(Modifier)
                } else {
                    for (index in layout) key(index) { Child(index) }
                }
            }
        }
    }
}

@Composable
internal fun MaterialNode.RemoteNavHost(modifier: Modifier) {
    val route = LocalPeaceNavController.current?.currentRoute
    val destination = LocalDestination.current
    Box(modifier) {
        if (route == null || destination == null) {
            Children()
        } else {
            val holder = rememberSaveableStateHolder()
            holder.SaveableStateProvider(route) {
                CompositionLocalProvider(LocalDestination provides null) { destination.Children() }
            }
        }
    }
}

@Composable
internal fun MaterialNode.RouteButton(modifier: Modifier, back: Boolean) {
    val controller = LocalPeaceNavController.current
    val route = text(PeaceComponents.Route).orEmpty()
    val label = text(PeaceComponents.Label) ?: if (back) "Back" else route
    val available = enabled && controller != null &&
        (if (back) controller.canPop else controller.hasRoute(route))
    Button(
        onClick = {
            if (available) {
                if (back) controller.popBackStack() else controller.navigate(route)
                click()
            }
        },
        modifier = modifier.then(tracked(enabled = available)),
        enabled = available
    ) {
        if (childCount == 0) Text(label) else Children()
    }
}
