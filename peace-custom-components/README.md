# Material components for Peace

Add `implementation(project(":peace-custom-components"))` to `commonMain.dependencies`. The module exposes Peace and uses Compose Multiplatform Material 3 and its adaptive navigation suite. The base player has no Material requirement.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.rememberRemotePlayerState
import io.github.deanalvero.peace.components.peaceComponents

private val components = peaceComponents()

@Composable
fun Screen(document: CoreDocument, modifier: Modifier = Modifier) {
    RemoteDocumentPlayer(state = rememberRemotePlayerState(document), modifier = modifier, customSupport = components)
}
```

Use a Material theme above the player. Supply a bounded viewport such as `Modifier.fillMaxSize()` for a full screen. The registry is stateless. Create it once, or use `remember` for a registry that captures host values. Merge it with existing plugins using `components + appPlugins`. The right side wins on matching names.

## Document structure

Use the AndroidX experimental layout profile (API 7 or later, mask `0x201`). Each line below represents a custom layout. The names refer to constants in `io.github.deanalvero.peace.components.PeaceComponents`. Strings in quotes represent text IDs on the wire.

```text
NavController(StartDestination = "trains", CurrentRoute = outputTextId)
  Scaffold
    TopAppBar
    NavHost
    NavigationBar
      NavigationItem(Route = "trains", Label = "Trains")
      NavigationItem(Route = "map", Label = "Map")
  Destination(Route = "trains", Title = "Timetable")
    …remote content including Navigate(Route = "seat", Label = "View seat")
  Destination(Route = "map", Title = "Station map")
    …remote content
  Destination(Route = "seat", Title = "Seat reservation")
    …remote content including Back(Label = "Return")
```

Write opcode 93, then four 32-bit words for the component ID, animation ID (usually −1), config text ID and property count. Each property contains a 16-bit key, a 16-bit type and a 32-bit value. Follow the table with modifiers, a content group (201 plus its ID), children, and two end opcodes (214). Emit referenced text data before the property table. The gallery’s [Creator](../sample/app/shared/src/commonMain/composeResources/files/creators/Creator.kt) has a working `component` writer.

| Property | Key | Wire type | Meaning |
| --- | ---: | --- | --- |
| Route | 1 | String (2) | Destination identifier or navigation target |
| Label | 2 | String (2) | Navigation item or button label |
| Title | 3 | String (2) | App bar title or destination title |
| StartDestination | 4 | String (2) | Initial route |
| CurrentRoute | 5 | Text return (4) | Optional target for the current route, including the initial route |
| BackLabel | 6 | String (2) | Localized app bar Back button text |
| SelectedRoute | 7 | String (2) | Host-controlled selection for bars outside a graph |

Use separate IDs for the route output and graph inputs. To read the output from Kotlin, bind the target as a named string and observe `state.stringState("route").value` on the same `RemotePlayerState` used by the player.

## Layout and navigation rules

* **Scaffold** accepts a direct TopAppBar and NavigationBar, or arbitrary content wrapped in TopBar and BottomBar. FloatingActionButton and SnackbarHost are optional slots for remote content. The first child for each slot wins. Remaining children share a Box with Material's inner padding applied and consumed once. Use a remote row or column for sequential content.
* **TopAppBar** takes a TitleSlot, a Title string, or the current destination's title, in that order. NavigationIcon replaces the automatic Back button. Actions supplies trailing children. These slot markers group children, so put layout and click modifiers on the children.
* **NavigationBar** uses direct NavigationItem children. Give each a unique nonblank Route and Label. Optional remote children provide a decorative icon. Outside a controller, use SelectedRoute and ordinary remote click actions to update selection. Inside one, tapping selects the route and dispatches the item's click actions once. Undeclared targets are disabled.
* **NavigationSuiteScaffold** takes the same items directly and places its remaining children in the content area. A viewport at least 600 dp wide and 480 dp high gets a collapsed rail. Smaller panes get a compact bottom bar. Put a Scaffold with a TopAppBar and NavHost inside the suite and omit the fixed NavigationBar.
* **NavController** scopes a graph to one player subtree. Direct Destination children are declarations. Each holds remote content for a distinct, nonblank route. The first declaration wins, and an absent or unknown start route selects the first valid destination. An empty graph displays nothing. Changes to the route set or start route reset the stack.
* **NavHost** renders the active destination's children. Without an explicit layout, NavController supplies a host automatically. Destination and NavigationItem are metadata wrappers. Put sizing, visibility and styling on the actual content. A host outside a graph shows its own children. Remote variables belong to the player. Compose saveable state is keyed by route.
* **Navigate** and **Back** render Material buttons. Supply Label or remote children. They dispatch any attached click action after navigation. The controller rejects unknown routes and never pops its root. Revisiting a route pops to it. A tab selection replaces the previous tab and detail history, so Back returns to the start.

`PeaceNavController` is a small common Compose controller with string routes. It does not implement AndroidX Navigation graphs, deep links, arguments, or platform history. Inside a plugin, read `LocalPeaceNavController.current` and call `navigate(route)`, `select(route)`, or `popBackStack()` from event handlers. The composable passed to `peaceComponents { controller -> … }` can install a platform Back handler while `controller.canPop` is true. See [GalleryNavigation.kt](../sample/app/shared/src/commonMain/kotlin/io/github/deanalvero/peace/demoapp/GalleryNavigation.kt). The optional Android comparison uses [an adapter](../sample/app/androidApp/src/main/kotlin/io/github/deanalvero/peace/demoapp/OfficialNavigation.kt) for the embedded AndroidX Compose player in the sample app only.

## Try the documents

Run `./gradlew :sample:app:desktopApp:run`. The gallery separates examples by the support they need.

The documents in **Peace examples** run without a custom component registry. **Custom components** includes two independent Material controls alongside Fares and Lookout.

* [Top app bar](../sample/app/shared/src/commonMain/composeResources/files/creators/TopBar.kt) updates the title and action slots when you save a route.
* [Navigation bar](../sample/app/shared/src/commonMain/composeResources/files/creators/BottomBar.kt) changes selection using a text property and document click actions.

**Full-screen apps** launches a document in the available window. Use the top-right **Exit full screen** control to open the preview. **Creator** displays the Kotlin source and **Export .rc** saves the document. You can also expand the Android **Official** comparison. Switching between full screen and preview preserves the current destination.

* [Rail timetable](../sample/app/shared/src/commonMain/composeResources/files/creators/Timetable.kt) switches between three fixed tabs.
* [Island guide](../sample/app/shared/src/commonMain/composeResources/files/creators/IslandGuide.kt) keeps the same route while the player changes width.
* [Ticket office](../sample/app/shared/src/commonMain/composeResources/files/creators/TicketOffice.kt) opens nested details and demonstrates two ways to go back.
