# Alcarin Tengwar (OFL-1.1)

The two static Tengwar inscriptions displayed on the One Ring progress indicator and the Wear OS 24-hour range dial are pre-vectorized from **Alcarin Tengwar Regular v0.83** (`https://github.com/Tosche/Alcarin-Tengwar`), released under the **SIL Open Font License 1.1** (see `OFL.txt`).

- No `.ttf` or `.otf` font file is bundled inside the `:wear` or `:phone` APKs.
- Glyph outlines were shaped offline with HarfBuzz (`mark`, `mkmk`, `liga`, `kern`) and stored in `shared/src/main/kotlin/com/diabb/precioustracker/shared/design/TengwarVectorInscriptions.kt`.
- Note: The SIL OFL 1.1 license covers the typeface software and derived outlines; commercial use of the Tengwar script or Tolkien-related branding remains separate from font licensing.
