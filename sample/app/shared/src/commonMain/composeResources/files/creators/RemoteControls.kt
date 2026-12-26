package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.IntRef
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.MutableIntRef
import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.fraction
import io.github.deanalvero.peace.creator.lookup
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.ref
import io.github.deanalvero.peace.creator.toggle

internal val paperWhite = 0xfffffdf7.toInt()
internal val sea = 0xff286b60.toInt()
internal val mist = 0xffe6f2ec.toInt()
internal val lavender = 0xffe9e6fa.toInt()

internal object ControlRole {
    const val Button = 0
    const val Checkbox = 1
    const val Switch = 2
    const val Radio = 3
    const val Tab = 4
    const val Image = 5
}

private const val integerAdd = 0x10001
private const val subtract = 0x10002
private const val absolute = 0x10010
private const val sign = 0x10014
private const val increment = 0x10011
private const val remainder = 0x10005

internal class Choice(val id: Int, val description: Int, val next: Int)

internal fun OperationScope.lookup(index: Int, labels: List<String>): Int {
    val list = 0x200000 + valueId()
    strings(list, labels)
    val result = valueId()
    op(Op.TextLookupInt, result, list, index)
    return result
}

internal fun OperationScope.choice(
    name: String,
    labels: List<String> = listOf("Off", "On"),
    initial: Int = 0
): Choice {
    require(initial in labels.indices)
    val id = valueId()
    val next = valueId()
    op(Op.IntData, id, initial)
    bind(id, 4, name)
    op(Op.IntegerExpression, next, 0b1011, 4, id, increment, labels.size, remainder)
    return Choice(id, lookup(id, labels), next)
}

internal fun OperationScope.advance(choice: Choice) {
    setIntExpression(choice.id, choice.next)
}

internal fun OperationScope.sum(choices: List<Choice>): Int {
    require(choices.size in 1..16)
    val tokens = buildList {
        add(choices.first().id)
        for (choice in choices.drop(1)) {
            add(choice.id)
            add(integerAdd)
        }
    }
    val result = valueId()
    op(Op.IntegerExpression, result, (1 shl tokens.size) - 1, tokens.size, *tokens.toIntArray())
    return result
}

internal fun OperationScope.panel(
    color: Int = mist,
    gap: Int = 16,
    content: OperationScope.() -> Unit
) {
    root {
        Column(gap = gap, modifiers = {
            screen()
            background(color)
            padding(18, 16)
        }, content = content)
    }
}

internal fun OperationScope.surface(color: Int, radius: Int = 16) {
    corners(radius)
    background(color)
}

internal fun OperationScope.caption(title: String, color: Int = sea) {
    Text(title, 13, 700, color, 3)
}

internal fun OperationScope.actionButton(
    title: Int,
    color: Int = ink,
    foreground: Int = paperWhite,
    actions: OperationScope.() -> Unit
) {
    Box(modifiers = {
        height(48)
        surface(color, 24)
        ripple()
        click(title, actions = actions)
        padding(24, 0)
    }) {
        Text(title, 16, 600, foreground)
    }
}

internal fun OperationScope.strokeIcon(
    size: Int = 24,
    color: Int = ink,
    draw: OperationScope.() -> Unit
) {
    drawing(size, size) {
        color(color.toLong())
        stroke(2)
        draw()
    }
}

internal fun OperationScope.tick() {
    line(5, 12, 10, 17)
    line(9, 17, 19, 7)
}

internal fun OperationScope.pin() {
    circle(12, 9, 7)
    circle(12, 9, 2)
    line(6, 13, 12, 22)
    line(18, 13, 12, 22)
}

internal fun OperationScope.checkMark(index: Int, mixed: Boolean = false) {
    StateLayout(state = index, modifiers = {
        width(24)
        height(24)
    }) {
        repeat(if (mixed) 3 else 2) { state ->
            Box(modifiers = {
                width(24)
                height(24)
                surface(if (state == 0) sea else ink, 6)
            }) {
                if (state == 0) {
                    Box(modifiers = {
                        width(20)
                        height(20)
                        surface(paperWhite, 4)
                    }) {}
                } else {
                    strokeIcon(color = paperWhite) {
                        if (mixed && state == 1) line(5, 12, 19, 12) else tick()
                    }
                }
            }
        }
    }
}

internal fun OperationScope.checkboxRow(title: String, checked: Choice) {
    checkboxRow(title, checked.id, checked.description, mixed = false) { advance(checked) }
}

