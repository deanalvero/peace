package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Argb
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.add
import io.github.deanalvero.peace.creator.bitmap
import io.github.deanalvero.peace.creator.color
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.lookup
import io.github.deanalvero.peace.creator.namedInt
import io.github.deanalvero.peace.creator.peaceDocument
import io.github.deanalvero.peace.creator.selectImage
import io.github.deanalvero.peace.creator.toggle
import kotlin.math.abs

private const val viewWidth = 104
private const val viewHeight = 44

private fun fjord(night: Boolean) = IntArray(viewWidth * viewHeight) { offset ->
    val x = offset % viewWidth
    val y = offset / viewWidth
    val near = 14 + minOf(abs(x - 14), abs(x - 96)) / 2
    val far = 8 + minOf(abs(x - 38), abs(x - 72) + 3) / 2
    val light = (x - 55) * (x - 55) + (y - 9) * (y - 9) <= 25
    val lamp = y == 29 && x in 82..98 step 4
    when {
        y >= 31 && abs(x - 55) < 6 && y % 3 == 0 -> if (night) 0xffd8dcc4 else 0xfffff2ca
        y >= 31 -> if (night) 0xff1b3f57 else 0xff629e99
        y >= near -> if (night && lamp) 0xfffcaa4d else if (night) 0xff0a1f2b else 0xff153d39
        y >= far -> if (night) 0xff17364a else 0xff367571
        light -> if (night) 0xfff1efd8 else 0xfffff2ca
        night -> if ((x * 7 + y * 13) % 61 == 0) 0xffd2ece0 else 0xff0e2536
        y < 10 -> 0xffa9d5d0
        else -> 0xffd2ece0
    }.toInt()
}

internal fun lookout() = peaceDocument(
    description = "A photo and a like button drawn by the app",
    target = Targets.Peace8WithCustomComponents(PhotoSpec, LikeSpec)
) {
    val photos = listOf(false, true).map { bitmap(viewWidth, viewHeight, fjord(it)) }
    val view = namedInt("view", 0)
    val likes = namedInt("likes", 12)
    val picture = selectImage(view, photos)
    val caption = lookup(view, listOf("Aurlandsfjord at noon", "Aurlandsfjord at midnight"))
    val accent = color(Argb(amber))
    val next = toggle(view)
    val more = add(likes, 1)

    Column(
        modifier = Modifier.fillMaxWidth().height(248.dp).background(cream).padding(16.dp, 14.dp),
        gap = 10.dp
    ) {
        CustomComponent(
            spec = PhotoSpec,
            key = 100,
            modifier = Modifier.fillMaxWidth().height(168.dp)
                .semantics { contentDescription("Change the view") }
                .onClick { setInt(view, next) },
            properties = {
                input(PhotoSpec.Picture, picture)
                input(PhotoSpec.Caption, caption)
                input(PhotoSpec.Frame, Argb(ink))
            }
        )
        Row(modifier = Modifier.fillMaxWidth().height(42.dp), horizontal = 6) {
            Text("Tap the view", 16, 600, ink)
            CustomComponent(
                spec = LikeSpec,
                key = 102,
                modifier = Modifier.width(104.dp).height(42.dp)
                    .semantics { contentDescription("Like this view") }
                    .onClick { setInt(likes, more) },
                properties = {
                    input(LikeSpec.Count, likes)
                    input(LikeSpec.Tint, accent)
                }
            )
        }
    }
}
