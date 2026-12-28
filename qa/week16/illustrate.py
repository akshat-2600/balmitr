"""Embed five operator-reviewed images in a portable, printable role manual."""
import argparse
import base64
import html
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
STEMS = ("01-home", "02-offline", "03-synced", "04-analytics", "05-family")
STYLE = """
body {max-width: 44rem; margin: auto; padding: 2rem; color: #173941; font: 17px/1.5 sans-serif}
h1,h2 {color: #006452; break-after: avoid}
figure {text-align: center; break-inside: avoid; margin: 1.4rem 0}
img {max-height: 105mm; max-width: 100%}
figcaption {font-size: .92em}
@page {size: A4; margin: 16mm}
@media print {body {font-size: 11pt; padding: 0}}
"""


def picture(folder, stem, caption):
    matches = [p for p in folder.iterdir() if p.stem == stem and p.suffix.lower() in {".jpg", ".jpeg", ".png"}]
    if len(matches) != 1 or not matches[0].is_file():
        raise ValueError(f"Expected one JPEG or PNG for {stem}")
    path = matches[0]
    if path.stat().st_size > 8 * 1024 * 1024:
        raise ValueError(f"Resize {stem} to under 8 MiB")
    data = path.read_bytes()
    if data.startswith(b"\x89PNG\r\n\x1a\n"):
        kind = "png"
    elif data.startswith(b"\xff\xd8\xff"):
        kind = "jpeg"
    else:
        raise ValueError(f"Unexpected file format for {stem}")
    payload = base64.b64encode(data).decode("ascii")
    return (f'<figure><img src="data:image/{kind};base64,{payload}" alt="{caption}">'
            f'<figcaption>{caption}</figcaption></figure>')


def render(folder):
    parts = ['<!doctype html><html lang="en"><meta charset="utf-8"><title>BalMitr user manual</title>',
             f"<style>{STYLE}</style><body>"]
    count = 0
    for line in (ROOT / "docs/submission/manual.md").read_text(encoding="utf8").splitlines():
        if not line.strip():
            continue
        if line.startswith("Figure "):
            count += 1
            if count > len(STEMS) or not line.startswith(f"Figure {count} — "):
                raise ValueError("Check manual figure order")
            parts.append(picture(folder, STEMS[count - 1], html.escape(line)))
        else:
            tag = "h1" if line.startswith("# ") else "h2" if line.startswith("## ") else "p"
            content = html.escape(re.sub(r"^#{1,2} ", "", line))
            parts.append(f"<{tag}>{content}</{tag}>")
    if count != len(STEMS):
        raise ValueError("Missing manual figures")
    return "\n".join(parts + ["</body></html>"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--photos", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    if output.is_relative_to(ROOT) or output.suffix.lower() != ".html":
        parser.error("Choose a new HTML file outside the repository")
    document = render(args.photos)
    with output.open("x", encoding="utf8") as stream:
        stream.write(document)


if __name__ == "__main__":
    main()
