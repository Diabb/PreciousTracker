# 🎫 Ticket — Nettoyage : code mort, commentaires, héritage « TrackerANO »

> **À transmettre à Gemini dans Android Studio.** Copie-colle ce ticket. C'est un **nettoyage de fond** pour aligner le code avec le style du repo et effacer les traces des tout premiers commits jamais corrigés.

---

## 📋 Contexte

- **Repo** : `Diabb/PreciousTracker` — app Wear OS de suivi de contraception thermique masculine par anneau.
- **Branche** : `feature/datastore` (travailler directement dessus, **ne pas créer de nouvelle branche**).
- **Origine** : le tout premier commit du repo (`9d8e1e6` « Initial commit - TrackerANO Premium Edition ») a laissé des traces jamais corrigées. L'audit a identifié :
  1. **25 commentaires `//`** dans le code source, alors que le repo stipule **« pas de commentaires de code »** (convention `CONTRIBUTING`/style).
  2. Une ressource drawable **`ic_ano_rose`** référencée 4× — nom hérité de « TrackerANO » (ancien nom du projet avant renommage en PreciousTracker).
  3. Du **code mort potentiel** à vérifier (clés DataStore orphelines, fonctions non appelées).

## 🎯 Objectif

Trois axes de nettoyage, dans l'ordre :
1. Supprimer les commentaires `//` (les convertir en KDoc bref sur les fonctions publiques si justifié, sinon supprimer).
2. Renommer la ressource `ic_ano_rose` en `ic_precious` (cohérent avec PreciousTracker).
3. Supprimer le code mort confirmé.

---

# Axe 1 — Supprimer les commentaires `//` (25 occurrences)

Le repo impose **« pas de commentaires de code »**. Liste exhaustive à corriger :

| Fichier | Ligne | Commentaire | Action |
|---|---|---|---|
| `data/TrackingDao.kt` | 20 | `// Sessions` | Supprimer |
| `data/TrackingDao.kt` | 56 | `// Segments` | Supprimer |
| `data/TrackingDao.kt` | 112 | `// Transactional Operations` | Supprimer |
| `data/TrackingDao.kt` | 134 | `// Si la session est en pause, on la reprend automatiquement` | Supprimer (le code est lisible) |
| `data/TrackingDao.kt` | 140 | `// Clôture défensive de toute autre session active résiduelle` | Supprimer |
| `data/AppDatabase.kt` | 44 | `// Index unique partiel SQLite garantissant au plus une seule session active (TRACKING ou PAUSED)` | Déplacer en KDoc sur la fonction/propriété concernée, ou supprimer |
| `presentation/theme/AppColors.kt` | 10 | `// --- DARK THEME (AMOLED) ---` | Supprimer (le KDoc de la classe suffit) |
| `presentation/MainActivity.kt` | 88 | `// Optimisation batterie : désactive le ticker UI en mode Ambiant` | Supprimer |
| `export/CsvExporter.kt` | 27 | `// Limite à 4 anciens + 1 nouveau = 5 fichiers max` (inline) | Supprimer (KDoc sur la constante si besoin) |
| `export/CsvExporter.kt` | 41 | `// 1. Découpage par jour calendaire` | Supprimer |
| `export/CsvExporter.kt` | 50 | `// Metadata` | Supprimer |
| `export/CsvExporter.kt` | 61 | `// Headers` | Supprimer |
| `export/CsvExporter.kt` | 97 | `// Section Sperm Tests` | Supprimer |
| `export/CsvExporter.kt` | 145 | `// Limite du stockage externe : suppression des fichiers...` | Supprimer |
| `export/CsvExporter.kt` | 165 | `// Protection contre l'injection de formules (OWASP CSV Injection)` | Déplacer en KDoc sur la fonction `sanitizeForCsv` (ou équivalente), ou supprimer |
| `domain/usecase/GetActiveWearDayProgressUseCase.kt` | 26-29 | 4 lignes `// Fenêtre de reconstruction technique — NE PAS RÉDUIRE...` | **Cas particulier** : ce commentaire a une valeur (alerte de risque de régression). Le convertir en **KDoc** sur la fonction/constante concernée plutôt que de le supprimer. Si pas de fonction porteuse, créer un KDoc sur la constante `RECONSTRUCTION_WINDOW_DAYS` (ou équivalente). |
| `domain/usecase/AddManualSessionUseCase.kt` | 30 | `// 1. Détéction automatique du passage à minuit (Point 19 Audit)` | Supprimer (référence obsolète à un « Audit » ancien) |
| `domain/usecase/AddManualSessionUseCase.kt` | 32 | `// Si la fin est avant le début, on considère que c'est le lendemain` | Supprimer |
| `domain/usecase/AddManualSessionUseCase.kt` | 40 | `// 2. Vérification des chevaquements` | Supprimer |
| `domain/usecase/AddManualSessionUseCase.kt` | 44 | `// 3. Insertion et mise à jour` | Supprimer |
| `domain/TrackingCalculator.kt` | 81 | `// Si le segment original est en cours, on préserve cet état pour le ticker UI` | Supprimer |
| `domain/WearDayCalculator.kt` | 118-119 | 2 lignes `// Seul un vrai STOP explicite clôture un cycle...` | Déplacer en KDoc sur la fonction `calculateCycles` (ou équivalente) — logique subtile qui mérite d'être documentée |

