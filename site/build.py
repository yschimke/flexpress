#!/usr/bin/env python3
"""Builds the Flexpress web site into a directory.

  ./gradlew :flexpress-remote:testDebugUnitTest --tests '*SiteDemosTest*'
  python3 site/build.py build/site

The first writes the documents for the demos, and the second everything else. `site/pages/*.html` are
the pages with demos. In them,

  {{demo:NAME}}  is the document NAME, playing, with a control for each value it takes
  {{size:NAME}}  is the size of that document
  {{code:NAME}}  is its source: the `// region NAME` in SiteDemos.kt
  {{version}}    is the last release

The guides are the repository's own READMEs (GUIDES below), so there is one copy of each. A link in
one to another guide goes to its page, and any other link to the file on GitHub.
"""

import argparse
import hashlib
import html
import json
import pathlib
import posixpath
import re
import shutil
import textwrap
import urllib.request

import markdown
from pygments import highlight
from pygments.formatters import HtmlFormatter
from pygments.lexers import KotlinLexer

SITE = pathlib.Path(__file__).resolve().parent
REPO = SITE.parent
GITHUB = "https://github.com/yschimke/flexpress"
DEMOS = REPO / "flexpress-remote/build/site-demos"
SAMPLES = REPO / "flexpress-remote/src/debug/kotlin/ee/schimke/flexpress/SiteDemos.kt"

# The TypeScript Remote Compose player, as built and committed in rc-players: a commit, and the
# SHA-256 of the file there.
PLAYER_COMMIT = "b61c85b6f9236636ee90eada43733f107320907b"
PLAYER_SHA256 = "ad0893060a0040c268e013069dc388def4d12be1fb79881e25a6071673368227"
PLAYER = (
    f"https://raw.githubusercontent.com/yschimke/rc-players/{PLAYER_COMMIT}"
    "/third_party/remote-compose-player/dist/bundle.js"
)

# The guides, in the order of the menu: the file, its page, and its name in the menu.
GUIDES = [
    ("flexpress-remote/README.md", "remote-compose.html", "Remote Compose"),
    ("flexpress-remote-cmp/README.md", "remote-compose-cmp.html", "Remote Compose (CMP)"),
    ("flexpress-compose/README.md", "compose-ui.html", "Compose UI"),
    ("docs/symbols.md", "symbols-guide.html", "Symbols"),
    ("flexpress-material-symbols/README.md", "symbol-names.html", "Symbol names"),
    ("flexpress-codegen/README.md", "build-time.html", "Build-time outlines"),
    ("flexpress-rust/README.md", "rust.html", "Rust"),
    ("README.md", "overview.html", "Limitations"),
]
GUIDE_PAGES = {source: page for source, page, _ in GUIDES}
# A module's directory is its README.
GUIDE_PAGES.update({posixpath.dirname(s): p for s, p, _ in GUIDES if s.endswith("/README.md")})

# The pages with demos: the file in site/pages, its title, and its name in the menu.
PAGES = [
    ("index.html", "Flexpress: animate variable fonts in Compose", "Text"),
    ("symbols.html", "Symbols · Flexpress", "Symbols"),
    ("effects.html", "Effects · Flexpress", "Effects"),
]


def player():
    with urllib.request.urlopen(PLAYER) as response:
        bundle = response.read()
    if (found := hashlib.sha256(bundle).hexdigest()) != PLAYER_SHA256:
        raise SystemExit(f"{PLAYER} has SHA-256 {found}, not {PLAYER_SHA256}")
    return bundle


def kotlin(source):
    return '<div class="code">' + highlight(source, KotlinLexer(), HtmlFormatter()) + "</div>"


def regions(source):
    """Each `// region NAME` of a Kotlin file, without the annotations that every composable has."""
    found = {}
    for name, body in re.findall(r"// region (\S+)\n(.*?)\n// endregion", source, re.S):
        body = re.sub(r"^@(Composable|RemoteComposable|SuppressLint\(.*\))\n", "", body, flags=re.M)
        found[name] = textwrap.dedent(body).strip() + "\n"
    return found


def kilobytes(size):
    return f"{size / 1000:.1f} KB" if size < 10_000 else f"{size / 1000:.0f} KB"


def control(demo, c):
    ident = f"{demo['name']}-{c['name']}"
    label = html.escape(c["label"])
    if "characters" in c:
        return (
            f'<label class="control text" for="{ident}"><span>{label}</span>'
            f'<input id="{ident}" type="text" data-name="{c["name"]}" maxlength="{c["maxLength"]}"'
            f' data-characters="{html.escape(c["characters"])}" value="{html.escape(c["value"])}"'
            ' autocomplete="off" autocapitalize="characters" spellcheck="false"></label>'
        )
    return (
        f'<label class="control" for="{ident}"><span>{label}</span>'
        f'<input id="{ident}" type="range" data-name="{c["name"]}" min="{c["min"]}" max="{c["max"]}"'
        f' step="{c["step"]}" value="{c["value"]}"><output for="{ident}">{c["value"]}</output></label>'
    )


def demo_html(demo):
    size = f"{demo['width']} / {demo['height']}"
    description = html.escape(demo["description"])
    controls = "".join(control(demo, c) for c in demo["controls"])
    if controls:
        controls = f'<div class="controls">{controls}</div>'
    return (
        f'<figure class="demo" id="demo-{demo["name"]}" data-src="demos/{demo["name"]}.rc"'
        f' data-width="{demo["width"]}" data-height="{demo["height"]}"'
        f'{" data-moves" if demo["moves"] else ""}>'
        f'<div class="stage" role="img" aria-label="{description}"'
        f' style="aspect-ratio: {size}; --ratio: {demo["width"] / demo["height"]:.3f}"></div>'
        f"{controls}</figure>"
    )


