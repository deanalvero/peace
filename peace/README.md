# Peace 0.1.0

A Kotlin Multiplatform + Compose Multiplatform player for a subset of the Remote Compose binary format. The same Kotlin implementation runs on Android, Desktop JVM, iOS arm64 (device and simulator), browser JS and browser Wasm. This module uses the project's existing Compose Runtime, UI and Foundation artifacts.

## Play a document

Decode each new byte array once. Handle `DocumentException` at the loading boundary. Its `offset` identifies the byte where decoding failed. Pass a decoded document to any number of players. Each player owns its state and draws independently.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer

@Composable
fun Ticket(document: CoreDocument, modifier: Modifier = Modifier) {
    RemoteDocumentPlayer(
        document = document,
        documentWidth = 344,
        documentHeight = 248,
        modifier = modifier,
        onNamedAction = { name, _, state ->
            if (name == "checkIn") state.setUserLocalString("label", "Checked in")
        },
    )
}
```

Use `CoreDocument.decode(bytes)` or `RemoteDocument(bytes).document`.

The public types are in `io.github.deanalvero.peace`.

## Demo and checks

The sample in `:sample:app:shared` loads two offline files from `composeResources/files`. They were generated with the reference RemoteComposeBuffer and checked with its Java reader.

```sh
./gradlew :peace:jvmTest :peace:jsBrowserTest :peace:wasmJsBrowserTest
./gradlew :sample:app:desktopApp:run
```

## Protocol references

The wire format and behavioral reference are the supplied AndroidX Remote Compose sources, including Operations.java, Header.java, PaintBundle.java, and the embedded Compose player. AndroidX is developed by the Android Open Source Project under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0). No AndroidX Remote Compose artifacts are required.
