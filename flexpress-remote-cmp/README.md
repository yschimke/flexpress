# Remote Compose, for the Compose Multiplatform creation library

[`flexpress-remote`](../flexpress-remote/README.md) for documents made with rc-players' creation
library, `ee.schimke.composeai:rc-creation-compose` 5.0.0 or later, instead of AndroidX's
`remote-creation-compose`. It makes documents on Android and on a plain JVM, such as a server or a
desktop app.

```kotlin
implementation("ee.schimke.flexpress:flexpress-remote-cmp:<version>")
```

```kotlin
import ee.schimke.flexpress.VariableFont
import ee.schimke.flexpress.cmp.RemoteVariableFontText

val font = VariableFont.parse(fontBytes)

val document = captureCommonRemoteDocument(RemoteCreationDisplayInfo(400, 200, 160)) {
  RemoteVariableFontText(
    text = "Hello",
    font = font,
    axes = mapOf("wght" to weight), // rc-players' RemoteFloats
    fontSize = 32.rdp,
  )
}
```

| If you write documents with | Use | Package |
| --- | --- | --- |
| AndroidX's `androidx.compose.remote.creation.compose` | `flexpress-remote` | `ee.schimke.flexpress` |
| rc-players' `ee.schimke.composeai.rccreation.compose` | `flexpress-remote-cmp` | `ee.schimke.flexpress.cmp` |

`flexpress-remote` is an addition to AndroidX's library and changes nothing in it. The two can be in
one app: they share `flexpress-core`, whose fonts, outlines and symbols work with both.

Everything in `flexpress-remote`'s guide works here by the same name, the
[text effects](../flexpress-remote/README.md#text-effects-with-a-remotestring) included.
`RemoteVariableFontPathWarpText` takes a Compose `Path`, so on the JVM it also needs Skia's native
library, which Compose Multiplatform's `compose.desktop.currentOs` brings.

## One source

This module has no code of its own for the text, effects and symbols: `generateCmpBinding` copies
`flexpress-remote`'s source when it is built, with AndroidX's packages replaced by rc-players'. What
the two libraries' document writers do differently is in
[`Writer.kt`](src/shared/kotlin/ee/schimke/flexpress/cmp/Writer.kt).

`BindingParityTest` makes the same documents with both and checks that they hold the same
operations, and draw the same pixels in AndroidX's View player.

## Not here yet

- **iOS and Wasm**, which rc-players' library has: `flexpress-core` shapes text with the JVM's
  Unicode classes.
- **Generated code**: [`flexpress-codegen`](../flexpress-codegen/README.md) writes composables for
  AndroidX's library. An outline it works out (`VariableTextOutline`) works here too.