### Règle de décision pour chaque commentaire
- **Commentaire purement décoratif/séparateur** (`// Sessions`, `// Metadata`, `// Headers`, `// --- DARK THEME ---`) → **supprimer**.
- **Commentaire qui répète le code** → **supprimer**.
- **Commentaire qui documente une logique subtile / un risque** (fenêtre de reconstruction, injection CSV, logique de cycle) → **convertir en KDoc `/** ... */`** sur la fonction/propriété concernée. Un KDoc n'est pas un « commentaire de code », c'est de la documentation d'API — autorisé et encouragé.

---

# Axe 2 — Renommer `ic_ano_rose` en `ic_precious`

**Problème** : la ressource `ic_ano_rose` porte le nom de l'ancien projet « TrackerANO ». À aligner avec PreciousTracker.

**Références à mettre à jour (4)** :
- `app/src/main/res/drawable/ic_ano_rose.xml` → renommer le fichier en `ic_precious.xml`.
- `app/src/main/java/com/diabb/precioustracker/notifications/GoalHelper.kt:63` → `R.drawable.ic_precious`
- `app/src/main/java/com/diabb/precioustracker/notifications/GoalHelper.kt:81` → `R.drawable.ic_precious`
- `app/src/main/java/com/diabb/precioustracker/notifications/GoalHelper.kt:99` → `R.drawable.ic_precious`
- `app/src/main/java/com/diabb/precioustracker/complication/MainComplicationService.kt:105` → `R.drawable.ic_precious`

**À faire** :
1. `git mv app/src/main/res/drawable/ic_ano_rose.xml app/src/main/res/drawable/ic_precious.xml` (préserver l'historique git).
2. Remplacer les 4 références `R.drawable.ic_ano_rose` par `R.drawable.ic_precious`.
3. Vérifier qu'aucune autre référence n'existe : `grep -rn "ic_ano_rose" app/src/`.
4. Ne **pas** modifier le contenu du drawable (juste le nom de fichier + les références).

⚠️ **Vérifier** si `ic_ano_rose` est aussi référencé dans le manifest ou d'autres XML (icône de notification par défaut) : `grep -rn "ic_ano_rose" app/src/main/AndroidManifest.xml app/src/main/res/`.

---

# Axe 3 — Code mort à confirmer et supprimer

L'audit a identifié des pistes à **vérifier** (ne pas supprimer aveuglément — confirmer l'inutilisation) :

## 3.1 Clés DataStore orphelines
Dans `GoalPreferences.kt`, la clé `CONTRACEPTION_ACTIVE` a déjà été supprimée (commit `3128787`). Vérifier qu'il ne reste pas d'autres clés définies mais jamais lues/écrites :
```kotlin
grep -nE "preferencesKey|Keys\." app/src/main/java/com/diabb/precioustracker/data/GoalPreferences.kt
```
Pour chaque clé `Keys.XXX`, vérifier qu'elle est utilisée par au moins une fonction `get`/`set`/`Flow`. Si une clé n'a ni getter ni setter → la supprimer.

