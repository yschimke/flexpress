# The web site

<https://yschimke.github.io/flexpress/>, published from `main` by
[`pages.yml`](../.github/workflows/pages.yml).

```sh
./gradlew :flexpress-remote:testDebugUnitTest --tests '*SiteDemosTest*'   # the demos' documents
pip install -r site/requirements.txt
python3 site/build.py build/site
python3 -m http.server -d build/site
```

- **Demos** are Remote Compose documents, captured from
  [`SiteDemos.kt`](../flexpress-remote/src/debug/kotlin/ee/schimke/flexpress/SiteDemos.kt). To add
  one, add it to `siteDemos` there and put `{{demo:name}}` on a page in `pages/`. The build fails if a
  demo is on no page. `{{code:name}}` shows its source, from the `// region` of the same name.
- **Controls** set the document's named values (`rememberNamedRemoteFloat("wght", …)`).
- **Guides** are this repository's READMEs, so change those. The list is `GUIDES` in `build.py`.
- **The player** is the TypeScript one in
  [rc-players](https://github.com/yschimke/rc-players/tree/main/third_party/remote-compose-player),
  pinned by commit and SHA-256 in `build.py`. `--player bundle.js` plays the demos with another build.
