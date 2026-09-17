# 🎫 Ticket — Corriger les échecs de vérification (detekt) sur `feature/datastore`

> **À transmettre à Gemini dans Android Studio.** Copie-colle ce ticket dans le chat Gemini. Il s'agit de **corrections ciblées** pour faire passer la CI (detekt strict `maxIssues: 0`), pas d'une refonte.

---

## 📋 Contexte

- **Repo** : `Diabb/PreciousTracker` — app Wear OS Jetpack Compose.
- **Branche** : `feature/datastore` (travailler **directement dessus**, ne pas créer de nouvelle branche).
- **Problème** : la CI GitHub Actions (`.github/workflows/ci.yml`, job `Android CI`) **échoue** sur `./gradlew detekt`. detekt est configuré en **strict** : `config/detekt/detekt.yml` → `build.maxIssues: 0`, `app/build.gradle.kts` → `ignoreFailures = false`. **Une seule violation = build failed.**
- Les vérifications **`ktlintCheck`, `testDebugUnitTest`, `lintDebug`, `assembleDebug`** ne sont pas encore atteintes par la CI car detekt échoue le premier. Une fois detekt corrigé, il faudra confirmer que les suivantes passent aussi.

## 🔍 Cause exacte des échecs (logs CI)

La CI échoue avec **exactement 2 violations detekt** (constantes sur les 2 derniers runs `35262033752` et `35185866826`) :

```
> Task :app:detekt FAILED

app/src/test/java/com/diabb/precioustracker/presentation/TrackerViewModelTest.kt:210:61
  RuntimeException is a too generic Exception. Prefer throwing specific exceptions
  that indicate a specific error case. [TooGenericExceptionThrown]

app/src/main/java/com/diabb/precioustracker/presentation/theme/Theme.kt:12:12
  The file name 'Theme' does not match the name of the single top-level declaration
  'SuccessColors'. [MatchingDeclarationName]

> Analysis failed with 2 weighted issues.
BUILD FAILED
```

---

# Correction 1 — `TooGenericExceptionThrown` dans `TrackerViewModelTest.kt`

**Fichier** : `app/src/test/java/com/diabb/precioustracker/presentation/TrackerViewModelTest.kt`
**Ligne** : 210 (dans le test `uiStateCatchesFlowExceptionAndEmitsDefaultState`)

**Code fautif** :
```kotlin
every { getActiveSessionFlow() } returns flow { throw RuntimeException("Flow failure") }
```

detekt considère `RuntimeException` trop générique. **Ne pas désactiver la règle** (le repo la garde active en strict). Remplacer par une exception spécifique qui préserve la sémantique du test (simuler une erreur de flow).

**Solution recommandée** : utiliser `IllegalStateException` (spécifique, sémantiquement correct pour « état de flow invalide ») :
```kotlin
every { getActiveSessionFlow() } returns flow { throw IllegalStateException("Flow failure") }
```

⚠️ **Important** : vérifier que le `TrackerViewModel` catch bien cette exception et émet l'état par défaut. Le test s'appelle `uiStateCatchesFlowExceptionAndEmitsDefaultState` — le ViewModel doit attraper une `Throwable`/`Exception` large, pas uniquement `RuntimeException`. Si le ViewModel ne catche que `RuntimeException` précisément, le test échouerait après ce changement → dans ce cas préférer `IllegalStateException` (sous-classe de `RuntimeException`, donc catchée par `catch (e: RuntimeException)`). **`IllegalStateException` est une sous-classe de `RuntimeException`**, donc compatible avec tout `catch (e: Exception)` ou `catch (e: RuntimeException)`. C'est le choix le plus sûr.

Ne pas modifier le comportement testé, uniquement le type de l'exception levée dans le mock.

---

# Correction 2 — `MatchingDeclarationName` dans `Theme.kt`

**Fichier** : `app/src/main/java/com/diabb/precioustracker/presentation/theme/Theme.kt`
**Ligne** : 12

