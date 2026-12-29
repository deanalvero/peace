package io.github.deanalvero.peace.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private class Item(
    val scope: MaterialNode,
    val route: String,
    val label: String,
    val selected: Boolean,
    val enabled: Boolean,
    val onClick: () -> Unit
) {
    @Composable
    fun Icon() {
        if (scope.childCount > 0) scope.Children()
        else Text(label.take(1), Modifier.clearAndSetSemantics {})
    }

    @Composable
    fun Label() = Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun MaterialNode.items(): List<Item> {
    val controller = LocalPeaceNavController.current
    val entries = (0 until childCount).mapNotNull { customChild(it) }
        .filter { it.config == PeaceComponents.NavigationItem }
    val routes = mutableListOf<String?>()
    for (entry in entries) routes += entry.text(PeaceComponents.Route)
    val selected = controller?.stack?.lastOrNull { it in routes } ?: text(PeaceComponents.SelectedRoute)
    val seen = mutableSetOf<String>()
    val items = mutableListOf<Item>()
    for ((index, item) in entries.withIndex()) {
        val route = routes[index] ?: continue
        val label = item.text(PeaceComponents.Label) ?: continue
        if (route.isBlank() || label.isBlank() || !seen.add(route)) continue
        val available = enabled && item.enabled && (controller?.hasRoute(route) ?: true)
        items += Item(item, route, label, selected == route, available) {
            if (available) {
                controller?.select(route)
                item.click()
            }
        }
    }
    return items
}

@Composable
internal fun MaterialNode.RemoteNavigationBar(modifier: Modifier) {
    val items = items()
    NavigationBar(modifier = modifier) {
        for (item in items) key(item.route) {
            NavigationBarItem(
                selected = item.selected,
                onClick = item.onClick,
                modifier = item.scope.slotModifier().then(item.scope.tracked(enabled = item.enabled)),
                enabled = item.enabled,
                icon = { item.Icon() },
                label = { item.Label() }
            )
        }
    }
}

@Composable
internal fun MaterialNode.RemoteNavigationSuite(modifier: Modifier) {
    val items = items()
    val body = (0 until childCount).filter { customChild(it)?.config != PeaceComponents.NavigationItem }
    BoxWithConstraints(modifier) {
        val type = when {
            items.isEmpty() -> NavigationSuiteType.None
            maxWidth >= 600.dp && maxHeight >= 480.dp -> NavigationSuiteType.WideNavigationRailCollapsed
            else -> NavigationSuiteType.ShortNavigationBarCompact
        }
        NavigationSuiteScaffold(
            navigationSuiteType = type,
            navigationItems = {
                for (item in items) key(item.route) {
                    NavigationSuiteItem(
                        navigationSuiteType = type,
                        selected = item.selected,
                        onClick = item.onClick,
                        modifier = item.scope.slotModifier().then(item.scope.tracked(enabled = item.enabled)),
                        enabled = item.enabled,
                        icon = { item.Icon() },
                        label = { item.Label() }
                    )
                }
            }
        ) {
            for (index in body) key(index) { Child(index) }
        }
    }
}
