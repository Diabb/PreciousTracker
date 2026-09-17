# 🎫 Ticket — Vérifier/clarifier le défaut `isGoalTrackingActive = false` (point B de l'audit)

> **À transmettre à Gemini dans Android Studio.** Copie-colle ce ticket. Il s'agit d'une **vérification de décision produit**, pas d'un bug constaté.

---

## 📋 Contexte

- **Repo** : `Diabb/PreciousTracker` — app Wear OS de suivi de contraception thermique masculine par anneau.
- **Branche** : `feature/datastore` (travailler directement dessus, **ne pas créer de nouvelle branche**).
- **Origine du changement** : commit `e7b56ef` `fix: demande de permission notif au premier lancement, rappel 7h par defaut et suivi inactif par defaut`.
- **Audit** : ce commit a changé le défaut de `isGoalTrackingActive` de **`true` → `false`**. L'auditeur demande de confirmer que ce changement de comportement par défaut est **intentionnel** et **cohérent avec l'usage**.

## 🔍 État constaté dans le code

### Le changement (`GoalPreferences.kt:82`)
```kotlin
// AVANT (main) :
suspend fun isGoalTrackingActive(): Boolean = data.map { it[Keys.CONTRACEPTION_ACTIVE] ?: true }.first()

// APRÈS (feature/datastore) :
suspend fun isGoalTrackingActive(): Boolean = data.map { it[Keys.CONTRACEPTION_ACTIVE] ?: false }.first()
```

### Impact actuel mesuré par l'audit
- `isGoalTrackingActive()` est consommé **uniquement** dans `presentation/SettingsViewModel.kt:45` (initialise `SettingsUiState.isGoalTrackingActive`) → qui pilote le toggle `SwitchButton` de `SettingsScreen.kt:354`.
- **Aucun consommateur dans** `notifications/`, `domain/`, `worker/` : ce flag ne bloque actuellement **aucune logique métier** (pas de gate sur le calcul d'objectif, les notifications, les workers).
- Conséquence pour un nouvel utilisateur : le toggle « Suivi actif » (`settings_contraception_active`) est **désactivé** à l'installation, mais cela n'a pas d'effet fonctionnel observé tant qu'aucun consommateur métier n'utilise le flag.

## 🎯 Objectif du ticket

Décider et documenter la bonne valeur par défaut. Trois questions à trancher :

1. **Le défaut `false` est-il intentionnel ?** Si oui, **documenter pourquoi** (ex. : philosophie « opt-in », conformité, éviter un suivi actif non consenti). Si non, **repasser à `true`**.
2. **Ce flag devrait-il avoir un effet métier ?** Actuellement il n'en a aucun (UI-only). Soit il est mort/incomplet (→ soit l'utiliser pour gater les notifications/objectif, soit le supprimer), soit c'est volontairement un simple toggle d'affichage.
3. **Cohérence** : si on conserve `false`, vérifier que l'UX guide l'utilisateur à l'activer (sinon il risque de penser que l'app ne fonctionne pas). Si on repasse à `true`, vérifier qu'aucun test ne casse.

## 🛠️ Travail attendu

### Étape 1 — Analyser et décider (réponse dans le PR/commit, pas de code aveugle)
Lis le commit `e7b56ef` et le contexte métier. Détermine la valeur par défaut correcte. **Justifie la décision** dans le message de commit.

### Étape 2 — Appliquer la décision

**Cas A : Le défaut `false` est intentionnel (opt-in).**
- Conserver `false`.
- Ajouter un test unitaire dans une suite `GoalPreferencesTest` (ou étendre un test existant) vérifiant `isGoalTrackingActive() == false` à l'initialisation (DataStore vierge).
- Vérifier que `SettingsScreen` rend clair qu'il faut activer le suivi (un `labelMedium` ou un indicateur quand `isGoalTrackingActive == false`). Si trop discret, ajouter un état visuel (ex. badge « à activer » ou couleur `tertiary` sur le toggle éteint).

**Cas B : Le défaut `false` est une erreur → repasser à `true`.**
- Revenir à `?: true` dans `GoalPreferences.kt:82`.
- Vérifier qu'aucun test ne repose sur `false` par défaut (grep `isGoalTrackingActive` dans `app/src/test`).
- L'audit n'a trouvé **aucun test** référençant ce défaut, donc le changement est peu risqué.

### Étape 3 — Clarifier le rôle du flag (dans les deux cas)
Le flag `isGoalTrackingActive` est actuellement **non utilisé par la logique métier**. Deux sous-cas :
- **Soit il est destiné à rester UI-only** : ajouter un KDoc précisant « État d'affichage uniquement, n'affecte pas le calcul d'objectif ni les notifications. »
- **Soit il devrait gater la logique** (ex. : désactiver les rappels d'objectif / le calcul quand inactif) : c'est un travail plus large, **hors scope de ce ticket** — signaler dans le commit qu'un ticket séparé est nécessaire si on veut le câbler. **Ne pas le câbler dans ce ticket** (scope trop large, risque de régression).

## ✅ Critères d'acceptation

- [ ] Décision justifiée dans le message de commit.
- [ ] `./gradlew detekt` ✅ (`maxIssues: 0`)
- [ ] `./gradlew testDebugUnitTest` ✅ (ajouter/mettre à jour un test sur le défaut choisi).
- [ ] `./gradlew ktlintCheck` ✅
- [ ] `./gradlew :app:assembleDebug` ✅
- [ ] CI GitHub Actions verte sur `feature/datastore`.
- [ ] Si défaut `false` conservé : UX guide l'utilisateur à activer le suivi.
- [ ] KDoc précisant le rôle (UI-only ou non) du flag `isGoalTrackingActive`.

## 📝 Commit

```
fix: clarification du defaut isGoalTrackingActive (point B de l'audit)
```

Si repassage à `true` : `fix: restitution du defaut isGoalTrackingActive=true (point B de l'audit)`.

Pousser sur `feature/datastore` (pas de nouvelle branche).

---

## 💡 Notes pour Gemini

- **Ne pas câbler le flag à la logique métier dans ce ticket** : si tu juges qu'il devrait gater les notifications/objectif, signale-le mais ne l'implémente pas (scope trop large, risque de régression). Limite-toi à la valeur par défaut + KDoc + test.
- **Vérifie les tests existants** avant de changer : `grep -rn "isGoalTrackingActive\|CONTRACEPTION_ACTIVE" app/src/test/` — l'audit n'en a trouvé aucun, donc le risque de casser un test est faible.
- **Style du repo** : pas de commentaires de code, KDoc bref, `ktlint`/`detekt` stricts.
- **Ambient Mode / a11y** : si tu ajoutes un indicateur visuel dans `SettingsScreen`, préserver `contentDescription` (le test `SettingsAccessibilityTest` cherche `R.string.settings_contraception_active` via `onNodeWithText`).
