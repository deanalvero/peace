package io.github.deanalvero.peace.demoapp

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deanalvero.peace.ColorProperty
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.CustomComposablePlugin
import io.github.deanalvero.peace.CustomPluginRegistry
import io.github.deanalvero.peace.IntProperty
import io.github.deanalvero.peace.StringProperty

private data class Photo(val picture: State<Int>, val caption: State<String>, val frame: State<Color>)

private object PhotoPlugin : CustomComposablePlugin<Photo> {
    override val name = LookoutComponents.Photo
    override val handlesClick = true
    private val picture = IntProperty(LookoutComponents.Picture, -1)
    private val caption = StringProperty(LookoutComponents.Caption)
    private val frame = ColorProperty(LookoutComponents.Frame)

    override fun supports(component: CustomComponentScope) =
        component.hasProperty(picture) && component.hasProperty(caption) && component.hasProperty(frame)

    @Composable
    override fun extract(component: CustomComponentScope) = Photo(
        component.intState(picture),
        component.textState(caption),
        component.colorState(frame)
    )

    @Composable
    override fun Content(data: Photo, component: CustomComponentScope, modifier: Modifier) {
        val image = component.imageState(data.picture.value)
        PhotoCard(image.value, data.caption.value, data.frame.value, modifier, component.onClick)
    }
}

private data class Like(val count: State<Int>, val tint: State<Color>)

private object LikePlugin : CustomComposablePlugin<Like> {
    override val name = LookoutComponents.Like
    override val handlesClick = true
    private val count = IntProperty(LookoutComponents.Count)
    private val tint = ColorProperty(LookoutComponents.Tint)

    override fun supports(component: CustomComponentScope) =
        component.hasProperty(count) && component.hasProperty(tint)

    @Composable
    override fun extract(component: CustomComponentScope) =
        Like(component.intState(count), component.colorState(tint))

    @Composable
    override fun Content(data: Like, component: CustomComponentScope, modifier: Modifier) =
        LikeButton(data.count.value, data.tint.value, modifier, component.onClick)
}

private val photoComponents = CustomPluginRegistry(PhotoPlugin)
private val likeComponents = CustomPluginRegistry(listOf(LikePlugin), fallback = fareComponents)

internal val lookoutComponents = photoComponents + likeComponents
internal val galleryComponents = lookoutComponents + navigationComponents

@Composable
fun PhotoCard(
    image: ImageBitmap?,
    caption: String,
    frame: Color,
    modifier: Modifier = Modifier.fillMaxSize(),
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(16.dp)
    val colors = CardDefaults.cardColors(containerColor = frame, contentColor = Color(cream))
    val content: @Composable ColumnScope.() -> Unit = {
        Crossfade(image, Modifier.weight(1f).fillMaxWidth()) { picture ->
            if (picture != null) Image(
                bitmap = picture,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None
            )
        }
        Text(caption, Modifier.padding(14.dp, 7.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
    if (onClick == null) Card(modifier, shape, colors, content = content)
    else Card(onClick, modifier, shape = shape, colors = colors, content = content)
}

@Composable
fun LikeButton(count: Int, tint: Color, modifier: Modifier = Modifier.fillMaxSize(), onClick: (() -> Unit)?) {
    val colors = ButtonDefaults.filledTonalButtonColors(containerColor = tint, contentColor = Color(ink))
    FilledTonalButton(onClick = { onClick?.invoke() }, modifier = modifier, enabled = onClick != null, colors = colors) {
        Icon(Icons.Rounded.Favorite, contentDescription = null, Modifier.size(18.dp))
        Text(count.toString(), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
    }
}
