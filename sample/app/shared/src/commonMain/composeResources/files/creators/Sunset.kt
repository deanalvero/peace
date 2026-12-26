package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceCanvasDocument

internal fun sunset() = peaceCanvasDocument("Sunset over a fjord with mountains and a cabin") {
    paper(0xfff6c17e)
    color(0xfffff1c5)
    circle(235, 78, 46)
    pill(26, 49, 109, 6)
    pill(69, 40, 44, 5)
    pill(278, 22, 40, 4)

    color(0xffdd7847)
    oval(-25, 83, 198, 192)
    oval(132, 105, 308, 161)
    color(0xff92534a)
    oval(198, 84, 444, 208)
    oval(-99, 66, 99, 242)

    color(0xff317c71)
    rect(0, 134, 344, 248)
    color(0xffffd395)
    pill(199, 142, 67, 5)
    pill(218, 152, 54, 4)
    pill(205, 161, 43, 3)
    pill(230, 174, 26, 3)
    color(0xff78b3a1)
    pill(86, 154, 39, 2)
    pill(179, 190, 48, 2)
    pill(292, 146, 32, 2)

    color(0xff153d39)
    oval(-142, 140, 156, 250)
    oval(-108, 194, 225, 324)
    oval(167, 191, 500, 309)
    repeat(5) { pill(4 + it * 14, 82 + (it % 3) * 11, 12, 96) }
    color(0xffde6336)
    rect(82, 123, 119, 151)
    rect(89, 105, 94, 119)
    color(0xff153d39)
    pill(77, 115, 47, 10)
    color(0xffffdf96)
    rect(90, 131, 98, 139)
    rect(103, 131, 111, 139)
}
