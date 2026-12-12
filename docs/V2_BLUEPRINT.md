# PreciousTracker v2 — Plan Directeur

> **Note d'archive (v2.2+) :** Ce document constitue le plan directeur initial de la refonte v2.0 (*Cadran Horloger* / `PreciousDial`). Depuis `v2.2.0`, l'identité visuelle du cadran et de la Tuile a évolué vers le **Cadran Anneau Unique** (`OneRingProgressIndicator` / `OneRingRenderer`, inscription Tengwar Annatar, progression thermique vers l'or incandescent à 100 % et Tuile 360°). Pour les spécifications techniques actuelles, consulter [`AGENTS.md`](../AGENTS.md) et [`README.md`](../README.md).

- **Statut :** Livré sur `main` (`v2.x`) — l'ancienne branche v0.x est conservée sous `archive/v0.4-main` et `archive/v0.x-datastore`.
- **Scope livré :** Lots **1 à 6** (Watch v2 complète, conformité multi-skills, R8, sauvegarde JSON durcie — export CSV retiré en `v2.0.1`). Pas d'export PDF ; module compagnon téléphone `:mobile` éventuel hors scope.
- **Identité visuelle (v2.0 initiale) :** **Cadran Horloger** (*Obsidian `#000000` + Ambre `#E6A14A` + Sauge `#72C894`*), remplacé en `v2.2.0` sur le cadran principal et la Tuile par l'Anneau Unique Tengwar.
- **Base Room :** Nouvelle base dédiée `precious_v2.db` (rupture assumée avec la v0.4 ; schéma actuellement en version 2 via `MIGRATION_1_2`).

---

## 1. Direction Produit & Identité Graphique (« Cadran Horloger »)

### Thèse design
PreciousTracker n'est ni un tracker sportif criard ni un formulaire hospitalier. C'est un **instrument quotidien intime, calme et rigoureux** : un cadran horloger sur fond noir OLED absolu, réchauffé par un ambre brossé (*« le Précieux »* / chaleur active) qui bascule en sauge minérale apaisée dès que l'objectif de port est atteint.

### Système de tokens couleur (WCAG vérifié)

| Rôle | Token | Hex | Contraste vérifié | Usage unique |
|---|---|---|---|---|
| Fond OLED | `Obsidian` | `#000000` | — | Fond d'écran principal, mode Ambient |
| Surface élevée | `WarmCharcoal` | `#161412` | — | Boutons tonals, cartes de liste |
| Surface conteneur | `DeepBronze` | `#24201B` | — | Conteneurs secondaires, piste d'arc |
| Texte principal | `Alabaster` | `#F5EFE6` | **18.2:1** sur `#000000` / **15.9:1** sur `#161412` | Temps, titres, valeurs |
| Texte secondaire | `WarmStone` | `#B8AEA1` | **9.4:1** sur `#000000` / **8.2:1** sur `#161412` | Métadonnées, sous-titres |
| Accent actif | `PreciousAmber` | `#E6A14A` | **9.8:1** sur `#000000` | Suivi actif, arc de progression, CTA principal |
| Texte sur accent | `OnPreciousAmber` | `#1A1004` | **8.9:1** sur `#E6A14A` | Icône / libellé sur CTA actif |
| Signal objectif atteint | `MineralSage` | `#72C894` | **10.7:1** sur `#000000` | Objectif atteint (app + tuile + complication) |
| Texte sur succès | `OnMineralSage` | `#072112` | **9.2:1** sur `#72C894` | Badge / bouton état atteint |
| Signal pause / alerte | `MutedOchre` | `#D49A5E` | **8.3:1** sur `#000000` | État en pause, rappel |
| Signal destructif | `SoftCrimson` | `#E06B6B` | **6.4:1** sur `#000000` | Suppression, erreur |
| Texte sur destructif | `OnSoftCrimson` | `#2B0808` | **5.7:1** sur `#E06B6B` | Confirmation destructive |

### Discipline visuelle & typographique (`frontend-design` + `ui-ux-pro-max` + `apple-design`)
- **Élément signature — `PreciousDial` (Cadran Horloger 15h)** :
  - Arc périmétrique épousant la lunette ronde de la montre, gradué par **encoches horaires physiques** (une graduation par heure d'objectif), **repère d'objectif** et **marqueur de position actuelle**.
  - Progression lisse ambre → sauge à 100 %, sans halo néon ni anneaux décoratifs superposés.
  - Compteur central `displayLarge` (`46.sp`, `fontFeatureSettings = "tnum"` chiffres tabulaires, mono-ligne).
  - **Zéro eyebrow ALL-CAPS / point médian (`A · B`)** : l'état actif est porté par la couleur du cadran et le CTA ; seule l'information utile s'affiche en casse de phrase sobre (pastille d'heure de fin estimée `~21:00` au format système 12h/24h, ou `En pause` à l'arrêt).
  - Un seul geste principal en bas d'écran via **`EdgeButton`** (Démarrer / Pause / Reprendre), doublé par **`OneHandedGesture`** (Wear Compose M3 `1.7.2`) et complété par une pilule bordée *Terminer* sur le cadran actif.
- **Zéro emoji structurel** : aucun emoji/symbole dans les textes et notifications (`✓`, etc.) — uniquement des `VectorDrawable` XML.
- **Système d'icônes unifié** : ~19 `VectorDrawable` XML calibrés sur grille `24x24`, trait uniforme `1.75.dp` (`round`), tokens de taille `16.dp` / `20.dp` / `24.dp`, cibles tactiles ≥ `48.dp`.
- **Mode Ambient (`LocalAmbientModeManager`)** : cadran filaire monochrome (`1.5.dp`), zéro surface remplie, zéro animation.
- **Écrans secondaires sobres** : `TransformingLazyColumn` + `SurfaceTransformation` + `ListHeader` + `EdgeButton`, `SwipeToReveal` destructif sur les éléments supprimables, `PreciousDialogButtons` circulaires symétriques (`56.dp`) et `PreciousPickerScaffold` sur les flux `TimePicker` / `DatePicker`.

---

## 2. Architecture & Standards Jetpack Compose

- **SDK & Stack** : `compileSdk = 37.1`, `minSdk = 34`, `targetSdk = 35`, Wear Compose M3 / Foundation / Navigation3 / Tooling `1.7.2`, `lifecycle-runtime-compose`, `kotlinx-serialization-json`, `kotlinx-collections-immutable`.
- **UDF stricte `Route` / `Screen`** : `XxxRoute(viewModel)` (stateful) + `XxxScreen(uiState, onEvent)` (stateless) avec `sealed interface UiState` `@Immutable`.
- **Collecte lifecycle-aware** : `collectAsStateWithLifecycle()` partout (zéro `collectAsState()`).
- **Événements one-shot par `Channel`** : navigation et retours utilisateur via `Channel` + `receiveAsFlow()`.
- **Tests UI résilients** : `Modifier.testTag` stables sur les contrôles critiques + `rememberSaveable` / `derivedStateOf`.
- **Build `.debug` isolée** : `applicationIdSuffix = ".debug"` pour tester la v2 côte à côte sur la montre sans toucher aux données Release.
- **Base Room v2 dédiée** : `precious_v2.db` (schéma exporté sous `app/schemas/`, version 2 avec `MIGRATION_1_2` ajoutant `abstinenceDays`), avec triggers SQLite créés dans `onCreate` pour garantir l'unicité d'une session `ACTIVE`/`PAUSED` (à recréer explicitement dans toute future `Migration` qui reconstruirait `wear_sessions`).

---

## 3. Lots d'exécution

1. **Lot 1 — Fondations Gradle, SDK 37, Nav3, Icônes XML & `.debug`**
2. **Lot 2 — Architecture `core/` : `TrackingController`, `WearEngine` & Backup JSON `MediaStore`**
3. **Lot 3 — Design System Horloger (`core/designsystem/`) & `PreciousDial`**
4. **Lot 4 — Refonte des écrans & Navigation 3 (`feature/*`)**
5. **Lot 5 — Surfaces système (Tuile, Complication, Icône `canvas-design`) & Déploiement montre**
6. **Lot 6 — Conformité multi-skills, R8 & sauvegarde JSON/CSV durcie**
