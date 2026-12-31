# Prototype UI PreciousTracker (`v2.8.0`)

Maquette interactive autonome (sans bundler, zéro build) des écrans Phone (`Obsidian` / `OLED` / `Alabaster` + mode Geek `Stats`) et Wear OS.

## Fichiers
- `index.html` : structure des écrans Phone + Wear OS (ouvrable directement dans un navigateur).
- `styles.css` : tokens de thèmes (`Obsidian`, `OLED`, `Alabaster`) et styles composants.
- `i18n.js` : dictionnaires FR / EN isolés (`window.I18N`).
- `app.js` : état interactif, thème / interrupteur OLED, mode geek, graphiques SVG.
- `build.py` : génère un fichier HTML unique tout-en-un (`precious_tracker_redesign.bundle.html`) pour partage :

```bash
python3 docs/prototype/build.py
```

*(Les modifications sous `docs/**` sont ignorées par `.github/workflows/ci.yml`.)*
