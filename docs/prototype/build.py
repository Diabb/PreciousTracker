#!/usr/bin/env python3
"""Bundle docs/prototype/ into a single self-contained HTML file."""
from pathlib import Path

ROOT = Path(__file__).resolve().parent
html = (ROOT / "index.html").read_text(encoding="utf-8")
css = (ROOT / "styles.css").read_text(encoding="utf-8")
i18n = (ROOT / "i18n.js").read_text(encoding="utf-8")
app = (ROOT / "app.js").read_text(encoding="utf-8")

bundled = (
    html.replace('<link rel="stylesheet" href="styles.css" />', f"<style>\n{css}</style>", 1)
    .replace('<script src="i18n.js"></script>', f"<script>\n{i18n}</script>", 1)
    .replace('<script src="app.js"></script>', f"<script>\n{app}</script>", 1)
)
out = ROOT / "precious_tracker_redesign.bundle.html"
out.write_text(bundled, encoding="utf-8")
print(f"Wrote {out} ({out.stat().st_size} B)")