## 3.2 Fonctions publiques jamais appelées
Vérifier (avec la recherche de références dans Android Studio) les fonctions publiques suspectes :
- `TrackingDao` : toutes les fonctions `@Query`/`@Insert` sont-elles appelées par les Use Cases / ViewModels ?
- `GoalPreferences` : `getLastMaintenanceDate` / `setLastMaintenanceDate` → utilisés par `MaintenanceWorker` ? (audit : oui, probablement)
- `SpermTestDao` : toutes les fonctions exposées sont-elles appelées ?

**Méthode** : dans Android Studio, fais un « Find Usages » sur chaque fonction publique suspecte. Si 0 usage hors tests → candidat à la suppression. **Ne pas supprimer une fonction utilisée uniquement par des tests** (c'est du code vivant).

## 3.3 Strings inutilisées
Après les suppressions précédentes (CSV share, contraception_active), vérifier qu'il ne reste pas de strings orphelines :
```bash
./gradlew lintDebug   # signale les UnusedResources
```
Supprimer toute string signalée comme `UnusedResources` dans **`values/strings.xml` ET `values-fr/strings.xml`**.

## 3.4 Imports inutilisés
Après le nettoyage des commentaires, relancer `./gradlew ktlintCheck` qui signalera les imports morts. Exécuter `./gradlew ktlintFormat` pour corriger automatiquement, puis `ktlintCheck`.

---

# ✅ Critères d'acceptation

- [ ] Aucun commentaire `//` non-KDoc dans `app/src/main/java/com/diabb/precioustracker/` :
      `grep -rn "^\s*//" app/src/main/java/com/diabb/precioustracker/ | grep -vE "^\S+:\S+:\s*//\s*$"` → vide (sauf KDoc `/** */`).
- [ ] Aucune référence à `ic_ano_rose` : `grep -rn "ic_ano_rose" app/src/` → vide.
- [ ] Fichier `ic_precious.xml` présent et référencé (4 usages).
- [ ] Aucune clé DataStore orpheline (chaque clé a un getter/setter/Flow).
- [ ] `./gradlew lintDebug` ✅ (pas de `UnusedResources`).
- [ ] `./gradlew ktlintCheck` ✅ (pas d'import mort).
- [ ] `./gradlew detekt` ✅ (`maxIssues: 0`).
- [ ] `./gradlew testDebugUnitTest` ✅.
- [ ] `./gradlew :app:assembleDebug` ✅.
- [ ] **CI GitHub Actions verte** sur `feature/datastore`.
- [ ] Les commentaires à valeur (fenêtre de reconstruction, injection CSV, logique de cycle) sont **convertis en KDoc**, pas perdus.

---

# 📝 Commit

Un seul commit groupant les 3 axes (même cause racine : nettoyage de fond) :
```
refactor: nettoyage code mort, suppression commentaires, renommage ic_ano_rose en ic_precious
```

Pousser sur `feature/datastore` (pas de nouvelle branche).

---

## 💡 Notes pour Gemini

- **KDoc ≠ commentaire de code** : `/** ... */` est autorisé et encouragé pour documenter les fonctions/propriétés publiques. `//` est à éviter. Convertis les commentaires à valeur en KDoc, supprime les autres.
- **Préserve la logique documentée** : les commentaires sur la fenêtre de reconstruction (`GetActiveWearDayProgressUseCase`) et l'injection CSV (`CsvExporter`) décrivent des **risques de régression/sécurité**. Ne les jette pas : convertis-les en KDoc.
- **`git mv`** pour le renommage du drawable (préserver l'historique), pas suppression+création.
- **Code mort** : **confirme l'inutilisation avant de supprimer** (Find Usages dans Android Studio). Ne supprime pas une fonction utilisée par des tests.
- **Suppression de clé DataStore** : ne pas ajouter de migration Room — les clés orphelines DataStore sont inoffensives, mais on les supprime par souci de propreté.
- **Style du repo** : pas de commentaires de code (c'est précisément l'objet de ce ticket), KDoc bref, `ktlint`/`detekt` stricts.
- **Tests a11y** : ne pas casser `SettingsAccessibilityTest`, `TrackerAccessibilityTest`, etc. (les renommages de drawable ne doivent pas toucher les `contentDescription`).
