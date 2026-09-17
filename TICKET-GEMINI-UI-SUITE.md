# 🎫 Ticket — Suite de la modernisation UI PreciousTracker (Phase 5 → 8)

> **À transmettre à Gemini dans Android Studio.** Copie-colle l'intégralité de ce ticket dans le chat Gemini, puis laisse-le implémenter module par module dans l'ordre indiqué (Phase 5 → Phase 8).

---

## 📋 Contexte

- **Repo** : `Diabb/PreciousTracker` — app **Wear OS 4+** en **Jetpack Compose Material 3** (`androidx.wear.compose.material3`).
- **Branche de travail** : `feature/datastore` (ne pas créer de nouvelle branche — y travailler directement).
- **État actuel** : les **Phases 1 à 4** de la modernisation UI sont **déjà faites** :
  - Thème centralisé : `LocalSuccessColors` (couleur dynamique), `Typography.kt`, `Shapes.kt` dans `presentation/theme/`.
  - `TrackerScreen` : hero allégé (sans `%`), boutons primaire/secondaire différenciés, navigation en chips icônes (`TrackerNavigationRow`).
  - `HistoryScreen` : indicateurs ✓/○ d'objectif, streak 🔥, mini-frise horaire `SessionDayTimeline`, confirmation sans `sp` en dur.
  - `SettingsScreen` : sections regroupées en `Card`.
- **Ce ticket = la suite** : traiter les écrans et axes encore non couverts.

## 🎯 Objectif global

Poursuivre la modernisation sur les **écrans restants** (ajout manuel, examen médical, ajout spermogramme) et les **axes transverses** (motion, cohérence des icônes, empty states, dark/AMOLED), pour un rendu homogène avec le nouveau langage visuel.

## 🧹 Règles impératives (héritées des phases précédentes)

