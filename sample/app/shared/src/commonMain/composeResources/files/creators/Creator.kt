package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.creator.NavigationItem
import io.github.deanalvero.peace.creator.DrawScope
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.dp

internal val ink = 0xff153d39.toInt()
internal val cream = 0xfff5f1de.toInt()
internal val amber = 0xfffcaa4d.toInt()
internal val mint = 0xffd2ece0.toInt()

internal fun Modifier.page(color: Int): Modifier =
    fillMaxSize().background(color).verticalScroll()

internal fun PeaceScope.tab(route: String, label: String, icon: DrawScope.() -> Unit) {
    NavigationItem(route, label) {
        Canvas(24.dp, 24.dp) {
            color(0xff153d39)
            stroke(2)
            icon()
        }
    }
}
