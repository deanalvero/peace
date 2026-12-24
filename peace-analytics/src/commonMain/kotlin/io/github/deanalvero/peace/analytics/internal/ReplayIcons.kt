package io.github.deanalvero.peace.analytics.internal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

internal object ReplayIcons {
    val Play by icon("M8 5V19L19 12Z")
    val Pause by icon("M6 19H10V5H6ZM14 5V19H18V5Z")
    val Stop by icon("M6 6H18V18H6Z")
    val Rewind by icon("M11 18V6L2.5 12ZM20 18V6L11.5 12Z")
    val FastForward by icon("M4 18L12.5 12L4 6ZM13 6V18L21.5 12Z")
    val PreviousEvent by icon("M6 6H8V18H6ZM18 6V18L9.5 12Z")
    val NextEvent by icon("M16 6H18V18H16ZM6 6V18L14.5 12Z")

    private fun icon(path: String) = lazy {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
            .build()
    }
}
