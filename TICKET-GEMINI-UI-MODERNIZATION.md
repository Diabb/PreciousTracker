# 🎫 Ticket — Modernisation de l'interface graphique PreciousTracker (Wear OS / Jetpack Compose)

> **À transmettre à Gemini dans Android Studio.** Copie-colle l'intégralité de ce ticket dans le chat Gemini, puis laisse-le implémenter module par module dans l'ordre indiqué (Phase 1 → Phase 4).

---

## 📋 Contexte du projet

- **Repo** : `Diabb/PreciousTracker` — application **Wear OS 4+** en **Jetpack Compose Material 3** (`androidx.wear.compose.material3`).
- **But** : suivi de la contraception thermique masculine par anneau (port de l'anneau au quotidien).
- **Version actuelle** : `0.3.0` (bêta). Le design actuel est fonctionnel mais date du design initial ; aucune refonte visuelle n'a eu lieu.
- **Stack** : Kotlin, Jetpack Compose, Hilt, Room, DataStore. Couleurs dynamiques Material You déjà activées via `dynamicColorScheme`.
- **Contrainte forte** : écran rond de montre (~1.9" à 2"), AMOLED, Ambient Mode. Tout doit rester lisible en un coup d'œil et respecter le rognage circulaire.
- **Tests existants** : `./gradlew ktlintCheck`, `./gradlew detekt` (strict, `maxIssues: 0`), `./gradlew testDebugUnitTest`. **Tous doivent rester verts.** Des tests d'accessibilité Compose instrumentés existent dans `app/src/androidTest` — ne pas les casser.

---

## 🎯 Objectif

Moderniser l'interface pour la rendre **plus moderne, plus simple et plus facile à utiliser**, tout en gardant la lisibilité sur écran rond AMOLED et en préservant l'accessibilité (les `contentDescription` / `semantics` existants doivent rester valides).

Travailler par **phase**, committer chaque phase séparément, et vérifier que les checks passent à chaque étape :
```bash
./gradlew ktlintCheck
./gradlew detekt
./gradlew testDebugUnitTest
./gradlew :app:assembleDebug
```

---

# Phase 1 — Fondations du thème (faible effort, impact sur TOUS les écrans)

## 1.1 Couleur `Success` dans le `ColorScheme` (vraie couleur dynamique)

**Problème** : `AppColors.Success` est lue **directement** dans les écrans (`TrackerScreen.kt:93`, `HistoryScreen.kt:72`), ce qui contourne la couleur dynamique Material You. Le vert de succès reste figé même quand l'OS fournit une palette dynamique — contradiction avec la release qui se vante du « support de la couleur dynamique ».

**À faire** :
1. Dans `app/src/main/java/com/diabb/precioustracker/presentation/theme/Theme.kt`, le `ColorScheme` Wear Material 3 n'expose pas de slot `success`. Créer un `LocalSuccessColors` via `compositionLocalOf` (ou un ` ProvidableCompositionLocal`) :
   ```kotlin
   data class SuccessColors(val success: Color, val onSuccess: Color)
   val LocalSuccessColors = staticCompositionLocalOf {
       SuccessColors(Color(0xFF81C784), Color(0xFF00390A))
   }
   ```
2. Dans `PreciousTrackerTheme`, fournir une valeur dynamique quand `dynamicColorScheme` est dispo (mapper sur une teinte verte dynamique), sinon le fallback `AppColors.Success` / `AppColors.OnSuccess`.
3. Remplacer dans `TrackerScreen.kt:93` et `HistoryScreen.kt:72` :
   ```kotlin
   // AVANT
   val successColor = AppColors.Success
   // APRÈS
   val successColor = LocalSuccessColors.current.success
   ```
4. Supprimer l'import `AppColors` devenu inutile dans ces deux fichiers. Conserver `AppColors` en fallback dans `Theme.kt`.

## 1.2 Centraliser la `Typography` (supprimer les `sp` en dur)

**Problème** : des tailles sont codées en dur :
- `TrackerScreen.kt:240` → `fontSize = 52.sp`
- `TrackerScreen.kt:242` → `letterSpacing = (-1).sp`
- `HistoryScreen.kt:396` et `:406` → `fontSize = 10.sp`

Cela casse l'homogénéité et le scaling.

**À faire** :
1. Créer `app/src/main/java/com/diabb/precioustracker/presentation/theme/Typography.kt` avec un objet `AppTypography` construisant un `Typography` Wear Material 3. Définir par ex. :
   - `displayLarge` (la durée hero ~48–52sp, `FontWeight.Black`, `letterSpacing = (-1).sp`) — alias sémantique `heroDuration`.
   - `labelSmall` cohérent pour les libellés secondaires.
   - Un style `confirmAction` (~10sp bold) pour les boutons de confirmation, OU mieux : supprimer ces 10sp en phase 3 (voir geste de confirmation).
2. Dans `Theme.kt`, passer `typography = AppTypography` à `MaterialTheme`.
3. Remplacer les `fontSize = 52.sp` / `letterSpacing` / `fontSize = 10.sp` par les styles du `Typography` (`MaterialTheme.typography.displayLarge` etc.).

## 1.3 Ajouter des `Shapes` personnalisées

**À faire** :
1. Créer `app/src/main/java/com/diabb/precioustracker/presentation/theme/Shapes.kt` :
   ```kotlin
   val AppShapes = Shapes(
       small = RoundedCornerShape(8.dp),
       medium = RoundedCornerShape(16.dp),
       large = RoundedCornerShape(20.dp),
   )
   ```
2. Passer `shapes = AppShapes` dans `MaterialTheme` de `Theme.kt`.

**Commit** : `refactor: centralisation du thème (Success dynamique, Typography, Shapes)`

---

# Phase 2 — Écran principal `TrackerScreen` (effort moyen, impact fort)

Fichier : `app/src/main/java/com/diabb/precioustracker/presentation/TrackerScreen.kt`

## 2.1 Alléger le hero

**Problème** : le hero empile `%` + durée + statut + heure estimée + carte « session trop longue » + boutons. Trop dense pour 1.9".

**À faire** :
1. **Supprimer le `%` au-dessus de la durée** (`TrackerHeroHeader`, ligne ~218). Le `CircularProgressIndicator` (le ring) EST déjà la progression — le chiffre est redondant et surcharge. (Garder le `%` uniquement dans le `contentDescription` d'accessibilité, qui doit rester complet.)
2. En idle (non ambient), n'afficher que : **durée (ring) + 1 ligne de contexte** (statut OU heure de fin estimée, pas les deux empilés). Privilégier le statut ; l'heure de fin estimée peut devenir un sous-texte plus discret (couleur `onSurfaceVariant`, plus petit) OU être masquée et révélée au tap.
3. Conserver la carte « session trop longue » mais ne l'afficher que via un état d'erreur discret (icône ⚠ dans le ring plutôt qu'une carte pleine largeur) — sauf si tu préfères garder la carte : dans ce cas la rendre plus compacte (padding réduit, `labelSmall`).

## 2.2 Différencier bouton primaire / secondaire

**Problème** : `TrackerActionButton` (ligne ~330) utilise `ButtonDefaults.buttonColors()` par défaut pour Start, Pause et Resume → rendu identique, l'utilisateur hésite.

**À faire** :
1. Pour **Démarrer / Reprendre** (action primaire) : `ButtonDefaults.buttonColors()` par défaut (filled, `primary`).
2. Pour **Pause** (action secondaire) : `ButtonDefaults.filledTonalButtonColors()` (tonal).
3. **Stop** : déjà en `errorContainer`, conserver.
4. Ajouter un `AnimatedContent` / `Crossfade` sur le label+icône du bouton principal quand l'état change (Start→Pause→Resume) pour une transition douce.

## 2.3 Navigation en bas : chips icônes au lieu de 2 gros boutons

**Problème** : `TrackerSettingsButton` + `TrackerHistoryButton` (lignes ~360 et ~385) sont deux gros boutons texte `filledTonalButton` empilés. Correctif récent pour le rognage écran rond, mais visuellement lourd.

**À faire** :
1. Remplacer par une **ligne horizontale compacte** de deux `CompactButton` (ou chips icônes) côte à côte, centrés : `📜` Historique + `⚙` Réglages. Chacun ~48dp, icône + libellé court optionnel.
2. Conserver les `contentDescription` (`a11y_nav_settings`, `a11y_nav_history`).
3. Vérifier que rien n'est rogné sur écran rond (tester en émulateur round, ex. `pixel watch`).

**Commit** : `feat(tracker): hero allégé, boutons primaire/secondaire différenciés, navigation compacte`

---

# Phase 3 — Écran Historique `HistoryScreen` (effort faible à moyen)

Fichier : `app/src/main/java/com/diabb/precioustracker/presentation/HistoryScreen.kt`

## 3.1 Indicateur visuel d'objectif atteint (✓ / ○)

**Problème** : `HistoryDayRow` (ligne ~230) n'affiche que date + durée. On ne voit pas d'un coup d'œil si l'objectif du jour est atteint.

**À faire** :
1. Ajouter en début de ligne un **indicateur iconique** :
   - Objectif atteint → `Icons.Default.Check` (ou `CheckCircle`), couleur `successColor`.
   - Non atteint → `Icons.Default.RadioButtonUnchecked` (ou un cercle `Box` 8dp), couleur `onSurfaceVariant`.
2. Le calcul `isGoalReached` existe déjà dans `HistoryDayRow` (ligne ~241) : `summary.totalMillis >= (goalHours * 3600 * 1000L)`.
3. Garder la durée en couleur succès si atteint (déjà fait), mais l'icône rend le scan instantané.

## 3.2 Streak promu en header avec icône

**Problème** : la carte « streak » (ligne ~140) est un simple texte centré.

**À faire** :
1. Ajouter une icône `🔥` (ou `Icons.Default.LocalFireDepartment`) devant le compteur, dans la même `Card`.
2. Rendre le header plus visuel : icône + texte en `labelMedium` bold.

## 3.3 Détail d'un jour — mini-frise horaire

Fichier : `HistoryScreen.kt`, fonction `HistoryDetailContent` / `HistorySessionCard` (ligne ~330).

**Problème** : segments affichés en texte brut `• 08:00 - 09:00` empilés.

**À faire** :
1. Ajouter une **mini-frise horaire 0→24h** en haut de la carte : une `Box` pleine largeur avec un fond `onSurface.copy(alpha=0.1f)`, et des `Box` colorées (`primary`) positionnées proportionnellement pour chaque segment (utiliser `Modifier.fillMaxWidth(fraction)` ou un `Layout` custom, ou plus simple un `Row` avec `weight`). Une frise par session OU une frise agrégée du jour.
2. Conserver les horaires en texte en dessous (lisibilité / a11y), mais la frise donne la compréhension immédiate.

## 3.4 Confirmation destructive = geste natif Wear

**Problème** : `HistorySessionCard` (ligne ~390) utilise deux `CompactButton` « Oui / Non » en `fontSize = 10.sp` — petit et peu tactile.

**À faire** :
1. Remplacer par le composant **`Confirmation`** de `androidx.wear.compose.material3` (geste de confirmation natif, plus sûr et plus moderne pour les actions destructrices). Au tap sur 🗑, afficher le `Confirmation` avec un `onTimeout` / `onCancel` qui annule, et un `onConfirm` (ou geste) qui supprime.
2. Vérifier la dispo du composant dans la version de Wear Compose du projet (voir `app/build.gradle.kts`). Si indisponible, conserver Oui/Non mais agrandir (`labelSmall`) et supprimer les `fontSize = 10.sp` en dur (utiliser le `Typography`).
3. Idem pour `SettingsScreen.kt` (`SettingsDeleteAllButton`, ~ligne 430).

**Commit** : `feat(history): indicateurs visuels d'objectif, frise horaire, geste de confirmation`

---

# Phase 4 — Écran Réglages `SettingsScreen` (effort faible)

Fichier : `app/src/main/java/com/diabb/precioustracker/presentation/SettingsScreen.kt`

## 4.1 Sections en cartes respirantes

**Problème** : `SettingsGoalSection`, `SettingsNotificationSection`, `SettingsDataSection` (lignes ~200, ~260, ~330) sont des `Column` plates avec juste un `labelSmall` de titre. Pas de structure visuelle.

**À faire** :
1. Englober chaque section dans une `Card` subtile (`containerColor = surfaceContainer`, ou `surfaceContainerHigh`) avec un `Column` interne et un titre de section en `labelMedium` bold.
2. Ajouter un `Spacer` / `padding` entre les cartes (déjà `spacedBy(8.dp)` au niveau du `ScalingLazyColumn` — vérifier la respiration).
3. Conserver toutes les interactions (toggles, boutons, permission dialog) — c'est purement visuel.

## 4.2 Cohérence des boutons

**À faire** :
1. Bouton « Examens » et « Export CSV » : actuellement `surfaceContainer`. Garder cohérent avec le nouveau langage (secondaire = tonal).
2. Bouton « Tout effacer » : déjà `errorContainer`, conserver.

**Commit** : `feat(settings): sections regroupées en cartes, hiérarchie visuelle claire`

---

# ✅ Critères d'acceptation globaux

- [ ] `./gradlew ktlintCheck` ✅
- [ ] `./gradlew detekt` ✅ (strict, `maxIssues: 0`)
- [ ] `./gradlew testDebugUnitTest` ✅
- [ ] `./gradlew :app:assembleDebug` ✅
- [ ] Aucun `AppColors.Success` lu directement hors de `Theme.kt`.
- [ ] Aucun `fontSize = X.sp` ou `letterSpacing` codé en dur dans les écrans (sauf si justifié par un `Typography` dédié).
- [ ] Les `contentDescription` / `semantics` d'accessibilité restent valides (les tests `app/src/androidTest` doivent compiler et passer si lancés sur device/émulateur).
- [ ] Rendu correct sur écran rond (pas de rognage) — tester en émulateur « Pixel Watch » ou similaire.
- [ ] Ambient Mode toujours fonctionnel (l'écran reste lisible en `isAmbient = true`).
- [ ] Couleurs dynamiques Material You respectées sur les écrans modifiés.

---

# 📝 Convention de commit

Messages en français, préfixe conventional commits, par phase :
```
refactor: centralisation du thème (Success dynamique, Typography, Shapes)
feat(tracker): hero allégé, boutons primaire/secondaire différenciés, navigation compacte
feat(history): indicateurs visuels d'objectif, frise horaire, geste de confirmation
feat(settings): sections regroupées en cartes, hiérarchie visuelle claire
```

Ne pas push sans demande. Travailler sur la branche courante `main` ou créer une branche `vibe/ui-modernization` si tu préfères isoler.

---

# 🗂️ Fichiers concernés

| Fichier | Phase | Type de modif |
|---|---|---|
| `app/src/main/java/com/diabb/precioustracker/presentation/theme/Theme.kt` | 1.1 | Ajout `LocalSuccessColors`, fallback dynamique |
| `app/src/main/java/com/diabb/precioustracker/presentation/theme/Typography.kt` | 1.2 | **Nouveau fichier** |
| `app/src/main/java/com/diabb/precioustracker/presentation/theme/Shapes.kt` | 1.3 | **Nouveau fichier** |
| `app/src/main/java/com/diabb/precioustracker/presentation/theme/AppColors.kt` | 1.1 | Conserver en fallback (pas de suppression) |
| `app/src/main/java/com/diabb/precioustracker/presentation/TrackerScreen.kt` | 1.2, 2 | Hero, boutons, navigation |
| `app/src/main/java/com/diabb/precioustracker/presentation/HistoryScreen.kt` | 1.2, 3 | Indicateurs, frise, confirmation |
| `app/src/main/java/com/diabb/precioustracker/presentation/SettingsScreen.kt` | 3.4, 4 | Cartes, confirmation, boutons |

---

# 💡 Notes pour Gemini

- **Commence par la Phase 1** (fondations) car les autres phases en dépendent (`Typography`, `Success` dynamique).
- **Vérifie la version de `androidx.wear.compose.material3`** dans `app/build.gradle.kts` avant d'utiliser `Confirmation` ou `TimePicker` — adapte si l'API diffère.
- **Préserve l'Ambient Mode** : toute modif visuelle doit avoir une variante `isAmbient` (couleurs atténuées, animations `snap()`). Référence : `TrackerScreen.kt` lignes ~100-115.
- **Ne casse pas l'accessibilité** : chaque élément interactif doit garder son `contentDescription` / `semantics`. Les tests instrumentés dans `app/src/androidTest/.../TrackerAccessibilityTest.kt` etc. doivent rester valides.
- **Garde le scope** : ne pas refactor la logique métier (ViewModels, Use Cases), uniquement la couche présentation visuelle.
- **Style du repo** : pas de commentaires de code (le repo n'en utilise pas), KDoc bref sur les fonctions publiques, conventions `ktlint`/`detekt` strictes.
