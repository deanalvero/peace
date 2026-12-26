package io.github.deanalvero.peace.demoapp

import android.annotation.SuppressLint
import android.graphics.Bitmap
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.core.RcResolver
import androidx.compose.remote.core.RemoteClock
import androidx.compose.remote.core.RemoteContext
import androidx.compose.remote.core.events.Event
import androidx.compose.remote.core.events.EventHandler
import androidx.compose.remote.core.events.EventManager
import androidx.compose.remote.core.events.EventRouter
import androidx.compose.remote.core.operations.FloatExpression
import androidx.compose.remote.core.operations.Theme
import androidx.compose.remote.core.operations.layout.managers.RcDocLayout
import androidx.compose.remote.player.compose.ExperimentalRemotePlayerApi
import androidx.compose.remote.player.compose.RemoteComposePlayerFlags
import androidx.compose.remote.player.compose.custom.ComposeCustomSupport
import androidx.compose.remote.player.compose.impl.RemoteComposePlayer
import androidx.compose.remote.player.core.RemoteDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap

@OptIn(ExperimentalRemotePlayerApi::class)
@SuppressLint("RestrictedApi")
internal object AndroidOfficialRenderer : OfficialRenderer {
    init {
        RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = true
    }

    override fun open(
        bytes: ByteArray,
        client: ExampleClient,
        resolve: (String) -> ByteArray?
    ): @Composable (Modifier, Boolean) -> Unit {
        val clock = GalleryClock()
        val document = try {
            RemoteDocument(bytes.inputStream(), clock)
        } catch (error: Exception) {
            throw IllegalArgumentException("AndroidX could not open this example. " + error.message.orEmpty(), error)
        }
        if (client.usesEmbeddedPlayer) {
            return { modifier, _ ->
                OfficialEmbeddedPlayer(document.document, modifier, client.integration.usesMaterialComponents)
            }
        }
        val host = OfficialHost(document, client, clock, RcResolver { resolve(it) })
        return { modifier, debug -> host.Render(modifier, debug) }
    }
}

@SuppressLint("RestrictedApi")
private class GalleryClock(private val system: RemoteClock = RemoteClock.SYSTEM) : RemoteClock by system {
    private var held: Long? = null

    override fun millis(): Long = held ?: system.millis()

    override fun snapshot(millis: Long?): RemoteClock.TimeSnapshot = system.snapshot(millis ?: held)

    fun toggle(): String {
        held = if (held == null) system.millis() else null
        return if (held == null) "Pause" else "Resume"
    }
}

