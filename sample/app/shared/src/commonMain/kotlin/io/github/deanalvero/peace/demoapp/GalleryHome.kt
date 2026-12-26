package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GalleryHome(gallery: GalleryModel, pick: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth >= 820.dp
        Column(
            Modifier.widthIn(max = if (wide) 1080.dp else 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(if (wide) 36.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) 24.dp else 14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Peace", Modifier.semantics { heading() },
                        fontSize = if (wide) 48.sp else 36.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-1).sp
                    )
                    Text("Remote Compose gallery", color = secondary, style = MaterialTheme.typography.bodyLarge)
                }
                val uriHandler = LocalUriHandler.current
                IconButton(onClick = { uriHandler.openUri("https://github.com/deanalvero/peace") }) {
                    Icon(Icons.Filled.Code, contentDescription = "View Peace on GitHub")
                }
            }
            for (sections in GallerySection.entries.chunked(if (wide) 2 else 1)) {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    for (section in sections) {
                        SectionCard(section, wide, gallery::browse, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            HomeCard(
                SessionAnalyticsTitle, "Replay recorded sessions and visualize interactions with tap heatmaps.",
                Color(0xffffd3c2), wide, gallery::analyse
            ) { AnalyticsArt(it) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = pick, enabled = !gallery.importing, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null, Modifier.size(18.dp))
                    Text(if (gallery.importing) "Opening…" else "Import .rc", Modifier.padding(start = 8.dp))
                }
                gallery.imported?.let { document ->
                    TextButton(onClick = { gallery.show(document) }) {
                        Text(document.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    section: GallerySection,
    wide: Boolean,
    browse: (GallerySection) -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = when (section) {
        GallerySection.Remote -> Color(0xffdcd8f9)
        GallerySection.Peace -> Color(mint)
        GallerySection.Components -> Color(0xfff8d7a3)
        GallerySection.Apps -> Color(0xffc1d7fc)
    }
    HomeCard(section.title, section.description, tint, wide, { browse(section) }, modifier) { SectionArt(section, it) }
}

@Composable
private fun HomeCard(
    title: String,
    description: String,
    tint: Color,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable (Modifier) -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = tint, contentColor = pine)
    ) {
        Row(
            Modifier.fillMaxSize().padding(if (wide) 22.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            art(Modifier.size(if (wide) 110.dp else 58.dp))
            SectionText(title, description, wide, Modifier.weight(1f).padding(start = if (wide) 20.dp else 12.dp))
        }
    }
}

@Composable
private fun SectionText(title: String, description: String, wide: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, Modifier.weight(1f),
                style = if (wide) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.size(20.dp))
        }
        Text(description, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AnalyticsArt(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 128f
        val origin = Offset((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
        fun point(x: Float, y: Float) = origin + Offset(x, y) * unit
        fun block(x: Float, y: Float, w: Float, h: Float, radius: Float, color: Color) {
            drawRoundRect(color, point(x, y), Size(w, h) * unit, CornerRadius(radius * unit))
        }
        block(10f, 12f, 108f, 82f, 14f, pine)
        for ((radius, alpha) in listOf(30f to 0.35f, 20f to 0.6f, 10f to 1f)) {
            drawCircle(Color(0xfff47230), radius * unit, point(82f, 50f), alpha)
        }
        drawPath(
            Path().apply {
                moveTo(point(28f, 34f).x, point(28f, 34f).y)
                lineTo(point(56f, 53f).x, point(56f, 53f).y)
                lineTo(point(28f, 72f).x, point(28f, 72f).y)
                close()
            },
            Color(0xfffffbec)
        )
        block(10f, 106f, 108f, 6f, 3f, Color(0xfffffbec))
        block(10f, 106f, 52f, 6f, 3f, Color(0xfff47230))
        drawCircle(Color(0xfff47230), 8f * unit, point(62f, 109f))
    }
}

@Composable
private fun SectionArt(section: GallerySection, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val scale = size.minDimension / 128f
        val white = Color(0xfffffbec)
        val teal = Color(0xff41847c)
        fun block(x: Float, y: Float, w: Float, h: Float, radius: Float, color: Color) {
            drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(radius))
        }
        withTransform({
            translate((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
            scale(scale, scale, Offset.Zero)
        }) {
            when (section) {
                GallerySection.Remote -> {
                    block(10f, 14f, 108f, 100f, 18f, white)
                    block(22f, 28f, 84f, 16f, 8f, Color(mint))
                    block(22f, 28f, 52f, 16f, 8f, teal)
                    drawCircle(pine, 12f, Offset(72f, 36f))
                    block(22f, 59f, 28f, 28f, 8f, pine)
                    drawLine(white, Offset(28f, 73f), Offset(34f, 79f), 4f)
                    drawLine(white, Offset(32f, 79f), Offset(44f, 67f), 4f)
                    block(60f, 59f, 46f, 28f, 14f, pine)
                    drawCircle(Color(amber), 10f, Offset(92f, 73f))
                    block(22f, 97f, 84f, 5f, 2.5f, teal)
                }
                GallerySection.Peace -> {
                    drawCircle(Color(amber), 22f, Offset(87f, 38f))
                    drawCircle(white, 10f, Offset(28f, 38f))
                    block(12f, 36f, 40f, 9f, 5f, white)
                    block(48f, 57f, 70f, 45f, 22f, teal)
                    block(10f, 48f, 65f, 54f, 27f, pine)
                    block(5f, 81f, 118f, 24f, 12f, Color(0xff75b9bf))
                    block(22f, 87f, 30f, 4f, 2f, white)
                    block(64f, 95f, 38f, 4f, 2f, white)
                }
                GallerySection.Components -> {
                    block(12f, 18f, 104f, 40f, 12f, pine)
                    drawCircle(Color(amber), 9f, Offset(32f, 38f))
                    block(50f, 35f, 48f, 6f, 3f, white)
                    block(12f, 68f, 42f, 42f, 12f, white)
                    block(22f, 86f, 22f, 6f, 3f, pine)
                    block(30f, 78f, 6f, 22f, 3f, pine)
                    block(63f, 74f, 53f, 30f, 15f, teal)
                    drawCircle(white, 10f, Offset(100f, 89f))
                }
                GallerySection.Apps -> {
                    block(6f, 24f, 98f, 76f, 12f, teal)
                    block(12f, 30f, 86f, 64f, 8f, white)
                    block(21f, 40f, 45f, 6f, 3f, pine)
                    for (y in 56..80 step 12) block(21f, y.toFloat(), 34f, 4f, 2f, teal)
                    block(62f, 10f, 60f, 108f, 13f, pine)
                    block(68f, 16f, 48f, 96f, 9f, Color(mint))
                    drawCircle(Color(amber), 14f, Offset(92f, 46f))
                    block(76f, 68f, 32f, 5f, 2.5f, pine)
                    for (x in 78..106 step 14) drawCircle(teal, 4f, Offset(x.toFloat(), 99f))
                }
            }
        }
    }
}
