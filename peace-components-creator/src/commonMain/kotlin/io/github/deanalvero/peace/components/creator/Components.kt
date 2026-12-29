package io.github.deanalvero.peace.components.creator

import io.github.deanalvero.peace.components.core.Contracts as Spec
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.MutableTextRef
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.Target
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.TextRef

public val Targets.Peace8WithComponentsV1: Target by lazy {
    Targets.Peace8WithCustomComponents(*Spec.all.toTypedArray())
}

public fun PeaceScope.NavController(
    startDestination: String,
    currentRoute: MutableTextRef? = null,
    modifier: Modifier = Modifier.fillMaxSize(),
    key: Int? = null,
    content: PeaceScope.() -> Unit
) = CustomComponent(Spec.Controller, modifier, key, {
    input(Spec.Controller.start, startDestination)
    if (currentRoute != null) bindReturn(Spec.Controller.current, currentRoute)
}, content)

public fun PeaceScope.Destination(
    route: String,
    title: String? = null,
    key: Int? = null,
    content: PeaceScope.() -> Unit
) = CustomComponent(Spec.Destination, key = key, properties = {
    input(Spec.Destination.route, route)
    if (title != null) input(Spec.Destination.title, title)
}, content = content)

public fun PeaceScope.NavHost(modifier: Modifier = Modifier.fillMaxSize()) =
    CustomComponent(Spec.host, modifier)

public fun PeaceScope.Navigate(route: String, label: String? = null, modifier: Modifier = Modifier) =
    CustomComponent(Spec.Navigate, modifier, properties = {
        input(Spec.Navigate.route, route)
        if (label != null) input(Spec.Navigate.label, label)
    })

public fun PeaceScope.Back(label: String? = null, modifier: Modifier = Modifier) =
    CustomComponent(Spec.Back, modifier, properties = {
        if (label != null) input(Spec.Back.label, label)
    })

public fun PeaceScope.Scaffold(
    modifier: Modifier = Modifier,
    topBar: (PeaceScope.() -> Unit)? = null,
    bottomBar: (PeaceScope.() -> Unit)? = null,
    floatingActionButton: (PeaceScope.() -> Unit)? = null,
    snackbarHost: (PeaceScope.() -> Unit)? = null,
    content: PeaceScope.() -> Unit
) = CustomComponent(Spec.scaffold, modifier) {
    if (topBar != null) TopBar(topBar)
    if (bottomBar != null) BottomBar(bottomBar)
    if (floatingActionButton != null) FloatingActionButton(floatingActionButton)
    if (snackbarHost != null) SnackbarHost(snackbarHost)
    content()
}

public fun PeaceScope.TopAppBar(
    title: String? = null,
    backLabel: String? = null,
    modifier: Modifier = Modifier,
    navigationIcon: (PeaceScope.() -> Unit)? = null,
    titleSlot: (PeaceScope.() -> Unit)? = null,
    actions: (PeaceScope.() -> Unit)? = null
) {
    require(title == null || titleSlot == null) { "Choose one title source" }
    CustomComponent(Spec.AppBar, modifier, properties = {
        if (title != null) input(Spec.AppBar.title, title)
        if (backLabel != null) input(Spec.AppBar.back, backLabel)
    }) {
        if (navigationIcon != null) NavigationIcon(navigationIcon)
        if (titleSlot != null) TitleSlot(titleSlot)
        if (actions != null) Actions(actions)
    }
}

public fun PeaceScope.NavigationBar(
    selectedRoute: TextRef? = null,
    modifier: Modifier = Modifier,
    content: PeaceScope.() -> Unit
) = CustomComponent(Spec.Bar, modifier, properties = {
    if (selectedRoute != null) input(Spec.Bar.selected, selectedRoute)
}, content = content)

public fun PeaceScope.NavigationSuiteScaffold(
    selectedRoute: TextRef? = null,
    modifier: Modifier = Modifier.fillMaxSize(),
    content: PeaceScope.() -> Unit
) = CustomComponent(Spec.Suite, modifier, properties = {
    if (selectedRoute != null) input(Spec.Suite.selected, selectedRoute)
}, content = content)

public fun PeaceScope.NavigationItem(
    route: String,
    label: String,
    modifier: Modifier = Modifier,
    icon: PeaceScope.() -> Unit = {}
) = NavigationItem(route, label, null, modifier, icon)

public fun PeaceScope.NavigationItem(
    route: String,
    label: String,
    key: Int?,
    modifier: Modifier = Modifier,
    icon: PeaceScope.() -> Unit = {}
) = CustomComponent(Spec.Item, modifier, key, properties = {
    input(Spec.Item.route, route)
    input(Spec.Item.label, label)
}, content = icon)

public fun PeaceScope.TopBar(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.top, content = content)

public fun PeaceScope.BottomBar(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.bottom, content = content)

public fun PeaceScope.FloatingActionButton(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.fab, content = content)

public fun PeaceScope.SnackbarHost(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.snackbar, content = content)

public fun PeaceScope.NavigationIcon(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.icon, content = content)

public fun PeaceScope.TitleSlot(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.title, content = content)

public fun PeaceScope.Actions(content: PeaceScope.() -> Unit) =
    CustomComponent(Spec.actions, content = content)
