# 🎫 Ticket — Supprimer le toggle « Suivi actif » (`isGoalTrackingActive`)

> **À transmettre à Gemini dans Android Studio.** Copie-colle ce ticket. Il s'agit d'une **suppression de code mort**, pas d'un ajout.

---

## 📋 Contexte & décision

- **Repo** : `Diabb/PreciousTracker` — app Wear OS de suivi de contraception thermique masculine par anneau.
- **Branche** : `feature/datastore` (travailler directement dessus, **ne pas créer de nouvelle branche**).
- **Décision (validée par le propriétaire)** : **supprimer** le toggle « Suivi actif » (`isGoalTrackingActive`).
- **Raison** : l'idée initiale était un bouton pour « désactiver tout le suivi d'un coup ». Mais l'audit a montré que :
  1. Le flag n'est câblé à **aucune** logique métier (il pilote uniquement le toggle UI — c'est du code mort).
  2. L'écran principal a déjà **Stop** (et Pause) qui arrête la session en cours → « tout désactiver » est déjà faisable en un geste.
  3. C'est de la **contraception thermique** : un bouton qui endort l'app encourage l'inaction et le risque d'oubli silencieux (efficacité contraceptive compromise), l'inverse du but de l'app.
  4. Les besoins de coupure fine sont déjà couverts par les toggles individuels de notifications (rappel objectif / pause / départ).
- **Conclusion** : ce toggle n'a jamais trouvé son rôle, son câblage ajouterait de la complexité et un risque pour un besoin déjà couvert. On le supprime.

## 🎯 Objectif

Supprimer proprement le toggle « Suivi actif » et toute sa chaîne (clé DataStore, fonctions, état UI, string) sans rien casser d'autre.

---

# Travail attendu — suppression en cascade

## 1. `GoalPreferences.kt` (`app/src/main/java/com/diabb/precioustracker/data/GoalPreferences.kt`)
Supprimer :
- La clé `CONTRACEPTION_ACTIVE` (ligne ~33) : `val CONTRACEPTION_ACTIVE = booleanPreferencesKey("contraception_active")`
- La fonction `isGoalTrackingActive()` (ligne ~82).
- La fonction `setGoalTrackingActive(active: Boolean)` (ligne ~84-86).
- Vérifier les imports devenus inutilisés (`booleanPreferencesKey` peut rester si utilisée par d'autres clés — vérifier avant de supprimer l'import).

## 2. `SettingsViewModel.kt` (`app/src/main/java/com/diabb/precioustracker/presentation/SettingsViewModel.kt`)
- Dans `init { ... }` : supprimer la ligne `isGoalTrackingActive = goalPreferences.isGoalTrackingActive(),` (ligne ~45).
- Supprimer la fonction `setGoalTrackingActive(active: Boolean)` (ligne ~90-95).
- Dans `SettingsUiState` (data class) : supprimer le champ `val isGoalTrackingActive: Boolean = true,` (ligne ~116).

## 3. `SettingsScreen.kt` (`app/src/main/java/com/diabb/precioustracker/presentation/SettingsScreen.kt`)
- Dans l'appel à `SettingsNotificationSection` (ligne ~188) : supprimer le paramètre `onContraceptionToggle = { viewModel.setGoalTrackingActive(it) },`.
- Dans la signature de `SettingsNotificationSection` : supprimer le paramètre `onContraceptionToggle: (Boolean) -> Unit`.
- Supprimer le bloc `SwitchButton` du toggle « Suivi actif » (lignes ~352-359) :
  ```kotlin
  SwitchButton(
      checked = settings.isGoalTrackingActive,
      onCheckedChange = onContraceptionToggle,
      enabled = !isExporting,
      label = { Text(text = stringResource(R.string.settings_contraception_active), style = MaterialTheme.typography.labelSmall) },
      modifier = Modifier.fillMaxWidth(),
  )
  ```
- Vérifier les imports devenus inutilisés (`SwitchButton` reste s'il y a d'autres toggles ; sinon le retirer).

## 4. Strings — `app/src/main/res/values/strings.xml` ET `app/src/main/res/values-fr/strings.xml`
Supprimer dans **les deux** fichiers :
- `<string name="settings_contraception_active">Active tracking</string>` (EN)
- `<string name="settings_contraception_active">Suivi actif</string>` (FR)

⚠️ **Important** : vérifier qu'aucun test a11y ne référence `R.string.settings_contraception_active`. L'audit a confirmé qu'**aucun test** (`app/src/androidTest` ni `app/src/test`) ne le référence → suppression sûre. Mais relancer `grep -rn "settings_contraception_active\|isGoalTrackingActive\|CONTRACEPTION_ACTIVE" app/src/` avant de pousser pour confirmer qu'il ne reste aucune référence.

---

# ✅ Critères d'acceptation

- [ ] Aucune référence résiduelle : `grep -rn "settings_contraception_active\|isGoalTrackingActive\|setGoalTrackingActive\|CONTRACEPTION_ACTIVE" app/src/` → vide.
- [ ] `./gradlew ktlintCheck` ✅ (pas d'import mort).
- [ ] `./gradlew detekt` ✅ (`maxIssues: 0`).
- [ ] `./gradlew testDebugUnitTest` ✅ (aucun test ne référençait ce toggle → ne doit rien casser).
- [ ] `./gradlew :app:assembleDebug` ✅.
- [ ] `./gradlew lintDebug` ✅ (pas de warning `UnusedResources` — la string est bien supprimée des deux langues).
- [ ] **CI GitHub Actions verte** sur `feature/datastore`.
- [ ] L'écran Réglages s'affiche correctement (la section Notifications conserve ses autres toggles : objectif atteint, rappel pause, rappel départ).

---

# 📝 Commit

```
refactor: suppression du toggle mort Suivi actif (isGoalTrackingActive)
```

Pousser sur `feature/datastore` (pas de nouvelle branche).

---

## 💡 Notes pour Gemini

- **Ne pas câbler** ce toggle à la logique métier : la décision est de **supprimer**, pas d'implémenter. (Si tu constates qu'il aurait été utile, signale-le dans le commit mais ne l'implémente pas.)
- **`SwitchButton`** : il reste utilisé par 3 autres toggles (objectif, pause, départ) dans `SettingsNotificationSection` → **conserver l'import** `androidx.wear.compose.material3.SwitchButton`. Ne pas le supprimer.
- **`booleanPreferencesKey`** : vérifier si d'autres clés l'utilisent (`isGoalNotificationEnabled`, `isReminderNotificationEnabled`, `isStartReminderEnabled`, etc.) avant de retirer l'import — il y a de fortes chances qu'il reste nécessaire.
- **`AppDatabase` migration** : ne pas ajouter de migration pour retirer la clé DataStore — les clés orphelines dans DataStore sont inoffensives (juste un peu d'espace inutilisé). Ne pas toucher à la version Room.
- **Style du repo** : pas de commentaires de code, KDoc bref, `ktlint`/`detekt` stricts.
- **Tests a11y** : `SettingsAccessibilityTest.kt` cherche `R.string.settings_goal_label`, `settings_notif_goal_reached`, `settings_notif_pause_reminder`, `tracker_nav_medical`, `settings_export_csv`, `settings_delete_all`, `history_confirm_yes/no` — **aucun ne référence `settings_contraception_active`**, donc la suppression ne casse pas les tests.
