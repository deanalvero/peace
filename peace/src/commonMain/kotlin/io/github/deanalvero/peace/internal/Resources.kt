package io.github.deanalvero.peace.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.EmptyHost
import io.github.deanalvero.peace.PlayerDiagnostic
import io.github.deanalvero.peace.RcFeatureDocumentScope
import io.github.deanalvero.peace.RemotePlayerHost
import kotlin.time.Instant
import kotlinx.coroutines.delay

internal class FontResource(val type: Int, val bytes: ByteArray)
internal class ThemeResource(val group: Int, val light: Int, val dark: Int, val day: Int, val night: Int)
internal class SoundResource(val bytes: ByteArray)
internal class SoundSettings(val left: Scalar, val right: Scalar, val rate: Scalar, val parameters: List<Scalar>)
internal const val NOW = -1001
internal const val LOADED = -1002

internal fun RemotePlayerHost.report(kind: DiagnosticKind, message: String, id: Int? = null) {
    diagnostic(PlayerDiagnostic(kind, message, id = id))
}

@Composable
internal fun Renderer.Resources() {
    val scene = player.scene
    DisposableEffect(player, host) {
        player.host = host
        onDispose {
            player.host = EmptyHost
            player.properties.callbacks = null
        }
    }
    SideEffect { player.properties.callbacks = callbacks.value }
    val selected = features
    DisposableEffect(player, selected) {
        player.selectedFeatures = selected
        onDispose { player.selectedFeatures = null }
    }
    val scope = remember(player, host, trustedContent) { RcFeatureDocumentScope(player, host, trustedContent) }
    for (feature in selected.features) {
        key(feature.key, feature) { feature.Install(scope) }
    }
    if (featureOverride != null) LaunchedEffect(player, selected, host) {
        val unsupported = selected.unsupportedOpcodes(scene.header.profiles)
        if (unsupported.isNotEmpty()) host.report(
            DiagnosticKind.Unsupported, "Unclaimed profile operations: $unsupported",
        )
    }
    for (id in scene.definitions.keys) {
        when (val data = player.data(id)) {
            is ShaderSpec -> if (!trustedContent) LaunchedEffect(host, data) {
                host.report(DiagnosticKind.Unsupported, "Shader disabled for untrusted content", id)
            }
            is ThemeResource -> {
                val index = if (dark) data.dark else data.light
                val color = host.themeColor(data.group, index, dark) ?: if (dark) data.night else data.day
                SideEffect { player.publish(id, color) }
            }
            is FontResource -> {
                val font = remember(host, data) { host.font(id, data.type, data.bytes.copyOf()) }
                SideEffect { player.publish(id, font) }
                if (font == null) LaunchedEffect(host, data) {
                    host.report(DiagnosticKind.Resource, "No font supplied", id)
                }
            }
        }
    }
    LaunchedEffect(player, host, player.revision) {
        for (notice in scene.notices) host.diagnostic(notice)
        player.dispatch(scene.startup, callbacks.value)
    }
    if (!player.manual && scene.wakes.isNotEmpty()) {
        LaunchedEffect(player, player.revision) {
            while (true) {
                if (player.manual) return@LaunchedEffect
                player.publish(NOW, player.clock.now().toEpochMilliseconds())
                val seconds = scene.wakes.map { player.number(it) }.filter { it > 0f }.minOrNull()
                val wait = ((seconds ?: 1f) * 1000).toLong().coerceIn(16L, if (NOW in scene.systemIds) 1000L else 86_400_000L)
                delay(wait)
            }
        }
    }
}

internal fun Wire.timeFormula(): Formula {
    val time = id()
    val op = short()
    val args = List(count(short(), 32)) { id() }
    if (op !in 0..15 || op == 13 || op in 3..5 && args.isEmpty()) fail("Invalid time attribute")
    systemIds += NOW
    return Formula { values ->
        val now = values.get(NOW) as? Long ?: 0L
        val timestamp = values.get(time) as? Long ?: now
        val base = when (op) {
            in 3..5 -> values.get(args.first()) as? Long ?: now
            14 -> values.get(LOADED) as? Long ?: now
            else -> now
        }
        val seconds = timestamp.floorDiv(1000L)
        val elapsed = (timestamp.toDouble() - base) / 1000.0
        when (op) {
            0, 3, 14 -> elapsed.toFloat()
            1, 4 -> (elapsed / 60).toFloat()
            2, 5 -> (elapsed / 3600).toFloat()
            6 -> seconds.mod(60).toFloat()
            7 -> (seconds.mod(3600) / 60).toFloat()
            8 -> (seconds.mod(86400) / 3600).toFloat()
            11 -> (seconds.floorDiv(86400) + 3).mod(7).toFloat()
            else -> {
                val date = Instant.fromEpochMilliseconds(timestamp).toString().substringBefore('T')
                val year = date.dropLast(6).toIntOrNull() ?: 0
                val month = date.takeLast(5).take(2).toInt()
                val day = date.takeLast(2).toInt()
                when (op) {
                    9 -> day
                    10 -> month - 1
                    12 -> year
                    else -> dayOfYear(year, month, day)
                }.toFloat()
            }
        }
    }
}

internal fun dayOfYear(year: Int, month: Int, day: Int): Int {
    val leap = month > 2 && year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    return day + intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)[month - 1] + if (leap) 1 else 0
}

internal fun Wire.lookup(op: Op): Formula {
    val source = id()
    if (op == Op.IdLookup) {
        val index = scalar()
        return Formula { values ->
            (values.get(source) as? IdList)?.items?.getOrNull(values.number(index).toInt()) ?: 0
        }
    }
    val key = id()
    return Formula { values ->
        val map = values.get(source) as? DataMap
        val (type, target) = map?.entries?.get(values.text(key)) ?: return@Formula 0
        when (type) {
            0 -> values.text(target)
            2 -> values.number(Scalar.reference(target))
            else -> values.int(target)
        }
    }
}

internal class DataMap(val entries: Map<String, Pair<Int, Int>>)