- **Aucun `fontSize = X.sp` ni `letterSpacing` codé en dur** dans les écrans → utiliser `MaterialTheme.typography.*` (le `AppTypography` centralisé).
- **Aucun `AppColors.*` lu hors de `theme/`** → passer par `MaterialTheme.colorScheme.*` ou `LocalSuccessColors.current`.
- **Préserver l'accessibilité** : chaque élément interactif garde son `contentDescription` / `semantics`. Les tests instrumentés dans `app/src/androidTest` (`AddManualSessionAccessibilityTest.kt`, `MedicalAccessibilityTest.kt`, `AddSpermTestAccessibilityTest.kt`) doivent rester valides — ils utilisent `onNodeWithText(context.getString(R.string.*))` et `onNodeWithContentDescription`. **Ne pas supprimer de libellés référencés par ces tests**.
- **Préserver l'Ambient Mode** : toute modif visuelle doit avoir une variante `isAmbient` (couleurs atténuées, animations `snap()`).
- **Écran rond** : pas de rognage, tester en émulateur « Pixel Watch ».
- **Pas de commentaires de code** (le repo n'en utilise pas), KDoc bref sur les fonctions publiques.
- **Scope visuel uniquement** : ne pas toucher à la logique métier (ViewModels, Use Cases), sauf ajustement d'état UI strictement nécessaire à l'affichage.

## ✅ Checks à valider après chaque phase
```bash
./gradlew ktlintCheck
./gradlew detekt            # strict, maxIssues: 0
./gradlew testDebugUnitTest
./gradlew :app:assembleDebug
```

---

# Phase 5 — Écran « Ajout manuel de session » `AddManualSessionScreen.kt`

Fichier : `app/src/main/java/com/diabb/precioustracker/presentation/AddManualSessionScreen.kt` (241 lignes).

## 5.1 Indicateur de progression (stepper)

**Problème** : le flux `step` 0→1→2→3 (Jour → Début → Fin → Erreur) n'a **aucune indication visuelle** de progression. L'utilisateur ne sait pas où il en est.

**À faire** :
1. Ajouter en en-tête de chaque étape un **mini-stepper de progression** (3 points correspondant aux 3 étapes valides : Jour / Début / Fin). L'étape courante est mise en avant (couleur `primary` pleine, les autres `onSurfaceVariant` à 30% alpha).
2. Implémenter un `Row` de 3 `Box` 8dp arrondis (`RoundedCornerShape(4.dp)`), espacés, centrés, placé sous le `ListHeader` / titre.
3. En étape d'erreur (`step == 3`), garder le stepper à l'étape échouée (pas de 4e point).
4. Masquer le stepper si `isAmbient` (si l'écran gère un jour l'ambient) — actuellement pas d'ambient ici, donc simplement le rendre cohérent.

## 5.2 Cohérence des boutons de sélection de jour

**Problème** : `StepSelectDay` (lignes ~120-160) utilise `Button` pour « Aujourd'hui » et `FilledTonalButton` pour « Hier ». Le primaire/secondaire n'est pas clair ici (les deux actions sont équivalentes).

**À faire** :
1. Harmoniser : « Aujourd'hui » = `Button` par défaut (primaire, le cas le plus fréquent), « Hier » = `FilledTonalButton` (secondaire). Conserver les icônes `Today` / `History`.
2. Ajouter une 3e option « Avant-hier » (`today.minusDays(2)`) en `FilledTonalButton` — utile pour le backfill à J-2. Si une chaîne n'existe pas, l'ajouter (`manual_day_before_yesterday` dans `values/strings.xml` **et** `values-fr/strings.xml`).
3. Vérifier que les tests `AddManualSessionAccessibilityTest` (qui cherchent `R.string.history_today` / `R.string.history_yesterday` via `onNodeWithText(..., ignoreCase = true)`) restent valides — ne pas supprimer ces libellés.

## 5.3 Étape d'erreur plus claire

**Problème** : `StepError` (lignes ~190-241) affiche une icône + texte + bouton « Retry » mais sans contexte sur l'erreur.

**À faire** :
1. Le message d'erreur existe déjà (overlap / range / generic). Conserver, mais passer la couleur de l'icône `Error` par `MaterialTheme.colorScheme.error` (déjà fait) et s'assurer que le `Button` « Retry » utilise `labelSmall` du `Typography` (pas de sp en dur).
2. Ajouter un retour haptique léger (`HapticFeedbackType.LongPress` ou `TextHandleMove`) à l'affichage de l'erreur via un `LaunchedEffect(errorType)`.

**Commit** : `feat(add-manual): stepper de progression, sélection de jour étendue, étape d'erreur claire`

---

# Phase 6 — Écran « Examens médicalisés » `MedicalScreen.kt`

Fichier : `app/src/main/java/com/diabb/precioustracker/presentation/MedicalScreen.kt` (383 lignes).

## 6.1 Empty state soigné

**Problème** : l'état « aucun test enregistré » (`medical_no_data`) est un simple texte. Peu engageant.

**À faire** :
1. Remplacer le texte brut par un **empty state structuré** : icône `Science` (déjà importée) en 32dp couleur `onSurfaceVariant` à 40% alpha + texte `medical_no_data` en `labelMedium` centré, dans une `Card` subtile (`surfaceContainer`). Placer avant le bouton « New test ».
2. Masquer le bouton « New test » n'est pas nécessaire (il doit rester accessible), mais le placer sous l'empty state.

## 6.2 Compte à rebours du prochain test visuel

**Problème** : `medical_next_test` ("Next test in X d") est affiché en texte simple.

**À faire** :
1. Mettre en avant le compte à rebours avec une **icône contextuelle** et un style plus prononcé :
   - Si `daysUntilNext <= 7` → icône `Icons.Default.Notifications` ou `Schedule`, couleur `error` ou `tertiary` (urgent).
   - Si `daysUntilNext > 7` → icône `Icons.Default.Schedule`, couleur `onSurfaceVariant`.
2. Afficher `daysUntilNext` en plus gros (`labelLarge` ou `titleSmall` bold), libellé « jours restants » en `labelSmall` dessous.
3. Garder le `contentDescription` complet pour l'a11y.

## 6.3 Cartes de résultats de spermogramme cohérentes

**Problème** : les `Card` de résultats (`HistorySessionCard` style) doivent être cohérentes avec le nouveau langage (titres de section en `labelMedium` bold, données en `labelSmall`).

**À faire** :
1. Vérifier que chaque résultat utilise `Card(containerColor = surfaceContainerHigh)` (cohérent avec History).
2. Titre de chaque résultat (date) en `labelMedium` bold `primary`, données (concentration / mobilité) en `labelSmall` `onSurface`.
3. Bouton de suppression (🗑) : si le pattern `Confirmation` natif Wear est dispo (cf. phase 3.4), l'appliquer ici aussi ; sinon conserver mais en `labelSmall` sans sp en dur.

**Commit** : `feat(medical): empty state soigne, compte a rebours visuel, cartes de resultats coherentes`

---

# Phase 7 — Écran « Ajout de spermogramme » `AddSpermTestScreen.kt`

Fichier : `app/src/main/java/com/diabb/precioustracker/presentation/AddSpermTestScreen.kt` (214 lignes).

## 7.1 Steppers de saisie cohérents

**Problème** : `SpermTestFieldStepper` (composant déjà extrait dans une phase antérieure) doit utiliser le `Typography` et les couleurs du thème, sans valeurs en dur.

**À faire** :
1. Vérifier qu'aucun `fontSize`/`letterSpacing` en dur n'est présent → migrer vers `MaterialTheme.typography`.
2. Les boutons `−` / `+` du stepper : `ButtonDefaults.filledTonalButtonColors()` (secondaire) pour la cohérence avec Settings/Tracker. Vérifier la taille tactile (≥ 48dp sur le plus petit côté).
3. La valeur affichée du champ : `titleMedium` ou `labelLarge` bold.

## 7.2 Sélecteur de date cohérent

**Problème** : `SpermTestDateSelector` doit s'intégrer au langage (bouton tonal, icône calendrier).

**À faire** :
1. Vérifier le sélecteur de date utilise `FilledTonalButton` + icône `Icons.Default.CalendarMonth` (ou `Today`), style `labelMedium`.
2. Aucune valeur `sp` en dur.

## 7.3 Bouton de sauvegarde primaire

**Problème** : `SpermTestSaveButton` doit être l'action **primaire** (filled, `primary`).

**À faire** :
1. S'assurer qu'il utilise `ButtonDefaults.buttonColors()` par défaut (filled), pour le distinguer des actions secondaires (steppers, sélecteur de date = tonal).
2. Vérifier qu'un retour haptique est émis à la sauvegarde réussie.

**Commit** : `feat(add-sperm-test): steppers, selecteur de date et bouton sauvegarde coherents avec le theme`

---

# Phase 8 — Axes transverses (tous écrans)

## 8.1 Motion cohérente sur les transitions d'état

**Problème** : `AnimatedContent`/`Crossfade` existe ponctuellement (Tracker boutons, durée) mais pas partout où un état change visuellement.

**À faire** :
1. Ajouter des transitions douces (`Crossfade` ou `AnimatedContent` avec `tween(300)`) sur :
   - Le `statusText` de `TrackerHeroHeader` (Ready → Active → Paused → Goal reached).
   - L'apparition/disparition de la carte « session trop longue » (`TrackerSessionTooLongCard`).
   - L'empty state vs la liste dans `HistoryScreen` / `MedicalScreen`.
2. **Ambient** : en `isAmbient = true`, toutes ces animations doivent utiliser `snap()` (pas d'animation en ambient, économie batterie).

## 8.2 Cohérence des icônes Material

**Problème** : mélange actuel d'icônes `Icons.Default.*` (vector) et de `painterResource(R.drawable.*)` (icônes play/pause/stop en vector drawable).

**À faire** :
1. **Ne pas tout refaire d'un coup** (risque élevé) : conserver les `painterResource` pour play/pause/stop (déjà en place et testés). Vérifier seulement que **toutes les icônes vector** utilisées sont bien importées et existent dans la version de la lib Material Icons du projet (voir `app/build.gradle.kts`).
2. Si une icône manque (ex. `CalendarMonth`, `LocalFireDepartment`, `Schedule`, `Notifications`), s'assurer que la dépendance `androidx.compose.material:material-icons-extended` (ou l'équivalent Wear) est présente ; sinon utiliser une icône disponible équivalente (ex. `Today` au lieu de `CalendarMonth`).

## 8.3 AMOLED / dark cohérent

**Problème** : le fond `background` est noir pur (`0xFF000000`) en fallback. Vérifier la lisibilité des nouveaux éléments (frise, stepper, empty state) sur noir pur.

**À faire** :
1. Vérifier que les couleurs `onSurface.copy(alpha = 0.1f)` / `0.15f` (track de la frise, points de stepper) restent visibles sur fond noir AMOLED. Si trop faible, monter à `0.2f`.
2. En couleur dynamique (Material You), le fond n'est pas noir pur — vérifier le contraste dans les deux cas.

**Commit** : `feat: motion coherente, coherence des icones, contrastes AMOLED verifies`

---

# 📝 Convention de commit

Messages en français, préfixe conventional commits, une par phase :
```
feat(add-manual): stepper de progression, sélection de jour étendue, étape d'erreur claire
feat(medical): empty state soigné, compte à rebours visuel, cartes de résultats cohérentes
feat(add-sperm-test): steppers, sélecteur de date et bouton sauvegarde cohérents avec le thème
feat: motion cohérente, cohérence des icônes, contrastes AMOLED vérifiés
```

Travailler **directement sur `feature/datastore`** (ne pas créer de nouvelle branche). Committer après chaque phase et pousser.

---

# ✅ Critères d'acceptation globaux

- [ ] `./gradlew ktlintCheck` ✅
- [ ] `./gradlew detekt` ✅ (strict, `maxIssues: 0`)
- [ ] `./gradlew testDebugUnitTest` ✅
- [ ] `./gradlew :app:assembleDebug` ✅
- [ ] Aucun `fontSize = X.sp` / `letterSpacing` en dur dans les écrans modifiés.
- [ ] Aucun `AppColors.*` lu hors de `theme/`.
- [ ] Tests `app/src/androidTest` (AddManual, Medical, AddSpermTest) compilent et restent valides.
- [ ] Rendu correct sur écran rond (pas de rognage) — tester en émulateur Pixel Watch.
- [ ] Ambient Mode fonctionnel (animations `snap()` en ambient).
- [ ] Nouvelles chaînes ajoutées dans **`values/strings.xml` ET `values-fr/strings.xml`** (les deux langues).

---

# 🗂️ Fichiers concernés

| Fichier | Phase | Type de modif |
|---|---|---|
| `presentation/AddManualSessionScreen.kt` | 5 | Stepper, sélection de jour étendue, étape erreur |
| `presentation/MedicalScreen.kt` | 6 | Empty state, compte à rebours, cartes résultats |
| `presentation/AddSpermTestScreen.kt` | 7 | Steppers, sélecteur date, bouton sauvegarde |
| `presentation/TrackerScreen.kt` | 8.1 | Motion sur statusText + carte trop longue |
| `presentation/HistoryScreen.kt` | 8.1 | Motion empty/liste |
| `res/values/strings.xml` + `res/values-fr/strings.xml` | 5.2 | Chaîne `manual_day_before_yesterday` |

---

# 💡 Notes pour Gemini

- **Commence par la Phase 5** puis 6, 7, 8 (ordre des dépendances : les fondations thème sont déjà en place).
- **Vérifie la disponibilité des icônes** `CalendarMonth` / `Schedule` / `Notifications` dans la version de `androidx.compose.material` du projet avant de les utiliser — sinon fallback sur `Today` / `AccessTime` / `Icons.Default.Notifications`.
- **Ne supprime aucune chaîne référencée** par `app/src/androidTest` (regarde les `R.string.*` utilisés dans `AddManualSessionAccessibilityTest.kt`, `MedicalAccessibilityTest.kt`, `AddSpermTestAccessibilityTest.kt`).
- **Ambient Mode** : cet écran `AddManualSessionScreen` ne gère actuellement pas l'ambient (pas de param `isAmbient`), donc le stepper n'a pas de variante ambient à prévoir. Pour `MedicalScreen`/`HistoryScreen`, oui.
- **Style du repo** : pas de commentaires de code, KDoc bref sur fonctions publiques, `ktlint`/`detekt` stricts.
- **Ne pas créer de nouvelle branche** : travailler sur `feature/datastore` existante.