@SuppressLint("RestrictedApi")
@OptIn(ExperimentalRemotePlayerApi::class)
private class OfficialHost(
    private val document: RemoteDocument,
    private val client: ExampleClient,
    private val clock: GalleryClock,
    private val resolver: RcResolver
) : OfficialInput, CoreDocument.SoundEngine {
    private val core = document.document
    private val support = ComposeCustomSupport()
    private val context get() = support.getRemoteContext()
    private val integration = client.integration
    private val sounds = mutableMapOf<Int, Int>()
    private var theme by mutableIntStateOf(if (integration == Integration.Theme) Theme.LIGHT else Theme.UNSPECIFIED)
    private var checkedIn = false
    private var attached: RemoteContext? = null

    init {
        core.addIdActionListener { id, _ -> action(id) }
        if (integration == Integration.Sound) core.setSoundEngine(this)
        if (integration == Integration.Fare) {
            support.addDelegate(Travellers.config) { state, parent ->
                val limit = (state.intProps[Travellers.Limit.id] ?: 6).coerceIn(1, 20)
                val output = state.intProps[Travellers.Changed.id] ?: return@addDelegate
                val initial = parent?.getInteger(105) ?: state.intProps[Travellers.Count.id] ?: 1
                var count by remember(state) { mutableIntStateOf(initial.coerceIn(1, limit)) }
                TravellerCounter(
                    count = count,
                    limit = limit,
                    tint = state.intProps[Travellers.Tint.id]?.let { Color(it) } ?: Color.White,
                    onChange = { next ->
                        count = next
                        val child = (core.getComponent(80) as? RcDocLayout)?.childDocument
                        child?.remoteComposeState?.overrideInteger(output, next)
                        parent?.setNamedIntegerOverride("USER:count", next)
                    }
                )
            }
        }
        if (integration == Integration.Lookout) {
            support.addDelegate(LookoutComponents.Photo) { state, parent ->
                val id = state.intProps[LookoutComponents.Picture] ?: return@addDelegate
                val caption = state.stringProps[LookoutComponents.Caption] ?: return@addDelegate
                val frame = state.intProps[LookoutComponents.Frame] ?: return@addDelegate
                val bitmap = core.remoteComposeState.getFromId(id) as? Bitmap
                val image = remember(bitmap) { bitmap?.asImageBitmap() }
                PhotoCard(image, caption, Color(frame), onClick = documentClick(parent, state.componentId))
            }
            support.addDelegate(LookoutComponents.Like) { state, parent ->
                val count = state.intProps[LookoutComponents.Count] ?: return@addDelegate
                val tint = state.intProps[LookoutComponents.Tint] ?: return@addDelegate
                LikeButton(count, Color(tint), onClick = documentClick(parent, state.componentId))
            }
        }
    }

    private fun documentClick(parent: RemoteContext?, componentId: Int): (() -> Unit)? {
        if (parent == null) return null
        return { core.performClick(parent, componentId, "") }
    }

    @Composable
    fun Render(modifier: Modifier, debug: Boolean) {
        OfficialSurface(modifier, integration, this) { surface ->
            RemoteComposePlayer(
                document = document,
                modifier = surface,
                theme = theme,
                clock = clock,
                debugMode = if (debug) 1 else 0,
                rcResolver = resolver,
                customSupport = support,
                onNamedAction = { name, value, updater ->
                    when (name) {
                        "checkIn" -> {
                            checkedIn = !checkedIn
                            updater.setUserLocalString("label", if (checkedIn) "Checked in" else "Check in")
                        }
                        "weigh" -> if (value is FloatArray) client.showWeights(value)
                        "inspectNote" -> if (value is Int) playSound(value)
                    }
                }
            )
        }
        SideEffect {
            val current = context
            if (current != null && current !== attached) {
                attached = current
                when (integration) {
                    Integration.Sensor -> current.overrideFloat(26, 100f)
                    Integration.Signal -> current.eventManager.registerRouter(2, ArrowRouter())
                    else -> Unit
                }
            }
        }
    }

    private fun action(id: Int) {
        val current = context ?: return
        when (integration) {
            Integration.Week -> {
                val values = client.riders(id) ?: return
                val target = core.remoteComposeState.getFloats(0x200040) ?: return
                if (target.size != values.size) return
                values.copyInto(target)
                refreshList()
                current.setNamedIntegerOverride("USER:week", id)
            }
            Integration.Clock -> if (id == 1) current.setNamedStringOverride("USER:button", clock.toggle())
            Integration.Sensor -> if (id == 5 || id == 100 || id == 500) current.overrideFloat(26, id.toFloat())
            Integration.Theme -> if (id == 9001) theme = if (theme == Theme.LIGHT) Theme.DARK else Theme.LIGHT
            Integration.Luggage -> if (id in 9010..9012) {
                val weights = core.remoteComposeState.getDynamicFloats(0x200040) ?: return
                val index = id - 9010
                weights[index] = current.getFloat(80 + index)
                refreshList()
            }
            Integration.Map -> when (id) {
                1 -> transform(0.8f, 0f)
                2 -> transform(1.25f, 0f)
                3 -> transform(1f, 30f)
            }
            else -> Unit
        }
    }

    private fun refreshList() {
        core.remoteComposeState.markVariableDirty(0x200040)
        core.operations.forEach { if (it is FloatExpression) it.markDirty() }
    }

    override fun loadSound(soundId: Int, data: ByteArray) {
        sounds[soundId] = data.size
    }

    override fun playSound(soundId: Int) {
        val description = noteDescription(soundId, sounds[soundId] ?: return) ?: return
        context?.setNamedStringOverride("USER:request", description)
    }

    override fun tap(position: Offset) {
        context?.let { core.onClick(it, position.x, position.y) }
    }

    override fun doubleTap(position: Offset) {
        context?.let { core.onDoubleClick(it, position.x, position.y) }
    }

    override fun hold(position: Offset) {
        context?.let { core.onLongPress(it, position.x, position.y) }
    }

    override fun arrow(code: Int) {
        val current = context ?: return
        current.eventManager.dispatchEvent(current, core, GalleryEvent(2, 0x101, floatArrayOf(code.toFloat())))
    }

    override fun drag(position: Offset, down: Boolean) {
        val current = context ?: return
        if (integration == Integration.Divider) {
            current.setNamedFloatOverride("USER:divider", position.x.coerceIn(29f, 315f))
        } else {
            val event = GalleryEvent(1, if (down) 2 else 10, floatArrayOf(0f, position.x, position.y))
            core.operations.forEach {
                if (it is EventHandler && it.matchesEvent(event.type)) it.onEvent(current, core, event)
            }
        }
    }

    override fun transform(zoom: Float, rotation: Float) {
        val current = context ?: return
        current.setNamedFloatOverride("USER:scale", (current.getFloat(60) * zoom).coerceIn(0.6f, 3f))
        current.setNamedFloatOverride("USER:heading", (current.getFloat(61) + rotation) % 360f)
    }
}

@SuppressLint("RestrictedApi")
private class GalleryEvent(private val kind: Int, private val filter: Int, private val values: FloatArray) : Event {
    override fun getType() = kind
    override fun getMetadata() = filter
    override fun getData() = values
}

@SuppressLint("RestrictedApi")
private class ArrowRouter : EventRouter {
    private val handlers = mutableSetOf<EventHandler>()

    override fun registerHandler(eventHandler: EventHandler) {
        handlers.add(eventHandler)
    }

    override fun routeEvent(context: RemoteContext, document: CoreDocument, event: Event): Int {
        handlers.forEach { it.onEvent(context, document, event) }
        return EventManager.STATUS_UNHANDLED
    }
}