**Problème** : le fichier `Theme.kt` contient 3 déclarations top-level (`SuccessColors`, `LocalSuccessColors`, `PreciousTrackerTheme`). detekt signale que **le nom du fichier `Theme` ne correspond pas à la première déclaration top-level unique** `SuccessColors`. La règle `MatchingDeclarationName` exige que le fichier porte le nom de sa déclaration principale (ou ne contienne qu'une seule déclaration nommée comme le fichier).

**Deux options** (choisir UNE) :

### Option A — Déplacer `SuccessColors` + `LocalSuccessColors` dans un fichier dédié (recommandé)
1. Créer `app/src/main/java/com/diabb/precioustracker/presentation/theme/SuccessColors.kt`.
2. Y déplacer **uniquement** :
   ```kotlin
   data class SuccessColors(val success: Color, val onSuccess: Color)

   val LocalSuccessColors = staticCompositionLocalOf {
       SuccessColors(AppColors.Success, AppColors.OnSuccess)
   }
   ```
   avec les imports nécessaires (`androidx.compose.runtime.staticCompositionLocalOf`, `androidx.compose.ui.graphics.Color`).
3. Dans `Theme.kt`, supprimer ces deux déclarations et ajouter l'import :
   ```kotlin
   import com.diabb.precioustracker.presentation.theme.SuccessColors  // si nécessaire
   ```
   En pratique `Theme.kt` et `SuccessColors.kt` sont dans le même package, donc **aucun import requis**.
4. `Theme.kt` ne contient plus que `DarkColorScheme` + `PreciousTrackerTheme` (le nom du fichier correspond à la fonction principale `PreciousTrackerTheme` ? — non, le fichier s'appelle `Theme` mais la fonction `PreciousTrackerTheme`). Vérifier : la règle `MatchingDeclarationName` s'applique aux **déclarations de type class/object**, pas aux fonctions top-level. Après extraction, `Theme.kt` contiendra `DarkColorScheme` (val) + `PreciousTrackerTheme` (fun). Si detekt signale encore (car `DarkColorScheme` est une val), ne pas s'en inquiéter — les `val` constants privés ne déclenchent généralement pas la règle. **À valider en relançant detekt.**

### Option B — Supprimer `@file:Suppress` (à éviter)
Ajouter en tête de `Theme.kt` :
```kotlin
@file:Suppress("MatchingDeclarationName")
```
**Non recommandé** : le repo évite les suppressions de règles detekt (philosophie `maxIssues: 0` = corriger, pas supprimer). Préférer l'Option A.

**Choisir l'Option A.**

---

# Après les corrections — valider la chaîne complète

Une fois detekt corrigé, relancer **dans l'ordre** et corriger toute nouvelle erreur qui apparaîtrait :

```bash
./gradlew ktlintCheck       # ktlint (formatage) — ignoreFailures = false
./gradlew detekt            # doit maintenant passer : 0 issue
./gradlew testDebugUnitTest # suite unitaire (Robolectric + Turbine)
./gradlew lintDebug         # Android Lint
./gradlew :app:assembleDebug  # build de l'APK debug
```

Si une de ces étapes échoue pour une cause liée au travail UI récent (phases 1-8), **corriger la cause racine**, pas masquer le symptôme.

## Points de vigilance possibles après detekt
- **ktlint** : pourrait signaler des imports inutilisés (ex. `AppColors` dans `TrackerScreen`/`HistoryScreen` si déjà retiré — vérifier qu'aucun import mort ne traîne), ou un formatage (espaces, ordre des imports). ktlint a `autoCorrect = true` côté detekt mais **ktlint a `ignoreFailures = false`** → exécuter `./gradlew ktlintFormat` puis `ktlintCheck`.
- **testDebugUnitTest** : les tests `TrackerViewModelTest`, `HistoryViewModelTest`, `ExportDataUseCaseTest`, `ConvertersTest`, `TrackingDaoTest`, `SpermTestDaoTest`, `WearDayCalculatorTest` doivent passer. Si un test échoue suite à un changement, **comprendre pourquoi** (ex. le changement de type d'exception en Correction 1 modifie-t-il le test ? → non, le test vérifie l'état émis, pas le type de l'exception).
- **lintDebug** : attention aux warnings `UnusedResources` si une chaîne a été ajoutée mais non référencée (ex. `manual_day_before_yesterday` — vérifier qu'elle est bien utilisée dans `AddManualSessionScreen`).
- **assembleDebug** : vérifier les imports/icônes Material (`CalendarToday`, `Notifications`, `Schedule`, `LocalFireDepartment`) — la dépendance `libs.compose.material.icons.extended` est présente (`app/build.gradle.kts`), donc OK.

---

# ✅ Critères d'acceptation

- [ ] `./gradlew detekt` ✅ (0 issue, plus de `TooGenericExceptionThrown` ni `MatchingDeclarationName`)
- [ ] `./gradlew ktlintCheck` ✅
- [ ] `./gradlew testDebugUnitTest` ✅ (le test `uiStateCatchesFlowExceptionAndEmitsDefaultState` passe toujours)
- [ ] `./gradlew lintDebug` ✅
- [ ] `./gradlew :app:assembleDebug` ✅
- [ ] **CI GitHub Actions passe** sur `feature/datastore` (vérifier après push : `gh run list --repo Diabb/PreciousTracker --branch feature/datastore`)
- [ ] Aucune règle detekt désactivée via `@Suppress` ou `@file:Suppress` (sauf impossibilité technique justifiée).
- [ ] Le fichier `SuccessColors.kt` créé (Option A) suit le style du repo (pas de commentaires, KDoc bref).

---

# 📝 Commit

Un seul commit regroupant les 2 corrections (même cause racine : faire passer detekt strict) :
```
fix: correction des violations detekt (TooGenericExceptionThrown, MatchingDeclarationName)
```

Pousser sur `feature/datastore` (pas de nouvelle branche).

---

# 💡 Notes pour Gemini

- **Ne pas toucher aux règles detekt** (`config/detekt/detekt.yml`) ni désactiver `ignoreFailures` — le repo garde `maxIssues: 0` volontairement.
- **Correction 1** : `IllegalStateException` est une sous-classe de `RuntimeException` → le test reste valide si le ViewModel catche `RuntimeException` ou `Exception`. Vérifier le catch dans `TrackerViewModel` avant/après.
- **Correction 2** : préférer l'**extraction de fichier** (Option A) plutôt qu'un `@file:Suppress`. Le package reste `com.diabb.precioustracker.presentation.theme`, aucun import à ajouter dans `Theme.kt`.
- **Relancer TOUTES les tâches** après detekt, car la CI s'arrêtait au premier échec — les étapes suivantes (ktlint, tests, lint, assemble) n'ont peut-être jamais tourné sur cet état et pourraient révéler d'autres soucis à corriger.
- **Ne pas créer de nouvelle branche** : travailler sur `feature/datastore`.