def fill(page, demos, code):
    """Replaces a page's placeholders; one that names nothing is an error."""
    # The last release, not the version this checkout would publish.
    version = json.loads((REPO / ".release-please-manifest.json").read_text())["."]
    page = page.replace("{{version}}", version)

    def replacement(match):
        kind, name = match.groups()
        if kind == "demo":
            return demo_html(demos[name])
        if kind == "size":
            return kilobytes(demos[name]["bytes"])
        return kotlin(code[name])

    return re.sub(r"\{\{(demo|code|size):([\w-]+)\}\}", replacement, page)


def guide(source, out):
    """A Markdown file of the repository as HTML, with its links and pictures made to work here."""
    text = (REPO / source).read_text()
    if source == "README.md":
        # The rest of it introduces the repository, which the home page does here.
        text = "# Limitations\n" + re.search(
            r"^## Limitations\n(.*?)(?=^## )", text, re.S | re.M
        ).group(1).replace("\n### ", "\n## ")
    base = posixpath.dirname(source)

    def link(match):
        attribute, target = match.groups()
        if "://" in target or target.startswith("#"):
            return match.group(0)
        path, hash_, anchor = html.unescape(target).partition("#")
        path = posixpath.normpath(posixpath.join(base, path))
        if attribute == "src":
            copy = out / "guide" / path
            copy.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy(REPO / path, copy)
            return f'src="guide/{path}"'
        if not (REPO / path).exists():
            raise SystemExit(f"{source} links to {path}, which does not exist")
        if path in GUIDE_PAGES:
            return f'href="{GUIDE_PAGES[path]}{hash_}{anchor}"'
        kind = "tree" if (REPO / path).is_dir() else "blob"
        return f'href="{GITHUB}/{kind}/main/{path}{hash_}{anchor}"'

    body = markdown.markdown(
        text,
        extensions=["fenced_code", "codehilite", "tables", "toc", "sane_lists"],
        extension_configs={
            "codehilite": {"css_class": "code", "guess_lang": False},
            "toc": {"permalink": "#", "permalink_title": "Link to this section"},
        },
    )
    body = re.sub(r'(href|src)="([^"]*)"', link, body)
    body = body.replace("<img ", '<img loading="lazy" ')
    return body.replace("<table>", '<div class="table"><table>').replace(
        "</table>", "</table></div>"
    )


def menu(current):
    items = [(page, name) for page, _, name in PAGES] + [(GUIDES[0][1], "Guides")]
    if current in GUIDE_PAGES.values():
        current = GUIDES[0][1]
    links = "".join(
        f'<a href="{page}"{" aria-current=page" if page == current else ""}>{name}</a>'
        for page, name in items
    )
    return links + f'<a href="{GITHUB}">GitHub</a>'


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--player", type=pathlib.Path, help="a player's bundle.js to use, not the pinned one"
    )
    parser.add_argument("out", type=pathlib.Path)
    args = parser.parse_args()
    out = args.out
    documents = sorted(DEMOS.glob("*.json"))
    if not documents:
        raise SystemExit(f"{DEMOS} is empty. Run SiteDemosTest first: see the top of this file.")

    if out.exists():
        shutil.rmtree(out)
    shutil.copytree(SITE / "assets", out / "assets")
    (out / "assets/player.js").write_bytes(args.player.read_bytes() if args.player else player())
    fonts = REPO / "fonts"
    shutil.copy(fonts / "res/raw/roboto_flex.ttf", out / "assets/roboto-flex.ttf")
    shutil.copy(fonts / "licenses/RobotoFlex-OFL.txt", out / "assets/roboto-flex-OFL.txt")
    (out / "assets/code.css").write_text(HtmlFormatter(style="native").get_style_defs(".code"))
    (out / ".nojekyll").touch()

    demos = {}
    (out / "demos").mkdir()
    for file in documents:
        demos[file.stem] = json.loads(file.read_text())
        shutil.copy(file.with_suffix(".rc"), out / "demos")
    code = regions(SAMPLES.read_text())
    template = (SITE / "template.html").read_text()

    def write(page, title, body, classes, scripts):
        text = template
        values = {
            "title": html.escape(title),
            "menu": menu(page),
            "body": body,
            "classes": classes,
            "scripts": scripts,
        }
        for key, value in values.items():
            text = text.replace("{{" + key + "}}", value)
        (out / page).write_text(text)

    scripts = (
        '<script src="assets/player.js" defer></script><script src="assets/site.js" defer></script>'
    )
    shown = set()
    for page, title, _ in PAGES:
        source = (SITE / "pages" / page).read_text()
        shown.update(re.findall(r"\{\{demo:([\w-]+)\}\}", source))
        write(page, title, fill(source, demos, code), page.removesuffix(".html"), scripts)
    if missing := demos.keys() - shown:
        raise SystemExit(f"No page shows these demos: {', '.join(sorted(missing))}")

    for source, page, name in GUIDES:
        side = "".join(
            f'<a href="{p}"{" aria-current=page" if p == page else ""}>{n}</a>'
            for _, p, n in GUIDES
        )
        body = (
            f'<div class="guide"><nav class="side" aria-label="Guides">{side}</nav>'
            f'<article class="prose">{guide(source, out)}'
            f'<p class="source"><a href="{GITHUB}/blob/main/{source}">This page on GitHub</a></p>'
            "</article></div>"
        )
        write(page, f"{name} · Flexpress", body, "guides", "")


if __name__ == "__main__":
    main()
