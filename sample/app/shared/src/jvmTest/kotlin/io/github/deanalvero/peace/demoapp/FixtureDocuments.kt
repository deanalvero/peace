package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.PeaceComponents as Ui
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal typealias Creator = OperationScope
internal typealias Rc = Op

internal fun document(
    description: String,
    layout: Boolean = false,
    width: Int = 344,
    height: Int = 248,
    create: OperationScope.() -> Unit
): ByteArray = if (layout) {
    peaceLayoutDocument(description, width, height, content = create)
} else {
    peaceCanvasDocument(description, width, height, draw = create)
}

internal fun OperationScope.component(
    config: String,
    vararg strings: Pair<Int, String>,
    textIds: Map<Int, Int> = emptyMap(),
    routeOutput: Int? = null,
    modifiers: Creator.() -> Unit = {},
    content: Creator.() -> Unit = {}
) {
    val ids = strings.map { (key, value) -> key to text(value) }
    val count = ids.size + textIds.size + if (routeOutput == null) 0 else 1
    op(Rc.Custom, nodeId(), -1, text(config), count)
    for ((key, id) in ids) opProperty(key, 2, id)
    for ((key, id) in textIds) opProperty(key, 2, id)
    if (routeOutput != null) opProperty(Ui.CurrentRoute, 4, routeOutput)
    modifiers()
    op(Rc.Content, nodeId())
    content()
    end()
    end()
}

internal fun OperationScope.navigation(start: String, content: Creator.() -> Unit) {
    val route = text(start)
    bind(route, 0, "route")
    root {
        component(
            Ui.NavController,
            Ui.StartDestination to start,
            routeOutput = route,
            modifiers = { screen() },
            content = content
        )
    }
}

internal fun OperationScope.destination(route: String, title: String, content: Creator.() -> Unit) {
    component(Ui.Destination, Ui.Route to route, Ui.Title to title, content = content)
}
