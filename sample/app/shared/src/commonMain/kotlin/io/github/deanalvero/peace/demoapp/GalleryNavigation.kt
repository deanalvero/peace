package io.github.deanalvero.peace.demoapp

import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.deanalvero.peace.components.peaceComponents

internal val navigationComponents = peaceComponents { controller ->
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = controller.canPop,
            onBackCompleted = { controller.popBackStack() }
        )
    }
}
