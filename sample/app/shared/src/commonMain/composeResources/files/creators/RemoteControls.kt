package io.github.deanalvero.peace.demoapp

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

internal fun Creator.lookup(index: Int, labels: List<String>): Int {
    val list = 0x200000 + valueId()
    strings(list, labels)
    val result = valueId()
    op(Rc.TextLookupInt, result, list, index)
    return result
}

internal fun Creator.choice(
    name: String,
    labels: List<String> = listOf("Off", "On"),
    initial: Int = 0
): Choice {
    require(initial in labels.indices)
    val id = valueId()
    val next = valueId()
    op(Rc.IntData, id, initial)
    bind(id, 4, name)
    op(Rc.IntegerExpression, next, 0b1011, 4, id, increment, labels.size, remainder)
    return Choice(id, lookup(id, labels), next)
}

internal fun Creator.advance(choice: Choice) {
    op(Rc.SetIntExpression, 0, choice.id, 0, choice.next)
}

internal fun Creator.sum(choices: List<Choice>): Int {
    require(choices.size in 1..16)
    val tokens = buildList {
        add(choices.first().id)
        for (choice in choices.drop(1)) {
            add(choice.id)
            add(integerAdd)
        }
    }
    val result = valueId()
    op(Rc.IntegerExpression, result, (1 shl tokens.size) - 1, tokens.size, *tokens.toIntArray())
    return result
}

internal fun Creator.panel(
    color: Int = mist,
    gap: Int = 16,
    content: Creator.() -> Unit
) {
    root {
        container(Rc.Column, gap = gap, modifiers = {
            screen()
            background(color)
            padding(18, 16)
        }, content = content)
    }
}

internal fun Creator.surface(color: Int, radius: Int = 16) {
    corners(radius)
    background(color)
}

internal fun Creator.caption(title: String, color: Int = sea) {
    label(text(title), 13, 700, color, 3)
}

internal fun Creator.actionButton(
    title: Int,
    color: Int = ink,
    foreground: Int = paperWhite,
    actions: Creator.() -> Unit
) {
    container(Rc.Box, modifiers = {
        height(48)
        surface(color, 24)
        op(Rc.Ripple)
        click(title, actions = actions)
        padding(24, 0)
    }) {
        label(title, 16, 600, foreground)
    }
}

internal fun Creator.strokeIcon(
    size: Int = 24,
    color: Int = ink,
    draw: Creator.() -> Unit
) {
    drawing(size, size) {
        color(color.toLong())
        stroke(2)
        draw()
    }
}

internal fun Creator.tick() {
    line(5, 12, 10, 17)
    line(9, 17, 19, 7)
}

internal fun Creator.pin() {
    circle(12, 9, 7)
    circle(12, 9, 2)
    line(6, 13, 12, 22)
    line(18, 13, 12, 22)
}

internal fun Creator.checkMark(index: Int, mixed: Boolean = false) {
    container(Rc.State, state = index, modifiers = {
        width(24)
        height(24)
    }) {
        repeat(if (mixed) 3 else 2) { state ->
            container(Rc.Box, modifiers = {
                width(24)
                height(24)
                surface(if (state == 0) sea else ink, 6)
            }) {
                if (state == 0) {
                    container(Rc.Box, modifiers = {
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

internal fun Creator.checkboxRow(title: String, checked: Choice) {
    checkboxRow(title, checked.id, checked.description, mixed = false) { advance(checked) }
}

internal fun Creator.checkboxRow(
    title: String,
    index: Int,
    description: Int,
    mixed: Boolean,
    actions: Creator.() -> Unit
) {
    val name = text(title)
    container(Rc.Row, horizontal = 1, gap = 14, modifiers = {
        fill()
        height(54)
        surface(if (mixed) mint else paperWhite, 14)
        op(Rc.Ripple)
        click(name, role = ControlRole.Checkbox, state = description, actions = actions)
        padding(16, 0)
    }) {
        checkMark(index, mixed)
        label(name, 16, 600, ink)
    }
}

internal fun Creator.linearProgress(index: Int, maximum: Int, color: Int = sea, track: Int = 0xffbed8cd.toInt()) {
    require(maximum > 0)
    val fraction = valueId()
    expression(fraction, ref(index), maximum.f, math(4))
    container(Rc.Box, horizontal = 1, modifiers = {
        fill()
        height(10)
        surface(track, 5)
    }) {
        container(Rc.Box, modifiers = {
            op(Rc.Width, 1, ref(fraction))
            height(10)
            surface(color, 5)
        }) {}
    }
}

internal fun Creator.separator(vertical: Boolean = false) {
    container(Rc.Box, modifiers = {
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

internal fun Creator.chip(
    title: String,
    selected: Boolean = false,
    role: Int = ControlRole.Button,
    description: Int = 0,
    leading: (Creator.() -> Unit)? = null,
    actions: Creator.() -> Unit
) {
    val name = text(title)
    container(Rc.Row, gap = 6, modifiers = {
        height(48)
        surface(if (selected) ink else paperWhite, 14)
        op(Rc.Ripple)
        click(name, role = role, state = description, actions = actions)
        padding(14, 0)
    }) {
        leading?.invoke(this)
        label(name, 15, 600, if (selected) paperWhite else ink)
    }
}

internal fun Creator.selectedIndex(selection: Choice, index: Int): Int {
    val result = valueId()
    op(Rc.IntegerExpression, result, 0b1111010, 7, 1, selection.id, index, subtract, absolute, sign, subtract)
    return result
}

internal fun Creator.tabStrip(selection: Choice, titles: List<String>, scrollable: Boolean = false) {
    container(Rc.Row, horizontal = 1, modifiers = {
        fill()
        surface(paperWhite, 14)
        if (scrollable) {
            op(Rc.Scroll, 1, 0.f, ref(valueId()), ref(valueId()))
            end()
        }
    }) {
        titles.forEachIndexed { index, title ->
            val name = text(title)
            container(Rc.State, state = selectedIndex(selection, index), modifiers = {
                if (scrollable) width(110) else op(Rc.Width, 3, 1.f)
                height(52)
            }) {
                for (selected in listOf(false, true)) {
                    container(Rc.Column, modifiers = {
                        fill()
                        height(52)
                        op(Rc.Ripple)
                        click(name, role = ControlRole.Tab, state = text(if (selected) "Selected" else "Not selected")) {
                            op(Rc.SetInt, selection.id, index)
                        }
                    }) {
                        container(Rc.Box, modifiers = { height(48) }) {
                            label(name, 15, if (selected) 700 else 500, if (selected) ink else sea)
                        }
                        container(Rc.Box, modifiers = {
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
