package io.github.deanalvero.peace.components.core

import io.github.deanalvero.peace.components.core.PeaceComponentIds as Id
import io.github.deanalvero.peace.core.ComponentNode
import io.github.deanalvero.peace.core.ComponentSpec

public object Contracts {
    const val Version = 1

    public open class BuiltIn internal constructor(name: String) : ComponentSpec(name, Version) {
        final override fun validate(node: ComponentNode, ancestors: List<String?>) {
            val parent = ancestors.lastOrNull()
            val children = node.children
            fun requireParent(vararg valid: String) {
                require(parent != null && parent in valid) { "Expected a direct child of ${valid.joinToString()}" }
            }

            fun singleSlots(vararg names: String) {
                for (name in names) {
                    require(children.count { it.config == name } <= 1) { "Duplicate slot $name" }
                }
            }

            fun route(item: ComponentNode): String {
                val value = item.strings[Id.Route]
                require(!value.isNullOrBlank()) { "Expected a nonblank route for ${item.config}" }
                return value
            }

            when (config) {
                Id.NavController -> {
                    val destinations = children.filter { it.config == Id.Destination }
                    val routes = destinations.map(::route).toSet()
                    require(routes.size == destinations.size) { "Duplicate destination route" }
                    val start = node.strings[Id.StartDestination]
                    require(start in routes) { "Missing start destination $start" }

                    fun hosts(child: ComponentNode): Int = when (child.config) {
                        Id.NavController, Id.Destination -> 0
                        Id.NavHost -> 1
                        else -> child.children.sumOf { hosts(it) }
                    }
                    if (destinations.size != children.size) {
                        require(children.sumOf { hosts(it) } == 1) {
                            "An explicit navigation layout needs exactly one NavHost"
                        }
                    }

                    fun checkTarget(child: ComponentNode, path: String) {
                        if (child.config == Id.NavController) return
                        val location = if (child.config == Id.Destination) "$path / ${route(child)}" else path
                        if (child.config == Id.Navigate || child.config == Id.NavigationItem) {
                            val target = route(child)
                            require(target in routes) { "$location / ${child.config}: unknown route $target" }
                        }
                        child.children.forEach { checkTarget(it, location) }
                    }
                    children.forEach { checkTarget(it, start.orEmpty()) }
                }
                Id.Destination -> requireParent(Id.NavController)
                Id.NavHost, Id.Navigate, Id.Back ->
                    require(Id.NavController in ancestors) { "Missing navigation controller" }
                Id.TopBar, Id.BottomBar, Id.SnackbarHost, Id.FloatingActionButton -> requireParent(Id.Scaffold)
                Id.NavigationIcon, Id.Actions, Id.TitleSlot -> requireParent(Id.TopAppBar)
                Id.NavigationItem -> {
                    requireParent(Id.NavigationBar, Id.NavigationSuiteScaffold)
                    require(!node.strings[Id.Label].isNullOrBlank()) { "Empty item label" }
                }
                Id.NavigationBar, Id.NavigationSuiteScaffold -> {
                    val items = children.filter { it.config == Id.NavigationItem }
                    require(items.map(::route).distinct().size == items.size) { "Duplicate navigation item" }
                    require(config != Id.NavigationBar || items.size == children.size) { "Expected navigation items" }
                }
                Id.TopAppBar -> {
                    singleSlots(Id.NavigationIcon, Id.TitleSlot, Id.Actions)
                    require(children.all { it.config in listOf(Id.NavigationIcon, Id.TitleSlot, Id.Actions) }) {
                        "Unexpected top app bar child"
                    }
                }
                Id.Scaffold -> {
                    singleSlots(Id.FloatingActionButton, Id.SnackbarHost)
                    for ((wrapper, direct) in listOf(Id.TopBar to Id.TopAppBar, Id.BottomBar to Id.NavigationBar)) {
                        require(children.count { it.config == wrapper || it.config == direct } <= 1) {
                            "Duplicate slot $wrapper"
                        }
                    }
                }
            }
        }
    }

    object Controller : BuiltIn(Id.NavController) {
        val start = textInput(Id.StartDestination)
        val current = textReturn(Id.CurrentRoute, required = false)
    }

    object Destination : BuiltIn(Id.Destination) {
        val route = textInput(Id.Route)
        val title = textInput(Id.Title, required = false)
    }

    object Navigate : BuiltIn(Id.Navigate) {
        val route = textInput(Id.Route)
        val label = textInput(Id.Label, required = false)
    }

    object Back : BuiltIn(Id.Back) {
        val label = textInput(Id.Label, required = false)
    }

    object AppBar : BuiltIn(Id.TopAppBar) {
        val title = textInput(Id.Title, required = false)
        val back = textInput(Id.BackLabel, required = false)
    }

    object Item : BuiltIn(Id.NavigationItem) {
        val route = textInput(Id.Route)
        val label = textInput(Id.Label)
    }

    object Bar : BuiltIn(Id.NavigationBar) {
        val selected = textInput(Id.SelectedRoute, required = false)
    }

    object Suite : BuiltIn(Id.NavigationSuiteScaffold) {
        val selected = textInput(Id.SelectedRoute, required = false)
    }

    val scaffold = BuiltIn(Id.Scaffold)
    val host = BuiltIn(Id.NavHost)
    val top = BuiltIn(Id.TopBar)
    val bottom = BuiltIn(Id.BottomBar)
    val fab = BuiltIn(Id.FloatingActionButton)
    val snackbar = BuiltIn(Id.SnackbarHost)
    val icon = BuiltIn(Id.NavigationIcon)
    val title = BuiltIn(Id.TitleSlot)
    val actions = BuiltIn(Id.Actions)

    val all: List<ComponentSpec> get() = listOf(
        Controller, Destination, Navigate, Back, AppBar, Item, Bar, Suite,
        scaffold, host, top, bottom, fab, snackbar, icon, title, actions
    )
}
