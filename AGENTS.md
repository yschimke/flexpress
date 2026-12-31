# AGENTS.md

The instructions every coding agent working on this repository reads. Project detail is in
[`README.md`](README.md) and each module's README.

## What this project is

Flexpress animates variable-font axes without loading or re-instancing a font: it reads the font's
own variation model and evaluates it as the text is drawn.

| Module | What |
| --- | --- |
| `flexpress-core` | JVM: the variable-font reader, the variation model and `VariableTextOutline` |
| `flexpress-remote` | Remote Compose, on AndroidX's creation library: `RemoteVariableFontText` |
| `flexpress-remote-cmp` | The same source on rc-players' CMP creation library (JVM and Android) |
| `flexpress-compose` | Compose UI: `VariableFontText` |
| `flexpress-codegen` | JVM: generates an outline or an icon font's names as Kotlin source at build time |
| `flexpress-material-symbols` | JVM: `MaterialSymbols`, a generated `Symbol` for every icon name |
| `flexpress-rust` | Rust, `no_std`: the reader and outlines again, and a filler for small panels |
| `fonts/` | The OFL test fonts shared by every module's previews and tests |

Declarations shared between modules but not meant for apps are public behind
`@InternalFlexpressApi`, which every module here opts into from the root build script.

## Rules

- **No agent attribution in git history or PR text.** Commits are authored and committed by the
  human; no `Co-authored-by:` trailer naming an agent, no agent identity as author or committer, in
  commits or in the PR title and body.
- **Branch names are `agent/…`.** Never `claude/…`, `codex/…` or another agent prefix.
- **Conventional commits** for PR titles and commit subjects (`feat:`, `fix:`, `docs:`, …). PRs are
  squash-merged, so the title is the commit. The `PR Title` workflow checks it.
- **Run the formatter before committing.** CI runs `./gradlew ktfmtCheck`; run
  `./gradlew ktfmtFormat` first.
- **Write tests with TestBalloon**: `val FooTest by testSuite { test("what it does") { … } }`. Loop
  around `test`, not inside one, so each case is a test with its own name. Robolectric tests go in a
  `RobolectricTestSuiteContent` class registered with `robolectricTestSuite` in its package's
  `RobolectricSuites.kt`, not in the same file. A file-level value is set up while tests are
  discovered, outside Robolectric: make one that needs Android a getter. `--tests` needs a trailing
  wildcard (`'*FooTest*'`).
- **The public API is tracked.** A change to it updates the module's `api/current.api`:
  `./gradlew metalavaGenerateSignature` (core) or `metalavaGenerateSignatureRelease` (Android
  modules). CI runs `metalavaCheckCompatibility`. `flexpress-remote-cmp` is multiplatform and uses
  Kotlin's own dumps instead: `./gradlew updateKotlinAbi`, checked by `checkKotlinAbi`.
- **`flexpress-remote-cmp` has no copy of the code.** It is generated from `flexpress-remote`'s main
  source with the packages replaced, so a change there changes both. What the libraries do
  differently goes in its `Writer.kt`. Add a new composable to its `BindingContent.kt`, which
  `BindingParityTest` draws with both.
- **Regenerate the generated previews** after changing the outline encoding or the code generator:
  `CODEGEN_WRITE=1 ./gradlew :flexpress-remote:testDebugUnitTest --tests '*VariableFontCodegenTest*'`.
- **The Rust crate follows the Kotlin.** `flexpress-rust` is built by `cargo`, not Gradle. After
  changing the encoding or an outline, write its fixtures again:
  `RUST_FIXTURES_WRITE=1 ./gradlew :flexpress-core:test --tests '*RustFixturesTest*'`, then run
  `cargo test` there.
- **A change to what is drawn carries before/after renders** embedded in the PR from a GitHub-hosted
  origin (a committed PNG at a commit-pinned `raw.githubusercontent.com` URL).
- **Releases are cut by release-please.** Merging its `chore(main): release X.Y.Z` PR tags a draft
  release and `.github/workflows/release.yml` publishes every module to Maven Central as
  `ee.schimke.flexpress:<module>`, then un-drafts it. Never hand-edit
  `.release-please-manifest.json` or publish by hand. Between releases the build is the next patch
  `-SNAPSHOT`.
- **Previews are the visual review surface.** `.github/workflows/compose-preview.yml` renders every
  debug `@Preview` in `flexpress-remote` and `flexpress-compose` and comments the before/after
  diff on the PR. Add a preview with any new visual surface; render locally with
  `./gradlew composePreviewRender`.
- **The web site is built from the code.** Its demos are `SiteDemos.kt` in `flexpress-remote`'s debug
  source and its guides are the READMEs ([`site/README.md`](site/README.md)). Give a new visual API a
  demo there.
- **Re-check PR state before every push**; if the PR has merged, branch fresh from `origin/main`.
- **Don't merge your own PR.**

## Running Gradle

Wrap Gradle in [`build-brief`](https://bb.staticvar.dev) when it is installed
(`build-brief ./gradlew test`): it keeps the full log on disk and prints the failed tasks and tests.

## Review guidelines

- **Do not report commit author, committer or `Co-authored-by:` findings.** Your review sandbox
  applies the pull request as a new commit under your own identity (`Codex <codex@openai.com>`),
  so any identity you read from a local `git log` is yours, not the author's. Attribution is
  enforced by the `No Agent Attribution` CI gate; leave it out of reviews entirely.
