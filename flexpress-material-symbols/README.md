# Material Symbols by name

`MaterialSymbols` has a [`Symbol`](../docs/symbols.md) for each of the 4,304 icon names in Material Symbols
2.978, so a misspelt icon does not compile:

```kotlin
MaterialSymbols.Notifications.badge(MaterialSymbols.AddCircle)
```

`add_circle` is `AddCircle`, and a name that starts with a digit gets an underscore: `3d_rotation` is
`_3dRotation`. Each property makes its symbol when read, so an app that shrinks its code keeps only the
ones it uses. The font itself is not included: bring Material Symbols Sharp and Rounded, or a subset.

The source is generated. To take a newer font's icons, replace `names.txt` with the first column of
[its `.codepoints` file](https://github.com/google/material-design-icons/tree/master/variablefont), sorted, and run

```
CODEGEN_WRITE=1 ./gradlew :flexpress-material-symbols:test
./gradlew :flexpress-material-symbols:metalavaGenerateSignature
```

For a font cut down to your own icons, generate an object with only those, from a unit test in your app, with
`SymbolNamesCodegen` in [`flexpress-codegen`](../flexpress-codegen/README.md).
