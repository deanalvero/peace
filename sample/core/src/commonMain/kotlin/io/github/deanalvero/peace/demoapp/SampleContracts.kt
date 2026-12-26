package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.ComponentSpec

public object Travellers : ComponentSpec("travellers", childCount = 1..1) {
    val Count = intInput(1)
    val Changed = intReturn(2)
    val Limit = intInput(3)
    val Tint = colorInput(4)
}

public object LookoutComponents {
    const val Photo = "peace:lookout:photo"
    const val Picture = 1
    const val Caption = 2
    const val Frame = 3
    const val Like = "peace:lookout:like"
    const val Count = 1
    const val Tint = 2
}

public object PhotoSpec : ComponentSpec(LookoutComponents.Photo, childCount = 0..0) {
    val Picture = intInput(LookoutComponents.Picture)
    val Caption = textInput(LookoutComponents.Caption)
    val Frame = colorInput(LookoutComponents.Frame)
}

public object LikeSpec : ComponentSpec(LookoutComponents.Like, childCount = 0..0) {
    val Count = intInput(LookoutComponents.Count)
    val Tint = colorInput(LookoutComponents.Tint)
}
