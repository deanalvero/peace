package io.github.deanalvero.peace.internal

import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.session.RecordedAction
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget

internal interface PlayerSession {
    fun beginAction(name: String): RecordedAction? = null

    fun allowsDocument(document: CoreDocument): Boolean = true

    val positions: ComponentPositions

    fun observe(dark: Boolean): Modifier

    fun attach(player: Playback, scope: SessionScope)

    fun detach(player: Playback, scope: SessionScope) = Unit

    fun changed(target: StateTarget, value: Any?, input: InputOptions? = null)

    fun restarted()

    fun overflowed(target: StateTarget, pixels: Int)

    suspend fun sync(target: StateTarget, read: () -> Any, restore: suspend (Any) -> Unit)
}

internal class SessionScope(
    private val session: PlayerSession,
    val id: String,
    private val components: ComponentIndex,
    private val origin: List<Int> = emptyList()
) {
    fun observe(dark: Boolean): Modifier = if (id.isEmpty()) session.observe(dark) else Modifier

    fun attach(player: Playback) = session.attach(player, this)

    fun detach(player: Playback) = session.detach(player, this)

    fun beginAction(name: String): RecordedAction? = session.beginAction(name)

    fun restarted() = session.restarted()

    fun overflowed(id: Int, pixels: Int) = session.overflowed(StateTarget(StateKind.Scroll, id, scope = this.id), pixels)

    fun changed(kind: StateKind, id: Int, value: Any?, key: String? = null) {
        val input = if (kind == StateKind.Variable) components.input(id) else null
        session.changed(StateTarget(kind, id, key, this.id), value, input)
    }

    suspend fun sync(
        kind: StateKind, id: Int, key: String? = null, read: () -> Any, restore: suspend (Any) -> Unit
    ) = session.sync(StateTarget(kind, id, key, this.id), read, restore)

    fun repeated(node: Node, index: Int) =
        SessionScope(session, child("${node.id}:$index"), components, origin(node) + index)

    fun permits(document: CoreDocument): Boolean = session.allowsDocument(document)

    fun nested(node: Node, scene: Scene) =
        SessionScope(session, child(node.id.toString()), scene.components, origin(node))

    fun scrollId(scroll: Attribute.Scroll): Int = components.scrollId(scroll)

    fun track(node: Node, part: String = "", responds: Boolean? = null): Modifier = track(node, node.id, part, responds)

    fun track(area: ClickArea): Modifier = track(area, area.id, "", null)

    private fun track(source: Any, id: Int, part: String, responds: Boolean?): Modifier {
        val component = components.find(source, id) ?: return Modifier
        val key = component.key.copy(part = part.ifEmpty { null }, scope = this.id)
        val tracked = TrackedComponent(key, origin + component.order, responds ?: component.responds)
        return Modifier.trackComponent(session.positions, tracked)
    }

    private fun child(name: String) = if (id.isEmpty()) name else "$id/$name"

    private fun origin(node: Node) = origin + (components.find(node, node.id)?.order ?: 0)
}
