package io.github.deanalvero.peace.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deanalvero.peace.BitmapLoader
import io.github.deanalvero.peace.ComposeCustomSupport
import io.github.deanalvero.peace.RcResolver
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.TypefaceResolver
import io.github.deanalvero.peace.analytics.internal.HeatGrid
import io.github.deanalvero.peace.analytics.internal.RecordedScreen
import io.github.deanalvero.peace.analytics.internal.toImage
import io.github.deanalvero.peace.session.DocumentReplay
import io.github.deanalvero.peace.session.PlayerEnvironment
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

@Immutable
public data class HeatmapColors(val ramp: List<Color>, val content: Color) {
    init {
        require(ramp.size >= 2) { "A heatmap needs at least two colors" }
    }
}

public object HeatmapDefaults {
    public val Ramp: List<Color> = listOf(
        Color(0xfffbd3bd), Color(0xfff8a67d), Color(0xfff47230), Color(0xffb94a12), Color(0xff6e2a08)
    )

    public fun colors(ramp: List<Color> = Ramp, content: Color = Color(0xff1d1d1b)): HeatmapColors =
        HeatmapColors(ramp, content)
}

@Stable
public class HeatmapState(public val data: HeatmapData) {
    public var expanded: Boolean by mutableStateOf(true)
    public var showText: Boolean by mutableStateOf(false)
    public var notShown: Int by mutableIntStateOf(0)
        private set
    public val isReady: Boolean get() = !isLocating && backdrop != null

    internal val replay = DocumentReplay(data.payload, data.opened).apply {
        update(0, data.layout + listOfNotNull(data.navigation))
    }
    internal var heat: ImageBitmap? by mutableStateOf(null)
        private set
    internal var backdrop: ImageBitmap? by mutableStateOf(null)
    private var isLocating by mutableStateOf(true)
    private var extraHeight by mutableIntStateOf(0)

    internal val environment: PlayerEnvironment
        get() = data.opened.environment.run { if (expanded) copy(height = height + extraHeight) else this }

    internal suspend fun followOverflow() {
        snapshotFlow { if (expanded) replay.verticalOverflow else 0 }.collect { overflow ->
            val base = data.opened.environment
            if (!base.isRenderable) return@collect
            val limit = minOf(base.maximumHeight - base.height, base.height * (MaxExpansion - 1))
            extraHeight = (extraHeight.toLong() + overflow).coerceIn(0L, limit.toLong()).toInt()
        }
    }

    internal suspend fun followLayout(colors: HeatmapColors) {
        snapshotFlow { replay.layoutVersion to environment }.collectLatest { (_, environment) ->
            isLocating = true
            if (!environment.isRenderable) return@collectLatest
            val points = locateTaps()
            notShown = data.taps.size - points.size
            heat = withContext(Dispatchers.Default) {
                HeatGrid(environment.width, environment.height, points, HeatRadius * environment.density).toImage(colors.ramp)
            }
            isLocating = false
        }
    }

    private fun locateTaps(): List<Offset> = data.taps.groupBy { it.component }.flatMap { (component, taps) ->
        val placement = replay.locate(component.matcher(data.query.mergeRows)) ?: return@flatMap emptyList()
        taps.map { placement.at(it.u, it.v) }.filter { placement.visible.inflate(1f).contains(it) }
    }

    private companion object {
        const val MaxExpansion = 8
        const val HeatRadius = 12f
    }
}

@Composable
public fun rememberHeatmapState(data: HeatmapData): HeatmapState = remember(data) { HeatmapState(data) }

@Composable
public fun Heatmap(
    state: HeatmapState,
    modifier: Modifier = Modifier,
    customSupport: ComposeCustomSupport? = null,
    bitmapLoader: BitmapLoader? = null,
    typefaceResolver: TypefaceResolver? = null,
    rcResolver: RcResolver? = null,
    colors: HeatmapColors = HeatmapDefaults.colors()
) {
    LaunchedEffect(state) { state.followOverflow() }
    LaunchedEffect(state, colors) { state.followLayout(colors) }
    val environment = state.environment
    val count = state.data.taps.size
    val description = if (count == 1) "Heatmap of 1 tap" else "Heatmap of $count taps"
    RecordedScreen(environment, description, modifier) {
        val block = if (state.showText) Size(1f, 1f) else HiddenTextBlock * environment.density
        CapturedContent(block, onCaptured = { state.backdrop = it }) {
            RemoteDocumentPlayer(
                state = state.replay.state,
                modifier = Modifier.fillMaxSize(),
                bitmapLoader = bitmapLoader,
                typefaceResolver = typefaceResolver,
                customSupport = customSupport,
                rcResolver = rcResolver,
                darkTheme = environment.dark
            )
        }
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {}) {
            state.backdrop?.let { drawBackdrop(it) }
            state.heat?.let { drawStretched(it) }
        }
    }
}

@Composable
public fun HeatmapLegend(modifier: Modifier = Modifier, colors: HeatmapColors = HeatmapDefaults.colors()) {
    val style = TextStyle(color = colors.content, fontSize = 12.sp)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("Fewer taps", style = style)
        Spacer(
            Modifier.size(120.dp, 10.dp).drawBehind {
                drawRoundRect(Brush.horizontalGradient(colors.ramp), cornerRadius = CornerRadius(size.height / 2))
            }
        )
        BasicText("More taps", style = style)
    }
}

private val HiddenTextBlock = Size(24f, 8f)
private const val MaxCaptureSize = 4096

@Composable
private fun CapturedContent(block: Size, onCaptured: (ImageBitmap) -> Unit, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val redraws = remember { Channel<Unit>(Channel.CONFLATED) }
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    LaunchedEffect(layer) {
        for (redraw in redraws) currentOnCaptured(layer.toImageBitmap())
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer().drawWithContent {
            val target = IntSize(
                ceil(size.width / block.width).toInt().coerceIn(1, MaxCaptureSize),
                ceil(size.height / block.height).toInt().coerceIn(1, MaxCaptureSize)
            )
            val horizontal = target.width / size.width
            val vertical = target.height / size.height
            layer.record(target) {
                scale(horizontal, vertical, pivot = Offset.Zero) { this@drawWithContent.drawContent() }
            }
            redraws.trySend(Unit)
        }
    ) {
        content()
    }
}

private fun DrawScope.drawBackdrop(image: ImageBitmap) {
    drawStretched(image, ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
    drawRect(Color.White.copy(alpha = 0.45f))
}

private fun DrawScope.drawStretched(image: ImageBitmap, filter: ColorFilter? = null) {
    drawImage(
        image,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        colorFilter = filter,
        filterQuality = FilterQuality.Medium
    )
}
