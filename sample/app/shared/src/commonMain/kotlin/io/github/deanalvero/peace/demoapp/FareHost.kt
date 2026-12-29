package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.CustomContent
import io.github.deanalvero.peace.ReplayRcResolver
import io.github.deanalvero.peace.customComponents

internal fun resolveSampleDocument(url: String): ByteArray? =
    if (url == "sample:coach") coachDocument() else null

internal val fareDocuments = ReplayRcResolver(::resolveSampleDocument)

private val travellers: CustomContent = { modifier, children ->
    val limit = (int(Travellers.Limit.id) ?: 6).coerceIn(1, 20)
    val count = (int(Travellers.Count.id) ?: 1).coerceIn(1, limit)
    val tint = color(Travellers.Tint.id) ?: Color.White
    TravellerCounter(modifier, count, limit, tint, { returnInt(Travellers.Changed.id, it) }) { children() }
}

@Composable
fun TravellerCounter(
    modifier: Modifier = Modifier.fillMaxSize(),
    count: Int,
    limit: Int,
    tint: Color,
    onChange: (Int) -> Unit,
    children: @Composable () -> Unit = { Text("Travellers", color = Color(cream)) }
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { children() }
        StepButton(false, count > 1, tint) { onChange(count - 1) }
        Text(
            text = count.toString(),
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = tint
        )
        StepButton(true, count < limit, tint) { onChange(count + 1) }
    }
}

internal val fareComponents = customComponents(mapOf(Travellers.config to travellers))

@Composable
private fun StepButton(add: Boolean, enabled: Boolean, tint: Color, action: () -> Unit) {
    val label = if (add) "Add traveller" else "Remove traveller"
    IconButton(
        onClick = action,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label }
    ) {
        val ink = MaterialTheme.colorScheme.primary
        Canvas(Modifier.size(34.dp).background(tint.copy(alpha = if (enabled) 1f else 0.35f), CircleShape)) {
            val radius = size.width * 0.18f
            fun bar(offset: Offset) = drawLine(ink, center - offset, center + offset, 2.dp.toPx(), StrokeCap.Round)
            bar(Offset(radius, 0f))
            if (add) bar(Offset(0f, radius))
        }
    }
}
