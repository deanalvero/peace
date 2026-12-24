package io.github.deanalvero.peace.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun MaterialNode.RemoteScaffold(modifier: Modifier) {
    val slots = mutableMapOf<String, Int>()
    val body = mutableListOf<Int>()
    for (index in 0 until childCount) {
        val config = customChild(index)?.config
        val slot = when (config) {
            PeaceComponents.TopAppBar, PeaceComponents.TopBar -> PeaceComponents.TopBar
            PeaceComponents.NavigationBar, PeaceComponents.BottomBar -> PeaceComponents.BottomBar
            PeaceComponents.FloatingActionButton, PeaceComponents.SnackbarHost -> config
            else -> null
        }
        if (slot == null) body += index else if (slot !in slots) slots[slot] = index
    }
    Scaffold(
        modifier = modifier,
        topBar = { slots[PeaceComponents.TopBar]?.let { Child(it) } },
        bottomBar = { slots[PeaceComponents.BottomBar]?.let { Child(it) } },
        floatingActionButton = { slots[PeaceComponents.FloatingActionButton]?.let { Child(it) } },
        snackbarHost = { slots[PeaceComponents.SnackbarHost]?.let { Child(it) } }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            for (index in body) key(index) { Child(index) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MaterialNode.RemoteTopAppBar(modifier: Modifier) {
    val controller = LocalPeaceNavController.current
    val title = slot(PeaceComponents.TitleSlot)
    val icon = slot(PeaceComponents.NavigationIcon)
    val actions = slot(PeaceComponents.Actions)
    TopAppBar(
        modifier = modifier,
        title = {
            if (title != null) title.Children()
            else Text(
                text(PeaceComponents.Title) ?: LocalDestinationTitle.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (icon != null) icon.Children()
            else if (controller?.canPop == true) {
                TextButton(
                    onClick = { controller.popBackStack() },
                    modifier = tracked("back", enabled),
                    enabled = enabled
                ) {
                    Text(text(PeaceComponents.BackLabel) ?: "Back")
                }
            }
        },
        actions = { actions?.Children() }
    )
}