internal fun OperationScope.checkboxRow(
    title: String,
    index: Int,
    description: Int,
    mixed: Boolean,
    actions: OperationScope.() -> Unit
) {
    val name = text(title)
    Row(horizontal = 1, gap = 14, modifiers = {
        fill()
        height(54)
        surface(if (mixed) mint else paperWhite, 14)
        ripple()
        click(name, role = ControlRole.Checkbox, state = description, actions = actions)
        padding(16, 0)
    }) {
        checkMark(index, mixed)
        Text(name, 16, 600, ink)
    }
}

internal fun OperationScope.linearProgress(index: Int, maximum: Int, color: Int = sea, track: Int = 0xffbed8cd.toInt()) {
    require(maximum > 0)
    val fraction = valueId()
    expression(fraction, ref(index), maximum.f, math(4))
    Box(horizontal = 1, modifiers = {
        fill()
        height(10)
        surface(track, 5)
    }) {
        Box(modifiers = {
            op(Op.Width, 1, ref(fraction))
            height(10)
            surface(color, 5)
        }) {}
    }
}

internal fun OperationScope.separator(vertical: Boolean = false) {
    Box(modifiers = {
        if (vertical) {
            width(1)
            height(54)
        } else {
            fill()
            height(1)
        }
        background(0xff91b4aa.toInt())
    }) {}
}

internal fun OperationScope.chip(
    title: String,
    selected: Boolean = false,
    role: Int = ControlRole.Button,
    description: Int = 0,
    leading: (OperationScope.() -> Unit)? = null,
    actions: OperationScope.() -> Unit
) {
    val name = text(title)
    Row(gap = 6, modifiers = {
        height(48)
        surface(if (selected) ink else paperWhite, 14)
        ripple()
        click(name, role = role, state = description, actions = actions)
        padding(14, 0)
    }) {
        leading?.invoke(this)
        Text(name, 15, 600, if (selected) paperWhite else ink)
    }
}

internal fun OperationScope.selectedIndex(selection: Choice, index: Int): Int {
    val result = valueId()
    op(Op.IntegerExpression, result, 0b1111010, 7, 1, selection.id, index, subtract, absolute, sign, subtract)
    return result
}

internal fun OperationScope.tabStrip(selection: Choice, titles: List<String>, scrollable: Boolean = false) {
    Row(horizontal = 1, modifiers = {
        fill()
        surface(paperWhite, 14)
        if (scrollable) {
            horizontalScroll()
        }
    }) {
        titles.forEachIndexed { index, title ->
            val name = text(title)
            StateLayout(state = selectedIndex(selection, index), modifiers = {
                if (scrollable) width(110) else weightWidth()
                height(52)
            }) {
                for (selected in listOf(false, true)) {
                    Column(modifiers = {
                        fill()
                        height(52)
                        ripple()
                        click(name, role = ControlRole.Tab, state = text(if (selected) "Selected" else "Not selected")) {
                            setInt(selection.id, index)
                        }
                    }) {
                        Box(modifiers = { height(48) }) {
                            Text(name, 15, if (selected) 700 else 500, if (selected) ink else sea)
                        }
                        Box(modifiers = {
                            width(64)
                            height(4)
                            if (selected) surface(sea, 2)
                        }) {}
                    }
                }
            }
        }
    }
}

internal fun PeaceScope.checkboxRow(title: String, checked: MutableIntRef) {
    val state = lookup(checked, listOf("Not packed", "Packed"))
    val next = toggle(checked)
    Row(
        Modifier.fillMaxWidth().height(54.dp).corners(14.dp).background(paperWhite).ripple()
            .semantics {
                contentDescription(title)
                role = ControlRole.Checkbox
                stateDescription = state
            }
            .onClick { setInt(checked, next) }
            .padding(16.dp, 0.dp),
        horizontal = 1,
        gap = 14.dp
    ) {
        val size = Modifier.width(24.dp).height(24.dp)
        StateLayout(checked, size) {
            Box(size.corners(6.dp).background(sea)) {
                Box(Modifier.width(20.dp).height(20.dp).corners(4.dp).background(paperWhite)) {}
            }
            Box(size.corners(6.dp).background(ink)) {
                Canvas(24.dp, 24.dp) {
                    color(paperWhite.toLong())
                    stroke(2)
                    line(5, 12, 10, 17)
                    line(9, 17, 19, 7)
                }
            }
        }
        Text(title, 16, 600, ink)
    }
}

internal fun PeaceScope.linearProgress(index: IntRef, maximum: Int, color: Int, track: Int) {
    val fraction = fraction(index, maximum)
    Box(Modifier.fillMaxWidth().height(10.dp).corners(5.dp).background(track), horizontal = 1) {
        Box(Modifier.fillMaxWidth(fraction).height(10.dp).corners(5.dp).background(color)) {}
    }
}
